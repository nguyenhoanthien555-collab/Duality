package com.ember.duality.loot;

import com.ember.duality.Duality;
import com.ember.duality.boss.BossEvents;
import com.ember.duality.elite.EliteEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

/**
 * Single authority for loot generation.
 *
 * Responsibilities:
 * - Evaluating conditions against a LootContext
 * - Rolling rewards using weighted random selection
 * - Generating LootResults (not items — LootResults are abstract)
 * - Publishing LootEvents for consumption by inventory/VFX/sound systems
 *
 * Does NOT: spawn items, modify inventories, open chests, play sounds,
 * spawn particles, or know about any specific boss. Pure framework.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 10_LOOT_FRAMEWORK.md §3-6 — Risk/Reward, Boss Rewards
 * 01_CORE_FRAMEWORK.md §5-6 — Event-Driven Architecture
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class LootManager {

    private static final Random RNG = new Random();

    private LootManager() {}

    // ===== CONDITION EVALUATION =====

    /**
     * Evaluate whether a LootDefinition is eligible for a given LootContext.
     * Returns null if eligible, or a reason string if rejected.
     */
    public static String evaluateConditions(LootDefinition def, LootContext ctx) {
        // Threat tier requirement
        if (def.getRequiredThreat() != null && ctx.getThreatTier() != null) {
            if (!ctx.getThreatTier().isAtLeast(def.getRequiredThreat())) {
                return "Threat tier too low: need " + def.getRequiredThreat()
                        + ", got " + ctx.getThreatTier();
            }
        }

        // Boss tag requirement
        if (!def.getRequiredBossTags().isEmpty() && ctx.getBossProfile() != null) {
            boolean hasTag = def.getRequiredBossTags().stream()
                    .anyMatch(tag -> ctx.getBossProfile().hasTag(tag));
            if (!hasTag) {
                return "Missing required boss tag: " + def.getRequiredBossTags();
            }
        }

        // Encounter result requirement
        if (def.getRequiredEncounterResult() != null && ctx.getCombatResult() != null) {
            if (!def.getRequiredEncounterResult().equalsIgnoreCase(ctx.getCombatResult())) {
                return "Wrong encounter result: need " + def.getRequiredEncounterResult()
                        + ", got " + ctx.getCombatResult();
            }
        }

        // Affinity requirement
        if (def.getRequiredAffinity() > 0 && ctx.getAffinity() < def.getRequiredAffinity()) {
            return "Affinity too low: need " + def.getRequiredAffinity()
                    + ", got " + ctx.getAffinity();
        }

        // World event requirement
        if (def.getRequiredWorldEvent() != null) {
            if (ctx.getWorldEvent() == null
                    || !def.getRequiredWorldEvent().equals(ctx.getWorldEvent())) {
                return "Required world event not active: " + def.getRequiredWorldEvent();
            }
        }

        return null; // All conditions passed
    }

    // ===== GENERATION =====

    /**
     * Generate loot for a given context.
     *
     * 1. Find candidate definitions (by boss tags + universal)
     * 2. Evaluate conditions for each
     * 3. Roll guaranteed items (always included)
     * 4. Roll weighted items
     * 5. Fire events for each result
     *
     * Returns the list of generated LootResults.
     */
    public static List<LootResult> generate(LootContext ctx) {
        MinecraftForge.EVENT_BUS.post(new LootEvents.LootGenerationStarted(ctx));

        List<LootResult> results = new ArrayList<>();

        // Find candidates: boss-tagged + universal
        Set<String> bossTags = ctx.getBossProfile() != null
                ? ctx.getBossProfile().getTags() : Collections.emptySet();
        List<LootDefinition> candidates = LootRegistry.getCandidatesForBoss(bossTags);

        // Separate guaranteed from weighted
        List<LootDefinition> guaranteed = new ArrayList<>();
        List<LootDefinition> weighted = new ArrayList<>();

        for (LootDefinition def : candidates) {
            String rejection = evaluateConditions(def, ctx);
            if (rejection != null) {
                MinecraftForge.EVENT_BUS.post(new LootEvents.LootRejected(def, ctx, rejection));
                Duality.LOGGER.debug("Loot rejected: {} reason={}", def.getLootId(), rejection);
                continue;
            }
            if (def.isGuaranteed()) {
                guaranteed.add(def);
            } else {
                weighted.add(def);
            }
        }

        // Generate guaranteed items (always succeed)
        for (LootDefinition def : guaranteed) {
            int qty = def.getMinQuantity() == def.getMaxQuantity()
                    ? def.getMinQuantity()
                    : def.getMinQuantity() + RNG.nextInt(def.getMaxQuantity() - def.getMinQuantity() + 1);

            LootResult result = LootResult.builder()
                    .definition(def)
                    .quantity(qty)
                    .rollValue(1.0) // Guaranteed = perfect roll
                    .generationReason("Guaranteed drop")
                    .build();
            results.add(result);

            MinecraftForge.EVENT_BUS.post(new LootEvents.LootRolled(def, ctx, 1.0));
            MinecraftForge.EVENT_BUS.post(new LootEvents.LootGenerated(result, ctx));
            Duality.LOGGER.debug("Loot guaranteed: {} qty={}", def.getLootId(), qty);
        }

        // Roll weighted items
        double totalWeight = weighted.stream().mapToDouble(LootDefinition::getWeight).sum();
        if (totalWeight > 0) {
            for (LootDefinition def : weighted) {
                double roll = RNG.nextDouble();
                double threshold = def.getWeight() / totalWeight;

                LootEvents.LootRolled rollEvent = new LootEvents.LootRolled(def, ctx, roll);
                MinecraftForge.EVENT_BUS.post(rollEvent);

                if (rollEvent.isSuccess() && roll < threshold) {
                    int qty = def.getMinQuantity() == def.getMaxQuantity()
                            ? def.getMinQuantity()
                            : def.getMinQuantity() + RNG.nextInt(def.getMaxQuantity() - def.getMinQuantity() + 1);

                    LootResult result = LootResult.builder()
                            .definition(def)
                            .quantity(qty)
                            .rollValue(roll)
                            .generationReason("Weighted roll: " + String.format("%.3f", roll)
                                    + " < " + String.format("%.3f", threshold))
                            .build();
                    results.add(result);

                    MinecraftForge.EVENT_BUS.post(new LootEvents.LootGenerated(result, ctx));
                    Duality.LOGGER.debug("Loot rolled: {} roll={} threshold={}",
                            def.getLootId(), String.format("%.3f", roll), String.format("%.3f", threshold));
                }
            }
        }

        // Allow external modification
        MinecraftForge.EVENT_BUS.post(new LootEvents.LootModified(ctx, results));

        Duality.LOGGER.debug("Loot generation complete: {} results from {} candidates",
                results.size(), candidates.size());
        return results;
    }

    /**
     * Preview what COULD drop without actually rolling.
     * Returns the list of eligible definitions (conditions pass).
     */
    public static List<LootDefinition> preview(LootContext ctx) {
        Set<String> bossTags = ctx.getBossProfile() != null
                ? ctx.getBossProfile().getTags() : Collections.emptySet();
        List<LootDefinition> candidates = LootRegistry.getCandidatesForBoss(bossTags);

        return candidates.stream()
                .filter(def -> evaluateConditions(def, ctx) == null)
                .toList();
    }

    // ===== AUTO-GENERATION FROM BOSS EVENTS =====

    /** When a boss is defeated, auto-generate loot. */
    @SubscribeEvent
    public static void onBossDefeated(BossEvents.BossDefeated event) {
        LootContext ctx = LootContext.builder()
                .bossProfile(event.getContext().getProfile())
                .bossContext(event.getContext())
                .threatTier(event.getContext().getThreatTier())
                .combatResult("VICTORY")
                .elapsedTime(event.getContext().getElapsedTime())
                .dimension(event.getContext().getDimension())
                .build();

        List<LootResult> results = generate(ctx);

        // Fire granted event for each participant
        for (UUID pid : event.getContext().getParticipants()) {
            for (LootResult result : results) {
                MinecraftForge.EVENT_BUS.post(new LootEvents.LootGranted(result, pid));
            }
        }
    }

    // ===== HELPERS =====

    /** Generate loot from tags + threat tier (elite path, BossProfile-free). */
    public static List<LootResult> generateFromTags(Set<String> tags, com.ember.duality.threat.ThreatTier threatTier) {
        LootContext ctx = LootContext.builder()
                .threatTier(threatTier).combatResult("VICTORY")
                .dimension(new ResourceLocation("overworld")).build();
        List<LootDefinition> candidates = LootRegistry.getAll().stream()
                .filter(def -> {
                    if (def.getRequiredBossTags().isEmpty()) return true;
                    return def.getRequiredBossTags().stream().anyMatch(tags::contains);
                })
                .filter(def -> evaluateConditions(def, ctx) == null)
                .toList();

        List<LootResult> results = new ArrayList<>();
        for (LootDefinition def : candidates) {
            if (def.isGuaranteed()) {
                int qty = def.getMinQuantity() == def.getMaxQuantity()
                        ? def.getMinQuantity()
                        : def.getMinQuantity() + RNG.nextInt(def.getMaxQuantity() - def.getMinQuantity() + 1);
                results.add(LootResult.builder().definition(def).quantity(qty).rollValue(1.0)
                        .generationReason("Elite guaranteed").build());
            }
        }
        MinecraftForge.EVENT_BUS.post(new LootEvents.LootModified(ctx, results));
        return results;
    }

    /** Elite defeated → generate loot. */
    @SubscribeEvent
    public static void onEliteDefeated(EliteEvents.EliteDefeated event) {
        List<LootResult> results = generateFromTags(
                event.getProfile().getLootTags(), event.getProfile().getThreatTier());
        for (LootResult result : results) {
            MinecraftForge.EVENT_BUS.post(new LootEvents.LootGenerated(result, null));
        }
    }

    /** Map ThreatTier to a default LootTier. */
    public static LootTier threatToLootTier(com.ember.duality.threat.ThreatTier threat) {
        return switch (threat) {
            case COMMON, UNCOMMON -> LootTier.ORDINARY;
            case RARE -> LootTier.EXCEPTIONAL;
            case EPIC -> LootTier.RELIC;
            case LEGENDARY -> LootTier.ANCIENT;
            case GODLIKE -> LootTier.MYTHIC;
        };
    }
}
