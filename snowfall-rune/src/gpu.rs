use std::collections::BTreeSet;
use std::f64::consts::PI;
use std::sync::{Arc, Mutex};

use bytemuck::{Pod, Zeroable};
use rune::compose::{Compositor, DeviceKey, Frame};
use rune::wgpu;

use crate::hypr::{self, Snapshot};
use crate::snow::{Backdrop, Ledge, Options, Rgb, Storm, christmas_light};

pub const EFFECT_SLOT: u32 = 1;
const GARLAND_MARGIN: f32 = 26.0;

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

    fn bulb(x: f32, y: f32, radii: [f32; 2], halo: f32, power: f32, rgb: Rgb, glow: f32) -> Self {
        Self {
            p0: [x, y, halo, power],
            p1: [radii[0], radii[1], 0.0, 2.0],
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

#[repr(C)]
#[derive(Clone, Copy, Pod, Zeroable)]
struct TexQuad {
    rect: [f32; 4],
}

/// Shared control state synchronized across all display overlays.
pub struct SharedConfig {
    pub options: Options,
    pub paused: bool,
    pub saver_active: bool,
    pub saver_pids: BTreeSet<u32>,
    pub legacy_savers: u32,
    pub backdrop: Backdrop,
    pub screensaver: bool,
    pub clear_seq: u64,
    pub sleigh_seq: u64,
    pub party_seq: u64,
    pub snapshot: Snapshot,
    pub snapshot_seq: u64,
    pub quit_requested: bool,
}

impl SharedConfig {
    pub fn hidden_by_user(&self) -> bool {
        self.paused || self.saver_active
    }

    pub fn sync_saver_active(&mut self) {
        self.saver_active = !self.saver_pids.is_empty() || self.legacy_savers > 0;
    }

    pub fn prune_dead_savers(&mut self) -> bool {
        if self.saver_pids.is_empty() {
            return false;
        }
        let before = self.saver_pids.len();
        self.saver_pids.retain(|&pid| {
            if pid == 0 {
                return false;
            }
            let rc = unsafe { libc::kill(pid as libc::pid_t, 0) };
            rc == 0 || std::io::Error::last_os_error().raw_os_error() != Some(libc::ESRCH)
        });
        self.sync_saver_active();
        self.saver_pids.len() != before
    }

    pub fn new(options: Options, screensaver: bool, backdrop: Backdrop) -> Self {
        Self {
            options,
            paused: false,
            saver_active: false,
            saver_pids: BTreeSet::new(),
            legacy_savers: 0,
            backdrop,
            screensaver,
            clear_seq: 0,
            sleigh_seq: 0,
            party_seq: 0,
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
    pub clock_24h: bool,
    pub clock_minute: i64,
    pub clock_time: String,
    pub clock_date: String,
    pub slow_animation: bool,
    pub start_anchor: Option<(f32, f32)>,
    pub launched_at: std::time::Instant,
    pub shared: Arc<Mutex<SharedConfig>>,
}

impl OverlayState {
    pub fn new(
        screensaver: bool,
        show_clock: bool,
        clock_24h: bool,
        shared: Arc<Mutex<SharedConfig>>,
    ) -> Self {
        let now = unsafe { libc::time(std::ptr::null_mut()) };
        let clock_minute = now.div_euclid(60);
        let (clock_time, clock_date) = if screensaver && show_clock {
            format_local_clock_at(now, clock_24h)
        } else {
            (String::new(), String::new())
        };
        Self {
            screensaver,
            show_clock,
            clock_24h,
            clock_minute,
            clock_time,
            clock_date,
            slow_animation: false,
            start_anchor: None,
            launched_at: std::time::Instant::now(),
            shared,
        }
    }
}

pub fn format_local_clock_at(now: libc::time_t, clock_24h: bool) -> (String, String) {
    // Use libc::localtime_r so we have zero extra date/time crates.
    let mut tm: libc::tm = unsafe { std::mem::zeroed() };
    unsafe {
        libc::localtime_r(&now, &mut tm);
    }
    let mut tbuf = [0u8; 32];
    let mut dbuf = [0u8; 64];
    let fmt = if clock_24h { c"%H:%M" } else { c"%I:%M %p" };
    let tlen = unsafe {
        libc::strftime(
            tbuf.as_mut_ptr() as *mut libc::c_char,
            tbuf.len(),
            fmt.as_ptr(),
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
    let time_raw = String::from_utf8_lossy(&tbuf[..tlen]);
    let time_s = if clock_24h {
        time_raw.to_string()
    } else {
        time_raw.trim_start_matches('0').to_string()
    };
    let date_s = String::from_utf8_lossy(&dbuf[..dlen]).to_string();
    (time_s, date_s)
}

struct GarlandEdge {
    _tex: wgpu::Texture,
    bg: wgpu::BindGroup,
}

struct GarlandCache {
    key: (u32, u32, u32, bool),
    edges: [GarlandEdge; 3],
    quad_buf: wgpu::Buffer,
}

struct Pipelines {
    key: DeviceKey,
    format: wgpu::TextureFormat,
    bg_pipeline: wgpu::RenderPipeline,
    prim_pipeline: wgpu::RenderPipeline,
    bank_pipeline: wgpu::RenderPipeline,
    tex_pipeline: wgpu::RenderPipeline,
    globals_bgl: wgpu::BindGroupLayout,
    tex_bgl: wgpu::BindGroupLayout,
    tex_sampler: wgpu::Sampler,
    globals_buf: wgpu::Buffer,
    globals_bg: wgpu::BindGroup,
    garland: Option<GarlandCache>,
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

        let globals_bgl = device.create_bind_group_layout(&wgpu::BindGroupLayoutDescriptor {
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

        let tex_bgl = device.create_bind_group_layout(&wgpu::BindGroupLayoutDescriptor {
            label: Some("snowfall_tex_bgl"),
            entries: &[
                wgpu::BindGroupLayoutEntry {
                    binding: 0,
                    visibility: wgpu::ShaderStages::FRAGMENT,
                    ty: wgpu::BindingType::Texture {
                        sample_type: wgpu::TextureSampleType::Float { filterable: true },
                        view_dimension: wgpu::TextureViewDimension::D2,
                        multisampled: false,
                    },
                    count: None,
                },
                wgpu::BindGroupLayoutEntry {
                    binding: 1,
                    visibility: wgpu::ShaderStages::FRAGMENT,
                    ty: wgpu::BindingType::Sampler(wgpu::SamplerBindingType::Filtering),
                    count: None,
                },
            ],
        });

        let layout = device.create_pipeline_layout(&wgpu::PipelineLayoutDescriptor {
            label: Some("snowfall_layout"),
            bind_group_layouts: &[Some(&globals_bgl)],
            immediate_size: 0,
        });

        let tex_layout = device.create_pipeline_layout(&wgpu::PipelineLayoutDescriptor {
            label: Some("snowfall_tex_layout"),
            bind_group_layouts: &[Some(&globals_bgl), Some(&tex_bgl)],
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
                targets: std::slice::from_ref(&target),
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
                targets: std::slice::from_ref(&target),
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
                targets: std::slice::from_ref(&target),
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

        let tex_attrs = wgpu::vertex_attr_array![0 => Float32x4];
        let tex_pipeline = device.create_render_pipeline(&wgpu::RenderPipelineDescriptor {
            label: Some("snowfall_tex"),
            layout: Some(&tex_layout),
            vertex: wgpu::VertexState {
                module: &shader,
                entry_point: Some("vs_tex"),
                compilation_options: Default::default(),
                buffers: &[Some(wgpu::VertexBufferLayout {
                    array_stride: std::mem::size_of::<TexQuad>() as u64,
                    step_mode: wgpu::VertexStepMode::Instance,
                    attributes: &tex_attrs,
                })],
            },
            fragment: Some(wgpu::FragmentState {
                module: &shader,
                entry_point: Some("fs_tex"),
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

        let tex_sampler = device.create_sampler(&wgpu::SamplerDescriptor {
            label: Some("snowfall_garland_sampler"),
            address_mode_u: wgpu::AddressMode::ClampToEdge,
            address_mode_v: wgpu::AddressMode::ClampToEdge,
            mag_filter: wgpu::FilterMode::Linear,
            min_filter: wgpu::FilterMode::Linear,
            ..Default::default()
        });

        let globals_buf = device.create_buffer(&wgpu::BufferDescriptor {
            label: Some("snowfall_globals"),
            size: std::mem::size_of::<Globals>() as u64,
            usage: wgpu::BufferUsages::UNIFORM | wgpu::BufferUsages::COPY_DST,
            mapped_at_creation: false,
        });
        let globals_bg = device.create_bind_group(&wgpu::BindGroupDescriptor {
            label: Some("snowfall_globals_bg"),
            layout: &globals_bgl,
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
            tex_pipeline,
            globals_bgl,
            tex_bgl,
            tex_sampler,
            globals_buf,
            globals_bg,
            garland: None,
            dyn_prim_buf,
            dyn_prim_cap,
            bank_buf,
            bank_cap,
        }
    }

    fn ensure_garland(
        &mut self,
        device: &wgpu::Device,
        queue: &wgpu::Queue,
        lw: f32,
        lh: f32,
        scale: f32,
        srgb_blend: bool,
    ) {
        let max_dim = device.limits().max_texture_dimension_2d.max(1);
        let lw_px = ((lw * scale).ceil().max(1.0) as u32).min(max_dim);
        let lh_px = ((lh * scale).ceil().max(1.0) as u32).min(max_dim);
        let margin_px = ((GARLAND_MARGIN * scale).ceil().max(1.0) as u32).min(max_dim);
        let scale_key = (scale * 1000.0).round() as u32;
        let key = (lw_px, lh_px, scale_key, srgb_blend);
        if self.garland.as_ref().is_some_and(|g| g.key == key) {
            return;
        }

        let dims = [
            (lw_px, margin_px), // Top
            (margin_px, lh_px), // Left
            (margin_px, lh_px), // Right
        ];
        let top_lw = lw_px as f32 / scale;
        let top_lh = margin_px as f32 / scale;
        let side_lw = margin_px as f32 / scale;
        let side_lh = lh_px as f32 / scale;

        let quads = [
            TexQuad {
                rect: [0.0, 0.0, top_lw, top_lh],
            },
            TexQuad {
                rect: [0.0, 0.0, side_lw, side_lh],
            },
            TexQuad {
                rect: [lw - side_lw, 0.0, lw, side_lh],
            },
        ];
        let quad_bytes = bytemuck::cast_slice(&quads);
        let quad_buf = device.create_buffer(&wgpu::BufferDescriptor {
            label: Some("snowfall_garland_quads"),
            size: quad_bytes.len() as u64,
            usage: wgpu::BufferUsages::VERTEX | wgpu::BufferUsages::COPY_DST,
            mapped_at_creation: false,
        });
        queue.write_buffer(&quad_buf, 0, quad_bytes);

        let mut encoder = device.create_command_encoder(&wgpu::CommandEncoderDescriptor {
            label: Some("snowfall_garland_bake"),
        });
        let mut edges: Vec<GarlandEdge> = Vec::with_capacity(3);
        let prim_sets = build_static_garland(lw as f64, lh as f64, side_lw as f64);

        for (edge_idx, ((pw, ph), prims)) in dims.into_iter().zip(prim_sets).enumerate() {
            let tex = device.create_texture(&wgpu::TextureDescriptor {
                label: Some("snowfall_garland_edge"),
                size: wgpu::Extent3d {
                    width: pw,
                    height: ph,
                    depth_or_array_layers: 1,
                },
                mip_level_count: 1,
                sample_count: 1,
                dimension: wgpu::TextureDimension::D2,
                format: self.format,
                usage: wgpu::TextureUsages::RENDER_ATTACHMENT
                    | wgpu::TextureUsages::TEXTURE_BINDING,
                view_formats: &[],
            });
            let view = tex.create_view(&wgpu::TextureViewDescriptor::default());
            let bg = device.create_bind_group(&wgpu::BindGroupDescriptor {
                label: Some("snowfall_garland_edge_bg"),
                layout: &self.tex_bgl,
                entries: &[
                    wgpu::BindGroupEntry {
                        binding: 0,
                        resource: wgpu::BindingResource::TextureView(&view),
                    },
                    wgpu::BindGroupEntry {
                        binding: 1,
                        resource: wgpu::BindingResource::Sampler(&self.tex_sampler),
                    },
                ],
            });

            let tex_lw = pw as f32 / scale;
            let tex_lh = ph as f32 / scale;
            let globals = Globals {
                logical_size: [tex_lw, tex_lh],
                time: 0.0,
                srgb_blend: if srgb_blend { 1.0 } else { 0.0 },
                backdrop_mode: 0,
                scale,
                _pad0: 0,
                _pad1: 0,
            };
            let ubuf = device.create_buffer(&wgpu::BufferDescriptor {
                label: Some("snowfall_garland_globals"),
                size: std::mem::size_of::<Globals>() as u64,
                usage: wgpu::BufferUsages::UNIFORM | wgpu::BufferUsages::COPY_DST,
                mapped_at_creation: false,
            });
            queue.write_buffer(&ubuf, 0, bytemuck::bytes_of(&globals));
            let ubg = device.create_bind_group(&wgpu::BindGroupDescriptor {
                label: Some("snowfall_garland_globals_bg"),
                layout: &self.globals_bgl,
                entries: &[wgpu::BindGroupEntry {
                    binding: 0,
                    resource: ubuf.as_entire_binding(),
                }],
            });

            let vbuf = (!prims.is_empty()).then(|| {
                let bytes = bytemuck::cast_slice(&prims);
                let buf = device.create_buffer(&wgpu::BufferDescriptor {
                    label: Some("snowfall_garland_bake_prims"),
                    size: bytes.len() as u64,
                    usage: wgpu::BufferUsages::VERTEX | wgpu::BufferUsages::COPY_DST,
                    mapped_at_creation: false,
                });
                queue.write_buffer(&buf, 0, bytes);
                buf
            });

            let mut pass = encoder.begin_render_pass(&wgpu::RenderPassDescriptor {
                label: Some(match edge_idx {
                    0 => "snowfall_garland_top",
                    1 => "snowfall_garland_left",
                    _ => "snowfall_garland_right",
                }),
                color_attachments: &[Some(wgpu::RenderPassColorAttachment {
                    view: &view,
                    depth_slice: None,
                    resolve_target: None,
                    ops: wgpu::Operations {
                        load: wgpu::LoadOp::Clear(wgpu::Color::TRANSPARENT),
                        store: wgpu::StoreOp::Store,
                    },
                })],
                depth_stencil_attachment: None,
                timestamp_writes: None,
                occlusion_query_set: None,
                multiview_mask: None,
            });
            if let Some(ref vb) = vbuf {
                pass.set_pipeline(&self.prim_pipeline);
                pass.set_bind_group(0, &ubg, &[]);
                pass.set_vertex_buffer(0, vb.slice(..));
                pass.draw(0..4, 0..prims.len() as u32);
            }
            drop(pass);
            edges.push(GarlandEdge { _tex: tex, bg });
        }

        queue.submit(Some(encoder.finish()));
        let Ok(edges) = edges.try_into() else {
            return;
        };
        self.garland = Some(GarlandCache {
            key,
            edges,
            quad_buf,
        });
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

/// Builds the static evergreen pine boughs along Top, Left, Right edges ONCE per resize/scale.
fn build_static_garland(w: f64, h: f64, right_tex_w: f64) -> [Vec<Prim>; 3] {
    let mut edges = [
        Vec::with_capacity((w * 2.0) as usize),
        Vec::with_capacity((h * 2.0) as usize),
        Vec::with_capacity((h * 2.0) as usize),
    ];
    const C_STEM: Rgb = Rgb::hex(0x173831);
    const C_DARK: Rgb = Rgb::hex(0x20594a);
    const C_MID: Rgb = Rgb::hex(0x477e60);
    const C_LIGHT: Rgb = Rgb::hex(0x80a67a);
    const C_SOCKET: Rgb = Rgb::hex(0x203831);

    let side_count = ((h - 20.0) / 24.0).round().max(0.0) as i32;
    let top_count = ((w - 12.0) / 24.0).round().max(0.0) as i32;

    for (edge, out) in edges.iter_mut().enumerate() {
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
                right_tex_w - v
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
    edges
}

fn push_bulbs(out: &mut Vec<Prim>, w: f64, h: f64, time: f64, mode: u8, potato: bool) {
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

            let index = if edge == 1 {
                side_count - 1 - i
            } else {
                side_count + i + if top { 0 } else { top_count }
            };
            let b = christmas_light(index, side_count, top_count, time, mode);
            let halo = if potato {
                6.0 + 6.0 * b.power
            } else {
                14.0 + 14.0 * b.power
            };
            let glow = 0.10 + 0.72 * b.power;
            out.push(Prim::bulb(x, y, [rx, ry], halo, b.power, b.color, glow));
        }
    }
}

mod actors;

fn push_weather(out: &mut Vec<Prim>, storm: &Storm, intensity: u8, potato: bool) {
    let t = storm.time;
    if intensity == 7 && !potato {
        // The mist travels independently of flakes landing on window ledges.
        // Wrap beyond both edges, and bound fill cost even on 4K desktops.
        let count = (storm.width * storm.height / 40_000.0).clamp(5.0, 48.0) as usize;
        for i in 0..count {
            let k = i as f64;
            let z = (k * 0.618_034).fract();
            let phase = k * 2.4 + storm.wind_phase;
            let x = (k * 743.0 + t * (170.0 + 240.0 * z)).rem_euclid(storm.width + 320.0) - 160.0;
            let y = storm.height * ((k * 0.381_966 + 0.2).fract() + 0.05 * (phase + t * 0.7).sin());
            let r = (34.0 + z * 30.0) as f32;
            out.push(Prim::oval(
                x as f32,
                y as f32,
                r * 1.45,
                r * 0.72,
                Rgb::hex(0xeef7ff),
                (0.085 + 0.065 * z) as f32,
                r * 0.9,
            ));
        }
    }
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
                        let a = fl.phase + 0.36 * t + i as f64 * std::f64::consts::FRAC_PI_3;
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
            7 => {
                // Insane mode: full whiteout conditions with violent streaks + blowing snow fog.
                let shutter = 0.015 + 0.022 * z;
                let dx = (fl.vx * shutter) as f32;
                let dy = (fl.vy * shutter) as f32;
                out.push(Prim::capsule(
                    x - dx,
                    y - dy,
                    x,
                    y,
                    (0.85 + 1.85 * z) as f32,
                    Rgb::hex(0xdaf0ff),
                    (0.28 + 0.48 * z) as f32,
                ));
                out.push(Prim::oval(
                    x,
                    y,
                    (0.75 + 1.65 * z * z) as f32,
                    (0.75 + 1.65 * z * z) as f32,
                    Rgb::hex(0xffffff),
                    (0.55 + 0.45 * z) as f32,
                    1.4,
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
    last_party_seq: u64,
    last_snap_seq: u64,
    last_ledges: Vec<Ledge>,
    roofs_active: bool,
    covered: bool,
    active: bool,
    last_clock: Option<f64>,
    logged_size: (u32, u32),
    logged_output: bool,
}

impl SnowCompositor {
    pub fn new(
        output_name: String,
        width: f64,
        height: f64,
        seed: u64,
        shared: Arc<Mutex<SharedConfig>>,
    ) -> Self {
        let mut storm = Storm::new(width, height, seed);
        // Pre-warm slightly so headless snapshots and initial screensaver frames look alive right away
        let (opt, screensaver, last_clear_seq, last_sleigh_seq, last_party_seq) = {
            let cfg = shared.lock().unwrap();
            (
                cfg.options,
                cfg.screensaver,
                cfg.clear_seq,
                cfg.sleigh_seq,
                cfg.party_seq,
            )
        };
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
            last_clear_seq,
            last_sleigh_seq,
            last_party_seq,
            last_snap_seq: u64::MAX,
            last_ledges: Vec::new(),
            roofs_active: false,
            covered: false,
            active: true,
            last_clock: None,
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

        let (opt, paused, backdrop, screensaver, clear_seq, sleigh_seq, party_seq, snap_opt) = {
            let mut cfg = self.shared.lock().unwrap();
            cfg.prune_dead_savers();
            let resized = (self.storm.width - lw as f64).abs() >= 0.5
                || (self.storm.height - lh as f64).abs() >= 0.5;
            let snap_opt = if resized || cfg.snapshot_seq != self.last_snap_seq {
                Some((cfg.snapshot_seq, cfg.snapshot.clone()))
            } else {
                None
            };
            (
                cfg.options,
                cfg.hidden_by_user(),
                cfg.backdrop,
                cfg.screensaver,
                cfg.clear_seq,
                cfg.sleigh_seq,
                cfg.party_seq,
                snap_opt,
            )
        };

        self.storm.resize(lw as f64, lh as f64);

        if clear_seq != self.last_clear_seq {
            self.storm.clear();
            self.last_clear_seq = clear_seq;
        }
        if sleigh_seq != self.last_sleigh_seq {
            self.storm.send_sleigh();
            self.last_sleigh_seq = sleigh_seq;
        }
        if party_seq != self.last_party_seq {
            self.storm.party();
            self.last_party_seq = party_seq;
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
        // Potato mode uses timed polls instead of a continuous display link.
        let slow = !hidden && opt.potato;
        if slow && !f.rt.state.slow_animation {
            f.request_redraw();
        }
        f.rt.state.slow_animation = slow;
        self.active = !hidden && !slow;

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
            self.last_clock = None;
            // Paint a clean transparent frame and rest until unpaused/uncovered.
            let clear = f.rt.clear_color();
            f.ui.draw_with(f.encoder, f.target, clear, &mut |_pass, _site| {});
            return;
        }

        // Rune caps dt on idle wakes. Its wall clock preserves real elapsed
        // time at the slower cadence, without advancing over a pause.
        let now = f.rt.clock();
        let step_dt = match self.last_clock.replace(now) {
            Some(last) if slow => now - last,
            _ if f.dt == 0.0 && self.storm.flakes.is_empty() => 0.033,
            _ => f.dt,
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
        actors::draw(&mut self.dyn_prims, &self.storm, opt);
        push_weather(&mut self.dyn_prims, &self.storm, opt.intensity, opt.potato);

        // Build snowbank instances (ground + window ledges)
        self.banks.clear();
        if self.storm.age > 0.0 {
            let amp = self.storm.ground_amplitude() as f32;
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

        // Bake static garland (once per resize/scale/format) + upload dynamic buffers via Rune's reused staging pool
        let srgb_blend = f.srgb_blend();
        let globals = Globals {
            logical_size: [lw, lh],
            time: self.storm.time as f32,
            srgb_blend: if srgb_blend { 1.0 } else { 0.0 },
            backdrop_mode: backdrop.mode_id(),
            scale,
            _pad0: 0,
            _pad1: 0,
        };

        let p = self.pipelines.as_mut().unwrap();
        if opt.greenery {
            p.ensure_garland(f.device, f.queue, lw, lh, scale, srgb_blend);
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
        let draw_garland = opt.greenery && p.garland.is_some();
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
            if draw_garland && let Some(g) = &p.garland {
                pass.set_pipeline(&p.tex_pipeline);
                let stride = std::mem::size_of::<TexQuad>() as u64;
                for (i, edge) in g.edges.iter().enumerate() {
                    let offset = i as u64 * stride;
                    pass.set_bind_group(1, &edge.bg, &[]);
                    pass.set_vertex_buffer(0, g.quad_buf.slice(offset..offset + stride));
                    pass.draw(0..4, 0..1);
                }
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

#[cfg(test)]
mod weather_tests {
    use super::*;

    #[test]
    fn snowfall_shader_validates() {
        use wgpu::naga;
        let shader = naga::front::wgsl::parse_str(include_str!("snowfall.wgsl")).unwrap();
        naga::valid::Validator::new(
            naga::valid::ValidationFlags::all(),
            naga::valid::Capabilities::empty(),
        )
        .validate(&shader)
        .unwrap();
    }

    #[test]
    fn weather_is_finite_and_whiteout_has_a_fixed_mist_budget() {
        let mut storm = Storm::new(3840.0, 2160.0, 42);
        for intensity in 0..8 {
            for potato in [false, true] {
                let options = Options {
                    intensity,
                    potato,
                    ..Options::default()
                };
                storm.step(0.033, options);
                let mut prims = Vec::new();
                push_weather(&mut prims, &storm, intensity, potato);
                assert!(!prims.is_empty());
                for p in &prims {
                    assert!(
                        p.p0.iter()
                            .chain(&p.p1)
                            .chain(&p.color)
                            .all(|x| x.is_finite())
                    );
                    assert!((0.0..=1.0).contains(&p.color[3]));
                }
                if intensity == 7 {
                    let mist = if potato { 0 } else { 48 };
                    assert_eq!(prims.len(), storm.flakes.len() * 2 + mist);
                    storm.flakes.clear();
                    let mut empty = Vec::new();
                    push_weather(&mut empty, &storm, intensity, potato);
                    assert_eq!(empty.len(), mist);
                    for (a, b) in prims.iter().zip(&empty) {
                        assert_eq!(a.p0, b.p0);
                    }
                }
            }
        }
    }
}
