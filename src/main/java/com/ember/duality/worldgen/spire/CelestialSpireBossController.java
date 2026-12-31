package com.ember.duality.worldgen.spire;

import com.ember.duality.Duality;
import com.ember.duality.dawnseraph.DawnSeraphEntity;
import com.ember.duality.dawnseraph.SolarPylonEntity;
import com.ember.duality.entity.mob.AstralAcolyteEntity;
import com.ember.duality.entity.mob.ElementalWispEntity;
import com.ember.duality.entity.mob.SolarSentinelEntity;
import com.ember.duality.entity.mob.UmbralStalkerEntity;
import com.ember.duality.registry.ModEntities;
import com.ember.duality.registry.ModSounds;
import com.ember.duality.worldgen.ModStructures;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.UUID;

import static com.ember.duality.worldgen.spire.CelestialSpireLayout.*;

/**
 * Runtime chamber-progression &amp; boss controller for the flying Gothic <b>Celestial Cathedral</b>.
 * Clearing each sealed chamber opens its Golden Barrier Gate (persisted via {@link CelestialSpireData})
 * until the Grand Sanctuary opens for Solariel, The Gilded Arbiter.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class CelestialSpireBossController {

    private static final ResourceLocation ADV_ENTER = new ResourceLocation(Duality.MOD_ID, "enter_celestial_spire");
    public static final ResourceLocation CHEST_COMMON = new ResourceLocation("duality", "chests/celestial_spire/common");
    public static final ResourceLocation CHEST_RARE = new ResourceLocation("duality", "chests/celestial_spire/rare");
    public static final ResourceLocation CHEST_BOSS = new ResourceLocation("duality", "chests/celestial_spire/boss");

    private CelestialSpireBossController() {}

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;
        if (player.isSpectator()) return;
        if (player.tickCount % 10 != 0) return;
        ServerLevel level = player.serverLevel();
        if (level.dimension() != Level.OVERWORLD) return;
        if (player.getY() < MIN_PROTECTION_Y || player.getY() > MAX_PROTECTION_Y) return;

        Structure spire = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(ModStructures.CELESTIAL_SPIRE_KEY);
        if (spire == null) return;

        BlockPos pos = player.blockPosition();
        CelestialSpireData data = CelestialSpireData.get(level);
        boolean matched = false;
        List<StructureStart> starts = level.structureManager().startsForStructure(SectionPos.of(pos), spire);
        for (StructureStart start : starts) {
            if (start == null || !start.isValid()) continue;
            for (StructurePiece piece : start.getPieces()) {
                if (!(piece instanceof CelestialSpirePiece cat)) continue;
                BlockPos c = cat.getCenter();
                if (!isInsideAnyHall(c.getX(), c.getZ(), pos.getX(), pos.getY(), pos.getZ(), 1)) continue;
                matched = true;
                data.registerCenter(c);
                processCathedral(level, player, data, pos, c);
                return;
            }
        }
        // Fallback for `/place structure` (vanilla PlaceCommand omits chunk structure references!)
        if (!matched) {
            for (long key : data.getKnownCenters()) {
                BlockPos c = BlockPos.of(key);
                if (!isInsideAnyHall(c.getX(), c.getZ(), pos.getX(), pos.getY(), pos.getZ(), 1)) continue;
                processCathedral(level, player, data, pos, c);
                return;
            }
            if (player.tickCount % 20 == 0 && pos.getY() >= FLOOR_Y - 1 && pos.getY() <= FLOOR_Y + 12) {
                BlockPos discovered = tryDiscoverPlacedCathedral(level, pos);
                if (discovered != null) {
                    data.registerCenter(discovered);
                    processCathedral(level, player, data, pos, discovered);
                }
            }
        }
    }

    private static void processCathedral(ServerLevel level, ServerPlayer player, CelestialSpireData data,
                                         BlockPos pos, BlockPos c) {
                long key = c.asLong();

                // Push unauthorized non-Creative survival players out of locked chambers (anti-clip safety net)
                if (!player.getAbilities().instabuild && isLockedChamberPos(data, key, pos, c)) {
                    int safeRelZ = !data.isRoomCleared(key, ROOM_NAVE) ? GATE1_Z + 2
                            : (!data.isRoomCleared(key, ROOM_CLOISTER) ? GATE2_Z + 2 : GATE3_Z + 2);
                    player.teleportTo(player.getX(), Math.max(FLOOR_Y + 1, player.getY()), c.getZ() + safeRelZ + 0.5);
                    player.displayClientMessage(Component.literal("Sealed chamber — clear the preceding hall first.")
                            .withStyle(ChatFormatting.YELLOW), true);
                    return;
                }

                var adv = level.getServer().getAdvancements().getAdvancement(ADV_ENTER);
                if (adv != null) {
                    player.getAdvancements().award(adv, "entered");
                }

                // Never auto-unlock chambers or spawn/despawn Solariel in Peaceful difficulty
                if (level.getDifficulty() == Difficulty.PEACEFUL) return;

                // Chamber 1: Nave of Radiance -> opens Gate 1 & reveals reward chest
                if (!data.isRoomCleared(key, ROOM_NAVE)
                        && inBox(pos, c.getX(), c.getZ(), NAVE_HALF_W, NAVE_Z_MIN, NAVE_Z_MAX)
                        && chamberChunksTicking(level, c.getX(), c.getZ(), NAVE_HALF_W, NAVE_Z_MIN, NAVE_Z_MAX)
                        && countGuards(level, c.getX(), c.getZ(), NAVE_HALF_W, NAVE_Z_MIN, NAVE_Z_MAX) == 0) {
                    data.markRoomCleared(key, ROOM_NAVE);
                    spawnRewardChest(level, c.getX() + NAVE_HALF_W - 2, FLOOR_Y + 1, c.getZ() + 40,
                            net.minecraft.core.Direction.WEST, CHEST_COMMON, c.getX(), c.getZ());
                    openGate(level, c.getX(), c.getZ() + GATE1_Z, 4, 8, player, "Nave of Radiance cleared — Gate I unsealed!");
                }
                // Chamber 2: Astral Cloister + West/East Transepts (requires Nave cleared) -> opens Gate 2 & reveals rare chests
                if (data.isRoomCleared(key, ROOM_NAVE)
                        && !data.isRoomCleared(key, ROOM_CLOISTER)
                        && inBox(pos, c.getX(), c.getZ(), TRANSEPT_HALF_W, CLOISTER_Z_MIN, CLOISTER_Z_MAX)
                        && chamberChunksTicking(level, c.getX(), c.getZ(), TRANSEPT_HALF_W, CLOISTER_Z_MIN, CLOISTER_Z_MAX)
                        && countGuards(level, c.getX(), c.getZ(), TRANSEPT_HALF_W, CLOISTER_Z_MIN, CLOISTER_Z_MAX) == 0) {
                    data.markRoomCleared(key, ROOM_CLOISTER);
                    spawnRewardChest(level, c.getX() - TRANSEPT_HALF_W + 4, FLOOR_Y + 1, c.getZ() + 12,
                            net.minecraft.core.Direction.EAST, CHEST_RARE, c.getX(), c.getZ());
                    spawnRewardChest(level, c.getX() + TRANSEPT_HALF_W - 4, FLOOR_Y + 1, c.getZ() + 12,
                            net.minecraft.core.Direction.WEST, CHEST_RARE, c.getX(), c.getZ());
                    openGate(level, c.getX(), c.getZ() + GATE2_Z, 4, 8, player, "Astral Cloister cleared — Gate II unsealed!");
                }
                // Chamber 3: Choir of Dawn (requires Cloister cleared) -> opens Grand Sanctum Gate 3
                if (data.isRoomCleared(key, ROOM_CLOISTER)
                        && !data.isRoomCleared(key, ROOM_CHOIR)
                        && inBox(pos, c.getX(), c.getZ(), CHOIR_HALF_W, CHOIR_Z_MIN, CHOIR_Z_MAX)
                        && chamberChunksTicking(level, c.getX(), c.getZ(), CHOIR_HALF_W, CHOIR_Z_MIN, CHOIR_Z_MAX)
                        && countGuards(level, c.getX(), c.getZ(), CHOIR_HALF_W, CHOIR_Z_MIN, CHOIR_Z_MAX) == 0) {
                    data.markRoomCleared(key, ROOM_CHOIR);
                    openGate(level, c.getX(), c.getZ() + GATE3_Z, 5, 9, player, "Choir of Dawn cleared — Grand Sanctuary unsealed!");
                }

                // Chamber 4: Grand Sanctuary -> spawn Solariel once Gate 3 is cleared!
                if (data.isRoomCleared(key, ROOM_CHOIR)
                        && inBox(pos, c.getX(), c.getZ(), SANCTUM_HALF_W, SANCTUM_Z_MIN, SANCTUM_Z_MAX)) {
                    BlockPos sanctumCenter = new BlockPos(c.getX(), FLOOR_Y, c.getZ() + SANCTUM_CENTER_Z);
                    if (data.isSpawned(key) && !data.isDefeated(key)) {
                        if (isTrackedBossAlive(level, data, key, sanctumCenter)) {
                            return;
                        }
                        // Only clear if Sanctum chunks are genuinely ticking so unloaded boss isn't duplicated
                        if (level.isPositionEntityTicking(sanctumCenter)) {
                            data.clearForRematch(key);
                        } else {
                            return;
                        }
                    }
                    if (!data.isSpawned(key) && !data.isDefeated(key) && level.isPositionEntityTicking(sanctumCenter)) {
                        DawnSeraphEntity boss = ModEntities.DAWN_SERAPH.get().create(level);
                        if (boss != null) {
                            boss.moveTo(sanctumCenter.getX() + 0.5, FLOOR_Y + 3.0, sanctumCenter.getZ() + 0.5, 0, 0);
                            boss.setSanctumKey(key);
                            boss.markEncounterAnnounced();
                            boss.setPersistenceRequired();
                            if (level.addFreshEntity(boss)) {
                                data.markSpawned(key, boss.getUUID(), boss.blockPosition());
                                level.playSound(null, sanctumCenter, ModSounds.SOLARIEL_PHASE.get(), SoundSource.HOSTILE, 0.85F, 1.0F);
                                player.displayClientMessage(Component.translatable("message.duality.solariel.awaken")
                                        .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
                            }
                        }
                    }
                }
    }

    private static boolean isLockedChamberPos(CelestialSpireData data, long key, BlockPos pos, BlockPos c) {
        int dz = pos.getZ() - c.getZ();
        if (dz < GATE1_Z && !data.isRoomCleared(key, ROOM_NAVE)) return true;
        if (dz < GATE2_Z && !data.isRoomCleared(key, ROOM_CLOISTER)) return true;
        return dz < GATE3_Z && !data.isRoomCleared(key, ROOM_CHOIR);
    }

    /**
     * Detects a Cathedral placed via vanilla {@code /place structure} (which skips writing chunk
     * structure references) by matching the exact GOLD-framed yellow stained-glass gate signature.
     */
    private static BlockPos tryDiscoverPlacedCathedral(ServerLevel level, BlockPos pos) {
        int py = FLOOR_Y + 2;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int dz = -32; dz <= 2; dz++) {
            int wz = pos.getZ() + dz;
            for (int dx = -16; dx <= 16; dx++) {
                int wx = pos.getX() + dx;
                m.set(wx, py, wz);
                if (!level.isLoaded(m) || !level.getBlockState(m).is(Blocks.YELLOW_STAINED_GLASS)) continue;
                // Check left GOLD pillar edge directly west of this glass pane
                if (!level.getBlockState(m.set(wx - 1, py, wz)).is(Blocks.GOLD_BLOCK)) continue;
                if (matchesGateFrame(level, wx + 4, wz, 4, 8)) {
                    int gx = wx + 4;
                    if (matchesGateFrame(level, gx, wz - 28, 4, 8)) {
                        return new BlockPos(gx, FLOOR_Y, wz - GATE1_Z);
                    }
                    if (matchesGateFrame(level, gx, wz - 28, 5, 9)) {
                        return new BlockPos(gx, FLOOR_Y, wz - GATE2_Z);
                    }
                } else if (matchesGateFrame(level, wx + 5, wz, 5, 9)) {
                    return new BlockPos(wx + 5, FLOOR_Y, wz - GATE3_Z);
                }
            }
        }
        return null;
    }

    private static boolean matchesGateFrame(ServerLevel level, int gx, int wz, int halfW, int h) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        m.set(gx - halfW - 1, FLOOR_Y + 2, wz);
        if (!level.isLoaded(m) || !level.getBlockState(m).is(Blocks.GOLD_BLOCK)) return false;
        if (!level.getBlockState(m.set(gx + halfW + 1, FLOOR_Y + 2, wz)).is(Blocks.GOLD_BLOCK)) return false;
        if (!level.getBlockState(m.set(gx, FLOOR_Y + h + 1, wz)).is(Blocks.GOLD_BLOCK)) return false;
        if (!level.getBlockState(m.set(gx, FLOOR_Y + 2, wz)).is(Blocks.YELLOW_STAINED_GLASS)) return false;
        return level.getBlockState(m.set(gx, FLOOR_Y + h, wz)).is(Blocks.YELLOW_STAINED_GLASS);
    }

    private static boolean isTrackedBossAlive(ServerLevel level, CelestialSpireData data, long key, BlockPos sanctumCenter) {
        UUID uuid = data.getActiveBossUuid(key);
        if (uuid != null) {
            Entity entity = level.getEntity(uuid);
            if (entity instanceof DawnSeraphEntity boss && boss.isAlive()) {
                data.updateBossLastPos(key, boss.blockPosition());
                return true;
            }
            BlockPos lastPos = data.getActiveBossLastPos(key);
            if (lastPos != null && !level.isPositionEntityTicking(lastPos)) {
                return true; // Chunk unloaded — assume alive to avoid duplicates!
            }
        }
        AABB search = new AABB(sanctumCenter).inflate(72.0);
        List<DawnSeraphEntity> found = level.getEntitiesOfClass(DawnSeraphEntity.class, search, Entity::isAlive);
        if (!found.isEmpty()) {
            data.updateBossLastPos(key, found.get(0).blockPosition());
            return true;
        }
        return false;
    }

    private static boolean chamberChunksTicking(ServerLevel level, int cx, int cz, int halfW, int zMinRel, int zMaxRel) {
        int minChunkX = SectionPos.blockToSectionCoord(cx - halfW);
        int maxChunkX = SectionPos.blockToSectionCoord(cx + halfW);
        int minChunkZ = SectionPos.blockToSectionCoord(cz + zMinRel);
        int maxChunkZ = SectionPos.blockToSectionCoord(cz + zMaxRel);
        for (int chX = minChunkX; chX <= maxChunkX; chX++) {
            for (int chZ = minChunkZ; chZ <= maxChunkZ; chZ++) {
                BlockPos sample = new BlockPos((chX << 4) + 8, FLOOR_Y, (chZ << 4) + 8);
                if (!level.isPositionEntityTicking(sample)) return false;
            }
        }
        return true;
    }

    private static boolean inBox(BlockPos p, int cx, int cz, int halfW, int zMinRel, int zMaxRel) {
        return p.getX() >= cx - halfW && p.getX() <= cx + halfW
                && p.getZ() >= cz + zMinRel && p.getZ() <= cz + zMaxRel
                && p.getY() >= FLOOR_Y - 2 && p.getY() <= FLOOR_Y + SANCTUM_H + 2;
    }

    private static int countGuards(ServerLevel level, int cx, int cz, int halfW, int zMinRel, int zMaxRel) {
        AABB box = new AABB(cx - halfW, FLOOR_Y - 1, cz + zMinRel,
                cx + halfW + 1, FLOOR_Y + CHOIR_H + 2, cz + zMaxRel + 1);
        return level.getEntitiesOfClass(LivingEntity.class, box, e ->
                e.isAlive() && (e instanceof SolarSentinelEntity
                        || e instanceof AstralAcolyteEntity
                        || e instanceof ElementalWispEntity
                        || e instanceof UmbralStalkerEntity
                        || e instanceof SolarPylonEntity)).size();
    }

    /** Spawns a loot-table reward chest with subtle chime &amp; golden sparks once a chamber or boss is cleared. */
    public static void spawnRewardChest(ServerLevel level, int x, int y, int z,
                                        net.minecraft.core.Direction facing, ResourceLocation lootTable,
                                        int cx, int cz) {
        BlockPos cp = new BlockPos(x, y, z);
        if (!level.isLoaded(cp)) return;
        level.setBlock(cp, Blocks.CHEST.defaultBlockState()
                .setValue(net.minecraft.world.level.block.ChestBlock.FACING, facing), 3);
        if (level.getBlockEntity(cp) instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity be) {
            long seed = (x * 73428767L) ^ (z * 912931L) ^ (cx * 31L + cz);
            be.setLootTable(lootTable, seed);
        }
        level.sendParticles(ParticleTypes.END_ROD, x + 0.5, y + 0.8, z + 0.5, 18, 0.5, 0.5, 0.5, 0.05);
        level.playSound(null, cp, net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.BLOCKS, 0.85F, 1.15F);
    }

    private static void openGate(ServerLevel level, int cx, int wz, int halfW, int h,
                                 ServerPlayer notifier, String msg) {
        for (int dx = -halfW; dx <= halfW; dx++) {
            for (int y = FLOOR_Y + 1; y <= FLOOR_Y + h; y++) {
                BlockPos gp = new BlockPos(cx + dx, y, wz);
                if (level.isLoaded(gp) && level.getBlockState(gp).is(Blocks.YELLOW_STAINED_GLASS)) {
                    level.setBlock(gp, Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
        level.sendParticles(ParticleTypes.END_ROD, cx + 0.5, FLOOR_Y + 3.0, wz + 0.5, 28, 2.2, 1.8, 0.4, 0.08);
        level.playSound(null, cx, FLOOR_Y + 3, wz, ModSounds.SOLARIEL_AEGIS_SHATTER.get(), SoundSource.BLOCKS, 0.80F, 1.08F);
        notifier.displayClientMessage(Component.literal("✦ " + msg).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
    }
}
