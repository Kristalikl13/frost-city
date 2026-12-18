"""Интерфейс «Город Стужи», вторая редакция: тёмное закалённое стекло и сталь, тонкие линии, янтарные акценты,
уголки-скобы вместо толстой золотой рамки, лёгкая изморозь только у верхней кромки. Размеры и раскладка
текстур те же, что у tools/gui.py (код в Ui.java не меняется). python3 tools/gui2.py → textures/gui/*.png + /tmp/ui2_mock.png"""
import math
import os

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

from gui import OUT, surf, to_pil, noise, rr, cairo

AMBER = (0.96, 0.66, 0.26)
AMBER_D = (0.62, 0.40, 0.14)
STEEL = (0.36, 0.42, 0.49)
GLASS = (0.055, 0.068, 0.085)


def grain(img, amp=3.0, seed=1):
    a = np.asarray(img).astype(float)
    n = noise(img.width, img.height, amp, seed)
    a[..., :3] = np.clip(a[..., :3] + n[..., None], 0, 255)
    return Image.fromarray(a.astype(np.uint8), "RGBA")


def rime(img, h=10, seed=4, strength=0.55):
    """Изморозь вдоль верхней кромки: неровная светлая полоска, тает книзу."""
    a = np.asarray(img).astype(float)
    W = img.width
    rng = np.random.default_rng(seed)
    edge = np.convolve(rng.uniform(0.3, 1, W + 8), np.ones(9) / 9, "valid")[:W]
    for y in range(min(h, img.height)):
        k = np.clip(edge - y / h, 0, 1) * strength * (1 - y / h)
        k *= (a[y, :, 3] > 0)
        a[y, :, :3] = a[y, :, :3] * (1 - k[:, None]) + np.array([200, 222, 240]) * k[:, None]
    return Image.fromarray(a.astype(np.uint8), "RGBA")


def brackets(c, x, y, w, h, L, lw, col, alpha=1.0):
    c.set_source_rgba(*col, alpha)
    c.set_line_width(lw)
    c.set_line_cap(cairo.LINE_CAP_SQUARE)
    for (px, py, dx, dy) in ((x, y, 1, 1), (x + w, y, -1, 1), (x, y + h, 1, -1), (x + w, y + h, -1, -1)):
        c.move_to(px, py + dy * L)
        c.line_to(px, py)
        c.line_to(px + dx * L, py)
    c.stroke()


def panel(w=128, h=128):
    s, c = surf(w, h)
    # тело: тёмное стекло, чуть светлее к верху
    rr(c, 1, 1, w - 2, h - 2, 5)
    g = cairo.LinearGradient(0, 0, 0, h)
    g.add_color_stop_rgba(0, 0.085, 0.10, 0.122, 0.94)
    g.add_color_stop_rgba(0.25, *GLASS, 0.93)
    g.add_color_stop_rgba(1, 0.04, 0.048, 0.06, 0.95)
    c.set_source(g)
    c.fill_preserve()
    # тонкая стальная кромка + внутренняя тёмная
    c.set_source_rgba(*STEEL, 0.55)
    c.set_line_width(2)
    c.stroke()
    rr(c, 4, 4, w - 8, h - 8, 3)
    c.set_source_rgba(0, 0, 0, 0.55)
    c.set_line_width(2)
    c.stroke()
    # латунные уголки-скобы
    brackets(c, 3, 3, w - 6, h - 6, 14, 2.4, AMBER, 0.9)
    # янтарная черта сверху по центру (как метка заголовка)
    c.set_source_rgba(*AMBER, 0.85)
    c.rectangle(w / 2 - 18, 1, 36, 2.2)
    c.fill()
    img = to_pil(s)
    img = grain(img, 2.4, 2)
    return rime(img, 9, 5, 0.42)


def inset(w=64, h=64):
    s, c = surf(w, h)
    rr(c, 1, 1, w - 2, h - 2, 3)
    c.set_source_rgba(0.025, 0.032, 0.042, 0.92)
    c.fill_preserve()
    c.set_source_rgba(*STEEL, 0.35)
    c.set_line_width(1.6)
    c.stroke()
    # внутренняя тень сверху
    g = cairo.LinearGradient(0, 2, 0, 10)
    g.add_color_stop_rgba(0, 0, 0, 0, 0.55)
    g.add_color_stop_rgba(1, 0, 0, 0, 0)
    c.set_source(g)
    c.rectangle(2, 2, w - 4, 8)
    c.fill()
    return grain(to_pil(s), 2, 3)


def button_state(c, y0, st):
    """st: 0 — обычная, 1 — под курсором, 2 — выключена."""
    w, h = 128, 40
    rr(c, 2, y0 + 2, w - 4, h - 4, 4)
    g = cairo.LinearGradient(0, y0, 0, y0 + h)
    if st == 1:
        g.add_color_stop_rgba(0, 0.30, 0.21, 0.10, 0.97)
        g.add_color_stop_rgba(1, 0.17, 0.11, 0.05, 0.97)
    elif st == 2:
        g.add_color_stop_rgba(0, 0.09, 0.10, 0.11, 0.85)
        g.add_color_stop_rgba(1, 0.06, 0.065, 0.075, 0.85)
    else:
        g.add_color_stop_rgba(0, 0.16, 0.185, 0.215, 0.96)
        g.add_color_stop_rgba(1, 0.085, 0.10, 0.12, 0.96)
    c.set_source(g)
    c.fill_preserve()
    c.set_line_width(2)
    if st == 1:
        c.set_source_rgba(*AMBER, 1)
    elif st == 2:
        c.set_source_rgba(*STEEL, 0.25)
    else:
        c.set_source_rgba(*STEEL, 0.75)
    c.stroke()
    # блик сверху
    c.set_source_rgba(1, 1, 1, 0.10 if st != 2 else 0.03)
    c.rectangle(6, y0 + 4, w - 12, 1.4)
    c.fill()
    # левая янтарная метка
    if st != 2:
        c.set_source_rgba(*(AMBER if st == 1 else AMBER_D), 0.95)
        c.rectangle(4, y0 + 10, 2.4, h - 20)
        c.fill()


def button():
    s, c = surf(128, 120)
    for st in range(3):
        button_state(c, st * 40, st)
    return grain(to_pil(s), 1.6, 4)


def frost(size=512):
    """Иней по краям экрана: тонкий, только у углов, без резких кристаллов."""
    yy, xx = np.mgrid[0:size, 0:size] / size
    d = np.minimum.reduce([xx, yy, 1 - xx, 1 - yy])
    corner = np.minimum(np.hypot(np.minimum(xx, 1 - xx), np.minimum(yy, 1 - yy)) * 1.6, 1)
    n = noise(size, size, 1, 9, blur=3)
    k = np.clip(1 - (d * 9 + corner * 1.1) + n * 0.12, 0, 1) ** 1.8
    a = np.zeros((size, size, 4))
    a[..., 0], a[..., 1], a[..., 2] = 214, 232, 246
    a[..., 3] = k * 95
    return Image.fromarray(a.astype(np.uint8), "RGBA")


def gauge():
    """Термометр HUD: тёмный циферблат, тонкое стальное кольцо, шкала −70…+20 по дуге 240° (от 150°), лёд → янтарь."""
    s, c = surf(128, 128)
    cx = cy = 64
    c.arc(cx, cy, 60, 0, 7); c.set_source_rgba(0.05, 0.06, 0.075, 0.96); c.fill()
    c.arc(cx, cy, 59, 0, 7); c.set_source_rgba(*STEEL, 0.8); c.set_line_width(2.4); c.stroke()
    c.arc(cx, cy, 54, 0, 7); c.set_source_rgba(0, 0, 0, 0.6); c.set_line_width(2); c.stroke()

    def ang(t):
        return math.radians(150 + 240 * (t + 70) / 90.0)
    for t0 in range(-70, 20):
        k = (t0 + 70) / 90
        col = (0.45 + 0.5 * k, 0.72 - 0.1 * k, 1.0 - 0.75 * k) if t0 < -10 else AMBER
        c.arc(cx, cy, 46, ang(t0), ang(t0 + 1.05)); c.set_source_rgba(*col, 0.9); c.set_line_width(4); c.stroke()
    for t in range(-70, 21, 5):
        a = ang(t)
        big = t % 15 == 5 or t in (-70, 20)
        r0 = 38 if big else 41
        c.move_to(cx + math.cos(a) * r0, cy + math.sin(a) * r0)
        c.line_to(cx + math.cos(a) * 43, cy + math.sin(a) * 43)
        c.set_source_rgba(0.93, 0.89, 0.81, 0.95 if big else 0.55); c.set_line_width(2 if big else 1.2); c.stroke()
    g = cairo.RadialGradient(cx, cy - 20, 4, cx, cy, 56)
    g.add_color_stop_rgba(0, 1, 1, 1, 0.08); g.add_color_stop_rgba(1, 1, 1, 1, 0)
    c.arc(cx, cy, 54, 0, 7); c.set_source(g); c.fill()
    return to_pil(s)


def tablet(W=1024, H=640):
    """Планшет: матовая тёмная сталь, скруглённые углы, тонкий кант, экран (64,58,896,524) с лёгким бирюзовым отливом."""
    s, c = surf(W, H)
    rr(c, 8, 12, W - 16, H - 16, 44); c.set_source_rgba(0, 0, 0, 0.5); c.fill()
    rr(c, 4, 4, W - 8, H - 12, 42)
    g = cairo.LinearGradient(0, 0, 0, H)
    g.add_color_stop_rgb(0, 0.17, 0.19, 0.215)
    g.add_color_stop_rgb(1, 0.085, 0.095, 0.11)
    c.set_source(g); c.fill_preserve()
    c.set_source_rgba(*STEEL, 0.7); c.set_line_width(3); c.stroke()
    rr(c, 16, 16, W - 32, H - 36, 32); c.set_source_rgba(1, 1, 1, 0.05); c.set_line_width(2); c.stroke()
    # экран
    sx, sy, sw, sh = 64, 58, 896, 524
    rr(c, sx - 6, sy - 6, sw + 12, sh + 12, 10); c.set_source_rgba(0, 0, 0, 0.85); c.fill()
    rr(c, sx, sy, sw, sh, 6)
    g = cairo.LinearGradient(0, sy, 0, sy + sh)
    g.add_color_stop_rgb(0, 0.045, 0.085, 0.10)
    g.add_color_stop_rgb(1, 0.025, 0.045, 0.06)
    c.set_source(g); c.fill()
    # блик по стеклу
    c.move_to(sx + 40, sy); c.line_to(sx + 260, sy); c.line_to(sx + 120, sy + sh); c.line_to(sx - 100 + 40, sy + sh); c.close_path()
    c.save(); rr(c, sx, sy, sw, sh, 6); c.clip()
    c.move_to(sx + 60, sy); c.line_to(sx + 230, sy); c.line_to(sx + 90, sy + sh); c.line_to(sx - 80, sy + sh); c.close_path()
    c.set_source_rgba(1, 1, 1, 0.025); c.fill(); c.restore()
    # индикатор и камера
    c.arc(W - 30, H / 2 - 30, 5, 0, 7); c.set_source_rgba(*AMBER, 0.95); c.fill()
    c.arc(W - 30, H / 2 - 30, 9, 0, 7); c.set_source_rgba(*AMBER, 0.18); c.fill()
    c.arc(W / 2, 30, 4, 0, 7); c.set_source_rgba(0.02, 0.025, 0.03, 1); c.fill()
    c.set_source_rgba(*AMBER, 0.55); c.rectangle(W / 2 - 60, H - 30, 120, 2); c.fill()
    c.select_font_face("DejaVu Sans", cairo.FONT_SLANT_NORMAL, cairo.FONT_WEIGHT_BOLD); c.set_font_size(13)
    t = "П Р Е Д Е Л"
    ext = c.text_extents(t)
    c.move_to(W / 2 - ext[4] / 2, H - 38); c.set_source_rgba(*STEEL, 0.75); c.show_text(t)
    img = grain(to_pil(s), 2.2, 6)
    return rime(img, 14, 8, 0.3)


def duotone(im):
    """Единая палитра значков: кремовый по яркости, тёплые места — янтарь, холодные — лёд."""
    a = np.asarray(im.convert("RGBA")).astype(float)
    rgb, al = a[..., :3] / 255, a[..., 3]
    lum = (rgb * [0.3, 0.55, 0.15]).sum(-1)
    warm = (rgb[..., 0] - rgb[..., 2]) > 0.25
    cold = (rgb[..., 2] - rgb[..., 0]) > 0.18
    cream, amber, ice = np.array([237, 228, 207.]), np.array([245, 168, 66.]), np.array([168, 212, 255.])
    out = np.zeros_like(a)
    n = im.width // 64
    for gy in range(im.height // 64):
        for gx in range(n):
            sl = (slice(gy * 64, gy * 64 + 64), slice(gx * 64, gx * 64 + 64))
            L, A = lum[sl], al[sl]
            m = A > 20
            if not m.any():
                continue
            lo, hi = np.percentile(L[m], 5), np.percentile(L[m], 95)
            k = (0.42 + 0.58 * np.clip((L - lo) / max(hi - lo, 1e-3), 0, 1))[..., None]
            base = np.where(warm[sl][..., None], amber, np.where(cold[sl][..., None], ice, cream))
            out[sl][..., :3] = base * k
            out[sl][..., 3] = A
    return Image.fromarray(np.clip(out, 0, 255).astype(np.uint8), "RGBA")


def gen_gauge():
    """Манометр генератора 0…100 по дуге 270° (от 135°): тёмный циферблат, зелёная — янтарная — красная зоны, цифры."""
    s, c = surf(128, 128)
    cx = cy = 64
    c.arc(cx, cy, 61, 0, 7); c.set_source_rgba(0.05, 0.06, 0.075, 0.97); c.fill()
    c.arc(cx, cy, 60, 0, 7); c.set_source_rgba(*STEEL, 0.85); c.set_line_width(2.6); c.stroke()
    c.arc(cx, cy, 55, 0, 7); c.set_source_rgba(0, 0, 0, 0.6); c.set_line_width(2); c.stroke()

    def ang(v):
        return math.radians(135 + 270 * v / 100)
    for v0, v1, col in ((0, 50, (0.45, 0.70, 0.55)), (50, 80, AMBER), (80, 100, (0.88, 0.33, 0.24))):
        c.arc(cx, cy, 48, ang(v0), ang(v1)); c.set_source_rgba(*col, 0.9); c.set_line_width(4.5); c.stroke()
    for v in range(0, 101, 5):
        a = ang(v)
        big = v % 25 == 0
        r0 = 39 if big else 42
        c.move_to(cx + math.cos(a) * r0, cy + math.sin(a) * r0); c.line_to(cx + math.cos(a) * 45, cy + math.sin(a) * 45)
        c.set_source_rgba(0.93, 0.89, 0.81, 0.95 if big else 0.5); c.set_line_width(2 if big else 1.1); c.stroke()
    c.select_font_face("DejaVu Sans", cairo.FONT_SLANT_NORMAL, cairo.FONT_WEIGHT_BOLD); c.set_font_size(10)
    for v in (0, 25, 50, 75, 100):
        a = ang(v)
        t = str(v)
        e = c.text_extents(t)
        c.move_to(cx + math.cos(a) * 30 - e[4] / 2, cy + math.sin(a) * 30 + e[3] / 2)
        c.set_source_rgba(0.93, 0.89, 0.81, 0.9); c.show_text(t)
    g = cairo.RadialGradient(cx, cy - 22, 4, cx, cy, 58)
    g.add_color_stop_rgba(0, 1, 1, 1, 0.07); g.add_color_stop_rgba(1, 1, 1, 1, 0)
    c.arc(cx, cy, 55, 0, 7); c.set_source(g); c.fill()
    return to_pil(s)


def nine(img, tw, th, v0, vh, b, w, h, s=0.5):
    """Та же растяжка, что Ui.nine (для макета)."""
    e = max(1, round(b * s))
    out = Image.new("RGBA", (w, h))
    def part(u, v, uw, vhh, x, y, ww, hh):
        if ww <= 0 or hh <= 0:
            return
        out.alpha_composite(img.crop((u, v, u + uw, v + vhh)).resize((ww, hh), Image.NEAREST), (x, y))
    mid, midv = tw - 2 * b, vh - 2 * b
    cw, ch = w - 2 * e, h - 2 * e
    part(0, v0, b, b, 0, 0, e, e); part(tw - b, v0, b, b, w - e, 0, e, e)
    part(0, v0 + vh - b, b, b, 0, h - e, e, e); part(tw - b, v0 + vh - b, b, b, w - e, h - e, e, e)
    part(b, v0, mid, b, e, 0, cw, e); part(b, v0 + vh - b, mid, b, e, h - e, cw, e)
    part(0, v0 + b, b, midv, 0, e, e, ch); part(tw - b, v0 + b, b, midv, w - e, e, e, ch)
    part(b, v0 + b, mid, midv, e, e, cw, ch)
    return out


def mock(P, I, B, F):
    """Макет экрана в масштабе GUI ×2 поверх кадра города."""
    bg = Image.open("/tmp/p_street.jpg").convert("RGBA").resize((960, 540)) if os.path.exists("/tmp/p_street.jpg") else Image.new("RGBA", (960, 540), (40, 50, 60, 255))
    bg = Image.alpha_composite(bg, Image.new("RGBA", bg.size, (6, 10, 16, 150)))
    bg.alpha_composite(F.resize(bg.size))
    S = 2
    pw, ph = 200, 160
    p = nine(P, 128, 128, 0, 128, 24, pw, ph)
    bg.alpha_composite(p.resize((pw * S, ph * S), Image.NEAREST), (80, 60))
    ins = nine(I, 64, 64, 0, 64, 12, 180, 70)
    bg.alpha_composite(ins.resize((180 * S, 70 * S), Image.NEAREST), (100, 140))
    for i, st in enumerate((0, 1, 2)):
        bb = nine(B, 128, 120, st * 40, 40, 12, 56, 20)
        bg.alpha_composite(bb.resize((56 * S, 20 * S), Image.NEAREST), (100 + i * 122, 300))
    d = ImageDraw.Draw(bg)
    d.text((260, 80), "СОВЕТ ПРЕДЕЛА", fill=(237, 228, 207))
    d.line([(240, 96), (380, 96)], fill=(245, 168, 66), width=2)
    return bg


if __name__ == "__main__":
    P, I, B, F = panel(), inset(), button(), frost()
    for n, im in (("panel", P), ("inset", I), ("button", B), ("frost", F), ("gauge", gauge()), ("tablet", tablet()), ("gen_gauge", gen_gauge()), ("icons", duotone(__import__("gui").icons()))):
        im.save(os.path.join(OUT, n + ".png"))
    mock(P, I, B, F).save("/tmp/ui2_mock.png")
    print("ui2 ok")
