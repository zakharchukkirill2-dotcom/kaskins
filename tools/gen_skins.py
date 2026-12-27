#!/usr/bin/env python3
"""Генератор встроенных скинов KaSkins: рисует текстуры, превью и meta.json для каждого скина.
Запускается автоматически при сборке (см. .github/workflows/build.yml)."""
import os, io, sys, json, math, random, shutil, zipfile, tempfile, colorsys
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "src", "main", "resources", "skins")
FONTS = os.path.join(ROOT, "tools", "fonts")
A = "assets/minecraft"

BASE = tempfile.mkdtemp()
zipfile.ZipFile(os.path.join(ROOT, "tools", "source_pack.zip")).extractall(BASE)

shutil.rmtree(OUT, ignore_errors=True)
os.makedirs(OUT, exist_ok=True)

# ------------------------------------------------------------------ утилиты
def lum(c): return 0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2]
def lerp(a, b, t): return tuple(a[i] + (b[i] - a[i]) * t for i in range(len(a)))
def ramp_color(ramp, t):
    t = max(0.0, min(1.0, t)) * (len(ramp) - 1)
    i = min(int(t), len(ramp) - 2)
    return tuple(int(v) for v in lerp(ramp[i], ramp[i + 1], t - i))
def scale_c(c, f): return tuple(max(0, min(255, int(v * f))) for v in c)
def base_img(rel): return Image.open(os.path.join(BASE, rel)).convert("RGBA")
def base_exists(rel): return os.path.exists(os.path.join(BASE, rel))

PALETTES = {  # id: (название, рампа тёмный -> светлый, акцент/свечение)
 "ice":     ("Лёд",        [(18, 50, 120), (40, 110, 210), (90, 185, 245), (170, 230, 255), (235, 252, 255)], (120, 240, 255)),
 "ocean":   ("Океан",      [(6, 40, 70), (10, 90, 130), (20, 150, 175), (90, 215, 215), (200, 250, 245)], (120, 255, 235)),
 "sakura":  ("Сакура",     [(90, 20, 60), (180, 50, 110), (240, 110, 170), (255, 180, 215), (255, 235, 245)], (255, 150, 200)),
 "ember":   ("Лава",       [(60, 8, 5), (150, 25, 10), (235, 80, 20), (255, 160, 40), (255, 235, 150)], (255, 200, 80)),
 "emerald": ("Изумруд",    [(5, 50, 30), (15, 120, 70), (40, 200, 110), (120, 240, 170), (220, 255, 235)], (140, 255, 190)),
 "violet":  ("Фиалка",     [(40, 15, 90), (90, 40, 170), (150, 90, 235), (205, 165, 255), (245, 235, 255)], (200, 150, 255)),
 "gold":    ("Золото",     [(70, 40, 5), (150, 95, 10), (225, 165, 25), (255, 215, 80), (255, 245, 175)], (255, 235, 120)),
 "void":    ("Пустота",    [(8, 6, 18), (25, 20, 50), (50, 40, 100), (90, 75, 170), (170, 150, 240)], (150, 120, 255)),
 "silver":  ("Серебро",    [(40, 44, 56), (95, 102, 120), (160, 168, 185), (215, 220, 232), (250, 252, 255)], (255, 255, 255)),
 "blood":   ("Кровь",      [(35, 0, 5), (95, 5, 15), (170, 15, 30), (225, 50, 60), (255, 150, 150)], (255, 80, 80)),
 "mint":    ("Мята",       [(10, 60, 60), (30, 130, 120), (80, 205, 180), (160, 240, 220), (230, 255, 248)], (150, 255, 225)),
 "sunset":  ("Закат",      [(70, 15, 70), (170, 40, 100), (240, 90, 80), (255, 160, 70), (255, 225, 130)], (255, 190, 100)),
 "night":   ("Ночь",       [(8, 10, 30), (18, 30, 80), (35, 60, 150), (70, 110, 215), (150, 185, 255)], (110, 160, 255)),
 "candy":   ("Карамель",   [(110, 40, 50), (200, 90, 100), (250, 150, 150), (255, 205, 185), (255, 245, 230)], (255, 200, 170)),
 "wither":  ("Иссушитель", [(5, 5, 8), (22, 22, 28), (45, 45, 55), (80, 80, 95), (140, 140, 160)], (160, 160, 190)),
 "wood":    ("Дерево",     [(30, 16, 8), (70, 40, 18), (120, 75, 35), (175, 115, 55), (225, 170, 95)], (255, 150, 40)),
 "abyss":   ("Бездна",     [(2, 14, 18), (6, 38, 46), (10, 70, 80), (30, 115, 120), (90, 175, 175)], (60, 220, 200)),
 "rust":    ("Ржавчина",   [(25, 10, 10), (60, 25, 22), (110, 55, 48), (160, 95, 85), (205, 145, 135)], (255, 90, 70)),
 "neon":    ("Неон",       [(10, 40, 60), (0, 120, 160), (0, 220, 230), (120, 255, 150), (235, 255, 200)], (120, 255, 180)),
}
PIDS = list(PALETTES.keys())

def pal(pid): return PALETTES[pid][1]
def accent(pid): return PALETTES[pid][2]
def pname(pid): return PALETTES[pid][0]

class Skin:
    def __init__(self, cat, idx, pid, name):
        self.dir = os.path.join(OUT, f"{cat}__{idx:02d}_{pid}")
        os.makedirs(self.dir, exist_ok=True)
        json.dump({"name": name}, open(os.path.join(self.dir, "meta.json"), "w"), ensure_ascii=False)
    def save_png(self, rel, img):
        p = os.path.join(self.dir, rel); os.makedirs(os.path.dirname(p), exist_ok=True); img.save(p)
    def write(self, rel, data, mode="w"):
        p = os.path.join(self.dir, rel); os.makedirs(os.path.dirname(p), exist_ok=True)
        if isinstance(data, (dict, list)): data = json.dumps(data, ensure_ascii=False, indent=1)
        with open(p, mode + ("b" if isinstance(data, bytes) else ""), **({} if isinstance(data, bytes) else {"encoding": "utf-8"})) as f: f.write(data)
    def copy(self, rel, src):
        p = os.path.join(self.dir, rel); os.makedirs(os.path.dirname(p), exist_ok=True); shutil.copy(src, p)
    def preview(self, img): img.convert("RGBA").save(os.path.join(self.dir, "preview.png"))

PW, PH = 96, 64
BGP = (27, 29, 42, 255)
def canvas(color=BGP): return Image.new("RGBA", (PW, PH), color)

def is_handle(c):
    r, g, b = c[:3]
    return (r - b) > 22 and (g - b) > 8 and r >= g

def recolor(img, ramp, thr=60, handle_factor=None, glow=None, glow_n=0, dark=1.0):
    """Перекраска иконки по яркости в рампу. handle_factor: оставить коричневую рукоять (с множителем)."""
    ramp = [scale_c(c, dark) for c in ramp]
    outline = scale_c(ramp[0], 0.35)
    px = {(x, y): img.getpixel((x, y)) for x in range(img.width) for y in range(img.height) if img.getpixel((x, y))[3]}
    head = {p: c for p, c in px.items() if not (handle_factor and is_handle(c)) and lum(c) > thr}
    if not head: return img
    ls = [lum(c) for c in head.values()]; lo, hi = min(ls), max(ls)
    out = Image.new("RGBA", img.size, (0, 0, 0, 0))
    for p, c in px.items():
        if p in head: col = ramp_color(ramp, (lum(c) - lo) / max(1, hi - lo))
        elif handle_factor and is_handle(c): col = scale_c(c[:3], handle_factor)
        else: col = outline
        out.putpixel(p, col + (255,))
    if glow:
        for q in sorted(head, key=lambda q: -lum(head[q]))[:glow_n]: out.putpixel(q, glow + (255,))
    return out

def icons_preview(imgs, scale=2, cols=3):
    cv = canvas()
    n = len(imgs); rows = (n + cols - 1) // cols
    size = 16 * scale
    x0 = (PW - min(n, cols) * size) // 2
    y0 = (PH - rows * size) // 2
    for i, im in enumerate(imgs):
        cv.alpha_composite(im.resize((size, size), Image.NEAREST), (x0 + (i % cols) * size, y0 + (i // cols) * size))
    return cv

def hexes(c): return "#%02x%02x%02x" % c

def log(*a): print(*a, flush=True)

# ================================================================== ЭКИПИРОВКА
ICON = f"{A}/textures/item"

def tool_category(cat, names, pids, preview_names, pv_scale=3, pv_cols=2):
    for i, pid in enumerate(pids):
        sk = Skin(cat, i, pid, pname(pid)); ramp, acc = pal(pid), accent(pid)
        prev = []
        for n in names:
            src = base_img(f"{ICON}/{n}.png")
            d = recolor(src, ramp, 60, handle_factor=1.0)
            ne = recolor(src, ramp, 60, handle_factor=0.45, glow=acc, glow_n=2, dark=0.55)
            sk.save_png(f"{ICON}/{n}.png", d)
            sk.save_png(f"{ICON}/{n.replace('diamond_', 'netherite_')}.png", ne)
            if n in preview_names: prev += [d, ne] if len(preview_names) == 1 else [d]
        sk.preview(icons_preview(prev, pv_scale if len(prev) <= 2 else 2, pv_cols if len(prev) <= 2 else 3))

def mace_category(pids):
    for i, pid in enumerate(pids):
        sk = Skin("mace", i, pid, pname(pid))
        m = recolor(base_img(f"{ICON}/mace.png"), pal(pid), 35, glow=accent(pid), glow_n=3)
        sk.save_png(f"{ICON}/mace.png", m)
        sk.preview(icons_preview([m], 4, 1))

def items_category(pids):
    for i, pid in enumerate(pids):
        sk = Skin("items", i, pid, pname(pid)); acc = accent(pid)
        imgs = []
        for n, g in (("golden_apple", 0), ("enchanted_golden_apple", 2), ("ender_pearl", 2)):
            im = recolor(base_img(f"{ICON}/{n}.png"), pal(pid), 35, glow=acc if g else None, glow_n=g)
            sk.save_png(f"{ICON}/{n}.png", im); imgs.append(im)
        for rel in (f"{A}/models/item/enchanted_golden_apple.json", f"{A}/items/enchanted_golden_apple.json",
                    f"{A}/models/item/ender_pearl.json", f"{A}/items/ender_pearl.json"):
            if base_exists(rel): sk.copy(rel, os.path.join(BASE, rel))
        sk.preview(icons_preview(imgs, 2, 3))

# ---- броня: иконки + текстура на персонаже
def faces(ox, oy, w, h, d):
    return {"top": (ox + d, oy, w, d), "bottom": (ox + d + w, oy, w, d), "right": (ox, oy + d, d, h),
            "front": (ox + d, oy + d, w, h), "left": (ox + d + w, oy + d, d, h), "back": (ox + d + w + d, oy + d, w, h)}
TALL = ("right", "front", "left", "back")

def armor_worn(ramp, acc, dark):
    R = [scale_c(c, dark) for c in ramp]
    col = lambda t: ramp_color(R, t)
    TRIM = col(0.97)
    def put(img, rect, u, v, c):
        x0, y0, w, h = rect
        if 0 <= u < w and 0 <= v < h: img.putpixel((x0 + u, y0 + v), tuple(c) + (255,))
    def clear(img, rect, u, v):
        x0, y0, w, h = rect
        if 0 <= u < w and 0 <= v < h: img.putpixel((x0 + u, y0 + v), (0, 0, 0, 0))
    def base(img, rect, rows=None, seed=0):
        x0, y0, w, h = rect; rnd = random.Random(seed)
        for v in (rows if rows is not None else range(h)):
            for u in range(w):
                t = 0.66 - 0.24 * v / max(1, h - 1)
                if u == 0 or v == 0: t += 0.14
                if u == w - 1 or v == h - 1: t -= 0.12
                if v % 4 == 3 and 0 < v < h - 1: t -= 0.07
                put(img, rect, u, v, col(t + rnd.uniform(-0.03, 0.03)))
    def hl(img, rect, v, u0, u1, c):
        for u in range(u0, u1 + 1): put(img, rect, u, v, c)
    def vl(img, rect, u, v0, v1, c):
        for v in range(v0, v1 + 1): put(img, rect, u, v, c)

    a = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    H = faces(0, 0, 8, 8, 8)
    for i, (n, r) in enumerate(H.items()): base(a, r, seed=10 + i)
    hl(a, H["front"], 2, 0, 7, TRIM)
    for n in ("right", "left"): hl(a, H[n], 3, 2, 5, acc)
    vl(a, H["back"], 3, 0, 7, TRIM); vl(a, H["back"], 4, 0, 7, TRIM)
    for u in range(0, 8):
        for v in range(3, 8): clear(a, H["front"], u, v)
    for u in (0, 7):
        for v in (3, 4): put(a, H["front"], u, v, col(0.55))

    B = faces(16, 16, 8, 12, 4)
    for i, (n, r) in enumerate(B.items()): base(a, r, seed=20 + i)
    f = B["front"]
    hl(a, f, 0, 0, 7, TRIM)
    for u, v in ((1, 1), (2, 2), (5, 2), (6, 1)): put(a, f, u, v, TRIM)
    heart = ["XX..XX", "XXXXXX", ".XXXX.", "..XX.."]
    for ri, row in enumerate(heart):
        for ci, ch in enumerate(row):
            if ch == "X":
                for du, dv in ((1, 0), (-1, 0), (0, 1), (0, -1)): put(a, f, 1 + ci + du, 3 + ri + dv, col(0.04))
    for ri, row in enumerate(heart):
        for ci, ch in enumerate(row):
            if ch == "X": put(a, f, 1 + ci, 3 + ri, acc)
    put(a, f, 1, 3, (255, 255, 255)); put(a, f, 2, 3, (255, 255, 255))
    hl(a, f, 9, 0, 7, col(0.18)); hl(a, f, 10, 0, 7, TRIM)
    put(a, f, 3, 10, acc); put(a, f, 4, 10, acc)
    for u in (0, 7): vl(a, f, u, 1, 8, col(0.85))
    k = B["back"]
    vl(a, k, 3, 0, 9, TRIM); vl(a, k, 4, 0, 9, TRIM)
    for v, (u0, u1) in ((2, (1, 6)), (4, (0, 7)), (6, (1, 6)), (8, (2, 5))): hl(a, k, v, u0, u1, col(0.2))
    for v in (2, 4, 6): put(a, k, 3, v, acc); put(a, k, 4, v, acc)
    hl(a, k, 10, 0, 7, TRIM)

    Ar = faces(40, 16, 4, 12, 4)
    for i, (n, r) in enumerate(Ar.items()):
        if n in TALL: base(a, r, rows=range(0, 8), seed=30 + i)
        elif n == "top": base(a, r, seed=30 + i)
    for n in TALL:
        hl(a, Ar[n], 2, 0, 3, TRIM); hl(a, Ar[n], 5, 0, 3, col(0.25)); hl(a, Ar[n], 6, 0, 3, TRIM); hl(a, Ar[n], 7, 0, 3, col(0.08))
    put(a, Ar["front"], 1, 3, acc); put(a, Ar["front"], 2, 3, acc)

    L = faces(0, 16, 4, 12, 4)
    for i, (n, r) in enumerate(L.items()):
        if n in TALL: base(a, r, rows=range(8, 12), seed=40 + i)
        elif n == "bottom": base(a, r, seed=40 + i)
    for n in TALL:
        hl(a, L[n], 8, 0, 3, TRIM); hl(a, L[n], 11, 0, 3, col(0.1))
    for u in (1, 2): put(a, L["front"], u, 10, TRIM)
    put(a, L["front"], 1, 9, acc); put(a, L["front"], 2, 9, acc)

    lg = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    for i, (n, r) in enumerate(B.items()):
        if n in TALL: base(lg, r, rows=range(8, 12), seed=50 + i)
    bf = B["front"]; hl(lg, bf, 8, 0, 7, TRIM); hl(lg, bf, 11, 0, 7, col(0.1)); put(lg, bf, 3, 9, acc); put(lg, bf, 4, 9, acc)
    for i, (n, r) in enumerate(L.items()): base(lg, r, seed=60 + i)
    for n in TALL:
        hl(lg, L[n], 0, 0, 3, TRIM); hl(lg, L[n], 5, 0, 3, TRIM); hl(lg, L[n], 6, 0, 3, col(0.25))
    put(lg, L["front"], 1, 5, acc); put(lg, L["front"], 2, 5, acc)
    vl(lg, L["right"], 1, 1, 4, acc); vl(lg, L["left"], 2, 1, 4, acc)
    return a, lg

def armor_category(tier, pids):
    cat = f"armor_{tier}"; dark = 1.0 if tier == "diamond" else 0.55
    for i, pid in enumerate(pids):
        sk = Skin(cat, i, pid, pname(pid)); ramp, acc = pal(pid), accent(pid)
        prev = []
        for piece in ("helmet", "chestplate", "leggings", "boots"):
            src = base_img(f"{ICON}/diamond_{piece}.png")
            im = recolor(src, ramp, 38, glow=acc if tier == "netherite" else None, glow_n=2, dark=dark)
            sk.save_png(f"{ICON}/{tier}_{piece}.png", im)
            if piece != "boots": prev.append(im)
        worn, legs = armor_worn(ramp, acc, dark)
        sk.save_png(f"{A}/textures/entity/equipment/humanoid/{tier}.png", worn)
        sk.save_png(f"{A}/textures/entity/equipment/humanoid_leggings/{tier}.png", legs)
        sk.preview(icons_preview(prev, 2, 3))

# ---- тотемы: форма + палитра
def poly_mask(draw_fn):
    m = Image.new("L", (16, 16), 0); d = ImageDraw.Draw(m); draw_fn(d); return m

def star_pts(cx, cy, R, r, n=5):
    pts = []
    for k in range(n * 2):
        ang = -math.pi / 2 + k * math.pi / n; rad = R if k % 2 == 0 else r
        pts.append((cx + rad * math.cos(ang), cy + rad * math.sin(ang)))
    return pts

SHAPES = {
    "heart":  lambda d: (d.ellipse((1, 2, 8, 9), fill=255), d.ellipse((7, 2, 14, 9), fill=255), d.polygon([(1, 6), (14, 6), (7.5, 14)], fill=255)),
    "gem":    lambda d: d.polygon([(3, 2), (12, 2), (14, 6), (7.5, 14), (1, 6)], fill=255),
    "star":   lambda d: d.polygon(star_pts(7.5, 8.2, 7, 3), fill=255),
    "shield": lambda d: d.polygon([(2, 2), (13, 2), (13, 8), (7.5, 14), (2, 8)], fill=255),
    "drop":   lambda d: (d.ellipse((3, 6, 12, 14), fill=255), d.polygon([(7.5, 1), (3.5, 8), (11.5, 8)], fill=255)),
    "crown":  lambda d: d.polygon([(1, 13), (1, 4), (4.5, 8), (7.5, 2), (10.5, 8), (14, 4), (14, 13)], fill=255),
    "shard":  lambda d: d.polygon([(7, 0), (12, 6), (9, 15), (4, 8)], fill=255),
    "cross":  lambda d: (d.rectangle((5, 1, 10, 14), fill=255), d.rectangle((1, 5, 14, 10), fill=255)),
}

def shade_shape(mask, ramp, acc, glow_center=True):
    px = mask.load(); W, H = mask.size
    S = {(x, y) for x in range(W) for y in range(H) if px[x, y] > 127}
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    outline = scale_c(ramp[0], 0.4)
    for (x, y) in S:
        t = 0.82 - 0.5 * (y / H) + 0.16 * (1 - x / W)
        up = (x, y - 1) not in S or (x - 1, y) not in S
        down = (x, y + 1) not in S or (x + 1, y) not in S
        if up and not down: t += 0.2
        if down and not up: t -= 0.22
        img.putpixel((x, y), ramp_color(ramp, t) + (255,))
    for (x, y) in list(S):
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            q = (x + dx, y + dy)
            if q not in S and 0 <= q[0] < W and 0 <= q[1] < H: img.putpixel(q, outline + (255,))
    inner = sorted(S, key=lambda p: p[0] + p[1])
    for p in inner[3:6]: img.putpixel(p, (255, 255, 255, 255))
    if glow_center:
        xs = [p[0] for p in S]; ys = [p[1] for p in S]; cx, cy = sum(xs) // len(xs) + 1, sum(ys) // len(ys)
        for q in ((cx, cy), (cx + 1, cy), (cx, cy + 1)):
            if q in S: img.putpixel(q, tuple(acc) + (255,))
    return img

def totem_category():
    combos = [("heart", "ice"), ("gem", "emerald"), ("star", "gold"), ("shield", "silver"), ("drop", "ocean"), ("crown", "gold"),
              ("shard", "violet"), ("cross", "blood"), ("heart", "sakura"), ("gem", "void"), ("star", "neon"), ("shield", "ember"),
              ("drop", "mint"), ("crown", "night")]
    names = {"heart": "Сердце", "gem": "Кристалл", "star": "Звезда", "shield": "Щит", "drop": "Капля", "crown": "Корона", "shard": "Осколок", "cross": "Крест"}
    for i, (shape, pid) in enumerate(combos):
        sk = Skin("totem", i, f"{shape}_{pid}", f"{names[shape]}: {pname(pid)}")
        im = shade_shape(poly_mask(SHAPES[shape]), pal(pid), accent(pid))
        sk.save_png(f"{ICON}/totem_of_undying.png", im)
        sk.preview(icons_preview([im], 4, 1))

# ================================================================== ЭФФЕКТЫ
def glint_tex(ramp, seed, size=64):
    rnd = random.Random(seed); ph = rnd.random() * math.tau
    img = Image.new("RGBA", (size, size), (0, 0, 0, 255))
    for y in range(size):
        for x in range(size):
            s1 = 0.5 + 0.5 * math.sin(math.tau * (2 * x + y) / size + ph)
            s2 = 0.5 + 0.5 * math.sin(math.tau * (3 * x - 2 * y) / size + ph * 1.7)
            g = min(1.0, (s1 ** 3) * 0.85 + (s2 ** 5) * 0.55)
            col = lerp(ramp[2], ramp[4], g)
            img.putpixel((x, y), tuple(int(c * g) for c in col) + (255,))
    return img

def glint_category(pids):
    for i, pid in enumerate(pids):
        sk = Skin("glint", i, pid, pname(pid)); ramp = pal(pid)
        a = glint_tex(ramp, i * 2 + 1); b = glint_tex(ramp, i * 2 + 2)
        for n, im in (("enchanted_glint_item", a), ("enchanted_glint_entity", b)):
            sk.save_png(f"{A}/textures/misc/{n}.png", im)
        icon = recolor(base_img(f"{ICON}/diamond_sword.png"), PALETTES["silver"][1], 60, handle_factor=0.8)
        cv = canvas(); big = icon.resize((48, 48), Image.NEAREST)
        g = a.resize((48, 48), Image.NEAREST)
        out = big.copy()
        for y in range(48):
            for x in range(48):
                r, gg, bb, al = big.getpixel((x, y))
                if al:
                    gr, gg2, gb, _ = g.getpixel((x, y)); k = 0.9
                    out.putpixel((x, y), (min(255, int(r + gr * k)), min(255, int(gg + gg2 * k)), min(255, int(bb + gb * k)), 255))
        cv.alpha_composite(out, (24, 8)); sk.preview(cv)

def noise_factory(seed, LX=4, LY=4, LT=8):
    rnd = random.Random(seed)
    lat = [[[rnd.random() for _ in range(LT)] for _ in range(LY)] for _ in range(LX)]
    sm = lambda t: t * t * (3 - 2 * t)
    def noise(x, y, t):
        x0, y0, t0 = math.floor(x), math.floor(y), math.floor(t)
        fx, fy, ft = sm(x - x0), sm(y - y0), sm(t - t0)
        def g(i, j, k): return lat[int(i) % LX][int(j) % LY][int(k) % LT]
        c = 0.0
        for di, wx in ((0, 1 - fx), (1, fx)):
            for dj, wy in ((0, 1 - fy), (1, fy)):
                for dk, wt in ((0, 1 - ft), (1, ft)):
                    c += g(x0 + di, y0 + dj, t0 + dk) * wx * wy * wt
        return c
    return noise

def fire_strip(seed, ramp, frames=32, size=16):
    noise = noise_factory(seed)
    strip = Image.new("RGBA", (size, size * frames), (0, 0, 0, 0))
    for f in range(frames):
        for y in range(size):
            for x in range(size):
                nx = x / size * 4
                ny = (y + f * size / frames) / size * 4
                nt = f / frames * 8
                n = 0.65 * noise(nx, ny, nt) + 0.35 * noise(nx * 2, ny * 2, nt * 2)
                heat = (y / (size - 1)) ** 1.3 * 1.3
                edge = abs(x - 7.5) / 8.0
                v = heat + (n - 0.5) * 1.0 - 0.34 - edge ** 3 * 0.25
                if v > 0.0:
                    strip.putpixel((x, f * size + y), ramp_color([ramp[1], ramp[2], ramp[3], ramp[4]], min(1.0, v / 0.75)) + (255,))
    return strip

def fire_category():
    fires = ["ember", "ice", "emerald", "violet", "sakura", "gold", "neon", "ocean"]
    for i, pid in enumerate(fires):
        sk = Skin("fire", i, pid, pname(pid)); ramp = pal(pid)
        s0 = fire_strip(100 + i * 2, ramp); s1 = fire_strip(101 + i * 2, ramp)
        for n, im in (("fire_0", s0), ("fire_1", s1)):
            sk.save_png(f"{A}/textures/block/{n}.png", im)
            sk.write(f"{A}/textures/block/{n}.png.mcmeta", {"animation": {"frametime": 2}})
        cv = canvas((20, 21, 32, 255))
        for k, fr in enumerate((4, 20)):
            frame = s0.crop((0, fr * 16, 16, fr * 16 + 16)).resize((48, 48), Image.NEAREST)
            cv.alpha_composite(frame, (k * 48, 8))
        sk.preview(cv)

def particle_shapes():
    def mk(fn):
        m = Image.new("RGBA", (8, 8), (0, 0, 0, 0)); d = ImageDraw.Draw(m); fn(d); return m
    heart = ["..XX.XX.", ".XXXXXXX", ".XXXXXXX", ".XXXXXXX", "..XXXXX.", "...XXX..", "....X...", "........"]
    def from_ascii(rows): 
        return lambda d: [d.point((x, y), fill=(255, 255, 255, 255)) for y, r in enumerate(rows) for x, c in enumerate(r) if c == "X"]
    W = (255, 255, 255, 255)
    return {
        "star": ("Звезда", mk(lambda d: d.polygon(star_pts(3.5, 3.7, 3.6, 1.5), fill=W))),
        "heart": ("Сердце", mk(from_ascii(heart))),
        "cross": ("Крест", mk(lambda d: (d.rectangle((3, 0, 4, 7), fill=W), d.rectangle((0, 3, 7, 4), fill=W)))),
        "diamond": ("Ромб", mk(lambda d: d.polygon([(3.5, 0), (7, 3.5), (3.5, 7), (0, 3.5)], fill=W))),
        "circle": ("Круг", mk(lambda d: d.ellipse((0, 0, 7, 7), fill=W))),
        "bolt": ("Молния", mk(lambda d: d.polygon([(5, 0), (1, 4), (3.5, 4), (2, 7), (7, 3), (4.5, 3)], fill=W))),
        "ring": ("Кольцо", mk(lambda d: d.ellipse((0, 0, 7, 7), outline=W, width=2))),
        "spark": ("Искра", mk(lambda d: (d.line((3.5, 0, 3.5, 7), fill=W), d.line((0, 3.5, 7, 3.5), fill=W), d.line((1, 1, 6, 6), fill=W), d.line((6, 1, 1, 6), fill=W)))),
    }

def particles_category():
    for i, (pid, (name, im)) in enumerate(particle_shapes().items()):
        sk = Skin("particles", i, pid, name)
        sk.save_png(f"{A}/textures/particle/critical_hit.png", im)
        cv = canvas(); x = 3
        for sz in (14, 24, 36):
            cv.alpha_composite(im.resize((sz, sz), Image.NEAREST), (x, (PH - sz) // 2)); x += sz + 9
        sk.preview(cv)

# ================================================================== МИР
def grass_category():
    defs = [("sakura", "Вишня", (255, 160, 205), (255, 120, 175)), ("ice", "Лёд", (160, 215, 250), (120, 190, 245)),
            ("neon", "Неон", (70, 255, 175), (160, 255, 70)), ("autumn", "Осень", (205, 115, 40), (235, 170, 50)),
            ("lavender", "Лаванда", (185, 145, 240), (150, 110, 230)), ("gold", "Золото", (230, 200, 60), (255, 225, 90)),
            ("blood", "Кровь", (150, 30, 40), (195, 55, 55)), ("mint", "Мята", (110, 230, 200), (80, 215, 180)),
            ("night", "Ночь", (30, 85, 125), (45, 125, 145)), ("candy", "Карамель", (240, 175, 145), (255, 205, 165))]
    for i, (pid, name, cold, hot) in enumerate(defs):
        sk = Skin("grass", i, pid, name)
        for fn, k in (("grass", 1.0), ("foliage", 0.82)):
            img = Image.new("RGB", (256, 256))
            for y in range(256):
                for x in range(256):
                    c = lerp(cold, hot, 1 - x / 255); f = (1 - 0.18 * y / 255) * k
                    img.putpixel((x, y), tuple(int(v * f) for v in c))
            sk.save_png(f"{A}/textures/colormap/{fn}.png", img)
        rnd = random.Random(i)
        cv = canvas()
        for k in range(3):
            blk = Image.new("RGBA", (24, 24))
            col = lerp(cold, hot, k / 2)
            for y in range(24):
                for x in range(24):
                    f = 0.85 + rnd.random() * 0.3
                    blk.putpixel((x, y), tuple(min(255, int(v * f)) for v in col) + (255,))
            cv.alpha_composite(blk, (8 + k * 28, 20))
        sk.preview(cv)

def sky_category():
    pids = ["ember", "ice", "sakura", "emerald", "violet", "gold", "mint", "sunset", "neon", "blood"]
    for i, pid in enumerate(pids):
        sk = Skin("sky", i, pid, pname(pid)); ramp = pal(pid)
        sun = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
        for y in range(32):
            for x in range(32):
                d = math.hypot(x - 15.5, y - 15.5)
                if d <= 7: sun.putpixel((x, y), ramp[4] + (255,))
                elif d <= 9: sun.putpixel((x, y), ramp[3] + (255,))
                elif d <= 15.5: sun.putpixel((x, y), ramp[2] + (int(180 * (1 - (d - 9) / 6.5) ** 2),))
        sk.save_png(f"{A}/textures/environment/sun.png", sun)
        moon = Image.new("RGBA", (128, 64), (0, 0, 0, 0))
        for idx in range(8):
            ang = idx * math.pi / 4; cx, cy = (idx % 4) * 32 + 16, (idx // 4) * 32 + 16
            for y in range(32):
                for x in range(32):
                    dx, dy = (x - 15.5) / 11.5, (y - 15.5) / 11.5; r2 = dx * dx + dy * dy
                    if r2 <= 1:
                        nz = math.sqrt(1 - r2)
                        lit = dx * math.sin(ang) + nz * math.cos(ang) > 0
                        col = ramp_color(ramp, 0.55 + 0.4 * nz) + (255,) if lit else scale_c(ramp[0], 1.0) + (60,)
                        moon.putpixel(((idx % 4) * 32 + x, (idx // 4) * 32 + y), col)
        sk.save_png(f"{A}/textures/environment/moon_phases.png", moon)
        cv = canvas((14, 16, 34, 255))
        cv.alpha_composite(sun.resize((44, 44), Image.NEAREST), (2, 10))
        cv.alpha_composite(moon.crop((0, 0, 32, 32)).resize((40, 40), Image.NEAREST), (52, 12))
        sk.preview(cv)

# ================================================================== ИНТЕРФЕЙС
def retint(img, h_t, s_k, v_k):
    rgba = img.convert("RGBA"); r, g, b, a = rgba.split()
    H, S, V = Image.merge("RGB", (r, g, b)).convert("HSV").split()
    hp, sp, vp = H.load(), S.load(), V.load()
    for y in range(img.height):
        for x in range(img.width):
            deg = hp[x, y] * 360 / 255
            if 160 <= deg <= 300 and sp[x, y] > 40:
                hp[x, y] = int(h_t / 360 * 255) % 256
                sp[x, y] = min(255, int(sp[x, y] * s_k)); vp[x, y] = min(255, int(vp[x, y] * v_k))
    rgb = Image.merge("HSV", (H, S, V)).convert("RGB")
    return Image.merge("RGBA", (*rgb.split(), a))

def tint_params(pid):
    r, g, b = pal(pid)[2]
    h, s, v = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
    return h * 360, max(0.05, min(1.25, s / 0.75)), max(0.55, min(1.05, v / 0.95))

def copy_tinted(sk, rels, pid):
    h, sk_, vk = tint_params(pid)
    for rel in rels:
        src = os.path.join(BASE, rel)
        if rel.endswith(".png"): sk.save_png(rel, retint(Image.open(src), h, sk_, vk))
        else: sk.copy(rel, src)

def list_rel(prefix, exts=None, direct=False):
    out = []
    root = os.path.join(BASE, prefix)
    for r, _, fs in os.walk(root):
        for f in fs:
            rel = os.path.relpath(os.path.join(r, f), BASE).replace(os.sep, "/")
            out.append(rel)
        if direct: break
    return out

def hud_category(pids):
    rels = list_rel(f"{A}/textures/gui/sprites/hud")
    for i, pid in enumerate(pids):
        sk = Skin("hud", i, pid, pname(pid)); copy_tinted(sk, rels, pid)
        cv = canvas()
        for k in range(5):
            cv.alpha_composite(Image.open(os.path.join(sk.dir, f"{A}/textures/gui/sprites/hud/heart/full.png")).resize((18, 18), Image.NEAREST), (3 + k * 18, 4))
            cv.alpha_composite(Image.open(os.path.join(sk.dir, f"{A}/textures/gui/sprites/hud/food_full.png")).resize((18, 18), Image.NEAREST), (3 + k * 18, 26))
        bar = Image.open(os.path.join(sk.dir, f"{A}/textures/gui/sprites/hud/experience_bar_progress.png")).convert("RGBA").crop((0, 0, 182, 5)).resize((92, 10), Image.NEAREST)
        cv.alpha_composite(bar, (2, 50)); sk.preview(cv)

def menu_category(pids):
    rels = list_rel(f"{A}/textures/gui/sprites/widget") + list_rel(f"{A}/textures/gui/sprites/server_list")
    rels += [r for r in list_rel(f"{A}/textures/gui", direct=True) if "separator" in r]
    for i, pid in enumerate(pids):
        sk = Skin("menu", i, pid, pname(pid)); copy_tinted(sk, rels, pid)
        cv = Image.new("RGBA", (PW, PH), (70, 80, 100, 255))
        for k, n in enumerate(("button", "button_highlighted", "button_disabled")):
            b = Image.open(os.path.join(sk.dir, f"{A}/textures/gui/sprites/widget/{n}.png")).convert("RGBA").crop((0, 0, 200, 20)).resize((88, 14), Image.NEAREST)
            cv.alpha_composite(b, (4, 5 + k * 20))
        sk.preview(cv)

def inventory_img(ramp, acc, seed, style):
    img = Image.new("RGBA", (256, 256), (0, 0, 0, 0)); d = ImageDraw.Draw(img)
    border = ramp[4] + (170,); fill = ramp[2] + (45,)
    def cell(x, y, w, h, f=fill, b=border):
        d.rounded_rectangle((x, y, x + w - 1, y + h - 1), radius=2, fill=f, outline=b)
    if style == "panel":
        d.rounded_rectangle((0, 0, 175, 165), radius=6, fill=ramp[0] + (225,), outline=ramp[1] + (255,))
        fill = ramp[1] + (170,); border = ramp[3] + (200,)
    for i in range(4): cell(7, 7 + 18 * i, 18, 18, fill, border)
    cell(76, 61, 18, 18, fill, border)
    for i in range(4): cell(97 + 18 * (i % 2), 17 + 18 * (i // 2), 18, 18, fill, border)
    cell(149, 23, 26, 26, fill, border)
    for r in range(3):
        for c in range(9): cell(7 + 18 * c, 83 + 18 * r, 18, 18, fill, border)
    for c in range(9): cell(7 + 18 * c, 141, 18, 18, fill, border)
    cell(26, 8, 50, 70, ramp[1] + (40 if style != "panel" else 120,), ramp[4] + (110,))
    for x in range(135, 146): d.point((x, 34), fill=ramp[4] + (200,)); d.point((x, 35), fill=ramp[4] + (200,))
    for k in range(4):
        for y in range(34 - 3 + k, 36 + 3 - k): d.point((146 + k, y), fill=ramp[4] + (200,))
    rnd = random.Random(seed)
    for _ in range(26):
        x, y = rnd.randint(28, 73), rnd.randint(10, 75)
        if 39 <= x <= 63 and 12 <= y <= 74: continue
        d.point((x, y), fill=rnd.choice([ramp[3], ramp[4], acc]) + (255,))
    return img

def inventory_category(pids):
    for i, pid in enumerate(pids):
        sk = Skin("inventory", i, pid, pname(pid) + (" (стекло)" if i < 8 else " (панель)"))
        im = inventory_img(pal(pid), accent(pid), i, "glass" if i < 8 else "panel")
        sk.save_png(f"{A}/textures/gui/container/inventory.png", im)
        cv = Image.new("RGBA", (PW, PH), (62, 72, 92, 255))
        cv.alpha_composite(im.crop((0, 0, 176, 166)).resize((68, 64), Image.NEAREST), ((PW - 68) // 2, 0)); sk.preview(cv)

def font_category():
    defs = [("nunito", "Nunito", 9.5, 4.0), ("rubik", "Rubik", 9.5, 4.0), ("comfortaa", "Comfortaa", 9.5, 4.0), ("montserrat", "Montserrat", 9.0, 4.0),
            ("jetbrains", "JetBrains Mono", 9.0, 4.0), ("pacifico", "Pacifico", 10.0, 4.0), ("lobster", "Lobster", 10.5, 4.0), ("pixel", "Pixel (Press Start)", 8.0, 1.0)]
    for i, (fid, name, size, over) in enumerate(defs):
        sk = Skin("font", i, fid, name)
        sk.copy(f"{A}/font/{fid}.ttf", os.path.join(FONTS, f"{fid}.ttf"))
        sk.write(f"{A}/font/default.json", {"providers": [{"type": "ttf", "file": f"minecraft:{fid}.ttf", "shift": [0.0, 0.0], "size": size, "oversample": over}]})
        cv = canvas(); d = ImageDraw.Draw(cv)
        f1 = ImageFont.truetype(os.path.join(FONTS, f"{fid}.ttf"), 14 if fid != "pixel" else 8)
        f2 = ImageFont.truetype(os.path.join(FONTS, f"{fid}.ttf"), 10 if fid != "pixel" else 6)
        d.text((8, 8), "Привет!", font=f1, fill=(237, 235, 250, 255))
        d.text((8, 38), "Aa Бб Яя 123", font=f2, fill=(160, 158, 190, 255))
        sk.preview(cv)

def size_category():
    gen_base = {"ground": ([0, 0, 0], [0, 2, 0], 0.5), "head": ([0, 180, 0], [0, 13, 7], None), "thirdperson_righthand": ([0, 0, 0], [0, 3, 1], 0.55),
                "thirdperson_lefthand": ([0, 0, 0], [0, 3, 1], 0.55), "firstperson_righthand": ([0, -90, 25], [1.13, 3.2, 1.13], 0.68),
                "firstperson_lefthand": ([0, 90, -25], [1.13, 3.2, 1.13], 0.68), "fixed": ([0, 180, 0], [0, 0, 0], None)}
    hand_base = {"thirdperson_righthand": ([0, -90, 55], [0, 4.0, 0.5], 0.85), "thirdperson_lefthand": ([0, 90, -55], [0, 4.0, 0.5], 0.85),
                 "firstperson_righthand": ([0, -90, 25], [1.13, 3.2, 1.13], 0.68), "firstperson_lefthand": ([0, 90, -25], [1.13, 3.2, 1.13], 0.68)}
    def disp(table, f):
        out = {}
        for k, (rot, tr, sc) in table.items():
            s = (sc * f) if sc else 1.0
            out[k] = {"rotation": rot, "translation": tr, "scale": [round(s, 3)] * 3}
        return out
    sizes = [("tiny", "Крошечные", 0.5), ("small", "Маленькие", 0.7), ("lessen", "Чуть меньше", 0.85), ("big", "Большие", 1.25), ("huge", "Огромные", 1.5)]
    sword = recolor(base_img(f"{ICON}/diamond_sword.png"), pal("ice"), 60, handle_factor=1.0)
    lab = ImageFont.truetype(os.path.join(FONTS, "inter_bold.ttf"), 12)
    for i, (sid, name, f) in enumerate(sizes):
        sk = Skin("size", i, sid, f"{name} (×{f})")
        sk.write(f"{A}/models/item/generated.json", {"parent": "builtin/generated", "gui_light": "front", "display": disp(gen_base, f)})
        sk.write(f"{A}/models/item/handheld.json", {"parent": "minecraft:item/generated", "display": disp(hand_base, f)})
        cv = canvas(); sz = int(40 * f)
        cv.alpha_composite(sword.resize((sz, sz), Image.NEAREST), ((PW - sz) // 2, max(0, (PH - sz) // 2 - 4)))
        ImageDraw.Draw(cv).text((6, 46), f"× {f}", font=lab, fill=(237, 235, 250, 255)); sk.preview(cv)

# ================================================================== запуск
# ================================================================== КОНСТРУКТОР КЛИНКОВ И ТОПОРОВ
SQ2 = math.sqrt(2)
GRIPS = {"brown": [(58, 36, 18), (112, 72, 36)], "black": [(14, 14, 20), (44, 44, 58)], "red": [(90, 10, 20), (170, 30, 40)],
         "white": [(160, 165, 180), (235, 238, 248)], "gold": [(120, 80, 10), (230, 175, 40)], "blue": [(14, 30, 80), (40, 80, 170)],
         "green": [(10, 60, 30), (30, 130, 70)], "purple": [(40, 15, 80), (110, 60, 190)]}

def su(px, py):
    """координаты вдоль оси меча (s) и поперёк (u) для центра пикселя"""
    return (px - py + 13) / SQ2, (px + py - 16) / SQ2

def outline_pass(canvas_px, outline, size=16):
    out = dict(canvas_px)
    for (x, y) in list(canvas_px):
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            q = (x + dx, y + dy)
            if q not in canvas_px and 0 <= q[0] < size and 0 <= q[1] < size: out[q] = outline
    return out

def to_img(pxs, alpha=255):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for (x, y), c in pxs.items(): img.putpixel((x, y), tuple(c[:3]) + (alpha,))
    return img

def blade_profile(spec, sn):
    """половина ширины клинка hw, смещение центра cu и признак зубьев в зависимости от sn (0..1 вдоль клинка)"""
    k = spec.get("w", 2); kind = spec.get("blade", "straight")
    base = k * 0.707 / 2 - 0.02
    cu = 0.354 if k % 2 == 0 else 0.0
    hw = base; teeth = 0
    taper = 0.2 if kind != "crystal" else 0.12
    if sn > 1 - taper: hw = base * max(0.0, (1 - sn) / taper) * 0.85 + 0.02
    if kind == "katana": cu += spec.get("curve", 1.3) * sn ** 2
    elif kind == "saber": cu += spec.get("curve", 1.8) * sn ** 2; hw = base * (1 - 0.3 * sn) if sn < 1 - taper else hw
    elif kind == "flame": cu += 0.75 * math.sin(sn * 9); hw = base * (0.8 + 0.5 * math.sin(sn * 6) ** 2) if sn < 0.93 else hw
    elif kind == "bolt": cu += 1.05 * (2 * abs((sn * 3.2) % 1 - 0.5) - 0.5) * 2
    elif kind == "leaf": hw = (base * 0.55 + base * 0.9 * math.sin(math.pi * min(1, sn / 0.95))) if sn < 0.95 else 0.05
    elif kind == "serrated": teeth = 1
    elif kind == "thin": hw = base * 0.7 if sn < 1 - taper else hw
    return max(0.05, hw), cu, teeth

def sword_img(spec):
    ramp = pal(spec["ramp"]); acc = spec.get("accent") or accent(spec["ramp"]); gramp = pal(spec.get("gramp", "gold"))
    gkind = spec.get("guard", "bar"); grip = GRIPS[spec.get("grip", "brown")]
    L = spec.get("len", 18.4); s0 = 6.4          # начало клинка
    px = {}
    # рукоять и навершие
    for y in range(16):
        for x in range(16):
            s, u = su(x + 0.5, y + 0.5)
            if 0.4 <= s < s0 - 0.6 and abs(u - 0.0) <= 0.75 and abs(u) < 0.8:
                px[(x, y)] = grip[(int(s) % 2)] if spec.get("wrap", True) else grip[1]
    for (x, y) in ((1, 14), (0, 15)):
        px[(x, y)] = ramp_color(gramp, 0.75) if spec.get("pommel", "ball") == "ball" else tuple(acc)
    if spec.get("pommel") == "none": px.pop((0, 15), None)
    # гарда
    gw = {"bar": 2.4, "wings": 3.2, "round": 2.1, "none": 0.0, "cross": 3.0, "long": 3.8, "ornate": 2.8, "bat": 3.6}.get(gkind, 2.4)
    if gkind != "none":
        for y in range(16):
            for x in range(16):
                s, u = su(x + 0.5, y + 0.5)
                sc = s0 - 0.3
                if gkind == "wings": sc += 0.8 * (abs(u) / gw) ** 1.5 * 1.4
                if gkind == "bat": sc -= 1.8 * (abs(u) / gw) ** 1.3
                if gkind == "round":
                    if (s - sc) ** 2 + (u * 1.0) ** 2 <= gw ** 2 * 0.45 and s - sc > -1.4: px[(x, y)] = ramp_color(gramp, 0.45 + 0.4 * (-u / gw))
                    continue
                if abs(s - sc) <= 0.62 and abs(u) <= gw: px[(x, y)] = ramp_color(gramp, 0.5 + 0.35 * (-u / gw) + 0.1 * (1 if abs(u) < 0.5 else 0))
    if gkind == "ornate":
        for y in range(16):
            for x in range(16):
                s, u = su(x + 0.5, y + 0.5)
                if abs(s - (s0 - 1.2)) < 0.62 and gw - 1.0 < abs(u) <= gw + 0.5: px[(x, y)] = ramp_color(gramp, 0.85)
                if abs(s - (s0 - 0.3)) < 0.6 and abs(u) < 0.5: px[(x, y)] = tuple(acc)
    # клинок
    stripes = spec.get("stripes")
    for y in range(16):
        for x in range(16):
            s, u = su(x + 0.5, y + 0.5)
            if s < s0 + 0.35 or s > L + spec.get("over", 0.4): continue
            sn = (s - s0) / (L - s0)
            if sn > 1: continue
            hw, cu, teeth = blade_profile(spec, max(0, sn))
            d = u - cu
            if teeth and d > 0: hw += 0.55 * (1 if int(s * 1.3) % 2 == 0 else 0)
            if abs(d) <= hw:
                v = max(-1.0, min(1.0, d / max(hw, 0.3)))
                t = 0.6 - 0.32 * v + 0.12 * (sn - 0.5)
                if abs(v) < 0.34 and spec.get("w", 2) >= 3: t += 0.18
                if spec.get("blade") == "crystal": t += 0.25 * (((int(s) // 2) % 2) - 0.5)
                c = ramp_color(ramp, t)
                if stripes: c = ramp_color(pal(stripes), t) if int(s / 1.6) % 2 == 0 else c
                if spec.get("glow") and abs(d) < 0.45 and 0.1 < sn < 0.94: c = tuple(acc)
                px[(x, y)] = c
    if spec.get("runes"):
        rnd = random.Random(spec["id"])
        for (x, y), c in list(px.items()):
            s, u = su(x + 0.5, y + 0.5)
            if s > s0 + 1 and rnd.random() < 0.16: px[(x, y)] = tuple(acc)
    out = outline_pass(px, scale_c(ramp[0], 0.3))
    img = to_img(out)
    if spec.get("sparkle"):
        for q in ((15, 0), (13, 0), (15, 2)):
            if img.getpixel(q)[3] == 0: img.putpixel(q, tuple(acc) + (255,))
    if spec.get("alpha"): img = Image.eval(img, lambda v: v) ; img.putalpha(img.getchannel("A").point(lambda a: int(a * spec["alpha"])))
    return img

def glove_img(pid):
    ramp = pal(pid); img = Image.new("RGBA", (16, 16), (0, 0, 0, 0)); d = ImageDraw.Draw(img)
    d.ellipse((2, 1, 12, 9), fill=ramp[2] + (255,)); d.ellipse((9, 4, 14, 9), fill=ramp[3] + (255,))
    d.rectangle((4, 8, 10, 13), fill=ramp[1] + (255,)); d.rectangle((3, 12, 11, 14), fill=(240, 240, 250, 255))
    for (x, y) in ((4, 3), (5, 2), (4, 4)): img.putpixel((x, y), ramp[4] + (255,))
    pxs = {(x, y): img.getpixel((x, y)) for x in range(16) for y in range(16) if img.getpixel((x, y))[3]}
    return to_img(outline_pass(pxs, scale_c(ramp[0], 0.3)))


def fam(fid, name, ramp, acc, kind, **kw):
    d = dict(id=fid, name=name, ramp=ramp, accent=acc, pommel="gem", w=3, len=18.8, blade="straight"); d.update(kind); d.update(kw); return d
ORNATE = dict(guard="ornate", gramp="gold", grip="black")
BAT = dict(guard="bat", gramp="wither", grip="black")
FANG = dict(guard="bar", gramp="wood", grip="brown", blade="straight", w=4, len=16.4)
SWORD_FAMILIES = [
 fam("web", "Паутина", "silver", (255, 70, 70), ORNATE), fam("web_ice", "Паутина лёд", "ice", (90, 180, 255), ORNATE),
 fam("web_ruby", "Паутина рубин", "blood", (255, 60, 60), ORNATE), fam("web_night", "Паутина ночь", "violet", (190, 120, 255), ORNATE),
 fam("web_mint", "Паутина мята", "mint", (120, 255, 210), ORNATE), fam("web_coal", "Паутина уголь", "wither", (240, 240, 255), ORNATE),
 fam("web_gold", "Паутина золото", "gold", (255, 230, 120), ORNATE),
 fam("guard", "Страж", "rust", (255, 90, 70), BAT), fam("guard_ice", "Страж лёд", "ice", (90, 190, 255), BAT),
 fam("guard_night", "Страж ночь", "violet", (200, 130, 255), BAT), fam("guard_mint", "Страж мята", "mint", (100, 255, 200), BAT),
 fam("guard_fire", "Страж огонь", "ember", (255, 160, 40), BAT), fam("guard_steel", "Страж сталь", "silver", (255, 255, 255), BAT),
 fam("abyss", "Бездна", "abyss", (60, 230, 200), BAT, gramp="abyss", w=4), fam("abyss_ice", "Бездна лёд", "night", (90, 160, 255), BAT, gramp="night", w=4),
 fam("abyss_coal", "Бездна уголь", "wither", (200, 200, 230), BAT, gramp="void", w=4),
 fam("fang", "Клык", "wood", (255, 150, 40), FANG, runes=True), fam("fang_fire", "Клык огонь", "wood", (255, 120, 20), FANG, glow=True),
 fam("fang_ice", "Клык лёд", "wood", (110, 200, 255), FANG, runes=True),
]
SWORDS_EXTRA = [
 dict(id="katana", name="Катана", ramp="silver", blade="katana", w=2, guard="round", gramp="gold", grip="black"),
 dict(id="rapier", name="Рапира", ramp="silver", blade="thin", w=2, guard="round", gramp="gold", grip="red", len=18.8),
 dict(id="claymore", name="Клеймор", ramp="silver", blade="straight", w=4, guard="bar", gramp="wither", grip="brown", len=17.6),
 dict(id="crystal", name="Кристальный", ramp="ice", blade="crystal", w=3, guard="wings", gramp="silver", grip="blue", sparkle=True),
 dict(id="flame", name="Пламя", ramp="ember", blade="flame", w=3, guard="wings", gramp="gold", grip="black"),
 dict(id="icicle", name="Ледяной шип", ramp="ice", blade="thin", w=2, guard="none", grip="blue", len=18.8, sparkle=True),
 dict(id="neon", name="Неоновый", ramp="wither", blade="straight", w=3, guard="bar", gramp="neon", grip="black", glow=True, accent=(0, 255, 200)),
 dict(id="knight", name="Тёмный рыцарь", ramp="wither", blade="straight", w=3, guard="wings", gramp="void", grip="purple", runes=True),
 dict(id="saw", name="Зубчатый", ramp="blood", blade="serrated", w=3, guard="bar", gramp="wither", grip="black"),
 dict(id="saber", name="Сабля", ramp="gold", blade="saber", w=3, guard="round", gramp="gold", grip="red"),
 dict(id="dagger", name="Кинжал", ramp="silver", blade="straight", w=3, guard="bar", gramp="gold", grip="brown", len=13.2),
 dict(id="leaf", name="Лозовый", ramp="emerald", blade="leaf", w=4, guard="round", gramp="mint", grip="green"),
 dict(id="star", name="Звёздный", ramp="violet", blade="straight", w=3, guard="cross", gramp="gold", grip="purple", glow=True, sparkle=True),
 dict(id="bolt", name="Молния", ramp="gold", blade="bolt", w=2, guard="bar", gramp="wither", grip="black", glow=True, accent=(255, 255, 255)),
 dict(id="candy", name="Леденец", ramp="blood", blade="straight", w=3, guard="round", gramp="silver", grip="white", stripes="silver"),
 dict(id="bone", name="Костяной", ramp="silver", blade="serrated", w=3, guard="none", grip="red", pommel="none", accent=(230, 225, 200)),
 dict(id="teal", name="Бирюзовый", ramp="ocean", blade="straight", w=3, guard="bar", gramp="mint", grip="blue", glow=True),
 dict(id="sunset", name="Закатный", ramp="sunset", blade="katana", w=3, guard="bar", gramp="gold", grip="brown", curve=0.8),
 dict(id="sakura", name="Сакура", ramp="sakura", blade="katana", w=2, guard="round", gramp="silver", grip="white", sparkle=True),
 dict(id="goldblade", name="Золотой клинок", ramp="gold", blade="straight", w=4, guard="wings", gramp="gold", grip="red"),
 dict(id="ghost", name="Призрак", ramp="mint", blade="thin", w=3, guard="none", grip="white", alpha=0.78, sparkle=True),
 dict(id="magma", name="Магма", ramp="wither", blade="straight", w=3, guard="bar", gramp="ember", grip="black", runes=True, accent=(255, 150, 40)),
 dict(id="night", name="Ночной клинок", ramp="night", blade="straight", w=3, guard="wings", gramp="silver", grip="blue", glow=True, accent=(130, 170, 255)),
 dict(id="glove", name="Перчатка", special="glove", ramp="blood"),
]
SWORDS = SWORD_FAMILIES + SWORDS_EXTRA
TIERS = ("wooden", "stone", "iron", "golden", "diamond", "netherite")

def sword_category():
    for i, spec in enumerate(SWORDS):
        sk = Skin("sword", i, spec["id"], spec["name"])
        img = glove_img(spec["ramp"]) if spec.get("special") == "glove" else sword_img(spec)
        for t in TIERS: sk.save_png(f"{ICON}/{t}_sword.png", img)
        sk.preview(icons_preview([img], 4, 1))

# ---- топоры
def axe_img(spec):
    ramp = pal(spec["ramp"]); acc = accent(spec["ramp"]); grip = GRIPS[spec.get("grip", "brown")]
    kind = spec["head"]; sh = spec.get("sh", 13.4); px = {}
    for y in range(16):
        for x in range(16):
            s, u = su(x + 0.5, y + 0.5)
            if 0.2 <= s <= sh + 3.4 and abs(u) < 0.45: px[(x, y)] = grip[int(s) % 2]
    for y in range(16):
        for x in range(16):
            s, u = su(x + 0.5, y + 0.5)
            s0, s1 = sh - 4.4, sh + 3.4; sn = (s - s0) / (s1 - s0)
            if not (0 <= sn <= 1): continue
            if kind == "wedge": uw = 1.2 + 3.4 * sn
            elif kind == "crescent": uw = 0.9 + 3.6 * math.sin(math.pi * sn) ** 0.8
            elif kind == "double": uw = 0.9 + 3.4 * math.sin(math.pi * sn) ** 0.8
            elif kind == "cleaver": uw = 3.4 if 0.08 < sn < 0.92 else 1.8
            elif kind == "crystal": uw = 3.6 * (1 - abs(2 * sn - 1)) + 0.5
            elif kind == "tomahawk": uw = 2.0 + 1.6 * math.sin(math.pi * min(1, sn * 1.1)) ** 1.5
            else: uw = 3
            uw *= 1.45
            lo, hi = (-uw, 0.6) if kind != "double" else (-uw, uw)
            if lo <= u <= hi:
                edge = (u - lo) / max(0.01, (hi - lo)) if kind != "double" else (abs(u) / uw)
                t = 0.35 + 0.5 * (1 - edge) if kind != "double" else 0.35 + 0.5 * edge
                if kind == "crystal": t += 0.2 * (((int(s * 1.2)) % 2) - 0.5)
                c = ramp_color(ramp, 1.0 - abs(u) / (uw + 0.01) * 0.0 - (0.35 if u > -0.3 and kind != "double" else 0.0) - 0.2 * (1 - sn) + (0.15 if abs(u) > uw - 0.9 else 0.0)) if kind != "crystal" else ramp_color(ramp, t)
                if spec.get("glow") and abs(abs(u) - uw * 0.6) < 0.4: c = tuple(acc)
                px[(x, y)] = c
    out = outline_pass(px, scale_c(ramp[0], 0.3))
    return to_img(out)

AXES = [
 dict(id="wedge", name="Колун", ramp="silver", head="wedge"),
 dict(id="crescent", name="Полумесяц", ramp="ice", head="crescent"),
 dict(id="double", name="Двусторонний", ramp="gold", head="double", grip="red"),
 dict(id="cleaver", name="Тесак", ramp="wither", head="cleaver", grip="black"),
 dict(id="crystal", name="Кристальный", ramp="violet", head="crystal", grip="purple", glow=True),
 dict(id="tomahawk", name="Томагавк", ramp="emerald", head="tomahawk", grip="green"),
 dict(id="ember", name="Магма", ramp="ember", head="crescent", grip="black", glow=True),
 dict(id="ocean", name="Прилив", ramp="ocean", head="wedge", grip="blue"),
 dict(id="blood", name="Палач", ramp="blood", head="double", grip="black"),
 dict(id="sakura", name="Сакура", ramp="sakura", head="crescent", grip="white"),
 dict(id="void", name="Пустота", ramp="void", head="crystal", grip="purple", glow=True),
 dict(id="neon", name="Неон", ramp="neon", head="cleaver", grip="black", glow=True),
 dict(id="night", name="Ночь", ramp="night", head="tomahawk", grip="blue"),
 dict(id="sun", name="Закат", ramp="sunset", head="wedge", grip="brown"),
]

def axe_category():
    for i, spec in enumerate(AXES):
        sk = Skin("axe", i, spec["id"], spec["name"]); img = axe_img(spec)
        for t in TIERS: sk.save_png(f"{ICON}/{t}_axe.png", img)
        sk.preview(icons_preview([img], 4, 1))

# ================================================================== СТИЛИ: узоры поверх перекраски
def _hash(x, y, seed=0):
    h = (x * 374761393 + y * 668265263 + seed * 2147483647) & 0xFFFFFFFF
    h = (h ^ (h >> 13)) * 1274126177 & 0xFFFFFFFF
    return ((h ^ (h >> 16)) & 0xFFFF) / 65535.0

def style_mask(style, seed=0):
    rnd = random.Random(seed); lat = [[rnd.random() for _ in range(9)] for _ in range(9)]
    def n(x, y):
        fx, fy = (x % 16) / 16 * 8, (y % 16) / 16 * 8; x0, y0 = int(fx), int(fy); tx, ty = fx - x0, fy - y0
        a = lat[y0][x0] * (1 - tx) + lat[y0][x0 + 1] * tx; b = lat[y0 + 1][x0] * (1 - tx) + lat[y0 + 1][x0 + 1] * tx
        return a * (1 - ty) + b * ty
    def f(x, y):
        if style == "stripes": return 1.0 if (y // 2) % 2 == 0 else 0.0
        if style == "vstripes": return 1.0 if (x // 2) % 2 == 0 else 0.0
        if style == "diag": return 1.0 if ((x + y) // 2) % 2 == 0 else 0.0
        if style == "checker": return 1.0 if ((x // 2) + (y // 2)) % 2 == 0 else 0.0
        if style == "dots": return 1.0 if (x % 3 == 1 and y % 3 == 1) else 0.0
        if style == "gradient": return max(0.0, min(1.0, (y % 16) / 15.0))
        if style == "flame": return 1.0 if ((y % 16) / 15.0) * 1.6 - 0.35 + (n(x, y) - 0.5) * 1.1 > 0.5 else 0.0
        if style == "scales": return 1.0 if ((x + (2 if (y // 2) % 2 else 0)) % 4 < 2 and y % 2 == 0) else 0.0
        if style == "camo": return 1.0 if n(x, y) > 0.55 else 0.0
        if style == "runes": return 1.0 if _hash(x, y, seed) < 0.13 else 0.0
        return 0.0
    return f

def recolor_ex(img, ramp, thr=60, ramp2=None, style=None, seed=0, handle_ramp=None, glow=None, glow_n=0, dark=1.0):
    ramp = [scale_c(c, dark) for c in ramp]; ramp2 = [scale_c(c, dark) for c in ramp2] if ramp2 else None
    mask = style_mask(style, seed) if style and style != "holo" else None
    outline = scale_c(ramp[0], 0.3)
    px = {(x, y): img.getpixel((x, y)) for x in range(img.width) for y in range(img.height) if img.getpixel((x, y))[3]}
    head = {p: c for p, c in px.items() if not (handle_ramp is not None and is_handle(c)) and lum(c) > thr}
    if not head: return img
    ls = [lum(c) for c in head.values()]; lo, hi = min(ls), max(ls)
    out = Image.new("RGBA", img.size, (0, 0, 0, 0))
    for p, c in px.items():
        if p in head:
            t = (lum(c) - lo) / max(1, hi - lo); col = ramp_color(ramp, t)
            if style == "holo":
                r, g, b = colorsys.hsv_to_rgb(((p[0] + p[1]) * 0.05) % 1.0, 0.55, 0.35 + 0.65 * t); col = (int(r * 255), int(g * 255), int(b * 255))
            elif mask and ramp2:
                m = mask(p[0], p[1])
                if m: col = tuple(int(v) for v in lerp(col, ramp_color(ramp2, t), m))
        elif handle_ramp is not None and is_handle(c):
            col = ramp_color(handle_ramp, max(0, min(1, (lum(c) - 55) / 110)))
        else: col = outline
        out.putpixel(p, tuple(col) + (255,))
    if glow:
        for q in sorted(head, key=lambda q: -lum(head[q]))[:glow_n]: out.putpixel(q, tuple(glow) + (255,))
    return out

def restyle_worn(img, ramp, ramp2, style, seed, dark):
    ramp = [scale_c(c, dark) for c in ramp]; ramp2 = [scale_c(c, dark) for c in ramp2]
    mask = style_mask(style, seed) if style != "holo" else None
    cols = [lum(c) for c in ramp]; lo, hi = min(cols), max(cols)
    out = img.copy()
    for y in range(img.height):
        for x in range(img.width):
            r, g, b, a = img.getpixel((x, y))
            if not a: continue
            t = max(0.0, min(1.0, (lum((r, g, b)) - lo) / max(1, hi - lo)))
            if style == "holo":
                rr_, gg, bb = colorsys.hsv_to_rgb(((x + y) * 0.035) % 1.0, 0.5, 0.3 + 0.7 * t); out.putpixel((x, y), (int(rr_ * 255), int(gg * 255), int(bb * 255), 255)); continue
            m = mask(x, y)
            if m: out.putpixel((x, y), tuple(int(v) for v in lerp((r, g, b), ramp_color(ramp2, t), m)) + (255,))
    return out

STYLE_SKINS = [  # id, название, основной цвет, второй цвет, узор, цвет рукояти
    ("yakuza", "Якудза", "wither", "blood", "stripes", "black"), ("silver", "Сталь", "silver", "ice", "gradient", "brown"),
    ("void", "Пустота", "void", "neon", "runes", "purple"), ("poppy", "Мак", "blood", "wither", "dots", "black"),
    ("camo", "Камуфляж", "emerald", "wither", "camo", "green"), ("sunset", "Закат", "sunset", "violet", "gradient", "brown"),
    ("candy", "Леденец", "candy", "silver", "stripes", "white"), ("crystal", "Кристалл", "ice", "violet", "checker", "blue"),
    ("lava", "Лава", "wither", "ember", "flame", "black"), ("scales", "Чешуя", "ocean", "mint", "scales", "blue"),
    ("holo", "Голограмма", "silver", "silver", "holo", "white"), ("neon", "Неон", "wither", "neon", "vstripes", "black"),
    ("dragon", "Дракон", "gold", "blood", "diag", "red"), ("sakura", "Сакура", "sakura", "silver", "dots", "white"),
]

def armor_category2(tier):
    cat = f"armor_{tier}"; dark = 1.0 if tier == "diamond" else 0.6
    for i, (sid, name, p1, p2, style, _) in enumerate(STYLE_SKINS):
        sk = Skin(cat, i, sid, name); r1, r2, acc = pal(p1), pal(p2), accent(p2)
        prev = []
        for piece in ("helmet", "chestplate", "leggings", "boots"):
            im = recolor_ex(base_img(f"{ICON}/diamond_{piece}.png"), r1, 38, r2, style, i, None, acc if tier == "netherite" else None, 2, dark)
            sk.save_png(f"{ICON}/{tier}_{piece}.png", im)
            if piece != "boots": prev.append(im)
        worn, legs = armor_worn(r1, acc, dark)
        sk.save_png(f"{A}/textures/entity/equipment/humanoid/{tier}.png", restyle_worn(worn, r1, r2, style, i, dark))
        sk.save_png(f"{A}/textures/entity/equipment/humanoid_leggings/{tier}.png", restyle_worn(legs, r1, r2, style, i, dark))
        sk.preview(icons_preview(prev, 2, 3))

def tools_category2():
    for i, (sid, name, p1, p2, style, grip) in enumerate(STYLE_SKINS):
        sk = Skin("tools", i, sid, name); r1, r2 = pal(p1), pal(p2); g = GRIPS[grip]; hr = [g[0], lerp(g[0], g[1], 0.5), g[1]]
        prev = []
        for n in ("pickaxe", "shovel", "hoe"):
            im = recolor_ex(base_img(f"{ICON}/diamond_{n}.png"), r1, 60, r2, style, i, hr)
            for t in TIERS: sk.save_png(f"{ICON}/{t}_{n}.png", im)
            prev.append(im)
        sk.preview(icons_preview(prev, 2, 3))

def mace_category2():
    for i, (sid, name, p1, p2, style, _) in enumerate(STYLE_SKINS):
        sk = Skin("mace", i, sid, name)
        m = recolor_ex(base_img(f"{ICON}/mace.png"), pal(p1), 35, pal(p2), style, i, None, accent(p2), 3)
        sk.save_png(f"{ICON}/mace.png", m); sk.preview(icons_preview([m], 4, 1))

def items_category2():
    for i, (sid, name, p1, p2, style, _) in enumerate(STYLE_SKINS):
        sk = Skin("items", i, sid, name); r1, r2, acc = pal(p1), pal(p2), accent(p2); imgs = []
        for n, g in (("golden_apple", 0), ("enchanted_golden_apple", 2), ("ender_pearl", 2)):
            im = recolor_ex(base_img(f"{ICON}/{n}.png"), r1, 35, r2, style, i, None, acc if g else None, g)
            sk.save_png(f"{ICON}/{n}.png", im); imgs.append(im)
        for rel in (f"{A}/models/item/enchanted_golden_apple.json", f"{A}/items/enchanted_golden_apple.json",
                    f"{A}/models/item/ender_pearl.json", f"{A}/items/ender_pearl.json"):
            if base_exists(rel): sk.copy(rel, os.path.join(BASE, rel))
        sk.preview(icons_preview(imgs, 2, 3))

# ---- тотемы: больше форм
def more_shapes():
    def ghost(d):
        d.ellipse((2, 0, 13, 9), fill=255); d.rectangle((2, 5, 13, 12), fill=255)
        d.polygon([(2, 12), (4, 15), (6, 12), (8, 15), (10, 12), (12, 15), (13, 12)], fill=255)
    def skull(d):
        d.ellipse((1, 0, 14, 10), fill=255); d.rectangle((4, 8, 11, 14), fill=255)
    return {
        "flame": lambda d: d.polygon([(8, 0), (10.5, 4.5), (13, 8.5), (12, 12.5), (8, 15), (4, 12.5), (3, 8.5), (5.5, 5), (6.5, 8), (7.5, 4)], fill=255),
        "bolt": lambda d: d.polygon([(10, 0), (3, 8.5), (7, 8.5), (5, 15), (13, 6), (8.5, 6)], fill=255),
        "ghost": ghost, "skull": skull,
        "eye": lambda d: d.ellipse((0, 3, 15, 12), fill=255),
    }

def decorate(img, shape, ramp):
    dark = scale_c(ramp[0], 0.25) + (255,)
    if shape in ("ghost", "skull"):
        for q in ((5, 5), (6, 5), (5, 6), (9, 5), (10, 5), (10, 6)): img.putpixel(q, dark)
        if shape == "skull":
            for q in ((7, 9), (8, 9), (6, 11), (9, 11), (7, 12), (8, 12)): img.putpixel(q, dark)
        else:
            for q in ((7, 8), (8, 8)): img.putpixel(q, dark)
    if shape == "eye":
        for x in range(5, 11):
            for y in range(5, 11):
                if (x - 7.5) ** 2 + (y - 7.5) ** 2 <= 9: img.putpixel((x, y), tuple(ramp[4]) + (255,))
        for x in range(6, 10):
            for y in range(6, 10):
                if (x - 7.5) ** 2 + (y - 7.5) ** 2 <= 3.5: img.putpixel((x, y), dark)
    return img

def totem_category2():
    names = {"heart": "Сердце", "gem": "Кристалл", "star": "Звезда", "shield": "Щит", "drop": "Капля", "crown": "Корона", "shard": "Осколок",
             "cross": "Крест", "flame": "Пламя", "bolt": "Молния", "ghost": "Призрак", "skull": "Череп", "eye": "Око"}
    combos = [("heart", "ice"), ("gem", "emerald"), ("star", "gold"), ("shield", "silver"), ("drop", "ocean"), ("crown", "gold"), ("shard", "violet"),
              ("cross", "blood"), ("flame", "ember"), ("bolt", "gold"), ("ghost", "mint"), ("skull", "wither"), ("eye", "violet"), ("heart", "sakura"),
              ("gem", "void"), ("star", "neon"), ("flame", "ice"), ("skull", "silver"), ("ghost", "sakura"), ("bolt", "neon"), ("eye", "emerald"), ("crown", "night")]
    shapes = dict(SHAPES); shapes.update(more_shapes())
    for i, (shape, pid) in enumerate(combos):
        sk = Skin("totem", i, f"{shape}_{pid}", f"{names[shape]}: {pname(pid)}")
        im = shade_shape(poly_mask(shapes[shape]), pal(pid), accent(pid), glow_center=shape not in ("ghost", "skull", "eye"))
        im = decorate(im, shape, pal(pid))
        sk.save_png(f"{ICON}/totem_of_undying.png", im); sk.preview(icons_preview([im], 4, 1))

# ---- небо: необычные солнца и луны
def sky_category2():
    defs = [("rays", "Лучистое", "gold", "silver", "plain"), ("ring", "Кольцо", "ice", "ice", "ring"), ("heart", "Сердечное", "sakura", "sakura", "plain"),
            ("eclipse", "Затмение", "ember", "wither", "craters"), ("neon", "Неоновое", "neon", "violet", "ring"), ("mint", "Мятное", "mint", "mint", "craters"),
            ("blood", "Кровавое", "blood", "blood", "plain"), ("candy", "Карамельное", "candy", "candy", "dots"), ("void", "Пустота", "violet", "void", "ring"),
            ("star", "Звезда", "gold", "gold", "dots")]
    for i, (sid, name, sp, mp, mstyle) in enumerate(defs):
        sk = Skin("sky", i, sid, name); sr, mr = pal(sp), pal(mp)
        sun = Image.new("RGBA", (32, 32), (0, 0, 0, 0)); d = ImageDraw.Draw(sun)
        if sid == "rays":
            for k in range(8):
                a = k * math.pi / 4; d.line((15.5 + 9 * math.cos(a), 15.5 + 9 * math.sin(a), 15.5 + 15 * math.cos(a), 15.5 + 15 * math.sin(a)), fill=sr[3] + (255,), width=2)
            d.ellipse((8, 8, 23, 23), fill=sr[4] + (255,)); d.ellipse((10, 10, 21, 21), fill=sr[3] + (255,))
        elif sid == "ring":
            d.ellipse((2, 2, 29, 29), outline=sr[3] + (255,), width=2); d.ellipse((8, 8, 23, 23), fill=sr[4] + (255,))
        elif sid == "heart":
            d.ellipse((4, 6, 16, 18), fill=sr[3] + (255,)); d.ellipse((15, 6, 27, 18), fill=sr[3] + (255,)); d.polygon([(4, 14), (27, 14), (15.5, 28)], fill=sr[3] + (255,))
            d.ellipse((8, 9, 14, 14), fill=sr[4] + (255,))
        elif sid == "eclipse":
            d.ellipse((1, 1, 30, 30), fill=sr[2] + (70,)); d.ellipse((6, 6, 25, 25), fill=sr[3] + (255,)); d.ellipse((9, 8, 28, 27), fill=(8, 8, 14, 255))
        elif sid == "star":
            d.polygon(star_pts(15.5, 16.3, 15, 6.5), fill=sr[3] + (255,)); d.polygon(star_pts(15.5, 16.3, 9, 4), fill=sr[4] + (255,))
        elif sid == "candy":
            d.ellipse((3, 3, 28, 28), fill=sr[3] + (255,))
            for r_ in (11, 7, 3): d.ellipse((15.5 - r_, 15.5 - r_, 15.5 + r_, 15.5 + r_), fill=(sr[4] if r_ % 8 == 3 else sr[2]) + (255,))
        else:
            d.ellipse((6, 6, 25, 25), fill=sr[4] + (255,)); d.ellipse((2, 2, 29, 29), outline=sr[3] + (140,), width=2)
        sk.save_png(f"{A}/textures/environment/sun.png", sun)
        moon = Image.new("RGBA", (128, 64), (0, 0, 0, 0))
        rnd = random.Random(i)
        for idx in range(8):
            ang = idx * math.pi / 4; ox_, oy_ = (idx % 4) * 32, (idx // 4) * 32
            for y in range(32):
                for x in range(32):
                    dx, dy = (x - 15.5) / 11.5, (y - 15.5) / 11.5; r2 = dx * dx + dy * dy
                    if r2 <= 1:
                        nz = math.sqrt(1 - r2); lit = dx * math.sin(ang) + nz * math.cos(ang) > 0
                        t = 0.55 + 0.4 * nz
                        if mstyle == "craters" and _hash(x // 4, y // 4, i) < 0.22: t -= 0.25
                        if mstyle == "dots" and (x % 5 == 2 and y % 5 == 2): t += 0.3
                        moon.putpixel((ox_ + x, oy_ + y), (ramp_color(mr, t) + (255,)) if lit else (scale_c(mr[0], 1.0) + (60,)))
            if mstyle == "ring":
                md = ImageDraw.Draw(moon); md.ellipse((ox_ + 1, oy_ + 11, ox_ + 30, oy_ + 21), outline=mr[3] + (230,), width=1)
        sk.save_png(f"{A}/textures/environment/moon_phases.png", moon)
        cv = canvas((14, 16, 34, 255)); cv.alpha_composite(sun.resize((44, 44), Image.NEAREST), (2, 10)); cv.alpha_composite(moon.crop((0, 0, 32, 32)).resize((40, 40), Image.NEAREST), (52, 12))
        sk.preview(cv)

# ================================================================== запуск
if os.environ.get("KS_ONLY"):
    exec(os.environ["KS_ONLY"]); raise SystemExit(0)
log("экипировка…")
sword_category(); axe_category(); tools_category2(); mace_category2(); items_category2()
armor_category2("diamond"); armor_category2("netherite"); totem_category2()
log("эффекты, мир, интерфейс…")
glint_category(PIDS[:12]); fire_category(); particles_category(); grass_category(); sky_category2()
hud_category(PIDS[:14]); menu_category(PIDS[:14]); inventory_category(PIDS[:14]); font_category(); size_category()
log("готово, скинов:", len(os.listdir(OUT)))
