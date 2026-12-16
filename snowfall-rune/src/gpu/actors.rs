//! Winter visits from src/parade.hpp and src/sleigh.hpp in logical pixels.
use super::{Options, Prim, Rgb, Storm};
use std::f64::consts::TAU;

pub(super) fn draw(out: &mut Vec<Prim>, storm: &Storm, opt: Options) {
    let flight = storm.flight();
    if opt.sleigh && flight > 0.0 && flight < 1.0 {
        let route = Route::new(storm, if opt.tricks { storm.trick } else { 0 });
        let d = flight * (route.width + TAU * route.radius);
        if opt.tricks {
            match storm.trick {
                2 => route.comet(out, d, flight, storm.time),
                3 => route.presents(out, flight, storm.trick_seed),
                5 => route.rainbow_trail(out, d, flight, storm.time),
                6 => {
                    route.presents(out, flight, storm.trick_seed);
                    route.fireworks(out, flight, storm.trick_seed, storm.time);
                }
                _ => {}
            }
        }
        push_santa(out, &route, d, storm.time);
    }
    let t = storm.time - storm.parade_at;
    if opt.characters && (0.0..Storm::PARADE_DURATION).contains(&t) {
        parade(out, storm, t);
    }
}

fn ease(t: f64) -> f64 {
    let t = t.clamp(0.0, 1.0);
    t * t * (3.0 - 2.0 * t)
}

type Point = (f64, f64);

fn line(out: &mut Vec<Prim>, a: Point, b: Point, width: f32, color: Rgb, alpha: f32) {
    out.push(Prim::capsule(
        a.0 as f32, a.1 as f32, b.0 as f32, b.1 as f32, width, color, alpha,
    ));
}

struct Route {
    width: f64,
    height: f64,
    center: f64,
    radius: f64,
    roll_turns: f64,
    wave_boost: f64,
}

impl Route {
    fn new(storm: &Storm, trick: u8) -> Self {
        Self {
            width: storm.width + 200.0,
            height: storm.height,
            center: 0.4 + 0.2 * storm.trick_seed,
            radius: if trick == 4 {
                (storm.width * 0.15).min(storm.height * 0.105).min(118.0)
            } else {
                0.0
            },
            roll_turns: match trick {
                1 => 1.0,
                5 => 2.0,
                _ => 0.0,
            },
            wave_boost: if trick == 5 { 1.0 } else { 0.0 },
        }
    }

    fn roll(&self, d: f64) -> f64 {
        if self.roll_turns > 0.0 {
            self.roll_turns * TAU * ease(0.5 + (d / self.width - self.center) / 0.28)
        } else {
            0.0
        }
    }

    fn at(&self, d: f64) -> Point {
        let mut x = d;
        let mut dy = 0.0;
        if self.radius > 0.0 {
            let angle = ((d - self.width * self.center) / self.radius).clamp(0.0, TAU);
            x += self.radius * (angle.sin() - angle);
            dy = self.radius * (angle.cos() - 1.0);
        }
        let amp = 0.052 + 0.036 * self.wave_boost;
        let freq = 8.0 + 4.0 * self.wave_boost;
        let mut y = self.height * (0.22 + amp * (freq * x / self.width).sin());
        if self.radius > 0.0 {
            y = y.max(2.0 * self.radius + 49.0);
        }
        y -= (self.height * 0.045).min(48.0) * (1.0 - self.roll(d).cos());
        (x - 100.0, y + dy)
    }

    // Each deer takes the turn before the sleigh. Project its own local
    // coordinates along the path tangent and around the roll axis.
    fn frame(&self, d: f64) -> impl Fn(f64, f64, f64) -> Point + use<> {
        let (x, y) = self.at(d);
        let (a, b) = self.at(d - 0.5);
        let (c, e) = self.at(d + 0.5);
        let (dy, dx) = (e - b).atan2(c - a).sin_cos();
        let (sin, cos) = self.roll(d).sin_cos();
        let size = 1.0 + 0.14 * sin;
        move |u, v, z| {
            let v = cos * v - sin * z;
            (x + size * (dx * u - dy * v), y + size * (dy * u + dx * v))
        }
    }

    fn comet(&self, out: &mut Vec<Prim>, d: f64, flight: f64, time: f64) {
        let power = ease((0.32 - (flight - self.center).abs()) / 0.1);
        if power == 0.0 {
            return;
        }
        for i in (0..=48).rev() {
            let u = i as f64 / 48.0;
            let q = ((1.0 - u) * power) as f32;
            let (x, y) = self.at(d - 23.0 - 205.0 * u * power);
            let flicker = (19.0 * u - 9.0 * time).sin() + 0.6 * (31.0 * u - 14.0 * time).sin();
            let y = y + 8.0 + (2.0 + 8.0 * u) * flicker;
            for (r, color, a, blur) in [
                (4.0 + 9.0 * q, 0xff441b, 0.34 * q, 12.0),
                (1.0 + 5.0 * q, 0xff8f19, 0.82 * q, 4.0),
                (0.5 + 3.0 * q, 0xffed98, q * q, 1.7),
            ] {
                out.push(Prim::oval(
                    x as f32,
                    y as f32,
                    r,
                    r,
                    Rgb::hex(color),
                    a,
                    blur,
                ));
            }
        }
        for i in 0..34 {
            let age = (i as f64 * 0.618034 + time * (0.64 + 0.05 * (i % 5) as f64)).rem_euclid(1.0);
            let (x, y) = self.at(d - 21.0 - age * 224.0 * power);
            let ey = y + 7.0 + age * (28.0 * (83.0 * i as f64).sin() + 10.0 * age);
            let r = (1.7 - age) as f32;
            let color = if i % 2 == 1 { 0xffbc32 } else { 0xfff7d6 };
            out.push(Prim::oval(
                x as f32,
                ey as f32,
                r,
                r,
                Rgb::hex(color),
                (power * (1.0 - age)) as f32,
                0.8,
            ));
        }
    }

    fn presents(&self, out: &mut Vec<Prim>, flight: f64, seed: f64) {
        let colors = [0xe1274c, 0x018961, 0x6860d7, 0x007bb2, 0xefab27, 0xc21848];
        for (i, color) in colors.into_iter().enumerate() {
            let launch = self.center + (i as f64 - 2.5) * 0.049;
            let age = (flight - launch) * 18.0;
            if !(0.0..2.65).contains(&age) {
                continue;
            }
            let (x, y) = self.at(launch * self.width);
            let x =
                x - 13.0 + age * (self.width / 40.0 - 19.0 + 6.0 * (7.0 * seed + i as f64).sin());
            let y = y - 8.0 - (60 + 10 * (i % 3)) as f64 * age + 65.0 * age * age;
            let dir = if i % 2 == 0 { 1.0 } else { -1.0 };
            let (s, c) = (age * dir * (1.6 + 0.3 * i as f64)).sin_cos();
            let pt = |u: f64, v: f64| (x + c * u - s * v, y + s * u + c * v);
            let alpha = ease((2.65 - age) / 0.65) as f32;
            for j in (-4..=4).step_by(2) {
                line(
                    out,
                    pt(-5.0, j as f64),
                    pt(5.0, j as f64),
                    2.4,
                    Rgb::hex(color),
                    alpha,
                );
            }
            line(out, pt(-5.0, -4.0), pt(5.0, -4.0), 3.1, Rgb::hex(color), alpha);
            let ribbon = Rgb::hex(if i % 2 == 1 { 0xffdc68 } else { 0xfff6e4 });
            line(out, pt(-5.0, 0.0), pt(5.0, 0.0), 1.5, ribbon, alpha);
            line(out, pt(0.0, -5.0), pt(0.0, 5.0), 1.8, ribbon, alpha);
            for side in [-3.0, 3.0] {
                line(out, pt(0.0, -5.0), pt(side, -8.0), 1.3, ribbon, alpha);
                line(out, pt(side, -8.0), pt(side, -5.0), 1.2, ribbon, alpha);
                line(out, pt(side, -5.0), pt(0.0, -5.0), 1.2, ribbon, alpha);
            }
            for k in 1..=5 {
                let t = age - k as f64 * 0.055;
                if t <= 0.0 {
                    continue;
                }
                let sx = (x + 5.0 * (i as f64 + k as f64 + age * 4.0).sin()) as f32;
                let sy = (y + (t - age) * (65.0 * (t + age) - 60.0 - 10.0 * (i % 3) as f64)) as f32;
                out.push(Prim::oval(
                    sx,
                    sy,
                    1.0,
                    1.0,
                    Rgb::hex(0xffda70),
                    alpha * (0.9 - 0.14 * k as f32),
                    0.8,
                ));
            }
        }
    }

    fn rainbow_trail(&self, out: &mut Vec<Prim>, d: f64, flight: f64, time: f64) {
        const BANDS: [u32; 7] = [
            0xff2a55, 0xff8c1a, 0xffe838, 0x26f784, 0x24d4ff, 0x7b61ff, 0xff5ce1,
        ];
        let power = ease((0.36 - (flight - self.center).abs()) / 0.12);
        if power == 0.0 {
            return;
        }
        for i in (0..=40).rev() {
            let u = i as f64 / 40.0;
            let q = ((1.0 - u) * power) as f32;
            let (x, y) = self.at(d - 22.0 - 230.0 * u * power);
            let wave_y = 6.0 * (12.0 * u - 7.0 * time).sin();
            for (b_idx, &hex) in BANDS.iter().enumerate() {
                let offset = (b_idx as f64 - 3.0) * (3.2 + 2.4 * u);
                out.push(Prim::oval(
                    x as f32,
                    (y + 5.0 + offset + wave_y) as f32,
                    2.6 + 3.2 * q,
                    1.9 + 1.8 * q,
                    Rgb::hex(hex),
                    0.46 * q,
                    3.2,
                ));
            }
        }
        for i in 0..28 {
            let age = (i as f64 * 0.618034 + time * 0.85).rem_euclid(1.0);
            let (x, y) = self.at(d - 18.0 - age * 235.0 * power);
            let sy = y + 5.0 + 18.0 * (i as f64 * 2.3 + time * 4.0).sin() * age;
            let hex = BANDS[i % BANDS.len()];
            out.push(Prim::oval(
                x as f32,
                sy as f32,
                1.5,
                1.5,
                Rgb::hex(hex),
                (power * (1.0 - age)) as f32,
                1.0,
            ));
        }
    }

    fn fireworks(&self, out: &mut Vec<Prim>, flight: f64, seed: f64, time: f64) {
        const COLORS: [u32; 5] = [0xff2e63, 0x08d9d6, 0xffde59, 0x9b5de5, 0x52ff7f];
        for burst in 0..4 {
            let launch = self.center - 0.14 + burst as f64 * 0.095;
            let age = (flight - launch) * 14.0;
            if !(0.0..2.2).contains(&age) {
                continue;
            }
            let (bx, by) = self.at(launch * self.width);
            let cx = bx - 28.0 + 18.0 * (seed * 11.0 + burst as f64).sin();
            let cy = by - 24.0 - 26.0 * (burst % 2) as f64 - 18.0 * age + 14.0 * age * age;
            let radius = 8.0 + 46.0 * ease(age / 1.4);
            let fade = ease((2.2 - age) / 0.8) as f32;
            let primary = Rgb::hex(COLORS[burst % COLORS.len()]);
            let secondary = Rgb::hex(COLORS[(burst + 2) % COLORS.len()]);

            for s in 0..16 {
                let ang = s as f64 * (TAU / 16.0) + seed * 3.0 + burst as f64 * 0.4;
                let (sa, ca) = ang.sin_cos();
                let px = cx + ca * radius;
                let py = cy + sa * radius;
                let tx = cx + ca * (radius * 0.62);
                let ty = cy + sa * (radius * 0.62);
                let col = if s % 2 == 0 { primary } else { secondary };
                line(out, (tx, ty), (px, py), 1.8, col, fade * 0.85);
                out.push(Prim::oval(
                    px as f32,
                    py as f32,
                    2.2,
                    2.2,
                    Rgb::hex(0xfff9d6),
                    fade,
                    2.2,
                ));
            }
            // Inner shimmer ring
            let inner = radius * 0.48;
            for s in 0..8 {
                let ang = s as f64 * (TAU / 8.0) + time * 1.5;
                let (sa, ca) = ang.sin_cos();
                out.push(Prim::oval(
                    (cx + ca * inner) as f32,
                    (cy + sa * inner) as f32,
                    1.5,
                    1.5,
                    primary,
                    fade * 0.75,
                    1.6,
                ));
            }
        }
    }
}

fn push_santa(out: &mut Vec<Prim>, route: &Route, d: f64, t: f64) {
    const RED: Rgb = Rgb::hex(0xb42134);
    const GOLD: Rgb = Rgb::hex(0xffce71);
    const DEER: Rgb = Rgb::hex(0x874531);
    const FUR: Rgb = Rgb::hex(0xfff6e4);
    const GREEN: Rgb = Rgb::hex(0x41744f);
    const SKIN: Rgb = Rgb::hex(0xf3b68b);
    const DARK: Rgb = Rgb::hex(0x422d28);
    const ANTLER: Rgb = Rgb::hex(0x583224);

    let body = route.frame(d);
    let side = if route.roll(d).cos() >= 0.0 { 1.0 } else { -1.0 };
    let stroke = |out: &mut Vec<Prim>, u, v, a, b, width, color| {
        line(out, body(u, v, 0.0), body(a, b, 0.0), width, color, 1.0);
    };
    let shape = |out: &mut Vec<Prim>, u, v, rx, ry, color| {
        let (x, y) = body(u, v, 0.0);
        out.push(Prim::oval(x as f32, y as f32, rx, ry, color, 1.0, 0.75));
    };
    let runner = |out: &mut Vec<Prim>, z: f64, color: Rgb| {
        line(out, body(-19.0, 15.0, z), body(18.0, 15.0, z), 2.0, color, 1.0);
        line(out, body(18.0, 15.0, z), body(23.0, 11.0, z), 2.0, color, 1.0);
        for x in [-10.0, 12.0] {
            line(out, body(x, 8.0, z), body(x - 2.0, 15.0, z), 2.0, color, 1.0);
        }
    };

    // Glowing gold stardust trail
    for k in 0..16 {
        let (x, y) = route.at(d - 28.0 - 5.2 * k as f64);
        let sx = x as f32;
        let sy = (y + (11.0 + 4.5 * (k as f64 * 0.8 + t * 3.2).sin())) as f32;
        let a = (0.85 - k as f32 * 0.05).max(0.05);
        out.push(Prim::oval(sx, sy, 3.5, 3.5, GOLD, a * 0.35, 3.0));
        out.push(Prim::oval(sx, sy, 1.2, 1.2, Rgb::hex(0xfff4c2), a, 0.8));
    }

    // Far sleigh runner behind hull
    runner(out, -side * 7.0, Rgb::hex(0xac6525));

    // Sack + Santa
    shape(out, -14.0, -3.0, 10.0, 11.0, GREEN);
    stroke(out, 2.0, -3.0, 2.0, -9.0, 20.0, RED);
    shape(out, 4.0, -18.0, 6.0, 6.0, SKIN);
    shape(out, 6.0, -14.0, 6.0, 6.0, FUR);
    stroke(out, -2.0, -22.0, 7.0, -23.0, 6.0, RED);
    stroke(out, -2.0, -22.0, -9.0, -18.0, 4.0, RED);
    shape(out, -10.0, -17.0, 2.5, 2.5, FUR);
    stroke(out, -2.0, -20.0, 10.0, -21.0, 2.5, FUR);
    shape(out, 8.0, -18.0, 1.0, 1.0, DARK);

    // Sleigh body + gold trim + near runner + reins
    let hull = |u: f64, v: f64| body(u, v, side * 6.0);
    line(out, hull(-19.0, 2.0), hull(15.0, 2.0), 16.0, RED, 1.0);
    line(out, hull(-23.0, -6.0), hull(-18.0, 4.0), 6.0, RED, 1.0);
    line(out, hull(15.0, 3.0), hull(20.0, -4.0), 5.0, RED, 1.0);
    line(out, hull(-20.0, 0.0), hull(17.0, 0.0), 2.0, GOLD, 1.0);
    runner(out, side * 7.0, GOLD);
    let mut rein = body(11.0, -6.0, 0.0);
    for i in 1..=10 {
        let end = route.frame(d + 11.0 + 6.0 * i as f64)(0.0, -6.0 - 0.05 * (i * i) as f64, 0.0);
        line(out, rein, end, 1.0, GOLD, 1.0);
        rein = end;
    }

    // Reindeer team (Rudolph in front with glowing red nose!)
    for i in 0..2 {
        let deer = route.frame(d + 39.0 + i as f64 * 31.0);
        let b = -5.0 - i as f64 * 3.0 + 2.0 * (t * 5.0 + i as f64).sin();
        let pt = |u: f64, v: f64, z: f64| deer(u, v + b, z);
        let stroke = |out: &mut Vec<Prim>, u, v, c, d, width, color| {
            line(out, pt(u, v, 0.0), pt(c, d, 0.0), width, color, 1.0);
        };
        let shape = |out: &mut Vec<Prim>, u, v, rx, ry, color| {
            let (x, y) = pt(u, v, 0.0);
            out.push(Prim::oval(x as f32, y as f32, rx, ry, color, 1.0, 0.75));
        };
        // 3D legs behind torso
        for leg in [-1.0, 1.0] {
            for pair in [-1.0, 1.0] {
                let reach = leg * (7.0 + pair * 4.0 * (t * 7.0 + i as f64).sin());
                let knee = pt(reach, 6.0, pair * 3.0);
                let hoof = pt(reach - 3.0, 10.0, pair * 4.0);
                line(out, pt(leg * 5.0, 1.0, pair * 2.0), knee, 2.0, DEER, 1.0);
                line(out, knee, hoof, 1.7, DEER, 1.0);
                out.push(Prim::oval(
                    hoof.0 as f32,
                    hoof.1 as f32,
                    1.1,
                    1.1,
                    Rgb::hex(0x3a2920),
                    1.0,
                    0.75,
                ));
            }
        }
        stroke(out, -4.0, 0.0, 4.0, 0.0, 10.0, DEER);
        shape(out, -9.0, -2.0, 2.0, 1.7, FUR);
        stroke(out, 5.0, 0.0, 9.0, -9.0, 5.0, DEER);
        stroke(out, 9.5, -10.0, 12.5, -10.0, 7.0, DEER);
        stroke(out, 9.0, -11.0, 5.0, -18.0, 1.5, ANTLER);
        stroke(out, 7.0, -14.0, 2.0, -15.0, 1.4, ANTLER);
        stroke(out, 10.0, -12.0, 11.0, -17.0, 1.3, ANTLER);
        shape(out, 12.0, -11.0, 1.0, 0.9, FUR);
        if i == 1 {
            // Rudolph glowing nose!
            let (x, y) = pt(16.0, -10.0, 0.0);
            out.push(Prim::bulb(
                x as f32,
                y as f32,
                [2.0, 1.8],
                11.0,
                0.95,
                Rgb::hex(0xff3848),
                0.65,
            ));
        } else {
            shape(out, 16.0, -10.0, 1.8, 1.6, Rgb::hex(0x412f2a));
        }
    }
}

fn parade(out: &mut Vec<Prim>, storm: &Storm, t: f64) {
    let scale = 1.45_f64.min(storm.width / 210.0).min(storm.height / 125.0);
    let base = storm.height - 2.0 * scale;
    let ground = |x: f64| base - 0.8 * storm.ground_depth(x);
    if storm.scene == 2 {
        let p = t / Storm::PARADE_DURATION;
        let x = (p + 0.14 * (TAU * p).sin()) * (storm.width + 140.0 * scale) - 70.0 * scale;
        Actor {
            out,
            x,
            y: ground(x),
            scale,
        }
        .bandit(t);
        let x = x - 102.0 * scale;
        Actor {
            out,
            x,
            y: ground(x),
            scale: scale * 0.88,
        }
        .dance(10.0 * t, -1);
    } else {
        let rise = ease(t.min(Storm::PARADE_DURATION - t) / 1.4);
        let center = (storm.width * storm.parade_x).clamp(96.0 * scale, storm.width - 96.0 * scale);
        let beat = t * 6.9;
        for i in [-1.0, 0.0, 1.0] {
            let x = center + scale * (i * 58.0 + 9.0 * (beat * 0.5).sin());
            let y = ground(x) + 76.0 * scale * (1.0 - rise);
            let size = if i == 0.0 { 1.0 } else { 0.85 };
            let offset = if storm.scene == 0 { 0.0 } else { i * 1.2 };
            Actor {
                out,
                x,
                y,
                scale: scale * size,
            }
            .dance(beat + offset, i as i32);
        }
    }
}

struct Actor<'a> {
    out: &'a mut Vec<Prim>,
    x: f64,
    y: f64,
    scale: f64,
}

const INK: u32 = 0x14243c;
const WHITE: u32 = 0xfffcf4;
const GOLD: u32 = 0xffbd45;

impl Actor<'_> {
    fn pt(&self, u: f64, v: f64) -> Point {
        (self.x + u * self.scale, self.y + v * self.scale)
    }

    fn oval(&mut self, u: f64, v: f64, rx: f64, ry: f64, color: u32) {
        let (x, y) = self.pt(u, v);
        self.out.push(Prim::oval(
            x as f32,
            y as f32,
            (self.scale * rx) as f32,
            (self.scale * ry) as f32,
            Rgb::hex(color),
            1.0,
            0.85,
        ));
    }

    fn stroke(&mut self, u: f64, v: f64, a: f64, b: f64, width: f64, color: u32) {
        line(
            self.out,
            self.pt(u, v),
            self.pt(a, b),
            (self.scale * width) as f32,
            Rgb::hex(color),
            1.0,
        );
    }

    fn dance(&mut self, beat: f64, kind: i32) {
        let snowman = kind == 0;
        let coat = if snowman { 0xb5d9ea } else { INK };
        let scarf = match kind {
            0 => 0xe53248,
            -1 => 0x16bdab,
            _ => 0xbc5799,
        };
        let swing = beat.sin();
        let lean = 4.0 * swing;
        let lift = 4.0 * (-(2.0 * beat).cos()).max(0.0);
        let hip = -15.0 - 3.0 * swing.abs() - lift;
        let head = hip - if snowman { 23.0 } else { 18.0 };
        let face = lean * 1.25;
        for d in [-1.0, 1.0] {
            let kick = (swing * d).max(0.0);
            self.oval(
                d * (7.0 + 7.0 * kick),
                -2.0 - 9.0 * kick - lift,
                6.0,
                3.0,
                if snowman { INK } else { GOLD },
            );
            let elbow = hip - 6.0 + d * 8.0 * swing;
            let (width, arm) = if snowman { (2.6, 0x733125) } else { (7.0, INK) };
            self.stroke(
                lean + 8.0 * d,
                hip - 5.0,
                lean + 18.0 * d,
                elbow,
                width,
                arm,
            );
            self.stroke(
                lean + 18.0 * d,
                elbow,
                lean + 21.0 * d,
                elbow - 5.0,
                width,
                arm,
            );
            if snowman {
                self.oval(lean + d * 21.0, elbow - 6.0, 4.0, 4.5, scarf);
                self.stroke(
                    lean + d * 18.0,
                    elbow - 2.0,
                    lean + d * 22.0,
                    elbow,
                    2.2,
                    WHITE,
                );
            }
        }
        self.oval(lean, hip, 15.0, 15.0, coat);
        self.oval(
            lean - 1.0,
            hip - 1.0,
            if snowman { 13.7 } else { 10.0 },
            13.5,
            WHITE,
        );
        self.oval(face, head, 13.0, 12.0, coat);
        if snowman {
            for dy in [-5.0, 0.0, 5.0] {
                self.oval(face, hip + dy, 1.6, 1.6, INK);
            }
            self.oval(face - 0.7, head - 1.0, 12.2, 11.0, WHITE);
            for i in [-2.0, -1.0, 0.0, 1.0, 2.0] {
                self.oval(face + 2.0 * i, head + 6.0 - 0.45 * i * i, 0.85, 0.85, INK);
            }
            self.stroke(face - 13.0, head - 9.0, face + 13.0, head - 9.0, 4.0, INK);
            self.stroke(
                face,
                head - 14.0,
                face + swing * 2.0,
                head - 18.0,
                15.0,
                INK,
            );
            self.stroke(face - 7.0, head - 13.0, face + 7.0, head - 13.0, 3.0, scarf);
            self.oval(face + 7.0, head - 14.0, 2.2, 2.2, GOLD);
        } else {
            for d in [-4.0, 4.0] {
                self.oval(face + d, head + 1.0, 6.0, 8.0, WHITE);
            }
            self.oval(face, head - 9.0, 11.0, 7.0, scarf);
            self.stroke(face - 11.0, head - 8.0, face + 11.0, head - 8.0, 4.0, WHITE);
            self.oval(face - 3.0 * swing, head - 16.0, 3.6, 3.6, WHITE);
        }
        for d in [-1.0, 1.0] {
            self.oval(face + d * 4.0, head - 1.0, 1.4, 1.9, INK);
            self.oval(face + d * 7.0, head + 2.0, 2.2, 1.4, 0xff9b91);
        }
        self.stroke(
            face - 1.0,
            head + 1.0,
            face + if snowman { 6.0 } else { 1.0 },
            head + 2.0,
            3.0,
            0xff8b21,
        );
        self.stroke(
            face - 10.0,
            head + 10.0,
            face + 9.0,
            head + 10.0,
            5.0,
            scarf,
        );
        self.stroke(
            face - 7.0,
            head + 10.0,
            face - 17.0,
            head + 13.0 + 4.0 * beat.cos(),
            4.5,
            scarf,
        );
        self.stroke(face - 7.0, head + 8.0, face - 7.0, head + 12.0, 2.0, GOLD);
    }

    fn bandit(&mut self, t: f64) {
        let a = t * 13.0;
        let hop = 6.0 * a.sin().abs();
        let plum = 0x653c89;
        let lavender = 0xbc91d3;
        for i in (0..=8).rev() {
            let color = if i / 2 % 2 == 1 { plum } else { lavender };
            let i = i as f64;
            self.oval(
                -10.0 - 3.6 * i,
                -14.0 - hop - 1.3 * i + 3.0 * (a - 0.36 * i).sin(),
                6.0,
                5.0 + 0.4 * i,
                color,
            );
        }
        for d in [-1.0, 1.0] {
            self.stroke(
                -5.0 * d,
                -14.0 - hop,
                d * (-8.0 + a.sin() * 11.0),
                -3.0 - hop - 3.0 * (d * a.cos()).max(0.0),
                6.0,
                INK,
            );
        }
        self.oval(-3.0, -16.0 - hop, 14.0, 11.0, plum);
        self.oval(3.0, -14.0 - hop, 8.0, 7.0, lavender);
        let h = -32.0 - hop;
        for x in [-7.0, 13.0] {
            self.oval(x, h - 8.0, 5.0, 6.0, plum);
            self.oval(x, h - 8.0, 3.0, 3.0, 0xf4acac);
        }
        self.oval(3.0, h, 15.0, 12.0, lavender);
        for d in [-6.0, 6.0] {
            self.oval(5.0 + d, h, 7.0, 5.0, INK);
            self.oval(6.0 + d, h - 1.0, 2.0, 2.4, WHITE);
            self.oval(7.0 + d, h - 1.0, 1.0, 1.4, INK);
        }
        self.oval(6.0, h + 5.0, 7.0, 4.0, WHITE);
        self.oval(8.0, h + 3.0, 3.0, 2.0, INK);
        self.stroke(-8.0, h + 9.0, 11.0, h + 9.0, 4.0, 0x28d5bc);
        let gift = -14.0 - hop + 2.0 * (2.0 * a).sin();
        for y in -6..=7 {
            self.stroke(12.0, gift + y as f64, 28.0, gift + y as f64, 1.6, 0xe02949);
        }
        self.stroke(20.0, gift - 7.0, 20.0, gift + 7.0, 3.0, GOLD);
        self.stroke(12.0, gift, 28.0, gift, 2.0, GOLD);
        for x in [17.0, 23.0] {
            self.oval(x, gift - 8.0, 3.5, 2.4, GOLD);
        }
        self.stroke(4.0, gift + 1.0, 13.0, gift + 3.0, 6.0, plum);
        self.oval(14.0, gift + 3.0, 3.0, 3.0, INK);
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn render(storm: &Storm, opt: Options) -> Vec<Prim> {
        let mut out = Vec::new();
        draw(&mut out, storm, opt);
        for p in &out {
            assert!(
                p.p0.iter()
                    .chain(&p.p1)
                    .chain(&p.color)
                    .all(|v| v.is_finite())
            );
        }
        out
    }

    #[test]
    fn each_sleigh_trick_changes_the_flight_and_can_be_disabled() {
        let mut storm = Storm::new(640.0, 360.0, 42);
        storm.send_sleigh();
        storm.time = 9.0;
        storm.trick_seed = 0.5;
        let mut opt = Options {
            characters: false,
            tricks: false,
            ..Options::default()
        };
        let plain = render(&storm, opt);
        assert!(!plain.is_empty());
        opt.tricks = true;
        let mut scenes = vec![plain];
        for trick in 1..=6 {
            storm.trick = trick;
            let frame = render(&storm, opt);
            assert!(!frame.is_empty());
            for other in &scenes {
                assert_ne!(
                    bytemuck::cast_slice::<_, u8>(&frame),
                    bytemuck::cast_slice::<_, u8>(other)
                );
            }
            scenes.push(frame);
        }
        opt.sleigh = false;
        assert!(render(&storm, opt).is_empty());
    }

    #[test]
    fn extended_tricks_render_across_the_whole_flight() {
        let mut storm = Storm::new(1920.0, 1080.0, 42);
        storm.send_sleigh();
        let opt = Options {
            characters: false,
            ..Options::default()
        };
        for trick in [5, 6] {
            storm.trick = trick;
            for seed in [0.0, 0.5, 1.0] {
                storm.trick_seed = seed;
                for progress in [0.001, 0.25, 0.5, 0.75, 0.999] {
                    storm.time = storm.visit + 18.0 * progress;
                    assert!(!render(&storm, opt).is_empty());
                }
            }
        }
    }

    #[test]
    fn loop_returns_to_entry_point() {
        let storm = Storm::new(640.0, 360.0, 42);
        let route = Route::new(&storm, 4);
        let entry = route.width * route.center;
        let (x, y) = route.at(entry);
        let apex = route.at(entry + TAU * route.radius * 0.5);
        let end = route.at(entry + TAU * route.radius);
        assert!((end.0 - x).abs() < 1e-6 && (end.1 - y).abs() < 1e-6);
        assert!((y - apex.1 - 2.0 * route.radius).abs() < 1e-6);
    }

    #[test]
    fn party_changes_scene_and_respects_character_switch_and_duration() {
        let mut storm = Storm::new(1280.0, 720.0, 42);
        let mut opt = Options {
            sleigh: false,
            ..Options::default()
        };
        assert!(render(&storm, opt).is_empty());
        let previous = storm.scene;
        storm.party();
        assert_ne!(storm.scene, previous);
        storm.time = 6.0;
        for scene in 0..=2 {
            storm.scene = scene;
            let frame = render(&storm, opt);
            assert!(
                frame
                    .iter()
                    .any(|p| (0.0..1280.0).contains(&p.p0[0]) && (580.0..720.0).contains(&p.p0[1]))
            );
        }
        opt.characters = false;
        assert!(render(&storm, opt).is_empty());
        opt.characters = true;
        storm.time = Storm::PARADE_DURATION;
        assert!(render(&storm, opt).is_empty());
        storm.step(0.05, opt);
        assert!((24.0..=66.0).contains(&(storm.parade_at - storm.time)));
    }
}
