"""The sofa scene. blender -b -P scene.py -- <what> [a b]   what: test | shots | a shot's name with a range of frames
Everything is set by hand for every frame from out/events.json, there are no keyframes."""
import bpy, json, math, os, sys, random, time
from mathutils import Vector, Matrix, noise
from bpy_extras.object_utils import world_to_camera_view
HERE = os.path.dirname(os.path.abspath(__file__)); OUT = os.path.join(HERE, 'out'); FPS = 30; BAR = 1.6
EV = json.load(open(os.path.join(OUT, 'events.json'))); HITS = [(t, d, v) for t, d, v in EV['hits']]
V = Vector; random.seed(4)
bpy.ops.wm.read_factory_settings(use_empty=True); sc = bpy.context.scene

def mat(name, col, rough=.8, emit=0, metal=0, bump=0, scale=60, sheen=0):
    m = bpy.data.materials.new(name); m.use_nodes = True; nt = m.node_tree; b = next(n for n in nt.nodes if n.type == 'BSDF_PRINCIPLED')
    c = tuple(int(col[i:i + 2], 16) / 255 for i in (0, 2, 4)); c = tuple(x ** 2.2 for x in c) + (1,)
    b.inputs['Base Color'].default_value = c; b.inputs['Roughness'].default_value = rough; b.inputs['Metallic'].default_value = metal
    if sheen: b.inputs['Sheen Weight'].default_value = sheen
    if emit: b.inputs['Emission Color'].default_value = c; b.inputs['Emission Strength'].default_value = emit
    if bump:
        t = nt.nodes.new('ShaderNodeTexNoise'); t.inputs['Scale'].default_value = scale; u = nt.nodes.new('ShaderNodeBump'); u.inputs['Strength'].default_value = bump
        nt.links.new(t.outputs[0], u.inputs['Height']); nt.links.new(u.outputs[0], b.inputs['Normal'])
    return m
def obj(name, me, m, loc=(0, 0, 0), rot=(0, 0, 0), smooth=True):
    if m: me.materials.append(m)
    if smooth: me.shade_smooth()
    o = bpy.data.objects.new(name, me); sc.collection.objects.link(o); o.location = loc; o.rotation_euler = rot; return o
import bmesh
def box(name, size, m, loc, r=.05, rot=(0, 0, 0), seg=5):
    b = bmesh.new(); bmesh.ops.create_cube(b, size=1); [setattr(v, 'co', V((v.co.x * size[0], v.co.y * size[1], v.co.z * size[2]))) for v in b.verts]
    if r: bmesh.ops.bevel(b, geom=b.edges[:], offset=min(r, min(size) * .49), segments=seg, profile=.5, affect='EDGES')
    me = bpy.data.meshes.new(name); b.to_mesh(me); return obj(name, me, m, loc, rot)
def ball(name, r, m, loc, sc3=(1, 1, 1), seg=24):
    b = bmesh.new(); bmesh.ops.create_uvsphere(b, u_segments=seg, v_segments=seg // 2, radius=r); me = bpy.data.meshes.new(name); b.to_mesh(me); o = obj(name, me, m, loc); o.scale = sc3; return o
def cone(name, r1, r2, h, m, loc=(0, 0, 0), rot=(0, 0, 0), seg=24, base=False):
    b = bmesh.new(); bmesh.ops.create_cone(b, cap_ends=True, segments=seg, radius1=r1, radius2=r2, depth=h)
    if base: [setattr(v, 'co', v.co + V((0, 0, h / 2))) for v in b.verts]
    me = bpy.data.meshes.new(name); b.to_mesh(me); return obj(name, me, m, loc, rot)

# ---------- pillows ----------
def pillow(name, w, h, t, m, loc, rot):
    n = 26; b = bmesh.new(); seed = V((random.random() * 9, 3, 1))
    def shell(s):
        g = []
        for i in range(n + 1):
            for j in range(n + 1):
                u, v = 2 * i / n - 1, 2 * j / n - 1; p = max(0, (1 - abs(u) ** 2.6) * (1 - abs(v) ** 2.6)) ** .42
                pinch = 1 - .10 * (1 - u * u) * abs(v) ** 3; pinch2 = 1 - .10 * (1 - v * v) * abs(u) ** 3
                z = s * t / 2 * p * (1 + .10 * noise.noise(V((u * 2.2, v * 2.2, s)) + seed)); g.append(b.verts.new((u * w / 2 * pinch2, v * h / 2 * pinch, z)))
        for i in range(n):
            for j in range(n):
                q = [g[i * (n + 1) + j], g[(i + 1) * (n + 1) + j], g[(i + 1) * (n + 1) + j + 1], g[i * (n + 1) + j + 1]]; b.faces.new(q if s > 0 else q[::-1])
    shell(1); shell(-1); bmesh.ops.remove_doubles(b, verts=b.verts[:], dist=.0004); me = bpy.data.meshes.new(name); b.to_mesh(me); return obj(name, me, m, loc, rot)

sofa = mat('sofa', '46568a', .95, bump=.25, scale=220, sheen=.4); dark = mat('sofa2', '364372', .95, bump=.25, scale=220, sheen=.3); wood = mat('wood', '6b4329', .5)
wall = mat('wall', '4a4560', .95, bump=.06, scale=40); floor = mat('floor', '4a3326', .45, bump=.05, scale=8); rug = mat('rug', '6e2f3a', 1, bump=.7, scale=260)
box('wall', (9, .1, 5), wall, (0, 1.02, 2.4), 0); box('floor', (9, 7, .1), floor, (0, -2, -.05), 0); box('rug', (2.7, 1.9, .03), rug, (0, -.95, .012), .012); box('skirt', (9, .03, .12), mat('sk', '3d3a4e', .6), (0, .96, .06), .008)
box('base', (2.16, .86, .26), dark, (0, .42, .25), .06); box('back', (2.1, .24, .62), sofa, (0, .80, .62), .10, (math.radians(-7), 0, 0))
for s in (-1, 1):
    box('arm', (.24, .92, .50), sofa, (s * 1.12, .40, .37), .11); box('seat', (.99, .70, .20), sofa, (s * .50, .30, .44), .07); box('leg', (.06, .06, .14), wood, (s * 1.0, .06, .06), .01)
PC = {'snare': 'e9e2d2', 'floor': '7d6bb5', 'tom': '3f9c86', 'hat': 'd79a35', 'ride': 'c2587f', 'crash1': 'cf6238', 'crash2': 'd9b44a', 'kickL': '55609c', 'kickR': '3b87a0'}
# centre, size, thickness, turn: seat pillows lie, the others lean on the back
PL = {'snare': ((-.26, .10, .615), (.44, .40), .17, (.10, 0, .12)), 'floor': ((.27, .10, .615), (.46, .42), .17, (.12, 0, -.15)),
      'hat': ((-.62, .34, .71), (.40, .38), .15, (.62, 0, .25)), 'tom': ((.03, .50, .74), (.42, .36), .15, (.85, 0, 0)), 'ride': ((.64, .36, .71), (.42, .38), .15, (.62, 0, -.25)),
      'crash1': ((-.40, .76, .99), (.46, .36), .15, (.50, 0, .1)), 'crash2': ((.40, .76, .99), (.46, .36), .15, (.50, 0, -.1)),
      'kickL': ((-.25, -.62, .09), (.38, .38), .14, (.12, 0, .1)), 'kickR': ((.25, -.62, .09), (.38, .38), .14, (.12, 0, -.1))}
TINT = {'kickL': '8C9BFF', 'kickR': '35D6F5', 'snare': 'C6FF3D', 'tom': '2EE6B0', 'floor': 'A78BFF', 'hat': 'FFB02E', 'ride': 'FF6FAE', 'crash1': 'FF7A45', 'crash2': 'FFD84A'}
P = {}; TOP = {}; LAMP = {}
for d, (c, (w, h), t, r) in PL.items():
    P[d] = pillow(d, w, h, t, mat('p_' + d, PC[d], .95, bump=.3, scale=170, sheen=.5), c, r); nrm = P[d].rotation_euler.to_matrix() @ V((0, 0, 1)); TOP[d] = V(c) + nrm * t * .46
    l = bpy.data.lights.new('l' + d, 'POINT'); l.color = tuple((int(TINT[d][i:i + 2], 16) / 255) ** 2.2 for i in (0, 2, 4)); l.shadow_soft_size = .12; l.use_shadow = False; LAMP[d] = o = bpy.data.objects.new('l' + d, l); sc.collection.objects.link(o); o.location = V(c) + nrm * .24
# ---------- the room ----------
box('frame1', (.62, .04, .82), mat('fr', '14141c', .4), (-.95, .955, 1.78), .01); box('pic1', (.54, .01, .74), mat('pic', 'd4522a', .7), (-.95, .932, 1.78), 0); ball('sun', .16, mat('sunm', 'f0d9b0', .7), (-.95, .928, 1.86), (1, .04, 1)); box('hill', (.54, .012, .2), mat('hill', '2a2438', .7), (-.95, .926, 1.51), 0)
box('frame2', (.44, .04, .44), mat('fr2', '14141c', .4), (-.22, .955, 1.95), .01); box('pic2', (.37, .01, .37), mat('picb', 'e8e0d0', .7), (-.22, .932, 1.95), 0); cone('ring', .11, .11, .01, mat('ringm', '20202c', .7), (-.22, .927, 1.95), (math.pi / 2, 0, 0))
cone('pole', .014, .014, 1.75, mat('pole', '1a1a22', .4, metal=.6), (1.52, .62, .87)); shade = cone('shade', .20, .13, .27, mat('shade', 'ffbe78', .8, emit=2.2), (1.52, .62, 1.80)); cone('foot', .15, .14, .03, mat('foot', '1a1a22', .4, metal=.6), (1.52, .62, .015))
def light(kind, loc, e, col, size=.3, rot=None):
    l = bpy.data.lights.new('x', kind); l.energy = e; l.color = col; o = bpy.data.objects.new('x', l); sc.collection.objects.link(o); o.location = loc
    if kind == 'AREA': l.size = size
    else: l.shadow_soft_size = size
    if rot is not None: o.rotation_euler = (V(rot) - V(loc)).to_track_quat('-Z', 'Y').to_euler()
    return o
warm = light('POINT', (1.30, .10, 1.72), 90, (1, .62, .32), .18); moon = light('AREA', (-2.6, -1.6, 2.9), 120, (.42, .55, 1), 1.2, (0, .2, .4)); key = light('AREA', (.3, -2.2, 2.9), 60, (1, .84, .72), 1.6, (0, .1, .6))
for sx, cl in ((-.95, (1, .30, .12)), (.75, (.35, .30, 1))): light('AREA', (sx, .55, .55), 16, cl, .7, (sx, 1.02, 2.0))       # colour on the wall behind the sofa
stro = light('AREA', (0, -.2, 3.2), 0, (1, .55, .35), 1.8, (0, .2, .5))
w = bpy.data.worlds.new('w'); sc.world = w; w.use_nodes = True; next(n for n in w.node_tree.nodes if n.type == 'BACKGROUND').inputs[0].default_value = (.010, .012, .030, 1)
cone('pot', .11, .15, .26, mat('pot', 'b9b2a4', .7), (-1.60, .62, .13)); lf = mat('leaf', '2f6b4a', .6)
for i in range(13):
    a = i * 2.4; q = pillow('leaf', .13, .52, .02, lf, (-1.60 + .13 * math.cos(a), .62 + .13 * math.sin(a), .55 + .03 * (i % 4)), (0, 0, 0)); q.rotation_euler = (.55, 0, a - math.pi / 2)
# ---------- the cat on the arm of the sofa ----------
fur = mat('fur', '17161d', .7, sheen=.6, bump=.4, scale=300); eye = mat('eye', 'ffd23c', .3, emit=2.5); pink = mat('pink', 'c9777f', .6)
ball('catb', .13, fur, (1.13, .32, .74), (.85, 1.15, 1.05)); ball('catc', .095, fur, (1.13, .23, .82), (.9, .8, 1.25)); CAT = bpy.data.objects.new('cat', None); sc.collection.objects.link(CAT); CAT.location = (1.13, .21, .91)
def kid(o, par): o.parent = par; return o
kid(ball('cath', .092, fur, (0, -.02, .055), (1.08, .95, .92)), CAT); kid(ball('muz', .035, fur, (0, -.10, .03), (1.2, .8, .8)), CAT); kid(ball('nose', .010, pink, (0, -.128, .042)), CAT)
for s in (-1, 1):
    kid(cone('ear', .036, .002, .075, fur, (s * .056, -.01, .150), (0, s * .28, 0), 12), CAT); kid(ball('eye', .021, eye, (s * .040, -.093, .070), (1, .5, .95)), CAT); kid(ball('pup', .013, mat('pup', '050507', .2), (s * .040, -.103, .070), (.45, .4, 1.2)), CAT)
    ball('paw', .034, fur, (1.13 + s * .05, .14, .645), (1, 1.3, .8))
for i in range(12): a = i / 11; ball('tail', .026 - .008 * a, fur, (1.13 + .13 * math.sin(a * 2.4) + .02, .45 + .02 * a, .66 - .26 * a + .10 * math.sin(a * 3)), seg=12)
# ---------- hands, sticks, sleeves, shoes ----------
skin = mat('skin', 'd99a78', .55); sleeve = mat('sleeve', '1f2027', .95, bump=.5, scale=240, sheen=.4); stickm = mat('stick', 'dcb27a', .45)
def capsule(b, p, q, r):
    d = q - p; m = Matrix.Translation((p + q) / 2) @ d.to_track_quat('Z', 'Y').to_matrix().to_4x4()
    bmesh.ops.create_cone(b, cap_ends=True, segments=14, radius1=r, radius2=r, depth=d.length, matrix=m); [bmesh.ops.create_uvsphere(b, u_segments=14, v_segments=8, radius=r, matrix=Matrix.Translation(x)) for x in (p, q)]
def fist(side):                         # the stick goes along +X through the origin, the wrist is at -X, knuckles look up
    b = bmesh.new()
    for i in range(4):
        x = .034 - i * .0215; r = .0118 - (i == 3) * .0015; c = [V((x, s * side, z)) for s, z in ((-.014, .034), (.022, .026), (.030, -.006), (.012, -.022), (-.012, -.016))]
        for p, q in zip(c, c[1:]): capsule(b, p, q, r)
    capsule(b, V((-.050, -.026 * side, .012)), V((.020, -.022 * side, .030)), .024); capsule(b, V((-.035, -.034 * side, -.006)), V((.022, -.030 * side, .012)), .021); capsule(b, V((-.105, -.026 * side, .012)), V((-.04, -.026 * side, .012)), .025)
    capsule(b, V((-.012, -.036 * side, -.008)), V((.028, -.020 * side, -.012)), .013); capsule(b, V((.028, -.020 * side, -.012)), V((.052, -.004 * side, -.013)), .0115)
    me = bpy.data.meshes.new('fist'); b.to_mesh(me); o = obj('fist', me, skin); m = o.modifiers.new('r', 'REMESH'); m.mode = 'VOXEL'; m.voxel_size = .0042; m.use_smooth_shade = True; s = o.modifiers.new('s', 'SMOOTH'); s.iterations = 5; s.factor = .5
    bpy.context.view_layer.update(); me2 = bpy.data.meshes.new_from_object(o.evaluated_get(bpy.context.evaluated_depsgraph_get())); o.modifiers.clear(); o.data = me2; me2.shade_smooth(); return o
LEN = .40; ARM = {}
for side, s in (('R', 1), ('L', -1)):
    st = cone('st', .0078, .0060, LEN + .10, stickm, seg=12); st.data.transform(Matrix.Translation((0, 0, LEN / 2 - .05)) ); tip = ball('tip', .0098, stickm, (0, 0, LEN), (1, 1, 1.5), 12); tip.parent = st
    sl = cone('sl', .066, .040, .62, sleeve, seg=28, base=True); cu = cone('cu', .043, .041, .06, sleeve, seg=28); ARM[side] = (fist(s), st, sl, cu)
shoe = mat('shoe', 'c9372c', .8, bump=.2, scale=300); rub = mat('rub', 'efece4', .6); jean = mat('jean', '26324f', .95, bump=.4, scale=260); FOOT = {}
for d, s in (('kickR', 1), ('kickL', -1)):
    e = bpy.data.objects.new('ft', None); sc.collection.objects.link(e); FOOT[d] = e
    for o in (ball('toe', .055, rub, (0, .245, .035), (.95, 1.0, .75)), box('body', (.098, .26, .075), shoe, (0, .11, .045), .034), box('sole', (.106, .305, .028), rub, (0, .125, .008), .013), cone('ank', .056, .050, .12, shoe, (0, .02, .105)), cone('leg', .062, .10, .70, jean, (0, -.10, .46), (.32, 0, 0))): o.parent = e
    for i in range(4): box('lace', (.060, .010, .008), rub, (0, .10 + i * .032, .086 - i * .004), .003).parent = e
# ---------- the phone on its stand ----------
PH = bpy.data.objects.new('ph', None); sc.collection.objects.link(PH); scr = mat('scr', '000000', .3); _p = os.path.join(OUT, 'phone.png')
if os.path.exists(_p):
    _n = scr.node_tree; _b = next(x for x in _n.nodes if x.type == 'BSDF_PRINCIPLED'); _t = _n.nodes.new('ShaderNodeTexImage'); _t.image = bpy.data.images.load(_p); _n.links.new(_t.outputs[0], _b.inputs['Emission Color']); _b.inputs['Emission Strength'].default_value = 1.6
def screen():
    me = bpy.data.meshes.new('ps'); a, c = .0355, .077; me.from_pydata([(-a, 0, -c), (a, 0, -c), (a, 0, c), (-a, 0, c)], [], [(0, 1, 2, 3)]); uv = me.uv_layers.new()
    for i, q in enumerate(((0, 0), (1, 0), (1, 1), (0, 1))): uv.data[i].uv = q
    return obj('ps', me, scr, (0, -.0052, .30), smooth=False)
for o in (box('pb', (.078, .009, .164), mat('pbm', '101015', .3, metal=.5), (0, 0, .30), .0042), screen(), cone('leg1', .006, .006, .22, wood, (0, .03, .11), (-.2, 0, 0)), cone('leg2', .006, .006, .23, wood, (.05, -.03, .11), (.2, -.35, 0)), cone('leg3', .006, .006, .23, wood, (-.05, -.03, .11), (.2, .35, 0))): o.parent = PH

# ---------- who hits what ----------
HAND = [h for h in HITS if not h[1].startswith('kick')]; HAND += [(t, 'snare', .8) for t in EV['pillow']]; HAND.sort(); SIDE = {'R': [], 'L': []}
by = {}
for t, d, v in HAND: by.setdefault(t, []).append((d, v))
PREF = {'crash1': 'L', 'crash2': 'R', 'ride': 'R', 'hat': 'L', 'snare': 'R', 'tom': 'R', 'floor': 'R'}; prev = -9; ps = 'L'
for t in sorted(by):
    ds = sorted(by[t], key=lambda x: PL[x[0]][0][0])[:3]
    if len(ds) >= 2:
        a, b = ds[0], ds[-1]
        if {a[0], b[0]} == {'hat', 'snare'}: a, b = [x for x in ds if x[0] == 'hat'][0], [x for x in ds if x[0] == 'snare'][0]     # open hands: crossed arms hide the kit
        SIDE['L'].append((t, *a)); SIDE['R'].append((t, *b)); ps = 'R'
    else:
        d, v = ds[0]; s = PREF[d] if t - prev > .15 else ('L' if ps == 'R' else 'R')
        if t in EV['pillow']: s = 'R' if EV['pillow'].index(t) % 2 == 0 else 'L'
        SIDE[s].append((t, d, v)); ps = s
    prev = t
REST = {'R': V((.30, .02, .74)), 'L': V((-.26, .02, .74))}; SHO = {'R': V((.46, -1.05, 1.12)), 'L': V((-.46, -1.05, 1.12))}
def tipat(side, t):
    q = SIDE[side]; a = [x for x in q if x[0] <= t]; b = [x for x in q if x[0] > t]; pa = TOP[a[-1][1]] if a else REST[side]; ta = a[-1][0] if a else -9; rest = REST[side]
    if not b:
        k = min(1, max(0, (t - ta) / .35)); return pa.lerp(rest, k * k * (3 - 2 * k)) + V((0, 0, .10 * math.sin(k * math.pi))), .0
    tb, d, v = b[0]; pb = TOP[d]; gap = tb - ta; wait = max(0, gap - .55)
    if wait > 0 and t < tb - .55:                       # rests between far blows
        k = min(1, (t - ta) / .3); return pa.lerp(rest, k * k * (3 - 2 * k)) + V((0, 0, .10 * math.sin(k * math.pi))), 0
    if wait > 0: pa, ta, gap = rest, tb - .55, .55
    u = (t - ta) / gap; k = u * u * (3 - 2 * u); h = min(.26, .07 + gap * .42) * (.6 + .5 * v); lift = h * math.sin(math.pi * u ** 1.35) ** .8
    return pa.lerp(pb, k) + V((0, -.25 * lift, lift)), lift
def aim(o, a, d, up=V((0, 0, 1))):
    x = d.normalized(); y = up.cross(x).normalized(); z = x.cross(y); m = Matrix((x, y, z)).transposed().to_4x4(); m.translation = a; o.matrix_world = m
def fresh(d, t): p = [(t - h[0], h[2]) for h in HITS if h[1] == d and 0 <= t - h[0] < 1.2]; return min(p) if p else (9, 0)
def pose(t, hands=True, neon=1, shoes=True):
    for s, (f, st, sl, cu) in ARM.items():
        tip, lift = tipat(s, t); lag, _ = tipat(s, t + .02); base = tip - V((0, -.25 * lift, lift)); dr = (SHO[s] - base + V((0, 0, .20))).normalized(); H = base + dr * LEN + V((0, 0, lift * .38)); H = tip + (H - tip).normalized() * LEN
        d = tip - H; st.matrix_world = Matrix.Translation(H) @ d.to_track_quat('Z', 'Y').to_matrix().to_4x4(); aim(f, H, d); E = SHO[s] + V((.10 * (1 if s == 'R' else -1), -.05, -.18)) + V((tip.x * .15, 0, lift * .2)); wr = f.matrix_world @ V((-.085, -.026 * (1 if s == 'R' else -1), .012))
        k = (E - wr); sl.matrix_world = Matrix.Translation(E) @ (-k).to_track_quat('Z', 'Y').to_matrix().to_4x4() @ Matrix.Diagonal((1, 1, k.length / .62, 1)); cu.matrix_world = Matrix.Translation(wr + k.normalized() * .02) @ k.to_track_quat('Z', 'Y').to_matrix().to_4x4()
        for o in (f, st, sl, cu, st.children[0]): o.hide_render = not (hands is True or hands == s)
    for d, p in P.items():
        a, v = fresh(d, t); pi = [t - x for x in EV['pillow'] if 0 <= t - x < .4]
        if d == 'snare' and pi: a, v = min(pi), .8
        sq = v * math.exp(-a * 14) * math.cos(a * 34); p.scale = (1 + .07 * sq, 1 + .07 * sq, 1 - .42 * sq); nr = p.rotation_euler.to_matrix() @ V((0, 0, 1)); p.location = V(PL[d][0]) - nr * PL[d][2] * .20 * sq
        g = [(t - h[0], h[2]) for h in HITS if h[1] == d and 0 <= t - h[0] < 1]; LAMP[d].data.energy = neon * (1.0 * (t > 3 * BAR and any(h[1] == d and h[0] <= t for h in HITS)) + sum(14 * vv ** 1.5 * math.exp(-x * 9) for x, vv in g[-2:]))
    for d, e in FOOT.items():
        nxt = [h[0] - t for h in HITS if h[1] == d and h[0] >= t]; a, v = fresh(d, t); up = min(1, (min(nxt) if nxt else 9) / .10) * min(1, a / .09); s = 1 if d == 'kickR' else -1
        e.matrix_world = Matrix.Translation((s * .27, -.93, .125)) @ Matrix.Rotation(math.radians(4 + 15 * up), 4, 'X') @ Matrix.Rotation(-s * .08, 4, 'Z')
        for o in e.children: o.hide_render = not shoes
    beat = (t / .4) % 1; go = 4 * BAR <= t < 12 * BAR or 14 * BAR <= t < 17 * BAR; n = math.exp(-beat * 4) if go else 0; CAT.rotation_euler = (.55 * n - (.12 if go else 0), .08 * math.sin(t * 7.85) * go, .5 if not go else .3)
    cr = [(t - h[0]) for h in HITS if h[1].startswith('crash') and 0 <= t - h[0] < .8]; stro.data.energy = neon * (170 * math.exp(-min(cr) * 7) if cr else 0)
    mute = t >= 4 * BAR; dim = .6 if mute else 1; warm.data.energy = 90 * dim; moon.data.energy = 120 * (.8 if mute else 1); key.data.energy = 60 * (.6 if mute else 1)

# ---------- cameras ----------
cam = bpy.data.objects.new('cam', bpy.data.cameras.new('cam')); sc.collection.objects.link(cam); sc.camera = cam; cam.data.sensor_fit = 'VERTICAL'; cam.data.sensor_height = 24
def look(a, b, lens, roll=0): a, b = V(a), V(b); cam.location = a; cam.rotation_euler = ((b - a).to_track_quat('-Z', 'Y').to_matrix() @ Matrix.Rotation(roll, 3, 'Z')).to_euler(); cam.data.lens = lens
def shake(t, k=1):
    a = min([t - h[0] for h in HITS if (h[1] in ('snare', 'floor') or h[1].startswith('crash')) and 0 <= t - h[0] < 1], default=9); e = .012 * k * math.exp(-a * 11); return V((e * math.sin(t * 95), 0, e * math.cos(t * 83)))
mix = lambda a, b, k: V(a).lerp(V(b), k)
S = {}                                  # name: first bar, bars, size, camera(t, k 0..1), pose arguments
S['wide'] = (0, 1, (9, 16), lambda t, k: look(mix((.45, -4.6, 1.35), (.38, -4.1, 1.32), k), (.22, .4, .98), 27), dict(hands=False, neon=0, shoes=False))
S['thump'] = (1, 1, (9, 16), lambda t, k: look(V((.42, -1.35, 1.35)) + shake2(t), mix((-.20, .10, .66), (-.22, .10, .64), k), 32), dict(hands=True, neon=0, shoes=False))
S['phone'] = (2, 1, (9, 16), lambda t, k: look(mix((.34, -2.55, 1.02), (.26, -2.40, 1.04), k), mix((.02, 0, .80), (.02, 0, .78), k), 30), dict(hands=False, neon=0, shoes=False))
S['build'] = (3, 1, (9, 16), lambda t, k: look(mix((0, -1.90, 1.95), (0, -1.60, 1.88), k * k) + shake(t), (0, .16, .60), 21.5), dict())
S['main'] = (4, 2, (9, 16), lambda t, k: look(V((-.30 + .6 * k, -1.72, 1.92 - .1 * k)) + shake(t), (0, .13, .57), 21.5, .05 * math.sin(k * 5)), dict())
S['feed1'] = (6, 2, (3, 4), lambda t, k: look((0, -1.55, 1.90), (0, .10, .55), 23), dict())
S['low'] = (8, 2, (9, 16), lambda t, k: look(mix((1.02, -1.62, .30), (1.12, -1.20, .34), k) + shake(t, 1.5), mix((0, -.62, .26), (0, -.50, .30), k), 21, .05 * math.sin(k * 6)), dict())
S['feed2'] = (10, 2, (3, 4), lambda t, k: look((0, -1.55, 1.90), (0, .10, .55), 23), dict())
S['calm'] = (12, 2, (9, 16), lambda t, k: look(mix((1.02, -1.55, 1.15), (1.00, -1.20, 1.12), k), mix((.92, .3, .80), (1.06, .3, .86), k), 30), dict())
def cuts(t, k):
    b = int((t - 14 * BAR) / .4 + .001); u = (t - 14 * BAR) / .4 % 1; c = [((-.75, -1.0, 1.30), (-.15, .15, .66), 27), ((.0, -1.25, 1.5), (0, .45, .8), 30), ((.95, -.9, 1.15), (.2, .2, .68), 27), ((1.32, -.60, 1.08), (1.13, .22, .93), 42), ((0, -1.8, 1.95), (0, .13, .57), 21.5), ((1.05, -1.50, .30), (0, -.60, .26), 21), ((.5, -1.5, 1.7), (0, .4, .75), 28), ((0, -1.6, 1.85), (0, .25, .66), 24)][min(b, 7)]
    a, z, l = c; look(mix(a, z, .06 * u) + shake(t, 1.6), z, l, (.05, -.06, .08, 0, -.04, .07, -.08, 0)[min(b, 7)])
S['cuts'] = (14, 2, (9, 16), cuts, dict())
S['feature'] = (4, 2, (1024, 500), lambda t, k: look((-.72, -2.45, 1.62), (-.72, .13, .70), 26), dict(hands=False, shoes=False))      # the wide picture for the store
def shake2(t): a = min([t - x for x in EV['pillow'] if t >= x], default=9); return V((0, 0, .010 * math.exp(-a * 12) * math.cos(a * 60)))

r = sc.render; r.engine = next(e for e in ('BLENDER_EEVEE', 'BLENDER_EEVEE_NEXT') if e in [i.identifier for i in bpy.types.RenderSettings.bl_rna.properties['engine'].enum_items] or True); r.image_settings.file_format = 'JPEG'; r.image_settings.quality = 93; sc.view_settings.view_transform = 'AgX'; sc.view_settings.look = 'AgX - Punchy'; sc.view_settings.exposure = .55
sc.eevee.taa_render_samples = 9
for k, v in (('use_shadows', True), ('use_raytracing', False), ('shadow_step_count', 3), ('shadow_ray_count', 1)):
    if hasattr(sc.eevee, k): setattr(sc.eevee, k, v)
r.use_persistent_data = True
def zones():
    z = {}; bpy.context.view_layer.update()
    for d in P:
        c = world_to_camera_view(sc, cam, TOP[d]); rt = cam.matrix_world.to_3x3() @ V((1, 0, 0)); e = world_to_camera_view(sc, cam, TOP[d] + rt * PL[d][1][0] * .43); z[d] = [round(c.x, 4), round(1 - c.y, 4), round(abs(e.x - c.x), 4), round(c.z, 3)]
    return z
def frame(name, f, out, H=1200):
    b0, n, (aw, ah), fn, kw = S[name]; t = f / FPS; k = (t - b0 * BAR) / (n * BAR); r.resolution_y = H; r.resolution_x = round(H * aw / ah / 2) * 2; r.resolution_percentage = 100
    pose(t, **kw); fn(t, k)
    ph = name in ('phone', 'build'); [setattr(o, 'hide_render', not ph) for o in PH.children]
    if name == 'phone': q = min(1, (t - 2 * BAR) / .45); q = 1 - (1 - q) ** 3; PH.location = (.17, -1.52, .50 + .5 * (1 - q)); PH.rotation_euler = (0, 0, .25 + 1.2 * (1 - q))
    if name == 'build': PH.location = (.19, -1.30, 1.17)
    r.filepath = out; bpy.ops.render.render(write_still=True); return zones()
if __name__ == '__main__':
    a = sys.argv[sys.argv.index('--') + 1:]; D = os.path.join(OUT, 'raw'); os.makedirs(D, exist_ok=True)
    if a[0] == 'test':
        for s in a[1:]:
            n, f = s.split(':'); t0 = time.time(); frame(n, int(f), os.path.join(OUT, 'test', f'{n}_{f}.jpg'), 960); print('TIME', s, round(time.time() - t0, 2), flush=True)
    elif a[0] == 'feature': json.dump({9000: frame('feature', 194, os.path.join(D, 'feature.jpg'), 1000)}, open(os.path.join(D, 'zones_feature.json'), 'w')); print('DONE feature')
    else:
        name = a[0]; b0, n = S[name][:2]; Z = {}; lo, hi = round(b0 * BAR * FPS), round((b0 + n) * BAR * FPS); lo, hi = (int(a[1]), int(a[2])) if len(a) > 2 else (lo, hi)
        for f in range(lo, hi, {'wide': 48, 'calm': 2, 'feed2': 2}.get(name, 1)): Z[f] = frame(name, f, os.path.join(D, f'{f:05d}.jpg'))
        json.dump(Z, open(os.path.join(D, f'zones_{name}_{lo}.json'), 'w')); print('DONE', name)
