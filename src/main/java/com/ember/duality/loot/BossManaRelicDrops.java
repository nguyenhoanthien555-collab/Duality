package com.ember.duality.loot;

import com.ember.duality.Duality;
import com.ember.duality.registry.ModItems;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * High-tier vanilla boss drop handler for {@code duality:ironwill_medallion}
 * (strictly boss-only per v4.5.0 tiered acquisition — never craftable, never in common chests).
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class BossManaRelicDrops {

    private BossManaRelicDrops() {}

    @SubscribeEvent
    public static void onBossDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        var entity = event.getEntity();
        float chance;
        if (entity instanceof WitherBoss) {
            chance = 0.45F;
        } else if (entity instanceof EnderDragon) {
            chance = 0.65F;
        } else {
            return;
        }
        if (entity.level().random.nextFloat() < chance) {
            ItemStack drop = new ItemStack(ModItems.IRONWILL_MEDALLION.get());
            if (entity instanceof EnderDragon && event.getSource().getEntity() instanceof net.minecraft.server.level.ServerPlayer sp) {
                if (!sp.getInventory().add(drop)) {
                    sp.drop(drop, false);
                }
            } else {
                entity.spawnAtLocation(drop);
            }
        }
    }
}
