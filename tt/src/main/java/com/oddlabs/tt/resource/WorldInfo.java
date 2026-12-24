package com.oddlabs.tt.resource;

import com.oddlabs.tt.landscape.IslandInfo;
import com.oddlabs.tt.landscape.LandscapeLayers;
import com.oddlabs.tt.render.Texture;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.List;

public record WorldInfo(int meters_per_world, float sea_level_meters, int texels_per_colormap, int chunks_per_colormap,
                        @NonNull Texture @Nullable [] @NonNull [] colormaps, LandscapeLayers layers,
                        @NonNull Texture detail,
                        float @NonNull [] @NonNull [] heightmap, @NonNull List<int @NonNull []> trees,
                        @NonNull List<int @NonNull []> palm_trees, @NonNull List<int[]> rocks,
                        @NonNull List<int[]> iron,
                        @NonNull List<@NonNull List<@NonNull PlantPosition>> plants,
                        boolean @NonNull [] @NonNull [] access_grid,
                        byte @NonNull [] @NonNull [] dock_grid,
                        byte @NonNull [] @NonNull [] water_grid,
                        byte @NonNull [] @NonNull [] build_grid,
                        int @NonNull [] @NonNull [] island_ids,
                        @NonNull List<IslandInfo> island_infos,
                        float @NonNull [] @NonNull [] starting_locations,
                        @NonNull BlendInfo @NonNull [] blend_infos, byte @NonNull [] @NonNull [] ground,
                        int seed) {
}
