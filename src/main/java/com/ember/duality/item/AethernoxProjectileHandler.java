package com.ember.duality.item;

import com.ember.duality.Duality;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public class AethernoxProjectileHandler {


    // Mark Enderman when hit by Aethernox arrow
    @SubscribeEvent
    public static void markAethernoxTarget(LivingAttackEvent event) {

        if (!(event.getEntity() instanceof EnderMan enderman)) {
            return;
        }


        if (!(event.getSource().getDirectEntity()
                instanceof AbstractArrow arrow)) {
            return;
        }


        if (arrow.getPersistentData()
                .getBoolean("aethernox_arrow")) {

            enderman.getPersistentData()
                    .putBoolean("aethernox_target", true);

            // keep mark alive
            enderman.getPersistentData()
                    .putLong(
                        "aethernox_target_time",
                        enderman.level().getGameTime() + 40
                    );
        }
    }



    @SubscribeEvent
    public static void blockEndermanTeleport(EntityTeleportEvent.EnderEntity event) {

        if (!(event.getEntityLiving() instanceof EnderMan enderman)) return;

        if (enderman.getPersistentData()
                .getBoolean("aethernox_target")) {

            long expire =
                enderman.getPersistentData()
                .getLong("aethernox_target_time");

            if (enderman.level().getGameTime() <= expire) {

                event.setCanceled(true);

            } else {

                enderman.getPersistentData()
                        .remove("aethernox_target");
            }
        }
    }
}