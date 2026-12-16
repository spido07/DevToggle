"""Launcher icon foreground: 3D developer braces { }.
   blender -b -P tools/icon.py -- out.png"""
import bpy, sys, math
from mathutils import Vector
out = sys.argv[sys.argv.index('--')+1]
bpy.ops.wm.read_factory_settings(use_empty=True)
sc = bpy.context.scene

def mat(name, rgb, metal, rough, glow=0.0):
    m = bpy.data.materials.new(name); m.use_nodes = True
    b = m.node_tree.nodes['Principled BSDF']
    b.inputs['Base Color'].default_value = (*rgb, 1); b.inputs['Metallic'].default_value = metal
    b.inputs['Roughness'].default_value = rough
    b.inputs['Emission Color'].default_value = (*rgb, 1); b.inputs['Emission Strength'].default_value = glow
    return m
front = mat('front', (0.55, 0.95, 0.85), 0.1, 0.25, 0.45)
side = mat('side', (0.01, 0.30, 0.32), 0.5, 0.3)

# right brace as a smooth path, left one is its mirror
pts = [(0.30,1.25),(0.62,1.20),(0.74,0.98),(0.74,0.40),(0.84,0.12),(1.12,0.0),
       (0.84,-0.12),(0.74,-0.40),(0.74,-0.98),(0.62,-1.20),(0.30,-1.25)]
for sx in (1, -1):
    for z, depth, thick, m in ((0.0, 0.10, 0.17, side), (0.20, 0.0, 0.15, front)):
        cu = bpy.data.curves.new('b', 'CURVE'); cu.dimensions = '3D'
        cu.bevel_depth = thick; cu.bevel_resolution = 8; cu.use_fill_caps = True
        sp = cu.splines.new('BEZIER'); sp.bezier_points.add(len(pts)-1)
        for i, (x, y) in enumerate(pts):
            p = sp.bezier_points[i]; p.co = (sx*(x+0.05), y, z)
            p.handle_left_type = p.handle_right_type = 'VECTOR' if i == 5 else 'AUTO'
            if i in (2, 7): p.handle_right_type = 'VECTOR'
            if i in (3, 8): p.handle_left_type = 'VECTOR'
        o = bpy.data.objects.new('b', cu); sc.collection.objects.link(o); cu.materials.append(m)

cam = bpy.data.cameras.new('c'); cam.type = 'ORTHO'; cam.ortho_scale = 4.1
co = bpy.data.objects.new('c', cam); sc.collection.objects.link(co); sc.camera = co
co.location = (0, -2.6, 9); co.rotation_euler = (-co.location).to_track_quat('-Z', 'Y').to_euler()
for loc, col, e, s in (((-4,4,5),(1,1,1),350,3), ((5,-1,3),(0.4,0.8,1),250,2), ((0,-5,4),(0.3,1,0.8),120,3)):
    l = bpy.data.lights.new('l', 'AREA'); l.energy = e; l.color = col; l.size = s
    o = bpy.data.objects.new('l', l); sc.collection.objects.link(o); o.location = loc
    o.rotation_euler = (-Vector(loc)).to_track_quat('-Z', 'Y').to_euler()
sc.render.engine = 'BLENDER_EEVEE'; sc.render.resolution_x = sc.render.resolution_y = 432
sc.render.film_transparent = True; sc.render.image_settings.color_mode = 'RGBA'
sc.view_settings.view_transform = 'Standard'
sc.render.filepath = out; bpy.ops.render.render(write_still=True)
