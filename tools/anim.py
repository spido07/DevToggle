import bpy, math, sys
from mathutils import Vector
out = sys.argv[sys.argv.index('--')+1]
only = sys.argv[sys.argv.index('--')+2:]
bpy.ops.wm.read_factory_settings(use_empty=True)
sc = bpy.context.scene

def mat(name, col, metal=0.0, rough=0.5, emit=None, strength=0.0):
    m = bpy.data.materials.new(name); m.use_nodes = True
    b = m.node_tree.nodes['Principled BSDF']
    b.inputs['Base Color'].default_value = (*col, 1)
    b.inputs['Metallic'].default_value = metal
    b.inputs['Roughness'].default_value = rough
    if emit:
        b.inputs['Emission Color'].default_value = (*emit, 1)
        b.inputs['Emission Strength'].default_value = strength
    return m
steel = mat('steel', (0.11,0.13,0.17), 1.0, 0.34)
edge  = mat('edge',  (0.30,0.33,0.40), 1.0, 0.22)
dark  = mat('dark',  (0.012,0.015,0.022), 0.6, 0.45)
cyan  = mat('cyan',  (0,0,0), emit=(0.02,0.75,1.0), strength=5)
amber = mat('amber', (0,0,0), emit=(1.0,0.30,0.02), strength=7)

def prism(pts, z0, z1, m, bevel=0.04):
    n = len(pts)
    v = [(x,y,z0) for x,y in pts] + [(x,y,z1) for x,y in pts]
    f = [list(range(n))[::-1], list(range(n, 2*n))] + [[i,(i+1)%n,(i+1)%n+n,i+n] for i in range(n)]
    me = bpy.data.meshes.new('p'); me.from_pydata(v, [], f); me.update()
    o = bpy.data.objects.new('p', me); sc.collection.objects.link(o)
    me.materials.append(m)
    if bevel:
        md = o.modifiers.new('b', 'BEVEL'); md.width = bevel; md.segments = 3
    return o

def arc(r, a0, a1, z, th, m, cx=0, cy=0, sx=1.0, sy=1.0):
    cu = bpy.data.curves.new('a', 'CURVE'); cu.dimensions = '3D'
    cu.bevel_depth = th; cu.bevel_resolution = 4; cu.use_fill_caps = True
    sp = cu.splines.new('POLY'); n = max(8, int(abs(a1-a0)/3))
    sp.points.add(n)
    for i in range(n+1):
        a = math.radians(a0 + (a1-a0)*i/n)
        sp.points[i].co = (cx + r*sx*math.cos(a), cy + r*sy*math.sin(a), z, 1)
    o = bpy.data.objects.new('a', cu); sc.collection.objects.link(o)
    cu.materials.append(m); return o

def cyl(r, z0, z1, m, bevel=0.03, seg=96):
    return prism([(r*math.cos(2*math.pi*i/seg), r*math.sin(2*math.pi*i/seg)) for i in range(seg)], z0, z1, m, bevel)

# back plate and octagon housing
def ngon(r, n, rot): return [(r*math.cos(rot+2*math.pi*i/n), r*math.sin(rot+2*math.pi*i/n)) for i in range(n)]
prism(ngon(3.05, 8, math.pi/8), -0.55, -0.1, steel, 0.12)
cyl(2.45, -0.1, 0.0, dark)
# two closed shield doors with a glowing seam
for s in (-1, 1):
    pts = [(s*0.05, 2.28)]
    for i in range(1, 24):
        a = math.radians(90 - s*i*180/24)
        pts.append((2.28*math.cos(a), 2.28*math.sin(a)))
    pts.append((s*0.05, -2.28))
    if s == 1: pts = pts[::-1]
    prism(pts, 0.0, 0.28, steel, 0.06)
    for k in (-1, 0, 1):
        prism([(s*1.35, k*0.55-0.06), (s*1.9, k*0.55-0.06), (s*1.9, k*0.55+0.06), (s*1.35, k*0.55+0.06)][::s], 0.28, 0.32, dark, 0.02)
prism([(-0.035,-2.2),(0.035,-2.2),(0.035,2.2),(-0.035,2.2)], -0.02, 0.14, amber, 0)
# centre scanner
cyl(1.22, 0.28, 0.52, edge, 0.07)
cyl(1.03, 0.52, 0.56, dark, 0.02)
for i, r in enumerate((0.12, 0.24, 0.36, 0.48, 0.60, 0.72, 0.84)):
    gaps = [(-60, 235)] if i < 2 else [(-75+i*9, 60+i*4), (80+i*4, 195-i*6), (212-i*6, 255)]
    for a0, a1 in gaps:
        arc(r, a0, a1, 0.585, 0.022, cyan, cy=-0.03, sx=0.82, sy=1.05)
# segmented status ring + bolts
for i in range(24):
    arc(2.66, i*15+2, i*15+12, -0.06, 0.045, amber if i % 24 < 6 else edge)
for x, y in ngon(2.82, 8, math.pi/8):
    o = cyl(0.11, -0.1, 0.02, edge, 0.025, 6); o.location = (x, y, 0)

cam = bpy.data.cameras.new('c'); cam.lens = 75
co = bpy.data.objects.new('c', cam); sc.collection.objects.link(co); sc.camera = co
co.location = (2.6, -6.2, 14.2)
co.rotation_euler = (Vector((0,0,0)) - co.location).to_track_quat('-Z','Y').to_euler()
for loc, col, e, size in [((-6,4,6),(0.55,0.75,1.0),900,3), ((6,-3,4),(1.0,0.55,0.3),350,3), ((0,7,3),(0.3,0.5,1.0),500,2), ((1,-2,9),(1,1,1),180,6)]:
    l = bpy.data.lights.new('l','AREA'); l.energy = e; l.color = col; l.size = size
    lo = bpy.data.objects.new('l', l); sc.collection.objects.link(lo); lo.location = loc
    lo.rotation_euler = (-Vector(loc)).to_track_quat('-Z','Y').to_euler()
w = bpy.data.worlds.new('w'); sc.world = w; w.use_nodes = True
bg = w.node_tree.nodes['Background']
bg.inputs['Color'].default_value = (0.004,0.006,0.012,1)
sc.render.engine = 'BLENDER_EEVEE'
sc.view_settings.view_transform = 'AgX'
sc.view_settings.look = 'AgX - Medium High Contrast'
import random
sc.render.resolution_x, sc.render.resolution_y = 540, 1170
sc.camera.data.sensor_fit = 'HORIZONTAL'; sc.camera.data.lens = 84
green = None
sc.eevee.taa_render_samples = 24

# ---- group the parts built above ----
objs = list(sc.collection.objects)
def used(o, m): return o.type in {'MESH','CURVE'} and o.data.materials and o.data.materials[0] == m
def bbox(o):
    ps = [o.matrix_world @ Vector(c) for c in o.bound_box]
    return (sum((p for p in ps), Vector())/8)
bpy.context.view_layer.update()
scanner, doors, seam, ring = [], {-1: [], 1: []}, [], []
for o in objs:
    if o.type not in {'MESH','CURVE'}: continue
    c = bbox(o); zmax = max((o.matrix_world @ Vector(v)).z for v in o.bound_box)
    if o.type == 'CURVE' and used(o, cyan): scanner.append(o)
    elif o.type == 'CURVE': ring.append(o)
    elif c.z > 0.3 and c.xy.length < 0.3: scanner.append(o)
    elif used(o, amber) and abs(c.x) < 0.01: seam.append(o)
    elif -0.01 <= c.z and zmax <= 0.34 and abs(c.x) > 0.5: doors[1 if c.x > 0 else -1].append(o)
assert len(doors[1]) == 4 and len(doors[-1]) == 4 and len(seam) == 1 and len(ring) == 24, (len(doors[1]), len(doors[-1]), len(seam), len(ring))

green = mat('green', (0,0,0), emit=(0.05,1.0,0.35), strength=4)
corem = mat('core',  (0,0,0), emit=(0.02,0.75,1.0), strength=3)
black = mat('plastic', (0.008,0.008,0.01), 0.0, 0.35)
chrome = mat('chrome', (0.75,0.77,0.8), 1.0, 0.18)
ringoff = mat('ringoff', (0.03,0.035,0.045), 1.0, 0.4)

def empty(name):
    e = bpy.data.objects.new(name, None); sc.collection.objects.link(e); return e
def parent(os_, p):
    for o in os_: o.parent = p
    return p
def sphere(r, m, loc):
    bpy.ops.mesh.primitive_uv_sphere_add(radius=r, location=loc, segments=32, ring_count=16)
    o = bpy.context.object; o.data.materials.append(m); bpy.ops.object.shade_smooth(); return o

# core behind the doors: a developer chip with light running along circuit traces
dim = mat('trace', (0.02,0.10,0.14), 0.9, 0.35, emit=(0.02,0.45,0.6), strength=0.35)
def sq(h, z0, z1, m, b=0.04): return prism([(-h,-h),(h,-h),(h,h),(-h,h)], z0, z1, m, b)
def path(pts, z, th, m):
    cu = bpy.data.curves.new('t', 'CURVE'); cu.dimensions = '3D'; cu.bevel_depth = th; cu.use_fill_caps = True
    sp = cu.splines.new('POLY'); sp.points.add(len(pts)-1)
    for i, (x, y) in enumerate(pts): sp.points[i].co = (x, y, z, 1)
    o = bpy.data.objects.new('t', cu); sc.collection.objects.link(o); cu.materials.append(m); return o
core = [sq(0.72, -0.02, 0.06, corem)]
core.append(sq(0.64, 0.02, 0.16, dark, 0.06))
for pts in ([(-0.22,0.25),(-0.45,0),(-0.22,-0.25)], [(0.22,0.25),(0.45,0),(0.22,-0.25)], [(0.1,0.3),(-0.1,-0.3)]):
    core.append(path(pts, 0.2, 0.045, corem))
traces = []
for q in range(4):
    a = q*math.pi/2; ca, sa = round(math.cos(a)), round(math.sin(a))
    for pts in ([(0.7,0.42),(1.05,0.42),(1.5,0.87),(1.5,1.05)], [(0.7,0.0),(2.0,0.0)], [(0.7,-0.42),(1.2,-0.42),(1.45,-0.67),(1.82,-0.67)]):
        p = [(x*ca - y*sa, x*sa + y*ca) for x, y in pts]
        core.append(path(p, 0.04, 0.025, dim)); core.append(cyl(0.085, 0.0, 0.07, edge, 0.015, 24)); core[-1].location = (p[-1][0], p[-1][1], 0)
        traces.append([Vector((x, y, 0.09)) for x, y in p])
pulses = [sphere(0.065, corem, (0,0,0)) for _ in traces]
core += pulses
def along(p, u):
    seg = [(p[i+1]-p[i]).length for i in range(len(p)-1)]; d = u*sum(seg)
    for i, l in enumerate(seg):
        if d <= l: return p[i].lerp(p[i+1], d/l)
        d -= l
    return p[-1]

# USB plug, coming from below the screen
plug = empty('plug')
def box(x0,x1,y0,y1,z0,z1,m,b=0.04): return prism([(x0,y0),(x1,y0),(x1,y1),(x0,y1)], z0, z1, m, b)
pparts = [box(-0.34,0.34,-1.05,-0.45,0.42,0.66,chrome), box(-0.5,0.5,-2.0,-1.05,0.34,0.76,black,0.12),
          box(-0.13,0.13,-5.5,-2.0,0.45,0.65,black,0.08), box(-0.2,-0.07,-0.95,-0.75,0.66,0.67,dark,0), box(0.07,0.2,-0.95,-0.75,0.66,0.67,dark,0)]
parent(pparts, plug)
random.seed(4)
sparks = [(sphere(0.05, amber, (0,0,0)), random.uniform(0, 2*math.pi), random.uniform(0.6, 2.0)) for _ in range(28)]

# wireless waves
green = mat('green', (0,0,0), emit=(0.05,1.0,0.35), strength=4)
waves = []
for i in range(3):
    piv = empty('w%d' % i)
    for a0 in (45, 225):
        a = arc(1.0, a0, a0+90, 0.5, 0.07, green); a.parent = piv; waves.append(a)
    waves[-2]['i'] = waves[-1]['i'] = i

# battery
batt = [box(-0.62,0.62,-0.95,0.95,0.3,0.45,edge,0.08), box(-0.24,0.24,0.95,1.12,0.3,0.45,edge,0.04), box(-0.5,0.5,-0.83,0.83,0.45,0.47,dark,0)]
cells = [box(-0.4,0.4,-0.74+i*0.39,-0.44+i*0.39,0.47,0.54,green,0.03) for i in range(4)]
rays = [arc(1.45, i*45+10, i*45+35, 0.4, 0.04, green) for i in range(8)]

def smooth(t): t = max(0.0, min(1.0, t)); return t*t*(3-2*t)
def vis(os_, on):
    for o in os_: o.hide_render = not on

doorpos = {o: o.location.copy() for s in doors for o in doors[s]}
scanpos = {o: (o.location.copy(), o.scale.copy()) for o in scanner}
def set_doors(t):
    """0 closed, 1 open"""
    sc_t = smooth(t/0.35)
    for o in scanner:
        loc, s = scanpos[o]
        k = 1 - sc_t
        o.scale = (s.x*k, s.y*k, s.z*k); o.location = (loc.x*k, loc.y*k, loc.z + sc_t*1.2); o.hide_render = k < 0.02
    d = smooth((t-0.2)/0.8)
    for s in doors:
        for o in doors[s]:
            o.location = doorpos[o] + Vector((s*2.35*d, 0, -0.75*smooth((d-0.35)/0.65)))
            o.hide_render = t >= 0.99
    vis(seam, t < 0.2); vis(core, t > 0.1)

def reset():
    set_doors(0)
    vis(pparts, False); vis([s[0] for s in sparks], False); vis(waves, False); vis(batt+cells+rays, False)
    core[0].scale = (1,1,1)
    for i, o in enumerate(ring): o.data.materials[0] = amber if i < 6 else edge

def idle(t, open_=True):
    for i, (o, p) in enumerate(zip(pulses, traces)): o.location = along(p, (t*2 + i*0.37) % 1.0)
    k = 1 + 0.08*math.sin(t*2*math.pi); core[0].scale = (k,k,k)
    if open_:
        for i, o in enumerate(ring): o.data.materials[0] = green

line = None
def locked(t):
    global line
    if line is None: line = box(-0.8,0.8,-0.03,0.03,0.63,0.65,amber,0)
    line.hide_render = False
    line.location.y = 0.75*math.sin(t*2*math.pi)
    lit = int(t*24)
    for i, o in enumerate(ring): o.data.materials[0] = amber if (i - lit) % 24 < 6 else edge

def unlock(t):
    set_doors(t); idle(smooth(t)*1.0, False)
    for i, o in enumerate(ring): o.data.materials[0] = green if i < t*26 - 2 else edge
def open_(t): set_doors(1); idle(t)
def usb(t):
    set_doors(1); idle(0); vis(pparts, True)
    plug.location.y = -3.6*(1 - smooth(t/0.55))
    if t > 0.55:
        k = 1 + 0.7*math.sin(math.pi*smooth((t-0.55)/0.45)); core[0].scale = (k,k,k); idle((t-0.55)*2.2)
def unplug(t):
    close = smooth((t-0.45)/0.55)
    set_doors(1 - close); idle(0, False)
    for i, o in enumerate(ring): o.data.materials[0] = amber if t > 0.15 else green
    vis(pparts, t < 0.75); plug.location.y = -4.5*smooth((t-0.1)/0.5)
    for o, a, v in sparks:
        u = (t-0.12)/0.45
        o.hide_render = not (0 < u < 1)
        o.location = (math.cos(a)*v*u, -0.6 + math.sin(a)*v*u, 0.7)
        o.scale = (1-max(0,min(1,u)),)*3
def wifi(t):
    set_doors(1); idle(t)
    for w in waves:
        u = t*1.6 - w['i']*0.25
        w.hide_render = not (0 < u < 1)
        w.parent.scale = (0.4 + 2.4*max(0,u),)*2 + (1,)
def battery(t):
    set_doors(1); idle(t); vis(batt, True); vis(core[1:], False)
    core[0].hide_render = True
    for i, c in enumerate(cells): c.hide_render = not (t*5.2 > i+0.6)
    vis(rays, t > 0.85)
def timer(t):
    set_doors(1); idle(t)
    for i, o in enumerate(ring): o.data.materials[0] = ringoff if i < t*24 else amber

# circuit traces filling the rest of the phone screen, with light running towards the shield
bgt = mat('bgtrace', (0.02,0.08,0.12), 0.9, 0.4, emit=(0.02,0.35,0.55), strength=0.25)
random.seed(11)
far = []
for side in (-1, 1):
    for k in range(9):
        x = -3.0 + k*0.75 + random.uniform(-0.15, 0.15); bend = random.choice((-0.5, 0.5))
        y0 = side*random.uniform(7.0, 8.5); y1 = side*random.uniform(4.6, 5.6); y2 = side*3.0
        pts = [(x+bend, y0), (x+bend, y1), (x, y1 - side*0.5), (x, y2 - side*0.4)]
        path(pts, -0.7, 0.028, bgt)
        o = cyl(0.09, -0.75, -0.66, edge, 0.015, 20); o.location = (x+bend, y0 if abs(y0) < 6.4 else side*6.4, 0)
        far.append(([Vector((a, b, -0.66)) for a, b in pts], sphere(0.07, corem, (0,0,-0.66)), random.random()))
def stream(t):
    for p, o, off in far: o.location = along(p, (t + off) % 1.0)

CLIPS = {'unlock': (unlock, 36, False), 
         'usb': (usb, 36, False), 'unplug': (unplug, 42, False), 'wifi': (wifi, 36, False),
         'battery': (battery, 36, False), 'timer': (timer, 36, False)}
for name, (fn, n, loop) in CLIPS.items():
    if only and name not in only: continue
    for f in range(n):
        reset()
        if line: line.hide_render = True
        fn(f/n if loop else f/(n-1))
        stream(f/n*1.5)
        sc.render.filepath = '%s/%s/%03d.png' % (out, name, f)
        bpy.ops.render.render(write_still=True)
    print('CLIP', name, n)

# launcher icon foreground: the fingerprint disc alone, seen from above, transparent
if not only or 'icon' in only:
    reset()
    for o in sc.collection.all_objects:
        if o.type in {'MESH','CURVE'}: o.hide_render = o not in scanner
    sc.render.film_transparent = True; sc.render.image_settings.color_mode = 'RGBA'
    sc.render.resolution_x = sc.render.resolution_y = 432
    cam = sc.camera; cam.data.type = 'ORTHO'; cam.data.ortho_scale = 3.9
    cam.location = (0,0,12); cam.rotation_euler = (0,0,0)
    sc.render.filepath = out + '/icon_fg.png'; bpy.ops.render.render(write_still=True)
