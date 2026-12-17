"""Архитектурные блоки Города Стужи: текстуры 16x16 с тщательным светом и тенью, объёмные модели, состояния, лут, теги.
python3 tools/arch.py"""
import json
import math
import os
import random

from PIL import Image

ROOT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources")
A = os.path.join(ROOT, "assets", "frostcity")
D = os.path.join(ROOT, "data")
T = "frostcity:block/"


def save(im, name):
    p = os.path.join(A, "textures", "block", name + ".png")
    os.makedirs(os.path.dirname(p), exist_ok=True)
    im.save(p)


def wjson(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(obj, f, ensure_ascii=False, indent=1)


def cl(v):
    return max(0, min(255, int(round(v))))


def sh(c, k):
    return (cl(c[0] * k), cl(c[1] * k), cl(c[2] * k), c[3] if len(c) > 3 else 255)


def mix(a, b, t):
    return tuple(cl(a[i] + (b[i] - a[i]) * t) for i in range(3)) + (255,)


def new(c=(0, 0, 0, 0)):
    return Image.new("RGBA", (16, 16), c)


# ================================================================== текстуры
def bricks(base, mortar, seed, soot=0.0, rows=4, frost_top=0):
    r = random.Random(seed)
    im = new()
    bh = 16 // rows
    for y in range(16):
        row = y // bh
        off = (bh * 2 if row % 2 else 0)
        for x in range(16):
            in_mortar = y % bh == bh - 1 or (x + off) % 8 == 7
            if in_mortar:
                c = sh(mortar, 0.9 + r.random() * 0.15)
            else:
                bi = ((x + off) // 8) * 7 + row * 3
                k = 0.82 + ((bi * 37) % 11) / 30 + r.random() * 0.08
                c = sh(base, k)
                if y % bh == 0:
                    c = sh(c, 1.12)       # верхняя грань кирпича светлее
                if (x + off) % 8 == 6:
                    c = sh(c, 0.85)
            # копоть — сверху вниз гуще
            s = soot * (0.4 + 0.6 * (1 - y / 16)) * (0.7 + 0.6 * r.random())
            c = mix(c, (24, 20, 20), min(0.85, s))
            im.putpixel((x, y), c)
    if frost_top:
        for x in range(16):
            h = frost_top + (1 if r.random() < 0.4 else 0) - (1 if r.random() < 0.2 else 0)
            for y in range(max(0, h)):
                im.putpixel((x, y), mix((214, 236, 250), (250, 254, 255), r.random() * 0.6))
            if h < 16:
                im.putpixel((x, h), (170, 200, 222, 255))
        for i in range(5):   # капли инея по кладке
            x, y = r.randrange(16), r.randrange(frost_top, 16)
            im.putpixel((x, y), (200, 226, 244, 255))
    return im


def iron_plate(seed, base=(78, 80, 86), rust=0.35):
    r = random.Random(seed)
    im = new()
    for y in range(16):
        for x in range(16):
            k = 0.92 + r.random() * 0.12 - (0.08 if x in (0, 15) or y in (0, 15) else 0)
            c = sh(base, k)
            if x == 7 or y == 7:
                c = sh(base, 0.62)            # стык листов
            if x == 8 or y == 8:
                c = sh(base, 1.15)
            im.putpixel((x, y), c)
    for (x, y) in ((2, 2), (5, 2), (10, 2), (13, 2), (2, 5), (13, 5), (2, 10), (13, 10), (2, 13), (5, 13), (10, 13), (13, 13)):
        im.putpixel((x, y), (168, 166, 160, 255))
        im.putpixel((x + 1, y + 1), sh(base, 0.55))
    for i in range(int(6 * rust * 3)):   # потёки ржавчины
        x, y = r.randrange(16), r.randrange(10)
        for d in range(r.randint(2, 6)):
            if y + d < 16:
                im.putpixel((x, y + d), mix(im.getpixel((x, y + d)), (132, 72, 38), 0.55 - d * 0.07))
    return im


def corrugated(seed, base=(118, 116, 110), top=False):
    r = random.Random(seed)
    im = new()
    prof = [1.18, 1.08, 0.92, 0.74, 0.82, 1.0]
    for y in range(16):
        for x in range(16):
            k = prof[(x if not top else y) % 6] * (0.95 + r.random() * 0.08)
            c = sh(base, k)
            im.putpixel((x, y), c)
    for i in range(14):
        x, y = r.randrange(16), r.randrange(16)
        im.putpixel((x, y), mix(im.getpixel((x, y)), (140, 76, 40), 0.6))
    if not top:
        for x in range(16):
            im.putpixel((x, 0), sh(base, 0.6))
    return im


def copper_pipe(seed):
    r = random.Random(seed)
    im = new()
    prof = [0.62, 0.8, 0.98, 1.12, 1.2, 1.14, 1.02, 0.88, 0.78, 0.7, 0.64, 0.6, 0.62, 0.7, 0.8, 0.66]
    for y in range(16):
        for x in range(16):
            c = sh((176, 104, 66), prof[y] * (0.95 + r.random() * 0.08))
            if r.random() < 0.08:
                c = mix(c, (88, 150, 128), 0.55)          # патина
            im.putpixel((x, y), c)
    return im


def brass(seed):
    r = random.Random(seed)
    im = new()
    for y in range(16):
        for x in range(16):
            k = 1.15 - y / 30 + r.random() * 0.08
            im.putpixel((x, y), sh((198, 152, 70), k))
    for x in range(16):
        im.putpixel((x, 0), (240, 210, 140, 255))
        im.putpixel((x, 15), (110, 78, 30, 255))
    return im


def soot_inside():
    r = random.Random(3)
    im = new()
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5) / 8
            im.putpixel((x, y), sh((34, 28, 26), 0.6 + d * 0.6 + r.random() * 0.1))
    return im


def window_glass():
    r = random.Random(5)
    im = new()
    for y in range(16):
        for x in range(16):
            t = y / 15
            c = mix((255, 214, 120), (232, 140, 52), t)
            c = mix(c, (255, 236, 170), max(0, 1 - math.hypot(x - 7.5, y - 6) / 7) * 0.5)
            im.putpixel((x, y), c)
    # силуэт занавески и цветок на подоконнике
    for y in range(2, 15):
        for x in (1, 2, 13, 14):
            im.putpixel((x, y), sh(im.getpixel((x, y)), 0.7 - (0.1 if y % 3 == 0 else 0)))
    for x, y in ((7, 13), (8, 13), (7, 12), (8, 11), (7, 10)):
        im.putpixel((x, y), (120, 70, 30, 255))
    # иней по углам стекла
    for (cx, cy) in ((0, 0), (15, 0), (0, 15), (15, 15)):
        for y in range(16):
            for x in range(16):
                d = math.hypot(x - cx, y - cy)
                if d < 4.5 + r.random() * 1.5:
                    im.putpixel((x, y), mix(im.getpixel((x, y)), (236, 246, 255), min(1, (5.5 - d) / 4)))
    return im


def window_frame():
    im = new()
    r = random.Random(6)
    for y in range(16):
        for x in range(16):
            im.putpixel((x, y), sh((54, 50, 50), 0.9 + r.random() * 0.2))
    for x in range(16):
        im.putpixel((x, 0), (90, 86, 84, 255))
    return im


def lamp_glass():
    im = new()
    for y in range(16):
        for x in range(16):
            d = abs(x - 7.5) / 8
            a = 120 + int(60 * d)
            im.putpixel((x, y), (255, cl(222 - 40 * d), cl(150 - 60 * d), a))
    for y in range(16):
        im.putpixel((0, y), (120, 92, 40, 255)); im.putpixel((15, y), (120, 92, 40, 255))
    return im


def flame():
    im = new()
    for y in range(16):
        for x in range(16):
            d = math.hypot((x - 7.5) / 4, (y - 10) / 7)
            if d < 1:
                im.putpixel((x, y), mix((255, 250, 210), (255, 150, 40), d))
    return im


def grate_glow():
    im = new()
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5) / 10
            im.putpixel((x, y), mix((255, 170, 70), (150, 50, 10), d))
    return im


def icicles():
    r = random.Random(8)
    im = new()
    x = 0
    while x < 16:
        w = r.choice((1, 2, 2, 3))
        L = r.randint(4, 15)
        for dx in range(w):
            if x + dx >= 16:
                break
            ll = L - abs(dx - w // 2) * 3
            for y in range(max(1, ll)):
                t = y / max(1, ll)
                a = cl(230 - 90 * t)
                c = mix((236, 248, 255), (150, 196, 230), t * 0.8 + (0.2 if dx == w - 1 else 0))
                im.putpixel((x + dx, y), c[:3] + (a,))
        x += w + r.choice((0, 1, 1, 2))
    for xx in range(16):
        im.putpixel((xx, 0), (240, 250, 255, 255))
    return im


def gear():
    im = new()
    for y in range(16):
        for x in range(16):
            ang = math.atan2(y - 7.5, x - 7.5)
            d = math.hypot(x - 7.5, y - 7.5)
            tooth = 7.6 if math.cos(ang * 8) > 0.25 else 6.2
            if 2 < d <= tooth:
                k = 1.15 - d / 20 + (0.1 if d > 5.6 and tooth < 7 else 0)
                c = sh((196, 150, 66), k)
                if 3.2 < d < 4.6 and int((ang + math.pi) / (math.pi / 3)) % 2 == 0:
                    continue                                       # окна между спицами
                if abs(d - 5.5) < 0.5:
                    c = sh(c, 0.75)
                im.putpixel((x, y), c)
            elif d <= 2:
                im.putpixel((x, y), (60, 44, 20, 255))
    return im


def stone_trim():
    r = random.Random(9)
    im = new()
    for y in range(16):
        for x in range(16):
            k = 0.92 + r.random() * 0.12 + (0.12 if y in (0, 1) else 0) - (0.2 if y in (7, 8) else 0)
            im.putpixel((x, y), sh((150, 148, 144), k))
    for x in range(16):
        im.putpixel((x, 11), (198, 152, 70, 255)); im.putpixel((x, 12), (140, 100, 40, 255))
    return im


def textures():
    save(bricks((138, 66, 48), (58, 52, 50), 1, soot=0.55), "soot_bricks")
    save(bricks((150, 72, 52), (70, 64, 62), 2, soot=0.1, frost_top=4), "frost_bricks")
    save(bricks((168, 196, 214), (220, 236, 248), 3, soot=0.0, rows=4), "frost_bricks_top")
    save(bricks((126, 60, 44), (52, 46, 44), 4, soot=0.45, rows=8), "chimney_brick")
    save(bricks((132, 62, 46), (54, 48, 46), 5, soot=0.35, rows=8), "stack_brick")
    save(soot_inside(), "soot_inside")
    save(iron_plate(10), "riveted_plate")
    save(iron_plate(11, (60, 62, 66), 0.2), "dark_iron")
    save(corrugated(12), "corrugated_iron")
    save(corrugated(13, top=True), "corrugated_iron_top")
    save(copper_pipe(14), "steam_pipe")
    save(brass(15), "brass_trim")
    save(window_glass(), "warm_window_glass")
    save(window_frame(), "window_frame")
    save(lamp_glass(), "lamp_glass")
    save(flame(), "lamp_flame")
    save(grate_glow(), "vent_glow")
    save(icicles(), "icicles")
    save(gear(), "gear_ornament")
    save(stone_trim(), "cornice")


# ================================================================== модели
def F(tex, faces=("north", "south", "east", "west", "up", "down"), light=False):
    out = {}
    for f in faces:
        t = tex if isinstance(tex, str) else tex.get(f, tex.get("side"))
        if t is None:
            continue
        out[f] = {"texture": t}
        if light:
            out[f]["forge_data"] = {"block_light": 15, "sky_light": 15}
    return out


def E(a, b, tex, rot=None, faces=("north", "south", "east", "west", "up", "down"), light=False, shade=True):
    e = {"from": a, "to": b, "faces": F(tex, faces, light)}
    if rot:
        e["rotation"] = dict(rot, rescale=False)
    if not shade:
        e["shade"] = False
    return e


def octagon(r, y0, y1, tex, cx=8, cz=8, top=None):
    t = {"side": tex, "up": top or tex, "down": top or tex}
    a = E([cx - r, y0, cz - r], [cx + r, y1, cz + r], t)
    b = E([cx - r, y0, cz - r], [cx + r, y1, cz + r], t, rot={"origin": [cx, 8, cz], "axis": "y", "angle": 45})
    return [a, b]


def model(name, tex, els, render="cutout", ao=True, parent="minecraft:block/block"):
    m = {"parent": parent, "textures": dict(tex), "elements": els, "render_type": "minecraft:" + render}
    if "particle" not in m["textures"]:
        m["textures"]["particle"] = list(tex.values())[0]
    if not ao:
        m["ambientocclusion"] = False
    wjson(os.path.join(A, "models", "block", name + ".json"), m)


def simple(name, parent, **tex):
    wjson(os.path.join(A, "models", "block", name + ".json"), {"parent": parent, "textures": tex})


def bs(name, variants=None, multipart=None):
    o = {"variants": variants} if variants is not None else {"multipart": multipart}
    wjson(os.path.join(A, "blockstates", name + ".json"), o)


def item(name, model=None):
    wjson(os.path.join(A, "models", "item", name + ".json"), {"parent": model or "frostcity:block/" + name})


ROT = {"north": 0, "east": 90, "south": 180, "west": 270}


def models():
    # --- круглый дымоход
    ch = {"brick": T + "chimney_brick", "iron": T + "dark_iron", "soot": T + "soot_inside"}
    mid = octagon(5, 0, 16, "#brick") + octagon(5.6, 0, 1.5, "#iron")
    model("chimney", ch, mid)
    top = octagon(5, 0, 12, "#brick") + octagon(5.6, 0, 1.5, "#iron") + octagon(6.4, 12, 14.5, "#iron", top="#soot") + octagon(5.4, 14.5, 15.2, "#brick", top="#soot")
    model("chimney_top", ch, top)
    bs("chimney", {"top=false": {"model": "frostcity:block/chimney"}, "top=true": {"model": "frostcity:block/chimney_top"}})
    item("chimney", "frostcity:block/chimney_top")
    # --- заводская труба (3 блока шириной, круглая)
    st = {"brick": T + "stack_brick", "iron": T + "dark_iron", "soot": T + "soot_inside"}
    mid = octagon(17, 0, 16, "#brick") + octagon(17.6, 0, 1.2, "#iron")
    model("smokestack", st, mid, ao=False)
    top = octagon(17, 0, 10, "#brick") + octagon(17.6, 0, 1.2, "#iron") + octagon(19, 10, 14, "#iron", top="#soot") + octagon(18.2, 14, 16, "#brick", top="#soot")
    model("smokestack_top", st, top, ao=False)
    bs("smokestack", {"top=false": {"model": "frostcity:block/smokestack"}, "top=true": {"model": "frostcity:block/smokestack_top"}})
    item("smokestack", "frostcity:block/smokestack_top")
    # --- паропровод: ядро с фланцем + отводы
    pt = {"pipe": T + "steam_pipe", "brass": T + "brass_trim"}
    model("steam_pipe_core", pt, [E([5, 5, 5], [11, 11, 11], "#pipe"), E([4.5, 4.5, 4.5], [11.5, 11.5, 11.5], "#brass", faces=("up", "down")) if False else E([5.5, 5.5, 5.5], [10.5, 10.5, 10.5], "#pipe")])
    arms = {
        "north": ([5.5, 5.5, 0], [10.5, 10.5, 5], [4.6, 4.6, 0], [11.4, 11.4, 1]),
        "south": ([5.5, 5.5, 11], [10.5, 10.5, 16], [4.6, 4.6, 15], [11.4, 11.4, 16]),
        "west": ([0, 5.5, 5.5], [5, 10.5, 10.5], [0, 4.6, 4.6], [1, 11.4, 11.4]),
        "east": ([11, 5.5, 5.5], [16, 10.5, 10.5], [15, 4.6, 4.6], [16, 11.4, 11.4]),
        "down": ([5.5, 0, 5.5], [10.5, 5, 10.5], [4.6, 0, 4.6], [11.4, 1, 11.4]),
        "up": ([5.5, 11, 5.5], [10.5, 16, 10.5], [4.6, 15, 4.6], [11.4, 16, 11.4])}
    mp = [{"apply": {"model": "frostcity:block/steam_pipe_core"}}]
    for d, (a, b, fa, fb) in arms.items():
        model("steam_pipe_" + d, pt, [E(a, b, "#pipe"), E(fa, fb, "#brass")])
        mp.append({"when": {d: "true"}, "apply": {"model": "frostcity:block/steam_pipe_" + d}})
    bs("steam_pipe", multipart=mp)
    model("steam_pipe_item", pt, [E([5, 5, 0], [11, 11, 16], "#pipe"), E([4.6, 4.6, 0], [11.4, 11.4, 1], "#brass"), E([4.6, 4.6, 15], [11.4, 11.4, 16], "#brass")])
    item("steam_pipe", "frostcity:block/steam_pipe_item")
    # --- котёл-цистерна на опорах (ось вдоль facing)
    bt = {"plate": T + "riveted_plate", "brass": T + "brass_trim", "iron": T + "dark_iron"}
    els = [E([2, 3, 0], [14, 15, 16], "#plate"), E([2, 3, 0], [14, 15, 16], "#plate", rot={"origin": [8, 9, 8], "axis": "z", "angle": 45}),
           E([1.6, 2.6, 2], [14.4, 15.4, 3.5], "#brass"), E([1.6, 2.6, 2], [14.4, 15.4, 3.5], "#brass", rot={"origin": [8, 9, 8], "axis": "z", "angle": 45}),
           E([1.6, 2.6, 12.5], [14.4, 15.4, 14], "#brass"), E([1.6, 2.6, 12.5], [14.4, 15.4, 14], "#brass", rot={"origin": [8, 9, 8], "axis": "z", "angle": 45}),
           E([3, 0, 3], [5, 4, 13], "#iron"), E([11, 0, 3], [13, 4, 13], "#iron"),
           E([7, 15, 7], [9, 17.5, 9], "#brass"), E([6.5, 17.5, 6.5], [9.5, 18.5, 9.5], "#iron")]
    model("boiler_tank", bt, els, ao=False)
    bs("boiler_tank", {f"facing={f}": dict({"model": "frostcity:block/boiler_tank"}, **({"y": y} if y else {})) for f, y in ROT.items()})
    item("boiler_tank")
    # --- тёплое окно: светящееся стекло + рама с переплётом и подоконником
    wt = {"glass": T + "warm_window_glass", "frame": T + "window_frame"}
    els = [E([1, 1, 7.7], [15, 15, 8.3], "#glass", faces=("north", "south"), light=True, shade=False),
           E([0, 0, 6.5], [16, 1.5, 9.5], "#frame"), E([0, 14.5, 6.5], [16, 16, 9.5], "#frame"),
           E([0, 1.5, 6.5], [1.5, 14.5, 9.5], "#frame"), E([14.5, 1.5, 6.5], [16, 14.5, 9.5], "#frame"),
           E([7.4, 1.5, 7.2], [8.6, 14.5, 8.8], "#frame"), E([1.5, 7.4, 7.2], [14.5, 8.6, 8.8], "#frame"),
           E([-0.5, 0, 5], [16.5, 1, 11], "#frame")]
    model("warm_window", wt, els)
    bs("warm_window", {f"facing={f}": dict({"model": "frostcity:block/warm_window"}, **({"y": y} if y else {})) for f, y in ROT.items()})
    item("warm_window")
    # --- газовый фонарь
    lt = {"glass": T + "lamp_glass", "brass": T + "brass_trim", "iron": T + "dark_iron", "flame": T + "lamp_flame"}
    els = [E([5, 0, 5], [11, 1, 11], "#iron"), E([4.5, 1, 4.5], [11.5, 9, 11.5], "#glass", faces=("north", "south", "east", "west"), light=True, shade=False),
           E([7, 1.5, 7], [9, 6.5, 9], "#flame", light=True, shade=False)]
    for x, z in ((4, 4), (11, 4), (4, 11), (11, 11)):
        els.append(E([x, 1, z], [x + 1, 9, z + 1], "#brass"))
    els += [E([3.5, 9, 3.5], [12.5, 10.5, 12.5], "#iron"), E([5, 10.5, 5], [11, 12, 11], "#iron"), E([6.5, 12, 6.5], [9.5, 13.5, 9.5], "#brass"),
            E([7.5, 13.5, 7.5], [8.5, 15.5, 8.5], "#brass")]
    model("gas_lamp", lt, els, render="translucent")
    bs("gas_lamp", {"": {"model": "frostcity:block/gas_lamp"}})
    item("gas_lamp")
    # --- столб фонаря
    pt2 = {"iron": T + "dark_iron", "brass": T + "brass_trim"}
    model("lamp_post", pt2, [E([6.5, 0, 6.5], [9.5, 16, 9.5], "#iron"), E([6, 12, 6], [10, 13, 10], "#brass")])
    model("lamp_post_base", pt2, [E([6.5, 0, 6.5], [9.5, 16, 9.5], "#iron"), E([4.5, 0, 4.5], [11.5, 2, 11.5], "#iron"), E([5.5, 2, 5.5], [10.5, 4, 10.5], "#iron"),
                                  E([5.2, 4, 5.2], [10.8, 4.6, 10.8], "#brass"), E([6, 12, 6], [10, 13, 10], "#brass")])
    bs("lamp_post", {"base=false": {"model": "frostcity:block/lamp_post"}, "base=true": {"model": "frostcity:block/lamp_post_base"}})
    item("lamp_post", "frostcity:block/lamp_post_base")
    # --- решётка тепловода
    vt = {"glow": T + "vent_glow", "iron": T + "dark_iron"}
    els = [E([0, 0.05, 0], [16, 0.05, 16], "#glow", faces=("up",), light=True, shade=False),
           E([0, 0, 0], [16, 2, 1.5], "#iron"), E([0, 0, 14.5], [16, 2, 16], "#iron"), E([0, 0, 1.5], [1.5, 2, 14.5], "#iron"), E([14.5, 0, 1.5], [16, 2, 14.5], "#iron")]
    for k in range(4):
        z = 3.5 + k * 3
        els.append(E([1.5, 0.5, z], [14.5, 2, z + 1.2], "#iron"))
    model("heat_vent", vt, els)
    bs("heat_vent", {"": {"model": "frostcity:block/heat_vent"}})
    item("heat_vent")
    # --- сосульки (крест)
    it = {"ice": T + "icicles"}
    els = [{"from": [0.8, 0, 8], "to": [15.2, 16, 8], "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": 45, "rescale": True}, "shade": False,
            "faces": {"north": {"texture": "#ice"}, "south": {"texture": "#ice"}}},
           {"from": [8, 0, 0.8], "to": [8, 16, 15.2], "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": 45, "rescale": True}, "shade": False,
            "faces": {"east": {"texture": "#ice"}, "west": {"texture": "#ice"}}}]
    model("icicles", it, els, render="translucent", ao=False)
    bs("icicles", {"": {"model": "frostcity:block/icicles"}})
    wjson(os.path.join(A, "models", "item", "icicles.json"), {"parent": "minecraft:item/generated", "textures": {"layer0": T + "icicles"}})
    # --- шестерня на стене
    gt = {"gear": T + "gear_ornament", "brass": T + "brass_trim", "iron": T + "dark_iron"}
    els = [E([0, 0, 15], [16, 16, 15.8], "#gear", faces=("north", "south")), E([6.5, 6.5, 13.5], [9.5, 9.5, 15], "#iron"), E([7, 7, 13], [9, 9, 13.5], "#brass")]
    model("gear_ornament", gt, els)
    bs("gear_ornament", {f"facing={f}": dict({"model": "frostcity:block/gear_ornament"}, **({"y": y} if y else {})) for f, y in ROT.items()})
    item("gear_ornament")
    # --- карниз
    ct = {"trim": T + "cornice"}
    els = [E([0, 8, 8], [16, 10, 16], "#trim"), E([0, 10, 6], [16, 13, 16], "#trim"), E([0, 13, 4], [16, 16, 16], "#trim")]
    model("cornice", ct, els)
    bs("cornice", {f"facing={f}": dict({"model": "frostcity:block/cornice"}, **({"y": y} if y else {})) for f, y in ROT.items()})
    item("cornice")
    # --- полные блоки, ступени, плиты
    simple("soot_bricks", "minecraft:block/cube_all", all=T + "soot_bricks")
    simple("frost_bricks", "minecraft:block/cube_bottom_top", side=T + "frost_bricks", top=T + "frost_bricks_top", bottom=T + "soot_bricks")
    simple("riveted_plate", "minecraft:block/cube_all", all=T + "riveted_plate")
    simple("corrugated_iron", "minecraft:block/cube_bottom_top", side=T + "corrugated_iron", top=T + "corrugated_iron_top", bottom=T + "corrugated_iron_top")
    for n in ("soot_bricks", "frost_bricks", "riveted_plate", "corrugated_iron"):
        bs(n, {"": {"model": "frostcity:block/" + n}})
        item(n)
    stairs("corrugated_stairs", T + "corrugated_iron_top", T + "corrugated_iron")
    stairs("soot_brick_stairs", T + "soot_bricks", T + "soot_bricks")
    simple("corrugated_slab", "minecraft:block/slab", bottom=T + "corrugated_iron_top", top=T + "corrugated_iron_top", side=T + "corrugated_iron")
    simple("corrugated_slab_top", "minecraft:block/slab_top", bottom=T + "corrugated_iron_top", top=T + "corrugated_iron_top", side=T + "corrugated_iron")
    bs("corrugated_slab", {"type=bottom": {"model": "frostcity:block/corrugated_slab"}, "type=top": {"model": "frostcity:block/corrugated_slab_top"},
                           "type=double": {"model": "frostcity:block/corrugated_iron"}})
    item("corrugated_slab")


def stairs(name, top, side):
    for suf, parent in (("", "stairs"), ("_inner", "inner_stairs"), ("_outer", "outer_stairs")):
        simple(name + suf, "minecraft:block/" + parent, bottom=top, top=top, side=side)
    v = {}
    yrot = {"east": 0, "south": 90, "west": 180, "north": 270}
    for f, y0 in yrot.items():
        for half in ("bottom", "top"):
            for shape in ("straight", "inner_left", "inner_right", "outer_left", "outer_right"):
                m = name + ("_inner" if shape.startswith("inner") else "_outer" if shape.startswith("outer") else "")
                y = y0
                if shape in ("inner_left", "outer_left"):
                    y = (y0 + 270) % 360
                x = 0
                if half == "top":
                    x = 180
                    if shape in ("inner_left", "outer_left"):
                        y = (y + 90) % 360
                    elif shape in ("inner_right", "outer_right"):
                        y = (y + 90) % 360
                d = {"model": "frostcity:block/" + m, "uvlock": True}
                if x:
                    d["x"] = x
                if y:
                    d["y"] = y
                v[f"facing={f},half={half},shape={shape}"] = d
    bs(name, v)
    item(name)


ALL = ["chimney", "smokestack", "steam_pipe", "boiler_tank", "warm_window", "gas_lamp", "lamp_post", "heat_vent", "icicles", "gear_ornament",
       "cornice", "soot_bricks", "frost_bricks", "riveted_plate", "corrugated_iron", "corrugated_stairs", "corrugated_slab", "soot_brick_stairs"]
RU = {"chimney": "Круглый дымоход", "smokestack": "Заводская труба", "steam_pipe": "Паропровод", "boiler_tank": "Котёл-цистерна", "warm_window": "Тёплое окно",
      "gas_lamp": "Газовый фонарь", "lamp_post": "Столб фонаря", "heat_vent": "Решётка тепловода", "icicles": "Сосульки", "gear_ornament": "Шестерня",
      "cornice": "Карниз", "soot_bricks": "Закопчённый кирпич", "frost_bricks": "Кирпич в инее", "riveted_plate": "Клёпаный лист",
      "corrugated_iron": "Профнастил", "corrugated_stairs": "Ступени из профнастила", "corrugated_slab": "Плита из профнастила", "soot_brick_stairs": "Ступени из закопчённого кирпича"}
EN = {"chimney": "Round Chimney", "smokestack": "Smokestack", "steam_pipe": "Steam Pipe", "boiler_tank": "Boiler Tank", "warm_window": "Warm Window",
      "gas_lamp": "Gas Lamp", "lamp_post": "Lamp Post", "heat_vent": "Heat Vent", "icicles": "Icicles", "gear_ornament": "Gear Ornament",
      "cornice": "Cornice", "soot_bricks": "Sooty Bricks", "frost_bricks": "Frosted Bricks", "riveted_plate": "Riveted Plate",
      "corrugated_iron": "Corrugated Iron", "corrugated_stairs": "Corrugated Iron Stairs", "corrugated_slab": "Corrugated Iron Slab", "soot_brick_stairs": "Sooty Brick Stairs"}


def data():
    for n in ALL:
        if n == "corrugated_slab":
            pool = {"rolls": 1, "entries": [{"type": "minecraft:item", "name": "frostcity:" + n, "functions": [
                {"function": "minecraft:set_count", "count": 2, "conditions": [{"condition": "minecraft:block_state_property", "block": "frostcity:" + n, "properties": {"type": "double"}}]},
                {"function": "minecraft:explosion_decay"}]}]}
        elif n == "icicles":
            pool = {"rolls": 1, "entries": [{"type": "minecraft:item", "name": "frostcity:" + n}], "conditions": [{"condition": "minecraft:match_tool", "predicate": {"enchantments": [{"enchantment": "minecraft:silk_touch", "levels": {"min": 1}}]}}]}
        else:
            pool = {"rolls": 1, "entries": [{"type": "minecraft:item", "name": "frostcity:" + n}], "conditions": [{"condition": "minecraft:survives_explosion"}]}
        wjson(os.path.join(D, "frostcity", "loot_tables", "blocks", n + ".json"), {"type": "minecraft:block", "pools": [pool]})
    wjson(os.path.join(D, "minecraft", "tags", "blocks", "mineable", "pickaxe.json"),
          {"replace": False, "values": ["frostcity:" + n for n in ALL if n != "icicles"] + ["frostcity:depot", "frostcity:desk"] * 0})
    wjson(os.path.join(D, "minecraft", "tags", "blocks", "stairs.json"), {"replace": False, "values": ["frostcity:corrugated_stairs", "frostcity:soot_brick_stairs"]})
    wjson(os.path.join(D, "minecraft", "tags", "blocks", "slabs.json"), {"replace": False, "values": ["frostcity:corrugated_slab"]})
    # рецепты: камнерез и верстак
    R = os.path.join(D, "frostcity", "recipes")

    def shaped(n, pat, key, count=1):
        wjson(os.path.join(R, n + ".json"), {"type": "minecraft:crafting_shaped", "pattern": pat,
                                            "key": {k: ({"tag": v[1:]} if v.startswith("#") else {"item": v}) for k, v in key.items()},
                                            "result": {"item": "frostcity:" + n, "count": count}})

    shaped("chimney", ["B B", "B B", "B B"], {"B": "minecraft:brick"}, 3)
    shaped("smokestack", ["BBB", "B B", "BBB"], {"B": "minecraft:bricks"}, 2)
    shaped("steam_pipe", ["CCC"], {"C": "minecraft:copper_ingot"}, 6)
    shaped("boiler_tank", ["III", "I I", "III"], {"I": "minecraft:iron_ingot"}, 1)
    shaped("warm_window", ["III", "IGI", "III"], {"I": "minecraft:iron_nugget", "G": "minecraft:glass_pane"}, 2)
    shaped("gas_lamp", [" G ", "GTG", " I "], {"G": "minecraft:glass_pane", "T": "minecraft:torch", "I": "minecraft:iron_ingot"}, 1)
    shaped("lamp_post", ["I", "I", "I"], {"I": "minecraft:iron_ingot"}, 4)
    shaped("heat_vent", ["IBI"], {"I": "minecraft:iron_bars", "B": "minecraft:blaze_powder"}, 2)
    shaped("gear_ornament", [" G ", "GIG", " G "], {"G": "minecraft:gold_nugget", "I": "minecraft:iron_ingot"}, 2)
    shaped("cornice", ["SSS", " S "], {"S": "minecraft:stone_bricks"}, 4)
    shaped("soot_bricks", ["BB", "BC"], {"B": "minecraft:bricks", "C": "minecraft:charcoal"}, 3)
    shaped("frost_bricks", ["SSS", "SBS", "SSS"], {"S": "minecraft:snowball", "B": "minecraft:bricks"}, 1)
    shaped("riveted_plate", ["II", "II"], {"I": "minecraft:iron_ingot"}, 4)
    shaped("corrugated_iron", ["I I", "III"], {"I": "minecraft:iron_ingot"}, 6)
    shaped("corrugated_stairs", ["C  ", "CC ", "CCC"], {"C": "frostcity:corrugated_iron"}, 4)
    shaped("corrugated_slab", ["CCC"], {"C": "frostcity:corrugated_iron"}, 6)
    shaped("soot_brick_stairs", ["C  ", "CC ", "CCC"], {"C": "frostcity:soot_bricks"}, 4)
    # имена
    for lang, names in (("ru_ru", RU), ("en_us", EN)):
        p = os.path.join(A, "lang", lang + ".json")
        d = json.load(open(p, encoding="utf-8"))
        for n, t in names.items():
            d["block.frostcity." + n] = t
        wjson(p, d)


if __name__ == "__main__":
    textures()
    models()
    data()
    print("arch ok")
