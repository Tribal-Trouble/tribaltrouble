package com.oddlabs.tt.render;

import com.oddlabs.tt.camera.CameraState;
import com.oddlabs.tt.landscape.WeatherConditions;
import com.oddlabs.tt.render.shader.RainShader;
import com.oddlabs.tt.render.state.BlendMode;
import com.oddlabs.tt.render.state.DepthMode;
import com.oddlabs.tt.render.state.RenderContext;
import com.oddlabs.tt.vbo.VertexArray;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.NonNull;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL32;

public final class RainRenderer implements AutoCloseable {
    private static final float GRID_SPACING = 5f;
    private static final float MAX_DIST = 60f;
    private static final float FALL_SPEED = 12f;
    private static final float RED = 0.7f;
    private static final float GREEN = 0.75f;
    private static final float BLUE = 0.85f;
    private static final float ALPHA = 0.3f;

    private final @NonNull RainShader shader = new RainShader();
    private final VertexArray vao = new VertexArray();

    private final Matrix4f inverseProj = new Matrix4f();
    private final Vector3f min = new Vector3f();
    private final Vector3f max = new Vector3f();

    public void render(@NonNull RenderContext context, @NonNull CameraState camera,
            @NonNull WeatherConditions weather, float time) {
        if (weather.getPrecip() != WeatherConditions.Precip.RAIN || context.isReflectionPass()
                || camera.inNoDetailMode()) {
            return;
        }

        computeFrustumBounds(camera);

        float spacing = GRID_SPACING;
        int dimX = cellCount(min.x, max.x, spacing);
        int dimY = cellCount(min.y, max.y, spacing);
        int dimZ = cellCount(min.z, max.z, spacing);
        int count = dimX * dimY * dimZ;

        try (var _ = shader.use(); var _ = context.withBlendMode(BlendMode.ALPHA); var _ = context.withDepthMode(
                DepthMode.READ_ONLY)) {
            shader.setUniform(RainShader.Uniforms.GRID_ORIGIN, snapDown(min.x, spacing), snapDown(min.y, spacing),
                    snapDown(min.z, spacing));
            GL20.glUniform3i(shader.getUniformLocation(RainShader.Uniforms.GRID_DIMS), dimX, dimY, dimZ);
            shader.setUniform(RainShader.Uniforms.GRID_SPACING, spacing);
            shader.setUniform(RainShader.Uniforms.VIEWPORT_HEIGHT, (float) camera.getHeight());
            shader.setUniform(RainShader.Uniforms.COLOR, RED, GREEN, BLUE, ALPHA);
            shader.setUniform(RainShader.Uniforms.TIME, time);
            shader.setUniform(RainShader.Uniforms.SPEED, FALL_SPEED);

            GL11.glEnable(GL32.GL_PROGRAM_POINT_SIZE);
            vao.bind();
            GL31.glDrawArraysInstanced(GL11.GL_LINES, 0, 2, (int) count);
            vao.unbind();
            GL11.glDisable(GL32.GL_PROGRAM_POINT_SIZE);
        }
    }

    private void computeFrustumBounds(@NonNull CameraState camera) {
        camera.getProjectionModelView().invert(inverseProj);
        min.set(Float.POSITIVE_INFINITY);
        max.set(Float.NEGATIVE_INFINITY);

        Vector3f near = new Vector3f();
        Vector3f far = new Vector3f();
        inverseProj.transformProject(0.0f, 0.0f, -1.0f, near);
        inverseProj.transformProject(0.0f, 0.0f, +1.0f, far);
        far.sub(near);
        float centerLength = far.length();
        float farZ = +1.0f;
        if (centerLength > MAX_DIST) {
            far.mul(MAX_DIST / centerLength).add(near);
            Vector3f tmp = new Vector3f();
            farZ = camera.getProjectionModelView().transformProject(far, tmp).z;
        }

        processCorner(-1.0f, -1.0f, -1.0f);
        processCorner(+1.0f, -1.0f, -1.0f);
        processCorner(+1.0f, +1.0f, -1.0f);
        processCorner(-1.0f, +1.0f, -1.0f);
        processCorner(+1.0f, +1.0f, farZ);
        processCorner(-1.0f, +1.0f, farZ);
        processCorner(+1.0f, -1.0f, farZ);
        processCorner(-1.0f, -1.0f, farZ);
    }

    private void processCorner(float x, float y, float z) {
        Vector3f tmp = new Vector3f();
        inverseProj.transformProject(x, y, z, tmp);
        min.min(tmp);
        max.max(tmp);
    }

    private static float snapDown(float value, float spacing) {
        return (float) Math.floor(value / spacing) * spacing;
    }

    private static int cellCount(float lo, float hi, float spacing) {
        return (int) Math.floor((hi - snapDown(lo, spacing)) / spacing) + 1;
    }

    @Override
    public void close() {
        vao.close();
        shader.close();
    }
}
