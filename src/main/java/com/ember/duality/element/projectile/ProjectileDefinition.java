package com.ember.duality.element.projectile;

import com.ember.duality.element.projectile.client.ProjectileRenderType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Immutable definition configuring physical, collision, visual, and movement characteristics of a projectile.
 */
public final class ProjectileDefinition {

    private final ResourceLocation id;
    private final Component displayName;
    private final double speed;
    private final double gravity;
    private final double drag;
    private final int lifetime;
    private final float hitboxSize;
    private final int pierce;
    private final int ricochet;
    private final double homingStrength;
    private final MovementType movementType;
    private final ResourceLocation trailParticle;
    private final ResourceLocation impactParticle;
    private final ResourceLocation travelSound;
    private final ResourceLocation impactSound;
    private final ProjectileRenderType renderType;
    private final List<String> tags;
    private final CompoundTag metadata;

    ProjectileDefinition(
            @Nonnull ResourceLocation id,
            @Nonnull Component displayName,
            double speed,
            double gravity,
            double drag,
            int lifetime,
            float hitboxSize,
            int pierce,
            int ricochet,
            double homingStrength,
            @Nonnull MovementType movementType,
            @Nullable ResourceLocation trailParticle,
            @Nullable ResourceLocation impactParticle,
            @Nullable ResourceLocation travelSound,
            @Nullable ResourceLocation impactSound,
            @Nonnull ProjectileRenderType renderType,
            @Nullable List<String> tags,
            @Nullable CompoundTag metadata
    ) {
        this.id = Objects.requireNonNull(id, "Projectile ID cannot be null");
        this.displayName = Objects.requireNonNull(displayName, "Display Name cannot be null");
        this.speed = Math.max(0.1, speed);
        this.gravity = gravity;
        this.drag = Math.max(0.0, Math.min(1.0, drag));
        this.lifetime = Math.max(1, lifetime);
        this.hitboxSize = Math.max(0.1f, hitboxSize);
        this.pierce = Math.max(0, pierce);
        this.ricochet = Math.max(0, ricochet);
        this.homingStrength = Math.max(0.0, homingStrength);
        this.movementType = Objects.requireNonNull(movementType, "Movement type cannot be null");
        this.trailParticle = trailParticle;
        this.impactParticle = impactParticle;
        this.travelSound = travelSound;
        this.impactSound = impactSound;
        this.renderType = Objects.requireNonNull(renderType, "Render type cannot be null");
        this.tags = tags == null ? Collections.emptyList() : Collections.unmodifiableList(tags);
        this.metadata = metadata == null ? new CompoundTag() : metadata.copy();
    }

    public ResourceLocation getId() { return id; }
    public Component getDisplayName() { return displayName; }
    public double getSpeed() { return speed; }
    public double getGravity() { return gravity; }
    public double getDrag() { return drag; }
    public int getLifetime() { return lifetime; }
    public float getHitboxSize() { return hitboxSize; }
    public int getPierce() { return pierce; }
    public int getRicochet() { return ricochet; }
    public double getHomingStrength() { return homingStrength; }
    public MovementType getMovementType() { return movementType; }
    public ResourceLocation getTrailParticle() { return trailParticle; }
    public ResourceLocation getImpactParticle() { return impactParticle; }
    public ResourceLocation getTravelSound() { return travelSound; }
    public ResourceLocation getImpactSound() { return impactSound; }
    public ProjectileRenderType getRenderType() { return renderType; }
    public List<String> getTags() { return tags; }
    public CompoundTag getMetadata() { return metadata.copy(); }
}
