"""Генерирует текстуры, модели, рецепты, локализацию и звуки. Запуск из корня проекта: python tools/generate_assets.py"""
import json, math, os, random, subprocess, wave
from PIL import Image, ImageDraw
import numpy as np

MOD = "weathermanipulator"
RES = "src/main/resources"
A = f"{RES}/assets/{MOD}"
D = f"{RES}/data"

def write(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(obj, f, ensure_ascii=False, indent=2)

def save(img, name, frames=1):
    path = f"{A}/textures/{name}.png"
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)
    if frames > 1:
        write(path + ".mcmeta", {"animation": {"frametime": 3, "interpolate": True}})

# ---------- текстуры блоков ----------
def metal(seed, base=(72, 80, 96)):
    r = random.Random(seed)
    img = Image.new("RGBA", (16, 16))
    for x in range(16):
        for y in range(16):
            n = r.randint(-7, 7)
            img.putpixel((x, y), tuple(max(0, min(255, c + n)) for c in base) + (255,))
    d = ImageDraw.Draw(img)
    d.line([(0, 0), (15, 0)], fill=(128, 140, 160, 255)); d.line([(0, 0), (0, 15)], fill=(128, 140, 160, 255))
    d.line([(0, 15), (15, 15)], fill=(34, 38, 48, 255)); d.line([(15, 0), (15, 15)], fill=(34, 38, 48, 255))
    for p in [(2, 2), (13, 2), (2, 13), (13, 13)]:
        img.putpixel(p, (170, 182, 200, 255))
    return img

def mix(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3)) + (255,)

def casing():
    img = metal(1); d = ImageDraw.Draw(img)
    d.rectangle([4, 4, 11, 11], outline=(40, 46, 58, 255))
    d.line([(6, 8), (9, 8)], fill=(60, 190, 200, 255))
    return img

def coil(glow):
    img = metal(2); d = ImageDraw.Draw(img)
    for i, y in enumerate(range(3, 14, 3)):
        c = mix((150, 82, 40), (90, 240, 255), glow(i))
        d.line([(3, y), (12, y)], fill=c)
        d.line([(3, y + 1), (12, y + 1)], fill=mix(c[:3], (20, 20, 30), 0.45))
    return img

def crystal(glow):
    img = metal(3, (52, 46, 78)); d = ImageDraw.Draw(img)
    d.polygon([(8, 2), (13, 8), (8, 13), (3, 8)], fill=mix((110, 90, 180), (190, 235, 255), glow(0)), outline=(60, 40, 110, 255))
    d.line([(8, 3), (6, 8)], fill=mix((180, 160, 235), (255, 255, 255), glow(1)))
    return img

def core_top(glow):
    img = metal(4, (46, 52, 70)); d = ImageDraw.Draw(img)
    d.ellipse([2, 2, 13, 13], outline=(150, 165, 190, 255))
    d.ellipse([4, 4, 11, 11], fill=mix((24, 70, 100), (80, 220, 255), glow(0)))
    d.ellipse([6, 6, 9, 9], fill=mix((60, 150, 180), (255, 255, 255), glow(1)))
    return img

def core_side(glow):
    img = metal(5, (58, 64, 84)); d = ImageDraw.Draw(img)
    # боковая грань занимает строки 4..15 (высота блока 12/16)
    d.rectangle([2, 7, 13, 12], fill=(30, 34, 46, 255))
    for i, x in enumerate(range(3, 13, 3)):
        d.rectangle([x, 8, x + 1, 11], fill=mix((40, 90, 110), (110, 250, 255), glow(i)))
    d.line([(0, 4), (15, 4)], fill=(128, 140, 160, 255))
    return img

def strip(fn, n=8):
    out = Image.new("RGBA", (16, 16 * n))
    for f in range(n):
        out.paste(fn(lambda i, f=f: 0.6 + 0.4 * math.sin(2 * math.pi * (f / n - i / 4))), (0, 16 * f))
    return out

save(casing(), "block/machine_casing")
for name, fn, idle in [("energy_coil", coil, 0.0), ("resonance_crystal", crystal, 0.15),
                       ("weather_core_top", core_top, 0.2), ("weather_core_side", core_side, 0.1)]:
    save(fn(lambda i, v=idle: v), f"block/{name}")
    save(strip(fn), f"block/{name}_lit", 8)

# ---------- текстуры предметов ----------
ESSENCES = {
    "weather": ((150, 110, 255), (90, 250, 240), ["..#..", ".###.", "#####", ".###.", "..#.."]),
    "spring": ((100, 215, 100), (255, 160, 215), [".#.#.", "#####", ".###.", "..#..", "..#.."]),
    "summer": ((255, 195, 40), (255, 245, 170), ["#.#.#", ".###.", "#####", ".###.", "#.#.#"]),
    "autumn": ((215, 90, 25), (130, 55, 20), ["..#..", "#.#.#", "#####", ".###.", "..#.."]),
    "winter": ((110, 200, 255), (245, 252, 255), ["#.#.#", ".###.", "##.##", ".###.", "#.#.#"]),
}
for name, (liquid, accent, symbol) in ESSENCES.items():
    img = Image.new("RGBA", (16, 16)); d = ImageDraw.Draw(img)
    d.rectangle([6, 1, 9, 2], fill=(140, 100, 60, 255))
    d.rectangle([6, 3, 9, 5], fill=(200, 225, 235, 255))
    d.ellipse([2, 4, 13, 15], fill=liquid + (255,), outline=(215, 235, 245, 255))
    for y, row in enumerate(symbol):
        for x, ch in enumerate(row):
            if ch == "#":
                img.putpixel((5 + x, 7 + y), accent + (255,))
    img.putpixel((4, 7), (255, 255, 255, 255))
    save(img, f"item/{name}_essence")

# ---------- модели и blockstates ----------
def ref(kind, name):
    return f"{MOD}:{kind}/{name}"

write(f"{A}/models/block/machine_casing.json", {"parent": "minecraft:block/cube_all", "textures": {"all": ref("block", "machine_casing")}})
write(f"{A}/blockstates/machine_casing.json", {"variants": {"": {"model": ref("block", "machine_casing")}}})

for name in ["energy_coil", "resonance_crystal"]:
    for suffix in ["", "_lit"]:
        write(f"{A}/models/block/{name}{suffix}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": ref("block", name + suffix)}})
    write(f"{A}/blockstates/{name}.json", {"variants": {"lit=false": {"model": ref("block", name)}, "lit=true": {"model": ref("block", name + "_lit")}}})

for suffix in ["", "_lit"]:
    faces = {f: {"texture": "#side", "uv": [0, 4, 16, 16]} for f in ["north", "south", "east", "west"]}
    for f in faces: faces[f]["cullface"] = f
    faces["up"] = {"texture": "#top"}
    faces["down"] = {"texture": "#bottom", "cullface": "down"}
    write(f"{A}/models/block/weather_core{suffix}.json", {
        "parent": "minecraft:block/block",
        "textures": {"particle": ref("block", "weather_core_side"), "top": ref("block", "weather_core_top" + suffix),
                     "side": ref("block", "weather_core_side" + suffix), "bottom": ref("block", "machine_casing")},
        "elements": [{"from": [0, 0, 0], "to": [16, 12, 16], "faces": faces}]})
write(f"{A}/blockstates/weather_core.json", {"variants": {"lit=false": {"model": ref("block", "weather_core")}, "lit=true": {"model": ref("block", "weather_core_lit")}}})

BLOCKS = ["machine_casing", "energy_coil", "resonance_crystal", "weather_core"]
for b in BLOCKS:
    write(f"{A}/models/item/{b}.json", {"parent": ref("block", b)})
    write(f"{D}/{MOD}/loot_tables/blocks/{b}.json", {"type": "minecraft:block", "pools": [{"rolls": 1,
          "entries": [{"type": "minecraft:item", "name": f"{MOD}:{b}"}], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
write(f"{D}/minecraft/tags/blocks/mineable/pickaxe.json", {"replace": False, "values": [f"{MOD}:{b}" for b in BLOCKS]})
for e in ESSENCES:
    write(f"{A}/models/item/{e}_essence.json", {"parent": "minecraft:item/generated", "textures": {"layer0": ref("item", e + "_essence")}})

# ---------- рецепты ----------
def item(i): return {"item": i if ":" in i else "minecraft:" + i}

def shaped(name, pattern, key, count=1):
    write(f"{D}/{MOD}/recipes/{name}.json", {"type": "minecraft:crafting_shaped", "pattern": pattern,
          "key": {k: item(v) for k, v in key.items()}, "result": {"item": f"{MOD}:{name}", "count": count}})

def shapeless(name, ingredients):
    write(f"{D}/{MOD}/recipes/{name}.json", {"type": "minecraft:crafting_shapeless",
          "ingredients": [item(i) for i in ingredients], "result": {"item": f"{MOD}:{name}"}})

shaped("machine_casing", ["ISI", "SRS", "ISI"], {"I": "iron_ingot", "S": "smooth_stone", "R": "redstone"}, 8)
shaped("energy_coil", ["CRC", "CIC", "CRC"], {"C": "copper_ingot", "R": "redstone", "I": "iron_ingot"}, 5)
shaped("resonance_crystal", ["GAG", "ALA", "GAG"], {"G": "glass", "A": "amethyst_shard", "L": "glowstone"}, 4)
shaped("weather_core", ["ACA", "DKD", "MMM"], {"A": "amethyst_shard", "C": "clock", "D": "diamond",
       "K": f"{MOD}:resonance_crystal", "M": f"{MOD}:machine_casing"})
shaped("weather_essence", [" E ", "GBA", " R "], {"E": "ender_pearl", "G": "glowstone_dust", "B": "glass_bottle", "A": "amethyst_shard", "R": "redstone"})
shapeless("spring_essence", ["glass_bottle", "bone_meal", "pink_dye", "green_dye"])
shapeless("summer_essence", ["glass_bottle", "blaze_powder", "glowstone_dust", "yellow_dye"])
shapeless("autumn_essence", ["glass_bottle", "apple", "wheat", "brown_mushroom"])
shapeless("winter_essence", ["glass_bottle", "snow_block", "snowball", "lapis_lazuli"])

# ---------- локализация ----------
# ключ: (русский, английский)
L = {
    f"block.{MOD}.machine_casing": ("Корпус манипулятора", "Manipulator Casing"),
    f"block.{MOD}.energy_coil": ("Энергокатушка", "Energy Coil"),
    f"block.{MOD}.resonance_crystal": ("Резонансный кристалл", "Resonance Crystal"),
    f"block.{MOD}.weather_core": ("Ядро погоды", "Weather Core"),
    f"item.{MOD}.weather_essence": ("Эссенция погоды", "Weather Essence"),
    f"item.{MOD}.weather_essence.desc": ("Запускает Weather Manipulator. Бросьте в ядро первой.", "Activates the Weather Manipulator. Throw into the core first."),
    f"item.{MOD}.spring_essence": ("Эссенция весны", "Spring Essence"),
    f"item.{MOD}.spring_essence.desc": ("Пробуждает весну.", "Awakens spring."),
    f"item.{MOD}.summer_essence": ("Эссенция лета", "Summer Essence"),
    f"item.{MOD}.summer_essence.desc": ("Приносит летний зной.", "Brings summer heat."),
    f"item.{MOD}.autumn_essence": ("Эссенция осени", "Autumn Essence"),
    f"item.{MOD}.autumn_essence.desc": ("Окрашивает мир в цвета осени.", "Paints the world in autumn colors."),
    f"item.{MOD}.winter_essence": ("Эссенция зимы", "Winter Essence"),
    f"item.{MOD}.winter_essence.desc": ("Сковывает мир холодом.", "Grips the world in frost."),
    f"itemGroup.{MOD}": ("Weather Manipulator", "Weather Manipulator"),
    f"season.{MOD}.spring": ("Весна", "Spring"),
    f"season.{MOD}.summer": ("Лето", "Summer"),
    f"season.{MOD}.autumn": ("Осень", "Autumn"),
    f"season.{MOD}.winter": ("Зима", "Winter"),
    f"title.{MOD}.changed": ("Сезон изменён", "The season has changed"),
    f"message.{MOD}.ready": ("Машина готова. Бросьте Эссенцию погоды.", "Machine ready. Throw in a Weather Essence."),
    f"message.{MOD}.waiting": ("Эссенция принята. Бросьте эссенцию сезона.", "Accepted. Now throw in a season essence."),
    f"message.{MOD}.charging": ("Накопление энергии: %s", "Charging: %s"),
    f"message.{MOD}.need_weather": ("Сначала нужна Эссенция погоды.", "A Weather Essence is required first."),
    f"message.{MOD}.need_season": ("Эссенция погоды уже внутри. Нужна эссенция сезона.", "Already primed. A season essence is needed."),
    f"message.{MOD}.wrong_item": ("Ядро не распознаёт этот предмет.", "The core does not recognize this item."),
    f"message.{MOD}.broken": ("Структура повреждена: нужно «%s» на %s %s %s (ошибок: %s)", "Structure damaged: need '%s' at %s %s %s (problems: %s)"),
    f"message.{MOD}.air": ("пустое место", "empty space"),
    f"message.{MOD}.no_sky": ("Над ядром должно быть открытое небо.", "The core needs open sky above."),
    f"message.{MOD}.dimension": ("В этом измерении нет сезонов.", "This dimension has no seasons."),
    f"message.{MOD}.cooldown": ("Машина остывает: %s с.", "Cooling down: %s s."),
    f"message.{MOD}.same_season": ("Этот сезон уже идёт: %s.", "It is already %s."),
    f"message.{MOD}.busy": ("Идёт активация.", "Activation in progress."),
    f"message.{MOD}.timeout": ("Время вышло, эссенция возвращена.", "Timed out, essence returned."),
    f"message.{MOD}.interrupted": ("Структура нарушена! Эссенции возвращены.", "Structure broken! Essences returned."),
    f"message.{MOD}.api_error": ("Ошибка Serene Seasons, эссенции возвращены. См. лог сервера.", "Serene Seasons error, essences returned. See server log."),
    f"message.{MOD}.cancelled": ("Ожидание отменено, эссенция возвращена.", "Cancelled, essence returned."),
    f"message.{MOD}.need_season_slot": ("Положите эссенцию сезона в нижний слот.", "Put a season essence in the lower slot."),
    f"message.{MOD}.need_weather_slot": ("Положите Эссенцию погоды в верхний слот.", "Put a Weather Essence in the upper slot."),
    f"gui.{MOD}.activate": ("Запуск", "Start"),
    f"gui.{MOD}.check": ("Проверка", "Check"),
    f"gui.{MOD}.cancel": ("Отмена", "Cancel"),
    f"gui.{MOD}.slot_weather": ("Погода", "Weather"),
    f"gui.{MOD}.slot_season": ("Сезон", "Season"),
    f"gui.{MOD}.phase.idle": ("Покой", "Idle"),
    f"gui.{MOD}.phase.waiting": ("Ждёт сезон", "Awaiting season"),
    f"gui.{MOD}.phase.charging": ("Накопление", "Charging"),
    f"gui.{MOD}.phase.active": ("Смена сезона", "Shifting"),
    f"gui.{MOD}.status.ready": ("Готово", "Ready"),
    f"gui.{MOD}.status.structure": ("Ошибок: %s", "Errors: %s"),
    f"gui.{MOD}.status.sky": ("Нет неба", "No open sky"),
    f"gui.{MOD}.status.dimension": ("Нет сезонов", "No seasons here"),
    f"gui.{MOD}.status.cooldown": ("Остывание %s", "Cooldown %s"),
    f"gui.{MOD}.time": ("Осталось: %s", "Left: %s"),
}
SUBS = {"accept": ("Ядро принимает эссенцию", "Core accepts essence"), "charge": ("Накопление энергии", "Energy builds up"),
        "activate": ("Смена сезона", "Season shifts"), "error": ("Отказ механизма", "Machine rejects")}
for k, v in SUBS.items():
    L[f"subtitles.{MOD}.{k}"] = v
for i, code in enumerate(["ru_ru", "en_us"]):
    write(f"{A}/lang/{code}.json", {k: v[i] for k, v in L.items()})

# ---------- звуки (синтез) ----------
SR = 44100
def t(sec): return np.linspace(0, sec, int(SR * sec), endpoint=False)
def sweep(f0, f1, sec):
    x = t(sec)
    return np.sin(2 * np.pi * (f0 * x + (f1 - f0) * x * x / (2 * sec)))
def env(sig, attack, release):
    a, r = int(SR * attack), int(SR * release)
    e = np.ones(len(sig)); e[:a] = np.linspace(0, 1, a); e[-r:] *= np.linspace(1, 0, r)
    return sig * e

rng = np.random.default_rng(7)
x = t(2.2)
sounds = {
    "accept": env(0.5 * sweep(440, 880, 0.5) + 0.3 * sweep(660, 1320, 0.5), 0.02, 0.3),
    "charge": env((0.5 * sweep(90, 420, 2.0) + 0.25 * sweep(180, 840, 2.0)) * (0.7 + 0.3 * np.sin(2 * np.pi * 11 * t(2.0))), 0.3, 0.3),
    "activate": env(0.6 * sweep(160, 40, 2.2) * np.exp(-x) + 0.35 * rng.uniform(-1, 1, len(x)) * np.exp(-3 * x)
                    + 0.25 * (np.sin(2*np.pi*523*x) + np.sin(2*np.pi*659*x) + np.sin(2*np.pi*784*x)) / 3 * np.exp(-0.8 * x), 0.005, 0.6),
    "error": env(np.sign(sweep(180, 110, 0.35)) * 0.25, 0.01, 0.1),
}
os.makedirs(f"{A}/sounds", exist_ok=True)
for name, sig in sounds.items():
    tmp = f"{A}/sounds/{name}.wav"
    with wave.open(tmp, "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
        w.writeframes((np.clip(sig, -1, 1) * 32767).astype("<i2").tobytes())
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", tmp, "-c:a", "libvorbis", f"{A}/sounds/{name}.ogg"], check=True)
    os.remove(tmp)
write(f"{A}/sounds.json", {k: {"subtitle": f"subtitles.{MOD}.{k}", "sounds": [f"{MOD}:{k}"]} for k in sounds})
