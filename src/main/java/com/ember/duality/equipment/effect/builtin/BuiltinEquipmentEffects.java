package com.ember.duality.equipment.effect.builtin;

import com.ember.duality.Duality;
import com.ember.duality.equipment.effect.EquipmentConditionRegistry;
import com.ember.duality.equipment.effect.EquipmentEffectTypeRegistry;

/**
 * Single entry point that populates the equipment effect and condition registries.
 *
 * <p>Everything registered here is engine vocabulary, not content: these are the reusable verbs
 * that artifacts and relics compose. Adding an artifact should never require editing this class —
 * only adding a genuinely new kind of behaviour should.
 */
public final class BuiltinEquipmentEffects {

    private BuiltinEquipmentEffects() {
    }

    public static void registerAll() {
        EquipmentEffectTypeRegistry.register(AttributeEffectType.INSTANCE);
        EquipmentEffectTypeRegistry.register(ElementDamageEffectType.INSTANCE);
        EquipmentEffectTypeRegistry.register(ElementResistancePenaltyType.INSTANCE);
        EquipmentEffectTypeRegistry.register(ExperienceBonusEffectType.INSTANCE);
        EquipmentEffectTypeRegistry.register(IgniteEffectType.INSTANCE);
        EquipmentEffectTypeRegistry.register(MobEffectApplyType.INSTANCE);
        EquipmentEffectTypeRegistry.register(BonusDamageEffectType.INSTANCE);
        EquipmentEffectTypeRegistry.register(HealWearerEffectType.INSTANCE);
        EquipmentEffectTypeRegistry.register(HealingPenaltyEffectType.INSTANCE);
        EquipmentEffectTypeRegistry.register(DamageScaleEffectType.INSTANCE);
        EquipmentEffectTypeRegistry.register(MarkStateEffectType.INSTANCE);
        EquipmentEffectTypeRegistry.register(StackingProcEffectType.INSTANCE);
        EquipmentEffectTypeRegistry.register(ThresholdWardEffectType.INSTANCE);
        EquipmentEffectTypeRegistry.register(ManaRestoreEffectType.INSTANCE);
        EquipmentEffectTypeRegistry.register(ApplyElementEffectType.INSTANCE);
        EquipmentEffectTypeRegistry.register(MaxManaBonusEffectType.INSTANCE);
        EquipmentEffectTypeRegistry.register(FlatMaxManaBonusEffectType.INSTANCE);
        EquipmentEffectTypeRegistry.register(ManaRegenBonusEffectType.INSTANCE);
        EquipmentEffectTypeRegistry.register(ChannelStabilityEffectType.INSTANCE);
        EquipmentEffectTypeRegistry.register(DebuffDurationBonusEffectType.INSTANCE);
        EquipmentEffectTypeRegistry.register(CooldownReductionEffectType.INSTANCE);
        EquipmentEffectTypeRegistry.register(ArmorPierceEffectType.INSTANCE);
        EquipmentEffectTypeRegistry.register(AmbientSparkleEffectType.INSTANCE);

        EquipmentConditionRegistry.register(ChanceCondition.INSTANCE);
        EquipmentConditionRegistry.register(MobTypeCondition.INSTANCE);
        EquipmentConditionRegistry.register(StateActiveCondition.INSTANCE);
        EquipmentConditionRegistry.register(HealthBelowCondition.INSTANCE);
        EquipmentConditionRegistry.register(TargetHealthCondition.INSTANCE);
        EquipmentConditionRegistry.register(HostileAttackerCondition.INSTANCE);
        EquipmentConditionRegistry.register(SonicOrBossDamageCondition.INSTANCE);
        EquipmentConditionRegistry.register(TargetHasEffectCondition.INSTANCE);

        Duality.LOGGER.debug("BuiltinEquipmentEffects: {} effect types, {} conditions",
                EquipmentEffectTypeRegistry.size(), EquipmentConditionRegistry.size());
    }
}
