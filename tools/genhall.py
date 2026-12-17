"""Машинный зал генератора: пульт, вентиль (целый и сорванный), топочный люк, паровой гудок, угольный транспортёр
и манометр износа для панели. Текстуры 16x16 со светом и тенью, объёмные модели, состояния, лут, имена.
python3 tools/genhall.py"""
import json
import math
import os
import random

import cairocffi as cairo
from PIL import Image

import arch
from arch import A, D, T, E, F, cl, sh, mix, new, save, wjson, model, bs, item, ROT

BRASS = (196, 150, 70)
IRON = (70, 72, 78)


def px(im, x, y, c):
    if 0 <= x < 16 and 0 <= y < 16:
        im.putpixel((x, y), c)


# ================================================================== текстуры
def gauge_face(seed):
    """Маленький манометр: латунный обод, кремовый циферблат, деления, красная зона, стрелка."""
    im = new()
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5)
            if d < 5.6:
                c = mix((238, 228, 200), (214, 200, 168), d / 6)
                a = math.degrees(math.atan2(y - 7.5, x - 7.5))
                if 4.2 < d < 5.4 and (-45 < a < 20):
                    c = (186, 52, 40, 255)          # красная зона
                im.putpixel((x, y), c)
            elif d < 7.6:
                k = 0.75 + 0.45 * max(0, -(x - 7.5 + y - 7.5) / 10)
                im.putpixel((x, y), sh(BRASS + (255,), k))
    for a in range(135, 406, 34):
        r = math.radians(a)
        px(im, round(7.5 + math.cos(r) * 4.6), round(7.5 + math.sin(r) * 4.6), (60, 48, 36, 255))
    r = math.radians(135 + 270 * (0.35 + 0.3 * (seed % 3) / 2))
    for s in range(0, 5):
        px(im, round(7.5 + math.cos(r) * s), round(7.5 + math.sin(r) * s), (150, 20, 14, 255))
    px(im, 7, 7, (40, 30, 20, 255)); px(im, 8, 8, (40, 30, 20, 255))
    px(im, 5, 4, (255, 255, 250, 255)); px(im, 4, 5, (250, 248, 240, 255))   # блик стекла
    return im


def valve_wheel(broken=False):
    """Красный штурвал вентиля: обод, 4 спицы, ступица. Сорванный — со сколами и ржавчиной."""
    im = new()
    red = (170, 38, 30, 255)
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5)
            a = math.atan2(y - 7.5, x - 7.5)
            on = 5.6 < d < 7.4 or d < 2.2
            on = on or (d < 6 and (abs(x - 7.5) < 1 or abs(y - 7.5) < 1))
            if not on:
                continue
            k = 0.7 + 0.5 * max(0, -(x - 7.5 + y - 7.5) / 12) + (0.2 if 6.6 < d < 7.0 else 0)
            c = sh(red, k)
            if d < 1.2:
                c = sh(BRASS + (255,), 1.1)
            if broken and random.Random(x * 31 + y).random() < 0.35:
                c = mix(c, (120, 72, 40), 0.7)
            im.putpixel((x, y), c)
    if broken:
        for x, y in ((13, 6), (14, 7), (13, 8), (14, 9)):
            im.putpixel((x, y), (0, 0, 0, 0))
    return im


def stoker_front():
    """Дверца топки: клёпаная рама, жаропрочная дверца с щелями, ручка-засов."""
    r = random.Random(41)
    im = new()
    for y in range(16):
        for x in range(16):
            frame = x < 2 or x > 13 or y < 2 or y > 13
            c = sh(IRON + (255,), 0.85 + r.random() * 0.1)
            if frame:
                c = sh((52, 50, 54, 255), 0.9 + (0.25 if y < 1 or x < 1 else 0) - (0.2 if y > 14 or x > 14 else 0))
            else:
                c = sh((88, 84, 82, 255), 0.85 + 0.25 * (1 - y / 16) + r.random() * 0.06)
                c = mix(c, (40, 30, 26), max(0, (y - 9) / 10) * 0.5)     # копоть снизу
            im.putpixel((x, y), c)
    for x, y in ((1, 1), (14, 1), (1, 14), (14, 14), (8, 1), (8, 14)):
        im.putpixel((x, y), (150, 146, 140, 255))
    for y in (5, 7, 9):        # щели
        for x in range(4, 12):
            im.putpixel((x, y), (20, 12, 10, 255))
    for y in range(11, 13):    # засов
        for x in range(9, 14):
            im.putpixel((x, y), sh(BRASS + (255,), 1.0 if y == 11 else 0.7))
    return im


def stoker_glow():
    im = new()
    for y in (5, 7, 9):
        for x in range(4, 12):
            t = abs(x - 7.5) / 4
            im.putpixel((x, y), (255, cl(200 - 90 * t), cl(70 - 50 * t), 255))
    return im


def belt_frames(n=8):
    """Лента транспортёра: резина с поперечными планками и куски угля; кадры сдвигаются на 2 пикселя."""
    r = random.Random(5)
    base = Image.new("RGBA", (16, 16))
    lumps = {(r.randrange(3, 13), r.randrange(16)) for _ in range(9)}
    for y in range(16):
        for x in range(16):
            c = sh((46, 44, 44, 255), 0.85 + r.random() * 0.15)
            if y % 8 == 0:
                c = (78, 76, 72, 255)
            if y % 8 == 1:
                c = (30, 28, 28, 255)
            if x < 2 or x > 13:
                c = sh((96, 92, 86, 255), 0.9 if x in (0, 15) else 1.05)
            base.putpixel((x, y), c)
    for x, y in lumps:
        for dx, dy, k in ((0, 0, 1.0), (1, 0, 0.8), (0, 1, 0.6), (1, 1, 0.45)):
            base.putpixel(((x + dx) % 16, (y + dy) % 16), sh((52, 52, 58, 255), k) if (dx, dy) != (0, 0) else (110, 112, 122, 255))
    strip = Image.new("RGBA", (16, 16 * n))
    for i in range(n):
        f = Image.new("RGBA", (16, 16))
        s = (i * 16 // n)
        for y in range(16):
            for x in range(16):
                f.putpixel((x, y), base.getpixel((x, (y + s) % 16)))
        strip.paste(f, (0, i * 16))
    return strip


def brass_tube():
    im = new()
    for y in range(16):
        for x in range(16):
            k = 0.62 + 0.7 * math.sin(math.pi * (x + 0.5) / 16) ** 1.5
            if x in (5, 6):
                k += 0.25
            c = sh(BRASS + (255,), k)
            if y in (0, 7, 15):
                c = sh(c, 0.75)
            im.putpixel((x, y), c)
    return im


def gauge_gui():
    """Большой манометр износа для панели генератора (128x128, сглаженный)."""
    S = 128
    surf = cairo.ImageSurface(cairo.FORMAT_ARGB32, S, S)
    c = cairo.Context(surf)
    cx = cy = S / 2
    # латунный обод
    g = cairo.LinearGradient(0, 0, S, S)
    g.add_color_stop_rgb(0, 0.95, 0.78, 0.42); g.add_color_stop_rgb(0.5, 0.62, 0.44, 0.18); g.add_color_stop_rgb(1, 0.35, 0.22, 0.08)
    c.arc(cx, cy, 62, 0, 2 * math.pi); c.set_source(g); c.fill()
    c.arc(cx, cy, 55, 0, 2 * math.pi); c.set_source_rgb(0.3, 0.2, 0.08); c.fill()
    # циферблат
    rg = cairo.RadialGradient(cx - 12, cy - 14, 6, cx, cy, 54)
    rg.add_color_stop_rgb(0, 0.97, 0.94, 0.84); rg.add_color_stop_rgb(1, 0.82, 0.76, 0.6)
    c.arc(cx, cy, 53, 0, 2 * math.pi); c.set_source(rg); c.fill()
    a0, a1 = math.radians(135), math.radians(405)
    # цветные зоны
    for f0, f1, col in ((0, 0.5, (0.36, 0.55, 0.36)), (0.5, 0.8, (0.85, 0.62, 0.2)), (0.8, 1.0, (0.78, 0.18, 0.12))):
        c.set_line_width(7)
        c.arc(cx, cy, 44, a0 + (a1 - a0) * f0, a0 + (a1 - a0) * f1)
        c.set_source_rgba(*col, 0.9); c.stroke()
    # деления
    for i in range(0, 21):
        a = a0 + (a1 - a0) * i / 20
        r0 = 36 if i % 5 == 0 else 40
        c.move_to(cx + math.cos(a) * r0, cy + math.sin(a) * r0)
        c.line_to(cx + math.cos(a) * 49, cy + math.sin(a) * 49)
        c.set_line_width(2.2 if i % 5 == 0 else 1.1)
        c.set_source_rgb(0.16, 0.11, 0.06); c.stroke()
    c.select_font_face("DejaVu Sans", cairo.FONT_SLANT_NORMAL, cairo.FONT_WEIGHT_BOLD)
    c.set_font_size(10)
    for i, s in enumerate(("0", "25", "50", "75", "100")):
        a = a0 + (a1 - a0) * i / 4
        xb, yb, tw, th, _, _ = c.text_extents(s)
        c.move_to(cx + math.cos(a) * 27 - tw / 2 - xb, cy + math.sin(a) * 27 + th / 2)
        c.set_source_rgb(0.2, 0.14, 0.08); c.show_text(s)
    # винты обода
    for k in range(6):
        a = k / 6 * 2 * math.pi + 0.3
        c.arc(cx + math.cos(a) * 58.5, cy + math.sin(a) * 58.5, 2.3, 0, 2 * math.pi)
        c.set_source_rgb(0.42, 0.3, 0.12); c.fill()
    # блик стекла
    c.save()
    c.arc(cx, cy, 53, 0, 2 * math.pi); c.clip()
    lg = cairo.LinearGradient(0, 0, 0, S)
    lg.add_color_stop_rgba(0, 1, 1, 1, 0.35); lg.add_color_stop_rgba(0.45, 1, 1, 1, 0.0)
    c.arc(cx - 18, cy - 30, 50, 0, 2 * math.pi); c.set_source(lg); c.fill()
    c.restore()
    p = os.path.join(A, "textures", "gui", "gen_gauge.png")
    surf.write_to_png(p)
    im = Image.open(p).convert("RGBA")
    # cairo хранит предумноженный цвет — для PNG пишет уже правильно; оставляем как есть
    im.save(p)


def textures():
    for i in range(3):
        save(gauge_face(i), "gauge_face_%d" % i)
    save(valve_wheel(), "valve_wheel")
    save(valve_wheel(True), "valve_wheel_broken")
    save(stoker_front(), "stoker_front")
    save(stoker_glow(), "stoker_glow")
    save(brass_tube(), "brass_tube")
    strip = belt_frames()
    save(strip, "conveyor_belt")
    wjson(os.path.join(A, "textures", "block", "conveyor_belt.png.mcmeta"), {"animation": {"frametime": 2}})
    gauge_gui()


# ================================================================== модели
def models():
    # --- пульт: тумба, наклонная латунная панель с манометрами, рычаги
    ct = {"iron": T + "dark_iron", "plate": T + "riveted_plate", "brass": T + "brass_trim", "g0": T + "gauge_face_0", "g1": T + "gauge_face_1", "g2": T + "gauge_face_2"}
    els = [E([1, 0, 2], [15, 10, 14], {"side": "#plate", "up": "#iron", "down": "#iron"}),
           E([0.5, 0, 1.5], [15.5, 1.5, 14.5], "#iron"),
           E([1, 10, 9], [15, 16, 14], {"side": "#iron", "north": "#brass", "up": "#iron", "down": "#iron"}),
           E([0.6, 15.5, 8.6], [15.4, 16.3, 14.4], "#brass")]
    for i, gx in enumerate((2, 6.5, 11)):
        els.append(E([gx, 11, 8.7], [gx + 3.5, 14.5, 9], "#g%d" % i, faces=("north",), shade=False))
    els.append({"from": [1, 9.2, 2.5], "to": [15, 10.4, 9], "rotation": {"origin": [8, 10, 9], "axis": "x", "angle": 22.5},
                "faces": F({"side": "#iron", "up": "#brass", "down": "#iron"})})
    for lx, knob in ((3.5, "red"), (12, "red")):
        els.append({"from": [lx, 10, 4.5], "to": [lx + 1, 14.5, 5.5], "rotation": {"origin": [lx + 0.5, 10, 5], "axis": "x", "angle": -22.5}, "faces": F("#iron")})
        els.append({"from": [lx - 0.5, 14, 3.4], "to": [lx + 1.5, 16, 5.4], "rotation": {"origin": [lx + 0.5, 10, 5], "axis": "x", "angle": -22.5}, "faces": F("#brass")})
    model("gen_control", ct, els)
    bs("gen_control", {f"facing={f}": dict({"model": "frostcity:block/gen_control"}, **({"y": y} if y else {})) for f, y in ROT.items()})
    item("gen_control")
    # --- вентиль: вертикальная труба, фланцы, шток и штурвал спереди
    for br in (False, True):
        vt = {"pipe": T + "steam_pipe", "brass": T + "brass_trim", "iron": T + "dark_iron", "wheel": T + ("valve_wheel_broken" if br else "valve_wheel")}
        els = [E([5, 0, 5], [11, 16, 11], "#pipe"), E([4, 4, 4], [12, 12, 12], {"side": "#iron", "up": "#brass", "down": "#brass"}),
               E([4.5, 0, 4.5], [11.5, 1.5, 11.5], "#brass"), E([4.5, 14.5, 4.5], [11.5, 16, 11.5], "#brass"),
               E([7, 7, 1.5], [9, 9, 4], "#brass")]
        wheel = {"from": [1, 1, 1], "to": [15, 15, 1.01], "faces": {"north": {"texture": "#wheel"}, "south": {"texture": "#wheel"}}, "shade": False}
        if br:
            wheel["rotation"] = {"origin": [8, 8, 1], "axis": "z", "angle": 22.5}
            wheel["from"], wheel["to"] = [1, -1, 0.5], [15, 13, 0.51]
        els.append(wheel)
        model("gen_valve" + ("_broken" if br else ""), vt, els)
    variants = {}
    for f, y in ROT.items():
        for br in ("false", "true"):
            variants[f"broken={br},facing={f}"] = dict({"model": "frostcity:block/gen_valve" + ("_broken" if br == "true" else "")}, **({"y": y} if y else {}))
    bs("gen_valve", variants)
    item("gen_valve")
    # --- топочный люк
    stt = {"front": T + "stoker_front", "glow": T + "stoker_glow", "side": T + "riveted_plate", "top": T + "dark_iron"}
    els = [E([0, 0, 0], [16, 16, 16], {"north": "#front", "side": "#side", "up": "#top", "down": "#top"}),
           E([0, 0, -0.02], [16, 16, -0.02], "#glow", faces=("north",), light=True, shade=False)]
    model("stoker", stt, els)
    bs("stoker", {f"facing={f}": dict({"model": "frostcity:block/stoker"}, **({"y": y} if y else {})) for f, y in ROT.items()})
    item("stoker")
    # --- паровой гудок
    wt = {"tube": T + "brass_tube", "brass": T + "brass_trim", "iron": T + "dark_iron", "soot": T + "soot_inside"}
    els = [E([4.5, 0, 4.5], [11.5, 2, 11.5], "#iron"), E([6, 2, 6], [10, 11, 10], "#tube"), E([5.5, 5, 5.5], [10.5, 6, 10.5], "#brass"),
           E([4.5, 11, 4.5], [11.5, 12, 11.5], "#soot"), E([5, 12, 5], [11, 15, 11], {"side": "#tube", "up": "#brass", "down": "#brass"}),
           E([6.5, 15, 6.5], [9.5, 16, 9.5], "#brass")]
    model("steam_whistle", wt, els)
    bs("steam_whistle", {"": {"model": "frostcity:block/steam_whistle"}})
    item("steam_whistle")
    # --- транспортёр
    cvt = {"belt": T + "conveyor_belt", "iron": T + "dark_iron", "brass": T + "brass_trim"}
    els = [E([1.5, 0, 0], [14.5, 4, 16], {"up": "#belt", "side": "#iron", "down": "#iron"}),
           E([0, 0, 0], [1.5, 6, 16], "#iron"), E([14.5, 0, 0], [16, 6, 16], "#iron"),
           E([-0.01, 5, 0], [1.6, 6, 16], "#brass", faces=("up",)), E([14.4, 5, 0], [16.01, 6, 16], "#brass", faces=("up",))]
    model("conveyor", cvt, els)
    bs("conveyor", {f"facing={f}": dict({"model": "frostcity:block/conveyor"}, **({"y": y} if y else {})) for f, y in ROT.items()})
    item("conveyor")


NAMES = {"gen_control": ("Пульт генератора", "Generator control desk"), "gen_valve": ("Вентиль паропровода", "Steam valve"),
         "stoker": ("Топочный люк", "Firebox hatch"), "steam_whistle": ("Паровой гудок", "Steam whistle"), "conveyor": ("Угольный транспортёр", "Coal conveyor")}


def data():
    for n in NAMES:
        if n == "conveyor":
            pool = {"rolls": 1, "entries": [{"type": "minecraft:item", "name": "frostcity:" + n}], "conditions": [{"condition": "minecraft:survives_explosion"}]}
            wjson(os.path.join(D, "frostcity", "loot_tables", "blocks", n + ".json"), {"type": "minecraft:block", "pools": [pool]})
    p = os.path.join(D, "minecraft", "tags", "blocks", "mineable", "pickaxe.json")
    tag = json.load(open(p))
    if "frostcity:conveyor" not in tag["values"]:
        tag["values"].append("frostcity:conveyor")
    wjson(p, tag)
    wjson(os.path.join(D, "frostcity", "recipes", "conveyor.json"), {"type": "minecraft:crafting_shaped", "pattern": ["LLL", "IRI"],
                                                                    "key": {"L": {"item": "minecraft:leather"}, "I": {"item": "minecraft:iron_ingot"}, "R": {"item": "minecraft:redstone"}},
                                                                    "result": {"item": "frostcity:conveyor", "count": 4}})
    for lang, k in (("ru_ru", 0), ("en_us", 1)):
        p = os.path.join(A, "lang", lang + ".json")
        d = json.load(open(p, encoding="utf-8"))
        for n, t in NAMES.items():
            d["block.frostcity." + n] = t[k]
        d["subtitles.frostcity.horn"] = ("Гудит генератор", "Generator horn")[k]
        d["subtitles.frostcity.murmur"] = ("Гул толпы", "Crowd murmurs")[k]
        d["subtitles.frostcity.cough"] = ("Кто-то кашляет", "Someone coughs")[k]
        wjson(p, d)


if __name__ == "__main__":
    textures()
    models()
    data()
    print("genhall ok")
