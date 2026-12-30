"""Procedural GeckoLib 4 3D models (format 1.12.0), animations, shaded 512x512 atlases,
<15% coverage *_glowmask.png emissives, Equinox Forge 3D block model, and 32x32 HD item icons.
Zero Blender required. All JSON outputs are UTF-8 without BOM.
"""
import json
import math
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "src" / "main" / "resources" / "assets" / "duality"

# ---------------------------------------------------------------------------
# Helpers for Bedrock / GeckoLib 1.12.0 geo.json with clean packed box UVs
# ---------------------------------------------------------------------------
class GeoBuilder:
    def __init__(self, identifier: str, tex_w: int = 512, tex_h: int = 512, visible_w: float = 4, visible_h: float = 6, visible_y: float = 2):
        self.identifier = identifier
        self.tex_w = tex_w
        self.tex_h = tex_h
        self.visible_w = visible_w
        self.visible_h = visible_h
        self.visible_y = visible_y
        self.bones = []
        self._uv_cursor_x = 0
        self._uv_cursor_y = 0
        self._row_h = 0
        self.regions = []  # (x, y, w, h, mat_tag)

    def _alloc_box_uv(self, sx: float, sy: float, sz: float, mat_tag: str):
        w = max(1, int(math.ceil(abs(sx))))
        h = max(1, int(math.ceil(abs(sy))))
        d = max(1, int(math.ceil(abs(sz))))
        bw = (w + d) * 2 * 2  # scale 2x inside 512px atlas for rich shading
        bh = (d + h) * 2
        if self._uv_cursor_x + bw + 4 > self.tex_w:
            self._uv_cursor_x = 0
            self._uv_cursor_y += self._row_h + 4
            self._row_h = 0
        # Use direct per-box uv array scaled by 1? Better: use standard Bedrock box_uv at exact scale
        # so GeckoLib computes exact pixel UV rectangles: width=(d+w)*2, height=(d+h)
        pw = (w + d) * 2
        ph = d + h
        if self._uv_cursor_x + pw + 2 > self.tex_w:
            self._uv_cursor_x = 0
            self._uv_cursor_y += self._row_h + 2
            self._row_h = 0
        u, v = self._uv_cursor_x, self._uv_cursor_y
        self._uv_cursor_x += pw + 2
        self._row_h = max(self._row_h, ph)
        self.regions.append((u, v, pw, ph, mat_tag))
        return [u, v]

    def add_bone(self, name: str, pivot, parent=None, rotation=None):
        b = {"name": name, "pivot": [round(x, 3) for x in pivot], "cubes": []}
        if parent:
            b["parent"] = parent
        if rotation:
            b["rotation"] = [round(x, 3) for x in rotation]
        self.bones.append(b)
        return b

    def add_cube(self, bone, origin, size, mat_tag="marble", rotation=None, pivot=None, inflate=0.0):
        uv = self._alloc_box_uv(size[0], size[1], size[2], mat_tag)
        c = {
            "origin": [round(x, 3) for x in origin],
            "size": [round(x, 3) for x in size],
            "uv": uv,
        }
        if inflate != 0.0:
            c["inflate"] = round(inflate, 3)
        if rotation:
            c["rotation"] = [round(x, 3) for x in rotation]
        if pivot:
            c["pivot"] = [round(x, 3) for x in pivot]
        bone["cubes"].append(c)

    def build_json(self):
        return {
            "format_version": "1.12.0",
            "minecraft:geometry": [
                {
                    "description": {
                        "identifier": self.identifier,
                        "texture_width": self.tex_w,
                        "texture_height": self.tex_h,
                        "visible_bounds_width": self.visible_w,
                        "visible_bounds_height": self.visible_h,
                        "visible_bounds_offset": [0, self.visible_y, 0],
                    },
                    "bones": self.bones,
                }
            ],
        }


def write_json(path: Path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def shade_atlas(gb: GeoBuilder, palette: dict, glow_tags: set, out_png: Path, out_glow: Path):
    """Paint smooth bevel-shaded metallic/crystal/cloth textures + sparse <15% glowmask."""
    base = Image.new("RGBA", (gb.tex_w, gb.tex_h), (0, 0, 0, 255))
    glow = Image.new("RGBA", (gb.tex_w, gb.tex_h), (0, 0, 0, 0))
    bpx = base.load()
    gpx = glow.load()
    glow_count = 0
    total_px = gb.tex_w * gb.tex_h

    for (u, v, pw, ph, tag) in gb.regions:
        c0 = palette.get(tag, (180, 180, 180))
        is_glow = tag in glow_tags
        for dy in range(ph):
            fy = dy / max(1, ph - 1)
            for dx in range(pw):
                fx = dx / max(1, pw - 1)
                x, y = u + dx, v + dy
                if x >= gb.tex_w or y >= gb.tex_h:
                    continue
                edge = (dx == 0 or dy == 0 or dx == pw - 1 or dy == ph - 1)
                bevel = 1.16 if (dx == 1 or dy == 1) else (0.78 if edge else 1.0)
                grad = 0.86 + 0.24 * (1.0 - fy) + 0.08 * math.sin(fx * math.pi * 2.0)
                noise = 0.96 + 0.08 * (((x * 13 ^ y * 29) & 15) / 15.0)
                m = bevel * grad * noise
                r = max(0, min(255, int(c0[0] * m)))
                g = max(0, min(255, int(c0[1] * m)))
                b = max(0, min(255, int(c0[2] * m)))
                bpx[x, y] = (r, g, b, 255)
                # Sparse crisp glow cores (never flood whole cube faces!)
                if is_glow:
                    cx = abs(fx - 0.5)
                    cy = abs(fy - 0.5)
                    if cx < 0.28 and cy < 0.28 and glow_count < int(total_px * 0.12):
                        gpx[x, y] = (min(255, int(c0[0] * 1.15)), min(255, int(c0[1] * 1.15)), min(255, int(c0[2] * 1.15)), 230)
                        glow_count += 1

    out_png.parent.mkdir(parents=True, exist_ok=True)
    base.save(out_png)
    glow.save(out_glow)
    pct = 100.0 * glow_count / total_px
    print(f"  atlas {out_png.name}: regions={len(gb.regions)}, glow={pct:.2f}%")


def add_ring_cubes(gb, bone, radius, y_center, segs, thickness, height, mat_tag, axis="y"):
    for i in range(segs):
        a = i * math.pi * 2.0 / segs
        deg = math.degrees(a)
        seg_len = max(1.2, 2.0 * radius * math.pi / segs * 1.05)
        if axis == "y":
            px, pz = math.cos(a) * radius, math.sin(a) * radius
            gb.add_cube(bone, [px - thickness / 2, y_center - height / 2, pz - seg_len / 2],
                        [thickness, height, seg_len], mat_tag, rotation=[0, -deg, 0], pivot=[px, y_center, pz])
        elif axis == "x":
            py, pz = y_center + math.cos(a) * radius, math.sin(a) * radius
            gb.add_cube(bone, [-thickness / 2, py - height / 2, pz - seg_len / 2],
                        [thickness, height, seg_len], mat_tag, rotation=[deg, 0, 0], pivot=[0, py, pz])
        else:
            px, py = math.cos(a) * radius, y_center + math.sin(a) * radius
            gb.add_cube(bone, [px - seg_len / 2, py - height / 2, -thickness / 2],
                        [seg_len, height, thickness], mat_tag, rotation=[0, 0, deg + 90], pivot=[px, py, 0])


# ---------------------------------------------------------------------------
# 1. DAWN SERAPH (Solariel — 6 articulated wings + 3 armillary rings + Sunlance)
# ---------------------------------------------------------------------------
def build_dawn_seraph():
    gb = GeoBuilder("geometry.dawn_seraph", 512, 512, 10, 8, 3)
    root = gb.add_bone("root", [0, 0, 0])
    body = gb.add_bone("body", [0, 34, 0], parent="root")
    gb.add_cube(body, [-6, 26, -4], [12, 16, 8], "gold_armor")
    gb.add_cube(body, [-4.5, 31, -4.6], [9, 6, 1.5], "solar_core")
    gb.add_cube(body, [-7, 22, -4.5], [14, 5, 9], "white_robe")
    # Armored skirt / flowing dawn tassets
    skirt = gb.add_bone("skirt", [0, 22, 0], parent="body")
    for sx in [-5, -1, 3]:
        gb.add_cube(skirt, [sx - 1.5, 6, -3.5], [3.2, 17, 7], "white_robe", rotation=[6, 0, (sx - 0) * 1.4], pivot=[sx, 22, 0])
        gb.add_cube(skirt, [sx - 1.2, 7, -4.0], [2.4, 3, 8], "gold_trim", rotation=[6, 0, sx * 1.4], pivot=[sx, 22, 0])

    # Crested serene seraph helm + radiant halo
    head = gb.add_bone("head", [0, 44, 0], parent="body")
    gb.add_cube(head, [-4.5, 44, -4.5], [9, 9, 9], "marble")
    gb.add_cube(head, [-4.8, 47.5, -5.0], [9.6, 2.5, 1.4], "solar_core")
    gb.add_cube(head, [-1.5, 52.5, -5.2], [3, 8, 2], "gold_trim", rotation=[-12, 0, 0], pivot=[0, 52.5, -4])
    gb.add_cube(head, [-6.5, 50, -1], [2, 9, 2], "gold_trim", rotation=[0, 0, -25], pivot=[-5.5, 50, 0])
    gb.add_cube(head, [4.5, 50, -1], [2, 9, 2], "gold_trim", rotation=[0, 0, 25], pivot=[5.5, 50, 0])

    # 3 orthogonal rotating armillary gimbal rings behind torso
    for idx, (rad, axis, mat) in enumerate([(18, "z", "gold_trim"), (22, "x", "gold_armor"), (25, "z", "solar_core")]):
        rb = gb.add_bone(f"ring_{idx}", [0, 38, 8], parent="body")
        add_ring_cubes(gb, rb, rad, 38, 16, 1.5, 1.3, mat, axis=axis)

    # 6 individually articulated feathered light-wings (3 per side)
    wing_specs = [
        ("wing_l1", -6, 40, 5, 1, -24, 18, 28),
        ("wing_r1", 6, 40, 5, -1, -24, -18, 28),
        ("wing_l2", -6, 35, 6, 1, 0, 28, 32),
        ("wing_r2", 6, 35, 6, -1, 0, -28, 32),
        ("wing_l3", -5, 29, 6, 1, 24, 34, 24),
        ("wing_r3", 5, 29, 6, -1, 24, -34, 24),
    ]
    for name, px, py, pz, side, rx, ry, span in wing_specs:
        wb = gb.add_bone(name, [px, py, pz], parent="body", rotation=[rx, ry, 0])
        for f in range(5):
            fl = span * (0.45 + 0.14 * f)
            off_x = px + side * (f * 3.8 + 2.0) * -1
            if side == 1:
                off_x = px - (f * 4.2 + 2.0)
            else:
                off_x = px + (f * 4.2)
            gb.add_cube(wb, [off_x, py - fl * 0.55, pz + 0.5], [3.6, fl * 0.9, 1.3],
                        "wing_light" if f >= 2 else "gold_trim",
                        rotation=[0, 0, -side * (16 + f * 9)], pivot=[off_x + 1.8, py, pz + 1.0])

    # Arms + gilded Sunlance
    arm_l = gb.add_bone("arm_l", [-8.5, 40, 0], parent="body")
    gb.add_cube(arm_l, [-12, 37, -3.5], [6, 6, 7], "gold_armor")
    gb.add_cube(arm_l, [-11.5, 25, -2.5], [4.5, 13, 5], "marble")

    arm_r = gb.add_bone("arm_r", [8.5, 40, 0], parent="body")
    gb.add_cube(arm_r, [6, 37, -3.5], [6, 6, 7], "gold_armor")
    gb.add_cube(arm_r, [7, 25, -2.5], [4.5, 13, 5], "marble")
    lance = gb.add_bone("sunlance", [9.2, 26, -2], parent="arm_r", rotation=[78, 0, 0])
    gb.add_cube(lance, [8.2, 2, -3.0], [2.0, 56, 2.0], "gold_trim")
    gb.add_cube(lance, [6.5, 50, -4.2], [5.4, 5, 4.4], "gold_armor")
    gb.add_cube(lance, [7.7, 55, -3.2], [3.0, 14, 2.4], "solar_core")

    palette = {
        "marble": (244, 238, 224),
        "white_robe": (232, 224, 206),
        "gold_armor": (224, 178, 72),
        "gold_trim": (248, 208, 102),
        "wing_light": (255, 238, 170),
        "solar_core": (255, 224, 96),
    }
    write_json(ASSETS / "geo" / "entity" / "dawn_seraph.geo.json", gb.build_json())
    shade_atlas(gb, palette, {"solar_core", "wing_light"},
                ASSETS / "textures" / "entity" / "dawn_seraph.png",
                ASSETS / "textures" / "entity" / "dawn_seraph_glowmask.png")

    anim = {
        "format_version": "1.8.0",
        "animations": {
            "idle": {
                "loop": True, "animation_length": 4.0,
                "bones": {
                    "body": {"position": {"0.0": [0, 0, 0], "2.0": [0, 4.5, 0], "4.0": [0, 0, 0]}},
                    "ring_0": {"rotation": {"0.0": [0, 0, 0], "4.0": [0, 0, 360]}},
                    "ring_1": {"rotation": {"0.0": [0, 0, 0], "4.0": [360, 0, 0]}},
                    "ring_2": {"rotation": {"0.0": [0, 0, 0], "4.0": [0, 0, -360]}},
                    "wing_l1": {"rotation": {"0.0": [-24, 18, 0], "2.0": [-24, 34, 8], "4.0": [-24, 18, 0]}},
                    "wing_r1": {"rotation": {"0.0": [-24, -18, 0], "2.0": [-24, -34, -8], "4.0": [-24, -18, 0]}},
                    "wing_l2": {"rotation": {"0.0": [0, 28, 0], "2.0": [0, 44, -6], "4.0": [0, 28, 0]}},
                    "wing_r2": {"rotation": {"0.0": [0, -28, 0], "2.0": [0, -44, 6], "4.0": [0, -28, 0]}},
                    "wing_l3": {"rotation": {"0.0": [24, 34, 0], "2.0": [24, 48, 5], "4.0": [24, 34, 0]}},
                    "wing_r3": {"rotation": {"0.0": [24, -34, 0], "2.0": [24, -48, -5], "4.0": [24, -34, 0]}},
                }
            },
            "sweep": {
                "animation_length": 0.75,
                "bones": {"arm_r": {"rotation": {"0.0": [0, 0, 0], "0.2": [-65, -45, 0], "0.45": [-40, 75, 0], "0.75": [0, 0, 0]}}}
            },
            "thrust": {
                "animation_length": 0.65,
                "bones": {
                    "body": {"rotation": {"0.0": [0, 0, 0], "0.2": [-10, 0, 0], "0.4": [18, 0, 0], "0.65": [0, 0, 0]}},
                    "arm_r": {"rotation": {"0.0": [0, 0, 0], "0.2": [-80, 0, 0], "0.4": [-10, 0, 0], "0.65": [0, 0, 0]}}
                }
            },
            "judgment": {
                "animation_length": 1.6,
                "bones": {
                    "body": {"position": {"0.0": [0, 0, 0], "0.6": [0, 12, 0], "1.6": [0, 0, 0]}},
                    "arm_l": {"rotation": {"0.0": [0, 0, 0], "0.5": [-140, 0, -25], "1.6": [0, 0, 0]}},
                    "arm_r": {"rotation": {"0.0": [0, 0, 0], "0.5": [-140, 0, 25], "1.6": [0, 0, 0]}},
                }
            },
            "stagger": {
                "loop": True, "animation_length": 1.2,
                "bones": {
                    "body": {"position": {"0.0": [0, -8, 0], "0.6": [0, -10, 0], "1.2": [0, -8, 0]},
                             "rotation": {"0.0": [16, 0, 0], "1.2": [16, 0, 0]}},
                }
            }
        }
    }
    write_json(ASSETS / "animations" / "entity" / "dawn_seraph.animation.json", anim)


# ---------------------------------------------------------------------------
# 2. SOLAR PYLON
# ---------------------------------------------------------------------------
def build_solar_pylon():
    gb = GeoBuilder("geometry.solar_pylon", 256, 256, 4, 4, 1.5)
    root = gb.add_bone("root", [0, 0, 0])
    core = gb.add_bone("core", [0, 18, 0], parent="root")
    gb.add_cube(core, [-4, 10, -4], [8, 16, 8], "gold", rotation=[0, 45, 0], pivot=[0, 18, 0])
    gb.add_cube(core, [-3, 14, -3], [6, 8, 6], "crystal")
    gb.add_cube(core, [-2.5, 26, -2.5], [5, 7, 5], "crystal")
    gb.add_cube(core, [-2.5, 3, -2.5], [5, 7, 5], "gold")
    r0 = gb.add_bone("ring0", [0, 18, 0], parent="root")
    add_ring_cubes(gb, r0, 9.5, 18, 8, 1.2, 1.2, "gold", axis="y")
    r1 = gb.add_bone("ring1", [0, 18, 0], parent="root")
    add_ring_cubes(gb, r1, 12.0, 18, 8, 1.0, 1.0, "crystal", axis="x")
    write_json(ASSETS / "geo" / "entity" / "solar_pylon.geo.json", gb.build_json())
    shade_atlas(gb, {"gold": (236, 188, 72), "crystal": (255, 232, 120)}, {"crystal"},
                ASSETS / "textures" / "entity" / "solar_pylon.png",
                ASSETS / "textures" / "entity" / "solar_pylon_glowmask.png")
    write_json(ASSETS / "animations" / "entity" / "solar_pylon.animation.json", {
        "format_version": "1.8.0",
        "animations": {
            "idle": {
                "loop": True, "animation_length": 3.0,
                "bones": {
                    "core": {"rotation": {"0.0": [0, 0, 0], "3.0": [0, 360, 0]},
                             "position": {"0.0": [0, 0, 0], "1.5": [0, 3, 0], "3.0": [0, 0, 0]}},
                    "ring0": {"rotation": {"0.0": [0, 0, 0], "3.0": [0, -360, 0]}},
                    "ring1": {"rotation": {"0.0": [0, 0, 0], "3.0": [360, 0, 0]}},
                }
            }
        }
    })


# ---------------------------------------------------------------------------
# 3. ELEMENTAL WISP (1 geo + 7 distinct elemental atlases)
# ---------------------------------------------------------------------------
def build_elemental_wisp():
    gb = GeoBuilder("geometry.elemental_wisp", 256, 256, 3, 3, 1.0)
    root = gb.add_bone("root", [0, 0, 0])
    core = gb.add_bone("core", [0, 8, 0], parent="root")
    gb.add_cube(core, [-3.5, 4.5, -3.5], [7, 7, 7], "crystal")
    gb.add_cube(core, [-2.5, 5.5, -2.5], [5, 5, 5], "core_glow", rotation=[0, 45, 0], pivot=[0, 8, 0])
    gb.add_cube(core, [-2.2, 11.5, -2.2], [4.4, 2.5, 4.4], "trim")
    gb.add_cube(core, [-2.2, 2.0, -2.2], [4.4, 2.5, 4.4], "trim")
    orbit = gb.add_bone("orbit", [0, 8, 0], parent="root")
    for i in range(4):
        a = i * math.pi / 2.0
        px, pz = math.cos(a) * 6.8, math.sin(a) * 6.8
        gb.add_cube(orbit, [px - 1.2, 6.2, pz - 1.2], [2.4, 3.8, 2.4], "shard",
                    rotation=[15, -math.degrees(a), 15], pivot=[px, 8, pz])
    write_json(ASSETS / "geo" / "entity" / "elemental_wisp.geo.json", gb.build_json())
    palettes = {
        "fire": {"crystal": (235, 92, 34), "core_glow": (255, 210, 72), "trim": (86, 42, 34), "shard": (255, 130, 42)},
        "water": {"crystal": (48, 138, 228), "core_glow": (128, 232, 255), "trim": (36, 74, 110), "shard": (72, 186, 255)},
        "ice": {"crystal": (132, 216, 245), "core_glow": (220, 250, 255), "trim": (96, 134, 168), "shard": (176, 236, 255)},
        "lightning": {"crystal": (146, 76, 230), "core_glow": (236, 200, 255), "trim": (58, 42, 86), "shard": (196, 126, 255)},
        "earth": {"crystal": (186, 138, 72), "core_glow": (245, 204, 108), "trim": (92, 72, 54), "shard": (212, 166, 86)},
        "nature": {"crystal": (64, 184, 88), "core_glow": (164, 248, 124), "trim": (68, 92, 56), "shard": (96, 224, 112)},
        "wind": {"crystal": (142, 226, 208), "core_glow": (228, 255, 246), "trim": (110, 146, 140), "shard": (178, 246, 228)},
    }
    for el, pal in palettes.items():
        shade_atlas(gb, pal, {"core_glow"},
                    ASSETS / "textures" / "entity" / f"elemental_wisp_{el}.png",
                    ASSETS / "textures" / "entity" / f"elemental_wisp_{el}_glowmask.png")
    write_json(ASSETS / "animations" / "entity" / "elemental_wisp.animation.json", {
        "format_version": "1.8.0",
        "animations": {
            "idle": {
                "loop": True, "animation_length": 2.4,
                "bones": {
                    "core": {"position": {"0.0": [0, 0, 0], "1.2": [0, 2.2, 0], "2.4": [0, 0, 0]},
                             "rotation": {"0.0": [0, 0, 0], "2.4": [0, 360, 0]}},
                    "orbit": {"rotation": {"0.0": [0, 0, 0], "2.4": [0, -360, 0]}}
                }
            },
            "cast": {
                "animation_length": 0.5,
                "bones": {
                    "orbit": {"scale": {"0.0": [1, 1, 1], "0.25": [1.5, 1.5, 1.5], "0.5": [1, 1, 1]}}
                }
            }
        }
    })


# ---------------------------------------------------------------------------
# 4. UMBRAL STALKER (horned shadow assassin, twin curved blades, tendrils)
# ---------------------------------------------------------------------------
def build_umbral_stalker():
    gb = GeoBuilder("geometry.umbral_stalker", 512, 512, 4, 4, 1.5)
    root = gb.add_bone("root", [0, 0, 0])
    body = gb.add_bone("body", [0, 18, 0], parent="root", rotation=[10, 0, 0])
    gb.add_cube(body, [-4.5, 14, -3], [9, 12, 6], "obsidian")
    gb.add_cube(body, [-5.5, 22, -4], [11, 5, 8], "cloak")
    gb.add_cube(body, [-2, 16, -3.5], [4, 7, 1.2], "visor")
    head = gb.add_bone("head", [0, 27, -1], parent="body")
    gb.add_cube(head, [-3.8, 27, -4.5], [7.6, 7.5, 7.5], "obsidian")
    gb.add_cube(head, [-3.4, 29.8, -5.0], [6.8, 1.6, 1.2], "visor")
    gb.add_cube(head, [-4.8, 33.5, -2.5], [1.8, 7.5, 2.2], "horn", rotation=[-18, 0, -20], pivot=[-3.9, 33.5, -1.5])
    gb.add_cube(head, [3.0, 33.5, -2.5], [1.8, 7.5, 2.2], "horn", rotation=[-18, 0, 20], pivot=[3.9, 33.5, -1.5])
    for side, name in [(-1, "arm_l"), (1, "arm_r")]:
        ab = gb.add_bone(name, [side * 5.8, 25, 0], parent="body")
        gb.add_cube(ab, [side * 5.8 - (1.8 if side < 0 else 1.8), 14, -2], [3.6, 12, 4], "obsidian")
        # Twin curved shadow-blades sweeping forward & slightly downward
        bx = side * 6.0 - 0.7
        gb.add_cube(ab, [bx, 11, -13], [1.4, 2.5, 13], "blade", rotation=[-12, 0, 0], pivot=[side * 6, 13, -1])
        gb.add_cube(ab, [bx, 9, -20], [1.2, 2.0, 9], "visor", rotation=[-24, 0, 0], pivot=[side * 6, 11, -12])
    # Flowing shadow tendrils
    for i, tx in enumerate([-3.5, 0.0, 3.5]):
        tb = gb.add_bone(f"tendril_{i}", [tx, 14, 3], parent="body")
        gb.add_cube(tb, [tx - 1.0, 1, 2.2], [2.0, 14, 1.8], "cloak", rotation=[18 + i * 3, 0, tx * 2], pivot=[tx, 14, 3])
    # Legs
    leg_l = gb.add_bone("leg_l", [-2.5, 14, 0], parent="root")
    gb.add_cube(leg_l, [-4.2, 0, -2.2], [3.4, 14, 4.4], "obsidian")
    leg_r = gb.add_bone("leg_r", [2.5, 14, 0], parent="root")
    gb.add_cube(leg_r, [0.8, 0, -2.2], [3.4, 14, 4.4], "obsidian")

    write_json(ASSETS / "geo" / "entity" / "umbral_stalker.geo.json", gb.build_json())
    shade_atlas(gb, {"obsidian": (30, 22, 44), "cloak": (54, 34, 78), "horn": (118, 86, 152),
                     "blade": (76, 44, 126), "visor": (196, 108, 255)},
                {"visor"},
                ASSETS / "textures" / "entity" / "umbral_stalker.png",
                ASSETS / "textures" / "entity" / "umbral_stalker_glowmask.png")
    write_json(ASSETS / "animations" / "entity" / "umbral_stalker.animation.json", {
        "format_version": "1.8.0",
        "animations": {
            "idle": {
                "loop": True, "animation_length": 2.4,
                "bones": {
                    "body": {"rotation": {"0.0": [10, 0, 0], "1.2": [14, 0, 0], "2.4": [10, 0, 0]}},
                    "tendril_0": {"rotation": {"0.0": [0, 0, 0], "1.2": [18, 0, -8], "2.4": [0, 0, 0]}},
                    "tendril_1": {"rotation": {"0.0": [12, 0, 0], "1.2": [-6, 0, 0], "2.4": [12, 0, 0]}},
                    "tendril_2": {"rotation": {"0.0": [0, 0, 0], "1.2": [18, 0, 8], "2.4": [0, 0, 0]}},
                }
            },
            "walk": {
                "loop": True, "animation_length": 0.9,
                "bones": {
                    "leg_l": {"rotation": {"0.0": [28, 0, 0], "0.45": [-28, 0, 0], "0.9": [28, 0, 0]}},
                    "leg_r": {"rotation": {"0.0": [-28, 0, 0], "0.45": [28, 0, 0], "0.9": [-28, 0, 0]}},
                    "arm_l": {"rotation": {"0.0": [-20, 0, 0], "0.45": [20, 0, 0], "0.9": [-20, 0, 0]}},
                    "arm_r": {"rotation": {"0.0": [20, 0, 0], "0.45": [-20, 0, 0], "0.9": [20, 0, 0]}},
                }
            },
            "slash": {
                "animation_length": 0.5,
                "bones": {
                    "arm_l": {"rotation": {"0.0": [0, 0, 0], "0.2": [-110, 30, 0], "0.35": [30, -25, 0], "0.5": [0, 0, 0]}},
                    "arm_r": {"rotation": {"0.0": [0, 0, 0], "0.2": [-110, -30, 0], "0.35": [30, 25, 0], "0.5": [0, 0, 0]}},
                }
            }
        }
    })


# ---------------------------------------------------------------------------
# 5. SOLAR SENTINEL (gilded marble knight, tower shield, sun halberd)
# ---------------------------------------------------------------------------
def build_solar_sentinel():
    gb = GeoBuilder("geometry.solar_sentinel", 512, 512, 5, 5, 1.8)
    root = gb.add_bone("root", [0, 0, 0])
    body = gb.add_bone("body", [0, 20, 0], parent="root")
    gb.add_cube(body, [-6.5, 16, -4.5], [13, 15, 9], "marble")
    gb.add_cube(body, [-7.2, 26, -5.0], [14.4, 5, 10], "gold")
    gb.add_cube(body, [-3.0, 20, -5.1], [6.0, 5.5, 1.2], "core")
    head = gb.add_bone("head", [0, 31, 0], parent="body")
    gb.add_cube(head, [-4, 31, -4], [8, 8, 8], "gold")
    gb.add_cube(head, [-3.5, 34, -4.4], [7, 1.8, 1.0], "core")
    gb.add_cube(head, [-1, 39, -3], [2, 6, 7], "gold")
    # Pauldrons + arms
    arm_l = gb.add_bone("arm_l", [-9, 28, 0], parent="body")
    gb.add_cube(arm_l, [-12.5, 25, -4], [6.5, 6.5, 8], "gold")
    gb.add_cube(arm_l, [-11.5, 13, -2.5], [4.5, 13, 5], "marble")
    # Radiant tower shield
    shield = gb.add_bone("shield", [-12, 18, -5], parent="arm_l")
    gb.add_cube(shield, [-17, 7, -7.5], [10, 22, 2.2], "marble")
    gb.add_cube(shield, [-17.5, 6.5, -8.2], [11, 2, 3.0], "gold")
    gb.add_cube(shield, [-17.5, 27.5, -8.2], [11, 2, 3.0], "gold")
    gb.add_cube(shield, [-14, 15, -8.3], [4, 6, 1.2], "core")
    # Right arm + Sun Halberd
    arm_r = gb.add_bone("arm_r", [9, 28, 0], parent="body")
    gb.add_cube(arm_r, [6, 25, -4], [6.5, 6.5, 8], "gold")
    gb.add_cube(arm_r, [7, 13, -2.5], [4.5, 13, 5], "marble")
    gb.add_cube(arm_r, [8.3, 0, -2.0], [1.8, 42, 1.8], "gold")
    gb.add_cube(arm_r, [6.5, 32, -8.0], [2.4, 9, 8.5], "core")
    # Greaves
    for sx, nm in [(-3.8, "leg_l"), (3.8, "leg_r")]:
        lb = gb.add_bone(nm, [sx, 16, 0], parent="root")
        gb.add_cube(lb, [sx - 2.6, 0, -2.8], [5.2, 16, 5.6], "marble")
        gb.add_cube(lb, [sx - 3.0, 12, -3.2], [6.0, 3.5, 6.4], "gold")

    write_json(ASSETS / "geo" / "entity" / "solar_sentinel.geo.json", gb.build_json())
    shade_atlas(gb, {"marble": (236, 228, 212), "gold": (222, 174, 64), "core": (255, 224, 102)},
                {"core"},
                ASSETS / "textures" / "entity" / "solar_sentinel.png",
                ASSETS / "textures" / "entity" / "solar_sentinel_glowmask.png")
    write_json(ASSETS / "animations" / "entity" / "solar_sentinel.animation.json", {
        "format_version": "1.8.0",
        "animations": {
            "idle": {"loop": True, "animation_length": 2.4,
                     "bones": {"body": {"position": {"0.0": [0, 0, 0], "1.2": [0, 1.0, 0], "2.4": [0, 0, 0]}}}},
            "guard": {"loop": True, "animation_length": 2.0,
                      "bones": {"arm_l": {"rotation": {"0.0": [-32, 34, 0], "2.0": [-32, 34, 0]}}}},
            "sweep": {"animation_length": 0.65,
                      "bones": {"arm_r": {"rotation": {"0.0": [0, 0, 0], "0.22": [-75, -35, 0], "0.42": [-15, 65, 0], "0.65": [0, 0, 0]}}}}
        }
    })


# ---------------------------------------------------------------------------
# 6. ASTRAL ACOLYTE (levitating priest + prayer ring + focus staff)
# ---------------------------------------------------------------------------
def build_astral_acolyte():
    gb = GeoBuilder("geometry.astral_acolyte", 256, 256, 4, 4, 1.5)
    root = gb.add_bone("root", [0, 0, 0])
    body = gb.add_bone("body", [0, 18, 0], parent="root")
    gb.add_cube(body, [-4.5, 4, -3.5], [9, 20, 7], "robe")
    gb.add_cube(body, [-5.0, 2, -4.0], [10, 3, 8], "gold")
    gb.add_cube(body, [-1.5, 10, -4.0], [3, 12, 1.2], "gold")
    head = gb.add_bone("head", [0, 24, 0], parent="body")
    gb.add_cube(head, [-3.8, 24, -3.8], [7.6, 8, 7.6], "hood")
    gb.add_cube(head, [-2.5, 26.5, -4.2], [5, 2.5, 1.0], "glow")
    gb.add_cube(head, [-2.8, 32, -2.8], [5.6, 5, 5.6], "gold")
    ring = gb.add_bone("prayer_ring", [0, 28, 4], parent="body")
    add_ring_cubes(gb, ring, 8.5, 28, 12, 1.0, 1.0, "gold", axis="z")
    staff = gb.add_bone("staff", [7, 16, -2], parent="body")
    gb.add_cube(staff, [6.2, 2, -2.8], [1.6, 28, 1.6], "gold")
    gb.add_cube(staff, [5.0, 30, -4.0], [4.0, 4.0, 4.0], "glow", rotation=[0, 45, 0], pivot=[7, 32, -2])

    write_json(ASSETS / "geo" / "entity" / "astral_acolyte.geo.json", gb.build_json())
    shade_atlas(gb, {"robe": (236, 224, 202), "hood": (244, 236, 218), "gold": (228, 180, 68), "glow": (255, 232, 118)},
                {"glow"},
                ASSETS / "textures" / "entity" / "astral_acolyte.png",
                ASSETS / "textures" / "entity" / "astral_acolyte_glowmask.png")
    write_json(ASSETS / "animations" / "entity" / "astral_acolyte.animation.json", {
        "format_version": "1.8.0",
        "animations": {
            "idle": {"loop": True, "animation_length": 3.0,
                     "bones": {"body": {"position": {"0.0": [0, 0, 0], "1.5": [0, 2.5, 0], "3.0": [0, 0, 0]}},
                               "prayer_ring": {"rotation": {"0.0": [0, 0, 0], "3.0": [0, 0, 360]}}}},
            "chant": {"loop": True, "animation_length": 1.2,
                      "bones": {"body": {"position": {"0.0": [0, 3, 0], "0.6": [0, 5, 0], "1.2": [0, 3, 0]}},
                                "prayer_ring": {"rotation": {"0.0": [0, 0, 0], "1.2": [0, 0, 720]}},
                                "staff": {"position": {"0.0": [0, 0, 0], "0.6": [0, 4, 0], "1.2": [0, 0, 0]}}}}
        }
    })


# ---------------------------------------------------------------------------
# 7. EQUINOX STAFF-SCYTHE (transforming Solar Staff <-> Lunar Scythe)
# ---------------------------------------------------------------------------
def build_equinox_staff_scythe():
    gb = GeoBuilder("geometry.equinox_staff_scythe", 512, 512, 3, 4, 1.0)
    root = gb.add_bone("root", [0, 0, 0])
    # Sculpted staff shaft
    gb.add_cube(root, [-0.9, -12, -0.9], [1.8, 36, 1.8], "obsidian")
    gb.add_cube(root, [-1.3, 6, -1.3], [2.6, 2.4, 2.6], "gold")
    gb.add_cube(root, [-1.3, 21, -1.3], [2.6, 2.8, 2.6], "gold")
    gb.add_cube(root, [-1.4, -14, -1.4], [2.8, 3.0, 2.8], "gold")
    # Solar sun-orb & crescent finial (Staff mode hero)
    orb = gb.add_bone("solar_orb", [0, 27, 0], parent="root")
    gb.add_cube(orb, [-2.2, 24.8, -2.2], [4.4, 4.4, 4.4], "sun_glow", rotation=[0, 45, 0], pivot=[0, 27, 0])
    add_ring_cubes(gb, orb, 4.4, 27, 12, 0.9, 0.9, "gold", axis="z")
    # Folding razor crescent scythe blade using nested bones so segments never detach
    blade = gb.add_bone("scythe_blade", [0, 24, 0], parent="root", rotation=[0, 0, 0])
    gb.add_cube(blade, [-0.7, 23.8, -0.45], [1.4, 8.2, 0.9], "violet_blade")
    blade_mid = gb.add_bone("scythe_mid", [0, 31.6, 0], parent="scythe_blade", rotation=[0, 0, -28])
    gb.add_cube(blade_mid, [-0.55, 31.2, -0.38], [1.1, 7.0, 0.76], "silver_edge")
    blade_tip = gb.add_bone("scythe_tip", [0, 37.8, 0], parent="scythe_mid", rotation=[0, 0, -30])
    gb.add_cube(blade_tip, [-0.38, 37.4, -0.28], [0.76, 6.0, 0.56], "lunar_glow")

    write_json(ASSETS / "geo" / "item" / "equinox_staff_scythe.geo.json", gb.build_json())
    shade_atlas(gb, {"obsidian": (34, 28, 48), "gold": (236, 188, 72), "sun_glow": (255, 226, 108),
                     "violet_blade": (118, 62, 186), "silver_edge": (212, 224, 244), "lunar_glow": (196, 114, 255)},
                {"sun_glow", "lunar_glow"},
                ASSETS / "textures" / "entity" / "equinox_staff_scythe.png",
                ASSETS / "textures" / "entity" / "equinox_staff_scythe_glowmask.png")
    write_json(ASSETS / "animations" / "item" / "equinox_staff_scythe.animation.json", {
        "format_version": "1.8.0",
        "animations": {
            "idle_staff": {
                "loop": True, "animation_length": 2.4,
                "bones": {
                    "solar_orb": {"rotation": {"0.0": [0, 0, 0], "2.4": [0, 360, 0]}, "scale": [1, 1, 1]},
                    "scythe_blade": {"rotation": [0, 0, 0], "scale": [0.05, 0.05, 0.05]},
                }
            },
            "idle_scythe": {
                "loop": True, "animation_length": 2.4,
                "bones": {
                    "solar_orb": {"rotation": {"0.0": [0, 0, 0], "2.4": [0, -360, 0]}, "scale": [0.7, 0.7, 0.7]},
                    "scythe_blade": {"rotation": [0, 0, -82], "scale": [1.15, 1.15, 1.0]},
                }
            },
            "transform_to_scythe": {
                "animation_length": 0.45,
                "bones": {
                    "solar_orb": {"scale": {"0.0": [1, 1, 1], "0.45": [0.7, 0.7, 0.7]}},
                    "scythe_blade": {"rotation": {"0.0": [0, 0, 0], "0.45": [0, 0, -82]},
                                     "scale": {"0.0": [0.05, 0.05, 0.05], "0.45": [1.15, 1.15, 1.0]}}
                }
            },
            "transform_to_staff": {
                "animation_length": 0.45,
                "bones": {
                    "solar_orb": {"scale": {"0.0": [0.7, 0.7, 0.7], "0.45": [1, 1, 1]}},
                    "scythe_blade": {"rotation": {"0.0": [0, 0, -82], "0.45": [0, 0, 0]},
                                     "scale": {"0.0": [1.15, 1.15, 1.0], "0.45": [0.05, 0.05, 0.05]}}
                }
            },
            "cast_pulse": {
                "animation_length": 0.35,
                "bones": {"solar_orb": {"scale": {"0.0": [1, 1, 1], "0.18": [1.35, 1.35, 1.35], "0.35": [1, 1, 1]}}}
            }
        }
    })


# ---------------------------------------------------------------------------
# 8. EQUINOX FORGE 3D BLOCK MODEL & TEXTURES
# ---------------------------------------------------------------------------
def build_equinox_forge_block():
    tex_dir = ASSETS / "textures" / "block"
    tex_dir.mkdir(parents=True, exist_ok=True)
    # Top rune face (32x32 Solar/Lunar inlaid dial)
    top = Image.new("RGBA", (32, 32), (28, 22, 38, 255))
    d = ImageDraw.Draw(top)
    d.rectangle([0, 0, 31, 31], outline=(218, 174, 72, 255), width=2)
    d.ellipse([4, 4, 27, 27], outline=(245, 206, 102, 255), width=1)
    d.pieslice([7, 7, 24, 24], 90, 270, fill=(250, 214, 102, 255))
    d.pieslice([7, 7, 24, 24], 270, 90, fill=(142, 74, 224, 255))
    d.ellipse([12, 12, 19, 19], fill=(22, 16, 30, 255))
    top.save(tex_dir / "equinox_forge_top.png")

    side = Image.new("RGBA", (32, 32), (34, 28, 46, 255))
    ds = ImageDraw.Draw(side)
    ds.rectangle([0, 0, 31, 3], fill=(228, 184, 76, 255))
    ds.rectangle([0, 28, 31, 31], fill=(192, 148, 56, 255))
    ds.rectangle([13, 6, 18, 25], fill=(242, 232, 214, 255))
    ds.rectangle([15, 8, 16, 23], fill=(182, 108, 255, 255))
    side.save(tex_dir / "equinox_forge_side.png")

    gold = Image.new("RGBA", (16, 16), (228, 180, 72, 255))
    dg = ImageDraw.Draw(gold)
    dg.rectangle([0, 0, 15, 15], outline=(252, 224, 128, 255), width=1)
    gold.save(tex_dir / "equinox_forge_gold.png")

    model = {
        "credit": "Duality v4.0 Equinox Forge Pedestal",
        "textures": {
            "top": "duality:block/equinox_forge_top",
            "side": "duality:block/equinox_forge_side",
            "gold": "duality:block/equinox_forge_gold",
            "particle": "duality:block/equinox_forge_top",
        },
        "elements": [
            {"from": [1, 0, 1], "to": [15, 3, 15],
             "faces": {"north": {"texture": "#side"}, "south": {"texture": "#side"}, "east": {"texture": "#side"},
                       "west": {"texture": "#side"}, "up": {"texture": "#gold"}, "down": {"texture": "#side"}}},
            {"from": [3, 3, 3], "to": [13, 12, 13],
             "faces": {"north": {"texture": "#side"}, "south": {"texture": "#side"}, "east": {"texture": "#side"},
                       "west": {"texture": "#side"}}},
            {"from": [0.5, 12, 0.5], "to": [15.5, 15.5, 15.5],
             "faces": {"north": {"texture": "#side"}, "south": {"texture": "#side"}, "east": {"texture": "#side"},
                       "west": {"texture": "#side"}, "up": {"texture": "#top"}, "down": {"texture": "#gold"}}},
            {"from": [2, 15.5, 2], "to": [14, 16.8, 14],
             "faces": {"north": {"texture": "#gold"}, "south": {"texture": "#gold"}, "east": {"texture": "#gold"},
                       "west": {"texture": "#gold"}, "up": {"texture": "#top"}}},
        ],
    }
    write_json(ASSETS / "models" / "block" / "equinox_forge.json", model)


# ---------------------------------------------------------------------------
# 9. HD 32x32 ITEM ICONS
# ---------------------------------------------------------------------------
def build_item_icons():
    out = ASSETS / "textures" / "item"
    out.mkdir(parents=True, exist_ok=True)
    el_colors = {
        "fire": ((255, 120, 40), (255, 224, 96)),
        "water": ((52, 156, 245), (144, 232, 255)),
        "ice": ((142, 222, 248), (235, 252, 255)),
        "lightning": ((166, 86, 244), (242, 206, 255)),
        "earth": ((188, 138, 68), (240, 200, 118)),
        "nature": ((72, 194, 88), (180, 252, 132)),
        "wind": ((134, 224, 204), (232, 255, 246)),
        "light": ((248, 206, 78), (255, 248, 196)),
        "darkness": ((112, 54, 196), (206, 142, 255)),
    }
    for el, (c1, c2) in el_colors.items():
        # Elemental Oil bottle
        im = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
        d = ImageDraw.Draw(im)
        d.rectangle([12, 4, 19, 8], fill=(164, 122, 74, 255), outline=(64, 42, 24, 255))
        d.rectangle([11, 8, 20, 11], fill=(210, 224, 240, 255), outline=(64, 72, 92, 255))
        d.ellipse([6, 11, 25, 29], fill=(216, 230, 242, 220), outline=(58, 64, 84, 255))
        d.ellipse([8, 15, 23, 27], fill=(*c1, 255))
        d.ellipse([11, 17, 17, 22], fill=(*c2, 255))
        im.save(out / f"{el}_oil.png")

        # Elemental Runestone tablet
        im = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
        d = ImageDraw.Draw(im)
        d.polygon([(16, 2), (27, 10), (24, 28), (8, 28), (5, 10)], fill=(44, 40, 56, 255), outline=(218, 184, 96, 255))
        d.polygon([(16, 6), (23, 12), (20, 24), (12, 24), (9, 12)], fill=(*c1, 255))
        d.ellipse([12, 11, 20, 19], fill=(*c2, 255))
        im.save(out / f"{el}_runestone.png")

    # Purifying Whetstone
    im = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.polygon([(4, 20), (20, 6), (28, 12), (12, 26)], fill=(224, 238, 248, 255), outline=(88, 118, 146, 255))
    d.line([(8, 20), (22, 9)], fill=(255, 255, 255, 255), width=2)
    im.save(out / "purifying_whetstone.png")

    # Solariel Feather
    im = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.polygon([(6, 26), (10, 14), (24, 4), (26, 8), (18, 22)], fill=(255, 232, 148, 255), outline=(186, 128, 32, 255))
    d.line([(6, 26), (24, 6)], fill=(255, 252, 228, 255), width=2)
    im.save(out / "solariel_feather.png")

    # Gilded Armillary Core
    im = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.ellipse([4, 4, 27, 27], outline=(238, 192, 72, 255), width=2)
    d.ellipse([9, 3, 22, 28], outline=(252, 218, 108, 255), width=1)
    d.ellipse([11, 11, 20, 20], fill=(255, 240, 152, 255), outline=(184, 126, 28, 255))
    im.save(out / "gilded_armillary_core.png")

    # Equinox Heart (True Eclipse Gold + Violet)
    im = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.ellipse([4, 4, 27, 27], outline=(228, 184, 72, 255), width=2)
    d.pieslice([6, 6, 25, 25], 90, 270, fill=(255, 214, 88, 255))
    d.pieslice([6, 6, 25, 25], 270, 90, fill=(142, 68, 228, 255))
    d.ellipse([12, 12, 19, 19], fill=(18, 12, 26, 255))
    im.save(out / "equinox_heart.png")

    # Arbiter Halo Relic
    im = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.ellipse([4, 8, 27, 23], outline=(255, 222, 92, 255), width=3)
    d.polygon([(16, 2), (19, 9), (16, 12), (13, 9)], fill=(255, 248, 200, 255))
    im.save(out / "arbiter_halo_relic.png")

    # Dawn Seraph Trophy
    im = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.polygon([(16, 3), (22, 15), (16, 28), (10, 15)], fill=(246, 212, 102, 255), outline=(146, 98, 24, 255))
    d.ellipse([13, 12, 19, 18], fill=(255, 252, 220, 255))
    im.save(out / "dawn_seraph_trophy.png")


if __name__ == "__main__":
    print("Building Duality v4.0.0 procedural GeckoLib 3D models & textures...")
    build_dawn_seraph()
    build_solar_pylon()
    build_elemental_wisp()
    build_umbral_stalker()
    build_solar_sentinel()
    build_astral_acolyte()
    build_equinox_staff_scythe()
    build_equinox_forge_block()
    build_item_icons()
    print("ALL v4.0.0 models, animations, atlases, glowmasks, and icons generated.")
