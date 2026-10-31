package com.oddlabs.tt.net;

import com.oddlabs.net.NetworkSelector;
import com.oddlabs.router.SessionID;
import com.oddlabs.tt.animation.AnimationManager;
import com.oddlabs.tt.form.LoadCallback;
import com.oddlabs.tt.gamemode.GameModeRegistry;
import com.oddlabs.tt.gamemode.GameModeRules;
import com.oddlabs.tt.global.Settings;
import com.oddlabs.tt.gui.GUIRoot;
import com.oddlabs.tt.landscape.WorldParameters;
import com.oddlabs.tt.player.UnitInfo;
import com.oddlabs.tt.render.UIRenderer;
import com.oddlabs.tt.resource.WorldGenerator;
import com.oddlabs.tt.viewer.InGameInfo;
import com.oddlabs.tt.viewer.WorldViewer;
import org.joml.Vector4fc;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Launches a world for spectating — no game session registration, no participant tracking.
 */
final class ReplayWorldStarter implements LoadCallback {
    private final UnitInfo[] unit_infos;
    private final PlayerSlot[] player_slots;
    private final short player_slot;
    private final InGameInfo ingame_info;
    private final NetworkSelector network;
    private final WorldGenerator generator;
    private final WorldParameters world_params;
    private final @Nullable WorldInitAction initial_action;
    private final int session_id;

    ReplayWorldStarter(NetworkSelector network, int session_id, WorldGenerator generator, WorldParameters world_params,
            PlayerSlot[] player_slots, UnitInfo[] unit_infos, short player_slot,
            InGameInfo ingame_info, @Nullable WorldInitAction initial_action) {
        this.initial_action = initial_action;
        this.session_id = session_id;
        this.world_params = world_params;
        this.generator = generator;
        this.unit_infos = unit_infos;
        this.player_slots = player_slots;
        this.player_slot = player_slot;
        this.ingame_info = ingame_info;
        this.network = network;
    }

    @Override
    public @NonNull UIRenderer load(@NonNull GUIRoot gui_root) {
        AnimationManager.freezeTime();
        List<PlayerSlot> player_slot_list = new ArrayList<>();
        List<UnitInfo> unit_info_list = new ArrayList<>();
        List<Vector4fc> color_list = new ArrayList<>();
        short corrected_player_slot = -1;
        for (short i = 0; i < player_slots.length; i++) {
            if (player_slots[i].getInfo() != null) {
                if (player_slot == i)
                    corrected_player_slot = (short) player_slot_list.size();
                player_slot_list.add(player_slots[i]);
                unit_info_list.add(unit_infos[i]);
                color_list.add(Settings.getSettings().team_colours[i]);
            }
        }
        assert corrected_player_slot != -1;
        PlayerSlot[] corrected_slots = player_slot_list.toArray(new PlayerSlot[0]);
        UnitInfo[] corrected_unit_infos = unit_info_list.toArray(new UnitInfo[0]);
        Vector4fc[] colors = color_list.toArray(new Vector4fc[0]);
        WorldViewer viewer = new WorldViewer(network, gui_root, world_params, ingame_info, generator,
                corrected_slots, corrected_unit_infos, corrected_player_slot, new SessionID(session_id), colors);
        GameModeRules rules = GameModeRegistry.get(viewer.getWorld().getGameMode());
        rules.onWorldStart(viewer.getWorld());
        rules.onViewerStart(viewer);
        if (initial_action != null) initial_action.run(viewer);
        IO.println("ReplayWorldStarter complete (session_id = " + session_id + ")");
        return viewer.getRenderer();
    }
}
