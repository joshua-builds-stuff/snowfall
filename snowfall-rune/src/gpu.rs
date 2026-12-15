use std::f64::consts::PI;
use std::sync::{Arc, Mutex};

use bytemuck::{Pod, Zeroable};
use rune::compose::{Compositor, DeviceKey, Frame};
use rune::wgpu;

use crate::hypr::{self, Snapshot};
use crate::snow::{Backdrop, Ledge, Options, Rgb, Storm, christmas_light};

pub const EFFECT_SLOT: u32 = 1;

#[repr(C)]
#[derive(Clone, Copy, Pod, Zeroable)]
struct Globals {
    logical_size: [f32; 2],
    time: f32,
    srgb_blend: f32,
    backdrop_mode: u32,
    scale: f32,
    _pad0: u32,
    _pad1: u32,
}

#[repr(C)]
#[derive(Clone, Copy, Pod, Zeroable)]
struct Prim {
    p0: [f32; 4],
    p1: [f32; 4],
    color: [f32; 4],
}

impl Prim {
    fn capsule(x1: f32, y1: f32, x2: f32, y2: f32, thickness: f32, rgb: Rgb, alpha: f32) -> Self {
        Self {
            p0: [x1, y1, x2, y2],
            p1: [thickness * 0.5, 0.0, 0.9, 0.0],
            color: [rgb.0, rgb.1, rgb.2, alpha],
        }
    }

    fn oval(x: f32, y: f32, rx: f32, ry: f32, rgb: Rgb, alpha: f32, blur: f32) -> Self {
        Self {
            p0: [x, y, 0.0, 0.0],
            p1: [rx, ry, blur, 1.0],
            color: [rgb.0, rgb.1, rgb.2, alpha],
        }
    }

    fn bulb(
        x: f32,
        y: f32,
        rx: f32,
        ry: f32,
        halo: f32,
        power: f32,
        rgb: Rgb,
        glow: f32,
    ) -> Self {
        Self {
            p0: [x, y, halo, power],
            p1: [rx, ry, 0.0, 2.0],
            color: [rgb.0, rgb.1, rgb.2, glow],
        }
    }
}

#[repr(C)]
#[derive(Clone, Copy, Pod, Zeroable)]
struct BankInst {
    rect: [f32; 4],
    params: [f32; 4],
}

/// Shared control state synchronized across all display overlays.
pub struct SharedConfig {
    pub options: Options,
    pub paused: bool,
    pub backdrop: Backdrop,
    pub screensaver: bool,
    pub clear_seq: u64,
    pub sleigh_seq: u64,
    pub snapshot: Snapshot,
    pub snapshot_seq: u64,
    pub quit_requested: bool,
}

impl SharedConfig {
    pub fn new(options: Options, screensaver: bool, backdrop: Backdrop) -> Self {
        Self {
            options,
            paused: false,
            backdrop,
            screensaver,
            clear_seq: 0,
            sleigh_seq: 0,
            snapshot: Snapshot::default(),
            snapshot_seq: 0,
            quit_requested: false,
        }
    }
}

/// Per-overlay Rune view state (keeps optional clock string + screensaver pointer tracking).
pub struct OverlayState {
    pub screensaver: bool,
    pub show_clock: bool,
    pub clock_time: String,
    pub clock_date: String,
    pub start_anchor: Option<(f32, f32)>,
    pub launched_at: std::time::Instant,
    pub shared: Arc<Mutex<SharedConfig>>,
}

impl OverlayState {
    pub fn new(screensaver: bool, show_clock: bool, shared: Arc<Mutex<SharedConfig>>) -> Self {
        let (clock_time, clock_date) = format_local_clock();
        Self {
            screensaver,
            show_clock,
            clock_time,
            clock_date,
            start_anchor: None,
            launched_at: std::time::Instant::now(),
            shared,
        }
    }
}

pub fn format_local_clock() -> (String, String) {
    // Use libc::localtime_r so we have zero extra date/time crates.
    let mut now: libc::time_t = 0;
    let mut tm: libc::tm = unsafe { std::mem::zeroed() };
    unsafe {
        libc::time(&mut now);
        libc::localtime_r(&now, &mut tm);
    }
    let mut tbuf = [0u8; 32];
    let mut dbuf = [0u8; 64];
    let tlen = unsafe {
        libc::strftime(
            tbuf.as_mut_ptr() as *mut libc::c_char,
            tbuf.len(),
            c"%I:%M %p".as_ptr(),
            &tm,
        )
    };
    let dlen = unsafe {
        libc::strftime(
            dbuf.as_mut_ptr() as *mut libc::c_char,
            dbuf.len(),
            c"%A, %B %-d".as_ptr(),
            &tm,
        )
    };
    let time_s = String::from_utf8_lossy(&tbuf[..tlen]).trim_start_matches('0').to_string();
    let date_s = String::from_utf8_lossy(&dbuf[..dlen]).to_string();
    (time_s, date_s)
}

struct Pipelines {
    key: DeviceKey,
    format: wgpu::TextureFormat,
    bg_pipeline: wgpu::RenderPipeline,
    prim_pipeline: wgpu::RenderPipeline,
    bank_pipeline: wgpu::RenderPipeline,
    globals_buf: wgpu::Buffer,
    globals_bg: wgpu::BindGroup,
    garland_buf: Option<wgpu::Buffer>,
    garland_count: u32,
    garland_size: (u32, u32),
    dyn_prim_buf: wgpu::Buffer,
    dyn_prim_cap: usize,
    bank_buf: wgpu::Buffer,
    bank_cap: usize,
}

impl Pipelines {
    fn new(device: &wgpu::Device, key: DeviceKey, format: wgpu::TextureFormat) -> Self {
        let shader = device.create_shader_module(wgpu::ShaderModuleDescriptor {
            label: Some("snowfall.wgsl"),
            source: wgpu::ShaderSource::Wgsl(include_str!("snowfall.wgsl").into()),
        });

        let bgl = device.create_bind_group_layout(&wgpu::BindGroupLayoutDescriptor {
            label: Some("snowfall_globals_bgl"),
            entries: &[wgpu::BindGroupLayoutEntry {
                binding: 0,
                visibility: wgpu::ShaderStages::VERTEX_FRAGMENT,
                ty: wgpu::BindingType::Buffer {
                    ty: wgpu::BufferBindingType::Uniform,
                    has_dynamic_offset: false,
                    min_binding_size: None,
                },
                count: None,
            }],
        });

        let layout = device.create_pipeline_layout(&wgpu::PipelineLayoutDescriptor {
            label: Some("snowfall_layout"),
            bind_group_layouts: &[Some(&bgl)],
            immediate_size: 0,
        });

        let target = Some(wgpu::ColorTargetState {
            format,
            blend: Some(wgpu::BlendState::PREMULTIPLIED_ALPHA_BLENDING),
            write_mask: wgpu::ColorWrites::ALL,
        });

        let bg_pipeline = device.create_render_pipeline(&wgpu::RenderPipelineDescriptor {
            label: Some("snowfall_bg"),
            layout: Some(&layout),
            vertex: wgpu::VertexState {
                module: &shader,
                entry_point: Some("vs_bg"),
                compilation_options: Default::default(),
                buffers: &[],
            },
            fragment: Some(wgpu::FragmentState {
                module: &shader,
                entry_point: Some("fs_bg"),
                compilation_options: Default::default(),
                targets: &[target.clone()],
            }),
            primitive: wgpu::PrimitiveState {
                topology: wgpu::PrimitiveTopology::TriangleList,
                ..Default::default()
            },
            depth_stencil: None,
            multisample: Default::default(),
            multiview_mask: None,
            cache: None,
        });

        let prim_attrs = wgpu::vertex_attr_array![0 => Float32x4, 1 => Float32x4, 2 => Float32x4];
        let prim_pipeline = device.create_render_pipeline(&wgpu::RenderPipelineDescriptor {
            label: Some("snowfall_prim"),
            layout: Some(&layout),
            vertex: wgpu::VertexState {
                module: &shader,
                entry_point: Some("vs_prim"),
                compilation_options: Default::default(),
                buffers: &[Some(wgpu::VertexBufferLayout {
                    array_stride: std::mem::size_of::<Prim>() as u64,
                    step_mode: wgpu::VertexStepMode::Instance,
                    attributes: &prim_attrs,
                })],
            },
            fragment: Some(wgpu::FragmentState {
                module: &shader,
                entry_point: Some("fs_prim"),
                compilation_options: Default::default(),
                targets: &[target.clone()],
            }),
            primitive: wgpu::PrimitiveState {
                topology: wgpu::PrimitiveTopology::TriangleStrip,
                ..Default::default()
            },
            depth_stencil: None,
            multisample: Default::default(),
            multiview_mask: None,
            cache: None,
        });

        let bank_attrs = wgpu::vertex_attr_array![0 => Float32x4, 1 => Float32x4];
        let bank_pipeline = device.create_render_pipeline(&wgpu::RenderPipelineDescriptor {
            label: Some("snowfall_bank"),
            layout: Some(&layout),
            vertex: wgpu::VertexState {
                module: &shader,
                entry_point: Some("vs_bank"),
                compilation_options: Default::default(),
                buffers: &[Some(wgpu::VertexBufferLayout {
                    array_stride: std::mem::size_of::<BankInst>() as u64,
                    step_mode: wgpu::VertexStepMode::Instance,
                    attributes: &bank_attrs,
                })],
            },
            fragment: Some(wgpu::FragmentState {
                module: &shader,
                entry_point: Some("fs_bank"),
                compilation_options: Default::default(),
                targets: &[target],
            }),
            primitive: wgpu::PrimitiveState {
                topology: wgpu::PrimitiveTopology::TriangleStrip,
                ..Default::default()
            },
            depth_stencil: None,
            multisample: Default::default(),
            multiview_mask: None,
            cache: None,
        });

        let globals_buf = device.create_buffer(&wgpu::BufferDescriptor {
            label: Some("snowfall_globals"),
            size: std::mem::size_of::<Globals>() as u64,
            usage: wgpu::BufferUsages::UNIFORM | wgpu::BufferUsages::COPY_DST,
            mapped_at_creation: false,
        });
        let globals_bg = device.create_bind_group(&wgpu::BindGroupDescriptor {
            label: Some("snowfall_globals_bg"),
            layout: &bgl,
            entries: &[wgpu::BindGroupEntry {
                binding: 0,
                resource: globals_buf.as_entire_binding(),
            }],
        });

        let dyn_prim_cap = 10_000;
        let dyn_prim_buf = device.create_buffer(&wgpu::BufferDescriptor {
            label: Some("snowfall_dyn_prims"),
            size: (dyn_prim_cap * std::mem::size_of::<Prim>()) as u64,
            usage: wgpu::BufferUsages::VERTEX | wgpu::BufferUsages::COPY_DST,
            mapped_at_creation: false,
        });

        let bank_cap = 256;
        let bank_buf = device.create_buffer(&wgpu::BufferDescriptor {
            label: Some("snowfall_banks"),
            size: (bank_cap * std::mem::size_of::<BankInst>()) as u64,
            usage: wgpu::BufferUsages::VERTEX | wgpu::BufferUsages::COPY_DST,
            mapped_at_creation: false,
        });

        Self {
            key,
            format,
            bg_pipeline,
            prim_pipeline,
            bank_pipeline,
            globals_buf,
            globals_bg,
            garland_buf: None,
            garland_count: 0,
            garland_size: (0, 0),
            dyn_prim_buf,
            dyn_prim_cap,
            bank_buf,
            bank_cap,
        }
    }

    fn ensure_garland(&mut self, device: &wgpu::Device, queue: &wgpu::Queue, lw: f32, lh: f32) {
        let key = (lw.round() as u32, lh.round() as u32);
        if self.garland_buf.is_some() && self.garland_size == key {
            return;
        }
        let prims = build_static_garland(lw as f64, lh as f64);
        self.garland_count = prims.len() as u32;
        self.garland_size = key;
        if prims.is_empty() {
            self.garland_buf = None;
            return;
        }
        let bytes = bytemuck::cast_slice(&prims);
        let buf = device.create_buffer(&wgpu::BufferDescriptor {
            label: Some("snowfall_garland_static"),
            size: bytes.len() as u64,
            usage: wgpu::BufferUsages::VERTEX | wgpu::BufferUsages::COPY_DST,
            mapped_at_creation: false,
        });
        queue.write_buffer(&buf, 0, bytes);
        self.garland_buf = Some(buf);
    }

    fn ensure_dyn_cap(&mut self, device: &wgpu::Device, needed: usize) {
        if needed <= self.dyn_prim_cap {
            return;
        }
        let cap = needed.next_power_of_two().max(1024);
        self.dyn_prim_buf = device.create_buffer(&wgpu::BufferDescriptor {
            label: Some("snowfall_dyn_prims"),
            size: (cap * std::mem::size_of::<Prim>()) as u64,
            usage: wgpu::BufferUsages::VERTEX | wgpu::BufferUsages::COPY_DST,
            mapped_at_creation: false,
        });
        self.dyn_prim_cap = cap;
    }

    fn ensure_bank_cap(&mut self, device: &wgpu::Device, needed: usize) {
        if needed <= self.bank_cap {
            return;
        }
        let cap = needed.next_power_of_two().max(64);
        self.bank_buf = device.create_buffer(&wgpu::BufferDescriptor {
            label: Some("snowfall_banks"),
            size: (cap * std::mem::size_of::<BankInst>()) as u64,
            usage: wgpu::BufferUsages::VERTEX | wgpu::BufferUsages::COPY_DST,
            mapped_at_creation: false,
        });
        self.bank_cap = cap;
    }
}

/// Builds the static evergreen pine boughs along Top, Left, Right edges ONCE per resize.
fn build_static_garland(w: f64, h: f64) -> Vec<Prim> {
    let mut out = Vec::with_capacity(((w + 2.0 * h) * 2.0) as usize);
    const C_STEM: Rgb = Rgb::hex(0x173831);
    const C_DARK: Rgb = Rgb::hex(0x20594a);
    const C_MID: Rgb = Rgb::hex(0x477e60);
    const C_LIGHT: Rgb = Rgb::hex(0x80a67a);
    const C_SOCKET: Rgb = Rgb::hex(0x203831);

    let side_count = ((h - 20.0) / 24.0).round().max(0.0) as i32;
    let top_count = ((w - 12.0) / 24.0).round().max(0.0) as i32;

    for edge in 0..3 {
        let top = edge == 0;
        let len = if top { w } else { h };
        let swags = (len / 210.0).round().max(1.0);
        let inset = |u: f64| {
            let wave = (PI * swags * u / len).sin();
            5.0 + if top { 6.0 } else { 2.5 } * wave * wave
        };
        let to_xy = |u: f64, v: f64| -> (f32, f32) {
            let x = if top {
                u
            } else if edge == 1 {
                v
            } else {
                w - v
            };
            let y = if top { v } else { u };
            (x as f32, y as f32)
        };
        let mut stroke = |u1: f64, v1: f64, u2: f64, v2: f64, weight: f32, c: Rgb| {
            let (x1, y1) = to_xy(u1, v1);
            let (x2, y2) = to_xy(u2, v2);
            out.push(Prim::capsule(x1, y1, x2, y2, weight, c, 1.0));
        };

        let mut u = 0.0;
        while u < len {
            let v = inset(u);
            let r = 5.0 + 2.0 * (3.7 * u).sin();
            stroke(u, v, u + 2.0, inset(u + 2.0), 3.0, C_STEM);
            stroke(u, v, u + r, v + r, 1.6, C_DARK);
            stroke(u, v, u + r * 1.4, v - r * 0.83, 1.8, C_MID);
            stroke(u, v, u + r, v + 0.43 * r, 1.0, C_LIGHT);
            u += 2.0;
        }

        // Bulb sockets are static too!
        let start = if top { 6.0 } else { 20.0 };
        let end = if top { len - 6.0 } else { len };
        let count = if top { top_count } else { side_count };
        for i in 0..count {
            let bu = start + (i as f64 + 0.5) * (end - start) / count as f64;
            let bv = inset(bu) + 6.0;
            stroke(bu, bv - 5.0, bu, bv, 2.0, C_SOCKET);
        }
    }
    out
}

fn push_bulbs(out: &mut Vec<Prim>, w: f64, h: f64, time: f64, mode: u8, potato: bool) {
    const TWINKLE: [Rgb; 4] = [
        Rgb::hex(0xff6962),
        Rgb::hex(0xffd275),
        Rgb::hex(0x83e0c7),
        Rgb::hex(0xffe7a2),
    ];
    let side_count = ((h - 20.0) / 24.0).round().max(0.0) as i32;
    let top_count = ((w - 12.0) / 24.0).round().max(0.0) as i32;

    for edge in 0..3 {
        let top = edge == 0;
        let len = if top { w } else { h };
        let swags = (len / 210.0).round().max(1.0);
        let inset = |u: f64| {
            let wave = (PI * swags * u / len).sin();
            5.0 + if top { 6.0 } else { 2.5 } * wave * wave
        };
        let start = if top { 6.0 } else { 20.0 };
        let end = if top { len - 6.0 } else { len };
        let count = if top { top_count } else { side_count };
        let rx = if top { 2.7 } else { 3.7 };
        let ry = if top { 3.7 } else { 2.7 };

        for i in 0..count {
            let u = start + (i as f64 + 0.5) * (end - start) / count as f64;
            let v = inset(u) + 6.0;
            let x = if top {
                u
            } else if edge == 1 {
                v
            } else {
                w - v
            } as f32;
            let y = (if top { v } else { u }) as f32;

            if mode == 1 {
                let c = TWINKLE[((i + edge) as usize) % 4];
                let glow = (0.30 + 0.10 * (time * 1.4 + i as f64 + edge as f64).sin()) as f32;
                let halo = if potato { 10.0 } else { 18.0 };
                out.push(Prim::bulb(x, y, rx, ry, halo, 0.72, c, glow));
            } else {
                let index = if edge == 1 {
                    side_count - 1 - i
                } else {
                    side_count + i + if top { 0 } else { top_count }
                };
                let b = christmas_light(index, side_count, top_count, time, mode);
                let halo = if potato { 6.0 + 6.0 * b.power } else { 14.0 + 14.0 * b.power };
                let glow = 0.10 + 0.72 * b.power;
                out.push(Prim::bulb(x, y, rx, ry, halo, b.power, b.color, glow));
            }
        }
    }
}

fn push_santa(out: &mut Vec<Prim>, x: f64, y: f64, t: f64) {
    const RED: Rgb = Rgb::hex(0xb42134);
    const GOLD: Rgb = Rgb::hex(0xffce71);
    const DEER: Rgb = Rgb::hex(0x874531);
    const FUR: Rgb = Rgb::hex(0xfff6e4);
    const GREEN: Rgb = Rgb::hex(0x41744f);
    const SKIN: Rgb = Rgb::hex(0xf3b68b);
    const DARK: Rgb = Rgb::hex(0x422d28);
    const ANTLER: Rgb = Rgb::hex(0x583224);

    let stroke = |out: &mut Vec<Prim>, u: f64, v: f64, a: f64, b: f64, d: f32, c: Rgb| {
        out.push(Prim::capsule(
            (x + u) as f32,
            (y + v) as f32,
            (x + a) as f32,
            (y + b) as f32,
            d,
            c,
            1.0,
        ));
    };
    let shape = |out: &mut Vec<Prim>, u: f64, v: f64, rx: f32, ry: f32, c: Rgb| {
        out.push(Prim::oval((x + u) as f32, (y + v) as f32, rx, ry, c, 1.0, 0.75));
    };

    // Glowing gold stardust trail
    for k in 0..16 {
        let sx = (x - (28.0 + 5.2 * k as f64)) as f32;
        let sy = (y + (11.0 + 4.5 * (k as f64 * 0.8 + t * 3.2).sin())) as f32;
        let a = (0.85 - k as f32 * 0.05).max(0.05);
        out.push(Prim::oval(sx, sy, 3.5, 3.5, GOLD, a * 0.35, 3.0));
        out.push(Prim::oval(sx, sy, 1.2, 1.2, Rgb::hex(0xfff4c2), a, 0.8));
    }

    // Sleigh runners & struts
    stroke(out, -19.0, 15.0, 18.0, 15.0, 2.0, GOLD);
    stroke(out, 18.0, 15.0, 23.0, 11.0, 2.0, GOLD);
    stroke(out, -10.0, 10.0, -12.0, 15.0, 2.0, GOLD);
    stroke(out, 12.0, 10.0, 10.0, 15.0, 2.0, GOLD);

    // Sack + Santa
    shape(out, -14.0, -3.0, 10.0, 11.0, GREEN);
    shape(out, 2.0, -6.0, 10.0, 13.0, RED);
    shape(out, 4.0, -18.0, 6.0, 6.0, SKIN);
    shape(out, 6.0, -14.0, 6.0, 6.0, FUR);
    stroke(out, -2.0, -22.0, 7.0, -23.0, 6.0, RED);
    stroke(out, -2.0, -22.0, -9.0, -18.0, 4.0, RED);
    shape(out, -10.0, -17.0, 2.5, 2.5, FUR);
    stroke(out, -2.0, -20.0, 10.0, -21.0, 2.5, FUR);
    shape(out, 8.0, -18.0, 1.0, 1.0, DARK);

    // Sleigh body + gold trim + reins
    stroke(out, -19.0, 2.0, 15.0, 2.0, 16.0, RED);
    stroke(out, -23.0, -6.0, -18.0, 4.0, 6.0, RED);
    stroke(out, 15.0, 3.0, 20.0, -4.0, 5.0, RED);
    stroke(out, -20.0, 0.0, 17.0, 0.0, 2.0, GOLD);
    stroke(out, 12.0, -7.0, 73.0, -10.0, 1.0, GOLD);

    // Reindeer team (Rudolph in front with glowing red nose!)
    for i in 0..2 {
        let a = 39.0 + i as f64 * 31.0;
        let b = -5.0 - i as f64 * 3.0 + 2.0 * (t * 5.0 + i as f64).sin();
        let kick = 4.0 * (t * 7.0 + i as f64).sin();
        shape(out, a, b, 9.0, 5.0, DEER);
        stroke(out, a + 5.0, b, a + 9.0, b - 9.0, 5.0, DEER);
        shape(out, a + 11.0, b - 10.0, 5.0, 3.5, DEER);
        stroke(out, a + 9.0, b - 11.0, a + 5.0, b - 18.0, 1.5, ANTLER);
        stroke(out, a + 7.0, b - 14.0, a + 2.0, b - 15.0, 1.4, ANTLER);
        stroke(out, a + 10.0, b - 12.0, a + 11.0, b - 17.0, 1.3, ANTLER);
        shape(out, a + 12.0, b - 11.0, 1.0, 0.9, FUR);
        if i == 1 {
            // Rudolph glowing nose!
            out.push(Prim::bulb(
                (x + a + 16.0) as f32,
                (y + b - 10.0) as f32,
                2.0,
                1.8,
                11.0,
                0.95,
                Rgb::hex(0xff3848),
                0.65,
            ));
        } else {
            shape(out, a + 16.0, b - 10.0, 1.8, 1.6, Rgb::hex(0x412f2a));
        }
        shape(out, a - 9.0, b - 2.0, 2.0, 1.7, FUR);
        for d in [-1.0, 1.0] {
            stroke(out, a + 5.0 * d, b + 2.0, a + 11.0 * d + kick, b + 8.0, 2.0, DEER);
            stroke(out, a + 4.0 * d, b + 2.0, a + 6.0 * d - kick, b + 10.0, 1.8, DEER);
        }
    }
}

fn push_weather(out: &mut Vec<Prim>, storm: &Storm, intensity: u8, potato: bool) {
    let t = storm.time;
    for fl in &storm.flakes {
        let x = fl.x as f32;
        let y = fl.y as f32;
        let z = fl.z;
        let zf = z as f32;
        match intensity {
            3 => {
                // Blizzard: diagonal streaks with a short exposure.
                let shutter = 0.009 + 0.014 * z;
                let dx = (fl.vx * shutter) as f32;
                let dy = (fl.vy * shutter) as f32;
                let streak = Rgb::hex(0xcbeaff);
                out.push(Prim::capsule(
                    x - dx,
                    y - dy,
                    x,
                    y,
                    (0.65 + 1.25 * z) as f32,
                    streak,
                    (0.19 + 0.35 * z) as f32,
                ));
                out.push(Prim::oval(
                    x,
                    y,
                    (0.55 + 1.15 * z * z) as f32,
                    (0.55 + 1.15 * z * z) as f32,
                    Rgb::hex(0xf8fdff),
                    (0.42 + 0.46 * z) as f32,
                    1.1,
                ));
            }
            4 => {
                // Powder puff: loose clusters of snow tumbling as they drift.
                let r = (1.1 + 3.6 * z * z) as f32;
                let angle = fl.phase + t * (0.6 + z * 0.4);
                let dx = 0.44 * r * angle.cos() as f32;
                let dy = 0.44 * r * angle.sin() as f32;
                out.push(Prim::oval(
                    x,
                    y,
                    r,
                    r,
                    Rgb::hex(0xcbe5ff),
                    (0.18 + 0.27 * z) as f32,
                    1.65 * r,
                ));
                out.push(Prim::oval(
                    x + dx,
                    y + dy,
                    0.65 * r,
                    0.65 * r,
                    Rgb::hex(0xffffff),
                    (0.38 + 0.4 * z) as f32,
                    r,
                ));
                out.push(Prim::oval(
                    x - dx,
                    y - dy,
                    0.8 * r,
                    0.8 * r,
                    Rgb::hex(0xf7fcff),
                    (0.32 + 0.38 * z) as f32,
                    1.1 * r,
                ));
            }
            5 => {
                // Diamond dust: glints and ice crystals at changing angles.
                let mut glint = 0.5 + 0.5 * (t * (1.65 + z * 1.7) + fl.phase * 3.0).cos();
                glint = glint.powi(2);
                glint = glint.powi(2);
                glint = glint.powi(2);
                let ice = if fl.phase < 1.2 {
                    Rgb::hex(0xffe7b7)
                } else {
                    Rgb::hex(0xbbe8ff)
                };
                let gr = glint as f32;
                out.push(Prim::oval(
                    x,
                    y,
                    (0.65 + 0.68 * z + glint) as f32,
                    (0.65 + 0.68 * z + glint) as f32,
                    ice,
                    (0.32 + 0.25 * z + 0.38 * glint) as f32,
                    1.2,
                ));
                let reach = glint * z * z;
                if reach > 0.08 {
                    let radius = (1.0 + 7.0 * reach) as f32;
                    for i in 0..3 {
                        let a = fl.phase + 0.36 * t + i as f64 * 1.047197551196598;
                        let dx = radius * a.cos() as f32;
                        let dy = radius * a.sin() as f32;
                        out.push(Prim::capsule(
                            x - dx,
                            y - dy,
                            x + dx,
                            y + dy,
                            1.0,
                            ice,
                            (0.85 * reach) as f32,
                        ));
                    }
                    out.push(Prim::oval(x, y, 1.1, 1.1, Rgb::hex(0xffffff), gr, 0.8));
                }
            }
            6 => {
                // Snow globe: swirling trails.
                let r = (0.75 + 2.0 * z * z) as f32;
                let dx = (fl.vx * 0.021) as f32;
                let dy = (fl.vy * 0.021) as f32;
                out.push(Prim::capsule(
                    x - dx,
                    y - dy,
                    x,
                    y,
                    1.3 * r,
                    Rgb::hex(0x9adcff),
                    (0.17 + 0.25 * z) as f32,
                ));
                out.push(Prim::oval(
                    x,
                    y,
                    r,
                    r,
                    Rgb::hex(0xf9fdff),
                    (0.52 + 0.44 * z) as f32,
                    if potato { 0.9 } else { 1.0 + zf },
                ));
            }
            _ => {
                let radius = (0.7 + 1.85 * z * z) as f32;
                let blur = (0.9 + z * z * 1.3) as f32;
                out.push(Prim::oval(
                    x,
                    y,
                    radius,
                    radius,
                    Rgb::hex(0xf7fcff),
                    (0.4 + 0.52 * z) as f32,
                    blur,
                ));
            }
        }
    }
}

pub struct SnowCompositor {
    output_name: String,
    shared: Arc<Mutex<SharedConfig>>,
    storm: Storm,
    pipelines: Option<Pipelines>,
    dyn_prims: Vec<Prim>,
    banks: Vec<BankInst>,
    last_clear_seq: u64,
    last_sleigh_seq: u64,
    last_snap_seq: u64,
    last_ledges: Vec<Ledge>,
    roofs_active: bool,
    covered: bool,
    paused: bool,
    active: bool,
    logged_size: (u32, u32),
    logged_output: bool,
}

impl SnowCompositor {
    pub fn new(output_name: String, width: f64, height: f64, seed: u64, shared: Arc<Mutex<SharedConfig>>) -> Self {
        let mut storm = Storm::new(width, height, seed);
        // Pre-warm slightly so headless snapshots and initial screensaver frames look alive right away
        let opt = shared.lock().unwrap().options;
        let screensaver = shared.lock().unwrap().screensaver;
        if screensaver {
            storm.age = 24.0;
            for _ in 0..8 {
                storm.step(0.05, opt);
            }
        }
        Self {
            output_name,
            shared,
            storm,
            pipelines: None,
            dyn_prims: Vec::with_capacity(4096),
            banks: Vec::with_capacity(32),
            last_clear_seq: 0,
            last_sleigh_seq: 0,
            last_snap_seq: u64::MAX,
            last_ledges: Vec::new(),
            roofs_active: false,
            covered: false,
            paused: false,
            active: true,
            logged_size: (0, 0),
            logged_output: false,
        }
    }
}

impl Compositor<OverlayState> for SnowCompositor {
    fn animating(&self) -> bool {
        self.active
    }

    fn release_gpu(&mut self) {
        self.pipelines = None;
    }

    fn render(&mut self, f: &mut Frame<'_, OverlayState>) {
        let scale = f.rt.window_scale().max(0.5);
        let lw = (f.size.0 as f32 / scale).max(1.0);
        let lh = (f.size.1 as f32 / scale).max(1.0);
        if !self.logged_output || self.logged_size != (lw as u32, lh as u32) {
            self.logged_output = true;
            self.logged_size = (lw as u32, lh as u32);
            eprintln!(
                "Snowfall on {} ({}x{} logical pixels)",
                self.output_name, lw as u32, lh as u32
            );
        }

        let (opt, paused, backdrop, screensaver, clear_seq, sleigh_seq, snap_opt) = {
            let cfg = self.shared.lock().unwrap();
            let snap_opt = if cfg.snapshot_seq != self.last_snap_seq {
                Some((cfg.snapshot_seq, cfg.snapshot.clone()))
            } else {
                None
            };
            (
                cfg.options,
                cfg.paused,
                cfg.backdrop,
                cfg.screensaver,
                cfg.clear_seq,
                cfg.sleigh_seq,
                snap_opt,
            )
        };

        self.paused = paused;
        self.storm.resize(lw as f64, lh as f64);

        if clear_seq != self.last_clear_seq {
            self.storm.clear();
            self.last_clear_seq = clear_seq;
        }
        if sleigh_seq != self.last_sleigh_seq {
            self.storm.send_sleigh();
            self.last_sleigh_seq = sleigh_seq;
        }
        let mut snapshot_changed = false;
        if let Some((seq, snap)) = snap_opt {
            self.last_snap_seq = seq;
            snapshot_changed = true;
            let l = hypr::layout(
                &snap,
                &self.output_name,
                lw as f64,
                lh as f64,
                screensaver,
                screensaver,
            );
            self.covered = !screensaver && l.hidden;
            self.last_ledges = l.ledges;
        }
        let show_ledges = opt.ledges && backdrop != Backdrop::Night;
        if snapshot_changed || self.roofs_active != show_ledges {
            self.roofs_active = show_ledges;
            self.storm.set_roofs(if show_ledges {
                self.last_ledges.clone()
            } else {
                Vec::new()
            });
        }

        let hidden = !screensaver && (paused || self.covered);
        self.active = !hidden;

        // Ensure pipelines match current device and texture format
        let key = f.device_key();
        let format = f.format;
        let rebuild = self
            .pipelines
            .as_ref()
            .is_none_or(|p| p.key != key || p.format != format);
        if rebuild {
            self.pipelines = Some(Pipelines::new(f.device, key, format));
        }

        f.prepare_ui();

        if hidden {
            // Paint a clean transparent frame and rest until unpaused/uncovered.
            let clear = f.rt.clear_color();
            f.ui.draw_with(f.encoder, f.target, clear, &mut |_pass, _site| {});
            return;
        }

        // Advance simulation using real dt (capped inside Storm::step).
        // On frame 0 (e.g. headless --snap), dt == 0.0 -> step a tiny slice if flakes aren't populated yet.
        let step_dt = if f.dt > 0.0 {
            f.dt
        } else if self.storm.flakes.is_empty() {
            0.033
        } else {
            0.0
        };
        if step_dt > 0.0 {
            self.storm.step(step_dt, opt);
        }

        // Build dynamic primitive list (bulbs -> Santa -> snowflakes)
        self.dyn_prims.clear();
        if opt.greenery {
            push_bulbs(
                &mut self.dyn_prims,
                lw as f64,
                lh as f64,
                self.storm.time,
                opt.lights,
                opt.potato,
            );
        }
        let flight = self.storm.flight();
        if opt.sleigh && flight > 0.0 && flight < 1.0 {
            let sx = -100.0 + (lw as f64 + 200.0) * flight;
            let sy = lh as f64 * 0.22 + (8.0 * flight).sin() * lh as f64 * 0.052;
            push_santa(&mut self.dyn_prims, sx, sy, self.storm.time);
        }
        push_weather(&mut self.dyn_prims, &self.storm, opt.intensity, opt.potato);

        // Build snowbank instances (ground + window ledges)
        self.banks.clear();
        if self.storm.age > 0.0 {
            let cap = (lh as f64 * 0.022).min(32.0);
            let fullness = 1.0 - (-self.storm.age / 36.0).exp();
            let amp = (cap * fullness) as f32;
            if amp > 0.1 {
                self.banks.push(BankInst {
                    rect: [0.0, lw, lh, amp + 2.0],
                    params: [0.0, amp, self.storm.wind_phase as f32, 0.0],
                });
            }
        }
        if opt.ledges && backdrop != Backdrop::Night {
            for r in &self.storm.roofs {
                let age = self.storm.roof_age(r.id);
                if age <= 0.0 {
                    continue;
                }
                let fullness = 1.0 - (-age / 22.0).exp();
                let amp = (6.5 * fullness) as f32;
                if amp > 0.1 {
                    self.banks.push(BankInst {
                        rect: [r.left as f32, r.right as f32, r.y as f32, amp + 2.0],
                        params: [r.origin as f32, amp, (r.id % 347) as f32, 1.0],
                    });
                }
            }
        }

        // Upload static garland (once per resize) + dynamic buffers via Rune's reused staging pool
        let globals = Globals {
            logical_size: [lw, lh],
            time: self.storm.time as f32,
            srgb_blend: if f.srgb_blend() { 1.0 } else { 0.0 },
            backdrop_mode: backdrop.mode_id(),
            scale,
            _pad0: 0,
            _pad1: 0,
        };

        let p = self.pipelines.as_mut().unwrap();
        if opt.greenery {
            p.ensure_garland(f.device, f.queue, lw, lh);
        }
        p.ensure_dyn_cap(f.device, self.dyn_prims.len());
        p.ensure_bank_cap(f.device, self.banks.len());

        f.write_buffer(&p.globals_buf, 0, bytemuck::bytes_of(&globals));
        if !self.dyn_prims.is_empty() {
            f.write_buffer(&p.dyn_prim_buf, 0, bytemuck::cast_slice(&self.dyn_prims));
        }
        if !self.banks.is_empty() {
            f.write_buffer(&p.bank_buf, 0, bytemuck::cast_slice(&self.banks));
        }

        let draw_bg = backdrop != Backdrop::Clear;
        let draw_garland = opt.greenery && p.garland_buf.is_some() && p.garland_count > 0;
        let dyn_count = self.dyn_prims.len() as u32;
        let bank_count = self.banks.len() as u32;
        let clear = f.rt.clear_color();
        let p = self.pipelines.as_ref().unwrap();

        f.ui.draw_with(f.encoder, f.target, clear, &mut |pass, site| {
            if site.mark != EFFECT_SLOT {
                return;
            }
            pass.set_bind_group(0, &p.globals_bg, &[]);

            if draw_bg {
                pass.set_pipeline(&p.bg_pipeline);
                pass.draw(0..3, 0..1);
            }
            if draw_garland && let Some(gbuf) = &p.garland_buf {
                pass.set_pipeline(&p.prim_pipeline);
                pass.set_vertex_buffer(0, gbuf.slice(..));
                pass.draw(0..4, 0..p.garland_count);
            }
            if dyn_count > 0 {
                pass.set_pipeline(&p.prim_pipeline);
                pass.set_vertex_buffer(0, p.dyn_prim_buf.slice(..));
                pass.draw(0..4, 0..dyn_count);
            }
            if bank_count > 0 {
                pass.set_pipeline(&p.bank_pipeline);
                pass.set_vertex_buffer(0, p.bank_buf.slice(..));
                pass.draw(0..4, 0..bank_count);
            }
        });
    }
}
