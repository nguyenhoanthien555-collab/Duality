package com.ember.duality.element.reaction;

import com.ember.duality.element.AfflictionSnapshot;
import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.ElementStorage;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.executor.CleanseReaction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Regression suite for the reported Cleanse bug: cleansing a target made that target lose health.
 *
 * <p><b>Root cause.</b> {@code CleanseReaction} returned {@code ReactionEffects.damage(4.0f)}
 * alongside its metadata. {@code ReactionEffectExecutor} has exactly one {@code hurt(} call, in
 * {@code case DIRECT_DAMAGE}, and it zeroes {@code invulnerableTime} first - so the effect landed
 * unconditionally, on players included. The purge helpers ({@code stopAbyssalDecay},
 * {@code stopBlight}) are plain map removals and never touched health, and the Light escalation
 * only refreshes an aura, so the emitted effect list was the whole of it.
 *
 * <p>Two things are asserted here, because either alone would be weak. The behavioural half checks
 * the effect list Cleanse actually returns. The source half bans the call textually, because the
 * bug was a single re-added line and a future edit would otherwise reintroduce it in a form the
 * effect-list check could only catch after the fact. The mechanism assertion links the two: it
 * pins that DIRECT_DAMAGE really is the only route from an effect list to {@code hurt}, which is
 * what makes "emits no DIRECT_DAMAGE" equivalent to "deals no damage".
 */
class CleanseReactionTest {

    private static final Path CLEANSE_SRC = Path.of("src", "main", "java", "com", "ember", "duality",
            "element", "reaction", "executor", "CleanseReaction.java");

    private static final Path EFFECT_EXECUTOR_SRC = Path.of("src", "main", "java", "com", "ember", "duality",
            "element", "reaction", "effect", "ReactionEffectExecutor.java");

    /**
     * Effect types that cost the target health, directly or over time. A supportive reaction may
     * emit none of them. FREEZE, SLOW and KNOCKBACK are absent on purpose: they are controlling,
     * not damaging, and banning them would over-constrain a future Cleanse design.
     */
    private static final Set<ReactionEffect.Type> HARMFUL =
            EnumSet.of(ReactionEffect.Type.DIRECT_DAMAGE,
                    ReactionEffect.Type.SET_FIRE,
                    ReactionEffect.Type.LIGHTNING_STRIKE);

    // ------------------------------------------------------------------
    // The bug
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Cleanse emits no damaging effect, in either application order")
    void cleanseEmitsNoDamagingEffect() {
        for (ReactionResult result : List.of(
                CleanseReaction.INSTANCE.execute(context(ElementIds.LIGHT, ElementIds.WATER)),
                CleanseReaction.INSTANCE.execute(context(ElementIds.WATER, ElementIds.LIGHT)))) {

            for (ReactionEffect effect : result.effects()) {
                assertFalse(HARMFUL.contains(effect.getType()),
                        "Cleanse emitted a " + effect.getType() + " effect. Cleansing a target must "
                                + "never cost that target health.");
            }
        }
    }

    @Test
    @DisplayName("Cleanse emits no DIRECT_DAMAGE at any magnitude, not merely a small one")
    void cleanseDamageIsAbsentNotReduced() {
        ReactionResult result = CleanseReaction.INSTANCE.execute(context(ElementIds.LIGHT, ElementIds.WATER));

        long damaging = result.effects().stream()
                .filter(e -> e.getType() == ReactionEffect.Type.DIRECT_DAMAGE)
                .count();

        assertEquals(0L, damaging, "Cleanse must carry no DIRECT_DAMAGE effect at all. Shrinking the "
                + "number instead of removing the effect leaves the bug in place at a smaller size.");
    }

    @Test
    @DisplayName("CleanseReaction does not construct a damage effect anywhere in its source")
    void cleanseSourceDoesNotBuildDamage() throws IOException {
        String src = Files.readString(CLEANSE_SRC, StandardCharsets.UTF_8);

        assertFalse(src.contains("ReactionEffects.damage("),
                "CleanseReaction.java calls ReactionEffects.damage(. That single line is the bug: it "
                        + "reaches the one hurt( call in ReactionEffectExecutor and hurts the target "
                        + "being cleansed.");
        assertFalse(src.contains("ReactionEffect.Type.DIRECT_DAMAGE"),
                "CleanseReaction.java builds a DIRECT_DAMAGE effect by hand, which routes to the same "
                        + "hurt( call as the ReactionEffects.damage( helper.");
    }

    // ------------------------------------------------------------------
    // The mechanism the assertion above relies on
    // ------------------------------------------------------------------

    @Test
    @DisplayName("DIRECT_DAMAGE is the only effect type that reaches hurt()")
    void directDamageIsTheOnlyRouteToHurt() throws IOException {
        String src = Files.readString(EFFECT_EXECUTOR_SRC, StandardCharsets.UTF_8);

        int hurts = src.split("\\.hurt\\(", -1).length - 1;
        assertEquals(1, hurts, "ReactionEffectExecutor should contain exactly one hurt( call. If a "
                + "second appears, 'Cleanse emits no DIRECT_DAMAGE' stops being enough to prove "
                + "Cleanse deals no damage, and this suite needs extending to cover the new route.");

        int damageCase = src.indexOf("case DIRECT_DAMAGE");
        int healCase = src.indexOf("case HEAL");
        int hurtCall = src.indexOf(".hurt(");
        assertTrue(damageCase >= 0 && healCase > damageCase,
                "expected the DIRECT_DAMAGE branch to precede the HEAL branch");
        assertTrue(hurtCall > damageCase && hurtCall < healCase,
                "the hurt( call must sit inside the DIRECT_DAMAGE branch; it now sits elsewhere, so "
                        + "some other effect type can damage the target");
    }

    // ------------------------------------------------------------------
    // Behaviour that must survive the fix
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Cleanse still triggers, preserves Light and consumes Water")
    void cleanseKeepsItsResonanceContract() {
        ReactionResult result = CleanseReaction.INSTANCE.execute(context(ElementIds.LIGHT, ElementIds.WATER));

        assertTrue(result.triggered(), "Cleanse must still trigger");
        assertFalse(result.consumePrimary(), "Light must survive: Cleanse is a resonance");
        assertTrue(result.consumeSecondary(), "Water is the catalyst and must be consumed");
        assertFalse(result.cancelIncoming(), "Cleanse must not cancel the incoming application");
        assertTrue(result.stateChanged(), "Cleanse changes state: it purges the decay states");
    }

    @Test
    @DisplayName("Cleanse still reports itself, so listeners and VFX keep firing")
    void cleanseStillCarriesItsMetadata() {
        ReactionResult result = CleanseReaction.INSTANCE.execute(context(ElementIds.LIGHT, ElementIds.WATER));

        assertTrue(result.metadata().getBoolean("cleanse"),
                "the result tag must still flag the reaction as cleanse");
        assertTrue(result.effects().stream()
                        .anyMatch(e -> e.getType() == ReactionEffect.Type.CUSTOM_METADATA
                                && "cleanse".equals(e.getStringParam())),
                "removing the damage effect must not have removed the metadata effect with it; that "
                        + "is what downstream listeners key off");
    }

    @Test
    @DisplayName("Cleanse still purges the healing-denial states")
    void cleanseStillPurges() throws IOException {
        // The purge runs against a live LivingEntity, which a unit test has no way to construct, so
        // the calls are asserted at the source. They are the reason Cleanse exists; dropping them
        // while removing the damage would leave a reaction that does nothing at all.
        String src = Files.readString(CLEANSE_SRC, StandardCharsets.UTF_8);

        assertTrue(src.contains("ReactionStateManager.stopAbyssalDecay("),
                "Cleanse must still strip Abyssal Decay");
        assertTrue(src.contains("ReactionStateManager.stopBlight("),
                "Cleanse must still strip Blight");
        assertTrue(src.contains("ElementManager.refreshElement("),
                "Cleanse must still refresh the preserved Light aura");
    }

    // ------------------------------------------------------------------
    // Helper
    // ------------------------------------------------------------------

    /** Mirrors the context helper in {@link ReactionAlignmentTaxonomyTest}: no world, no entity. */
    private static ReactionContext context(ResourceLocation existing, ResourceLocation incoming) {
        ElementStorage storage = new ElementStorage();
        ElementAffliction existingAffliction =
                new ElementAffliction(existing, 100, 1, 1, AfflictionSource.unknown(), 0L, new CompoundTag());
        storage.setAfflictionDirect(existingAffliction);

        AfflictionSnapshot incomingSnapshot =
                new AfflictionSnapshot(incoming, 100, 100, 1, 1, AfflictionSource.unknown(), 0L, new CompoundTag());

        return new ReactionContext(null, existingAffliction, incomingSnapshot, storage, 0L, AfflictionSource.unknown());
    }
}
