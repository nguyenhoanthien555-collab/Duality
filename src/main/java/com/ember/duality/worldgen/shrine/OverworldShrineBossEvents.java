package com.ember.duality.worldgen.shrine;

import com.ember.duality.Duality;
import com.ember.duality.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Handles curated mini-boss drops and victory feedback for the three Overworld Shrine Guardians.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class OverworldShrineBossEvents {

    private OverworldShrineBossEvents() {}

    @SubscribeEvent
    public static void onShrineGuardianDeath(LivingDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || !(entity.level() instanceof ServerLevel sl)) {
            return;
        }
        String shrineId = entity.getPersistentData().getString(OverworldShrinePiece.NBT_SHRINE_BOSS);
        OverworldShrineType shrine = OverworldShrineType.fromId(shrineId);
        if (shrine == null) {
            return;
        }
        if (entity.getPersistentData().getBoolean("duality_loot_dropped")) {
            return;
        }
        entity.getPersistentData().putBoolean("duality_loot_dropped", true);

        RandomSource rng = sl.random;
        double x = entity.getX();
        double y = entity.getY() + 0.5;
        double z = entity.getZ();

        switch (shrine) {
            case SUNLIT_OBELISK -> {
                drop(sl, x, y, z, new ItemStack(ModItems.LIGHT_PIECE.get(), 2 + rng.nextInt(3)));
                drop(sl, x, y, z, new ItemStack(ModItems.SOLAR_ESSENCE.get(), 1 + rng.nextInt(2)));
                drop(sl, x, y, z, new ItemStack(ModItems.RADIANT_CRYSTAL.get(), 1));
                if (rng.nextFloat() < 0.30F) {
                    drop(sl, x, y, z, new ItemStack(ModItems.ASTRAL_PRISM.get(), 1));
                }
            }
            case UMBRAL_CAIRN -> {
                drop(sl, x, y, z, new ItemStack(ModItems.DARK_PIECE.get(), 2 + rng.nextInt(3)));
                drop(sl, x, y, z, new ItemStack(ModItems.LUNAR_DUST.get(), 1 + rng.nextInt(2)));
                drop(sl, x, y, z, new ItemStack(ModItems.VOID_SHARD.get(), 1));
                if (rng.nextFloat() < 0.30F) {
                    drop(sl, x, y, z, new ItemStack(ModItems.ABYSSAL_INGOT.get(), 1));
                }
            }
            case EQUINOX_WAYSHRINE -> {
                drop(sl, x, y, z, new ItemStack(ModItems.LIGHT_PIECE.get(), 2));
                drop(sl, x, y, z, new ItemStack(ModItems.DARK_PIECE.get(), 2));
                drop(sl, x, y, z, new ItemStack(ModItems.ARTIFACT_CORE.get(), 1));
                if (rng.nextFloat() < 0.25F) {
                    drop(sl, x, y, z, new ItemStack(ModItems.REINCARNATION_SEAL.get(), 1));
                }
                if (rng.nextFloat() < 0.20F) {
                    drop(sl, x, y, z, new ItemStack(ModItems.ASTRAL_TEMPERING_CORE.get(), 1));
                }
            }
        }

        Component msg = Component.literal(shrine.guardianName() + " has been vanquished!")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, entity.getBoundingBox().inflate(40.0))) {
            sp.displayClientMessage(msg, true);
        }
    }

    private static void drop(ServerLevel level, double x, double y, double z, ItemStack stack) {
        if (!stack.isEmpty()) {
            level.addFreshEntity(new ItemEntity(level, x, y, z, stack));
        }
    }
}
