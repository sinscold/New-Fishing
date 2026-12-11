#!/usr/bin/env python3
"""Конструктор удочки: собирает модели видов удочки из слоёв-деталей.

Детали лежат в assets/newfishing/textures/item/fishing_rod_<деталь>_part-sprite.png (16x16, инвентарь) и
fishing_rod_<деталь>_part-model.png (32x32, в руке). Каждый вид удочки = тело (empty) + леска + крючок, наложенные слоями.
Запуск после добавления или переименования деталей:  python tools/gen_rod_models.py
Новый вид: добавить строку в STATES (имя файла модели, леска, крючок); предикат rod_state в fishing_rod.json уже указывает на модель.
"""
import json
import os

try:
    from PIL import Image
except ImportError:  # без Pillow 32×32 детали не достраиваются
    Image = None

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'newfishing', 'models', 'item')

# имя модели -> (леска, крючок); None = нет детали
STATES = {
    'empty': (None, None),
    'line': ('line', None), 'full': ('line', 'float'), 'lava_float': ('line', 'lava_float'),
    'line_and_ender': ('line', 'ender-float'),
    'with_carrot': ('line', 'with_carrot'), 'with_warped_fungus': ('line', 'with_warped_fungus'),
    'netherite_line': ('netherite_line', None), 'netherite_line_float': ('netherite_line', 'float'),
    'netherite_full': ('netherite_line', 'lava_float'), 'netherite_line_ender': ('netherite_line', 'ender-float'),
    'netherite_with_carrot': ('netherite_line', 'with_carrot'),
    'netherite_with_warped_fungus': ('netherite_line', 'with_warped_fungus'),
    'phantom_line': ('phantom_line', None), 'phantom_and_float': ('phantom_line', 'float'),
    'phantom_and_netherite': ('phantom_line', 'lava_float'), 'phantom_and_ender': ('phantom_line', 'ender-float'),
    'phantom_with_carrot': ('phantom_line', 'with_carrot'),
    'phantom_with_warped_fungus': ('phantom_line', 'with_warped_fungus'),
    # перламутровые крючки (белый, чёрный, розовый) на трёх лесках
    **{f'{pre}{c}_float': (line, f'{c}-float') for pre, line in (('', 'line'), ('netherite_', 'netherite_line'), ('phantom_', 'phantom_line'))
       for c in ('white', 'black', 'pink')},
    # закинутая удочка: только леска (поплавок в воде)
    'used': ('line_used', None), 'netherite_used': ('netherite_line_used', None), 'phantom_used': ('phantom_line_used', None),
}


def layers(kind, line, hook):
    parts = ['empty'] + [p for p in (line, hook) if p]
    return {f'layer{i}': f'newfishing:item/fishing_rod_{p}_part-{kind}' for i, p in enumerate(parts)}


# железная удочка: модель и спрайт одинаковые (16×16), тело — iron_fishing_rod; виды как в RodMods.ironVisualState()
IRON_STATES = {
    'empty': (None, None),
    'line': ('line', None), 'line_signal': ('line', 'mechanical-float'),
    'netherite_line': ('netherite_line', None), 'netherite_line_signal': ('netherite_line', 'mechanical-float'),
    'phantom_line': ('phantom_line', None), 'phantom_line_signal': ('phantom_line', 'mechanical-float'),
}
IRON_ORDER = ['empty', 'line', 'line_signal', 'netherite_line', 'netherite_line_signal', 'phantom_line', 'phantom_line_signal']

TEX = os.path.join(ROOT, '..', '..', 'textures', 'item')


def upscale_missing_models():
    """Если у детали есть только спрайт 16×16, строит -model 32×32 увеличением в 2 раза (потом Синс заменит своим)."""
    if Image is None:
        return
    for fn in sorted(os.listdir(TEX)):
        if fn.startswith('fishing_rod_') and fn.endswith('_part-sprite.png'):
            model = os.path.join(TEX, fn.replace('-sprite.png', '-model.png'))
            if not os.path.exists(model):
                img = Image.open(os.path.join(TEX, fn)).convert('RGBA')
                img.resize((32, 32), Image.NEAREST).save(model)


def main():
    upscale_missing_models()
    write_iron()
    for name, (line, hook) in STATES.items():
        sprite = layers('sprite', line, hook)
        model = layers('model', line, hook)
        model['particle'] = 'newfishing:item/fishing_rod_empty_part-sprite'
        data = {
            'loader': 'neoforge:separate_transforms',
            'gui_light': 'front',
            'base': {'parent': 'newfishing:item/rod_hand', 'textures': model},
            'perspectives': {k: {'parent': 'minecraft:item/generated', 'textures': dict(sprite)} for k in ('gui', 'ground', 'fixed')},
        }
        with open(os.path.join(ROOT, f'fishing_rod_{name}.json'), 'w', encoding='utf-8') as f:
            json.dump(data, f, indent=2)
            f.write('\n')
    print(len(STATES), '+', len(IRON_STATES), 'моделей записано')


def write_iron():
    for name, (line, hook) in IRON_STATES.items():
        parts = ['newfishing:item/iron_fishing_rod'] + [f'newfishing:item/fishing_rod_{p}_part-sprite' for p in (line, hook) if p]
        data = {'parent': 'minecraft:item/handheld_rod', 'textures': {f'layer{i}': t for i, t in enumerate(parts)}}
        with open(os.path.join(ROOT, 'iron_fishing_rod.json' if name == 'empty' else f'iron_fishing_rod_{name}.json'), 'w', encoding='utf-8') as f:
            # у основной модели (без лески) ещё и переопределения по виду
            if name == 'empty':
                data['overrides'] = [{'predicate': {'newfishing:rod_state': i}, 'model': f'newfishing:item/iron_fishing_rod_{n}'}
                                     for i, n in enumerate(IRON_ORDER) if i > 0]
            json.dump(data, f, indent=2)
            f.write('\n')


if __name__ == '__main__':
    main()
