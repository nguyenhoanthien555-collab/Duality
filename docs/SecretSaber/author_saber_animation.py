"""
The Secret Saber's animation authoring script — the Blender half of the pipeline.

Run inside the saber authoring scene (the one holding SABER_* meshes and the
SaberArmature with ROOT/HILT/BLADE bones) via:

    exec(open(r'<repo>\\docs\\SecretSaber\\author_saber_animation.py').read())

It authors five Actions and saves the scene to
`docs/SecretSaber/secret_saber_authoring.blend`:

    IDLE                    1.6 s loop   — re-authored to the exact shipped values
    SLASH_HORIZONTAL        0.7 s once   — right to left, the 150-degree lateral cut
    SLASH_VERTICAL          0.7 s once   — the 120-degree cut through centre
    SLASH_DIAGONAL          0.7 s once   — shoulder-to-hip family, 110/85 degrees
    SLASH_REVERSE_DIAGONAL  0.7 s once   — the mirrored rising counter

--------------------------------------------------------------------------
Timing contract (SaberAttackState, the server's single authority)
--------------------------------------------------------------------------
    ticks 0-2   WINDUP    anticipation; no hit can land
    ticks 3-8   ACTIVE    the hit window, half-open [3, 9)
    ticks 9-13  RECOVERY  follow-through and settle; a hit here is forbidden
    tick  14    rest      clip ends on the IDLE rest pose, seamless hand-back

Scene fps is 20, so one frame == one tick, and every key sits on a tick.

--------------------------------------------------------------------------
The held-frame contract (why ROOT pitches by 90 degrees)
--------------------------------------------------------------------------
The saber renders torch-held (identity display rotation): the blade's rest is
VERTICAL. The slash trail projects the blade along the wielder's look: its rest
is FORWARD. GUARD_PITCH carries the 90 degrees between the two, so that during
the active window the mesh blade points EXACTLY along SaberArc's analytic
direction — the same angles, the same easing, the same ticks as the ribbon and
the hit arc, by construction:

    ROOT euler (deg) = (GUARD_PITCH + pitchAt(u), -yawAt(u), 0)

- The bones are axis-aligned (all point +Z in Blender == +Y up in the geo), so
  a pose bone's local euler IS a rotation in geo axes.
- GeckoLib applies JSON rotation as Rz(jz) . Ry(-jy) . Rx(-jx) right-handed
  about the bone pivot, so the exporter converts euler (ex, ey, ez) to JSON
  (-ex, -ey, +ez); ROOT's JSON rotY is exactly SaberArc.yawAt.

Channel map (all three bones, per tick):
    ROOT  rotation  the arc itself — guard pitch + pitchAt, negated yawAt
    ROOT  position  weight shift along the swing's travel axis (pull back on
                    windup, push through at the contact tick, settle home)
    HILT  rotation  wrist roll into the swing (the guard tips, the blade plane
                    is untouched — HILT and BLADE are siblings)
    BLADE rotation  whip flex lagging the ROOT's angular velocity, zero at the
                    ends, peaking at the contact tick
"""
import math

import bpy
from mathutils import Vector

REPO = r'E:\project\Duality\forge-1.20.1-47.4.22-mdk'
BLEND_OUT = REPO + r'\docs\SecretSaber\secret_saber_authoring.blend'

# ---- The state machine this choreography is timed to (SaberAttackState) ----
WINDUP_TICKS, ACTIVE_TICKS, RECOVERY_TICKS = 3, 6, 5
TOTAL_TICKS = WINDUP_TICKS + ACTIVE_TICKS + RECOVERY_TICKS  # 14
FPS = 20  # frame == tick

# ---- SaberArc, mirrored exactly. The Java class is the source of truth. ----
YAW_SWEEP = {'HORIZONTAL': 150.0, 'VERTICAL': 20.0, 'DIAGONAL': 110.0, 'REVERSE_DIAGONAL': 110.0}
PITCH_SWEEP = {'HORIZONTAL': 15.0, 'VERTICAL': 120.0, 'DIAGONAL': 85.0, 'REVERSE_DIAGONAL': 85.0}


def ease(t):
    c = max(0.0, min(1.0, t))
    return c * c * (3.0 - 2.0 * c)


def yaw_at(d, t):
    s, e = YAW_SWEEP[d], ease(t)
    return s * (0.5 - e) if d in ('HORIZONTAL', 'DIAGONAL') else s * (e - 0.5)


def pitch_at(d, t):
    s, e = PITCH_SWEEP[d], ease(t)
    if d in ('VERTICAL', 'DIAGONAL'):
        return s * (0.5 - e)
    if d == 'REVERSE_DIAGONAL':
        return s * (e - 0.5)
    return s * (0.25 - 0.5 * e)  # HORIZONTAL rides near level with a dip


GUARD_PITCH = 90.0

# Windup pose fractions: rest -> cocked. Even steps into the cock (the torch-hold
# rest sits far from the vertical's low wound pose — 150 deg — and three ticks is
# the frozen hit-window budget, so the cock is necessarily the fastest single
# motion; even steps keep its peak as low as that geometry allows), then a 10%
# overshoot and settle at tick 3 — the anticipation read.
WINDUP_SHAPE = {0: 0.0, 1: 0.55, 2: 1.10, 3: 1.0}
# Follow-through fractions of the end pose: 8% past it, then ease-out home.
FOLLOW_SHAPE = {9: 1.0, 10: 1.08, 11: 0.55, 12: 0.28, 13: 0.10, 14: 0.0}

# Weight-shift scalar along the travel axis, in bedrock units (16 = 1 block).
# Negative = pull back against the swing; the peak push lands on tick 6, the
# contact frame, where SaberArc's velocity is maximal.
PUSH = {0: 0.0, 1: -0.12, 2: -0.22, 3: -0.22, 4: -0.12, 5: 0.10, 6: 0.31, 7: 0.28,
        8: 0.20, 9: 0.12, 10: 0.06, 11: 0.04, 12: 0.015, 13: 0.005, 14: 0.0}

FLEX_GAIN, FLEX_CAP = 0.10, 4.0   # blade lag degrees per degree/tick of ROOT velocity
ROLL_GAIN, ROLL_CAP = 0.08, 6.0   # wrist roll proportional to the yaw channel

# The tip's bedrock height above the BLADE pivot (blade 22.0 + tip 1.2 units).
BLADE_SPAN_UNITS = 23.2


def root_euler(d, t):
    """ROOT rotation at tick t, blender bone-local euler degrees."""
    if t <= WINDUP_TICKS:
        f = WINDUP_SHAPE[t]
        return ((GUARD_PITCH + pitch_at(d, 0.0)) * f, (-yaw_at(d, 0.0)) * f, 0.0)
    if t <= WINDUP_TICKS + ACTIVE_TICKS:
        u = (t - WINDUP_TICKS) / float(ACTIVE_TICKS)
        return (GUARD_PITCH + pitch_at(d, u), -yaw_at(d, u), 0.0)
    f = FOLLOW_SHAPE[t]
    return ((GUARD_PITCH + pitch_at(d, 1.0)) * f, (-yaw_at(d, 1.0)) * f, 0.0)


def travel_axis(d):
    """Unit (x, y) the swing pushes toward, from the arc's tip travel."""
    y0, y1 = yaw_at(d, 0.0), yaw_at(d, 1.0)
    p0, p1 = pitch_at(d, 0.0), pitch_at(d, 1.0)
    vx = -math.sin(math.radians(y1)) + math.sin(math.radians(y0))
    vy = -math.sin(math.radians(p1)) + math.sin(math.radians(p0))
    n = math.hypot(vx, vy) or 1.0
    return vx / n, vy / n


def root_location(d, t):
    """ROOT position at tick t, blender bone-local metres (16 units = 1 m)."""
    tx, ty = travel_axis(d)
    push = PUSH[t]
    return (push * tx / 16.0, push * ty / 16.0, 0.0)


def flex_euler(d, t):
    """BLADE lag opposing the ROOT's per-tick angular velocity.

    Zero at both ends: the clip hands back to IDLE on a rest pose, and a
    residual flex there would snap the blade straight on the cut back.
    """
    if t == 0 or t == TOTAL_TICKS:
        return (0.0, 0.0, 0.0)
    prev, cur = root_euler(d, t - 1), root_euler(d, t)
    return (max(-FLEX_CAP, min(FLEX_CAP, -FLEX_GAIN * (cur[0] - prev[0]))),
            max(-FLEX_CAP, min(FLEX_CAP, -FLEX_GAIN * (cur[1] - prev[1]))),
            0.0)


def hilt_roll(d, t):
    """Wrist roll about the hilt axis, proportional to the yaw channel."""
    yaw_channel = root_euler(d, t)[1]
    return max(-ROLL_CAP, min(ROLL_CAP, ROLL_GAIN * yaw_channel))


def clamp(v, lo, hi):
    return max(lo, min(hi, v))


def set_action(anim_data, act):
    """Assign an action and its slot (Blender 5.x needs both for evaluation)."""
    anim_data.action = act
    if hasattr(act, 'slots') and len(act.slots):
        anim_data.action_slot = act.slots[0]


def action_fcurves(act, anim_data):
    """fcurves of an Action across Blender versions (5.x slotted actions)."""
    if hasattr(act, 'fcurves'):  # Blender <= 4.3
        return act.fcurves
    slot = anim_data.action_slot
    for layer in act.layers:
        for strip in layer.strips:
            for bag in strip.channelbags:
                if slot is None or bag.slot_handle == slot.handle:
                    return bag.fcurves
    return []


def clear_action(name):
    act = bpy.data.actions.get(name)
    if act:
        bpy.data.actions.remove(act)


def key_channel(pose_bone, data_path, frame, value):
    # Every angle in this script is authored in degrees; Blender's Python API
    # (and the fcurves it writes) is radians. The one-line omission of this
    # conversion sent 93.75 to the evaluator as 93.75 radians == 5156.6 degrees.
    if data_path == 'rotation_euler':
        pose_bone.rotation_euler = tuple(math.radians(v) for v in value)
    else:
        pose_bone.location = value
    pose_bone.keyframe_insert(data_path=data_path, frame=frame)


def build_slash(armature, direction):
    name = 'SLASH_' + direction
    clear_action(name)
    act = bpy.data.actions.new(name)
    armature.animation_data.action = act
    root, hilt, blade = (armature.pose.bones[b] for b in ('ROOT', 'HILT', 'BLADE'))
    for bone in (root, hilt, blade):
        bone.rotation_mode = 'XYZ'
    for t in range(TOTAL_TICKS + 1):
        key_channel(root, 'rotation_euler', t, root_euler(direction, t))
        key_channel(root, 'location', t, root_location(direction, t))
        key_channel(blade, 'rotation_euler', t, flex_euler(direction, t))
        key_channel(hilt, 'rotation_euler', t, (0.0, hilt_roll(direction, t), 0.0))
    for fc in action_fcurves(act, armature.animation_data):
        for kp in fc.keyframe_points:
            kp.interpolation = 'LINEAR'
    return act


def build_idle(armature):
    """IDLE re-authored from the shipped JSON, byte-for-byte in value."""
    clear_action('IDLE')
    act = bpy.data.actions.new('IDLE')
    armature.animation_data.action = act
    root, hilt, blade = (armature.pose.bones[b] for b in ('ROOT', 'HILT', 'BLADE'))
    for bone in (root, hilt, blade):
        bone.rotation_mode = 'XYZ'
    bob = 0.03 / 16.0  # JSON [0, 0.03, 0] -> bone-local metres
    for frame, loc in ((0, (0, 0, 0)), (8, (0, bob, 0)), (16, (0, 0, 0)),
                       (24, (0, bob, 0)), (32, (0, 0, 0))):
        key_channel(root, 'location', frame, loc)
    key_channel(hilt, 'rotation_euler', 0, (0, 0, 0))
    key_channel(hilt, 'rotation_euler', 32, (0, 0, 0))
    for frame, rot in ((0, (0, 0, 0)), (8, (-0.6, -0.4, 0)), (16, (0, 0, 0)),
                       (24, (0.6, 0.4, 0)), (32, (0, 0, 0))):
        key_channel(blade, 'rotation_euler', frame, rot)
    for fc in action_fcurves(act, armature.animation_data):
        for kp in fc.keyframe_points:
            kp.interpolation = 'LINEAR'
    return act


def analytic_direction(d, u):
    """SaberTrailRenderer.sampleTrajectory's blade direction, wielder frame."""
    yaw, pitch = math.radians(yaw_at(d, u)), math.radians(pitch_at(d, u))
    cp = math.cos(pitch)
    return Vector((-math.sin(yaw) * cp, -math.sin(pitch), math.cos(yaw) * cp))


def validate(armature):
    """The trajectory check: the evaluated blade must follow SaberArc.

    Wielder frame in Blender axes (the held-frame contract): forward = -Y,
    left = +X, up = +Z. Every active-tick key is compared against the analytic
    direction the trail samples — ROOT strictly (flex/roll excluded by reading
    the ROOT bone itself), and the full blade chain within the flex budget.
    """
    report = {}
    for d in YAW_SWEEP:
        set_action(armature.animation_data, bpy.data.actions['SLASH_' + d])
        max_root_err = max_blade_err = 0.0
        for t in range(WINDUP_TICKS, WINDUP_TICKS + ACTIVE_TICKS + 1):
            u = (t - WINDUP_TICKS) / float(ACTIVE_TICKS)
            bpy.context.scene.frame_set(t)
            bpy.context.view_layer.update()
            target = analytic_direction(d, u)

            def geo_dir(bone):
                v = bone.matrix.col[1].xyz.normalized()
                return Vector((v.x, v.z, -v.y))  # blender -> geo (x, y-up, z)

            root_err = math.degrees(geo_dir(armature.pose.bones['ROOT']).angle(target))
            blade_err = math.degrees(geo_dir(armature.pose.bones['BLADE']).angle(target))
            max_root_err = max(max_root_err, root_err)
            max_blade_err = max(max_blade_err, blade_err)
        assert max_root_err <= 0.5, '%s ROOT deviates %.3f deg from SaberArc' % (d, max_root_err)
        assert max_blade_err <= FLEX_CAP + 1.0, '%s blade deviates %.3f deg' % (d, max_blade_err)
        report[d] = (max_root_err, max_blade_err)
    return report


def tip_travel(armature):
    """Per-direction blade-tip path length and max displacement from rest."""
    report = {}
    span = Vector((0.0, BLADE_SPAN_UNITS / 16.0, 0.0))
    for d in YAW_SWEEP:
        set_action(armature.animation_data, bpy.data.actions['SLASH_' + d])
        points = []
        for t in range(TOTAL_TICKS + 1):
            bpy.context.scene.frame_set(t)
            bpy.context.view_layer.update()
            points.append(armature.pose.bones['BLADE'].matrix @ span)
        rest = points[0]
        path = sum((points[i] - points[i - 1]).length for i in range(1, len(points)))
        reach = max((p - rest).length for p in points)
        report[d] = (path, reach)
    return report


def main():
    scene = bpy.context.scene
    scene.render.fps = FPS
    scene.frame_start = 0
    scene.frame_end = TOTAL_TICKS

    armature = next(o for o in bpy.data.objects if o.type == 'ARMATURE')
    if armature.animation_data is None:
        armature.animation_data_create()

    build_idle(armature)
    for d in YAW_SWEEP:
        build_slash(armature, d)
    traj = validate(armature)
    travel = tip_travel(armature)

    armature.animation_data.action = None
    scene.frame_set(0)

    # Self-contained save: textures packed in, no external dependencies.
    try:
        bpy.ops.file.pack_all()
    except RuntimeError:
        pass  # nothing unpacked to pack
    bpy.ops.wm.save_as_mainfile(filepath=BLEND_OUT, compress=True)

    names = sorted(a.name for a in bpy.data.actions)
    print('AUTHORED ACTIONS:', names)
    for d in YAW_SWEEP:
        root_err, blade_err = traj[d]
        path, reach = travel[d]
        print('%-18s root-vs-arc %.3f deg | blade-vs-arc %.3f deg | tip path %.2f m, reach %.2f m'
              % ('SLASH_' + d, root_err, blade_err, path, reach))
    for d in YAW_SWEEP:
        act = bpy.data.actions['SLASH_' + d]
        counts = {}
        for fc in action_fcurves(act, armature.animation_data):
            key = fc.data_path.split('"')[1] + '.' + fc.data_path.rsplit('.', 1)[-1]
            counts[key] = len(fc.keyframe_points)
        print('SLASH_%s fcurves: %s' % (d, counts))
    print('SAVED:', BLEND_OUT)


main()
