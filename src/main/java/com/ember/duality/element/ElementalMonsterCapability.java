package com.ember.duality.element;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.util.INBTSerializable;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Capability for elemental state on monsters.
 *
 * This is the core data structure for Elemental Monster system.
 * All elemental state mutations for monsters flow through this capability.
 *
 * The capability is attached to LivingEntity instances that qualify as Elemental Monsters
 * (determined by MobRarity or custom logic).
 */
public class ElementalMonsterCapability implements INBTSerializable<CompoundTag> {

    public static final String TAG_ELEMENT = "duality:monster_element";
    public static final String TAG_INTENSITY = "duality:monster_intensity";
    public static final String TAG_DURATION = "duality:monster_duration";
    public static final String TAG_SOURCE = "duality:monster_source";
    public static final String TAG_STATE = "duality:monster_state";
    public static final String TAG_LAST_CAST = "duality:monster_last_cast";
    public static final String TAG_COOLDOWN_MULTIPLIER = "duality:monster_cooldown_mult";

    private ResourceLocation elementId;
    private int intensity = 1;
    private int durationTicks = 0;
    private String source = "";
    private String state = "NORMAL";
    private long lastCastTick = 0;
    private float cooldownMultiplier = 1.5f; // Default monster multiplier

    // For public API
    private LivingEntity entity;

    public ElementalMonsterCapability() {
        // Default constructor for serialization
    }

    public ElementalMonsterCapability(LivingEntity entity) {
        this.entity = entity;
    }

    public ResourceLocation getElementId() {
        return elementId;
    }

    public int getIntensity() {
        return intensity;
    }

    public int getDurationTicks() {
        return durationTicks;
    }

    public String getState() {
        return state;
    }

    public float getCooldownMultiplier() {
        return cooldownMultiplier;
    }

    public void setElement(ResourceLocation elementId) {
        this.elementId = elementId;
        if (entity != null) {
            ElementalMonsterCapability.syncToClient(entity);
        }
    }

    public void setIntensity(int intensity) {
        this.intensity = Math.max(1, intensity);
        if (entity != null) {
            ElementalMonsterCapability.syncToClient(entity);
        }
    }

    public void setDuration(int durationTicks) {
        this.durationTicks = Math.max(0, durationTicks);
        if (entity != null) {
            ElementalMonsterCapability.syncToClient(entity);
        }
    }

    public void setState(String state) {
        this.state = state;
        if (entity != null) {
            ElementalMonsterCapability.syncToClient(entity);
        }
    }

    public void setCooldownMultiplier(float multiplier) {
        this.cooldownMultiplier = Math.max(1.0f, multiplier);
    }

    public boolean hasElement() {
        return elementId != null;
    }

    public void clear() {
        this.elementId = null;
        this.intensity = 1;
        this.durationTicks = 0;
        this.state = "NORMAL";
        this.lastCastTick = 0;
        if (entity != null) {
            ElementalMonsterCapability.syncToClient(entity);
        }
    }

    // NBT serialization
    @Override
    public CompoundTag serializeNBT() {
        CompoundTag tag = new CompoundTag();
        if (elementId != null) {
            tag.putString(TAG_ELEMENT, elementId.toString());
        }
        tag.putInt(TAG_INTENSITY, intensity);
        tag.putInt(TAG_DURATION, durationTicks);
        tag.putString(TAG_STATE, state);
        tag.putFloat(TAG_COOLDOWN_MULTIPLIER, cooldownMultiplier);
        tag.putLong(TAG_LAST_CAST, lastCastTick);
        return tag;
    }

    @Override
    public void deserializeNBT(CompoundTag tag) {
        if (tag.contains(TAG_ELEMENT)) {
            elementId = ResourceLocation.tryParse(tag.getString(TAG_ELEMENT));
        }
        intensity = tag.getInt(TAG_INTENSITY);
        durationTicks = tag.getInt(TAG_DURATION);
        state = tag.getString(TAG_STATE);
        cooldownMultiplier = tag.getFloat(TAG_COOLDOWN_MULTIPLIER);
        lastCastTick = tag.getLong(TAG_LAST_CAST);
    }

    // Client sync helper
    private static void syncToClient(LivingEntity entity) {
        if (entity.level().isClientSide()) return;

        // This would trigger a packet sync in a real implementation
        // For now, we rely on existing ElementManager sync mechanism
    }
}