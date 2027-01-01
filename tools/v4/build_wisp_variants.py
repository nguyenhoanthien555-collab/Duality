"""Generate all seven sculpted organic silhouettes on the shared eleven-bone Elemental Wisp rig.

Preserves exact 11-bone rig, pivots, 1024x1024 atlas slots, and <= 1,200 triangle budget per variant
while using smooth multi-station tapered curves so every elemental spirit reads organic and non-blocky.
"""
from math import sin, cos, tau, hypot, pi
from aaa_mesh_lib import AAAGeoModel, StudioAtlas1024, ASSETS_V4


SMOOTH_PROF = (
    (0.0, -1.0), (0.48, -0.82), (0.86, -0.42), (1.0, 0.08),
    (0.84, 0.54), (0.46, 0.86), (0.0, 1.0),
)
TEARDROP_PROF = (
    (0.0, -1.0), (0.62, -0.68), (0.98, -0.22), (0.92, 0.28),
    (0.58, 0.70), (0.0, 1.0),
)


def sculpt_body(b, center, radii, tile="core", sides=10, profile=SMOOTH_PROF):
    x, y, z = center
    w, h, d = radii
    b._add_grid([
        [(x + w * r * cos(tau * i / sides), y + h * t, z + d * r * sin(tau * i / sides))
         for i in range(sides)]
        for r, t in profile
    ], tile)


def mote_drop(b, center, radii, tile="mote", sides=5):
    sculpt_body(b, center, radii, tile, sides, ((0, -1), (0.85, -0.25), (1.0, 0.12), (0, 1)))


def plume(b, path, tile="wing", depth=0.38, sides=6, camber=0.0):
    """Loft a smooth arched tapered blade/wing/petal with optional camber."""
    dx, dy = path[-1][0] - path[0][0], path[-1][1] - path[0][1]
    length = max(hypot(dx, dy), 1e-4)
    n = len(path)
    rings = []
    for idx, (x, y, z, w) in enumerate(path):
        u = idx / max(1, n - 1)
        arch_z = camber * sin(u * pi)
        ring = []
        for i in range(sides):
            a = tau * i / sides
            ca, sa = cos(a), sin(a)
            # Soft airfoil camber across width
            local_z = z + arch_z + w * depth * sa - camber * 0.22 * (1.0 - ca * ca) * sin(u * pi)
            ring.append((x - w * dy * ca / length, y + w * dx * ca / length, local_z))
        rings.append(ring)
    b._add_grid(rings, tile)


def build(element):
    atlas = StudioAtlas1024()
    for i, tile in enumerate(("core", "wing", "tail", "filigree", "halo", "mote")):
        x, y = (i % 4) * 256, (i // 4) * 256
        atlas.slots[tile] = (x + 8, y + 8, x + 248, y + 248)

    model = AAAGeoModel("geometry.elemental_wisp_" + element, 2.8, 2.8, 0.85, atlas)
    core = model.bone("core", (0, 12, 0))
    calyx = model.bone("calyx", (0, 9.6, 0), "core")
    bird = element in ("fire", "lightning", "wind")

    # ---- CORE SILHOUETTES ----
    if bird:
        # Sleek streamlined avian chest + rounded sculpted head + curved raptor beak
        sculpt_body(core, (0, 11.1, 0.1), (2.25, 4.15, 2.15), "wing", 10, TEARDROP_PROF)
        sculpt_body(core, (0, 14.1, -1.2), (1.95, 1.85, 2.0), "core", 10, SMOOTH_PROF)
        tip = {"wind": -8.4, "fire": -5.3, "lightning": -5.7}[element]
        core._add_grid([
            [(r * cos(i * tau / 8), y + r * sin(i * tau / 8) * 0.82, z) for i in range(8)]
            for r, y, z in ((0.62, 13.7, -2.65), (0.45, 13.8, -3.55), (0.24, 13.55, -4.5), (0.0, 13.15, tip))
        ], "filigree")
        sculpt_body(core, (0, 11.2, -1.75), (1.42, 2.15, 0.72), "halo", 8, TEARDROP_PROF)
    elif element == "water":
        # Sleek hydrodynamic manta-ray body & smooth cranial dome
        sculpt_body(core, (0, 11.0, 0.1), (4.1, 2.25, 4.2), "wing", 12, SMOOTH_PROF)
        sculpt_body(core, (0, 10.6, -2.4), (2.7, 1.45, 1.95), "core", 10, SMOOTH_PROF)
    elif element == "earth":
        # Sculpted rounded geode-golem chest core + carved brow plate + crowning amber crystal
        sculpt_body(core, (0, 11.8, 0.0), (4.15, 4.45, 3.15), "filigree", 8, TEARDROP_PROF)
        sculpt_body(core, (0, 11.9, -2.35), (2.85, 2.65, 1.35), "core", 8, TEARDROP_PROF)
        mote_drop(core, (0, 16.0, 0.1), (1.05, 2.55, 1.25), "mote", 5)
    elif element == "nature":
        # 8 cupped, gently curved botanical blossom petals framing a glowing pollen core
        for i in range(8):
            x, y = cos(tau * i / 8), sin(tau * i / 8)
            plume(core, [
                (0, 12, 0.1, 0),
                (x * 1.9, 12 + y * 1.9, -0.35, 1.05),
                (x * 3.8, 12 + y * 3.8, -0.68, 1.65),
                (x * 5.2, 12 + y * 5.2, -0.95, 1.22),
                (x * 6.1, 12 + y * 6.1, -1.05, 0),
            ], "mote", depth=0.34, sides=6, camber=-0.35)
        sculpt_body(core, (0, 12.0, -1.25), (2.45, 2.45, 1.45), "halo", 10, SMOOTH_PROF)
    else:  # ice
        # Faceted-yet-sleek prismatic frost swallowtail thorax & heart crystal
        sculpt_body(core, (0, 11.7, 0.0), (1.82, 4.35, 1.65), "core", 10, TEARDROP_PROF)
        mote_drop(core, (0, 12.0, -1.45), (1.22, 2.65, 0.85), "mote", 6)

    # Sculpted curved filigree calyx collar bridging core -> tail cleanly
    sculpt_body(calyx, (0, 8.2, 0.18), (1.75, 1.85, 1.48), "filigree", 10, TEARDROP_PROF)

    # ---- WINGS & LIMBS ----
    for s, suffix in ((-1, "l"), (1, "r")):
        u = model.bone("wing_u" + suffix, (s * 1.9, 12.2, 0.9), "core")
        l = model.bone("wing_l" + suffix, (s * 1.7, 10.2, 1.0), "core")

        def blade(b, *points, tile="wing", depth=0.36, sides=6, camber=0.35):
            plume(b, [(s * x, y, z, w) for x, y, z, w in points], tile, depth, sides, camber)

        if bird:
            mote_drop(core, (s * 1.28, 14.2, -2.68), (0.44, 0.36, 0.38), "mote", 6)
            blade(core, (0.25, 14.1, -0.9, 0), (0.88, 15.5, -0.1, 0.56),
                  (1.65 if element != "wind" else 0.72, 17.5, 1.75, 0), tile="halo", sides=6, camber=0.2)

        if element == "fire":
            # 4 lush curved phoenix flame-plumes (upper) + 2 sweeping ember plumes (lower)
            for i in range(4):
                blade(u, (1.0, 12.0, 0.9, 0), (4.0, 14.3 - i * 0.70, 1.25, 1.22),
                      (7.4 + i * 0.52, 17.6 - i * 1.75, 2.0, 1.28),
                      (10.6 + i * 0.95, 22.6 - i * 2.75, 3.1, 0),
                      tile="wing" if i % 2 == 0 else "tail", sides=6, camber=0.55)
            for i in range(2):
                blade(l, (1.0, 10.0, 1.0, 0), (4.0, 9.8 - i * 1.2, 1.35, 1.18),
                      (7.4 - i * 0.8, 7.6 - i * 1.9, 2.1, 0.92),
                      (11.0 - i * 2.4, 8.6 - i * 3.1, 3.1, 0), sides=6, camber=0.45)

        elif element == "lightning":
            # 3 sleek curved-bolt tempest pinions + 2 forked lower volt arcs
            for j in range(3):
                y = 17.0 - 2.65 * j
                blade(u, (1.0, 12.0, 1.0, 0), (4.8, y, 1.0, 1.32),
                      (7.1, y - 0.85, 1.9, 0.98), (10.1, y + 2.05, 2.4, 1.12),
                      (13.0 - j * 0.9, y + 4.1 - j, 3.1, 0),
                      tile="wing" if j != 1 else "mote", sides=6, camber=0.30)
            blade(l, (1.0, 10.0, 1.0, 0), (5.8, 9.0, 1.0, 1.22), (5.2, 7.0, 2.0, 0.72), (9.0, 4.0, 3.0, 0), tile="tail", sides=6)
            blade(l, (1.0, 10.0, 1.0, 0), (3.8, 7.0, 1.9, 0.95), (4.2, 3.0, 3.0, 0), tile="halo", sides=6)

        elif element == "wind":
            # 4 graceful backward-swept gale feathers + 2 long curved lower streamers
            for i in range(4):
                blade(u, (1.3, 12.0, 1.0, 0), (3.9 + i * 0.42, 16.0 - i * 1.0, 1.1, 1.02),
                      (6.3 + i * 1.0, 20.1 - i * 1.55, 2.1, 0.86),
                      (8.4 + i * 1.65, 23.2 - i * 2.35, 4.0, 0), sides=6, camber=0.55)
            for i in range(2):
                blade(l, (1.0, 10.0, 1.0, 0), (4.2, 10.0 - i * 1.0, 1.1, 0.88),
                      (8.2, 11.8 - i * 2.1, 3.0, 0.68),
                      (12.2, 15.0 - i * 3.0, 5.8, 0), tile="tail", sides=6, camber=0.45)

        elif element == "water":
            # Lush undulating hydro-manta pectoral wings + graceful pelvic fins + curved cephalic horns
            blade(u, (1.0, 11.0, 0.0, 0), (3.2, 11.0, 0.0, 2.65),
                  (6.4, 11.2, 0.55, 2.75), (9.4, 12.3, 1.1, 1.92),
                  (12.2, 14.3, 2.1, 0.85), (14.4, 17.2, 3.2, 0), depth=0.72, sides=8, camber=0.65)
            blade(l, (1.0, 10.0, 1.0, 0), (4.1, 9.1, 2.0, 1.42),
                  (6.3, 7.9, 3.1, 0.94), (8.4, 5.9, 4.1, 0), depth=0.50, sides=8, camber=0.35)
            blade(core, (1.4, 11.0, -2.0, 0), (2.1, 11.1, -4.0, 0.78),
                  (3.0, 12.0, -5.1, 0.42), (3.4, 13.1, -6.0, 0), tile="halo", sides=6, camber=0.2)
            mote_drop(core, (s * 1.44, 11.1, -3.95), (0.42, 0.36, 0.42), "mote", 6)

        elif element == "ice":
            # Silky swallowtail crystal butterfly wings + slender frost veins + curved antennae
            blade(u, (1.0, 12.0, 1.0, 0), (4.8, 15.0, 1.4, 2.45),
                  (8.1, 17.2, 2.0, 3.45), (11.1, 19.2, 2.5, 2.05),
                  (12.4, 22.3, 3.1, 0), depth=0.26, sides=8, camber=0.55)
            blade(l, (1.0, 10.0, 1.0, 0), (4.9, 9.0, 1.5, 2.35),
                  (8.0, 8.0, 2.0, 2.60), (10.1, 5.9, 2.5, 1.08),
                  (11.2, 2.9, 3.1, 0), depth=0.24, sides=8, camber=0.45)
            for i in range(2):
                blade(u, (2.0, 12.0, 0.6, 0), (7.8, 13.8 + i * 2.4, -0.05, 0.44),
                      (12.6 - i, 14.2 + i * 3.4, 1.0, 0), tile="mote", sides=6)
                blade(l, (2.0, 10.0, 0.7, 0), (6.2, 9.6 - i * 1.8, 0.48, 0.40),
                      (10.8 - i, 9.8 - i * 3.2, 1.0, 0), tile="mote", sides=6)
            blade(core, (0.55, 14.1, 0.0, 0), (1.35, 16.1, -0.1, 0.24), (2.9, 18.2, -0.2, 0), tile="halo", sides=6)

        elif element == "earth":
            # Smooth rounded river-boulder pauldrons & sculpted curved golem fists + crystal knuckles
            sculpt_body(u, (s * 6.0, 12.1, 0.9), (2.45, 2.85, 2.35), "filigree", 8, TEARDROP_PROF)
            sculpt_body(l, (s * 7.3, 7.9, 0.0), (2.75, 2.55, 2.45), "wing", 8, TEARDROP_PROF)
            for i in range(3):
                mote_drop(l, (s * (5.9 + i * 1.45), 6.1, -1.15), (0.68, 1.65, 0.95), "filigree", 5)
                mote_drop(u, (s * (5.1 + i * 1.3), 14.2, 0.95), (0.85, 2.55 - i * 0.65, 1.02), "core", 5)
            mote_drop(core, (s * 1.2, 12.1, -3.50), (0.68, 0.42, 0.36), "mote", 5)

        else:  # nature
            # Broad arched botanical leaf-wings with glowing golden midrib veins
            blade(u, (1.0, 12.0, 1.0, 0), (4.8, 13.1, 1.3, 1.95),
                  (8.1, 14.7, 2.0, 2.82), (11.1, 16.2, 2.4, 1.55),
                  (12.4, 19.3, 3.1, 0), depth=0.30, sides=8, camber=0.60)
            blade(l, (1.0, 10.0, 1.0, 0), (4.9, 9.0, 1.0, 1.82),
                  (7.2, 8.0, 1.5, 2.05), (10.3, 4.9, 2.1, 0), depth=0.28, sides=8, camber=0.45)
            blade(u, (2.8, 12.1, 0.45, 0), (7.8, 14.5, 0.88, 0.32), (11.2, 17.2, 1.9, 0), tile="halo", sides=6)
            mote_drop(core, (s * 0.92, 12.4, -2.58), (0.30, 0.50, 0.30), "mote", 6)

        if bird:
            blade(calyx, (0.0, 9.0, 1.0, 0), (1.9, 7.0, 2.0, 0.82),
                  (3.0, 4.0, 3.0, 0.62), (4.8 if element == "fire" else 3.0, 1.1, 4.8, 0),
                  tile="tail", sides=6, camber=0.35)

    # ---- SMOOTH SINUOUS S-CURVE TAIL (3 articulated bones) ----
    joints = [(0.0, 6.8, 0.1), (-0.95, 4.3, 0.5), (1.25, 2.1, 0.9), (0.0, 0.1, 1.7)]
    for i in range(3):
        b = model.bone(f"tail_{i}", joints[i], "calyx" if not i else f"tail_{i - 1}")
        x, y, z = joints[i]
        a, c, d = joints[i + 1]
        w = 0.48 if element == "water" else (1.02 - i * 0.14)
        plume(b, [
            (x, y + 0.48, z, 0.0),
            (x, y, z, w * 0.78),
            ((x + a) * 0.5, (y + c) * 0.5, (z + d) * 0.5, w),
            (a, c, d, w * 0.60),
            (a, c - 0.48, d, 0.0),
        ], "tail", depth=0.68, sides=8)

    # ---- ORBITING RUNIC HALO RING & FLOATING TEARDROP MOTES ----
    orbit = model.bone("orbit_a", (0, 16, 0), "core")
    orbit.torus((0.0, 16.0, 0.0), 4.05, 0.24, 16, 4, "halo", tilt=(68, 0, -18), diamond=True)
    motes = model.bone("motes", (0, 19.6, 0), "core")
    mote_drop(motes, (0.0, 20.4, 0.0), (0.48, 0.95, 0.48), "mote", 5)
    mote_drop(motes, (-2.1, 19.2, 0.2), (0.36, 0.72, 0.36), "mote", 5)
    mote_drop(motes, (2.1, 19.2, -0.2), (0.36, 0.72, 0.36), "mote", 5)

    name = "elemental_wisp" if element == "fire" else "elemental_wisp_" + element
    model.save(ASSETS_V4 / "geo/entity" / (name + ".geo.json"))


if __name__ == "__main__":
    for variant in ("fire", "water", "ice", "lightning", "earth", "nature", "wind"):
        build(variant)
