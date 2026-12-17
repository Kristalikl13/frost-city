"""Работа и деньги: шкуры, жир, ящик товаров, волчья шапка, медвежья шуба; лавка, банк, мастерская, ключница.
python3 tools/economy.py"""
import json
import os
import random

from PIL import Image

import weather_tex as W
from weather_tex import from_mask, lit, fur, rect, shade, mix
import arch
from arch import A, D, T, E, model, bs, item, wjson, ROT

WOLF, WOLF_D = (150, 150, 154), (92, 92, 98)
BEAR, BEAR_D = (232, 228, 214), (176, 170, 150)
WOOD, WOOD_D = (150, 106, 62), (96, 64, 36)


def icons():
    pelt = ["................",
            "....ff....ff....",
            "...fFFf..fFFf...",
            "....fFFffFFf....",
            ".....fFFFFf.....",
            "....fFFFFFFf....",
            "...fFFFFFFFFf...",
            "..ffFFFFFFFFff..",
            "...fFFFFFFFFf...",
            "....fFFFFFFf....",
            "....fFFFFFFf....",
            "...ffFFffFFff...",
            "..ff.ff..ff.ff..",
            "................",
            "................",
            "................"]
    W.save(from_mask(pelt, {"f": WOLF_D, "F": lambda x, y: fur(x, y, WOLF, WOLF_D, 1)}, 1), "item/wolf_pelt")
    W.save(from_mask(pelt, {"f": BEAR_D, "F": lambda x, y: fur(x, y, BEAR, BEAR_D, 2)}, 2), "item/bear_pelt")
    fat = ["................",
           "................",
           "................",
           ".....wwwwww.....",
           "....wYYYYYYw....",
           "...wYyyyyyyYw...",
           "...wYyyyyyyYw...",
           "...wYyyyyyyYw...",
           "....wYYYYYYw....",
           ".....wwwwww.....",
           "................",
           "................",
           "................",
           "................",
           "................",
           "................"]
    W.save(from_mask(fat, {"w": (196, 186, 150), "Y": (238, 232, 200), "y": lit((250, 246, 224), (220, 210, 170))}, 3), "item/bear_fat")
    crate = ["................",
             "................",
             "..bbbbbbbbbbbb..",
             "..bPPPPPPPPPPb..",
             "..bPpPPPPPPpPb..",
             "..bPPpPPPPpPPb..",
             "..bPPPpPPpPPPb..",
             "..bbbbbiibbbbb..",
             "..bPPPpPPpPPPb..",
             "..bPPpPPPPpPPb..",
             "..bPpPPPPPPpPb..",
             "..bPPPPPPPPPPb..",
             "..bbbbbbbbbbbb..",
             "................",
             "................",
             "................"]
    W.save(from_mask(crate, {"b": WOOD_D, "P": lit(WOOD, WOOD_D), "p": (120, 84, 48), "i": (200, 160, 60)}, 4), "item/goods_crate")
    hat = ["................",
           "................",
           "................",
           ".....dddddd.....",
           "....dFFFFFFd....",
           "...dFFFFFFFFd...",
           "..FFFFFFFFFFFF..",
           "..dFFFFFFFFFFd..",
           "..FF.dFFFFd.FF..",
           "..FF........FF..",
           "..FF........FF..",
           "..FF........FF..",
           "...F........F...",
           "................",
           "................",
           "................"]
    W.save(from_mask(hat, {"d": WOLF_D, "F": lambda x, y: fur(x, y, WOLF, WOLF_D, 5)}, 5), "item/wolf_hat")
    coat = ["................",
            "...FF.....FF....",
            "..FFFFF.FFFFF...",
            ".FFFFFFFFFFFFF..",
            ".FFFFFFFFFFFFFF.",
            ".FFFFFFkFFFFFFF.",
            "FFFFF.FkF.FFFFFF",
            "FFFF.FFkFF.FFFFF",
            "FFFF.FFkFF.FFFFF",
            "FFFF.FFkFF.FFFFF",
            "FFFF.FFkFF.FFFFF",
            ".....FFkFF......",
            ".....FFkFF......",
            ".....FFFFFF.....",
            "................",
            "................"]
    W.save(from_mask(coat, {"F": lambda x, y: fur(x, y, BEAR, BEAR_D, 6), "k": (120, 96, 70)}, 6), "item/bear_coat")


def layers():
    base = W.layer1()
    hat = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    hat.paste(base.crop((0, 0, 32, 16)), (0, 0))
    for y in range(0, 16):
        for x in range(0, 32):
            if hat.getpixel((x, y))[3] > 0:
                hat.putpixel((x, y), fur(x, y, WOLF, WOLF_D, 7))
    for x in range(9, 15):          # лицо открыто
        for y in range(11, 16):
            if 8 <= x < 16:
                hat.putpixel((x, y), (0, 0, 0, 0))
    W.save(hat, "models/armor/wolfhat_layer_1")
    coat = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    coat.paste(base.crop((16, 16, 56, 32)), (16, 16))
    for y in range(16, 32):
        for x in range(16, 56):
            if coat.getpixel((x, y))[3] > 0:
                c = fur(x, y, BEAR, BEAR_D, 8)
                if x == 24 and 22 <= y < 32:
                    c = (120, 96, 70, 255)
                coat.putpixel((x, y), c)
    W.save(coat, "models/armor/bearcoat_layer_1")


def blocks():
    r = random.Random(7)
    counter = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            c = shade(WOOD, 0.85 + r.random() * 0.12)
            if y % 5 == 4:
                c = shade(WOOD_D, 0.9)
            if y < 2:
                c = shade((196, 150, 70), 1.0 if y == 0 else 0.8)
            counter.putpixel((x, y), c)
    arch.save(counter, "counter_side")
    top = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            top.putpixel((x, y), shade((120, 40, 34), 0.85 + r.random() * 0.1) if 2 <= x < 14 and 2 <= y < 14 else shade((196, 150, 70), 0.9))
    arch.save(top, "counter_top")
    keys = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            if 1 <= x < 15 and 1 <= y < 15:
                keys.putpixel((x, y), shade((90, 64, 40), 0.9 + 0.1 * ((x + y) % 2)))
    for x, y in ((4, 5), (8, 5), (12, 5), (4, 9), (8, 9), (12, 9)):
        keys.putpixel((x, y), (60, 60, 64, 255))
        keys.putpixel((x, y + 1), (220, 180, 80, 255))
        keys.putpixel((x, y + 2), (220, 180, 80, 255))
    arch.save(keys, "flat_keys")
    # лавка: прилавок + весы + мешок; банк: прилавок с решёткой кассы; мастерская: верстак с тисками
    def counter(name, extra):
        tx = {"side": T + "counter_side", "top": T + "counter_top", "brass": T + "brass_trim", "iron": T + "dark_iron",
              "wool": "minecraft:block/brown_wool", "bars": "minecraft:block/iron_bars", "planks": "minecraft:block/spruce_planks"}
        els = [E([0, 0, 0], [16, 12, 16], {"side": "#side", "up": "#top", "down": "#side"})] + extra
        model(name, tx, els)
        bs(name, {f"facing={f}": dict({"model": "frostcity:block/" + name}, **({"y": y} if y else {})) for f, y in ROT.items()})
        item(name)
    counter("city_shop", [E([2, 12, 9], [7, 13, 14], "#brass"), E([4, 13, 11], [5, 16, 12], "#brass"), E([1.5, 15.5, 11], [7.5, 16, 12], "#brass"),
                          E([9, 12, 8], [14, 17, 13], "#wool")])
    counter("bank_desk", [E([0, 12, 12], [16, 16, 13], "#bars"), E([0, 12, 12], [1, 16, 16], "#brass"), E([15, 12, 12], [16, 16, 16], "#brass"),
                          E([5, 12, 4], [11, 13, 8], "#brass")])
    counter("workshop", [E([1, 12, 1], [15, 13, 15], "#planks"), E([10, 13, 3], [14, 16, 7], "#iron"), E([2, 13, 9], [8, 14, 13], "#planks")])
    kt = {"keys": T + "flat_keys", "brass": T + "brass_trim"}
    model("flat_sign", kt, [E([3, 3, 14], [13, 13, 16], {"side": "#brass", "north": "#keys", "south": "#brass", "up": "#brass", "down": "#brass"})])
    bs("flat_sign", {f"facing={f}": dict({"model": "frostcity:block/flat_sign"}, **({"y": y} if y else {})) for f, y in ROT.items()})
    item("flat_sign")


NAMES = {"item.frostcity.wolf_pelt": ("Волчья шкура", "Wolf pelt"), "item.frostcity.bear_pelt": ("Медвежья шкура", "Bear pelt"),
         "item.frostcity.bear_fat": ("Медвежий жир", "Bear fat"), "item.frostcity.goods_crate": ("Ящик товаров", "Crate of goods"),
         "item.frostcity.wolf_hat": ("Волчья шапка", "Wolf-fur hat"), "item.frostcity.bear_coat": ("Медвежья шуба", "Bear fur coat"),
         "block.frostcity.city_shop": ("Городская лавка", "City shop"), "block.frostcity.bank_desk": ("Банк Предела", "Bank desk"),
         "block.frostcity.workshop": ("Мастерская", "Workshop"), "block.frostcity.flat_sign": ("Ключница квартиры", "Apartment key box")}


def data():
    R = os.path.join(D, "frostcity", "recipes")

    def rec(n, obj):
        wjson(os.path.join(R, n + ".json"), obj)

    rec("wolf_hat", {"type": "minecraft:crafting_shapeless", "ingredients": [{"item": "frostcity:ushanka"}, {"item": "frostcity:wolf_pelt"}, {"item": "frostcity:wolf_pelt"}], "result": {"item": "frostcity:wolf_hat"}})
    rec("bear_coat", {"type": "minecraft:crafting_shapeless", "ingredients": [{"item": "frostcity:tulup"}, {"item": "frostcity:bear_pelt"}, {"item": "frostcity:bear_pelt"}], "result": {"item": "frostcity:bear_coat"}})
    rec("frost_ointment_fat", {"type": "minecraft:crafting_shapeless", "ingredients": [{"item": "frostcity:bear_fat"}, {"item": "minecraft:bowl"}], "result": {"item": "frostcity:frost_ointment", "count": 3}})
    rec("workshop", {"type": "minecraft:crafting_shaped", "pattern": ["II", "PP", "PP"], "key": {"I": {"item": "minecraft:iron_ingot"}, "P": {"tag": "minecraft:planks"}}, "result": {"item": "frostcity:workshop"}})
    rec("flat_sign", {"type": "minecraft:crafting_shaped", "pattern": ["GKG"], "key": {"G": {"item": "minecraft:gold_nugget"}, "K": {"item": "minecraft:tripwire_hook"}}, "result": {"item": "frostcity:flat_sign"}})
    for n in ("workshop", "flat_sign"):
        wjson(os.path.join(D, "frostcity", "loot_tables", "blocks", n + ".json"),
              {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "frostcity:" + n}]}]})
    p = os.path.join(D, "minecraft", "tags", "blocks", "mineable", "axe.json")
    tag = json.load(open(p)) if os.path.exists(p) else {"replace": False, "values": []}
    for n in ("workshop",):
        if "frostcity:" + n not in tag["values"]:
            tag["values"].append("frostcity:" + n)
    wjson(p, tag)
    for lang, k in (("ru_ru", 0), ("en_us", 1)):
        p = os.path.join(A, "lang", lang + ".json")
        d = json.load(open(p, encoding="utf-8"))
        for n, t in NAMES.items():
            d[n] = t[k]
        wjson(p, d)
    for n in ("wolf_pelt", "bear_pelt", "bear_fat", "goods_crate", "wolf_hat", "bear_coat"):
        wjson(os.path.join(A, "models", "item", n + ".json"), {"parent": "minecraft:item/generated", "textures": {"layer0": "frostcity:item/" + n}})


if __name__ == "__main__":
    icons()
    layers()
    blocks()
    data()
    print("economy ok")
