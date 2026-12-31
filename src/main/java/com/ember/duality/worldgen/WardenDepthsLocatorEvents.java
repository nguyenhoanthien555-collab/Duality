package com.ember.duality.worldgen;

import com.ember.duality.Duality;
import com.ember.duality.registry.ModItems;
import com.ember.duality.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * Survival discovery &amp; replayability hooks for Warden Depths:
 * <ul>
 *   <li>Right-clicking {@link ModItems#EQUINOX_COMPASS} in the Overworld locates the nearest
 *       Warden Depths dungeon and prints its bearing, distance, and coordinates.</li>
 *   <li>Right-clicking inside a defeated {@link WardenRoomType#FINAL_BOSS_CHAMBER} while holding
 *       an {@link ModItems#ECHO_CORE} or {@link ModItems#WARDEN_HEART} re-awakens the Warden Dragon
 *       for repeatable endgame farming.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class WardenDepthsLocatorEvents {

    private static final int COMPASS_COOLDOWN_TICKS = 200;
    private static final int LOCATE_SEARCH_CHUNKS = 200;

    private WardenDepthsLocatorEvents() {}

    @SubscribeEvent
    public static void onRightClickCompass(PlayerInteractEvent.RightClickItem event) {
        if (event.getLevel().isClientSide()) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ItemStack stack = event.getItemStack();
        if (!stack.is(ModItems.EQUINOX_COMPASS.get())) return;
        if (player.getCooldowns().isOnCooldown(stack.getItem())) return;

        ServerLevel level = player.serverLevel();
        if (level.dimension() != Level.OVERWORLD) {
            player.displayClientMessage(
                    Component.literal("The Equinox Compass only responds in the Overworld.")
                            .withStyle(ChatFormatting.GRAY), true);
            return;
        }

        boolean seekSpire = player.isShiftKeyDown();
        var targetKey = seekSpire ? ModStructures.CELESTIAL_SPIRE_KEY : ModStructures.WARDEN_DEPTHS_KEY;
        String targetLabel = seekSpire ? "Celestial Cathedral" : "Warden Depths";
        var structureReg = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        var holderOpt = structureReg.getHolder(targetKey);
        if (holderOpt.isEmpty()) {
            return;
        }
        Holder<Structure> holder = holderOpt.get();
        var found = level.getChunkSource().getGenerator().findNearestMapStructure(
                level, HolderSet.direct(holder), player.blockPosition(), LOCATE_SEARCH_CHUNKS, false);

        player.getCooldowns().addCooldown(stack.getItem(), COMPASS_COOLDOWN_TICKS);
        if (found == null) {
            player.displayClientMessage(
                    Component.literal("No " + targetLabel + " detected within range. Travel further out.")
                            .withStyle(seekSpire ? ChatFormatting.GOLD : ChatFormatting.DARK_AQUA), true);
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.6f, seekSpire ? 1.25f : 0.7f);
            return;
        }

        BlockPos target = found.getFirst();
        double dx = target.getX() - player.getX();
        double dz = target.getZ() - player.getZ();
        int dist = (int) Math.round(Math.hypot(dx, dz));
        String dir = compassBearing(dx, dz);

        String coordHint = seekSpire
                ? " (X=" + target.getX() + ", Y=" + com.ember.duality.worldgen.spire.CelestialSpireLayout.FLOOR_Y
                        + ", Z=" + target.getZ() + ", Narthex at Z+" + com.ember.duality.worldgen.spire.CelestialSpireLayout.NARTHEX_Z_MAX + ")"
                : " (X=" + target.getX() + ", Z=" + target.getZ() + ")";
        player.displayClientMessage(
                Component.literal("Equinox Compass trembles: " + targetLabel + " ~" + dist + "m " + dir + coordHint)
                        .withStyle(seekSpire ? ChatFormatting.GOLD : ChatFormatting.AQUA), false);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                seekSpire ? SoundEvents.AMETHYST_CLUSTER_HIT : ModSounds.DEPTHS_AWAKEN.get(),
                SoundSource.PLAYERS, 0.85f, seekSpire ? 1.2f : 1.0f);
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onRematchAltar(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide()) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ItemStack stack = event.getItemStack();
        ServerLevel level = player.serverLevel();
        BlockPos pos = player.blockPosition();

        // Celestial Cathedral Sanctuary rematch altar (main hand, targeting central Sanctum Beacon only!)
        if (event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND
                && level.getBlockState(event.getPos()).is(net.minecraft.world.level.block.Blocks.BEACON)
                && (stack.is(ModItems.SOLAR_ESSENCE.get()) || stack.is(ModItems.DIVINE_CORE.get()))) {
            BlockPos clicked = event.getPos();
            Structure spire = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(ModStructures.CELESTIAL_SPIRE_KEY);
            if (spire != null) {
                for (StructureStart start : level.structureManager().startsForStructure(SectionPos.of(clicked), spire)) {
                    if (start == null || !start.isValid()) continue;
                    for (StructurePiece piece : start.getPieces()) {
                        if (!(piece instanceof com.ember.duality.worldgen.spire.CelestialSpirePiece sp)) continue;
                        BlockPos c = sp.getCenter();
                        BlockPos altarPos = new BlockPos(c.getX(),
                                com.ember.duality.worldgen.spire.CelestialSpireLayout.FLOOR_Y,
                                c.getZ() + com.ember.duality.worldgen.spire.CelestialSpireLayout.SANCTUM_CENTER_Z);
                        if (clicked.equals(altarPos)) {
                            long key = c.asLong();
                            var data = com.ember.duality.worldgen.spire.CelestialSpireData.get(level);
                            if (data.isRoomCleared(key, com.ember.duality.worldgen.spire.CelestialSpireLayout.ROOM_CHOIR)
                                    && data.isDefeated(key) && data.clearForRematch(key)) {
                                if (!player.getAbilities().instabuild) stack.shrink(1);
                                level.playSound(null, clicked.getX(), clicked.getY(), clicked.getZ(),
                                        ModSounds.SOLARIEL_PHASE.get(), SoundSource.HOSTILE, 0.95f, 1.0f);
                                player.displayClientMessage(
                                        Component.literal("Solariel descends to judge you once more...")
                                                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
                                event.setCancellationResult(InteractionResult.SUCCESS);
                                event.setCanceled(true);
                                return;
                            }
                        }
                    }
                }
            }
        }

        if (!stack.is(ModItems.ECHO_CORE.get()) && !stack.is(ModItems.WARDEN_HEART.get())) return;

        Structure structure = level.registryAccess()
                .registryOrThrow(Registries.STRUCTURE)
                .get(ModStructures.WARDEN_DEPTHS_KEY);
        if (structure == null) return;

        List<StructureStart> starts = level.structureManager()
                .startsForStructure(SectionPos.of(pos), structure);
        for (StructureStart start : starts) {
            if (start == null || !start.isValid()) continue;
            for (StructurePiece piece : start.getPieces()) {
                if (!(piece instanceof WardenDepthsPiece room)
                        || room.roomType() != WardenRoomType.FINAL_BOSS_CHAMBER
                        || !room.getBoundingBox().isInside(pos)) {
                    continue;
                }
                var b = room.getBoundingBox();
                long key = BlockPos.asLong(b.minX(), b.minY(), b.minZ());
                WardenDepthsData data = WardenDepthsData.get(level);
                if (!data.isBossDefeated(key)) {
                    return;
                }
                if (!data.clearBossDefeated(key)) {
                    return;
                }
                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
                level.playSound(null, pos.getX(), pos.getY(), pos.getZ(),
                        ModSounds.WD_ROAR_PHASE.get(), SoundSource.HOSTILE, 1.4f, 0.85f);
                player.displayClientMessage(
                        Component.literal("The Fallen Sovereign stirs once more...")
                                .withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.BOLD), false);
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
                return;
            }
        }
    }

    private static String compassBearing(double dx, double dz) {
        String ns = dz < -16 ? "N" : (dz > 16 ? "S" : "");
        String ew = dx > 16 ? "E" : (dx < -16 ? "W" : "");
        String combined = ns + ew;
        return combined.isEmpty() ? "HERE" : combined;
    }
}
