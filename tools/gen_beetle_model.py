#!/usr/bin/env python3
"""Из models-src/big_bug.bbmodel делает client/BeetleModelData.java (геометрия жука) и текстуры жука и жука-убийцы.
Запускать после новой версии модели: python3 tools/gen_beetle_model.py"""
import base64, json, os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
m = json.load(open(os.path.join(ROOT, 'models-src', 'big_bug.bbmodel')))
els = {e['uuid']: e for e in m['elements']}
groups = {g['uuid']: g for g in m['groups']}

def f(v):
    return repr(float(v)) + 'F'

def cube_java(e):
    fr, to, o = e['from'], e['to'], e['origin']
    r = e.get('rotation', [0, 0, 0])
    fs = e['faces']
    uv = ', '.join('new float[]{%s}' % ', '.join(f(x) for x in fs[k]['uv']) for k in ('north', 'east', 'south', 'west', 'up', 'down'))
    return ('new BeetleModelData.Cube(%s, %s, %s, %s, %s, %s, %s, %s, %s, %s, %s, %s, %s)'
            % (f(fr[0]), f(fr[1]), f(fr[2]), f(to[0]), f(to[1]), f(to[2]), f(o[0]), f(o[1]), f(o[2]), f(r[0]), f(r[1]), f(r[2]), 'new float[][]{%s}' % uv))

def bone_java(node, ind):
    g = groups[node['uuid']]
    o = g['origin']
    cubes, kids = [], []
    for c in node.get('children', []):
        if isinstance(c, str):
            cubes.append(cube_java(els[c]))
        else:
            kids.append(bone_java(c, ind + '    '))
    return ('new BeetleModelData.Bone("%s", %s, %s, %s,\n%s        List.of(%s),\n%s        List.of(%s))'
            % (g['name'], f(o[0]), f(o[1]), f(o[2]), ind, ', '.join(cubes), ind, (',\n' + ind + '        ').join(kids)))

body = [n for n in m['outliner'] if isinstance(n, dict)][0]
java = '''package com.sinscold.newfishing.client;

import java.util.List;

/** СГЕНЕРИРОВАНО tools/gen_beetle_model.py из models-src/big_bug.bbmodel — не править руками. Размеры в пикселях (1/16 блока), текстура 32×32. */
final class BeetleModelData {
    private BeetleModelData() {}

    /** Куб: углы, точка поворота, поворот (градусы, порядок ZYX) и uv граней [север, восток, юг, запад, верх, низ] как [u1, v1, u2, v2]. */
    record Cube(float x1, float y1, float z1, float x2, float y2, float z2, float ox, float oy, float oz, float rx, float ry, float rz, float[][] uv) {}

    /** Кость: точка поворота, свои кубы и дочерние кости. */
    record Bone(String name, float px, float py, float pz, List<Cube> cubes, List<Bone> children) {}

    static final Bone BODY = %s;
}
''' % bone_java(body, '    ')
open(os.path.join(ROOT, 'src/main/java/com/sinscold/newfishing/client/BeetleModelData.java'), 'w').write(java)

tex_dir = os.path.join(ROOT, 'src/main/resources/assets/newfishing/textures/entity/beetle')
os.makedirs(tex_dir, exist_ok=True)
for i, name in enumerate(('beetle', 'killer_beetle')):
    open(os.path.join(tex_dir, name + '.png'), 'wb').write(base64.b64decode(m['textures'][i]['source'].split(',')[1]))
print('готово')
