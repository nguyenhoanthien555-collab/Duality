package com.ember.duality.elite;

import com.ember.duality.Duality;
import com.ember.duality.mob.rarity.MobRarity;
import com.ember.duality.mob.rarity.MobRarityManager;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Duality.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class EliteExperienceHandler {

    static {
        Duality.LOGGER.info("======================================");
        Duality.LOGGER.info("EliteExperienceHandler CLASS LOADED");
        Duality.LOGGER.info("======================================");
    }

    private EliteExperienceHandler() {}

    @SubscribeEvent
    public static void onExperienceDrop(LivingExperienceDropEvent event) {

        Duality.LOGGER.info("LivingExperienceDropEvent FIRED!");

        LivingEntity entity = event.getEntity();

        if (entity.level().isClientSide()) {
            return;
        }

        MobRarity rarity = MobRarityManager.getRarity(entity);

        if (rarity == null) {
            Duality.LOGGER.info("Mob has no rarity.");
            return;
        }

        int originalXP = event.getDroppedExperience();

        double multiplier = switch (rarity) {
            case COMMON -> 1.0;
            case UNCOMMON -> 1.5;
            case RARE -> 2.0;
            case EPIC -> 3.0;
            case LEGENDARY -> 4.5;
            case GODLIKE -> 5.0;
        };

        int newXP = Math.max(1, (int) Math.round(originalXP * multiplier));

        event.setDroppedExperience(newXP);

        Duality.LOGGER.info(
                "[XP] {} | {} -> {} | {}",
                entity.getType(),
                originalXP,
                newXP,
                rarity
        );
    }
}