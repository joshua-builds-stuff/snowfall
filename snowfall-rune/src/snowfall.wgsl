struct Globals {
    logical_size: vec2<f32>,
    time: f32,
    srgb_blend: f32,
    backdrop_mode: u32,
    scale: f32,
    _pad0: u32,
    _pad1: u32,
}

@group(0) @binding(0) var<uniform> g: Globals;

fn to_output_rgb(srgb: vec3<f32>) -> vec3<f32> {
    let c = clamp(srgb, vec3<f32>(0.0), vec3<f32>(1.0));
    return select(pow(c, vec3<f32>(2.2)), c, g.srgb_blend > 0.5);
}

fn premul(srgb: vec3<f32>, alpha: f32) -> vec4<f32> {
    let a = clamp(alpha, 0.0, 1.0);
    return vec4<f32>(to_output_rgb(srgb) * a, a);
}

fn hash21(p: vec2<f32>) -> f32 {
    var q = fract(p * vec2<f32>(123.34, 456.21));
    q += dot(q, q + 45.32);
    return fract(q.x * q.y);
}

fn noise2(p: vec2<f32>) -> f32 {
    let i = floor(p);
    let f = fract(p);
    let u = f * f * (3.0 - 2.0 * f);
    let a = hash21(i);
    let b = hash21(i + vec2<f32>(1.0, 0.0));
    let c = hash21(i + vec2<f32>(0.0, 1.0));
    let d = hash21(i + vec2<f32>(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

// -----------------------------------------------------------------------------
// 1. Backdrop (fullscreen triangle)
// -----------------------------------------------------------------------------
struct BgOut {
    @builtin(position) pos: vec4<f32>,
    @location(0) uv: vec2<f32>,
}

@vertex
fn vs_bg(@builtin(vertex_index) idx: u32) -> BgOut {
    let x = select(-1.0, 3.0, idx == 1u);
    let y = select(-1.0, 3.0, idx == 2u);
    let uv = vec2<f32>(x * 0.5 + 0.5, 0.5 - y * 0.5);
    return BgOut(vec4<f32>(x, y, 0.0, 1.0), uv);
}

@fragment
fn fs_bg(in: BgOut) -> @location(0) vec4<f32> {
    if g.backdrop_mode == 0u {
        return vec4<f32>(0.0);
    }
    let uv = in.uv;
    let t = g.time;

    if g.backdrop_mode == 1u {
        // Frosted twilight vignette over live desktop (window-top snow remains visible!)
        let d = (uv - vec2<f32>(0.5, 0.48)) * vec2<f32>(1.15, 1.0);
        let vig = smoothstep(0.15, 0.92, length(d));
        let edge_frost = smoothstep(0.55, 1.0, max(abs(uv.x - 0.5) * 2.0, abs(uv.y - 0.5) * 2.0));
        let grain = noise2(uv * g.logical_size * 0.04 + vec2<f32>(0.0, t * 0.03));
        let col = mix(vec3<f32>(0.04, 0.08, 0.16), vec3<f32>(0.12, 0.22, 0.36), edge_frost * 0.55 + grain * 0.12);
        let alpha = mix(0.30, 0.68, vig) + edge_frost * 0.10 * grain;
        return premul(col, alpha);
    }

    // Mode 2: Full arctic night sky with twinkling stars + drifting northern lights aurora
    let sky_top = vec3<f32>(0.015, 0.032, 0.075);
    let sky_mid = vec3<f32>(0.035, 0.082, 0.165);
    let sky_low = vec3<f32>(0.072, 0.150, 0.255);
    var col = mix(sky_top, sky_mid, smoothstep(0.0, 0.62, uv.y));
    col = mix(col, sky_low, smoothstep(0.55, 1.0, uv.y));

    // Gentle aurora curtains in upper 60%
    let ax = uv.x * 3.8;
    let wave1 = sin(ax * 1.4 + t * 0.14) * 0.07 + sin(ax * 2.9 - t * 0.09) * 0.035;
    let offset1 = (uv.y - (0.24 + wave1)) * 7.5;
    let band1 = exp(-offset1 * offset1);
    let curtain1 = 0.55 + 0.45 * sin(uv.x * 22.0 + t * 0.32 + noise2(vec2<f32>(uv.x * 5.0, t * 0.08)) * 4.0);
    let aurora_green = vec3<f32>(0.10, 0.72, 0.56) * band1 * curtain1 * 0.34;

    let wave2 = cos(ax * 1.1 - t * 0.11 + 1.3) * 0.08 + sin(ax * 2.1 + t * 0.07) * 0.04;
    let offset2 = (uv.y - (0.17 + wave2)) * 8.5;
    let band2 = exp(-offset2 * offset2);
    let curtain2 = 0.5 + 0.5 * cos(uv.x * 16.0 - t * 0.25 + noise2(vec2<f32>(uv.x * 4.0 + 9.0, t * 0.06)) * 3.5);
    let aurora_violet = vec3<f32>(0.36, 0.28, 0.78) * band2 * curtain2 * 0.26;

    col += (aurora_green + aurora_violet) * (1.0 - smoothstep(0.08, 0.68, uv.y));

    // Subtle crisp starfield
    let aspect = g.logical_size.x / max(g.logical_size.y, 1.0);
    let star_grid = vec2<f32>(uv.x * aspect, uv.y) * 95.0;
    let cell = floor(star_grid);
    let f = fract(star_grid) - 0.5;
    let rnd = hash21(cell);
    if rnd > 0.965 && uv.y < 0.78 {
        let offset = (vec2<f32>(hash21(cell + 7.1), hash21(cell + 19.3)) - 0.5) * 0.55;
        let dist = length(f - offset);
        let twinkle = 0.55 + 0.45 * sin(t * (1.5 + rnd * 3.5) + rnd * 60.0);
        let star = (1.0 - smoothstep(0.015, 0.14, dist)) * twinkle * (1.0 - smoothstep(0.15, 0.78, uv.y));
        let tint = mix(vec3<f32>(0.78, 0.89, 1.0), vec3<f32>(1.0, 0.94, 0.82), hash21(cell + 31.7));
        col += tint * star * 0.85;
    }

    // Distant pine treeline silhouette along bottom horizon
    let tx = uv.x * g.logical_size.x * 0.018;
    let ridge = 0.945 - 0.025 * sin(tx * 0.22) - 0.015 * cos(tx * 0.57);
    let tree_h = 0.018 * (0.4 + 0.6 * hash21(vec2<f32>(floor(tx * 2.2), 3.0)));
    let tree_shape = (1.0 - abs(fract(tx * 2.2) - 0.5) * 2.0) * tree_h;
    let skyline = smoothstep(ridge - tree_shape - 0.003, ridge - tree_shape + 0.003, uv.y);
    col = mix(col, vec3<f32>(0.022, 0.048, 0.085), skyline * 0.85);

    return premul(col, 1.0);
}

// -----------------------------------------------------------------------------
// 2. Instanced SDF Primitives (garland needles, bulbs + bloom, snowflakes, Santa)
// -----------------------------------------------------------------------------
struct PrimIn {
    @location(0) p0: vec4<f32>,    // ax, ay, bx, by
    @location(1) p1: vec4<f32>,    // r1, r2, blur, kind (0=capsule, 1=oval/flake, 2=bulb)
    @location(2) color: vec4<f32>, // r, g, b, alpha
}

struct PrimOut {
    @builtin(position) pos: vec4<f32>,
    @location(0) pt: vec2<f32>,    // fragment position in logical points
    @location(1) p0: vec4<f32>,
    @location(2) p1: vec4<f32>,
    @location(3) color: vec4<f32>,
}

@vertex
fn vs_prim(@builtin(vertex_index) vid: u32, inst: PrimIn) -> PrimOut {
    let corner = vec2<f32>(f32(vid & 1u), f32((vid >> 1u) & 1u));
    let kind = inst.p1.w;

    var pt: vec2<f32>;
    if kind < 0.5 {
        // Follow the streak's axis instead of shading its whole bounding box.
        let delta = inst.p0.zw - inst.p0.xy;
        let span = length(delta);
        let axis = select(vec2<f32>(1.0, 0.0), delta / max(span, 0.001), span > 0.001);
        let normal = vec2<f32>(-axis.y, axis.x);
        let pad = inst.p1.x + 0.5 * max(inst.p1.z, 0.65) + 0.75;
        pt = mix(inst.p0.xy, inst.p0.zw, corner.x)
           + pad * (axis * (2.0 * corner.x - 1.0) + normal * (2.0 * corner.y - 1.0));
    } else if kind < 1.5 {
        // Oval / snowflake centered at (ax, ay) with radii (r1, r2) + blur
        let rx = max(inst.p1.x, 0.1);
        let ry = max(inst.p1.y, 0.1);
        let ratio = vec2<f32>(max(1.0, rx / ry), max(1.0, ry / rx));
        let pad = vec2<f32>(rx, ry) + vec2<f32>(0.5 * inst.p1.z) * ratio + vec2<f32>(1.5);
        pt = inst.p0.xy + (2.0 * corner - 1.0) * pad;
    } else {
        // Bulb with radial bloom halo of radius p0.z
        let halo = max(inst.p0.z, max(inst.p1.x, inst.p1.y) + 8.0) + 2.0;
        pt = inst.p0.xy + (2.0 * corner - 1.0) * halo;
    }

    let ndc = (pt / g.logical_size) * 2.0 - 1.0;
    return PrimOut(vec4<f32>(ndc.x, -ndc.y, 0.0, 1.0), pt, inst.p0, inst.p1, inst.color);
}

@fragment
fn fs_prim(in: PrimOut) -> @location(0) vec4<f32> {
    let kind = in.p1.w;
    let aa = max(0.65 / max(g.scale, 1.0), 0.35);

    if kind < 0.5 {
        // Anti-aliased capsule segment
        let ab = in.p0.zw - in.p0.xy;
        let ap = in.pt - in.p0.xy;
        let l2 = dot(ab, ab);
        let t = clamp(dot(ap, ab) / max(l2, 1e-6), 0.0, 1.0);
        let d = length(ap - ab * t);
        let edge = max(in.p1.z, aa);
        let cover = clamp(0.5 + (in.p1.x - d) / edge, 0.0, 1.0);
        if cover <= 0.001 { discard; }
        return premul(in.color.rgb, in.color.a * cover);
    }

    if kind < 1.5 {
        // Anti-aliased oval / soft bokeh snowflake
        let rx = max(in.p1.x, 0.1);
        let ry = max(in.p1.y, 0.1);
        let d_norm = length((in.pt - in.p0.xy) / vec2<f32>(rx, ry));
        let edge = min(rx, ry);
        let blur = max(in.p1.z, aa);
        let cover = clamp(0.5 + (1.0 - d_norm) * edge / blur, 0.0, 1.0);
        // Smooth radial softness for bokeh snowflakes when blur > 1.0
        let smooth_cover = cover * cover * (3.0 - 2.0 * cover);
        let final_c = select(cover, smooth_cover, in.p1.z > 1.0);
        if final_c <= 0.001 { discard; }
        return premul(in.color.rgb, in.color.a * final_c);
    }

    // Kind 2: Volumetric Christmas bulb (halo bloom + lit glass body + filament + glint)
    let rel = in.pt - in.p0.xy;
    let halo_r = max(in.p0.z, 1.0);
    let power = clamp(in.p0.w, 0.0, 1.0);
    let rx = max(in.p1.x, 0.5);
    let ry = max(in.p1.y, 0.5);
    let base_col = in.color.rgb;
    let glow_strength = in.color.a;

    // 1. Soft radial bloom halo
    let hd = length(rel) / halo_r;
    var out_rgb = vec3<f32>(0.0);
    var out_a = 0.0;
    if hd < 1.0 {
        let falloff = exp(-hd * hd * 5.2) * (1.0 - hd * hd);
        let ha = clamp(falloff * glow_strength, 0.0, 0.92);
        out_rgb = base_col * ha;
        out_a = ha;
    }

    // 2. Crisp glass bulb oval
    let bd = length(rel / vec2<f32>(rx, ry));
    let b_cover = clamp(0.5 + (1.0 - bd) * min(rx, ry) / max(aa * 1.1, 0.55), 0.0, 1.0);
    if b_cover > 0.0 {
        let dark_glass = vec3<f32>(0.125, 0.075, 0.13);
        let lit_col = mix(dark_glass, base_col, 0.42 + 0.58 * power);
        // Specular filament highlight near top-left of bulb
        let spec_d = length(rel - vec2<f32>(-0.5, -1.0));
        let spec_r = 0.75 + 0.95 * power;
        let spec = clamp(0.5 + (spec_r - spec_d) / 0.85, 0.0, 1.0) * (0.35 + 0.65 * power);
        let bulb_rgb = mix(lit_col, vec3<f32>(1.0, 0.985, 0.91), spec);
        // Premultiplied over
        out_rgb = bulb_rgb * b_cover + out_rgb * (1.0 - b_cover);
        out_a = b_cover + out_a * (1.0 - b_cover);
    }

    // 3. Crisp 4-point starburst glint on bright peaks
    if power > 0.76 {
        let glint = (power - 0.76) / 0.24;
        let gx = exp(-abs(rel.y) * 1.7) * max(0.0, 1.0 - abs(rel.x) / 6.5);
        let gy = exp(-abs(rel.x) * 1.7) * max(0.0, 1.0 - abs(rel.y) / 7.5);
        let ga = clamp(max(gx * 0.75, gy * 0.90) * glint, 0.0, 0.9);
        if ga > 0.002 {
            let glint_col = vec3<f32>(1.0, 0.975, 0.83);
            out_rgb = glint_col * ga + out_rgb * (1.0 - ga);
            out_a = ga + out_a * (1.0 - ga);
        }
    }

    if out_a <= 0.001 { discard; }
    // Convert accumulated sRGB-premul cleanly (exact when srgb_blend=1; approximate linear when 0)
    if g.srgb_blend > 0.5 {
        return vec4<f32>(min(out_rgb, vec3<f32>(out_a)), out_a);
    } else {
        let straight = clamp(out_rgb / max(out_a, 1e-4), vec3<f32>(0.0), vec3<f32>(1.0));
        return vec4<f32>(pow(straight, vec3<f32>(2.2)) * out_a, out_a);
    }
}

// -----------------------------------------------------------------------------
// 3. Analytical Sculpted Snowbanks & Window-Top Ledges
// -----------------------------------------------------------------------------
struct BankIn {
    @location(0) rect: vec4<f32>,   // left, right, base_y, max_height
    @location(1) params: vec4<f32>, // origin_x, cap_times_fullness, phase, is_roof
}

struct BankOut {
    @builtin(position) pos: vec4<f32>,
    @location(0) pt: vec2<f32>,
    @location(1) rect: vec4<f32>,
    @location(2) params: vec4<f32>,
}

@vertex
fn vs_bank(@builtin(vertex_index) vid: u32, inst: BankIn) -> BankOut {
    let corner = vec2<f32>(f32(vid & 1u), f32((vid >> 1u) & 1u));
    let mn = vec2<f32>(inst.rect.x, inst.rect.z - inst.rect.w - 2.0);
    let mx = vec2<f32>(inst.rect.y, inst.rect.z + 1.0);
    let pt = mix(mn, mx, corner);
    let ndc = (pt / g.logical_size) * 2.0 - 1.0;
    return BankOut(vec4<f32>(ndc.x, -ndc.y, 0.0, 1.0), pt, inst.rect, inst.params);
}

@fragment
fn fs_bank(in: BankOut) -> @location(0) vec4<f32> {
    let left = in.rect.x;
    let right = in.rect.y;
    let base_y = in.rect.z;
    let origin = in.params.x;
    let amp = in.params.y;
    let phase = in.params.z;
    let is_roof = in.params.w > 0.5;

    let x = in.pt.x;
    let u = x - origin;
    var d = amp * (
        0.66
        + 0.15 * sin(u * 0.024 + phase)
        + 0.115 * cos(u * 0.011 - phase)
        + 0.05 * sin(u * 0.077 + phase)
        + 0.025 * cos(u * 0.145)
    );
    if is_roof {
        let taper = clamp(min(x - left, right - x) / 6.0, 0.0, 1.0);
        d *= taper * taper * (3.0 - 2.0 * taper);
    }

    let k = base_y - in.pt.y; // height above base (0 at base, positive upward)
    if k < 0.0 || d <= 0.05 { discard; }

    let aa = max(0.75 / max(g.scale, 1.0), 0.45);
    let cover = clamp((d - k) / aa + 0.5, 0.0, 1.0);
    if cover <= 0.001 { discard; }

    // Crisp icy shading: bright frost rim on top, snowy white middle, cool glacial base
    let top_rim = smoothstep(d - 2.4, d - 0.3, k);
    let base_shadow = 1.0 - smoothstep(0.0, d * 0.32, k);
    var col = vec3<f32>(0.886, 0.945, 0.980); // #e2f1fa
    col = mix(col, vec3<f32>(0.725, 0.845, 0.925), base_shadow * 0.85); // glacial underside
    col = mix(col, vec3<f32>(0.985, 1.0, 1.0), top_rim); // bright frost crest

    // Subtle crystalline sparkle along the crest
    let spark_cell = floor(vec2<f32>(u, k) * 0.45);
    let sr = hash21(spark_cell);
    if sr > 0.96 && k > d * 0.45 {
        let tw = 0.5 + 0.5 * sin(g.time * 2.2 + sr * 50.0);
        col = mix(col, vec3<f32>(1.0, 1.0, 1.0), tw * 0.55);
    }

    return premul(col, cover * 0.95);
}

// -----------------------------------------------------------------------------
// 4. Baked Edge Garland Textured Quads
// -----------------------------------------------------------------------------
@group(1) @binding(0) var edge_tex: texture_2d<f32>;
@group(1) @binding(1) var edge_samp: sampler;

struct TexIn {
    @location(0) rect: vec4<f32>,
}

struct TexOut {
    @builtin(position) pos: vec4<f32>,
    @location(0) uv: vec2<f32>,
}

@vertex
fn vs_tex(@builtin(vertex_index) vid: u32, inst: TexIn) -> TexOut {
    let corner = vec2<f32>(f32(vid & 1u), f32((vid >> 1u) & 1u));
    let pt = mix(inst.rect.xy, inst.rect.zw, corner);
    let ndc = (pt / g.logical_size) * 2.0 - 1.0;
    return TexOut(vec4<f32>(ndc.x, -ndc.y, 0.0, 1.0), corner);
}

@fragment
fn fs_tex(in: TexOut) -> @location(0) vec4<f32> {
    return textureSample(edge_tex, edge_samp, in.uv);
}
