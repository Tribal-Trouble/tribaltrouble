package com.oddlabs.tt.gamemode.standard;

import com.oddlabs.matchmaking.GameModeOption;
import com.oddlabs.matchmaking.GameModeOptions;
import com.oddlabs.matchmaking.StandardOptions;
import com.oddlabs.tt.gamemode.AITactics;
import com.oddlabs.tt.gamemode.GameModeRules;
import com.oddlabs.tt.gamemode.LastTeamStanding;
import com.oddlabs.tt.gamemode.WinCondition;
import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.player.Player;
import com.oddlabs.tt.player.UnitInfo;
import com.oddlabs.tt.viewer.WorldViewer;
import org.jspecify.annotations.NonNull;

import java.util.List;

public final class StandardModeRules implements GameModeRules {
    public static final @NonNull String OPTION_RATED = "rated";

    // i18n key from TerrainMenu.properties (existing rated_game / rated_game_tip translations in all 5 locales)
    private static final @NonNull List<@NonNull GameModeOption> OPTIONS = List.of(
            new GameModeOption(OPTION_RATED, GameModeOption.Type.BOOL, Boolean.FALSE, "rated_game"));
    private static final @NonNull List<@NonNull WinCondition> WIN_CONDITIONS = List.of(new LastTeamStanding());

    @Override
    public @NonNull List<@NonNull GameModeOption> getOptions() {
        return OPTIONS;
    }

    @Override
    public boolean isPlayerAlive(@NonNull Player player) {
        int units = player.getUnitCountContainer().getNumSupplies();
        return units > 0 || player.hasActiveChieftain() || player.getQuarters() != null;
    }

    @Override
    public void onWorldStart(@NonNull World world) {
        // Standard mode is the original game. Nothing extra to set up.
    }

    @Override
    public void onViewerStart(@NonNull WorldViewer viewer) {
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public @NonNull String getTitleKey() {
        return "standard_title";
    }

    @Override
    public @NonNull GameModeOptions defaultOptions() {
        return StandardOptions.defaults();
    }

    @Override
    public boolean allowsRated() {
        return true;
    }

    @Override
    public @NonNull UnitInfo startingUnits(@NonNull UnitInfo standard) {
        return standard;
    }

    @Override
    public @NonNull List<@NonNull WinCondition> getWinConditions() {
        return WIN_CONDITIONS;
    }

    @Override
    public @NonNull String getEliminationMessageKey() {
        return "defeat_message";
    }

    @Override
    public @NonNull AITactics getAITactics(int difficulty) {
        return AITactics.STANDARD;
    }
}
