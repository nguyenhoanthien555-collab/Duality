package com.ember.duality.element.reaction;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The control quartet's mechanics: Ashen Blight (Darkness + Fire), Hoarfrost Curse (Darkness + Ice),
 * Overgrowth (Earth + Nature) and Mudslide (Earth + Water) pay in states and MobEffects, not hits.
 *
 * <p>{@code ReactionAlignmentTaxonomyTest} owns what they consume and that they deal no damage;
 * {@code ReactionDamageBalanceTest} owns their durations. This suite owns the <em>mechanisms</em>:
 * that the verbs are vanilla MobEffects rather than hand-rolled velocity or damage loops, that the
 * curse's fire counterplay is real and narrow, that the root opens a live amp window in the skill
 * damage funnel (DamageEffect, where element ids actually flow - reaction DIRECT_DAMAGE carries the
 * reaction's id, not an element's), and that both new states are managed across the state manager's
 * full lifecycle.
 */
class ControlQuartetTest {

    private static final Path MAIN = Path.of("src", "main", "java", "com", "ember", "duality");
    private static final Path EXECUTOR_DIR = MAIN.resolve(Path.of("element", "reaction", "executor"));
    private static final Path STATE_MANAGER_SRC =
            MAIN.resolve(Path.of("element", "reaction", "ReactionStateManager.java"));
    private static final Path DAMAGE_EFFECT_SRC =
            MAIN.resolve(Path.of("element", "skill", "effect", "DamageEffect.java"));

    private static final List<String> QUARTET = List.of(
            "AshenBlightReaction", "HoarfrostCurseReaction", "OvergrowthReaction", "MudslideReaction");

    // ------------------------------------------------------------------
    // The verbs are MobEffects, not hand-rolled control
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Every quartet verb is a vanilla MobEffect: no velocity pinning, no direct hurts")
    void theVerbsAreMobEffects() throws IOException {
        for (String executor : QUARTET) {
            String src = executorSrc(executor);
            assertTrue(src.contains("addEffect(new MobEffectInstance("),
                    executor + " must express its control as a MobEffect");
            assertFalse(src.contains("setDeltaMovement"),
                    executor + " zeroes velocity directly. The Frozen state owns velocity pinning; "
                            + "a MobEffect slow is the quartet's tool because it can be cleansed.");
            assertFalse(src.contains(".hurt("),
                    executor + " hurts the target directly. The quartet's damage - if any - is the "
                            + "Wither MobEffect's drip, never a direct hit.");
            assertFalse(src.contains("setTicksFrozen"),
                    executor + " sets vanilla freeze ticks. Frozen owns hard CC; the quartet owns "
                            + "soft control that a player can still fight inside.");
        }
    }

    @Test
    @DisplayName("No quartet reaction registers a periodic state: wither owns its own cadence")
    void noPeriodicStateIsRegistered() throws IOException {
        for (String executor : QUARTET) {
            String src = executorSrc(executor);
            for (String forbidden : List.of("startBurning", "startElectroCharged", "startBlight", "startVerdance")) {
                assertFalse(src.contains(forbidden),
                        executor + " registers " + forbidden + ". A MobEffect wither drip needs no "
                                + "periodic state, and ReactionDotCadenceTest owns every cadence there is.");
            }
        }
    }

    // ------------------------------------------------------------------
    // Ashen Blight
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Ashen Blight is exactly vanilla's Wither, wired by its two constants")
    void ashenBlightIsVanillaWither() throws IOException {
        String src = executorSrc("AshenBlightReaction");
        assertTrue(src.contains("new MobEffectInstance(MobEffects.WITHER, WITHER_TICKS, WITHER_AMPLIFIER)"),
                "Ashen Blight must apply the Wither MobEffect with its pinned constants, so the "
                        + "balance figures and the effect cannot drift apart");
        assertFalse(src.contains("startHoarfrostCurse") || src.contains("startElementAmp"),
                "Ashen Blight carries no state of its own; the MobEffect is the whole payoff");
    }

    // ------------------------------------------------------------------
    // Hoarfrost Curse and its fire counterplay
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Hoarfrost Curse applies its slow and wither AND marks the state")
    void hoarfrostCurseMarksTheTarget() throws IOException {
        String src = executorSrc("HoarfrostCurseReaction");
        assertTrue(src.contains("new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, CURSE_TICKS, SLOW_AMPLIFIER)"),
                "the curse's slow must be wired by its constants");
        assertTrue(src.contains("new MobEffectInstance(MobEffects.WITHER, WITHER_TICKS, WITHER_AMPLIFIER)"),
                "the curse's wither tease must be wired by its constants");
        assertTrue(src.contains("ReactionStateManager.startHoarfrostCurse(target, CURSE_TICKS)"),
                "the executor must mark the curse state in the same breath as the effects, or the "
                        + "fire counterplay has nothing to detect");
    }

    @Test
    @DisplayName("Fire thaws the curse: the counterplay handler is real, narrow, and never touches damage")
    void theFireCounterplayIsReal() throws IOException {
        String manager = source(STATE_MANAGER_SRC);
        String handler = method(manager, "onLivingHurt(LivingHurtEvent event)");
        assertTrue(handler.contains("DamageTypeTags.IS_FIRE"),
                "the thaw must gate on the fire damage tag, not a hand-picked source list");
        assertTrue(handler.contains("stopHoarfrostCurse(entity)"),
                "the thaw must clear the curse state itself");
        assertTrue(handler.contains("entity.removeEffect(MobEffects.MOVEMENT_SLOWDOWN)"),
                "the thaw must strip the curse's slow");
        assertTrue(handler.contains("entity.removeEffect(MobEffects.WITHER)"),
                "the thaw must strip the curse's wither");
        assertTrue(handler.contains("SoundEvents.FIRE_EXTINGUISH"),
                "the thaw must play a cue, or the counterplay is invisible");
        assertFalse(handler.contains("setAmount") || handler.contains("setCanceled"),
                "the thaw handler must stay a cleanse, not a second damage pipeline");
    }

    @Test
    @DisplayName("The curse state is managed across the manager's whole lifecycle")
    void hoarfrostStateIsManaged() throws IOException {
        String manager = source(STATE_MANAGER_SRC);
        for (String hook : List.of("onLivingTick", "onAurasReset", "onLivingDeath", "onEntityLeaveLevel")) {
            String body = method(manager, hook + "(");
            assertTrue(body.contains("HOARFROST_STATES"),
                    hook + " no longer manages the Hoarfrost state; a curse would outlive its "
                            + "victim, or its target's exit from the world");
        }
    }

    // ------------------------------------------------------------------
    // Overgrowth: the root and the amp window
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Overgrowth roots with a slow at the clamping amplifier and opens the Earth window")
    void overgrowthRootsAndOpensTheEarthWindow() throws IOException {
        String src = executorSrc("OvergrowthReaction");
        assertEquals(6, intConstant(src, "ROOT_SLOW_AMPLIFIER"),
                "the root must sit at vanilla's clamping amplifier, where 1 - 0.15 * (amp + 1) "
                        + "hits zero. Below it the victim still crawls; above it nothing changes.");
        assertTrue(src.contains("new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ROOT_TICKS, ROOT_SLOW_AMPLIFIER)"),
                "the root must be wired by its constants");
        assertTrue(src.contains("ReactionStateManager.startElementAmp(target, ElementIds.EARTH, ROOT_TICKS)"),
                "the root and the Earth amp window must share a duration, or the window outlives "
                        + "the visual that explains it");
    }

    @Test
    @DisplayName("The amp window is consumed where element ids actually flow: the skill damage funnel")
    void theAmpWindowIsConsumedByTheDamageFunnel() throws IOException {
        // Reaction DIRECT_DAMAGE carries the reaction's id (duality:magma), never an element's, so
        // an EARTH-keyed window consulted there would be dead code. Player skill damage - direct
        // casts, projectiles, field pulses - funnels through DamageEffect, which resolves real
        // element ids. The hook must live there or Overgrowth's payoff never fires.
        String effect = source(DAMAGE_EFFECT_SRC);
        Matcher line = Pattern.compile("finalDamage = \\(float\\) \\([^;]*ampMult[^;]*\\);").matcher(effect);
        assertTrue(line.find(),
                "DamageEffect's final damage product must include ampMult, or the amp window is "
                        + "declared but never consumed");
        assertTrue(effect.contains("ReactionStateManager.elementAmpMultiplier(target, skill.getElementId())"),
                "the multiplier must be resolved per cast against the cast's element");

        String manager = source(STATE_MANAGER_SRC);
        Matcher mult = Pattern.compile("float\\s+ELEMENT_AMP_MULTIPLIER\\s*=\\s*([0-9.]+)f").matcher(manager);
        assertTrue(mult.find(), "ReactionStateManager no longer declares ELEMENT_AMP_MULTIPLIER");
        assertEquals(1.20f, Float.parseFloat(mult.group(1)), 0.001f,
                "the amp is a window's worth of edge (+20%), deliberately capped well under a "
                        + "matchup's doubling so it can stack without dominating");
    }

    @Test
    @DisplayName("One amp window per target: a second application replaces, never stacks")
    void oneWindowPerTarget() throws IOException {
        String manager = source(STATE_MANAGER_SRC);
        String start = method(manager, "startElementAmp(");
        assertTrue(start.contains("ELEMENT_AMP_STATES.put("),
                "opening the window must be a put, which replaces any open window");
        for (String forbidden : List.of("ELEMENT_AMP_STATES.merge", "ELEMENT_AMP_STATES.computeIfAbsent")) {
            assertFalse(manager.contains(forbidden),
                    "the amp window must never accumulate: " + forbidden + " would let two roots stack");
        }

        for (String hook : List.of("onLivingTick", "onAurasReset", "onLivingDeath", "onEntityLeaveLevel")) {
            String body = method(manager, hook + "(");
            assertTrue(body.contains("ELEMENT_AMP_STATES"),
                    hook + " no longer manages the amp state");
        }
    }

    // ------------------------------------------------------------------
    // Mudslide
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Mudslide steals the jump with internal jump-lock state (no buggy negative Jump Boost icon)")
    void mudslideStealsTheJump() throws IOException {
        String src = executorSrc("MudslideReaction");
        assertFalse(src.contains("MobEffects.JUMP"),
                "Mudslide must NOT apply negative MobEffects.JUMP which displays a broken positive Jump Boost icon");
        assertTrue(src.contains("ReactionStateManager.startJumpLock(target, MUD_TICKS)"),
                "Mudslide must delegate jump suppression to ReactionStateManager.startJumpLock");
        assertTrue(src.contains("new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, MUD_TICKS, SLOW_AMPLIFIER)"),
                "the mud slow must be wired by its constants");
        assertEquals(1, intConstant(src, "SLOW_AMPLIFIER"), "Mudslide applies Slowness II (amp 1)");
        assertEquals(35, intConstant(src, "MUD_TICKS"), "Mudslide lasts 35t (1.75s)");

        String manager = source(STATE_MANAGER_SRC);
        assertTrue(manager.contains("onLivingJump(LivingEvent.LivingJumpEvent"),
                "ReactionStateManager must suppress jumps via LivingJumpEvent while jump-locked");
        for (String hook : List.of("onLivingTick", "onAurasReset", "onLivingDeath", "onEntityLeaveLevel")) {
            String body = method(manager, hook + "(");
            assertTrue(body.contains("JUMP_LOCK_STATES"), hook + " must manage JUMP_LOCK_STATES");
        }
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private static String source(Path file) throws IOException {
        assertTrue(Files.exists(file), "Missing source: " + file);
        return Files.readString(file, StandardCharsets.UTF_8);
    }

    private static String executorSrc(String simpleName) throws IOException {
        return source(EXECUTOR_DIR.resolve(simpleName + ".java"));
    }

    /** The body of the first method whose declaration contains {@code signature}. */
    private static String method(String body, String signature) {
        int start = body.indexOf(signature);
        assertTrue(start >= 0, "no method matching \"" + signature + "\"; the shape under test changed");
        int end = body.indexOf("\n    }", start);
        assertTrue(end > start, "no closing brace found for \"" + signature + "\"");
        return body.substring(start, end);
    }

    /** Reads a {@code private static final int NAME = N;} constant out of source text. */
    private static int intConstant(String src, String name) {
        Matcher m = Pattern.compile("int\\s+" + Pattern.quote(name) + "\\s*=\\s*(-?\\d+)").matcher(src);
        assertTrue(m.find(), "no int constant " + name + " is declared");
        return Integer.parseInt(m.group(1));
    }
}
