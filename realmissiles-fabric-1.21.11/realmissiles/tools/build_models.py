"""Builds the missile meshes, textures and .blend files.  Run:  python tools/build_models.py  (needs bpy, pillow, numpy)"""
import bpy, bmesh, math, os, random
import numpy as np
from PIL import Image, ImageDraw, ImageFont

ASSETS = os.path.abspath('src/main/resources/assets/realmissiles')
BLEND = os.path.abspath('blender')
MESH, TEX, FX = ASSETS + '/meshes', ASSETS + '/textures/entity/missile', ASSETS + '/textures/entity'
for p in (MESH, TEX, BLEND): os.makedirs(p, exist_ok=True)
SEG, W, H, BODY_U = 40, 512, 1024, 0.75

def ogive(z0, z1, r, tip=0.02, n=14):
    return [(z0 + (z1 - z0) * i / n, max(tip * r, r * (1 - (i / n) ** 2) ** 0.75)) for i in range(n + 1)]

class Builder:
    def __init__(self, length):
        self.bm = bmesh.new(); self.uv = self.bm.loops.layers.uv.new('UVMap'); self.L = length
    def v(self, x, y, z):  # z = along the missile, nose positive
        return self.bm.verts.new((x, -z, y))
    def face(self, verts, uvs):
        f = self.bm.faces.new(verts)
        for loop, uv in zip(f.loops, uvs): loop[self.uv].uv = uv
    def vz(self, z): return min(1, max(0, z / self.L + 0.5))
    def lathe(self, profile, cx=0, cy=0, seg=SEG, uvrect=None):
        rings = [[self.v(cx + r * math.cos(2*math.pi*i/seg), cy + r * math.sin(2*math.pi*i/seg), z) for i in range(seg)] for z, r in profile]
        for k in range(len(profile) - 1):
            for i in range(seg):
                j = (i + 1) % seg
                u0, u1 = i / seg * BODY_U, (i + 1) / seg * BODY_U
                v0, v1 = self.vz(profile[k][0]), self.vz(profile[k+1][0])
                uvs = [(u0, v0), (u1, v0), (u1, v1), (u0, v1)] if not uvrect else [uvrect] * 4
                self.face([rings[k][i], rings[k][j], rings[k+1][j], rings[k+1][i]], uvs)
    def fin(self, angle, root, tip, inner, outer, sweep, thick):
        """Tapered, swept fin. root/tip = chord lengths, sweep = how far the tip's leading edge sits back."""
        z0 = sweep[0]  # rear edge of root
        lead = z0 + root; tlead = lead - sweep[1]
        outline = [(inner, z0), (inner, lead), (outer, tlead), (outer, tlead - tip)]
        c, s = math.cos(angle), math.sin(angle)
        def P(r, z, t): return self.v(c*r - s*t, s*r + c*t, z)
        def UV(r, z): return (BODY_U + 0.02 + 0.21 * (r - inner) / max(outer - inner, 1e-3), self.vz(z))
        a = [P(r, z, thick * (0.5 if i < 2 else 0.2)) for i, (r, z) in enumerate(outline)]
        b = [P(r, z, -thick * (0.5 if i < 2 else 0.2)) for i, (r, z) in enumerate(outline)]
        uv = [UV(*p) for p in outline]
        self.face(a, uv); self.face(b[::-1], uv[::-1])
        for i in range(4):
            j = (i + 1) % 4
            self.face([a[j], a[i], b[i], b[j]], [uv[j], uv[i], uv[i], uv[j]])
    def fins(self, n, root, tip, inner, outer, z, sweep, thick, phase=math.pi/4):
        for i in range(n):
            self.fin(phase + 2*math.pi*i/n, root, tip, inner * 0.97, outer, (z, sweep), thick)
    def box(self, x, y, z, sx, sy, sz):
        p = [self.v(x + dx*sx/2, y + dy*sy/2, z + dz*sz/2) for dz in (-1, 1) for dy in (-1, 1) for dx in (-1, 1)]
        for q in ((0,2,3,1), (4,5,7,6), (0,1,5,4), (2,6,7,3), (0,4,6,2), (1,3,7,5)):
            self.face([p[i] for i in q], [(0.99, 0.5)] * 4)
    def nozzle(self, z, r):
        dark = (0.995, 0.02)
        self.lathe([(z + r*0.5, r*0.15), (z, r*0.55), (z - r*0.45, r*0.72)], uvrect=dark)
        self.lathe([(z - r*0.45, r*0.78), (z, r*0.62)], uvrect=dark)

def paint(name, spec, L):
    rnd = random.Random(name)
    img = Image.new('RGB', (W, H), spec['body']); d = ImageDraw.Draw(img)
    bw = int(W * BODY_U)
    def y(z): return int((1 - (z / L + 0.5)) * (H - 1))
    d.rectangle([bw, 0, W, H], fill=spec['fin'])
    for z0, z1, col in spec['zones']: d.rectangle([0, y(z1), bw, y(z0)], fill=col)
    if spec.get('checker'):
        z0, z1 = spec['checker']
        for i in range(4):
            for k in range(2):
                if (i + k) % 2 == 0:
                    d.rectangle([i*bw//4, y(z0 + (z1-z0)*(k+1)/2), (i+1)*bw//4, y(z0 + (z1-z0)*k/2)], fill='#1b1b1b')
        d.rectangle([bw, y(-L*0.3), bw + 64, H], fill='#e8e8e2')
    for z, th, col in spec.get('bands', []): d.rectangle([0, y(z + th/2), bw, y(z - th/2)], fill=col)
    shade = lambda im: im
    lines = Image.new('L', (W, H), 0); ld = ImageDraw.Draw(lines)
    for z in spec['seams']:
        ld.line([0, y(z), bw, y(z)], fill=110, width=2)
        for x in range(6, bw, 16): ld.ellipse([x, y(z)+5, x+3, y(z)+8], fill=120)
    for x in range(0, bw, bw // 4): ld.line([x, y(L*0.2), x, y(-L*0.4)], fill=60, width=1)
    img.paste(Image.new('RGB', (W, H), '#101010'), (0, 0), lines)
    # stencil lettering, rotated to run along the body
    try: font = ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf', 30)
    except OSError: font = ImageFont.load_default()
    box = d.textbbox((0, 0), spec['label'], font=font)
    t = Image.new('RGBA', (box[2] + 4, box[3] + 4)); ImageDraw.Draw(t).text((2, 2), spec['label'], font=font, fill=spec['ink'])
    t = t.rotate(90, expand=True)
    for cx in (int(bw*0.12), int(bw*0.62)):
        img.paste(t, (cx, y(spec['textz']) - t.height // 2), t)
    a = np.asarray(img).astype(float)
    noise = np.random.RandomState(rnd.randrange(1 << 30)).randn(H // 4, W // 4)
    noise = np.asarray(Image.fromarray(((noise * 30) + 128).clip(0, 255).astype(np.uint8)).resize((W, H), Image.BILINEAR)).astype(float) - 128
    a += noise[..., None] * 0.22
    soot = np.clip((np.arange(H) - H * 0.93) / (H * 0.07), 0, 1) * 0.45
    a *= (1 - soot)[:, None, None]
    a[-40:, -5:] = 25  # dark patch for nozzles
    a[H//2-20:H//2+20, -8:] = np.array([60, 62, 66])  # metal patch for fittings
    Image.fromarray(a.clip(0, 255).astype(np.uint8)).save(f'{TEX}/{name}.png')

def make(name, L, D, build, spec):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    b = Builder(L); build(b, L, D / 2)
    bmesh.ops.recalc_face_normals(b.bm, faces=b.bm.faces)
    bmesh.ops.triangulate(b.bm, faces=b.bm.faces)
    me = bpy.data.meshes.new(name); b.bm.to_mesh(me)
    for p in me.polygons: p.use_smooth = True
    me.set_sharp_from_angle(angle=math.radians(35))
    ob = bpy.data.objects.new(name, me); bpy.context.collection.objects.link(ob); ob.select_set(True)
    bpy.context.view_layer.objects.active = ob
    paint(name, spec, L)
    mat = bpy.data.materials.new(name); mat.use_nodes = True
    tex = mat.node_tree.nodes.new('ShaderNodeTexImage'); tex.image = bpy.data.images.load(f'{TEX}/{name}.png')
    bsdf = mat.node_tree.nodes['Principled BSDF']
    mat.node_tree.links.new(tex.outputs['Color'], bsdf.inputs['Base Color'])
    bsdf.inputs['Roughness'].default_value = 0.45; bsdf.inputs['Metallic'].default_value = 0.25
    me.materials.append(mat)
    bpy.ops.wm.save_as_mainfile(filepath=f'{BLEND}/{name}.blend')
    path = f'{MESH}/{name}.obj'
    bpy.ops.wm.obj_export(filepath=path, export_materials=False, export_normals=True, export_uv=True, export_selected_objects=True)
    body = open(path).read()
    open(path, 'w').write(f'# size {L} {D}\n' + body)
    print(name, len(me.polygons), 'triangles')

def hellfire(b, L, R):
    a = L/2
    b.lathe([(-a, R*0.82), (-a+0.04, R), (a-0.2, R)])
    b.lathe([(a-0.2, R), (a-0.14, R*0.96), (a-0.09, R*0.82), (a-0.045, R*0.6), (a-0.012, R*0.34), (a, R*0.02)])
    b.fins(4, 0.42, 0.2, R, 0.165, -a+0.08, 0.2, 0.008)
    b.fins(4, 0.12, 0.05, R, 0.15, a-0.55, 0.07, 0.008)
    b.box(0, R, 0.1, 0.04, 0.03, 0.12); b.box(0, R, -0.35, 0.04, 0.03, 0.12)
    b.nozzle(-a, R)
def maverick(b, L, R):
    a = L/2
    b.lathe([(-a, R*0.8), (-a+0.06, R), (a-0.24, R)])
    b.lathe([(a-0.24, R), (a-0.23, R*0.93)] + [(a-0.23 + 0.23*math.sin(t), R*0.93*math.cos(t) + 0.002) for t in np.linspace(0.15, math.pi/2, 9)])
    b.fins(4, 1.2, 0.12, R, 0.36, -a+0.28, 1.0, 0.018)
    b.fins(4, 0.26, 0.2, R, 0.3, -a+0.02, 0.04, 0.014)
    b.box(0, R, 0.3, 0.06, 0.04, 0.25); b.box(0, R, -0.5, 0.06, 0.04, 0.25)
    b.nozzle(-a, R*0.8)
def tomahawk(b, L, R):
    a = L/2
    b.lathe([(-a+0.05, R*0.55), (-a+0.55, R), (a-0.75, R)])
    b.lathe(ogive(a-0.75, a, R, tip=0.12))
    for side in (0, math.pi):
        b.fin(side, 0.5, 0.34, R*0.9, 1.335, (-0.35, 0.2), 0.04)
    b.fins(4, 0.42, 0.26, R*0.8, 0.52, -a+0.12, 0.2, 0.025, phase=0)
    b.lathe([(-1.9, 0.05), (-1.75, 0.14), (-1.0, 0.15), (-0.85, 0.11)], cy=-R*0.92, seg=20)
    b.lathe([(-0.85, 0.11), (-0.9, 0.08)], cy=-R*0.92, seg=20, uvrect=(0.995, 0.02))
    b.nozzle(-a+0.05, R*0.55)
def atacms(b, L, R):
    a = L/2
    b.lathe([(-a, R*0.9), (-a+0.05, R), (a-1.15, R)])
    b.lathe(ogive(a-1.15, a, R))
    b.fins(4, 0.62, 0.3, R, 0.7, -a+0.03, 0.34, 0.03)
    b.box(0, R, 0.2, 0.08, 0.03, 0.5); b.nozzle(-a, R*0.75)
def iskander(b, L, R):
    a = L/2
    b.lathe([(-a, R*0.93), (-a+0.25, R*0.95), (-a+0.3, R), (a-2.6, R)])
    b.lathe(ogive(a-2.6, a, R, tip=0.035, n=20))
    b.fins(4, 1.0, 0.45, R*0.95, 0.82, -a+0.02, 0.55, 0.05)
    for z in (-a+0.35, a-2.65): b.lathe([(z-0.04, R*1.005), (z, R*1.025), (z+0.04, R*1.005)])
    for i in range(4):
        t = i * math.pi / 2
        b.box(math.cos(t)*R*0.98, math.sin(t)*R*0.98, -a+0.55, 0.1, 0.1, 0.2)
    b.nozzle(-a, R*0.65)
def v2(b, L, R):
    a = L/2
    prof = [(-7.0, 0.42), (-6.3, 0.55), (-5.0, 0.69), (-3.5, 0.79), (-2.0, R), (0.0, R), (1.5, 0.8), (3.0, 0.69), (4.5, 0.51), (5.8, 0.3), (6.6, 0.14), (6.95, 0.03), (7.0, 0.01)]
    b.lathe(prof)
    for i in range(4):
        t = i * math.pi / 2 + math.pi / 4
        b.fin(t, 3.9, 1.5, 0.45, 1.78, (-7.0, 2.9), 0.09)
    b.nozzle(-7.0, 0.42)

def S(body, fin, label, ink, zones, seams, textz, **kw):
    return dict(body=body, fin=fin, label=label, ink=ink, zones=zones, seams=seams, textz=textz, **kw)
make('hellfire', 1.63, 0.18, hellfire, S('#434c35', '#353c2a', 'AGM-114 HELLFIRE', '#e8e2c0', [(0.615, 0.9, '#15181c')], [0.615, 0.3, -0.2, -0.55], 0.05, bands=[(0.45, 0.045, '#d9ab2b'), (-0.4, 0.045, '#7a4a22')]))
make('maverick', 2.49, 0.30, maverick, S('#c3c6bd', '#a9ada3', 'AGM-65 MAVERICK', '#22262b', [(1.005, 1.3, '#202a36')], [1.0, 0.55, -0.2, -0.95], 0.2, bands=[(0.75, 0.06, '#d9ab2b'), (-0.7, 0.06, '#7a4a22')]))
make('tomahawk', 5.56, 0.52, tomahawk, S('#c9cccd', '#a9aeb3', 'BGM-109 TOMAHAWK', '#33383d', [(2.3, 2.8, '#9ba0a6')], [2.03, 1.1, 0.0, -1.1, -2.2], 0.9, bands=[(1.75, 0.07, '#d9ab2b')]))
make('atacms', 3.98, 0.61, atacms, S('#59633f', '#4a5335', 'MGM-140 ATACMS', '#dcd8b8', [(0.84, 2.0, '#4b5436')], [0.84, 0.0, -0.9, -1.6], -0.2, bands=[(0.6, 0.08, '#d9ab2b'), (-1.25, 0.08, '#7a4a22')]))
make('iskander', 7.3, 0.92, iskander, S('#d7d7d0', '#67705a', '9K720 ISKANDER-M', '#2b2f26', [(1.05, 3.7, '#56633f'), (-3.7, -3.2, '#67705a')], [1.05, 0.0, -1.5, -3.2], -0.4))
make('v2', 14.0, 1.65, v2, S('#e8e8e2', '#1b1b1b', 'V-2  A4', '#c0392b', [(4.5, 7.0, '#1b1b1b'), (-7.0, -6.3, '#1b1b1b')], [4.5, 2.0, -0.5, -3.0, -5.0], 3.3, checker=(-3.0, 1.5)))

# ---- effect textures: soft noisy puffs, a glow and a dust ring ----
def noise(seed, n=128):
    r = np.random.RandomState(seed); out = np.zeros((n, n))
    for k, w in ((4, .5), (8, .27), (16, .15), (32, .08)):
        out += w * np.asarray(Image.fromarray((r.rand(k, k) * 255).astype(np.uint8)).resize((n, n), Image.BICUBIC)) / 255
    return out
yy, xx = np.mgrid[0:128, 0:128]; rad = np.hypot(xx - 63.5, yy - 63.5) / 63.5
def save(name, rgb, alpha):
    Image.fromarray(np.dstack([rgb, alpha * 255]).clip(0, 255).astype(np.uint8), 'RGBA').save(f'{FX}/{name}.png')
n = noise(1); alpha = np.clip((1 - rad - (n - 0.5) * 1.1) * 2.2, 0, 1) * (rad < 0.98)
save('smoke', np.dstack([150 + 180*(n-0.5)]*3), alpha * 0.95)
n = noise(2); heat = np.clip((1 - rad) * 1.5 + (n - 0.5) * 1.4, 0, 1)
save('fire', np.dstack([np.full_like(n, 255), 60 + 190*heat**1.3, 10 + 180*heat**3]), np.clip((1 - rad - (n-0.5)*1.2) * 2.5, 0, 1) * (rad < 0.98))
save('glow', np.dstack([np.full_like(n, 255), np.full_like(n, 235), np.full_like(n, 190)]), np.clip(1 - rad, 0, 1) ** 2)
# wave.png (the shockwave gradient) is kept as a ready-made file.
