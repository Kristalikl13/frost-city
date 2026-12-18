"""Мелкие находки пустоши, которые ставит генерация мира (world/WildGen): руины домов, упавшая труба,
мёртвые деревья, вмёрзшая повозка, остов мачты небесного пути, гурий с фонарём, разбитый дирижабль-гондола.
Каждая — не шире 15×15 (помещается в чанк). python3 tools/wildgen.py → data/frostcity/tiles/wild_*.txt.gz"""
import math
import random

from structures import P, st, slab, SNOW1, SNOW2, write


def drift(p, r=7, h=2):
    """Сугробы вокруг: слои снега, чем ближе к стенам — тем выше."""
    for x in range(-r, r + 1):
        for z in range(-r, r + 1):
            if math.hypot(x, z) > r or p.get(x, 1, z):
                continue
            if p.rnd.random() < 0.55:
                p.b(x, 1, z, SNOW1 if p.rnd.random() < 0.6 else SNOW2)


def ruin_house(seed):
    p = P(seed)
    r = p.rnd
    W, D = 5 + r.randint(0, 2), 4 + r.randint(0, 2)
    wall = r.choice(["bricks", "frostcity:soot_bricks", "stone_bricks", "mud_bricks"])
    for x in range(-W, W + 1):
        for z in range(-D, D + 1):
            edge = x in (-W, W) or z in (-D, D)
            p.b(x, 0, z, "cobblestone" if edge else r.choice(["spruce_planks", "snow_block", "snow_block", "dark_oak_planks"]))
            if not edge:
                continue
            # стены обломаны: высота падает к одному краю
            hmax = int(6 - (x + W) / (2 * W) * 5 + r.random() * 1.6)
            for y in range(1, max(1, hmax) + 1):
                if y in (2, 3) and (x + z) % 3 == 0 and not (x in (-W, W) and z in (-D, D)):
                    p.b(x, y, z, "air")
                    continue
                p.b(x, y, z, wall if r.random() > 0.12 else "cracked_stone_bricks")
    # обвал крыши внутри
    for _ in range(14):
        x, z = r.randint(-W + 1, W - 1), r.randint(-D + 1, D - 1)
        p.b(x, 1, z, r.choice([st("spruce", "north"), "spruce_planks", "deepslate_tiles", slab("deepslate_tile")]))
    p.b(r.randint(-W + 1, W - 1), 1, r.randint(-D + 1, D - 1), "barrel[facing=up]")
    for y in range(1, 9):
        p.b(-W, y, -D, "bricks" if y < 8 else "bricks")
    drift(p, max(W, D) + 2)
    return p


def fallen_stack(seed):
    """Упавшая заводская труба: кольца кирпича лежат дорожкой, основание стоит."""
    p = P(seed)
    r = p.rnd
    p.cyl(0, 0, 2.3, 1, 7, "bricks")
    p.cyl(0, 0, 1.3, 1, 7, "air", hollow=False)
    ang = r.random() * math.pi * 2
    for i in range(3, 16):
        cx, cz = round(math.cos(ang) * i), round(math.sin(ang) * i)
        if abs(cx) > 7 or abs(cz) > 7:
            break
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                if r.random() < 0.8:
                    p.b(cx + dx, 1 + (abs(dx) + abs(dz) == 0), cz + dz, "bricks" if r.random() > 0.2 else "cracked_stone_bricks")
    drift(p, 7)
    return p


def dead_trees(seed):
    p = P(seed)
    r = p.rnd
    for _ in range(4 + r.randint(0, 3)):
        x, z = r.randint(-6, 6), r.randint(-6, 6)
        h = 4 + r.randint(0, 5)
        for y in range(1, h + 1):
            p.b(x, y, z, "stripped_spruce_log[axis=y]" if y < h else "spruce_fence")
        for _ in range(r.randint(1, 3)):
            y = r.randint(2, h)
            dx, dz = r.choice([(1, 0), (-1, 0), (0, 1), (0, -1)])
            p.b(x + dx, y, z + dz, "spruce_fence")
            if r.random() < 0.5:
                p.b(x + 2 * dx, y + 1, z + 2 * dz, "spruce_fence")
    drift(p, 7)
    return p


def frozen_cart(seed):
    p = P(seed)
    r = p.rnd
    for x in range(-3, 4):
        for z in (-1, 0, 1):
            p.b(x, 1, z, "spruce_planks")
    for x in (-3, 3):
        for z in (-1, 1):
            p.b(x, 1, z, "dark_oak_fence")
    p.b(-3, 1, 2, "dark_oak_trapdoor[facing=north,half=bottom,open=true]")
    p.b(2, 1, -2, "dark_oak_trapdoor[facing=south,half=bottom,open=true]")
    for x, z in ((-2, 0), (-1, 0), (0, -1), (1, 0), (0, 1)):
        p.b(x, 2, z, r.choice(["barrel[facing=up]", "frostcity:frozen_crate", "spruce_planks", "hay_block"]))
    p.b(0, 3, 0, "frostcity:frozen_crate")
    for x in range(4, 8):
        p.b(x, 1, 0, "dark_oak_fence")
    p.b(-5, 1, 2, "bone_block[axis=x]")
    drift(p, 7)
    return p


def mast_wreck(seed):
    """Остов мачты небесного пути: решётчатая опора наклонилась, трос лежит на снегу."""
    p = P(seed)
    r = p.rnd
    for y in range(1, 13):
        lean = y // 4
        for dx, dz in ((-1, -1), (1, -1), (-1, 1), (1, 1)):
            p.b(dx + lean, y, dz, "iron_bars" if y % 3 else "frostcity:riveted_plate")
    p.box(1, 13, -2, 5, 13, 2, "frostcity:riveted_plate")
    for i in range(1, 8):
        p.b(-1 - i, 1, i // 2, "chain[axis=x]")
    drift(p, 7)
    return p


def cairn(seed):
    p = P(seed)
    for y, r in ((1, 1.6), (2, 1.2), (3, 0.6)):
        p.cyl(0, 0, r, y, y, "cobblestone", hollow=False)
    for y in range(4, 7):
        p.b(0, y, 0, "spruce_fence")
    p.b(0, 7, 0, "lantern")
    p.b(1, 6, 0, "white_banner[rotation=4]") if False else None
    drift(p, 4)
    return p


def gondola(seed):
    """Гондола разбитого дирижабля: железный корпус на боку, рваная обшивка, вмёрзшие ящики."""
    p = P(seed)
    r = p.rnd
    for x in range(-6, 7):
        rr = 3.2 * math.sqrt(max(0, 1 - (x / 6.8) ** 2))
        for y in range(0, 7):
            for z in range(-4, 5):
                d = math.hypot(y - 2.5, z)
                if rr - 0.8 < d <= rr + 0.2 and y >= 1:
                    if r.random() < 0.85:
                        p.b(x, y, z, "frostcity:riveted_plate" if (x + y) % 4 else "waxed_weathered_cut_copper")
    for x in range(-3, 4, 3):
        p.b(x, 1, 0, "frostcity:frozen_crate")
    for i in range(6):
        p.b(r.randint(-7, 7), 1, r.randint(-7, 7), "white_carpet")
    drift(p, 7)
    return p


ALL = {"wild_ruin_0": lambda: ruin_house(11), "wild_ruin_1": lambda: ruin_house(12), "wild_ruin_2": lambda: ruin_house(13),
       "wild_stack": lambda: fallen_stack(21), "wild_trees_0": lambda: dead_trees(31), "wild_trees_1": lambda: dead_trees(32),
       "wild_cart": lambda: frozen_cart(41), "wild_mast": lambda: mast_wreck(51), "wild_cairn": lambda: cairn(61),
       "wild_gondola": lambda: gondola(71)}

if __name__ == "__main__":
    for n, f in ALL.items():
        print(n, write(f(), n))
