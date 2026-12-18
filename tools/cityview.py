"""Предпросмотр всего старого города в кратере (как его ставит world/CityGen): генератор, два кольца районов,
лёд третьего кольца, стена кратера. python3 tools/cityview.py [--night] [--snow] → /tmp/city_view.png"""
import math
import random
import sys

sys.path.insert(0, __file__.rsplit("/", 1)[0])
import city2
import structures
import render2
from hexlib import CELL, nearest

M = (1 << 64) - 1
NEIGH = [(1, 0), (-1, 0), (0, 1), (0, -1), (1, -1), (-1, 1)]
RING1 = ["HOUSING", "HOUSING", "FOOD", "EXTRACTION", "HOUSING", None]
RING3 = ["HOUSING", "INDUSTRIAL", "HOUSING", "FOOD", "HOUSING", "HOUSING", "EXTRACTION", "HOUSING", "FOOD", "HOUSING", "INDUSTRIAL",
         "HOUSING", "LOGISTICS", "HOUSING", "FOOD", "HOUSING", "INDUSTRIAL", "EXTRACTION"]
RING2 = ["HOUSING", "INDUSTRIAL", "HOUSING", "FOOD", "HOUSING", "LOGISTICS", "HOUSING", "HOUSING", "INDUSTRIAL", "FOOD", "HOUSING", "HOUSING"]


def dist(q, r):
    return (abs(q) + abs(r) + abs(q + r)) // 2


def center(q, r):
    return 30 * q, 34 * r + 17 * q


def variant(q, r):
    h = ((q * 0x9E3779B97F4A7C15) & M) ^ ((r * 0xC2B2AE3D27D4EB4F) & M)
    h ^= h >> 29
    h = (h * 0xBF58476D1CE4E5B9) & M
    h ^= h >> 32
    return h & 0xFFF


def ptype(q, r):
    d = dist(q, r)
    if d == 0:
        return "GENERATOR"
    if d == 1:
        return RING1[NEIGH.index((q, r))]
    if d == 2:
        x, z = center(q, r)
        i = math.floor((math.atan2(z, x) + math.pi) / (2 * math.pi) * 12 + 0.5) % 12
        return RING2[i]
    if d == 3:
        a = math.atan2(center(q, r)[1], center(q, r)[0])
        n = sum(1 for qq in range(-3, 4) for rr in range(-3, 4) if dist(qq, rr) == 3 and math.atan2(*center(qq, rr)[::-1]) < a)
        return RING3[n]
    return None


def name(t, v):
    return {"GENERATOR": "generator", "HOUSING": f"housing_{v % 6}", "FOOD": f"food_{v % 2}", "EXTRACTION": "coal_mine",
            "INDUSTRIAL": f"factory_{v % 2}", "LOGISTICS": "logistics"}[t]


_cache = {}


def template(n):
    if n not in _cache:
        if n in city2.TEMPLATES:
            p = city2.TEMPLATES[n]()
        else:
            p = structures.ALL[n]()
            structures.dress(p, n) if hasattr(structures, "dress") else None
        _cache[n] = p.e
    return _cache[n]


def build(rings=3, ice=4, crater=True):
    world = {}
    rnd = random.Random(4)
    for q in range(-ice, ice + 1):
        for r in range(-ice, ice + 1):
            d = dist(q, r)
            if d > ice:
                continue
            cx, cz = center(q, r)
            t = ptype(q, r) if d <= rings else None
            for x, z in CELL:
                X, Z = cx + x, cz + z
                if d <= rings:
                    world[(X, 0, Z)] = "minecraft:snow_block"
                else:
                    h = 2 + int(1.6 * (math.sin(X * 0.23 + Z * 0.07) * math.cos(Z * 0.19 - X * 0.05) + 1))
                    for y in range(0, h + 1):
                        world[(X, y, Z)] = "frostcity:frozen_crust" if y < h else rnd.choice(["minecraft:snow_block", "minecraft:packed_ice", "minecraft:snow_block", "minecraft:blue_ice"])
            if t:
                v = variant(q, r)
                mx, mz = (v & 16) != 0, (v & 32) != 0
                for (x, y, z), s in template(name(t, v)).items():
                    xx, zz = -x if mx else x, -z if mz else z
                    if nearest(xx, zz) != (0, 0):
                        continue
                    world[(cx + xx, y, cz + zz)] = s
    if crater:
        R0 = ice * 34.5 + 22
        for x in range(-int(R0) - 30, int(R0) + 31):
            for z in range(-int(R0) - 30, int(R0) + 31):
                r = math.hypot(x, z)
                if R0 < r < R0 + 26:
                    hh = int((r - R0) / 26 * 30) // 5 * 5 + 2
                    world[(x, hh, z)] = "minecraft:snow_block"
                    world[(x, hh - 1, z)] = "minecraft:stone"
    return world


if __name__ == "__main__":
    night = "--night" in sys.argv
    snow = 0.55 if "--snow" in sys.argv else 0.0
    w = build()
    print("blocks", len(w))
    im = render2.render(w, "/tmp/city_view.png", scale=3, night=night, snowfall=snow)
    print(im.size)
