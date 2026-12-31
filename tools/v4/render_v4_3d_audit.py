"""Headless multi-angle software shaded audit renderer for all 7 duality_v4 sculpted poly_mesh models.
Reads real UV-mapped triangles, applies directional Phong-like face lighting, and renders
equinox_staff_scythe in BOTH Staff and Scythe poses. Zero Blender, zero OS focus stolen.
"""
import json
import math
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[2]
ASSETS_V4 = ROOT / "src/main/resources/assets/duality_v4"
ASSETS = ROOT / "src/main/resources/assets/duality"
OUT_DIR = Path(r"C:\Users\Hoan Thien\.gemini\antigravity-cli\brain\71d8aeb9-ad5c-4c75-b880-8ef4465b1632\screenshots")
OUT_DIR.mkdir(parents=True, exist_ok=True)


def rot_xyz(p, r_deg, pivot):
    x, y, z = p[0] - pivot[0], p[1] - pivot[1], p[2] - pivot[2]
    rx, ry, rz = [math.radians(a) for a in r_deg]
    if rx:
        y, z = y * math.cos(rx) - z * math.sin(rx), y * math.sin(rx) + z * math.cos(rx)
    if ry:
        x, z = x * math.cos(ry) + z * math.sin(ry), -x * math.sin(ry) + z * math.cos(ry)
    if rz:
        x, y = x * math.cos(rz) - y * math.sin(rz), x * math.sin(rz) + y * math.cos(rz)
    return (x + pivot[0], y + pivot[1], z + pivot[2])


def load_poly_tris(geo_path: Path, tex_path: Path, bone_xform=None):
    bone_xform = bone_xform or {}
    geo = json.loads(geo_path.read_text(encoding="utf-8"))
    img = Image.open(tex_path).convert("RGBA")
    px = img.load()
    iw, ih = img.size
    bones = geo["minecraft:geometry"][0]["bones"]
    tris = []
    for b in bones:
        pm = b.get("poly_mesh")
        if not pm:
            continue
        pos = pm["positions"]
        uvs = pm["uvs"]
        polys = pm["polys"]
        bname = b["name"]
        xf = bone_xform.get(bname)
        if xf and xf.get("hide"):
            continue
        piv = b.get("pivot", [0, 0, 0])
        for poly in polys:
            pts = []
            u_sum = v_sum = 0.0
            for pi, ni, ui in poly:
                p = (pos[3 * pi], pos[3 * pi + 1], pos[3 * pi + 2])
                if xf:
                    sc = xf.get("scale", (1, 1, 1))
                    p = (piv[0] + (p[0] - piv[0]) * sc[0],
                         piv[1] + (p[1] - piv[1]) * sc[1],
                         piv[2] + (p[2] - piv[2]) * sc[2])
                    if "rot" in xf:
                        p = rot_xyz(p, xf["rot"], piv)
                pts.append(p)
                u_sum += uvs[2 * ui]
                v_sum += uvs[2 * ui + 1]
            cu = max(0, min(iw - 1, int(u_sum / 3.0)))
            cv = max(0, min(ih - 1, int(v_sum / 3.0)))
            col = px[cu, cv][:3]
            tris.append((pts, col))
    return tris


def render_view(tris, yaw_deg, pitch_deg, size=310, title=""):
    im = Image.new("RGBA", (size, size), (16, 18, 28, 255))
    d = ImageDraw.Draw(im)
    if not tris:
        return im
    pts = [p for t, _ in tris for p in t]
    minx, maxx = min(p[0] for p in pts), max(p[0] for p in pts)
    miny, maxy = min(p[1] for p in pts), max(p[1] for p in pts)
    minz, maxz = min(p[2] for p in pts), max(p[2] for p in pts)
    cx, cy, cz = (minx + maxx) / 2, (miny + maxy) / 2, (minz + maxz) / 2
    span = max(maxx - minx, maxy - miny, maxz - minz, 1.0)
    scale = (size * 0.78) / span

    def proj(p):
        q = rot_xyz(p, [pitch_deg, yaw_deg, 0], (cx, cy, cz))
        return (size / 2 + (q[0] - cx) * scale, size / 2 - (q[1] - cy) * scale, q[2])

    projected = []
    # Light from upper-front-left
    lx, ly, lz = 0.42, -0.62, -0.66
    for tv, col in tris:
        pv = [proj(p) for p in tv]
        avg_z = (pv[0][2] + pv[1][2] + pv[2][2]) / 3.0
        ax, ay, az = pv[1][0] - pv[0][0], pv[1][1] - pv[0][1], pv[1][2] - pv[0][2]
        bx, by, bz = pv[2][0] - pv[0][0], pv[2][1] - pv[0][1], pv[2][2] - pv[0][2]
        nx, ny, nz = ay * bz - az * by, az * bx - ax * bz, ax * by - ay * bx
        nl = math.sqrt(nx * nx + ny * ny + nz * nz) + 1e-8
        nx, ny, nz = nx / nl, ny / nl, nz / nl
        ndotl = abs(nx * lx + ny * ly + nz * lz)
        shade = 0.48 + 0.62 * ndotl
        scol = tuple(max(0, min(255, int(c * shade))) for c in col)
        projected.append((avg_z, [(p[0], p[1]) for p in pv], scol))
    # Sort back-to-front (+z far, -z near after rotation -> draw largest z first)
    projected.sort(key=lambda t: t[0], reverse=True)
    for _, poly, scol in projected:
        d.polygon(poly, fill=(*scol, 255))
    d.text((8, 6), title, fill=(242, 234, 210, 255))
    return im


def audit_models():
    specs = [
        ("dawn_seraph", ASSETS_V4 / "geo/entity/dawn_seraph.geo.json", ASSETS / "textures/entity/dawn_seraph.png", {}),
        ("solar_pylon", ASSETS_V4 / "geo/entity/solar_pylon.geo.json", ASSETS / "textures/entity/solar_pylon.png", {}),
        ("elemental_wisp", ASSETS_V4 / "geo/entity/elemental_wisp.geo.json", ASSETS / "textures/entity/elemental_wisp_fire.png", {}),
        ("umbral_stalker", ASSETS_V4 / "geo/entity/umbral_stalker.geo.json", ASSETS / "textures/entity/umbral_stalker.png", {}),
        ("solar_sentinel", ASSETS_V4 / "geo/entity/solar_sentinel.geo.json", ASSETS / "textures/entity/solar_sentinel.png", {}),
        ("astral_acolyte", ASSETS_V4 / "geo/entity/astral_acolyte.geo.json", ASSETS / "textures/entity/astral_acolyte.png", {}),
        ("staff_mode", ASSETS_V4 / "geo/item/equinox_staff_scythe.geo.json", ASSETS / "textures/entity/equinox_staff_scythe.png",
         {"scythe_blade": {"hide": True}}),
        ("scythe_mode", ASSETS_V4 / "geo/item/equinox_staff_scythe.geo.json", ASSETS / "textures/entity/equinox_staff_scythe.png",
         {"solar_orb": {"scale": (0.68, 0.68, 0.68)}, "scythe_blade": {"rot": (0, 0, -82), "scale": (1.05, 1.05, 1.0)}}),
    ]
    cw, ch = 310, 255
    sheet = Image.new("RGBA", (cw * 4, ch * len(specs)), (12, 14, 22, 255))
    for row, (name, gp, tp, xf) in enumerate(specs):
        tris = load_poly_tris(gp, tp, xf)
        views = [("FRONT", 0, 8), ("3/4", 35, 16), ("SIDE", 90, 6), ("BACK", 180, 12)]
        for col_i, (label, yaw, pitch) in enumerate(views):
            cell = render_view(tris, yaw, pitch, size=ch, title=f"{name} {label} ({len(tris)}t)")
            sheet.paste(cell, (col_i * cw + (cw - ch) // 2, row * ch))
    out = OUT_DIR / "v41_models_polymesh_audit.png"
    sheet.save(out)
    print(f"SAVED {out} ({sheet.size})")


if __name__ == "__main__":
    audit_models()
