"""Быстрый изометрический предпросмотр построек (без текстур Minecraft — цвета + шум).
python3 tools/render.py <имя>... → /tmp/fc_<имя>.png и лист /tmp/fc_sheet.png"""
import math
import random
import sys

from PIL import Image, ImageDraw, ImageFilter

COL = [
    ("snow", (236, 240, 246)), ("powder_snow", (240, 244, 250)), ("blue_ice", (120, 170, 230)), ("packed_ice", (150, 190, 235)),
    ("ice", (170, 205, 240)), ("yellow_stained_glass", (255, 205, 110)), ("orange_stained_glass", (250, 160, 70)),
    ("black_stained_glass", (40, 45, 55)), ("gray_stained_glass", (80, 88, 100)), ("light_blue_stained_glass", (150, 200, 230)),
    ("tinted_glass", (50, 45, 60)), ("glass", (185, 215, 230)), ("magma", (230, 100, 30)), ("shroomlight", (250, 170, 70)),
    ("lava", (240, 120, 20)), ("campfire", (240, 130, 40)), ("lantern", (255, 210, 120)), ("sea_lantern", (210, 235, 235)),
    ("glowstone", (250, 220, 140)), ("redstone_lamp", (240, 180, 100)),
    ("oxidized", (90, 160, 130)), ("weathered", (110, 150, 120)), ("exposed", (165, 125, 95)), ("copper", (195, 110, 75)),
    ("deepslate_tile", (58, 58, 64)), ("deepslate_brick", (72, 72, 78)), ("polished_deepslate", (70, 70, 76)), ("deepslate", (80, 80, 86)),
    ("polished_blackstone_brick", (52, 46, 52)), ("blackstone", (42, 37, 43)), ("basalt", (70, 70, 74)),
    ("stone_brick", (120, 120, 120)), ("mud_brick", (140, 105, 80)), ("red_nether_brick", (95, 25, 25)), ("nether_brick", (55, 30, 35)), ("bricks", (148, 86, 68)),
    ("brick", (148, 86, 68)), ("cobble", (108, 108, 108)), ("andesite", (134, 134, 134)),
    ("smooth_stone", (160, 160, 160)), ("stone", (125, 125, 125)), ("tuff", (108, 109, 102)), ("gravel", (128, 122, 118)),
    ("dark_oak", (62, 42, 22)), ("spruce", (110, 80, 48)), ("oak", (160, 130, 80)), ("stripped", (150, 120, 80)), ("barrel", (125, 92, 55)),
    ("hay", (200, 170, 50)), ("wheat", (205, 180, 70)), ("carrots", (90, 160, 50)), ("potatoes", (100, 150, 60)), ("beetroots", (110, 140, 60)),
    ("farmland", (95, 65, 40)), ("dirt", (120, 85, 60)), ("water", (60, 100, 170)), ("iron_bars", (120, 124, 130)), ("chain", (70, 72, 80)),
    ("iron_block", (175, 178, 182)), ("iron_door", (170, 170, 175)), ("iron_trapdoor", (160, 160, 165)), ("anvil", (60, 60, 64)),
    ("coal_block", (22, 22, 24)), ("black_concrete_powder", (28, 28, 30)), ("black_concrete", (20, 21, 25)), ("black", (25, 25, 28)),
    ("gray_concrete", (72, 75, 80)), ("light_gray", (150, 150, 145)), ("white_wool", (225, 222, 212)), ("white_concrete", (215, 218, 220)),
    ("white", (225, 225, 225)), ("red", (150, 40, 35)), ("orange", (200, 110, 40)), ("yellow", (220, 185, 50)), ("brown", (100, 70, 45)),
    ("gray", (85, 88, 92)), ("cyan", (40, 120, 130)), ("blue", (45, 60, 140)), ("green", (70, 100, 45)), ("rail", (110, 100, 90)),
    ("hopper", (60, 60, 65)), ("cauldron", (60, 60, 65)), ("smoker", (90, 85, 80)), ("furnace", (100, 100, 100)), ("blast", (90, 90, 95)),
    ("scaffolding", (190, 160, 90)), ("ladder", (140, 110, 60)), ("lightning_rod", (190, 110, 75)), ("bell", (230, 190, 70)),
]
THIN = ("pane", "bars", "chain", "fence", "rod", "rail", "ladder", "torch", "lantern", "button", "lever", "wall", "carpet", "door", "trapdoor", "candle")
GLOW = ("yellow_stained_glass", "orange_stained_glass", "magma", "shroomlight", "lava", "campfire", "lantern", "glowstone", "sea_lantern", "redstone_lamp")
_cache = {}


def color(s):
    n = s.split("[")[0].split(":")[-1]
    if n in _cache:
        return _cache[n]
    c = (150, 120, 90)
    for k, v in COL:
        if k in n:
            c = v
            break
    _cache[n] = c
    return c


def render(blocks, path, scale=7, view=(1, 1), bg=(150, 170, 190), night=False):
    """blocks: {(x,y,z): 'minecraft:...'}"""
    pts = {k: v for k, v in blocks.items() if not v.endswith(("air", "structure_void", "light")) and "light[" not in v}
    if not pts:
        return None
    sx, sz = view
    S = scale

    def proj(x, y, z):
        return ((x * sx - z * sz) * S * 0.87, ((x * sx + z * sz) * 0.5 - y) * S)

    solid = {k for k, v in pts.items() if not any(t in v for t in THIN) and "slab" not in v and "stairs" not in v and "snow[" not in v}
    cs = [proj(*k) for k in pts]
    minx = min(c[0] for c in cs) - 30
    miny = min(c[1] for c in cs) - 30
    W = int(max(c[0] for c in cs) - minx + 60)
    H = int(max(c[1] for c in cs) - miny + 60)
    im = Image.new("RGB", (W, H), bg)
    d = ImageDraw.Draw(im)
    rnd = random.Random(1)
    glow = Image.new("RGB", (W, H), (0, 0, 0))
    gd = ImageDraw.Draw(glow)
    order = sorted(pts.items(), key=lambda q: (q[0][0] * sx + q[0][2] * sz, q[0][1]))
    for (x, y, z), s in order:
        if (x, y, z) in solid and (x + sx, y, z) in solid and (x, y, z + sz) in solid and (x, y + 1, z) in solid:
            continue
        c = color(s)
        n = rnd.uniform(0.9, 1.08)
        c = tuple(max(0, min(255, int(v * n))) for v in c)
        if night and not any(g in s for g in GLOW):
            c = tuple(int(v * 0.55) for v in c)
        X, Y = proj(x, y, z)
        X -= minx
        Y -= miny
        k = 1.0
        h = 1.0
        if any(t in s for t in THIN):
            k = 0.45
        if "slab" in s and "double" not in s:
            h = 0.5 if "top" not in s else 0.5
        if "snow[" in s:
            h = 0.25
        if "stairs" in s:
            h = 0.75
        a = S * 0.87 * k
        b = S * 0.5 * k
        top = [(X, Y - b + S * (1 - h)), (X + a, Y + S * (1 - h)), (X, Y + b + S * (1 - h)), (X - a, Y + S * (1 - h))]
        Yb = Y + S * (1 - h)
        d.polygon(top, fill=c)
        d.polygon([(X - a, Yb), (X, Yb + b), (X, Y + b + S), (X - a, Y + S)], fill=tuple(int(v * 0.76) for v in c))
        d.polygon([(X + a, Yb), (X, Yb + b), (X, Y + b + S), (X + a, Y + S)], fill=tuple(int(v * 0.6) for v in c))
        if any(g in s for g in GLOW):
            gd.ellipse([X - S * 1.6, Y - S * 1.2, X + S * 1.6, Y + S * 2], fill=c)
    if night:
        glow = glow.filter(ImageFilter.GaussianBlur(S * 1.4))
        from PIL import ImageChops
        im = ImageChops.add(im, glow, scale=1.6)
    im.save(path)
    return im


def sheet(ims, path, cols=2, w=960):
    cols = min(cols, max(1, len([i for i in ims if i is not None])))
    ims = [i for i in ims if i is not None]
    th = []
    for i in ims:
        i = i.copy()
        i.thumbnail((w, w))
        th.append(i)
    rows = (len(th) + cols - 1) // cols
    hh = max(i.size[1] for i in th)
    s = Image.new("RGB", (w * cols, hh * rows), (40, 44, 52))
    for n, i in enumerate(th):
        s.paste(i, ((n % cols) * w + (w - i.size[0]) // 2, (n // cols) * hh))
    s.save(path)


if __name__ == "__main__":
    sys.path.insert(0, __file__.rsplit("/", 1)[0])
    import structures
    names = sys.argv[1:] or list(structures.ALL)
    night = "--night" in names
    names = [n for n in names if not n.startswith("--")]
    out = []
    for nm in names:
        p = structures.ALL[nm]()
        out.append(render(p.e, f"/tmp/fc_{nm}.png", night=night))
    sheet(out, "/tmp/fc_sheet.png")
    print("ok", names)
