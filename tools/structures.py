"""Постройки клеток города (data/frostcity/tiles/*.txt.gz). Своё оформление в духе паро-стимпанка вечной зимы.
Локальные координаты: (0,0) — центр клетки, y=0 — уровень мостовой. Java ставит блоки только внутри своей клетки.
python3 tools/structures.py  → пишет файлы;  python3 tools/render.py <имя> → предпросмотр."""
import gzip
import math
import os
import random

from hexlib import CELL, edge, inside

OUT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "data", "frostcity", "tiles")


def mc(s):
    return s if ":" in s.split("[")[0] else "minecraft:" + s


class P:
    def __init__(self, seed=1):
        self.e = {}
        self.rnd = random.Random(seed)

    def b(self, x, y, z, s):
        if s is None:
            return
        self.e[(x, y, z)] = mc(s)

    def get(self, x, y, z):
        return self.e.get((x, y, z))

    def box(self, x0, y0, z0, x1, y1, z1, s, hollow=False):
        for x in range(min(x0, x1), max(x0, x1) + 1):
            for y in range(min(y0, y1), max(y0, y1) + 1):
                for z in range(min(z0, z1), max(z0, z1) + 1):
                    if hollow and min(x - min(x0, x1), max(x0, x1) - x, z - min(z0, z1), max(z0, z1) - z) > 0:
                        continue
                    self.b(x, y, z, s(x, y, z) if callable(s) else s)

    def cyl(self, cx, cz, r, y0, y1, s, hollow=True, inner=None):
        R = int(math.ceil(max(r(y) for y in range(y0, y1 + 1)) if callable(r) else r)) + 1
        for y in range(y0, y1 + 1):
            rr = r(y) if callable(r) else r
            for x in range(cx - R, cx + R + 1):
                for z in range(cz - R, cz + R + 1):
                    d = math.hypot(x - cx, z - cz)
                    if d <= rr + 0.45:
                        if d > rr - 0.75 or not hollow:
                            self.b(x, y, z, s(x, y, z) if callable(s) else s)
                        elif inner:
                            self.b(x, y, z, inner)

    def line(self, a, b, s, w=0):
        (x0, y0, z0), (x1, y1, z1) = a, b
        n = int(max(abs(x1 - x0), abs(y1 - y0), abs(z1 - z0))) + 1
        for i in range(n + 1):
            t = i / n
            x, y, z = round(x0 + (x1 - x0) * t), round(y0 + (y1 - y0) * t), round(z0 + (z1 - z0) * t)
            for dx in range(-w, w + 1):
                for dz in range(-w, w + 1):
                    self.b(x + dx, y, z + dz, s)


# ------------------------------------------------------------------ блоки
def st(m, f, half="bottom", shape="straight"):
    return f"{m}_stairs[facing={f},half={half},shape={shape}]"


def slab(m, t="bottom"):
    return f"{m}_slab[type={t}]"


def pane(m="glass_pane"):
    return m


def lit():
    return "light[level=13]"


OPP = {"north": "south", "south": "north", "east": "west", "west": "east"}
SNOW1, SNOW2 = "snow[layers=1]", "snow[layers=2]"


# ------------------------------------------------------------------ земля клетки: мостовая по краю, снег внутри
def ground(p, inner="snow_block", street=("stone_bricks", "cobblestone", "andesite", "polished_andesite", "cracked_stone_bricks"),
           lamps=True, curb="polished_blackstone_bricks"):
    for x, z in CELL:
        e = edge(x, z)
        if e < 2.6:
            s = p.rnd.choice(street)
            p.b(x, 0, z, s)
            if e < 0.75 and (x + z) % 2 == 0:
                p.b(x, 1, z, "frostcity:heat_vent")       # тёплая решётка теплотрассы посреди улицы — светится
            elif p.rnd.random() < 0.18:
                p.b(x, 1, z, SNOW1)
        elif e < 3.5:
            p.b(x, 0, z, curb)
        else:
            p.b(x, 0, z, inner if p.rnd.random() > 0.12 else "packed_ice")
            if p.rnd.random() < 0.3:
                p.b(x, 1, z, SNOW1 if p.rnd.random() < 0.7 else SNOW2)
    if lamps:
        street_lamps(p)


def street_lamps(p, step=7):
    done = []
    for x, z in sorted(CELL, key=lambda q: math.atan2(q[1], q[0])):
        e = edge(x, z)
        if 3.0 <= e < 3.5 and all((x - a) ** 2 + (z - b) ** 2 > step * step for a, b in done):
            done.append((x, z))
            lamp(p, x, z)


def lamp(p, x, z, h=5):
    for y in range(1, h + 1):
        p.b(x, y, z, "frostcity:lamp_post[base=%s]" % ("true" if y == 1 else "false"))
    p.b(x, h + 1, z, "frostcity:gas_lamp")


def clear_air(p, x0, y0, z0, x1, y1, z1):
    p.box(x0, y0, z0, x1, y1, z1, "air")


# ------------------------------------------------------------------ доходный дом
BRICKS = [("bricks", "brick"), ("mud_bricks", "mud_brick"), ("deepslate_bricks", "deepslate_brick"), ("red_nether_bricks", "red_nether_brick")]


def tenement(p, x0, z0, x1, z1, floors=4, axis="x", wall=("bricks", "brick"), roof="deepslate_tile", fh=4, base="polished_blackstone_bricks",
             door_side="south", chimneys=2, balcony=True):
    """Кирпичный доходный дом. axis — вдоль какой оси конёк. Окна светятся тёплым светом."""
    w_full, w_m = wall
    rnd = p.rnd
    top = 1 + floors * fh
    for y in range(1, top):
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                edge_ = x in (x0, x1) or z in (z0, z1)
                if not edge_:
                    p.b(x, y, z, "air")
                    continue
                corner = x in (x0, x1) and z in (z0, z1)
                fy = (y - 1) % fh
                floor_line = fy == 0 and y > 1
                if y <= fh:
                    m = base
                elif corner:
                    m = "stone_bricks" if (y // 2) % 2 else w_full
                elif floor_line:
                    m = "stone_bricks"
                else:
                    m = w_full
                # окна: через 3 блока, 2 высотой, в каждом этаже
                along = x if z in (z0, z1) else z
                lo = x0 if z in (z0, z1) else z0
                if not corner and (along - lo) % 3 == 2 and fy in (1, 2) and not (y <= fh and fy == 0):
                    if rnd.random() < 0.62 or y <= fh:
                        face = "south" if z == z1 else "north" if z == z0 else "east" if x == x1 else "west"
                        m = f"frostcity:warm_window[facing={face}]"
                        # свет за окном
                        ix = x + (1 if x == x0 else -1 if x == x1 else 0)
                        iz = z + (1 if z == z0 else -1 if z == z1 else 0)
                        p.b(ix, y, iz, lit())
                    else:
                        m = "gray_stained_glass_pane"
                p.b(x, y, z, m)
        # перекрытия
        if (y - 1) % fh == 0 and y > 1:
            p.box(x0 + 1, y, z0 + 1, x1 - 1, y, z1 - 1, "dark_oak_planks")
    # карниз
    for x in range(x0 - 1, x1 + 2):
        for z in range(z0 - 1, z1 + 2):
            if x in (x0 - 1, x1 + 1) or z in (z0 - 1, z1 + 1):
                f = "south" if z == z1 + 1 else "north" if z == z0 - 1 else "east" if x == x1 + 1 else "west"
                corner_ = x in (x0 - 1, x1 + 1) and z in (z0 - 1, z1 + 1)
                p.b(x, top, z, st("stone_brick", OPP[f], "top") if corner_ else f"frostcity:cornice[facing={f}]")
    p.box(x0, top, z0, x1, top, z1, "stone_bricks")
    # двускатная крыша
    if axis == "x":
        half = (z1 - z0) // 2 + 1
        for i in range(half + 1):
            y = top + 1 + i
            za, zb = z0 - 1 + i, z1 + 1 - i
            if za > zb:
                break
            for x in range(x0 - 1, x1 + 2):
                if za == zb:
                    p.b(x, y, za, slab(roof, "bottom"))
                    if rnd.random() < 0.8:
                        pass
                else:
                    p.b(x, y, za, st(roof, "south"))
                    p.b(x, y, zb, st(roof, "north"))
            # фронтоны
            for z in range(za + 1, zb):
                for x in (x0, x1):
                    p.b(x, y, z, w_full)
                for x in range(x0 + 1, x1):
                    p.b(x, y, z, "air")
            if za + 1 < zb and i == 1:
                for x in (x0, x1):
                    zc = (z0 + z1) // 2
                    p.b(x, y, zc, "yellow_stained_glass_pane")
        ridge = top + half
    else:
        half = (x1 - x0) // 2 + 1
        for i in range(half + 1):
            y = top + 1 + i
            xa, xb = x0 - 1 + i, x1 + 1 - i
            if xa > xb:
                break
            for z in range(z0 - 1, z1 + 2):
                if xa == xb:
                    p.b(xa, y, z, slab(roof, "bottom"))
                else:
                    p.b(xa, y, z, st(roof, "east"))
                    p.b(xb, y, z, st(roof, "west"))
            for x in range(xa + 1, xb):
                for z in (z0, z1):
                    p.b(x, y, z, w_full)
                for z in range(z0 + 1, z1):
                    p.b(x, y, z, "air")
        ridge = top + half
    # слуховые окна-мансарды на длинной стороне
    # трубы с дымом
    L = (x1 - x0) if axis == "x" else (z1 - z0)
    for k in range(chimneys):
        t = (k + 1) / (chimneys + 1)
        if axis == "x":
            cx, cz = x0 + int(L * t), (z0 + z1) // 2 + (1 if k % 2 else -1)
        else:
            cx, cz = (x0 + x1) // 2 + (1 if k % 2 else -1), z0 + int(L * t)
        for y in range(top + 1, ridge + 4):
            p.b(cx, y, cz, "frostcity:chimney[top=%s]" % ("true" if y == ridge + 3 else "false"))
        p.b(cx, ridge + 4, cz, "air")
    # снег на коньке
    # дверь
    if door_side in ("south", "north"):
        dz = z1 if door_side == "south" else z0
        out = 1 if door_side == "south" else -1
        dx = (x0 + x1) // 2
        p.b(dx, 1, dz, f"dark_oak_door[facing={door_side},half=lower,hinge=left]")
        p.b(dx, 2, dz, f"dark_oak_door[facing={door_side},half=upper,hinge=left]")
        p.b(dx, 3, dz, "stone_bricks")
        p.b(dx, 4, dz + out, f"lantern[hanging=true]")
        p.b(dx, 5, dz + out, "chain")
        p.b(dx, 1, dz + out, st("stone_brick", OPP[door_side]))
        p.b(dx, 0, dz + out, "stone_bricks")
        if balcony and floors >= 3:
            # железный балкон на втором этаже
            for x in range(dx - 2, dx + 3):
                p.b(x, 1 + fh, dz + out, "iron_trapdoor[facing=north,half=top,open=false]" if True else None)
                p.b(x, 2 + fh, dz + out, "iron_bars")
    else:
        dx = x1 if door_side == "east" else x0
        out = 1 if door_side == "east" else -1
        dz = (z0 + z1) // 2
        p.b(dx, 1, dz, f"dark_oak_door[facing={door_side},half=lower,hinge=left]")
        p.b(dx, 2, dz, f"dark_oak_door[facing={door_side},half=upper,hinge=left]")
        p.b(dx + out, 4, dz, "lantern[hanging=true]")
        p.b(dx + out, 5, dz, "chain")
        p.b(dx + out, 1, dz, st("stone_brick", OPP[door_side]))
    return ridge


def pipe(p, pts, m="frostcity:steam_pipe", y=None):
    """Паропровод по ломаной: соединения трубы получают при записи шаблона (dress)."""
    for a, b in zip(pts, pts[1:]):
        (x0, y0, z0), (x1, y1, z1) = a, b
        # ломаная только по осям: сначала x, потом z, потом y
        for x in range(min(x0, x1), max(x0, x1) + 1):
            p.b(x, y0, z0, m)
        for z in range(min(z0, z1), max(z0, z1) + 1):
            p.b(x1, y0, z, m)
        for y in range(min(y0, y1), max(y0, y1) + 1):
            p.b(x1, y, z1, m)


def snow_roofs(p, chance=0.55):
    """Снег на верхних целых блоках (крыши, карнизы)."""
    tops = {}
    for (x, y, z), s in list(p.e.items()):
        if s.endswith(("air", "light[level=13]")):
            continue
        if (x, z) not in tops or y > tops[(x, z)][0]:
            tops[(x, z)] = (y, s)
    for (x, z), (y, s) in tops.items():
        if y < 2 or any(t in s for t in ("pane", "bars", "fence", "wall", "chain", "lantern", "campfire", "stairs", "snow", "door", "trapdoor", "rod", "glass", "light")):
            continue
        if p.rnd.random() < chance:
            p.b(x, y + 1, z, SNOW1 if p.rnd.random() < 0.6 else SNOW2)


# ================================================================== МАШИННЫЙ ЗАЛ (внутри барабана генератора)
def machine_hall(p):
    """Зал внутри топочного барабана: огненное ядро за решёткой, 4 топочных люка, пульт, 4 вентиля на стояках,
    кольцо паропровода под потолком, паровой гудок, висячие фонари. Вход — с южной рампы."""
    # пол: кольца плитки, решётки над жаром
    for x in range(-9, 10):
        for z in range(-9, 10):
            d = math.hypot(x, z)
            if d < 8.3:
                p.b(x, 4, z, "polished_deepslate" if int(d) % 3 == 0 else "deepslate_tiles")
                for y in range(5, 18):
                    p.b(x, y, z, "air")
    # огненное ядро: светящийся столб, обручи, решётчатая клетка
    p.cyl(0, 0, 2.3, 4, 17, "shroomlight", hollow=False)
    p.cyl(0, 0, 3.4, 5, 16, "iron_bars", hollow=True)
    for y in (5, 10, 16):
        p.cyl(0, 0, 3.4, y, y, "waxed_exposed_cut_copper", hollow=True)
    p.cyl(0, 0, 3.4, 17, 17, "polished_blackstone_bricks", hollow=False)
    # топочные люки вокруг ядра — смотрят наружу
    for x, z, f in ((0, -4, "north"), (0, 4, "south"), (4, 0, "east"), (-4, 0, "west")):
        p.b(x, 5, z, "frostcity:stoker[facing=%s]" % f)
        p.b(x, 6, z, "frostcity:riveted_plate")
        p.b(x, 7, z, "chain")
    # пульт и гудок у северной стены
    p.b(0, 5, -7, "frostcity:gen_control[facing=south]")
    p.b(-1, 5, -7, "frostcity:gen_control[facing=south]")
    p.b(1, 5, -7, "frostcity:gen_control[facing=south]")
    p.b(3, 5, -7, "frostcity:steam_whistle")
    for y in range(6, 15):
        p.b(3, y, -7, "frostcity:steam_pipe")
    # 4 вентиля на стояках (по диагоналям), кольцо трубы под потолком
    for sx_, sz_ in ((1, 1), (1, -1), (-1, 1), (-1, -1)):
        x, z = sx_ * 5, sz_ * 5
        f = "north" if sz_ > 0 else "south"
        for y in range(5, 15):
            p.b(x, y, z, "frostcity:steam_pipe")
        p.b(x, 6, z, "frostcity:gen_valve[facing=%s,broken=false]" % f)
        p.b(x + sx_, 5, z, "frostcity:boiler_tank[facing=%s]" % f)
    for x in range(-5, 6):
        for z in (-5, 5):
            p.b(x, 14, z, "frostcity:steam_pipe")
    for z in range(-5, 6):
        for x in (-5, 5):
            p.b(x, 14, z, "frostcity:steam_pipe")
    p.b(3, 14, -6, "frostcity:steam_pipe")
    # висячие фонари
    for k in range(8):
        a = k / 8 * 2 * math.pi + 0.39
        x, z = round(math.cos(a) * 6.5), round(math.sin(a) * 6.5)
        for y in range(15, 18):
            p.b(x, y, z, "chain")
        p.b(x, 14, z, "lantern[hanging=true]")
    # манометры-шестерни и таблички на стенах — делает dress(); у входа латунная рамка
    for y in range(5, 9):
        for w in (-2, 2):
            p.b(w, y, 9, "waxed_cut_copper")
    for w in range(-2, 3):
        p.b(w, 8, 9, "waxed_cut_copper")


# ================================================================== ГЕНЕРАТОР (центр города)
def generator():
    p = P(7)
    ground(p, inner="polished_blackstone_bricks", lamps=True)
    # площадь вокруг: круг из камня с узором
    for x, z in CELL:
        d = math.hypot(x, z)
        if d < 15 and edge(x, z) > 3.5:
            p.b(x, 0, z, "polished_deepslate" if int(d) % 4 == 0 else "deepslate_tiles" if (x + z) % 2 else "polished_blackstone_bricks")
            p.b(x, 1, z, "air")
    # цоколь — восьмиугольник
    for y in range(1, 5):
        r = 11.5 - (y - 1) * 0.3
        for x in range(-12, 13):
            for z in range(-12, 13):
                if max(abs(x), abs(z)) <= r and abs(x) + abs(z) <= r * 1.42:
                    edge_ = max(abs(x), abs(z)) > r - 1 or abs(x) + abs(z) > r * 1.42 - 1.4
                    p.b(x, y, z, ("polished_blackstone_bricks" if y < 4 else "deepslate_tiles") if edge_ else "blackstone")
    # 4 угольных пандуса (рампы подачи угля) с рельсами
    for dx, dz, f in ((1, 0, "west"), (-1, 0, "east"), (0, 1, "north"), (0, -1, "south")):
        for i in range(0, 9):
            y = 1 + i // 2
            for w in (-2, -1, 0, 1, 2):
                x = dx * (12 + 8 - i) + (w if dz else 0)
                z = dz * (12 + 8 - i) + (w if dx else 0)
                if not inside(x, z):
                    continue
                for yy in range(1, y):
                    p.b(x, yy, z, "stone_bricks")
                if abs(w) == 2:
                    p.b(x, y, z, "polished_blackstone_wall")
                    p.b(x, y - 1 if i % 2 == 0 else y, z, "polished_blackstone_bricks")
                elif w == 0:
                    if (dx, dz) == (0, 1):
                        p.b(x, y, z, st("stone_brick", f) if i % 2 == 0 else "stone_bricks")
                    else:
                        # угольный транспортёр ползёт вверх по рампе к топке
                        p.b(x, y - (0 if i % 2 == 0 else 0), z, "frostcity:conveyor[facing=%s]" % f)
                else:
                    p.b(x, y, z, st("stone_brick", f) if i % 2 == 0 else "stone_bricks")
        # пасть топки у рампы; южная — вход в машинный зал
        for w in (-1, 0, 1):
            for y in (5, 6, 7):
                x = dx * 9 + (w if dz else 0)
                z = dz * 9 + (w if dx else 0)
                if (dx, dz) == (0, 1):
                    p.b(x, y, z, "air")
                    p.b(x, y, z + 1, "air")
                elif y < 7:
                    p.b(x, y, z, "iron_bars")
    # топочный барабан — клёпаное железо с медными поясами
    def drum(x, y, z):
        a = math.atan2(z, x)
        rib = int((a + math.pi) / (2 * math.pi) * 24) % 3 == 0
        if y in (6, 11, 16):
            return "waxed_weathered_cut_copper"
        if rib:
            return "polished_deepslate"
        return "iron_block" if (y % 5) else "waxed_exposed_cut_copper"

    p.cyl(0, 0, 9, 5, 17, drum, hollow=True, inner="air")
    # светящиеся щели по кругу (жалюзи) — свет машинного зала изнутри
    for k in range(12):
        a = k / 12 * 2 * math.pi + 0.13
        x, z = round(math.cos(a) * 9), round(math.sin(a) * 9)
        for y in (8, 9, 13, 14):
            p.b(x, y, z, "iron_bars")
    machine_hall(p)
    # галерея-кольцо с перилами на 18
    p.cyl(0, 0, 10.5, 18, 18, "polished_blackstone_bricks", hollow=False)
    p.cyl(0, 0, 10.6, 19, 19, "iron_bars", hollow=True)
    # конус-переход и ствол дымовой трубы
    p.cyl(0, 0, lambda y: 8.5 - (y - 19) * 0.8, 19, 22, "deepslate_tiles", hollow=True, inner="shroomlight")
    p.cyl(0, 0, 5, 23, 40, lambda x, y, z: "waxed_weathered_cut_copper" if y % 6 == 0 else "bricks" if (y // 3) % 2 else "mud_bricks", hollow=True, inner="air")
    # теплообменные рёбра (радиаторы) вокруг ствола
    for k in range(8):
        a = k / 8 * 2 * math.pi
        for r in (6, 7):
            x, z = round(math.cos(a) * r), round(math.sin(a) * r)
            for y in range(23, 34):
                p.b(x, y, z, "iron_bars" if r == 7 else "polished_deepslate")
    # венец: огненная корона с решёткой
    p.cyl(0, 0, 6.5, 41, 41, "polished_blackstone_bricks", hollow=False)
    p.cyl(0, 0, 6.5, 42, 43, "iron_bars", hollow=True)
    p.cyl(0, 0, 4, 41, 41, "magma_block", hollow=False)
    for k in range(6):
        a = k / 6 * 2 * math.pi
        x, z = round(math.cos(a) * 2), round(math.sin(a) * 2)
        p.b(x, 41, z, "hay_block")
        p.b(x, 42, z, "campfire[lit=true,signal_fire=true]")
    p.b(0, 41, 0, "hay_block")
    p.b(0, 42, 0, "campfire[lit=true,signal_fire=true]")
    # 4 тепломагистрали — от барабана к краям клетки (по диагоналям, между пандусами)
    for sx_, sz_ in ((1, 1), (1, -1), (-1, 1), (-1, -1)):
        pts, prev = [], None
        for i in range(9, 40):
            x, z = round(sx_ * i * 0.72), round(sz_ * i * 0.72)
            if not inside(x, z) or edge(x, z) < 1:
                break
            if prev and prev[0] != x and prev[1] != z:
                pts.append((x, prev[1]))          # ступенька, чтобы трубы стыковались гранями
            if (x, z) not in pts:
                pts.append((x, z))
            prev = (x, z)
        for j, (x, z) in enumerate(pts):
            p.b(x, 5, z, "frostcity:steam_pipe")
            if j % 5 == 2 and math.hypot(x, z) > 12.5:
                for y in range(1, 5):
                    p.b(x, y, z, "polished_blackstone_wall")
    # лестница на галерею
    for i in range(14):
        a = -0.9 + i * 0.11
        x, z = round(math.cos(a) * 11.5), round(math.sin(a) * 11.5)
        y = 5 + i
        if y > 18:
            break
        p.b(x, y, z, "polished_blackstone_bricks")
        p.b(x, y + 1, z, "air")
    snow_roofs(p, 0.35)
    return p


# ================================================================== ЖИЛЬЁ
def housing(seed):
    p = P(100 + seed)
    ground(p)
    rnd = p.rnd
    wall = BRICKS[seed % len(BRICKS)]
    wall2 = BRICKS[(seed + 1) % len(BRICKS)]
    if seed % 3 == 0:
        # четыре дома вокруг двора
        tenement(p, -13, -12, -2, -5, floors=4, axis="x", wall=wall, door_side="north")
        tenement(p, 2, -12, 13, -5, floors=5, axis="x", wall=wall2, door_side="north", chimneys=3, roof="frostcity:corrugated")
        tenement(p, -13, 4, -3, 11, floors=5, axis="x", wall=wall2, door_side="south")
        tenement(p, 2, 4, 13, 11, floors=4, axis="x", wall=wall, door_side="south")
        courtyard(p, -12, -3, 12, 2)
        # крытый переход между верхними этажами
        bridge(p, -2, 2, -9, 14, "x")
        bridge(p, -3, 2, 7, 14, "x")
    elif seed % 3 == 1:
        # длинный корпус + два флигеля, буквой П
        tenement(p, -14, -11, 14, -4, floors=5, axis="x", wall=wall, door_side="north", chimneys=4)
        tenement(p, -14, -1, -7, 11, floors=4, axis="z", wall=wall2, door_side="west", roof="frostcity:corrugated")
        tenement(p, 7, -1, 14, 11, floors=4, axis="z", wall=wall2, door_side="east")
        courtyard(p, -5, -2, 5, 12)
        bridge(p, -10, 2, -4, 17, "z")
    else:
        # высокий дом-башня и два низких
        tenement(p, -6, -12, 6, -2, floors=7, axis="z", wall=wall, door_side="south", chimneys=3)
        tenement(p, -14, 2, -4, 11, floors=4, axis="x", wall=wall2, door_side="north")
        tenement(p, 4, 2, 14, 11, floors=4, axis="x", wall=wall2, door_side="north", roof="frostcity:corrugated")
        courtyard(p, -13, -1, 13, 1)
    snow_roofs(p)
    return p


def courtyard(p, x0, z0, x1, z1):
    """Двор: брусчатка, обогреваемая труба, бочки, жаровня."""
    rnd = p.rnd
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if inside(x, z) and edge(x, z) > 3.5 and p.get(x, 1, z) in (None, mc(SNOW1), mc(SNOW2)):
                p.b(x, 0, z, rnd.choice(("cobblestone", "stone_bricks", "gravel", "snow_block")))
    cx, cz = (x0 + x1) // 2, (z0 + z1) // 2
    # жаровня
    p.b(cx, 1, cz, "polished_blackstone_bricks")
    p.b(cx, 2, cz, "campfire[lit=true]")
    for dx, dz in ((2, 0), (-2, 0)):
        p.b(cx + dx, 1, cz + dz, "spruce_stairs[facing=" + ("west" if dx > 0 else "east") + "]")
    p.b(cx + 4, 1, cz, "barrel[facing=up]")
    p.b(cx + 4, 2, cz, "barrel[facing=up]")
    p.b(cx - 4, 1, cz, "hay_block")


def bridge(p, xa, xb, z, y, axis):
    """Крытый переход на высоте y (застеклённая галерея)."""
    if axis == "x":
        for x in range(xa, xb + 1):
            for dz in (-1, 0, 1):
                p.b(x, y, z + dz, "dark_oak_planks")
                p.b(x, y + 3, z + dz, "dark_oak_slab[type=bottom]")
            for dz in (-1, 1):
                p.b(x, y + 1, z + dz, "dark_oak_fence" if x % 2 else "yellow_stained_glass_pane")
                p.b(x, y + 2, z + dz, "yellow_stained_glass_pane")
            p.b(x, y + 1, z, "air"); p.b(x, y + 2, z, "air")
            if x % 3 == 0:
                p.b(x, y - 1, z, "chain")
    else:
        for zz in range(xa, xb + 1):
            for dx in (-1, 0, 1):
                p.b(z + dx, y, zz, "dark_oak_planks")
                p.b(z + dx, y + 3, zz, "dark_oak_slab[type=bottom]")
            for dx in (-1, 1):
                p.b(z + dx, y + 1, zz, "dark_oak_fence" if zz % 2 else "yellow_stained_glass_pane")
                p.b(z + dx, y + 2, zz, "yellow_stained_glass_pane")
            p.b(z, y + 1, zz, "air"); p.b(z, y + 2, zz, "air")


ALL = {"generator": generator}
for i in range(3):
    ALL[f"housing_{i}"] = (lambda i=i: housing(i))


# ================================================================== ПИЩЕВОЙ: теплицы
def greenhouse(p, x0, z0, x1, z1, crop="wheat[age=7]"):
    """Арочная теплица вдоль x: кирпичный цоколь, стеклянный свод на медных рёбрах, грядки и обогрев."""
    w = z1 - z0
    r = w / 2
    cz = (z0 + z1) / 2
    for x in range(x0, x1 + 1):
        rib = (x - x0) % 4 == 0 or x in (x0, x1)
        for z in range(z0, z1 + 1):
            p.b(x, 1, z, "bricks" if z in (z0, z1) or x in (x0, x1) else "farmland[moisture=7]")
            dz = abs(z - cz)
            h = int(round(math.sqrt(max(0, r * r - dz * dz)) * 0.9)) + 2
            for y in range(2, h + 1):
                shell = y == h or z in (z0, z1)
                if x in (x0, x1):
                    p.b(x, y, z, "waxed_weathered_cut_copper" if (shell or z in (z0, z1)) else "glass")
                elif shell:
                    p.b(x, y, z, "waxed_weathered_cut_copper" if rib else "glass")
                else:
                    p.b(x, y, z, "air")
            if not rib and z not in (z0, z1) and x not in (x0, x1):
                if (z - z0) % 3 == 0:
                    p.b(x, 1, z, "water")
                else:
                    p.b(x, 2, z, crop)
        # подвесные лампы
        if (x - x0) % 4 == 2 and x < x1:
            hy = int(r * 0.9) + 1
            p.b(x, hy, int(cz), "chain")
            p.b(x, hy - 1, int(cz), "lantern[hanging=true]")
    # двери с торцов
    zc = int(cz)
    for x, f in ((x0, "west"), (x1, "east")):
        p.b(x, 2, zc, f"spruce_door[facing={f},half=lower,hinge=left]")
        p.b(x, 3, zc, f"spruce_door[facing={f},half=upper,hinge=left]")
    # тёплая труба вдоль цоколя
    for x in range(x0 + 1, x1):
        p.b(x, 2, z0 + 1, "waxed_exposed_copper")


def boiler_house(p, x0, z0, x1, z1, h=6, stack=18):
    p.box(x0, 1, z0, x1, h, z1, "bricks", hollow=True)
    p.box(x0 + 1, 1, z0 + 1, x1 - 1, h - 1, z1 - 1, "air")
    p.box(x0 + 1, h, z0 + 1, x1 - 1, h, z1 - 1, "deepslate_tiles")
    for x in range(x0 + 1, x1, 2):
        for z in (z0, z1):
            p.b(x, 3, z, "orange_stained_glass_pane")
            p.b(x, 4, z, "orange_stained_glass_pane")
            p.b(x, 3, z + (1 if z == z0 else -1), lit())
    cx, cz = x1 - 1, z0 + 1
    for y in range(h + 1, h + stack + 1):
        p.b(cx, y, cz, "frostcity:smokestack[top=%s]" % ("true" if y == h + stack else "false"))
    p.b((x0 + x1) // 2, 1, z1, "iron_door[facing=south,half=lower,hinge=left]")
    p.b((x0 + x1) // 2, 2, z1, "iron_door[facing=south,half=upper,hinge=left]")


def food(seed):
    p = P(200 + seed)
    ground(p)
    crops = ["wheat[age=7]", "carrots[age=7]", "potatoes[age=7]", "beetroots[age=3]"]
    if seed == 0:
        for i, z0 in enumerate((-12, -4, 4)):
            greenhouse(p, -14, z0, 9, z0 + 6, crops[i % 4])
        boiler_house(p, 11, -6, 15, 4)
        pipe(p, [(10, 3, -9), (10, 3, 9)])
    else:
        greenhouse(p, -14, -12, 14, -4, crops[1])
        greenhouse(p, -14, 2, 2, 10, crops[2])
        boiler_house(p, 6, 3, 13, 10, h=7, stack=20)
        # силос
        p.cyl(9, -1, 2.3, 1, 10, "waxed_weathered_copper", hollow=True, inner="air")
        p.cyl(9, -1, 2.3, 11, 11, "waxed_weathered_cut_copper_slab[type=bottom]", hollow=False)
    snow_roofs(p, 0.25)
    return p


# ================================================================== ДОБЫВАЮЩИЙ
def headframe(p, cx, cz, h=22):
    """Копёр шахты: башня-решётка, подкос, шкив наверху."""
    for y in range(1, h + 1):
        for dx, dz in ((-2, -2), (2, -2), (-2, 2), (2, 2)):
            p.b(cx + dx, y, cz + dz, "polished_deepslate" if y % 6 else "iron_block")
        if y % 5 == 0:
            for d in range(-2, 3):
                for a, b in ((d, -2), (d, 2), (-2, d), (2, d)):
                    p.b(cx + a, y, cz + b, "iron_bars" if abs(d) < 2 else "iron_block")
    p.box(cx - 2, h + 1, cz - 2, cx + 2, h + 1, cz + 2, "iron_block")
    # шкив — кольцо в плоскости xy
    for k in range(32):
        a = k / 32 * 2 * math.pi
        p.b(cx + round(math.cos(a) * 3), h + 4 + round(math.sin(a) * 3), cz, "polished_blackstone_bricks")
    p.line((cx - 3, h + 4, cz), (cx + 3, h + 4, cz), "iron_bars")
    p.line((cx, h + 1, cz), (cx, h + 7, cz), "iron_bars")
    # подкос к машинному залу
    p.line((cx + 2, h, cz), (cx + 12, 4, cz), "polished_deepslate")
    p.line((cx + 2, h - 1, cz + 1), (cx + 12, 3, cz + 1), "iron_bars")
    # клеть внизу
    p.box(cx - 1, 1, cz - 1, cx + 1, 3, cz + 1, "air")
    p.b(cx, 1, cz, "iron_trapdoor[facing=north,half=bottom,open=false]")
    for y in range(2, h):
        p.b(cx, y, cz, "chain")


def heap(p, cx, cz, r, h, m=("coal_block", "black_concrete_powder", "blackstone")):
    for x in range(int(cx - r - 1), int(cx + r + 2)):
        for z in range(int(cz - r - 1), int(cz + r + 2)):
            d = math.hypot(x - cx, z - cz) / r
            if d > 1 or not inside(x, z) or edge(x, z) < 3.5:
                continue
            top = int(round(h * (1 - d))) + 1
            for y in range(1, top + 1):
                p.b(x, y, z, p.rnd.choice(m))
            if p.rnd.random() < 0.5:
                p.b(x, top + 1, z, SNOW1)


def coal_mine():
    p = P(301)
    ground(p, inner="gravel")
    headframe(p, -6, -3)
    boiler_house(p, 6, -8, 14, 0, h=7, stack=16)
    heap(p, 3, 8, 7, 7)
    heap(p, -11, 8, 4.5, 4)
    # наклонная галерея-транспортёр от копра к бункеру
    for i in range(14):
        x, y = -4 + i, 9 - i // 2
        for dz in (2, 3, 4):
            p.b(x, y, dz, "spruce_planks")
            p.b(x, y + 2, dz, "spruce_slab[type=bottom]")
        p.b(x, y + 1, 2, "spruce_fence"); p.b(x, y + 1, 4, "spruce_fence")
        p.b(x, y + 1, 3, "coal_block" if i % 2 else "black_carpet")
        if i % 4 == 0:
            for yy in range(1, y):
                p.b(x, yy, 3, "spruce_fence")
    # вагонетки с углём на путях
    for x in range(-14, 2):
        p.b(x, 1, -12, "rail[shape=east_west]")
    mine_shaft(p, -6, -3)
    snow_roofs(p, 0.3)
    return p


def mine_shaft(p, cx, cz, depth=14):
    """Шахта под копром: ствол с лестницей вниз и штреки крестом с угольными пластами (уголь нарастает заново)."""
    rnd = p.rnd
    p.b(cx, 1, cz, "air")
    for y in range(-depth, 1):
        for dx in range(-2, 3):
            for dz in range(-2, 3):
                wall = abs(dx) == 2 or abs(dz) == 2
                p.b(cx + dx, y, cz + dz, ("stone_bricks" if rnd.random() < 0.7 else "cracked_stone_bricks") if wall else "air")
        p.b(cx, y, cz - 1, "stone_bricks")
        p.b(cx, y, cz, "ladder[facing=south]")
        if y % 5 == 0:
            p.b(cx + 1, y, cz + 1, "lantern")
    p.b(cx, 0, cz, "ladder[facing=south]")
    floor = -depth - 1
    for d in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        for i in range(2, 16):
            x0, z0 = cx + d[0] * i, cz + d[1] * i
            if not inside(x0, z0) or edge(x0, z0) < 4:
                break
            for w in (-2, -1, 0, 1, 2):
                x, z = x0 + (w if d[1] else 0), z0 + (w if d[0] else 0)
                for y in range(floor, floor + 5):
                    if abs(w) == 2 or y == floor or y == floor + 4:
                        v = rnd.random()
                        m = "coal_ore" if (abs(w) == 2 or y == floor + 4) and v < 0.3 else "deepslate_coal_ore" if abs(w) == 2 and v < 0.38 else \
                            "iron_ore" if abs(w) == 2 and v < 0.43 else ("stone" if v < 0.7 else "deepslate" if v < 0.9 else "tuff")
                        if y == floor:
                            m = "gravel" if v < 0.3 else "stone"
                        p.b(x, y, z, m)
                    else:
                        p.b(x, y, z, "air")
            if i % 4 == 0:
                for w in (-1, 1):
                    x, z = x0 + (w if d[1] else 0), z0 + (w if d[0] else 0)
                    for y in range(floor + 1, floor + 4):
                        p.b(x, y, z, "spruce_log[axis=y]")
                for w in (-1, 0, 1):
                    x, z = x0 + (w if d[1] else 0), z0 + (w if d[0] else 0)
                    p.b(x, floor + 3, z, "spruce_planks")
                p.b(x0, floor + 2, z0, "lantern[hanging=true]")
            if i % 2 == 0:
                p.b(x0, floor + 1, z0, "rail[shape=%s]" % ("east_west" if d[0] else "north_south"))


def derrick(p, cx, cz, h=20):
    for y in range(1, h + 1):
        r = 3 - y * 2.2 / h
        ri = int(round(r))
        for dx, dz in ((-1, -1), (1, -1), (-1, 1), (1, 1)):
            p.b(cx + dx * ri, y, cz + dz * ri, "iron_block")
        if y % 4 == 0:
            for d in range(-ri, ri + 1):
                for a, b in ((d, -ri), (d, ri), (-ri, d), (ri, d)):
                    p.b(cx + a, y, cz + b, "iron_bars")
    p.box(cx - 1, h + 1, cz - 1, cx + 1, h + 1, cz + 1, "polished_blackstone_bricks")
    p.b(cx, h + 2, cz, "lightning_rod")
    p.box(cx - 3, 1, cz - 3, cx + 3, 1, cz + 3, "spruce_planks")
    for y in range(2, h):
        p.b(cx, y, cz, "chain")


def pumpjack(p, x, z, f="x"):
    p.box(x - 1, 1, z, x + 1, 1, z, "polished_blackstone_bricks")
    for y in range(2, 6):
        p.b(x, y, z, "iron_block" if y < 5 else "polished_deepslate")
    for i in range(-4, 4):
        p.b(x + i, 6, z, "iron_block")
    p.b(x - 5, 6, z, "iron_block"); p.b(x - 5, 5, z, "iron_block"); p.b(x - 5, 4, z, "chain"); p.b(x - 5, 3, z, "chain")
    p.b(x - 5, 1, z, "polished_blackstone_wall"); p.b(x - 5, 2, z, "iron_bars")
    p.b(x + 3, 5, z, "polished_blackstone_bricks"); p.b(x + 3, 4, z, "polished_blackstone_bricks")


def tank(p, cx, cz, r, h, m="iron_block", ring="waxed_exposed_cut_copper"):
    p.cyl(cx, cz, r, 1, h, lambda x, y, z: ring if y % 4 == 0 else m, hollow=True, inner="air")
    p.cyl(cx, cz, r - 0.5, h + 1, h + 1, "smooth_stone_slab[type=bottom]", hollow=False)


def oil_field():
    p = P(302)
    ground(p, inner="gravel")
    derrick(p, -7, -5)
    pumpjack(p, 6, -10)
    pumpjack(p, 9, 2)
    tank(p, -8, 9, 4, 7)
    tank(p, 2, 10, 3, 6)
    pipe(p, [(-7, 2, -1), (-7, 2, 5)])
    pipe(p, [(-4, 2, 9), (-1, 2, 10)])
    pipe(p, [(4, 2, -10), (4, 2, 8)])
    p.b(-7, 1, -5, "black_concrete")
    snow_roofs(p, 0.3)
    return p


def gantry(p, x0, x1, z, h=12):
    for x in (x0, x1):
        for dz in (-6, 6):
            for y in range(1, h + 1):
                p.b(x, y, z + dz, "yellow_concrete" if (y // 2) % 2 else "black_concrete")
    for x in range(x0, x1 + 1):
        for dz in (-6, 6):
            p.b(x, h + 1, z + dz, "iron_block")
    xm = (x0 + x1) // 2
    for dz in range(-6, 7):
        p.b(xm, h + 2, z + dz, "yellow_concrete")
    for y in range(h - 5, h + 2):
        p.b(xm, y, z, "chain")
    p.b(xm, h - 6, z, "iron_block")


def materials_yard():
    p = P(303)
    ground(p, inner="gravel")
    # штабели брёвен
    for k, (x0, z0) in enumerate(((-14, -10), (-14, -4), (-6, -10))):
        for y in range(1, 4):
            for x in range(x0, x0 + 6):
                for z in range(z0, z0 + 4 - (y // 2)):
                    p.b(x, y, z, "spruce_log[axis=x]" if k != 2 else "dark_oak_log[axis=x]")
    # кучи металлолома
    heap(p, 8, 8, 5, 5, ("iron_block", "exposed_copper", "weathered_copper", "polished_deepslate", "anvil", "iron_bars", "chain"))
    heap(p, -8, 9, 4, 3, ("cobblestone", "stone_bricks", "iron_bars", "gravel"))
    gantry(p, -2, 12, 0, 11)
    # лесопилка — навес
    p.box(2, 1, -12, 12, 1, -6, "spruce_planks")
    for x in (2, 12):
        for z in (-12, -6):
            for y in range(2, 7):
                p.b(x, y, z, "spruce_log[axis=y]")
    for x in range(1, 14):
        for z in range(-13, -4):
            p.b(x, 7, z, st("spruce", "north") if z < -9 else st("spruce", "south") if z > -9 else slab("spruce", "bottom"))
    p.b(7, 2, -9, "stonecutter[facing=north]")
    snow_roofs(p, 0.35)
    return p


def salvage_site():
    """Разбор руин: остатки старых домов, леса, краны, штабели префаб-панелей."""
    p = P(304)
    ground(p, inner="snow_block")
    rnd = p.rnd
    for (x0, z0, x1, z1, h) in ((-14, -12, -4, -4, 14), (3, 3, 13, 11, 10)):
        for y in range(1, h):
            for x in range(x0, x1 + 1):
                for z in range(z0, z1 + 1):
                    if (x in (x0, x1) or z in (z0, z1)):
                        broken = y > h * (0.4 + 0.6 * ((math.sin(x * 1.3 + z * 0.7) + 1) / 2))
                        if broken:
                            continue
                        m = rnd.choice(("bricks", "cracked_stone_bricks", "mud_bricks", "bricks"))
                        if (x + z) % 3 == 0 and (y - 1) % 4 in (1, 2):
                            m = "air"
                        p.b(x, y, z, m)
        # строительные леса у руин
        for y in range(1, h - 2):
            for x in range(x0, x1 + 1, 2):
                p.b(x, y, z1 + 1, "scaffolding[bottom=false,distance=0,waterlogged=false]")
    # стопки панелей
    for i, (x, z) in enumerate(((-12, 4), (-8, 4), (-12, 9), (-3, -12))):
        for y in range(1, 4 + i % 2):
            for dx in range(3):
                for dz in range(2):
                    p.b(x + dx, y, z + dz, "stripped_spruce_wood[axis=x]" if y % 2 else "iron_block")
    gantry(p, -3, 10, -6, 13)
    heap(p, -1, 6, 3, 2, ("bricks", "cobblestone", "gravel", "snow_block"))
    snow_roofs(p, 0.4)
    return p


# ================================================================== ПРОМЫШЛЕННЫЙ: завод с пилообразной крышей
def factory():
    p = P(401)
    ground(p)
    x0, x1, z0, z1, h = -14, 9, -11, 7, 8
    p.box(x0, 1, z0, x1, h, z1, "bricks", hollow=True)
    p.box(x0 + 1, 1, z0 + 1, x1 - 1, h, z1 - 1, "air")
    for x in range(x0 + 1, x1):
        for z in (z0, z1):
            if (x - x0) % 3 != 0:
                for y in range(3, 7):
                    p.b(x, y, z, "yellow_stained_glass_pane" if y > 3 else "stone_bricks")
                    p.b(x, y, z + (1 if z == z0 else -1), lit() if y == 5 else "air")
    # пилообразная крыша: зубцы вдоль x, остекление на север
    for z in range(z0, z1 + 1):
        k = (z - z0) % 5
        for x in range(x0, x1 + 1):
            if k == 0:
                for y in range(h + 1, h + 5):
                    p.b(x, y, z, "glass" if x % 3 else "polished_deepslate")
            else:
                p.b(x, h + 5 - k, z, st("deepslate_tile", "north"))
    # трубы
    for cx, cz, hh in ((12, -9, 26), (12, -2, 22)):
        p.cyl(cx, cz, 1.6, 1, hh, lambda x, y, z: "stone_bricks" if y % 7 == 0 else "bricks", hollow=True, inner="air")
        p.b(cx, hh, cz, "hay_block"); p.b(cx, hh + 1, cz, "campfire[lit=true,signal_fire=true]")
    # паропроводы
    pipe(p, [(10, 6, -9), (10, 6, 5), (-14, 6, 9)])
    # погрузочная рампа и ворота
    for x in range(-6, -1):
        for y in range(1, 5):
            p.b(x, y, z1, "air" if y < 4 else "iron_block")
    p.box(-7, 1, z1 + 1, -1, 1, z1 + 2, "polished_blackstone_bricks")
    # станки внутри
    for x in range(x0 + 2, x1 - 1, 4):
        p.b(x, 1, -4, "blast_furnace[facing=south,lit=true]")
        p.b(x + 1, 1, -4, "anvil[facing=north]")
        p.b(x, 1, 1, "smithing_table")
    snow_roofs(p, 0.3)
    return p


# ================================================================== ЛОГИСТИКА: депо, причальная мачта, дирижабль
def logistics():
    p = P(501)
    ground(p)
    x0, x1, z0, z1, h = -14, 4, -12, 0, 9
    p.box(x0, 1, z0, x1, h, z1, "polished_blackstone_bricks", hollow=True)
    p.box(x0 + 1, 1, z0 + 1, x1 - 1, h - 1, z1 - 1, "air")
    # ворота-арки
    for gx in (-11, -4, 2):
        for dx in (-2, -1, 0, 1, 2):
            for y in range(1, 7 - (1 if abs(dx) == 2 else 0)):
                p.b(gx + dx, y, z1, "air")
        p.b(gx, 7, z1, "lantern[hanging=false]")
    # полукруглая крыша ангара
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            d = abs(z - (z0 + z1) / 2) / ((z1 - z0) / 2 + 0.5)
            y = h + int(round(4 * math.sqrt(max(0, 1 - d * d))))
            p.b(x, y, z, "waxed_weathered_cut_copper" if x % 4 == 0 else "deepslate_tiles")
    # сани-тягачи
    for gx in (-11, -4):
        for dx in (-1, 0, 1):
            for dz in range(-6, -2):
                p.b(gx + dx, 1, dz, "dark_oak_planks" if dz > -6 else "iron_block")
            p.b(gx + dx, 2, -6, "iron_block")
        p.b(gx, 2, -4, "furnace[facing=south,lit=true]")
        p.b(gx, 3, -4, "iron_bars")
    # причальная мачта
    mx, mz = 9, 8
    for y in range(1, 26):
        for dx, dz in ((-1, -1), (1, -1), (-1, 1), (1, 1)):
            p.b(mx + dx, y, mz + dz, "iron_block" if y % 5 else "polished_deepslate")
        if y % 3 == 0:
            p.b(mx, y, mz, "iron_bars")
    p.box(mx - 2, 26, mz - 2, mx + 2, 26, mz + 2, "polished_blackstone_bricks")
    p.b(mx, 27, mz, "lantern[hanging=false]")
    # дирижабль у мачты (корпус-эллипсоид из шерсти, гондола)
    ax, ay, az = mx - 12, 24, mz
    L, R = 11, 3.6
    for x in range(-L, L + 1):
        rr = R * math.sqrt(max(0, 1 - (x / (L + 0.5)) ** 2))
        for y in range(-4, 5):
            for z in range(-4, 5):
                d = math.hypot(y, z)
                if rr - 1.0 < d <= rr + 0.4:
                    p.b(ax + x, ay + y, az + z, "white_wool" if (x % 5) else "light_gray_wool")
    for x in range(-4, 4):
        for z in (-1, 0, 1):
            p.b(ax + x, ay - 6, az + z, "dark_oak_planks")
        p.b(ax + x, ay - 5, az - 1, "yellow_stained_glass_pane"); p.b(ax + x, ay - 5, az + 1, "yellow_stained_glass_pane")
    for x in (-3, 2):
        p.b(ax + x, ay - 5, az, "chain"); p.b(ax + x, ay - 4, az, "chain")
    for z in (-1, 0, 1):
        p.b(ax - L - 1, ay, az + z, "dark_oak_planks")
    p.line((ax + L, ay, az), (mx - 1, 25, mz), "chain")
    snow_roofs(p, 0.3)
    return p


ALL.update({"food_0": lambda: food(0), "food_1": lambda: food(1), "coal_mine": coal_mine, "oil_field": oil_field,
            "materials_yard": materials_yard, "salvage_site": salvage_site, "factory": factory, "logistics": logistics})


# ================================================================== ХАБЫ
def plaza(p, m=("polished_andesite", "stone_bricks", "andesite")):
    ground(p)
    for x, z in CELL:
        e = edge(x, z)
        if e > 3.5:
            p.b(x, 0, z, m[(x * 3 + z * 7) % len(m)] if math.hypot(x, z) < 14 else "snow_block")
            p.b(x, 1, z, "air")


def hub_heating():
    p = P(601)
    plaza(p)
    p.cyl(0, 0, 6, 1, 12, lambda x, y, z: "waxed_exposed_cut_copper" if y % 4 == 0 else "bricks", hollow=True, inner="air")
    for k in range(8):
        a = k / 8 * 2 * math.pi
        for y in (4, 5, 8, 9):
            p.b(round(math.cos(a) * 6), y, round(math.sin(a) * 6), "iron_bars")
            p.b(round(math.cos(a) * 5), y, round(math.sin(a) * 5), "magma_block")
    p.cyl(0, 0, 6.6, 13, 13, "polished_blackstone_bricks", hollow=False)
    p.cyl(0, 0, 3, 14, 22, lambda x, y, z: "bricks" if y % 3 else "stone_bricks", hollow=True, inner="air")
    p.b(0, 22, 0, "hay_block"); p.b(0, 23, 0, "campfire[lit=true,signal_fire=true]")
    for k in range(6):
        a = k / 6 * 2 * math.pi + math.pi / 6
        for i in range(7, 18):
            x, z = round(math.cos(a) * i), round(math.sin(a) * i)
            if not inside(x, z) or edge(x, z) < 1.5:
                break
            p.b(x, 3, z, "waxed_exposed_copper"); p.b(x, 4, z, "waxed_exposed_copper")
            if i % 4 == 0:
                p.b(x, 1, z, "polished_blackstone_wall"); p.b(x, 2, z, "polished_blackstone_wall")
    snow_roofs(p, 0.3)
    return p


def hub_institute():
    p = P(602)
    plaza(p)
    tenement(p, -11, -9, 11, 3, floors=3, axis="x", wall=("mud_bricks", "mud_brick"), door_side="south", chimneys=2)
    # колонны портика
    for x in range(-6, 7, 3):
        for y in range(1, 9):
            p.b(x, y, 5, "quartz_pillar")
    p.box(-7, 9, 4, 7, 9, 6, "smooth_quartz")
    # купол обсерватории
    p.cyl(0, -3, 5, 20, 20, "polished_deepslate", hollow=False)
    for y in range(21, 27):
        r = math.sqrt(max(0, 25 - (y - 20) ** 2))
        p.cyl(0, -3, r, y, y, "waxed_oxidized_copper" if (y % 2) else "waxed_weathered_copper", hollow=True, inner="air")
    for y in range(22, 28):
        p.b(1, y, -3, "iron_bars")
    p.b(0, 27, -3, "lightning_rod")
    snow_roofs(p, 0.3)
    return p


def hub_medical():
    p = P(603)
    plaza(p)
    tenement(p, -13, -10, 13, -2, floors=3, axis="x", wall=("white_terracotta", "white_terracotta"), roof="dark_oak", door_side="south", chimneys=3)
    tenement(p, -13, 2, -4, 11, floors=2, axis="z", wall=("white_terracotta", "white_terracotta"), roof="dark_oak", door_side="east", chimneys=1)
    # зелёный фонарь-знак над входом
    p.b(0, 9, -1, "green_stained_glass"); p.b(0, 10, -1, "sea_lantern"); p.b(0, 11, -1, "green_stained_glass")
    # сани скорой помощи
    for x in range(4, 9):
        p.b(x, 1, 6, "white_concrete"); p.b(x, 2, 6, "white_concrete" if x != 6 else "green_concrete")
    p.b(9, 1, 6, "iron_bars")
    snow_roofs(p, 0.35)
    return p


def hub_watch():
    p = P(604)
    plaza(p)
    tenement(p, -13, 0, 3, 10, floors=2, axis="x", wall=("deepslate_bricks", "deepslate_brick"), door_side="north", chimneys=2)
    # сторожевая башня с прожектором
    for y in range(1, 22):
        for dx, dz in ((-2, -2), (2, -2), (-2, 2), (2, 2)):
            p.b(8 + dx, y, -6 + dz, "polished_blackstone_bricks" if y % 5 else "iron_block")
    p.box(5, 22, -9, 11, 22, -3, "polished_blackstone_bricks")
    p.box(5, 23, -9, 11, 23, -3, "iron_bars", hollow=True)
    p.box(7, 23, -7, 9, 24, -5, "air")
    p.b(8, 23, -6, "sea_lantern"); p.b(8, 24, -6, "iron_trapdoor[facing=north,half=bottom,open=false]")
    p.box(6, 25, -8, 10, 25, -4, "deepslate_tile_slab[type=bottom]")
    for y in range(1, 22):
        p.b(8, y, -9, "ladder[facing=north]") if False else None
    snow_roofs(p, 0.3)
    return p


def hub_maintenance():
    p = P(605)
    plaza(p, ("gravel", "andesite", "cobblestone"))
    x0, x1, z0, z1, h = -12, 6, -10, 4, 7
    p.box(x0, 1, z0, x1, h, z1, "bricks", hollow=True)
    p.box(x0 + 1, 1, z0 + 1, x1 - 1, h, z1 - 1, "air")
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            d = abs(z - (z0 + z1) / 2) / ((z1 - z0) / 2 + 0.5)
            p.b(x, h + int(round(3 * math.sqrt(max(0, 1 - d * d)))), z, "waxed_weathered_cut_copper" if x % 4 == 0 else "deepslate_tiles")
    for gx in (-8, -1):
        for dx in (-2, -1, 0, 1, 2):
            for y in range(1, 6):
                p.b(gx + dx, y, z1, "air")
    for x in range(x0 + 2, x1 - 1, 3):
        p.b(x, 1, z0 + 2, "anvil[facing=north]"); p.b(x, 1, z0 + 3, "smithing_table"); p.b(x + 1, 1, z0 + 2, "grindstone[face=floor,facing=north]")
    gantry(p, 7, 14, 4, 10)
    heap(p, 10, -8, 3, 2, ("iron_block", "chain", "iron_bars", "anvil", "exposed_copper"))
    snow_roofs(p, 0.3)
    return p


def hub_fuel():
    p = P(606)
    plaza(p, ("gravel", "andesite", "coal_block"))
    tank(p, -8, -6, 5, 9)
    tank(p, 5, -8, 4, 8)
    tank(p, -6, 8, 4, 7)
    # угольный бункер на опорах
    for x in range(3, 13):
        for z in range(2, 10):
            p.b(x, 7, z, "polished_deepslate")
            if 4 <= x <= 11 and 3 <= z <= 8:
                p.b(x, 8, z, "coal_block")
                if 5 <= x <= 10 and 4 <= z <= 7:
                    p.b(x, 9, z, "coal_block")
    for x, z in ((3, 2), (12, 2), (3, 9), (12, 9)):
        for y in range(1, 7):
            p.b(x, y, z, "iron_block")
    pipe(p, [(-3, 2, -6), (1, 2, -8)])
    pipe(p, [(-6, 2, 4), (-6, 2, -1)])
    snow_roofs(p, 0.3)
    return p


def hub_comm():
    p = P(607)
    plaza(p)
    tenement(p, -13, -3, 2, 9, floors=3, axis="x", wall=("bricks", "brick"), door_side="north", chimneys=2)
    # радиомачта с громкоговорителями
    mx, mz = 8, -6
    for y in range(1, 34):
        for dx, dz in ((-1, -1), (1, -1), (-1, 1), (1, 1)):
            if y < 34 - y // 12:
                p.b(mx + dx, y, mz + dz, "iron_bars" if y % 3 else "iron_block")
        p.b(mx, y, mz, "chain" if y % 2 else "iron_bars")
    p.b(mx, 34, mz, "lightning_rod")
    for y in (14, 22):
        for dx, dz in ((2, 0), (-2, 0), (0, 2), (0, -2)):
            p.b(mx + dx, y, mz + dz, "bell[attachment=single_wall,facing=" + ("east" if dx > 0 else "west" if dx < 0 else "south" if dz > 0 else "north") + "]")
    # растяжки
    for dx, dz in ((6, 0), (-6, 0), (0, 6), (0, -5)):
        p.line((mx, 30, mz), (mx + dx, 1, mz + dz), "chain")
        p.b(mx + dx, 1, mz + dz, "polished_blackstone_bricks")
    snow_roofs(p, 0.3)
    return p


ALL.update({"hub_heating": hub_heating, "hub_institute": hub_institute, "hub_medical": hub_medical, "hub_watch": hub_watch,
            "hub_maintenance": hub_maintenance, "hub_fuel": hub_fuel, "hub_comm": hub_comm})


# ================================================================== МЕСТА ПУСТОШИ (без клетки; y=0 — земля)
def snow_patch(p, r=9):
    for x in range(-r, r + 1):
        for z in range(-r, r + 1):
            d = math.hypot(x, z)
            if d <= r:
                p.b(x, 0, z, "snow_block" if p.rnd.random() > 0.15 else "packed_ice")
                if d > r - 2 and p.rnd.random() < 0.5:
                    p.b(x, 1, z, SNOW2)


def signal(p, x, z, h=6):
    for y in range(1, h):
        p.b(x, y, z, "dark_oak_fence")
    p.b(x, h, z, "hay_block")
    p.b(x, h + 1, z, "campfire[lit=true,signal_fire=true]")


def site_wreck():
    p = P(701)
    snow_patch(p, 10)
    # опрокинутые сани каравана
    for i, (x0, z0) in enumerate(((-6, -3), (1, 2), (-2, -8))):
        for x in range(x0, x0 + 5):
            for z in range(z0, z0 + 3):
                p.b(x, 1, z, "dark_oak_planks" if (x + z) % 3 else "spruce_planks")
            p.b(x, 2, z0, "dark_oak_fence")
        p.b(x0 - 1, 1, z0 + 1, "iron_bars")
        p.b(x0 + 2, 2, z0 + 1, "barrel[facing=up]")
    p.b(0, 1, 0, "chest[facing=south]")
    heap(p, 5, -5, 3, 2, ("snow_block", "packed_ice", "spruce_planks"))
    signal(p, -9, 0)
    # задание разведчиков: журнал и два вмёрзших ящика
    p.b(4, 2, 3, "frostcity:relic[kind=journal,facing=west,n=0,done=false]")
    p.b(-3, 2, -2, "frostcity:relic[kind=cache,facing=south,n=0,done=false]")
    p.b(1, 2, -7, "frostcity:relic[kind=cache,facing=north,n=0,done=false]")
    return p


def site_airship():
    p = P(702)
    snow_patch(p, 13)
    L, R = 12, 4.2
    for x in range(-L, L + 1):
        rr = R * math.sqrt(max(0, 1 - (x / (L + 0.5)) ** 2))
        for y in range(-5, 6):
            for z in range(-5, 6):
                d = math.hypot(y, z)
                yy = y + 2 + int(x * 0.25)
                if rr - 1.0 < d <= rr + 0.4 and yy >= 1 and (x * 7 + y * 3 + z) % 5 != 0:
                    p.b(x, yy, z, "white_wool" if (x % 4) else "iron_bars")
    for x in range(-4, 4):
        for z in (-1, 0, 1):
            p.b(x, 1, z + 6, "dark_oak_planks")
    p.b(0, 2, 6, "chest[facing=north]")
    p.b(-2, 2, 6, "lantern[hanging=false]")
    signal(p, 10, 8, 7)
    p.b(2, 2, 6, "frostcity:relic[kind=journal,facing=north,n=0,done=false]")
    p.b(-5, 1, 9, "frostcity:relic[kind=beacon,facing=south,n=0,done=false]")
    return p


def site_settlement():
    p = P(703)
    snow_patch(p, 14)
    for (x0, z0) in ((-11, -9), (2, -10), (-8, 3)):
        p.box(x0, 1, z0, x0 + 6, 4, z0 + 5, "spruce_planks", hollow=True)
        p.box(x0 + 1, 1, z0 + 1, x0 + 5, 4, z0 + 4, "air")
        for i in range(4):
            for x in range(x0 - 1, x0 + 8):
                p.b(x, 5 + i, z0 + i, st("spruce", "south")) if z0 + i <= z0 + 5 - i else None
                p.b(x, 5 + i, z0 + 5 - i, st("spruce", "north")) if z0 + 5 - i > z0 + i else None
        p.b(x0 + 3, 1, z0 + 5, "air"); p.b(x0 + 3, 2, z0 + 5, "air")
        heap(p, x0 + 3, z0 + 2, 2.5, 3, ("snow_block", "powder_snow"))
    p.b(5, 1, 6, "chest[facing=west]")
    p.b(5, 1, 4, "campfire[lit=false]")
    signal(p, 0, 0, 7)
    p.b(-2, 1, -2, "frostcity:relic[kind=bell,facing=south,n=0,done=false]")
    p.b(6, 1, 5, "frostcity:relic[kind=cache,facing=west,n=0,done=false]")
    p.b(3, 1, 1, "frostcity:relic[kind=beacon,facing=south,n=0,done=false]")
    return p


def site_mine():
    p = P(704)
    snow_patch(p, 11)
    p.box(-4, 1, -4, 4, 6, 0, "cobblestone", hollow=True)
    p.box(-2, 1, -4, 2, 4, 0, "air")
    p.box(-2, 1, 0, 2, 4, 0, "air")
    for x in (-3, 3):
        for y in range(1, 6):
            p.b(x, y, 1, "spruce_log[axis=y]")
    p.box(-3, 6, 1, 3, 6, 1, "spruce_log[axis=x]")
    for z in range(1, 9):
        p.b(0, 1, z, "rail[shape=north_south]")
    p.b(1, 1, 5, "chest[facing=west]")
    heap(p, -6, 6, 3.5, 3)
    signal(p, 6, 4, 6)
    p.b(6, 1, -2, "frostcity:relic[kind=engine,facing=west,n=0,done=false]")
    for x in range(6, 2, -1):
        p.b(x, 1, 0, "iron_bars")
    p.b(-5, 1, 1, "frostcity:relic[kind=valve,facing=east,n=0,done=false]")
    p.b(5, 1, 2, "frostcity:relic[kind=valve,facing=west,n=1,done=false]")
    p.b(1, 1, -3, "frostcity:relic[kind=sample,facing=south,n=0,done=false]")
    return p


def site_oil():
    p = P(705)
    snow_patch(p, 12)
    derrick(p, 0, 0, 18)
    p.b(0, 1, 0, "black_concrete")
    for x in range(-8, -3):
        for z in range(4, 8):
            p.b(x, 0, z, "black_concrete")
    tank(p, 6, 5, 3, 5)
    p.b(3, 1, -5, "chest[facing=south]")
    signal(p, -7, -6, 6)
    # три вентиля на трубе — номера на них вперемешку, порядок узнаёт разведчик
    for x in range(-4, 5):
        p.b(x, 1, -8, "iron_bars")
    for x, n in ((-3, 2), (0, 0), (3, 1)):
        p.b(x, 1, -7, "frostcity:relic[kind=valve,facing=south,n=0,done=false]".replace("n=0", "n=%d" % n))
    p.b(-6, 1, 5, "frostcity:relic[kind=sample,facing=north,n=0,done=false]")
    return p


def site_ruins():
    p = P(706)
    snow_patch(p, 15)
    rnd = p.rnd
    for (x0, z0, x1, z1, h) in ((-13, -12, -3, -3, 16), (2, -10, 12, 0, 11), (-8, 3, 6, 12, 9)):
        for y in range(1, h):
            for x in range(x0, x1 + 1):
                for z in range(z0, z1 + 1):
                    if x in (x0, x1) or z in (z0, z1):
                        if y > h * (0.35 + 0.65 * ((math.sin(x * 1.1 + z * 0.9) + 1) / 2)):
                            continue
                        m = rnd.choice(("bricks", "cracked_stone_bricks", "mud_bricks", "stone_bricks"))
                        if (x + z) % 3 == 0 and (y - 1) % 4 in (1, 2):
                            m = "air"
                        p.b(x, y, z, m)
    p.b(-1, 1, 1, "chest[facing=east]")
    heap(p, 0, -3, 3, 3, ("bricks", "cobblestone", "snow_block", "gravel"))
    signal(p, 13, 6, 8)
    for x, z, f in ((-8, -8, "east"), (7, -5, "west"), (-1, 8, "north")):
        p.b(x, 1, z, "frostcity:relic[kind=journal,facing=south,n=0,done=false]".replace("facing=south", "facing=" + f))
    p.b(-12, 1, -11, "frostcity:relic[kind=cache,facing=east,n=0,done=false]")
    return p


def site_depot():
    p = P(707)
    snow_patch(p, 9)
    p.box(-4, 1, -3, 4, 4, 3, "dark_oak_planks", hollow=True)
    p.box(-3, 1, -2, 3, 3, 2, "air")
    p.box(-5, 5, -4, 5, 5, 4, "dark_oak_slab[type=bottom]")
    p.b(0, 1, 3, "air"); p.b(0, 2, 3, "air")
    p.b(-2, 1, 0, "chest[facing=east]")
    p.b(2, 1, -1, "barrel[facing=up]"); p.b(2, 1, 1, "barrel[facing=up]")
    for x in range(-5, 6):
        p.b(x, 6, 0, SNOW2)
    signal(p, 6, 5, 6)
    p.b(-6, 1, 1, "frostcity:relic[kind=engine,facing=east,n=0,done=false]")
    p.b(1, 1, 0, "frostcity:relic[kind=journal,facing=west,n=0,done=false]")
    return p


def site_icecave():
    """Ледяная пещера: снежный холм со входом-аркой, внутри грот из голубого и плотного льда, сосульки,
    сталагмиты, вмёрзший ящик, дневник замёрзшего путника."""
    p = P(708)
    snow_patch(p, 13)
    rnd = p.rnd
    # купол-холм
    for x in range(-11, 12):
        for z in range(-11, 12):
            for y in range(1, 10):
                d = math.sqrt(x * x + (y * 1.25) ** 2 + z * z)
                n = rnd.random() * 0.8
                if d < 10.5 + n:
                    inner = math.sqrt(x * x + ((y - 1) * 1.6) ** 2 + (z * 1.1) ** 2) < 7.2 + n * 0.5
                    if inner:
                        p.b(x, y, z, "air")
                    else:
                        shell = d > 9.4 + n
                        p.b(x, y, z, "snow_block" if shell and y > 2 else rnd.choice(("packed_ice", "packed_ice", "blue_ice", "ice")))
    # вход-арка с юга
    for z in range(6, 13):
        for x in range(-2, 3):
            for y in range(1, 5 - (1 if abs(x) == 2 else 0)):
                p.b(x, y, z, "air")
    for x in (-3, 3):
        for y in range(1, 5):
            p.b(x, y, 10, "blue_ice")
    # пол грота
    for x in range(-7, 8):
        for z in range(-7, 9):
            if x * x + z * z < 52:
                p.b(x, 0, z, rnd.choice(("packed_ice", "blue_ice", "snow_block")))
    # сосульки с потолка и сталагмиты
    for k in range(22):
        x, z = rnd.randint(-6, 6), rnd.randint(-6, 6)
        if x * x + z * z > 40:
            continue
        top = None
        for y in range(9, 1, -1):
            if p.get(x, y, z) is not None and not p.get(x, y, z).endswith(":air") and p.get(x, y - 1, z) is not None and p.get(x, y - 1, z).endswith(":air"):
                top = y - 1
                break
        if top:
            p.b(x, top, z, "frostcity:icicles")
            if rnd.random() < 0.4:
                p.b(x, top - 1, z, "frostcity:icicles")
    for x, z, h in ((-5, -2, 2), (4, -4, 3), (5, 2, 1), (-3, 4, 2)):
        for y in range(1, 1 + h):
            p.b(x, y, z, "blue_ice" if y == h else "packed_ice")
    # свет: светящиеся лишайники на стенах, сине-зелёный отблеск
    for k in range(14):
        a = rnd.random() * math.pi * 2
        y = rnd.randint(1, 5)
        x, z = round(math.cos(a) * 6.6), round(math.sin(a) * 6.6)
        if p.get(x, y, z) is not None and p.get(x, y, z).endswith(":air"):
            p.b(x, y, z, "glow_lichen[north=true]")
    p.b(0, 1, -5, "sea_lantern")
    p.b(0, 2, -5, "blue_ice")
    # находки разведчиков и сундук
    p.b(-4, 1, -4, "frostcity:relic[kind=journal,facing=east,n=0,done=false]")
    p.b(3, 1, -5, "frostcity:relic[kind=cache,facing=south,n=0,done=false]")
    p.b(-5, 1, 3, "frostcity:relic[kind=cache,facing=east,n=0,done=false]")
    p.b(2, 1, 4, "chest[facing=west]")
    signal(p, 9, 9, 5)
    return p


ALL.update({"site_wreck": site_wreck, "site_airship": site_airship, "site_settlement": site_settlement, "site_mine": site_mine,
            "site_oil": site_oil, "site_ruins": site_ruins, "site_depot": site_depot, "site_icecave": site_icecave})


DIRS = {"north": (0, 0, -1), "south": (0, 0, 1), "west": (-1, 0, 0), "east": (1, 0, 0), "up": (0, 1, 0), "down": (0, -1, 0)}
SOLID_SKIP = ("air", "light", "pane", "bars", "fence", "wall", "chain", "lantern", "campfire", "door", "trapdoor", "rod", "snow[", "torch",
              "frostcity:icicles", "frostcity:gas_lamp", "frostcity:warm_window", "frostcity:cornice", "frostcity:heat_vent", "slab", "stairs", "carpet")


def solid(s):
    return s is not None and not any(t in s for t in SOLID_SKIP)


def dress(p, name):
    """Отделка шаблона блоками мода: соединения паропроводов, закопчённый кирпич, сосульки под карнизами,
    решётки тепловодов в мостовой, шестерни на стенах генератора."""
    rnd = random.Random(hash(name) & 0xffff)
    e = p.e
    # паропроводы: соединения с соседними трубами и сплошными блоками
    for (x, y, z), s in list(e.items()):
        if not s.startswith("frostcity:steam_pipe"):
            continue
        props = []
        for d, (dx, dy, dz) in DIRS.items():
            n = e.get((x + dx, y + dy, z + dz))
            ok = n is not None and (n.startswith("frostcity:steam_pipe") or n.startswith("frostcity:chimney") or n.startswith("frostcity:smokestack")
                                    or n.startswith("frostcity:gen_valve") or n.startswith("frostcity:steam_whistle")
                                    or n.startswith("frostcity:boiler_tank") or solid(n))
            props.append(f"{d}={'true' if ok else 'false'}")
        e[(x, y, z)] = "frostcity:steam_pipe[" + ",".join(props) + "]"
    city = not name.startswith("site_")
    if not city:
        return
    # закопчённый кирпич: у верха стен и вокруг труб
    for (x, y, z), s in list(e.items()):
        if s == "minecraft:bricks" and rnd.random() < (0.18 + min(0.4, y / 60)):
            e[(x, y, z)] = "frostcity:soot_bricks"
    # сосульки под карнизами и краями крыш
    for (x, y, z), s in list(e.items()):
        if y < 4 or not ("stairs" in s or "slab" in s or "cornice" in s):
            continue
        below = e.get((x, y - 1, z))
        if below is not None and not below.endswith(":air"):
            continue
        if rnd.random() < 0.32:
            e[(x, y - 1, z)] = "frostcity:icicles"
    # решётки тепловодов в мостовой генератора и хабов
    if name == "generator" or name.startswith("hub_"):
        for (x, y, z), s in list(e.items()):
            if y == 0 and solid(s) and (x, 1, z) not in e and rnd.random() < 0.012:
                e[(x, 1, z)] = "frostcity:heat_vent"
    # шестерни-украшения на стенах генератора
    if name == "generator":
        for (x, y, z), s in list(e.items()):
            if not (5 <= y <= 14) or not solid(s) or rnd.random() > 0.02:
                continue
            for d, (dx, dy, dz) in DIRS.items():
                if dy or (x + dx, y, z + dz) in e:
                    continue
                e[(x + dx, y, z + dz)] = f"frostcity:gear_ornament[facing={d}]"
                break


def write(p, name):
    dress(p, name)
    os.makedirs(OUT, exist_ok=True)
    pal, idx, rows = [], {}, []
    for (x, y, z), s in sorted(p.e.items(), key=lambda q: (q[0][1], q[0][0], q[0][2])):
        if not name.startswith(("site_", "wild_")) and not inside(x, z):
            continue
        if s not in idx:
            idx[s] = len(pal)
            pal.append(s)
        rows.append(f"{x} {y} {z} {idx[s]}")
    with gzip.open(os.path.join(OUT, name + ".txt.gz"), "wt", encoding="utf-8") as f:
        f.write(f"{len(pal)}\n")
        f.write("\n".join(pal) + "\n")
        f.write("\n".join(rows) + "\n")
    return len(rows)


if __name__ == "__main__":
    import city2
    import sites2
    for n, fn in {**ALL, **city2.TEMPLATES, **sites2.ALL}.items():   # новые кварталы (city2) заменяют старые с тем же именем
        print(n, write(fn(), n))
