#!/usr/bin/env python3
"""Генерирует модели, текстуры и языковые файлы мода."""
import json, os, random
from PIL import Image, ImageDraw

ROOT = os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources')
A = os.path.join(ROOT, 'assets', 'wooddiamond')

def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(data, f, ensure_ascii=False, indent=2)

def panel(name, accent, symbol):
    rnd = random.Random(name)
    img = Image.new('RGBA', (16, 16))
    for x in range(16):
        for y in range(16):
            v = 120 + rnd.randint(-8, 8)
            img.putpixel((x, y), (v, v, v + 5, 255))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 15, 15], outline=(60, 60, 66, 255))
    d.rectangle([3, 3, 12, 10], fill=(28, 32, 40, 255))
    for x, y in symbol:
        d.point((x, y), fill=accent)
    d.rectangle([3, 12, 12, 13], fill=accent)
    os.makedirs(A + '/textures/block', exist_ok=True)
    img.save(f'{A}/textures/block/{name}.png')

def line(y, a=4, b=11):
    return [(x, y) for x in range(a, b + 1)]

blocks = {
    'intake_station': ((90, 180, 90, 255), line(8) + [(7, 4), (7, 5), (7, 6), (6, 5), (8, 5)]),
    'prep_station': ((220, 190, 70, 255), line(5) + line(7) + line(9)),
    'assembly_station': ((200, 140, 80, 255), line(4, 5, 10) + [(4, 5), (11, 5)] + [(7, y) for y in range(5, 10)]),
    'qc_station': ((80, 200, 210, 255), [(5, 7), (6, 8), (7, 9), (8, 8), (9, 7), (10, 6), (11, 5)]),
    'shipping_station': ((210, 100, 80, 255), line(7) + [(9, 5), (10, 6), (10, 8), (9, 9)]),
    'director_computer': ((110, 220, 130, 255), line(4, 4, 9) + line(6, 4, 11) + line(8, 4, 7)),
    'delivery_terminal': ((240, 150, 40, 255), line(6, 4, 9) + line(7, 4, 11) + line(8, 4, 11) + [(5, 9), (10, 9)]),
    'production_controller': ((230, 70, 70, 255), [(x, y) for x in (5, 6, 9, 10) for y in (5, 6)] + line(8, 5, 10)),
}
names = {
    'intake_station': ('Станция приёмки сырья', 'Raw Intake Station'),
    'prep_station': ('Станция подготовки', 'Preparation Station'),
    'assembly_station': ('Станок изготовления кирок', 'Pickaxe Assembly Station'),
    'qc_station': ('Станция контроля качества', 'Quality Control Station'),
    'shipping_station': ('Станция отправки', 'Shipping Station'),
    'director_computer': ('Компьютер директора', "Director's Computer"),
    'delivery_terminal': ('Пульт заказа фуры', 'Delivery Terminal'),
    'production_controller': ('Пульт производства', 'Production Controller'),
}

for name, (accent, symbol) in blocks.items():
    panel(name, accent, symbol)
    write(f'{A}/models/block/{name}.json', {'parent': 'minecraft:block/orientable', 'textures': {
        'front': f'wooddiamond:block/{name}', 'side': 'minecraft:block/smooth_stone',
        'top': 'minecraft:block/smooth_stone'}})
    write(f'{A}/blockstates/{name}.json', {'variants': {
        f'facing={f}': {'model': f'wooddiamond:block/{name}', 'y': y}
        for f, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}})
    write(f'{A}/models/item/{name}.json', {'parent': f'wooddiamond:block/{name}'})
    write(f'{ROOT}/data/wooddiamond/loot_tables/blocks/{name}.json', {'type': 'minecraft:block', 'pools': [{
        'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': f'wooddiamond:{name}'}],
        'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})

# Бракованная кирка: деревянная с трещиной.
img = Image.new('RGBA', (16, 16))
d = ImageDraw.Draw(img)
d.line([(3, 13), (10, 6)], fill=(105, 80, 45, 255), width=2)
d.line([(4, 3), (9, 3), (12, 6), (12, 11)], fill=(150, 118, 70, 255), width=2)
for p in [(9, 3), (10, 4), (9, 5), (10, 6)]:
    d.point(p, fill=(190, 40, 40, 255))
os.makedirs(A + '/textures/item', exist_ok=True)
img.save(A + '/textures/item/defective_pickaxe.png')
write(A + '/models/item/defective_pickaxe.json', {'parent': 'minecraft:item/handheld',
      'textures': {'layer0': 'wooddiamond:item/defective_pickaxe'}})

for index, lang in enumerate(('ru_ru', 'en_us')):
    entries = {f'block.wooddiamond.{k}': v[index] for k, v in names.items()}
    entries['item.wooddiamond.defective_pickaxe'] = [
        'Бракованная деревянная кирка — ООО «Деревянный алмаз»', 'Defective Wooden Pickaxe — Wood Diamond LLC'][index]
    entries['item.wooddiamond.defective_pickaxe.desc'] = [
        'Не прошла контроль качества. Для копания непригодна.', 'Failed quality control. Cannot mine.'][index]
    entries['itemGroup.wooddiamond'] = 'WoodDiamond Factory'
    write(f'{A}/lang/{lang}.json', entries)

write(ROOT + '/pack.mcmeta', {'pack': {'description': 'WoodDiamond Factory', 'pack_format': 6}})
