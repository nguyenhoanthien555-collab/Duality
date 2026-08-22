package com.ember.duality.element.environment;

import com.ember.duality.Duality;
import com.ember.duality.element.AfflictionSnapshot;
import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementApplication;
import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.SourceType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.EntityStruckByLightningEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nonnull;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Applies elements the world itself imposes: lava, fire, water, rain, powder snow, freezing, lightning
 * strikes and living vegetation.
 *
 * <p>Subscribed to {@link LivingEvent.LivingTickEvent}, which fires for every {@code LivingEntity} rather
 * than only for players. That is the point of section B of this pass — a burning zombie and a burning player
 * both carry a Fire aura, so a Water spell reacts with either. Driving it from
 * {@code ElementStorageManager}'s tick loop instead would have been cheaper but wrong: that loop only visits
 * entities that <em>already</em> have an affliction, and an entity walking into lava has none yet.
 *
 * <p>Everything decided here is decided by {@link EnvironmentalElementResolver} and
 * {@link EnvironmentalExposureTracker}; this class only reads the world and posts the result through
 * {@link ElementAPI#apply}, which is the same pipeline spells use. There is no second way into
 * {@code ElementStorage}.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class EnvironmentalElementHandler {

    private EnvironmentalElementHandler() {}

    /**
     * Highest intensity any environmental condition can drive each element to.
     *
     * <p>Used as the line between "this aura is ours to decay" and "something stronger put this here". A
     * spell that pushed Fire past 5 is not an environmental aura even if the environment last refreshed it,
     * and decaying it would let standing near a campfire quietly undo a Masterwork cast.
     */
    private static final Map<ResourceLocation, Integer> ENVIRONMENTAL_CEILINGS = new HashMap<>();

    static {
        for (EnvironmentalCondition condition : EnvironmentalCondition.values()) {
            ENVIRONMENTAL_CEILINGS.merge(condition.element(), condition.maxIntensity(), Math::max);
        }
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) {
            return;
        }
        if (!enabled()) {
            return;
        }

        int interval = intervalTicks();
        // Offset by entity id so a herd does not all scan on the same tick and spike one tick in ten.
        if ((entity.level().getGameTime() + entity.getId()) % interval != 0) {
            return;
        }

        EnvironmentalReading reading = read(entity);
        if (reading.isInert() && !EnvironmentalExposureTracker.isTracked(entity.getUUID())) {
            return;
        }

        int ticksPerLevel = ticksPerIntensityLevel();
        UUID id = entity.getUUID();

        // Accumulate first, then plan: the plan reads the exposure this scan just added, so a single tick
        // of contact already earns level one rather than nothing.
        Map<ResourceLocation, EnvironmentalCondition> dominant =
                EnvironmentalElementResolver.dominantConditions(reading);
        for (Map.Entry<ResourceLocation, EnvironmentalCondition> e : dominant.entrySet()) {
            EnvironmentalExposureTracker.accumulate(id, e.getKey(), interval,
                    EnvironmentalElementResolver.exposureCap(e.getValue(), ticksPerLevel));
        }

        List<EnvironmentalElementResolver.Entry> plan = EnvironmentalElementResolver.plan(
                reading, element -> EnvironmentalExposureTracker.get(id, element), ticksPerLevel);

        for (EnvironmentalElementResolver.Entry entry : plan) {
            ElementAPI.apply(ElementApplication.fromEnvironment(
                    entity, entry.element(), entry.intensity(), auraDuration(),
                    entry.condition().sourceId()));
        }

        decayUnexposedElements(entity, dominant.keySet(), interval, ticksPerLevel);
    }

    /**
     * Unwinds exposure for every element the world is no longer imposing, stepping the aura's intensity
     * down as the counter falls past each level.
     *
     * <p>The aura is not removed when the counter empties. Its duration is left to run out on its own, so an
     * entity that leaves the water stays faintly Wet for a few seconds and can still be reacted with —
     * which is the whole reason the environmental layer exists.
     */
    private static void decayUnexposedElements(@Nonnull LivingEntity entity,
                                               @Nonnull java.util.Set<ResourceLocation> stillExposed,
                                               int interval, int ticksPerLevel) {
        UUID id = entity.getUUID();
        Map<ResourceLocation, Integer> tracked = EnvironmentalExposureTracker.getAll(id);
        if (tracked.isEmpty()) {
            return;
        }

        int decayTicks = Math.max(1, (int) Math.round(interval * decayMultiplier()));

        for (ResourceLocation element : tracked.keySet()) {
            if (stillExposed.contains(element)) {
                continue;
            }

            int remaining = EnvironmentalExposureTracker.decay(id, element, decayTicks);

            AfflictionSnapshot active = ElementAPI.getElement(entity, element);
            if (active == null || !isEnvironmentalAura(active, element)) {
                continue;
            }

            // Cap at the current intensity so this can only ever lower an aura, never raise one back up.
            int stepped = EnvironmentalExposureTracker.intensityFor(remaining, ticksPerLevel, active.intensity());
            if (remaining > 0 && stepped < active.intensity()) {
                ElementAPI.setIntensity(entity, element, stepped);
            }
        }
    }

    /**
     * Whether an active aura is one the environment owns and may therefore weaken.
     *
     * <p>Two conditions, and both are needed. The source must be environmental, which rules out an aura a
     * spell placed and the environment never touched. And the intensity must be within what the environment
     * can itself produce, which rules out the case the source alone misses: a Masterwork cast lands Fire VIII
     * and then a campfire refreshes it, taking over the source field. Without the ceiling check the next
     * scan out of the fire would drag that VIII down to a II.
     */
    private static boolean isEnvironmentalAura(@Nonnull AfflictionSnapshot snapshot, @Nonnull ResourceLocation element) {
        if (snapshot.source() == null || snapshot.source().type() != SourceType.ENVIRONMENT) {
            return false;
        }
        int ceiling = ENVIRONMENTAL_CEILINGS.getOrDefault(element, 0);
        return snapshot.intensity() <= ceiling;
    }

    /**
     * Lightning, which is an event rather than a place.
     *
     * <p>Applied at the condition's full ceiling with no ramp: a strike has no weak version, and there is no
     * exposure to accumulate because the thing being reacted to lasted a single tick. No exposure is tracked
     * either, so the aura simply expires on its duration instead of decaying by level.
     */
    @SubscribeEvent
    public static void onStruckByLightning(EntityStruckByLightningEvent event) {
        Entity struck = event.getEntity();
        if (event.isCanceled() || struck == null || struck.level().isClientSide()) {
            return;
        }
        if (!enabled() || !(struck instanceof LivingEntity living)) {
            return;
        }

        EnvironmentalCondition condition = EnvironmentalCondition.LIGHTNING_STRIKE;
        ElementAPI.apply(ElementApplication.fromEnvironment(
                living, condition.element(), condition.maxIntensity(), auraDuration(), condition.sourceId()));
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity() != null) {
            EnvironmentalExposureTracker.forget(event.getEntity().getUUID());
        }
    }

    @SubscribeEvent
    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof LivingEntity living) {
            EnvironmentalExposureTracker.forget(living.getUUID());
        }
    }

    // ═══════════════════════════════════════════
    // WORLD READING — the only Minecraft-dependent part
    // ═══════════════════════════════════════════

    /**
     * Reads an entity's surroundings into the plain-boolean form the resolver consumes.
     *
     * <p>Public so the debug overlay and the Jade provider can show exactly what the scan saw, rather than
     * re-deriving it and disagreeing with it.
     */
    @Nonnull
    public static EnvironmentalReading read(@Nonnull LivingEntity entity) {
        Level level = entity.level();
        BlockPos pos = entity.blockPosition();

        boolean inLava = entity.isInLava();
        boolean onFire = entity.isOnFire();
        boolean inWater = entity.isInWater();
        boolean submerged = inWater && entity.isEyeInFluid(FluidTags.WATER);
        boolean swimming = entity.isSwimming();
        boolean rainedOn = level.isRainingAt(pos);
        boolean inPowderSnow = entity.isInPowderSnow;
        boolean freezing = entity.getTicksFrozen() > 0;
        boolean inVegetation = touchingVegetation(entity, level, pos);

        return new EnvironmentalReading(
                inLava, onFire, submerged, swimming, inWater, rainedOn, inPowderSnow, freezing, inVegetation);
    }

    /**
     * Whether the entity is standing in growing plant life.
     *
     * <p>Only the entity's own block level and the block underfoot are read, expanded horizontally by the
     * configured radius. A full bounding-box sweep would be more faithful for tall mobs and much more
     * expensive for every living entity in the world every scan; feet-level contact is what "standing in a
     * field" means anyway.
     */
    private static boolean touchingVegetation(@Nonnull LivingEntity entity, @Nonnull Level level, @Nonnull BlockPos pos) {
        int radius = vegetationScanRadius();

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (isVegetation(level.getBlockState(pos.offset(dx, 0, dz)))) {
                    return true;
                }
            }
        }
        return isVegetation(level.getBlockState(pos.below()));
    }

    /**
     * Plant life for the purposes of the Nature aura.
     *
     * <p>Vanilla tags only, so a datapack or another mod that tags its own plants is included for free and
     * no block list here needs maintaining.
     */
    private static boolean isVegetation(@Nonnull BlockState state) {
        return state.is(BlockTags.LEAVES)
                || state.is(BlockTags.FLOWERS)
                || state.is(BlockTags.CROPS)
                || state.is(BlockTags.SAPLINGS);
    }

    // ═══════════════════════════════════════════
    // CONFIG ACCESS — defaults kept in one place so a null spec cannot crash a tick
    // ═══════════════════════════════════════════

    private static boolean enabled() {
        return ElementConfig.enableEnvironmentalElements == null
                || ElementConfig.enableEnvironmentalElements.get();
    }

    private static int intervalTicks() {
        return Math.max(1, ElementConfig.environmentalScanInterval != null
                ? ElementConfig.environmentalScanInterval.get() : 10);
    }

    private static int auraDuration() {
        return Math.max(20, ElementConfig.environmentalAuraDuration != null
                ? ElementConfig.environmentalAuraDuration.get() : 100);
    }

    private static int ticksPerIntensityLevel() {
        return Math.max(1, ElementConfig.environmentalTicksPerIntensityLevel != null
                ? ElementConfig.environmentalTicksPerIntensityLevel.get() : 40);
    }

    private static double decayMultiplier() {
        return ElementConfig.environmentalDecayMultiplier != null
                ? ElementConfig.environmentalDecayMultiplier.get() : 1.0;
    }

    private static int vegetationScanRadius() {
        return Math.max(0, ElementConfig.environmentalScanRadius != null
                ? ElementConfig.environmentalScanRadius.get() : 1);
    }
}
