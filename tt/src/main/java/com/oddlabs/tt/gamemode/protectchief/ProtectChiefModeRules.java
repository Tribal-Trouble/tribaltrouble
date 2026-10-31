package com.oddlabs.tt.gamemode.protectchief;

import com.oddlabs.matchmaking.GameModeOption;
import com.oddlabs.matchmaking.GameModeOptions;
import com.oddlabs.matchmaking.ProtectChiefOptions;
import com.oddlabs.tt.gamemode.GameModeRules;
import com.oddlabs.tt.gamemode.LastTeamStanding;
import com.oddlabs.tt.gamemode.WinCondition;
import com.oddlabs.tt.global.Globals;
import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.model.RacesResources;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.player.Player;
import com.oddlabs.tt.player.UnitInfo;
import com.oddlabs.tt.viewer.WorldViewer;
import org.jspecify.annotations.NonNull;

import java.util.List;

/**
 * Protect the Chief: every player starts with a chieftain and is in the game only while it lives. The chieftain cannot
 * be rebuilt, so losing it is final whatever units or buildings remain.
 */
public final class ProtectChiefModeRules implements GameModeRules {
    // Both races get the Viking chieftain's hit points, so neither tribe is easier to knock out.
    private static final int CHIEFTAIN_HIT_POINTS = RacesResources.VIKING_CHIEFTAIN_HIT_POINTS;
    private static final @NonNull List<@NonNull WinCondition> WIN_CONDITIONS = List.of(new LastTeamStanding());

    @Override
    public @NonNull List<@NonNull GameModeOption> getOptions() {
        return List.of();
    }

    @Override
    public boolean isPlayerAlive(@NonNull Player player) {
        return player.hasActiveChieftain();
    }

    @Override
    public void onWorldStart(@NonNull World world) {
        for (Player player : world.getPlayers()) {
            player.enableChieftains(false);
            Unit chieftain = player.getChieftain();
            if (chieftain != null) {
                chieftain.setMaxHitPoints(CHIEFTAIN_HIT_POINTS);
            }
        }
        world.getAnimationManagerGameTime().registerAnimation(new ChiefHealing(world));
    }

    @Override
    public void onViewerStart(@NonNull WorldViewer viewer) {
    }

    @Override
    public boolean isEnabled() {
        return Globals.PROTECT_CHIEF_ENABLED;
    }

    @Override
    public @NonNull String getTitleKey() {
        return "protect_chief_title";
    }

    @Override
    public @NonNull GameModeOptions defaultOptions() {
        return ProtectChiefOptions.defaults();
    }

    @Override
    public boolean allowsRated() {
        return false;
    }

    @Override
    public @NonNull UnitInfo startingUnits(@NonNull UnitInfo standard) {
        return new UnitInfo(standard.hasQuarters(), standard.hasArmory(), standard.numTowers(), true,
                standard.numPeons(), standard.numRockWarriors(), standard.numIronWarriors(),
                standard.numRubberWarriors());
    }

    @Override
    public @NonNull List<@NonNull WinCondition> getWinConditions() {
        return WIN_CONDITIONS;
    }

    @Override
    public @NonNull String getEliminationMessageKey() {
        return "chief_fallen";
    }
}
