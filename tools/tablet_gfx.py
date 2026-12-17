"""Планшет горожанина: корпус (латунь, вороненое железо, заклёпки, иней), экран, значок слота.
python3 tools/tablet_gfx.py"""
import math
import os
import sys

import numpy as np
from PIL import Image, ImageFilter

sys.path.insert(0, os.path.dirname(__file__))
import gui  # noqa: E402
from gui import cairo, surf, to_pil, rr, rivet, add_noise, frost_corner, BRASS, BRASS_HI, BRASS_LO  # noqa: E402

OUT = gui.OUT
W, H = 1024, 640
SX, SY, SW, SH = 64, 58, 896, 524     # экран внутри корпуса (в пикселях текстуры)


def body():
    s, c = surf(W, H)
    # тень
    rr(c, 10, 14, W - 20, H - 20, 56)
    c.set_source_rgba(0, 0, 0, 0.45)
    c.fill()
    # корпус: вороненое железо с градиентом
    rr(c, 6, 6, W - 16, H - 18, 52)
    g = cairo.LinearGradient(0, 0, 0, H)
    g.add_color_stop_rgb(0, 0.30, 0.31, 0.33)
    g.add_color_stop_rgb(0.5, 0.20, 0.21, 0.23)
    g.add_color_stop_rgb(1, 0.12, 0.12, 0.14)
    c.set_source(g)
    c.fill_preserve()
    c.set_source_rgb(0.06, 0.06, 0.07)
    c.set_line_width(5)
    c.stroke()
    # латунный кант
    rr(c, 22, 22, W - 48, H - 50, 40)
    c.set_source_rgb(*BRASS_LO)
    c.set_line_width(7)
    c.stroke()
    rr(c, 22, 22, W - 48, H - 50, 40)
    c.set_source_rgba(*BRASS_HI, 0.55)
    c.set_line_width(2)
    c.stroke()
    # латунные уголки-накладки
    for (x, y, sx, sy) in ((6, 6, 1, 1), (W - 10, 6, -1, 1), (6, H - 12, 1, -1), (W - 10, H - 12, -1, -1)):
        c.new_path()
        c.move_to(x + sx * 8, y + sy * 52)
        c.line_to(x + sx * 8, y + sy * 18)
        c.curve_to(x + sx * 8, y + sy * 10, x + sx * 10, y + sy * 8, x + sx * 18, y + sy * 8)
        c.line_to(x + sx * 110, y + sy * 8)
        c.line_to(x + sx * 110, y + sy * 26)
        c.line_to(x + sx * 26, y + sy * 26)
        c.line_to(x + sx * 26, y + sy * 110)
        c.line_to(x + sx * 8, y + sy * 110)
        c.close_path()
        g = cairo.LinearGradient(x, y, x + sx * 110, y + sy * 110)
        g.add_color_stop_rgb(0, *BRASS_HI)
        g.add_color_stop_rgb(0.5, *BRASS)
        g.add_color_stop_rgb(1, *BRASS_LO)
        c.set_source(g)
        c.fill_preserve()
        c.set_source_rgb(0.25, 0.17, 0.06)
        c.set_line_width(2)
        c.stroke()
        for k in (0, 1):
            rivet(c, x + sx * (17 + k * 75), y + sy * 17, 5)
            if k:
                rivet(c, x + sx * 17, y + sy * 92, 5)
    # заклёпки по краям
    for x in range(160, W - 150, 88):
        rivet(c, x, 14, 3.6)
        rivet(c, x, H - 21, 3.6)
    for y in (200, 320, 440):
        rivet(c, 14, y, 3.6)
        rivet(c, W - 19, y, 3.6)
    # рамка экрана (утопленная)
    rr(c, SX - 14, SY - 14, SW + 28, SH + 28, 22)
    c.set_source_rgb(0.05, 0.05, 0.06)
    c.fill()
    rr(c, SX - 14, SY - 14, SW + 28, SH + 28, 22)
    c.set_source_rgba(0.5, 0.5, 0.55, 0.35)
    c.set_line_width(2)
    c.stroke()
    # экран: глубокий сине-зелёный с подсветкой по центру
    rr(c, SX, SY, SW, SH, 12)
    g = cairo.RadialGradient(SX + SW * 0.5, SY + SH * 0.45, 40, SX + SW * 0.5, SY + SH * 0.5, SW * 0.7)
    g.add_color_stop_rgb(0, 0.09, 0.16, 0.19)
    g.add_color_stop_rgb(1, 0.03, 0.06, 0.08)
    c.set_source(g)
    c.fill()
    # шкала-лампочка и табличка
    c.arc(W - 40, H // 2 - 40, 9, 0, 2 * math.pi)
    g = cairo.RadialGradient(W - 43, H // 2 - 43, 1, W - 40, H // 2 - 40, 9)
    g.add_color_stop_rgb(0, 1, 0.85, 0.5)
    g.add_color_stop_rgb(1, 0.8, 0.35, 0.08)
    c.set_source(g)
    c.fill()
    for i, y in enumerate((H // 2 + 10, H // 2 + 40)):   # две ручки-регулятора
        c.arc(W - 40, y, 10, 0, 2 * math.pi)
        g = cairo.RadialGradient(W - 44, y - 4, 1, W - 40, y, 10)
        g.add_color_stop_rgb(0, *BRASS_HI)
        g.add_color_stop_rgb(1, *BRASS_LO)
        c.set_source(g)
        c.fill()
        c.move_to(W - 40, y)
        c.line_to(W - 40 + 7 * math.cos(1 + i), y + 7 * math.sin(1 + i))
        c.set_source_rgb(0.2, 0.12, 0.04)
        c.set_line_width(2)
        c.stroke()
    img = to_pil(s)
    img = add_noise(img, 5, 7, streak=True)
    # экранные полосы
    a = np.asarray(img).astype(np.int16)
    for y in range(SY, SY + SH, 3):
        a[y, SX:SX + SW, :3] = np.clip(a[y, SX:SX + SW, :3] - 6, 0, 255)
    img = Image.fromarray(a.astype(np.uint8), "RGBA")
    # блик на стекле
    s2, c2 = surf(W, H)
    c2.move_to(SX + 20, SY)
    c2.line_to(SX + 260, SY)
    c2.line_to(SX + 120, SY + SH)
    c2.line_to(SX + 20, SY + SH)
    c2.close_path()
    c2.set_source_rgba(1, 1, 1, 0.035)
    c2.fill()
    img.alpha_composite(to_pil(s2))
    img = frost_corner(img, size=120, seed=5, strength=1.0)
    return img


def slot_icon():
    S = 64
    s, c = surf(S, S)
    rr(c, 2, 2, S - 4, S - 4, 10)
    c.set_source_rgb(0.12, 0.12, 0.14)
    c.fill_preserve()
    c.set_source_rgb(*BRASS)
    c.set_line_width(3)
    c.stroke()
    # маленький планшет
    rr(c, 12, 15, 40, 30, 5)
    c.set_source_rgb(0.24, 0.25, 0.27)
    c.fill_preserve()
    c.set_source_rgb(*BRASS_LO)
    c.set_line_width(2)
    c.stroke()
    rr(c, 16, 19, 30, 22, 2)
    g = cairo.LinearGradient(0, 19, 0, 41)
    g.add_color_stop_rgb(0, 0.35, 0.8, 0.85)
    g.add_color_stop_rgb(1, 0.1, 0.35, 0.4)
    c.set_source(g)
    c.fill()
    for i in range(3):
        c.rectangle(19, 23 + i * 5, 18 - i * 4, 2)
        c.set_source_rgba(0.85, 1, 1, 0.8)
        c.fill()
    c.arc(48, 30, 2, 0, 2 * math.pi)
    c.set_source_rgb(1, 0.7, 0.3)
    c.fill()
    return to_pil(s)


if __name__ == "__main__":
    body().save(os.path.join(OUT, "tablet.png"))
    slot_icon().save(os.path.join(OUT, "tablet_slot.png"))
    print("tablet gfx ok")
