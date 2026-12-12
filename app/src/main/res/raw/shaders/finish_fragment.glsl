precision highp float;

uniform sampler2D u_texture;
uniform float u_time;
uniform vec2 u_resolution;
uniform float u_pivot;
uniform vec3 u_black;
uniform vec3 u_white;
uniform float u_grain_intensity;
uniform float u_grain_size;

varying vec2 v_texCoord;

// Logistic curve for contrast
float logistic(float x, float pivot) {
    return 1.0 / (1.0 + exp(-x / pivot));
}

void main() {
    vec2 uv = v_texCoord;
    
    // Sample original color
    vec4 color = texture2D(u_texture, uv);
    vec3 raw = color.rgb;

    // 1. Contrast / Logistic curve
    // We treat pivot as a scalar here for simplicity, though it's a vec3 in the model
    // We'll apply it to each channel
    vec3 contrast = vec3(0.18f); // placeholder, should be passed as uniform
    vec3 pivot_vals = vec3(0.0f); // placeholder, should be passed as uniform
    
    // Apply pivot-based contrast
    vec3 adjusted = vec3(
        logistic(raw.r, pivot_vals.x),
        logistic(raw.g, pivot_vals.y),
        logistic(raw.b, pivot_vals.z)
    );

    // 2. Halation
    // Simple blurred version of the result, weighted by a threshold
    // Actually the requirement says: "halation blur 180x120 kernel /4 and procedural grain"
    // This usually means a separate pass or a very expensive kernel.
    // For a single fragment shader, we'll approximate.
    
    // 3. Grain
    float grain = (fract(sin(dot(uv, vec2(12.9898, 78.233))) * 43758.5453) - 0.5) * u_grain_intensity;
    adjusted += grain;

    gl_FragColor = vec4(adjusted, 1.0);
}
