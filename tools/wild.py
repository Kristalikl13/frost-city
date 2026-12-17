"""Пустошь: нарты (текстура модели), трос, вмёрзший ящик, метеостанция, опора канатной дороги, зарево второго города.
python3 tools/wild.py"""
import json
import math
import os
import random

from PIL import Image, ImageFilter

import weather_tex as W
from weather_tex import from_mask, lit, shade, mix
import arch
from arch import A, D, T, E, F, model, bs, item, wjson

WOOD, WOOD_D = (150, 106, 62), (96, 64, 36)
IRON, IRON_D = (110, 112, 118), (60, 62, 68)


def planks(x, y, r):
    row = y // 4
    k = 0.85 + ((row * 37) % 7) / 30 + r.random() * 0.08
    c = shade(WOOD, k)
    if y % 4 == 3:
        c = shade(WOOD_D, 0.9)
    if (x + row * 5) % 16 == 0:
        c = shade(WOOD_D, 1.0)
    return c


def sled_texture():
    r = random.Random(4)
    im = Image.new("RGBA", (128, 64))
    for y in range(64):
        for x in range(128):
            im.putpixel((x, y), planks(x, y, r))
    def fill(x0, y0, x1, y1, fn):
        for y in range(y0, y1):
            for x in range(x0, x1):
                im.putpixel((x, y), fn(x, y))
    iron = lambda x, y: shade(IRON, 0.85 + (0.25 if y % 2 == 0 else 0) + r.random() * 0.08)
    fill(0, 20, 56, 23, iron)        # полозья
    fill(0, 24, 14, 31, iron)        # носы, стойки, столбики
    fill(0, 30, 36, 32, lambda x, y: shade(WOOD_D, 0.9 + r.random() * 0.1))   # поручни
    fill(34, 34, 64, 46, lambda x, y: mix((150, 122, 92), (110, 86, 60), r.random() * 0.4) if (x + y) % 5 else (90, 70, 50, 255))   # тюк, перетянутый ремнями
    # железные уголки по настилу
    for x in (14, 35, 49, 70):
        for y in range(14, 16):
            im.putpixel((x, y), IRON_D + (255,))
    W.save(im, "entity/sled")


def glow_texture():
    S = 128
    im = Image.new("RGBA", (S, S // 2), (0, 0, 0, 0))
    for y in range(S // 2):
        for x in range(S):
            dx, dy = (x - S / 2) / (S / 2), (y - S / 2) / (S / 2.4)
            d = dx * dx * 0.9 + dy * dy
            a = max(0, 1 - d) ** 1.8
            # силуэт далёкого города — тёмные зубцы по низу зарева
            sil = y > S / 2 - 6 - 4 * (abs(math.sin(x * 0.7)) > 0.6) - 8 * (abs(x - S / 2) < 4)
            if sil:
                im.putpixel((x, y), (20, 14, 12, int(255 * min(1, a * 1.6))))
            else:
                im.putpixel((x, y), (255, cl(160 + 60 * a), cl(80 + 60 * a), int(255 * a)))
    im = im.filter(ImageFilter.GaussianBlur(0.6))
    W.save(im, "misc/city_glow")


def cl(v):
    return max(0, min(255, int(v)))


def icons():
    sled = ["................",
            "................",
            "................",
            "..p.........p...",
            "..p.........p...",
            "..pwwwwwwwwwp...",
            "..wwwwwwwwwww...",
            "..WWWWWWWWWWW...",
            "..s.s....s.s....",
            ".i.iiiiiiiiiii..",
            "i...............",
            "................",
            "................",
            "................",
            "................",
            "................"]
    W.save(from_mask(sled, {"w": lit(WOOD, WOOD_D), "W": WOOD_D, "p": WOOD_D, "s": IRON_D, "i": lit(IRON, IRON_D)}, 1), "item/sled")
    cab = ["................",
           "................",
           "....cccccc......",
           "...cCCCCCCc.....",
           "..cCc....cCc....",
           "..cC......Cc....",
           "..cC..cc..Cc....",
           "..cC..cc..Cc....",
           "..cC......Cc....",
           "..cCc....cCc....",
           "...cCCCCCCc.....",
           "....cccccCc.....",
           ".........cC.....",
           ".........cCc....",
           "..........hh....",
           "..........hh...."]
    W.save(from_mask(cab, {"c": IRON_D, "C": lit((180, 184, 190), IRON_D), "h": (200, 160, 60)}, 2), "item/steel_cable")


def block_textures():
    r = random.Random(9)
    box = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            c = shade((226, 224, 216), 0.92 + r.random() * 0.06)
            if y % 3 == 0:
                c = shade((150, 150, 146), 1)          # жалюзи
            if x in (0, 15) or y in (15,):
                c = shade((90, 88, 84), 1)
            box.putpixel((x, y), c)
    arch.save(box, "station_box")
    lat = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            edge = x < 2 or x > 13
            diag = abs((x - y) % 12) < 2 or abs((x + y) % 12) < 2
            if edge or diag:
                lat.putpixel((x, y), shade(IRON, 0.8 + 0.3 * (1 - x / 16)))
    arch.save(lat, "pylon_lattice")


def models():
    # вмёрзший ящик: ящик из досок с оковкой, вокруг ледяная корка
    ct = {"wood": "minecraft:block/spruce_planks", "iron": T + "dark_iron", "ice": "minecraft:block/ice"}
    els = [E([2, 0, 3], [14, 8, 13], "#wood"), E([1.9, 3.5, 2.9], [14.1, 4.5, 13.1], "#iron"),
           E([1, 0, 2], [15, 9, 14], "#ice", shade=False)]
    model("frozen_crate", ct, els, render="translucent")
    bs("frozen_crate", {"": {"model": "frostcity:block/frozen_crate"}})
    item("frozen_crate")
    # метеостанция: будка с жалюзи, мачта, анемометр с чашками, флюгер
    st = {"box": T + "station_box", "iron": T + "dark_iron", "brass": T + "brass_trim"}
    els = [E([3, 0, 3], [13, 9, 13], {"side": "#box", "up": "#iron", "down": "#iron"}), E([2.5, 9, 2.5], [13.5, 10, 13.5], "#iron"),
           E([7.5, 10, 7.5], [8.5, 16, 8.5], "#iron"),
           E([2, 15.2, 7.6], [14, 15.6, 8.4], "#brass"), E([7.6, 15.2, 2], [8.4, 15.6, 14], "#brass"),
           E([1, 14.5, 7], [3, 16.5, 9], "#brass"), E([13, 14.5, 7], [15, 16.5, 9], "#brass"),
           E([7, 14.5, 1], [9, 16.5, 3], "#brass"), E([7, 14.5, 13], [9, 16.5, 15], "#brass"),
           E([8.5, 12.5, 7.8], [13.5, 14, 8.2], "#iron"), E([12, 12, 7.7], [14, 14.5, 8.3], "#brass")]
    model("weather_station", st, els)
    bs("weather_station", {"": {"model": "frostcity:block/weather_station"}})
    item("weather_station")
    # опора канатной дороги: решётчатая мачта, траверса, ролик
    pt = {"lat": T + "pylon_lattice", "iron": T + "dark_iron", "brass": T + "brass_trim"}
    els = [E([5, 0, 5], [11, 13, 11], {"side": "#lat", "up": "#iron", "down": "#iron"}),
           E([4, 0, 4], [12, 1.5, 12], "#iron"),
           E([2, 13, 6], [14, 15, 10], "#iron"), E([6, 13, 2], [10, 15, 14], "#iron"),
           E([7, 15, 3], [9, 19, 13], {"side": "#brass", "up": "#iron", "down": "#iron"}),
           E([6.5, 16.5, 7.5], [9.5, 17.5, 8.5], "#iron")]
    model("cable_pylon", pt, els)
    bs("cable_pylon", {"": {"model": "frostcity:block/cable_pylon"}})
    item("cable_pylon")


NAMES = {"block.frostcity.frozen_crate": ("Вмёрзший ящик", "Frozen crate"), "block.frostcity.weather_station": ("Метеостанция", "Weather station"),
         "block.frostcity.cable_pylon": ("Опора канатной дороги", "Cable car pylon"), "item.frostcity.sled": ("Нарты", "Sled"),
         "item.frostcity.steel_cable": ("Стальной трос", "Steel cable"), "entity.frostcity.sled": ("Нарты", "Sled"),
         "entity.frostcity.zipcar": ("Люлька", "Cable car"), "entity.frostcity.citizen": ("Горожанин", "Citizen")}


def data():
    R = os.path.join(D, "frostcity", "recipes")

    def rec(n, obj):
        wjson(os.path.join(R, n + ".json"), obj)

    def key(d):
        return {k: ({"tag": v[1:]} if v.startswith("#") else {"item": v}) for k, v in d.items()}

    rec("sled", {"type": "minecraft:crafting_shaped", "pattern": ["  S", "PPP", "I I"], "key": key({"S": "minecraft:stick", "P": "#minecraft:planks", "I": "minecraft:iron_ingot"}), "result": {"item": "frostcity:sled"}})
    rec("steel_cable", {"type": "minecraft:crafting_shapeless", "ingredients": [{"item": "minecraft:chain"}, {"item": "minecraft:chain"}, {"item": "minecraft:chain"}, {"item": "minecraft:iron_ingot"}], "result": {"item": "frostcity:steel_cable", "count": 2}})
    rec("cable_pylon", {"type": "minecraft:crafting_shaped", "pattern": ["III", " I ", " I "], "key": key({"I": "minecraft:iron_ingot"}), "result": {"item": "frostcity:cable_pylon", "count": 2}})
    rec("weather_station", {"type": "minecraft:crafting_shaped", "pattern": ["CRC", "GPG", "PPP"], "key": key({"C": "minecraft:copper_ingot", "R": "minecraft:compass", "G": "minecraft:glass_pane", "P": "#minecraft:planks"}), "result": {"item": "frostcity:weather_station"}})
    for n in ("weather_station", "cable_pylon"):
        wjson(os.path.join(D, "frostcity", "loot_tables", "blocks", n + ".json"),
              {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "frostcity:" + n}]}]})
    p = os.path.join(D, "minecraft", "tags", "blocks", "mineable", "pickaxe.json")
    tag = json.load(open(p))
    for n in ("weather_station", "cable_pylon", "frozen_crate"):
        if "frostcity:" + n not in tag["values"]:
            tag["values"].append("frostcity:" + n)
    wjson(p, tag)
    for lang, k in (("ru_ru", 0), ("en_us", 1)):
        p = os.path.join(A, "lang", lang + ".json")
        d = json.load(open(p, encoding="utf-8"))
        for n, t in NAMES.items():
            d.setdefault(n, t[k]) if n == "entity.frostcity.citizen" else d.__setitem__(n, t[k])
        wjson(p, d)
    for n in ("sled", "steel_cable"):
        wjson(os.path.join(A, "models", "item", n + ".json"), {"parent": "minecraft:item/generated", "textures": {"layer0": "frostcity:item/" + n}})


if __name__ == "__main__":
    sled_texture()
    glow_texture()
    icons()
    block_textures()
    models()
    data()
    print("wild ok")
