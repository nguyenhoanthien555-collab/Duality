package com.ember.duality.boss.ascension;

import com.ember.duality.Duality;
import com.ember.duality.dawnseraph.DawnSeraphEntity;
import com.ember.duality.registry.ModEntities;
import com.ember.duality.registry.ModItems;
import com.ember.duality.wardendragon.WardenDragonEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;

/**
 * Server-authoritative lifecycle handler for Mythic Boss Rematch — Ascension Mode.
 *
 * <p>Handles summoning, chunk-reload bossbar persistence, +20% attack damage scaling,
 * guaranteed Astral Tempering Core + Reincarnation Seal drops, server-wide victory announcements,
 * and subtle prestige aura particles for Ascended Slayers.</p>
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class AscensionBossHandler {

    private AscensionBossHandler() {}

    public static boolean isAscended(@Nullable Entity entity) {
        return entity != null && entity.getPersistentData().getBoolean(AscensionMath.NBT_ASCENDED);
    }

    public static boolean spawnAscendedBoss(ServerLevel level, ServerPlayer summoner, BlockPos pos, boolean wardenDragon) {
        if (wardenDragon) {
            WardenDragonEntity dragon = ModEntities.WARDEN_DRAGON.get().create(level);
            if (dragon == null) {
                return false;
            }
            dragon.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, summoner.getYRot() + 180.0F, 0.0F);
            markAscended(dragon);
            dragon.setTarget(summoner);
            level.addFreshEntity(dragon);
            playSummonEffects(level, pos, true);
            broadcast(level.getServer(), Component.literal("[ASCENSION REMATCH] ")
                    .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)
                    .append(Component.literal(summoner.getName().getString() + " summoned "
                                    + AscensionMath.ASCENDED_WARDEN_DRAGON_NAME + "!")
                            .withStyle(ChatFormatting.AQUA)));
            return true;
        } else {
            DawnSeraphEntity seraph = ModEntities.DAWN_SERAPH.get().create(level);
            if (seraph == null) {
                return false;
            }
            seraph.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, summoner.getYRot() + 180.0F, 0.0F);
            markAscended(seraph);
            seraph.markEncounterAnnounced();
            seraph.setTarget(summoner);
            level.addFreshEntity(seraph);
            playSummonEffects(level, pos, false);
            broadcast(level.getServer(), Component.literal("[ASCENSION REMATCH] ")
                    .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)
                    .append(Component.literal(summoner.getName().getString() + " summoned "
                                    + AscensionMath.ASCENDED_SOLARIEL_NAME + "!")
                            .withStyle(ChatFormatting.GOLD)));
            return true;
        }
    }

    public static void markAscended(LivingEntity boss) {
        boss.getPersistentData().putBoolean(AscensionMath.NBT_ASCENDED, true);
        if (boss instanceof DawnSeraphEntity seraph) {
            seraph.setCustomName(Component.literal(AscensionMath.ASCENDED_SOLARIEL_NAME)
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            seraph.refreshAscendedBossBar();
        } else if (boss instanceof WardenDragonEntity dragon) {
            dragon.setCustomName(Component.literal(AscensionMath.ASCENDED_WARDEN_DRAGON_NAME)
                    .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
            dragon.refreshAscendedBossBar();
        }
    }

    private static void playSummonEffects(ServerLevel level, BlockPos pos, boolean dark) {
        double cx = pos.getX() + 0.5;
        double cy = pos.getY() + 1.5;
        double cz = pos.getZ() + 0.5;
        level.sendParticles(dark ? ParticleTypes.SONIC_BOOM : ParticleTypes.END_ROD, cx, cy, cz, 24, 1.2, 1.4, 1.2, 0.08);
        level.sendParticles(dark ? ParticleTypes.SCULK_SOUL : ParticleTypes.FLAME, cx, cy, cz, 36, 1.5, 1.2, 1.5, 0.05);
        level.playSound(null, cx, cy, cz, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.2F, dark ? 0.75F : 1.15F);
    }

    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        Entity entity = event.getEntity();
        if (!isAscended(entity)) {
            return;
        }
        if (entity instanceof DawnSeraphEntity seraph) {
            seraph.refreshAscendedBossBar();
        } else if (entity instanceof WardenDragonEntity dragon) {
            dragon.refreshAscendedBossBar();
        }
    }

    @SubscribeEvent
    public static void onAscendedBossDealsDamage(LivingHurtEvent event) {
        if (event.getEntity().level().isClientSide() || event.getAmount() <= 0.0F) {
            return;
        }
        Entity attacker = event.getSource().getEntity();
        if (isAscended(attacker) && (attacker instanceof DawnSeraphEntity || attacker instanceof WardenDragonEntity)) {
            event.setAmount(AscensionMath.scaleBossAttackDamage(event.getAmount(), true));
        }
    }

    @SubscribeEvent
    public static void onAscendedBossDeath(LivingDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || !(entity.level() instanceof ServerLevel sl)) {
            return;
        }
        if (!isAscended(entity)) {
            return;
        }
        boolean isSolariel = entity instanceof DawnSeraphEntity;
        boolean isDragon = entity instanceof WardenDragonEntity;
        if (!isSolariel && !isDragon) {
            return;
        }
        if (entity.getPersistentData().getBoolean("duality_loot_dropped")) {
            return;
        }
        entity.getPersistentData().putBoolean("duality_loot_dropped", true);

        double x = entity.getX();
        double y = entity.getY() + 1.0;
        double z = entity.getZ();

        // Guaranteed Ascended Rematch Drops
        drop(sl, x, y, z, new ItemStack(ModItems.ASTRAL_TEMPERING_CORE.get(), 1));
        drop(sl, x, y, z, new ItemStack(ModItems.REINCARNATION_SEAL.get(), 1));
        drop(sl, x, y, z, new ItemStack(ModItems.LIGHT_PIECE.get(), 6));
        drop(sl, x, y, z, new ItemStack(ModItems.DARK_PIECE.get(), 6));

        String bossTitle = isSolariel
                ? AscensionMath.ASCENDED_SOLARIEL_NAME
                : AscensionMath.ASCENDED_WARDEN_DRAGON_NAME;

        String killerName = "A challenger";
        if (event.getSource().getEntity() instanceof ServerPlayer sp) {
            killerName = sp.getName().getString();
            sp.getPersistentData().putBoolean(AscensionMath.NBT_ASCENDED_SLAYER, true);
        }
        for (ServerPlayer nearby : sl.getEntitiesOfClass(ServerPlayer.class, entity.getBoundingBox().inflate(48.0))) {
            nearby.getPersistentData().putBoolean(AscensionMath.NBT_ASCENDED_SLAYER, true);
            if ("A challenger".equals(killerName)) {
                killerName = nearby.getName().getString();
            }
        }

        sl.sendParticles(ParticleTypes.END_ROD, x, y, z, 40, 1.8, 1.8, 1.8, 0.12);
        sl.playSound(null, x, y, z, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.HOSTILE, 1.2F, 1.0F);
        broadcast(sl.getServer(), Component.literal(killerName + " vanquished " + bossTitle + "!")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (event.getOriginal().getPersistentData().getBoolean(AscensionMath.NBT_ASCENDED_SLAYER)) {
            event.getEntity().getPersistentData().putBoolean(AscensionMath.NBT_ASCENDED_SLAYER, true);
        }
    }

    @SubscribeEvent
    public static void onPrestigeAuraTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide()) {
            return;
        }
        Player player = event.player;
        if (player.tickCount % 20 != 0 || !(player.level() instanceof ServerLevel sl)) {
            return;
        }
        if (!player.getPersistentData().getBoolean(AscensionMath.NBT_ASCENDED_SLAYER)) {
            return;
        }
        // Subtle 1-particle golden/void prestige aura (zero FPS impact)
        boolean holdingCatalyst = player.getMainHandItem().is(ModItems.ASCENSION_CATALYST.get())
                || player.getOffhandItem().is(ModItems.ASCENSION_CATALYST.get())
                || player.getMainHandItem().is(ModItems.ASTRAL_TEMPERING_CORE.get());
        if (holdingCatalyst || player.tickCount % 40 == 0) {
            double angle = (player.tickCount * 0.15) % (Math.PI * 2.0);
            double px = player.getX() + Math.cos(angle) * 0.55;
            double py = player.getY() + 1.05;
            double pz = player.getZ() + Math.sin(angle) * 0.55;
            sl.sendParticles(holdingCatalyst ? ParticleTypes.END_ROD : ParticleTypes.PORTAL,
                    px, py, pz, 1, 0.0, 0.02, 0.0, 0.0);
        }
    }

    private static void drop(ServerLevel level, double x, double y, double z, ItemStack stack) {
        if (!stack.isEmpty()) {
            level.addFreshEntity(new ItemEntity(level, x, y, z, stack));
        }
    }

    private static void broadcast(@Nullable MinecraftServer server, Component message) {
        if (server != null) {
            server.getPlayerList().broadcastSystemMessage(message, false);
        }
    }
}
