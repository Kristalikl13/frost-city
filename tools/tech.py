"""Машины второго сезона: автоматон и ледокол (своя раскраска по развёртке модели голема — используется только
маска занятых пикселей), паромобиль, иконки радио и паромобиля. python3 tools/tech.py [путь к iron_golem.png для маски]"""
import json
import math
import os
import random
import sys

from PIL import Image

import weather_tex as W
from weather_tex import from_mask, lit, shade, mix
from arch import A, wjson

BRASS, BRASS_D = (196, 150, 70), (120, 84, 34)
IRON, IRON_D = (78, 80, 86), (44, 46, 52)
SOOT = (36, 32, 30)


def paint_machine(mask, base, trim, seed):
    """Перекраска по маске: клёпаные пластины, латунные кромки, копоть снизу, светящийся глаз-топка."""
    r = random.Random(seed)
    W_, H_ = mask.size
    out = Image.new("RGBA", (W_, H_), (0, 0, 0, 0))
    for y in range(H_):
        for x in range(W_):
            a = mask.getpixel((x, y))[3]
            if a == 0:
                continue
            k = 0.82 + r.random() * 0.12 + 0.12 * math.sin(x * 0.7) * math.sin(y * 0.5)
            c = shade(base + (255,), k)
            if x % 8 == 0 or y % 8 == 0:
                c = shade(base + (255,), 0.62)          # швы пластин
            if (x % 8 == 2 and y % 8 == 2):
                c = shade(trim + (255,), 1.15)          # заклёпки
            if y % 16 in (5,) and r.random() < 0.7:
                c = mix(c, trim, 0.55)                  # латунные полосы
            c = mix(c, SOOT, max(0, (y % 32 - 20) / 12) * 0.45)
            out.putpixel((x, y), c)
    return out


def machines(golem):
    mask = Image.open(golem).convert("RGBA")
    auto = paint_machine(mask, BRASS, IRON, 1)
    # «глаза» — топка на голове (развёртка лица голема около (8..16, 8..18))
    for x, y in ((11, 13), (12, 13), (15, 13), (16, 13)):
        auto.putpixel((x, y), (255, 170, 60, 255))
    W.save(auto, "entity/automaton")
    ice = paint_machine(mask, IRON, BRASS, 2)
    for x, y in ((11, 13), (12, 13), (15, 13), (16, 13)):
        ice.putpixel((x, y), (140, 220, 255, 255))
    W.save(ice, "entity/icebreaker")


def steam_car():
    r = random.Random(5)
    im = Image.new("RGBA", (128, 80))
    for y in range(80):
        for x in range(128):
            im.putpixel((x, y), shade(IRON + (255,), 0.85 + r.random() * 0.1))
    def fill(x0, y0, x1, y1, fn):
        for y in range(y0, y1):
            for x in range(x0, x1):
                im.putpixel((x, y), fn(x, y))
    fill(0, 18, 42, 37, lambda x, y: shade(BRASS + (255,), 0.75 + 0.35 * math.sin((y - 18) / 19 * math.pi) + (0.15 if x % 7 == 0 else 0)))   # котёл
    fill(42, 18, 74, 34, lambda x, y: shade(SOOT + (255,), 0.9 + r.random() * 0.2))                                                       # труба
    fill(0, 38, 92, 58, lambda x, y: shade((112, 40, 34, 255), 0.85 + r.random() * 0.1) if y < 52 else shade((90, 62, 40, 255), 0.9))   # кожа сиденья, спинка
    fill(0, 58, 60, 75, lambda x, y: shade((60, 62, 66, 255), 0.95 if y % 3 else 0.75))                                                  # крыша
    for y in range(0, 10):
        for x in range(80, 100):
            dx, dy = (x - 89.5), (y - 4.5)
            d = math.hypot(dx, dy)
            im.putpixel((x, y), (40, 36, 34, 255) if d > 3.8 else shade(BRASS + (255,), 1.1) if d < 1.2 or abs(dx) < 0.6 or abs(dy) < 0.6 else (70, 54, 38, 255))
    W.save(im, "entity/steam_car")


def icons():
    radio = ["................",
             "...........a....",
             "..........a.....",
             ".........a......",
             "..wwwwwwwwwwww..",
             "..wbbbbbbbbbbw..",
             "..wbgggggbkkbw..",
             "..wbg.g.gbkkbw..",
             "..wbgggggbbbbw..",
             "..wbg.g.gbqbqw..",
             "..wbgggggbbbbw..",
             "..wbbbbbbbbbbw..",
             "..wwwwwwwwwwww..",
             "...dd......dd...",
             "................",
             "................"]
    W.save(from_mask(radio, {"w": (90, 60, 36), "b": lit((150, 106, 62), (110, 76, 44)), "g": (60, 50, 40), "k": (240, 200, 120), "q": BRASS, "a": (160, 160, 170), "d": (60, 40, 28)}, 1), "item/radio")
    car = ["................",
           "................",
           "...cc...........",
           "...cc...........",
           "..cccc..rrrrr...",
           "..bbbb..rsssr...",
           ".bbbbbb.rsssr...",
           ".bbbbbbsssssss..",
           ".ffffffffffffff.",
           ".ffffffffffffff.",
           "..ww........ww..",
           ".wwww......wwww.",
           ".wwww......wwww.",
           "..ww........ww..",
           "................",
           "................"]
    W.save(from_mask(car, {"c": SOOT, "b": lit(BRASS, BRASS_D), "r": (60, 62, 66), "s": (112, 40, 34), "f": lit(IRON, IRON_D), "w": (40, 36, 34)}, 2), "item/steam_car")
    for n in ("radio", "steam_car"):
        wjson(os.path.join(A, "models", "item", n + ".json"), {"parent": "minecraft:item/generated", "textures": {"layer0": "frostcity:item/" + n}})


NAMES = {"item.frostcity.radio": ("Радиоприёмник", "Radio set"), "item.frostcity.steam_car": ("Паромобиль", "Steam car"),
         "entity.frostcity.machine": ("Паровая машина", "Steam machine"), "entity.frostcity.steam_car": ("Паромобиль", "Steam car")}


def data():
    from arch import D
    R = os.path.join(D, "frostcity", "recipes")
    wjson(os.path.join(R, "radio.json"), {"type": "minecraft:crafting_shaped", "pattern": ["  I", "PRP", "PCP"],
                                          "key": {"I": {"item": "minecraft:iron_ingot"}, "P": {"tag": "minecraft:planks"}, "R": {"item": "minecraft:redstone"}, "C": {"item": "minecraft:copper_ingot"}},
                                          "result": {"item": "frostcity:radio"}})
    wjson(os.path.join(R, "steam_car.json"), {"type": "minecraft:crafting_shaped", "pattern": [" F ", "IBI", "M M"],
                                              "key": {"F": {"item": "minecraft:blast_furnace"}, "I": {"item": "minecraft:iron_block"}, "B": {"item": "minecraft:copper_block"}, "M": {"item": "minecraft:minecart"}},
                                              "result": {"item": "frostcity:steam_car"}})
    for lang, k in (("ru_ru", 0), ("en_us", 1)):
        p = os.path.join(A, "lang", lang + ".json")
        d = json.load(open(p, encoding="utf-8"))
        for n, t in NAMES.items():
            d[n] = t[k]
        wjson(p, d)


if __name__ == "__main__":
    golem = sys.argv[1] if len(sys.argv) > 1 else "/home/claude/mc/tex/assets/minecraft/textures/entity/iron_golem/iron_golem.png"
    machines(golem)
    steam_car()
    icons()
    data()
    print("tech ok")
