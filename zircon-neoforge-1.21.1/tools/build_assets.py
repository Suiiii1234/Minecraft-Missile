"""Models the Zircon parts in Blender and exports every generated asset of the mod.

Run from the project folder:  python tools/build_assets.py
Needs: bpy (Blender as a module), pillow, numpy, soundfile.
"""
import gzip, json, math, os, random, struct
import bpy, bmesh
import numpy as np
import soundfile as sf
from mathutils import Vector
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..'))
RES = ROOT + '/src/main/resources'
A, D = RES + '/assets/zircon', RES + '/data/zircon'
MODELS, TEX = A + '/models/weapon', A + '/textures/block'
for p in (MODELS, TEX, A + '/textures/item', A + '/sounds', A + '/models/item', A + '/models/block',
          A + '/blockstates', A + '/lang', D + '/recipe', D + '/structure', D + '/loot_table/blocks',
          ROOT + '/blender', ROOT + '/preview'):
    os.makedirs(p, exist_ok=True)

SEG = 40
# Part layout along the missile axis (blocks = metres), nose towards +z, origin at the middle of the stack.
NOSE, STAGE, TAIL = 4.6, -1.4, -4.6


# ---------------------------------------------------------------- textures
def font(size):
    try:
        return ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf', size)
    except OSError:
        return ImageFont.load_default()


# Every part texture is 256x512: u 0..0.75 wraps the body, u 0.75..1 is for fins and fittings.
W, H, BODY_U = 256, 512, 0.75
DARK_UV, METAL_UV, RED_UV = (0.97, 0.03), (0.97, 0.13), (0.97, 0.23)


def paint(name, base, fin, z0, z1, bands=(), seams=(), label=None, ink='#222222', seed=1):
    img = Image.new('RGB', (W, H), base)
    d = ImageDraw.Draw(img)
    bw = int(W * BODY_U)
    y = lambda z: int((1 - (z - z0) / (z1 - z0)) * (H - 1))
    d.rectangle([bw, 0, W, H], fill=fin)
    for a, b, col in bands:
        d.rectangle([0, y(b), bw - 1, y(a)], fill=col)
    for z in seams:
        d.line([0, y(z), bw - 1, y(z)], fill='#55585c', width=1)
        for x in range(4, bw, 12):
            d.point((x, y(z) + 3), fill='#44474b')
    if label:
        f = font(20)
        box = d.textbbox((0, 0), label[0], font=f)
        t = Image.new('RGBA', (box[2] + 4, box[3] + 4))
        ImageDraw.Draw(t).text((2, 2), label[0], font=f, fill=ink)
        t = t.rotate(90, expand=True)
        for cx in (int(bw * 0.25), int(bw * 0.75)):
            img.paste(t, (cx - t.width // 2, y(label[1]) - t.height // 2), t)
    arr = np.asarray(img).astype(float)
    arr += np.random.RandomState(seed).randn(H, W)[..., None] * 3.5
    # swatches used by nozzles, fittings and markings
    for v, col in ((0.03, (22, 22, 24)), (0.13, (112, 112, 118)), (0.23, (170, 34, 30))):
        row = int((1 - v) * H)
        arr[row - 14:row + 14, W - 16:] = col
    Image.fromarray(arr.clip(0, 255).astype(np.uint8)).save(f'{TEX}/{name}.png')


def paint_flame():
    w, h = 64, 128
    t = np.linspace(1, 0, h)[:, None] * np.ones((1, w))          # top of the image = nozzle (t = 1)
    core = np.dstack([np.full_like(t, 255), 70 + 180 * t ** 1.5, 20 + 220 * t ** 4, 255 * np.clip(t * 1.4, 0, 1)])
    core[..., 3] *= 0.8 + 0.2 * np.sin(np.linspace(0, 12 * math.pi, w))[None, :]
    Image.fromarray(core.clip(0, 255).astype(np.uint8), 'RGBA').save(f'{TEX}/flame.png')


# ---------------------------------------------------------------- modelling
class Part:
    def __init__(self, z0=0.0, z1=1.0):
        self.bm = bmesh.new()
        self.uv = self.bm.loops.layers.uv.new('UVMap')
        self.z0, self.z1 = z0, z1

    def v(self, x, y, z):
        # Blender is Z-up; the OBJ exporter turns this back into Minecraft's (x, y, z).
        return self.bm.verts.new((x, -z, y))

    def face(self, verts, uvs):
        f = self.bm.faces.new(verts)
        for loop, uv in zip(f.loops, uvs):
            loop[self.uv].uv = uv

    def vz(self, z):
        return min(1.0, max(0.0, (z - self.z0) / (self.z1 - self.z0)))

    def lathe(self, profile, cx=0.0, cy=0.0, seg=SEG, swatch=None, squash=1.0, upright=False):
        """Surface of revolution. profile = [(z, radius)]. upright turns the axis to +y (launcher)."""
        def point(z, r, a):
            if upright:
                return self.v(cx + r * math.cos(a), z, cy + r * math.sin(a))
            return self.v(cx + r * math.cos(a), cy + r * math.sin(a) * squash, z)
        rings = [[point(z, r, 2 * math.pi * i / seg) for i in range(seg)] for z, r in profile]
        for k in range(len(profile) - 1):
            for i in range(seg):
                j = (i + 1) % seg
                u0, u1 = (1 - i / seg) * BODY_U, (1 - (i + 1) / seg) * BODY_U
                v0, v1 = self.vz(profile[k][0]), self.vz(profile[k + 1][0])
                uvs = [swatch] * 4 if swatch else [(u0, v0), (u1, v0), (u1, v1), (u0, v1)]
                self.face([rings[k][i], rings[k][j], rings[k + 1][j], rings[k + 1][i]], uvs)

    def fin(self, angle, z, root, tip, inner, outer, sweep, thick):
        """Swept, tapered fin: z = rear edge of the root, sweep = setback of the tip's leading edge."""
        lead = z + root
        outline = [(inner, z), (inner, lead), (outer, lead - sweep), (outer, lead - sweep - tip)]
        c, s = math.cos(angle), math.sin(angle)
        pt = lambda r, zz, t: self.v(c * r - s * t, s * r + c * t, zz)
        a = [pt(r, zz, thick * (0.5 if i < 2 else 0.2)) for i, (r, zz) in enumerate(outline)]
        b = [pt(r, zz, -thick * (0.5 if i < 2 else 0.2)) for i, (r, zz) in enumerate(outline)]
        uv = [(0.78 + 0.14 * (r - inner) / (outer - inner), self.vz(zz)) for r, zz in outline]
        self.face(a, uv)
        self.face(b[::-1], uv[::-1])
        for i in range(4):
            j = (i + 1) % 4
            self.face([a[j], a[i], b[i], b[j]], [uv[j], uv[i], uv[i], uv[j]])

    def box(self, x, y, z, sx, sy, sz, swatch=METAL_UV):
        p = [self.v(x + dx * sx / 2, y + dy * sy / 2, z + dz * sz / 2)
             for dz in (-1, 1) for dy in (-1, 1) for dx in (-1, 1)]
        for q in ((0, 2, 3, 1), (4, 5, 7, 6), (0, 1, 5, 4), (2, 6, 7, 3), (0, 4, 6, 2), (1, 3, 7, 5)):
            self.face([p[i] for i in q], [swatch] * 4)

    def nozzle(self, z, r):
        self.lathe([(z + r * 0.5, 0.02), (z + r * 0.3, r * 0.5), (z - r * 0.5, r * 0.8)], swatch=DARK_UV)
        self.lathe([(z - r * 0.5, r * 0.88), (z + 0.01, r * 0.66)], swatch=METAL_UV)

    def finish(self, name, texture):
        bmesh.ops.recalc_face_normals(self.bm, faces=self.bm.faces)
        bmesh.ops.triangulate(self.bm, faces=self.bm.faces)
        me = bpy.data.meshes.new(name)
        self.bm.to_mesh(me)
        for p in me.polygons:
            p.use_smooth = True
        me.set_sharp_from_angle(angle=math.radians(35))
        ob = bpy.data.objects.new(name, me)
        bpy.context.collection.objects.link(ob)
        mat = bpy.data.materials.new(name)
        mat.use_nodes = True
        tex = mat.node_tree.nodes.new('ShaderNodeTexImage')
        tex.image = bpy.data.images.load(f'{TEX}/{texture}.png')
        bsdf = mat.node_tree.nodes['Principled BSDF']
        mat.node_tree.links.new(tex.outputs['Color'], bsdf.inputs['Base Color'])
        bsdf.inputs['Roughness'].default_value = 0.4
        bsdf.inputs['Metallic'].default_value = 0.3
        me.materials.append(mat)
        return ob


def export(ob, name, texture, emissive=False):
    for o in bpy.context.scene.objects:
        o.select_set(o is ob)
    bpy.context.view_layer.objects.active = ob
    path = f'{MODELS}/{name}.obj'
    bpy.ops.wm.obj_export(filepath=path, export_materials=False, export_normals=True, export_uv=True,
                          export_selected_objects=True, export_triangulated_mesh=True)
    lines = [l for l in open(path).read().splitlines() if not l.startswith(('#', 'mtllib', 'usemtl'))]
    with open(path, 'w') as f:
        f.write(f'mtllib {name}.mtl\nusemtl paint\n' + '\n'.join(lines) + '\n')
    with open(f'{MODELS}/{name}.mtl', 'w') as f:
        f.write(f'newmtl paint\nKd 1 1 1 1\nmap_Kd zircon:block/{texture}\n' + ('Ka 1 1 1 1\n' if emissive else ''))
    write_json(f'{MODELS}/{name}.json', {
        'loader': 'neoforge:obj', 'model': f'zircon:models/weapon/{name}.obj', 'flip_v': True,
        'emissive_ambient': emissive, 'automatic_culling': False,
        'textures': {'particle': f'zircon:block/{texture}'}})


def write_json(path, data):
    with open(path, 'w') as f:
        json.dump(data, f, indent=2, ensure_ascii=False)
        f.write('\n')


def missile_body():
    p = Part(STAGE, NOSE)
    r = 0.36
    # cylindrical scramjet stage, then the long flattened nose
    p.lathe([(STAGE, r * 0.9), (STAGE + 0.12, r), (1.9, r)])
    p.lathe([(1.9, r), (2.5, r * 0.94), (3.1, r * 0.80), (3.7, r * 0.59), (4.2, r * 0.36), (NOSE - 0.1, r * 0.17)],
            squash=0.82)
    p.lathe([(NOSE - 0.1, r * 0.17), (NOSE, 0.008)], squash=0.82, swatch=METAL_UV)
    # ventral air intake: ramp, duct and dark mouth
    p.lathe([(STAGE + 0.5, 0.06), (STAGE + 1.0, 0.2), (1.55, 0.21), (1.75, 0.19)], cy=-r * 0.86, seg=24, squash=0.75)
    p.lathe([(1.75, 0.19), (1.68, 0.14), (1.55, 0.02)], cy=-r * 0.86, seg=24, squash=0.75, swatch=DARK_UV)
    p.lathe([(1.55, 0.06), (2.15, 0.004)], cy=-r * 0.86, seg=12, squash=0.6, swatch=METAL_UV)
    # strakes and four folding tail fins
    for side in (0.0, math.pi):
        p.fin(side, -0.5, 1.9, 0.9, r * 0.95, r + 0.16, 0.8, 0.035)
    for i in range(4):
        p.fin(math.pi / 4 + i * math.pi / 2, STAGE + 0.08, 0.75, 0.36, r * 0.93, r + 0.42, 0.4, 0.035)
    p.box(0, r + 0.005, 0.6, 0.09, 0.04, 1.4)
    p.nozzle(STAGE, r * 0.62)
    return p


def missile_booster():
    p = Part(TAIL, STAGE)
    r = 0.39
    p.lathe([(TAIL + 0.16, r * 0.88), (TAIL + 0.3, r), (STAGE - 0.16, r), (STAGE - 0.02, r * 0.92)])
    for z in (TAIL + 0.55, STAGE - 0.4):
        p.lathe([(z - 0.06, r), (z, r * 1.06), (z + 0.06, r)], swatch=METAL_UV)
    for i in range(4):
        a = math.pi / 4 + i * math.pi / 2
        p.fin(a, TAIL + 0.2, 0.95, 0.45, r * 0.93, r + 0.45, 0.55, 0.045)
    p.nozzle(TAIL + 0.16, r * 0.8)
    return p


LAUNCH_BASE = 0.45       # missile tail height above the block floor
CANISTER_TOP = 9.9


def launcher(loaded):
    p = Part(0.0, CANISTER_TOP)
    cx = cz = 0.5         # block models live in 0..1 block space
    # deck plate, four braced feet and the flame deflector
    p.box(cx, 0.1, cz, 2.2, 0.2, 2.2)
    for sx in (-1, 1):
        for sz in (-1, 1):
            p.box(cx + sx * 1.2, 0.07, cz + sz * 1.2, 0.45, 0.14, 0.45, DARK_UV)
            p.box(cx + sx * 0.66, 0.75, cz + sz * 0.66, 0.14, 1.1, 0.14)
    p.lathe([(0.2, 0.5), (LAUNCH_BASE, 0.12)], cx=cx, cy=cz, upright=True, swatch=DARK_UV)
    # canister tube with stiffening rings, open at the top
    p.lathe([(0.35, 0.86), (CANISTER_TOP, 0.86)], cx=cx, cy=cz, upright=True)
    p.lathe([(CANISTER_TOP, 0.78), (0.5, 0.78)], cx=cx, cy=cz, upright=True, swatch=DARK_UV)
    p.lathe([(CANISTER_TOP, 0.86), (CANISTER_TOP, 0.78)], cx=cx, cy=cz, upright=True, swatch=METAL_UV)
    for y in (0.45, 2.6, 5.0, 7.4, 9.65):
        p.lathe([(y, 0.86), (y + 0.02, 0.93), (y + 0.18, 0.93), (y + 0.2, 0.86)], cx=cx, cy=cz, upright=True,
                swatch=METAL_UV)
    p.box(cx + 0.95, 2.0, cz, 0.22, 1.2, 0.6)          # electronics cabinet
    p.box(cx + 1.07, 2.35, cz, 0.04, 0.18, 0.18, RED_UV)
    if loaded:   # closed frangible cover
        p.lathe([(CANISTER_TOP + 0.01, 0.86), (CANISTER_TOP + 0.2, 0.5), (CANISTER_TOP + 0.27, 0.01)],
                cx=cx, cy=cz, upright=True, swatch=RED_UV)
    else:        # cover swung open
        p.box(cx - 1.25, CANISTER_TOP - 0.62, cz, 0.08, 1.4, 1.3)
    return p


def flame():
    p = Part(-1.0, 0.0)          # v: 1 at the nozzle, 0 at the tip
    p.vz = lambda z: min(1.0, max(0.0, z + 1.0))
    for radius, length in ((0.3, 1.0), (0.17, 0.62)):
        p.lathe([(0.0, radius * 0.75), (-length * 0.2, radius), (-length * 0.6, radius * 0.55), (-length, 0.01)], seg=16)
    # the flame texture uses the whole width
    for f in p.bm.faces:
        for loop in f.loops:
            loop[p.uv].uv.x = min(1.0, loop[p.uv].uv.x / BODY_U)
    return p


# ---------------------------------------------------------------- build
bpy.ops.wm.read_factory_settings(use_empty=True)
paint('missile', '#b9bec2', '#54585e', STAGE, NOSE, bands=[(3.7, NOSE, '#2e3034'), (2.05, 2.13, '#aa221e'),
      (STAGE, STAGE + 0.45, '#43464b')], seams=[1.9, 0.9, -0.1, -0.9], label=('3M22  ЦИРКОН', 0.5), seed=2)
paint('booster', '#d6d8d4', '#3c4046', TAIL, STAGE, bands=[(STAGE - 0.3, STAGE, '#2e3034'),
      (TAIL, TAIL + 0.35, '#2e3034'), (-2.35, -2.25, '#aa221e')], seams=[-2.0, -3.0, -3.8], seed=3)
paint('launcher', '#4d5a3f', '#343c2c', 0.0, CANISTER_TOP, bands=[(6.0, 6.25, '#c9a227')],
      seams=[1.4, 3.8, 6.2, 8.6], label=('3С14  УКСК', 4.4), ink='#dcd9c0', seed=4)
paint_flame()

body = missile_body().finish('zircon_body', 'missile')
booster = missile_booster().finish('zircon_booster', 'booster')
export(body, 'body', 'missile')
export(booster, 'booster', 'booster')
bpy.ops.wm.save_as_mainfile(filepath=ROOT + '/blender/zircon_missile.blend', relative_remap=True)

closed = launcher(True).finish('launcher_loaded', 'launcher')
opened = launcher(False).finish('launcher_empty', 'launcher')
export(closed, 'launcher_loaded', 'launcher')
export(opened, 'launcher_empty', 'launcher')
fl = flame().finish('flame', 'flame')
export(fl, 'flame', 'flame', emissive=True)
for o in (closed, opened, fl):
    bpy.data.objects.remove(o)


# ---------------------------------------------------------------- renders (preview and item icons)
def render(path, objects, direction, size, ortho_pad=1.08, background=None, samples=48):
    sc = bpy.context.scene
    for o in sc.objects:
        o.hide_render = o.type == 'MESH' and o not in objects
    cam = sc.camera
    if cam is None:
        cam = bpy.data.objects.new('cam', bpy.data.cameras.new('cam'))
        sc.collection.objects.link(cam)
        sc.camera = cam
        for energy, rot in ((3.5, (50, 20, 30)), (1.6, (65, -30, -110)), (1.2, (-40, 0, 160))):
            sun = bpy.data.objects.new('sun', bpy.data.lights.new('sun', 'SUN'))
            sun.data.energy = energy
            sun.rotation_euler = [math.radians(a) for a in rot]
            sc.collection.objects.link(sun)
        sc.world = bpy.data.worlds.new('w')
        sc.world.use_nodes = True
    bg = sc.world.node_tree.nodes['Background']
    bg.inputs['Color'].default_value = (*(background or (0.35, 0.38, 0.42)), 1)
    bg.inputs['Strength'].default_value = 0.9
    sc.render.engine = 'CYCLES'
    sc.cycles.samples = samples
    sc.render.film_transparent = background is None
    sc.view_settings.view_transform = 'Standard'
    sc.render.resolution_x, sc.render.resolution_y = size
    pts = [o.matrix_world @ Vector(c) for o in objects for c in o.bound_box]
    centre = sum(pts, Vector()) / len(pts)
    d = Vector(direction).normalized()
    rot = d.to_track_quat('Z', 'Y')
    local = [rot.inverted() @ (p - centre) for p in pts]
    wx = max(p.x for p in local) - min(p.x for p in local)
    wy = max(p.y for p in local) - min(p.y for p in local)
    cam.data.type = 'ORTHO'
    aspect = size[0] / size[1]                       # ortho_scale spans the longer side of the picture
    cam.data.ortho_scale = ortho_pad * (max(wx, wy * aspect) if aspect >= 1 else max(wy, wx / aspect))
    cam.location = centre + d * 40
    cam.rotation_euler = rot.to_euler()
    sc.render.filepath = path
    bpy.ops.render.render(write_still=True)


def roll(ob, degrees):
    ob.rotation_euler = (0, math.radians(degrees), 0)
    bpy.context.view_layer.update()


def icon(name, objects, direction):
    big = f'{ROOT}/preview/_{name}.png'
    render(big, objects, direction, (256, 256), ortho_pad=1.02, samples=24)
    Image.open(big).resize((32, 32), Image.LANCZOS).save(f'{A}/textures/item/{name}.png')
    os.remove(big)


# Blender +x is sideways and -y is the nose, so look along x with the nose turned to the upper right.
def diagonal_icon(name, objects):
    big = f'{ROOT}/preview/_{name}.png'
    render(big, objects, (1, 0, 0), (512, 160), ortho_pad=1.02, samples=24)
    img = Image.open(big).convert('RGBA')
    img = img.resize((img.width, img.height * 2), Image.LANCZOS)      # fatter, so it reads at 32 px
    if img.getbbox():
        img = img.crop(img.getbbox())
    img = img.rotate(45, expand=True, resample=Image.BICUBIC)
    img = img.crop(img.getbbox())
    side = max(img.size)
    sq = Image.new('RGBA', (side, side))
    sq.paste(img, ((side - img.width) // 2, (side - img.height) // 2))
    sq.resize((32, 32), Image.LANCZOS).save(f'{A}/textures/item/{name}.png')
    os.remove(big)


diagonal_icon('zircon_missile', [body, booster])
render(ROOT + '/preview/zircon_side.png', [body, booster], (1, -0.25, 0.22), (1600, 520), background=(0.16, 0.2, 0.27))
render(ROOT + '/preview/zircon_nose.png', [body, booster], (0.55, -0.72, -0.32), (1200, 800), background=(0.16, 0.2, 0.27))

# launcher preview, loaded from the exported OBJ so that the picture shows what the game gets
for name in ('launcher_loaded',):
    bpy.ops.wm.obj_import(filepath=f'{MODELS}/{name}.obj')
    ob = bpy.context.selected_objects[0]
    ob.data.materials.clear()
    mat = bpy.data.materials.new('l')
    mat.use_nodes = True
    tex = mat.node_tree.nodes.new('ShaderNodeTexImage')
    tex.image = bpy.data.images.load(f'{TEX}/launcher.png')
    mat.node_tree.links.new(tex.outputs['Color'], mat.node_tree.nodes['Principled BSDF'].inputs['Base Color'])
    ob.data.materials.append(mat)
    render(ROOT + '/preview/launcher.png', [ob], (0.8, -0.6, 0.28), (600, 1100), background=(0.16, 0.2, 0.27))
    icon('zircon_launcher', [ob], (0.8, -0.6, 0.5))
    bpy.data.objects.remove(ob)


def designator_icon():
    img = Image.new('RGBA', (32, 32))
    d = ImageDraw.Draw(img)
    d.rectangle([6, 9, 25, 20], fill='#4d5a3f', outline='#1d2218')
    d.rectangle([22, 7, 29, 22], fill='#2b2f33', outline='#101214')
    d.ellipse([24, 11, 30, 18], fill='#c8302a', outline='#5a0f0c')
    d.rectangle([3, 11, 6, 18], fill='#1d2218')
    d.polygon([(10, 21), (17, 21), (14, 29), (9, 29)], fill='#33392a', outline='#1d2218')
    d.rectangle([9, 6, 18, 9], fill='#2b2f33')
    d.point((12, 13), fill='#7dff8a'), d.point((13, 13), fill='#7dff8a')
    img.save(f'{A}/textures/item/designator.png')


designator_icon()


# ---------------------------------------------------------------- synthesised sounds
RATE = 44100


def noise(seconds, lo, hi, seed):
    """Band-limited noise through an FFT mask."""
    n = int(RATE * seconds)
    spec = np.fft.rfft(np.random.RandomState(seed).randn(n))
    f = np.fft.rfftfreq(n, 1 / RATE)
    spec *= 1 / (1 + (lo / np.maximum(f, 1)) ** 4) / (1 + (f / hi) ** 4)
    out = np.fft.irfft(spec, n)
    return out / np.abs(out).max()


def sound(name, wave, peak=0.9):
    wave = wave / np.abs(wave).max() * peak
    fade = int(RATE * 0.02)
    wave[:fade] *= np.linspace(0, 1, fade)
    wave[-fade:] *= np.linspace(1, 0, fade)
    with sf.SoundFile(f'{A}/sounds/{name}.ogg', 'w', RATE, 1, format='OGG', subtype='VORBIS') as f:
        for i in range(0, len(wave), 4096):      # libsndfile crashes on large single Vorbis writes
            f.write(wave[i:i + 4096])


t = lambda s: np.arange(int(RATE * s)) / RATE
x = t(4.0)
sound('launch', (noise(4, 30, 900, 1) + 0.5 * noise(4, 800, 5000, 2) * np.exp(-x)) * np.minimum(1, x * 8) * np.exp(-x * 0.55))
x = t(2.0)
sound('cruise', (noise(2, 60, 500, 3) + 0.25 * noise(2, 1500, 6000, 4)) * (1 + 0.12 * np.sin(2 * math.pi * 23 * x)), 0.7)
x = t(2.5)
sweep = np.sin(2 * math.pi * np.cumsum(2200 - 650 * x) / RATE)
sound('dive', (0.25 * sweep + noise(2.5, 300, 3000, 5)) * (x / 2.5) ** 1.5)
x = t(6.0)
crack = noise(6, 200, 9000, 6) * np.exp(-x * 14)
rumble = noise(6, 18, 220, 7) * np.exp(-x * 0.75) * np.minimum(1, x * 30)
sound('explosion', np.tanh(2.2 * (crack * 1.1 + rumble + 0.6 * np.sin(2 * math.pi * 34 * x) * np.exp(-x * 2))))
x = t(1.2)
boom = noise(1.2, 25, 1200, 8)
sound('sonic_boom', boom * (np.exp(-x * 18) + np.where(x > 0.14, np.exp(-(x - 0.14) * 14), 0)))

subtitles = {'launch': 'Zircon launches', 'cruise': 'Scramjet roars', 'dive': 'Hypersonic dive',
             'explosion': 'Warhead detonates', 'sonic_boom': 'Sonic boom'}
write_json(A + '/sounds.json', {k: {'subtitle': f'subtitles.zircon.{k}', 'sounds': [f'zircon:{k}']} for k in subtitles})


# ---------------------------------------------------------------- data files
for item in ('zircon_missile', 'designator', 'zircon_launcher'):
    write_json(f'{A}/models/item/{item}.json',
               {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'zircon:item/{item}'}})
for name in ('launcher_loaded', 'launcher_empty'):
    write_json(f'{A}/models/block/{name}.json', {**json.load(open(f'{MODELS}/{name}.json')), 'ambientocclusion': False})
write_json(A + '/blockstates/zircon_launcher.json', {'variants': {
    'loaded=true': {'model': 'zircon:block/launcher_loaded'},
    'loaded=false': {'model': 'zircon:block/launcher_empty'}}})


def lang(code, names):
    write_json(f'{A}/lang/{code}.json', names)


lang('en_us', {
    'item.zircon.zircon_missile': '3M22 Zircon Missile',
    'item.zircon.designator': 'Zircon Target Designator',
    'block.zircon.zircon_launcher': 'Zircon Launcher',
    'entity.zircon.zircon_missile': '3M22 Zircon',
    'itemGroup.zircon': 'Zircon',
    'zircon.tip.missile': 'Right-click a Zircon Launcher to load it',
    'zircon.tip.designator': 'Use on a target to fire. Sneak + use a launcher to fire from that one',
    'zircon.tip.linked': 'Linked launcher: %s %s %s',
    'zircon.msg.linked': 'Launcher linked',
    'zircon.msg.loaded': 'Zircon loaded',
    'zircon.msg.already_loaded': 'The launcher is already loaded',
    'zircon.msg.status_loaded': 'Launcher ready',
    'zircon.msg.status_empty': 'Launcher reloading (a Zircon Missile loads it at once)',
    'zircon.msg.no_link': 'No launcher linked: sneak + use the designator on one',
    'zircon.msg.reloading': 'Launcher reloading',
    'zircon.msg.no_room': 'No open ground beside you for a launcher',
    'zircon.msg.gone': 'The linked launcher is not there any more (or is in another dimension)',
    'zircon.msg.empty': 'The linked launcher is empty',
    'zircon.msg.no_target': 'No target within %s blocks',
    'zircon.msg.too_close': 'Target too close: at least %s blocks from the launcher',
    'zircon.msg.blocked': 'Something blocks the sky above the launcher',
    'zircon.msg.launched': 'Zircon launched at %s %s %s',
    **{f'subtitles.zircon.{k}': v for k, v in subtitles.items()}})

write_json(D + '/recipe/zircon_missile.json', {
    'type': 'minecraft:crafting_shaped', 'pattern': [' I ', 'ITI', 'IBI'],
    'key': {'I': {'item': 'minecraft:iron_ingot'}, 'T': {'item': 'minecraft:tnt'}, 'B': {'item': 'minecraft:blaze_powder'}},
    'result': {'id': 'zircon:zircon_missile', 'count': 1}})
write_json(D + '/recipe/zircon_launcher.json', {
    'type': 'minecraft:crafting_shaped', 'pattern': ['I I', 'IRI', 'BBB'],
    'key': {'I': {'item': 'minecraft:iron_ingot'}, 'R': {'item': 'minecraft:redstone'}, 'B': {'item': 'minecraft:iron_block'}},
    'result': {'id': 'zircon:zircon_launcher', 'count': 1}})
write_json(D + '/recipe/designator.json', {
    'type': 'minecraft:crafting_shaped', 'pattern': ['IIG', 'IR ', 'I  '],
    'key': {'I': {'item': 'minecraft:iron_ingot'}, 'G': {'item': 'minecraft:glass'}, 'R': {'item': 'minecraft:redstone'}},
    'result': {'id': 'zircon:designator', 'count': 1}})
write_json(D + '/loot_table/blocks/zircon_launcher.json', {
    'type': 'minecraft:block',
    'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': 'zircon:zircon_launcher'}],
               'conditions': [{'condition': 'minecraft:survives_explosion'},
                              {'condition': 'minecraft:block_state_property', 'block': 'zircon:zircon_launcher',
                               'properties': {'summoned': 'false'}}]}]})


def empty_structure(path, sx, sy, sz):
    """Minimal gzipped structure NBT for the game tests: all air."""
    name = lambda s: struct.pack('>H', len(s)) + s.encode()
    ints = lambda n, v: bytes([9]) + name(n) + bytes([3]) + struct.pack('>i', len(v)) + b''.join(struct.pack('>i', i) for i in v)
    none = lambda n: bytes([9]) + name(n) + bytes([10]) + struct.pack('>i', 0)
    nbt = (bytes([10]) + name('') + bytes([3]) + name('DataVersion') + struct.pack('>i', 3955)
           + ints('size', [sx, sy, sz]) + none('palette') + none('blocks') + none('entities') + bytes([0]))
    with gzip.GzipFile(path, 'wb', mtime=0) as f:
        f.write(nbt)


empty_structure(D + '/structure/empty.nbt', 9, 12, 9)
for o in ('body', 'booster', 'launcher_loaded', 'launcher_empty', 'flame'):
    n = sum(1 for l in open(f'{MODELS}/{o}.obj') if l.startswith('f '))
    print(o, n, 'triangles')
