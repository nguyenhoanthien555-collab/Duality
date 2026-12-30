"""Headless multi-angle 3D wireframe/shaded audit renderer for all v4.0.0 GeckoLib models
plus a crisp 32x32 HD item icon contact sheet. Zero Blender, zero OS focus stolen.
"""
import json
import math
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "src" / "main" / "resources" / "assets" / "duality"
OUT_DIR = Path(r"C:\Users\Hoan Thien\.gemini\antigravity-cli\brain\71d8aeb9-ad5c-4c75-b880-8ef4465b1632\screenshots")
OUT_DIR.mkdir(parents=True, exist_ok=True)


def rot_xyz(p, r_deg, pivot):
    x, y, z = p[0] - pivot[0], p[1] - pivot[1], p[2] - pivot[2]
    rx, ry, rz = [math.radians(a) for a in r_deg]
    # X
    y, z = y * math.cos(rx) - z * math.sin(rx), y * math.sin(rx) + z * math.cos(rx)
    # Y
    x, z = x * math.cos(ry) + z * math.sin(ry), -x * math.sin(ry) + z * math.cos(ry)
    # Z
    x, y = x * math.cos(rz) - y * math.sin(rz), x * math.sin(rz) + y * math.cos(rz)
    return (x + pivot[0], y + pivot[1], z + pivot[2])


def cube_faces_with_colors(geo_path: Path, tex_path: Path):
    geo = json.loads(geo_path.read_text(encoding="utf-8"))
    img = Image.open(tex_path).convert("RGBA")
    px = img.load()
    iw, ih = img.size
    bones = geo["minecraft:geometry"][0]["bones"]
    bmap = {b["name"]: b for b in bones}

    def bone_chain(b):
        chain = []
        cur = b
        while cur:
            chain.append(cur)
            cur = bmap.get(cur.get("parent"))
        return list(reversed(chain))

    quads = []
    for b in bones:
        chain = bone_chain(b)
        for c in b.get("cubes", []):
            ox, oy, oz = c["origin"]
            sx, sy, sz = c["size"]
            u, v = c["uv"]
            cu = max(0, min(iw - 1, u + 2))
            cv = max(0, min(ih - 1, v + 2))
            col = px[cu, cv][:3]
            verts = [
                (ox, oy, oz), (ox + sx, oy, oz), (ox + sx, oy + sy, oz), (ox, oy + sy, oz),
                (ox, oy, oz + sz), (ox + sx, oy, oz + sz), (ox + sx, oy + sy, oz + sz), (ox, oy + sy, oz + sz),
            ]
            if "rotation" in c:
                piv = c.get("pivot", [ox + sx / 2, oy + sy / 2, oz + sz / 2])
                verts = [rot_xyz(pt, c["rotation"], piv) for pt in verts]
            for ancestor in reversed(chain):
                if "rotation" in ancestor:
                    verts = [rot_xyz(pt, ancestor["rotation"], ancestor["pivot"]) for pt in verts]
            face_idx = [
                (0, 1, 2, 3), (5, 4, 7, 6), (4, 0, 3, 7),
                (1, 5, 6, 2), (3, 2, 6, 7), (4, 5, 1, 0),
            ]
            for fi in face_idx:
                quads.append(([verts[i] for i in fi], col))
    return quads


def render_view(quads, yaw_deg, pitch_deg, size=340, title=""):
    im = Image.new("RGBA", (size, size), (18, 20, 30, 255))
    d = ImageDraw.Draw(im)
    if not quads:
        return im
    pts = [p for q, _ in quads for p in q]
    minx, maxx = min(p[0] for p in pts), max(p[0] for p in pts)
    miny, maxy = min(p[1] for p in pts), max(p[1] for p in pts)
    minz, maxz = min(p[2] for p in pts), max(p[2] for p in pts)
    cx, cy, cz = (minx + maxx) / 2, (miny + maxy) / 2, (minz + maxz) / 2
    span = max(maxx - minx, maxy - miny, maxz - minz, 1.0)
    scale = (size * 0.72) / span

    def proj(p):
        q = rot_xyz(p, [pitch_deg, yaw_deg, 0], (cx, cy, cz))
        return (size / 2 + (q[0] - cx) * scale, size / 2 - (q[1] - cy) * scale, q[2])

    projected = []
    for fv, col in quads:
        pv = [proj(p) for p in fv]
        avg_z = sum(p[2] for p in pv) / 4.0
        # Simple directional shading from face normal in screen space
        ux, uy = pv[1][0] - pv[0][0], pv[1][1] - pv[0][1]
        vx, vy = pv[2][0] - pv[0][0], pv[2][1] - pv[0][1]
        shade = 0.72 + 0.35 * (1.0 if (ux * vy - uy * vx) >= 0 else 0.4)
        scol = tuple(max(0, min(255, int(c * shade))) for c in col)
        projected.append((avg_z, [(p[0], p[1]) for p in pv], scol))
    projected.sort(key=lambda t: t[0])
    for _, poly, scol in projected:
        d.polygon(poly, fill=(*scol, 255), outline=(max(0, scol[0] - 32), max(0, scol[1] - 32), max(0, scol[2] - 32), 255))
    d.text((8, 6), title, fill=(240, 234, 212, 255))
    return im


def audit_models():
    specs = [
        ("dawn_seraph", ASSETS / "geo/entity/dawn_seraph.geo.json", ASSETS / "textures/entity/dawn_seraph.png"),
        ("solar_pylon", ASSETS / "geo/entity/solar_pylon.geo.json", ASSETS / "textures/entity/solar_pylon.png"),
        ("elemental_wisp", ASSETS / "geo/entity/elemental_wisp.geo.json", ASSETS / "textures/entity/elemental_wisp_fire.png"),
        ("umbral_stalker", ASSETS / "geo/entity/umbral_stalker.geo.json", ASSETS / "textures/entity/umbral_stalker.png"),
        ("solar_sentinel", ASSETS / "geo/entity/solar_sentinel.geo.json", ASSETS / "textures/entity/solar_sentinel.png"),
        ("astral_acolyte", ASSETS / "geo/entity/astral_acolyte.geo.json", ASSETS / "textures/entity/astral_acolyte.png"),
        ("equinox_staff_scythe", ASSETS / "geo/item/equinox_staff_scythe.geo.json", ASSETS / "textures/entity/equinox_staff_scythe.png"),
    ]
    sheet = Image.new("RGBA", (1360, len(specs) * 260), (14, 16, 24, 255))
    for row, (name, gp, tp) in enumerate(specs):
        quads = cube_faces_with_colors(gp, tp)
        views = [("FRONT", 180, -6), ("3/4", 145, -14), ("SIDE", 90, -6), ("BACK", 0, -10)]
        for col_i, (label, yaw, pitch) in enumerate(views):
            tile = render_view(quads, yaw, pitch, size=260, title=f"{name} [{label}]")
            sheet.paste(tile, (col_i * 340 + 40, row * 260))
    out_models = OUT_DIR / "v40_models_3d_audit.png"
    sheet.save(out_models)
    print(f"Saved {out_models}")

    # Item icon contact sheet
    icons = sorted((ASSETS / "textures/item").glob("*.png"))
    v4_names = {
        "purifying_whetstone", "solariel_feather", "gilded_armillary_core",
        "equinox_heart", "arbiter_halo_relic", "dawn_seraph_trophy",
    }
    for el in ["fire", "water", "ice", "lightning", "earth", "nature", "wind", "light", "darkness"]:
        v4_names.add(f"{el}_oil")
        v4_names.add(f"{el}_runestone")
    chosen = [p for p in icons if p.stem in v4_names]
    cols = 6
    rows = max(1, math.ceil(len(chosen) / cols))
    cs = Image.new("RGBA", (cols * 110, rows * 110), (22, 22, 32, 255))
    cd = ImageDraw.Draw(cs)
    for idx, p in enumerate(chosen):
        im = Image.open(p).convert("RGBA").resize((64, 64), Image.NEAREST)
        rx = (idx % cols) * 110 + 23
        ry = (idx // cols) * 110 + 12
        cs.paste(im, (rx, ry), im)
        cd.text((rx - 14, ry + 70), p.stem[:14], fill=(224, 220, 210, 255))
    out_icons = OUT_DIR / "v40_items_contact_sheet.png"
    cs.save(out_icons)
    print(f"Saved {out_icons}")


if __name__ == "__main__":
    audit_models()
