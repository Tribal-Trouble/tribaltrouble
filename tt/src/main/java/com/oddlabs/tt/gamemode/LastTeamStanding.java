package com.oddlabs.tt.gamemode;

import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.player.Player;
import com.oddlabs.tt.player.PlayerInfo;
import org.jspecify.annotations.NonNull;

import java.util.OptionalInt;
import java.util.function.Predicate;

/** The team wins once every player still in the game is on it. Neutral players never win and never block a win. */
public final class LastTeamStanding implements WinCondition {
    private static final int NO_TEAM = PlayerInfo.TEAM_NEUTRAL;

    @Override
    public @NonNull OptionalInt winningTeam(@NonNull World world, @NonNull Predicate<@NonNull Player> in_game) {
        int remaining = NO_TEAM;
        for (Player player : world.getPlayers()) {
            int team = player.getPlayerInfo().getTeam();
            if (team == PlayerInfo.TEAM_NEUTRAL || !in_game.test(player)) {
                continue;
            }
            if (remaining != NO_TEAM && remaining != team) {
                return OptionalInt.empty();
            }
            remaining = team;
        }
        return remaining == NO_TEAM ? OptionalInt.empty() : OptionalInt.of(remaining);
    }
}
