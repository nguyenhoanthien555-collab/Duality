package com.ember.duality.element.reaction;

import com.ember.duality.element.AfflictionSnapshot;
import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.ElementStorage;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.executor.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Authoritative v3.0.0 reaction balance table across all 36 elemental reactions.
 *
 * <p>Group A (6 Obvious Opposites) hold the primary burst / multiplier identities:
 * Melt (2.0x / 5.5), Eclipse (1.85x / 5.5), Shatter (+4.5), Steam (1.65x / 4.0), Collapse (4.0),
 * Overcharge (3.5 + 1.25 splash).
 *
 * <p>Group B (6 Short DoTs / Hazards) deal compact damage over <= 2.5–3.0s:
 * Burning (0.75 + 3x0.75), Electro-Charged (1.0 + 3x0.75), Magma (1.5 + 3x0.5),
 * Bloom (2.25 burst at 40t), Storm Cell (2x1.25 over 50t), Galvanic Growth (1.0 + 1.5 battery at 40t).
 *
 * <p>Group C (24 Tactical Debuff / Control / Support reactions) sit at 0.0–1.5 direct damage
 * with crisp 25–70t durations.
 */
class ReactionDamageBalanceTest {

    /** The hardest single headless fallback hit any reaction may land, under a diamond sword swing. */
    private static final float CEILING = 5.5f;
    private static final float DIAMOND_SWORD = 7.0f;

    record Row(String id, ResourceLocation primary, ResourceLocation secondary,
               ReactionExecutor executor, float v3Direct, boolean isOppositeGroupA) {}

    /** All 36 reactions with their v3.0.0 headless direct-damage figures. */
    private static final List<Row> TABLE = List.of(
            // --- Group A: 6 Obvious Opposites (Primary Damage Reactions) ---
            new Row("melt", ElementIds.ICE, ElementIds.FIRE, MeltReaction.INSTANCE, 5.5f, true),
            new Row("eclipse", ElementIds.LIGHT, ElementIds.DARKNESS, EclipseReaction.INSTANCE, 5.5f, true),
            new Row("shatter", ElementIds.ICE, ElementIds.EARTH, ShatterReaction.INSTANCE, 4.5f, true),
            new Row("steam", ElementIds.FIRE, ElementIds.WATER, SteamReaction.INSTANCE, 4.0f, true),
            new Row("collapse", ElementIds.DARKNESS, ElementIds.EARTH, CollapseReaction.INSTANCE, 4.0f, true),
            new Row("overcharge", ElementIds.LIGHTNING, ElementIds.FIRE, OverchargeReaction.INSTANCE, 3.5f, true),

            // --- Group B: 6 Short DoT / Hazard Reactions ---
            new Row("magma", ElementIds.EARTH, ElementIds.FIRE, MagmaReaction.INSTANCE, 1.5f, false),
            new Row("electro_charged", ElementIds.WATER, ElementIds.LIGHTNING, ElectroChargedReaction.INSTANCE, 1.0f, false),
            new Row("galvanic_growth", ElementIds.LIGHTNING, ElementIds.NATURE, GalvanicGrowthReaction.INSTANCE, 1.0f, false),
            new Row("burning", ElementIds.NATURE, ElementIds.FIRE, BurningReaction.INSTANCE, 0.75f, false),
            new Row("bloom", ElementIds.WATER, ElementIds.NATURE, BloomReaction.INSTANCE, 0.0f, false),
            new Row("storm_cell", ElementIds.LIGHTNING, ElementIds.WIND, StormCellReaction.INSTANCE, 0.0f, false),

            // --- Group C: 24 Debuff / Control / Support Reactions ---
            new Row("superconductor", ElementIds.ICE, ElementIds.LIGHTNING, SuperconductorReaction.INSTANCE, 1.5f, false),
            new Row("purify", ElementIds.LIGHT, ElementIds.FIRE, PurifyReaction.INSTANCE, 1.0f, false),
            new Row("firestorm", ElementIds.FIRE, ElementIds.WIND, FirestormReaction.INSTANCE, 0.75f, false),
            new Row("blight", ElementIds.DARKNESS, ElementIds.NATURE, BlightReaction.INSTANCE, 0.5f, false),
            new Row("magnetize", ElementIds.LIGHTNING, ElementIds.EARTH, MagnetizeReaction.INSTANCE, 0.5f, false),
            new Row("sanctum", ElementIds.LIGHT, ElementIds.EARTH, SanctumReaction.INSTANCE, 0.5f, false),
            new Row("verdance", ElementIds.LIGHT, ElementIds.NATURE, VerdanceReaction.INSTANCE, 0.5f, false),
            new Row("aurora", ElementIds.LIGHT, ElementIds.LIGHTNING, AuroraReaction.INSTANCE, 0.5f, false),
            new Row("void_current", ElementIds.DARKNESS, ElementIds.LIGHTNING, VoidCurrentReaction.INSTANCE, 0.5f, false),

            new Row("frozen", ElementIds.WATER, ElementIds.ICE, FrozenReaction.INSTANCE, 0.0f, false),
            new Row("abyssal_decay", ElementIds.DARKNESS, ElementIds.WATER, AbyssalDecayReaction.INSTANCE, 0.0f, false),
            new Row("ashen_blight", ElementIds.DARKNESS, ElementIds.FIRE, AshenBlightReaction.INSTANCE, 0.0f, false),
            new Row("hoarfrost_curse", ElementIds.DARKNESS, ElementIds.ICE, HoarfrostCurseReaction.INSTANCE, 0.0f, false),
            new Row("prism", ElementIds.ICE, ElementIds.LIGHT, PrismReaction.INSTANCE, 0.0f, false),
            new Row("overgrowth", ElementIds.EARTH, ElementIds.NATURE, OvergrowthReaction.INSTANCE, 0.0f, false),
            new Row("mudslide", ElementIds.EARTH, ElementIds.WATER, MudslideReaction.INSTANCE, 0.0f, false),
            new Row("sandstorm", ElementIds.EARTH, ElementIds.WIND, SandstormReaction.INSTANCE, 0.0f, false),
            new Row("frost_spore", ElementIds.ICE, ElementIds.NATURE, FrostSporeReaction.INSTANCE, 0.0f, false),
            new Row("squall", ElementIds.WATER, ElementIds.WIND, SquallReaction.INSTANCE, 0.0f, false),
            new Row("umbral_maw", ElementIds.DARKNESS, ElementIds.WIND, UmbralMawReaction.INSTANCE, 0.0f, false),
            new Row("rime_gale", ElementIds.ICE, ElementIds.WIND, RimeGaleReaction.INSTANCE, 0.0f, false),
            new Row("pollen_burst", ElementIds.NATURE, ElementIds.WIND, PollenBurstReaction.INSTANCE, 0.0f, false),
            new Row("cleanse", ElementIds.LIGHT, ElementIds.WATER, CleanseReaction.INSTANCE, 0.0f, false),
            new Row("radiant_gale", ElementIds.LIGHT, ElementIds.WIND, RadiantGaleReaction.INSTANCE, 0.0f, false)
    );

    @Test
    @DisplayName("Every reaction deals exactly its v3.0.0 balanced damage")
    void everyReactionDealsItsBalancedDamage() {
        for (Row row : TABLE) {
            assertEquals(row.v3Direct(), damageOf(row), 0.001f,
                    row.id() + " deals the wrong direct damage");
        }
    }

    @Test
    @DisplayName("Every DIRECT_DAMAGE reaction effect passes a real built-in ElementIds.* sourceElement")
    void everyDirectDamageEffectPassesRealElementId() {
        for (Row row : TABLE) {
            ReactionResult result = row.executor().execute(context(row.primary(), row.secondary()));
            for (ReactionEffect effect : result.effects()) {
                if (effect.getType() == ReactionEffect.Type.DIRECT_DAMAGE) {
                    assertNotNull(effect.getSourceElement(),
                            row.id() + " emitted DIRECT_DAMAGE with null sourceElement");
                    assertTrue(ElementIds.isBuiltIn(effect.getSourceElement()),
                            row.id() + " emitted DIRECT_DAMAGE with non-element ID: " + effect.getSourceElement());
                }
            }
        }
    }

    @Test
    @DisplayName("The table covers all 36 reactions, once each")
    void theTableIsComplete() {
        assertEquals(36, TABLE.size());
        assertEquals(36, TABLE.stream().map(Row::id).distinct().count());
    }

    @Test
    @DisplayName("Order of application does not change the damage")
    void reverseOrderDealsTheSameDamage() {
        for (Row row : TABLE) {
            float forward = damageOf(row.executor(), row.primary(), row.secondary());
            float reverse = damageOf(row.executor(), row.secondary(), row.primary());
            assertEquals(forward, reverse, 0.001f, row.id() + " damage depends on aura order");
        }
    }

    @Test
    @DisplayName("No reaction out-damages a diamond sword swing")
    void theCeilingHolds() {
        for (Row row : TABLE) {
            assertTrue(row.v3Direct() <= CEILING,
                    row.id() + " deals " + row.v3Direct() + ", above the " + CEILING + " ceiling");
        }
        assertTrue(CEILING < DIAMOND_SWORD);
    }

    @Test
    @DisplayName("Group A (6 Obvious Opposites) strictly out-damage all 30 non-opposite reactions")
    void oppositesOutrankAllUtilityAndDotReactions() {
        float minOpposite = (float) TABLE.stream().filter(Row::isOppositeGroupA).mapToDouble(Row::v3Direct).min().orElseThrow();
        float maxNonOpposite = (float) TABLE.stream().filter(r -> !r.isOppositeGroupA()).mapToDouble(Row::v3Direct).max().orElseThrow();
        assertEquals(6L, TABLE.stream().filter(Row::isOppositeGroupA).count());
        assertTrue(minOpposite > maxNonOpposite,
                "Lowest opposite (" + minOpposite + ") must exceed highest non-opposite (" + maxNonOpposite + ")");
        assertTrue(maxNonOpposite <= 1.5f,
                "Non-opposite direct hits must stay in the <= 1.5 utility/DoT band");
    }

    @Test
    @DisplayName("Melt is the signature 2.0x opposite amplifier")
    void meltIsTheSignatureOpposite() {
        Row melt = row("melt");
        assertEquals(5.5f, melt.v3Direct(), 0.001f);
        assertEquals(2.0f, MeltReaction.TRIGGER_MULTIPLIER, 0.001f);
        assertEquals(36.0f, MeltReaction.MAX_BONUS_CAP, 0.001f);
    }

    @Test
    @DisplayName("Cleanse is purely supportive and deals zero damage")
    void cleanseIsTheSupportiveException() {
        assertEquals(0.0f, row("cleanse").v3Direct(), 0.001f);
    }

    @Test
    @DisplayName("Config defaults match the inline fallbacks, so a fresh config cannot restore old damage")
    void configDefaultsMatchTheInlineFallbacks() throws IOException {
        Map<String, Float> defaults = configDefaults();

        Map<String, String> owners = new LinkedHashMap<>();
        owners.put("steam_damage", "SteamReaction");
        owners.put("collapse_damage", "CollapseReaction");
        owners.put("burning_damage", "BurningReaction");
        owners.put("electro_damage", "ElectroChargedReaction");
        owners.put("firestorm_damage", "FirestormReaction");

        for (Map.Entry<String, String> entry : owners.entrySet()) {
            String key = entry.getKey();
            Float configured = defaults.get(key);
            assertNotNull(configured, key + " is no longer defined in ElementConfig");

            float fallback = inlineFallback(entry.getValue());
            assertEquals(fallback, configured, 0.001f,
                    "ElementConfig default for " + key + " disagrees with " + entry.getValue() + " fallback");
        }
    }

    @Test
    @DisplayName("Config-backed reactions fall back to the figure this table pins")
    void inlineFallbacksMatchTheTable() throws IOException {
        Map<String, String> owners = Map.of(
                "steam", "SteamReaction",
                "collapse", "CollapseReaction",
                "burning", "BurningReaction",
                "electro_charged", "ElectroChargedReaction",
                "firestorm", "FirestormReaction");

        for (Map.Entry<String, String> entry : owners.entrySet()) {
            assertEquals(row(entry.getKey()).v3Direct(), inlineFallback(entry.getValue()), 0.001f,
                    entry.getValue() + "'s inline fallback disagrees with the balance table");
        }
    }

    @Test
    @DisplayName("Secondary hits stay at or below the primary hit that spawned them")
    void secondaryHitsStayBelowTheirPrimary() throws IOException {
        assertSecondaryAtMostPrimary("aurora", "AuroraReaction", "ARC_DAMAGE", true);
        assertSecondaryAtMostPrimary("void_current", "VoidCurrentReaction", "FORK_DAMAGE", true);
        assertSecondaryAtMostPrimary("overcharge", "OverchargeReaction", "DISCHARGE_DAMAGE", true);
        assertSecondaryAtMostPrimary("firestorm", "FirestormReaction", "SPREAD_DAMAGE", true);
        assertSecondaryAtMostPrimary("blight", "BlightReaction", "BLIGHT_TICK_DAMAGE", false);
    }

    @Test
    @DisplayName("Hazard entities stay nerfed and bounded (<= 2.5s)")
    void hazardTotalsStayBounded() throws IOException {
        float magmaTotal = entityFloat("MagmaPuddle", "TICK_DAMAGE") * entityInt("MagmaPuddle", "MAX_PULSES");
        assertEquals(4.5f, magmaTotal, 0.001f, "MagmaPuddle deals 3 x 1.5 = 4.5 over 50t");
        assertEquals(50, entityInt("MagmaPuddle", "LIFETIME_TICKS"));

        assertEquals(1.0f, entityFloat("VaporCloud", "TICK_DAMAGE"), 0.001f, "VaporCloud deals 1.0 damage");
        assertEquals(40, entityInt("VaporCloud", "LIFETIME_TICKS"));

        assertEquals(5.0f, entityFloat("BloomCore", "BURST_DAMAGE"), 0.001f);
        assertEquals(40, entityInt("BloomCore", "LIFETIME_TICKS"));

        assertEquals(1.25f, entityFloat("StormCell", "ZAP_DAMAGE"), 0.001f);
        assertEquals(50, entityInt("StormCell", "LIFETIME_TICKS"));

        assertEquals(1.5f, entityFloat("SporeBattery", "ZAP_DAMAGE"), 0.001f);
        assertEquals(40, entityInt("SporeBattery", "LIFETIME_TICKS"));

        assertEquals(1.25f, entityFloat("FrostSpore", "TICK_DAMAGE"), 0.001f);
        assertEquals(40, entityInt("FrostSpore", "LIFETIME_TICKS"));
    }

    @Test
    @DisplayName("Damage-over-time drips match v3.0.0 targets")
    void dotDripsCameDown() throws IOException {
        assertEquals(0.75f, startArgument("BurningReaction", "startBurning"), 0.001f);
        assertEquals(0.75f, startArgument("ElectroChargedReaction", "startElectroCharged"), 0.001f);
        assertEquals(0.5f, constant("BlightReaction", "BLIGHT_TICK_DAMAGE"), 0.001f);
        assertEquals(1.0f, constant("VerdanceReaction", "VERDANCE_TICK_HEAL"), 0.001f);
    }

    @Test
    @DisplayName("The control quartet's durations are crisp (25–45t)")
    void controlQuartetDripsStaySmall() throws IOException {
        assertEquals(0, intConstant("AshenBlightReaction", "WITHER_AMPLIFIER"));
        assertEquals(45, intConstant("AshenBlightReaction", "WITHER_TICKS"));
        assertEquals(0, intConstant("HoarfrostCurseReaction", "WITHER_AMPLIFIER"));
        assertEquals(45, intConstant("HoarfrostCurseReaction", "CURSE_TICKS"));
        assertEquals(40, intConstant("HoarfrostCurseReaction", "WITHER_TICKS"));
        assertEquals(25, intConstant("OvergrowthReaction", "ROOT_TICKS"));
        assertEquals(35, intConstant("MudslideReaction", "MUD_TICKS"));
    }

    @Test
    @DisplayName("Superconductor's frozen double is decided in the pinned effect, not added on top")
    void superconductorDoublesAgainstTheFrozenState() throws IOException {
        assertEquals(2.0f, constant("SuperconductorReaction", "FROZEN_MULTIPLIER"), 0.001f);
        assertEquals(1.5f, row("superconductor").v3Direct(), 0.001f);

        String src = Files.readString(executorSrc("SuperconductorReaction"), StandardCharsets.UTF_8);
        assertTrue(src.contains("ReactionStateManager.isFrozen(target)"));
        assertTrue(src.contains("damage *= FROZEN_MULTIPLIER"));
        assertFalse(src.contains(".hurt("));
    }

    @Test
    @DisplayName("The frozen shatter trigger uses ShatterReaction.SHATTER_DAMAGE (4.5f) without canceling melee hits")
    void theShatterTriggerAgreesWithTheShatterReaction() throws IOException {
        Path src = Path.of("src", "main", "java", "com", "ember", "duality", "element", "reaction",
                "ReactionStateManager.java");
        String body = Files.readString(src, StandardCharsets.UTF_8);

        assertTrue(body.contains("ShatterReaction.SHATTER_DAMAGE"),
                "ReactionStateManager must reference ShatterReaction.SHATTER_DAMAGE");
        assertTrue(body.contains("event.setAmount(event.getAmount() + bonus)"),
                "Physical Shatter must add bonus damage onto the triggering hit instead of canceling it");
        assertEquals(row("shatter").v3Direct(), ShatterReaction.SHATTER_DAMAGE, 0.001f);
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private static Row row(String id) {
        return TABLE.stream().filter(r -> r.id().equals(id)).findFirst()
                .orElseThrow(() -> new AssertionError("no row for " + id + " in the balance table"));
    }

    private static float damageOf(Row row) {
        return damageOf(row.executor(), row.primary(), row.secondary());
    }

    private static float damageOf(ReactionExecutor executor, ResourceLocation existing, ResourceLocation incoming) {
        return executor.execute(context(existing, incoming)).effects().stream()
                .filter(e -> e.getType() == ReactionEffect.Type.DIRECT_DAMAGE)
                .map(ReactionEffect::getFloatParam)
                .findFirst().orElse(0.0f);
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

    private static void assertSecondaryAtMostPrimary(String id, String executor, String constant, boolean strict) throws IOException {
        float secondary = constant(executor, constant);
        float primary = row(id).v3Direct();
        if (strict) {
            assertTrue(secondary < primary,
                    id + "'s " + constant + " (" + secondary + ") must stay below its primary (" + primary + ")");
        } else {
            assertTrue(secondary <= primary,
                    id + "'s " + constant + " (" + secondary + ") must stay at or below its primary (" + primary + ")");
        }
    }

    private static Path executorSrc(String simpleName) {
        return Path.of("src", "main", "java", "com", "ember", "duality", "element", "reaction",
                "executor", simpleName + ".java");
    }

    private static float entityFloat(String entity, String name) throws IOException {
        String body = Files.readString(entitySrc(entity), StandardCharsets.UTF_8);
        Matcher m = Pattern.compile("float\\s+" + Pattern.quote(name) + "\\s*=\\s*([0-9.]+)f").matcher(body);
        assertTrue(m.find(), entity + " no longer declares " + name);
        return Float.parseFloat(m.group(1));
    }

    private static int entityInt(String entity, String name) throws IOException {
        String body = Files.readString(entitySrc(entity), StandardCharsets.UTF_8);
        Matcher m = Pattern.compile("int\\s+" + Pattern.quote(name) + "\\s*=\\s*(-?\\d+)").matcher(body);
        assertTrue(m.find(), entity + " no longer declares " + name);
        return Integer.parseInt(m.group(1));
    }

    private static Path entitySrc(String simpleName) {
        return Path.of("src", "main", "java", "com", "ember", "duality", "element", "reaction",
                "entity", simpleName + ".java");
    }

    private static float constant(String executor, String name) throws IOException {
        String body = Files.readString(executorSrc(executor), StandardCharsets.UTF_8);
        Matcher m = Pattern.compile("float\\s+" + Pattern.quote(name) + "\\s*=\\s*([0-9.]+)f").matcher(body);
        assertTrue(m.find(), executor + " no longer declares " + name);
        return Float.parseFloat(m.group(1));
    }

    private static int intConstant(String executor, String name) throws IOException {
        String body = Files.readString(executorSrc(executor), StandardCharsets.UTF_8);
        Matcher m = Pattern.compile("int\\s+" + Pattern.quote(name) + "\\s*=\\s*(-?\\d+)").matcher(body);
        assertTrue(m.find(), executor + " no longer declares " + name);
        return Integer.parseInt(m.group(1));
    }

    private static float inlineFallback(String executor) throws IOException {
        String body = Files.readString(executorSrc(executor), StandardCharsets.UTF_8);
        Matcher m = Pattern.compile("ElementConfig\\.\\w+\\.get\\(\\)\\.floatValue\\(\\)\\s*:\\s*([0-9.]+)f")
                .matcher(body);
        assertTrue(m.find(), executor + " no longer reads its damage from ElementConfig with a fallback");
        float value = Float.parseFloat(m.group(1));
        assertFalse(m.find(), executor + " has more than one config fallback, so this read is ambiguous");
        return value;
    }

    private static float startArgument(String executor, String method) throws IOException {
        String body = Files.readString(executorSrc(executor), StandardCharsets.UTF_8);
        Matcher m = Pattern.compile(Pattern.quote(method) + "\\(target,\\s*\\d+,\\s*([0-9.]+)f").matcher(body);
        assertTrue(m.find(), executor + " no longer calls " + method + " with a literal tick damage");
        return Float.parseFloat(m.group(1));
    }

    private static Map<String, Float> configDefaults() throws IOException {
        Path src = Path.of("src", "main", "java", "com", "ember", "duality", "element", "ElementConfig.java");
        String body = Files.readString(src, StandardCharsets.UTF_8);

        Map<String, Float> defaults = new LinkedHashMap<>();
        Matcher m = Pattern.compile("defineInRange\\(\"(\\w+_damage)\",\\s*([0-9.]+),").matcher(body);
        while (m.find()) {
            defaults.put(m.group(1), Float.parseFloat(m.group(2)));
        }
        assertFalse(defaults.isEmpty(), "ElementConfig declares no *_damage defaults any more");
        return defaults;
    }
}
