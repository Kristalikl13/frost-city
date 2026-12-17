"""Находки разведчиков: текстуры, модели (не кубы — котёл, вентиль, жаровня, колокол, стойка с пробами), состояния блока.
python3 tools/relics.py"""
import json
import math
import os
import random

from PIL import Image

ROOT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "frostcity")
T = "frostcity:block/"


def save(img, name):
    p = os.path.join(ROOT, "textures", "block", name + ".png")
    os.makedirs(os.path.dirname(p), exist_ok=True)
    img.save(p)


def wjson(rel, obj):
    p = os.path.join(ROOT, rel)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, "w", encoding="utf-8") as f:
        json.dump(obj, f, ensure_ascii=False, indent=1)


def cl(v):
    return max(0, min(255, int(round(v))))


def sh(c, k):
    return tuple(cl(x * k) for x in c[:3]) + (c[3] if len(c) > 3 else 255,)


def noise_img(base, var, seed, alpha=255):
    r = random.Random(seed)
    im = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            k = 1 + (r.random() - 0.5) * var
            im.putpixel((x, y), sh(base, k)[:3] + (alpha,))
    return im


# ------------------------------------------------------------------ текстуры
def planks(seed, base=(92, 70, 48)):
    r = random.Random(seed)
    im = noise_img(base, 0.18, seed)
    for y in range(16):
        if y % 4 == 3:
            for x in range(16):
                im.putpixel((x, y), sh(base, 0.55))
    for i in range(6):   # сучки и потёртости
        x, y = r.randrange(16), r.randrange(16)
        if y % 4 != 3:
            im.putpixel((x, y), sh(base, 0.7))
    for y in range(16):
        for x in (0, 15):
            im.putpixel((x, y), (58, 54, 52, 255))       # железные уголки
    for x in range(16):
        for y in (0, 15):
            im.putpixel((x, y), (58, 54, 52, 255))
    for x, y in ((1, 1), (14, 1), (1, 14), (14, 14)):
        im.putpixel((x, y), (150, 140, 120, 255))
    return im


def crate_top():
    im = planks(3)
    for i in range(16):
        im.putpixel((i, i), (62, 50, 40, 255))           # диагональная планка
        if i < 15:
            im.putpixel((i + 1, i), (110, 86, 60, 255))
    return im


def leather():
    im = noise_img((104, 52, 34), 0.2, 5)
    for i in range(16):
        im.putpixel((i, 1), (70, 34, 22, 255)); im.putpixel((i, 14), (70, 34, 22, 255))
        im.putpixel((1, i), (70, 34, 22, 255)); im.putpixel((14, i), (70, 34, 22, 255))
    for y in range(5, 11):   # тиснёная шестерня города
        for x in range(5, 11):
            d = math.hypot(x - 7.5, y - 7.5)
            if 1.5 < d < 3.0:
                im.putpixel((x, y), (196, 150, 70, 255))
    return im


def pages():
    im = Image.new("RGBA", (16, 16), (226, 214, 184, 255))
    for y in range(16):
        for x in range(16):
            if y % 2 == 0:
                im.putpixel((x, y), (200, 188, 160, 255))
    return im


def ice():
    r = random.Random(9)
    im = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            k = 0.9 + r.random() * 0.15
            im.putpixel((x, y), (cl(170 * k), cl(214 * k), cl(240 * k), 150))
    for i in range(3):   # трещины
        x, y = r.randrange(16), r.randrange(16)
        for s in range(9):
            x = max(0, min(15, x + r.choice((-1, 0, 1))))
            y = max(0, min(15, y + 1))
            im.putpixel((x, y), (236, 248, 255, 220))
    for x in range(16):
        im.putpixel((x, 0), (230, 245, 255, 210))
    return im


def iron(seed=11, base=(70, 72, 76)):
    im = noise_img(base, 0.12, seed)
    for x in range(16):
        im.putpixel((x, 4), sh(base, 0.7)); im.putpixel((x, 11), sh(base, 0.7))
    for x in range(1, 16, 3):
        for y in (2, 13):
            im.putpixel((x, y), (150, 150, 154, 255))
    r = random.Random(seed)
    for i in range(10):   # ржавчина
        x, y = r.randrange(16), r.randrange(16)
        im.putpixel((x, y), (122, 72, 40, 255))
    return im


def red():
    im = noise_img((150, 36, 30), 0.15, 13)
    r = random.Random(13)
    for i in range(8):
        im.putpixel((r.randrange(16), r.randrange(16)), (80, 72, 70, 255))
    return im


def brass():
    im = noise_img((196, 152, 72), 0.12, 17)
    for x in range(16):
        im.putpixel((x, 0), (232, 196, 120, 255))
    return im


def gauge():
    im = Image.new("RGBA", (16, 16), (40, 32, 20, 255))
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5)
            if d < 7.5:
                im.putpixel((x, y), (196, 152, 72, 255) if d > 6 else (232, 224, 200, 255))
    for s in range(6):
        im.putpixel((8 + s // 2, 8 - s), (160, 30, 20, 255))
    return im


def firebox(lit):
    im = Image.new("RGBA", (16, 16), (34, 32, 32, 255))
    for y in range(2, 14):
        for x in range(2, 14):
            if x % 3 == 1:
                im.putpixel((x, y), (60, 58, 58, 255))
            elif lit:
                k = (y - 2) / 12
                im.putpixel((x, y), (255, cl(200 - 120 * k), cl(60 - 40 * k), 255))
            else:
                im.putpixel((x, y), (18, 16, 16, 255))
    return im


def coal():
    r = random.Random(21)
    im = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            v = r.random()
            im.putpixel((x, y), (30, 30, 32, 255) if v < 0.6 else (56, 54, 56, 255) if v < 0.9 else (90, 88, 92, 255))
    return im


def bronze():
    im = noise_img((150, 104, 50), 0.12, 23)
    r = random.Random(23)
    for i in range(14):   # патина
        im.putpixel((r.randrange(16), r.randrange(16)), (88, 140, 118, 255))
    return im


def post():
    im = noise_img((82, 60, 40), 0.16, 25)
    for y in range(16):
        im.putpixel((5, y), (60, 44, 30, 255)); im.putpixel((11, y), (60, 44, 30, 255))
    return im


def core():
    im = Image.new("RGBA", (16, 16))
    bands = [(34, 30, 28), (52, 46, 40), (24, 22, 22), (70, 58, 40), (30, 28, 26)]
    for y in range(16):
        c = bands[(y // 3) % len(bands)]
        for x in range(16):
            im.putpixel((x, y), sh(c, 0.9 + 0.2 * ((x * 7 + y) % 5) / 5))
    for y in range(16):
        im.putpixel((2, y), (210, 220, 230, 255))   # блик стеклянной трубки
    return im


def tag(n):
    im = Image.new("RGBA", (16, 16), (196, 152, 72, 255))
    for i in range(16):
        im.putpixel((i, 0), (120, 90, 40, 255)); im.putpixel((i, 15), (120, 90, 40, 255))
        im.putpixel((0, i), (120, 90, 40, 255)); im.putpixel((15, i), (120, 90, 40, 255))
    # точки-номер: 1, 2, 3
    xs = {0: [8], 1: [5, 11], 2: [4, 8, 12]}[n]
    for x in xs:
        for dx in (-1, 0):
            for dy in (6, 7, 8, 9):
                im.putpixel((x + dx, dy), (40, 26, 12, 255))
    return im


# ------------------------------------------------------------------ модели
def faces(tex, only=None, uv=None):
    out = {}
    for f in ("north", "south", "east", "west", "up", "down"):
        if only and f not in only:
            continue
        t = tex if isinstance(tex, str) else tex.get(f, tex.get("side"))
        if t is None:
            continue
        out[f] = {"texture": t}
    return out


def el(a, b, tex, rot=None, only=None, shade=True):
    e = {"from": a, "to": b, "faces": faces(tex, only)}
    if rot:
        e["rotation"] = rot
    if not shade:
        e["shade"] = False
    return e


def model(name, textures, elements, translucent=False, particle=None):
    m = {"parent": "minecraft:block/block", "textures": dict(textures, particle=particle or list(textures.values())[0]), "elements": elements}
    if translucent:
        m["render_type"] = "minecraft:translucent"
    else:
        m["render_type"] = "minecraft:cutout"
    wjson(f"models/block/{name}.json", m)


def crate_box(a, b):
    return el(a, b, {"side": "#crate", "up": "#top", "down": "#crate"})


def models():
    tx = {"crate": T + "relic_crate", "top": T + "relic_crate_top"}
    # журнал на ящике
    book = [el([4, 12, 3], [12, 14, 13], {"up": "#book", "down": "#book", "north": "#pages", "south": "#pages", "east": "#pages", "west": "#book"}),
            el([11.5, 12.4, 7], [12.6, 13.6, 9], "#brass")]
    model("relic_journal", dict(tx, book=T + "relic_book", pages=T + "relic_pages", brass=T + "relic_brass"), [crate_box([1, 0, 1], [15, 12, 15])] + book)
    model("relic_journal_done", tx, [crate_box([1, 0, 1], [15, 12, 15])])
    # вмёрзший ящик: внутри ящик, снаружи ледяная корка
    model("relic_cache", dict(tx, ice=T + "relic_ice"), [crate_box([2, 0, 2], [14, 12, 14]), el([0.5, 0, 0.5], [15.5, 15, 15.5], "#ice")], translucent=True)
    shards = [el([1, 0, 1], [4, 2, 3], "#ice"), el([12, 0, 11], [15, 3, 14], "#ice"), el([2, 0, 12], [4, 1.5, 15], "#ice")]
    model("relic_cache_done", dict(tx, ice=T + "relic_ice"),
          [crate_box([2, 0, 2], [14, 10, 14]),
           el([2, 10, 2], [14, 11.5, 14], {"side": "#crate", "up": "#top", "down": "#top"}, rot={"origin": [8, 10, 14], "axis": "x", "angle": 22.5})] + shards,
          translucent=True)
    # вентиль: труба, фланец, маховик, бирка с номером
    for n in range(3):
        for done in (False, True):
            wheel_rot = {"origin": [8, 9.5, 2], "axis": "z", "angle": 45} if done else None
            wheel = [el([4.5, 12.5, 1.5], [11.5, 13.5, 2.5], "#red", wheel_rot), el([4.5, 5.5, 1.5], [11.5, 6.5, 2.5], "#red", wheel_rot),
                     el([4.5, 6.5, 1.5], [5.5, 12.5, 2.5], "#red", wheel_rot), el([10.5, 6.5, 1.5], [11.5, 12.5, 2.5], "#red", wheel_rot),
                     el([7.5, 6.5, 1.5], [8.5, 12.5, 2.5], "#red", wheel_rot), el([5.5, 9, 1.5], [10.5, 10, 2.5], "#red", wheel_rot)]
            body = [el([6, 0, 6], [10, 16, 10], "#iron"), el([5, 7, 5], [11, 8, 11], "#iron"), el([5, 0, 5], [11, 1, 11], "#iron"),
                    el([7.5, 9, 2], [8.5, 10, 6], "#iron"), el([7.5, 9, 7.5], [8.5, 10, 6], "#iron"),
                    el([6.5, 2, 5.6], [9.5, 4.5, 6], {"north": "#tag", "side": "#brass"})]
            if not done:
                body.append(el([5.8, 10, 5.8], [10.2, 16, 10.2], "#ice"))
            model(f"relic_valve_{n}{'_done' if done else ''}", {"iron": T + "relic_iron", "red": T + "relic_red", "brass": T + "relic_brass",
                                                                  "tag": T + f"relic_tag_{n}", "ice": T + "relic_ice"}, body + wheel, translucent=not done)
    # паровой котёл: восьмигранный бак, купол, труба, топка, манометр
    for done in (False, True):
        els = [el([1, 0, 1], [15, 1, 15], "#iron"),
               el([3, 1, 2], [13, 13, 14], "#iron"), el([2, 1, 3], [14, 13, 13], "#iron"),
               el([4, 13, 4], [12, 14.5, 12], "#iron"), el([5.5, 14.5, 5.5], [10.5, 15.5, 10.5], "#brass"),
               el([6.5, 14.5, 9], [9.5, 24, 12], "#iron"), el([6, 23, 8.5], [10, 24.5, 12.5], "#iron"),
               el([5, 2, 1.4], [11, 7, 2], {"north": "#fire", "side": "#iron"}),
               el([9, 9, 1.4], [12, 12, 2], {"north": "#gauge", "side": "#brass"}),
               el([13.5, 9, 7], [16, 10.5, 9], "#iron")]
        model("relic_engine" + ("_done" if done else ""), {"iron": T + "relic_iron", "brass": T + "relic_brass", "gauge": T + "relic_gauge",
                                                           "fire": T + ("relic_firebox_lit" if done else "relic_firebox")}, els)
    # сигнальная жаровня
    for done in (False, True):
        els = [el([3, 0, 3], [4.5, 7, 4.5], "#iron"), el([11.5, 0, 3], [13, 7, 4.5], "#iron"), el([3, 0, 11.5], [4.5, 7, 13], "#iron"),
               el([11.5, 0, 11.5], [13, 7, 13], "#iron"),
               el([2, 6, 2], [14, 9, 14], {"side": "#iron", "up": "#coal", "down": "#iron"}),
               el([1.5, 8.5, 1.5], [14.5, 9.5, 2.5], "#iron"), el([1.5, 8.5, 13.5], [14.5, 9.5, 14.5], "#iron"),
               el([1.5, 8.5, 2.5], [2.5, 9.5, 13.5], "#iron"), el([13.5, 8.5, 2.5], [14.5, 9.5, 13.5], "#iron")]
        if done:
            for r in (45, -45):
                els.append({"from": [1, 9, 8], "to": [15, 23, 8], "rotation": {"origin": [8, 9, 8], "axis": "y", "angle": r}, "shade": False,
                            "faces": {"north": {"texture": "#flame"}, "south": {"texture": "#flame"}}})
        model("relic_beacon" + ("_done" if done else ""), {"iron": T + "relic_iron", "coal": T + "relic_coal", "flame": "minecraft:block/campfire_fire"}, els)
    # колокол на раме
    for done in (False, True):
        rot = {"origin": [8, 14, 8], "axis": "x", "angle": 22.5} if done else None
        els = [el([1, 0, 7], [3, 16, 9], "#post"), el([13, 0, 7], [15, 16, 9], "#post"), el([1, 14, 7], [15, 16, 9], "#post"),
               el([0, 0, 5], [4, 1, 11], "#post"), el([12, 0, 5], [16, 1, 11], "#post"),
               el([7.5, 12, 7.5], [8.5, 14, 8.5], "#iron", rot),
               el([5, 7, 5], [11, 12, 11], "#bronze", rot), el([6, 12, 6], [10, 13, 10], "#bronze", rot), el([4, 5.5, 4], [12, 7, 12], "#bronze", rot),
               el([7.5, 4.5, 7.5], [8.5, 5.5, 8.5], "#iron", rot)]
        model("relic_bell" + ("_done" if done else ""), {"post": T + "relic_post", "bronze": T + "relic_bronze", "iron": T + "relic_iron"}, els)
    # стойка с пробами керна
    for done in (False, True):
        els = [el([2, 0, 5], [14, 2, 11], "#post"), el([2, 2, 9.5], [14, 13, 11], "#post"), el([2, 11, 5], [14, 12.5, 11], "#post"),
               el([2, 2, 5], [3, 11, 6], "#post"), el([13, 2, 5], [14, 11, 6], "#post")]
        for i, x in enumerate((4, 7.5, 11)):
            if done and i == 1:
                continue
            els.append(el([x - 1, 2, 6.5], [x + 1, 11, 8.5], "#core"))
            els.append(el([x - 1.3, 10.5, 6.2], [x + 1.3, 11.5, 8.8], "#brass"))
        model("relic_sample" + ("_done" if done else ""), {"post": T + "relic_post", "core": T + "relic_core", "brass": T + "relic_brass"}, els)


def blockstate():
    rot = {"north": 0, "east": 90, "south": 180, "west": 270}
    v = {}
    for kind in ("journal", "cache", "valve", "engine", "beacon", "bell", "sample"):
        for done in ("false", "true"):
            for n in (0, 1, 2):
                for f, y in rot.items():
                    name = f"relic_{kind}" + (f"_{n}" if kind == "valve" else "") + ("_done" if done == "true" else "")
                    d = {"model": "frostcity:block/" + name}
                    if y:
                        d["y"] = y
                    v[f"done={done},facing={f},kind={kind},n={n}"] = d
    wjson("blockstates/relic.json", {"variants": v})
    wjson("models/item/relic.json", {"parent": "frostcity:block/relic_engine"})


if __name__ == "__main__":
    save(planks(1), "relic_crate")
    save(crate_top(), "relic_crate_top")
    save(leather(), "relic_book")
    save(pages(), "relic_pages")
    save(ice(), "relic_ice")
    save(iron(), "relic_iron")
    save(red(), "relic_red")
    save(brass(), "relic_brass")
    save(gauge(), "relic_gauge")
    save(firebox(False), "relic_firebox")
    save(firebox(True), "relic_firebox_lit")
    save(coal(), "relic_coal")
    save(bronze(), "relic_bronze")
    save(post(), "relic_post")
    save(core(), "relic_core")
    for n in range(3):
        save(tag(n), f"relic_tag_{n}")
    models()
    blockstate()
    print("relics ok")
