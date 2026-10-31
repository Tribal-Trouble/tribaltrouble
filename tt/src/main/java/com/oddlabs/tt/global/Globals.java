package com.oddlabs.tt.global;

import com.oddlabs.tt.steam.SteamManager;
import org.joml.Vector3f;
import org.jspecify.annotations.NonNull;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

import java.nio.file.Path;

public final class Globals {
    public static final int DETAIL_LOW = 0;
    public static final int DETAIL_NORMAL = 1;
    public static final int DETAIL_HIGH = 2;

    public static final int SHADOWS_STATIC = 0;
    public static final int SHADOWS_DYNAMIC = 1;

    // I want the players to see the rendered Sun/Moon, which is why they'll be low in the sky.
    // But also I want the dynamic shadows to be shorter. So we have to use 2 positions.
    // A real one that's actually used for lights and shadows, and a fake one.
    public static final Vector3f FAKE_SKY_BODY_DIRECTION = new Vector3f(+0.0f, -1.0f, +0.20f).normalize();
    public static final Vector3f REAL_SKY_BODY_DIRECTION = new Vector3f(+0.0f, -1.0f, +0.99f).normalize();

    public static final int[] TEXTURE_MIP_SHIFT = new int[]{0, 0, 0};
    public static final int[] UNIT_HIGH_POLY_COUNT = new int[]{20000, 80000, 200000};
    public static final int[] LANDSCAPE_POLY_COUNT = new int[]{10000, 40000, 100000};
    public static final boolean[] INSERT_PLANTS = new boolean[]{true, true, true};

    public static final boolean SHIPS_ENABLED = true;

    public static final boolean PROTECT_CHIEF_ENABLED = false;

    public static final String GAME_NAME = "TribalTrouble";
    private static final String SETTINGS_FILE_NAME = "settings";

    private static final String SAVEGAMES_FILE_NAME = "savegames";

    private static final String PRESETS_FILE_NAME = "presets.json";

    public static @NonNull Path getSettingsFileName() {
        return steamPrefixed(SETTINGS_FILE_NAME);
    }

    public static @NonNull Path getSavegamesFileName() {
        return steamPrefixed(SAVEGAMES_FILE_NAME);
    }

    public static @NonNull Path getPresetsFileName() {
        return steamPrefixed(PRESETS_FILE_NAME);
    }

    private static @NonNull Path steamPrefixed(@NonNull String name) {
        SteamManager steam = SteamManager.getInstance();
        if (steam != null) {
            return Path.of(steam.getAccountID() + "." + name);
        }
        return Path.of(name);
    }

    // Debug flag to enable Steam auth on localhost server
    public static boolean debug_steam_auth_localhost = false;

    public static boolean run_ai = true;

    public static int gamespeed = 2;

    public static final boolean process_landscape = true;
    public static final boolean process_trees = true;
    public static boolean process_misc = true;
    public static final boolean process_shadows = true;

    public static boolean draw_status = false;
    public static boolean draw_hud = true;
    public static boolean cinematic_camera = false;
    public static final boolean draw_landscape = true;
    public static final boolean draw_trees = true;
    public static boolean draw_misc = true;
    public static boolean draw_particles = true;
    public static boolean draw_water = true;
    public static final boolean draw_sky = true;
    public static boolean draw_axes = false;
    public static boolean draw_detail = true;
    public static boolean draw_shadows = true;
    public static boolean draw_light = true;
    public static boolean draw_plants = true;
    public static boolean draw_debug_maps = false;
    public static boolean classic_lighting = true;

    public static final boolean line_mode = false;
    public static boolean clear_frame_buffer = false;
    public static boolean frustum_freeze = false;

    public static boolean slowmotion = false;

    public static boolean checksum_error_in_last_game = false;

    /**
     * Drawing of debug bounding boxes.
     */
    private static @NonNull BoundingMode bounding = BoundingMode.NONE;

    public static void switchBoundingMode() {
        bounding = bounding.next();
        IO.println("Bounding mode: " + bounding);
    }

    public static boolean isBoundsEnabled(@NonNull BoundingMode mode) {
        return bounding == mode || bounding == BoundingMode.ALL;
    }

    public static boolean debugRenderingEnabled() {
        return draw_axes || bounding != BoundingMode.NONE;
    }

    public static final int COMPRESSED_RGB_FORMAT = GL13.GL_COMPRESSED_RGB;
    public static final int COMPRESSED_RGBA_FORMAT = GL13.GL_COMPRESSED_RGBA;
    public static final int COMPRESSED_A_FORMAT = 0x8229; // GL_R8
    public static final int COMPRESSED_LUMINANCE_FORMAT = GL11.GL_RED;
    public static int LOW_DETAIL_TEXTURE_SHIFT = 1;

    public static final float LANDSCAPE_HILLS = 1f;
    public static final float LANDSCAPE_VEGETATION = 2f;
    public static final float LANDSCAPE_RESOURCES = 0f;
    public static final int LANDSCAPE_SEED = 1;

    public static final float LANDSCAPE_TEXTURE_SCALE = 1.0f / 16.0f;

    public static final int VIEW_BIT_DEPTH = 16;
    public static final float FOV = 45.0f;
    public static final float VIEW_MIN = 1.2f;
    public static final float VIEW_MAX = 9000.0f;

    public static final int NET_PORT = 21000;

    public static final int NO_MIPMAP_CUTOFF = 1000;

    public static final int STRUCTURE_SIZE = 256;
    public static final int DETAIL_SIZE = 256;
    public static final int TEXELS_PER_GRID_UNIT = 8;

    public static final float LANDSCAPE_DETAIL_REPEAT_RATE = 0.25f;
    public static final float WATER_REPEAT_RATE = 0.001f;
    public static final float WATER_DETAIL_REPEAT_RATE = 0.01f;
    public static final int LANDSCAPE_DETAIL_FADEOUT_BASE_LEVEL = 2;
    public static final float LANDSCAPE_DETAIL_FADEOUT_FACTOR = 0.75f;

    public static final int MAX_RENDERNODE_DEPTH = 5;

    public static final String SCREENSHOT_DEFAULT = "screenshot";

    public static final float TREE_ERROR_DISTANCE = 100f;

    public static final float WHEEL_SCALE = 0.01f;

    public static final int CURSOR_BLINK_TIME = 1000;

    public static final int FPS_WIDTH = 800;

    public static final int SHELL_HISTORY_SIZE = 50;
    public static final int SHELL_HISTORY_PAGE_SIZE = 10;

    // max texture size (for generated textures)
    public static final int MIN_TEXTURE_POWER = 2;
    public static final int MIN_TEXTURE_SIZE = 1 << MIN_TEXTURE_POWER;
    public static int MAX_TEXTURE_POWER;
    public static int MAX_TEXTURE_SIZE;
    // How to divide images in 2^n textures - 1 means split most memory preserving 0 means split least
    public static final float TEXTURE_WEIGHT = 0.5f;
    public static int[] TEXTURE_SIZES;
    public static byte[] TEXTURE_SPLITS;
    public static int[] BEST_SIZES;

    public static final float SEA_LEVEL = .1f;
    public static final int TEXELS_PER_CHUNK_BORDER = 4;

    public static final int BLOCK_SCROLL_AMOUNT = 20;

    public static final float ERROR_TOLERANCE = 10f;

    private Globals() {
    }
}
