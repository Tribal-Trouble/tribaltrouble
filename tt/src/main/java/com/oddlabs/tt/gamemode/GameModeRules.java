package com.oddlabs.tt.gamemode;

import com.oddlabs.matchmaking.GameModeOption;
import com.oddlabs.matchmaking.GameModeOptions;
import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.player.Player;
import com.oddlabs.tt.player.UnitInfo;
import com.oddlabs.tt.viewer.WorldViewer;
import org.jspecify.annotations.NonNull;

import java.util.List;

/**
 * Per-mode rule bundle. Each mode supplies one stateless implementation; per-game state lives in the simulation
 * systems {@link #onWorldStart} registers. Add a method here when a new rule needs to vary by mode; each mode's
 * implementation provides it.
 * <p>
 * {@link #startingUnits}, {@link #onWorldStart}, {@link #isPlayerAlive} and {@link #getWinConditions} are simulation
 * code: they run identically on every client, in replays and for spectators, and follow the determinism rules.
 */
public interface GameModeRules {
    @NonNull
    List<@NonNull GameModeOption> getOptions();

    /**
     * Is this player still in the game? Standard mode: has units OR an active chieftain OR a Quarters.
     */
    boolean isPlayerAlive(@NonNull Player player);

    /**
     * Called once after the starting units exist and before the first tick. Registers the mode's simulation systems on
     * the world's game-time animation manager.
     */
    void onWorldStart(@NonNull World world);

    /** Called once after {@link #onWorldStart} on clients that show the game, for HUD and other presentation. */
    void onViewerStart(@NonNull WorldViewer viewer);

    /** Whether the create-game dialog offers this mode. */
    boolean isEnabled();

    /** Key of the mode's name in {@code ModeAndPresetsPanel.properties}. */
    @NonNull
    String getTitleKey();

    @NonNull
    GameModeOptions defaultOptions();

    boolean allowsRated();

    /** The army a player starts with, given the one Standard would give. */
    @NonNull
    UnitInfo startingUnits(@NonNull UnitInfo standard);

    /** Checked in order; the first to name a winning team ends the game. */
    @NonNull
    List<@NonNull WinCondition> getWinConditions();

    /** Key in {@code GameOverTrigger.properties} announcing that player {0} is out. */
    @NonNull
    String getEliminationMessageKey();

    /** How computer players adapt to this mode at one of the {@code AdvancedAI} difficulties. Simulation data. */
    @NonNull
    AITactics getAITactics(int difficulty);
}
