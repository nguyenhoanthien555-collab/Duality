"""Generate all v4.0.0 data/model/loot/recipe/advancement JSON files (UTF-8 without BOM)."""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "src" / "main" / "resources"
ASSETS = RES / "assets" / "duality"
DATA = RES / "data" / "duality"

ELEMENTS = [
    ("fire", "minecraft:blaze_powder", "duality:infernal_sigil"),
    ("water", "minecraft:prismarine_crystals", "duality:tidal_sigil"),
    ("ice", "minecraft:packed_ice", "duality:frost_sigil"),
    ("lightning", "minecraft:amethyst_shard", "duality:storm_sigil"),
    ("earth", "minecraft:deepslate", "duality:seismic_sigil"),
    ("nature", "minecraft:moss_block", "duality:verdant_sigil"),
    ("wind", "minecraft:feather", "duality:tempest_sigil"),
    ("light", "duality:light_piece", "duality:solar_sigil"),
    ("darkness", "duality:dark_piece", "duality:abyssal_sigil"),
]

def write_json(path: Path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

def gen_item_models():
    simple_items = [
        "solariel_feather", "gilded_armillary_core", "equinox_heart",
        "arbiter_halo_relic", "dawn_seraph_trophy", "purifying_whetstone",
    ]
    for el, _, _ in ELEMENTS:
        simple_items.append(f"{el}_oil")
        simple_items.append(f"{el}_runestone")
    for name in simple_items:
        write_json(ASSETS / "models" / "item" / f"{name}.json", {
            "parent": "minecraft:item/generated",
            "textures": {"layer0": f"duality:item/{name}"}
        })
    for egg in [
        "elemental_wisp_spawn_egg", "umbral_stalker_spawn_egg",
        "solar_sentinel_spawn_egg", "astral_acolyte_spawn_egg"
    ]:
        write_json(ASSETS / "models" / "item" / f"{egg}.json", {
            "parent": "minecraft:item/template_spawn_egg"
        })

def gen_recipes():
    # Equinox Forge block recipe
    write_json(DATA / "recipes" / "equinox_forge.json", {
        "type": "minecraft:crafting_shaped",
        "pattern": ["LGD", "OCO", "OOO"],
        "key": {
            "L": {"item": "duality:light_piece"},
            "G": {"item": "minecraft:gold_block"},
            "D": {"item": "duality:dark_piece"},
            "O": {"item": "minecraft:obsidian"},
            "C": {"item": "duality:artifact_core"},
        },
        "result": {"item": "duality:equinox_forge", "count": 1}
    })
    # Purifying Whetstone
    write_json(DATA / "recipes" / "purifying_whetstone.json", {
        "type": "minecraft:crafting_shaped",
        "pattern": [" Q ", "QAQ", " Q "],
        "key": {
            "Q": {"item": "minecraft:quartz"},
            "A": {"item": "minecraft:amethyst_shard"},
        },
        "result": {"item": "duality:purifying_whetstone", "count": 2}
    })
    # 9 Elemental Oils + 9 Elemental Runestones
    for el, catalyst, _ in ELEMENTS:
        write_json(DATA / "recipes" / f"{el}_oil.json", {
            "type": "minecraft:crafting_shapeless",
            "ingredients": [
                {"item": catalyst},
                {"item": "minecraft:honeycomb"},
                {"item": "minecraft:glass_bottle"},
                {"tag": f"duality:charms/{el}"} if el not in ("light", "darkness") else {"item": catalyst}
            ],
            "result": {"item": f"duality:{el}_oil", "count": 2}
        })
        write_json(DATA / "recipes" / f"{el}_runestone.json", {
            "type": "minecraft:crafting_shaped",
            "pattern": [" C ", "EPE", " C "],
            "key": {
                "C": {"item": catalyst},
                "E": {"item": "duality:greater_essence"},
                "P": {"item": "duality:prismatic_gem"},
            },
            "result": {"item": f"duality:{el}_runestone", "count": 1}
        })
    # Equinox Forge recipes (True Eclipse & Staff-Scythe)
    write_json(DATA / "recipes" / "equinox_heart.json", {
        "type": "duality:equinox_forge",
        "center": {"item": "duality:duality_catalyst"},
        "reagents": [
            {"item": "duality:sovereign_echo_heart"},
            {"item": "duality:gilded_armillary_core"},
            {"item": "duality:prismatic_gem"},
            {"item": "duality:greater_essence"},
        ],
        "result": {"item": "duality:equinox_heart", "count": 1},
        "preserve_nbt": False
    })
    write_json(DATA / "recipes" / "equinox_staff_scythe.json", {
        "type": "duality:equinox_forge",
        "center": {"item": "duality:artifact_core"},
        "reagents": [
            {"item": "duality:celestial_ingot"},
            {"item": "duality:abyssal_ingot"},
            {"item": "duality:solar_essence"},
            {"item": "duality:void_shard"},
        ],
        "result": {"item": "duality:equinox_staff_scythe", "count": 1},
        "preserve_nbt": False
    })
    write_json(DATA / "recipes" / "equinox_staff_scythe_awakened.json", {
        "type": "duality:equinox_forge",
        "center": {"item": "duality:equinox_staff_scythe"},
        "reagents": [
            {"item": "duality:equinox_heart"},
            {"item": "duality:astral_prism"},
            {"item": "duality:solariel_feather"},
            {"item": "duality:sovereign_scale"},
        ],
        "result": {"item": "duality:equinox_staff_scythe", "count": 1},
        "awakened": True,
        "preserve_nbt": True
    })

def gen_loot_tables():
    def chest(path_name, entries):
        write_json(DATA / "loot_tables" / "chests" / "celestial_spire" / f"{path_name}.json", {
            "type": "minecraft:chest",
            "pools": [{"rolls": {"min": 2, "max": 4}, "entries": entries}]
        })

    def ent(name, pools):
        write_json(DATA / "loot_tables" / "entities" / f"{name}.json", {
            "type": "minecraft:entity",
            "pools": pools
        })

    chest("common", [
        {"type": "minecraft:item", "name": "duality:light_piece", "weight": 30},
        {"type": "minecraft:item", "name": "duality:lunar_dust", "weight": 22},
        {"type": "minecraft:item", "name": "duality:celestial_string", "weight": 18},
        {"type": "minecraft:item", "name": "duality:dawn_ember", "weight": 10},
        {"type": "minecraft:item", "name": "duality:light_oil", "weight": 14},
        {"type": "minecraft:item", "name": "minecraft:golden_apple", "weight": 12},
    ])
    chest("rare", [
        {"type": "minecraft:item", "name": "duality:solar_essence", "weight": 24},
        {"type": "minecraft:item", "name": "duality:radiant_crystal", "weight": 20},
        {"type": "minecraft:item", "name": "duality:greater_essence", "weight": 18},
        {"type": "minecraft:item", "name": "duality:prismatic_gem", "weight": 10},
        {"type": "minecraft:item", "name": "duality:light_runestone", "weight": 8},
        {"type": "minecraft:item", "name": "duality:holy_emblem", "weight": 6},
    ])
    chest("boss", [
        {"type": "minecraft:item", "name": "duality:celestial_ingot", "weight": 26},
        {"type": "minecraft:item", "name": "duality:divine_core", "weight": 14},
        {"type": "minecraft:item", "name": "duality:astral_prism", "weight": 14},
        {"type": "minecraft:item", "name": "duality:solar_sigil", "weight": 6},
        {"type": "minecraft:item", "name": "duality:equinox_heart", "weight": 2},
    ])
    ent("elemental_wisp", [{
        "rolls": 1,
        "entries": [{"type": "minecraft:item", "name": "duality:lunar_dust", "weight": 1}]
    }])
    ent("umbral_stalker", [{
        "rolls": 1,
        "entries": [
            {"type": "minecraft:item", "name": "duality:dark_piece", "weight": 55},
            {"type": "minecraft:item", "name": "duality:void_shard", "weight": 30},
            {"type": "minecraft:item", "name": "duality:shadow_fragment", "weight": 6},
        ]
    }])
    ent("solar_sentinel", [{
        "rolls": 1,
        "entries": [
            {"type": "minecraft:item", "name": "duality:light_piece", "weight": 55},
            {"type": "minecraft:item", "name": "duality:solar_essence", "weight": 30},
            {"type": "minecraft:item", "name": "duality:holy_emblem", "weight": 6},
        ]
    }])
    ent("astral_acolyte", [{
        "rolls": 1,
        "entries": [
            {"type": "minecraft:item", "name": "duality:lunar_dust", "weight": 40},
            {"type": "minecraft:item", "name": "duality:radiant_crystal", "weight": 30},
            {"type": "minecraft:item", "name": "duality:celestial_string", "weight": 25},
            {"type": "minecraft:item", "name": "duality:solar_sigil", "weight": 4},
        ]
    }])
    ent("dawn_seraph", [{
        "rolls": 1,
        "entries": [{"type": "minecraft:item", "name": "duality:solar_essence", "weight": 1}]
    }])

def gen_advancements():
    write_json(DATA / "advancements" / "enter_celestial_spire.json", {
        "parent": "duality:root",
        "display": {
            "icon": {"item": "duality:solariel_feather"},
            "title": {"translate": "advancement.duality.enter_celestial_spire.title"},
            "description": {"translate": "advancement.duality.enter_celestial_spire.desc"},
            "frame": "task",
            "show_toast": True,
            "announce_to_chat": True,
        },
        "rewards": {"experience": 100},
        "criteria": {"entered": {"trigger": "minecraft:impossible"}}
    })
    write_json(DATA / "advancements" / "slay_spire_sentinel.json", {
        "parent": "duality:enter_celestial_spire",
        "display": {
            "icon": {"item": "duality:holy_emblem"},
            "title": {"translate": "advancement.duality.slay_spire_sentinel.title"},
            "description": {"translate": "advancement.duality.slay_spire_sentinel.desc"},
            "frame": "goal",
            "show_toast": True,
            "announce_to_chat": True,
        },
        "rewards": {"experience": 250},
        "criteria": {"killed": {"trigger": "minecraft:impossible"}}
    })
    write_json(DATA / "advancements" / "slay_dawn_seraph.json", {
        "parent": "duality:slay_spire_sentinel",
        "display": {
            "icon": {"item": "duality:gilded_armillary_core"},
            "title": {"translate": "advancement.duality.slay_dawn_seraph.title"},
            "description": {"translate": "advancement.duality.slay_dawn_seraph.desc"},
            "frame": "challenge",
            "show_toast": True,
            "announce_to_chat": True,
        },
        "rewards": {"experience": 500},
        "criteria": {"killed": {"trigger": "minecraft:impossible"}}
    })

if __name__ == "__main__":
    gen_item_models()
    gen_recipes()
    gen_loot_tables()
    gen_advancements()
    print("Generated all v4.0.0 models, recipes, loot tables, and advancements (UTF-8 no BOM).")
