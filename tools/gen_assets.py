import json, os, random, sys
from PIL import Image, ImageDraw

ROOT = sys.argv[1]
MOD = "train_couplings"
A = f"{ROOT}/src/main/resources/assets/{MOD}"
D = f"{ROOT}/src/main/resources/data"
random.seed(7)

def w(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(obj, f, indent=2, ensure_ascii=False)

# ---------------- Texturen ----------------
def noise_tex(base, var=8, edge=None):
    im = Image.new("RGBA", (16, 16))
    px = im.load()
    for x in range(16):
        for y in range(16):
            v = random.randint(-var, var)
            c = tuple(max(0, min(255, b + v)) for b in base)
            if edge and (x in (0, 15) or y in (0, 15)):
                c = tuple(max(0, min(255, b + edge)) for b in c)
            px[x, y] = c + (255,)
    return im

T = {}
T["steel_dark"] = noise_tex((58, 61, 64), 6, edge=-12)
T["coupling_black"] = noise_tex((34, 35, 38), 5, edge=14)
T["rubber_cap"] = noise_tex((22, 22, 23), 3, edge=8)
T["hook_steel"] = noise_tex((104, 108, 112), 7, edge=-18)
T["buffer_sleeve"] = noise_tex((40, 42, 44), 5, edge=10)
T["contact_box"] = noise_tex((92, 96, 100), 5, edge=-16)
T["hose"] = noise_tex((28, 28, 28), 4)
T["hose_head"] = noise_tex((168, 36, 34), 8, edge=-30)

# Kolben: glaenzender Stahl mit Laengsstreifen
im = noise_tex((150, 155, 160), 6)
d = ImageDraw.Draw(im)
d.line([(0, 5), (15, 5)], fill=(190, 195, 200, 255)); d.line([(0, 6), (15, 6)], fill=(178, 183, 188, 255))
T["plunger"] = im

# Stirnflaeche Scharfenberg: Platte, rechts Trichter, Kontaktbohrungen
im = noise_tex((40, 41, 44), 4, edge=18)
d = ImageDraw.Draw(im)
d.ellipse([2, 5, 7, 10], fill=(10, 10, 11, 255), outline=(70, 72, 76, 255))
for (x, y) in [(4, 11), (7, 11), (10, 11)]:
    d.point((x, y), fill=(12, 12, 12, 255))
d.rectangle([9, 2, 13, 3], fill=(205, 170, 40, 255))  # gelbe Markierung
T["scharfenberg_face"] = im

# E-Kontakt-Stirnseite: Kontaktreihe
im = noise_tex((92, 96, 100), 5, edge=-16)
d = ImageDraw.Draw(im)
for x in range(2, 15, 3):
    d.rectangle([x, 6, x + 1, 9], fill=(190, 150, 60, 255))
T["contact_face"] = im

def plate(shape):
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    m = Image.new("L", (16, 16), 0)
    md = ImageDraw.Draw(m)
    if shape == "round":
        md.ellipse([0, 0, 15, 15], fill=255)
    else:
        md.rounded_rectangle([0, 0, 15, 15], radius=4, fill=255)
    base = noise_tex((138, 143, 148), 7)
    bd = ImageDraw.Draw(base)
    if shape == "round":
        bd.ellipse([0, 0, 15, 15], outline=(96, 100, 104, 255))
        bd.arc([3, 3, 12, 12], 200, 320, fill=(185, 190, 195, 255))
    else:
        bd.rounded_rectangle([0, 0, 15, 15], radius=4, outline=(96, 100, 104, 255))
        bd.line([(4, 4), (11, 4)], fill=(185, 190, 195, 255))
    im.paste(base, (0, 0), m)
    return im
T["buffer_plate_round"] = plate("round")
T["buffer_plate_square"] = plate("square")
# Rand des Puffertellers (schmale Seiten)
T["buffer_edge"] = noise_tex((110, 114, 118), 5)

tdir = f"{A}/textures/block"
os.makedirs(tdir, exist_ok=True)
for k, v in T.items():
    v.save(f"{tdir}/{k}.png")

def t(name): return f"{MOD}:block/{name}"

# ---------------- Modelle ----------------
def box(fr, to, tex, north=None, south=None, faces=None):
    fcs = {}
    for f in (faces or ["north", "south", "east", "west", "up", "down"]):
        tx = tex
        if f == "north" and north: tx = north
        if f == "south" and south: tx = south
        fcs[f] = {"texture": "#" + tx}
    return {"from": fr, "to": to, "faces": fcs}

import copy
HEIGHT_OFF = {0: -8, 1: -4, 2: 0, 3: 4, 4: 8}
def hname(name, h): return name if h == 2 else f"{name}_h{h}"
def model(name, elements, textures, particle):
    tx = dict(textures); tx["particle"] = t(particle)
    for h, off in HEIGHT_OFF.items():
        els = copy.deepcopy(elements)
        for e in els:
            e["from"][1] += off; e["to"][1] += off
        w(f"{A}/models/block/{hname(name, h)}.json", {
            "parent": "block/block",
            "render_type": "minecraft:cutout",
            "textures": tx,
            "elements": els,
        })

ALL_T = {k: t(k) for k in T}
def texmap(*names): return {n: ALL_T[n] for n in names}

# Scharfenberg (FACING north: Wagen bei z=16, Kupplung ragt Richtung z=0)
sb_body = [
    box([3, 3, 14], [13, 13, 16], "steel_dark"),
    box([6.5, 6.5, 7], [9.5, 9.5, 14], "steel_dark"),
    box([5.5, 5.5, 10], [10.5, 10.5, 13], "coupling_black"),
    box([4, 4, 4], [12, 12, 7], "coupling_black"),
]
sb_front = [
    box([3.5, 3.5, 3], [12.5, 12.5, 4], "coupling_black", north="scharfenberg_face"),
    box([4, 6, 0.75], [6.75, 9.5, 3], "coupling_black"),      # Fuehrungskegel
    box([4.5, 6.5, 0], [6.25, 9, 0.75], "coupling_black"),    # Kegelspitze
]
sb_cap = [
    box([3, 3, 1.5], [13, 13, 4], "rubber_cap"),
    box([7, 12.5, 2], [9, 14, 6], "rubber_cap"),               # Halteband
]
sb_contacts = [
    box([4, 0.5, 3], [12, 3.5, 9], "contact_box", north="contact_face"),
    box([7, 3.5, 5], [9, 4, 8], "steel_dark"),
]
sb_t = texmap("steel_dark", "coupling_black", "scharfenberg_face", "rubber_cap", "contact_box", "contact_face")
model("scharfenberg_coupling_body", sb_body, sb_t, "coupling_black")
model("scharfenberg_coupling_front", sb_front, sb_t, "coupling_black")
model("scharfenberg_coupling_cap", sb_cap, sb_t, "rubber_cap")
model("scharfenberg_coupling_contacts", sb_contacts, sb_t, "contact_box")
model("scharfenberg_coupling_item", sb_body + sb_front + sb_contacts, sb_t, "coupling_black")

# UIC-Schraubenkupplung
sc_body = [
    box([5, 4, 14], [11, 12, 16], "steel_dark"),               # Fuehrungsplatte
    box([7, 6.5, 6.5], [9, 9.5, 14], "hook_steel"),            # Hakenschaft
    box([7, 6.5, 4.5], [9, 11.5, 6.5], "hook_steel"),          # Hakenmaul
    box([6, 7, 9], [10, 9, 11], "hook_steel"),                 # Bolzen
    box([5.25, 3.5, 9.5], [6.25, 8.5, 10.5], "steel_dark"),    # Lasche links
    box([9.75, 3.5, 9.5], [10.75, 8.5, 10.5], "steel_dark"),   # Lasche rechts
    box([5, 3, 9.25], [11, 4.5, 10.75], "steel_dark"),         # Mutternquerstueck
    box([7.5, 0.75, 9.5], [8.5, 3, 10.5], "hook_steel"),       # Spindel
    box([3.5, 1.5, 9.75], [12.5, 2.25, 10.25], "hook_steel"),  # Schwengel
    box([6, 0, 9.25], [10, 0.75, 10.75], "steel_dark"),        # Buegel
]
def hose(x):
    return [
        box([x, 7, 13], [x + 1, 8, 16], "steel_dark"),         # Rohrstutzen
        box([x, 2.5, 12], [x + 1, 8, 13], "hose"),             # Schlauch
        box([x - 0.5, 0.5, 11], [x + 1.5, 2.5, 13], "hose_head"),  # Kupplungskopf
    ]
sc_hoses = hose(12) + hose(3)
sc_t = texmap("steel_dark", "hook_steel", "hose", "hose_head")
model("screw_coupling_body", sc_body, sc_t, "hook_steel")
model("screw_coupling_hoses", sc_hoses, sc_t, "hose_head")
model("screw_coupling_item", sc_body + sc_hoses, sc_t, "hook_steel")

# Puffer
bf_body = [
    box([3, 4, 15], [13, 12, 16], "steel_dark"),
    box([5, 5, 9], [11, 11, 15], "buffer_sleeve"),
    box([6, 6, 4], [10, 10, 9], "plunger"),
]
def buf_plate(kind):
    if kind == "round":
        fr, to = [2.5, 2.5, 3], [13.5, 13.5, 4]
    else:
        fr, to = [1.5, 3.5, 3], [14.5, 12.5, 4]
    p = "buffer_plate_" + kind
    return [{"from": fr, "to": to, "faces": {
        "north": {"texture": "#" + p}, "south": {"texture": "#" + p},
    }}, {"from": [fr[0] + 1.5, fr[1] + 1.5, 3], "to": [to[0] - 1.5, to[1] - 1.5, 4],
         "faces": {f: {"texture": "#buffer_edge"} for f in ["east", "west", "up", "down"]}}]
def buf_convex(kind):
    if kind == "round":
        return [box([5, 5, 2], [11, 11, 3], "buffer_edge", north="buffer_plate_round"),
                box([6.5, 6.5, 1.5], [9.5, 9.5, 2], "buffer_edge", north="buffer_plate_round")]
    return [box([4, 5, 2], [12, 11, 3], "buffer_edge", north="buffer_plate_square"),
            box([6, 6.5, 1.5], [10, 9.5, 2], "buffer_edge", north="buffer_plate_square")]
for kind in ["round", "square"]:
    bt = texmap("steel_dark", "buffer_sleeve", "plunger", "buffer_edge", "buffer_plate_" + kind)
    model(f"{kind}_buffer_flat", bf_body + buf_plate(kind), bt, "plunger")
    model(f"{kind}_buffer_convex", bf_body + buf_plate(kind) + buf_convex(kind), bt, "plunger")

# ---------------- Blockstates (Multipart) ----------------
ROT = {"north": 0, "east": 90, "south": 180, "west": 270}
def mp(parts):
    out = []
    for facing, y in ROT.items():
        for h in HEIGHT_OFF:
            for modelname, cond in parts:
                when = {"facing": facing, "height": str(h)}; when.update(cond)
                ap = {"model": f"{MOD}:block/{hname(modelname, h)}", "uvlock": False}
                if y: ap["y"] = y
                out.append({"when": when, "apply": ap})
    return {"multipart": out}

w(f"{A}/blockstates/scharfenberg_coupling.json", mp([
    ("scharfenberg_coupling_body", {}),
    ("scharfenberg_coupling_front", {"covered": "false"}),
    ("scharfenberg_coupling_cap", {"covered": "true"}),
    ("scharfenberg_coupling_contacts", {"contacts": "true"}),
]))
w(f"{A}/blockstates/screw_coupling.json", mp([
    ("screw_coupling_body", {}),
    ("screw_coupling_hoses", {"hoses": "true"}),
]))
for kind in ["round", "square"]:
    w(f"{A}/blockstates/{kind}_buffer.json", mp([
        (f"{kind}_buffer_flat", {"convex": "false"}),
        (f"{kind}_buffer_convex", {"convex": "true"}),
    ]))

# ---------------- Item-Modelle ----------------
items = {
    "scharfenberg_coupling": "scharfenberg_coupling_item",
    "screw_coupling": "screw_coupling_item",
    "round_buffer": "round_buffer_flat",
    "square_buffer": "square_buffer_flat",
}
for it, m in items.items():
    w(f"{A}/models/item/{it}.json", {"parent": f"{MOD}:block/{m}"})

# ---------------- Sprache ----------------
w(f"{A}/lang/en_us.json", {
    f"itemGroup.{MOD}": "Create: Train Couplings",
    f"block.{MOD}.scharfenberg_coupling": "Scharfenberg Coupler",
    f"block.{MOD}.screw_coupling": "Screw Coupling",
    f"block.{MOD}.round_buffer": "Round Side Buffer",
    f"block.{MOD}.square_buffer": "Square Side Buffer",
})
w(f"{A}/lang/de_de.json", {
    f"itemGroup.{MOD}": "Create: Zugkupplungen",
    f"block.{MOD}.scharfenberg_coupling": "Scharfenbergkupplung",
    f"block.{MOD}.screw_coupling": "Schraubenkupplung",
    f"block.{MOD}.round_buffer": "Seitenpuffer (rund)",
    f"block.{MOD}.square_buffer": "Seitenpuffer (eckig)",
})

# ---------------- Daten: Loot, Tags, Rezepte ----------------
for b in items:
    w(f"{D}/{MOD}/loot_tables/blocks/{b}.json", {
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{MOD}:{b}"}],
                   "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
w(f"{D}/minecraft/tags/blocks/mineable/pickaxe.json",
  {"replace": False, "values": [f"{MOD}:{b}" for b in items]})

def shaped(name, pattern, key, result, count):
    w(f"{D}/{MOD}/recipes/{name}.json", {
        "type": "minecraft:crafting_shaped", "category": "building",
        "pattern": pattern, "key": {k: {"item": v} for k, v in key.items()},
        "result": {"item": f"{MOD}:{result}", "count": count}})
shaped("scharfenberg_coupling", ["SSS", "SAS", " I "],
       {"S": "create:iron_sheet", "A": "create:andesite_alloy", "I": "minecraft:iron_ingot"},
       "scharfenberg_coupling", 2)
shaped("screw_coupling", [" C ", "IAI", " C "],
       {"C": "minecraft:chain", "I": "minecraft:iron_ingot", "A": "create:andesite_alloy"},
       "screw_coupling", 2)
shaped("round_buffer", ["SAI"],
       {"S": "create:iron_sheet", "A": "create:andesite_alloy", "I": "minecraft:iron_ingot"},
       "round_buffer", 2)
for a, b in [("round_buffer", "square_buffer"), ("square_buffer", "round_buffer")]:
    w(f"{D}/{MOD}/recipes/{b}_from_{a}.json", {
        "type": "minecraft:crafting_shapeless", "category": "building",
        "ingredients": [{"item": f"{MOD}:{a}"}], "result": {"item": f"{MOD}:{b}"}})
print("assets ok")

# =============== Erweiterung 2: SA-3, DAK, Albert, Kurzkupplung ===============
NT = {}
# DAK-Stirnflaeche: Trichter rechts (gegenueber Kegel), zwei Luftanschluesse unten
im = noise_tex((52, 54, 58), 4, edge=18)
d = ImageDraw.Draw(im)
d.ellipse([2, 3, 7, 8], fill=(10, 10, 11, 255), outline=(80, 82, 86, 255))
for cx in (4, 11):
    d.ellipse([cx - 1, 11, cx + 1, 13], fill=(15, 15, 15, 255), outline=(180, 140, 40, 255))
NT["dac_face"] = im
NT["dac_body"] = noise_tex((70, 74, 78), 5, edge=14)
# SA-3: Gussoptik
NT["sa3_cast"] = noise_tex((44, 42, 40), 9, edge=12)
# Entkupplungshebel: weiss-rot? beim Vorbild meist schwarz/gelb markiert -> Griff gelb
NT["lever_grip"] = noise_tex((200, 165, 40), 8, edge=-25)
# Albert: Strassenbahnrot fuer Kupplungsmaul
NT["tram_red"] = noise_tex((150, 34, 30), 7, edge=-22)
for k, v in NT.items():
    v.save(f"{tdir}/{k}.png")
    ALL_T[k] = t(k)

# --- SA-3 (FACING north) ---
sa_body = [
    box([2, 3, 14], [14, 13, 16], "steel_dark"),               # Stossbock
    box([4, 3, 11], [12, 4.5, 14], "steel_dark"),              # Zentrierbalken
    box([6, 6, 8], [10, 10, 14], "sa3_cast"),                  # Schaft
    box([3.5, 4, 3.5], [11.5, 12, 8], "sa3_cast"),             # Kopf
    box([10.5, 4.5, 0.5], [13.5, 11.5, 5], "sa3_cast"),        # grosser Zahn
    box([2.5, 5.5, 2], [4.5, 10, 3.5], "sa3_cast"),            # kleiner Zahn
    box([6, 5, 2.5], [9.5, 11, 3.5], "hook_steel"),            # Schloss
    box([1, 12.5, 12], [11, 13.5, 13], "steel_dark"),          # Hebelwelle
    box([9, 10, 7], [10, 12.5, 12], "steel_dark"),             # Hubkette zum Schloss
]
sa_lever_down = [box([0.5, 8, 11.75], [1.5, 13.5, 13.25], "lever_grip")]
sa_lever_up = [box([0.5, 12.5, 11.75], [1.5, 16, 13.25], "lever_grip"),
               box([6, 11, 3], [9.5, 12, 4], "hook_steel")]   # Schloss angehoben
sa_t = texmap("steel_dark", "sa3_cast", "hook_steel", "lever_grip")
model("sa3_coupling_body", sa_body, sa_t, "sa3_cast")
model("sa3_coupling_lever_down", sa_lever_down, sa_t, "lever_grip")
model("sa3_coupling_lever_up", sa_lever_up, sa_t, "lever_grip")
model("sa3_coupling_item", sa_body + sa_lever_down, sa_t, "sa3_cast")

# --- DAK (FACING north) ---
dac_body = [
    box([3, 2, 14], [13, 12, 16], "steel_dark"),               # Anlenkung
    box([6, 5, 8], [10, 9, 14], "steel_dark"),                 # Zugstange
    box([5, 4, 10], [11, 10, 13], "coupling_black"),           # Federapparat
    box([2.5, 2.5, 3], [13.5, 11.5, 8], "dac_body"),           # Kupplungskopf
    box([2, 2, 2], [14, 12, 3], "dac_body", north="dac_face"), # Stirnplatte
    box([10, 6, 0.5], [13, 9.5, 2], "dac_body"),               # Fuehrungskegel
    box([10.5, 6.5, 0], [12.5, 9, 0.5], "dac_body"),
    box([1, 4, 5], [2.5, 6, 9], "steel_dark"),                 # Entkupplungshebel-Stutzen
]
dac_contacts = [
    box([4, 12, 3], [12, 15, 8], "contact_box", north="contact_face"),  # E-Kupplung oben
    box([7, 11.5, 5], [9, 12, 7], "steel_dark"),
]
dac_t = texmap("steel_dark", "coupling_black", "dac_body", "dac_face", "contact_box", "contact_face")
model("dac_coupling_body", dac_body, dac_t, "dac_body")
model("dac_coupling_contacts", dac_contacts, dac_t, "contact_box")
model("dac_coupling_item", dac_body + dac_contacts, dac_t, "dac_body")

# --- Albertkupplung (FACING north) ---
al_body = [
    box([5, 5.5, 14], [11, 10.5, 16], "steel_dark"),           # Halteplatte
    box([6.5, 6.5, 6], [9.5, 9.5, 14], "steel_dark"),          # Kupplungsarm
    box([5, 9, 1.5], [11, 10, 6], "tram_red"),                 # Maul oben
    box([5, 6, 1.5], [11, 7, 6], "tram_red"),                  # Maul unten
    box([5, 7, 5], [11, 9, 6], "tram_red"),                    # Maul hinten
    box([7.5, 10, 2.5], [8.5, 11, 3.5], "hook_steel"),         # Bolzenkopf
]
al_bar = [
    box([6.5, 7.25, -8], [9.5, 8.75, 5], "hook_steel"),        # Kuppelstange
    box([7.5, 5.5, 2.5], [8.5, 9, 3.5], "hook_steel"),         # Bolzen durch Stange
]
al_t = texmap("steel_dark", "tram_red", "hook_steel")
model("albert_coupling_body", al_body, al_t, "tram_red")
model("albert_coupling_bar", al_bar, al_t, "hook_steel")
model("albert_coupling_item", al_body + al_bar, al_t, "tram_red")

# --- Kurzkupplung (FACING north) ---
sh = [
    box([4, 5, 14], [12, 11, 16], "steel_dark"),               # Lagerbock
    box([5, 6, 10], [11, 10, 14], "rubber_cap"),               # Gummifederung
    box([6.75, 7, 2], [9.25, 9, 10], "hook_steel"),            # Kuppelstange
    box([6, 6.5, 0], [10, 9.5, 2], "steel_dark"),              # Klemmhaelfte
    box([5.5, 9.5, 0.5], [6.5, 10.5, 1.5], "hook_steel"),      # Schrauben
    box([9.5, 9.5, 0.5], [10.5, 10.5, 1.5], "hook_steel"),
]
model("short_coupling", sh, texmap("steel_dark", "rubber_cap", "hook_steel"), "steel_dark")

w(f"{A}/blockstates/sa3_coupling.json", mp([
    ("sa3_coupling_body", {}),
    ("sa3_coupling_lever_down", {"lever_raised": "false"}),
    ("sa3_coupling_lever_up", {"lever_raised": "true"}),
]))
w(f"{A}/blockstates/dac_coupling.json", mp([
    ("dac_coupling_body", {}),
    ("dac_coupling_contacts", {"contacts": "true"}),
]))
w(f"{A}/blockstates/albert_coupling.json", mp([
    ("albert_coupling_body", {}),
    ("albert_coupling_bar", {"bar": "true"}),
]))
w(f"{A}/blockstates/short_coupling.json", mp([("short_coupling", {})]))

new_items = {
    "sa3_coupling": "sa3_coupling_item",
    "dac_coupling": "dac_coupling_item",
    "albert_coupling": "albert_coupling_item",
    "short_coupling": "short_coupling",
}
for it, m in new_items.items():
    w(f"{A}/models/item/{it}.json", {"parent": f"{MOD}:block/{m}"})
items.update(new_items)

def merge_lang(path, entries):
    with open(path, encoding="utf-8") as f: cur = json.load(f)
    cur.update(entries); w(path, cur)
merge_lang(f"{A}/lang/en_us.json", {
    f"block.{MOD}.sa3_coupling": "SA-3 Automatic Coupler",
    f"block.{MOD}.dac_coupling": "Digital Automatic Coupler (DAC)",
    f"block.{MOD}.albert_coupling": "Albert Coupler (Tram)",
    f"block.{MOD}.short_coupling": "Close Coupler",
})
merge_lang(f"{A}/lang/de_de.json", {
    f"block.{MOD}.sa3_coupling": "SA-3-Kupplung",
    f"block.{MOD}.dac_coupling": "Digitale Automatische Kupplung (DAK)",
    f"block.{MOD}.albert_coupling": "Albertkupplung (Straßenbahn)",
    f"block.{MOD}.short_coupling": "Kurzkupplung",
})
for b in new_items:
    w(f"{D}/{MOD}/loot_tables/blocks/{b}.json", {
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{MOD}:{b}"}],
                   "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
w(f"{D}/minecraft/tags/blocks/mineable/pickaxe.json",
  {"replace": False, "values": [f"{MOD}:{b}" for b in items]})
shaped("sa3_coupling", ["CCC", "CAC", " I "],
       {"C": "minecraft:iron_block", "A": "create:andesite_alloy", "I": "minecraft:iron_ingot"},
       "sa3_coupling", 4)
shaped("dac_coupling", ["SSS", "SAS", " E "],
       {"S": "create:iron_sheet", "A": "create:andesite_alloy", "E": "create:electron_tube"},
       "dac_coupling", 2)
shaped("albert_coupling", ["SRS", " A ", " I "],
       {"S": "create:iron_sheet", "R": "minecraft:red_dye", "A": "create:andesite_alloy", "I": "minecraft:iron_ingot"},
       "albert_coupling", 2)
shaped("short_coupling", ["IAI"],
       {"I": "minecraft:iron_ingot", "A": "create:andesite_alloy"},
       "short_coupling", 2)
print("ext2 ok")


# =============== Erweiterung 3: Shibata, Tomlinson, Hoehen-Meldung ===============
XT = {}
# Shibata-Stirnflaeche: rechteckig, Aussparung fuer Gegen-Fuehrung, Luftanschluss
im = noise_tex((120, 124, 128), 5, edge=-20)
d = ImageDraw.Draw(im)
d.rectangle([2, 4, 6, 11], fill=(30, 30, 32, 255), outline=(70, 72, 76, 255))
d.ellipse([10, 11, 12, 13], fill=(20, 20, 20, 255))
XT["shibata_face"] = im
XT["shibata_body"] = noise_tex((112, 116, 120), 5, edge=-16)
# Tomlinson: Haken- und Taschenseite, US-Gelb-Markierung
im = noise_tex((48, 47, 45), 6, edge=14)
d = ImageDraw.Draw(im)
d.rectangle([2, 5, 6, 10], fill=(14, 14, 14, 255))
d.line([(9, 2), (14, 2)], fill=(210, 175, 40, 255))
XT["tomlinson_face"] = im
im = noise_tex((92, 96, 100), 5, edge=-16)
d = ImageDraw.Draw(im)
for x in range(2, 15, 2):
    for y in (5, 9):
        d.point((x, y), fill=(200, 160, 60, 255))
XT["tomlinson_contacts"] = im
for k, v in XT.items():
    v.save(f"{tdir}/{k}.png")
    ALL_T[k] = t(k)

# --- Shibata (FACING north) ---
shi_body = [
    box([3, 4, 14], [13, 12, 16], "steel_dark"),                # Anlenkung
    box([6.5, 6.5, 8], [9.5, 9.5, 14], "steel_dark"),           # Zugstange
    box([5, 5.5, 10], [11, 10.5, 13], "coupling_black"),        # Federapparat
    box([2.5, 4, 4], [13.5, 12, 8], "shibata_body"),            # Kopf (breit, rechteckig)
    box([2, 3.5, 3], [14, 12.5, 4], "shibata_body", north="shibata_face"),
    box([10, 5, 0.5], [13, 11, 3], "shibata_body"),             # Fuehrungsnase (rechteckig)
    box([10.5, 5.5, 0], [12.5, 10.5, 0.5], "shibata_body"),
    box([13.5, 6, 5], [15, 9, 7], "steel_dark"),                # Entkupplungszylinder
]
shi_contacts = [
    box([3.5, 0.5, 3.5], [12.5, 3, 9], "contact_box", north="contact_face"),
    box([7, 3, 5], [9, 3.5, 8], "steel_dark"),
]
shi_t = texmap("steel_dark", "coupling_black", "shibata_body", "shibata_face", "contact_box", "contact_face")
model("shibata_coupling_body", shi_body, shi_t, "shibata_body")
model("shibata_coupling_contacts", shi_contacts, shi_t, "contact_box")
model("shibata_coupling_item", shi_body + shi_contacts, shi_t, "shibata_body")

# --- Tomlinson (FACING north) ---
tom_body = [
    box([3, 4, 14], [13, 13, 16], "steel_dark"),                # Anlenkung
    box([6.5, 7, 7], [9.5, 10, 14], "steel_dark"),              # lange Zugstange
    box([3, 5, 4], [13, 12, 7], "sa3_cast"),                    # Kopf
    box([2.5, 4.5, 3], [13.5, 12.5, 4], "sa3_cast", north="tomlinson_face"),
    box([10, 6, 0.5], [12.5, 10, 3], "sa3_cast"),               # Haken
    box([12.5, 6, 0.5], [13.5, 8, 2], "sa3_cast"),              # Hakennase
    box([1, 11, 1.5], [6, 12.5, 4], "sa3_cast"),                # Fanghorn oben (Taschenseite)
    box([1, 4.5, 1.5], [3, 11, 3], "sa3_cast"),                 # Fanghorn seitlich
]
tom_contacts = [
    box([3.5, 0, 3], [12.5, 3.5, 10], "contact_box", north="tomlinson_contacts"),
    box([6, 3.5, 5], [10, 4.5, 9], "steel_dark"),
]
tom_t = texmap("steel_dark", "sa3_cast", "tomlinson_face", "contact_box", "tomlinson_contacts")
model("tomlinson_coupling_body", tom_body, tom_t, "sa3_cast")
model("tomlinson_coupling_contacts", tom_contacts, tom_t, "contact_box")
model("tomlinson_coupling_item", tom_body + tom_contacts, tom_t, "sa3_cast")

for b in ["shibata", "tomlinson"]:
    w(f"{A}/blockstates/{b}_coupling.json", mp([
        (f"{b}_coupling_body", {}),
        (f"{b}_coupling_contacts", {"contacts": "true"}),
    ]))
x_items = {"shibata_coupling": "shibata_coupling_item", "tomlinson_coupling": "tomlinson_coupling_item"}
for it, m in x_items.items():
    w(f"{A}/models/item/{it}.json", {"parent": f"{MOD}:block/{m}"})
    w(f"{D}/{MOD}/loot_tables/blocks/{it}.json", {
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{MOD}:{it}"}],
                   "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
items.update(x_items)
w(f"{D}/minecraft/tags/blocks/mineable/pickaxe.json",
  {"replace": False, "values": [f"{MOD}:{b}" for b in items]})
merge_lang(f"{A}/lang/en_us.json", {
    f"block.{MOD}.shibata_coupling": "Shibata Coupler",
    f"block.{MOD}.tomlinson_coupling": "Tomlinson Coupler",
    f"message.{MOD}.height": "Height: %s px",
})
merge_lang(f"{A}/lang/de_de.json", {
    f"block.{MOD}.shibata_coupling": "Shibata-Kupplung",
    f"block.{MOD}.tomlinson_coupling": "Tomlinson-Kupplung",
    f"message.{MOD}.height": "Höhe: %s px",
})
shaped("shibata_coupling", ["SSS", "SAS", " E "],
       {"S": "create:iron_sheet", "A": "create:andesite_alloy", "E": "minecraft:copper_ingot"},
       "shibata_coupling", 2)
shaped("tomlinson_coupling", ["III", "SAS", " E "],
       {"I": "minecraft:iron_ingot", "S": "create:iron_sheet", "A": "create:andesite_alloy", "E": "minecraft:copper_ingot"},
       "tomlinson_coupling", 2)
print("ext3 ok")

# =============== Erweiterung 4: Funktion (Kupplungsschluessel, Meldungen, Taste) ===============
im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
d = ImageDraw.Draw(im)
# Griff diagonal (gelb-schwarz wie Rangierwerkzeug), Maul oben rechts
for i in range(3, 12):
    col = (205, 170, 40, 255) if (i // 2) % 2 == 0 else (40, 40, 40, 255)
    d.point((i - 1, 15 - i), fill=col); d.point((i, 15 - i), fill=col); d.point((i, 16 - i), fill=(30, 30, 30, 255))
d.polygon([(10, 1), (14, 1), (15, 2), (15, 6), (13, 6), (13, 4), (12, 3), (10, 3)], fill=(150, 155, 160, 255))
d.line([(10, 1), (14, 1)], fill=(200, 205, 210, 255))
d.point((11, 5), fill=(150, 155, 160, 255)); d.point((10, 5), fill=(120, 124, 128, 255))
os.makedirs(f"{A}/textures/item", exist_ok=True)
im.save(f"{A}/textures/item/coupling_wrench.png")
w(f"{A}/models/item/coupling_wrench.json", {"parent": "item/handheld",
  "textures": {"layer0": f"{MOD}:item/coupling_wrench"}})
w(f"{D}/{MOD}/recipes/coupling_wrench.json", {
    "type": "minecraft:crafting_shaped", "category": "tools",
    "pattern": [" I ", " AI", "A  "],
    "key": {"I": {"item": "minecraft:iron_ingot"}, "A": {"item": "create:andesite_alloy"}},
    "result": {"item": f"{MOD}:coupling_wrench"}})
MSG_DE = {
    "not_on_train": "Du musst auf einem Zug sitzen.",
    "train_moving": "Der Zug muss stehen.",
    "other_moving": "Der andere Zug muss stehen.",
    "no_coupling_at_end": "An keinem Zugende ist eine Kupplung nach außen angebracht.",
    "no_partner": "Kein Zug mit Kupplung direkt davor oder dahinter.",
    "wrong_type": "Die Kupplungen passen nicht zusammen (anderer Typ).",
    "wrong_direction": "Die Züge lassen sich hier nicht zusammenkuppeln (Zug kann nicht gewendet werden).",
    "coupled": "Gekuppelt!",
    "decoupled": "Getrennt!",
    "not_at_carriage_end": "Diese Kupplung sitzt nicht an einem Wagenende.",
    "nothing_coupled": "Hier ist nichts gekuppelt.",
    "failed": "Kuppeln fehlgeschlagen – sind alle Wagen geladen?",
}
MSG_EN = {
    "not_on_train": "You need to be seated on a train.",
    "train_moving": "The train must be stopped.",
    "other_moving": "The other train must be stopped.",
    "no_coupling_at_end": "No outward-facing coupler at either end of this train.",
    "no_partner": "No train with a coupler directly in front or behind.",
    "wrong_type": "The couplers don't match (different type).",
    "wrong_direction": "These trains can't be coupled here (train can't be turned around).",
    "coupled": "Coupled!",
    "decoupled": "Uncoupled!",
    "not_at_carriage_end": "This coupler isn't at the end of a carriage.",
    "nothing_coupled": "Nothing is coupled here.",
    "failed": "Coupling failed – are all carriages loaded?",
}
merge_lang(f"{A}/lang/de_de.json", {**{f"message.{MOD}.{k}": v for k, v in MSG_DE.items()},
    f"item.{MOD}.coupling_wrench": "Kupplungsschlüssel",
    f"item.{MOD}.coupling_wrench.tooltip": "Rechtsklick auf eine Kupplung am stehenden Zug trennt dort",
    "key.categories.train_couplings": "Create: Zugkupplungen",
    "key.train_couplings.couple": "Kuppeln / Trennen (im Führerstand)"})
merge_lang(f"{A}/lang/en_us.json", {**{f"message.{MOD}.{k}": v for k, v in MSG_EN.items()},
    f"item.{MOD}.coupling_wrench": "Coupling Wrench",
    f"item.{MOD}.coupling_wrench.tooltip": "Right-click a coupler on a stopped train to uncouple there",
    "key.categories.train_couplings": "Create: Train Couplings",
    "key.train_couplings.couple": "Couple / uncouple (while driving)"})
print("ext4 ok")

# =============== Erweiterung 5: Fahrplan ===============
merge_lang(f"{A}/lang/de_de.json", {
    "train_couplings.schedule.condition.couple": "Kuppeln",
    "train_couplings.schedule.condition.couple.mode": "Rolle",
    "train_couplings.schedule.condition.couple.lead": "Führen (ankuppeln, weiterfahren)",
    "train_couplings.schedule.condition.couple.follow": "Mitfahren (warten bis angekuppelt)",
    "train_couplings.schedule.condition.couple.status": "Wartet auf Zug zum Kuppeln",
    "train_couplings.schedule.condition.couple.status_follow": "Wartet darauf, angekuppelt zu werden",
    "train_couplings.schedule.condition.uncouple": "Trennen",
    "train_couplings.schedule.condition.uncouple.keep": "Vordere %s Einheit(en) bleiben",
    "train_couplings.schedule.condition.uncouple.summary": "Trennen nach %s Einheit(en)",
    "train_couplings.schedule.condition.uncouple.units": "Einheiten vorne behalten",
    "train_couplings.schedule.condition.uncouple.status": "Wird getrennt",
})
merge_lang(f"{A}/lang/en_us.json", {
    "train_couplings.schedule.condition.couple": "Couple",
    "train_couplings.schedule.condition.couple.mode": "Role",
    "train_couplings.schedule.condition.couple.lead": "Lead (couple, continue)",
    "train_couplings.schedule.condition.couple.follow": "Follow (wait to be coupled)",
    "train_couplings.schedule.condition.couple.status": "Waiting for a train to couple",
    "train_couplings.schedule.condition.couple.status_follow": "Waiting to be coupled",
    "train_couplings.schedule.condition.uncouple": "Uncouple",
    "train_couplings.schedule.condition.uncouple.keep": "Keep %s unit(s) at the front",
    "train_couplings.schedule.condition.uncouple.summary": "Uncouple after %s unit(s)",
    "train_couplings.schedule.condition.uncouple.units": "Units to keep at the front",
    "train_couplings.schedule.condition.uncouple.status": "Uncoupling",
})
print("ext5 ok")
