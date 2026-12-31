package com.ember.duality.worldgen.spire;

import com.ember.duality.Duality;
import com.ember.duality.worldgen.ModStructures;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.EndCrystalItem;
import net.minecraft.world.item.FireChargeItem;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MinecartItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.event.entity.EntityMobGriefingEvent;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.EntityTravelToDimensionEvent;
import net.minecraftforge.event.entity.living.LivingDestroyBlockEvent;
import net.minecraftforge.event.entity.player.FillBucketEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.event.level.PistonEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

import static com.ember.duality.worldgen.spire.CelestialSpireLayout.*;

/**
 * 3-Layer Absolute Unbreakable &amp; Anti-Phase Protection for the flying Gothic <b>Celestial Cathedral</b>:
 * <ol>
 *   <li>Blocks ALL breaking, placing, fluid reactions, buckets, fire starters, end crystals, boats/minecarts,
 *       Wither/Dragon/Ravager/Enderman block destruction inside the Cathedral hall shells (preserving Chests &amp; Beacon).</li>
 *   <li>Strips ALL Cathedral blocks from explosions (hoisted lookup) &amp; blocks full piston push/destroy chains.</li>
 *   <li>Cancels Ender Pearl, Chorus Fruit &amp; Nether Portal arrivals into locked chambers.</li>
 * </ol>
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class CelestialCathedralProtection {

    private CelestialCathedralProtection() {}

    private static CelestialSpirePiece findCathedralAt(ServerLevel level, BlockPos pos, int pad) {
        if (level.dimension() != Level.OVERWORLD
                || pos.getY() < MIN_PROTECTION_Y || pos.getY() > MAX_PROTECTION_Y) {
            return null;
        }
        Structure s = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(ModStructures.CELESTIAL_SPIRE_KEY);
        if (s == null) return null;
        return findCathedralAtWithStructure(level, s, pos, pad);
    }

    private static CelestialSpirePiece findCathedralAtWithStructure(ServerLevel level, Structure s, BlockPos pos, int pad) {
        if (pos.getY() < MIN_PROTECTION_Y || pos.getY() > MAX_PROTECTION_Y) return null;
        List<StructureStart> starts = level.structureManager().startsForStructure(SectionPos.of(pos), s);
        for (StructureStart start : starts) {
            if (start == null || !start.isValid()) continue;
            for (StructurePiece piece : start.getPieces()) {
                if (piece instanceof CelestialSpirePiece cat) {
                    BlockPos c = cat.getCenter();
                    if (isInsideAnyHall(c.getX(), c.getZ(), pos.getX(), pos.getY(), pos.getZ(), pad)) {
                        return cat;
                    }
                }
            }
        }
        return null;
    }

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (findCathedralAt(level, event.getPos(), 1) != null) {
            event.setCanceled(true);
            if (event.getPlayer() instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.literal("The Celestial Cathedral is indestructible.")
                        .withStyle(ChatFormatting.GOLD), true);
            }
        }
    }

    @SubscribeEvent
    public static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (findCathedralAt(level, event.getPos(), 0) != null) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onFluidPlace(BlockEvent.FluidPlaceBlockEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (findCathedralAt(level, event.getPos(), 0) != null) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onFillBucket(FillBucketEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        HitResult target = event.getTarget();
        if (target instanceof BlockHitResult bhr) {
            BlockPos hit = bhr.getBlockPos();
            BlockPos place = hit.relative(bhr.getDirection());
            if (findCathedralAt(level, hit, 0) != null || findCathedralAt(level, place, 0) != null) {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        BlockPos pos = event.getPos();
        if (findCathedralAt(level, pos, 0) == null) return;
        BlockState state = level.getBlockState(pos);
        // Always allow opening Cathedral treasure chests and interacting with the Rematch Beacon Altar
        if (state.is(Blocks.CHEST) || state.is(Blocks.TRAPPED_CHEST) || state.is(Blocks.BEACON)) {
            return;
        }
        ItemStack stack = event.getItemStack();
        if (!stack.isEmpty() && isForbiddenCathedralItem(stack.getItem())) {
            event.setCanceled(true);
            event.setResult(Event.Result.DENY);
        }
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty() || !isForbiddenCathedralItem(stack.getItem())) return;
        if (findCathedralAt(level, event.getEntity().blockPosition(), 2) != null) {
            event.setCanceled(true);
        }
    }

    private static boolean isForbiddenCathedralItem(Item item) {
        return item instanceof BucketItem
                || item instanceof BoatItem
                || item instanceof MinecartItem
                || item instanceof EndCrystalItem
                || item instanceof FlintAndSteelItem
                || item instanceof FireChargeItem;
    }

    @SubscribeEvent
    public static void onLivingDestroyBlock(LivingDestroyBlockEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel level)) return;
        if (findCathedralAt(level, event.getPos(), 1) != null) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onMobGriefing(EntityMobGriefingEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel level)) return;
        if (findCathedralAt(level, event.getEntity().blockPosition(), 2) != null) {
            event.setResult(Event.Result.DENY);
        }
    }

    @SubscribeEvent
    public static void onPistonPre(PistonEvent.Pre event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        BlockPos pistonPos = event.getPos();
        Direction dir = event.getDirection();
        if (findCathedralAt(level, pistonPos, 1) != null
                || findCathedralAt(level, event.getFaceOffsetPos(), 1) != null) {
            event.setCanceled(true);
            return;
        }
        // Check full push/slime/honey chain so outside pistons cannot push into or pull from the Cathedral
        PistonStructureResolver resolver = event.getStructureHelper();
        if (resolver != null && resolver.resolve()) {
            for (BlockPos p : resolver.getToPush()) {
                if (findCathedralAt(level, p, 1) != null
                        || findCathedralAt(level, p.relative(dir), 1) != null) {
                    event.setCanceled(true);
                    return;
                }
            }
            for (BlockPos p : resolver.getToDestroy()) {
                if (findCathedralAt(level, p, 1) != null) {
                    event.setCanceled(true);
                    return;
                }
            }
        }
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (level.dimension() != Level.OVERWORLD) return;
        var list = event.getAffectedBlocks();
        if (list.isEmpty()) return;
        // Quick Y pre-filter before doing any structure registry lookup
        boolean anyInBand = false;
        for (BlockPos p : list) {
            int y = p.getY();
            if (y >= MIN_PROTECTION_Y && y <= MAX_PROTECTION_Y) {
                anyInBand = true;
                break;
            }
        }
        if (!anyInBand) return;
        Structure s = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(ModStructures.CELESTIAL_SPIRE_KEY);
        if (s == null) return;
        list.removeIf(pos -> findCathedralAtWithStructure(level, s, pos, 1) != null);
    }

    @SubscribeEvent
    public static void onEnderPearlTeleport(EntityTeleportEvent.EnderPearl event) {
        if (!(event.getEntity().level() instanceof ServerLevel level)) return;
        BlockPos dest = BlockPos.containing(event.getTargetX(), event.getTargetY(), event.getTargetZ());
        if (isLockedDestination(level, dest)) {
            event.setCanceled(true);
            if (event.getEntity() instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.literal("Sealed chamber — clear the current hall first.")
                        .withStyle(ChatFormatting.YELLOW), true);
            }
        }
    }

    @SubscribeEvent
    public static void onChorusTeleport(EntityTeleportEvent.ChorusFruit event) {
        if (!(event.getEntity().level() instanceof ServerLevel level)) return;
        BlockPos dest = BlockPos.containing(event.getTargetX(), event.getTargetY(), event.getTargetZ());
        if (isLockedDestination(level, dest)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onDimensionPortal(EntityTravelToDimensionEvent event) {
        // Prevent Nether->Overworld return portals from materializing inside a locked Cathedral chamber
        if (event.getDimension() != Level.OVERWORLD) return;
        if (!(event.getEntity().level() instanceof ServerLevel fromLevel)) return;
        if (fromLevel.dimension() != Level.NETHER) return;
        ServerLevel overworld = fromLevel.getServer().overworld();
        if (overworld == null) return;
        BlockPos approx = BlockPos.containing(event.getEntity().getX() * 8.0, FLOOR_Y, event.getEntity().getZ() * 8.0);
        if (findCathedralAt(overworld, approx, 16) != null) {
            event.setCanceled(true);
            if (event.getEntity() instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.literal("A celestial ward blocks portals near the Cathedral.")
                        .withStyle(ChatFormatting.GOLD), true);
            }
        }
    }

    /** Pure geometry test: true when {@code dest} lies beyond an uncleared Golden Barrier Gate. */
    public static boolean isLockedDestination(ServerLevel level, BlockPos dest) {
        CelestialSpirePiece cat = findCathedralAt(level, dest, 0);
        if (cat == null) return false;
        BlockPos c = cat.getCenter();
        int relZ = dest.getZ() - c.getZ();
        CelestialSpireData data = CelestialSpireData.get(level);
        long key = c.asLong();

        if (relZ < GATE1_Z && !data.isRoomCleared(key, ROOM_NAVE)) return true;
        if (relZ < GATE2_Z && !data.isRoomCleared(key, ROOM_CLOISTER)) return true;
        if (relZ < GATE3_Z && !data.isRoomCleared(key, ROOM_CHOIR)) return true;
        return false;
    }
}
