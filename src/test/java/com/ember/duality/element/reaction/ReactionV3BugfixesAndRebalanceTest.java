package com.ember.duality.element.reaction;

import com.ember.duality.element.AfflictionSnapshot;
import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.ElementStorage;
import com.ember.duality.element.reaction.chain.BuiltInChainRegistrar;
import com.ember.duality.element.reaction.chain.ChainReactionRegistry;
import com.ember.duality.element.reaction.chain.ChainReactionRule;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffectContext;
import com.ember.duality.element.reaction.effect.ReactionEffectExecutor;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import com.ember.duality.element.reaction.executor.*;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Regression test suite for all 10 Phase 1 / v3.0.0 elemental reaction bugfixes and opposite-element
 * amplifier arithmetic.
 */
class ReactionV3BugfixesAndRebalanceTest {

    private static final Path REACTION_JAVA = Path.of("src", "main", "java", "com", "ember", "duality", "element", "reaction");
    private static final Path REACTIONS_JSON = Path.of("src", "main", "resources", "data", "duality", "duality", "reactions");

    @BeforeEach
    void setUp() {
        ChainReactionRegistry.clearForTesting();
    }

    @AfterEach
    void tearDown() {
        ChainReactionRegistry.clearForTesting();
    }

    @Test
    @DisplayName("Bug 1: Magnetize slow is timed (30t) and tracked by ReactionStateManager, never permanent")
    void magnetizeSlowExpiresCleanly() throws IOException {
        String exec = read(REACTION_JAVA.resolve("effect/ReactionEffectExecutor.java"));
        assertTrue(exec.contains("ReactionStateManager.startReactionSlow("),
                "ReactionEffectExecutor.SLOW must delegate to ReactionStateManager.startReactionSlow");
        assertTrue(exec.contains("ElementConfig.slowAmount"),
                "ReactionEffectExecutor.SLOW must consult ElementConfig.slowAmount");
        assertFalse(exec.contains("addTransientModifier(new AttributeModifier(REACTION_SLOW_UUID"),
                "ReactionEffectExecutor must not add an untracked permanent REACTION_SLOW_UUID modifier");

        String state = read(REACTION_JAVA.resolve("ReactionStateManager.java"));
        assertTrue(state.contains("REACTION_SLOW_STATES"), "ReactionStateManager must track timed slow expiry");
        assertTrue(state.contains("stopReactionSlow(entity)"), "Expired slow must remove REACTION_SLOW_UUID");

        ReactionResult res = MagnetizeReaction.INSTANCE.execute(context(ElementIds.LIGHTNING, ElementIds.EARTH));
        ReactionEffect slow = res.effects().stream()
                .filter(e -> e.getType() == ReactionEffect.Type.SLOW)
                .findFirst().orElseThrow();
        assertEquals(30, slow.getIntParam(), "Magnetize slow must last 30 ticks (1.5s)");
        assertEquals(-0.30, slow.getDoubleParam(), 1e-6);
    }

    @Test
    @DisplayName("Bug 2: Support reactions (Sanctum, Verdance, Purify) are team-aware: 0 dmg to allies, never buff/heal hostiles")
    void supportReactionsAreTeamAware() throws IOException {
        for (String name : List.of("SanctumReaction.java", "VerdanceReaction.java", "PurifyReaction.java")) {
            String src = read(REACTION_JAVA.resolve("executor/" + name));
            assertTrue(src.contains("ReactionSupportTargeting.isSupportAlly("),
                    name + " must classify allies vs hostiles through ReactionSupportTargeting");
            assertTrue(src.contains("isAlly\n                ? List.of(ReactionEffects.metadata("),
                    name + " must emit 0.0 damage (metadata only) when target is an ally");
        }

        String sanctum = read(REACTION_JAVA.resolve("executor/SanctumReaction.java"));
        assertTrue(sanctum.contains("startSanctumShred(target, SANCTUM_TICKS)"),
                "Sanctum must shred hostile armor (-2) instead of buffing hostiles");
        assertEquals(3.0, ReactionStateManager.SANCTUM_ARMOR_BONUS, 1e-6);
        assertEquals(-2.0, ReactionStateManager.SANCTUM_SHRED_ARMOR, 1e-6);

        String verdance = read(REACTION_JAVA.resolve("executor/VerdanceReaction.java"));
        assertTrue(verdance.contains("startVerdanceSap("),
                "Verdance must apply minor heal reduction to hostiles and never heal them");

        assertFalse(ReactionSupportTargeting.isSupportAlly(null, null));
    }

    @Test
    @DisplayName("Bug 3: ReactionEffectExecutor resolves real ElementIds.* instead of reaction IDs")
    void effectiveElementResolvesRealElementId() {
        ReactionDefinition firestormDef = new ReactionDefinition.Builder(new ResourceLocation("duality", "firestorm"))
                .pair(ElementIds.FIRE, ElementIds.WIND)
                .build();

        ReactionEffect explicit = ReactionEffects.damage(ElementIds.LIGHTNING, 3.0f);
        assertEquals(ElementIds.LIGHTNING, ReactionEffectExecutor.resolveEffectiveElementForDefinition(explicit, firestormDef));

        ReactionEffect implicit = ReactionEffects.damage(3.0f);
        assertEquals(ElementIds.FIRE, ReactionEffectExecutor.resolveEffectiveElementForDefinition(implicit, firestormDef),
                "Even if a caller omits sourceElement, fallback must use primaryElement before reaction ID");
    }

    @Test
    @DisplayName("Bug 4: Fixed chain rules (no blind Burning/Electro-Charged, Eclipse capped to 1 utility chain, Aurora re-seeds Light)")
    void chainsAreValidAndEclipseCapped() throws IOException {
        BuiltInChainRegistrar.registerAll();

        for (ChainReactionRule rule : ChainReactionRegistry.getAll()) {
            assertNotEquals(new ResourceLocation("duality", "burning"), rule.getNextReactionId(),
                    "No chain rule may blindly trigger Burning");
            assertNotEquals(new ResourceLocation("duality", "electro_charged"), rule.getNextReactionId(),
                    "No chain rule may blindly trigger Electro-Charged");
        }

        List<ChainReactionRule> eclipseRules = ChainReactionRegistry.lookup(new ResourceLocation("duality", "eclipse"));
        assertEquals(1, eclipseRules.size(), "Eclipse must have at most 1 utility chain");
        assertEquals(new ResourceLocation("duality", "void_current"), eclipseRules.get(0).getNextReactionId());

        String aurora = read(REACTION_JAVA.resolve("executor/AuroraReaction.java"));
        assertTrue(aurora.contains("ElementManager.applyElement(target, ElementIds.LIGHT"),
                "Aurora must re-seed Light when chained after Radiant Gale consumed Light");
    }

    @Test
    @DisplayName("Bug 5: No hardcoded (0.5, 0.5) fixed-direction knockback anywhere in reaction package")
    void noFixedDirectionKnockback() throws IOException {
        try (Stream<Path> files = Files.walk(REACTION_JAVA)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                String code = read(file).replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("(?m)//.*$", "");
                assertFalse(code.contains("0.5, 0.5)"),
                        file.getFileName() + " still uses hardcoded fixed-direction knockback (0.5, 0.5)");
            }
        }
        double[] fallback = ReactionEffectExecutor.radialKnockbackVector(null, null);
        assertEquals(1.0, Math.hypot(fallback[0], fallback[1]), 1e-6, "Fallback knockback vector must be unit length");
    }

    @Test
    @DisplayName("Bug 6: Physical Shatter preserves player melee hits and adds scaled +4.5 bonus")
    void physicalShatterPreservesMeleeHit() throws IOException {
        String state = read(REACTION_JAVA.resolve("ReactionStateManager.java"));
        int attackIdx = state.indexOf("public static void onLivingAttack(");
        int attackEnd = state.indexOf("\n    }", attackIdx);
        String attackBody = state.substring(attackIdx, attackEnd);
        assertFalse(attackBody.contains("triggerShatter"),
                "onLivingAttack must NOT cancel player melee hits and replace them with triggerShatter");

        int shatterIdx = state.indexOf("public static void onPhysicalShatterHurt(");
        assertTrue(shatterIdx > 0, "ReactionStateManager must handle physical Shatter in onPhysicalShatterHurt");
        int shatterEnd = state.indexOf("\n    }", shatterIdx);
        String shatterBody = state.substring(shatterIdx, shatterEnd);
        assertFalse(shatterBody.contains("setCanceled(true)"), "Physical Shatter must never cancel the melee hit");
        assertTrue(shatterBody.contains("event.setAmount(event.getAmount() + bonus)"),
                "Physical Shatter must add scaled Shatter bonus onto the melee hit");
        assertEquals(4.5f, ShatterReaction.SHATTER_DAMAGE, 1e-6f);
    }

    @Test
    @DisplayName("Bug 7: JSON consumption matches Java executors 100%, freezeDuration=35 wired, 60t freeze immunity")
    void jsonAndConfigAreSynced() throws IOException {
        BuiltInReactionRegistrar.registerAll();
        try (Stream<Path> files = Files.list(REACTIONS_JSON)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                JsonObject json = JsonParser.parseString(read(file)).getAsJsonObject();
                String id = file.getFileName().toString().replace(".json", "");
                ResourceLocation primary = new ResourceLocation(json.get("primaryElement").getAsString());
                ResourceLocation secondary = new ResourceLocation(json.get("secondaryElement").getAsString());
                boolean jsonRemovePrimary = json.get("removePrimary").getAsBoolean();
                boolean jsonRemoveSecondary = json.get("removeSecondary").getAsBoolean();

                ReactionExecutor executor = com.ember.duality.element.reaction.loader.ReactionExecutorFactory
                        .create(json.get("executorType").getAsString());
                assertNotNull(executor, "Missing executor for " + id);
                ReactionResult result = executor.execute(context(primary, secondary));

                assertEquals(jsonRemovePrimary, result.consumePrimary(),
                        id + ".json removePrimary disagrees with Java executor consumePrimary");
                assertEquals(jsonRemoveSecondary, result.consumeSecondary(),
                        id + ".json removeSecondary disagrees with Java executor consumeSecondary");
            }
        }

        String frozen = read(REACTION_JAVA.resolve("executor/FrozenReaction.java"));
        assertTrue(frozen.contains("ElementConfig.freezeDuration"), "FrozenReaction must read ElementConfig.freezeDuration");
        assertTrue(frozen.contains("isFreezeImmune(target)"), "FrozenReaction must respect freeze immunity CD");
        assertEquals(35, FrozenReaction.DEFAULT_FREEZE_TICKS);
        assertEquals(60, ReactionStateManager.FREEZE_IMMUNITY_TICKS);

        String config = read(Path.of("src", "main", "java", "com", "ember", "duality", "element", "ElementConfig.java"));
        assertTrue(config.contains("\"freeze_duration_ticks\", 35,"), "ElementConfig freezeDuration default must be 35");
    }

    @Test
    @DisplayName("Bug 8: Combined Darkness + Blight/Abyssal Decay healing reduction is capped at -50%")
    void combinedHealReductionCappedAtFiftyPercent() {
        // Darkness 50% + Blight 30% used to compound to 0.50 * 0.70 = 0.35 (-65%); must now cap at 0.50 (-50%).
        assertEquals(0.50f, ReactionStateManager.combinedHealingMultiplier(0.50f, 0.70f), 1e-6f);
        // Darkness 35% + Blight 30% -> 0.65 * 0.70 = 0.455 -> capped at 0.50
        assertEquals(0.50f, ReactionStateManager.combinedHealingMultiplier(0.35f, 0.70f), 1e-6f);
        // Darkness 15% + Blight 30% -> 0.85 * 0.70 = 0.595 (above 0.50 floor, preserved)
        assertEquals(0.595f, ReactionStateManager.combinedHealingMultiplier(0.15f, 0.70f), 1e-6f);
        // No Darkness + Blight 30% -> 0.70
        assertEquals(0.70f, ReactionStateManager.combinedHealingMultiplier(0.0f, 0.70f), 1e-6f);
        // No Darkness + Abyssal Decay 25% -> 0.75
        assertEquals(0.75f, ReactionStateManager.combinedHealingMultiplier(0.0f, 0.75f), 1e-6f);
    }

    @Test
    @DisplayName("Bug 9: Opposite-element amplifying arithmetic (Melt 2.0x, Steam 1.65x, Eclipse 1.85x) respects caps and fallbacks")
    void oppositeElementAmplifierArithmetic() {
        // Melt 2.0x: 8.0 hit -> +8.0 bonus; 20.0 hit -> +20.0 bonus; 50.0 hit -> capped at +36.0; no hit -> 5.5 fallback
        assertEquals(8.0f, ReactionStateManager.computeAmplifiedBonus(8.0f, MeltReaction.TRIGGER_MULTIPLIER, MeltReaction.FALLBACK_BURST, MeltReaction.MAX_BONUS_CAP), 1e-6f);
        assertEquals(20.0f, ReactionStateManager.computeAmplifiedBonus(20.0f, MeltReaction.TRIGGER_MULTIPLIER, MeltReaction.FALLBACK_BURST, MeltReaction.MAX_BONUS_CAP), 1e-6f);
        assertEquals(36.0f, ReactionStateManager.computeAmplifiedBonus(50.0f, MeltReaction.TRIGGER_MULTIPLIER, MeltReaction.FALLBACK_BURST, MeltReaction.MAX_BONUS_CAP), 1e-6f);
        assertEquals(5.5f, ReactionStateManager.computeAmplifiedBonus(0.0f, MeltReaction.TRIGGER_MULTIPLIER, MeltReaction.FALLBACK_BURST, MeltReaction.MAX_BONUS_CAP), 1e-6f);

        // Steam 1.65x: 8.0 hit -> +5.2 bonus (total 13.2); no hit -> 4.0 fallback
        assertEquals(5.2f, ReactionStateManager.computeAmplifiedBonus(8.0f, SteamReaction.TRIGGER_MULTIPLIER, 4.0f, SteamReaction.MAX_BONUS_CAP), 1e-5f);
        assertEquals(4.0f, ReactionStateManager.computeAmplifiedBonus(0.0f, SteamReaction.TRIGGER_MULTIPLIER, 4.0f, SteamReaction.MAX_BONUS_CAP), 1e-6f);

        // Eclipse 1.85x: 8.0 hit -> +6.8 bonus (total 14.8); no hit -> 5.5 fallback
        assertEquals(6.8f, ReactionStateManager.computeAmplifiedBonus(8.0f, EclipseReaction.TRIGGER_MULTIPLIER, EclipseReaction.FALLBACK_BURST, EclipseReaction.MAX_BONUS_CAP), 1e-5f);
        assertEquals(5.5f, ReactionStateManager.computeAmplifiedBonus(0.0f, EclipseReaction.TRIGGER_MULTIPLIER, EclipseReaction.FALLBACK_BURST, EclipseReaction.MAX_BONUS_CAP), 1e-6f);
    }

    private static ReactionContext context(ResourceLocation existing, ResourceLocation incoming) {
        ElementStorage storage = new ElementStorage();
        ElementAffliction existingAffliction =
                new ElementAffliction(existing, 100, 1, 1, AfflictionSource.unknown(), 0L, new CompoundTag());
        storage.setAfflictionDirect(existingAffliction);

        AfflictionSnapshot incomingSnapshot =
                new AfflictionSnapshot(incoming, 100, 100, 1, 1, AfflictionSource.unknown(), 0L, new CompoundTag());

        return new ReactionContext(null, existingAffliction, incomingSnapshot, storage, 0L, AfflictionSource.unknown());
    }

    private static String read(Path path) throws IOException {
        assertTrue(Files.exists(path), "Missing file: " + path);
        return Files.readString(path, StandardCharsets.UTF_8).replace("\r\n", "\n");
    }
}
