"""Геометрия гексов города (та же, что в Java: city/Hex.java).
Центры: (30q, 34r + 17q). Клетка — все блоки, ближайший центр которых — свой (ничья: меньший (d, q, r))."""
import math

DX, DZ, HZ = 30, 34, 17
NEIGH = [(1, 0), (-1, 0), (0, 1), (0, -1), (1, -1), (-1, 1)]


def center(q, r):
    return DX * q, DZ * r + HZ * q


def nearest(x, z):
    q0 = round(x / DX)
    best = None
    for q in (q0 - 1, q0, q0 + 1):
        r0 = round((z - HZ * q) / DZ)
        for r in (r0 - 1, r0, r0 + 1):
            cx, cz = center(q, r)
            k = ((x - cx) ** 2 + (z - cz) ** 2, q, r)
            if best is None or k < best:
                best = k
    return best[1], best[2]


def inside(x, z):
    return nearest(x, z) == (0, 0)


def edge(x, z):
    """Расстояние (в блоках) от точки до края своей клетки (до серединного перпендикуляра к ближайшему соседу)."""
    m = 1e9
    for q, r in NEIGH:
        nx, nz = center(q, r)
        n = math.hypot(nx, nz)
        m = min(m, ((x - nx) ** 2 + (z - nz) ** 2 - x * x - z * z) / (2 * n))
    return m


CELL = [(x, z) for x in range(-21, 22) for z in range(-19, 20) if inside(x, z)]
