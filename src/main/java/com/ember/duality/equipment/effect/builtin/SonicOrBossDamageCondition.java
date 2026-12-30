package com.ember.duality.equipment.effect.builtin;

import com.ember.duality.Duality;
import com.ember.duality.boss.BossAPI;
import com.ember.duality.equipment.effect.EffectParams;
import com.ember.duality.equipment.effect.EquipmentCondition;
import com.ember.duality.equipment.effect.EquipmentEffectContext;
import com.ember.duality.threat.ThreatAPI;
import com.ember.duality.threat.ThreatTier;
import com.ember.duality.wardendragon.WardenDragonEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.warden.Warden;

import javax.annotation.Nonnull;

/**
 * Passes when an incoming hit is sonic damage (e.g. Warden / Warden Dragon sonic blasts)
 * or dealt by a Boss / Godlike encounter.
 */
public final class SonicOrBossDamageCondition implements EquipmentCondition {

    public static final ResourceLocation ID = new ResourceLocation(Duality.MOD_ID, "sonic_or_boss");
    public static final SonicOrBossDamageCondition INSTANCE = new SonicOrBossDamageCondition();

    private SonicOrBossDamageCondition() {
    }

    @Nonnull
    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public boolean test(@Nonnull EquipmentEffectContext context, @Nonnull EffectParams params) {
        DamageSource source = context.damageSource();
        if (source != null) {
            if (source.is(DamageTypes.SONIC_BOOM)) {
                return true;
            }
            if (source.getMsgId() != null && source.getMsgId().contains("sonic")) {
                return true;
            }
        }
        LivingEntity attacker = context.target();
        if (attacker == null) {
            return false;
        }
        if (attacker instanceof WardenDragonEntity || attacker instanceof Warden) {
            return true;
        }
        if (BossAPI.isBoss(attacker)) {
            return true;
        }
        return ThreatAPI.getTier(attacker) == ThreatTier.GODLIKE;
    }

    @Nonnull
    @Override
    public String describe(@Nonnull EffectParams params) {
        return "vs Sonic & Boss attacks";
    }
}
