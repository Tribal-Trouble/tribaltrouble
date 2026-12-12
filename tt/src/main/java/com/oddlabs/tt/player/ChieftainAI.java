package com.oddlabs.tt.player;

import com.oddlabs.tt.model.Unit;
import org.jspecify.annotations.NonNull;

import java.util.Arrays;

public abstract class ChieftainAI {
    /** Hit points at or below which the chieftain casts to save itself in the original game. */
    public static final int PANIC_HIT_POINTS = 2;

    public abstract void decide(Unit chieftain, int panic_hit_points);

    protected final int numEnemyUnits(@NonNull Player owner) {
        Player[] players = owner.getWorld().getPlayers();
        int count = Arrays.stream(players).filter(owner::isEnemy).mapToInt(p -> p.getUnits().size()).sum();
        return count;
    }
}
