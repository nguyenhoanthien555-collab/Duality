package com.ember.duality.mob.rarity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

public final class MobRarityManager {

    private static final String TAG_RARITY = "duality_rarity";
    private static final String TAG_SOULS = "duality_souls";
    private static final String TAG_ROLLED = "duality_rarity_rolled";

    public static boolean hasRarity(LivingEntity entity) {
        CompoundTag pdata = entity.getPersistentData();
        return pdata.contains(TAG_RARITY) && pdata.getBoolean(TAG_ROLLED);
    }

    public static MobRarity getRarity(LivingEntity entity) {
        CompoundTag pdata = entity.getPersistentData();
        if (!pdata.contains(TAG_RARITY)) return MobRarity.COMMON;
        try {
            return MobRarity.valueOf(pdata.getString(TAG_RARITY));
        } catch (IllegalArgumentException e) {
            return MobRarity.COMMON;
        }
    }

    public static void setRarity(LivingEntity entity, MobRarity rarity) {
        CompoundTag pdata = entity.getPersistentData();
        pdata.putString(TAG_RARITY, rarity.name());
        pdata.putBoolean(TAG_ROLLED, true);
    }

    public static int getSouls(LivingEntity entity) {
        CompoundTag pdata = entity.getPersistentData();
        return pdata.getInt(TAG_SOULS);
    }

    public static void setSouls(LivingEntity entity, int souls) {
        entity.getPersistentData().putInt(TAG_SOULS, souls);
    }

    public static void addSouls(LivingEntity entity, int souls) {
        setSouls(entity, getSouls(entity) + souls);
    }
}
