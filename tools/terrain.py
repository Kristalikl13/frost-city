"""Прототип рельефа «Ледяной пустоши» (та же формула, что в world/FrostHeight.java; шумы тут — свои, в игре — шумы Minecraft).
Кратер города в центре мира с террасами и шестью съездами, вокруг — снежная пустыня: застругии-дюны, низины,
хребты с пиками, трещины-разломы. python3 tools/terrain.py → /tmp/terrain.png (рельеф сверху)"""
import math

import numpy as np
from PIL import Image

CITY_Y = 64
CRATER = 205          # радиус ровного дна
WALL = 34             # ширина стены
OUTER = 150           # внешний склон до равнины
PLAIN = 86            # высота равнины пустоши


def vnoise(shape, cell, seed, x0=0, z0=0):
    rng = np.random.default_rng(seed)
    gw, gh = shape[1] // cell + 3, shape[0] // cell + 3
    g = rng.uniform(-1, 1, (gh, gw))
    ys, xs = np.mgrid[0:shape[0], 0:shape[1]] / cell
    i, j = ys.astype(int), xs.astype(int)
    fy, fx = ys - i, xs - j
    fy, fx = fy * fy * (3 - 2 * fy), fx * fx * (3 - 2 * fx)
    a, b, c, d = g[i, j], g[i, j + 1], g[i + 1, j], g[i + 1, j + 1]
    return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy


def fbm(shape, cell, seed, oct=4):
    s, amp, tot = 0, 1, 0
    for o in range(oct):
        s = s + vnoise(shape, max(2, cell >> o), seed + o) * amp
        tot += amp
        amp *= 0.5
    return s / tot * 1.6


def smooth(t):
    t = np.clip(t, 0, 1)
    return t * t * (3 - 2 * t)


def height(x, z, large, dunes_warp, ridge, crev):
    r = np.hypot(x, z)
    # пустошь
    dune = (np.sin((x * 0.8 + z * 0.6) / 9.0 + dunes_warp * 4.0) * 0.5 + 0.5) ** 2 * 4.5 * (0.4 + 0.6 * smooth(large + 0.6))
    rg = 1 - np.abs(ridge)
    m = np.clip((rg - 0.58) / 0.42, 0, 1)
    mount = m * m * (3 - 2 * m) * 85 * smooth((large + 0.1) * 2)
    h = PLAIN + large * 14 + dune + mount
    cv = np.abs(crev)
    crevasse = smooth(1 - cv / 0.035) * 28
    h = h - crevasse * smooth((r - CRATER - WALL - 40) / 60)
    # кратер
    a = np.arctan2(z, x)
    road = np.zeros_like(r)
    for k in range(6):
        ang = math.radians(30 + 60 * k)          # между соседями-гексами — вдоль улиц
        da = np.abs((a - ang + np.pi) % (2 * np.pi) - np.pi) * r
        road = np.maximum(road, smooth(1 - (da - 6) / 8))
    rim = CITY_Y + 46
    wall_t = (r - CRATER) / WALL
    terr = np.floor(smooth(wall_t) * 46 / 6) * 6 + smooth(wall_t) * 46 % 6 * 0.25
    hw = CITY_Y + terr
    ho = rim + (h - rim) * smooth((r - CRATER - WALL) / OUTER)
    hc = np.where(r < CRATER, CITY_Y, np.where(r < CRATER + WALL, hw, ho))
    ramp = CITY_Y + np.clip((r - CRATER) / (WALL + OUTER), 0, 1) * (h - CITY_Y)
    hc = np.where(r >= CRATER, hc * (1 - road) + np.minimum(hc, ramp) * road, hc)
    return hc


if __name__ == "__main__":
    N = 1400
    sh = (N, N)
    z, x = (np.mgrid[0:N, 0:N] - N / 2) * 1.0
    large = fbm(sh, 300, 1, 3)
    warp = fbm(sh, 90, 5, 3)
    ridge = fbm(sh, 260, 9, 4)
    crev = fbm(sh, 220, 13, 3)
    h = height(x, z, large, warp, ridge, crev)
    gy, gx = np.gradient(h)
    shade = np.clip(0.75 + (-gx * 0.6 - gy * 0.4) * 0.18, 0.35, 1.25)
    base = np.stack([np.full(sh, 232.), np.full(sh, 238.), np.full(sh, 246.)], -1)
    rock = np.array([96, 98, 106.])
    steep = np.clip((np.hypot(gx, gy) - 1.1) / 1.0, 0, 1)[..., None]
    col = base * (1 - steep) + rock * steep
    low = np.clip((PLAIN - 10 - h) / 30, 0, 1)[..., None] * (np.hypot(x, z) > CRATER + 20)[..., None]
    col = col * (1 - low * 0.35) + np.array([120, 150, 190.]) * low * 0.35
    col = col * shade[..., None]
    city = (np.hypot(x, z) < CRATER)
    col[city] = col[city] * 0.6 + np.array([90, 80, 75.]) * 0.4
    Image.fromarray(np.clip(col, 0, 255).astype(np.uint8)).save("/tmp/terrain.png")
    print("h range", h.min(), h.max())
