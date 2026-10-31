package com.oddlabs.tt.gamemode;

import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.player.Player;
import org.jspecify.annotations.NonNull;

import java.util.OptionalInt;
import java.util.function.Predicate;

/**
 * Ends the game by naming the winning team. Reads simulation state only, so every client reaches the same result.
 */
@FunctionalInterface
public interface WinCondition {
    /**
     * @param in_game whether a player still counts: the mode's elimination rule and still connected
     * @return the winning team, or empty while the game goes on
     */
    @NonNull
    OptionalInt winningTeam(@NonNull World world, @NonNull Predicate<@NonNull Player> in_game);
}
