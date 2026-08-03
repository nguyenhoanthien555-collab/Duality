package com.ember.duality.capability;

import com.ember.duality.state.DualityState;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.util.INBTSerializable;
import net.minecraftforge.common.util.LazyOptional;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

public class PlayerDualityDataProvider implements ICapabilityProvider, ICapabilitySerializable<CompoundTag> {

    private final PlayerDualityDataImpl data = new PlayerDualityDataImpl();
    private final LazyOptional<PlayerDualityData> holder = LazyOptional.of(() -> data);

    @Nonnull
    @Override
    public <T> LazyOptional<T> getCapability(@Nonnull Capability<T> cap, @Nullable Direction side) {
        if (cap == DualityCapability.PLAYER_DUALITY_DATA) {
            return holder.cast();
        }
        return LazyOptional.empty();
    }

    @Override
    public CompoundTag serializeNBT() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("equipped", data.hasRelicEquipped());
        tag.putString("state", data.getActiveState() != null ? data.getActiveState().name() : "none");
        tag.putInt("corruption", data.getSoulCorruption());
        tag.putBoolean("msg", data.hasReceivedEquipMessage());
        tag.putBoolean("guide", data.hasReceivedGuideBook());
        tag.putInt("bal", data.getBalance());
        tag.putInt("balTimer", data.getBalanceBreakTimer());
        tag.putBoolean("balBreak", data.isBalanceBreakActive());
        tag.putLong("equinoxEnd", data.getEquinoxCooldownEnd());
        tag.putInt("rDeath", data.getRelicDeathCount());
        tag.putInt("rBoss", data.getRelicBossKills());
        tag.putInt("rKills", data.getRelicTotalKills());
        tag.putInt("rPerf", data.getRelicPerfectCount());
        tag.putInt("rBreak", data.getRelicBreakCount());
        return tag;
    }

    @Override
    public void deserializeNBT(CompoundTag tag) {
        data.setRelicEquipped(tag.getBoolean("equipped"));
        String s = tag.getString("state");
        data.setActiveState("none".equals(s) ? null : DualityState.valueOf(s));
        data.setSoulCorruption(tag.getInt("corruption"));
        if (tag.getBoolean("msg")) data.markEquipMessageReceived();
        if (tag.getBoolean("guide")) data.markGuideBookReceived();
        if (tag.contains("bal")) data.setBalance(tag.getInt("bal"));
        data.setBalanceBreakTimer(tag.getInt("balTimer"));
        data.setBalanceBreakActive(tag.getBoolean("balBreak"));
        data.setEquinoxCooldownEnd(tag.getLong("equinoxEnd"));
        if (tag.contains("rDeath")) data.setRelicDeathCount(tag.getInt("rDeath"));
        data.setRelicBossKills(tag.getInt("rBoss"));
        data.setRelicTotalKills(tag.getInt("rKills"));
        data.setRelicPerfectCount(tag.getInt("rPerf"));
        data.setRelicBreakCount(tag.getInt("rBreak"));
    }
}
