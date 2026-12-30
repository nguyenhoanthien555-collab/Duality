package com.ember.duality.element.reaction;

import com.ember.duality.element.AfflictionSnapshot;
import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.ElementStorage;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.executor.BloomReaction;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Regression suite for the Bloom redesign: Water + Nature no longer deals instant damage, it
 * spawns one stationary Bloom Core that charges for ~3 seconds and bursts exactly once.
 *
 * <p>{@code BloomCore} cannot be instantiated headlessly - its static initialiser runs through
 * {@code SynchedEntityData.defineId}, which drags in the entity/registry bootstrap a plain JUnit
 * run does not have. The reaction contract is therefore asserted at runtime (with a null entity,
 * exactly as the other reaction suites do, which is also why {@code BloomCore} never gets
 * class-loaded here), and the entity's lifecycle guarantees are asserted structurally against its
 * source. That is the documented fallback: assert the constants and the branch structure, and
 * leave the moving picture to the in-game pass.
 */
class BloomCoreLifecycleTest {

    private static final Path MAIN = Path.of("src", "main", "java", "com", "ember", "duality");
    private static final Path CORE_SRC = MAIN.resolve(Path.of("element", "reaction", "entity", "BloomCore.java"));
    private static final Path REACTION_SRC = MAIN.resolve(Path.of("element", "reaction", "executor", "BloomReaction.java"));
    private static final Path MANAGER_SRC = MAIN.resolve(Path.of("element", "reaction", "ReactionManager.java"));
    /** The burst delegates its damage here, so the guarantees it inherits are pinned here too. */
    private static final Path SPLASH_SRC = MAIN.resolve(Path.of("element", "reaction", "executor", "ReactionSplash.java"));

    private static String core;
    private static String reaction;
    private static String manager;
    private static String splash;

    @BeforeAll
    static void readSources() throws IOException {
        core = read(CORE_SRC);
        reaction = read(REACTION_SRC);
        manager = read(MANAGER_SRC);
        splash = read(SPLASH_SRC);
    }

    // ------------------------------------------------------------------
    // (1) Exactly one Bloom Core per reaction
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(1) Exactly one Bloom Core is spawned per triggered reaction")
    void exactlyOneCoreIsSpawned() {
        assertEquals(1, count(reaction, Pattern.quote("new BloomCore(")),
                "BloomReaction must construct exactly one core");
        assertEquals(1, count(reaction, Pattern.quote("addFreshEntity(")),
                "BloomReaction must add exactly one entity to the level");
        assertEquals(0, count(reaction, "\\bfor\\s*\\(|\\bwhile\\s*\\("),
                "The spawn must not sit inside a loop");

        // The executor runs once per triggered match: ReactionManager holds a per-UUID
        // re-entrancy guard and breaks out of the match loop as soon as anything is consumed,
        // and Bloom consumes both auras.
        assertTrue(manager.contains("PROCESSING_ENTITIES"),
                "ReactionManager's re-entrancy guard is what keeps the spawn single");
        assertTrue(manager.contains("if (shouldRemovePrimary || shouldRemoveSecondary || result.cancelIncoming()) {"),
                "ReactionManager must still break once a reaction consumes an aura");
    }

    // ------------------------------------------------------------------
    // (2) The source Nature damage is never cancelled
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(2) The Nature hit that triggered Bloom is never cancelled or replaced")
    void natureSourceDamageIsNotCancelled() {
        ReactionResult result = BloomReaction.INSTANCE.execute(context());

        assertTrue(result.triggered(), "Bloom must trigger");
        assertFalse(result.cancelIncoming(),
                "cancelIncoming must stay false so the incoming Nature application survives");

        // Structural half: reactions run off ElementEvents.ElementApplied, a different pipeline
        // from the damage event, so nothing in Bloom can reach the source hit at all.
        assertFalse(reaction.contains("setCanceled"), "Bloom must not cancel any event");
        assertFalse(reaction.contains("LivingHurtEvent"), "Bloom must not touch the damage pipeline");
        assertTrue(result.consumePrimary() && result.consumeSecondary(),
                "Both Water and Nature are consumed by Bloom");
    }

    // ------------------------------------------------------------------
    // (3) Spawn position is the reaction contact position
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(3) The core spawns at the reaction contact position, with no offset or scatter")
    void coreSpawnsAtReactionPosition() {
        assertTrue(reaction.contains(
                        "core.moveTo(target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ()"),
                "The core must be placed at the target's mid-body contact point");
        assertEquals(0, count(reaction, Pattern.quote("random")),
                "Spawn placement must be deterministic - no scatter");
        assertEquals(1, count(reaction, Pattern.quote("moveTo(")),
                "The core must be positioned exactly once, at spawn");
    }

    // ------------------------------------------------------------------
    // (4) The core is stationary and follows nothing
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(4) The core is stationary: no gravity, no physics, zeroed delta, nothing to follow")
    void coreIsStationary() {
        assertTrue(core.contains("this.noPhysics = true;"), "noPhysics must be set");
        assertTrue(core.contains("this.setNoGravity(true);"), "gravity must be disabled");
        assertEquals(2, count(core, Pattern.quote("setDeltaMovement(Vec3.ZERO)")),
                "Delta movement must be zeroed in the constructor and again every tick");

        // The per-tick zeroing must run immediately after super.tick(), before the side split,
        // because Entity.baseTick() can pick up a fluid push.
        int superTick = core.indexOf("super.tick();");
        int zeroedInTick = core.indexOf("this.setDeltaMovement(Vec3.ZERO);", superTick);
        int sideSplit = core.indexOf("if (level().isClientSide())");
        assertTrue(superTick > 0, "tick() must call super.tick()");
        assertTrue(zeroedInTick > superTick, "Delta movement must be zeroed after super.tick()");
        assertTrue(sideSplit > zeroedInTick, "Delta movement must be zeroed before the side split");

        // No movement integration of any kind.
        assertEquals(0, count(core, "\\bmove\\s*\\("), "The core must never call move()");
        assertEquals(0, count(core, "\\bsetPos\\s*\\(|\\bsetPosRaw\\s*\\(|\\bteleportTo\\s*\\("),
                "The core must never reposition itself after spawn");
        assertEquals(0, count(core, Pattern.quote("getDeltaMovement()")),
                "The core must not read velocity - it has none");

        // Nothing to follow: neither an owner nor a target reference exists on the class.
        assertEquals(0, count(core, "(?i)private[^;\\n]*\\bowner\\b"),
                "The core must hold no owner reference");
        assertEquals(0, count(core, "(?i)private[^;\\n]*\\btarget\\b"),
                "The core must hold no target reference");
        assertEquals(0, count(reaction, Pattern.quote("setOwner")),
                "BloomReaction must not give the core an owner");
        assertEquals(0, count(core, Pattern.quote("getNearestPlayer")) + count(core, Pattern.quote("lookAt")),
                "The core must not seek or aim at anything");
    }

    // ------------------------------------------------------------------
    // (5) No immediate damage
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(5) Bloom deals no damage on contact - the reaction emits no DIRECT_DAMAGE")
    void noImmediateDamage() {
        ReactionResult result = BloomReaction.INSTANCE.execute(context());

        assertFalse(result.effects().stream().anyMatch(e -> e.getType() == ReactionEffect.Type.DIRECT_DAMAGE),
                "Bloom must emit no DIRECT_DAMAGE effect: all damage belongs to the burst");
        assertEquals(1, result.effects().size(), "Bloom emits its metadata effect and nothing else");
        assertEquals(ReactionEffect.Type.CUSTOM_METADATA, result.effects().get(0).getType());
        assertTrue(result.metadata().getBoolean("bloom"),
                "Bloom must still tag its state so the client VFX routing fires");
    }

    // ------------------------------------------------------------------
    // (6) The core survives its charging lifetime without dealing damage
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(6) The core charges for 2.0 seconds (40t) and deals nothing while charging")
    void coreSurvivesItsChargingLifetime() {
        assertEquals(40, constInt("LIFETIME_TICKS"), "2.0 seconds at 20 tps");
        assertEquals(10, constInt("PRIME_TICKS"), "The contract/pop tell fires shortly before the burst");
        assertTrue(constInt("PRIME_TICKS") < constInt("LIFETIME_TICKS"),
                "Priming must happen inside the lifetime, not at spawn");

        // No damage site of this class's own exists at all any more: the burst delegates, so the
        // only damage-bearing call in the whole file is that delegation, and it lives in burst().
        assertEquals(0, count(core, "\\bhurt\\s*\\("),
                "BloomCore must not call hurt() itself - the burst delegates to ReactionSplash");
        assertEquals(1, count(core, Pattern.quote("ReactionSplash.splash(")),
                "Exactly one damage call may exist");
        assertTrue(core.indexOf("ReactionSplash.splash(") > core.indexOf("private void burst()"),
                "The only damage call must sit inside burst(), never in the charging tick");

        // The tick body decrements and only reaches burst() at expiry.
        assertTrue(core.contains("if (remaining <= 0) {"), "Expiry must be an explicit branch");
        assertTrue(core.contains("setRemainingTicks(remaining - 1);"),
                "The counter must decrement each server tick");
        assertTrue(core.indexOf("setRemainingTicks(remaining - 1);") > core.indexOf("if (remaining <= 0) {"),
                "The decrement must follow the expiry check so the last tick bursts instead of underflowing");
    }

    // ------------------------------------------------------------------
    // (7) The burst happens exactly once
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(7) The burst is latched and can only ever run once")
    void burstRunsExactlyOnce() {
        assertTrue(core.contains("private boolean hasBurst = false;"), "A burst latch must exist");
        assertTrue(core.contains("if (hasBurst) return;"), "burst() must return early once it has fired");
        assertTrue(core.indexOf("if (hasBurst) return;") < core.indexOf("hasBurst = true;"),
                "The latch must be checked before it is set");
        assertEquals(1, count(core, "\\bburst\\s*\\(\\s*\\)\\s*;"), "burst() must have exactly one call site");
        assertTrue(core.contains("private boolean primed = false;"), "The prime tell must be latched too");
    }

    // ------------------------------------------------------------------
    // (8) The final burst is what deals the damage
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(8) The final burst deals the small AoE through the shared, capped splash path")
    void finalBurstDealsTheDamage() {
        assertEquals(2.25f, constFloat("BURST_DAMAGE"), 0.001f, "Burst damage stays small (2.25)");
        assertEquals(2.0, constDouble("BURST_RADIUS"), 0.001, "Burst reach stays small");

        // The burst hands its numbers to the shared splash helper instead of walking the radius
        // itself. That is a strictly narrower contract than the hand-rolled loop it replaced: the
        // helper keeps the per-victim resistance the loop already did and adds a target cap and
        // distance falloff on top, and it is the one audited area-damage path in the reaction
        // system (see ReactionAbuseResistanceTest#areaDamageHasExactlyOneImplementation).
        assertTrue(core.contains(
                        "ReactionSplash.splash(this, ElementIds.NATURE, BURST_RADIUS, BURST_TARGETS, BURST_DAMAGE"),
                "The burst must splash Nature at its own radius, cap and damage");
        assertTrue(core.contains("public static final int BURST_TARGETS = ReactionSplash.DEFAULT_MAX_TARGETS;"),
                "The cap must be the shared reaction cap, not a number of this class's own");
        assertEquals(3, splashConstInt("DEFAULT_MAX_TARGETS"),
                "The shared cap the burst inherits stays at three bodies");

        // The loop must not come back in any form. A bloom in a mob farm pays out over the three
        // nearest bodies, not over however many happen to be standing in the radius.
        for (String rolled : new String[]{
                "getEntitiesOfClass", "inflate(BURST_RADIUS)", "invulnerableTime", "AABB"}) {
            assertFalse(core.contains(rolled),
                    "BloomCore must not hand-roll its area damage again (" + rolled + ")");
        }

        // Resistance and the zero-damage skip moved into the helper; they did not disappear. Pinned
        // there so this suite cannot go green against a helper that quietly dropped either one.
        String splashCode = codeOnly(splash);
        assertTrue(splashCode.contains("public static int splash("),
                "Comment stripping must leave the helper's own code intact");
        assertTrue(splash.contains("ReactionRules.calculateDamage(victim, elementId, scaled)"),
                "Splash damage must scale through the shared resistance path");
        assertTrue(splash.contains("if (finalDamage <= 0.0f) {"),
                "A fully resistant victim must take nothing");
        assertTrue(splash.contains("e.isAlive()"), "Only living victims may be hit");
        assertTrue(splash.contains("baseDamage * falloff(origin, victim, radius)"),
                "The edge of the burst must be worth less than its centre");
        assertEquals(0, count(splashCode, Pattern.quote("invulnerableTime")),
                "Splash must leave vanilla i-frames alone, so cores popping together land once, not once each");
    }

    // ------------------------------------------------------------------
    // (9) The core removes itself after bursting
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(9) The core discards itself after the burst, and only there")
    void coreIsRemovedAfterBursting() {
        assertEquals(1, count(core, "\\bdiscard\\s*\\(\\s*\\)\\s*;"), "discard() must be called exactly once");
        assertTrue(core.indexOf("discard();") > core.indexOf("ReactionSplash.splash("),
                "Removal must come after the damage, not before it");
        assertTrue(core.indexOf("discard();") > core.indexOf("private void burst()"),
                "Removal must live inside burst()");
        assertEquals(0, count(core, Pattern.quote("kill()")), "The core must not use kill()");

        // A chunk reload must not strand an invisible core.
        assertTrue(core.contains("tag.putInt(\"remaining_ticks\", getRemainingTicks());"),
                "Lifetime must persist");
        assertTrue(core.contains("setRemainingTicks(tag.getInt(\"remaining_ticks\"));"),
                "Lifetime must reload");
    }

    // ------------------------------------------------------------------
    // (10) No TNT / explosion behaviour anywhere
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(10) Nothing in the Bloom path resembles TNT: no explosion API, particle, or sound")
    void noExplosionBehaviour() {
        for (String forbidden : new String[]{
                "explode", "Explosion", "EXPLOSION", "EXPLODE", "TNT", "PrimedTnt",
                "createFireworks", "destroyBlocks", "BlockInteraction"}) {
            assertFalse(core.contains(forbidden),
                    "BloomCore must not reference " + forbidden + " - the burst is a seed pop, not a blast");
            assertFalse(reaction.contains(forbidden),
                    "BloomReaction must not reference " + forbidden);
        }

        // The burst sound is the mod's layered bloom-core event - vanilla's whoosh and bone-meal
        // cues stacked in sounds.json, no new .ogg - while the prime tell stays a raw vanilla cue.
        assertTrue(core.contains("ModSounds.HAZARD_BLOOM_CORE.get()"),
                "The burst is the layered bloom-core event, so the pop is the core's own voice");
        assertTrue(core.contains("SoundEvents.BONE_MEAL_USE"), "The prime tell uses a soft organic cue");
    }

    // ------------------------------------------------------------------
    // Server authority / client split
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Server authority: the spawn and the burst are server-only, the client only draws")
    void serverIsAuthoritative() {
        assertTrue(reaction.contains("if (target != null && !target.level().isClientSide())"),
                "The spawn must be guarded to the server, and null-guarded for the unit suites");
        assertTrue(core.contains("if (level().isClientSide()) {") && core.contains("clientTick();"),
                "tick() must split on side");
        assertTrue(core.contains("level() instanceof ServerLevel serverLevel"),
                "Burst particles must go out through ServerLevel.sendParticles");

        // The client branch mutates nothing.
        int clientStart = core.indexOf("private void clientTick()");
        int clientEnd = core.indexOf("private void burst()");
        assertTrue(clientStart > 0 && clientEnd > clientStart, "clientTick() must precede burst()");
        String clientBody = core.substring(clientStart, clientEnd);
        for (String mutation : new String[]{
                "hurt(", "ReactionSplash", "discard(", "setRemainingTicks(", "sendParticles("}) {
            assertFalse(clientBody.contains(mutation),
                    "clientTick() must not call " + mutation + " - presentation only");
        }
        assertTrue(clientBody.contains("addParticle("), "clientTick() draws the breathing idle particles");
    }

    @Test
    @DisplayName("No Infused Bloom scaffolding exists yet, and the spell/damage seam is untouched")
    void noInfusedBloomScaffolding() {
        for (String premature : new String[]{"infused", "Infused", "LIGHTNING", "lightning", "lift", "seek"}) {
            assertFalse(core.contains(premature),
                    "BloomCore must carry no Infused Bloom scaffolding (" + premature + ")");
        }
        // The only handles a future Lightning-spell interaction would need already exist.
        assertTrue(core.contains("public int getRemainingTicks()"), "The future seam is the existing accessor");
        assertTrue(core.contains("public void setRemainingTicks(int ticks)"), "The future seam is the existing mutator");
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    /**
     * Water already on the target, Nature arriving - exactly one pre-existing non-Wind aura, so the
     * Two-Aura Limit's third-element reset path is never touched. The entity is null, matching the
     * other reaction suites, which is also why {@code BloomCore} is never class-loaded here.
     */
    private static ReactionContext context() {
        ElementStorage storage = new ElementStorage();
        ElementAffliction existing =
                new ElementAffliction(ElementIds.WATER, 100, 1, 1, AfflictionSource.unknown(), 0L, new CompoundTag());
        storage.setAfflictionDirect(existing);
        assertEquals(1, storage.size(), "Exactly one aura may pre-exist for Bloom to be reachable");

        AfflictionSnapshot incoming =
                new AfflictionSnapshot(ElementIds.NATURE, 100, 100, 1, 1, AfflictionSource.unknown(), 0L, new CompoundTag());
        return new ReactionContext(null, existing, incoming, storage, 0L, AfflictionSource.unknown());
    }

    private static String read(Path path) throws IOException {
        assertTrue(Files.exists(path), "Missing source file: " + path);
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    private static int count(String body, String regex) {
        Matcher m = Pattern.compile(regex).matcher(body);
        int n = 0;
        while (m.find()) n++;
        return n;
    }

    /**
     * Source with its comments removed, for the checks that mean "this file does not <em>do</em> X"
     * rather than "this file does not mention X". {@code ReactionSplash} names {@code invulnerableTime}
     * in the paragraph explaining that it deliberately leaves the frames alone, and that paragraph is
     * the note a future editor most needs to read - it must not be the thing that fails the build.
     * (Callers sanity-check that stripping left recognisable code behind.)
     */
    private static String codeOnly(String body) {
        return body.replaceAll("(?s)/\\*.*?\\*/", " ").replaceAll("(?m)//.*$", " ");
    }

    private static int constInt(String name) {
        return Integer.parseInt(constValue(name, "(-?\\d+)"));
    }

    private static float constFloat(String name) {
        return Float.parseFloat(constValue(name, "(-?[\\d.]+)f"));
    }

    private static double constDouble(String name) {
        return Double.parseDouble(constValue(name, "(-?[\\d.]+)"));
    }

    private static String constValue(String name, String valuePattern) {
        Matcher m = Pattern.compile(Pattern.quote(name) + "\\s*=\\s*" + valuePattern).matcher(core);
        assertTrue(m.find(), "Missing constant " + name + " in BloomCore");
        return m.group(1);
    }

    /**
     * {@code BURST_TARGETS} is a reference to the shared cap rather than a literal, so the effective
     * number has to be read out of {@code ReactionSplash} to be pinned at all.
     */
    private static int splashConstInt(String name) {
        Matcher m = Pattern.compile(Pattern.quote(name) + "\\s*=\\s*(-?\\d+)").matcher(splash);
        assertTrue(m.find(), "Missing constant " + name + " in ReactionSplash");
        return Integer.parseInt(m.group(1));
    }
}
