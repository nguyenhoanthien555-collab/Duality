package com.ember.duality.element.skill.circle;

import com.ember.duality.element.skill.ElementSkill;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Objects;

/**
 * Where a spell circle is pinned in the world, resolved once on the server at the moment a cast begins.
 *
 * <p>Resolving once matters for correctness as well as for looks. {@code SkillTargetSelector} re-runs
 * its aim raycast when an AREA skill finally resolves, so a twenty-tick channel used to land wherever
 * the caster happened to be looking at the end. A circle drawn on the ground promises the area it
 * covers; the same anchor is therefore threaded into the skill context and reused by target selection,
 * making the telegraph and the hit the same place.
 *
 * <p>Always computed from the server's view of the caster. The client sends nothing but a charm slot
 * index, and receives the anchor back as a fact.
 */
public record SpellCircleAnchor(
        @Nonnull Vec3 position,
        float yaw,
        float pitch,
        @Nonnull SpellCirclePlane plane,
        float radius
) {
    private static final String KEY_X = "x";
    private static final String KEY_Y = "y";
    private static final String KEY_Z = "z";
    private static final String KEY_YAW = "yaw";
    private static final String KEY_PITCH = "pitch";
    private static final String KEY_PLANE = "plane";
    private static final String KEY_RADIUS = "radius";

    /**
     * Distance in front of the caster's eyes for an upright circle, in blocks. Clear of the crosshair,
     * still on screen.
     *
     * <p>Public because the client re-derives an upright circle's placement from the live caster each
     * frame, so the two must agree on reach. Only the placement of a purely visual plane is involved:
     * upright circles telegraph SINGLE, PROJECTILE, CONE and LINE casts, none of which resolve targets
     * from the anchor.
     *
     * <p>Reach and radius are a pair, and what they decide together is how much of the screen a Sigil
     * covers. At the original 1.1 radius held 0.9 blocks from the eye an upright circle subtended about
     * a hundred degrees — wider than the field of view is tall, so a cone Sigil blanked the fight it was
     * aimed at. Pushing it out and drawing it smaller keeps the whole inscription on screen and legible
     * while leaving the world behind it visible. Tier identity is carried by the circle's complexity,
     * which is unchanged, not by how much of the view it fills.
     */
    public static final double VERTICAL_REACH = 1.75;
    /**
     * Upright circles are hand-sized rather than area-sized: they telegraph a cast, not a footprint.
     *
     * <p>Public for the same reason as {@link #MIN_RADIUS}: with {@link #VERTICAL_REACH} it fixes the
     * angular size of every upright circle, which is a readability contract rather than a detail.
     *
     * @see #VERTICAL_REACH
     */
    public static final float VERTICAL_RADIUS = 0.85f;
    /**
     * Bounds a ground circle's authored radius is clamped into, in blocks.
     *
     * <p>Public because they are the contract a skill definition has to satisfy for its drawn circle to
     * be its hit box: a radius outside this range is silently clamped here while AREA targeting keeps the
     * authored value, so centre-equals-hitbox would quietly stop holding. Read-only constants — nothing
     * outside this class resolves an anchor.
     */
    public static final float MIN_RADIUS = 1.4f;
    /** @see #MIN_RADIUS */
    public static final float MAX_RADIUS = 16.0f;
    private static final double DEFAULT_AIM_RANGE = 16.0;

    public SpellCircleAnchor {
        Objects.requireNonNull(position, "Anchor position cannot be null");
        Objects.requireNonNull(plane, "Anchor plane cannot be null");
        radius = Math.max(0.1f, Math.min(MAX_RADIUS, radius));
    }

    /**
     * Lift applied to ground circles at render time, in blocks: enough to clear z-fighting with the
     * ground, small enough to read as painted on.
     *
     * <p>Deliberately not baked into {@link #position()}. The anchor is also the AREA target origin, and
     * nudging that upward would silently shift the hit box; the offset is presentation only.
     */
    public static final double GROUND_RENDER_LIFT = 0.06;

    /**
     * Resolves the anchor for a cast about to start.
     *
     * <p>The ground branch mirrors {@code SkillTargetSelector}'s AREA resolution exactly — an explicit
     * target's position first, otherwise the same collider clip along the caster's aim — so the anchor
     * and the eventual target box agree by construction rather than by coincidence.
     *
     * @param target the cast's explicit target, when it has one; AI casts usually do, player casts usually do not
     */
    @Nonnull
    public static SpellCircleAnchor resolve(@Nonnull LivingEntity caster, @Nonnull ElementSkill skill,
                                            @Nullable LivingEntity target) {
        Objects.requireNonNull(caster, "Caster cannot be null");
        Objects.requireNonNull(skill, "Skill cannot be null");

        SpellCirclePlane plane = SpellCirclePlane.forTargetMode(skill.getTargetMode());
        float yaw = caster.getYRot();
        float pitch = caster.getXRot();

        return switch (plane) {
            case GROUND_AIM -> new SpellCircleAnchor(
                    groundOrigin(caster, skill, target), yaw, pitch, plane, areaRadius(skill));
            case GROUND_CASTER -> new SpellCircleAnchor(
                    caster.position(), yaw, pitch, plane, areaRadius(skill));
            case VERTICAL_AIM -> new SpellCircleAnchor(
                    caster.getEyePosition().add(caster.getLookAngle().scale(VERTICAL_REACH)),
                    yaw, pitch, plane, VERTICAL_RADIUS);
        };
    }

    /** Centre of a ground circle: an explicit target if the cast has one, else where the caster is aiming. */
    private static Vec3 groundOrigin(@Nonnull LivingEntity caster, @Nonnull ElementSkill skill,
                                     @Nullable LivingEntity target) {
        return target != null ? target.position() : aimPoint(caster, skill);
    }

    /** Ground point the caster is aiming at, or the end of their reach when nothing is in the way. */
    private static Vec3 aimPoint(@Nonnull LivingEntity caster, @Nonnull ElementSkill skill) {
        double range = skill.getRange() > 0.0 ? skill.getRange() : DEFAULT_AIM_RANGE;
        Vec3 eye = caster.getEyePosition();
        Vec3 end = eye.add(caster.getLookAngle().scale(range));
        BlockHitResult hit = caster.level().clip(new ClipContext(
                eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.SOURCE_ONLY, caster));
        return hit.getType() != HitResult.Type.MISS ? hit.getLocation() : end;
    }

    /** Circle radius for a ground circle: the skill's own area, floored so tiny areas stay legible. */
    private static float areaRadius(@Nonnull ElementSkill skill) {
        double authored = skill.getRadius();
        if (authored <= 0.0) authored = 2.0;
        return (float) Math.max(MIN_RADIUS, Math.min(MAX_RADIUS, authored));
    }

    @Nonnull
    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putDouble(KEY_X, position.x);
        tag.putDouble(KEY_Y, position.y);
        tag.putDouble(KEY_Z, position.z);
        tag.putFloat(KEY_YAW, yaw);
        tag.putFloat(KEY_PITCH, pitch);
        tag.putInt(KEY_PLANE, plane.ordinal());
        tag.putFloat(KEY_RADIUS, radius);
        return tag;
    }

    @Nullable
    public static SpellCircleAnchor fromTag(@Nullable CompoundTag tag) {
        if (tag == null || !tag.contains(KEY_X) || !tag.contains(KEY_PLANE)) return null;
        return new SpellCircleAnchor(
                new Vec3(tag.getDouble(KEY_X), tag.getDouble(KEY_Y), tag.getDouble(KEY_Z)),
                tag.getFloat(KEY_YAW),
                tag.getFloat(KEY_PITCH),
                SpellCirclePlane.byIndex(tag.getInt(KEY_PLANE)),
                tag.getFloat(KEY_RADIUS)
        );
    }
}
