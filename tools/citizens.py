"""Скины горожан Предела (64x64, раскладка как у игрока): тулупы, шинели, ватники, ушанки, вязаные шапки, шарфы, валенки.
python3 tools/citizens.py"""
import os
import random

from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "frostcity", "textures", "entity", "citizen")


def cl(v):
    return max(0, min(255, int(round(v))))


def sh(c, k):
    return (cl(c[0] * k), cl(c[1] * k), cl(c[2] * k), 255)


def mix(a, b, t):
    return tuple(cl(a[i] + (b[i] - a[i]) * t) for i in range(3)) + (255,)


def box(im, u, v, w, h, d, fn):
    faces = {"top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d), "right": (u, v + d, d, h), "front": (u + d, v + d, w, h),
             "left": (u + d + w, v + d, d, h), "back": (u + 2 * d + w, v + d, w, h)}
    for f, (x0, y0, fw, fh) in faces.items():
        for y in range(fh):
            for x in range(fw):
                c = fn(f, x, y, fw, fh)
                if c is not None:
                    im.putpixel((x0 + x, y0 + y), c)


SKINS = [(232, 196, 170), (214, 170, 140), (190, 140, 110), (150, 104, 78), (240, 210, 190)]
HAIR = [(70, 50, 34), (40, 30, 24), (150, 110, 60), (120, 120, 116), (180, 140, 90)]
COATS = [  # основной цвет, отделка/мех, пояс
    ((128, 88, 54), (226, 214, 190), (54, 36, 24)),     # тулуп
    ((92, 96, 102), (60, 62, 66), (40, 32, 26)),         # серая шинель
    ((54, 64, 92), (190, 160, 90), (30, 30, 36)),        # синий бушлат с латунью
    ((84, 92, 66), (60, 66, 48), (44, 40, 34)),          # ватник
    ((110, 50, 44), (220, 210, 196), (50, 30, 26)),      # бордовое пальто с мехом
    ((70, 56, 44), (150, 120, 80), (36, 28, 22)),        # кожанка
]
SCARVES = [(170, 40, 36), (60, 90, 150), (200, 170, 60), (90, 130, 80), (220, 220, 220)]
HATS = ["ushanka", "knit", "hood", "cap"]


def make(seed, guard=False):
    r = random.Random(seed)
    skin = r.choice(SKINS)
    hair = r.choice(HAIR)
    coat, trim, belt = r.choice(COATS)
    scarf = r.choice(SCARVES)
    hat = HATS[seed % len(HATS)]
    hatc = r.choice([(96, 76, 58), (60, 50, 44), (140, 40, 40), (50, 60, 90), (120, 120, 110)])
    if guard:   # стража: тёмно-синяя шинель, чёрный ремень, фуражка, красный шарф
        coat, trim, belt, scarf, hat, hatc = (50, 58, 76), (34, 38, 50), (18, 18, 22), (150, 36, 32), "cap", (38, 42, 56)
    pants = r.choice([(46, 44, 50), (60, 54, 44), (40, 44, 56)])
    boots = r.choice([(110, 106, 100), (50, 46, 44), (80, 60, 44)])
    im = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    n = lambda: 0.9 + r.random() * 0.16

    # ---------- голова
    def head(f, x, y, w, h):
        if f == "top":
            return sh(hair, n())
        if f == "bottom":
            return sh(skin, 0.8)
        c = sh(skin, n() * (0.95 if f in ("right", "left") else 1))
        if y < 2:
            c = sh(hair, n())
        if f == "front":
            if y == 3 and x in (1, 2, 5, 6):
                c = sh(hair, 0.8)                       # брови
            if y == 4 and x in (1, 2, 5, 6):
                c = (245, 245, 245, 255) if x in (1, 5) else (50, 60, 80, 255)
            if y == 5 and x in (1, 6):
                c = mix(c, (220, 110, 100), 0.55)       # румянец от мороза
            if y == 5 and x in (3, 4):
                c = sh(skin, 0.82)                       # нос
            if y == 6 and x in (3, 4):
                c = (150, 80, 70, 255)                   # рот
            if seed % 3 == 0 and y == 7 and 1 <= x <= 6:
                c = sh(hair, 0.9)                        # борода
        if f == "back" and y < 6:
            c = sh(hair, n())
        return c

    box(im, 0, 0, 8, 8, 8, head)

    # ---------- шапка (слой головы)
    def hatfn(f, x, y, w, h):
        if hat == "ushanka":
            fur = mix(hatc, (200, 190, 170), 0.25)
            if f == "top":
                return sh(hatc, n())
            if f == "bottom":
                return None
            if f == "front":
                if y < 3:
                    return sh(fur if y == 2 else hatc, n())
                return sh(fur, n()) if x in (0, 7) else None
            if f in ("right", "left"):
                return sh(fur, n()) if y < 7 else None   # опущенные уши
            if f == "back":
                return sh(hatc, n()) if y < 6 else None
        if hat == "knit":
            if f == "top":
                return sh(hatc, n() * (1.15 if (x + y) % 2 else 1))
            if f == "bottom":
                return None
            if y < 3:
                return sh(hatc if y < 2 else mix(hatc, (240, 240, 240), 0.5), n() * (1.1 if x % 2 else 0.95))
            return None
        if hat == "hood":
            if f == "top":
                return sh(coat, n())
            if f == "bottom":
                return None
            if f == "front":
                return sh(trim, n()) if (y < 2 or x in (0, 7)) else None
            return sh(coat, n())
        if hat == "cap":
            if f == "top":
                return sh(hatc, n())
            if f == "front" and y < 2:
                return sh(hatc, n() * 0.8)
            if f in ("right", "left", "back") and y < 2:
                return sh(hatc, n())
            return None

    box(im, 32, 0, 8, 8, 8, hatfn)

    # ---------- тело и пальто
    def body(f, x, y, w, h):
        if f in ("top", "bottom"):
            return sh(coat, 0.85)
        c = sh(coat, n())
        if y < 2:
            c = sh(scarf, n() * (1.1 if x % 2 else 0.95))   # шарф
        if f == "front":
            if 2 <= y and x in (3, 4):
                c = sh(trim, n()) if coat != COATS[1][0] else sh(coat, 0.75)   # планка
            if y in (4, 6, 8) and x == 5:
                c = (200, 170, 90, 255)                                       # пуговицы
            if seed % 2 == 0 and y == 2 and x in (2, 3):
                c = sh(scarf, 0.85)                                            # хвост шарфа
        if y == 8:
            c = sh(belt, n())
        if y == 8 and f == "front" and x in (3, 4):
            c = (190, 160, 80, 255)
        if y == 11:
            c = sh(trim, n() * 0.95)
        return c

    box(im, 16, 16, 8, 12, 4, body)

    def jacket(f, x, y, w, h):   # верхний слой — меховой воротник и подол
        if f in ("top", "bottom"):
            return None
        if y < 2 and hat != "hood":
            return sh(trim, n()) if coat in (COATS[0][0], COATS[4][0]) else None
        if y >= 10:
            return sh(coat, n() * 0.95)
        return None

    box(im, 16, 32, 8, 12, 4, jacket)

    # ---------- руки (рукава и варежки)
    mitt = r.choice([(150, 40, 40), (60, 60, 64), (200, 190, 170), (80, 100, 60)])

    def arm(f, x, y, w, h):
        if f == "top":
            return sh(coat, 0.9)
        if f == "bottom":
            return sh(mitt, 0.9)
        if y >= 10:
            return sh(mitt, n())
        if y == 9:
            return sh(trim, n())
        c = sh(coat, n() * (0.92 if f == "back" else 1))
        if y == 4:
            c = sh(coat, 0.82)    # складка на локте
        return c

    box(im, 40, 16, 4, 12, 4, arm)
    box(im, 32, 48, 4, 12, 4, arm)

    # ---------- ноги (полы пальто, штаны, валенки)
    def leg(f, x, y, w, h):
        if f == "top":
            return sh(pants, 0.9)
        if f == "bottom":
            return sh(boots, 0.7)
        if y < 4:
            return sh(coat, n())        # полы пальто
        if y == 4:
            return sh(trim, n() * 0.95)
        if y >= 7:
            c = sh(boots, n())
            if y == 7:
                c = sh(boots, 1.15)
            if y == 11:
                c = sh(boots, 0.6)
            return c
        return sh(pants, n())

    box(im, 0, 16, 4, 12, 4, leg)
    box(im, 16, 48, 4, 12, 4, leg)
    return im


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    for i in range(12):
        make(i * 7 + 3).save(os.path.join(OUT, f"citizen_{i}.png"))
    make(97, guard=True).save(os.path.join(OUT, "citizen_12.png"))
    print("citizens ok")
