package com.oddlabs.tt.render.shader;

public final class SnowShader extends ShaderProgram implements FogShader {

    public interface Uniforms {
        String GRID_ORIGIN = "u_gridOrigin";
        String GRID_DIMS = "u_gridDims";
        String GRID_SPACING = "u_gridSpacing";
        String VIEWPORT_HEIGHT = "u_viewportHeight";
        String COLOR = "u_color";
        String TIME = "u_time";
        String SPEED = "u_speed";
    }

    private static final String VERTEX_SHADER = """
            #version 410 core
            """ + GLOBAL_STATE_BLOCK + """
            uniform vec3 u_gridOrigin;
            uniform ivec3 u_gridDims;
            uniform float u_gridSpacing;
            uniform float u_viewportHeight;
            uniform float u_time;
            uniform float u_speed;
            uniform float u_offsetScale;

            out float v_fogDist;

            uvec3 randomHash(uvec3 v) {
                v = v * 1664525u + 1013904223u;
                v.x += v.y * v.z;
                v.y += v.z * v.x;
                v.z += v.x * v.y;
                v ^= v >> 16u;
                v.x += v.y * v.z;
                v.y += v.z * v.x;
                v.z += v.x * v.y;
                return v;
            }

            void main() {
                int id = gl_InstanceID;
                ivec3 cell = ivec3(id % u_gridDims.x,
                                   (id / u_gridDims.x) % u_gridDims.y,
                                   id / (u_gridDims.x * u_gridDims.y));
                float falling = u_time * u_speed / u_gridSpacing;
                vec3 worldPos = u_gridOrigin + vec3(cell) * u_gridSpacing;
                worldPos.z -= fract(falling) * u_gridSpacing;
                ivec3 dropCell = ivec3(round(u_gridOrigin / u_gridSpacing)) + cell;
                dropCell.z += int(floor(falling));
                vec3 offset = vec3(randomHash(uvec3(dropCell))) * (1.0 / 4294967295.0) - 0.5;
                worldPos += offset * u_gridSpacing;
                worldPos.x += 10.0f * (sin(offset.y * falling) + cos(offset.z * falling));
                worldPos.y += 10.0f * (sin(offset.z * falling) + cos(offset.x * falling));

                vec4 viewPos = u_viewMatrix * vec4(worldPos, 1.0);
                gl_Position = u_projectionMatrix * viewPos;
                float pixels = u_projectionMatrix[1][1] * 0.25 * u_viewportHeight / gl_Position.w;
                gl_PointSize = clamp(pixels, 0.2, 2.0);
                v_fogDist = length(viewPos.xyz);
            }
            """;

    private static final String FRAGMENT_SHADER = """
            #version 410 core
            """ + GLOBAL_STATE_BLOCK + FOG_FUNCTION + """
            uniform vec4 u_color;

            in float v_fogDist;

            layout(location = 0) out vec4 out_FragColor;

            void main() {
                float fogFactor = calculateFogFactor(v_fogDist, gl_FragCoord.xy);
                out_FragColor = vec4(u_color.rgb * u_sceneTint, u_color.a * fogFactor);
            }
            """;

    public SnowShader() {
        super(VERTEX_SHADER, FRAGMENT_SHADER);
        link();
    }
}
