"""Текстуры, модели, состояния блоков и переводы мода (assets/frostcity). python3 tools/assets.py"""
import json
import math
import os
import random

from PIL import Image

ROOT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "frostcity")


def save(img, rel):
    p = os.path.join(ROOT, "textures", rel + ".png")
    os.makedirs(os.path.dirname(p), exist_ok=True)
    img.save(p)


def wjson(rel, obj):
    p = os.path.join(ROOT, rel)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, "w", encoding="utf-8") as f:
        json.dump(obj, f, ensure_ascii=False, indent=2)


def clamp(v):
    return max(0, min(255, int(v)))


def frozen_crust():
    r = random.Random(3)
    im = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            n = math.sin(x * 0.9 + y * 0.4) * 10 + math.cos(y * 1.3 - x * 0.2) * 8 + r.uniform(-10, 10)
            im.putpixel((x, y), (clamp(178 + n), clamp(204 + n), clamp(228 + n * 0.6), 255))
    # трещины
    for start in ((1, 3), (9, 0), (4, 10), (12, 8)):
        x, y = start
        for _ in range(9):
            if 0 <= x < 16 and 0 <= y < 16:
                im.putpixel((x, y), (120, 150, 185, 255))
                if 0 <= x + 1 < 16:
                    im.putpixel((x + 1, y), (232, 242, 252, 255))
            x += r.choice((-1, 0, 1, 1))
            y += 1
    # пузырьки
    for _ in range(6):
        x, y = r.randrange(16), r.randrange(16)
        im.putpixel((x, y), (245, 250, 255, 255))
    return im


def riveted(base, band, seed=1):
    r = random.Random(seed)
    im = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            n = r.uniform(-9, 9)
            c = band if y in (0, 1, 14, 15) or x in (0, 15) else base
            im.putpixel((x, y), (clamp(c[0] + n), clamp(c[1] + n), clamp(c[2] + n), 255))
    for x, y in ((2, 3), (13, 3), (2, 12), (13, 12)):
        im.putpixel((x, y), (210, 200, 180, 255))
        im.putpixel((x + 1, y + 1), (40, 35, 30, 255))
    return im


def depot_front():
    im = riveted((92, 78, 64), (60, 52, 46), 5)
    # ворота склада: решётка и тёплая лампа
    for y in range(4, 15):
        for x in range(4, 12):
            im.putpixel((x, y), (48, 40, 34, 255) if (x + y) % 3 else (70, 60, 50, 255))
    for x in range(4, 12):
        im.putpixel((x, 4), (150, 120, 70, 255))
    im.putpixel((7, 2), (255, 210, 120, 255))
    im.putpixel((8, 2), (255, 190, 90, 255))
    return im


def desk_top():
    r = random.Random(9)
    im = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            n = r.uniform(-8, 8)
            im.putpixel((x, y), (clamp(205 + n), clamp(190 + n), clamp(150 + n), 255))
    # гексы на карте
    for cy, cx, c in ((5, 5, (190, 90, 60)), (5, 10, (120, 160, 210)), (10, 7, (225, 130, 40)), (11, 12, (110, 150, 80))):
        for dy in range(-2, 3):
            for dx in range(-2, 3):
                if abs(dx) + abs(dy) <= 3:
                    im.putpixel((cx + dx, cy + dy), c + (255,))
    for x in range(16):
        im.putpixel((x, 0), (70, 45, 25, 255)); im.putpixel((x, 15), (70, 45, 25, 255))
    for y in range(16):
        im.putpixel((0, y), (70, 45, 25, 255)); im.putpixel((15, y), (70, 45, 25, 255))
    return im


def wood():
    r = random.Random(11)
    im = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            n = r.uniform(-6, 6) + (8 if (y + x // 5) % 4 == 0 else 0)
            im.putpixel((x, y), (clamp(84 + n), clamp(56 + n), clamp(32 + n), 255))
    return im


def heatstamp():
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(3, 13):
        for x in range(2, 14):
            edge = x in (2, 13) or y in (3, 12)
            im.putpixel((x, y), (120, 70, 30, 255) if edge else (232, 196, 120, 255))
    # пламя-печать
    for x, y in ((7, 5), (8, 5), (6, 6), (7, 6), (8, 6), (9, 6), (6, 7), (7, 7), (8, 7), (9, 7), (7, 8), (8, 8), (7, 9), (8, 9)):
        im.putpixel((x, y), (220, 90, 30, 255))
    im.putpixel((7, 7), (255, 200, 80, 255)); im.putpixel((8, 8), (255, 200, 80, 255))
    for x in (4, 5, 10, 11):
        im.putpixel((x, 10), (150, 100, 50, 255))
    return im


def city_map():
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(2, 14):
        for x in range(1, 15):
            im.putpixel((x, y), (214, 200, 160, 255))
    for x in range(1, 15):
        im.putpixel((x, 2), (120, 90, 60, 255)); im.putpixel((x, 13), (120, 90, 60, 255))
    hexes = ((7, 7, (230, 110, 40)), (4, 5, (170, 90, 70)), (10, 5, (150, 180, 215)), (4, 10, (150, 180, 215)), (10, 10, (110, 150, 80)))
    for cx, cy, c in hexes:
        for dy in (-1, 0, 1):
            for dx in (-1, 0, 1):
                im.putpixel((cx + dx, cy + dy), c + (255,))
    return im


def main():
    save(frozen_crust(), "block/frozen_crust")
    save(riveted((112, 96, 80), (70, 62, 54), 2), "block/city_depot_side")
    save(riveted((96, 92, 88), (60, 56, 52), 4), "block/city_depot_top")
    save(depot_front(), "block/city_depot_front")
    save(desk_top(), "block/steward_desk_top")
    save(wood(), "block/steward_desk_wood")
    save(heatstamp(), "item/heatstamp")
    save(city_map(), "item/city_map")

    wjson("blockstates/frozen_crust.json", {"variants": {"": {"model": "frostcity:block/frozen_crust"}}})
    wjson("models/block/frozen_crust.json", {"parent": "minecraft:block/cube_all", "textures": {"all": "frostcity:block/frozen_crust"}})
    wjson("blockstates/city_depot.json", {"variants": {"": {"model": "frostcity:block/city_depot"}}})
    wjson("models/block/city_depot.json", {"parent": "minecraft:block/cube", "textures": {
        "particle": "frostcity:block/city_depot_side", "north": "frostcity:block/city_depot_front", "south": "frostcity:block/city_depot_front",
        "east": "frostcity:block/city_depot_side", "west": "frostcity:block/city_depot_side",
        "up": "frostcity:block/city_depot_top", "down": "frostcity:block/city_depot_top"}})
    wjson("blockstates/steward_desk.json", {"variants": {"": {"model": "frostcity:block/steward_desk"}}})
    legs = []
    for x, z in ((1, 1), (13, 1), (1, 13), (13, 13)):
        legs.append({"from": [x, 0, z], "to": [x + 2, 12, z + 2], "faces": {f: {"texture": "#wood"} for f in ("north", "south", "east", "west", "down")}})
    wjson("models/block/steward_desk.json", {"parent": "minecraft:block/block", "textures": {"particle": "frostcity:block/steward_desk_wood",
                                                                                           "top": "frostcity:block/steward_desk_top", "wood": "frostcity:block/steward_desk_wood"},
                                             "elements": [{"from": [0, 12, 0], "to": [16, 14, 16], "faces": {
                                                 "up": {"texture": "#top"}, "down": {"texture": "#wood"},
                                                 "north": {"texture": "#wood"}, "south": {"texture": "#wood"}, "east": {"texture": "#wood"}, "west": {"texture": "#wood"}}}] + legs})
    for b in ("frozen_crust", "city_depot", "steward_desk"):
        wjson(f"models/item/{b}.json", {"parent": f"frostcity:block/{b}"})
    for i in ("heatstamp", "city_map", "ushanka", "tulup", "vatniki", "valenki"):
        wjson(f"models/item/{i}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"frostcity:item/{i}"}})

    ru = {
        "itemGroup.frostcity": "Город Стужи",
        "block.frostcity.frozen_crust": "Вековой лёд",
        "block.frostcity.city_depot": "Городской склад",
        "block.frostcity.steward_desk": "Стол распорядителя",
        "item.frostcity.heatstamp": "Теплоталон",
        "item.frostcity.city_map": "Карта города",
        "key.categories.frostcity": "Город Стужи",
        "key.frostcity.map": "Карта города",
        "key.frostcity.hud": "Панель города вкл/выкл",
        "key.frostcity.council": "Зал Совета",
        "key.frostcity.ideas": "Древо идей",
        "key.frostcity.wastes": "Пустошь",
        "key.frostcity.admin": "Админ-панель сезона",
        "key.frostcity.tablet": "Планшет",
        "entity.frostcity.citizen": "Горожанин",
        "block.frostcity.relic": "Находка Пустоши",
        "item.frostcity.ushanka": "Ушанка",
        "item.frostcity.tulup": "Тулуп",
        "item.frostcity.vatniki": "Ватные штаны",
        "item.frostcity.valenki": "Валенки",
        "effect.frostcity.frostbite": "Обморожение",
        "subtitles.frostcity.wind": "Воет ветер",
    }
    en = {
        "itemGroup.frostcity": "Frost City",
        "block.frostcity.frozen_crust": "Ancient Ice",
        "block.frostcity.city_depot": "City Depot",
        "block.frostcity.steward_desk": "Steward's Desk",
        "item.frostcity.heatstamp": "Heatstamp",
        "item.frostcity.city_map": "City Map",
        "key.categories.frostcity": "Frost City",
        "key.frostcity.map": "City map",
        "key.frostcity.hud": "Toggle city panel",
        "key.frostcity.council": "Council hall",
        "key.frostcity.ideas": "Idea tree",
        "key.frostcity.wastes": "Frostland",
        "key.frostcity.admin": "Season admin panel",
        "key.frostcity.tablet": "Tablet",
        "entity.frostcity.citizen": "Citizen",
        "block.frostcity.relic": "Frostland Find",
        "item.frostcity.ushanka": "Fur Hat",
        "item.frostcity.tulup": "Sheepskin Coat",
        "item.frostcity.vatniki": "Quilted Trousers",
        "item.frostcity.valenki": "Felt Boots",
        "effect.frostcity.frostbite": "Frostbite",
        "subtitles.frostcity.wind": "Wind howls",
    }
    wjson("lang/ru_ru.json", ru)
    wjson("lang/en_us.json", en)
    print("assets ok")


if __name__ == "__main__":
    main()

    # архитектурные блоки (их имена дописываются в файлы языков)
    import arch
    arch.textures()
    arch.models()
    arch.data()

    # машинный зал генератора (после arch: он переписывает тег кирки)
    import genhall
    genhall.textures()
    genhall.models()
    genhall.data()

    # снаряжение выживания
    import survival
    survival.icons()
    survival.layers()
    survival.blocks()
    survival.effect_icons()
    survival.data()

    # Пустошь
    import wild
    wild.sled_texture()
    wild.glow_texture()
    wild.icons()
    wild.block_textures()
    wild.models()
    wild.data()

    # работа и деньги
    import economy
    economy.icons()
    economy.layers()
    economy.blocks()
    economy.data()
