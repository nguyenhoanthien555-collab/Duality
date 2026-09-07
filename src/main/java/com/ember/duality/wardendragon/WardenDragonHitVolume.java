package com.ember.duality.wardendragon;

import com.ember.duality.element.skill.target.SkillTargetSelector;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Where a Warden Dragon attack actually lands. Pure geometry, evaluated once per impact.
 *
 * <p>WHY IT IS ITS OWN CLASS. The entity query that gathers candidates needs a {@code Level} and so cannot
 * be tested in this source set. The predicate that decides whether a gathered candidate is really inside
 * the attack can be, and it is the half that gets combat wrong. Splitting them means the shape of every
 * attack is settled by {@code WardenDragonHitVolumeTest} rather than by playing a game that cannot yet
 * render this creature (blocker B1).
 *
 * <p>THE BUG THIS CLASS IS SHAPED AROUND. Candidates come from an inflated {@code AABB}, and a cube's
 * corner reaches {@code sqrt(2)} of the radius horizontally. {@code SkillTargetSelector} documents having
 * shipped exactly that mistake - a seven-block spell footprint killing things ten blocks away - and fixed
 * it by re-testing every candidate against the real shape. So nothing here trusts the gathering box:
 * {@link #covers} re-measures, and it re-measures with {@link SkillTargetSelector#horizontalDistanceSqr},
 * the mod's only implementation of that arithmetic, rather than a second copy of it that could drift.
 *
 * <p>NO NUMBERS LIVE HERE. Reaches, arc widths, origin heights and vertical extents are all fields of
 * {@link WardenDragonAttack}. This class only applies them.
 */
public final class WardenDragonHitVolume {

    /**
     * Below this squared horizontal distance there is no direction from the origin to the target, so the
     * arc test has nothing to evaluate and the target counts as inside. The same epsilon and the same
     * decision as {@code SkillTargetSelector}'s cone branch, which treats something standing inside the
     * caster as being inside every cone it could cast.
     */
    private static final double NO_DIRECTION_SQR = 1.0e-4;

    private WardenDragonHitVolume() {
    }

    /**
     * Where the volume is centred: the dragon's feet raised by the attack's own fraction of its height.
     *
     * <p>Height rather than a fixed offset because the entity's size is still undecided (blocker B2). A
     * bite authored at head height stays at head height if Phase 7 makes the dragon taller.
     */
    public static Vec3 origin(WardenDragonAttack attack, Vec3 position, double bbHeight) {
        return new Vec3(position.x, position.y + bbHeight * attack.originHeightFraction(), position.z);
    }

    /**
     * The horizontal unit vector the arc opens along: the dragon's body yaw, turned by the attack's own
     * offset. Meaningless for a radial attack, and {@link #covers} never asks for it.
     *
     * <p>Body yaw, not look yaw. A head that has swung round to watch a player must not drag the claw's
     * arc with it - the limb swings where the body faces.
     */
    public static Vec3 axis(WardenDragonAttack attack, float bodyYawDegrees) {
        return Vec3.directionFromRotation(0.0F, bodyYawDegrees + attack.axisOffsetDegrees());
    }

    /**
     * Whether {@code candidate} is inside {@code attack}'s volume.
     *
     * <p>Three independent tests, cheapest first: horizontal distance against the resolved reach, vertical
     * overlap against the attack's own extent, then - unless the attack is radial - the arc.
     *
     * <p>The horizontal test measures to the nearest part of the candidate's box, so something wide that
     * overhangs the rim is inside it. The arc test measures to the candidate's centre, because an arc needs
     * a direction and the nearest point of a box straddling the origin does not give one; for anything
     * player-sized the two differ by less than a third of a block, and the project's existing cone
     * selection makes the same choice.
     *
     * @param origin  from {@link #origin}
     * @param axis    from {@link #axis}; ignored when the attack is radial, and may be null then
     * @param bbWidth the dragon's collision box width, which body-relative reaches are measured from
     */
    public static boolean covers(WardenDragonAttack attack, Vec3 origin, Vec3 axis,
                                 double bbWidth, AABB candidate) {
        double reach = attack.horizontalReach(bbWidth);
        double distanceSqr = SkillTargetSelector.horizontalDistanceSqr(candidate, origin);
        if (distanceSqr > reach * reach) {
            return false;
        }

        double vertical = attack.verticalReach();
        if (candidate.maxY < origin.y - vertical || candidate.minY > origin.y + vertical) {
            return false;
        }

        if (attack.isRadial()) {
            return true;
        }

        Vec3 centre = candidate.getCenter();
        double dx = centre.x - origin.x;
        double dz = centre.z - origin.z;
        double lengthSqr = dx * dx + dz * dz;
        if (lengthSqr < NO_DIRECTION_SQR) {
            return true;
        }
        double length = Math.sqrt(lengthSqr);
        double dot = (axis.x * dx + axis.z * dz) / length;
        return dot >= attack.arcDot();
    }

    /**
     * The box to gather candidates from, before {@link #covers} filters them.
     *
     * <p>Inflated by the reach in every horizontal direction and by the vertical extent, so it is a
     * superset of every shape above. Deliberately generous: a gathering box that is too small silently
     * loses victims the attack should have hit, and there is no test that can see that happen, whereas a
     * box that is too large only costs the filter a few more candidates.
     */
    public static AABB gatheringBox(WardenDragonAttack attack, Vec3 origin, double bbWidth) {
        double reach = attack.horizontalReach(bbWidth);
        double vertical = attack.verticalReach();
        return new AABB(origin.x - reach, origin.y - vertical, origin.z - reach,
                origin.x + reach, origin.y + vertical, origin.z + reach);
    }
}
