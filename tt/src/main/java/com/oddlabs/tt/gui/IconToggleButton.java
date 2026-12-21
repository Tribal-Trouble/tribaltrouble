package com.oddlabs.tt.gui;

import com.oddlabs.tt.render.GUIRenderer;
import com.oddlabs.tt.render.Texture;
import com.oddlabs.tt.resource.Resources;
import com.oddlabs.tt.resource.TextureFile;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL12;

import java.util.function.Supplier;

public final class IconToggleButton extends ButtonObject {
    private static final int OFFSET = 4;
    private static final Vector4fc MARKED = new Vector4f(1.0f, 1.0f, 1.0f, 1.0f);
    private static final Vector4fc UNMARKED = new Vector4f(0.2f, 0.2f, 0.2f, 0.9f);

    private final Texture icon;
    private final int icon_size;
    private boolean marked;

    public IconToggleButton(String texture_name, int width, boolean marked, Supplier<String> tool_tip) {
        super(Skin.getSkin().getEditFont(), null, tool_tip);
        this.marked = marked;
        int height = Skin.getSkin().getHorizButtonPressed().getHeight();
        icon_size = height - 2 * OFFSET;
        icon = Resources.findResource(new TextureFile(texture_name, GL12.GL_RGBA,
                GL12.GL_LINEAR, GL12.GL_LINEAR, GL12.GL_CLAMP_TO_EDGE, GL12.GL_CLAMP_TO_EDGE));
        setDim(width, height);
    }

    public boolean isMarked() {
        return marked;
    }

    public void setMarked(boolean marked) {
        this.marked = marked;
    }

    @Override
    protected void renderGeometry(@NonNull GUIRenderer renderer) {
        var frame = marked ? Skin.getSkin().getHorizButtonPressed() : Skin.getSkin().getHorizButtonUnpressed();
        frame.render(renderer, 0, 0, getWidth(), ModeIconQuads.Mode.NORMAL);
        int icon_x = (getWidth() - icon_size) / 2;
        renderer.drawTexture(icon, icon_x, OFFSET, icon_size, icon_size, 0f, 0f, 1f, 1f, marked ? MARKED : UNMARKED);
    }
}
