package com.oddlabs.matchserver.discord.commands;

import com.oddlabs.matchserver.Client;
import com.oddlabs.matchserver.MatchmakingServer;

import discord4j.core.event.domain.interaction.ChatInputInteractionEvent;
import discord4j.core.object.command.ApplicationCommandOption;
import discord4j.discordjson.json.ApplicationCommandOptionData;
import discord4j.discordjson.json.ApplicationCommandRequest;

import reactor.core.publisher.Mono;

public class AnnounceCommand extends DiscordCommand {

    // Same limit as the chat line in the game
    private static final int MAX_MESSAGE_LENGTH = 256;

    private String command_name = "announce";
    private String command_description = "Sends a server announcement to every online player. Mod role required.";
    private String command_option_message = "message";

    @Override
    public String getCommandName() {
        return command_name;
    }

    @Override
    public Mono<Void> executeCommand(ChatInputInteractionEvent event) {
        String message = getStringOption(event, command_option_message);
        if (message == null || message.isBlank())
            return event.reply("Unable to retrieve message to announce.").withEphemeral(true);
        int num_players = Client.getActiveClients().size();
        if (num_players == 0)
            return event.reply("No players are online, nothing was sent.").withEphemeral(true);

        String moderator = event.getInteraction().getUser().getUsername();
        MatchmakingServer.queueAnnouncement(message.strip());
        MatchmakingServer.getLogger().info("Announcement by Discord moderator " + moderator + ": " + message.strip());
        return event.reply(
                "Announcement sent to " + num_players + " online player(s): " + message.strip()).withEphemeral(
                        true);
    }

    @Override
    public ApplicationCommandRequest getCommand() {
        // spotless:off
        ApplicationCommandOptionData message_option = ApplicationCommandOptionData.builder()
                .name(command_option_message)
                .description("The text shown to players in the lobby and in games")
                .type(ApplicationCommandOption.Type.STRING.getValue())
                .required(true)
                .maxLength(MAX_MESSAGE_LENGTH)
                .build();
        return ApplicationCommandRequest.builder()
                .name(command_name)
                .description(command_description)
                .defaultMemberPermissions(BAN_MEMBERS_PERMISSION)
                .addOption(message_option)
                .build();
        // spotless:on
    }
}
