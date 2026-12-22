package com.oddlabs.matchserver;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.jspecify.annotations.NullMarked;

import com.oddlabs.matchmaking.ChatRoomEntry;
import com.oddlabs.matchmaking.EditorSessionInfo;
import com.oddlabs.matchmaking.Game;
import com.oddlabs.matchmaking.GameHost;
import com.oddlabs.matchmaking.GamePlayer;
import com.oddlabs.matchmaking.GameSession;
import com.oddlabs.matchmaking.MatchmakingClientInterface;
import com.oddlabs.matchmaking.MatchmakingServerInterface;
import com.oddlabs.matchmaking.OpenSkillLeaderboardRankingEntry;
import com.oddlabs.matchmaking.Participant;
import com.oddlabs.matchmaking.PlayerTypes;
import com.oddlabs.matchmaking.Profile;
import com.oddlabs.matchmaking.SharedMap;
import com.oddlabs.matchserver.discord.DiscordBotService;
import com.oddlabs.matchserver.discord.commands.RegisterProfileToDiscordUserCommand;
import com.oddlabs.net.ARMIEvent;
import com.oddlabs.net.ARMIInterfaceMethods;
import com.oddlabs.net.AbstractConnection;
import com.oddlabs.net.ConnectionInterface;
import com.oddlabs.net.HostSequenceID;
import com.oddlabs.net.IllegalARMIEventException;

public final class Client implements MatchmakingServerInterface, ConnectionInterface {
    private static final int CHUNK_SIZE = 10;
    private static final int NO_DATABASE_ID = 0;
    private static final Set<@NonNull Client> game_hosts = new HashSet<>();
    private static final Map<@NonNull String, @NonNull Client> active_clients = new HashMap<>();
    // The slash forms are what the old prompt asked for.
    private static final Set<String> DISCORD_LINK_ANSWERS = Set.of("y", "yes", "/y", "/yes");

    private static int current_random_seed = 1;

    private final ARMIInterfaceMethods interface_methods = new ARMIInterfaceMethods(MatchmakingServerInterface.class);
    private final MatchmakingServer server;
    private final MatchmakingClientInterface client_interface;

    private final AbstractConnection conn;
    private final Map<@NonNull HostSequenceID, @NonNull Client> tunnels = new HashMap<>();
    private final InetAddress remote_address;
    private final InetAddress local_remote_address;
    private final int host_id;
    private HostSequenceID[] multicast_addresses;

    private final Random random = new Random(current_random_seed++);
    private int update_key = 0;

    private final int revision;
    private final int sim_version;
    private final String username;
    private final boolean guest;
    private @Nullable Profile active_profile;

    private Game current_game;
    private final Set<Integer> joined_ids = new HashSet<>();
    private TimestampedGameSession current_session;
    private TimestampedGameSession spectated_session;
    private @Nullable ChatRoom current_room;
    private @Nullable MapUpload map_upload;
    private @Nullable EditorSession editor_session;

    /** A map file coming in, chunk by chunk. */
    private record MapUpload(@NonNull String name, @NonNull String hash, int file_size,
                             @NonNull ByteArrayOutputStream data) {
        // Every chunk but the last is whole.
        int nextChunk() {
            return data.size() / SharedMap.CHUNK_SIZE;
        }
    }

    public Client(@NonNull MatchmakingServer server, AbstractConnection conn, InetAddress remote_address,
            InetAddress local_remote_address, String username, boolean guest, int revision, int sim_version,
            int host_id) {
        this.conn = conn;
        this.server = server;
        this.remote_address = remote_address;
        this.local_remote_address = local_remote_address;
        this.client_interface = (MatchmakingClientInterface) ARMIEvent.createProxy(conn,
                MatchmakingClientInterface.class);
        this.username = username;
        this.guest = guest;
        this.revision = revision;
        this.sim_version = sim_version;
        this.host_id = host_id;
        conn.setConnectionInterface(this);
    }

    public void writeBufferDrained(AbstractConnection conn) {
    }

    public void requestProfiles() {
        if (!guest)
            client_interface.updateProfileList(DBInterface.getProfiles(username, revision),
                    DBInterface.getLastUsedProfile(username));
    }

    public void setProfile(String nick) {
        closeProfile();
        if (!guest) {
            if (nick != null)
                updateProfile(nick);
        } else {
            updateProfile(new Profile(username, 0, 0, 0, 0, revision));
        }
        if (active_profile != null) {
            active_clients.put(active_profile.getNick().toLowerCase(), this);
            DBInterface.profileOnline(active_profile.getNick());
            ChatRoom.joinStandardChatRoom(this);
        }
    }

    public void createProfile(String nick) {
        if (!guest) {
            Profile[] profiles = DBInterface.getProfiles(username, revision);
            if (profiles.length >= DBInterface.getSettingsInt("max_profiles")) {
                client_interface.createProfileError(MatchmakingClientInterface.USERNAME_ERROR_TOO_MANY);
                return;
            }

            try {
                Authenticator.checkUsername(nick);
            } catch (InvalidUsernameException e) {
                client_interface.createProfileError(e.getErrorCode());
                return;
            }

            if (nick.toLowerCase().startsWith("guest")) {
                client_interface.createProfileError(MatchmakingClientInterface.PROFILE_ERROR_GUEST);
                return;
            }

            if (DBInterface.nickExists(nick)) {
                client_interface.createProfileError(MatchmakingClientInterface.USERNAME_ERROR_ALREADY_EXISTS);
                return;
            }

            DBInterface.createProfile(username, nick);
            client_interface.createProfileSuccess();
        }
    }

    public void logPriority(String other_nick, int priority) {
        if (current_session != null && active_profile != null && active_clients.get(other_nick.toLowerCase()) != null) {
            DBInterface.logPriority(current_session.getDatabaseID(), active_profile.getNick(), other_nick, priority);
        }
    }

    public void deleteProfile(String nick) {
        if (!guest && !DBInterface.isNameLocked(nick)) {
            DBInterface.deleteProfile(username, nick);
        }
    }

    public void updateProfile() {
        if (!guest) {
            if (active_profile != null)
                updateProfile(active_profile.getNick());
        }
    }

    private void updateProfile(String nick) {
        if (!guest) {
            Profile profile = DBInterface.getProfile(username, nick, revision);
            if (profile != null) {
                updateProfile(profile);
                DBInterface.setLastUsedProfile(username, nick);
            }
        }
    }

    private void updateProfile(Profile profile) {
        active_profile = profile;
        client_interface.updateProfile(active_profile);
    }

    public Profile getProfile() {
        return active_profile;
    }

    public static Map<String, Client> getActiveClients() {
        return active_clients;
    }

    public void freeQuitStopNotify() {
        if (getGameSession() == null)
            return;
        getGameSession().freeQuitStop();
    }

    public void updateGameStatus(int tick, int[] status) {
        if (getGameSession() == null || status == null || tick < 0)
            return;
        getGameSession().updateGameStatus(tick, status);
    }

    public void updateSpectatorInfo(int tick, String info) {
        if (getGameSession() == null) return;
        getGameSession().updateSpectatorInfo(tick, info);
    }

    public void updateCommandEvent(int tick, int client_id, short event_size, byte[] event_data) {
        if (getGameSession() == null) return;
        getGameSession().updateCommandEvent(tick, client_id, event_size, event_data);
    }

    public void updateWorldParams(byte[] world_params_data) {
        if (getGameSession() == null) {
            MatchmakingServer.getLogger().warning("updateWorldParams: no game session for " + getUsername());
            return;
        }
        getGameSession().updateWorldParams(world_params_data);
    }

    public void requestSpectate(String nick) {
        Client target = (Client) active_clients.get(nick.toLowerCase());
        if (target == null || !target.isPlaying()) {
            getClientInterface().error(MatchmakingClientInterface.CHAT_ERROR_NO_SUCH_NICK);
            return;
        }
        TimestampedGameSession game_session = target.getGameSession();
        if (game_session == null) {
            getClientInterface().error(MatchmakingClientInterface.CHAT_ERROR_NO_SUCH_NICK);
            return;
        }
        if (target.getSimVersion() != sim_version) {
            MatchmakingServer.getLogger().info(
                    getUsername() + " cannot spectate " + nick + ": sim version " + sim_version + " differs from " + target.getSimVersion());
            getClientInterface().error(MatchmakingClientInterface.CHAT_ERROR_SPECTATE_FAILED);
            return;
        }
        MatchmakingServer.getLogger().info(
                getUsername() + " requested to spectate " + nick + " in game " + game_session.getDatabaseID());
        byte[] world_params_data = game_session.getWorldParamsData();
        if (world_params_data == null) {
            MatchmakingServer.getLogger().warning(
                    "Game " + game_session.getDatabaseID() + ": no world params available for spectating");
            getClientInterface().error(MatchmakingClientInterface.CHAT_ERROR_SPECTATE_FAILED);
            return;
        }
        unregisterGame();
        this.spectated_session = game_session;
        getClientInterface().receiveSpectatorData(world_params_data);
    }

    private static final int SPECTATOR_CHUNK_SIZE = 16000;

    public void requestSpectatorEventLog() {
        if (spectated_session == null) return;
        byte[] event_log_data = spectated_session.readEventLog();
        int current_tick = spectated_session.getLastTick();
        int total_chunks = event_log_data.length == 0 ? 1 : (event_log_data.length + SPECTATOR_CHUNK_SIZE - 1) / SPECTATOR_CHUNK_SIZE;
        MatchmakingServer.getLogger().info(
                "Sending spectator event log for game " + spectated_session.getDatabaseID() + ": " + event_log_data.length + " bytes in " + total_chunks + " chunks, tick=" + current_tick);
        for (int i = 0; i < total_chunks; i++) {
            int offset = i * SPECTATOR_CHUNK_SIZE;
            int length = Math.min(SPECTATOR_CHUNK_SIZE, event_log_data.length - offset);
            if (length < 0) length = 0;
            byte[] chunk = new byte[length];
            if (length > 0) System.arraycopy(event_log_data, offset, chunk, 0, length);
            getClientInterface().receiveSpectatorEventLog(chunk, i, total_chunks, current_tick);
        }
        this.spectated_session = null;
    }

    public void gameQuitNotify(String nick) {
        if (getGameSession() == null)
            return;

        Client client = (Client) active_clients.get(nick.toLowerCase());
        if (client == null)
            return;

        if (client == this) {
            getGameSession().gameQuit(server, this);
            setGameSession(null);
        } else
            getGameSession().participantQuit(server, client);
    }

    public void gameLostNotify() {
        if (getGameSession() == null)
            return;
        getGameSession().gameLost(server, this);
        setGameSession(null);
    }

    public void gameWonNotify() {
        if (getGameSession() == null)
            return;
        client_interface.gameWonAck();
        getGameSession().gameWon(server, this);
        setGameSession(null);
    }

    public void gameStartedNotify(GameSession game_session) {
        if (active_profile == null || !isWellFormed(game_session)) {
            MatchmakingServer.getLogger().warning("Invalid GameSession received from " + getUsername());
            return;
        }
        // Check if one of the others already established the session
        for (Participant participant : game_session.getParticipants()) {
            Client client = server.getClientFromID(participant.getMatchID());
            TimestampedGameSession client_session = client != null ? client.getGameSession() : null;
            if (client_session == null || client_session.getSession().getID() != game_session.getID())
                continue;
            // If the session ids match, it must be the same game
            if (!client_session.getSession().equals(game_session)) {
                MatchmakingServer.getLogger().warning(
                        "GameSession from " + getUsername() + " does not match the one from " + client.getUsername());
                return;
            }
            if (!client_session.join(server, this)) {
                MatchmakingServer.getLogger().warning(getUsername() + " joined session " + Integer.toHexString(
                        game_session.getID()) + " too late or seat already taken");
                return;
            }
            MatchmakingServer.getLogger().info("GameSession " + Integer.toHexString(
                    game_session.getID()) + " joined by " + getUsername());
            setGameSession(client_session);
            return;
        }
        if (!matchesHostedGame(game_session)) {
            MatchmakingServer.getLogger().warning(
                    "GameSession from " + getUsername() + " does not match the hosted game");
            return;
        }
        int database_id = server.getClientFromID(
                game_session.getParticipants()[0].getMatchID()).getCurrentGame().getDatabaseID();
        MatchmakingServer.getLogger().info("Game " + database_id + ": New GameSession " + Integer.toHexString(
                game_session.getID()) + " started by " + getUsername());
        TimestampedGameSession new_session = new TimestampedGameSession(game_session, database_id);
        if (new_session.join(server, this)) {
            setGameSession(new_session);
            DBInterface.startGame(new_session, server);
        } else {
            MatchmakingServer.getLogger().warning(
                    "Game " + database_id + ": " + getUsername() + " could not join own game");
        }
    }

    /** Checks the session against itself: every seat is valid and the human seats are exactly the participants. */
    private static boolean isWellFormed(@Nullable GameSession game_session) {
        if (game_session == null || game_session.getParticipants() == null || game_session.getPlayerInfo() == null)
            return false;
        Map<String, Participant> humans = new HashMap<>();
        for (Participant participant : game_session.getParticipants()) {
            if (participant == null || participant.getNick() == null
                    || humans.put(participant.getNick(), participant) != null)
                return false;
        }
        if (!game_session.validate() || game_session.getPlayerInfo().length > MAX_PLAYERS)
            return false;
        for (GamePlayer player : game_session.getPlayerInfo()) {
            if (player == null || player.getPlayerType() == null || player.getTeam() < 0
                    || player.getTeam() >= MAX_PLAYERS)
                return false;
            if (player.getPlayerType() == PlayerTypes.Human) {
                Participant participant = humans.remove(player.getNick());
                if (participant == null || participant.getTeam() != player.getTeam())
                    return false;
            } else if (!new GamePlayer(null, player.getTeam(), player.getRace(),
                    player.getPlayerType()).getNick().equals(player.getNick()))
                return false;
        }
        return humans.isEmpty();
    }

    /** The host always has the first seat, and everyone else must have opened a tunnel to the host to join. */
    private boolean matchesHostedGame(GameSession game_session) {
        Participant[] participants = game_session.getParticipants();
        Client host = server.getClientFromID(participants[0].getMatchID());
        if (host == null || host.current_game == null || host.current_game.getDatabaseID() == NO_DATABASE_ID
                || host.current_game.isRated() != game_session.isRated())
            return false;
        // A host already playing this game must not have its records replaced by another session
        if (host.current_session != null
                && host.current_session.getDatabaseID() == host.current_game.getDatabaseID())
            return false;
        Set<Integer> seated_ids = new HashSet<>();
        for (Participant participant : participants) {
            Client client = server.getClientFromID(participant.getMatchID());
            if (client == null || client.active_profile == null
                    || !client.active_profile.getNick().equals(participant.getNick())
                    || !seated_ids.add(participant.getMatchID())
                    || (client != host && !host.joined_ids.contains(participant.getMatchID())))
                return false;
        }
        return seated_ids.contains(getHostID());
    }

    private void setGameSession(TimestampedGameSession t) {
        if (t != null && current_session != null)
            gameLostNotify();
        current_session = t;

        int database_id = -1;
        if (t != null)
            database_id = t.getDatabaseID();
        DBInterface.profileSetGame(active_profile.getNick(), database_id);
        if (current_room != null)
            current_room.sendUsers();
    }

    private TimestampedGameSession getGameSession() {
        return current_session;
    }

    public boolean isPlaying() {
        return current_session != null;
    }

    public void handle(Object sender, ARMIEvent event) {
        try {
            event.execute(interface_methods, this);
        } catch (IllegalARMIEventException e) {
            error(e);
        }
    }

    public String getUsername() {
        return username;
    }

    public void error(AbstractConnection conn, IOException e) {
        error(e);
    }

    private void error(Exception e) {
        MatchmakingServer.getLogger().info(username + " logged out. Caused by: " + e.getMessage());
        MatchmakingServer.getLogger().throwing("Client", "error", e);
        close();
    }

    public void connected(AbstractConnection conn) {
    }

    public int getHostID() {
        return host_id;
    }

    private Game getCurrentGame() {
        return current_game;
    }

    public InetAddress getRemoteAddress() {
        return remote_address;
    }

    public int getSimVersion() {
        return sim_version;
    }

    public void requestList(int type, int update_key) {
        if (update_key != this.update_key) {
            client_interface.updateComplete(this.update_key);
            return;
        }
        client_interface.updateStart(type);
        Iterator<?> it;
        int chunk_index = 0;
        switch (type) {
            case TYPE_GAME:
                it = game_hosts.iterator();
                GameHost[] game_hosts_chunk = new GameHost[CHUNK_SIZE];
                while (it.hasNext()) {
                    Client client = (Client) it.next();
                    Game game = client.getCurrentGame();
                    int host_id = client.getHostID();
                    game_hosts_chunk[chunk_index++] = new GameHost(game, host_id, client.getSimVersion());
                    if (chunk_index == game_hosts_chunk.length) {
                        client_interface.updateList(type, game_hosts_chunk);
                        chunk_index = 0;
                    }
                }
                if (chunk_index > 0) {
                    GameHost[] capped_game_hosts_chunk = new GameHost[chunk_index];
                    for (int i = 0; i < capped_game_hosts_chunk.length; i++)
                        capped_game_hosts_chunk[i] = game_hosts_chunk[i];
                    client_interface.updateList(type, capped_game_hosts_chunk);
                }
                break;
            case TYPE_CHAT_ROOM_LIST:
                it = ChatRoom.getChatRooms().values().iterator();
                ChatRoomEntry[] chat_rooms_chunk = new ChatRoomEntry[CHUNK_SIZE];
                while (it.hasNext()) {
                    ChatRoom chat_room = (ChatRoom) it.next();
                    chat_rooms_chunk[chunk_index++] = new ChatRoomEntry(chat_room.getName(),
                            chat_room.getUsers().size());
                    if (chunk_index == chat_rooms_chunk.length) {
                        client_interface.updateList(type, chat_rooms_chunk);
                        chunk_index = 0;
                    }
                }
                if (chunk_index > 0) {
                    ChatRoomEntry[] capped_chat_rooms_chunk = new ChatRoomEntry[chunk_index];
                    for (int i = 0; i < capped_chat_rooms_chunk.length; i++)
                        capped_chat_rooms_chunk[i] = chat_rooms_chunk[i];
                    client_interface.updateList(type, capped_chat_rooms_chunk);
                }
                break;
            case TYPE_RANKING_LIST:
                sendRankingChunk(type, DBInterface.getTopRankings(50), chunk_index);
                break;
            case TYPE_OPENSKILL_RANKING_LIST:
                sendRankingChunk(type, DBInterface.getTopOpenSkillRankingEntries(50), chunk_index);
                break;
            case TYPE_MAP_LIST:
                sendRankingChunk(type, SharedMapStore.getInstance().list().toArray(), chunk_index);
                break;
            case TYPE_EDITOR_SESSION_LIST:
                sendRankingChunk(type, EditorSession.all().stream().map(EditorSession::info).toArray(), chunk_index);
                break;
            case TYPE_OPENSKILL_PERSONAL_RANKING:
                var profile = getProfile();
                OpenSkillLeaderboardRankingEntry rankingEntry = profile != null ? getPersonalOpenSkillRankingEntry(
                        profile.getNick()) : null;
                OpenSkillLeaderboardRankingEntry[] entries = rankingEntry != null ? new OpenSkillLeaderboardRankingEntry[]{rankingEntry} : new OpenSkillLeaderboardRankingEntry[0];
                sendRankingChunk(type, entries, chunk_index);
                break;
            default:
                MatchmakingServer.getLogger().warning("Unexpected type requested");
                break;
        }
        this.update_key = random.nextInt();
        client_interface.updateComplete(this.update_key);
    }

    /**
     * Returns the OpenSkill leaderboard entry for the given nick. Players who are not on the
     * leaderboard (i.e., have never played a rated game, so their rating is still at the initial
     * values) get an unranked entry with rank 0, which the client displays as {@code -}.
     */
    @NullMarked
    private static OpenSkillLeaderboardRankingEntry getPersonalOpenSkillRankingEntry(String nick) {
        OpenSkillLeaderboardRankingEntry entry = DBInterface.getOpenSkillRankingEntry(nick);
        if (entry != null) {
            return entry;
        }
        return new OpenSkillLeaderboardRankingEntry(
                0,
                nick,
                OpenSkillRatingSystem.INITIAL_DISPLAY_RATING,
                true,
                OpenSkillRatingSystem.INITIAL_MU,
                OpenSkillRatingSystem.INITIAL_SIGMA
        );
    }

    @NullMarked
    private void sendRankingChunk(int type, Object[] all, int chunk_index) {
        Object[] ranking_chunk = new Object[CHUNK_SIZE];
        for (int i = 0; i < all.length; i++) {
            ranking_chunk[chunk_index++] = all[i];
            if (chunk_index == ranking_chunk.length) {
                client_interface.updateList(type, ranking_chunk);
                chunk_index = 0;
            }
        }
        if (chunk_index > 0) {
            Object[] capped_ranking_chunk = new Object[chunk_index];
            for (int i = 0; i < capped_ranking_chunk.length; i++)
                capped_ranking_chunk[i] = ranking_chunk[i];
            client_interface.updateList(type, capped_ranking_chunk);
        }
    }

    public void closeTunnel(HostSequenceID address_to) {
        Client client = (Client) tunnels.remove(address_to);
        if (client != null)
            client.tunnelClosed(address_to);
    }

    public void openTunnel(int address_to, int seq) {
        HostSequenceID host_seq_id = new HostSequenceID(getHostID(), seq);
        Client client = server.getClientFromID(address_to);
        tunnels.put(host_seq_id, client);
        // Refuse tunnels to sim-incompatible game hosts; the client explains the
        // mismatch before joining, this guards clients that bypass that check
        if (client != null && (!game_hosts.contains(client) || client.getSimVersion() == sim_version)) {
            client.joined_ids.add(getHostID());
            client.tunnelOpened(host_seq_id, remote_address, local_remote_address, active_profile, this);
        } else
            tunnelClosed(host_seq_id);
    }

    private void tunnelClosed(HostSequenceID address_from) {
        if (tunnels.remove(address_from) != null)
            client_interface.tunnelClosed(address_from);
    }

    public void close() {
        Iterator<HostSequenceID> it = tunnels.keySet().iterator();
        while (it.hasNext()) {
            HostSequenceID tunnel_address = it.next();
            Client client = tunnels.get(tunnel_address);
            if (client != null && client != this)
                client.tunnelClosed(tunnel_address);
        }
        conn.close();
        closeProfile();
        server.logoutClient(this);
    }

    private void closeProfile() {
        leaveEditorSession();
        gameLostNotify();
        leaveRoom();
        unregisterGame();
        if (active_profile != null) {
            active_clients.remove(active_profile.getNick().toLowerCase());
            DBInterface.profileOffline(active_profile.getNick());
            active_profile = null;
        }
    }

    private void tunnelOpened(HostSequenceID address_to, InetAddress inet_address_to, InetAddress local_inet_address_to,
            Profile profile, Client remote_client) {
        tunnels.put(address_to, remote_client);
        client_interface.tunnelOpened(address_to, inet_address_to, local_inet_address_to, profile);
    }

    private void receiveRoutedEvent(HostSequenceID address, ARMIEvent event) {
        client_interface.receiveRoutedEvent(address, event);
    }

    public void setMulticast(HostSequenceID[] addresses) {
        this.multicast_addresses = addresses;
    }

    public void multicastEvent(ARMIEvent event) {
        for (int i = 0; i < multicast_addresses.length; i++)
            routeEvent(multicast_addresses[i], event);
    }

    public void routeEvent(HostSequenceID address_to, ARMIEvent event) {
        Client client = (Client) tunnels.get(address_to);
        if (client != null) {
            client.receiveRoutedEvent(address_to, event);
        } else
            tunnelClosed(address_to);
    }

    private void tunnelAccepted(HostSequenceID host_seq) {
        client_interface.tunnelAccepted(host_seq);
    }

    public void acceptTunnel(HostSequenceID address_to) {
        Client client = (Client) tunnels.get(address_to);
        if (client != null) {
            client.tunnelAccepted(address_to);
        } else
            tunnelClosed(address_to);
    }

    public void registerGame(Game game) {
        if (game != null && game.isValid() && getProfile() != null) {
            // The client sends this field too, but only the database may assign it
            game.setDatabaseID(NO_DATABASE_ID);
            current_game = game;
            joined_ids.clear();
            game_hosts.add(this);
            MatchmakingServer.getLogger().info("Game registered, name = " + current_game.getName());
            DBInterface.createGame(game, getProfile().getNick(), sim_version);

            if (current_room != null) {
                String formatted_message = getProfile().getNick() + " has created a game called \"" + current_game.getName() + "\".";
                server.getChatLogger().info(formatted_message);
                current_room.sendMessage("Server", formatted_message);
                DiscordBotService.getInstance().getChatroomCoordinator().ifPresent(
                        coordinator -> coordinator.sendDiscordMessage(current_room, "Server", formatted_message));
            }
        }
    }

    public void unregisterGame() {
        if (game_hosts.contains(this)) {
            MatchmakingServer.getLogger().info("Game unregistered, name = " + current_game.getName());
            game_hosts.remove(this);
            DBInterface.dropGame(getProfile().getNick());
        }
    }

    public MatchmakingClientInterface getClientInterface() {
        return client_interface;
    }

    public void joinRoom(String room_name) {
        if (getProfile() != null) {
            if (current_room == null && ChatRoom.isNameValid(room_name)) {
                ChatRoom room = ChatRoom.getChatRoom(room_name);
                if (room.join(this)) {
                    MatchmakingServer.getLogger().info(
                            getProfile().getNick() + " joined chat room, name = " + room.getName());
                    current_room = room;
                    client_interface.joiningChatRoom(current_room.getName());
                    room.sendUsers();
                    client_interface.receiveChatRoomMessage("Server",
                            "Welcome to the Tribal Trouble multiplayer server. Please keep a proper tone while playing online: All activity in the chatrooms and the game is logged and any abusive behavior will result in the immediate banning from the multiplayer server at Oddlabs' discretion.");
                } else {
                    client_interface.error(MatchmakingClientInterface.CHAT_ERROR_TOO_MANY_USERS);
                }
            } else {
                client_interface.error(MatchmakingClientInterface.CHAT_ERROR_INVALID_NAME);
            }
        }
    }

    public void sendPrivateMessage(String nick, String msg) {
        if (nick == null || msg == null)
            return;
        if (getProfile() != null) {
            if (guest) {
                client_interface.receivePrivateMessage("Server", "Sorry, only registered users are able to chat.");
                return;
            }
            Client client = (Client) active_clients.get(nick.toLowerCase());
            if (client != null) {
                // Check for Discord profile registration response
                if (getProfile().getNick().toLowerCase().equals(nick.toLowerCase())) {
                    checkForRegisterProfileToDiscordResponse(nick, msg);
                }
                // Chat log keeps the uncensored message as moderation evidence
                server.getChatLogger().info("To " + nick + ": " + formatChat(msg));
                String censored_msg = BannedWordFilter.censorChatMessage(msg);
                client.getClientInterface().receivePrivateMessage(getProfile().getNick(), censored_msg);
                if (client != this)
                    getClientInterface().receivePrivateMessage(getProfile().getNick(), censored_msg);
            } else
                getClientInterface().error(MatchmakingClientInterface.CHAT_ERROR_NO_SUCH_NICK);
        }
    }

    public void requestInfo(String nick) {
        Client client = (Client) active_clients.get(nick.toLowerCase());
        if (client != null) {
            Profile profile = client.getProfile();
            if (profile != null)
                getClientInterface().receiveInfo(profile);
            else
                getClientInterface().error(MatchmakingClientInterface.CHAT_ERROR_NO_SUCH_NICK);
        }
    }

    private void checkForRegisterProfileToDiscordResponse(String nick, String msg) {
        if (RegisterProfileToDiscordUserCommand.processingProfiles.containsKey(nick.toLowerCase())) {
            String trimmed = msg.trim().toLowerCase();
            if (DISCORD_LINK_ANSWERS.contains(trimmed)) {
                RegisterProfileToDiscordUserCommand.processingProfiles.get(nick.toLowerCase()).run();
            }
        }
    }

    private String formatChat(String message) {
        return "<" + getProfile().getNick() + "> " + message;
    }

    public void sendMessageToRoom(String msg) {
        if (current_room != null) {
            if (guest) {
                client_interface.receivePrivateMessage("Server", "Sorry, only registered users are able to chat.");
                return;
            }
            // Chat log keeps the uncensored message as moderation evidence
            server.getChatLogger().info(formatChat(msg));
            String censored_msg = BannedWordFilter.censorChatMessage(msg);
            current_room.sendMessage(getProfile().getNick(), censored_msg);
            DiscordBotService.getInstance().getChatroomCoordinator().ifPresent(
                    coordinator -> coordinator.sendDiscordMessage(current_room, getProfile().getNick(),
                            formatChat(censored_msg)));
        }
    }

    public void leaveRoom() {
        if (current_room != null) {
            current_room.leave(this);
            current_room = null;
        }
    }

    public void beginMapUpload(String name, String hash, int file_size) {
        map_upload = null;
        if (name == null || hash == null)
            return;
        if (!SharedMap.isValidHash(hash)) {
            client_interface.mapUploadFailed(hash, SharedMap.ERROR_INVALID_FILE);
            return;
        }
        SharedMapStore store = SharedMapStore.getInstance();
        SharedMap existing = store.get(hash);
        // A map the server has can be played by anyone, guests included.
        if (existing != null) {
            client_interface.mapUploaded(existing);
            return;
        }
        Profile profile = getProfile();
        if (guest || profile == null) {
            client_interface.mapUploadFailed(hash, SharedMap.ERROR_NOT_ALLOWED);
        } else if (!SharedMap.isValidName(name) || !BannedWordFilter.isAllowed(name)) {
            client_interface.mapUploadFailed(hash, SharedMap.ERROR_INVALID_NAME);
        } else if (file_size <= 0 || file_size > SharedMap.MAX_FILE_SIZE) {
            client_interface.mapUploadFailed(hash, SharedMap.ERROR_TOO_LARGE);
        } else if (!store.canUpload(profile.getNick())) {
            client_interface.mapUploadFailed(hash, SharedMap.ERROR_TOO_MANY);
        } else {
            map_upload = new MapUpload(name, hash, file_size, new ByteArrayOutputStream(file_size));
            client_interface.mapUploadProgress(hash, 0);
        }
    }

    public void uploadMapChunk(int chunk_index, byte[] data) {
        MapUpload upload = map_upload;
        // Chunks of a refused or abandoned upload may still be on their way.
        if (upload == null)
            return;
        int received = upload.data().size();
        boolean last = data != null && received + data.length == upload.file_size();
        if (data == null || chunk_index != upload.nextChunk() || received + data.length > upload.file_size()
                || (data.length != SharedMap.CHUNK_SIZE && !last)) {
            map_upload = null;
            client_interface.mapUploadFailed(upload.hash(), SharedMap.ERROR_INVALID_FILE);
            return;
        }
        upload.data().write(data, 0, data.length);
        if (!last) {
            client_interface.mapUploadProgress(upload.hash(), chunk_index + 1);
            return;
        }
        map_upload = null;
        Profile profile = getProfile();
        if (profile == null) {
            client_interface.mapUploadFailed(upload.hash(), SharedMap.ERROR_NOT_ALLOWED);
            return;
        }
        try {
            SharedMap map = SharedMapStore.getInstance().add(upload.name(), profile.getNick(), upload.hash(),
                    upload.data().toByteArray());
            MatchmakingServer.getLogger().info(
                    profile.getNick() + " uploaded map \"" + map.getName() + "\" (" + map.getHash() + ", " + map.getFileSize() + " bytes)");
            client_interface.mapUploaded(map);
        } catch (SharedMapStore.InvalidMapException e) {
            MatchmakingServer.getLogger().info(getUsername() + " uploaded an invalid map: " + e.getMessage());
            client_interface.mapUploadFailed(upload.hash(), SharedMap.ERROR_INVALID_FILE);
        } catch (IOException e) {
            MatchmakingServer.getLogger().warning("Could not store a map from " + getUsername() + ": " + e);
            client_interface.mapUploadFailed(upload.hash(), SharedMap.ERROR_SERVER);
        }
    }

    public void requestMapChunk(String hash, int chunk_index) {
        if (hash == null)
            return;
        SharedMapStore store = SharedMapStore.getInstance();
        SharedMap map = store.get(hash);
        byte[] data = map != null ? store.readChunk(hash, chunk_index) : null;
        if (data == null) {
            client_interface.mapDownloadFailed(hash);
            return;
        }
        client_interface.receiveMapChunk(hash, chunk_index, SharedMap.chunkCount(map.getFileSize()), data);
    }

    public void requestMapPreview(String hash) {
        if (hash == null)
            return;
        SharedMapStore.Preview preview = SharedMapStore.getInstance().getPreview(hash);
        if (preview == null) {
            client_interface.receiveMapPreview(hash, 0, 0, 1, new byte[0]);
            return;
        }
        byte[] data = preview.gzipped_rgb();
        int total = SharedMap.chunkCount(data.length);
        for (int i = 0; i < total; i++) {
            int offset = i * SharedMap.CHUNK_SIZE;
            client_interface.receiveMapPreview(hash, preview.size(), i, total, Arrays.copyOfRange(data,
                    offset, Math.min(data.length, offset + SharedMap.CHUNK_SIZE)));
        }
    }

    public void deleteMap(String hash) {
        Profile profile = getProfile();
        if (hash == null || guest || profile == null)
            return;
        if (SharedMapStore.getInstance().delete(hash, profile.getNick()))
            MatchmakingServer.getLogger().info(profile.getNick() + " deleted map " + hash);
    }

    public void hostEditorSession(String name, int size, int terrain) {
        leaveEditorSession();
        Profile profile = getProfile();
        if (profile == null) {
            client_interface.editorSessionFailed(EditorSessionInfo.ERROR_NOT_ALLOWED);
            return;
        }
        editor_session = EditorSession.open(this, profile.getNick(), name, size, terrain);
    }

    public void joinEditorSession(int session_id) {
        leaveEditorSession();
        Profile profile = getProfile();
        EditorSession session = EditorSession.get(session_id);
        int error = profile == null ? EditorSessionInfo.ERROR_NOT_ALLOWED : session == null ? EditorSessionInfo.ERROR_NO_SUCH_SESSION : session.join(
                this, profile.getNick());
        if (error != 0) {
            client_interface.editorSessionFailed(error);
            return;
        }
        editor_session = session;
    }

    public void editorSessionReady() {
        if (editor_session != null)
            editor_session.ready(this);
    }

    public void leaveEditorSession() {
        EditorSession session = editor_session;
        editor_session = null;
        if (session != null)
            session.leave(this);
    }

    /** The session put this player out, as when nobody was left to hand them the island. */
    void editorSessionEnded(@NonNull EditorSession session) {
        if (editor_session == session)
            editor_session = null;
    }

    public void sendEditorSnapshot(String nick, int total_size, int offset, byte[] data) {
        if (editor_session != null && nick != null && data != null)
            editor_session.snapshot(this, nick, total_size, offset, data);
    }

    public void sendEditorEdit(byte[] data, boolean last) {
        if (editor_session != null && data != null)
            editor_session.edit(this, data, last);
    }

    public void sendEditorPresence(float x, float y, float z, float horiz_angle, float vert_angle, float cursor_x,
            float cursor_y, float radius, int brush) {
        if (editor_session != null)
            editor_session.presence(this, x, y, z, horiz_angle, vert_angle, cursor_x, cursor_y, radius, brush);
    }

    public void sendEditorChat(String message) {
        EditorSession session = editor_session;
        if (session == null || message == null || getProfile() == null)
            return;
        String text = message.strip();
        if (text.isEmpty() || text.length() > EditorSessionInfo.MAX_CHAT_LENGTH)
            return;
        if (guest) {
            client_interface.receivePrivateMessage("Server", "Sorry, only registered users are able to chat.");
            return;
        }
        // As in the chat rooms, the log keeps the uncensored message as moderation evidence.
        server.getChatLogger().info("[editor] " + formatChat(text));
        session.chat(this, BannedWordFilter.censorChatMessage(text));
    }
}
