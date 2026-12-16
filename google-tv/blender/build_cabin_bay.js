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

let seed = 445566;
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
  if (opts.emission) {
    bsdf.inputs.get('Emission Color').default_value = opts.emission;
    bsdf.inputs.get('Emission Strength').default_value = opts.emissionStrength ?? 1.0;
  }
  if (opts.noiseScale) {
    const texCoord = nt.nodes.new('ShaderNodeTexCoord');
    const noise = nt.nodes.new('ShaderNodeTexNoise');
    noise.inputs.get('Scale').default_value = opts.noiseScale;
    noise.inputs.get('Detail').default_value = 9.0;
    const ramp = nt.nodes.new('ShaderNodeValToRGB');
    ramp.color_ramp.elements[0].position = 0.25;
    ramp.color_ramp.elements[0].color = opts.colA ?? baseRgba;
    ramp.color_ramp.elements[1].position = 0.80;
    ramp.color_ramp.elements[1].color = opts.colB ?? baseRgba;
    const bump = nt.nodes.new('ShaderNodeBump');
    bump.inputs.get('Strength').default_value = opts.bumpStrength ?? 0.24;
    bump.inputs.get('Distance').default_value = 0.015;
    nt.links.new(texCoord.outputs.get('Object'), noise.inputs.get('Vector'));
    nt.links.new(noise.outputs.get('Fac'), ramp.inputs.get('Fac'));
    nt.links.new(ramp.outputs.get('Color'), bsdf.inputs.get('Base Color'));
    nt.links.new(noise.outputs.get('Fac'), bump.inputs.get('Height'));
    nt.links.new(bump.outputs.get('Normal'), bsdf.inputs.get('Normal'));
  }
  return m;
}

const matTimber = makeMat('BayTimber', [0.18, 0.092, 0.044, 1], 0.36, 0.0, {
  noiseScale: 16.0, colA: [0.24, 0.122, 0.058, 1], colB: [0.10, 0.048, 0.022, 1], bumpStrength: 0.24
});
const matMortar = makeMat('BayMortar', [0.055, 0.048, 0.044, 1], 0.94, 0.0, {
  noiseScale: 55.0, colA: [0.075, 0.066, 0.060, 1], colB: [0.038, 0.034, 0.032, 1], bumpStrength: 0.45
});
const stoneMats = [
  makeMat('BayStone1', [0.22, 0.178, 0.150, 1], 0.72, 0.0, { noiseScale: 22.0, colA: [0.28, 0.225, 0.188, 1], colB: [0.13, 0.105, 0.090, 1], bumpStrength: 0.40 }),
  makeMat('BayStone2', [0.16, 0.156, 0.160, 1], 0.66, 0.0, { noiseScale: 26.0, colA: [0.21, 0.205, 0.212, 1], colB: [0.095, 0.092, 0.098, 1], bumpStrength: 0.36 }),
  makeMat('BayStone3', [0.25, 0.188, 0.140, 1], 0.75, 0.0, { noiseScale: 19.0, colA: [0.31, 0.235, 0.175, 1], colB: [0.15, 0.112, 0.085, 1], bumpStrength: 0.44 })
];
const matFirebrick = makeMat('BayBrick', [0.042, 0.024, 0.018, 1], 0.90, 0.0, {
  noiseScale: 38.0, colA: [0.068, 0.036, 0.026, 1], colB: [0.018, 0.011, 0.009, 1], bumpStrength: 0.42
});
const matCharredLog = makeMat('BayCharred', [0.040, 0.022, 0.015, 1], 0.86, 0.0, {
  noiseScale: 30.0, colA: [0.078, 0.042, 0.025, 1], colB: [0.015, 0.009, 0.007, 1], bumpStrength: 0.55
});
const matEmberBed = makeMat('BayEmber', [0.04, 0.015, 0.008, 1], 0.95, 0.0, {
  emission: [1.0, 0.24, 0.03, 1], emissionStrength: 0.8
});
const matBrass = makeMat('BayBrass', [0.78, 0.55, 0.20, 1], 0.22, 0.94);
const matIron = makeMat('BayIron', [0.035, 0.035, 0.038, 1], 0.40, 0.88);
const matPine = makeMat('BayPine', [0.038, 0.135, 0.065, 1], 0.50, 0.0);
const matBerry = makeMat('BayBerry', [0.72, 0.035, 0.055, 1], 0.12, 0.0);
const matRibbon = makeMat('BayRibbon', [0.68, 0.045, 0.075, 1], 0.62, 0.0);

const world = D.worlds.get('World') || D.worlds.new('World');
scene.world = world;
world.use_nodes = true;
world.node_tree.nodes.get('Background').inputs.get('Strength').default_value = 0.0;

const camData = D.cameras.new('BayCam');
camData.lens = 34.0;
camData.sensor_width = 36.0;
const cam = D.objects.new('BayCam', camData);
scene.collection.objects.link(cam);
cam.location = [0.0, -4.0, 1.20];
cam.rotation_euler = [Math.PI * 0.5, 0.0, 0.0];
scene.camera = cam;

function addBox(name, loc, scale, mat, bev = 0.012, rot = [0, 0, 0]) {
  bpy.ops.mesh.primitive_cube_add({ size: 1.0, location: loc, rotation: rot });
  const ob = C.active_object;
  ob.name = name;
  ob.scale = scale;
  bpy.ops.object.transform_apply({ location: false, rotation: false, scale: true });
  if (bev > 0) {
    const b = ob.modifiers.new('Bevel', 'BEVEL');
    b.width = bev;
    b.segments = 3;
  }
  ob.data.shade_smooth();
  ob.data.materials.append(mat);
  return ob;
}

function addCyl(name, loc, r, d, mat, rot = [0, 0, 0], v = 24) {
  bpy.ops.mesh.primitive_cylinder_add({ vertices: v, radius: r, depth: d, location: loc, rotation: rot });
  const ob = C.active_object;
  ob.name = name;
  ob.data.shade_smooth();
  ob.data.materials.append(mat);
  return ob;
}

// At y = 0 (dist 4.0, lens 34, sensor 36x20.25): visible x is [-2.118 .. +2.118], visible z is [0.009 .. 2.391]
// Left-Corner 3D River-Stone Hearth (x: -2.12 .. -0.74, z: 0 .. 1.04)
const hCx = -1.43, hW = 1.38;
const hL = -2.12, hR = -0.74;
const fbL = -1.86, fbR = -1.00, fbW = 0.86, fbTopZ = 0.72, baseZ = 0.08;

// Heavy Timber Panoramic Picture Window Frame + Broad Sill (split cleanly around corner hearth!)
addBox('TopBeam', [0, -0.05, 2.34], [4.5, 0.28, 0.16], matTimber, 0.016);
addBox('LeftPost', [-2.06, -0.05, 1.70], [0.16, 0.28, 1.40], matTimber, 0.016);
addBox('RightPost', [2.06, -0.05, 1.20], [0.16, 0.28, 2.50], matTimber, 0.016);
addBox('WindowSill', [(hR + 2.25) * 0.5, -0.14, 0.17], [2.25 - hR, 0.42, 0.09], matTimber, 0.016);
addBox('UnderSillWall', [(hR + 2.25) * 0.5, -0.04, 0.05], [2.25 - hR, 0.22, 0.18], matTimber, 0.010);

// Warm Pillar Candle on Corner Mantel + Red Ceramic Mug on Window Sill
const matWax = makeMat('BayWax', [0.96, 0.90, 0.76, 1], 0.34, 0.0, {
  emission: [1.0, 0.65, 0.22, 1], emissionStrength: 0.35
});
const matFlame = makeMat('BayFlame', [1.0, 0.92, 0.65, 1], 0.1, 0.0, {
  emission: [1.0, 0.72, 0.24, 1], emissionStrength: 24.0
});
const matMug = makeMat('BayMug', [0.74, 0.10, 0.12, 1], 0.15, 0.0);
addCyl('BayCandleBase', [-0.92, -0.28, 1.095], 0.048, 0.022, matBrass, [0, 0, 0], 24);
addCyl('BayCandleWax', [-0.92, -0.28, 1.18], 0.032, 0.15, matWax, [0, 0, 0], 24);
bpy.ops.mesh.primitive_uv_sphere_add({ radius: 0.012, location: [-0.92, -0.28, 1.275] });
const bFl = C.active_object;
bFl.scale = [0.7, 0.7, 1.8];
bFl.data.materials.append(matFlame);

const cLightData = D.lights.new('BayCandlePt', 'POINT');
cLightData.color = [1.0, 0.64, 0.24];
cLightData.energy = 12.0;
cLightData.shadow_soft_size = 0.05;
const cLight = D.objects.new('BayCandlePt', cLightData);
scene.collection.objects.link(cLight);
cLight.location = [-0.92, -0.32, 1.30];

addCyl('BayMugBody', [1.36, -0.22, 0.27], 0.048, 0.11, matMug, [0, 0, 0], 26);
bpy.ops.mesh.primitive_torus_add({ major_radius: 0.033, minor_radius: 0.009, location: [1.308, -0.22, 0.27], rotation: [Math.PI * 0.5, 0, 0] });
C.active_object.data.materials.append(matMug);

addBox('CornerPierL', [(hL + fbL) * 0.5, -0.22, 0.52], [fbL - hL, 0.34, 1.04], matMortar, 0.01);
addBox('CornerPierR', [(fbR + hR) * 0.5, -0.22, 0.52], [hR - fbR, 0.34, 1.04], matMortar, 0.01);
addBox('CornerUpper', [hCx, -0.22, 0.88], [fbW + 0.06, 0.34, 0.34], matMortar, 0.01);
addBox('CornerBack', [hCx, -0.02, 0.45], [fbW + 0.14, 0.06, 0.82], matFirebrick, 0.005);
addBox('CornerSideL', [fbL, -0.16, 0.45], [0.06, 0.32, 0.82], matFirebrick, 0.005);
addBox('CornerSideR', [fbR, -0.16, 0.45], [0.06, 0.32, 0.82], matFirebrick, 0.005);
addBox('CornerMantel', [hCx, -0.28, 1.04], [hW + 0.12, 0.36, 0.085], matTimber, 0.014);

for (let br = 0; br < 9; br++) {
  const bz = baseZ + 0.04 + br * 0.072;
  const off = (br % 2) * 0.06;
  for (let bc = -3; bc <= 3; bc++) {
    const bx = hCx + bc * 0.125 + off;
    if (bx > fbL && bx < fbR) {
      addBox(`CBrick_${br}_${bc}`, [bx, -0.05, bz], [0.118, 0.03, 0.064], matFirebrick, 0.003);
    }
  }
}

function addStone(name, x, y, z, sx, sy, sz, rotZ = 0) {
  bpy.ops.mesh.primitive_ico_sphere_add({ subdivisions: 3, radius: 0.5, location: [x, y, z] });
  const st = C.active_object;
  st.name = name;
  const md = bulk.mesh_read({ object: st.name, evaluated: false });
  const pos = md.positions;
  const p1 = rand() * 9, p2 = rand() * 9;
  for (let i = 0; i < pos.length; i += 3) {
    let vx = Math.sign(pos[i]) * Math.pow(Math.abs(pos[i]) * 2, 0.74) * 0.5;
    let vy = Math.sign(pos[i+1]) * Math.pow(Math.abs(pos[i+1]) * 2, 0.80) * 0.5;
    let vz = Math.sign(pos[i+2]) * Math.pow(Math.abs(pos[i+2]) * 2, 0.74) * 0.5;
    const lump = 1.0 + 0.12 * Math.sin(vx * 7 + p1) * Math.cos(vz * 7 + p2);
    pos[i] = vx * sx * lump;
    pos[i+1] = vy * sy * lump;
    pos[i+2] = vz * sz * lump;
  }
  bulk.mesh_upload({ object: st.name, positions: pos, face_vertices: md.face_vertices, face_sizes: md.face_sizes });
  st.rotation_euler = [0, rotZ, 0];
  st.data.shade_smooth();
  st.data.materials.append(stoneMats[Math.floor(rand() * stoneMats.length)]);
  return st;
}

for (let r = 0; r < 7; r++) {
  const z = 0.12 + r * 0.13;
  if (z < fbTopZ + 0.10) {
    addStone(`CSL_${r}`, (hL + fbL) * 0.5, -0.37, z, (fbL - hL) * 0.90, 0.10, 0.118);
    addStone(`CSR_${r}`, (fbR + hR) * 0.5, -0.37, z, (hR - fbR) * 0.90, 0.10, 0.118);
  } else {
    for (let k = 0; k < 6; k++) {
      addStone(`CSUp_${r}_${k}`, hL + 0.12 + k * 0.22, -0.37, z, 0.20, 0.10, 0.118);
    }
  }
}
for (let i = 0; i < 7; i++) {
  const u = ((i + 0.5) / 7 - 0.5) * 2.0;
  addStone(`CVous_${i}`, hCx + u * (fbW * 0.5), -0.38, fbTopZ + 0.02 + 0.08 * (1 - u * u), 0.12, 0.11, 0.15, u * 0.32);
}

const emb = addStone('CEmber', hCx, -0.18, baseZ + 0.03, fbW * 0.85, 0.26, 0.07);
emb.data.materials.clear();
emb.data.materials.append(matEmberBed);

addCyl('CLog1', [hCx, -0.14, baseZ + 0.12], 0.07, 0.60, matCharredLog, [0.05, Math.PI * 0.5, 0.08], 22);
addCyl('CLog2', [hCx - 0.10, -0.22, baseZ + 0.11], 0.065, 0.48, matCharredLog, [0.10, Math.PI * 0.5 - 0.1, -0.2], 22);
addCyl('CLog3', [hCx + 0.02, -0.20, baseZ + 0.20], 0.062, 0.54, matCharredLog, [0.02, Math.PI * 0.5 + 0.05, 0.06], 22);
for (const s of [-1, 1]) {
  addCyl(`CAnd_${s}`, [hCx + s * 0.26, -0.30, baseZ + 0.13], 0.016, 0.20, matIron, [0, 0, 0], 16);
  bpy.ops.mesh.primitive_uv_sphere_add({ radius: 0.028, location: [hCx + s * 0.26, -0.30, baseZ + 0.24] });
  C.active_object.data.materials.append(matBrass);
}
addCyl('CBar', [hCx, -0.30, baseZ + 0.10], 0.012, 0.52, matIron, [0, Math.PI * 0.5, 0], 16);

// Lush 3D Pine Garland draped across the Panoramic Top Beam!
const bulbsWorld = [];
const x0 = -1.96, x1 = 1.96, swags = 5;
const steps = 140;
for (let i = 0; i <= steps; i++) {
  const u = i / steps;
  const x = x0 + u * (x1 - x0);
  const w = Math.sin(Math.PI * swags * u);
  const z = 2.27 - 0.10 * (w * w);
  for (let s = 0; s < 6; s++) {
    const angZ = (s / 6) * Math.PI * 2 + rr(-0.3, 0.3);
    bpy.ops.mesh.primitive_cone_add({
      vertices: 6, radius1: 0.014, radius2: 0.002, depth: rr(0.09, 0.14),
      location: [x + Math.cos(angZ) * 0.018, -0.18, z + Math.sin(angZ) * 0.018],
      rotation: [Math.PI * 0.5 + rr(-0.9, 0.9), 0, angZ]
    });
    const sp = C.active_object;
    sp.data.shade_smooth();
    sp.data.materials.append(matPine);
  }
  if (i % 10 === 5) {
    bpy.ops.mesh.primitive_uv_sphere_add({ radius: 0.013, location: [x, -0.21, z] });
    C.active_object.data.materials.append(matBerry);
  }
}
for (let b = 0; b < 32; b++) {
  const u = (b + 0.5) / 32;
  const x = x0 + u * (x1 - x0);
  const w = Math.sin(Math.PI * swags * u);
  bulbsWorld.push([x, -0.22, 2.27 - 0.10 * (w * w) - 0.016]);
}

// Moonlight + Soft Fill for Base Pass
const moonData = D.lights.new('BayMoon', 'AREA');
moonData.color = [0.50, 0.72, 1.0];
moonData.energy = 110.0;
moonData.size = 3.5;
const moon = D.objects.new('BayMoon', moonData);
scene.collection.objects.link(moon);
moon.location = [0.4, 0.8, 1.8];
moon.rotation_euler = [-Math.PI * 0.45, 0, 0.1];

const fillData = D.lights.new('BayFill', 'AREA');
fillData.color = [1.0, 0.76, 0.50];
fillData.energy = 26.0;
fillData.size = 3.5;
const fill = D.objects.new('BayFill', fillData);
scene.collection.objects.link(fill);
fill.location = [0.0, -3.2, 1.8];
fill.rotation_euler = [Math.PI * 0.4, 0, 0];

const fireAData = D.lights.new('BayFireA', 'AREA');
fireAData.color = [1.0, 0.42, 0.09];
fireAData.energy = 0.0;
fireAData.size = 0.45;
const fireA = D.objects.new('BayFireA', fireAData);
scene.collection.objects.link(fireA);
fireA.location = [hCx, -0.34, baseZ + 0.30];
fireA.rotation_euler = [-Math.PI * 0.48, 0, -0.15];

const firePData = D.lights.new('BayFireP', 'POINT');
firePData.color = [1.0, 0.50, 0.12];
firePData.energy = 0.0;
firePData.shadow_soft_size = 0.16;
const fireP = D.objects.new('BayFireP', firePData);
scene.collection.objects.link(fireP);
fireP.location = [hCx, -0.16, baseZ + 0.28];

C.view_layer.update();

function projTopLeft(xyz) {
  const v = world_to_camera_view(scene, cam, Vector(xyz));
  return [Number(v.x.toFixed(5)), Number((1.0 - v.y).toFixed(5))];
}

const fbTL = projTopLeft([fbL, -0.30, fbTopZ + 0.05]);
const fbBR = projTopLeft([fbR, -0.30, baseZ]);
const bulbsUv = bulbsWorld.map(projTopLeft);

await ba.session.save({ path: outputDir + 'cabin_bay.blend' });

await ba.render.frame({
  path: outputDir + 'renders/scene1_bay_base.png',
  engine: 'CYCLES',
  device: 'GPU',
  samples: 128,
  film_transparent: true,
  attach: 'none'
});

moonData.energy = 0.0;
fillData.energy = 0.0;
cLightData.energy = 0.0;
matFlame.node_tree.nodes.get('Principled BSDF').inputs.get('Emission Strength').default_value = 0.0;
matWax.node_tree.nodes.get('Principled BSDF').inputs.get('Emission Strength').default_value = 0.0;
matEmberBed.node_tree.nodes.get('Principled BSDF').inputs.get('Emission Strength').default_value = 5.0;
fireAData.energy = 190.0;
firePData.energy = 135.0;

await ba.render.frame({
  path: outputDir + 'renders/scene1_bay_fire_gi.png',
  engine: 'CYCLES',
  device: 'GPU',
  samples: 128,
  film_transparent: true,
  attach: 'none'
});

return {
  fireboxUv: [fbTL[0], fbTL[1], fbBR[0], fbBR[1]],
  bulbCount: bulbsUv.length,
  bulbsUv
};
