package app.shuv.snowfall.tv;

/**
 * High-speed OpenGL ES 3.0 (#version 300 es) shaders pairing Cycles-raytraced 3D PBR textures
 * with dynamic raytraced firelight GI flicker, additive curling multi-tongue Yule Log flames,
 * 4-curtain Northern Lights aurora, crystalline 6-arm snowflakes, and volumetric C9 Christmas bulbs.
 */
public final class GlShaders {

    private GlShaders() {}

    // Bound shader time so multi-hour sessions retain fine flame and sky detail.
    private static final float PERIOD = 1800f;

    static float shaderSeconds(double seconds) {
        return (float) (seconds % PERIOD);
    }

    private static final String TIMED_MAIN = "const float period = " + PERIOD + ";\n" + """
        void main() {
            // Blend the end of a cycle into its beginning without a visible jump.
            fragColor = sceneAt(uTime);
            if (uTime > period - 2.0) {
                float blend = smoothstep(period - 2.0, period, uTime);
                fragColor = mix(fragColor, sceneAt(uTime - period), blend);
            }
        }
        """;

    public static final String VS_FULLSCREEN = """
        #version 300 es
        precision highp float;
        out vec2 vUv;
        void main() {
            float x = (gl_VertexID == 1) ? 3.0 : -1.0;
            float y = (gl_VertexID == 2) ? 3.0 : -1.0;
            vUv = vec2(x * 0.5 + 0.5, 0.5 - y * 0.5);
            gl_Position = vec4(x, y, 0.0, 1.0);
        }
        """;

    private static final String SKY_COMMON = """
        float square(float v) { return v * v; }

        float hash21(vec2 p) {
            vec3 q = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
            q += dot(q, q.yzx + 33.33);
            return fract((q.x + q.y) * q.z);
        }

        float noise2(vec2 p) {
            vec2 i = floor(p);
            vec2 f = fract(p);
            vec2 u = f * f * (3.0 - 2.0 * f);
            float a = hash21(i);
            float b = hash21(i + vec2(1.0, 0.0));
            float c = hash21(i + vec2(0.0, 1.0));
            float d = hash21(i + vec2(1.0, 1.0));
            return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
        }

        float starLayer(vec2 p, float grid, float scale, float t, float resY) {
            vec2 cells = p * grid;
            vec2 id = floor(cells);
            float n = hash21(id);
            if (n < 0.60) return 0.0;
            vec2 offset = 0.18 + 0.64 * vec2(hash21(id + 7.3), hash21(id + 19.4));
            vec2 d = (fract(cells) - offset) * scale;
            float radius = 0.30 + 0.82 * n;
            float aa = 540.0 / max(resY, 360.0);
            float core = 1.0 - smoothstep(max(0.0, radius - aa), radius + aa, length(d));
            float sparkle = max(0.0, n - 0.94) * 8.0 * exp(-1.1 * min(abs(d.x), abs(d.y)) - 0.32 * length(d));
            float tw = 0.72 + 0.28 * sin(t * (0.8 + n * 1.5) + n * 72.0);
            return tw * smoothstep(0.60, 1.0, n) * (core + sparkle);
        }

        vec3 auroraCurtains(float x, float y, float t) {
            vec3 glow = vec3(0.0);
            for (int i = 0; i < 4; i++) {
                float k = float(i);
                float u = x + 0.055 * k + 0.017 * t;
                float fold = sin(5.2 * u + 0.82 * sin(3.3 * u - t * 0.21) + k * 0.8);
                float ripple = sin(16.0 * u + 2.3 * fold + t * 0.23);
                float edge = 0.33 - 0.048 * k + 0.082 * fold + 0.018 * ripple;
                float h = edge - y;
                float rays = 0.68 + 0.18 * sin(95.0 * u + 5.0 * ripple) + 0.12 * sin(185.0 * u + fold * 9.0);
                float veil = smoothstep(-0.025, 0.014, h) * exp(-max(0.0, h) * 8.8);
                float lip = exp(-abs(h) * 78.0);
                vec3 tint = mix(vec3(0.05, 0.98, 0.64), vec3(0.18, 0.56, 1.0), 0.5 + 0.5 * sin(4.6 * u + 0.65 * k + t * 0.16));
                tint = mix(tint, vec3(0.58, 0.22, 0.92), smoothstep(0.025, 0.24, h + 0.024 * k));
                glow += tint * (veil * rays + 0.24 * lip) * (0.52 - 0.075 * k);
            }
            return glow;
        }

        vec3 renderNightSky(vec2 uv, float aspect, float t, float resY, bool richAurora) {
            vec2 p = vec2((uv.x - 0.5) * aspect, uv.y);
            vec3 c = mix(vec3(0.010, 0.026, 0.088), vec3(0.075, 0.185, 0.365), smoothstep(0.0, 0.68, uv.y));
            if (richAurora) {
                c += vec3(0.20, 0.09, 0.15) * smoothstep(0.36, 0.72, uv.y);
                c += auroraCurtains(p.x, p.y, t) * (1.0 - smoothstep(0.42, 0.74, uv.y));
            } else {
                float ax = uv.x * 3.8;
                float w1 = sin(ax * 1.4 + t * 0.14) * 0.07 + sin(ax * 2.9 - t * 0.09) * 0.035;
                float b1 = exp(-square((uv.y - (0.24 + w1)) * 7.5));
                float c1 = 0.55 + 0.45 * sin(uv.x * 22.0 + t * 0.32);
                c += vec3(0.10, 0.72, 0.56) * b1 * c1 * 0.36 * (1.0 - smoothstep(0.08, 0.68, uv.y));
            }

            float st = starLayer(p, 24.0, 42.0, t, resY) + 0.52 * starLayer(p, 54.0, 30.0, t, resY);
            c += vec3(0.82, 0.92, 1.0) * st * (1.0 - smoothstep(0.22, 0.68, uv.y));

            // Crescent moon
            vec2 mPos = richAurora ? vec2(0.56, 0.16) : vec2(0.80, 0.17);
            vec2 m = (uv - mPos) * vec2(aspect, 1.0);
            float r = length(m);
            float aa = 1.5 / max(resY, 360.0);
            float crescent = (1.0 - smoothstep(0.046 - aa, 0.046 + aa, r))
                           * smoothstep(0.041 - aa, 0.041 + aa, length(m + vec2(0.019, 0.012)));
            c += vec3(0.35, 0.60, 0.92) * (0.22 * exp(-8.0 * r) + 0.25 * exp(-34.0 * abs(r - 0.043)));
            c = mix(c, vec3(1.0, 0.976, 0.84), crescent);

            // Occasional shooting star
            float pass = floor((t + 2.0) / 19.0);
            float age = mod(t + 2.0, 19.0);
            if (age < 1.7) {
                vec2 v = normalize(vec2(1.0, 0.42));
                vec2 q = p - vec2((hash21(vec2(pass, 9.0)) - 0.55) * aspect, 0.04) - v * (age * 0.24);
                float along = dot(q, v);
                float dist = abs(dot(q, vec2(v.y, -v.x)));
                float trail = exp(-dist * 950.0 + min(along, 0.0) * 20.0) * (1.0 - smoothstep(0.0, 0.002, along));
                c += vec3(0.72, 0.96, 1.0) * (trail + exp(-length(q) * 320.0)) * sin(age * 1.84);
            }
            return c;
        }
        """;

    /**
     * Pass 1: Outdoor Sky & Cycles 3D Alpine Valley Backdrop!
     * - Scene 0: Renders ONLY inside the right-hand window rect (fast dark clear elsewhere).
     * - Scene 1 & 2: Full-screen 4-Curtain Aurora Night Sky + Cycles 3D Alpine Mountain Cabin Valley + drifting chimney smoke!
     * - Scene 3: Midnight Pine Skyline.
     */
    public static final String FS_OUTDOOR_BG = "#version 300 es\n"
        + "precision highp float;\n"
        + "in vec2 vUv;\n"
        + "uniform sampler2D uValley;\n"
        + "uniform vec2 uSize;\n"
        + "uniform float uTime;\n"
        + "uniform int uScene;\n"
        + "out vec4 fragColor;\n"
        + SKY_COMMON
        + """
        vec4 sceneAt(float t) {
            vec2 uv = vUv;
            float aspect = uSize.x / max(uSize.y, 1.0);

            if (uScene == 0) {
                // Only evaluate outdoor sky + 3D valley inside the cabin window area!
                if (uv.x < 0.630 || uv.x > 0.945 || uv.y < 0.120 || uv.y > 0.765) {
                    return vec4(0.015, 0.008, 0.006, 1.0);
                }
                vec2 wUv = clamp((uv - vec2(0.640, 0.132)) / vec2(0.292, 0.620), 0.0, 1.0);
                vec3 sky = renderNightSky(vec2(wUv.x, wUv.y * 0.82), 0.292 * aspect / 0.620, t, uSize.y * 0.62, true);
                // Sample left-center mountain & snowy fir portion of our 3D Cycles Alpine Valley!
                vec2 valUv = vec2(0.14 + wUv.x * 0.44, 0.06 + wUv.y * 0.78);
                vec4 val = texture(uValley, valUv);
                vec3 col = val.rgb + (1.0 - val.a) * sky;
                return vec4(clamp(col, 0.0, 1.0), 1.0);
            }

            // Fill the transparent seam under the hearth in the cabin texture.
            if (uScene == 1 && uv.x < 0.26 && uv.y > 0.97) {
                return vec4(0.015, 0.008, 0.006, 1.0);
            }
            if (uScene == 1 || uScene == 2) {
                vec3 sky = (uv.y < 0.62) ? renderNightSky(uv, aspect, t, uSize.y, true) : vec3(0.04, 0.09, 0.20);
                // Gentle chimney smoke wisps rising from the 3D cabin chimney (around uv 0.788, 0.27)
                if (uv.x > 0.74 && uv.x < 0.88 && uv.y > 0.05 && uv.y < 0.30) {
                    float h = 0.285 - uv.y;
                    if (h > 0.0) {
                        float driftX = 0.793 + h * 0.18 + 0.012 * sin(h * 26.0 - t * 1.3);
                        float width = 0.006 + h * 0.075;
                        float smoke = exp(-square((uv.x - driftX) / width)) * smoothstep(0.0, 0.03, h) * exp(-h * 7.5);
                        float n = noise2(vec2(uv.x * 45.0 - t * 0.4, uv.y * 45.0 + t * 0.9));
                        sky += vec3(0.55, 0.66, 0.85) * smoke * (0.14 + 0.18 * n);
                    }
                }
                vec4 val = texture(uValley, uv);
                // Subtle warm fireplace shimmer inside the distant 3D cabin's windows
                float hearthPulse = 0.05 * sin(t * 2.9) + 0.03 * sin(t * 6.1);
                vec3 valRgb = val.rgb + vec3(1.0, 0.58, 0.16) * hearthPulse * smoothstep(0.25, 0.75, val.r - val.b);
                vec3 col = valRgb + (1.0 - val.a) * sky;
                return vec4(clamp(col, 0.0, 1.0), 1.0);
            }

            // Scene 3: Midnight Pine Skyline
            vec3 c = renderNightSky(uv, aspect, t, uSize.y, false);
            float tx = uv.x * uSize.x * 0.010;
            float ridge = 0.942 - 0.025 * sin(tx * 0.22) - 0.015 * cos(tx * 0.57);
            float treeH = 0.022 * (0.4 + 0.6 * hash21(vec2(floor(tx * 2.2), 3.0)));
            float treeShape = (1.0 - abs(fract(tx * 2.2) - 0.5) * 2.0) * treeH;
            float skyline = smoothstep(ridge - treeShape - 0.003, ridge - treeShape + 0.003, uv.y);
            c = mix(c, vec3(0.022, 0.048, 0.085), skyline * 0.88);
            return vec4(clamp(c, 0.0, 1.0), 1.0);
        }
        """ + TIMED_MAIN;

    /**
     * Pass 3: Cycles 3D Raytraced Interior Room + Real-Time Dynamic Firelight Global Illumination!
     * Blends `uRoomBase + uFireGain * uRoomFireGi` with premultiplied alpha over the outdoor window!
     * Total GPU cost: 2 texture reads!
     */
    public static final String FS_CYCLES_ROOM = """
        #version 300 es
        precision highp float;
        in vec2 vUv;
        uniform sampler2D uRoomBase;
        uniform sampler2D uRoomFireGi;
        uniform float uFireGain;
        uniform float uCandleGain;
        out vec4 fragColor;

        void main() {
            vec4 base = texture(uRoomBase, vUv);
            if (base.a <= 0.002) discard;
            vec3 gi = texture(uRoomFireGi, vUv).rgb;
            // Both textures were uploaded premultiplied; add dynamic raytraced firelight GI weighted by alpha!
            vec3 lit = base.rgb * uCandleGain + gi * (uFireGain * base.a);
            // Soft filmic shoulder so blazing firelight never harsh-clips stone highlights
            lit = lit / (vec3(1.0) + max(vec3(0.0), lit - vec3(0.72)) * 0.45);
            fragColor = vec4(clamp(lit, 0.0, 1.0), base.a);
        }
        """;

    /**
     * Pass 4: Crisp Multi-Tongue Curling Volumetric Flames anchored directly on the 3D Raytraced Yule Logs!
     * Drawn ONLY on a tight quad over the firebox (`uFireRect`), so fragment cost is < 8% of screen pixels!
     */
    public static final String VS_FIRE_QUAD = """
        #version 300 es
        precision highp float;
        uniform vec4 uFireRect; // left, top, right, bottom in UV [0..1]
        out vec2 vBoxUv;        // x in [-1..1], y in [0..1] (0 = log base, 1 = arch top)

        void main() {
            vec2 corner = vec2(float(gl_VertexID & 1), float((gl_VertexID >> 1) & 1));
            vec2 uv = mix(uFireRect.xy, uFireRect.zw, corner);
            vec2 ndc = vec2(uv.x * 2.0 - 1.0, 1.0 - uv.y * 2.0);
            gl_Position = vec4(ndc, 0.0, 1.0);
            vBoxUv = vec2(corner.x * 2.0 - 1.0, 1.0 - corner.y);
        }
        """;

    public static final String FS_FIRE_QUAD = """
        #version 300 es
        precision highp float;
        in vec2 vBoxUv;
        uniform float uTime;
        uniform float uFireLevel;
        out vec4 fragColor;

        float square(float v) { return v * v; }

        float hash21(vec2 p) {
            vec3 q = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
            q += dot(q, q.yzx + 33.33);
            return fract((q.x + q.y) * q.z);
        }

        float noise2(vec2 p) {
            vec2 i = floor(p);
            vec2 f = fract(p);
            vec2 u = f * f * (3.0 - 2.0 * f);
            return mix(
                mix(hash21(i), hash21(i + vec2(1.0, 0.0)), u.x),
                mix(hash21(i + vec2(0.0, 1.0)), hash21(i + vec2(1.0, 1.0)), u.x),
                u.y
            );
        }

        float fbm4(vec2 p) {
            float v = 0.52 * noise2(p);
            p = mat2(0.8, 0.6, -0.6, 0.8) * p * 2.05 + vec2(3.1, 1.7);
            v += 0.26 * noise2(p);
            p = mat2(0.8, -0.6, 0.6, 0.8) * p * 2.08 + vec2(1.9, 4.3);
            v += 0.14 * noise2(p);
            p = p * 2.12 + vec2(5.2, 2.6);
            v += 0.08 * noise2(p);
            return v;
        }

        vec4 sceneAt(float t) {
            vec2 p = vBoxUv; // x in [-1..1], y in [0..1]

            // Arch clip at top of firebox
            float archMaxY = 0.96 - 0.14 * p.x * p.x;
            if (p.y > archMaxY || p.y < 0.02) return vec4(0.0);

            // Pulsing glowing ember fissures between the 3D logs near the base (y: 0.04..0.26)
            vec3 glowRgb = vec3(0.0);
            float glowA = 0.0;

            float emberZone = smoothstep(0.02, 0.13, p.y) * (1.0 - smoothstep(0.10, 0.30, p.y))
                            * (1.0 - smoothstep(0.20, 0.82, abs(p.x)));
            if (emberZone > 0.005) {
                float en = fbm4(vec2(p.x * 9.0, p.y * 14.0 - t * 0.25));
                float pulse = 0.72 + 0.28 * sin(t * 3.6 + en * 9.0);
                float crack = smoothstep(0.42, 0.82, en * pulse) * emberZone;
                vec3 eCol = mix(vec3(1.0, 0.26, 0.03), vec3(1.0, 0.82, 0.34), crack);
                glowRgb += eCol * crack * (0.65 + 0.25 * uFireLevel);
                glowA = max(glowA, crack * 0.35);
            }

            if (uFireLevel > 0.1) {
                float flameScale = 0.32 + 0.23 * uFireLevel;
                float speed = 2.3 + 0.45 * uFireLevel;

                // Domain-warped curling flame tongues rising from 3 log contact points (-0.36, 0.0, +0.34)
                float warpX = fbm4(vec2(p.x * 2.8, p.y * 2.6 - t * speed * 0.75)) - 0.48;
                float warpY = fbm4(vec2(p.x * 3.4 + 5.2, p.y * 3.1 - t * speed)) - 0.5;
                float wx = p.x + warpX * (0.18 + 0.34 * p.y);

                // Three distinct log flame plumes merging naturally
                float plumes = 0.85 * exp(-square((wx + 0.30) / 0.27))
                             + 1.08 * exp(-square((wx - 0.02) / 0.32))
                             + 0.82 * exp(-square((wx - 0.32) / 0.26));
                plumes = clamp(plumes, 0.0, 1.15);

                float maxH = 0.14 + 0.78 * flameScale * plumes;
                float yn = (p.y - 0.11) / max(maxH, 0.08);

                if (p.y > 0.12 && yn < 1.15) {
                    // Leave the front 3D charred Yule log silhouette dark & solid at the base,
                    // with separated dancing flame tongues licking up from behind & between the logs!
                    float frontLogOcc = 1.0 - 0.82 * (1.0 - smoothstep(0.15, 0.28, p.y)) * (1.0 - smoothstep(0.42, 0.66, abs(p.x)));
                    float baseFade = smoothstep(0.12, 0.24, p.y);
                    float n1 = fbm4(vec2(wx * 5.8, p.y * 5.0 - t * speed * 1.20));
                    float n2 = fbm4(vec2(wx * 11.5 - warpY * 1.6, p.y * 8.2 - t * speed * 1.65));
                    float wisps = pow(clamp(0.56 * n1 + 0.44 * n2, 0.0, 1.0), 1.32);

                    float profile = (1.0 - clamp(yn, 0.0, 1.08)) * plumes;
                    float flameField = baseFade * frontLogOcc * (profile * 0.62 + wisps * 1.12 * (1.0 - smoothstep(0.04, 1.12, yn)) * plumes);

                    float outerMask = smoothstep(0.36, 0.58, flameField);
                    float midMask   = smoothstep(0.54, 0.78, flameField);
                    float coreMask  = smoothstep(0.76, 0.98, flameField);

                    vec3 cCrimson = vec3(0.92, 0.16, 0.02);
                    vec3 cAmber   = vec3(1.00, 0.52, 0.07);
                    vec3 cCore    = vec3(1.00, 0.94, 0.72);

                    vec3 fCol = cCrimson * outerMask;
                    fCol = mix(fCol, cAmber, midMask);
                    fCol = mix(fCol, cCore, coreMask);

                    glowRgb += fCol * (outerMask * 1.10);
                    glowA = max(glowA, outerMask * 0.44 + coreMask * 0.30);
                }
            }

            if (glowA <= 0.002 && dot(glowRgb, glowRgb) <= 0.0001) return vec4(0.0);
            return vec4(clamp(glowRgb, 0.0, 1.0), clamp(glowA, 0.0, 0.90));
        }
        """ + TIMED_MAIN;

    /**
     * Instanced SDF Primitives:
     * - kind 0: Anti-aliased capsule
     * - kind 1: Soft bokeh oval / crystalline 6-arm snowflake (when p0.w > 0.5, draws 6-fold ice crystal!)
     * - kind 2: Faceted C9 Volumetric Christmas Bulb (radial bloom halo + tapered glass body + filament + starburst)
     */
    public static final String VS_PRIM = """
        #version 300 es
        precision highp float;
        layout(location = 0) in vec4 aP0;
        layout(location = 1) in vec4 aP1;
        layout(location = 2) in vec4 aColor;

        uniform vec2 uLogicalSize;

        out vec2 vPt;
        out vec4 vP0;
        out vec4 vP1;
        out vec4 vColor;

        void main() {
            vec2 corner = vec2(float(gl_VertexID & 1), float((gl_VertexID >> 1) & 1));
            float kind = aP1.w;
            vec2 pt;
            if (kind < 0.5) {
                // Align the quad to the streak, including zero-length strokes.
                vec2 delta = aP0.zw - aP0.xy;
                float span = length(delta);
                vec2 axis = span > 0.001 ? delta / span : vec2(1.0, 0.0);
                vec2 normal = vec2(-axis.y, axis.x);
                float pad = aP1.x + 0.5 * max(aP1.z, 0.65) + 0.75;
                pt = mix(aP0.xy, aP0.zw, corner.x)
                   + pad * (axis * (2.0 * corner.x - 1.0) + normal * (2.0 * corner.y - 1.0));
            } else if (kind < 1.5) {
                float rx = max(aP1.x, 0.1);
                float ry = max(aP1.y, 0.1);
                vec2 ratio = vec2(max(1.0, rx / ry), max(1.0, ry / rx));
                vec2 pad = vec2(rx, ry) * 1.35 + vec2(0.5 * aP1.z) * ratio + vec2(1.5);
                pt = aP0.xy + (2.0 * corner - 1.0) * pad;
            } else {
                float halo = max(aP0.z, max(aP1.x, aP1.y) + 8.0) + 2.0;
                pt = aP0.xy + (2.0 * corner - 1.0) * halo;
            }
            vec2 ndc = (pt / uLogicalSize) * 2.0 - 1.0;
            gl_Position = vec4(ndc.x, -ndc.y, 0.0, 1.0);
            vPt = pt;
            vP0 = aP0;
            vP1 = aP1;
            vColor = aColor;
        }
        """;

    public static final String FS_PRIM = """
        #version 300 es
        precision highp float;
        in vec2 vPt;
        in vec4 vP0;
        in vec4 vP1;
        in vec4 vColor;

        uniform float uScale;
        out vec4 fragColor;

        vec4 premul(vec3 rgb, float a) {
            float ca = clamp(a, 0.0, 1.0);
            return vec4(clamp(rgb, 0.0, 1.0) * ca, ca);
        }

        void main() {
            float kind = vP1.w;
            float aa = max(0.65 / max(uScale, 1.0), 0.35);

            if (kind < 0.5) {
                vec2 ab = vP0.zw - vP0.xy;
                vec2 ap = vPt - vP0.xy;
                float l2 = dot(ab, ab);
                float t = clamp(dot(ap, ab) / max(l2, 1e-6), 0.0, 1.0);
                float d = length(ap - ab * t);
                float edge = max(vP1.z, aa);
                float cover = clamp(0.5 + (vP1.x - d) / edge, 0.0, 1.0);
                if (cover <= 0.001) discard;
                fragColor = premul(vColor.rgb, vColor.a * cover);
                return;
            }

            if (kind < 1.5) {
                float rx = max(vP1.x, 0.1);
                float ry = max(vP1.y, 0.1);
                vec2 rel = vPt - vP0.xy;

                // Crystalline 6-arm dendritic snowflake for close-up flakes (flagged via vP0.w > 0.5)
                if (vP0.w > 0.5) {
                    float rot = vP0.z;
                    float cs = cos(rot), sn = sin(rot);
                    vec2 q = vec2(cs * rel.x - sn * rel.y, sn * rel.x + cs * rel.y) / rx;
                    float r = length(q);
                    if (r > 1.35) discard;
                    float ang = r < 0.0001 ? 0.0 : atan(q.y, q.x);
                    // Fold into 60-degree wedge [-pi/6 .. +pi/6]
                    float sector = mod(ang + 0.5235988, 1.0471976) - 0.5235988;
                    vec2 w = vec2(r * cos(sector), abs(r * sin(sector)));
                    // Main crystal arm + two 60-degree side dendrites
                    float arm = max(w.y - 0.10, w.x - 1.05);
                    vec2 b1 = w - vec2(0.45, 0.0);
                    float d1 = max(abs(b1.y - b1.x * 0.577) - 0.075, max(-b1.x, length(b1) - 0.42));
                    vec2 b2 = w - vec2(0.72, 0.0);
                    float d2 = max(abs(b2.y - b2.x * 0.577) - 0.065, max(-b2.x, length(b2) - 0.28));
                    float sdf = min(arm, min(d1, d2));
                    float crystal = clamp(0.5 - sdf * rx / max(aa * 1.15, 0.45), 0.0, 1.0);
                    float softGlow = exp(-r * r * 2.8) * 0.42;
                    float finalC = clamp(crystal + softGlow, 0.0, 1.0);
                    if (finalC <= 0.002) discard;
                    fragColor = premul(vColor.rgb, vColor.a * finalC);
                    return;
                }

                float dNorm = length(rel / vec2(rx, ry));
                float edge = min(rx, ry);
                float blur = max(vP1.z, aa);
                float cover = clamp(0.5 + (1.0 - dNorm) * edge / blur, 0.0, 1.0);
                float smoothCover = cover * cover * (3.0 - 2.0 * cover);
                float finalC = (vP1.z > 1.0) ? smoothCover : cover;
                if (finalC <= 0.001) discard;
                fragColor = premul(vColor.rgb, vColor.a * finalC);
                return;
            }

            // Kind 2: Faceted Retro C9 Volumetric Christmas Bulb!
            vec2 rel = vPt - vP0.xy;
            float haloR = max(vP0.z, 1.0);
            float power = clamp(vP0.w, 0.0, 1.0);
            float rx = max(vP1.x, 0.5);
            float ry = max(vP1.y, 0.5);
            vec3 baseCol = vColor.rgb;
            float glowStrength = vColor.a;

            // 1. Rich colored bloom halo illuminating surrounding 3D pine needles
            float hd = length(rel) / haloR;
            vec3 outRgb = vec3(0.0);
            float outA = 0.0;
            if (hd < 1.0) {
                float falloff = exp(-hd * hd * 4.6) * (1.0 - hd * hd);
                float ha = clamp(falloff * glowStrength, 0.0, 0.92);
                outRgb = baseCol * ha;
                outA = ha;
            }

            // 2. Tapered C9 teardrop glass bulb body + brass socket cap
            float taperX = rx * (1.0 - 0.22 * clamp(rel.y / ry, -1.0, 1.0));
            float bd = length(vec2(rel.x / max(taperX, 0.3), rel.y / ry));
            float bCover = clamp(0.5 + (1.0 - bd) * min(rx, ry) / max(aa * 1.1, 0.55), 0.0, 1.0);
            if (bCover > 0.0) {
                vec3 darkGlass = vec3(0.11, 0.065, 0.11);
                vec3 litCol = mix(darkGlass, baseCol, 0.44 + 0.56 * power);
                // Glowing warm internal filament core + glass specular rim
                float filD = length(rel - vec2(0.0, 0.15 * ry));
                float fil = exp(-filD * filD * 0.45) * power;
                float specD = length(rel - vec2(-0.35 * rx, -0.35 * ry));
                float spec = clamp(0.5 + (0.85 + 0.85 * power - specD) / 0.85, 0.0, 1.0) * (0.35 + 0.65 * power);
                vec3 bulbRgb = mix(litCol, vec3(1.0, 0.97, 0.86), clamp(spec + fil * 0.75, 0.0, 1.0));
                outRgb = bulbRgb * bCover + outRgb * (1.0 - bCover);
                outA = bCover + outA * (1.0 - bCover);
            }

            // 3. Cinema starburst glint on bright peaks
            if (power > 0.72) {
                float glint = (power - 0.72) / 0.28;
                float gx = exp(-abs(rel.y) * 1.55) * max(0.0, 1.0 - abs(rel.x) / 8.0);
                float gy = exp(-abs(rel.x) * 1.55) * max(0.0, 1.0 - abs(rel.y) / 9.0);
                float ga = clamp(max(gx * 0.78, gy * 0.92) * glint, 0.0, 0.92);
                if (ga > 0.002) {
                    vec3 glintCol = mix(baseCol, vec3(1.0, 0.98, 0.88), 0.75);
                    outRgb = glintCol * ga + outRgb * (1.0 - ga);
                    outA = ga + outA * (1.0 - ga);
                }
            }

            if (outA <= 0.001) discard;
            fragColor = vec4(clamp(outRgb, 0.0, 1.0), clamp(outA, 0.0, 1.0));
        }
        """;

    public static final String VS_BANK = """
        #version 300 es
        precision highp float;
        uniform vec2 uLogicalSize;
        uniform vec4 uBankRect;
        uniform vec4 uBankParams;
        out vec2 vPt;

        void main() {
            vec2 corner = vec2(float(gl_VertexID & 1), float((gl_VertexID >> 1) & 1));
            float left = uBankRect.x - 2.0;
            float right = uBankRect.y + 2.0;
            float top = uBankRect.z - uBankRect.w - 4.0;
            float bot = uBankRect.z + 2.0;
            vec2 pt = mix(vec2(left, top), vec2(right, bot), corner);
            vec2 ndc = (pt / uLogicalSize) * 2.0 - 1.0;
            gl_Position = vec4(ndc.x, -ndc.y, 0.0, 1.0);
            vPt = pt;
        }
        """;

    public static final String FS_BANK = """
        #version 300 es
        precision highp float;
        in vec2 vPt;
        uniform float uScale;
        uniform vec4 uBankRect;
        uniform vec4 uBankParams;
        out vec4 fragColor;

        void main() {
            float left = uBankRect.x;
            float right = uBankRect.y;
            float baseY = uBankRect.z;
            float amp = uBankParams.y;
            float phase = uBankParams.z;
            float x = vPt.x;
            float y = vPt.y;
            if (x < left - 1.0 || x > right + 1.0 || y > baseY + 1.5) discard;

            float span = max(right - left, 1.0);
            float taper = smoothstep(0.0, min(14.0, span * 0.25), min(x - left, right - x));
            float h = amp * taper * (
                0.66
                + 0.15 * sin(x * 0.024 + phase)
                + 0.115 * cos(x * 0.011 - phase)
                + 0.05 * sin(x * 0.077 + phase)
                + 0.025 * cos(x * 0.145)
            );
            float topY = baseY - h;
            float aa = max(0.75 / max(uScale, 1.0), 0.45);
            float cover = clamp(0.5 + (y - topY) / aa, 0.0, 1.0)
                        * clamp(0.5 + (baseY + 0.5 - y) / aa, 0.0, 1.0);
            if (cover <= 0.001) discard;

            float depth = clamp((y - topY) / max(h, 1.0), 0.0, 1.0);
            vec3 col = mix(vec3(0.95, 0.985, 1.0), vec3(0.70, 0.83, 0.96), depth * 0.78);
            float crest = exp(-max(0.0, y - topY) * 1.4);
            col = mix(col, vec3(1.0), crest * 0.45);
            float a = cover * 0.96;
            fragColor = vec4(col * a, a);
        }
        """;
}
