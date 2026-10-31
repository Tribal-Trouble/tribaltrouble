package com.oddlabs.tt.gamemode.protectchief;

import com.oddlabs.tt.animation.Animated;
import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.player.Player;
import org.jspecify.annotations.NonNull;

/** Heals each player's chieftain once it has gone {@link #HEAL_DELAY_SECONDS} without losing hit points. */
final class ChiefHealing implements Animated {
    private static final float HEAL_DELAY_SECONDS = 15f;
    private static final float HEAL_PER_SECOND = 1f;

    private final Player @NonNull [] players;
    private final int @NonNull [] last_hit_points;
    private final float @NonNull [] seconds_unhurt;
    private final float @NonNull [] heal_carry;

    ChiefHealing(@NonNull World world) {
        players = world.getPlayers();
        last_hit_points = new int[players.length];
        seconds_unhurt = new float[players.length];
        heal_carry = new float[players.length];
    }

    @Override
    public void animate(float t) {
        for (int i = 0; i < players.length; i++) {
            Unit chieftain = players[i].getChieftain();
            if (chieftain == null || chieftain.isDead()) {
                continue;
            }
            if (chieftain.getHitPoints() < last_hit_points[i]) {
                seconds_unhurt[i] = 0f;
                heal_carry[i] = 0f;
            } else if (seconds_unhurt[i] < HEAL_DELAY_SECONDS) {
                seconds_unhurt[i] = Math.min(seconds_unhurt[i] + t, HEAL_DELAY_SECONDS);
            } else {
                heal_carry[i] += HEAL_PER_SECOND * t;
                int heal = (int) heal_carry[i];
                if (heal > 0) {
                    chieftain.heal(heal);
                    heal_carry[i] -= heal;
                }
            }
            last_hit_points[i] = chieftain.getHitPoints();
        }
    }
}
