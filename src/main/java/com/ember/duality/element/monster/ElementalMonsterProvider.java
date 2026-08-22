package com.ember.duality.element.monster;

import com.ember.duality.element.ElementalMonsterCapability;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.util.LazyOptional;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Attaches and persists one {@link ElementalMonsterCapability} per monster.
 *
 * <p>Mirrors {@link com.ember.duality.capability.PlayerDualityDataProvider}, the mod's existing
 * capability-provider shape, so monster data serializes on the same Forge path player data does. The one
 * difference is that the owning entity is handed to the capability at construction: without the owner a
 * mutation cannot mark itself dirty for synchronization.
 */
public class ElementalMonsterProvider implements ICapabilityProvider, ICapabilitySerializable<CompoundTag> {

    private final ElementalMonsterCapability data;
    private final LazyOptional<ElementalMonsterCapability> holder;

    public ElementalMonsterProvider(@Nullable LivingEntity owner) {
        this.data = new ElementalMonsterCapability(owner);
        this.holder = LazyOptional.of(() -> data);
    }

    @Nonnull
    @Override
    public <T> LazyOptional<T> getCapability(@Nonnull Capability<T> cap, @Nullable Direction side) {
        if (cap == ElementalMonsterCapability.ELEMENTAL_MONSTER) {
            return holder.cast();
        }
        return LazyOptional.empty();
    }

    @Override
    public CompoundTag serializeNBT() {
        return data.serializeNBT();
    }

    @Override
    public void deserializeNBT(CompoundTag tag) {
        data.deserializeNBT(tag);
    }

    /** Releases the capability handle. Called when the owning entity is discarded. */
    public void invalidate() {
        holder.invalidate();
    }
}
