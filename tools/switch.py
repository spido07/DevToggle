import bpy, math, sys
from mathutils import Vector
out = sys.argv[sys.argv.index('--')+1]
def scene(w, h, width):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    sc = bpy.context.scene
    cam = bpy.data.cameras.new('c'); cam.type = 'ORTHO'; cam.ortho_scale = width
    co = bpy.data.objects.new('c', cam); sc.collection.objects.link(co); sc.camera = co
    co.location = (0,-2.2,10); co.rotation_euler = (-co.location).to_track_quat('-Z','Y').to_euler()
    for loc, e, col in (((-3,2,4), 220, (0.7,0.85,1)), ((3,-2,3), 90, (1,0.8,0.6))):
        l = bpy.data.lights.new('l','AREA'); l.energy = e; l.size = 3; l.color = col
        o = bpy.data.objects.new('l', l); sc.collection.objects.link(o); o.location = loc
        o.rotation_euler = (-Vector(loc)).to_track_quat('-Z','Y').to_euler()
    sc.render.engine = 'BLENDER_EEVEE'; sc.render.film_transparent = True
    sc.render.resolution_x, sc.render.resolution_y = w, h
    sc.render.image_settings.color_mode = 'RGBA'; sc.view_settings.view_transform = 'Standard'
    return sc
def mat(col, metal, rough, emit=0):
    m = bpy.data.materials.new('m'); m.use_nodes = True; b = m.node_tree.nodes['Principled BSDF']
    b.inputs['Base Color'].default_value = (*col,1); b.inputs['Metallic'].default_value = metal
    b.inputs['Roughness'].default_value = rough
    if emit: b.inputs['Emission Color'].default_value = (*col,1); b.inputs['Emission Strength'].default_value = emit
    return m
def pill(sc, hl, r, z0, z1, m, bevel):
    pts = [(hl*s + r*math.cos(a), r*math.sin(a)) for s, start in ((1,-90),(-1,90)) for a in [math.radians(start+i*6) for i in range(31)]]
    n = len(pts)
    v = [(x,y,z0) for x,y in pts] + [(x,y,z1) for x,y in pts]
    f = [list(range(n))[::-1], list(range(n,2*n))] + [[i,(i+1)%n,(i+1)%n+n,i+n] for i in range(n)]
    me = bpy.data.meshes.new('p'); me.from_pydata(v, [], f); me.update(); me.materials.append(m)
    o = bpy.data.objects.new('p', me); sc.collection.objects.link(o)
    md = o.modifiers.new('b','BEVEL'); md.width = bevel; md.segments = 4
for on in (False, True):
    state = 'on' if on else 'off'
    sc = scene(192, 96, 4.0)
    pill(sc, 1.0, 0.86, -0.3, 0.0, mat((0.25,0.28,0.35),1,0.3), 0.1)
    pill(sc, 1.0, 0.66, 0.0, 0.05, mat((0.01,0.5,0.35),0,0.4,1.0) if on else mat((0.012,0.016,0.025),0.5,0.5), 0.02)
    sc.render.filepath = '%s/sw_track_%s.png' % (out, state); bpy.ops.render.render(write_still=True)
    sc = scene(96, 96, 2.0)
    pill(sc, 0.001, 0.78, 0.0, 0.45, mat((0.65,0.68,0.74),1,0.22), 0.16)
    pill(sc, 0.001, 0.30, 0.45, 0.52, mat((0.1,1.0,0.5),0,0.3,2.5) if on else mat((0.35,0.12,0.02),0,0.4), 0.03)
    sc.render.filepath = '%s/sw_thumb_%s.png' % (out, state); bpy.ops.render.render(write_still=True)
