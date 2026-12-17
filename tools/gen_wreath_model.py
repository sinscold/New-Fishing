#!/usr/bin/env python3
"""Модель венка из пикселей спрайта: каждый ряд непрозрачных пикселей textures/block/wreath.png становится брусочком
толщиной 1 пиксель (как предмет «generated», но блоком). Прозрачные пиксели не рисуются. Запуск после замены текстуры:
python tools/gen_wreath_model.py"""
import json
import os
from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'newfishing')
img = Image.open(os.path.join(ROOT, 'textures', 'block', 'wreath.png')).convert('RGBA')
w, h = img.size
px = img.load()
s = 16 / w  # пиксель текстуры в единицах модели
elements = []
for v in range(h):
    u = 0
    while u < w:
        if px[u, v][3] < 128:
            u += 1
            continue
        u0 = u
        while u < w and px[u, v][3] >= 128:
            u += 1
        u1 = u
        x0, x1 = u0 * s, u1 * s
        y1 = 16 - v * s
        y0 = y1 - s
        tex = '#wreath'
        # видимая сторона south (вид facing=south), north — та же картинка с обратной стороны
        faces = {
            'south': {'uv': [x0, v * s, x1, (v + 1) * s], 'texture': tex},
            'north': {'uv': [x1, v * s, x0, (v + 1) * s], 'texture': tex},
            'east': {'uv': [x1 - s, v * s, x1, (v + 1) * s], 'texture': tex},
            'west': {'uv': [x0, v * s, x0 + s, (v + 1) * s], 'texture': tex},
            'up': {'uv': [x0, v * s, x1, (v + 1) * s], 'texture': tex},
            'down': {'uv': [x0, v * s, x1, (v + 1) * s], 'texture': tex},
        }
        elements.append({'from': [x0, y0, 0], 'to': [x1, y1, 1], 'faces': faces})
model = {
    'render_type': 'minecraft:cutout',
    'textures': {'particle': 'newfishing:block/wreath', 'wreath': 'newfishing:block/wreath'},
    'elements': elements,
}
with open(os.path.join(ROOT, 'models', 'block', 'wreath.json'), 'w', encoding='utf-8') as f:
    json.dump(model, f, indent=1)
    f.write('\n')
print(len(elements), 'брусков')
