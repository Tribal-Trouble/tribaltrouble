package com.oddlabs.tt.gamemode;

import com.oddlabs.matchmaking.GameMode;
import com.oddlabs.tt.gamemode.protectchief.ProtectChiefModeRules;
import com.oddlabs.tt.gamemode.standard.StandardModeRules;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Lookup from {@link GameMode} to its {@link GameModeRules}. Built-in modes register in the static initializer;
 * adding a mode means adding a put() here plus the rules class.
 */
public final class GameModeRegistry {
    private static final @NonNull Map<@NonNull GameMode, @NonNull GameModeRules> REGISTRY = new EnumMap<>(
            GameMode.class);

    static {
        REGISTRY.put(GameMode.STANDARD, new StandardModeRules());
        REGISTRY.put(GameMode.PROTECT_CHIEF, new ProtectChiefModeRules());
    }

    private GameModeRegistry() {
    }

    public static @NonNull GameModeRules get(@NonNull GameMode mode) {
        GameModeRules rules = REGISTRY.get(mode);
        if (rules == null) {
            throw new IllegalStateException("No rules registered for mode: " + mode);
        }
        return rules;
    }

    public static boolean isRegistered(@NonNull GameMode mode) {
        return REGISTRY.containsKey(mode);
    }

    /** The modes the create-game dialog offers, in declaration order. */
    public static @NonNull List<@NonNull GameMode> enabledModes() {
        List<GameMode> modes = new ArrayList<>();
        for (Map.Entry<GameMode, GameModeRules> entry : REGISTRY.entrySet()) {
            if (entry.getValue().isEnabled()) {
                modes.add(entry.getKey());
            }
        }
        return modes;
    }
}
