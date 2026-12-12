package com.oddlabs.tt.gamemode;

import org.jspecify.annotations.NonNull;

/**
 * How computer players adapt to a game mode at one difficulty. Simulation data: every client reads the same values.
 *
 * @param chieftainJoinsAttacks  whether the chieftain may go with an attack wave
 * @param guardsChieftain        whether base defense looks for enemies around the chieftain before Quarters and Armory
 * @param chieftainRescuePercent the chieftain casts to save itself at or below this share of its maximum hit points; 0
 *                               keeps the original last-moment panic
 * @param enemyChieftainRadius   grid distance from an attack wave's target within which the wave attacks an enemy
 *                               chieftain instead; 0 never does
 */
public record AITactics(boolean chieftainJoinsAttacks, boolean guardsChieftain, int chieftainRescuePercent,
                        int enemyChieftainRadius) {
    public static final int NO_RESCUE = 0;
    public static final int NO_CHIEFTAIN_HUNT = 0;
    public static final @NonNull AITactics STANDARD = new AITactics(true, false, NO_RESCUE, NO_CHIEFTAIN_HUNT);
}
