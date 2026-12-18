"""Места Пустоши, вторая редакция: прежняя сердцевина (с реликвиями и сундуками — их ищут разведчики) плюс
окружение, чтобы место читалось издалека: остов дирижабля с рёбрами оболочки, поселение за частоколом
с печной башней, копёр шахты с терриконом, буровая с баками, квартал руин с рухнувшей башней,
склад с краном и рельсами, сошедший с рельсов паровоз. python3 tools/sites2.py → tiles/site_*.txt.gz"""
import math
import random

import structures as S
import wildgen as W
from structures import P, st, SNOW1, SNOW2


def merge(p, q, ox, oz, keep=True):
    """Наложить шаблон q со сдвигом; keep — не затирать уже стоящие блоки p (реликвии, сундуки)."""
    for (x, y, z), b in q.e.items():
        k = (x + ox, y, z + oz)
        if keep and k in p.e and not p.e[k].endswith("air") and y >= 1:
            continue
        if b.endswith("air") and k in p.e:
            continue
        p.e[k] = b


def ground(p, r):
    for x in range(-r, r + 1):
        for z in range(-r, r + 1):
            d = math.hypot(x, z)
            if d <= r and (x, 0, z) not in p.e:
                p.b(x, 0, z, "snow_block" if p.rnd.random() > 0.12 else "packed_ice")
                if d > r - 3 and p.rnd.random() < 0.45:
                    p.b(x, 1, z, SNOW2 if p.rnd.random() < 0.5 else SNOW1)


def rib_arc(p, cx, cz, along_x, length, radius, tilt):
    """Рёбра каркаса оболочки дирижабля — дугами из железных прутьев и клёпаных балок."""
    for i in range(0, length, 3):
        for a in range(0, 181, 9):
            ar = math.radians(a)
            u = math.cos(ar) * radius
            h = 1 + math.sin(ar) * radius * (0.9 - tilt * i / length)
            x, z = (cx + i, cz + round(u)) if along_x else (cx + round(u), cz + i)
            if h >= 1:
                p.b(x, round(h), z, "frostcity:riveted_plate" if a % 36 == 0 else "iron_bars")
    for k in (-1, 1):
        for i in range(0, length):
            x, z = (cx + i, cz + k * radius) if along_x else (cx + k * radius, cz + i)
            p.b(x, 1, z, "frostcity:riveted_plate")


def airship():
    p = S.site_airship()
    p.rnd = random.Random(301)
    rib_arc(p, -22, -14, True, 30, 6, 0.6)
    for i in range(10):
        p.b(-22 + i * 3, 1, -8 + p.rnd.randint(-1, 1), "white_carpet")
        p.b(-20 + i * 3, 1, -20 + p.rnd.randint(-1, 1), "white_carpet")
    for x, z in ((14, 8), (-14, 10), (12, -12)):
        merge(p, W.frozen_cart(400 + x), x, z)
    ground(p, 24)
    return p


def settlement():
    p = S.site_settlement()
    p.rnd = random.Random(302)
    r = 19
    for a in range(0, 360, 2):
        x, z = round(r * math.cos(math.radians(a))), round(r * math.sin(math.radians(a)))
        if 80 < a < 100:
            continue                                   # ворота
        for y in range(1, 4 + (a % 6 == 0)):
            p.b(x, y, z, "stripped_spruce_log[axis=y]" if a % 4 else "spruce_log[axis=y]")
    # печная башня-обогреватель
    p.cyl(-9, -9, 2.4, 1, 9, lambda X, Y, Z: "frostcity:riveted_plate" if Y % 3 else "waxed_weathered_cut_copper")
    p.cyl(-9, -9, 1.4, 4, 5, "orange_stained_glass", hollow=True)
    for y in range(10, 17):
        p.b(-9, y, -9, "frostcity:smokestack[top=%s]" % ("true" if y == 16 else "false"))
    for cx, cz in ((11, -6), (-12, 8), (9, 11)):
        merge(p, W.ruin_house(500 + cx) if cx == 9 else cabin(600 + cx), cx, cz)
    ground(p, 22)
    return p


def cabin(seed):
    q = P(seed)
    from city2 import building, WALLS
    building(q, -4, -3, 4, 3, 1, WALLS[1], "gable", q.rnd, shopfront=False, lit_chance=0.8)
    return q


def mine():
    p = S.site_mine()
    p.rnd = random.Random(303)
    # копёр: две наклонные фермы и колесо
    for y in range(1, 20):
        for dx, dz in ((-10, -10), (-6, -10), (-10, -6), (-6, -6)):
            lean = (y // 5)
            p.b(dx + lean, y, dz + lean, "iron_bars" if y % 4 else "frostcity:riveted_plate")
    p.box(-8, 20, -8, -2, 20, -6, "frostcity:riveted_plate")
    for a in range(0, 360, 20):
        p.b(-5 + round(3 * math.cos(math.radians(a))), 23 + round(3 * math.sin(math.radians(a))), -7, "frostcity:riveted_plate")
    p.b(-5, 23, -7, "frostcity:gear_ornament")
    # террикон — конус угля и шлака
    for x in range(-8, 9):
        for z in range(-8, 9):
            h = int(9 - math.hypot(x, z) * 1.1)
            for y in range(1, h + 1):
                p.b(12 + x, y, 10 + z, "coal_block" if p.rnd.random() < 0.55 else "blackstone" if p.rnd.random() < 0.6 else "gravel")
            if h >= 1 and p.rnd.random() < 0.5:
                p.b(12 + x, h + 1, 10 + z, SNOW1)
    for i in range(-16, 6):
        p.b(i, 1, -14, "rail[shape=east_west]")
    p.b(-4, 1, -14, "minecart") if False else None
    ground(p, 22)
    return p


def oil():
    p = S.site_oil()
    p.rnd = random.Random(304)
    for cx, cz, r, h in ((12, -8, 3.4, 9), (14, 4, 2.6, 7), (-13, 9, 3.0, 8)):
        p.cyl(cx, cz, r, 1, h, lambda X, Y, Z: "waxed_weathered_cut_copper" if Y % 3 == 0 else "frostcity:riveted_plate")
        p.cyl(cx, cz, r, h + 1, h + 1, "polished_blackstone_bricks", hollow=False)
        p.b(cx, h + 2, cz, "iron_bars")
    for i in range(-12, 13):
        p.b(i, 2, -14, "frostcity:steam_pipe[east=true,west=true]")
    ground(p, 22)
    return p


def ruins():
    p = S.site_ruins()
    p.rnd = random.Random(305)
    for k, (cx, cz) in enumerate(((-16, -6), (15, -9), (-12, 13), (13, 12), (0, -18))):
        merge(p, W.ruin_house(700 + k), cx, cz)
    merge(p, W.fallen_stack(710), 3, 17)
    ground(p, 25)
    return p


def depot():
    p = S.site_depot()
    p.rnd = random.Random(306)
    from city2 import crane
    crane(p, 10, -8, 12, False, p.rnd)
    for i in range(-20, 21):
        p.b(i, 1, 10, "rail[shape=east_west]")
    for x in range(-14, -4, 2):
        for y in range(1, 1 + p.rnd.randint(1, 3)):
            p.b(x, y, -10, "frostcity:frozen_crate" if p.rnd.random() < 0.6 else "barrel[facing=up]")
    merge(p, W.frozen_cart(810), -14, 6)
    ground(p, 22)
    return p


def locomotive(p, cx, cz):
    """Паровоз на боку у насыпи: котёл, кабина, колёса-шестерни, рассыпанный уголь."""
    for x in range(-7, 6):
        for y in range(0, 5):
            for z in range(-2, 3):
                if math.hypot(y - 2, z) <= 2.3 and x < 2:
                    p.b(cx + x, 1 + z + 2, cz + y - 2, "frostcity:riveted_plate" if (x % 3) else "waxed_oxidized_cut_copper")
    p.box(cx + 2, 1, cz - 3, cx + 5, 4, cz + 2, "polished_blackstone_bricks")
    for x in (-6, -3, 0):
        p.b(cx + x, 1, cz - 3, "frostcity:gear_ornament")
    for i in range(14):
        p.b(cx - 10 + p.rnd.randint(0, 18), 1, cz + 4 + p.rnd.randint(0, 4), "coal_block")


def wreck():
    p = S.site_wreck()
    p.rnd = random.Random(307)
    locomotive(p, 10, -12)
    for i in range(-22, 4):
        if i % 5:
            p.b(i, 1, -17, "rail[shape=east_west]")
    merge(p, W.frozen_cart(910), -14, 8)
    ground(p, 22)
    return p


ALL = {"site_airship": airship, "site_settlement": settlement, "site_mine": mine, "site_oil": oil,
       "site_ruins": ruins, "site_depot": depot, "site_wreck": wreck}

if __name__ == "__main__":
    for n, f in ALL.items():
        print(n, S.write(f(), n))
