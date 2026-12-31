package com.ember.duality.equipment;

import com.ember.duality.Duality;
import com.ember.duality.alignment.AlignmentAudit;
import com.ember.duality.equipment.effect.EquipmentConditionRegistry;
import com.ember.duality.equipment.effect.EquipmentEffectTypeRegistry;
import com.ember.duality.equipment.effect.builtin.BuiltinEquipmentEffects;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

/**
 * Lifecycle owner for the equipment effect engine.
 *
 * <p>The engine's vocabulary — effect types and conditions — is registered here and then frozen, so
 * a late registration from unrelated code fails loudly at startup instead of producing an item whose
 * behaviour depends on class-load order.
 *
 * <p>Effect resolution itself stays lazy: {@link EquipmentProfileLookup} resolves a profile the
 * first time an item is polled, which is long after setup. That keeps this hook independent of the
 * order in which profile registration handlers run.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class EquipmentSetup {

    private EquipmentSetup() {
    }

    @SubscribeEvent
    public static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            BuiltinEquipmentEffects.registerAll();
            EquipmentEffectTypeRegistry.freeze();
            EquipmentConditionRegistry.freeze();
            EquipmentProfileLookup.invalidate();
            com.ember.duality.staffscythe.EquinoxStaffScytheItem.setChannelStabilityProvider(
                    EquipmentEffectEngine::hasChannelStability);
            Duality.LOGGER.info("Equipment effect engine ready: {} effect types, {} conditions",
                    EquipmentEffectTypeRegistry.size(), EquipmentConditionRegistry.size());
            // Enqueued work runs after every setup handler has registered its profiles, so the audit
            // sees the complete registries regardless of handler order.
            AlignmentAudit.runAndLog();
        });
    }
}
