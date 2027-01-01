package com.ember.duality.wardendragon;

import net.minecraft.world.phys.Vec3;

/**
 * Anatomical multi-part hitbox zones covering the full sculpted Warden Dragon body
 * (~7.4m tall, ~15.4m long, ~13.8m wingspan at {@link WardenDragonEntity#RENDER_SCALE}).
 *
 * <p>Kept pure and Minecraft-bootstrap-free so every zone's damage multiplier, Sonic Poise
 * multiplier, armor tier, dimensions, and world-space rotation relative to {@code yBodyRot}
 * can be verified headlessly in unit tests.
 *
 * <p>Coordinate convention matches {@link WardenDragonHitVolume#mouthOrigin} and the G1 mesh
 * facing transform ({@code -yBodyRot} around {@code +Y}):
 * <ul>
 *   <li>{@code forward = (-sin(yBodyRot), 0, cos(yBodyRot))}</li>
 *   <li>{@code right   = (cos(yBodyRot), 0, sin(yBodyRot))} (matches rendered {@code _R} side;
 *       negative right matches rendered {@code _L} side)</li>
 *   <li>{@code up      = (0, 1, 0)} (bottom-Y offset of the part AABB above the dragon's feet)</li>
 * </ul>
 */
public enum WardenDragonPartZone {

    /** Exposed skull & sonic maw: prime high-risk weakpoint. */
    HEAD("head", 5.8D, 2.6D, 0.0D, 3.4F, 3.0F, 1.45F, 1.40F, ArmorTier.WEAKPOINT),

    /** Exposed glowing sculk ribcage & heart under the torso: prime melee weakpoint, amplified during Core Vent. */
    BELLY("belly", 1.2D, 0.6D, 0.0D, 3.8F, 2.6F, 1.35F, 1.50F, ArmorTier.WEAKPOINT),

    /** Thick muscular neck bridging torso and skull. */
    NECK("neck", 3.6D, 3.2D, 0.0D, 2.8F, 2.6F, 1.10F, 1.10F, ArmorTier.NORMAL),

    /** Heavily armored dorsal sculk spine plates. */
    BACK_PLATES("back_plates", -0.6D, 5.0D, 0.0D, 4.4F, 2.6F, 0.60F, 0.55F, ArmorTier.ARMORED),

    /** Armored left wing membrane and bone spar. */
    WING_L("wing_l", 0.4D, 4.0D, -5.0D, 3.8F, 3.0F, 0.75F, 0.75F, ArmorTier.ARMORED),

    /** Armored right wing membrane and bone spar. */
    WING_R("wing_r", 0.4D, 4.0D, 5.0D, 3.8F, 3.0F, 0.75F, 0.75F, ArmorTier.ARMORED),

    /** Thick armored tail base. */
    TAIL_BASE("tail_base", -4.6D, 2.0D, 0.0D, 3.0F, 2.4F, 0.65F, 0.60F, ArmorTier.ARMORED),

    /** Armored tail whip end. */
    TAIL_TIP("tail_tip", -7.8D, 1.4D, 0.0D, 2.6F, 2.0F, 0.60F, 0.55F, ArmorTier.ARMORED);

    /** Feedback & armor classification for hit audio, particles, and combat feel. */
    public enum ArmorTier {
        WEAKPOINT,
        NORMAL,
        ARMORED
    }

    private final String partName;
    private final double forwardOffset;
    private final double upOffset;
    private final double rightOffset;
    private final float width;
    private final float height;
    private final float damageMultiplier;
    private final float poiseMultiplier;
    private final ArmorTier armorTier;

    WardenDragonPartZone(String partName,
                         double forwardOffset,
                         double upOffset,
                         double rightOffset,
                         float width,
                         float height,
                         float damageMultiplier,
                         float poiseMultiplier,
                         ArmorTier armorTier) {
        this.partName = partName;
        this.forwardOffset = forwardOffset;
        this.upOffset = upOffset;
        this.rightOffset = rightOffset;
        this.width = width;
        this.height = height;
        this.damageMultiplier = damageMultiplier;
        this.poiseMultiplier = poiseMultiplier;
        this.armorTier = armorTier;
    }

    public String partName() {
        return this.partName;
    }

    public double forwardOffset() {
        return this.forwardOffset;
    }

    public double upOffset() {
        return this.upOffset;
    }

    public double rightOffset() {
        return this.rightOffset;
    }

    public float width() {
        return this.width;
    }

    public float height() {
        return this.height;
    }

    public float damageMultiplier() {
        return this.damageMultiplier;
    }

    public float poiseMultiplier() {
        return this.poiseMultiplier;
    }

    public ArmorTier armorTier() {
        return this.armorTier;
    }

    public boolean isWeakpoint() {
        return this.armorTier == ArmorTier.WEAKPOINT;
    }

    public boolean isArmored() {
        return this.armorTier == ArmorTier.ARMORED;
    }

    /** World X coordinate of this zone's bottom-center for a dragon at {@code baseX} facing {@code bodyYawDegrees}. */
    public double worldX(double baseX, float bodyYawDegrees) {
        double rad = Math.toRadians(bodyYawDegrees);
        double forwardX = -Math.sin(rad);
        double rightX = Math.cos(rad);
        return baseX + forwardX * this.forwardOffset + rightX * this.rightOffset;
    }

    /** World Y coordinate (AABB minY) of this zone for a dragon at {@code baseY}. */
    public double worldY(double baseY) {
        return baseY + this.upOffset;
    }

    /** World Z coordinate of this zone's bottom-center for a dragon at {@code baseZ} facing {@code bodyYawDegrees}. */
    public double worldZ(double baseZ, float bodyYawDegrees) {
        double rad = Math.toRadians(bodyYawDegrees);
        double forwardZ = Math.cos(rad);
        double rightZ = Math.sin(rad);
        return baseZ + forwardZ * this.forwardOffset + rightZ * this.rightOffset;
    }

    /** World-space position of this zone's bottom-center relative to {@code base} and {@code bodyYawDegrees}. */
    public Vec3 worldPosition(Vec3 base, float bodyYawDegrees) {
        return new Vec3(
                this.worldX(base.x, bodyYawDegrees),
                this.worldY(base.y),
                this.worldZ(base.z, bodyYawDegrees));
    }
}
