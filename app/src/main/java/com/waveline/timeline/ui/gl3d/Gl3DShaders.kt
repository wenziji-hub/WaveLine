package com.waveline.timeline.ui.gl3d

/**
 * Genuine OpenGL ES 3.0 (`#version 300 es`) VisionOS Optical Crystal GLSL Shaders.
 * Shared verbatim by BOTH Android `GLES30` AND our WebGL2 visual verification harness so every
 * preview PNG is rendered pixel-for-pixel by the exact same GPU shaders!
 */
object Gl3DShaders {

    // -------------------------------------------------------------------------
    // 1. FULLSCREEN STUDIO ATMOSPHERIC BACKDROP (VisionOS Luminous Space)
    // -------------------------------------------------------------------------
    const val BACKGROUND_VERTEX = """#version 300 es
precision highp float;
out vec2 vUv;
void main() {
    // Fullscreen triangle via gl_VertexID (0, 1, 2) -> zero VBO needed!
    vec2 pos = vec2((gl_VertexID == 1) ? 3.0 : -1.0, (gl_VertexID == 2) ? 3.0 : -1.0);
    vUv = pos * 0.5 + 0.5;
    gl_Position = vec4(pos, 0.9999, 1.0);
}
"""

    const val BACKGROUND_FRAGMENT = """#version 300 es
precision highp float;
in vec2 vUv;
uniform float uIsDark;
out vec4 fragColor;

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

void main() {
    float y = clamp(vUv.y, 0.0, 1.0);
    vec3 darkTop = vec3(0.035, 0.068, 0.135);
    vec3 darkMid = vec3(0.068, 0.125, 0.228);
    vec3 darkBot = vec3(0.024, 0.044, 0.088);

    vec3 lightTop = vec3(0.895, 0.938, 0.985);
    vec3 lightMid = vec3(0.962, 0.980, 1.000);
    vec3 lightBot = vec3(0.862, 0.912, 0.968);

    vec3 topC = mix(lightTop, darkTop, uIsDark);
    vec3 midC = mix(lightMid, darkMid, uIsDark);
    vec3 botC = mix(lightBot, darkBot, uIsDark);

    vec3 col = y > 0.48
        ? mix(midC, topC, smoothstep(0.48, 1.0, y))
        : mix(botC, midC, smoothstep(0.0, 0.48, y));

    // Soft overhead architectural studio softbox glow + subtle cool depth bloom
    vec2 d1 = (vUv - vec2(0.28, 0.84)) * vec2(1.0, 1.55);
    float glow1 = exp(-dot(d1, d1) * 2.6);
    vec2 d2 = (vUv - vec2(0.76, 0.26)) * vec2(1.0, 1.45);
    float glow2 = exp(-dot(d2, d2) * 3.1);

    col += mix(vec3(0.18, 0.28, 0.44), vec3(0.10, 0.24, 0.42), uIsDark) * glow1 * mix(0.14, 0.42, uIsDark);
    col += mix(vec3(0.22, 0.18, 0.40), vec3(0.16, 0.12, 0.34), uIsDark) * glow2 * mix(0.08, 0.26, uIsDark);

    // Subtle anti-banding dither for silky smooth OLED gradients
    float dither = (hash12(gl_FragCoord.xy) - 0.5) / 255.0;
    fragColor = vec4(col + dither, 1.0);
}
"""

    // -------------------------------------------------------------------------
    // 2. 1024x1024 SHADOW MAP DEPTH PASS
    // -------------------------------------------------------------------------
    const val SHADOW_VERTEX = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPosition;
uniform mat4 uLightViewProj;
void main() {
    gl_Position = uLightViewProj * vec4(aPosition, 1.0);
}
"""

    const val SHADOW_FRAGMENT = """#version 300 es
precision highp float;
void main() {
    // Depth written automatically to GL_DEPTH_COMPONENT24 attachment
}
"""

    // -------------------------------------------------------------------------
    // 3. VISIONOS HIGH-CLARITY CRYSTAL & PBR STAGE SHADER
    // -------------------------------------------------------------------------
    const val CRYSTAL_STAGE_VERTEX = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPosition;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;
layout(location = 3) in vec3 aColor;

uniform mat4 uViewProj;
uniform mat4 uLightViewProj;

out vec3 vWorldPos;
out vec3 vNormal;
out vec2 vUv;
out vec3 vColor;
out vec4 vLightSpacePos;

void main() {
    vWorldPos = aPosition;
    vNormal = normalize(aNormal);
    vUv = aUv;
    vColor = aColor;
    vLightSpacePos = uLightViewProj * vec4(aPosition, 1.0);
    gl_Position = uViewProj * vec4(aPosition, 1.0);
}
"""

    const val CRYSTAL_STAGE_FRAGMENT = """#version 300 es
precision highp float;

in vec3 vWorldPos;
in vec3 vNormal;
in vec2 vUv;
in vec3 vColor;
in vec4 vLightSpacePos;

uniform vec3 uCameraPos;
uniform vec3 uLightDir;
uniform float uIsDark;
uniform float uTime;
uniform int uMaterialType;   // 0=BeveledSlab, 1=CrystalRiver, 2=HeroCrystalArch, 3=BypassCrystalArc, 4=MetalCollarStem, 5=CrystalGem
uniform float uPassAlphaMul; // 1.0 normal, <1.0 back-face glass pass
uniform float uShadowEnabled;
uniform sampler2D uShadowMap;

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

// Smooth 9-tap PCF soft shadow sampler (100% compatible across Android GLES30 & WebGL2!)
float computeShadowPCF(vec4 lightSpacePos, vec3 N, vec3 L) {
    if (uShadowEnabled < 0.5) return 0.0;
    vec3 proj = lightSpacePos.xyz / max(lightSpacePos.w, 0.0001);
    proj = proj * 0.5 + 0.5;
    if (proj.x < 0.01 || proj.x > 0.99 || proj.y < 0.01 || proj.y > 0.99 || proj.z > 0.995) {
        return 0.0;
    }
    float ndotl = max(dot(N, L), 0.0);
    float bias = max(0.0032 * (1.0 - ndotl), 0.0010);
    vec2 texel = vec2(1.0 / 1024.0);
    float shadow = 0.0;
    // Soft multi-radius PCF kernel for dreamy studio softbox penumbra
    for (int x = -1; x <= 1; x++) {
        for (int y = -1; y <= 1; y++) {
            float d = texture(uShadowMap, proj.xy + vec2(float(x), float(y)) * texel * 1.85).r;
            shadow += (proj.z - bias > d) ? 1.0 : 0.0;
        }
    }
    return shadow / 9.0;
}

// GGX Microfacet Specular Distribution (physically grounded glossy/frosted crystal highlights!)
float ggxSpec(vec3 N, vec3 V, vec3 L, float roughness) {
    vec3 H = normalize(L + V);
    float NdotH = max(dot(N, H), 0.0);
    float a = roughness * roughness;
    float a2 = a * a;
    float denom = (NdotH * NdotH * (a2 - 1.0) + 1.0);
    float D = a2 / max(3.14159265 * denom * denom, 0.0001);
    float NdotV = max(dot(N, V), 0.001);
    float NdotL = max(dot(N, L), 0.001);
    float k = (roughness + 1.0);
    k = (k * k) * 0.125;
    float G = (NdotV / (NdotV * (1.0 - k) + k)) * (NdotL / (NdotL * (1.0 - k) + k));
    return (D * G) / max(4.0 * NdotV * NdotL, 0.001) * NdotL;
}

// Procedural VisionOS Studio Softbox Environment Map -> paints lustrous continuous glass reflections!
vec3 sampleStudioEnv(vec3 R, float isDark) {
    float up = clamp(R.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 skyLow = mix(vec3(0.76, 0.85, 0.96), vec3(0.08, 0.15, 0.28), isDark);
    vec3 skyHigh = mix(vec3(0.98, 0.99, 1.00), vec3(0.26, 0.44, 0.68), isDark);
    vec3 env = mix(skyLow, skyHigh, smoothstep(0.15, 0.95, up));

    // Overhead main architectural softbox strip (creates genuine Blender/VisionOS curved glass reflections!)
    float strip1 = smoothstep(0.58, 0.92, dot(normalize(R), normalize(vec3(-0.42, 0.86, -0.28))));
    // Secondary cool cyan-lavender accent softbox on opposite studio flank
    float strip2 = smoothstep(0.64, 0.95, dot(normalize(R), normalize(vec3(0.74, 0.52, 0.42))));
    // Subtle horizon rim reflection band
    float horizon = exp(-abs(R.y - 0.10) * 14.0);

    env += vec3(1.00, 0.99, 0.98) * strip1 * mix(0.62, 0.96, isDark);
    env += vec3(0.56, 0.88, 1.00) * strip2 * mix(0.32, 0.58, isDark);
    env += vec3(0.68, 0.86, 1.00) * horizon * mix(0.16, 0.28, isDark);
    return env;
}

void main() {
    vec3 N = normalize(vNormal);
    if (!gl_FrontFacing) {
        N = -N;
    }
    vec3 V = normalize(uCameraPos - vWorldPos);
    vec3 L1 = normalize(uLightDir);
    vec3 L2 = normalize(vec3(0.68, 0.54, 0.49)); // Cool right-side rim studio fill

    float NdotV = max(dot(N, V), 0.001);
    float NdotL1 = max(dot(N, L1), 0.0);
    float NdotL2 = max(dot(N, L2), 0.0);
    float fresnel = pow(1.0 - NdotV, 3.0);
    vec3 R = reflect(-V, N);
    vec3 envRefl = sampleStudioEnv(R, uIsDark);

    // Subtle procedural frosted-glass micro-grain (gives tactile VisionOS glass surface, NEVER dead flat!)
    float grain = (hash21(floor(vWorldPos.xz * 1.4)) - 0.5) * 0.025;

    if (uMaterialType == 0) {
        // === 0: VisionOS Translucent Beveled Optical Glass Day Terrace Slab ===
        float shadow = computeShadowPCF(vLightSpacePos, N, L1);
        float isBevel = smoothstep(0.15, 0.55, abs(N.x) + abs(N.z)) * smoothstep(0.12, 0.88, N.y);

        vec3 base = vColor + grain * 0.30;
        vec3 hemiAmbient = mix(
            mix(vec3(0.64, 0.72, 0.82), vec3(0.12, 0.19, 0.32), uIsDark),
            mix(vec3(0.88, 0.92, 0.97), vec3(0.28, 0.42, 0.62), uIsDark),
            N.y * 0.5 + 0.5
        );

        vec3 diff = base * (hemiAmbient * mix(0.76, 0.78, uIsDark) + vec3(0.95, 0.97, 1.0) * NdotL1 * (1.0 - shadow * 0.65) * mix(0.28, 0.54, uIsDark) + vec3(0.62, 0.82, 1.0) * NdotL2 * mix(0.12, 0.22, uIsDark));
        float spec = ggxSpec(N, V, L1, 0.22) * (1.0 - shadow * 0.78) * mix(0.26, 0.48, uIsDark) + ggxSpec(N, V, L2, 0.30) * 0.20;

        // Crisp VisionOS optical glass chamfer catchlight along 45° beveled terrace perimeter!
        vec3 bevelGlow = mix(vec3(0.96, 0.99, 1.00), vec3(0.66, 0.90, 1.00), uIsDark) * (isBevel * (0.45 + 0.48 * NdotL1));
        vec3 col = mix(diff, envRefl, mix(0.10, 0.16, uIsDark) + 0.32 * fresnel) + vec3(spec) + bevelGlow;

        // Clean cool slate-blue studio shadow darkening (clamp before multiply -> ZERO cyan highlight clipping in Light mode!)
        col = min(col, vec3(0.96));
        vec3 shadowTint = mix(vec3(0.74, 0.79, 0.87), vec3(0.26, 0.34, 0.48), uIsDark);
        col *= mix(vec3(1.0), shadowTint, shadow * mix(0.42, 0.66, uIsDark));

        float alpha = mix(0.88, 0.74, uIsDark) + 0.20 * fresnel + 0.14 * isBevel;
        fragColor = vec4(col, clamp(alpha, 0.0, 0.97));
        return;
    }

    if (uMaterialType == 1) {
        // === 1: Luminous Translucent Liquid-Crystal Time-River ===
        float shadow = computeShadowPCF(vLightSpacePos, N, L1);
        float causticWave = 0.5 + 0.5 * sin(vWorldPos.z * 0.055 - uTime * 2.1 + sin(vWorldPos.x * 0.14) * 1.4);
        float spec1 = ggxSpec(N, V, L1, 0.11) * (1.0 - shadow * 0.65) * 0.85;
        float spec2 = ggxSpec(N, V, L2, 0.20) * 0.35;

        vec3 innerGlow = vColor * (0.72 + 0.24 * causticWave) * mix(0.92, 1.15, uIsDark);
        vec3 col = mix(innerGlow, envRefl, 0.24 + 0.48 * fresnel) + vec3(0.94, 0.98, 1.0) * (spec1 + spec2);
        // Subtle shadow from overhead arches & bouncing droplet right across the glass river!
        col *= mix(1.0, mix(0.76, 0.54, uIsDark), shadow * 0.65);

        float alpha = mix(0.76, 0.70, uIsDark) + 0.24 * fresnel;
        fragColor = vec4(col, clamp(alpha, 0.0, 0.95));
        return;
    }

    if (uMaterialType == 2 || uMaterialType == 3) {
        // === 2 & 3: HERO VisionOS HIGH-CLARITY OPTICAL CRYSTAL CYLINDRICAL ARCHES & FLANK BYPASS ===
        bool isBypass = (uMaterialType == 3);
        float fresnelGlass = pow(1.0 - NdotV, isBypass ? 2.1 : 2.2);
        float rimSharp = pow(1.0 - NdotV, 4.4);

        // Dual GGX reflections: sharp clearcoat glass highlight + broad silky optical refraction scatter
        float specSharp = ggxSpec(N, V, L1, 0.07) * 1.55 + ggxSpec(N, V, L2, 0.11) * 0.68;
        float specSilk = ggxSpec(N, V, L1, 0.28) * 0.52;

        // Subtle VisionOS prismatic chromatic dispersion at grazing edges (iridescent crystal edge shimmer!)
        vec3 prismEdge = mix(vec3(0.64, 0.98, 1.00), vec3(0.90, 0.76, 1.00), clamp(N.y * 0.5 + 0.5, 0.0, 1.0));
        vec3 crystalTint = mix(vColor, mix(vColor, vec3(1.0), 0.36), fresnelGlass);

        // Luminous backlit glass core + studio softbox environment reflection + crisp white clearcoat + prismatic rim!
        vec3 coreLit = crystalTint * (0.72 + 0.54 * NdotL1 + 0.32 * NdotL2);
        vec3 col = mix(coreLit, envRefl * mix(vec3(1.0), crystalTint + vec3(0.38), 0.58), 0.34 + 0.52 * fresnelGlass);
        col += prismEdge * rimSharp * mix(0.42, 0.88, uIsDark);
        col += vec3(1.0, 0.99, 0.98) * specSharp + crystalTint * specSilk;

        // High-clarity optical glass transmission: center genuinely see-through, curved rims bright & crisp!
        float baseAlpha = isBypass ? mix(0.28, 0.30, uIsDark) : mix(0.34, 0.36, uIsDark);
        float edgeAlpha = isBypass ? 0.56 : 0.64;
        float alpha = (baseAlpha + edgeAlpha * fresnelGlass + clamp(specSharp * 0.45, 0.0, 0.32)) * uPassAlphaMul;
        fragColor = vec4(col, clamp(alpha, 0.0, 0.96));
        return;
    }

    if (uMaterialType == 4) {
        // === 4: Brushed Platinum-Crystal Stems & Turned Pier Socket Collars ===
        float shadow = computeShadowPCF(vLightSpacePos, N, L1);
        float spec = ggxSpec(N, V, L1, 0.18) * 1.15 + ggxSpec(N, V, L2, 0.24) * 0.45;
        vec3 col = vColor * (0.48 + 0.56 * NdotL1 * (1.0 - shadow * 0.4) + 0.24 * NdotL2);
        col = mix(col, envRefl, 0.38 + 0.42 * fresnel) + vec3(1.0) * spec;
        fragColor = vec4(col, 0.94);
        return;
    }

    // === 5: Sculpted 3D Crystal Emerald Pearls, Sharp Faceted Ruby Diamonds & Bouncing Aqua Droplet ===
    float fresnelGem = pow(1.0 - NdotV, 2.4);
    float specGem1 = ggxSpec(N, V, L1, 0.055) * 1.85;
    float specGem2 = ggxSpec(N, V, L2, 0.11) * 0.72;
    // Subsurface inner jewel luminosity (brightens center slightly like real backlit crystal/water droplet!)
    float innerRefract = pow(NdotV, 1.8) * 0.36;
    vec3 gemBody = vColor * (0.46 + 0.68 * NdotL1 + 0.34 * NdotL2 + innerRefract);
    vec3 col = mix(gemBody, envRefl * (vColor * 0.45 + vec3(0.65)), 0.24 + 0.54 * fresnelGem);
    col += mix(vColor, vec3(1.0), 0.72) * fresnelGem * 0.55;
    col += vec3(1.0) * (specGem1 + specGem2);
    fragColor = vec4(col, 0.95);
}
"""

    // -------------------------------------------------------------------------
    // 4. REAL GPU ANIMATED WATER RIPPLE & TOUCHDOWN CAUSTIC SHADER
    // -------------------------------------------------------------------------
    const val WATER_RIPPLE_VERTEX = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPosition;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;
layout(location = 3) in vec3 aColor;

uniform mat4 uViewProj;
out vec2 vUv;
out vec3 vColor;

void main() {
    vUv = aUv;
    vColor = aColor;
    gl_Position = uViewProj * vec4(aPosition, 1.0);
}
"""

    const val WATER_RIPPLE_FRAGMENT = """#version 300 es
precision highp float;
in vec2 vUv;
in vec3 vColor;

uniform float uRipple1Prog;
uniform float uRipple1Alpha;
uniform float uRipple2Prog;
uniform float uRipple2Alpha;
uniform float uImpactFlash;
uniform float uIsDark;

out vec4 fragColor;

void main() {
    vec2 p = vUv * 2.0 - 1.0;
    float dist = length(p);
    if (dist > 1.0) discard;

    // Smooth concentric optical water rings with specular bright crest
    float r1 = 0.12 + 0.76 * uRipple1Prog;
    float r2 = 0.10 + 0.74 * uRipple2Prog;
    float ring1 = exp(-pow((dist - r1) / 0.042, 2.0)) * uRipple1Alpha;
    float ring2 = exp(-pow((dist - r2) / 0.036, 2.0)) * uRipple2Alpha;
    float flash = exp(-dist * dist * 7.5) * uImpactFlash * 0.78;
    // Soft ambient contact glow under the floating orb
    float pool = exp(-dist * dist * 16.0) * 0.24;

    float edgeFade = smoothstep(1.0, 0.72, dist);
    float intensity = (ring1 * 0.95 + ring2 * 0.70 + flash + pool) * edgeFade;
    if (intensity < 0.008) discard;

    vec3 crestColor = mix(vColor, vec3(1.0, 1.0, 1.0), clamp(ring1 * 0.72 + flash * 0.85, 0.0, 0.92));
    float alpha = clamp(intensity * mix(0.82, 0.92, uIsDark), 0.0, 0.92);
    fragColor = vec4(crestColor, alpha);
}
"""
}
