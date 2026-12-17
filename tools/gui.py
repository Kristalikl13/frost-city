"""Набор интерфейса «Город Стужи»: клёпаное железо, латунь, иней. Текстуры рисуются в 2× (в игре — вдвое мельче, чётко).
python3 tools/gui.py → assets/frostcity/textures/gui/*.png и /tmp/gui_sheet.png (предпросмотр)"""
import math
import os
import random

import cairocffi as cairo
import numpy as np
from PIL import Image, ImageFilter

OUT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "frostcity", "textures", "gui")
os.makedirs(OUT, exist_ok=True)
R = random.Random(7)

BRASS = (0.78, 0.58, 0.26)
BRASS_HI = (0.95, 0.80, 0.45)
BRASS_LO = (0.40, 0.27, 0.10)
IRON = (0.13, 0.15, 0.18)
IRON_HI = (0.24, 0.27, 0.31)
EMBER = (1.0, 0.55, 0.18)


def surf(w, h):
    s = cairo.ImageSurface(cairo.FORMAT_ARGB32, w, h)
    return s, cairo.Context(s)


def to_pil(s):
    w, h = s.get_width(), s.get_height()
    a = np.frombuffer(s.get_data(), np.uint8).reshape(h, s.get_stride() // 4, 4)[:, :w].copy()
    # cairo: BGRA, premultiplied
    b, g, r, al = a[..., 0].astype(float), a[..., 1].astype(float), a[..., 2].astype(float), a[..., 3].astype(float)
    m = np.where(al > 0, 255.0 / np.maximum(al, 1), 0)
    rgba = np.stack([np.clip(r * m, 0, 255), np.clip(g * m, 0, 255), np.clip(b * m, 0, 255), al], -1).astype(np.uint8)
    return Image.fromarray(rgba, "RGBA")


def noise(w, h, amp, seed=1, blur=0):
    rng = np.random.default_rng(seed)
    n = rng.normal(0, 1, (h, w))
    if blur:
        im = Image.fromarray(((n - n.min()) / (np.ptp(n) + 1e-9) * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(blur))
        n = np.asarray(im).astype(float) / 255 - 0.5
        n /= n.std() + 1e-9
    return n * amp


def add_noise(img, amp=6, seed=1, streak=False):
    a = np.asarray(img).astype(float)
    n = noise(img.width, img.height, amp, seed)
    if streak:   # шлифованный металл — горизонтальные штрихи
        n = n * 0.4 + np.repeat(noise(1, img.height, amp, seed + 1), img.width, 1)
    a[..., :3] = np.clip(a[..., :3] + n[..., None], 0, 255)
    return Image.fromarray(a.astype(np.uint8), "RGBA")


def rr(c, x, y, w, h, r):
    c.new_path()
    c.arc(x + w - r, y + r, r, -math.pi / 2, 0)
    c.arc(x + w - r, y + h - r, r, 0, math.pi / 2)
    c.arc(x + r, y + h - r, r, math.pi / 2, math.pi)
    c.arc(x + r, y + r, r, math.pi, 3 * math.pi / 2)
    c.close_path()


def rivet(c, x, y, r=3.2):
    g = cairo.RadialGradient(x - r * 0.4, y - r * 0.4, 0.3, x, y, r)
    g.add_color_stop_rgb(0, *BRASS_HI)
    g.add_color_stop_rgb(0.6, *BRASS)
    g.add_color_stop_rgb(1, *BRASS_LO)
    c.arc(x, y, r, 0, 2 * math.pi)
    c.set_source(g)
    c.fill()
    c.arc(x + 0.6, y + 0.8, r, 0, 2 * math.pi)
    c.set_source_rgba(0, 0, 0, 0.25)
    c.set_line_width(0.8)
    c.stroke()


def frost_corner(img, corners=(True, True, True, True), size=34, seed=3, strength=1.0):
    """Иней в углах: кристаллы-ёлочки, полупрозрачно-голубые."""
    w, h = img.size
    s, c = surf(w, h)
    rng = random.Random(seed)
    pts = [(0, 0, 1, 1), (w, 0, -1, 1), (0, h, 1, -1), (w, h, -1, -1)]
    for on, (x0, y0, sx, sy) in zip(corners, pts):
        if not on:
            continue
        for _ in range(int(14 * strength)):
            a = rng.uniform(0.05, 1.5)
            L = rng.uniform(size * 0.4, size)
            x, y = x0, y0
            dx, dy = math.cos(a) * sx, math.sin(a) * sy

            def branch(x, y, dx, dy, L, depth):
                if L < 3 or depth > 3:
                    return
                x2, y2 = x + dx * L, y + dy * L
                c.move_to(x, y)
                c.line_to(x2, y2)
                c.set_source_rgba(0.85, 0.94, 1.0, 0.55 - depth * 0.1)
                c.set_line_width(max(0.5, 1.6 - depth * 0.4))
                c.stroke()
                for k in range(1, 4):
                    t = k / 4
                    bx, by = x + dx * L * t, y + dy * L * t
                    for sgn in (-1, 1):
                        ang = math.atan2(dy, dx) + sgn * 1.05
                        branch(bx, by, math.cos(ang), math.sin(ang), L * 0.32, depth + 1)

            branch(x, y, dx, dy, L, 0)
        g = cairo.RadialGradient(x0, y0, 0, x0, y0, size * 0.9)
        g.add_color_stop_rgba(0, 0.9, 0.96, 1, 0.45 * strength)
        g.add_color_stop_rgba(1, 0.9, 0.96, 1, 0)
        c.rectangle(0, 0, w, h)
        c.set_source(g)
        c.fill()
    f = to_pil(s)
    return Image.alpha_composite(img, f)


# ================================================================== панель
def panel(w=128, h=128, bw=24, seed=1):
    s, c = surf(w, h)
    # тело — тёмная сталь с градиентом
    g = cairo.LinearGradient(0, 0, 0, h)
    g.add_color_stop_rgb(0, 0.17, 0.19, 0.22)
    g.add_color_stop_rgb(1, 0.09, 0.10, 0.12)
    rr(c, 2, 2, w - 4, h - 4, 8)
    c.set_source(g)
    c.fill()
    # латунная рамка с фаской
    for i, (col, lw) in enumerate(((BRASS_LO, 7), (BRASS, 5), (BRASS_HI, 1.6))):
        rr(c, 5.5 + i * 0.0, 5.5, w - 11, h - 11, 7)
        c.set_source_rgb(*col)
        c.set_line_width(lw)
        c.stroke()
    # внутренняя тёмная кромка
    rr(c, 10, 10, w - 20, h - 20, 4)
    c.set_source_rgba(0, 0, 0, 0.55)
    c.set_line_width(2)
    c.stroke()
    # клёпки в углах
    for x, y in ((14, 14), (w - 14, 14), (14, h - 14), (w - 14, h - 14)):
        rivet(c, x, y, 3.4)
    img = add_noise(to_pil(s), 2.2, seed, streak=True)
    img = frost_corner(img, size=30, seed=seed + 2, strength=0.8)
    return img


def inset(w=64, h=64):
    s, c = surf(w, h)
    g = cairo.LinearGradient(0, 0, 0, h)
    g.add_color_stop_rgb(0, 0.05, 0.07, 0.09)
    g.add_color_stop_rgb(1, 0.08, 0.10, 0.13)
    rr(c, 1, 1, w - 2, h - 2, 5)
    c.set_source(g)
    c.fill()
    rr(c, 1.5, 1.5, w - 3, h - 3, 5)
    c.set_source_rgba(*BRASS, 0.55)
    c.set_line_width(1.2)
    c.stroke()
    # внутренняя тень сверху
    g2 = cairo.LinearGradient(0, 0, 0, 10)
    g2.add_color_stop_rgba(0, 0, 0, 0, 0.6)
    g2.add_color_stop_rgba(1, 0, 0, 0, 0)
    rr(c, 2, 2, w - 4, h - 4, 4)
    c.set_source(g2)
    c.fill()
    return add_noise(to_pil(s), 3, 5)


def button(state):
    w, h = 128, 40
    s, c = surf(w, h)
    top, bot = {0: ((0.26, 0.28, 0.31), (0.14, 0.15, 0.17)), 1: ((0.34, 0.28, 0.22), (0.20, 0.13, 0.08)), 2: ((0.18, 0.18, 0.19), (0.11, 0.11, 0.12))}[state]
    g = cairo.LinearGradient(0, 0, 0, h)
    g.add_color_stop_rgb(0, *top)
    g.add_color_stop_rgb(1, *bot)
    rr(c, 1.5, 1.5, w - 3, h - 3, 6)
    c.set_source(g)
    c.fill_preserve()
    rim = {0: BRASS, 1: (1.0, 0.70, 0.30), 2: (0.40, 0.38, 0.35)}[state]
    c.set_source_rgb(*rim)
    c.set_line_width(2.4)
    c.stroke()
    # блик сверху
    rr(c, 5, 4, w - 10, 8, 4)
    c.set_source_rgba(1, 1, 1, 0.07 if state != 2 else 0.03)
    c.fill()
    if state == 1:   # тлеющий свет снизу
        g3 = cairo.LinearGradient(0, h, 0, h * 0.4)
        g3.add_color_stop_rgba(0, *EMBER, 0.35)
        g3.add_color_stop_rgba(1, *EMBER, 0)
        rr(c, 3, 3, w - 6, h - 6, 5)
        c.set_source(g3)
        c.fill()
    for x in (8, w - 8):
        rivet(c, x, h / 2, 2.3)
    return add_noise(to_pil(s), 4, 10 + state, streak=True)


# ================================================================== иконки 64×64 (в игре 32/16)
def icon_ctx():
    return surf(64, 64)


def stroke_fill(c, fill, line=(0.07, 0.06, 0.05), lw=2.2, alpha=1):
    c.set_source_rgba(*fill, alpha)
    c.fill_preserve()
    c.set_source_rgb(*line)
    c.set_line_width(lw)
    c.stroke()


def grad(c, x0, y0, x1, y1, a, b):
    g = cairo.LinearGradient(x0, y0, x1, y1)
    g.add_color_stop_rgb(0, *a)
    g.add_color_stop_rgb(1, *b)
    return g


def poly(c, pts):
    c.new_path()
    c.move_to(*pts[0])
    for p in pts[1:]:
        c.line_to(*p)
    c.close_path()


def ic_fuel(c):
    poly(c, [(10, 44), (18, 24), (34, 16), (52, 24), (56, 44), (40, 54), (20, 54)])
    c.set_source(grad(c, 0, 16, 0, 54, (0.30, 0.30, 0.32), (0.06, 0.06, 0.07)))
    c.fill_preserve(); c.set_source_rgb(0.02, 0.02, 0.02); c.set_line_width(2); c.stroke()
    for (x, y, r) in ((26, 34, 3), (40, 28, 2.4), (36, 44, 2)):
        g = cairo.RadialGradient(x, y, 0, x, y, r * 3)
        g.add_color_stop_rgba(0, 1, 0.8, 0.3, 1); g.add_color_stop_rgba(0.35, 1, 0.45, 0.1, 0.9); g.add_color_stop_rgba(1, 1, 0.3, 0, 0)
        c.arc(x, y, r * 3, 0, 7); c.set_source(g); c.fill()
    poly(c, [(18, 24), (30, 30), (34, 16)]); c.set_source_rgba(1, 1, 1, 0.12); c.fill()


def ic_food(c):
    c.save(); c.translate(32, 36); c.scale(1, 0.62)
    c.arc(0, 0, 24, 0, 7); c.restore()
    c.set_source(grad(c, 0, 20, 0, 52, (0.93, 0.68, 0.33), (0.62, 0.36, 0.13))); c.fill_preserve()
    c.set_source_rgb(0.25, 0.13, 0.04); c.set_line_width(2); c.stroke()
    for x in (20, 30, 40):
        c.move_to(x, 27); c.curve_to(x + 3, 31, x + 3, 37, x + 1, 42)
        c.set_source_rgb(0.42, 0.22, 0.07); c.set_line_width(2); c.stroke()
    c.save(); c.translate(28, 30); c.scale(1, 0.4); c.arc(0, 0, 14, 3.4, 5.6); c.restore()
    c.set_source_rgba(1, 1, 1, 0.3); c.set_line_width(2); c.stroke()


def ic_materials(c):
    rr(c, 8, 30, 48, 10, 2); c.set_source(grad(c, 0, 30, 0, 40, (0.80, 0.60, 0.36), (0.52, 0.34, 0.16))); stroke_fill(c, (0.7, 0.5, 0.3), lw=1.6, alpha=0)
    rr(c, 8, 30, 48, 10, 2); c.set_source(grad(c, 0, 30, 0, 40, (0.80, 0.60, 0.36), (0.52, 0.34, 0.16))); c.fill()
    rr(c, 8, 42, 48, 10, 2); c.set_source(grad(c, 0, 42, 0, 52, (0.74, 0.54, 0.30), (0.46, 0.30, 0.13))); c.fill()
    # стальная балка
    poly(c, [(12, 14), (52, 14), (52, 18), (34, 18), (34, 24), (52, 24), (52, 28), (12, 28), (12, 24), (30, 24), (30, 18), (12, 18)])
    c.set_source(grad(c, 0, 14, 0, 28, (0.75, 0.78, 0.82), (0.38, 0.41, 0.45))); c.fill_preserve(); c.set_source_rgb(0.1, 0.1, 0.12); c.set_line_width(1.5); c.stroke()
    for y in (35, 47):
        c.move_to(12, y); c.line_to(52, y); c.set_source_rgba(0.3, 0.18, 0.06, 0.6); c.set_line_width(1); c.stroke()


def ic_goods(c):
    rr(c, 10, 16, 44, 38, 3); c.set_source(grad(c, 0, 16, 0, 54, (0.70, 0.50, 0.28), (0.42, 0.27, 0.12))); c.fill_preserve()
    c.set_source_rgb(0.2, 0.11, 0.04); c.set_line_width(2.2); c.stroke()
    for y in (28, 40):
        c.move_to(11, y); c.line_to(53, y); c.set_line_width(1.4); c.stroke()
    c.move_to(12, 18); c.line_to(52, 52); c.move_to(52, 18); c.line_to(12, 52)
    c.set_source_rgba(0.25, 0.14, 0.05, 0.9); c.set_line_width(3); c.stroke()
    for x, y in ((14, 20), (50, 20), (14, 50), (50, 50)):
        rivet(c, x, y, 2.2)


def ic_prefabs(c):
    poly(c, [(12, 14), (46, 10), (52, 50), (18, 54)])
    c.set_source(grad(c, 0, 10, 0, 54, (0.62, 0.66, 0.70), (0.34, 0.37, 0.41))); c.fill_preserve()
    c.set_source_rgb(0.1, 0.1, 0.12); c.set_line_width(2); c.stroke()
    poly(c, [(22, 22), (38, 20), (40, 34), (24, 36)]); c.set_source_rgb(1.0, 0.82, 0.45); c.fill_preserve(); c.set_source_rgb(0.15, 0.1, 0.05); c.stroke()
    c.move_to(31, 21); c.line_to(32, 35); c.move_to(23, 29); c.line_to(39, 27); c.set_line_width(1.4); c.stroke()
    for x, y in ((15, 17), (44, 13), (49, 47), (20, 51)):
        rivet(c, x, y, 2)


def ic_stamp(c):
    c.arc(32, 32, 24, 0, 7); c.set_source(grad(c, 0, 8, 0, 56, (0.98, 0.84, 0.48), (0.66, 0.44, 0.15))); c.fill_preserve()
    c.set_source_rgb(0.35, 0.2, 0.05); c.set_line_width(2.4); c.stroke()
    c.arc(32, 32, 19, 0, 7); c.set_line_width(1.2); c.stroke()
    for k in range(24):
        a = k / 24 * 2 * math.pi
        c.move_to(32 + math.cos(a) * 20.5, 32 + math.sin(a) * 20.5); c.line_to(32 + math.cos(a) * 23, 32 + math.sin(a) * 23)
    c.set_line_width(1); c.stroke()
    flame(c, 32, 34, 0.55, (0.75, 0.25, 0.05))


def flame(c, x, y, s, col=None):
    c.save(); c.translate(x, y); c.scale(s, s)
    c.move_to(0, 24); c.curve_to(-20, 20, -18, -2, -4, -14); c.curve_to(-6, -2, 2, 0, 0, -26); c.curve_to(18, -10, 20, 18, 0, 24); c.close_path()
    if col:
        c.set_source_rgb(*col); c.fill()
    else:
        g = cairo.LinearGradient(0, -26, 0, 24); g.add_color_stop_rgb(0, 1, 0.85, 0.3); g.add_color_stop_rgb(0.6, 1, 0.45, 0.08); g.add_color_stop_rgb(1, 0.8, 0.15, 0.02)
        c.set_source(g); c.fill_preserve(); c.set_source_rgb(0.35, 0.06, 0); c.set_line_width(2 / s); c.stroke()
        c.move_to(0, 18); c.curve_to(-9, 14, -7, 2, 0, -6); c.curve_to(8, 4, 8, 14, 0, 18); c.close_path()
        c.set_source_rgb(1, 0.95, 0.7); c.fill()
    c.restore()


def ic_core(c):
    g = cairo.RadialGradient(32, 32, 2, 32, 32, 22)
    g.add_color_stop_rgba(0, 0.85, 1, 1, 1); g.add_color_stop_rgba(0.45, 0.2, 0.85, 0.9, 1); g.add_color_stop_rgba(1, 0.0, 0.3, 0.4, 0)
    c.arc(32, 32, 22, 0, 7); c.set_source(g); c.fill()
    c.arc(32, 32, 12, 0, 7); c.set_source_rgba(0.4, 1, 1, 0.9); c.fill()
    for a in (0, 1.05, 2.1):
        c.save(); c.translate(32, 32); c.rotate(a); c.scale(1, 0.38); c.arc(0, 0, 21, 0, 7); c.restore()
        c.set_source_rgb(*BRASS); c.set_line_width(2.4); c.stroke()


def ic_heat(c):
    flame(c, 32, 34, 1.05)


def ic_thermo(c):
    rr(c, 26, 6, 12, 40, 6); c.set_source_rgb(0.85, 0.88, 0.9); c.fill_preserve(); c.set_source_rgb(0.15, 0.15, 0.18); c.set_line_width(2); c.stroke()
    c.arc(32, 48, 10, 0, 7); c.set_source_rgb(0.2, 0.45, 0.9); c.fill_preserve(); c.set_source_rgb(0.1, 0.1, 0.15); c.stroke()
    rr(c, 30, 26, 4, 22, 2); c.set_source_rgb(0.2, 0.45, 0.9); c.fill()
    for y in (12, 18, 24, 30):
        c.move_to(38, y); c.line_to(43, y)
    c.set_source_rgb(0.2, 0.2, 0.22); c.set_line_width(1.5); c.stroke()


def person(c, x, y, s, col):
    c.arc(x, y - 10 * s, 6 * s, 0, 7); c.set_source_rgb(*col); c.fill()
    c.move_to(x - 10 * s, y + 14 * s); c.curve_to(x - 10 * s, y - 2 * s, x + 10 * s, y - 2 * s, x + 10 * s, y + 14 * s); c.close_path(); c.fill()


def ic_people(c):
    person(c, 20, 34, 1.0, (0.55, 0.6, 0.66))
    person(c, 44, 34, 1.0, (0.55, 0.6, 0.66))
    person(c, 32, 38, 1.25, (0.86, 0.88, 0.9))


def ic_work(c):
    c.save(); c.translate(32, 32); c.rotate(-0.7)
    rr(c, -3, -6, 6, 34, 2); c.set_source(grad(c, 0, -6, 0, 28, (0.65, 0.45, 0.25), (0.38, 0.24, 0.1))); c.fill()
    rr(c, -14, -16, 28, 12, 2); c.set_source(grad(c, 0, -16, 0, -4, (0.78, 0.8, 0.84), (0.35, 0.37, 0.4))); c.fill_preserve(); c.set_source_rgb(0.1, 0.1, 0.1); c.set_line_width(1.6); c.stroke()
    c.restore()


def snowflake(c, x, y, r, col=(0.85, 0.94, 1), lw=2.6):
    c.set_source_rgb(*col); c.set_line_width(lw); c.set_line_cap(cairo.LINE_CAP_ROUND)
    for k in range(6):
        a = k * math.pi / 3
        ex, ey = x + math.cos(a) * r, y + math.sin(a) * r
        c.move_to(x, y); c.line_to(ex, ey)
        for t in (0.5, 0.75):
            bx, by = x + math.cos(a) * r * t, y + math.sin(a) * r * t
            for sg in (-1, 1):
                aa = a + sg * 0.75
                c.move_to(bx, by); c.line_to(bx + math.cos(aa) * r * 0.25, by + math.sin(aa) * r * 0.25)
    c.stroke()


def ic_cold(c):
    snowflake(c, 32, 32, 22)


def ic_hunger(c):
    c.save(); c.translate(32, 36); c.scale(1, 0.5); c.arc(0, 0, 22, 0, math.pi); c.restore()
    c.set_source(grad(c, 0, 36, 0, 48, (0.75, 0.75, 0.72), (0.45, 0.45, 0.42))); c.fill_preserve(); c.set_source_rgb(0.15, 0.15, 0.15); c.set_line_width(2); c.stroke()
    c.save(); c.translate(32, 36); c.scale(1, 0.25); c.arc(0, 0, 22, 0, 7); c.restore(); c.set_source_rgb(0.25, 0.25, 0.25); c.fill()
    c.move_to(46, 12); c.line_to(40, 34); c.set_source_rgb(0.6, 0.62, 0.66); c.set_line_width(3); c.stroke()


def ic_squalor(c):
    poly(c, [(14, 14), (50, 12), (52, 52), (12, 50)]); c.set_source_rgb(0.45, 0.38, 0.30); c.fill_preserve(); c.set_source_rgb(0.15, 0.1, 0.06); c.set_line_width(2); c.stroke()
    rr(c, 22, 22, 14, 12, 1); c.set_source_rgb(0.6, 0.5, 0.35); c.fill()
    for (x, y) in ((22, 22), (36, 22), (36, 34), (22, 34)):
        c.move_to(x, y); c.line_to(x + 2, y + 2)
    c.set_source_rgb(0.2, 0.12, 0.05); c.set_line_width(1.2); c.stroke()
    c.move_to(40, 40); c.line_to(48, 48); c.move_to(48, 40); c.line_to(40, 48); c.stroke()


def ic_disease(c):
    rr(c, 22, 10, 20, 8, 2); c.set_source_rgb(0.55, 0.38, 0.2); c.fill()
    rr(c, 18, 18, 28, 36, 6); c.set_source_rgba(0.55, 0.8, 0.55, 0.9); c.fill_preserve(); c.set_source_rgb(0.12, 0.2, 0.12); c.set_line_width(2); c.stroke()
    rr(c, 22, 30, 20, 20, 4); c.set_source_rgb(0.3, 0.65, 0.35); c.fill()
    for (x, y, r) in ((28, 38, 2), (35, 43, 1.6), (36, 34, 1.2)):
        c.arc(x, y, r, 0, 7); c.set_source_rgba(1, 1, 1, 0.6); c.fill()


def ic_crime(c):
    c.save(); c.translate(32, 30); c.scale(1, 0.55); c.arc(0, 0, 22, 0, 7); c.restore()
    c.set_source_rgb(0.12, 0.12, 0.14); c.fill()
    for x in (22, 42):
        c.save(); c.translate(x, 30); c.scale(1, 0.6); c.arc(0, 0, 6, 0, 7); c.restore(); c.set_source_rgb(0.9, 0.85, 0.7); c.fill()
    c.move_to(10, 30); c.curve_to(4, 34, 6, 44, 12, 46); c.set_source_rgb(0.12, 0.12, 0.14); c.set_line_width(3); c.stroke()


def ic_tension(c):
    rr(c, 16, 20, 32, 26, 8); c.set_source(grad(c, 0, 20, 0, 46, (0.85, 0.65, 0.5), (0.6, 0.4, 0.28))); c.fill_preserve(); c.set_source_rgb(0.25, 0.12, 0.05); c.set_line_width(2); c.stroke()
    for x in (24, 32, 40):
        c.move_to(x, 21); c.line_to(x, 31)
    c.stroke()
    rr(c, 20, 44, 24, 12, 3); c.set_source_rgb(0.6, 0.4, 0.28); c.fill()
    for k in range(5):
        a = -math.pi / 2 + (k - 2) * 0.45
        c.move_to(32 + math.cos(a) * 26, 30 + math.sin(a) * 24); c.line_to(32 + math.cos(a) * 31, 30 + math.sin(a) * 29)
    c.set_source_rgb(1, 0.4, 0.2); c.set_line_width(2.4); c.stroke()


def ic_trust(c):
    c.move_to(32, 54); c.curve_to(6, 36, 8, 12, 24, 14); c.curve_to(30, 15, 32, 22, 32, 22); c.curve_to(32, 22, 34, 15, 40, 14); c.curve_to(56, 12, 58, 36, 32, 54); c.close_path()
    c.set_source(grad(c, 0, 12, 0, 54, (1.0, 0.75, 0.45), (0.75, 0.35, 0.12))); c.fill_preserve(); c.set_source_rgb(0.35, 0.12, 0.02); c.set_line_width(2); c.stroke()


def tower(c, x, y, s):
    c.save(); c.translate(x, y); c.scale(s, s)
    poly(c, [(-10, 26), (-8, -2), (-5, -22), (5, -22), (8, -2), (10, 26)])
    c.set_source(grad(c, -10, 0, 10, 0, (0.45, 0.32, 0.24), (0.22, 0.14, 0.1))); c.fill_preserve(); c.set_source_rgb(0.08, 0.05, 0.03); c.set_line_width(1.8); c.stroke()
    rr(c, -13, 2, 26, 12, 3); c.set_source_rgb(*BRASS); c.fill()
    for xx in (-7, 0, 7):
        c.arc(xx, 8, 2.2, 0, 7); c.set_source_rgb(1, 0.6, 0.15); c.fill()
    g = cairo.RadialGradient(0, -24, 0, 0, -24, 10); g.add_color_stop_rgba(0, 1, 0.7, 0.2, 1); g.add_color_stop_rgba(1, 1, 0.4, 0, 0)
    c.arc(0, -24, 10, 0, 7); c.set_source(g); c.fill()
    c.restore()


def ic_generator(c):
    tower(c, 32, 34, 1.0)


def house(c, x, y, s, col=(0.62, 0.32, 0.22)):
    c.save(); c.translate(x, y); c.scale(s, s)
    rr(c, -14, -4, 28, 26, 1); c.set_source(grad(c, 0, -4, 0, 22, col, tuple(v * 0.6 for v in col))); c.fill_preserve(); c.set_source_rgb(0.1, 0.05, 0.03); c.set_line_width(1.6); c.stroke()
    poly(c, [(-18, -2), (0, -20), (18, -2)]); c.set_source_rgb(0.2, 0.21, 0.25); c.fill_preserve(); c.set_source_rgb(0.05, 0.05, 0.06); c.stroke()
    rr(c, 6, -20, 5, 10, 0.5); c.set_source_rgb(0.4, 0.22, 0.15); c.fill()
    for (wx, wy) in ((-9, 2), (3, 2), (-9, 11), (3, 11)):
        rr(c, wx, wy, 6, 6, 0.5); c.set_source_rgb(1, 0.82, 0.4); c.fill()
    c.restore()


def ic_housing(c):
    house(c, 32, 34, 1.15)


def ic_foodd(c):
    c.save(); c.translate(32, 40); c.scale(1.2, 1)
    c.arc(0, 0, 18, math.pi, 2 * math.pi); c.close_path(); c.restore()
    c.set_source_rgba(0.65, 0.85, 0.9, 0.85); c.fill_preserve(); c.set_source_rgb(0.25, 0.45, 0.35); c.set_line_width(2.2); c.stroke()
    for x in (20, 32, 44):
        c.move_to(x, 40); c.line_to(x, 23 if x == 32 else 27); c.stroke()
    rr(c, 8, 40, 48, 8, 1); c.set_source_rgb(0.5, 0.3, 0.2); c.fill()
    for x in (16, 26, 38, 48):
        c.move_to(x, 40); c.curve_to(x - 3, 34, x + 3, 32, x, 30); c.set_source_rgb(0.3, 0.7, 0.25); c.set_line_width(2); c.stroke()


def ic_extraction(c):
    c.save(); c.translate(32, 32); c.rotate(0.75)
    rr(c, -2.5, -8, 5, 34, 2); c.set_source_rgb(0.6, 0.42, 0.24); c.fill()
    c.move_to(-22, -6); c.curve_to(-10, -18, 10, -18, 22, -6); c.line_to(18, -4); c.curve_to(8, -11, -8, -11, -18, -4); c.close_path()
    c.set_source(grad(c, 0, -18, 0, -4, (0.8, 0.82, 0.86), (0.4, 0.42, 0.46))); c.fill_preserve(); c.set_source_rgb(0.1, 0.1, 0.12); c.set_line_width(1.6); c.stroke()
    c.restore()


def gear(c, x, y, r, teeth=10, col=(0.62, 0.64, 0.68)):
    c.new_path()
    for k in range(teeth * 2):
        a0 = k * math.pi / teeth
        rad = r if k % 2 == 0 else r * 0.78
        c.arc(x, y, rad, a0, a0 + math.pi / teeth)
    c.close_path()
    c.set_source(grad(c, x, y - r, x, y + r, col, tuple(v * 0.55 for v in col))); c.fill_preserve(); c.set_source_rgb(0.1, 0.1, 0.12); c.set_line_width(1.6); c.stroke()
    c.arc(x, y, r * 0.32, 0, 7); c.set_source_rgb(0.1, 0.1, 0.12); c.fill()


def ic_industrial(c):
    gear(c, 26, 34, 18)
    gear(c, 46, 20, 11, 8, BRASS)


def ic_logistics(c):
    c.save(); c.translate(32, 24); c.scale(1.6, 0.75); c.arc(0, 0, 14, 0, 7); c.restore()
    c.set_source(grad(c, 0, 13, 0, 35, (0.92, 0.92, 0.88), (0.62, 0.62, 0.58))); c.fill_preserve(); c.set_source_rgb(0.2, 0.2, 0.2); c.set_line_width(1.8); c.stroke()
    for x in (18, 46):
        c.move_to(x, 32); c.line_to(x + (6 if x < 32 else -6), 42)
    c.set_line_width(1.4); c.stroke()
    rr(c, 22, 40, 20, 8, 2); c.set_source_rgb(0.45, 0.3, 0.18); c.fill()
    poly(c, [(54, 24), (60, 16), (60, 32)]); c.set_source_rgb(0.7, 0.3, 0.2); c.fill()


def ic_hub(c):
    pts = []
    for k in range(6):
        a = k * math.pi / 3 - math.pi / 6
        pts.append((32 + math.cos(a) * 24, 32 + math.sin(a) * 24))
    poly(c, pts); c.set_source(grad(c, 0, 8, 0, 56, BRASS_HI, BRASS_LO)); c.fill_preserve(); c.set_source_rgb(0.3, 0.18, 0.05); c.set_line_width(2); c.stroke()
    gear(c, 32, 32, 11, 8, (0.3, 0.32, 0.36))


def ic_ice(c):
    for (x, y, h, w) in ((22, 50, 34, 10), (34, 52, 42, 12), (46, 50, 28, 9)):
        poly(c, [(x - w / 2, y), (x - w / 3, y - h * 0.7), (x, y - h), (x + w / 3, y - h * 0.7), (x + w / 2, y)])
        c.set_source(grad(c, x - w, 0, x + w, 0, (0.88, 0.96, 1), (0.45, 0.65, 0.88))); c.fill_preserve(); c.set_source_rgb(0.2, 0.35, 0.55); c.set_line_width(1.6); c.stroke()


def ic_clock(c):
    c.arc(32, 32, 22, 0, 7); c.set_source(grad(c, 0, 10, 0, 54, BRASS_HI, BRASS_LO)); c.fill()
    c.arc(32, 32, 18, 0, 7); c.set_source_rgb(0.95, 0.92, 0.82); c.fill()
    for k in range(12):
        a = k * math.pi / 6
        c.move_to(32 + math.cos(a) * 14, 32 + math.sin(a) * 14); c.line_to(32 + math.cos(a) * 17, 32 + math.sin(a) * 17)
    c.set_source_rgb(0.2, 0.2, 0.2); c.set_line_width(1.4); c.stroke()
    c.move_to(32, 32); c.line_to(32, 19); c.move_to(32, 32); c.line_to(41, 36); c.set_line_width(2.4); c.stroke()


def ic_storm(c):
    for (x, y, r) in ((24, 26, 11), (36, 22, 13), (46, 28, 9), (30, 30, 10)):
        c.arc(x, y, r, 0, 7); c.set_source_rgb(0.55, 0.6, 0.68); c.fill()
    rr(c, 14, 26, 40, 12, 6); c.set_source_rgb(0.55, 0.6, 0.68); c.fill()
    for (x, y) in ((20, 46), (32, 50), (44, 46), (26, 56), (38, 58)):
        snowflake(c, x, y, 4, lw=1.4)


def ic_steward(c):
    c.arc(32, 26, 16, 0, 7); c.set_source(grad(c, 0, 10, 0, 42, BRASS_HI, BRASS_LO)); c.fill()
    c.arc(32, 26, 8, 0, 7); c.set_source_rgb(0.25, 0.15, 0.05); c.fill()
    rr(c, 29, 38, 6, 20, 1); c.set_source_rgb(*BRASS); c.fill()
    rr(c, 35, 46, 8, 4, 1); rr(c, 35, 52, 6, 4, 1); c.fill()


def ic_council(c):
    poly(c, [(8, 22), (32, 8), (56, 22)]); c.set_source_rgb(0.85, 0.82, 0.74); c.fill_preserve(); c.set_source_rgb(0.25, 0.22, 0.18); c.set_line_width(1.8); c.stroke()
    for x in (14, 25, 39, 50):
        rr(c, x - 3, 24, 6, 24, 1); c.set_source_rgb(0.85, 0.82, 0.74); c.fill_preserve(); c.set_source_rgb(0.25, 0.22, 0.18); c.set_line_width(1.2); c.stroke()
    rr(c, 8, 48, 48, 6, 1); c.set_source_rgb(0.75, 0.72, 0.64); c.fill()


def ic_idea(c):
    rr(c, 12, 14, 40, 38, 3); c.set_source_rgb(0.18, 0.34, 0.6); c.fill()
    c.set_source_rgba(0.8, 0.9, 1, 0.5); c.set_line_width(1)
    for k in range(5):
        c.move_to(14, 18 + k * 8); c.line_to(50, 18 + k * 8)
        c.move_to(16 + k * 8, 16); c.line_to(16 + k * 8, 50)
    c.stroke()
    gear(c, 32, 33, 10, 8, (0.9, 0.95, 1))
    c.arc(12, 14, 4, 0, 7); c.arc(52, 52, 4, 0, 7); c.set_source_rgb(0.85, 0.82, 0.7); c.fill()


def ic_compass(c):
    c.arc(32, 32, 22, 0, 7); c.set_source(grad(c, 0, 10, 0, 54, BRASS_HI, BRASS_LO)); c.fill()
    c.arc(32, 32, 18, 0, 7); c.set_source_rgb(0.93, 0.9, 0.8); c.fill()
    poly(c, [(32, 14), (37, 32), (32, 50), (27, 32)]); c.set_source_rgb(0.8, 0.2, 0.15); c.fill()
    poly(c, [(32, 32), (37, 32), (32, 50), (27, 32)]); c.set_source_rgb(0.25, 0.3, 0.38); c.fill()


# эмблемы фракций
def em_commune(c):
    gear(c, 32, 32, 20, 12, (0.8, 0.3, 0.25))
    c.arc(32, 32, 6, 0, 7); c.set_source_rgb(1, 0.85, 0.6); c.fill()


def em_engineers(c):
    c.set_source_rgb(0.4, 0.55, 0.8); c.set_line_width(4); c.set_line_cap(cairo.LINE_CAP_ROUND)
    c.move_to(32, 12); c.line_to(18, 52); c.move_to(32, 12); c.line_to(46, 52); c.stroke()
    c.arc(32, 14, 5, 0, 7); c.set_source(grad(c, 0, 9, 0, 19, BRASS_HI, BRASS_LO)); c.fill()
    c.arc(32, 42, 16, 3.6, 5.8); c.set_source_rgb(0.75, 0.8, 0.9); c.set_line_width(2); c.stroke()


def em_guild(c):
    c.set_source_rgb(*BRASS); c.set_line_width(3)
    c.move_to(32, 10); c.line_to(32, 50); c.move_to(14, 18); c.line_to(50, 18); c.stroke()
    for x in (16, 48):
        c.move_to(x, 18); c.line_to(x - 6, 34); c.move_to(x, 18); c.line_to(x + 6, 34); c.set_line_width(1.4); c.stroke()
        c.save(); c.translate(x, 34); c.scale(1, 0.4); c.arc(0, 0, 8, 0, math.pi); c.restore(); c.set_source_rgb(*BRASS_HI); c.fill()
    rr(c, 22, 48, 20, 6, 2); c.set_source_rgb(*BRASS_LO); c.fill()


def em_reborn(c):
    snowflake(c, 32, 30, 14, (0.5, 0.9, 0.8))
    c.move_to(32, 56); c.curve_to(30, 46, 34, 42, 32, 36); c.set_source_rgb(0.3, 0.7, 0.35); c.set_line_width(3); c.stroke()
    c.save(); c.translate(24, 44); c.rotate(-0.6); c.scale(1, 0.5); c.arc(0, 0, 7, 0, 7); c.restore(); c.fill()


def em_artel(c):
    poly(c, [(10, 26), (50, 26), (54, 32), (40, 34), (38, 46), (46, 52), (18, 52), (26, 46), (24, 34), (14, 32)])
    c.set_source(grad(c, 0, 26, 0, 52, (0.55, 0.42, 0.3), (0.3, 0.2, 0.12))); c.fill_preserve(); c.set_source_rgb(0.1, 0.06, 0.03); c.set_line_width(1.6); c.stroke()
    flame(c, 32, 16, 0.35)


def em_hearth(c):
    c.arc(32, 34, 20, 0, 7); c.set_source_rgb(0.35, 0.18, 0.08); c.fill_preserve(); c.set_source_rgb(*BRASS); c.set_line_width(2.5); c.stroke()
    flame(c, 32, 34, 0.7)


def em_wardens(c):
    c.move_to(32, 8); c.line_to(52, 16); c.curve_to(52, 38, 44, 50, 32, 56); c.curve_to(20, 50, 12, 38, 12, 16); c.close_path()
    c.set_source(grad(c, 0, 8, 0, 56, (0.6, 0.62, 0.66), (0.3, 0.32, 0.36))); c.fill_preserve(); c.set_source_rgb(0.1, 0.1, 0.12); c.set_line_width(2); c.stroke()
    c.move_to(32, 14); c.line_to(32, 50); c.move_to(18, 26); c.line_to(46, 26); c.set_source_rgb(*BRASS); c.set_line_width(3); c.stroke()


def em_iceclans(c):
    c.set_source_rgb(0.75, 0.88, 1); c.set_line_width(3); c.set_line_cap(cairo.LINE_CAP_ROUND)
    c.move_to(32, 56); c.line_to(32, 12); c.stroke()
    poly(c, [(32, 4), (38, 16), (26, 16)]); c.set_source_rgb(0.85, 0.95, 1); c.fill()
    for sg in (-1, 1):
        c.move_to(32, 40); c.curve_to(32 + sg * 10, 36, 32 + sg * 16, 30, 32 + sg * 16, 20); c.set_source_rgb(0.85, 0.8, 0.7); c.set_line_width(2.4); c.stroke()


# места Пустоши
def st_wreck(c):
    for (x, y, a) in ((22, 40, -0.3), (40, 36, 0.4)):
        c.save(); c.translate(x, y); c.rotate(a); rr(c, -12, -5, 24, 10, 2); c.restore()
        c.set_source_rgb(0.45, 0.3, 0.18); c.fill_preserve(); c.set_source_rgb(0.15, 0.08, 0.03); c.set_line_width(1.6); c.stroke()
    c.arc(44, 46, 5, 0, 7); c.set_source_rgb(0.25, 0.25, 0.28); c.set_line_width(2.4); c.stroke()


def st_airship(c):
    c.save(); c.translate(32, 26); c.rotate(-0.25); c.scale(1.6, 0.7); c.arc(0, 0, 14, 0, 7); c.restore()
    c.set_source_rgb(0.88, 0.86, 0.8); c.fill_preserve(); c.set_source_rgb(0.25, 0.25, 0.25); c.set_line_width(1.6); c.stroke()
    rr(c, 22, 44, 18, 7, 1); c.set_source_rgb(0.45, 0.3, 0.18); c.fill()
    for (x, y) in ((14, 18), (48, 30)):
        snowflake(c, x, y, 5, lw=1.4)


def st_settlement(c):
    house(c, 22, 38, 0.7, (0.5, 0.36, 0.24))
    house(c, 42, 36, 0.8, (0.5, 0.36, 0.24))


def st_mine(c):
    poly(c, [(10, 54), (20, 24), (44, 24), (54, 54)]); c.set_source_rgb(0.38, 0.36, 0.34); c.fill()
    rr(c, 24, 34, 16, 20, 7); c.set_source_rgb(0.06, 0.06, 0.07); c.fill()
    c.move_to(22, 32); c.line_to(42, 32); c.move_to(24, 32); c.line_to(24, 54); c.move_to(40, 32); c.line_to(40, 54)
    c.set_source_rgb(0.55, 0.38, 0.2); c.set_line_width(3); c.stroke()


def st_oil(c):
    c.set_source_rgb(0.3, 0.3, 0.33); c.set_line_width(2.4)
    c.move_to(20, 54); c.line_to(32, 10); c.line_to(44, 54); c.move_to(24, 40); c.line_to(40, 40); c.move_to(27, 28); c.line_to(37, 28); c.stroke()
    c.save(); c.translate(32, 52); c.scale(1.6, 0.4); c.arc(0, 0, 10, 0, 7); c.restore(); c.set_source_rgb(0.05, 0.05, 0.06); c.fill()


def st_ruins(c):
    for (x, h) in ((14, 30), (26, 40), (38, 22), (48, 34)):
        rr(c, x, 54 - h, 9, h, 0.5); c.set_source_rgb(0.55, 0.32, 0.24); c.fill()
        poly(c, [(x, 54 - h), (x + 4, 50 - h), (x + 9, 54 - h)]); c.fill()
    c.set_source_rgba(0.9, 0.95, 1, 0.8)
    for (x, h) in ((14, 30), (26, 40), (38, 22), (48, 34)):
        rr(c, x, 54 - h, 9, 3, 1); c.fill()


def st_depot(c):
    poly(c, [(10, 30), (32, 14), (54, 30), (54, 54), (10, 54)]); c.set_source_rgb(0.4, 0.28, 0.18); c.fill_preserve(); c.set_source_rgb(0.12, 0.07, 0.03); c.set_line_width(1.8); c.stroke()
    rr(c, 24, 36, 16, 18, 1); c.set_source_rgb(0.2, 0.13, 0.07); c.fill()
    poly(c, [(8, 30), (32, 12), (56, 30), (56, 26), (32, 8), (8, 26)]); c.set_source_rgb(0.92, 0.96, 1); c.fill()


def st_icecave(c):
    poly(c, [(6, 54), (14, 30), (24, 18), (34, 14), (46, 22), (56, 40), (58, 54)])
    g = cairo.LinearGradient(0, 14, 0, 54); g.add_color_stop_rgb(0, 0.92, 0.97, 1); g.add_color_stop_rgb(1, 0.55, 0.75, 0.92)
    c.set_source(g); c.fill_preserve(); c.set_source_rgb(0.2, 0.35, 0.5); c.set_line_width(1.8); c.stroke()
    c.save(); c.translate(32, 54); c.scale(1.0, 1.25); c.arc(0, 0, 10, math.pi, 2 * math.pi); c.restore()
    c.set_source_rgb(0.08, 0.16, 0.28); c.fill()
    c.set_source_rgb(0.75, 0.9, 1)
    for x in (24, 30, 36, 41):
        poly(c, [(x - 1.5, 41), (x + 1.5, 41), (x, 47)]); c.fill()


ICONS = [ic_fuel, ic_food, ic_materials, ic_goods, ic_prefabs, ic_stamp, ic_core, ic_heat,
         ic_thermo, ic_people, ic_work, ic_cold, ic_hunger, ic_squalor, ic_disease, ic_crime,
         ic_tension, ic_trust, ic_generator, ic_housing, ic_foodd, ic_extraction, ic_industrial, ic_logistics,
         ic_hub, ic_ice, ic_clock, ic_storm, ic_steward, ic_council, ic_idea, ic_compass,
         em_commune, em_engineers, em_guild, em_reborn, em_artel, em_hearth, em_wardens, em_iceclans,
         st_wreck, st_airship, st_settlement, st_mine, st_oil, st_ruins, st_depot, st_icecave]


def icons():
    atlas = Image.new("RGBA", (512, 512), (0, 0, 0, 0))
    for i, fn in enumerate(ICONS):
        s, c = icon_ctx()
        c.set_line_join(cairo.LINE_JOIN_ROUND)
        fn(c)
        im = to_pil(s)
        # мягкая тень
        sh = Image.new("RGBA", im.size, (0, 0, 0, 0))
        a = im.split()[3].filter(ImageFilter.GaussianBlur(1.6))
        sh.putalpha(a.point(lambda v: int(v * 0.55)))
        base = Image.new("RGBA", im.size, (0, 0, 0, 0))
        base.alpha_composite(sh, (1, 2))
        base.alpha_composite(im)
        atlas.alpha_composite(base, ((i % 8) * 64, (i // 8) * 64))
    return atlas


# ================================================================== манометр-термометр
def gauge():
    s, c = surf(128, 128)
    cx = cy = 64
    c.arc(cx, cy, 60, 0, 7); c.set_source(grad(c, 0, 4, 0, 124, BRASS_HI, BRASS_LO)); c.fill()
    c.arc(cx, cy, 52, 0, 7); c.set_source_rgb(0.12, 0.1, 0.08); c.fill()
    c.arc(cx, cy, 50, 0, 7)
    g = cairo.RadialGradient(cx - 10, cy - 14, 4, cx, cy, 50); g.add_color_stop_rgb(0, 0.97, 0.94, 0.86); g.add_color_stop_rgb(1, 0.78, 0.74, 0.64)
    c.set_source(g); c.fill()
    # шкала −70…+20 по дуге 240°
    a0, a1 = math.radians(150), math.radians(390)

    def ang(t):
        return a0 + (a1 - a0) * (t + 70) / 90

    for t0, t1, col in ((-70, -40, (0.2, 0.35, 0.85)), (-40, -20, (0.35, 0.65, 0.95)), (-20, 0, (0.55, 0.8, 0.85)), (0, 20, (0.95, 0.6, 0.2))):
        c.arc(cx, cy, 42, ang(t0), ang(t1)); c.set_source_rgb(*col); c.set_line_width(6); c.stroke()
    for t in range(-70, 21, 5):
        a = ang(t)
        r0 = 34 if t % 10 == 0 else 37
        c.move_to(cx + math.cos(a) * r0, cy + math.sin(a) * r0); c.line_to(cx + math.cos(a) * 45, cy + math.sin(a) * 45)
        c.set_source_rgb(0.15, 0.12, 0.1); c.set_line_width(1.6 if t % 10 == 0 else 0.8); c.stroke()
    # стекло — блик
    c.save(); c.translate(cx - 12, cy - 22); c.rotate(-0.5); c.scale(1.6, 0.6); c.arc(0, 0, 16, 0, 7); c.restore()
    c.set_source_rgba(1, 1, 1, 0.18); c.fill()
    for k in range(4):
        a = k * math.pi / 2 + math.pi / 4
        rivet(c, cx + math.cos(a) * 56, cy + math.sin(a) * 56, 2.6)
    img = to_pil(s)
    return frost_corner(img, (True, True, False, False), size=26, seed=11, strength=0.7)


# ================================================================== фоны
def tileable(img):
    """Сделать текстуру бесшовной: смешать с самой собой, сдвинутой на половину."""
    a = np.asarray(img).astype(float)
    h, w = a.shape[:2]
    b = np.roll(np.roll(a, h // 2, 0), w // 2, 1)
    yy, xx = np.mgrid[0:h, 0:w]
    m = np.minimum(np.minimum(xx, w - 1 - xx), np.minimum(yy, h - 1 - yy)) / (min(w, h) / 2)
    m = np.clip(m * 2, 0, 1)[..., None]
    return Image.fromarray((a * m + b * (1 - m)).astype(np.uint8), img.mode)


def blueprint():
    w = h = 256
    base = np.zeros((h, w, 4), float)
    base[..., 0], base[..., 1], base[..., 2], base[..., 3] = 22, 48, 86, 255
    n = noise(w, h, 7, 21, blur=6)
    base[..., :3] += n[..., None]
    img = Image.fromarray(np.clip(base, 0, 255).astype(np.uint8), "RGBA")
    img = tileable(img)
    s, c = surf(w, h)
    for k in range(0, 257, 16):
        lw, al = (1.0, 0.22) if k % 64 else (1.6, 0.38)
        c.move_to(k + 0.5, 0); c.line_to(k + 0.5, h); c.move_to(0, k + 0.5); c.line_to(w, k + 0.5)
        c.set_source_rgba(0.75, 0.88, 1, al); c.set_line_width(lw); c.stroke()
    return Image.alpha_composite(img, to_pil(s))


def parchment():
    w = h = 256
    base = np.zeros((h, w, 4), float)
    base[..., 0], base[..., 1], base[..., 2], base[..., 3] = 222, 210, 182, 255
    n1 = noise(w, h, 4, 31, blur=12)
    n2 = noise(w, h, 2, 32)
    base[..., :3] += (n1 + n2)[..., None]
    base[..., 2] += 6   # чуть голубее — изморозь
    img = Image.fromarray(np.clip(base, 0, 255).astype(np.uint8), "RGBA")
    return tileable(img)


def frost_overlay():
    w = h = 512
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    img = frost_corner(img, size=230, seed=41, strength=2.6)
    s, c = surf(w, h)
    g = cairo.RadialGradient(w / 2, h / 2, w * 0.28, w / 2, h / 2, w * 0.72)
    g.add_color_stop_rgba(0, 0.85, 0.94, 1, 0)
    g.add_color_stop_rgba(1, 0.85, 0.94, 1, 0.75)
    c.rectangle(0, 0, w, h); c.set_source(g); c.fill()
    rng = random.Random(5)
    for _ in range(260):   # иней по краям
        x, y = rng.random() * w, rng.random() * h
        d = min(x, y, w - x, h - y)
        if d > 120:
            continue
        snowflake(c, x, y, rng.uniform(3, 10), (0.92, 0.97, 1), 1.0)
    return Image.alpha_composite(img, to_pil(s))


def flake():
    s, c = surf(16, 16)
    g = cairo.RadialGradient(8, 8, 0, 8, 8, 7)
    g.add_color_stop_rgba(0, 1, 1, 1, 1); g.add_color_stop_rgba(0.5, 0.92, 0.96, 1, 0.6); g.add_color_stop_rgba(1, 0.9, 0.95, 1, 0)
    c.arc(8, 8, 7, 0, 7); c.set_source(g); c.fill()
    return to_pil(s)


def intro_art():
    """Заставка: ночная Стужа, город с огнём генератора, метель. 1024×576."""
    w, h = 1024, 576
    s, c = surf(w, h)
    g = cairo.LinearGradient(0, 0, 0, h)
    g.add_color_stop_rgb(0, 0.03, 0.05, 0.10); g.add_color_stop_rgb(0.55, 0.12, 0.17, 0.26); g.add_color_stop_rgb(1, 0.28, 0.32, 0.38)
    c.rectangle(0, 0, w, h); c.set_source(g); c.fill()
    rng = random.Random(9)
    # дальние горы
    for layer, (base, amp, col) in enumerate(((330, 70, (0.16, 0.2, 0.28)), (370, 50, (0.2, 0.24, 0.32)))):
        c.move_to(0, h)
        x = 0
        while x <= w:
            y = base - amp * (0.5 + 0.5 * math.sin(x * 0.006 + layer * 2)) - rng.uniform(0, 18)
            c.line_to(x, y)
            x += 24
        c.line_to(w, h); c.close_path(); c.set_source_rgb(*col); c.fill()
    # зарево генератора
    gx, gy = w * 0.5, 330
    gl = cairo.RadialGradient(gx, gy - 40, 10, gx, gy - 40, 380)
    gl.add_color_stop_rgba(0, 1, 0.55, 0.15, 0.55); gl.add_color_stop_rgba(0.4, 1, 0.4, 0.1, 0.18); gl.add_color_stop_rgba(1, 1, 0.4, 0.1, 0)
    c.rectangle(0, 0, w, h); c.set_source(gl); c.fill()
    # город — силуэты домов
    c.set_source_rgb(0.06, 0.06, 0.08)
    x = 120
    while x < w - 120:
        bw, bh = rng.uniform(34, 70), rng.uniform(40, 110) * (1.4 - abs(x - gx) / w)
        c.rectangle(x, 420 - bh, bw, bh + 160)
        c.move_to(x - 4, 420 - bh); c.line_to(x + bw / 2, 420 - bh - bw * 0.45); c.line_to(x + bw + 4, 420 - bh); c.close_path()
        c.fill()
        c.rectangle(x + bw * 0.7, 420 - bh - bw * 0.55, 6, 22); c.fill()
        x += bw + rng.uniform(4, 14)
    # окна
    for _ in range(170):
        wx, wy = rng.uniform(130, w - 130), rng.uniform(330, 450)
        c.rectangle(wx, wy, 3, 4); c.set_source_rgba(1, 0.78, 0.38, rng.uniform(0.5, 1)); c.fill()
    # башня генератора
    c.move_to(gx - 46, 470); c.line_to(gx - 38, 260); c.line_to(gx - 22, 150); c.line_to(gx + 22, 150); c.line_to(gx + 38, 260); c.line_to(gx + 46, 470); c.close_path()
    c.set_source_rgb(0.08, 0.07, 0.07); c.fill()
    for yy in (300, 330, 360):
        for k in range(-2, 3):
            c.rectangle(gx + k * 12 - 3, yy, 6, 10); c.set_source_rgba(1, 0.55, 0.15, 0.95); c.fill()
    crown = cairo.RadialGradient(gx, 150, 4, gx, 150, 70)
    crown.add_color_stop_rgba(0, 1, 0.85, 0.5, 1); crown.add_color_stop_rgba(0.3, 1, 0.5, 0.1, 0.8); crown.add_color_stop_rgba(1, 1, 0.4, 0.1, 0)
    c.arc(gx, 150, 70, 0, 7); c.set_source(crown); c.fill()
    # дым
    for k in range(18):
        y = 140 - k * 9
        r = 10 + k * 3
        c.arc(gx + math.sin(k * 0.6) * k * 2.5 + k * 3, y, r, 0, 7); c.set_source_rgba(0.35, 0.33, 0.33, 0.12); c.fill()
    # снежная равнина
    c.rectangle(0, 470, w, h - 470)
    sg = cairo.LinearGradient(0, 470, 0, h); sg.add_color_stop_rgb(0, 0.55, 0.6, 0.7); sg.add_color_stop_rgb(1, 0.82, 0.86, 0.92)
    c.set_source(sg); c.fill()
    # метель
    for _ in range(900):
        x, y, r = rng.uniform(0, w), rng.uniform(0, h), rng.uniform(0.6, 2.6)
        c.arc(x, y, r, 0, 7); c.set_source_rgba(1, 1, 1, rng.uniform(0.25, 0.85)); c.fill()
    for _ in range(80):
        x, y = rng.uniform(0, w), rng.uniform(0, h)
        c.move_to(x, y); c.line_to(x + 26, y + 6); c.set_source_rgba(1, 1, 1, 0.2); c.set_line_width(1); c.stroke()
    # виньетка
    v = cairo.RadialGradient(w / 2, h / 2, h * 0.35, w / 2, h / 2, w * 0.7)
    v.add_color_stop_rgba(0, 0, 0, 0, 0); v.add_color_stop_rgba(1, 0, 0, 0, 0.75)
    c.rectangle(0, 0, w, h); c.set_source(v); c.fill()
    img = to_pil(s).convert("RGB")
    return img


def main():
    outs = {
        "panel": panel(), "inset": inset(), "button": None, "icons": icons(), "gauge": gauge(),
        "blueprint": blueprint(), "parchment": parchment(), "frost": frost_overlay(), "flake": flake(),
    }
    b = Image.new("RGBA", (128, 120), (0, 0, 0, 0))
    for st in range(3):
        b.alpha_composite(button(st), (0, st * 40))
    outs["button"] = b
    for k, im in outs.items():
        im.save(os.path.join(OUT, k + ".png"))
    intro_art().save(os.path.join(OUT, "intro.png"))
    # предпросмотр
    sheet = Image.new("RGBA", (1100, 760), (30, 32, 36, 255))
    sheet.alpha_composite(outs["panel"].resize((256, 256), Image.LANCZOS), (10, 10))
    sheet.alpha_composite(outs["inset"].resize((128, 128)), (280, 10))
    sheet.alpha_composite(outs["button"].resize((256, 240)), (420, 10))
    sheet.alpha_composite(outs["gauge"].resize((192, 192)), (690, 10))
    sheet.alpha_composite(outs["icons"], (10, 250))
    sheet.alpha_composite(outs["blueprint"], (540, 250))
    sheet.alpha_composite(outs["parchment"].resize((160, 160)), (810, 250))
    sheet.alpha_composite(outs["frost"].resize((256, 256)), (810, 420))
    sheet.convert("RGB").save("/tmp/gui_sheet.png")
    Image.open(os.path.join(OUT, "intro.png")).resize((512, 288)).save("/tmp/gui_intro.png")
    print("gui ok", len(ICONS), "icons")


if __name__ == "__main__":
    main()
