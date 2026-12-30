package com.photosam84.app.render

/** GLSL ES 3.00 shader sources for the tile-free GPU compositor and brush engine. */
object Shaders {

    const val FULLSCREEN_VERT = """#version 300 es
layout(location = 0) in vec2 aPos;
out vec2 vUv;
void main() {
    vUv = aPos * 0.5 + 0.5;
    gl_Position = vec4(aPos, 0.0, 1.0);
}
"""

    const val CHECKER_FRAG = """#version 300 es
precision mediump float;
out vec4 fragColor;
void main() {
    vec2 c = floor(gl_FragCoord.xy / 20.0);
    float ch = mod(c.x + c.y, 2.0);
    vec3 col = mix(vec3(0.145, 0.176, 0.192), vec3(0.204, 0.247, 0.267), ch);
    fragColor = vec4(col, 1.0);
}
"""

    const val FINAL_FRAG = """#version 300 es
precision mediump float;
uniform sampler2D uTex;
in vec2 vUv;
out vec4 fragColor;
void main() {
    fragColor = texture(uTex, vUv);
}
"""

    const val BLEND_FRAG = """#version 300 es
precision highp float;
uniform sampler2D uPrev;
uniform sampler2D uLayer;
uniform sampler2D uMask;
uniform sampler2D uClip;
uniform sampler2D uSel;
uniform vec2 uViewport;
uniform vec2 uDocSize;
uniform vec2 uCenter;
uniform vec2 uOffset;
uniform float uCos;
uniform float uSin;
uniform float uScale;
uniform float uOpacity;
uniform int uBlend;
uniform int uUseMask;
uniform int uUseClip;
uniform int uUseSel;
uniform int uHasLayer;
uniform mat3 uLayerInv;
uniform float uUseFilters;
uniform float uBright;
uniform float uContrast;
uniform float uExposure;
uniform float uGamma;
uniform float uSaturation;
uniform float uHue;
uniform float uTemp;
uniform float uTint;
uniform vec3 uColorBal;
uniform float uVignette;
uniform float uVigSoft;
uniform float uGrain;
uniform float uBlur;
uniform float uSharpen;
uniform float uPixelate;
uniform float uPosterize;
uniform float uInvert;
uniform float uGray;
uniform float uSepia;
uniform float uDuo;
uniform vec3 uDuoDark;
uniform vec3 uDuoLight;
uniform float uGlow;
uniform float uChroma;
uniform float uHalftone;
uniform float uGlitch;
uniform float uComic;
out vec4 fragColor;

float lum(vec3 c) { return dot(c, vec3(0.30, 0.59, 0.11)); }
vec3 clipColor(vec3 c) {
    float l = lum(c);
    float n = min(min(c.r, c.g), c.b);
    float x = max(max(c.r, c.g), c.b);
    if (n < 0.0) c = l + (c - l) * l / max(l - n, 1e-5);
    if (x > 1.0) c = l + (c - l) * (1.0 - l) / max(x - l, 1e-5);
    return c;
}
vec3 setLum(vec3 c, float l) { c += l - lum(c); return clipColor(c); }
float sat(vec3 c) { return max(max(c.r, c.g), c.b) - min(min(c.r, c.g), c.b); }
vec3 setSat(vec3 c, float s) {
    float mn = min(min(c.r, c.g), c.b);
    float mx = max(max(c.r, c.g), c.b);
    if (mx > mn) c = (c - mn) * (s / (mx - mn)); else c = vec3(0.0);
    return c;
}
vec3 blendRGB(vec3 b, vec3 s, int m) {
    if (m == 1) return b * s;
    if (m == 2) return b + s - b * s;
    if (m == 3) return mix(2.0 * b * s, 1.0 - 2.0 * (1.0 - b) * (1.0 - s), step(0.5, b));
    if (m == 4) {
        vec3 d = mix(((16.0 * b - 12.0) * b + 4.0) * b, sqrt(max(b, 0.0)), step(0.25, b));
        return mix(b - (1.0 - 2.0 * s) * b * (1.0 - b), b + (2.0 * s - 1.0) * (d - b), step(0.5, s));
    }
    if (m == 5) return mix(2.0 * s * b, 1.0 - 2.0 * (1.0 - s) * (1.0 - b), step(0.5, s));
    if (m == 6) return abs(b - s);
    if (m == 7) return clamp(b / max(1.0 - s, 1e-5), 0.0, 1.0);
    if (m == 8) return 1.0 - clamp((1.0 - b) / max(s, 1e-5), 0.0, 1.0);
    if (m == 9) return max(b, s);
    if (m == 10) return min(b, s);
    if (m == 11) return min(vec3(1.0), b + s);
    if (m == 12) return b + s - 2.0 * b * s;
    if (m == 13) return setLum(setSat(s, sat(b)), lum(b));
    if (m == 14) return setLum(setSat(b, sat(s)), lum(b));
    if (m == 15) return setLum(s, lum(b));
    if (m == 16) return setLum(b, lum(s));
    return s;
}
float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
vec3 hueShift(vec3 c, float a) {
    const vec3 k = vec3(0.57735);
    float ca = cos(a), sa = sin(a);
    return clamp(c * ca + cross(k, c) * sa + k * dot(k, c) * (1.0 - ca), 0.0, 1.0);
}

void main() {
    vec2 scr = vec2(gl_FragCoord.x, uViewport.y - gl_FragCoord.y);
    vec2 q = scr - uOffset;
    vec2 doc = vec2((q.x * uCos + q.y * uSin) / uScale, (-q.x * uSin + q.y * uCos) / uScale) + uCenter;
    vec4 prev = texture(uPrev, gl_FragCoord.xy / uViewport);
    if (uHasLayer == 0) { fragColor = prev; return; }

    vec2 ldoc = (uLayerInv * vec3(doc, 1.0)).xy;
    vec2 uv = ldoc / uDocSize;
    float inside = (uv.x >= 0.0 && uv.x <= 1.0 && uv.y >= 0.0 && uv.y <= 1.0) ? 1.0 : 0.0;
    vec4 src = inside > 0.5 ? texture(uLayer, uv) : vec4(0.0);

    if (uUseFilters > 0.5 && inside > 0.5) {
        if (uPixelate > 1.5) {
            float cs = floor(uPixelate);
            vec2 puv = (floor(ldoc / cs) + 0.5) * cs / uDocSize;
            src = texture(uLayer, puv);
        }
        if (uBlur > 0.05) {
            vec4 acc = vec4(0.0);
            float wsum = 0.0;
            for (int i = -2; i <= 2; i++) {
                for (int j = -2; j <= 2; j++) {
                    vec2 off = vec2(float(i), float(j)) * uBlur * 0.5 / uDocSize;
                    float w = exp(-float(i * i + j * j) * 0.35);
                    acc += texture(uLayer, clamp(uv + off, vec2(0.001), vec2(0.999))) * w;
                    wsum += w;
                }
            }
            src = acc / wsum;
        }
        if (uSharpen > 0.01) {
            vec2 t = 1.5 / uDocSize;
            vec4 n = texture(uLayer, clamp(uv + vec2(t.x, 0.0), vec2(0.0), vec2(1.0)))
                   + texture(uLayer, clamp(uv - vec2(t.x, 0.0), vec2(0.0), vec2(1.0)))
                   + texture(uLayer, clamp(uv + vec2(0.0, t.y), vec2(0.0), vec2(1.0)))
                   + texture(uLayer, clamp(uv - vec2(0.0, t.y), vec2(0.0), vec2(1.0)));
            vec4 blurred = (n + src * 2.0) / 6.0;
            src = clamp(src + (src - blurred) * uSharpen, vec4(0.0), vec4(1.0));
        }
        if (uChroma > 0.01) {
            vec2 dir = ldoc / uDocSize - 0.5;
            vec2 offs = dir * (uChroma * 2.0) / uDocSize;
            float rr = texture(uLayer, clamp(uv + offs, vec2(0.0), vec2(1.0))).r;
            float bb = texture(uLayer, clamp(uv - offs, vec2(0.0), vec2(1.0))).b;
            src = vec4(rr, src.g, bb, src.a);
        }
        if (uGlitch > 0.01) {
            float band = floor(ldoc.y / 18.0);
            if (hash(vec2(band, 3.7)) > 0.72) {
                float shift = (hash(vec2(band, 11.0)) - 0.5) * 2.0 * uGlitch * 90.0;
                vec2 guv = clamp(uv + vec2(shift / uDocSize.x, 0.0), vec2(0.0), vec2(1.0));
                float ca = (hash(vec2(band, 5.0)) - 0.5) * uGlitch * 0.05;
                src = vec4(
                    texture(uLayer, clamp(guv + vec2(ca, 0.0), vec2(0.0), vec2(1.0))).r,
                    texture(uLayer, guv).g,
                    texture(uLayer, clamp(guv - vec2(ca, 0.0), vec2(0.0), vec2(1.0))).b,
                    src.a
                );
            }
            float scan = 0.94 + 0.06 * sin(ldoc.y * 1.5708);
            src.rgb *= mix(1.0, scan, uGlitch);
        }
        if (uHalftone > 1.5) {
            float cs = floor(uHalftone);
            vec2 cell = floor(ldoc / cs);
            vec2 cuv = clamp((cell + 0.5) * cs / uDocSize, vec2(0.0), vec2(1.0));
            vec4 sc = texture(uLayer, cuv);
            vec3 ink = sc.a > 0.0001 ? clamp(sc.rgb / sc.a, 0.0, 1.0) : vec3(0.0);
            float rad = sqrt(lum(ink)) * 0.62;
            float dd = length(ldoc / cs - (cell + 0.5));
            float dotm = 1.0 - smoothstep(rad - 0.08, rad + 0.02, dd);
            src = vec4(mix(vec3(0.97), ink, dotm), sc.a);
        }
        float a = clamp(src.a, 0.0, 1.0);
        vec3 col = a > 0.0001 ? clamp(src.rgb / a, 0.0, 1.0) : vec3(0.0);
        col = col * exp2(uExposure);
        col = (col - 0.5) * (1.0 + uContrast) + 0.5;
        col += uBright;
        col = pow(clamp(col, 0.0, 1.0), vec3(1.0 / max(uGamma, 0.05)));
        col += uColorBal;
        col.r += uTemp * 0.18;
        col.b -= uTemp * 0.18;
        col.g += uTint * 0.14;
        col.r -= uTint * 0.05;
        col.b -= uTint * 0.05;
        col = clamp(col, 0.0, 1.0);
        float l = lum(col);
        col = clamp(mix(vec3(l), col, 1.0 + uSaturation), 0.0, 1.0);
        if (abs(uHue) > 0.001) col = hueShift(col, radians(uHue));
        if (uPosterize > 1.5) {
            float lv = floor(uPosterize);
            col = floor(col * lv + 0.5) / lv;
        }
        if (uInvert > 0.001) col = mix(col, 1.0 - col, uInvert);
        if (uGray > 0.001) col = mix(col, vec3(lum(col)), uGray);
        if (uSepia > 0.001) {
            float sl = lum(col);
            vec3 sep = clamp(vec3(sl * 1.10 + 0.06, sl * 0.92 + 0.02, sl * 0.68), 0.0, 1.0);
            col = mix(col, sep, uSepia);
        }
        if (uDuo > 0.001) {
            float dl = lum(col);
            vec3 duo = mix(uDuoDark, uDuoLight, smoothstep(0.04, 0.96, dl));
            col = mix(col, duo, uDuo);
        }
        if (uComic > 0.001) {
            col = floor(col * 5.0 + 0.5) / 5.0;
            vec2 ct = 1.5 / uDocSize;
            float l0 = lum(texture(uLayer, clamp(uv + vec2(ct.x, ct.y), vec2(0.0), vec2(1.0))).rgb);
            float l1 = lum(texture(uLayer, clamp(uv - vec2(ct.x, ct.y), vec2(0.0), vec2(1.0))).rgb);
            float edge = abs(l0 - l1);
            col = mix(col, vec3(0.03), clamp(smoothstep(0.10, 0.28, edge) * 1.6 * uComic, 0.0, 1.0));
        }
        if (uGlow > 0.001) {
            vec3 halo = vec3(0.0);
            float gr = (6.0 + 22.0 * uGlow) / uDocSize.x;
            for (int i = 0; i < 8; i++) {
                float ang = float(i) * 0.785398;
                vec2 go = vec2(cos(ang), sin(ang)) * gr;
                halo += max(texture(uLayer, clamp(uv + go, vec2(0.0), vec2(1.0))).rgb - 0.55, vec3(0.0));
            }
            halo /= 8.0;
            col = 1.0 - (1.0 - col) * (1.0 - clamp(halo * uGlow * 2.4, 0.0, 1.0));
        }
        if (uVignette > 0.001) {
            vec2 vc = (ldoc / uDocSize - 0.5) * 2.0;
            float vd = length(vc) / 1.4142;
            float v = smoothstep(1.0 - uVigSoft, 1.05, vd);
            col *= 1.0 - uVignette * v;
        }
        if (uGrain > 0.001) {
            float g = hash(floor(ldoc)) - 0.5;
            col = clamp(col + g * uGrain, 0.0, 1.0);
        }
        src = vec4(col * a, a);
    }

    if (uUseMask == 1) {
        float m = clamp(texture(uMask, uv).r, 0.0, 1.0);
        src *= m;
    }
    if (uUseClip == 1) {
        float ca = texture(uClip, doc / uDocSize).a;
        src *= ca;
    }
    if (uUseSel == 1) {
        float sa = texture(uSel, doc / uDocSize).a;
        src *= sa;
    }
    src *= uOpacity;

    float sa = clamp(src.a, 0.0, 1.0);
    if (sa <= 0.0001) { fragColor = prev; return; }
    vec3 s = clamp(src.rgb / max(sa, 1e-5), 0.0, 1.0);
    float ba = clamp(prev.a, 0.0, 1.0);
    vec3 b = ba > 0.0001 ? clamp(prev.rgb / max(ba, 1e-5), 0.0, 1.0) : vec3(0.0);
    vec3 bl = clamp(blendRGB(b, s, uBlend), 0.0, 1.0);
    float oa = sa + ba * (1.0 - sa);
    vec3 oc = sa * (1.0 - ba) * s + sa * ba * bl + ba * (1.0 - sa) * b;
    fragColor = vec4(oc, oa);
}
"""

    const val STAMP_VERT = """#version 300 es
layout(location = 0) in vec2 aPos;
uniform vec2 uCenter;
uniform float uRadius;
uniform vec2 uDocSize;
out vec2 vLocal;
void main() {
    vLocal = aPos;
    vec2 doc = uCenter + aPos * uRadius;
    gl_Position = vec4(doc / uDocSize * 2.0 - 1.0, 0.0, 1.0);
}
"""

    const val STAMP_FRAG = """#version 300 es
precision highp float;
in vec2 vLocal;
uniform vec2 uCenter;
uniform vec2 uDocSize;
uniform float uRadius;
uniform float uHardness;
uniform float uAspect;
uniform float uAngle;
uniform float uGrain;
uniform float uMode;
uniform vec4 uColor;
uniform vec2 uCloneOffset;
uniform sampler2D uSrc;
uniform sampler2D uSel;
uniform int uUseSel;
out vec4 outColor;
float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
void main() {
    vec2 p = vLocal;
    if (uAspect < 0.999) {
        float ca = cos(uAngle), sa = sin(uAngle);
        vec2 r = vec2(p.x * ca - p.y * sa, p.x * sa + p.y * ca);
        r.x /= uAspect;
        p = r;
    }
    float d = length(p);
    if (d > 1.0) discard;
    float alpha = 1.0 - smoothstep(uHardness, 1.0, d);
    if (uGrain > 0.001) alpha *= mix(1.0, hash(floor(gl_FragCoord.xy)), uGrain);
    vec2 doc = uCenter + vLocal * uRadius;
    if (uMode > 2.5) {
        vec2 suv = (doc + uCloneOffset) / uDocSize;
        vec4 s = texture(uSrc, suv);
        outColor = s * alpha * uColor.a;
        return;
    }
    if (uUseSel == 1) alpha *= texture(uSel, doc / uDocSize).a;
    if (uMode > 0.5 && uMode < 1.5) {
        outColor = vec4(0.0, 0.0, 0.0, alpha);
        return;
    }
    float a = uColor.a * alpha;
    outColor = vec4(uColor.rgb * a, a);
}
"""
}
