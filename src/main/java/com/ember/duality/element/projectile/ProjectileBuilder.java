package com.ember.duality.element.projectile;

import com.ember.duality.element.projectile.client.ProjectileRenderType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Fluent builder pattern for constructing immutable {@link ProjectileDefinition} instances.
 */
public final class ProjectileBuilder {

    private final ResourceLocation id;
    private Component displayName;
    private double speed = 1.5;
    private double gravity = 0.03;
    private double drag = 0.01;
    private int lifetime = 100;
    private float hitboxSize = 0.35f;
    private int pierce = 0;
    private int ricochet = 0;
    private double homingStrength = 0.0;
    private MovementType movementType = MovementType.NORMAL;
    private ResourceLocation trailParticle;
    private ResourceLocation impactParticle;
    private ResourceLocation travelSound;
    private ResourceLocation impactSound;
    private ProjectileRenderType renderType = ProjectileRenderType.SPRITE;
    private final List<String> tags = new ArrayList<>();
    private CompoundTag metadata = new CompoundTag();

    public ProjectileBuilder(@Nonnull ResourceLocation id) {
        this.id = Objects.requireNonNull(id, "ID cannot be null");
        this.displayName = Component.literal(id.getPath());
    }

    public ProjectileBuilder displayName(@Nonnull Component displayName) {
        this.displayName = Objects.requireNonNull(displayName);
        return this;
    }

    public ProjectileBuilder speed(double speed) {
        this.speed = Math.max(0.1, speed);
        return this;
    }

    public ProjectileBuilder gravity(double gravity) {
        this.gravity = gravity;
        return this;
    }

    public ProjectileBuilder drag(double drag) {
        this.drag = Math.max(0.0, Math.min(1.0, drag));
        return this;
    }

    public ProjectileBuilder lifetime(int lifetime) {
        this.lifetime = Math.max(1, lifetime);
        return this;
    }

    public ProjectileBuilder hitboxSize(float hitboxSize) {
        this.hitboxSize = Math.max(0.1f, hitboxSize);
        return this;
    }

    public ProjectileBuilder pierce(int pierce) {
        this.pierce = Math.max(0, pierce);
        return this;
    }

    public ProjectileBuilder ricochet(int ricochet) {
        this.ricochet = Math.max(0, ricochet);
        return this;
    }

    public ProjectileBuilder homingStrength(double homingStrength) {
        this.homingStrength = Math.max(0.0, homingStrength);
        return this;
    }

    public ProjectileBuilder movementType(@Nonnull MovementType movementType) {
        this.movementType = Objects.requireNonNull(movementType);
        return this;
    }

    public ProjectileBuilder trailParticle(@Nullable ResourceLocation trailParticle) {
        this.trailParticle = trailParticle;
        return this;
    }

    public ProjectileBuilder impactParticle(@Nullable ResourceLocation impactParticle) {
        this.impactParticle = impactParticle;
        return this;
    }

    public ProjectileBuilder travelSound(@Nullable ResourceLocation travelSound) {
        this.travelSound = travelSound;
        return this;
    }

    public ProjectileBuilder impactSound(@Nullable ResourceLocation impactSound) {
        this.impactSound = impactSound;
        return this;
    }

    public ProjectileBuilder renderType(@Nonnull ProjectileRenderType renderType) {
        this.renderType = Objects.requireNonNull(renderType);
        return this;
    }

    public ProjectileBuilder addTag(@Nonnull String tag) {
        if (tag != null && !tag.isBlank()) this.tags.add(tag);
        return this;
    }

    public ProjectileBuilder metadata(@Nullable CompoundTag metadata) {
        this.metadata = metadata == null ? new CompoundTag() : metadata.copy();
        return this;
    }

    public ProjectileDefinition build() {
        return new ProjectileDefinition(
                id, displayName, speed, gravity, drag, lifetime, hitboxSize,
                pierce, ricochet, homingStrength, movementType, trailParticle,
                impactParticle, travelSound, impactSound, renderType, tags, metadata
        );
    }
}
