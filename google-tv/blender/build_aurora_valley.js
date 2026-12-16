import bpy from 'bpy';

const D = bpy.data;
const C = bpy.context;

// Resolve the output before resetting Blender's current file.
const outputDir = bpy.path.abspath('//');
if (!outputDir) throw new Error('Start from a saved scratch file in the desired output folder.');

await ba.session.reset({ width: 1920, height: 1080, fps: 24 });

const scene = C.scene;
scene.render.engine = 'CYCLES';
scene.cycles.device = 'GPU';
scene.cycles.samples = 144;
scene.cycles.use_denoising = true;
scene.render.film_transparent = true;

try {
  scene.view_settings.view_transform = 'AgX';
  scene.view_settings.look = 'AgX - Medium High Contrast';
} catch (_) {
  scene.view_settings.view_transform = 'Filmic';
}
scene.view_settings.exposure = 0.05;

let seed = 9876543;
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
    const noise = nt.nodes.new('ShaderNodeTexNoise');
    noise.inputs.get('Scale').default_value = opts.noiseScale;
    noise.inputs.get('Detail').default_value = 9.0;
    noise.inputs.get('Roughness').default_value = 0.65;
    const ramp = nt.nodes.new('ShaderNodeValToRGB');
    ramp.color_ramp.elements[0].position = 0.25;
    ramp.color_ramp.elements[0].color = opts.colA ?? baseRgba;
    ramp.color_ramp.elements[1].position = 0.80;
    ramp.color_ramp.elements[1].color = opts.colB ?? baseRgba;
    const bump = nt.nodes.new('ShaderNodeBump');
    bump.inputs.get('Strength').default_value = opts.bumpStrength ?? 0.25;
    bump.inputs.get('Distance').default_value = 0.04;
    nt.links.new(texCoord.outputs.get('Object'), noise.inputs.get('Vector'));
    nt.links.new(noise.outputs.get('Fac'), ramp.inputs.get('Fac'));
    nt.links.new(ramp.outputs.get('Color'), bsdf.inputs.get('Base Color'));
    nt.links.new(noise.outputs.get('Fac'), bump.inputs.get('Height'));
    nt.links.new(bump.outputs.get('Normal'), bsdf.inputs.get('Normal'));
  }
  return m;
}

const matSnowTerrain = makeMat('SnowTerrain', [0.42, 0.56, 0.82, 1], 0.58, 0.0, {
  subsurface: 0.40, subsurfaceRadius: [0.5, 0.7, 1.0],
  noiseScale: 10.0, colA: [0.54, 0.68, 0.92, 1], colB: [0.24, 0.36, 0.64, 1], bumpStrength: 0.16
});
const matPeakSnow = makeMat('PeakSnow', [0.36, 0.48, 0.76, 1], 0.66, 0.0, {
  noiseScale: 7.0, colA: [0.62, 0.75, 0.96, 1], colB: [0.10, 0.17, 0.36, 1], bumpStrength: 0.45
});
const matFarPeak = makeMat('FarPeak', [0.22, 0.32, 0.58, 1], 0.75, 0.0, {
  noiseScale: 5.0, colA: [0.44, 0.58, 0.86, 1], colB: [0.08, 0.14, 0.30, 1], bumpStrength: 0.35
});
const matDarkFir = makeMat('DarkFir', [0.015, 0.048, 0.052, 1], 0.72, 0.0, {
  noiseScale: 30.0, colA: [0.025, 0.075, 0.075, 1], colB: [0.008, 0.028, 0.032, 1], bumpStrength: 0.25
});
const matTreeSnow = makeMat('TreeSnow', [0.56, 0.70, 0.92, 1], 0.58, 0.0, {
  subsurface: 0.35
});
const matCabinLog = makeMat('CabinTimber', [0.18, 0.082, 0.038, 1], 0.50, 0.0, {
  noiseScale: 22.0, colA: [0.24, 0.112, 0.052, 1], colB: [0.09, 0.042, 0.020, 1], bumpStrength: 0.28
});
const matCabinStone = makeMat('CabinChimney', [0.16, 0.145, 0.14, 1], 0.82, 0.0, {
  noiseScale: 35.0, colA: [0.22, 0.20, 0.19, 1], colB: [0.09, 0.085, 0.085, 1], bumpStrength: 0.45
});
const matWarmWindow = makeMat('GlowingCabinWindow', [1.0, 0.76, 0.34, 1], 0.1, 0.0, {
  emission: [1.0, 0.64, 0.20, 1], emissionStrength: 24.0
});
const matFairyBulb = makeMat('FairyBulb', [1.0, 0.80, 0.38, 1], 0.1, 0.0, {
  emission: [1.0, 0.68, 0.22, 1], emissionStrength: 28.0
});

const world = D.worlds.get('World') || D.worlds.new('World');
scene.world = world;
world.use_nodes = true;
const wBg = world.node_tree.nodes.get('Background');
wBg.inputs.get('Color').default_value = [0.015, 0.042, 0.115, 1.0];
wBg.inputs.get('Strength').default_value = 0.22;

const camData = D.cameras.new('ValleyCam');
camData.lens = 34.0;
camData.sensor_width = 36.0;
const cam = D.objects.new('ValleyCam', camData);
scene.collection.objects.link(cam);
cam.location = [0.0, -14.0, 2.25];
cam.rotation_euler = [Math.PI * 0.5 - 0.038, 0.0, 0.0];
scene.camera = cam;

function valleyZ(x, y) {
  const tPath = Math.max(0.0, Math.min(1.0, (y + 13.0) / 16.5));
  const pathCenter = -0.8 + 4.8 * tPath + 1.5 * Math.sin(tPath * Math.PI * 1.5);
  const dPath = Math.abs(x - pathCenter);
  return 0.38 * Math.sin(x * 0.20 + 0.6) * Math.cos(y * 0.16)
       + 0.18 * Math.sin(x * 0.52 - y * 0.32)
       + Math.max(0.0, (y - 2.0) * 0.10)
       + Math.pow(Math.abs(x) / 15.0, 1.8) * 0.55
       - 0.22 * Math.exp(-(dPath * dPath) / 0.90) * (1.0 - 0.25 * tPath);
}

// 1. Extended Rolling 3D Snow Valley Floor (extends all the way under camera y=-16..+24 so bottom is 100% solid snow!)
bpy.ops.mesh.primitive_grid_add({ x_subdivisions: 120, y_subdivisions: 96, size: 1.0, location: [0, 4.0, 0] });
const ground = C.active_object;
ground.name = 'SnowValley';
const gMesh = bulk.mesh_read({ object: ground.name, evaluated: false });
const gPos = gMesh.positions;
for (let i = 0; i < gPos.length; i += 3) {
  const x = gPos[i] * 42.0;
  const y = gPos[i + 1] * 42.0 + 4.0; // -17 .. +25
  gPos[i] = x;
  gPos[i + 1] = y;
  gPos[i + 2] = valleyZ(x, y);
}
bulk.mesh_upload({ object: ground.name, positions: gPos, face_vertices: gMesh.face_vertices, face_sizes: gMesh.face_sizes });
ground.data.shade_smooth();
ground.data.materials.append(matSnowTerrain);

// 2. Soaring Cathedral Alpine Mountain Peaks (Mid Ridge + Far Teton Peaks!)
function buildMountainRange(name, yCenter, width, depth, baseZ, heightScale, seedOff, mat) {
  bpy.ops.mesh.primitive_grid_add({ x_subdivisions: 160, y_subdivisions: 40, size: 1.0, location: [0, yCenter, 0] });
  const mtn = C.active_object;
  mtn.name = name;
  const md = bulk.mesh_read({ object: mtn.name, evaluated: false });
  const mp = md.positions;
  for (let i = 0; i < mp.length; i += 3) {
    const ux = mp[i];
    const uy = mp[i + 1];
    const x = ux * width;
    const y = uy * depth;
    const ridgeEnv = Math.max(0.0, 1.0 - Math.pow(uy * 2.0, 2));
    const valleyDip = 1.0 - 0.38 * Math.exp(-Math.pow((ux - 0.05) / 0.22, 2));
    const n1 = 1.0 - Math.abs(Math.sin(x * 0.18 + seedOff));
    const n2 = 1.0 - Math.abs(Math.sin(x * 0.41 - seedOff * 1.7 + y * 0.22));
    const n3 = 1.0 - Math.abs(Math.cos(x * 0.89 + y * 0.58 + seedOff));
    const crag = (0.56 * Math.pow(n1, 1.25) + 0.30 * Math.pow(n2, 1.45) + 0.14 * n3);
    mp[i] = x;
    mp[i + 1] = y;
    mp[i + 2] = baseZ + ridgeEnv * valleyDip * heightScale * crag;
  }
  bulk.mesh_upload({ object: mtn.name, positions: mp, face_vertices: md.face_vertices, face_sizes: md.face_sizes });
  mtn.data.materials.append(mat);
}

buildMountainRange('MidAlpineRange', 21.0, 56.0, 12.0, 0.8, 9.8, 1.2, matPeakSnow);
buildMountainRange('FarAlpineRange', 30.0, 74.0, 16.0, 1.2, 15.2, 3.7, matFarPeak);

// 3. Hand-Crafted Stacked-Log Cozy Winter Cabin (x = 4.2, y = 3.2, unobstructed view!)
const cabX = 4.2, cabY = 3.2;
const cabZ = valleyZ(cabX, cabY) - 0.05;
const yaw = -0.24;
const cy = Math.cos(yaw), sy = Math.sin(yaw);
function cabPt(lx, ly, lz) {
  return [cabX + lx * cy - ly * sy, cabY + lx * sy + ly * cy, cabZ + lz];
}

function addBox(name, loc, scale, mat, rot = [0, 0, 0]) {
  bpy.ops.mesh.primitive_cube_add({ size: 1.0, location: loc, rotation: rot });
  const ob = C.active_object;
  ob.name = name;
  ob.scale = scale;
  bpy.ops.object.transform_apply({ location: false, rotation: false, scale: true });
  const bev = ob.modifiers.new('Bevel', 'BEVEL');
  bev.width = 0.02;
  bev.segments = 2;
  ob.data.shade_smooth();
  ob.data.materials.append(mat);
  return ob;
}

// Cabin dark interior box + stacked round logs on front & side walls!
addBox('CabinCore', cabPt(0, 0, 0.85), [3.1, 2.3, 1.7], matCabinLog, [0, 0, yaw]);
for (let r = 0; r < 9; r++) {
  const lz = 0.12 + r * 0.185;
  // Front & back horizontal logs protruding at notched corners!
  for (const fy of [-1.15, 1.15]) {
    bpy.ops.mesh.primitive_cylinder_add({ vertices: 16, radius: 0.10, depth: 3.45, location: cabPt(0, fy, lz), rotation: [0, Math.PI * 0.5, yaw] });
    C.active_object.data.shade_smooth();
    C.active_object.data.materials.append(matCabinLog);
  }
  for (const fx of [-1.55, 1.55]) {
    bpy.ops.mesh.primitive_cylinder_add({ vertices: 16, radius: 0.10, depth: 2.65, location: cabPt(fx, 0, lz + 0.09), rotation: [Math.PI * 0.5, 0, yaw] });
    C.active_object.data.shade_smooth();
    C.active_object.data.materials.append(matCabinLog);
  }
}

// Gable Triangle Wall + Clean Pitched Roof Slabs + Heavy Overhanging Snow Blanket!
for (let r = 0; r < 6; r++) {
  const lz = 1.78 + r * 0.16;
  const span = Math.max(0.35, 2.35 - r * 0.38);
  bpy.ops.mesh.primitive_cylinder_add({ vertices: 14, radius: 0.09, depth: span, location: cabPt(-1.55, 0, lz), rotation: [Math.PI * 0.5, 0, yaw] });
  C.active_object.data.materials.append(matCabinLog);
}
// Front & Back Pitched Roof Slabs + Deep Rounded Snow Eaves
const pitch = 0.58;
addBox('RoofFront', cabPt(0, -0.72, 2.18), [3.75, 1.72, 0.12], matCabinLog, [pitch, 0, yaw]);
addBox('RoofBack', cabPt(0, 0.72, 2.18), [3.75, 1.72, 0.12], matCabinLog, [-pitch, 0, yaw]);
addBox('RoofSnowFront', cabPt(0, -0.72, 2.30), [3.85, 1.78, 0.18], matTreeSnow, [pitch, 0, yaw]);
addBox('RoofSnowBack', cabPt(0, 0.72, 2.30), [3.85, 1.78, 0.18], matTreeSnow, [-pitch, 0, yaw]);
bpy.ops.mesh.primitive_cylinder_add({ vertices: 18, radius: 0.14, depth: 3.84, location: cabPt(0, 0, 2.72), rotation: [0, Math.PI * 0.5, yaw] });
C.active_object.data.shade_smooth();
C.active_object.data.materials.append(matTreeSnow);

// Stone Chimney & Snow Cap
addBox('Chimney', cabPt(1.05, 0.25, 2.45), [0.46, 0.46, 1.65], matCabinStone, [0, 0, yaw]);
addBox('ChimneySnow', cabPt(1.05, 0.25, 3.30), [0.54, 0.54, 0.11], matTreeSnow, [0, 0, yaw]);

// Glowing Multipane Front Windows & Gable Attic Window
for (const wx of [-0.95, 0.95]) {
  addBox(`WinGlow_${wx}`, cabPt(wx, -1.22, 0.88), [0.56, 0.08, 0.62], matWarmWindow, [0, 0, yaw]);
  addBox(`WinFrameV_${wx}`, cabPt(wx, -1.26, 0.88), [0.045, 0.06, 0.64], matCabinLog, [0, 0, yaw]);
  addBox(`WinFrameH_${wx}`, cabPt(wx, -1.26, 0.88), [0.58, 0.06, 0.045], matCabinLog, [0, 0, yaw]);
  addBox(`WinSillSnow_${wx}`, cabPt(wx, -1.28, 0.55), [0.64, 0.14, 0.07], matTreeSnow, [0, 0, yaw]);
}
// Front Timber Door with Glowing Upper Glass Pane
addBox('FrontDoor', cabPt(0, -1.22, 0.64), [0.56, 0.08, 1.24], matCabinStone, [0, 0, yaw]);
addBox('DoorPane', cabPt(0, -1.25, 0.92), [0.34, 0.06, 0.36], matWarmWindow, [0, 0, yaw]);
// Side Gable Attic Window
addBox('AtticWin', cabPt(-1.60, 0, 2.02), [0.08, 0.44, 0.44], matWarmWindow, [0, 0, yaw]);

// Warm Golden Eave String Lights across the Cabin Front
for (let i = 0; i < 17; i++) {
  const lx = -1.75 + (i / 16.0) * 3.50;
  bpy.ops.mesh.primitive_uv_sphere_add({ radius: 0.038, location: cabPt(lx, -1.42, 1.66) });
  C.active_object.data.materials.append(matFairyBulb);
}

const porchGlowData = D.lights.new('CabinWarmSpill', 'POINT');
porchGlowData.color = [1.0, 0.58, 0.18];
porchGlowData.energy = 780.0;
porchGlowData.shadow_soft_size = 0.9;
const porchGlow = D.objects.new('CabinWarmSpill', porchGlowData);
scene.collection.objects.link(porchGlow);
porchGlow.location = cabPt(-0.1, -2.2, 1.15);

// 4. Snow-Laden 3D Fir Forest (strictly keeping front view of Cabin & Sleigh Path open!)
function addSnowFir(id, x, y, h, lit = false) {
  const baseZ = valleyZ(x, y) - 0.10;
  bpy.ops.mesh.primitive_cylinder_add({ vertices: 10, radius: h * 0.035, depth: h * 0.5, location: [x, y, baseZ + h * 0.25] });
  C.active_object.data.materials.append(matCabinLog);

  const tiers = 8;
  for (let t = 0; t < tiers; t++) {
    const f = t / (tiers - 1);
    const tz = baseZ + h * (0.22 + f * 0.70);
    const tr = h * (0.35 * (1.0 - f * 0.80)) * rr(0.92, 1.08);
    const th = h * 0.23 * (1.0 - f * 0.45);
    bpy.ops.mesh.primitive_cone_add({ vertices: 12, radius1: tr, radius2: tr * 0.14, depth: th, location: [x, y, tz] });
    const cone = C.active_object;
    cone.rotation_euler = [0, 0, rr(0, Math.PI)];
    cone.data.shade_smooth();
    cone.data.materials.append(matDarkFir);

    bpy.ops.mesh.primitive_cone_add({ vertices: 12, radius1: tr * 0.93, radius2: tr * 0.11, depth: th * 0.70, location: [x, y, tz + th * 0.16] });
    const cap = C.active_object;
    cap.rotation_euler = [0, 0, rr(0, Math.PI)];
    cap.data.shade_smooth();
    cap.data.materials.append(matTreeSnow);

    if (lit && t < 7) {
      for (let b = 0; b < 3; b++) {
        const ang = (b / 3.0) * Math.PI * 2 + t * 0.95;
        bpy.ops.mesh.primitive_uv_sphere_add({
          radius: 0.042,
          location: [x + Math.cos(ang) * tr * 0.88, y + Math.sin(ang) * tr * 0.88, tz - th * 0.28]
        });
        C.active_object.data.materials.append(matFairyBulb);
      }
    }
  }
}

addSnowFir('HeroCabinRight', cabX + 2.65, cabY - 0.3, 3.8, true);
addSnowFir('HeroLeftFg', -5.8, -5.4, 4.4, true);
addSnowFir('HeroRightFg', 7.4, -4.8, 4.2, false);

let treeIdx = 0;
for (let i = 0; i < 64; i++) {
  const x = rr(-15.5, 15.5);
  const y = rr(-3.0, 14.5);
  // Keep entire viewing corridor from camera to cabin (x: 1.0..6.8, y < cabY + 1.5) & central valley clear!
  if (x > 0.8 && x < 7.0 && y < cabY + 1.6) continue;
  if (x > -2.5 && x < 2.5 && y < 8.0) continue;
  const h = rr(1.8, 3.5) * (1.0 + Math.max(0, y) * 0.035);
  addSnowFir(`Grove_${treeIdx++}`, x, y, h, false);
}

// 5. Crisp Silver-Blue Moonlight + Subtle Aurora Bounce
const moonSunData = D.lights.new('ArcticMoon', 'SUN');
moonSunData.color = [0.56, 0.76, 1.0];
moonSunData.energy = 2.4;
moonSunData.angle = 0.06;
const moonSun = D.objects.new('ArcticMoon', moonSunData);
scene.collection.objects.link(moonSun);
moonSun.rotation_euler = [0.92, -0.42, 0.52];

const auroraFillData = D.lights.new('AuroraSkyFill', 'AREA');
auroraFillData.color = [0.14, 0.84, 0.68];
auroraFillData.energy = 240.0;
auroraFillData.size = 18.0;
const auroraFill = D.objects.new('AuroraSkyFill', auroraFillData);
scene.collection.objects.link(auroraFill);
auroraFill.location = [-3.0, 4.0, 12.0];
auroraFill.rotation_euler = [0.35, 0.15, 0.0];

await ba.session.save({ path: outputDir + 'aurora_valley.blend' });

const r = await ba.render.frame({
  path: outputDir + 'renders/aurora_valley.png',
  engine: 'CYCLES',
  device: 'GPU',
  samples: 144,
  film_transparent: true,
  attach: 'none'
});

return { objects: D.objects.length, renderMs: r.render_ms };
