use std::f64::consts::TAU;

pub type Id = u64;

#[derive(Clone, Copy, Debug, Default, PartialEq)]
pub struct Rect {
    pub x: f64,
    pub y: f64,
    pub right: f64,
    pub bottom: f64,
}

#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Window {
    pub id: Id,
    pub r: Rect,
    pub maximized: bool,
}

#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Ledge {
    pub id: Id,
    pub left: f64,
    pub right: f64,
    pub y: f64,
    pub origin: f64,
}

#[derive(Clone, Debug, Default, PartialEq)]
pub struct Layout {
    pub hidden: bool,
    pub ledges: Vec<Ledge>,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Backdrop {
    Clear,
    Frost,
    Night,
}

impl Backdrop {
    pub fn parse(s: &str) -> Option<Self> {
        match s {
            "clear" | "desktop" | "transparent" => Some(Self::Clear),
            "frost" | "dim" | "twilight" => Some(Self::Frost),
            "night" | "aurora" | "sky" => Some(Self::Night),
            _ => None,
        }
    }

    pub fn mode_id(self) -> u32 {
        match self {
            Self::Clear => 0,
            Self::Frost => 1,
            Self::Night => 2,
        }
    }
}

pub const WEATHER_MODES: [(&str, &str); 8] = [
    ("flurries", "Flurries"),
    ("steady", "Steady snow"),
    ("heavy", "Heavy snow"),
    ("blizzard", "Blizzard"),
    ("powder", "Powder puff"),
    ("diamond", "Diamond dust"),
    ("globe", "Snow globe"),
    ("insane", "Insane"),
];

pub const LIGHT_MODES: [(&str, &str); 16] = [
    ("classic", "Classic show"),
    ("twinkle", "Gentle twinkle"),
    ("warm", "Warm white"),
    ("candy", "Candy cane"),
    ("aurora", "Aurora"),
    ("cascade", "Snow cascade"),
    ("rainbow", "Rainbow chase"),
    ("fireplace", "Fireplace"),
    ("stars", "Star sparkle"),
    ("bells", "Christmas bells"),
    ("tour", "Grand tour"),
    ("cyber", "Cyberfrost"),
    ("peppermint", "Peppermint swirl"),
    ("fireice", "Fire & ice"),
    ("rave", "Holiday rave"),
    ("meteor", "Meteor shower"),
];

pub const LIGHT_COUNT: usize = LIGHT_MODES.len();

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Options {
    pub intensity: u8,
    pub ledges: bool,
    pub greenery: bool,
    pub sleigh: bool,
    pub lights: u8,
    pub tricks: bool,
    pub characters: bool,
    pub potato: bool,
}

impl Default for Options {
    fn default() -> Self {
        Self {
            intensity: 1,
            ledges: true,
            greenery: true,
            sleigh: true,
            lights: 0,
            tricks: true,
            characters: true,
            potato: false,
        }
    }
}

impl Options {
    /// Bit-compatible with `src/modes.hpp` so existing settings keep working.
    pub fn pack(self) -> i32 {
        (self.intensity as i32 & 3)
            | if self.ledges { 4 } else { 0 }
            | if self.greenery { 8 } else { 0 }
            | if self.sleigh { 16 } else { 0 }
            | ((self.lights as i32 & 15) << 5)
            | (((self.intensity as i32) & 4) << 7)
            | if self.tricks { 0 } else { 1024 }
            | if self.characters { 0 } else { 2048 }
            | if self.potato { 4096 } else { 0 }
    }

    pub fn unpack(v: i32) -> Self {
        if !(0..8192).contains(&v) {
            return Self::default();
        }
        let intensity = ((v & 3) | ((v >> 7) & 4)) as u8;
        let lights = ((v >> 5) & 15) as u8;
        Self {
            intensity,
            ledges: (v & 4) != 0,
            greenery: (v & 8) != 0,
            sleigh: (v & 16) != 0,
            lights,
            tricks: (v & 1024) == 0,
            characters: (v & 2048) == 0,
            potato: (v & 4096) != 0,
        }
    }

    // Both Standard and pre-whiteout Rune read the shared file as a single
    // integer. Keep it compatible, including every opt-out, on every save.
    pub fn standard(self) -> Self {
        Self {
            intensity: if self.intensity == 7 {
                3
            } else {
                self.intensity
            },
            lights: self.lights.min(10),
            ..self
        }
    }

    pub fn from_settings(shared: &str, extra: Option<&str>) -> Self {
        let Ok(base) = shared.trim().parse::<i32>() else {
            return Self::default();
        };
        // Ignore stale Rune-only modes after another edition changes settings.
        if let Some(full) = extra.and_then(|v| v.trim().parse::<i32>().ok())
            && (0..8192).contains(&full)
        {
            let opt = Self::unpack(full);
            if opt.standard().pack() == base {
                return opt;
            }
        }
        Self::unpack(base)
    }

    pub fn set_lights(&mut self, mode: u8) {
        self.lights = mode.min((LIGHT_COUNT - 1) as u8);
        self.greenery = true;
    }

    pub fn select(&mut self, key: &str) -> bool {
        if let Some(i) = WEATHER_MODES.iter().position(|(k, _)| *k == key) {
            self.intensity = i as u8;
            return true;
        }
        if let Some(i) = LIGHT_MODES.iter().position(|(k, _)| *k == key) {
            self.set_lights(i as u8);
            return true;
        }
        false
    }
}

pub fn snow_density(intensity: u8) -> f64 {
    const DENSITY: [f64; 8] = [0.46, 1.0, 1.85, 2.6, 0.72, 1.45, 1.32, 5.4];
    DENSITY.get(intensity as usize).copied().unwrap_or(1.0)
}

/// Top-left coordinates. Windows arrive in front-to-back order.
/// Clips each roof ledge against all nearer windows.
pub fn layout(screen: Rect, work: Rect, windows: &[Window], scale: f64) -> Layout {
    let mut out = Layout::default();
    let mut above: Vec<Rect> = Vec::new();
    for &win in windows {
        let r = win.r;
        if r.right <= screen.x
            || r.x >= screen.right
            || r.bottom <= screen.y
            || r.y >= screen.bottom
        {
            continue;
        }
        if !win.maximized
            && r.x <= screen.x + 1.0
            && r.right >= screen.right - 1.0
            && r.y <= screen.y + 1.0
            && r.bottom >= screen.bottom - 1.0
        {
            out.hidden = true;
            out.ledges.clear();
            break;
        }
        if r.y > work.y + 8.0 * scale
            && r.y < work.bottom - 15.0 * scale
            && r.right - r.x >= 90.0 * scale
            && r.bottom - r.y >= 48.0 * scale
        {
            let mut parts = vec![Ledge {
                id: win.id,
                left: work.x.max(r.x + 6.0 * scale),
                right: work.right.min(r.right - 6.0 * scale),
                y: r.y,
                origin: r.x,
            }];
            for &q in &above {
                if q.y > r.y || q.bottom < r.y - 8.0 * scale {
                    continue;
                }
                let mut rest = Vec::with_capacity(parts.len());
                for p in parts {
                    if q.right <= p.left || q.x >= p.right {
                        rest.push(p);
                        continue;
                    }
                    let mut l = p;
                    let mut h = p;
                    l.right = q.x;
                    h.left = q.right;
                    if l.right - l.left >= 12.0 * scale {
                        rest.push(l);
                    }
                    if h.right - h.left >= 12.0 * scale {
                        rest.push(h);
                    }
                }
                parts = rest;
                if parts.is_empty() {
                    break;
                }
            }
            for mut p in parts {
                if p.right - p.left >= 12.0 * scale {
                    p.left -= work.x;
                    p.right -= work.x;
                    p.y -= work.y;
                    p.origin -= work.x;
                    out.ledges.push(p);
                }
            }
        }
        above.push(r);
    }
    out
}

#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Rgb(pub f32, pub f32, pub f32);

impl Rgb {
    pub const fn hex(v: u32) -> Self {
        Self(
            ((v >> 16) & 255) as f32 / 255.0,
            ((v >> 8) & 255) as f32 / 255.0,
            (v & 255) as f32 / 255.0,
        )
    }

    pub fn lerp(self, other: Self, t: f32) -> Self {
        Self(
            self.0 + (other.0 - self.0) * t,
            self.1 + (other.1 - self.1) * t,
            self.2 + (other.2 - self.2) * t,
        )
    }
}

#[derive(Clone, Copy, Debug)]
pub struct Bulb {
    pub color: Rgb,
    pub power: f32,
}

fn wave(cycles: f64) -> f64 {
    0.5 + 0.5 * (TAU * cycles).cos()
}

fn dissolve(a: Bulb, b: Bulb, fade: f64) -> Bulb {
    let fade = (fade.clamp(0.0, 1.0).powi(2) * (3.0 - 2.0 * fade.clamp(0.0, 1.0))) as f32;
    Bulb {
        color: a.color.lerp(b.color, fade),
        power: a.power + (b.power - a.power) * fade,
    }
}

fn classic_bulb(index: i32, distance: f64, time: f64) -> Bulb {
    const FESTIVE: [Rgb; 6] = [
        Rgb::hex(0xff3356),
        Rgb::hex(0xffc239),
        Rgb::hex(0x22ed94),
        Rgb::hex(0x51bfff),
        Rgb::hex(0xff608c),
        Rgb::hex(0xffdd75),
    ];
    const FROST: [Rgb; 4] = [
        Rgb::hex(0x52caff),
        Rgb::hex(0xd8fbff),
        Rgb::hex(0x9b83ff),
        Rgb::hex(0x4af7dc),
    ];
    let t = time.rem_euclid(24.0);
    let pulse = |cycles: f64| -> f32 {
        let peak = wave(cycles);
        (peak * peak) as f32
    };
    let pattern = |scene: i32| -> Bulb {
        match scene {
            0 => Bulb {
                color: FESTIVE[index.rem_euclid(6) as usize],
                power: pulse(index as f64 / 10.0 - t * 1.25),
            },
            1 => Bulb {
                color: if (index / 2) % 2 != 0 {
                    Rgb::hex(0x1af595)
                } else {
                    Rgb::hex(0xff2445)
                },
                power: pulse((index / 2) as f64 * 0.5 - t),
            },
            2 => Bulb {
                color: FROST[index.rem_euclid(4) as usize],
                power: pulse(distance / 15.0 - t),
            },
            _ => {
                let spark =
                    pulse(index as f64 * 0.381966 + t * (0.75 + 0.125 * (index % 5) as f64));
                Bulb {
                    color: if index % 3 != 0 {
                        Rgb::hex(0xffb331)
                    } else {
                        Rgb::hex(0xffebaf)
                    },
                    power: spark * spark,
                }
            }
        }
    };
    let scene = (t / 6.0) as i32;
    let a = pattern(scene);
    let fade = t - (6 * scene) as f64 - 5.0;
    if fade <= 0.0 {
        return a;
    }
    dissolve(a, pattern((scene + 1) % 4), fade)
}

/// Shared light modes from `src/lights.hpp` and the five Rune additions. `mode` indexes `LIGHT_MODES`.
pub fn light_scene(mode: u8, index: i32, distance: f64, t: f64) -> Bulb {
    match mode {
        1 => {
            // Gentle twinkle
            const PASTEL: [Rgb; 4] = [
                Rgb::hex(0xff6962),
                Rgb::hex(0xffd275),
                Rgb::hex(0x83e0c7),
                Rgb::hex(0xffe7a2),
            ];
            Bulb {
                color: PASTEL[index.rem_euclid(4) as usize],
                power: (0.48 + 0.16 * wave(index as f64 * 0.381966 + t * 0.22)) as f32,
            }
        }
        2 => Bulb {
            color: Rgb::hex(0xffdc98),
            power: 0.74,
        },
        3 => {
            // Candy cane
            let stripe = wave(index as f64 / 9.0 - t * 0.6);
            let red = ((stripe - 0.25) * 2.0).clamp(0.0, 1.0) as f32;
            Bulb {
                color: Rgb::hex(0xfff6de).lerp(Rgb::hex(0xff1039), red),
                power: (0.6 + 0.36 * stripe) as f32,
            }
        }
        4 => {
            // Aurora
            let fold =
                wave(index as f64 / 41.0 - t * 0.12 + 0.22 * wave(index as f64 / 17.0 + t * 0.08));
            let tint = Rgb::hex(0x9270ff).lerp(Rgb::hex(0x29ffc1), fold as f32);
            let shimmer = wave(index as f64 / 13.0 + t * 0.32);
            Bulb {
                color: tint.lerp(Rgb::hex(0xbafffa), (0.4 * shimmer) as f32),
                power: (0.29 + 0.42 * fold + 0.28 * shimmer) as f32,
            }
        }
        5 => {
            // Snow cascade
            let phase = distance / 21.0 - t * 0.68;
            let mut crest = wave(phase);
            crest *= crest;
            let tail = wave(phase + 0.18);
            Bulb {
                color: Rgb::hex(0x5298ff).lerp(Rgb::hex(0xeaffff), crest as f32),
                power: (0.12 + 0.68 * crest * crest + 0.2 * tail) as f32,
            }
        }
        6 => {
            // Rainbow chase
            const SPECTRUM: [Rgb; 7] = [
                Rgb::hex(0xff285a),
                Rgb::hex(0xff962a),
                Rgb::hex(0xffea60),
                Rgb::hex(0x44f885),
                Rgb::hex(0x37d7ff),
                Rgb::hex(0x847aff),
                Rgb::hex(0xff65e3),
            ];
            let mut p = index as f64 / 5.0 - t * 2.0;
            p -= 7.0 * (p / 7.0).floor();
            let k = p as i32 % 7;
            Bulb {
                color: SPECTRUM[k.rem_euclid(7) as usize].lerp(
                    SPECTRUM[(k + 1).rem_euclid(7) as usize],
                    (p - p.floor()) as f32,
                ),
                power: (0.45 + 0.55 * wave(p)) as f32,
            }
        }
        7 => {
            // Fireplace
            let ember = 0.48 * wave(index as f64 * 0.072 - t * 0.47)
                + 0.31 * wave(index as f64 * 0.31 + t * 0.81)
                + 0.21 * wave(index as f64 * 0.81 - t * 1.19);
            Bulb {
                color: Rgb::hex(0xff3510).lerp(Rgb::hex(0xffd165), ember as f32),
                power: (0.18 + 0.81 * ember) as f32,
            }
        }
        8 => {
            // Star sparkle
            let mut star = wave(index as f64 * 0.381966 + t * (0.28 + 0.053 * (index % 5) as f64));
            star *= star;
            star *= star;
            star *= star;
            Bulb {
                color: Rgb::hex(0xffb343).lerp(Rgb::hex(0xfffbee), star as f32),
                power: (0.21 + 0.79 * star) as f32,
            }
        }
        9 => {
            // Christmas bells
            let beat = distance / 32.0 - t * 0.42;
            let chime = |phase: f64| {
                let mut v = wave(phase);
                v *= v;
                v * v * v
            };
            let first = chime(beat);
            let second = chime(beat + 0.31);
            Bulb {
                color: Rgb::hex(0xf21f45).lerp(Rgb::hex(0xffdf79), first as f32),
                power: (0.21 + 0.78 * first + 0.51 * second) as f32,
            }
        }
        10 => {
            // Grand tour: six seconds per preset over 84 seconds.
            const ORDER: [u8; 14] = [6, 3, 11, 7, 13, 9, 12, 2, 5, 15, 4, 8, 14, 1];
            let tt = t.max(0.0).rem_euclid(84.0);
            let k = (tt / 6.0) as usize;
            let local = tt - 6.0 * k as f64;
            let a = light_scene(ORDER[k % 14], index, distance, local + 2.0);
            if local <= 4.0 {
                return a;
            }
            let b = light_scene(ORDER[(k + 1) % 14], index, distance, local - 4.0);
            dissolve(a, b, (local - 4.0) * 0.5)
        }
        11 => {
            // Cyberfrost: electric cyan, neon magenta, and glacial white wave.
            let pulse = wave(index as f64 / 12.0 - t * 1.15);
            let sub = wave(index as f64 / 5.0 + t * 0.45);
            let base = Rgb::hex(0x00f0ff).lerp(Rgb::hex(0xff2a9d), pulse as f32);
            let glint = (sub * sub * sub) as f32;
            Bulb {
                color: base.lerp(Rgb::hex(0xe8fbff), glint * 0.65),
                power: (0.35 + 0.45 * pulse as f32 + 0.2 * glint).min(1.0),
            }
        }
        12 => {
            // Peppermint swirl: 3-color candy-apple, mint, and snow barber-pole.
            let p = (index as f64 / 3.0 - t * 1.4).rem_euclid(3.0);
            let palette = [Rgb::hex(0xff143c), Rgb::hex(0xfff8ee), Rgb::hex(0x26f7a3)];
            let k = p.floor() as usize % 3;
            let f = (p - p.floor()) as f32;
            let glint = wave(index as f64 * 0.381966 + t * 0.85);
            Bulb {
                color: palette[k].lerp(palette[(k + 1) % 3], f * f * (3.0 - 2.0 * f)),
                power: (0.48 + 0.52 * glint * glint) as f32,
            }
        }
        13 => {
            // Fire & ice: blazing embers and arctic frost colliding from center.
            let w1 = wave(distance / 18.0 - t * 0.72);
            let w2 = wave(distance / 14.0 + t * 0.54);
            let fire = Rgb::hex(0xff3b14).lerp(Rgb::hex(0xffcc44), w1 as f32);
            let ice = Rgb::hex(0x1e78ff).lerp(Rgb::hex(0x9cf6ff), w2 as f32);
            let mix_t = wave(index as f64 / 16.0 + t * 0.28) as f32;
            let clash = (w1 * w2).sqrt() as f32;
            Bulb {
                color: fire.lerp(ice, mix_t).lerp(Rgb::hex(0xffffff), clash * 0.35),
                power: 0.28 + 0.72 * clash,
            }
        }
        14 => {
            // Holiday rave: smooth beat-synced neon festive pulse & color waves.
            const RAVE: [Rgb; 6] = [
                Rgb::hex(0xff1e56),
                Rgb::hex(0x00ffa3),
                Rgb::hex(0xffe600),
                Rgb::hex(0x00d9ff),
                Rgb::hex(0xb84dff),
                Rgb::hex(0xff6b00),
            ];
            let phase = (t * 0.8 + index as f64 / 7.0).rem_euclid(6.0);
            let k = phase.floor() as usize % 6;
            let f = (phase - phase.floor()) as f32;
            let smooth_f = f * f * (3.0 - 2.0 * f);
            let c = RAVE[k].lerp(RAVE[(k + 1) % 6], smooth_f);
            let beat = wave(t * 1.15 - index as f64 * 0.08);
            let kick = (beat * beat * beat) as f32;
            Bulb {
                color: c.lerp(Rgb::hex(0xffffff), kick * 0.35),
                power: 0.25 + 0.75 * kick,
            }
        }
        15 => {
            // Meteor shower: bright shooting-star comets streaking around the border.
            let pos = (index as f64 / 28.0 - t * 0.55).rem_euclid(1.0);
            // Smooth rise over first 16% so the comet head glides smoothly at 30+ fps.
            let rise = (pos / 0.16).clamp(0.0, 1.0);
            let smooth_rise = rise * rise * (3.0 - 2.0 * rise);
            // Let the head light up before fading the tail.
            let decay = (pos - 0.16).max(0.0);
            let tail = smooth_rise * (-decay * 5.5).exp();
            let head = smooth_rise * (-decay * 12.0).exp();
            let col = Rgb::hex(0x7a5cff)
                .lerp(Rgb::hex(0x4ecbff), (tail * 0.85) as f32)
                .lerp(Rgb::hex(0xfff7d6), head as f32);
            Bulb {
                color: col,
                power: (0.12 + 0.88 * tail) as f32,
            }
        }
        _ => classic_bulb(index, distance, t),
    }
}

pub fn christmas_light(index: i32, side_count: i32, top_count: i32, time: f64, mode: u8) -> Bulb {
    let distance = (index as f64 - side_count as f64 - (top_count as f64 - 1.0) * 0.5).abs();
    light_scene(mode, index, distance, time)
}

#[derive(Clone, Copy, Debug)]
pub struct Flake {
    pub x: f64,
    pub y: f64,
    pub z: f64,
    pub phase: f64,
    pub speed: f64,
    pub vx: f64,
    pub vy: f64,
}

#[derive(Clone, Copy, Debug)]
pub struct Bank {
    pub id: Id,
    pub age: f64,
}

struct Rng(u64);

impl Rng {
    fn new(seed: u64) -> Self {
        Self(seed ^ 0x9e37_79b9_7f4a_7c15)
    }

    fn next_u64(&mut self) -> u64 {
        // SplitMix64: fast, zero-dependency, great statistical quality.
        self.0 = self.0.wrapping_add(0x9e37_79b9_7f4a_7c15);
        let mut z = self.0;
        z = (z ^ (z >> 30)).wrapping_mul(0xbf58_476d_1ce4_e5b9);
        z = (z ^ (z >> 27)).wrapping_mul(0x94d0_49bb_1331_11eb);
        z ^ (z >> 31)
    }

    fn next_f64(&mut self) -> f64 {
        (self.next_u64() >> 11) as f64 * (1.0 / ((1u64 << 53) as f64))
    }
}

pub struct Storm {
    pub width: f64,
    pub height: f64,
    pub time: f64,
    pub age: f64,
    pub wind_phase: f64,
    pub visit: f64,
    pub trick: u8,
    pub trick_seed: f64,
    pub parade_at: f64,
    pub parade_x: f64,
    pub scene: u8,
    rng: Rng,
    pub flakes: Vec<Flake>,
    pub roofs: Vec<Ledge>,
    pub banks: Vec<Bank>,
}

impl Storm {
    pub fn new(width: f64, height: f64, seed: u64) -> Self {
        let mut rng = Rng::new(seed);
        let wind_phase = rng.next_f64() * TAU;
        let visit = 10.0 + rng.next_f64() * 6.0;
        let parade_at = 5.0 + rng.next_f64() * 4.0;
        let mut storm = Self {
            width: width.max(1.0),
            height: height.max(1.0),
            time: 0.0,
            age: 0.0,
            wind_phase,
            visit,
            trick: 0,
            trick_seed: 0.0,
            parade_at,
            parade_x: 0.5,
            scene: 0,
            rng,
            flakes: Vec::new(),
            roofs: Vec::new(),
            banks: Vec::new(),
        };
        storm.plan_flight(visit);
        storm.plan_parade(parade_at);
        storm
    }

    pub fn resize(&mut self, width: f64, height: f64) {
        let w = width.max(1.0);
        let h = height.max(1.0);
        if (self.width - w).abs() < 0.5 && (self.height - h).abs() < 0.5 {
            return;
        }
        let sx = w / self.width;
        let sy = h / self.height;
        self.width = w;
        self.height = h;
        for f in &mut self.flakes {
            f.x = (f.x * sx).rem_euclid(w);
            f.y = (f.y * sy).clamp(-4.0, h);
        }
    }

    pub fn set_roofs(&mut self, incoming: Vec<Ledge>) {
        self.roofs = incoming;
        let mut next: Vec<Bank> = Vec::new();
        for p in &self.roofs {
            if next.iter().any(|b| b.id == p.id) {
                continue;
            }
            next.push(Bank {
                id: p.id,
                age: self.roof_age(p.id),
            });
        }
        self.banks = next;
    }

    pub fn roof_age(&self, id: Id) -> f64 {
        self.banks
            .iter()
            .find(|b| b.id == id)
            .map(|b| b.age)
            .unwrap_or(0.0)
    }

    pub fn ground_amplitude(&self) -> f64 {
        (self.height * 0.02).min(30.0) * (1.0 - (-self.age / 36.0).exp())
    }

    // Match fs_bank so the performers stand on the local snow surface.
    pub fn ground_depth(&self, x: f64) -> f64 {
        let phase = self.wind_phase;
        self.ground_amplitude()
            * (0.66
                + 0.15 * (x * 0.024 + phase).sin()
                + 0.115 * (x * 0.011 - phase).cos()
                + 0.05 * (x * 0.077 + phase).sin()
                + 0.025 * (x * 0.145).cos())
    }

    pub fn clear(&mut self) {
        self.age = 0.0;
        for b in &mut self.banks {
            b.age = 0.0;
        }
    }

    // Pick a different act once per visit, never on individual frames.
    fn plan_flight(&mut self, when: f64) {
        self.visit = when;
        self.trick_seed = self.rng.next_f64();
        self.trick = 1 + (self.trick + (5.0 * self.rng.next_f64()) as u8) % 6;
    }

    pub const PARADE_DURATION: f64 = 12.0;

    fn plan_parade(&mut self, when: f64) {
        self.parade_at = when;
        self.parade_x = 0.23 + 0.54 * self.rng.next_f64();
        self.scene = (self.scene + 1 + (2.0 * self.rng.next_f64()) as u8) % 3;
    }

    pub fn party(&mut self) {
        self.plan_parade(self.time);
    }

    pub fn send_sleigh(&mut self) {
        self.plan_flight(self.time);
    }

    pub fn flight(&self) -> f64 {
        (self.time - self.visit) / 18.0
    }

    pub fn step(&mut self, seconds: f64, opt: Options) {
        let dt = seconds.clamp(0.0, 0.1);
        self.time += dt;
        if self.time > self.visit + 18.0 {
            let next = self.time + 40.0 + 65.0 * self.rng.next_f64();
            self.plan_flight(next);
        }
        if self.time > self.parade_at + Self::PARADE_DURATION {
            let next = self.time + 24.0 + 42.0 * self.rng.next_f64();
            self.plan_parade(next);
        }
        let factor = snow_density(opt.intensity);
        self.age = (self.age + dt * factor).min(150.0);
        for b in &mut self.banks {
            b.age = (b.age + dt * factor).min(100.0);
        }
        let w = self.width;
        let h = self.height;
        let max_flakes = if opt.intensity == 7 {
            11_000.0
        } else {
            5_500.0
        };
        let mut count = (w * h * factor / 3800.0).clamp(20.0, max_flakes) as usize;
        if opt.potato {
            count = (count / 3).clamp(12, if opt.intensity == 7 { 650 } else { 360 });
        }
        if self.flakes.len() > count {
            self.flakes.truncate(count);
        }
        while self.flakes.len() < count {
            let z = self.rng.next_f64();
            let speed = (20.0 + z * 56.0) * (0.8 + 0.4 * self.rng.next_f64());
            self.flakes.push(Flake {
                x: self.rng.next_f64() * w,
                y: self.rng.next_f64() * h,
                z,
                phase: self.rng.next_f64() * TAU,
                speed,
                vx: 0.0,
                vy: speed,
            });
        }

        let breeze = 9.0
            + 13.0 * (self.time * 0.23 + self.wind_phase).sin()
            + 5.0 * (self.time * 0.61).sin();
        let squall =
            0.5 + 0.5 * (self.time * 1.31 + self.wind_phase + 0.7 * (0.48 * self.time).sin()).sin();
        let cell_width = w / (2.0 * (w / (2.0 * h)).round().max(1.0));
        let cell_height = h / (h / cell_width).round().max(1.0);
        let shake = 0.5 + 0.5 * (0.81 * self.time + self.wind_phase).cos();
        let spin = 190.0_f64.min(0.9 * cell_width.min(cell_height)) * (0.3 + 0.7 * shake * shake);
        let t = self.time;
        let intensity = opt.intensity;
        let gust = 0.5 + 0.5 * (t * 2.15 + self.wind_phase + 0.9 * (0.73 * t).sin()).sin();
        for f in &mut self.flakes {
            let last = f.y;
            let sway = (t * (0.7 + 0.5 * f.z) + f.phase).sin();
            let mut vx = breeze * (0.6 + 0.7 * f.z) + sway * (9.0 + f.z * 10.0);
            let mut vy = f.speed * (1.0 + 0.08 * (t * 1.4 + f.phase).sin());
            match intensity {
                3 => {
                    let band = 0.5 + 0.5 * (f.y / 105.0 - t * 1.9 + self.wind_phase).sin();
                    vx += (100.0 + 245.0 * squall + 95.0 * band) * (0.42 + 0.72 * f.z);
                    vy *= 1.45 + 0.75 * band;
                }
                4 => {
                    vx = 0.7 * vx + 14.0 * sway;
                    vy *= 0.58 + 0.14 * (t * 1.6 + f.phase).cos();
                }
                5 => {
                    vx *= 0.62;
                    vy *= 0.47;
                }
                6 => {
                    let u = std::f64::consts::PI * f.x / cell_width
                        + self.wind_phase
                        + 0.4 * (t * 0.6).sin();
                    let v = std::f64::consts::PI * f.y.max(0.0) / cell_height;
                    let current = spin * (0.72 + 0.43 * f.z);
                    vx = 0.42 * vx + current * u.sin() * v.cos();
                    vy = 0.55 * vy - current * (cell_height / cell_width) * u.cos() * v.sin();
                }
                7 => {
                    // Insane whiteout: howling multi-band squalls + violent turbulence.
                    let band1 = 0.5 + 0.5 * (f.y / 85.0 - t * 2.8 + self.wind_phase).sin();
                    let band2 = 0.5 + 0.5 * (f.y / 42.0 + t * 3.7 - self.wind_phase * 1.3).cos();
                    let eddy = (f.x * 0.013 + t * 2.9 + f.phase).sin();
                    vx += (260.0 + 520.0 * gust + 210.0 * band1 + 110.0 * band2)
                        * (0.48 + 0.92 * f.z);
                    vy = vy * (2.05 + 1.15 * band1) + 45.0 * eddy * (0.3 + f.z);
                }
                _ => {}
            }
            f.vx = vx;
            f.vy = vy;
            f.x += dt * vx;
            if f.x < 0.0 || f.x >= w {
                f.x -= (f.x / w).floor() * w;
            }
            f.y += dt * vy;
            let mut landed = f.y > h;
            if !landed && opt.ledges && f.z < 0.75 {
                for p in &self.roofs {
                    if last < p.y && f.y >= p.y && f.x >= p.left && f.x <= p.right {
                        landed = true;
                        break;
                    }
                }
            }
            if landed {
                f.x = self.rng.next_f64() * w;
                f.y = if self.rng.next_f64() < 0.22 {
                    self.rng.next_f64() * h
                } else {
                    -4.0
                };
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn options_roundtrip() {
        for v in 0..8192 {
            let opt = Options::unpack(v);
            let weather = (v & 3) + if v & 512 != 0 { 4 } else { 0 };
            let lights = (v >> 5) & 15;
            assert_eq!(opt.pack(), v);
            assert_eq!(opt.intensity, weather as u8);
            assert_eq!(opt.lights, lights as u8);
            assert_eq!(opt.tricks, v & 1024 == 0);
            assert_eq!(opt.characters, v & 2048 == 0);
        }
        assert_eq!(Options::unpack(-1), Options::default());
        assert_eq!(Options::unpack(9999), Options::default());
        let mut opt = Options::default();
        for (i, &(key, _)) in WEATHER_MODES.iter().enumerate() {
            assert!(opt.select(key));
            assert_eq!(opt.intensity as usize, i);
        }
        for (i, &(key, _)) in LIGHT_MODES.iter().enumerate() {
            assert!(opt.select(key));
            assert_eq!(opt.lights as usize, i);
        }
        assert!(opt.select("twinkle"));
        assert_eq!(opt.lights, 1);
        assert!(opt.select("blizzard"));
        assert_eq!(opt.intensity, 3);
        assert!(opt.select("tour"));
        assert_eq!(opt.lights, 10);
        assert_eq!(opt.pack(), 351);
        assert_eq!(Options::unpack(351), opt);
        assert!(opt.select("insane"));
        assert_eq!(opt.intensity, 7);
        assert!(opt.select("cyber"));
        assert_eq!(opt.lights, 11);
        assert_eq!(Options::unpack(opt.pack()), opt);
        assert!(opt.select("meteor"));
        assert_eq!(opt.lights, 15);
        assert_eq!(Options::unpack(opt.pack()), opt);
    }

    #[test]
    fn settings_preserve_standard_preferences() {
        for packed in 0..8192 {
            let opt = Options::unpack(packed);
            let base = opt.standard().pack().to_string();
            let extra = packed.to_string();
            assert_eq!(Options::from_settings(&base, Some(&extra)), opt);
            let legacy = Options::from_settings(&base, None);
            assert!(legacy.intensity <= 6 && legacy.lights <= 10);
            let flags = 4 | 8 | 16 | 1024 | 2048 | 4096;
            assert_eq!(legacy.pack() & flags, packed & flags);
            if opt.intensity != 7 && opt.lights <= 10 {
                assert_eq!(legacy, opt);
            }
        }
        assert_eq!(Options::from_settings("351\n", Some("1023\n")).pack(), 1023);
        for invalid in ["1023", "8192", "abc", "-1", ""] {
            assert_eq!(
                Options::from_settings("29\n", Some(invalid)),
                Options::default()
            );
        }
    }

    #[test]
    fn whiteout_limits_and_wind_survive_resizing_and_mode_changes() {
        let mut storm = Storm::new(3840.0, 2160.0, 81);
        let mut opt = Options::default();
        assert!(opt.select("insane"));
        storm.step(0.033, opt);
        assert_eq!(storm.flakes.len(), 11_000);
        assert!(storm.flakes.iter().any(|f| f.vx > 500.0));
        opt.potato = true;
        storm.step(0.1, opt);
        assert_eq!(storm.flakes.len(), 650);
        storm.resize(9.0, 14.0);
        for _ in 0..90 {
            storm.step(0.1, opt);
            for f in &storm.flakes {
                assert!((0.0..storm.width).contains(&f.x));
                assert!(f.y.is_finite() && f.vx.is_finite() && f.vy.is_finite());
            }
        }
        storm.resize(3840.0, 2160.0);
        assert!(opt.select("steady"));
        storm.step(0.033, opt);
        assert_eq!(storm.flakes.len(), 360);
    }

    #[test]
    fn sleigh_visits_use_all_six_stunts_without_repeating() {
        let mut storm = Storm::new(1920.0, 1080.0, 42);
        let mut seen = [false; 6];
        for _ in 0..96 {
            let last = storm.trick;
            storm.send_sleigh();
            assert_ne!(last, storm.trick);
            seen[storm.trick as usize - 1] = true;
        }
        assert!(seen.into_iter().all(|s| s));
    }

    #[test]
    fn layout_occlusion_and_fullscreen() {
        let left = Rect {
            x: -1920.0,
            y: 0.0,
            right: 0.0,
            bottom: 1080.0,
        };
        let right = Rect {
            x: 0.0,
            y: 0.0,
            right: 2560.0,
            bottom: 1440.0,
        };
        let work = Rect {
            x: -1920.0,
            y: 0.0,
            right: 0.0,
            bottom: 1040.0,
        };
        let full = Window {
            id: 1,
            r: right,
            maximized: false,
        };
        let front = Window {
            id: 2,
            r: Rect {
                x: -1000.0,
                y: 50.0,
                right: -800.0,
                bottom: 800.0,
            },
            maximized: false,
        };
        let back = Window {
            id: 3,
            r: Rect {
                x: -1400.0,
                y: 200.0,
                right: 220.0,
                bottom: 800.0,
            },
            maximized: false,
        };
        let a = layout(left, work, &[full, front, back], 1.0);
        assert!(!a.hidden && a.ledges.len() == 3);
        assert_eq!(a.ledges[1].right, 920.0);
        assert_eq!(a.ledges[2].left, 1120.0);
        assert_eq!(a.ledges[2].right, 1920.0);
        assert!(layout(right, right, &[full], 1.0).hidden);
        let max_win = Window {
            maximized: true,
            ..full
        };
        assert!(!layout(right, right, &[max_win], 1.0).hidden);
    }

    #[test]
    fn light_show_continuity() {
        let matches = |a: Bulb, b: Bulb| a.color == b.color && (a.power - b.power).abs() < 1e-6;
        let at = |i: i32, t: f64, m: u8| christmas_light(i, 40, 80, t, m);
        for mode in 1..=15u8 {
            let mut changes = false;
            let mut peak = 0.0_f32;
            for i in 0..160 {
                let mut prev = at(i, 0.0, mode);
                let frames = if mode == 10 { 84 * 30 } else { 10 * 30 };
                for frame in 1..=frames {
                    let next = at(i, frame as f64 / 30.0, mode);
                    peak = peak.max(next.power);
                    assert!((0.0..=1.0).contains(&next.power));
                    assert!((next.power - prev.power).abs() < 0.2);
                    for (a, b) in [
                        (prev.color.0, next.color.0),
                        (prev.color.1, next.color.1),
                        (prev.color.2, next.color.2),
                    ] {
                        assert!(
                            (a - b).abs() * 255.0 < 40.0,
                            "mode={mode} i={i} frame={frame} a={a} b={b} diff={}",
                            (a - b).abs() * 255.0
                        );
                    }
                    if !matches(prev, next) {
                        changes = true;
                    }
                    prev = next;
                }
                if mode == 10 {
                    assert!(matches(prev, at(i, 0.0, mode)));
                }
            }
            assert_eq!(changes, mode != 2);
            if mode == 15 {
                assert!(peak > 0.95, "the meteor head must reach glint intensity");
            }
        }
        const ORDER: [u8; 14] = [6, 3, 11, 7, 13, 9, 12, 2, 5, 15, 4, 8, 14, 1];
        for (k, &mode) in ORDER.iter().enumerate() {
            for i in [0, 40, 79, 119, 159] {
                assert!(matches(at(i, 6.0 * k as f64 + 3.0, 10), at(i, 5.0, mode)));
            }
        }
        for i in 0..160 {
            for mode in [5, 9] {
                assert!(matches(at(i, 3.5, mode), at(159 - i, 3.5, mode)));
            }
            for t in (6..=84).step_by(6) {
                let before = at(i, t as f64 - 1e-10, 10);
                let after = at(i, t as f64, 10);
                assert!((before.power - after.power).abs() < 1e-5);
                assert!((before.color.0 - after.color.0).abs() < 1e-5);
                assert!((before.color.1 - after.color.1).abs() < 1e-5);
                assert!((before.color.2 - after.color.2).abs() < 1e-5);
            }
        }
        for i in [39, 119] {
            assert!(matches(at(i, 1.25, 6), at(i + 1, 1.35, 6)));
        }
        for i in 0..160 {
            let mut prev = at(i, 0.0, 0).power;
            for frame in 1..=720 {
                let p = at(i, frame as f64 / 30.0, 0).power;
                assert!((0.0..=1.0).contains(&p) && (p - prev).abs() < 0.3);
                prev = p;
            }
        }
    }

    #[test]
    fn storm_steps_cleanly() {
        let mut storm = Storm::new(1920.0, 1040.0, 42);
        storm.set_roofs(vec![Ledge {
            id: 3,
            left: 500.0,
            right: 760.0,
            y: 100.0,
            origin: 500.0,
        }]);
        let opt = Options::default();
        for _ in 0..1200 {
            storm.step(0.05, opt);
        }
        for f in &storm.flakes {
            assert!(f.x >= 0.0 && f.x < 1920.0 && f.y <= 1040.0 && f.y >= -4.0);
        }
        assert!(storm.roof_age(3) > 0.0);
        storm.clear();
        assert_eq!(storm.age, 0.0);
        assert_eq!(storm.roof_age(3), 0.0);
    }
}
