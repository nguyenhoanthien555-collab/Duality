package com.ember.duality.client.particle;

import com.ember.duality.Duality;
import com.ember.duality.balance.BalanceZone;
import com.ember.duality.client.hud.BalanceClientData;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class BalanceParticleHandler {

    private static int tickCounter = 0;

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null) return;

        BalanceClientData.tickBreakEffect();
        tickCounter++;

        int balance = BalanceClientData.getBalance();
        BalanceZone zone = BalanceZone.fromValue(balance);

        // Light Overload: golden bloom particles
        if (zone == BalanceZone.LIGHT_OVERLOAD && tickCounter % 3 == 0) {
            for (int i = 0; i < 3; i++) {
                double ox = (player.getRandom().nextDouble() - 0.5) * 1.2;
                double oy = player.getRandom().nextDouble() * 2.2;
                double oz = (player.getRandom().nextDouble() - 0.5) * 1.2;
                player.level().addParticle(ParticleTypes.END_ROD,
                        player.getX() + ox, player.getY() + oy, player.getZ() + oz, 0, 0.02, 0);
            }
        }

        // Dark Overload: purple smoke
        if (zone == BalanceZone.DARK_OVERLOAD && tickCounter % 3 == 0) {
            for (int i = 0; i < 4; i++) {
                double ox = (player.getRandom().nextDouble() - 0.5) * 1.4;
                double oy = player.getRandom().nextDouble() * 2.4;
                double oz = (player.getRandom().nextDouble() - 0.5) * 1.4;
                player.level().addParticle(ParticleTypes.SMOKE,
                        player.getX() + ox, player.getY() + oy, player.getZ() + oz, 0, 0.01, 0);
                player.level().addParticle(ParticleTypes.SOUL,
                        player.getX() + ox, player.getY() + oy + 0.3, player.getZ() + oz, 0, 0.01, 0);
            }
        }

        // Perfect Balance: dual sparkles
        if (zone == BalanceZone.PERFECT_BALANCE && BalanceClientData.isInCombat() && tickCounter % 6 == 0) {
            for (int i = 0; i < 2; i++) {
                double ox = (player.getRandom().nextDouble() - 0.5) * 1.0;
                double oy = player.getRandom().nextDouble() * 2.0;
                double oz = (player.getRandom().nextDouble() - 0.5) * 1.0;
                player.level().addParticle(ParticleTypes.END_ROD,
                        player.getX() + ox, player.getY() + oy, player.getZ() + oz, 0, 0.03, 0);
                player.level().addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                        player.getX() - ox, player.getY() + oy, player.getZ() - oz, 0, 0.03, 0);
            }
        }

        // Near center: white particles
        if (Math.abs(balance) <= 20 && balance != 0 && tickCounter % 5 == 0) {
            double ox = (player.getRandom().nextDouble() - 0.5) * 0.8;
            double oy = player.getRandom().nextDouble() * 1.8;
            double oz = (player.getRandom().nextDouble() - 0.5) * 0.8;
            player.level().addParticle(ParticleTypes.FIREWORK,
                    player.getX() + ox, player.getY() + oy, player.getZ() + oz, 0, 0.01, 0);
        }
    }
}
