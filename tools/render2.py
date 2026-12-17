"""Предпросмотр построек с настоящими цветами текстур (Minecraft + мода): блок → blockstate → модель → текстуры.
Цвет грани = средний цвет её текстуры. Освещение: верх светлее, бока темнее; ночь — тёплые окна со свечением;
снегопад — дымка по глубине. python3 tools/render2.py — лист районов."""
import json
import math
import os
import random

from PIL import Image, ImageChops, ImageDraw, ImageFilter

MC = os.environ.get("MC_ASSETS", "/home/claude/mc")
ROOTS = {"minecraft": [os.path.join(MC, "bs", "assets", "minecraft"), os.path.join(MC, "tex", "assets", "minecraft")],
         "frostcity": [os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "frostcity")]}
_tex, _blk = {}, {}


def _find(ns, sub):
    for r in ROOTS.get(ns, []):
        p = os.path.join(r, sub)
        if os.path.exists(p):
            return p
    return None


def _rl(s, default="minecraft"):
    return s.split(":", 1) if ":" in s else (default, s)


def tex_color(ref):
    if ref in _tex:
        return _tex[ref]
    ns, path = _rl(ref)
    p = _find(ns, "textures/" + path + ".png")
    c = None
    if p:
        im = Image.open(p).convert("RGBA")
        im = im.crop((0, 0, im.size[0], min(im.size[0], im.size[1])))   # анимированные — первый кадр
        px = [q for q in im.getdata() if q[3] > 40]
        if px:
            n = len(px)
            c = (sum(q[0] for q in px) // n, sum(q[1] for q in px) // n, sum(q[2] for q in px) // n, int(255 * min(1, n / (im.size[0] * im.size[1]) * 1.2)))
    _tex[ref] = c
    return c


def _model(ref, depth=0):
    ns, path = _rl(ref)
    p = _find(ns, "models/" + path + ".json")
    if not p or depth > 8:
        return {}, []
    m = json.load(open(p))
    tx, el = {}, m.get("elements")
    if "parent" in m:
        ptx, pel = _model(m["parent"], depth + 1)
        tx.update(ptx)
        if el is None:
            el = pel
    tx.update(m.get("textures", {}))
    return tx, el or []


def _resolve(tx, k, n=0):
    v = tx.get(k)
    while isinstance(v, str) and v.startswith("#") and n < 10:
        v = tx.get(v[1:])
        n += 1
    return v


def block_info(state):
    """→ (верх RGBA, бок RGBA, высота 0..1, полнота по ширине 0..1, светится)"""
    name = state.split("[")[0]
    props = dict(kv.split("=") for kv in state[len(name) + 1:-1].split(",")) if "[" in state else {}
    key = state
    if key in _blk:
        return _blk[key]
    ns, path = _rl(name)
    bs = _find(ns, "blockstates/" + path + ".json")
    model = None
    if bs:
        j = json.load(open(bs))
        if "variants" in j:
            best = None
            for k, v in j["variants"].items():
                conds = dict(c.split("=") for c in k.split(",") if "=" in c)
                if all(props.get(a, b) == b for a, b in conds.items()) or best is None:
                    vv = v[0] if isinstance(v, list) else v
                    if best is None or all(props.get(a, b) == b for a, b in conds.items()):
                        best = vv
                        if conds and all(props.get(a) == b for a, b in conds.items()):
                            break
            model = best and best.get("model")
        elif "multipart" in j:
            for part in j["multipart"]:
                a = part["apply"]
                model = (a[0] if isinstance(a, list) else a).get("model")
                break
    top = side = None
    h, w = 1.0, 1.0
    if model:
        tx, el = _model(model)
        for k in ("top", "up", "end", "all", "texture", "cross", "pane", "glass", "particle"):
            if top is None and _resolve(tx, k):
                top = tex_color(_resolve(tx, k))
        for k in ("side", "north", "front", "all", "texture", "cross", "pane", "glass", "edge", "particle"):
            if side is None and _resolve(tx, k):
                side = tex_color(_resolve(tx, k))
        if el:
            y1 = max(e["to"][1] for e in el) / 16
            xs = max(e["to"][0] - e["from"][0] for e in el) / 16
            zs = max(e["to"][2] - e["from"][2] for e in el) / 16
            h, w = max(0.08, y1), max(0.2, min(xs, zs) if min(xs, zs) < 0.5 else 1.0)
            if "stairs" in path:
                h, w = 0.75, 1.0
    glow = any(t in path for t in ("window", "lamp", "lantern", "glowstone", "shroomlight", "magma", "campfire", "vent", "fire", "torch", "sea_lantern", "light"))
    if "light" == path:
        glow = False
    top = top or side or (150, 120, 90, 255)
    side = side or top
    r = (top, side, h, w, glow)
    _blk[key] = r
    return r


def render(blocks, path=None, scale=6, night=False, snowfall=0.0, sky=None, view=1):
    pts = {k: v for k, v in blocks.items() if not v.endswith(("air", "structure_void")) and not v.startswith("minecraft:light")}
    if not pts:
        return None
    S = scale
    sx = view

    def proj(x, y, z):
        return ((x * sx - z) * S * 0.87, ((x * sx + z) * 0.5 - y) * S)
    info = {k: block_info(v) for k, v in pts.items()}
    solid = {k for k, i in info.items() if i[2] >= 1 and i[3] >= 1 and i[0][3] > 200}
    cs = [proj(*k) for k in pts]
    minx, miny = min(c[0] for c in cs) - 20, min(c[1] for c in cs) - 40
    W, H = int(max(c[0] for c in cs) - minx + 40), int(max(c[1] for c in cs) - miny + 40)
    sky = sky or ((18, 22, 34) if night else (150, 166, 184))
    im = Image.new("RGB", (W, H), sky)
    # небо: градиент
    d0 = ImageDraw.Draw(im)
    for yy in range(H):
        t = yy / H
        c = tuple(int(a * (1 - t * 0.35) + b * t * 0.35) for a, b in zip(sky, (sky[0] + 30, sky[1] + 30, sky[2] + 34)))
        d0.line([(0, yy), (W, yy)], fill=c)
    d = ImageDraw.Draw(im, "RGBA")
    glow = Image.new("RGB", (W, H), (0, 0, 0))
    gd = ImageDraw.Draw(glow)
    rnd = random.Random(3)
    depth_all = [k[0] * sx + k[2] for k in pts]
    dmin, dmax = min(depth_all), max(depth_all)
    fogc = (200, 208, 218) if not night else (40, 44, 56)
    order = sorted(pts, key=lambda q: (q[0] * sx + q[2], q[1]))
    for k in order:
        x, y, z = k
        if k in solid and (x + sx, y, z) in solid and (x, y, z + 1) in solid and (x, y + 1, z) in solid:
            continue
        top, side, h, w, lit = info[k]
        n = rnd.uniform(0.93, 1.06)
        sun = 0.55 if night and not lit else 1.0
        fz = 0.0
        if snowfall:
            fz = snowfall * (1 - (k[0] * sx + k[2] - dmin) / max(1, dmax - dmin)) ** 1.3
        def C(c, m):
            c = tuple(max(0, min(255, int(v * m * n * sun))) for v in c[:3])
            return tuple(int(a * (1 - fz) + b * fz) for a, b in zip(c, fogc)) + (c and (255 if top[3] > 200 else 170),)
        X, Y = proj(x, y, z)
        X -= minx
        Y -= miny
        a, b = S * 0.87 * w, S * 0.5 * w
        dy = S * (1 - h)
        Yt = Y + dy
        d.polygon([(X, Yt - b), (X + a, Yt), (X, Yt + b), (X - a, Yt)], fill=C(top, 1.0))
        d.polygon([(X - a, Yt), (X, Yt + b), (X, Y + b + S), (X - a, Y + S)], fill=C(side, 0.78))
        d.polygon([(X + a, Yt), (X, Yt + b), (X, Y + b + S), (X + a, Y + S)], fill=C(side, 0.6))
        if lit:
            gc = (255, 170, 80) if "window" not in pts[k] else (255, 160, 70)
            r = S * (1.1 if night else 0.8)
            gd.ellipse([X - r, Y - r * 0.7, X + r, Y + S + r * 0.7], fill=gc)
    glow = glow.resize((max(1, W // 4), max(1, H // 4))).filter(ImageFilter.GaussianBlur(S * 0.8)).resize((W, H))
    k = 0.42 if night else 0.28
    im = ImageChops.add(im, glow.point(lambda v: int(v * k)))
    if snowfall:
        sd = ImageDraw.Draw(im, "RGBA")
        r2 = random.Random(7)
        for _ in range(int(W * H / 900 * snowfall)):
            px, py = r2.uniform(0, W), r2.uniform(0, H)
            L = r2.uniform(2, 7)
            sd.line([(px, py), (px - L * 0.3, py + L)], fill=(235, 240, 248, r2.randint(90, 200)), width=1)
    if path:
        im.save(path)
    return im


def sheet(ims, path, cols=3, w=640):
    ims = [i for i in ims if i is not None]
    th = []
    for i in ims:
        i = i.copy()
        i.thumbnail((w, w))
        th.append(i)
    rows = (len(th) + cols - 1) // cols
    hh = max(i.size[1] for i in th)
    s = Image.new("RGB", (w * cols, hh * rows), (30, 33, 40))
    for n, i in enumerate(th):
        s.paste(i, ((n % cols) * w + (w - i.size[0]) // 2, (n // cols) * hh))
    s.save(path)
    return s
