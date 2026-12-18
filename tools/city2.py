"""Город Стужи — новая архитектура районов: плотные многоэтажные кварталы вместо отдельных домиков.

Каждая клетка-гекс застраивается сплошным массивом: участки делятся проулками, на каждом — здание из «набора»
(цоколь, этажи с пилястрами и окнами, карнизы, крыша-мансарда/двускатная/плоская с баками и трубами), между
корпусами — переходы на высоте, на крышах снег. Окна светятся тёплым светом не все — город живёт.
Стиль свой: закопчённый кирпич, тёмный камень, сизо-бирюзовая медь крыш, латунь.
"""
import math
import random

from hexlib import CELL, edge, inside
from structures import P, st, slab, SNOW1, SNOW2, ground, lamp, snow_roofs

FACES = ("north", "south", "east", "west")
WALLS = [  # (стена, ступени/плиты, пилястра)
    ("frostcity:soot_bricks", "frostcity:soot_brick", "polished_blackstone_bricks"),
    ("deepslate_bricks", "deepslate_brick", "frostcity:soot_bricks"),
    ("bricks", "brick", "deepslate_bricks"),
    ("deepslate_bricks", "deepslate_brick", "polished_blackstone_bricks"),
    ("frostcity:frost_bricks", "frostcity:frost_brick", "polished_blackstone_bricks"),
    ("frostcity:soot_bricks", "frostcity:soot_brick", "deepslate_tiles"),
]
ROOFS = ["oxidized_cut_copper", "weathered_cut_copper", "oxidized_cut_copper", "deepslate_tile", "exposed_cut_copper"]


def roof_stairs(m, f, half="bottom"):
    m2 = m if not m.endswith("_cut_copper") else m
    return st("waxed_" + m2 if "copper" in m2 and not m2.startswith("waxed") else m2, f, half)


def roof_block(m):
    if "copper" in m and not m.startswith("waxed"):
        return "waxed_" + m
    return m + "s" if m == "deepslate_tile" else m


def roof_slab(m, t="bottom"):
    base = ("waxed_" + m) if "copper" in m and not m.startswith("waxed") else m
    return slab(base, t)


# ------------------------------------------------------------------ здание
def building(p, x0, z0, x1, z1, floors, style, roof="mansard", rnd=None, shopfront=True, lit_chance=0.62, roofs=None):
    """Корпус на участке [x0..x1]×[z0..z1] (включительно). Этаж 4 блока, цоколь 5."""
    rnd = rnd or p.rnd
    wall, wm, pil = style
    base_h = 5
    top = base_h + floors * 4                      # первый блок крыши
    W, D = x1 - x0, z1 - z0
    wide = rnd.random() < 0.3
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            per = x in (x0, x1) or z in (z0, z1)
            corner = x in (x0, x1) and z in (z0, z1)
            # шаг пилястр вдоль фасада
            along = (x - x0) if z in (z0, z1) else (z - z0)
            pilaster = corner or along % 4 == 0
            for y in range(1, top):
                if not per:
                    # перекрытия этажей и пустые комнаты
                    p.b(x, y, z, "spruce_planks" if (y - base_h) % 4 == 0 and y >= base_h else "air")
                    continue
                if y < base_h:                     # цоколь: тёмный камень, арки, витрины
                    if pilaster:
                        p.b(x, y, z, pil)
                    elif y == base_h - 1:
                        p.b(x, y, z, "polished_blackstone_bricks")
                    elif shopfront and y in (2, 3) and rnd.random() < 0.8:
                        p.b(x, y, z, "frostcity:warm_window" if rnd.random() < 0.75 else "gray_stained_glass_pane")
                    else:
                        p.b(x, y, z, "polished_deepslate" if y == 1 else "deepslate_tiles")
                    continue
                fy = (y - base_h) % 4
                if pilaster:
                    p.b(x, y, z, pil)
                elif fy == 0:
                    p.b(x, y, z, "polished_blackstone_bricks" if rnd.random() < 0.15 else wall)   # межэтажный пояс
                elif fy in (1, 2) and not corner and (along % 4 == 2 or (wide and along % 4 in (1, 3))):
                    if fy == 1:
                        lit_now = rnd.random() < lit_chance
                        p.b(x, y, z, "frostcity:warm_window" if lit_now else "black_stained_glass")
                        p.b(x, y + 1, z, "frostcity:warm_window" if lit_now else "black_stained_glass")
                elif fy == 2 and not corner and (along % 4 == 2 or (wide and along % 4 in (1, 3))):
                    pass
                else:
                    p.b(x, y, z, wall)
    # пояс-карниз над цоколем и под крышей (на стене, без выноса за участок)
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if x in (x0, x1) or z in (z0, z1):
                p.b(x, base_h, z, "polished_blackstone_bricks")
                p.b(x, top - 1, z, "polished_blackstone_bricks" if (x + z) % 2 else "frostcity:cornice")
    # двери посередине длинных сторон
    for z, f in ((z0, "north"), (z1, "south")):
        mx = (x0 + x1) // 2
        p.b(mx, 1, z, "iron_door[facing=%s,half=lower]" % f)
        p.b(mx, 2, z, "iron_door[facing=%s,half=upper]" % f)
        p.b(mx, 3, z, "polished_blackstone_bricks")
        p.b(mx, 4, z, "frostcity:gas_lamp")
    rm = rnd.choice(roofs or ROOFS)
    if roof == "mansard":
        mansard(p, x0, z0, x1, z1, top, rm, rnd)
    elif roof == "gable":
        gable(p, x0, z0, x1, z1, top, rm, rnd)
    else:
        flat(p, x0, z0, x1, z1, top, rnd)
    return top


def mansard(p, x0, z0, x1, z1, y, m, rnd):
    """Мансарда: крутой скат в два яруса, слуховые окна, плоская верхушка с трубами."""
    k = 0
    while x0 + k < x1 - k and z0 + k < z1 - k and k < 3:
        for x in range(x0 + k, x1 - k + 1):
            for z in range(z0 + k, z1 - k + 1):
                if x in (x0 + k, x1 - k) or z in (z0 + k, z1 - k):
                    f = "south" if z == z0 + k else "north" if z == z1 - k else "east" if x == x0 + k else "west"
                    if x in (x0 + k, x1 - k) and z in (z0 + k, z1 - k):
                        p.b(x, y + k, z, roof_block(m))
                    elif k == 1 and (x + z) % 5 == 0:
                        p.b(x, y + k, z, "frostcity:warm_window" if rnd.random() < 0.5 else "glass")   # слуховое окно
                    else:
                        p.b(x, y + k, z, roof_stairs(m, f))
                else:
                    p.b(x, y + k, z, "air" if k < 2 else roof_block(m))
        k += 1
    for x in range(x0 + k, x1 - k + 1):
        for z in range(z0 + k, z1 - k + 1):
            p.b(x, y + k - 1, z, roof_block(m))
    chimneys(p, x0 + k, z0 + k, x1 - k, z1 - k, y + k, rnd)


def gable(p, x0, z0, x1, z1, y, m, rnd):
    """Двускатная крыша вдоль длинной оси, фронтоны из кирпича."""
    along_x = (x1 - x0) >= (z1 - z0)
    a0, a1 = (z0, z1) if along_x else (x0, x1)
    half = (a1 - a0) // 2
    for i in range(half + 1):
        for t in range((x0 if along_x else z0), (x1 if along_x else z1) + 1):
            for side in (0, 1):
                c = a0 + i if side == 0 else a1 - i
                f = ("south" if side == 0 else "north") if along_x else ("east" if side == 0 else "west")
                x, z = (t, c) if along_x else (c, t)
                end = t in ((x0, x1) if along_x else (z0, z1))
                p.b(x, y + i, z, "frostcity:soot_bricks" if end and i < half else roof_stairs(m, f))
        if a0 + i >= a1 - i:
            break
    mid = (a0 + a1) / 2
    for t in range((x0 if along_x else z0), (x1 if along_x else z1) + 1):
        if (a1 - a0) % 2 == 0:
            x, z = (t, int(mid)) if along_x else (int(mid), t)
            p.b(x, y + half, z, roof_slab(m))
    cx, cz = ((x0 + x1) // 2, int(mid)) if along_x else (int(mid), (z0 + z1) // 2)
    for dx in (-(x1 - x0) // 3, (x1 - x0) // 3) if along_x else (0,):
        for dz in (0,) if along_x else (-(z1 - z0) // 3, (z1 - z0) // 3):
            chimney(p, cx + dx, cz + dz, y + half, 3 + rnd.randint(0, 2))


def flat(p, x0, z0, x1, z1, y, rnd):
    """Плоская крыша с парапетом, баком на сваях, вентиляцией и световым фонарём."""
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            p.b(x, y, z, "polished_deepslate" if x in (x0, x1) or z in (z0, z1) else "smooth_stone")
            if x in (x0, x1) or z in (z0, z1):
                p.b(x, y + 1, z, "polished_blackstone_wall")
    if x1 - x0 >= 6 and z1 - z0 >= 6:
        tx, tz = x0 + 2 + rnd.randint(0, max(0, x1 - x0 - 6)), z0 + 2 + rnd.randint(0, max(0, z1 - z0 - 6))
        for dx in (0, 2):
            for dz in (0, 2):
                p.b(tx + dx, y + 1, tz + dz, "spruce_fence")
                p.b(tx + dx, y + 2, tz + dz, "spruce_fence")
        p.box(tx, y + 3, tz, tx + 2, y + 5, tz + 2, lambda X, Y, Z: "spruce_planks" if Y == y + 5 else "barrel[facing=up]" if (X + Z) % 2 else "stripped_spruce_wood")
    chimneys(p, x0 + 1, z0 + 1, x1 - 1, z1 - 1, y + 1, rnd)
    if rnd.random() < 0.6:
        p.b((x0 + x1) // 2, y + 1, (z0 + z1) // 2, "frostcity:heat_vent")


def chimney(p, x, z, y, h):
    for k in range(h):
        p.b(x, y + k, z, "frostcity:chimney[top=%s]" % ("true" if k == h - 1 else "false"))


def chimneys(p, x0, z0, x1, z1, y, rnd, n=None):
    if x1 < x0 or z1 < z0:
        return
    n = n if n is not None else 1 + rnd.randint(0, 2)
    for _ in range(n):
        chimney(p, rnd.randint(x0, x1), rnd.randint(z0, z1), y, 2 + rnd.randint(0, 3))


# ------------------------------------------------------------------ участки
def pack(rnd, wmin=8, wmax=13, margin=3.2, gap=2, tries=900, alleys=()):
    """Плотная упаковка прямоугольных участков в клетку: сначала крупные, потом добивка мелкими."""
    ok = {(x, z) for x, z in CELL if edge(x, z) >= margin and not any(f(x, z) for f in alleys)}
    used = set()
    out = []
    for size_pass in range(3):
        hi = wmax - size_pass * 2
        lo = max(5, wmin - size_pass * 2)
        for _ in range(tries):
            w, d = rnd.randint(lo, max(lo, hi)), rnd.randint(lo, max(lo, hi))
            x0, z0 = rnd.randint(-20, 20 - w), rnd.randint(-18, 18 - d)
            x1, z1 = x0 + w - 1, z0 + d - 1
            cells = [(x, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1)]
            if any(c not in ok or c in used for c in cells):
                continue
            # проулок вокруг
            halo = [(x, z) for x in range(x0 - gap, x1 + gap + 1) for z in range(z0 - gap, z1 + gap + 1)]
            if any(c in used for c in halo):
                continue
            out.append((x0, z0, x1, z1))
            used.update(cells)
    out.sort(key=lambda l: (l[0] + l[2]) + (l[1] + l[3]))
    return out


def lots(interior, rnd, min_w=7, max_w=14, gap=2):
    """Разбить прямоугольник на участки (рекурсивно), между ними проулки gap блоков."""
    out = []

    def split(x0, z0, x1, z1, depth=0):
        w, d = x1 - x0 + 1, z1 - z0 + 1
        if (w <= max_w and d <= max_w) or depth > 6:
            if w >= min_w - 1 and d >= min_w - 1:
                out.append((x0, z0, x1, z1))
            return
        if w >= d:
            c = x0 + rnd.randint(min_w, max(min_w, w - min_w - gap))
            split(x0, z0, c - 1, z1, depth + 1)
            split(c + gap, z0, x1, z1, depth + 1)
        else:
            c = z0 + rnd.randint(min_w, max(min_w, d - min_w - gap))
            split(x0, z0, x1, c - 1, depth + 1)
            split(x0, c + gap, x1, z1, depth + 1)
    split(*interior)
    return out


def fits(x0, z0, x1, z1, margin=3.6):
    for x in (x0, x1):
        for z in (z0, z1):
            if not inside(x, z) or edge(x, z) < margin:
                return False
    for x in range(x0, x1 + 1, 2):
        for z in (z0, z1):
            if not inside(x, z) or edge(x, z) < margin:
                return False
    for z in range(z0, z1 + 1, 2):
        for x in (x0, x1):
            if not inside(x, z) or edge(x, z) < margin:
                return False
    return True


def shrink_to_fit(l, margin=3.6):
    x0, z0, x1, z1 = l
    for _ in range(8):
        if fits(x0, z0, x1, z1, margin):
            return (x0, z0, x1, z1)
        # отрезаем сторону, которая вылезает сильнее
        cands = []
        for side in range(4):
            nx0, nz0, nx1, nz1 = x0 + (side == 0), z0 + (side == 1), x1 - (side == 2), z1 - (side == 3)
            bad = sum(1 for x in range(nx0, nx1 + 1, 2) for z in (nz0, nz1) if not inside(x, z) or edge(x, z) < margin) + \
                  sum(1 for z in range(nz0, nz1 + 1, 2) for x in (nx0, nx1) if not inside(x, z) or edge(x, z) < margin)
            cands.append((bad, side))
        side = min(cands)[1]
        if side == 0: x0 += 1
        elif side == 1: z0 += 1
        elif side == 2: x1 -= 1
        else: z1 -= 1
        if x1 - x0 < 4 or z1 - z0 < 4:
            return None
    return (x0, z0, x1, z1) if fits(x0, z0, x1, z1, margin) else None


def paved(p, kind="city"):
    """Мостовая: улица по краю клетки — брусчатка с колеёй, внутри — проулки из камня, снег у стен."""
    ground(p, inner="stone_bricks" if kind == "city" else "snow_block", lamps=True)
    for x, z in CELL:
        if edge(x, z) >= 3.5:
            v = p.rnd.random()
            p.b(x, 0, z, "cobblestone" if v < 0.35 else "stone_bricks" if v < 0.7 else "andesite" if v < 0.85 else "packed_ice")
            if p.rnd.random() < 0.22:
                p.b(x, 1, z, SNOW1)


def skybridges(p, built, rnd, n=2):
    """Переходы между соседними корпусами на высоте: железный настил, перила, фонарь."""
    made = 0
    for i, a in enumerate(built):
        for b in built[i + 1:]:
            if made >= n:
                return
            (ax0, az0, ax1, az1, ah), (bx0, bz0, bx1, bz1, bh) = a, b
            y = min(ah, bh) - 3
            if y < 8:
                continue
            # соседи по x через проулок
            if 1 <= bx0 - ax1 <= 3 and max(az0, bz0) + 1 < min(az1, bz1) - 1:
                z = (max(az0, bz0) + min(az1, bz1)) // 2
                for x in range(ax1, bx0 + 1):
                    p.b(x, y, z, "frostcity:riveted_plate")
                    p.b(x, y + 1, z - 1, "iron_bars"); p.b(x, y + 1, z + 1, "iron_bars")
                    p.b(x, y + 1, z, "air"); p.b(x, y + 2, z, "air")
                p.b((ax1 + bx0) // 2, y - 1, z, "frostcity:gas_lamp")
                made += 1
            elif 1 <= bz0 - az1 <= 3 and max(ax0, bx0) + 1 < min(ax1, bx1) - 1:
                x = (max(ax0, bx0) + min(ax1, bx1)) // 2
                for z in range(az1, bz0 + 1):
                    p.b(x, y, z, "frostcity:riveted_plate")
                    p.b(x - 1, y + 1, z, "iron_bars"); p.b(x + 1, y + 1, z, "iron_bars")
                    p.b(x, y + 1, z, "air"); p.b(x, y + 2, z, "air")
                p.b(x, y - 1, (az1 + bz0) // 2, "frostcity:gas_lamp")
                made += 1


# ------------------------------------------------------------------ районы
# облик кварталов по фракции (идея 6): стены, крыши, формы крыш
STYLES = {
    "eng": ([("polished_andesite", "polished_andesite", "frostcity:riveted_plate"), ("smooth_stone", "smooth_stone", "frostcity:riveted_plate"),
             ("light_gray_terracotta", "stone", "polished_deepslate")], ["oxidized_cut_copper", "weathered_cut_copper"], ["flat", "flat", "mansard"]),
    "hearth": ([("stripped_spruce_wood", "spruce", "spruce_log"), ("spruce_planks", "spruce", "stripped_dark_oak_wood"),
                ("stripped_dark_oak_wood", "dark_oak", "spruce_log")], ["deepslate_tile"], ["gable", "gable", "mansard"]),
    "ward": ([("stone_bricks", "stone_brick", "polished_blackstone_bricks"), ("deepslate_bricks", "deepslate_brick", "deepslate_tiles"),
              ("polished_blackstone_bricks", "polished_blackstone_brick", "chiseled_polished_blackstone")], ["deepslate_tile"], ["flat", "mansard"]),
}


def housing2(v, floors_rng=None, style=None, seed=9100):
    """Жилой квартал: 3–6 корпусов по 3–6 этажей, мансарды и плоские крыши с баками, переходы между корпусами.
    floors_rng — этажность (высокие варианты — идея 1), style — облик фракции (идея 6)."""
    p = P(seed + v)
    rnd = p.rnd
    paved(p)
    floors_rng = floors_rng or [(2, 3), (3, 5), (4, 6)][v % 3]
    walls, roofs, shapes = STYLES[style] if style else (WALLS, None, ["mansard", "mansard", "gable", "flat"])
    built = []
    oz = rnd.choice((-1, 0, 1)) * 3
    alleys = (lambda x, z: abs(z - oz) <= 1, lambda x, z: abs(x - (5 if v % 2 else -5)) <= 1 and z > oz)
    for l in pack(rnd, 6, 11, gap=0, alleys=alleys, tries=1500):
        x0, z0, x1, z1 = l
        fl = rnd.randint(*floors_rng)
        st_ = rnd.choice(walls)
        roof = rnd.choice(shapes)
        top = building(p, x0, z0, x1, z1, fl, st_, roof, rnd, roofs=roofs)
        built.append((x0, z0, x1, z1, top))
    skybridges(p, built, rnd, n=2 + v % 2)
    snow_roofs(p, 0.7)
    return p


def old_quarter(v):
    """Старый город у генератора: низкие кирпичные дома с крутыми крышами, плотно, как у первых поселенцев."""
    p = P(9300 + v)
    rnd = p.rnd
    paved(p)
    built = []
    for l in pack(rnd, 5, 8, gap=0, alleys=(lambda x, z: abs(z) <= 1, lambda x, z: abs(x) <= 1 and z < 0), tries=1500):
        x0, z0, x1, z1 = l
        style = rnd.choice(WALLS[:4])
        top = building(p, x0, z0, x1, z1, rnd.randint(1, 2), style, rnd.choice(["gable", "gable", "mansard"]), rnd, lit_chance=0.7)
        built.append((x0, z0, x1, z1, top))
    snow_roofs(p, 0.8)
    return p


def greenhouse_hall(p, x0, z0, x1, z1, rnd):
    """Теплица-оранжерея: кирпичный цоколь, стеклянный свод на медных арках, внутри грядки и лампы-обогреватели."""
    along_x = (x1 - x0) >= (z1 - z0)
    a0, a1 = (z0, z1) if along_x else (x0, x1)
    r = (a1 - a0) / 2
    c = (a0 + a1) / 2
    for t in range((x0 if along_x else z0), (x1 if along_x else z1) + 1):
        rib = (t - (x0 if along_x else z0)) % 4 == 0
        for a in range(a0, a1 + 1):
            x, z = (t, a) if along_x else (a, t)
            p.b(x, 1, z, "frostcity:soot_bricks" if a in (a0, a1) else ("farmland[moisture=7]" if (a - a0) % 3 else "water"))
            if a not in (a0, a1) and (a - a0) % 3:
                p.b(x, 2, z, rnd.choice(["wheat[age=7]", "carrots[age=7]", "potatoes[age=7]", "beetroots[age=3]"]))
            hgt = int(round(math.sqrt(max(0.0, r * r - (a - c) ** 2)) * 1.1)) + 3
            for y in range(2, hgt + 1):
                edge_ = abs(a - c) >= r - 0.6 or y >= hgt - 0
                if a in (a0, a1) or y == hgt:
                    p.b(x, y, z, "waxed_oxidized_cut_copper" if rib else "glass")
                elif y > 2 and (a - a0) % 3 == 0 and y == hgt - 1 and rib:
                    p.b(x, y, z, "frostcity:gas_lamp")
    for t in ((x0 if along_x else z0), (x1 if along_x else z1)):
        for a in range(a0, a1 + 1):
            hgt = int(round(math.sqrt(max(0.0, r * r - (a - c) ** 2)) * 1.1)) + 3
            for y in range(1, hgt + 1):
                x, z = (t, a) if along_x else (a, t)
                p.b(x, y, z, "waxed_oxidized_cut_copper" if a in (a0, a1) or y == hgt else "glass")


def silo(p, x, z, h, rnd):
    p.cyl(x, z, 2.4, 1, h, lambda X, Y, Z: "waxed_weathered_cut_copper" if Y % 4 == 0 else "frostcity:riveted_plate")
    p.cyl(x, z, 2.4, h + 1, h + 1, "waxed_oxidized_cut_copper", hollow=False)
    p.cyl(x, z, 1.4, h + 2, h + 2, roof_slab("oxidized_cut_copper"), hollow=False)


def food2(v):
    """Продовольственный: ряды оранжерей, силосы, склад-холодильник."""
    p = P(9500 + v)
    rnd = p.rnd
    paved(p, "farm")
    for i, l in enumerate(pack(rnd, 8, 16)):
        x0, z0, x1, z1 = l
        if i % 3 == 2 and x1 - x0 >= 6 and z1 - z0 >= 6:
            silo(p, x0 + 3, z0 + 3, 12 + rnd.randint(0, 6), rnd)
            if x1 - x0 >= 11:
                silo(p, x1 - 3, z0 + 3, 10 + rnd.randint(0, 6), rnd)
            if z1 - z0 >= 10:
                building(p, x0, z0 + 7, x1, z1, 1, WALLS[1], "gable", rnd, lit_chance=0.4)
        else:
            greenhouse_hall(p, x0, z0, x1, z1, rnd)
    snow_roofs(p, 0.35)
    return p


def sawtooth_hall(p, x0, z0, x1, z1, h, rnd):
    """Цех с пилообразной крышей (световые фонари), закопчённые стены, ворота."""
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            per = x in (x0, x1) or z in (z0, z1)
            for y in range(1, h + 1):
                if per:
                    pil = (x - x0) % 4 == 0 or (z - z0) % 4 == 0
                    p.b(x, y, z, "polished_blackstone_bricks" if pil else ("frostcity:warm_window" if y in (h - 3, h - 2) and rnd.random() < 0.7 else "frostcity:soot_bricks"))
                else:
                    p.b(x, y, z, "air")
    for x in range(x0, x1 + 1):
        k = (x - x0) % 5
        for z in range(z0, z1 + 1):
            p.b(x, h + 1 + k // 2, z, "glass" if k == 4 else roof_stairs("weathered_cut_copper", "west") if k < 4 else "glass")
            if k == 4:
                for y in range(h + 1, h + 3):
                    p.b(x, y, z, "glass")
    mz = (z0 + z1) // 2
    for y in range(1, 5):
        for z in range(mz - 2, mz + 3):
            p.b(x0, y, z, "air" if y < 4 else "iron_bars")


def smokestack(p, x, z, h):
    for y in range(1, h + 1):
        p.b(x, y, z, "frostcity:smokestack[top=%s]" % ("true" if y == h else "false"))


def crane(p, x, z, h, along_x, rnd):
    """Портальный кран-укосина: решётчатая мачта, стрела, крюк на цепи."""
    for y in range(1, h + 1):
        p.b(x, y, z, "iron_bars" if y % 2 else "frostcity:riveted_plate")
    L = 9
    for i in range(-3, L + 1):
        X, Z = (x + i, z) if along_x else (x, z + i)
        p.b(X, h + 1, Z, "frostcity:riveted_plate" if i % 3 == 0 else "iron_bars")
    X, Z = (x + L - 1, z) if along_x else (x, z + L - 1)
    for y in range(h - 5, h + 1):
        p.b(X, y, Z, "chain")
    p.b(X, h - 6, Z, "frostcity:gear_ornament")
    p.b(x - (3 if along_x else 0), h + 2, z - (0 if along_x else 3), "frostcity:boiler_tank")


def factory2(v=0):
    """Промышленный: цеха с пилообразной крышей, высокие трубы, кран, паропроводы."""
    p = P(9700 + v)
    rnd = p.rnd
    paved(p)
    for i, l in enumerate(pack(rnd, 9, 17)):
        x0, z0, x1, z1 = l
        h = 9 + rnd.randint(0, 5)
        sawtooth_hall(p, x0, z0, x1, z1, h, rnd)
        smokestack(p, x0 + 1, z0 + 1, h + 14 + rnd.randint(0, 8))
        if i % 2 == 0 and x1 - x0 >= 10:
            crane(p, x1 - 1, z1 - 1, h + 8, rnd.random() < 0.5, rnd)
    snow_roofs(p, 0.5)
    return p


def logistics2(v=0):
    """Логистический: депо с арочной крышей, рельсы, мачта небесного пути, штабеля ящиков, кран."""
    p = P(9900 + v)
    rnd = p.rnd
    paved(p)
    ls = pack(rnd, 9, 18)
    for i, (x0, z0, x1, z1) in enumerate(ls):
        if i == 0:
            # мачта небесного пути
            cx, cz = (x0 + x1) // 2, (z0 + z1) // 2
            for y in range(1, 30):
                for dx, dz in ((-1, -1), (1, -1), (-1, 1), (1, 1)):
                    p.b(cx + dx, y, cz + dz, "iron_bars" if y % 3 else "frostcity:riveted_plate")
            p.box(cx - 3, 30, cz - 3, cx + 3, 30, cz + 3, "frostcity:riveted_plate")
            p.b(cx, 31, cz, "frostcity:cable_pylon")
            for k in range(-3, 4):
                p.b(cx + k, 31, cz - 3, "iron_bars"); p.b(cx + k, 31, cz + 3, "iron_bars")
            continue
        building(p, x0, z0, x1, z1, rnd.randint(1, 2), WALLS[rnd.randint(0, 2)], "gable", rnd, lit_chance=0.5)
        for x in range(x0, x1 + 1, 3):
            if z1 + 2 <= 16:
                p.b(x, 1, z1 + 1, "barrel[facing=up]" if rnd.random() < 0.5 else "spruce_planks")
    for x, z in CELL:
        if 3.6 <= edge(x, z) < 4.6 and (x + z) % 2 == 0:
            p.b(x, 1, z, "rail[shape=north_south]" if abs(x) < abs(z) else "rail[shape=east_west]")
    snow_roofs(p, 0.5)
    return p


def courtyard(v):
    """Квартал-каре: сплошной периметр корпусов вокруг двора с жаровней; арка-проезд с юга."""
    p = P(9200 + v)
    rnd = p.rnd
    paved(p)
    X, Z, d = 10, 11, 6
    fl = 3 + v % 2
    sides = [(-X, -Z, X, -Z + d), (-X, Z - d, X, Z), (-X, -Z + d + 1, -X + d, Z - d - 1), (X - d, -Z + d + 1, X, Z - d - 1)]
    built = []
    for i, (x0, z0, x1, z1) in enumerate(sides):
        # каждую сторону — 2–3 корпуса впритык разной высоты
        along_x = x1 - x0 > z1 - z0
        a0, a1 = (x0, x1) if along_x else (z0, z1)
        pool = list(range(a0 + 5, a1 - 4))
        cuts = sorted(rnd.sample(pool, min(len(pool), 2 if a1 - a0 > 16 else 1))) if pool else []
        segs = [a0] + cuts + [a1 + 1]
        for j in range(len(segs) - 1):
            s0, s1 = segs[j], segs[j + 1] - 1
            if s1 - s0 < 3:
                continue
            bx0, bz0, bx1, bz1 = (s0, z0, s1, z1) if along_x else (x0, s0, x1, s1)
            top = building(p, bx0, bz0, bx1, bz1, fl + rnd.randint(-1, 1), rnd.choice(WALLS), rnd.choice(["mansard", "gable", "mansard"]), rnd)
            built.append((bx0, bz0, bx1, bz1, top))
    # арка в южном корпусе
    for x in range(-1, 2):
        for y in range(1, 5):
            for z in range(Z - d, Z + 1):
                p.b(x, y, z, "air")
        for z in range(Z - d, Z + 1):
            p.b(x, 5, z, "polished_blackstone_bricks")
    p.b(-2, 4, Z, "frostcity:gas_lamp"); p.b(2, 4, Z, "frostcity:gas_lamp")
    # двор: жаровня, скамьи, снег
    for x in range(-X + d + 1, X - d):
        for z in range(-Z + d + 1, Z - d):
            p.b(x, 0, z, "stone_bricks" if (x + z) % 3 else "cobblestone")
    p.b(0, 1, 0, "campfire[lit=true]")
    for dx, dz, f in ((-2, 0, "east"), (2, 0, "west"), (0, -2, "south"), (0, 2, "north")):
        p.b(dx, 1, dz, st("spruce", f))
    snow_roofs(p, 0.7)
    return p


def towers(v):
    """Высотный квартал: центральная башня-доходный дом (8–9 этажей) с медным шпилем и низкие корпуса вокруг."""
    p = P(9400 + v)
    rnd = p.rnd
    paved(p)
    top = building(p, -5, -5, 5, 5, 8 + v % 2, WALLS[0], "flat", rnd)
    # шпиль-мачта с фонарём
    for y in range(top + 1, top + 9):
        p.b(0, y, 0, "frostcity:riveted_plate" if y < top + 4 else "lightning_rod")
    p.b(0, top + 4, 0, "frostcity:gas_lamp")
    built = [(-5, -5, 5, 5, top)]
    for l in pack(rnd, 6, 9, gap=0, alleys=(lambda x, z: max(abs(x), abs(z)) <= 7,), tries=1500):
        x0, z0, x1, z1 = l
        t2 = building(p, x0, z0, x1, z1, rnd.randint(2, 4), rnd.choice(WALLS), rnd.choice(["mansard", "gable"]), rnd)
        built.append((x0, z0, x1, z1, t2))
    skybridges(p, built, rnd, n=3)
    snow_roofs(p, 0.7)
    return p


def generator2():
    """Генератор: прежний барабан с залом (его использует механика) + высокая корона — светящееся кольцо ядра,
    клёпаная башня, четыре дымовые трубы. Ориентир, видный из любой точки кратера."""
    import structures
    p = structures.ALL["generator"]()
    p.rnd = random.Random(77)
    y0 = 42
    for y in range(y0, y0 + 22):
        r = 4.2 if y < y0 + 16 else 3.2
        band = y0 + 9 <= y <= y0 + 12
        p.cyl(0, 0, r, y, y, lambda X, Y, Z: ("orange_stained_glass" if band else
              "frostcity:riveted_plate" if (Y - y0) % 5 else "waxed_oxidized_cut_copper"), hollow=True, inner="air")
    # светящееся ядро внутри стекла и венец-кольцо на кронштейнах
    p.cyl(0, 0, 2.4, y0 + 9, y0 + 12, "shroomlight", hollow=False)
    for y in (y0 + 8, y0 + 13):
        p.cyl(0, 0, 6.6, y, y, "frostcity:riveted_plate", hollow=True)
        p.cyl(0, 0, 5.6, y, y, "frostcity:riveted_plate", hollow=True)
    for a in range(0, 360, 30):
        x, z = round(6.1 * math.cos(math.radians(a))), round(6.1 * math.sin(math.radians(a)))
        for y in range(y0 + 9, y0 + 13):
            p.b(x, y, z, "iron_bars" if a % 60 else "frostcity:warm_window")
    # верх: площадка и трубы
    p.cyl(0, 0, 4.6, y0 + 22, y0 + 22, "polished_blackstone_bricks", hollow=False)
    for dx, dz in ((-2, -2), (2, -2), (-2, 2), (2, 2)):
        for y in range(y0 + 23, y0 + 36):
            p.b(dx, y, dz, "frostcity:smokestack[top=%s]" % ("true" if y == y0 + 35 else "false"))
    for a in range(0, 360, 20):
        x, z = round(4.6 * math.cos(math.radians(a))), round(4.6 * math.sin(math.radians(a)))
        p.b(x, y0 + 23, z, "iron_bars")
    p.b(0, y0 + 23, 0, "frostcity:gas_lamp")
    return p


def colony():
    """Колония в пустоши: частокол, малый генератор-печь с трубой, бараки, палатки, маяк-фонарь на мачте."""
    p = P(9990)
    rnd = p.rnd
    for x, z in CELL:
        e = edge(x, z)
        if e < 4:
            continue
        p.b(x, 0, z, "snow_block" if rnd.random() < 0.8 else "packed_ice")
        for y in range(1, 9):
            p.b(x, y, z, "air")
        if 4 <= e < 5:
            for y in range(1, 4):
                p.b(x, y, z, "stripped_spruce_log[axis=y]" if (x + z) % 3 else "spruce_log[axis=y]")
            if (x * 3 + z) % 5 == 0:
                p.b(x, 4, z, "spruce_fence")
    # ворота с юга
    for x in range(-2, 3):
        for y in range(1, 5):
            for z in range(10, 15):
                if p.get(x, y, z):
                    p.b(x, y, z, "air")
    p.b(-3, 4, 12, "frostcity:gas_lamp"); p.b(3, 4, 12, "frostcity:gas_lamp")
    # малый генератор
    p.cyl(0, 0, 3.4, 1, 6, lambda X, Y, Z: "frostcity:riveted_plate" if Y % 3 else "waxed_weathered_cut_copper")
    p.cyl(0, 0, 2.2, 3, 4, "orange_stained_glass", hollow=True)
    p.b(0, 1, 0, "magma_block")
    p.cyl(0, 0, 3.8, 7, 7, "polished_blackstone_bricks", hollow=False)
    for y in range(8, 18):
        p.b(0, y, 0, "frostcity:smokestack[top=%s]" % ("true" if y == 17 else "false"))
    # бараки
    building(p, -12, -9, -5, -3, 1, WALLS[1], "gable", rnd, shopfront=False)
    building(p, 5, -9, 12, -3, 1, WALLS[0], "gable", rnd, shopfront=False)
    # палатки и ящики
    for cx, cz in ((-9, 5), (9, 5), (-5, 8), (6, 9)):
        for dx in range(-1, 2):
            for dz in range(-1, 2):
                p.b(cx + dx, 1, cz + dz, "white_wool" if abs(dx) + abs(dz) < 2 else "air")
        p.b(cx, 2, cz, "white_carpet")
    for x, z in ((-3, -6), (3, -6), (-2, 6), (2, 6)):
        p.b(x, 1, z, "barrel[facing=up]")
    # мачта-маяк
    for y in range(1, 14):
        p.b(-6, y, 2, "iron_bars" if y % 3 else "frostcity:riveted_plate")
    p.b(-6, 14, 2, "frostcity:gas_lamp")
    snow_roofs(p, 0.8)
    return p


def plaza():
    """Площадь у генератора (пустая клетка старого города): мощение кругами, кольцо тёплых решёток, жаровни, скамьи.
    Только земля и мелочь — если здесь потом строят квартал, шаблон квартала ляжет поверх."""
    p = P(9970)
    rnd = p.rnd
    paved(p)
    for x, z in CELL:
        if edge(x, z) < 3.5:
            continue
        r = math.hypot(x, z)
        ring = int(r) % 4
        p.b(x, 0, z, "polished_andesite" if ring == 0 else "stone_bricks" if ring in (1, 3) else "cobblestone")
        p.b(x, 1, z, "air")
        if 6.5 <= r < 7.5 and (x + z) % 2 == 0:
            p.b(x, 1, z, "frostcity:heat_vent")
    for a in range(0, 360, 60):
        x, z = round(10 * math.cos(math.radians(a))), round(10 * math.sin(math.radians(a)))
        p.b(x, 1, z, "frostcity:brazier" if a % 120 == 0 else "campfire[lit=true]")
        bx, bz = round(12.5 * math.cos(math.radians(a + 30))), round(12.5 * math.sin(math.radians(a + 30)))
        p.b(bx, 1, bz, st("spruce", "north" if bz > 0 else "south"))
    p.b(0, 1, 0, "frostcity:gas_lamp")
    for y in range(1, 4):
        p.b(0, y, 0, "frostcity:lamp_post[base=%s]" % ("true" if y == 1 else "false"))
    p.b(0, 4, 0, "frostcity:gas_lamp")
    return p


def dense(name, seed):
    """Узел (хаб) или промысел посреди квартала: само здание — как было, а вокруг на пустом снегу — плотные
    корпуса старого города, чтобы клетка не выглядела пустырём среди кварталов."""
    import structures
    p = structures.ALL[name]()
    rnd = random.Random(seed)
    p.rnd = rnd
    occ = set()
    for (x, y, z), b in p.e.items():
        if y >= 3 and not b.endswith("air") and "snow" not in b and "lamp" not in b and "fence" not in b and "lantern" not in b:
            for dx in range(-3, 4):
                for dz in range(-3, 4):
                    occ.add((x + dx, z + dz))
    built = []
    for l in pack(rnd, 6, 10, gap=1, alleys=(lambda x, z: (x, z) in occ,), tries=1400):
        x0, z0, x1, z1 = l
        top = building(p, x0, z0, x1, z1, rnd.randint(2, 4), rnd.choice(WALLS), rnd.choice(["mansard", "gable", "flat"]), rnd)
        built.append((x0, z0, x1, z1, top))
    snow_roofs(p, 0.6)
    return p


DENSE = ["hub_heating", "hub_institute", "hub_medical", "hub_watch", "hub_maintenance", "hub_fuel", "hub_comm",
         "coal_mine", "oil_field", "materials_yard", "salvage_site"]


def shelter():
    """Убежище от мглы (идея 8): каменный павильон-вход с гермодверью, лестница вниз, бункер на 30 блоков под землёй."""
    p = P(9960)
    rnd = p.rnd
    paved(p)
    building(p, -6, -5, 6, 5, 1, ("polished_blackstone_bricks", "polished_blackstone_brick", "deepslate_tiles"), "flat", rnd, shopfront=False, lit_chance=0.9)
    # спуск
    for i in range(0, 12):
        y = -i
        for x in (-1, 0, 1):
            p.b(x, y, -3 + i, st("polished_blackstone_brick", "south") if i < 11 else "polished_blackstone_bricks")
            for h in range(1, 4):
                p.b(x, y + h, -3 + i, "air")
    # зал бункера
    for x in range(-8, 9):
        for z in range(2, 14):
            for y in range(-12, -6):
                edge = x in (-8, 8) or z in (2, 13) or y in (-12, -7)
                if (x, y, z) in p.e and y > -12 and not edge:
                    continue
                p.b(x, y, z, "polished_deepslate" if edge else "air")
    for i in range(0, 12):               # лестница сквозь потолок зала
        for x in (-1, 0, 1):
            for h in range(1, 4):
                if -i + h > -12:
                    p.b(x, -i + h, -3 + i, "air")
    for x in range(-6, 7, 4):
        p.b(x, -8, 7, "frostcity:gas_lamp")
        for z in (4, 11):
            p.b(x, -11, z, "white_wool"); p.b(x + 1, -11, z, "white_carpet")
    for z in range(4, 12, 3):
        p.b(-7, -11, z, "barrel[facing=up]")
        p.b(7, -11, z, "frostcity:brazier")
    p.b(0, -11, 12, "frostcity:heat_vent")
    return p


def windbreak():
    """Ветролом (идея 9): дуга ледяной стены с контрфорсами и смотровой площадкой на краю города."""
    p = P(9950)
    rnd = p.rnd
    paved(p, "farm")
    for a in range(-70, 71, 2):
        ar = math.radians(a + 90)
        x, z = round(math.cos(ar) * 14), round(math.sin(ar) * 14) - 4
        h = 9 + int(2 * math.sin(a * 0.3))
        for y in range(1, h):
            for d in (0, 1):
                xx, zz = x, z + d
                p.b(xx, y, zz, "packed_ice" if (y + a) % 5 else "blue_ice")
        p.b(x, h, z, SNOW2)
        if a % 20 == 0:
            for y in range(1, h + 2):
                p.b(x, y, z - 1, "polished_blackstone_bricks")
    for x in range(-3, 4):
        for z in range(3, 8):
            p.b(x, 6, z, "spruce_planks")
    for y in range(1, 6):
        for x, z in ((-3, 3), (3, 3), (-3, 7), (3, 7)):
            p.b(x, y, z, "spruce_log[axis=y]")
    p.b(0, 7, 5, "frostcity:gas_lamp")
    return p


TEMPLATES = {
    "plaza": plaza,
    "hub_shelter": shelter,
    "hub_windbreak": windbreak,
    "housing_tall_0": lambda: housing2(0, (6, 8), None, 9500),
    "housing_tall_1": lambda: housing2(1, (6, 9), None, 9500),
    "housing_tall_2": lambda: housing2(2, (7, 9), None, 9500),
    "housing_eng_0": lambda: housing2(0, (3, 6), "eng", 9600),
    "housing_eng_1": lambda: housing2(1, (4, 7), "eng", 9600),
    "housing_hearth_0": lambda: housing2(0, (2, 4), "hearth", 9700),
    "housing_hearth_1": lambda: housing2(1, (2, 4), "hearth", 9700),
    "housing_ward_0": lambda: housing2(0, (3, 5), "ward", 9800),
    "housing_ward_1": lambda: housing2(1, (3, 5), "ward", 9800),
    "generator": generator2,
    "housing_0": lambda: old_quarter(0),
    "housing_1": lambda: housing2(1),
    "housing_2": lambda: housing2(2),
    "housing_3": lambda: courtyard(3),
    "housing_4": lambda: towers(4),
    "housing_5": lambda: housing2(5),
    "food_0": lambda: food2(0),
    "food_1": lambda: food2(1),
    "factory_0": lambda: factory2(0),
    "factory_1": lambda: factory2(1),
    "logistics": lambda: logistics2(0),
    "colony": colony,
}
for _i, _n in enumerate(DENSE):
    TEMPLATES[_n] = (lambda n, k: (lambda: dense(n, 9800 + k)))(_n, _i)
