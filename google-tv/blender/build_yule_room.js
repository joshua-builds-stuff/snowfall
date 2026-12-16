import bpy from 'bpy';
import { Vector } from 'mathutils';
import { world_to_camera_view } from 'bpy_extras.object_utils';

const D = bpy.data;
const C = bpy.context;

// Resolve the output before resetting Blender's current file.
const outputDir = bpy.path.abspath('//');
if (!outputDir) throw new Error('Start from a saved scratch file in the desired output folder.');

await ba.session.reset({ width: 1920, height: 1080, fps: 24 });

const scene = C.scene;
scene.render.engine = 'CYCLES';
scene.cycles.device = 'GPU';
scene.cycles.samples = 128;
scene.cycles.use_denoising = true;
scene.render.film_transparent = true;

try {
  scene.view_settings.view_transform = 'AgX';
  scene.view_settings.look = 'AgX - Medium High Contrast';
} catch (_) {
  scene.view_settings.view_transform = 'Filmic';
}
scene.view_settings.exposure = 0.15;

let seed = 12252026;
function rand() {
  seed = (Math.imul(1664525, seed) + 1013904223) >>> 0;
  return seed / 4294967296;
}
function rr(a, b) { return a + (b - a) * rand(); }

function makeMat(name, baseRgba, roughness = 0.5, metallic = 0.0, opts = {}) {
  const m = D.materials.new(name);
  m.use_nodes = true;
  const nt = m.node_tree;
  const bsdf = nt.nodes.get('Principled BSDF');
  bsdf.inputs.get('Base Color').default_value = baseRgba;
  bsdf.inputs.get('Roughness').default_value = roughness;
  bsdf.inputs.get('Metallic').default_value = metallic;
  if (opts.subsurface) {
    bsdf.inputs.get('Subsurface Weight').default_value = opts.subsurface;
    if (opts.subsurfaceRadius) {
      bsdf.inputs.get('Subsurface Radius').default_value = opts.subsurfaceRadius;
    }
  }
  if (opts.emission) {
    bsdf.inputs.get('Emission Color').default_value = opts.emission;
    bsdf.inputs.get('Emission Strength').default_value = opts.emissionStrength ?? 1.0;
  }
  if (opts.noiseScale) {
    const texCoord = nt.nodes.new('ShaderNodeTexCoord');
    const mapping = nt.nodes.new('ShaderNodeMapping');
    mapping.inputs.get('Scale').default_value = opts.mappingScale ?? [1, 1, 1];
    const noise = nt.nodes.new('ShaderNodeTexNoise');
    noise.inputs.get('Scale').default_value = opts.noiseScale;
    noise.inputs.get('Detail').default_value = opts.noiseDetail ?? 10.0;
    noise.inputs.get('Roughness').default_value = 0.65;

    const ramp = nt.nodes.new('ShaderNodeValToRGB');
    ramp.color_ramp.elements[0].position = 0.22;
    ramp.color_ramp.elements[0].color = opts.colA ?? baseRgba;
    ramp.color_ramp.elements[1].position = 0.80;
    ramp.color_ramp.elements[1].color = opts.colB ?? [baseRgba[0]*0.62, baseRgba[1]*0.62, baseRgba[2]*0.62, 1];

    const bump = nt.nodes.new('ShaderNodeBump');
    bump.inputs.get('Strength').default_value = opts.bumpStrength ?? 0.24;
    bump.inputs.get('Distance').default_value = opts.bumpDist ?? 0.015;

    nt.links.new(texCoord.outputs.get('Object'), mapping.inputs.get('Vector'));
    nt.links.new(mapping.outputs.get('Vector'), noise.inputs.get('Vector'));
    nt.links.new(noise.outputs.get('Fac'), ramp.inputs.get('Fac'));
    nt.links.new(ramp.outputs.get('Color'), bsdf.inputs.get('Base Color'));
    nt.links.new(noise.outputs.get('Fac'), bump.inputs.get('Height'));
    nt.links.new(bump.outputs.get('Normal'), bsdf.inputs.get('Normal'));
  }
  return m;
}

const matOakFloor = makeMat('OakFloor', [0.15, 0.076, 0.038, 1], 0.28, 0.0, {
  noiseScale: 14.0, mappingScale: [1.5, 9.0, 1.0],
  colA: [0.19, 0.098, 0.048, 1], colB: [0.085, 0.042, 0.020, 1], bumpStrength: 0.14
});
const matCedarLog = makeMat('CedarLog', [0.12, 0.060, 0.032, 1], 0.46, 0.0, {
  noiseScale: 18.0, mappingScale: [0.6, 6.0, 6.0],
  colA: [0.16, 0.082, 0.042, 1], colB: [0.072, 0.034, 0.018, 1], bumpStrength: 0.24
});
const matChink = makeMat('ChinkMortar', [0.05, 0.042, 0.036, 1], 0.92, 0.0, {
  noiseScale: 45.0, colA: [0.065, 0.054, 0.046, 1], colB: [0.038, 0.030, 0.026, 1], bumpStrength: 0.35
});
const matMantelOak = makeMat('MantelOak', [0.20, 0.102, 0.048, 1], 0.34, 0.0, {
  noiseScale: 16.0, mappingScale: [0.7, 5.5, 5.5],
  colA: [0.25, 0.132, 0.064, 1], colB: [0.10, 0.050, 0.024, 1], bumpStrength: 0.26
});
const matWindowWood = makeMat('WindowWood', [0.18, 0.092, 0.044, 1], 0.36, 0.0, {
  noiseScale: 20.0, mappingScale: [2.0, 2.0, 2.0],
  colA: [0.23, 0.120, 0.058, 1], colB: [0.11, 0.054, 0.026, 1], bumpStrength: 0.16
});
const matMortar = makeMat('StoneMortar', [0.055, 0.048, 0.045, 1], 0.94, 0.0, {
  noiseScale: 60.0, colA: [0.075, 0.066, 0.060, 1], colB: [0.038, 0.034, 0.032, 1], bumpStrength: 0.45
});

const stoneMats = [
  makeMat('RiverStoneWarm', [0.22, 0.178, 0.150, 1], 0.72, 0.0, {
    noiseScale: 22.0, colA: [0.28, 0.225, 0.188, 1], colB: [0.13, 0.105, 0.090, 1], bumpStrength: 0.40
  }),
  makeMat('RiverStoneSlate', [0.16, 0.156, 0.160, 1], 0.66, 0.0, {
    noiseScale: 26.0, colA: [0.21, 0.205, 0.212, 1], colB: [0.095, 0.092, 0.098, 1], bumpStrength: 0.36
  }),
  makeMat('RiverStoneOchre', [0.25, 0.188, 0.140, 1], 0.75, 0.0, {
    noiseScale: 19.0, colA: [0.31, 0.235, 0.175, 1], colB: [0.15, 0.112, 0.085, 1], bumpStrength: 0.44
  }),
  makeMat('RiverStoneDark', [0.125, 0.112, 0.105, 1], 0.68, 0.0, {
    noiseScale: 28.0, colA: [0.17, 0.152, 0.144, 1], colB: [0.075, 0.068, 0.064, 1], bumpStrength: 0.38
  })
];

const matFirebrick = makeMat('SootyFirebrick', [0.042, 0.024, 0.018, 1], 0.90, 0.0, {
  noiseScale: 38.0, colA: [0.068, 0.036, 0.026, 1], colB: [0.018, 0.011, 0.009, 1], bumpStrength: 0.42
});
const matCharredLog = makeMat('CharredYuleLog', [0.040, 0.022, 0.015, 1], 0.86, 0.0, {
  noiseScale: 30.0, mappingScale: [1.0, 5.5, 5.5],
  colA: [0.078, 0.042, 0.025, 1], colB: [0.015, 0.009, 0.007, 1], bumpStrength: 0.58
});
const matCutWoodEnd = makeMat('CutWoodEnd', [0.32, 0.185, 0.098, 1], 0.65, 0.0, {
  noiseScale: 32.0, colA: [0.40, 0.235, 0.122, 1], colB: [0.20, 0.11, 0.055, 1], bumpStrength: 0.20
});
const matEmberBed = makeMat('GlowingEmbers', [0.04, 0.015, 0.008, 1], 0.95, 0.0, {
  emission: [1.0, 0.24, 0.03, 1], emissionStrength: 0.8,
  noiseScale: 42.0, colA: [0.10, 0.025, 0.008, 1], colB: [0.015, 0.008, 0.006, 1], bumpStrength: 0.5
});
const matWroughtIron = makeMat('WroughtIron', [0.032, 0.032, 0.035, 1], 0.40, 0.88, {
  noiseScale: 50.0, colA: [0.048, 0.048, 0.052, 1], colB: [0.022, 0.022, 0.025, 1], bumpStrength: 0.12
});
const matBrass = makeMat('AntiqueBrass', [0.78, 0.55, 0.20, 1], 0.22, 0.94);
const matCandleWax = makeMat('CandleWax', [0.96, 0.90, 0.76, 1], 0.34, 0.0, {
  subsurface: 0.68, subsurfaceRadius: [1.0, 0.65, 0.32],
  emission: [1.0, 0.65, 0.22, 1], emissionStrength: 0.28
});
const matCandleFlame = makeMat('CandleFlame', [1.0, 0.92, 0.65, 1], 0.1, 0.0, {
  emission: [1.0, 0.72, 0.24, 1], emissionStrength: 26.0
});
const matPineNeedle = makeMat('PineNeedle', [0.038, 0.135, 0.065, 1], 0.50, 0.0, {
  noiseScale: 45.0, colA: [0.058, 0.175, 0.088, 1], colB: [0.022, 0.085, 0.042, 1], bumpStrength: 0.20
});
const matHollyBerry = makeMat('HollyBerry', [0.72, 0.035, 0.055, 1], 0.12, 0.0);
const matRibbonRed = makeMat('VelvetRibbon', [0.68, 0.045, 0.075, 1], 0.62, 0.0);
const matPinecone = makeMat('Pinecone', [0.17, 0.088, 0.044, 1], 0.72, 0.0, {
  noiseScale: 35.0, colA: [0.23, 0.122, 0.060, 1], colB: [0.095, 0.048, 0.022, 1], bumpStrength: 0.45
});
const matSnow = makeMat('FreshSnow', [0.88, 0.94, 1.0, 1], 0.62, 0.0, {
  subsurface: 0.35, noiseScale: 30.0, colA: [0.94, 0.97, 1.0, 1], colB: [0.76, 0.86, 0.98, 1], bumpStrength: 0.15
});

const matWoolRed = makeMat('WoolRed', [0.56, 0.065, 0.095, 1], 0.86, 0.0, {
  noiseScale: 85.0, colA: [0.66, 0.08, 0.11, 1], colB: [0.38, 0.04, 0.06, 1], bumpStrength: 0.38
});
const matWoolGreen = makeMat('WoolGreen', [0.065, 0.26, 0.13, 1], 0.86, 0.0, {
  noiseScale: 85.0, colA: [0.09, 0.33, 0.17, 1], colB: [0.04, 0.18, 0.09, 1], bumpStrength: 0.38
});
const matWoolBerry = makeMat('WoolBerry', [0.44, 0.08, 0.20, 1], 0.86, 0.0, {
  noiseScale: 85.0, colA: [0.54, 0.10, 0.25, 1], colB: [0.30, 0.05, 0.14, 1], bumpStrength: 0.38
});
const matSherpa = makeMat('SherpaCuff', [0.93, 0.89, 0.82, 1], 0.92, 0.0, {
  noiseScale: 110.0, colA: [0.97, 0.94, 0.88, 1], colB: [0.78, 0.73, 0.65, 1], bumpStrength: 0.58
});
const matGoldOrn = makeMat('GoldOrnament', [0.94, 0.70, 0.22, 1], 0.11, 0.96);
const matRedOrn = makeMat('RedOrnament', [0.80, 0.06, 0.10, 1], 0.10, 0.85);
const matMug = makeMat('CeramicMug', [0.74, 0.10, 0.12, 1], 0.15, 0.0);

const world = D.worlds.get('World') || D.worlds.new('World');
scene.world = world;
world.use_nodes = true;
const wBg = world.node_tree.nodes.get('Background');
wBg.inputs.get('Color').default_value = [0.015, 0.025, 0.055, 1.0];
wBg.inputs.get('Strength').default_value = 0.22;

const camData = D.cameras.new('FiresideCam');
camData.lens = 32.5;
camData.sensor_width = 36.0;
const cam = D.objects.new('FiresideCam', camData);
scene.collection.objects.link(cam);
cam.location = [0.0, -4.05, 1.18];
cam.rotation_euler = [Math.PI * 0.5 - 0.016, 0.0, 0.0];
scene.camera = cam;

function addBox(name, loc, scale, mat, bevelWidth = 0.012, rot = [0, 0, 0]) {
  bpy.ops.mesh.primitive_cube_add({ size: 1.0, location: loc, rotation: rot });
  const ob = C.active_object;
  ob.name = name;
  ob.scale = scale;
  bpy.ops.object.transform_apply({ location: false, rotation: false, scale: true });
  if (bevelWidth > 0) {
    const bev = ob.modifiers.new('Bevel', 'BEVEL');
    bev.width = bevelWidth;
    bev.segments = 3;
  }
  ob.data.shade_smooth();
  ob.data.materials.append(mat);
  return ob;
}

function addCyl(name, loc, radius, depth, mat, rot = [0, 0, 0], verts = 28) {
  bpy.ops.mesh.primitive_cylinder_add({ vertices: verts, radius, depth, location: loc, rotation: rot });
  const ob = C.active_object;
  ob.name = name;
  ob.data.shade_smooth();
  ob.data.materials.append(mat);
  return ob;
}

// 1. Wide-plank Oak Hardwood Floor & Braided Rug
const plankW = 0.24;
for (let i = -13; i <= 13; i++) {
  addBox(`FloorPlank_${i}`, [i * plankW, -1.8, -0.02], [plankW - 0.004, 4.8, 0.04], matOakFloor, 0.004);
}
const rugColors = [matWoolRed, matSherpa, matWoolGreen, matWoolBerry, matWoolRed];
for (let r = 0; r < 5; r++) {
  const rx = 1.06 - r * 0.16;
  const ry = 0.46 - r * 0.068;
  const ob = addCyl(`RugRing_${r}`, [-0.56, -1.24, 0.004 + r * 0.0018], 1.0, 0.012, rugColors[r % rugColors.length], [0, 0, 0], 48);
  ob.scale = [rx, ry, 1.0];
}

// Layout bounds
const fpCx = -0.56;
const fpW = 1.84;
const fpL = fpCx - fpW * 0.5; // -1.48
const fpR = fpCx + fpW * 0.5; // +0.36
const fbW = 0.92;
const fbL = fpCx - fbW * 0.5; // -1.02
const fbR = fpCx + fbW * 0.5; // -0.10
const hearthZ = 0.16;
const fbTopZ = 1.05;

const winX0 = 0.64, winX1 = 1.94, winZ0 = 0.48, winZ1 = 2.04;

// 2. Log Cabin Wall: Split cleanly around BOTH the Chimney (fpL..fpR) AND the Window (winX0..winX1)!
const logR = 0.112;
function addWallSegment(tag, xA, xB, z) {
  const len = xB - xA;
  if (len <= 0.05) return;
  addCyl(`WallLog_${tag}`, [(xA + xB) * 0.5, 0.09, z], logR, len, matCedarLog, [0, Math.PI * 0.5, 0], 24);
  addBox(`Chink_${tag}`, [(xA + xB) * 0.5, 0.02, z + 0.10], [len, 0.08, 0.032], matChink, 0.005);
}

for (let row = 0; row < 14; row++) {
  const z = 0.08 + row * 0.202;
  const inWinZ = (z > winZ0 - 0.07 && z < winZ1 + 0.07);
  // Left of chimney
  addWallSegment(`L_${row}`, -3.0, fpL + 0.06, z);
  // Between chimney and window (or all the way right if above/below window)
  if (inWinZ) {
    addWallSegment(`M_${row}`, fpR - 0.06, winX0 - 0.04, z);
    addWallSegment(`R_${row}`, winX1 + 0.04, 3.0, z);
  } else {
    addWallSegment(`MR_${row}`, fpR - 0.06, 3.0, z);
  }
}

// 3. Beveled Timber Window Casing, 6-Pane Wooden Muntins & Exterior Snow Drift!
const frameDepth = 0.34, frameThick = 0.078;
addBox('WinFrameL', [winX0 - frameThick * 0.5, -0.01, (winZ0 + winZ1) * 0.5], [frameThick, frameDepth, winZ1 - winZ0 + frameThick * 2], matWindowWood, 0.010);
addBox('WinFrameR', [winX1 + frameThick * 0.5, -0.01, (winZ0 + winZ1) * 0.5], [frameThick, frameDepth, winZ1 - winZ0 + frameThick * 2], matWindowWood, 0.010);
addBox('WinFrameT', [(winX0 + winX1) * 0.5, -0.01, winZ1 + frameThick * 0.5], [winX1 - winX0 + frameThick * 2.5, frameDepth + 0.04, frameThick], matWindowWood, 0.010);
addBox('WinSill', [(winX0 + winX1) * 0.5, -0.06, winZ0 - 0.036], [winX1 - winX0 + frameThick * 2.8, frameDepth + 0.12, 0.072], matMantelOak, 0.012);

// 3D Wooden Muntin Cross-Bars right inside the window (alpha=1 so snow/Santa pass behind them!)
const midWinX = (winX0 + winX1) * 0.5;
const paneH = (winZ1 - winZ0) / 3.0;
addBox('WinMuntinV', [midWinX, 0.02, (winZ0 + winZ1) * 0.5], [0.026, 0.045, winZ1 - winZ0], matWindowWood, 0.004);
addBox('WinMuntinH1', [midWinX, 0.02, winZ0 + paneH], [winX1 - winX0, 0.045, 0.026], matWindowWood, 0.004);
addBox('WinMuntinH2', [midWinX, 0.02, winZ0 + paneH * 2.0], [winX1 - winX0, 0.045, 0.026], matWindowWood, 0.004);

// Fresh snowdrift resting on the exterior window sill & bottom muntins!
for (let s = 0; s < 8; s++) {
  const sx = winX0 + 0.08 + s * ((winX1 - winX0 - 0.16) / 7.0);
  bpy.ops.mesh.primitive_uv_sphere_add({ radius: rr(0.05, 0.085), location: [sx, 0.09, winZ0 + 0.015] });
  const sb = C.active_object;
  sb.name = `WinOuterSnow_${s}`;
  sb.scale = [1.5, 0.7, 0.45];
  sb.data.shade_smooth();
  sb.data.materials.append(matSnow);
}

// Ceramic Holiday Cocoa Mug on the inner window sill
addCyl('CocoaMug', [winX0 + 0.20, -0.13, winZ0 + 0.055], 0.048, 0.11, matMug, [0, 0, 0], 28);
bpy.ops.mesh.primitive_torus_add({ major_radius: 0.034, minor_radius: 0.009, location: [winX0 + 0.252, -0.13, winZ0 + 0.055], rotation: [Math.PI * 0.5, 0, 0] });
const mugHandle = C.active_object;
mugHandle.name = 'CocoaMugHandle';
mugHandle.data.shade_smooth();
mugHandle.data.materials.append(matMug);

// 4. Grand 3D Sculpted River-Stone Fireplace & 3D Brick Firebox!
addBox('ChimneyPierL', [(fpL + fbL) * 0.5, -0.11, 1.35], [fbL - fpL, 0.38, 2.70], matMortar, 0.01);
addBox('ChimneyPierR', [(fbR + fpR) * 0.5, -0.11, 1.35], [fpR - fbR, 0.38, 2.70], matMortar, 0.01);
addBox('ChimneyUpper', [fpCx, -0.11, 1.92], [fbW + 0.06, 0.38, 1.66], matMortar, 0.01);

// Deep Sooty Running-Bond 3D Firebrick Chamber!
addBox('FireboxBackWall', [fpCx, 0.24, 0.65], [fbW + 0.20, 0.06, 1.15], matMortar, 0.003);
for (let br = 0; br < 14; br++) {
  const bz = hearthZ + 0.035 + br * 0.072;
  const off = (br % 2) * 0.065;
  for (let bc = -4; bc <= 4; bc++) {
    const bx = fpCx + bc * 0.13 + off;
    if (bx > fbL - 0.05 && bx < fbR + 0.05) {
      addBox(`FireBrick_${br}_${bc}`, [bx, 0.205, bz], [0.122, 0.035, 0.064], matFirebrick, 0.004);
    }
  }
}
addBox('FireboxSideL', [fbL - 0.02, 0.04, 0.65], [0.08, 0.44, 1.12], matFirebrick, 0.005, [0, 0, 0.14]);
addBox('FireboxSideR', [fbR + 0.02, 0.04, 0.65], [0.08, 0.44, 1.12], matFirebrick, 0.005, [0, 0, -0.14]);
addBox('FireboxFloor', [fpCx, 0.02, hearthZ - 0.02], [fbW + 0.12, 0.46, 0.06], matFirebrick, 0.005);

// Raised Flagstone Hearth Bench
addBox('HearthBase', [fpCx, -0.34, hearthZ * 0.5], [fpW + 0.24, 0.64, hearthZ - 0.02], matMortar, 0.01);
for (let s = 0; s < 6; s++) {
  const sw = (fpW + 0.28) / 6.0;
  const sx = (fpCx - (fpW + 0.28) * 0.5) + (s + 0.5) * sw;
  addBox(`HearthSlab_${s}`, [sx, -0.35, hearthZ + 0.01], [sw - 0.012, 0.68, 0.055], stoneMats[s % stoneMats.length], 0.014);
}

function addRiverStone(name, x, y, z, sx, sy, sz, rotZ = 0) {
  bpy.ops.mesh.primitive_ico_sphere_add({ subdivisions: 3, radius: 0.5, location: [x, y, z] });
  const st = C.active_object;
  st.name = name;
  const meshData = bulk.mesh_read({ object: st.name, evaluated: false });
  const pos = meshData.positions;
  const ph1 = rand() * 10, ph2 = rand() * 10, ph3 = rand() * 10;
  for (let i = 0; i < pos.length; i += 3) {
    let vx = pos[i], vy = pos[i + 1], vz = pos[i + 2];
    vx = Math.sign(vx) * Math.pow(Math.abs(vx) * 2.0, 0.72) * 0.5;
    vz = Math.sign(vz) * Math.pow(Math.abs(vz) * 2.0, 0.75) * 0.5;
    vy = Math.sign(vy) * Math.pow(Math.abs(vy) * 2.0, 0.80) * 0.5;
    const lump = 1.0 + 0.13 * Math.sin(vx * 7.0 + ph1) * Math.cos(vz * 7.0 + ph2)
                     + 0.07 * Math.sin((vx + vy) * 13.0 + ph3);
    pos[i] = vx * sx * lump;
    pos[i + 1] = vy * sy * lump;
    pos[i + 2] = vz * sz * lump;
  }
  bulk.mesh_upload({
    object: st.name,
    positions: pos,
    face_vertices: meshData.face_vertices,
    face_sizes: meshData.face_sizes
  });
  st.rotation_euler = [rr(-0.06, 0.06), rotZ + rr(-0.05, 0.05), rr(-0.04, 0.04)];
  st.data.shade_smooth();
  st.data.materials.append(stoneMats[Math.floor(rand() * stoneMats.length)]);
  return st;
}

// Pack river stones tightly across both piers (all the way to fbL and fbR!) and upper chimney!
let stoneId = 0;
const rowH = 0.142;
for (let r = 0; r < 18; r++) {
  const z = hearthZ + 0.08 + r * rowH;
  const archCurveZ = fbTopZ + 0.16;
  if (z < archCurveZ) {
    // Left pier: pack cleanly from fpL+0.03 to fbL-0.01
    const pierLW = (fbL - 0.01) - (fpL + 0.03);
    const splitL = (r % 2 === 0) ? 0.56 : 0.44;
    const wL1 = pierLW * splitL;
    const wL2 = pierLW * (1.0 - splitL);
    addRiverStone(`StonePL1_${r}`, fpL + 0.03 + wL1 * 0.5, -0.295 + rr(-0.01, 0.012), z, wL1 * 0.94, 0.11, rowH * 0.91);
    addRiverStone(`StonePL2_${r}`, fpL + 0.03 + wL1 + wL2 * 0.5, -0.295 + rr(-0.01, 0.012), z, wL2 * 0.94, 0.11, rowH * 0.91);

    // Right pier: pack cleanly from fbR+0.01 to fpR-0.03
    const pierRW = (fpR - 0.03) - (fbR + 0.01);
    const splitR = (r % 2 === 0) ? 0.45 : 0.55;
    const wR1 = pierRW * splitR;
    const wR2 = pierRW * (1.0 - splitR);
    addRiverStone(`StonePR1_${r}`, fbR + 0.01 + wR1 * 0.5, -0.295 + rr(-0.01, 0.012), z, wR1 * 0.94, 0.11, rowH * 0.91);
    addRiverStone(`StonePR2_${r}`, fbR + 0.01 + wR1 + wR2 * 0.5, -0.295 + rr(-0.01, 0.012), z, wR2 * 0.94, 0.11, rowH * 0.91);
  } else {
    // Full span above arch
    let x = fpL + 0.04 + (r % 2) * 0.09;
    while (x < fpR - 0.06) {
      let w = rr(0.18, 0.28);
      if (x + w > fpR - 0.03) w = (fpR - 0.03) - x;
      if (w > 0.09) {
        addRiverStone(`StoneUp_${stoneId++}`, x + w * 0.5, -0.295 + rr(-0.01, 0.012), z, w * 0.94, 0.11, rowH * 0.91);
      }
      x += w + 0.012;
    }
  }
  addRiverStone(`StoneSideL_${r}`, fpL + 0.01, -0.14 + (r % 2) * 0.05, z, 0.09, 0.24, rowH * 0.90);
  addRiverStone(`StoneSideR_${r}`, fpR - 0.01, -0.14 + (r % 2) * 0.05, z, 0.09, 0.24, rowH * 0.90);
}

// Keystone Stone Arch Voussoirs
const numVoussoirs = 9;
for (let i = 0; i < numVoussoirs; i++) {
  const t = (i + 0.5) / numVoussoirs;
  const u = (t - 0.5) * 2.0;
  const vx = fpCx + u * (fbW * 0.51);
  const vz = fbTopZ + 0.02 + 0.105 * (1.0 - u * u);
  const tilt = -Math.atan2(-2.0 * 0.105 * u, fbW * 0.51);
  const isKeystone = (i === 4);
  addRiverStone(`Voussoir_${i}`, vx, -0.308, vz, isKeystone ? 0.145 : 0.125, 0.12, isKeystone ? 0.21 : 0.175, tilt);
}

// Ember bed, 4 Charred Yule Logs & Wrought-Iron Andirons
const emberOb = addRiverStone('EmberCoalBed', fpCx, 0.00, hearthZ + 0.03, fbW * 0.86, 0.34, 0.08);
emberOb.data.materials.clear();
emberOb.data.materials.append(matEmberBed);

addCyl('YuleLogBack', [fpCx, 0.07, hearthZ + 0.14], 0.085, 0.72, matCharredLog, [0.05, Math.PI * 0.5 + 0.04, 0.08], 24);
addCyl('YuleLogLeft', [fpCx - 0.16, -0.03, hearthZ + 0.13], 0.075, 0.56, matCharredLog, [0.12, Math.PI * 0.5 - 0.10, -0.22], 24);
addCyl('YuleLogRight', [fpCx + 0.15, -0.02, hearthZ + 0.13], 0.078, 0.58, matCharredLog, [-0.10, Math.PI * 0.5 + 0.11, 0.20], 24);
addCyl('YuleLogTop', [fpCx - 0.02, -0.01, hearthZ + 0.24], 0.072, 0.64, matCharredLog, [0.03, Math.PI * 0.5 - 0.06, 0.05], 24);
addCyl('YuleLogEndCap', [fpCx + 0.30, 0.005, hearthZ + 0.26], 0.066, 0.015, matCutWoodEnd, [0.03, Math.PI * 0.5 - 0.06, 0.05], 24);

for (const side of [-1, 1]) {
  const ax = fpCx + side * 0.30;
  addBox(`AndironFoot_${side}`, [ax, -0.06, hearthZ + 0.03], [0.035, 0.34, 0.035], matWroughtIron, 0.006);
  addCyl(`AndironPost_${side}`, [ax, -0.19, hearthZ + 0.15], 0.020, 0.24, matWroughtIron, [0, 0, 0], 18);
  bpy.ops.mesh.primitive_uv_sphere_add({ radius: 0.034, location: [ax, -0.19, hearthZ + 0.285] });
  const finial = C.active_object;
  finial.name = `AndironFinial_${side}`;
  finial.data.shade_smooth();
  finial.data.materials.append(matBrass);
}
addCyl('GrateCrossbar', [fpCx, -0.19, hearthZ + 0.11], 0.014, 0.62, matWroughtIron, [0, Math.PI * 0.5, 0], 16);

// 5. Heavy Rough-Hewn Oak Mantelpiece + Candles + 3D Knit Stockings
const mantelZ = 1.48;
const mantelW = fpW + 0.26;
addBox('OakMantelBeam', [fpCx, -0.37, mantelZ], [mantelW, 0.30, 0.115], matMantelOak, 0.016);
addBox('OakMantelCorbelL', [fpCx - fpW * 0.36, -0.33, mantelZ - 0.11], [0.11, 0.20, 0.14], matMantelOak, 0.014);
addBox('OakMantelCorbelR', [fpCx + fpW * 0.36, -0.33, mantelZ - 0.11], [0.11, 0.20, 0.14], matMantelOak, 0.014);

const candleLights = [];
const candleSpecs = [
  [fpCx - mantelW * 0.40, -0.39, 0.19, 0.036],
  [fpCx - mantelW * 0.31, -0.37, 0.13, 0.033],
  [fpCx + mantelW * 0.38, -0.38, 0.17, 0.036]
];
candleSpecs.forEach(([cx, cy, ch, cr], idx) => {
  const baseZ = mantelZ + 0.058;
  addCyl(`CandleBase_${idx}`, [cx, cy, baseZ + 0.012], cr * 1.55, 0.024, matBrass, [0, 0, 0], 28);
  addCyl(`CandleWax_${idx}`, [cx, cy, baseZ + 0.024 + ch * 0.5], cr, ch, matCandleWax, [0, 0, 0], 28);
  bpy.ops.mesh.primitive_uv_sphere_add({ radius: 0.013, location: [cx, cy, baseZ + 0.028 + ch + 0.018] });
  const fl = C.active_object;
  fl.name = `CandleFlame_${idx}`;
  fl.scale = [0.7, 0.7, 1.8];
  fl.data.shade_smooth();
  fl.data.materials.append(matCandleFlame);

  const lData = D.lights.new(`CandleLight_${idx}`, 'POINT');
  lData.color = [1.0, 0.64, 0.24];
  lData.energy = 14.0;
  lData.shadow_soft_size = 0.05;
  const lOb = D.objects.new(`CandleLight_${idx}`, lData);
  scene.collection.objects.link(lOb);
  lOb.location = [cx, cy - 0.03, baseZ + ch + 0.06];
  candleLights.push(lOb);
});

function add3DStocking(name, x, y, topZ, woolMat) {
  addBox(`${name}_Cuff`, [x, y, topZ - 0.045], [0.135, 0.075, 0.085], matSherpa, 0.024);
  addCyl(`${name}_Leg`, [x, y, topZ - 0.165], 0.056, 0.20, woolMat, [0, 0.04, 0], 24);
  bpy.ops.mesh.primitive_uv_sphere_add({ radius: 0.058, location: [x, y, topZ - 0.255] });
  const heel = C.active_object;
  heel.name = `${name}_Heel`;
  heel.data.shade_smooth();
  heel.data.materials.append(woolMat);
  addCyl(`${name}_Foot`, [x + 0.058, y, topZ - 0.268], 0.052, 0.13, woolMat, [0, Math.PI * 0.5 + 0.22, 0], 24);
  bpy.ops.mesh.primitive_uv_sphere_add({ radius: 0.052, location: [x + 0.115, y, topZ - 0.282] });
  const toe = C.active_object;
  toe.name = `${name}_Toe`;
  toe.data.shade_smooth();
  toe.data.materials.append(woolMat);
}
add3DStocking('Stocking1', fpCx - 0.62, -0.45, mantelZ - 0.04, matWoolRed);
add3DStocking('Stocking2', fpCx - 0.30, -0.45, mantelZ - 0.05, matWoolGreen);
add3DStocking('Stocking3', fpCx + 0.56, -0.45, mantelZ - 0.04, matWoolBerry);

// 6. Feathery Lush 3D Evergreen Pine Bough Garlands + Velvet Ribbon Bows + Exact Bulb Sockets
const bulbWorldCoords = [];

function addVelvetBow(name, x, y, z) {
  for (const side of [-1, 1]) {
    bpy.ops.mesh.primitive_torus_add({
      major_radius: 0.036, minor_radius: 0.012,
      location: [x + side * 0.034, y, z + 0.01],
      rotation: [Math.PI * 0.45, side * 0.35, 0]
    });
    const loop = C.active_object;
    loop.name = `${name}_Loop_${side}`;
    loop.scale = [1.2, 0.7, 1.0];
    loop.data.shade_smooth();
    loop.data.materials.append(matRibbonRed);

    addBox(`${name}_Tail_${side}`, [x + side * 0.026, y, z - 0.055], [0.022, 0.008, 0.10], matRibbonRed, 0.003, [0, -side * 0.22, 0]);
  }
}

function build3DGarland(prefix, xStart, xEnd, yBase, zBase, swags, sagDepth, bulbCount) {
  const span = xEnd - xStart;
  const steps = Math.round(span / 0.020);
  for (let i = 0; i <= steps; i++) {
    const u = i / steps;
    const x = xStart + u * span;
    const w = Math.sin(Math.PI * swags * u);
    const z = zBase - sagDepth * (w * w);
    const y = yBase - 0.02 * (w * w);

    // 8 fine feathery fir needle sprigs per step
    for (let s = 0; s < 8; s++) {
      const angY = rr(-1.05, 1.05);
      const angZ = (s / 8.0) * Math.PI * 2 + rr(-0.3, 0.3);
      const len = rr(0.085, 0.135);
      bpy.ops.mesh.primitive_cone_add({
        vertices: 6, radius1: 0.013, radius2: 0.002, depth: len,
        location: [x + Math.cos(angZ) * 0.018, y + rr(-0.02, 0.015), z + Math.sin(angZ) * 0.018],
        rotation: [Math.PI * 0.5 + angY, 0, angZ]
      });
      const sp = C.active_object;
      sp.name = `${prefix}_Sprig_${i}_${s}`;
      sp.data.shade_smooth();
      sp.data.materials.append(matPineNeedle);
    }

    if (i % 9 === 4) {
      for (let b = 0; b < 3; b++) {
        bpy.ops.mesh.primitive_uv_sphere_add({
          radius: 0.012,
          location: [x + rr(-0.015, 0.015), y - 0.035, z + rr(-0.015, 0.015)]
        });
        const berry = C.active_object;
        berry.name = `${prefix}_Berry_${i}_${b}`;
        berry.data.shade_smooth();
        berry.data.materials.append(matHollyBerry);
      }
    }
    if (i % 14 === 7) {
      bpy.ops.mesh.primitive_ico_sphere_add({
        subdivisions: 2, radius: 0.026,
        location: [x, y - 0.036, z - 0.014]
      });
      const cone = C.active_object;
      cone.name = `${prefix}_Cone_${i}`;
      cone.scale = [0.82, 0.82, 1.35];
      cone.data.materials.append(matPinecone);
    }
  }

  // Velvet bows at swag peaks
  for (let k = 1; k < swags; k++) {
    const bx = xStart + (k / swags) * span;
    addVelvetBow(`${prefix}_Bow_${k}`, bx, yBase - 0.045, zBase + 0.01);
  }

  for (let b = 0; b < bulbCount; b++) {
    const u = (b + 0.5) / bulbCount;
    const x = xStart + u * span;
    const w = Math.sin(Math.PI * swags * u);
    const z = zBase - sagDepth * (w * w) - 0.016;
    const y = yBase - 0.046 - 0.02 * (w * w);
    bulbWorldCoords.push([x, y, z]);
  }
}

build3DGarland('MantelGarland', fpCx - mantelW * 0.48, fpCx + mantelW * 0.48, -0.51, mantelZ + 0.01, 4, 0.11, 24);
build3DGarland('WinGarland', winX0 - 0.06, winX1 + 0.06, -0.15, winZ1 + 0.055, 2, 0.075, 14);

// 7. Lush Feathery 3D Needle-Sprig Christmas Tree & Wrapped Gifts Framing Left Hearth!
const treeX = -1.92, treeY = -0.88;
addCyl('TreeTrunk', [treeX, treeY, 0.90], 0.055, 1.80, matCedarLog, [0, 0, 0], 16);
for (let tier = 0; tier < 11; tier++) {
  const tz = 0.28 + tier * 0.165;
  const tr = 0.56 - tier * 0.044;
  const branches = Math.max(7, Math.round(15 - tier * 0.7));
  for (let b = 0; b < branches; b++) {
    const ang = (b / branches) * Math.PI * 2 + tier * 0.55;
    if (Math.cos(ang) < -0.45 && Math.sin(ang) > 0.35) continue;
    const dirX = Math.cos(ang), dirY = Math.sin(ang);
    // Main branch stem + radiating fine fir needle sprigs pointing OUTWARD (cone tip at outer end!)
    for (let seg = 1; seg <= 4; seg++) {
      const dist = (seg / 4.0) * tr;
      const px = treeX + dirX * dist;
      const py = treeY + dirY * dist;
      const pz = tz - dist * 0.24;
      for (let sp = 0; sp < 4; sp++) {
        const sAng = ang + rr(-0.65, 0.65);
        const pitch = Math.PI * 0.58 + rr(-0.18, 0.18); // Tip points outward & slightly down!
        const sLen = rr(0.10, 0.15) * (1.15 - 0.15 * seg);
        bpy.ops.mesh.primitive_cone_add({
          vertices: 6, radius1: 0.015, radius2: 0.002, depth: sLen,
          location: [px + Math.cos(sAng) * (sLen * 0.35), py + Math.sin(sAng) * (sLen * 0.35), pz + rr(-0.015, 0.015)],
          rotation: [pitch, 0, sAng - Math.PI * 0.5]
        });
        const needle = C.active_object;
        needle.name = `TreeSprig_${tier}_${b}_${seg}_${sp}`;
        needle.data.shade_smooth();
        needle.data.materials.append(matPineNeedle);
      }
    }
  }
  // Glossy glass ornaments + live Christmas light coordinates nestled on the boughs
  for (let o = 0; o < 2; o++) {
    const ang = -0.60 + o * 0.56 + (tier % 2) * 0.24;
    const ox = treeX + Math.cos(ang) * (tr * 0.86);
    const oy = treeY + Math.sin(ang) * (tr * 0.86);
    const oz = tz - tr * 0.22;
    bpy.ops.mesh.primitive_uv_sphere_add({ radius: 0.030, location: [ox, oy, oz] });
    const orn = C.active_object;
    orn.name = `TreeOrn_${tier}_${o}`;
    orn.data.shade_smooth();
    orn.data.materials.append((tier + o) % 2 === 0 ? matGoldOrn : matRedOrn);
    if (tier < 10) {
      bulbWorldCoords.push([ox + 0.03, oy - 0.03, oz + 0.025]);
    }
  }
}

// Wrapped Holiday Presents + Firewood beside Hearth
addBox('GiftBox1', [-1.62, -0.92, 0.11], [0.26, 0.24, 0.22], matWoolRed, 0.010, [0, 0, 0.24]);
addBox('GiftRibbon1A', [-1.62, -0.92, 0.11], [0.268, 0.038, 0.228], matGoldOrn, 0.004, [0, 0, 0.24]);
addBox('GiftRibbon1B', [-1.62, -0.92, 0.11], [0.038, 0.248, 0.228], matGoldOrn, 0.004, [0, 0, 0.24]);
addVelvetBow('Gift1Bow', -1.62, -0.92, 0.225);

addBox('GiftBox2', [-1.35, -1.00, 0.08], [0.20, 0.20, 0.16], matWoolGreen, 0.010, [0, 0, -0.18]);
addBox('GiftRibbon2A', [-1.35, -1.00, 0.08], [0.208, 0.034, 0.168], matSherpa, 0.004, [0, 0, -0.18]);
addBox('GiftRibbon2B', [-1.35, -1.00, 0.08], [0.034, 0.208, 0.168], matSherpa, 0.004, [0, 0, -0.18]);

// Lights
const moonLightData = D.lights.new('WindowMoonlight', 'AREA');
moonLightData.color = [0.46, 0.68, 1.0];
moonLightData.energy = 85.0;
moonLightData.size = 1.25;
const moonLight = D.objects.new('WindowMoonlight', moonLightData);
scene.collection.objects.link(moonLight);
moonLight.location = [(winX0 + winX1) * 0.5, 0.55, (winZ0 + winZ1) * 0.5 + 0.2];
moonLight.rotation_euler = [-Math.PI * 0.42, 0.0, 0.18];

const roomFillData = D.lights.new('WarmRoomFill', 'AREA');
roomFillData.color = [1.0, 0.76, 0.52];
roomFillData.energy = 24.0;
roomFillData.size = 3.2;
const roomFill = D.objects.new('WarmRoomFill', roomFillData);
scene.collection.objects.link(roomFill);
roomFill.location = [0.2, -3.2, 2.2];
roomFill.rotation_euler = [Math.PI * 0.35, 0.0, 0.0];

const fireMainData = D.lights.new('FireboxGILight', 'AREA');
fireMainData.color = [1.0, 0.42, 0.09];
fireMainData.energy = 0.0; // Off for Base Pass!
fireMainData.size = 0.55;
const fireMain = D.objects.new('FireboxGILight', fireMainData);
scene.collection.objects.link(fireMain);
fireMain.location = [fpCx, -0.18, hearthZ + 0.36];
fireMain.rotation_euler = [-Math.PI * 0.48, 0.0, 0.0];

const fireCoreData = D.lights.new('FireboxCorePoint', 'POINT');
fireCoreData.color = [1.0, 0.50, 0.12];
fireCoreData.energy = 0.0; // Off for Base Pass!
fireCoreData.shadow_soft_size = 0.18;
const fireCore = D.objects.new('FireboxCorePoint', fireCoreData);
scene.collection.objects.link(fireCore);
fireCore.location = [fpCx, -0.02, hearthZ + 0.34];

C.view_layer.update();

function projTopLeft(xyz) {
  const v = world_to_camera_view(scene, cam, Vector(xyz));
  return [Number(v.x.toFixed(5)), Number((1.0 - v.y).toFixed(5))];
}

const winTL = projTopLeft([winX0, 0.02, winZ1]);
const winBR = projTopLeft([winX1, 0.02, winZ0]);
const fbTL = projTopLeft([fbL, -0.18, fbTopZ + 0.08]);
const fbBR = projTopLeft([fbR, -0.18, hearthZ]);
const bulbsUv = bulbWorldCoords.map(projTopLeft).filter(([u, v]) => u >= 0.01 && u <= 0.99 && v >= 0.01 && v <= 0.99);

await ba.session.save({ path: outputDir + 'yule_room.blend' });

// Render Pass A: Base Ambient + Moonlight + Candles (Fire GI = 0)
await ba.render.frame({
  path: outputDir + 'renders/scene0_base.png',
  engine: 'CYCLES',
  device: 'GPU',
  samples: 144,
  film_transparent: true,
  attach: 'none'
});

// Switch to Pass B: Pure Firelight Global Illumination Pass!
moonLightData.energy = 0.0;
roomFillData.energy = 0.0;
wBg.inputs.get('Strength').default_value = 0.0;
candleLights.forEach(l => { l.data.energy = 0.0; });
matCandleFlame.node_tree.nodes.get('Principled BSDF').inputs.get('Emission Strength').default_value = 0.0;
matCandleWax.node_tree.nodes.get('Principled BSDF').inputs.get('Emission Strength').default_value = 0.0;
matEmberBed.node_tree.nodes.get('Principled BSDF').inputs.get('Emission Strength').default_value = 5.5;
fireMainData.energy = 240.0;
fireCoreData.energy = 175.0;

await ba.render.frame({
  path: outputDir + 'renders/scene0_fire_gi.png',
  engine: 'CYCLES',
  device: 'GPU',
  samples: 144,
  film_transparent: true,
  attach: 'none'
});

return {
  winUv: [winTL[0], winTL[1], winBR[0], winBR[1]],
  fireboxUv: [fbTL[0], fbTL[1], fbBR[0], fbBR[1]],
  bulbCount: bulbsUv.length,
  bulbsUv
};
