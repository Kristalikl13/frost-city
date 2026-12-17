"""Текстуры пакета 6: снежинки, позёмка, пар дыхания, иконка обморожения, зимняя одежда (предметы и слои брони).
python3 tools/weather_tex.py"""
import math
import os
import random

from PIL import Image

ROOT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "frostcity")


def save(img, rel):
    p = os.path.join(ROOT, "textures", rel + ".png")
    os.makedirs(os.path.dirname(p), exist_ok=True)
    img.save(p)


def clamp(v):
    return max(0, min(255, int(round(v))))


def shade(c, k):
    return tuple(clamp(x * k) for x in c[:3]) + ((c[3],) if len(c) > 3 else (255,))


def mix(a, b, t):
    return tuple(clamp(a[i] + (b[i] - a[i]) * t) for i in range(3)) + (255,)


# ------------------------------------------------------------------ частицы
def soft(size, r, cx=None, cy=None, edge=1.0, alpha=255, col=(255, 255, 255)):
    im = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    cx = size / 2 if cx is None else cx
    cy = size / 2 if cy is None else cy
    for y in range(size):
        for x in range(size):
            d = math.hypot(x + 0.5 - cx, y + 0.5 - cy)
            a = max(0.0, min(1.0, (r - d) / edge + 0.5))
            if a > 0:
                im.putpixel((x, y), col + (clamp(alpha * a),))
    return im


def flake_crystal(size=16):
    im = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    c = size / 2 - 0.5
    for k in range(6):
        ang = k * math.pi / 3
        for s in range(0, 7):
            x, y = c + math.cos(ang) * s, c + math.sin(ang) * s
            a = 255 if s < 6 else 140
            im.putpixel((int(round(x)), int(round(y))), (240, 248, 255, a))
            if s == 4:
                for side in (-1, 1):
                    bx = x + math.cos(ang + side * 1.0) * 1.6
                    by = y + math.sin(ang + side * 1.0) * 1.6
                    im.putpixel((int(round(bx)), int(round(by))), (230, 242, 255, 190))
    im.putpixel((int(c), int(c)), (255, 255, 255, 255))
    return im


def crystal(seed, arms_len=0.92, branches=3, thick=2.2, glow=True):
    """Снежинка-кристалл: 6 лучей с веточками, сглаженная (рисуем в 64 px и уменьшаем до 16)."""
    from PIL import ImageDraw, ImageFilter
    r = random.Random(seed)
    S = 64
    im = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    c = S / 2
    L = S / 2 * arms_len
    rot = r.random() * math.pi / 3
    br = [(0.35 + 0.5 * i / max(1, branches - 1), 0.32 - 0.18 * i / max(1, branches - 1)) for i in range(branches)]
    for k in range(6):
        a = rot + k * math.pi / 3
        x1, y1 = c + math.cos(a) * L, c + math.sin(a) * L
        d.line((c, c, x1, y1), fill=(245, 250, 255, 255), width=int(thick * 2))
        for t, bl in br:
            bx, by = c + math.cos(a) * L * t, c + math.sin(a) * L * t
            for side in (-1, 1):
                b = a + side * math.pi / 3
                d.line((bx, by, bx + math.cos(b) * L * bl, by + math.sin(b) * L * bl), fill=(235, 245, 255, 255), width=int(thick * 1.5))
    d.ellipse((c - 5, c - 5, c + 5, c + 5), fill=(255, 255, 255, 255))
    if glow:
        g = im.filter(ImageFilter.GaussianBlur(4))
        base = Image.new("RGBA", (S, S), (0, 0, 0, 0))
        base.alpha_composite(g)
        base.alpha_composite(im)
        im = base
    return im.resize((16, 16), Image.LANCZOS)


def fluff(seed, n=7):
    """Пушистое хлопье: слипшиеся кристаллики, мягкий край."""
    from PIL import ImageDraw, ImageFilter
    r = random.Random(seed)
    S = 64
    im = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    for i in range(n):
        x, y = 32 + r.uniform(-12, 12), 32 + r.uniform(-12, 12)
        rr = r.uniform(5, 10)
        d.ellipse((x - rr, y - rr, x + rr, y + rr), fill=(248, 251, 255, r.randint(170, 240)))
    im = im.filter(ImageFilter.GaussianBlur(2.2))
    for i in range(14):   # блёстки
        x, y = 32 + r.uniform(-14, 14), 32 + r.uniform(-14, 14)
        d2 = ImageDraw.Draw(im)
        d2.ellipse((x - 1.5, y - 1.5, x + 1.5, y + 1.5), fill=(255, 255, 255, 255))
    return im.resize((16, 16), Image.LANCZOS)


def dot(seed, r0):
    from PIL import ImageDraw, ImageFilter
    S = 64
    im = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.ellipse((32 - r0, 32 - r0, 32 + r0, 32 + r0), fill=(255, 255, 255, 255))
    im = im.filter(ImageFilter.GaussianBlur(r0 * 0.45))
    return im.resize((16, 16), Image.LANCZOS)


def particles():
    rnd = random.Random(7)
    flakes = [dot(1, 9), dot(2, 12), dot(3, 7),
              crystal(4), crystal(5, 0.95, 2, 2.6), crystal(6, 0.9, 4, 1.8),
              fluff(7), fluff(8, 9), fluff(9, 5)]
    for i, im in enumerate(flakes):
        save(im, f"particle/snow_{i}")
    # позёмка: вытянутые размытые клочья
    for i in range(3):
        im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        for x in range(16):
            for y in range(16):
                dx = (x + 0.5 - 8) / (7.5 - i)
                dy = (y + 0.5 - 8) / (2.0 + i * 0.6)
                d = dx * dx + dy * dy
                a = max(0, 1 - d) ** 1.6 * (0.6 + 0.4 * rnd.random())
                if a > 0.02:
                    im.putpixel((x, y), (245, 250, 255, clamp(200 * a)))
        save(im, f"particle/drift_{i}")
    # пар дыхания: мягкие клубы с неровным краем
    for i in range(4):
        im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        blobs = [(8 + rnd.uniform(-2.5, 2.5), 8 + rnd.uniform(-2.5, 2.5), rnd.uniform(2.5, 4.5)) for _ in range(5)]
        for y in range(16):
            for x in range(16):
                a = 0
                for bx, by, br in blobs:
                    d = math.hypot(x + 0.5 - bx, y + 0.5 - by) / br
                    a += max(0, 1 - d * d)
                a = min(1, a) * (0.85 + 0.15 * rnd.random())
                if a > 0.03:
                    im.putpixel((x, y), (250, 252, 255, clamp(210 * a)))
        save(im, f"particle/breath_{i}")
    js = lambda names: {"textures": [f"frostcity:{n}" for n in names]}
    import json
    for name, files in (("snowflake", [f"snow_{i}" for i in range(len(flakes))]),
                        ("drift", [f"drift_{i}" for i in range(3)]),
                        ("breath", [f"breath_{i}" for i in range(4)])):
        p = os.path.join(ROOT, "particles", name + ".json")
        os.makedirs(os.path.dirname(p), exist_ok=True)
        with open(p, "w") as f:
            json.dump(js(files), f)


# ------------------------------------------------------------------ иконка эффекта
def frostbite_icon():
    im = Image.new("RGBA", (18, 18), (0, 0, 0, 0))
    c = 8.5
    for k in range(6):
        ang = k * math.pi / 3 + math.pi / 6
        for s10 in range(0, 80):
            s = s10 / 10
            x, y = c + math.cos(ang) * s, c + math.sin(ang) * s
            col = mix((255, 255, 255), (90, 170, 230), s / 8)
            im.putpixel((int(round(x)), int(round(y))), col)
            if abs(s - 4.5) < 0.05 or abs(s - 6.5) < 0.05:
                for side in (-1, 1):
                    for t in (1, 2):
                        bx = x + math.cos(ang + side * 0.9) * t
                        by = y + math.sin(ang + side * 0.9) * t
                        if 0 <= bx < 18 and 0 <= by < 18:
                            im.putpixel((int(round(bx)), int(round(by))), mix((210, 235, 255), (90, 160, 220), t / 2))
    # тёмная обводка
    out = im.copy()
    for y in range(18):
        for x in range(18):
            if im.getpixel((x, y))[3] == 0:
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    if 0 <= x + dx < 18 and 0 <= y + dy < 18 and im.getpixel((x + dx, y + dy))[3] > 0:
                        out.putpixel((x, y), (20, 40, 70, 255))
                        break
    save(out, "mob_effect/frostbite")


# ------------------------------------------------------------------ материалы
R = random.Random(11)
FUR = (226, 214, 190)
FUR_D = (176, 160, 134)
SHEEP = (150, 104, 62)
SHEEP_D = (104, 70, 40)
FELT = (128, 124, 118)
FELT_D = (92, 88, 84)
QUILT = (78, 86, 70)
QUILT_D = (52, 58, 46)
BRASS = (214, 170, 82)
BRASS_D = (140, 100, 40)
RUBBER = (40, 38, 40)
USH = (120, 96, 74)       # мех ушанки (тёмная овчина)
USH_D = (82, 64, 50)


def fur(x, y, base, dark, seed=0):
    r = random.Random(x * 131 + y * 71 + seed)
    v = r.random()
    if v < 0.18:
        return dark + (255,)
    if v > 0.86:
        return shade(base, 1.08)
    return mix(base, dark, r.random() * 0.35)


def leather(x, y, base, seed=0):
    r = random.Random(x * 37 + y * 113 + seed)
    return shade(base, 0.92 + r.random() * 0.14)


def felt(x, y, base, seed=0):
    r = random.Random(x * 17 + y * 29 + seed)
    return shade(base, 0.9 + r.random() * 0.18)


def rect(im, x0, y0, x1, y1, fn):
    for y in range(y0, y1):
        for x in range(x0, x1):
            c = fn(x, y)
            if c is not None:
                im.putpixel((x, y), c)


# ------------------------------------------------------------------ слой 1: ушанка, тулуп, валенки
def layer1():
    im = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    # ---- ушанка (голова 8x8x8 в (0,0))
    rect(im, 8, 0, 16, 8, lambda x, y: fur(x, y, USH, USH_D, 1))          # верх
    rect(im, 0, 8, 8, 16, lambda x, y: fur(x, y, USH, USH_D, 2))          # правый бок — уши опущены
    rect(im, 16, 8, 24, 16, lambda x, y: fur(x, y, USH, USH_D, 3))        # левый бок
    rect(im, 24, 8, 32, 16, lambda x, y: fur(x, y, USH, USH_D, 4) if y < 14 else None)   # затылок
    # перёд: отвёрнутый меховой козырёк (3 ряда), лицо открыто, по краям — уши
    def front(x, y):
        if y < 11:
            return fur(x, y, FUR, FUR_D, 5) if y >= 9 else fur(x, y, USH, USH_D, 5)
        if x in (8, 15):
            return fur(x, y, USH, USH_D, 6)
        return None
    rect(im, 8, 8, 16, 16, front)
    # латунная кокарда-шестерня
    for x, y, c in ((11, 9, BRASS), (12, 9, BRASS), (11, 10, BRASS_D), (12, 10, BRASS), (10, 9, BRASS_D), (13, 10, BRASS_D)):
        im.putpixel((x, y), c + (255,))
    # завязки ушей на боках
    for x in (3, 4, 19, 20):
        im.putpixel((x, 15), SHEEP_D + (255,))
    # ---- тулуп: тело (16,16) 8x12x4
    def coat(x, y, front_x0=None):
        return leather(x, y, SHEEP, 9)
    rect(im, 20, 16, 28, 20, lambda x, y: fur(x, y, FUR, FUR_D, 10))        # плечи сверху — мех
    rect(im, 28, 16, 36, 20, lambda x, y: leather(x, y, SHEEP_D, 11))
    rect(im, 16, 20, 20, 32, coat)                                           # правый бок
    rect(im, 28, 20, 32, 32, coat)                                           # левый бок
    rect(im, 32, 20, 40, 32, coat)                                           # спина
    rect(im, 20, 20, 28, 32, coat)                                           # перёд
    # меховой воротник спереди и сзади
    rect(im, 20, 20, 28, 22, lambda x, y: fur(x, y, FUR, FUR_D, 12))
    rect(im, 32, 20, 40, 22, lambda x, y: fur(x, y, FUR, FUR_D, 13))
    rect(im, 16, 20, 20, 21, lambda x, y: fur(x, y, FUR, FUR_D, 14))
    rect(im, 28, 20, 32, 21, lambda x, y: fur(x, y, FUR, FUR_D, 15))
    # запах: меховая планка по центру и пуговицы-палочки
    for y in range(22, 32):
        im.putpixel((24, y), fur(24, y, FUR, FUR_D, 16))
        im.putpixel((23, y), shade(SHEEP, 0.7))
    for y in (23, 25, 30):
        im.putpixel((25, y), (70, 46, 26, 255))
    # пояс с пряжкой
    for x in list(range(16, 40)):
        im.putpixel((x, 27), (54, 36, 24, 255))
    for x, c in ((23, BRASS), (24, BRASS_D), (25, BRASS)):
        im.putpixel((x, 27), c + (255,))
    # подол — мех
    rect(im, 16, 31, 40, 32, lambda x, y: fur(x, y, FUR, FUR_D, 17))
    # швы на спине
    for y in range(22, 31):
        if y != 27:
            im.putpixel((36, y), shade(SHEEP, 0.78))
    # ---- рукава (40,16) 4x12x4
    rect(im, 44, 16, 48, 20, lambda x, y: fur(x, y, FUR, FUR_D, 18))     # плечо
    rect(im, 48, 16, 52, 20, lambda x, y: fur(x, y, FUR, FUR_D, 19))     # манжета снизу
    rect(im, 40, 20, 56, 32, lambda x, y: leather(x, y, SHEEP, 20))
    rect(im, 40, 29, 56, 32, lambda x, y: fur(x, y, FUR, FUR_D, 21))     # меховые манжеты
    for x in range(40, 56):
        im.putpixel((x, 24), shade(SHEEP, 0.8))                         # шов на локте
    # ---- валенки: ноги (0,16) 4x12x4, нижние 7 рядов
    rect(im, 4, 16, 8, 20, lambda x, y: None)
    rect(im, 8, 16, 12, 20, lambda x, y: (60, 56, 52, 255))                # подошва
    def boot(x, y):
        if y < 25:
            return None
        if y == 25:
            return felt(x, y, shade(FELT, 1.12), 22)                    # отворот
        if y >= 30:
            return felt(x, y, RUBBER, 23)                                # галоши
        return felt(x, y, FELT, 22)
    rect(im, 0, 20, 16, 32, boot)
    return im


def layer2():
    im = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    # ватные штаны: низ тела (пояс) и ноги, стёганые полосы
    def quilt(x, y, seed):
        c = felt(x, y, QUILT, seed)
        if (y - 20) % 3 == 0:
            return QUILT_D + (255,)
        return c
    rect(im, 16, 26, 40, 32, lambda x, y: quilt(x, y, 30))
    for x in range(16, 40):
        im.putpixel((x, 26), (44, 40, 34, 255))                           # ремень
    rect(im, 4, 16, 8, 20, lambda x, y: felt(x, y, QUILT, 31))
    rect(im, 8, 16, 12, 20, lambda x, y: felt(x, y, QUILT_D, 32))
    rect(im, 0, 20, 16, 32, lambda x, y: quilt(x, y, 33))
    # заплатка на колене
    for x, y in ((5, 24), (6, 24), (5, 25), (6, 25)):
        im.putpixel((x, y), (96, 82, 62, 255))
    return im


# ------------------------------------------------------------------ иконки предметов 16x16
def outline(im, col=(30, 22, 16, 255)):
    out = im.copy()
    for y in range(16):
        for x in range(16):
            if im.getpixel((x, y))[3] == 0:
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    if 0 <= x + dx < 16 and 0 <= y + dy < 16 and im.getpixel((x + dx, y + dy))[3] > 0:
                        out.putpixel((x, y), col)
                        break
    return out


def from_mask(rows, palette, seed):
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch == ".":
                continue
            fn = palette[ch]
            im.putpixel((x, y), fn(x, y) if callable(fn) else fn + (255,))
    return outline(im)


def lit(base, dark, light_top=True):
    def f(x, y):
        k = 1.12 - (x + y) / 30 * 0.3
        r = random.Random(x * 7 + y * 13)
        return mix(shade(base, k), dark, r.random() * 0.25)
    return f


def items():
    ushanka = [
        "................",
        "................",
        "................",
        ".....dddddd.....",
        "....dbbbbbbd....",
        "...dbbbbbbbbd...",
        "...ffffgffffd...",
        "..dfffggg fffd..".replace(" ", "f"),
        "..dbbbbbbbbbbd..",
        "..bb.dbbbbd.bb..",
        "..bb........bb..",
        "..bb........bb..",
        "..bb........bb..",
        "...s........s...",
        "...s........s...",
        "................",
    ]
    ush = from_mask(ushanka, {"d": lambda x, y: fur(x, y, USH_D, (60, 46, 36), 1), "b": lambda x, y: fur(x, y, USH, USH_D, 2),
                              "f": lambda x, y: fur(x, y, FUR, FUR_D, 3), "g": BRASS, "s": SHEEP_D}, 1)
    save(ush, "item/ushanka")
    tulup = [
        "................",
        "...ff.....ff....",
        "..fffff.fffff...",
        ".llfffffffffll..",
        ".lllllfflllllll.",
        ".llllllflllllll.",
        "lllll.lflo.lllll",
        "llll.llflll.llll",
        "llll.lllflo.llll",
        "ffff.kkkgkkk.fff",
        "ffff.llflll.ffff",
        ".....lllfllo....",
        ".....llflll.....",
        ".....fffffff....",
        "................",
        "................",
    ]
    tu = from_mask(tulup, {"f": lambda x, y: fur(x, y, FUR, FUR_D, 4), "l": lit(SHEEP, SHEEP_D), "o": (70, 46, 26),
                           "k": (54, 36, 24), "g": BRASS}, 2)
    save(tu, "item/tulup")
    pants = [
        "................",
        "................",
        "...kkkkgkkkk....",
        "...qqqqqqqqq....",
        "...QQQQQQQQQ....",
        "...qqqqqqqqq....",
        "...qqqq.qqqq....",
        "...QQQQ.QQQQ....",
        "...qqqq.qqqq....",
        "...qpqq.qqqq....",
        "...QQQQ.QQQQ....",
        "...qqqq.qqqq....",
        "...qqqq.qqqq....",
        "...QQQQ.QQQQ....",
        "................",
        "................",
    ]
    pa = from_mask(pants, {"q": lit(QUILT, QUILT_D), "Q": QUILT_D, "k": (44, 40, 34), "g": BRASS, "p": (96, 82, 62)}, 3)
    save(pa, "item/vatniki")
    boots = [
        "................",
        "................",
        "..HHHH...HHHH...",
        "..eeee...eeee...",
        "..eeee...eeee...",
        "..eeee...eeee...",
        "..eeee...eeee...",
        "..eeee...eeee...",
        "..eeee...eeee...",
        "..eeeee..eeeee..",
        "..eeeeee.eeeeee.",
        "..rrrrrr.rrrrrr.",
        "..rrrrrr.rrrrrr.",
        "................",
        "................",
        "................",
    ]
    bo = from_mask(boots, {"e": lit(FELT, FELT_D), "H": lambda x, y: felt(x, y, shade(FELT, 1.15), 5), "r": lit(RUBBER, (20, 20, 22))}, 4)
    save(bo, "item/valenki")


if __name__ == "__main__":
    particles()
    frostbite_icon()
    save(layer1(), "models/armor/winter_layer_1")
    save(layer2(), "models/armor/winter_layer_2")
    items()
    print("weather textures ok")
