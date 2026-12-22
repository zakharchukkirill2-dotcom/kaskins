import os, re, json, shutil
from PIL import Image

import zipfile, tempfile
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = tempfile.mkdtemp()
zipfile.ZipFile(os.path.join(ROOT, "tools", "source_pack.zip")).extractall(SRC)
OUT = os.path.join(ROOT, "src", "main", "resources")
A = "assets/minecraft"

TIERS = ("diamond", "netherite")
ARMOR_ITEMS = {f"{t}_{p}" for t in TIERS for p in ("helmet", "chestplate", "leggings", "boots")}
TOOL_ITEMS = {f"{t}_{p}" for t in TIERS for p in ("sword", "pickaxe", "axe", "shovel", "hoe")} | {"mace"}
OTHER_ITEMS = {"golden_apple", "enchanted_golden_apple", "ender_pearl", "totem_of_undying",
               "bow", "bow_pulling_0", "bow_pulling_1", "bow_pulling_2", "elytra", "broken_elytra"}

def category_of(rel):
    if rel in ("pack.mcmeta", "pack.png"): return None
    if rel.startswith(f"{A}/textures/entity/equipment/humanoid"): return "armor"
    if rel.startswith(f"{A}/textures/entity/equipment/wings"): return "items"
    m = re.match(rf"{A}/textures/item/(.+)\.png$", rel)
    if m:
        n = m.group(1)
        if n in ARMOR_ITEMS: return "armor"
        if n in TOOL_ITEMS: return "tools"
        if n in OTHER_ITEMS: return "items"
    if rel.startswith(f"{A}/models/item/") or rel.startswith(f"{A}/items/"): return "items"
    if rel.startswith(f"{A}/textures/gui/sprites/hud/"): return "hud"
    if rel == f"{A}/textures/gui/container/inventory.png": return "inventory"
    if rel.startswith(f"{A}/textures/gui/sprites/widget/") or rel.startswith(f"{A}/textures/gui/sprites/server_list/"): return "menu"
    if re.match(rf"{A}/textures/gui/.*separator\.png$", rel): return "menu"
    print("не отнесён ни к одной категории:", rel)
    return None

# целевые оттенки (градусы); исходный пак голубой (~215)
VARIANTS = {"blue": None, "pink": 330, "emerald": 150, "gold": 42, "violet": 275, "red": 0}

def hue_shift(img, target):
    if target is None: return img
    delta = (target - 215) % 360
    rgba = img.convert("RGBA")
    r, g, b, a = rgba.split()
    h, s, v = Image.merge("RGB", (r, g, b)).convert("HSV").split()
    hp, sp = h.load(), s.load()
    for y in range(img.height):
        for x in range(img.width):
            deg = hp[x, y] * 360 / 255
            if 160 <= deg <= 300 and sp[x, y] > 50:        # сдвигаем только «синие» пиксели (дерево рукоятей и т.п. не трогаем)
                hp[x, y] = int((hp[x, y] + delta * 255 / 360) % 256)
    rgb = Image.merge("HSV", (h, s, v)).convert("RGB")
    out = Image.merge("RGBA", (*rgb.split(), a))
    return out

files = {}
for root, _, fs in os.walk(SRC):
    for f in fs:
        rel = os.path.relpath(os.path.join(root, f), SRC).replace(os.sep, "/")
        c = category_of(rel)
        if c: files.setdefault(c, []).append(rel)
for c, l in files.items(): print(c, len(l))

TITLES = {"armor": "Броня", "tools": "Мечи и инструменты", "items": "Предметы", "hud": "Сердца, еда, опыт",
          "inventory": "Инвентарь", "menu": "Кнопки и меню"}
VTITLES = {"blue": "Голубой", "pink": "Розовый", "emerald": "Изумрудный", "gold": "Золотой", "violet": "Фиолетовый", "red": "Алый"}

shutil.rmtree(f"{OUT}/resourcepacks", ignore_errors=True)
for cat, lst in files.items():
    for var, hue in VARIANTS.items():
        pdir = f"{OUT}/resourcepacks/ks_{cat}_{var}"
        for rel in lst:
            dst = os.path.join(pdir, rel); os.makedirs(os.path.dirname(dst), exist_ok=True)
            srcf = os.path.join(SRC, rel)
            if rel.endswith(".png"):
                hue_shift(Image.open(srcf), hue).save(dst)
            else:
                shutil.copy(srcf, dst)
        json.dump({"pack": {"pack_format": 46, "description": f"KaSkins: {TITLES[cat]} / {VTITLES[var]}"}},
                  open(os.path.join(pdir, "pack.mcmeta"), "w"), ensure_ascii=False, indent=2)

# ---------- превью 96x64 ----------
PW, PH = 96, 64
prev_dir = f"{OUT}/assets/kaskins/textures/gui/preview"
os.makedirs(prev_dir, exist_ok=True)
BGC = (38, 46, 70, 255)

def load(pack, rel):
    return Image.open(f"{OUT}/resourcepacks/{pack}/{A}/textures/{rel}.png").convert("RGBA")

def icons(pack, names, scale=2, cols=3):
    cv = Image.new("RGBA", (PW, PH), BGC)
    for i, n in enumerate(names):
        im = load(pack, n).resize((16*scale, 16*scale), Image.NEAREST)
        cv.alpha_composite(im, ((i % cols) * 32, (i // cols) * 32))
    return cv

def make_preview(cat, var):
    pack = f"ks_{cat}_{var}"
    if cat == "armor":
        return icons(pack, [f"item/diamond_{p}" for p in ("helmet", "chestplate", "leggings")] +
                           [f"item/netherite_{p}" for p in ("helmet", "chestplate", "leggings")])
    if cat == "tools":
        return icons(pack, ["item/diamond_sword", "item/diamond_pickaxe", "item/diamond_axe",
                            "item/netherite_sword", "item/netherite_shovel", "item/mace"])
    if cat == "items":
        return icons(pack, ["item/golden_apple", "item/enchanted_golden_apple", "item/ender_pearl",
                            "item/totem_of_undying", "item/bow", "item/elytra"])
    cv = Image.new("RGBA", (PW, PH), (70, 80, 100, 255)) if cat in ("menu", "inventory") else Image.new("RGBA", (PW, PH), BGC)
    if cat == "hud":
        for i in range(5):
            cv.alpha_composite(load(pack, "gui/sprites/hud/heart/full").resize((18, 18), Image.NEAREST), (3 + i*18, 4))
            cv.alpha_composite(load(pack, "gui/sprites/hud/food_full").resize((18, 18), Image.NEAREST), (3 + i*18, 26))
        bar = load(pack, "gui/sprites/hud/experience_bar_progress").crop((0, 0, 182, 5)).resize((92, 10), Image.NEAREST)
        cv.alpha_composite(bar, (2, 50))
    elif cat == "inventory":
        inv = load(pack, "gui/container/inventory").crop((0, 0, 176, 166)).resize((68, 64), Image.NEAREST)
        cv.alpha_composite(inv, ((PW - 68)//2, 0))
    elif cat == "menu":
        for i, n in enumerate(("button", "button_highlighted", "button_disabled")):
            btn = load(pack, f"gui/sprites/widget/{n}").resize((88, 14), Image.NEAREST)
            cv.alpha_composite(btn, (4, 5 + i*20))
    return cv

for cat in files:
    for var in VARIANTS:
        make_preview(cat, var).save(f"{prev_dir}/ks_{cat}_{var}.png")

n_packs = len(os.listdir(f"{OUT}/resourcepacks"))
print("паков:", n_packs, "превью:", len(os.listdir(prev_dir)))
