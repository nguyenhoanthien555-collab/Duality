"""
The Secret Saber's animation export script — the Blender-to-GeckoLib half of the
pipeline. Runs in the same Blender session as `author_saber_animation.py` (or on
a freshly opened `secret_saber_authoring.blend`):

    exec(open(r'<repo>\\docs\\SecretSaber\\export_saber_animation.py').read())

It reads the five authored Actions' fcurves and writes
`src/main/resources/assets/duality/animations/entity/secret_saber.animation.json`.

--------------------------------------------------------------------------
The conversion contract (every term verified against GeckoLib 4.8.4 source)
--------------------------------------------------------------------------
Rotation   Blender's Python `rotation_euler` (and the fcurves it writes) is in
           RADIANS and composes as Rz(ez).Ry(ey).Rx(ex) in bone-local axes; this
           rig's bones are axis-aligned, so bone-local == the geo JSON's axes.
           GeckoLib negates X and Y at load (`BakedAnimationsAdapter`:
           toRadians(-rawX), toRadians(-rawY), toRadians(+rawZ)) and applies
           rotation as M.M.Rz(jz).Ry(-jy).Rx(-jx). Equating the two:

               JSON (jx, jy, jz) = (-ex, -ey, +ez)   [degrees]

           ROOT's JSON rotY is therefore exactly SaberArc.yawAt, and rotX is
           -(GUARD_PITCH + pitchAt).
Position   Bone-local location is in metres; the JSON is bedrock units (16 = 1
           block) and GeckoLib translates by (-px/16, py/16, pz/16):

               JSON (px, py, pz) = (-16a, 16b, 16c)   [a,b,c metres]

Time       Scene fps is 20 (one frame == one tick); JSON keys are seconds,
           frame/20, written with the "%.5f" house format.
Clips      Names are the bare UPPERCASE Action names (house style: the trident's
           "ATTACK_SLASH" etc.), so the .blend, the JSON and the Java controller
           all spell every clip identically.

The script then asserts the exported data against SaberArc (the Java source of
truth) BEFORE writing: active-window keys must match the analytic arc, the
GeckoLib forward-kinematics of the exported ROOT rotation must reproduce the
trail renderer's direction formula, each direction must move in its own plane,
the two diagonals must be mirrors, IDLE must be byte-for-byte the previously
shipped values, and every slash must start and end on the rest pose. If any
assertion fails nothing is written.
"""
import json
import math
import re

import bpy

REPO = r'E:\project\Duality\forge-1.20.1-47.4.22-mdk'
OUT = (REPO + r'\src\main\resources\assets\duality'
       r'\animations\entity\secret_saber.animation.json')

FPS = 20.0
TOTAL_TICKS = 14
WINDUP_TICKS, ACTIVE_TICKS = 3, 6
GUARD_PITCH = 90.0

CLIPS = [
    ('IDLE', True, 1.6),
    ('SLASH_HORIZONTAL', False, 0.7),
    ('SLASH_VERTICAL', False, 0.7),
    ('SLASH_DIAGONAL', False, 0.7),
    ('SLASH_REVERSE_DIAGONAL', False, 0.7),
]

# ---- SaberArc, mirrored exactly (the Java class is the source of truth) ----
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
    return s * (0.25 - 0.5 * e)


def analytic_direction(d, u):
    """SaberTrailRenderer.sampleTrajectory's blade direction, wielder frame."""
    yaw, pitch = math.radians(yaw_at(d, u)), math.radians(pitch_at(d, u))
    cp = math.cos(pitch)
    return (-math.sin(yaw) * cp, -math.sin(pitch), math.cos(yaw) * cp)


def geckolib_direction(jx, jy, jz):
    """What GeckoLib's rotateMatrixAroundBone does to a bone's length axis.

    Loads as (-jx, -jy, +jz) radians, then M.Rz.Ry.Rx — so the rest direction
    (0, 1, 0) becomes Rz(jz).Ry(-jy).Rx(-jx).(0, 1, 0).
    """
    x, y, z = math.radians(jx), math.radians(jy), math.radians(jz)
    # Rx(-jx) applied to (0,1,0): (0, cos, sin)
    v = (0.0, math.cos(-x), math.sin(-x))
    # Ry(-jy): x' = x cos + z sin ; z' = -x sin + z cos
    cy, sy = math.cos(-y), math.sin(-y)
    v = (v[0] * cy + v[2] * sy, v[1], -v[0] * sy + v[2] * cy)
    # Rz(jz): x' = x cos - y sin ; y' = x sin + y cos
    cz, sz = math.cos(z), math.sin(z)
    return (v[0] * cz - v[1] * sz, v[0] * sz + v[1] * cz, v[2])


def angle_between(a, b):
    dot = max(-1.0, min(1.0, sum(x * y for x, y in zip(a, b))))
    return math.degrees(math.acos(dot))


# --------------------------------------------------------------------------
# Read the actions back from Blender
# --------------------------------------------------------------------------

def action_fcurves(act):
    """The one channelbag's fcurves (each action here has exactly one slot)."""
    bags = [bag for layer in act.layers for strip in layer.strips
            for bag in strip.channelbags]
    assert len(bags) == 1, '%s has %d channelbags; export assumes one slot' % (
        act.name, len(bags))
    return bags[0].fcurves


def collect_channels(act):
    """{(bone, 'rotation'|'position'): {frame: [x, y, z]}} from the fcurves."""
    channels = {}
    for fc in action_fcurves(act):
        m = re.match(r'pose\.bones\["([^"]+)"\]\.(rotation_euler|location)$',
                     fc.data_path)
        assert m, 'unexpected data path %r in %s' % (fc.data_path, act.name)
        bone, kind = m.group(1), m.group(2)
        slot = channels.setdefault((bone, kind), {})
        for kp in fc.keyframe_points:
            frame = kp.co[0]
            assert frame == int(frame), 'off-tick key %s in %s' % (frame, act.name)
            frame = int(frame)
            vec = slot.setdefault(frame, [0.0, 0.0, 0.0])
            value = kp.co[1]
            # fcurves store radians; the authoring contract is degrees.
            vec[fc.array_index] = math.degrees(value) if kind == 'rotation_euler' else value
    return channels


def clean(v):
    v = round(v, 5)
    return 0.0 if v == 0 else v  # 0.0, never -0.0, in the shipped file


def clip_json(act_name):
    channels = collect_channels(bpy.data.actions[act_name])
    # Blender data-path suffix -> GeckoLib JSON bone-channel key.
    json_kind = {'rotation_euler': 'rotation', 'location': 'position'}
    bones = {}
    for (bone, kind), keys in channels.items():
        converted = {}
        for frame in sorted(keys):
            v = keys[frame]
            if kind == 'rotation_euler':
                value = [clean(-v[0]), clean(-v[1]), clean(v[2])]
            else:
                value = [clean(-16.0 * v[0]), clean(16.0 * v[1]), clean(16.0 * v[2])]
            converted['%.5f' % (frame / FPS)] = value
        bones.setdefault(bone, {})[json_kind[kind]] = converted
    return {'bones': bones}


# --------------------------------------------------------------------------
# Spec assertions — SaberArc is the source of truth, applied to the JSON
# --------------------------------------------------------------------------

def rot_keys(clip, bone, kind):
    return clip['bones'][bone][kind]


def check_structure(name, clip, loop, length):
    assert clip['loop'] is loop and clip['animation_length'] == length
    bones = clip['bones']
    if name == 'IDLE':
        assert set(bones) == {'ROOT', 'HILT', 'BLADE'}
        assert set(bones['ROOT']) == {'position'} and len(rot_keys(clip, 'ROOT', 'position')) == 5
        assert set(bones['HILT']) == {'rotation'} and len(rot_keys(clip, 'HILT', 'rotation')) == 2
        assert set(bones['BLADE']) == {'rotation'} and len(rot_keys(clip, 'BLADE', 'rotation')) == 5
    else:
        assert set(bones) == {'ROOT', 'HILT', 'BLADE'}
        assert set(bones['ROOT']) == {'rotation', 'position'}
        for bone, kinds in bones.items():
            for kind, keys in kinds.items():
                assert len(keys) == TOTAL_TICKS + 1, \
                    '%s %s.%s has %d keys' % (name, bone, kind, len(keys))
                assert sorted(keys) == ['%.5f' % (t / FPS) for t in range(TOTAL_TICKS + 1)], \
                    '%s %s.%s keys are not ticks 0..14' % (name, bone, kind)


def check_idle_parity(clip):
    """IDLE must export to exactly the values that shipped before this pass."""
    expected = {
        'ROOT': {'position': {
            '0.00000': [0, 0, 0], '0.40000': [0, 0.03, 0], '0.80000': [0, 0, 0],
            '1.20000': [0, 0.03, 0], '1.60000': [0, 0, 0]}},
        'HILT': {'rotation': {'0.00000': [0, 0, 0], '1.60000': [0, 0, 0]}},
        'BLADE': {'rotation': {
            '0.00000': [0, 0, 0], '0.40000': [0.6, 0.4, 0], '0.80000': [0, 0, 0],
            '1.20000': [-0.6, -0.4, 0], '1.60000': [0, 0, 0]}},
    }
    for bone, kinds in expected.items():
        for kind, keys in kinds.items():
            got = rot_keys(clip, bone, kind)
            assert sorted(got) == sorted(keys), 'IDLE %s.%s keys drifted: %s' % (bone, kind, sorted(got))
            for t, value in keys.items():
                for g, e in zip(got[t], value):
                    assert abs(g - e) < 1e-6, 'IDLE %s.%s[%s] %r != shipped %r' % (bone, kind, t, got[t], value)


def check_arc(name, clip):
    """The active window must sit exactly on SaberArc, in exported form."""
    d = name[len('SLASH_'):]
    rot = rot_keys(clip, 'ROOT', 'rotation')
    max_key_err = max_fk_err = 0.0
    for t in range(WINDUP_TICKS, WINDUP_TICKS + ACTIVE_TICKS + 1):
        u = (t - WINDUP_TICKS) / float(ACTIVE_TICKS)
        jx, jy, jz = rot['%.5f' % (t / FPS)]
        # channel form: rotX = -(guard + pitchAt), rotY = +yawAt
        max_key_err = max(max_key_err,
                          abs(jx + GUARD_PITCH + pitch_at(d, u)),
                          abs(jy - yaw_at(d, u)),
                          abs(jz))
        # forward kinematics: what GeckoLib will actually do to the bone
        fk = geckolib_direction(jx, jy, jz)
        max_fk_err = max(max_fk_err, angle_between(fk, analytic_direction(d, u)))
    assert max_key_err < 1e-4, '%s keys deviate from SaberArc by %.6f' % (name, max_key_err)
    assert max_fk_err < 1e-3, '%s GeckoLib FK deviates from the trail by %.5f deg' % (name, max_fk_err)


def check_directional_motion(name, clip):
    """Each cut moves in its own plane, and the diagonals are mirrors."""
    d = name[len('SLASH_'):]
    rot = rot_keys(clip, 'ROOT', 'rotation')

    def span(idx):
        vals = [rot['%.5f' % (t / FPS)][idx]
                for t in range(WINDUP_TICKS, WINDUP_TICKS + ACTIVE_TICKS + 1)]
        return max(vals) - min(vals)

    yaw_span, pitch_span = span(1), span(0)
    if d == 'HORIZONTAL':
        assert yaw_span >= 140 and pitch_span <= 20, (yaw_span, pitch_span)
    elif d == 'VERTICAL':
        assert pitch_span >= 110 and yaw_span <= 25, (yaw_span, pitch_span)
    else:
        assert yaw_span >= 100 and pitch_span >= 75, (yaw_span, pitch_span)

    # GREEN and BLACK share one clip set, and the rising counter is the falling
    # cut run backwards: same magnitudes, mirrored channels.
    if d == 'REVERSE_DIAGONAL':
        dia = CURRENT['SLASH_DIAGONAL']['bones']['ROOT']['rotation']
        for t in range(WINDUP_TICKS, WINDUP_TICKS + ACTIVE_TICKS + 1):
            u = (t - WINDUP_TICKS) / float(ACTIVE_TICKS)
            key = '%.5f' % (t / FPS)
            rev = rot[key]
            fwd = dia[key]
            assert abs(rev[1] + fwd[1]) < 1e-4, 'rotY not mirrored at t=%d' % t
            assert abs(rev[0] + fwd[0] + 180.0) < 1e-4, 'rotX not mirrored at t=%d' % t


def check_rest_handback(name, clip):
    """Every slash opens and closes on the rest pose, so the cut back to IDLE
    (and the next slash in the chain) is seamless with transition 0."""
    for bone, kinds in clip['bones'].items():
        for kind, keys in kinds.items():
            for t in ('0.00000', '%.5f' % (TOTAL_TICKS / FPS)):
                for v in keys[t]:
                    assert abs(v) < 1e-6, '%s %s.%s[%s] is not rest: %r' % (
                        name, bone, kind, t, keys[t])


def check_secondary_motion(name, clip):
    """The arc is the floor, not the ceiling: weight shift, wrist roll and
    blade flex must all carry real, non-zero keys."""
    pos = rot_keys(clip, 'ROOT', 'position')
    assert any(any(abs(v) > 0.01 for v in value) for value in pos.values()), \
        name + ' ROOT position is constant (no weight shift)'
    for bone, channel in (('HILT', 'rotation'), ('BLADE', 'rotation')):
        keys = rot_keys(clip, bone, channel)
        assert any(any(abs(v) > 0.01 for v in value) for value in keys.values()), \
            name + ' ' + bone + ' is constant (no ' + ('wrist roll' if bone == 'HILT' else 'blade flex') + ')'


# --------------------------------------------------------------------------

CURRENT = {}


def main():
    for name, loop, length in CLIPS:
        clip = clip_json(name)
        clip['loop'] = loop
        clip['animation_length'] = length
        # dict order in the file: loop, length, bones
        clip = {'loop': loop, 'animation_length': length, 'bones': clip['bones']}
        CURRENT[name] = clip

    names = [c[0] for c in CLIPS]
    assert sorted(CURRENT) == sorted(names)
    for name, loop, length in CLIPS:
        clip = CURRENT[name]
        check_structure(name, clip, loop, length)
        if name == 'IDLE':
            check_idle_parity(clip)
        else:
            check_arc(name, clip)
            check_directional_motion(name, clip)
            check_rest_handback(name, clip)
            check_secondary_motion(name, clip)

    doc = {'format_version': '1.8.0',
           'animations': {name: CURRENT[name] for name in names}}
    with open(OUT, 'w', encoding='utf-8') as fh:
        json.dump(doc, fh, indent=2)
        fh.write('\n')

    print('EXPORTED %d clips -> %s' % (len(names), OUT))
    for name in names:
        clip = CURRENT[name]
        counts = {('%s.%s' % (b, k)): len(v)
                  for b, kinds in clip['bones'].items() for k, v in kinds.items()}
        print('  %-20s loop=%-5s len=%.2f  %s' % (
            name, clip['loop'], clip['animation_length'],
            ' '.join('%s:%d' % kv for kv in sorted(counts.items()))))
    # The trajectory statement, recomputed from the FILE we just wrote.
    with open(OUT, encoding='utf-8') as fh:
        shipped = json.load(fh)
    for name, d in (('SLASH_HORIZONTAL', 'HORIZONTAL'), ('SLASH_VERTICAL', 'VERTICAL'),
                    ('SLASH_DIAGONAL', 'DIAGONAL'), ('SLASH_REVERSE_DIAGONAL', 'REVERSE_DIAGONAL')):
        rot = shipped['animations'][name]['bones']['ROOT']['rotation']
        errs = [angle_between(geckolib_direction(*rot['%.5f' % (t / FPS)]),
                              analytic_direction(d, (t - WINDUP_TICKS) / float(ACTIVE_TICKS)))
                for t in range(WINDUP_TICKS, WINDUP_TICKS + ACTIVE_TICKS + 1)]
        print('  %-20s shipped-file FK vs trail: max %.5f deg over ticks 3-9' % (name, max(errs)))


main()
