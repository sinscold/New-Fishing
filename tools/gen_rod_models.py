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
    # гирляндовая леска (новогодняя) со всеми крючками
    'garland_line': ('garland-line', None), 'garland_full': ('garland-line', 'float'), 'garland_lava_float': ('garland-line', 'lava_float'),
    'garland_ender': ('garland-line', 'ender-float'), 'garland_with_carrot': ('garland-line', 'with_carrot'),
    'garland_with_warped_fungus': ('garland-line', 'with_warped_fungus'),
    **{f'garland_{c}_float': ('garland-line', f'{c}-float') for c in ('white', 'black', 'pink')},
    # ёлочная игрушка на всех лесках
    'line_ornament': ('line', 'ornament-float'), 'netherite_ornament': ('netherite_line', 'ornament-float'),
    'phantom_ornament': ('phantom_line', 'ornament-float'), 'garland_ornament': ('garland-line', 'ornament-float'),
    # закинутая удочка: только леска (поплавок в воде)
    'used': ('line_used', None), 'netherite_used': ('netherite_line_used', None), 'phantom_used': ('phantom_line_used', None),
    'garland_used': ('garland-line_used', None),
}


def layers(kind, line, hook, body='empty'):
    parts = [body] + [p for p in (line, hook) if p]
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
    # карамельная удочка (новогодний рескин, custom_model_data 1): те же виды с телом empty_candy, модели fishing_rod_candy_<вид>
    for skin, body in (('', 'empty'), ('candy_', 'empty_candy')):
        for name, (line, hook) in STATES.items():
            sprite = layers('sprite', line, hook, body)
            model = layers('model', line, hook, body)
            model['particle'] = f'newfishing:item/fishing_rod_{body}_part-sprite'
            data = {
                'loader': 'neoforge:separate_transforms',
                'gui_light': 'front',
                'base': {'parent': 'newfishing:item/rod_hand', 'textures': model},
                'perspectives': {k: {'parent': 'minecraft:item/generated', 'textures': dict(sprite)} for k in ('gui', 'ground', 'fixed')},
            }
            with open(os.path.join(ROOT, f'fishing_rod_{skin}{name}.json'), 'w', encoding='utf-8') as f:
                json.dump(data, f, indent=2)
                f.write('\n')
    write_candy_overrides()
    print(len(STATES) * 2, '+', len(IRON_STATES), 'моделей записано')


def write_candy_overrides():
    """Добавляет в minecraft:item/fishing_rod переопределения для карамельной удочки (после обычных: последнее подходящее побеждает)."""
    path = os.path.join(ROOT, '..', '..', '..', 'minecraft', 'models', 'item', 'fishing_rod.json')
    with open(path, encoding='utf-8') as f:
        data = json.load(f)
    data['overrides'] = [o for o in data['overrides'] if 'custom_model_data' not in o['predicate']]
    extra = []
    for o in data['overrides']:
        pred = dict(o['predicate'])
        pred['custom_model_data'] = 1
        extra.append({'predicate': pred, 'model': o['model'].replace('item/fishing_rod_', 'item/fishing_rod_candy_')})
    base = {'predicate': {'custom_model_data': 1}, 'model': 'newfishing:item/fishing_rod_candy_empty'}
    data['overrides'] = [base] + data['overrides'] + extra
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(data, f, indent=2)
        f.write('\n')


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
