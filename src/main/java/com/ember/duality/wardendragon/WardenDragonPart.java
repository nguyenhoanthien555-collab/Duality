package com.ember.duality.wardendragon;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.entity.PartEntity;

import javax.annotation.Nullable;

/**
 * One Forge {@link PartEntity} sub-hitbox of the {@link WardenDragonEntity}, bound to a
 * {@link WardenDragonPartZone}. Routes all incoming hits to
 * {@link WardenDragonEntity#hurtPart(WardenDragonPart, DamageSource, float)} so hitting exposed
 * weakpoints ({@code HEAD}, {@code BELLY}) deals amplified damage &amp; poise while thick dorsal
 * plates, wings, and tail scales mitigate damage with heavy metallic scale feedback.
 */
public class WardenDragonPart extends PartEntity<WardenDragonEntity> {

    private final WardenDragonPartZone zone;
    private final EntityDimensions size;

    public WardenDragonPart(WardenDragonEntity parent, WardenDragonPartZone zone) {
        super(parent);
        this.zone = zone;
        this.size = EntityDimensions.scalable(zone.width(), zone.height());
        this.refreshDimensions();
    }

    public WardenDragonPartZone zone() {
        return this.zone;
    }

    @Override
    protected void defineSynchedData() {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    @Nullable
    public ItemStack getPickResult() {
        return this.getParent().getPickResult();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return !this.isInvulnerableTo(source) && this.getParent().hurtPart(this, source, amount);
    }

    @Override
    public boolean is(Entity entity) {
        return this == entity || this.getParent() == entity;
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return this.size;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
