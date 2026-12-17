"""Снаряжение выживания: иконки предметов, слои одежды на теле (очки, снегоступы, лыжи, кошки), жаровня и палатка,
значки состояний, рецепты и имена. python3 tools/survival.py"""
import json
import math
import os
import random

from PIL import Image

import weather_tex as W
from weather_tex import from_mask, lit, fur, felt, rect, shade, mix
import arch
from arch import A, D, T, E, F, model, bs, item, wjson, ROT

BRASS, BRASS_D = (214, 170, 82), (140, 100, 40)
TIN, TIN_D = (168, 172, 178), (96, 100, 108)
WOOD, WOOD_D = (150, 106, 62), (96, 64, 36)
CANVAS, CANVAS_D = (196, 178, 140), (138, 120, 88)
RED = (176, 48, 38)


def save_item(im, name):
    W.save(im, "item/" + name)


# ================================================================== иконки
def icons():
    tea = ["................",
           "......ss........",
           ".....s..s.......",
           "......ss.s......",
           "....gggggg......",
           "...g.wwwwg......",
           "...gwttttgh.....",
           "...gttttttgh....",
           "...gttttttg.h...",
           "...gttttttg.h...",
           "...gttttttgh....",
           "...gttttttg.....",
           "....gttttg......",
           ".....gggg.......",
           "................",
           "................"]
    save_item(from_mask(tea, {"g": (200, 220, 230), "t": lit((170, 70, 40), (110, 40, 24)), "w": (230, 140, 110), "h": (180, 200, 210),
                              "s": (236, 240, 246)}, 1), "hot_tea")
    stew = ["................",
            ".....s..s.......",
            "......s..s......",
            ".....s..s.......",
            "................",
            "..bbbbbbbbbbbb..",
            ".bsoccoppcosscb.".replace("s", "y"),
            ".bccpyocyccopcb.",
            "..bbbbbbbbbbbb..",
            "..BbbbbbbbbbbB..",
            "...BbbbbbbbbB...",
            "....BBBBBBBB....",
            "................",
            "................",
            "................",
            "................"]
    save_item(from_mask(stew, {"b": lit(WOOD, WOOD_D), "B": WOOD_D, "c": (196, 120, 60), "o": (232, 140, 40), "p": (210, 190, 120), "y": (240, 210, 120),
                               "s": (236, 240, 246)}, 2), "hot_stew")
    warm = ["................",
            "................",
            "................",
            "...tttttttttt...",
            "..tTTTTTTTTTTt..",
            "..tToooooooTTt..",
            "..tToeooeoeoTt..",
            "..tToooooooTTt..",
            "..tTTTTTTTTTTt..",
            "..tbbbbbbbbbbt..",
            "..tttttttttttt..",
            "................",
            "................",
            "................",
            "................",
            "................"]
    save_item(from_mask(warm, {"t": TIN_D, "T": lit(TIN, TIN_D), "o": (60, 40, 30), "e": (255, 150, 50), "b": BRASS}, 3), "handwarmer")
    band = ["................",
            "................",
            "................",
            ".....wwwwww.....",
            "....wWWWWWWw....",
            "...wWwwwwwwWw...",
            "...wWw.rr.wWw...",
            "...wWw.rr.wWw...",
            "...wWwwwwwwWw...",
            "....wWWWWWWwwww.",
            ".....wwwwwwWWWw.",
            "..........wwwww.",
            "................",
            "................",
            "................",
            "................"]
    save_item(from_mask(band, {"w": (236, 232, 222), "W": (206, 200, 188), "r": RED}, 4), "bandage")
    oint = ["................",
            "................",
            "......kkkk......",
            ".....kKKKKk.....",
            ".....kkkkkk.....",
            "....jjjjjjjj....",
            "...jJyyyyyyJj...",
            "...jJyGGGGyJj...",
            "...jJyGllGyJj...",
            "...jJyGGGGyJj...",
            "...jJyyyyyyJj...",
            "...jJJJJJJJJj...",
            "....jjjjjjjj....",
            "................",
            "................",
            "................"]
    save_item(from_mask(oint, {"k": BRASS_D, "K": BRASS, "j": (120, 140, 150), "J": (170, 196, 206), "y": (236, 222, 170), "G": (110, 150, 80), "l": (190, 220, 140)}, 5), "frost_ointment")
    powder = ["................",
              "................",
              "......ssss......",
              ".....s.ss.s.....",
              "......ssss......",
              ".....pppppp.....",
              "....pPPPPPPp....",
              "...pPPwwwwPPp...",
              "...pPPwrrwPPp...",
              "...pPPwwwwPPp...",
              "...pPPPPPPPPp...",
              "....pppppppp....",
              "................",
              "................",
              "................",
              "................"]
    save_item(from_mask(powder, {"s": (130, 110, 80), "p": (150, 120, 80), "P": lit((214, 190, 150), (160, 136, 96)), "w": (240, 236, 226), "r": RED}, 6), "fever_powder")
    axe = ["................",
           "..mmmmmmm.......",
           ".mMMMMMMMmm.....",
           "mMm...hhMMMmm...",
           "mm....hh..mMMm..",
           "......hh....mmm.",
           "......hh........",
           "......hh........",
           "......HH........",
           "......hh........",
           "......hh........",
           "......HH........",
           "......hh........",
           "......ss........",
           "......ss........",
           "................"]
    save_item(from_mask(axe, {"m": TIN_D, "M": lit((200, 204, 210), TIN_D), "h": lit(WOOD, WOOD_D), "H": (60, 40, 28), "s": TIN}, 7), "ice_axe")
    gog = ["................",
           "................",
           "................",
           ".....dddddd.....",
           "....dbbbbbbd....",
           "...dbbbbbbbbd...",
           "..kkkkkkkkkkkk..",
           "..kGGGkkkkGGGk..",
           "..kGgGkBBkGgGk..",
           "..dkkkkbbkkkkd..",
           "..bb.dbbbbd.bb..",
           "..bb........bb..",
           "..bb........bb..",
           "...s........s...",
           "................",
           "................"]
    save_item(from_mask(gog, {"d": lambda x, y: fur(x, y, W.USH_D, (60, 46, 36), 1), "b": lambda x, y: fur(x, y, W.USH, W.USH_D, 2), "k": (40, 36, 34),
                              "G": (120, 170, 200), "g": (220, 240, 255), "B": BRASS, "s": W.SHEEP_D}, 8), "ushanka_goggles")
    shoes = ["................",
             "....oooo........",
             "...o.xx.o.......",
             "..o.x..x.o......",
             "..ox.ee.xo......",
             "..o.xeex.o..oooo",
             "..ox.ee.xo.o.xx.",
             "..o.x..x.oo.x..x",
             "...o.xx.o.ox.ee.",
             "....oooo..o.xeex",
             "..........ox.ee.",
             "..........o.x..x",
             "...........o.xx.",
             "............oooo",
             "................",
             "................"]
    save_item(from_mask(shoes, {"o": lit(WOOD, WOOD_D), "x": (110, 84, 60), "e": lit(W.FELT, W.FELT_D)}, 9), "snowshoes")
    skis = ["..r.........r...",
            ".rr........rr...",
            ".ww........ww...",
            ".ww........ww...",
            ".ww........ww...",
            ".wweee.....wweee",
            ".wweee.....wweee",
            ".wwkkk.....wwkkk",
            ".ww........ww...",
            ".ww........ww...",
            ".ww........ww...",
            ".ww........ww...",
            ".ww........ww...",
            ".ww........ww...",
            ".ww........ww...",
            "................"]
    save_item(from_mask(skis, {"w": lit((176, 64, 44), (110, 36, 26)), "r": (120, 40, 30), "e": lit(W.FELT, W.FELT_D), "k": (40, 36, 34)}, 10), "skis")
    cr = ["................",
          "................",
          "..HHHH...HHHH...",
          "..eeee...eeee...",
          "..eeee...eeee...",
          "..eeee...eeee...",
          "..eeee...eeee...",
          "..eeee...eeee...",
          "..eeeee..eeeee..",
          "..eeeeee.eeeeee.",
          "..mmmmmm.mmmmmm.",
          "..rrrrrr.rrrrrr.",
          "..v.v.v..v.v.v..",
          "................",
          "................",
          "................"]
    save_item(from_mask(cr, {"e": lit(W.FELT, W.FELT_D), "H": lambda x, y: felt(x, y, shade(W.FELT, 1.15), 5), "r": lit(W.RUBBER, (20, 20, 22)),
                             "m": TIN_D, "v": (210, 214, 220)}, 11), "crampons")


# ================================================================== слои на теле
def layers():
    base = W.layer1()
    # очки поверх ушанки: ремешок вокруг головы, линзы спереди
    g = base.copy()
    for x in range(0, 32):
        if 8 <= x < 16 or x < 8 or 16 <= x < 32:
            g.putpixel((x, 11), (40, 36, 34, 255))
    for x, c in ((9, (120, 170, 200)), (10, (220, 240, 255)), (11, (120, 170, 200)), (12, (40, 36, 34)), (13, (120, 170, 200)), (14, (220, 240, 255)), (15, (120, 170, 200))):
        g.putpixel((x, 11), c + (255,))
        g.putpixel((x, 12), (shade(c, 0.7)[:3] if c != (40, 36, 34) else c) + (255,))
    g.putpixel((12, 12), BRASS + (255,))
    W.save(g, "models/armor/goggles_layer_1")

    def boots_only(fn):
        im = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
        im.paste(base.crop((0, 16, 16, 32)), (0, 16))
        fn(im)
        return im

    def snowshoes(im):
        rect(im, 0, 29, 16, 32, lambda x, y: (WOOD if (x + y) % 2 else WOOD_D) + (255,))
        rect(im, 8, 16, 12, 20, lambda x, y: ((110, 84, 60) if (x + y) % 2 else WOOD) + (255,))
        for x in range(0, 16):
            im.putpixel((x, 27), (110, 84, 60, 255))
    W.save(boots_only(snowshoes), "models/armor/snowshoes_layer_1")

    def skis(im):
        rect(im, 0, 29, 16, 32, lambda x, y: shade((176, 64, 44), 1.1 if y == 29 else 0.85))
        rect(im, 8, 16, 12, 20, lambda x, y: shade((176, 64, 44), 0.9))
        for x in range(0, 16):
            im.putpixel((x, 28), (40, 36, 34, 255))
    W.save(boots_only(skis), "models/armor/skis_layer_1")

    def cramp(im):
        for x in range(0, 16):
            im.putpixel((x, 31), (210, 214, 220, 255) if x % 2 == 0 else TIN_D + (255,))
            im.putpixel((x, 30), TIN_D + (255,))
        rect(im, 8, 16, 12, 20, lambda x, y: ((210, 214, 220) if (x + y) % 2 == 0 else TIN_D) + (255,))
    W.save(boots_only(cramp), "models/armor/crampons_layer_1")


# ================================================================== жаровня и палатка
def blocks():
    r = random.Random(3)
    iron = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            k = 0.85 + r.random() * 0.12 + (0.15 if y < 2 else 0) - (0.15 if y > 13 else 0)
            iron.putpixel((x, y), shade((70, 66, 64), k))
    for x in range(0, 16, 3):
        iron.putpixel((x, 1), (40, 36, 34, 255))
    arch.save(iron, "brazier_iron")
    coal = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            v = r.random()
            coal.putpixel((x, y), (30, 28, 30, 255) if v < 0.55 else (52, 50, 54, 255) if v < 0.8 else (16, 14, 16, 255))
    arch.save(coal, "brazier_coal")
    ember = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            v = r.random()
            ember.putpixel((x, y), (255, 170, 60, 255) if v < 0.35 else (220, 80, 30, 255) if v < 0.7 else (60, 30, 24, 255))
    arch.save(ember, "brazier_ember")
    cv = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            k = 0.9 + 0.08 * ((x * 7 + y * 3) % 5) / 5 + r.random() * 0.05
            c = shade(CANVAS, k)
            if x % 8 == 0:
                c = shade(CANVAS_D, 1)
            if y > 12:
                c = mix(c, (236, 240, 246), (y - 12) / 4 * 0.7)     # снег по низу
            cv.putpixel((x, y), c)
    arch.save(cv, "tent_canvas")
    # жаровня: чаша на 4 ножках; горящая — угли светятся
    for lit_ in (False, True):
        tx = {"iron": T + "brazier_iron", "coal": T + ("brazier_ember" if lit_ else "brazier_coal")}
        els = [E([2, 6, 2], [14, 11, 14], {"side": "#iron", "down": "#iron", "up": "#coal"}),
               E([1.5, 10, 1.5], [14.5, 11.5, 14.5], {"side": "#iron", "down": "#iron"}, faces=("north", "south", "east", "west", "down")),
               E([3, 10.1, 3], [13, 10.1, 13], "#coal", faces=("up",), light=lit_, shade=not lit_)]
        for x, z in ((3, 3), (11, 3), (3, 11), (11, 11)):
            els.append(E([x, 0, z], [x + 2, 6, z + 2], "#iron"))
        model("brazier" + ("_lit" if lit_ else ""), tx, els)
    bs("brazier", {"lit=false": {"model": "frostcity:block/brazier"}, "lit=true": {"model": "frostcity:block/brazier_lit"}})
    item("brazier")
    # палатка: двускатный полог, растяжки, вход спереди
    tt = {"canvas": T + "tent_canvas", "wood": "minecraft:block/spruce_planks"}
    els = [{"from": [0, 0, 0], "to": [1, 19.8, 16], "rotation": {"origin": [0, 0, 8], "axis": "z", "angle": -45, "rescale": False},
            "faces": F("#canvas")},
           {"from": [15, 0, 0], "to": [16, 19.8, 16], "rotation": {"origin": [16, 0, 8], "axis": "z", "angle": 45, "rescale": False},
            "faces": F("#canvas")},
           E([7.4, 0, 15], [8.6, 14.5, 16], "#wood"), E([7.4, 0, 0], [8.6, 14.5, 1], "#wood"), E([7.5, 13.5, 0], [8.5, 14.5, 16], "#wood"),
           # задняя стенка (треугольник ступеньками)
           E([2, 0, 15.6], [14, 4, 15.8], "#canvas", faces=("north", "south")), E([4, 4, 15.6], [12, 8, 15.8], "#canvas", faces=("north", "south")),
           E([6, 8, 15.6], [10, 12, 15.8], "#canvas", faces=("north", "south"))]
    model("tent", tt, els, ao=False)
    bs("tent", {f"facing={f}": dict({"model": "frostcity:block/tent"}, **({"y": y} if y else {})) for f, y in ROT.items()})
    item("tent")


# ================================================================== значки состояний 18x18
def effect_icons():
    def icon(name, draw):
        im = Image.new("RGBA", (18, 18), (0, 0, 0, 0))
        draw(im)
        W.save(im, "mob_effect/" + name)

    def flame(im):
        for y in range(18):
            for x in range(18):
                dx, dy = (x - 8.5) / 6, (y - 11) / 7
                if dx * dx + dy * dy * (0.6 if dy < 0 else 1.2) < 1 and y > 2:
                    t = max(0, 1 - (dx * dx + dy * dy))
                    im.putpixel((x, y), mix((220, 70, 30), (255, 220, 110), t))
    icon("warm", flame)

    def drop(im):
        for y in range(18):
            for x in range(18):
                dx, dy = (x - 8.5) / 5, (y - 11) / 5
                if (dx * dx + dy * dy < 1) or (y < 11 and abs(x - 8.5) < (y - 2) * 0.55):
                    im.putpixel((x, y), mix((40, 90, 170), (150, 200, 250), max(0, 1 - (dx + 0.3) ** 2 - (dy + 0.3) ** 2)))
    icon("wet", drop)

    def sun(im):
        for y in range(18):
            for x in range(18):
                d = math.hypot(x - 8.5, y - 8.5)
                a = math.atan2(y - 8.5, x - 8.5)
                if d < 4 or (d < 8 and abs(math.sin(a * 4)) < 0.25):
                    im.putpixel((x, y), (255, 255, 255, 255) if d < 3 else (220, 236, 255, 255))
    icon("snow_glare", sun)

    def hand(im):
        rows = ["..................", "......x.x.x.......", "......x.x.x.x.....", "......x.x.x.x.....", "......xxxxxxx.....", "...x..xxxxxxx.....",
                "....x.xxxxxxx.....", ".....xxxxxxxx.....", "......xxxxxx......", "......xxxxxx......", "......xxxxxx......", ".......xxxx......."]
        for y, row in enumerate(rows):
            for x, ch in enumerate(row):
                if ch == "x":
                    im.putpixel((x, y + 3), mix((150, 200, 240), (230, 240, 255), (x + y) % 3 / 3))
    icon("frost_fingers", hand)

    def therm(im):
        for y in range(2, 13):
            for x in (8, 9):
                im.putpixel((x, y), (230, 230, 230, 255) if y < 6 else (200, 60, 40, 255))
        for y in range(12, 17):
            for x in range(6, 12):
                if math.hypot(x - 8.5, y - 14) < 2.8:
                    im.putpixel((x, y), (200, 60, 40, 255))
        for x, y in ((12, 4), (13, 6), (12, 8)):
            im.putpixel((x, y), (180, 200, 120, 255))
    icon("chill_fever", therm)


NAMES = {
    "item.frostcity.ushanka_goggles": ("Ушанка со снежными очками", "Ushanka with snow goggles"),
    "item.frostcity.snowshoes": ("Снегоступы", "Snowshoes"),
    "item.frostcity.skis": ("Лыжи", "Skis"),
    "item.frostcity.crampons": ("Валенки с кошками", "Crampon felt boots"),
    "item.frostcity.hot_tea": ("Горячий чай", "Hot tea"),
    "item.frostcity.hot_stew": ("Горячая похлёбка", "Hot stew"),
    "item.frostcity.handwarmer": ("Карманная грелка", "Hand warmer"),
    "item.frostcity.bandage": ("Бинт", "Bandage"),
    "item.frostcity.frost_ointment": ("Мазь от обморожения", "Frostbite ointment"),
    "item.frostcity.fever_powder": ("Порошок от лихорадки", "Fever powder"),
    "item.frostcity.ice_axe": ("Ледоруб", "Ice axe"),
    "block.frostcity.brazier": ("Переносная жаровня", "Portable brazier"),
    "block.frostcity.tent": ("Палатка", "Tent"),
    "effect.frostcity.warm": ("Согрет", "Warmed"),
    "effect.frostcity.wet": ("Промок", "Soaked"),
    "effect.frostcity.snow_glare": ("Снежная слепота", "Snow glare"),
    "effect.frostcity.frost_fingers": ("Отмороженные пальцы", "Frostbitten fingers"),
    "effect.frostcity.chill_fever": ("Простуда", "Chill fever"),
}


def data():
    R = os.path.join(D, "frostcity", "recipes")

    def shaped(n, pat, key, count=1):
        wjson(os.path.join(R, n + ".json"), {"type": "minecraft:crafting_shaped", "pattern": pat,
                                            "key": {k: ({"tag": v[1:]} if v.startswith("#") else {"item": v}) for k, v in key.items()},
                                            "result": {"item": "frostcity:" + n, "count": count}})

    def shapeless(n, items, count=1):
        wjson(os.path.join(R, n + ".json"), {"type": "minecraft:crafting_shapeless",
                                            "ingredients": [({"tag": v[1:]} if v.startswith("#") else {"item": v}) for v in items],
                                            "result": {"item": "frostcity:" + n, "count": count}})

    shapeless("hot_tea", ["minecraft:glass_bottle", "minecraft:sweet_berries", "#minecraft:coals"])
    shapeless("hot_stew", ["minecraft:bowl", "minecraft:potato", "minecraft:carrot", "#minecraft:coals"])
    shaped("handwarmer", [" N ", "NCN", " N "], {"N": "minecraft:iron_nugget", "C": "#minecraft:coals"})
    shapeless("bandage", ["#minecraft:wool", "minecraft:string"], 3)
    shapeless("frost_ointment", ["minecraft:honeycomb", "minecraft:bone_meal", "minecraft:bowl"], 2)
    shapeless("fever_powder", ["minecraft:paper", "minecraft:glow_berries", "minecraft:sugar"], 2)
    shaped("ice_axe", ["III", " SI", " S "], {"I": "minecraft:iron_ingot", "S": "minecraft:stick"})
    shapeless("ushanka_goggles", ["frostcity:ushanka", "minecraft:glass_pane", "minecraft:leather"])
    shaped("snowshoes", ["S S", "LSL", "S S"], {"S": "minecraft:stick", "L": "minecraft:leather"})
    shaped("skis", ["P P", "P P", "L L"], {"P": "minecraft:spruce_planks", "L": "minecraft:leather"})
    shapeless("crampons", ["frostcity:valenki", "minecraft:iron_nugget", "minecraft:iron_nugget", "minecraft:iron_nugget", "minecraft:iron_nugget"])
    shaped("brazier", ["I I", "ICI", " I "], {"I": "minecraft:iron_ingot", "C": "minecraft:campfire"})
    shaped("tent", [" W ", "WSW", "S S"], {"W": "#minecraft:wool", "S": "minecraft:stick"})
    for n in ("brazier", "tent"):
        wjson(os.path.join(D, "frostcity", "loot_tables", "blocks", n + ".json"),
              {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "frostcity:" + n}]}]})
    for lang, k in (("ru_ru", 0), ("en_us", 1)):
        p = os.path.join(A, "lang", lang + ".json")
        d = json.load(open(p, encoding="utf-8"))
        for n, t in NAMES.items():
            d[n] = t[k]
        wjson(p, d)
    for n in ("ushanka_goggles", "snowshoes", "skis", "crampons", "hot_tea", "hot_stew", "handwarmer", "bandage", "frost_ointment", "fever_powder"):
        wjson(os.path.join(A, "models", "item", n + ".json"), {"parent": "minecraft:item/generated", "textures": {"layer0": "frostcity:item/" + n}})
    wjson(os.path.join(A, "models", "item", "ice_axe.json"), {"parent": "minecraft:item/handheld", "textures": {"layer0": "frostcity:item/ice_axe"}})


if __name__ == "__main__":
    icons()
    layers()
    blocks()
    effect_icons()
    data()
    print("survival ok")
