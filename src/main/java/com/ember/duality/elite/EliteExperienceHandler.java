package com.ember.duality.elite;

import com.ember.duality.Duality;
import com.ember.duality.mob.rarity.MobRarity;
import com.ember.duality.mob.rarity.MobRarityManager;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Scales dropped experience by the dying mob's rarity tier.
 *
 * <p>Sprint 36: this class was carrying development scaffolding into production — a class-load
 * banner in a static block and two info-level logs that fired on every single XP drop in the
 * world. It also branched on {@code rarity == null}, which
 * {@link MobRarityManager#getRarity(LivingEntity)} never returns; it falls back to
 * {@link MobRarity#COMMON}. That branch was unreachable and the "Mob has no rarity" line it
 * logged could never appear.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class EliteExperienceHandler {

    private EliteExperienceHandler() {}

    @SubscribeEvent
    public static void onExperienceDrop(LivingExperienceDropEvent event) {
        LivingEntity entity = event.getEntity();

        if (entity.level().isClientSide()) {
            return;
        }

        int originalXP = event.getDroppedExperience();

        // A mob that was already dropping nothing must keep dropping nothing. The multiplier below
        // is floored at 1, so without this guard every zero-XP drop — baby mobs, animals killed
        // without a player kill credit, mobs from spawners past their XP cap — would be handed a
        // point of experience that vanilla never intended to give.
        if (originalXP <= 0) {
            return;
        }

        MobRarity rarity = MobRarityManager.getRarity(entity);

        // Common is the fallback for any untagged mob, i.e. the overwhelming majority of kills.
        // Multiplying by 1.0 and re-setting the same value is pure overhead on that path.
        if (rarity == MobRarity.COMMON) {
            return;
        }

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

        Duality.LOGGER.debug(
                "[XP] {} | {} -> {} | {}",
                entity.getType(),
                originalXP,
                newXP,
                rarity
        );
    }
}