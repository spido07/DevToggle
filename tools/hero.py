import bpy, math, sys
from mathutils import Vector
out = sys.argv[sys.argv.index('--')+1]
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
sc.render.resolution_x = sc.render.resolution_y = 1080
sc.render.filepath = out
bpy.ops.render.render(write_still=True)
