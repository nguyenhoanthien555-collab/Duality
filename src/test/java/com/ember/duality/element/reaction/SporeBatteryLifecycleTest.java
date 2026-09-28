package com.ember.duality.element.reaction;

import com.ember.duality.element.AfflictionSnapshot;
import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.ElementStorage;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.executor.GalvanicGrowthReaction;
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
 * Lifecycle suite for the Spore Battery: the Lightning + Nature reaction now plants one stationary
 * seed that charges for ~3 seconds and then discharges the zap as a chain to the nearest foes,
 * on top of its unchanged 2.0 direct hit. Task 5 shipped an interim instant chain through
 * {@code ReactionSplash} in the executor; this entity is that chain made deliberate - area later
 * in exchange for area now, which is the trade the Design Bible gives this pairing.
 *
 * <p>{@code SporeBattery} cannot be instantiated headlessly - its static initialiser runs through
 * {@code SynchedEntityData.defineId}, which drags in the entity/registry bootstrap a plain JUnit
 * run does not have. The reaction contract is therefore asserted at runtime (with a null entity,
 * exactly as the other reaction suites do, which is also why {@code SporeBattery} never gets
 * class-loaded here), and the entity's lifecycle guarantees are asserted structurally against its
 * source, on the {@code BloomCoreLifecycleTest} pattern - the battery is Bloom's exact shape with
 * the payoff swapped, so it inherits Bloom's suite shape too.
 */
class SporeBatteryLifecycleTest {

    private static final Path MAIN = Path.of("src", "main", "java", "com", "ember", "duality");
    private static final Path BATTERY_SRC = MAIN.resolve(Path.of("element", "reaction", "entity", "SporeBattery.java"));
    private static final Path REACTION_SRC = MAIN.resolve(Path.of("element", "reaction", "executor", "GalvanicGrowthReaction.java"));
    private static final Path MANAGER_SRC = MAIN.resolve(Path.of("element", "reaction", "ReactionManager.java"));
    /** The burst delegates its damage here, so the guarantees it inherits are pinned here too. */
    private static final Path SPLASH_SRC = MAIN.resolve(Path.of("element", "reaction", "executor", "ReactionSplash.java"));

    private static String battery;
    private static String reaction;
    private static String manager;
    private static String splash;

    @BeforeAll
    static void readSources() throws IOException {
        battery = read(BATTERY_SRC);
        reaction = read(REACTION_SRC);
        manager = read(MANAGER_SRC);
        splash = read(SPLASH_SRC);
    }

    // ------------------------------------------------------------------
    // (1) Exactly one battery per reaction
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(1) Exactly one Spore Battery is spawned per triggered reaction")
    void exactlyOneBatteryIsSpawned() {
        assertEquals(1, count(reaction, Pattern.quote("new SporeBattery(")),
                "GalvanicGrowthReaction must construct exactly one battery");
        assertEquals(1, count(reaction, Pattern.quote("addFreshEntity(")),
                "GalvanicGrowthReaction must add exactly one entity to the level");
        assertEquals(0, count(reaction, "\\bfor\\s*\\(|\\bwhile\\s*\\("),
                "The spawn must not sit inside a loop");

        // The executor runs once per triggered match: ReactionManager holds a per-UUID
        // re-entrancy guard and breaks out of the match loop as soon as anything is consumed,
        // and Galvanic Growth consumes both auras.
        assertTrue(manager.contains("PROCESSING_ENTITIES"),
                "ReactionManager's re-entrancy guard is what keeps the spawn single");
        assertTrue(manager.contains("if (shouldRemovePrimary || shouldRemoveSecondary || result.cancelIncoming()) {"),
                "ReactionManager must still break once a reaction consumes an aura");
    }

    // ------------------------------------------------------------------
    // (2) The reaction's own semantics: the direct hit stays, the interim chain is gone
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(2) Galvanic Growth still triggers, consumes both, and keeps its 2.0 direct hit")
    void galvanicSemanticsAreUnchanged() {
        ReactionResult result = GalvanicGrowthReaction.INSTANCE.execute(context());

        assertTrue(result.triggered(), "Galvanic Growth must trigger");
        assertTrue(result.consumePrimary() && result.consumeSecondary(),
                "Both Lightning and Nature are consumed by Galvanic Growth");
        assertFalse(result.cancelIncoming(),
                "cancelIncoming must stay false so the incoming application survives");
        assertFalse(reaction.contains("setCanceled"), "Galvanic Growth must not cancel any event");
        assertFalse(reaction.contains("LivingHurtEvent"), "Galvanic Growth must not touch the damage pipeline");

        // The direct hit is untouched by the entity: the effect list still carries 2.0 and the
        // metadata tag the client VFX routing reads. The victim takes the zap on contact; the
        // battery's burst is the chain to everyone else, three seconds late.
        ReactionEffect direct = result.effects().stream()
                .filter(e -> e.getType() == ReactionEffect.Type.DIRECT_DAMAGE)
                .findFirst().orElseThrow();
        assertEquals(2.0f, direct.getFloatParam(), 0.001f, "The direct zap must stay at 2.0");
        assertEquals(2, result.effects().size(), "Direct damage and metadata, nothing else");
        assertTrue(result.metadata().getBoolean("galvanic_growth"), "The metadata tag must survive");

        // The instant chain is gone from the executor - the battery's delayed discharge is the
        // chain now. Task 7's acceptance criterion was deleting the interim statement.
        assertFalse(reaction.contains("ReactionSplash.splash"),
                "No spread verb may remain in the executor: the chain lives in the battery");
        assertFalse(reaction.contains("INTERIM SHAPE"),
                "Task 7's acceptance criterion was deleting the interim statement");
    }

    // ------------------------------------------------------------------
    // (3) Spawn position is the reaction contact position
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(3) The battery spawns at the target's mid-body, with no offset or scatter")
    void batterySpawnsAtReactionPosition() {
        assertTrue(reaction.contains(
                        "battery.moveTo(target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ()"),
                "The battery must be placed at the target's mid-body contact point, like the Bloom seed");
        assertEquals(0, count(reaction, Pattern.quote("random")),
                "Spawn placement must be deterministic - no scatter");
        assertEquals(1, count(reaction, Pattern.quote("moveTo(")),
                "The battery must be positioned exactly once, at spawn");
    }

    // ------------------------------------------------------------------
    // (4) The battery is stationary and follows nothing
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(4) The battery is stationary: no gravity, no physics, zeroed delta, nothing to follow")
    void batteryIsStationary() {
        assertTrue(battery.contains("this.noPhysics = true;"), "noPhysics must be set");
        assertTrue(battery.contains("this.setNoGravity(true);"), "gravity must be disabled");
        assertEquals(2, count(battery, Pattern.quote("setDeltaMovement(Vec3.ZERO)")),
                "Delta movement must be zeroed in the constructor and again every tick");

        // The per-tick zeroing must run immediately after super.tick(), before the side split,
        // because Entity.baseTick() can pick up a fluid push.
        int superTick = battery.indexOf("super.tick();");
        int zeroedInTick = battery.indexOf("this.setDeltaMovement(Vec3.ZERO);", superTick);
        int sideSplit = battery.indexOf("if (level().isClientSide())");
        assertTrue(superTick > 0, "tick() must call super.tick()");
        assertTrue(zeroedInTick > superTick, "Delta movement must be zeroed after super.tick()");
        assertTrue(sideSplit > zeroedInTick, "Delta movement must be zeroed before the side split");

        // No movement integration of any kind.
        assertEquals(0, count(battery, "\\bmove\\s*\\("), "The battery must never call move()");
        assertEquals(0, count(battery, "\\bsetPos\\s*\\(|\\bsetPosRaw\\s*\\(|\\bteleportTo\\s*\\("),
                "The battery must never reposition itself after spawn");
        assertEquals(0, count(battery, Pattern.quote("getDeltaMovement()")),
                "The battery must not read velocity - it has none");

        // Nothing to follow: neither an owner nor a target reference exists on the class.
        assertEquals(0, count(battery, "(?i)private[^;\\n]*\\bowner\\b"),
                "The battery must hold no owner reference");
        assertEquals(0, count(battery, "(?i)private[^;\\n]*\\btarget\\b"),
                "The battery must hold no target reference");
        assertEquals(0, count(reaction, Pattern.quote("setOwner")),
                "GalvanicGrowthReaction must not give the battery an owner");
        assertEquals(0, count(battery, Pattern.quote("getNearestPlayer")) + count(battery, Pattern.quote("lookAt")),
                "The battery must not seek or aim at anything");
    }

    // ------------------------------------------------------------------
    // (5) The battery survives its charging lifetime without dealing damage
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(5) The battery charges ~3 seconds and deals nothing while charging")
    void batterySurvivesItsChargingLifetime() {
        assertEquals(60, constInt("LIFETIME_TICKS"), "~3 seconds at 20 tps - Bloom's charge, exactly");
        assertEquals(12, constInt("PRIME_TICKS"), "The contract/pop tell fires shortly before the burst");
        assertTrue(constInt("PRIME_TICKS") < constInt("LIFETIME_TICKS"),
                "Priming must happen inside the lifetime, not at spawn");

        // No damage site of this class's own exists at all: the burst delegates, so the only
        // damage-bearing call in the whole file is that delegation, and it lives in burst().
        assertEquals(0, count(battery, "\\bhurt\\s*\\("),
                "SporeBattery must not call hurt() itself - the burst delegates to ReactionSplash");
        assertEquals(1, count(battery, Pattern.quote("ReactionSplash.splash(")),
                "Exactly one damage call may exist");
        assertTrue(battery.indexOf("ReactionSplash.splash(") > battery.indexOf("private void burst()"),
                "The only damage call must sit inside burst(), never in the charging tick");

        // The tick body decrements and only reaches burst() at expiry.
        assertTrue(battery.contains("if (remaining <= 0) {"), "Expiry must be an explicit branch");
        assertTrue(battery.contains("setRemainingTicks(remaining - 1);"),
                "The counter must decrement each server tick");
        assertTrue(battery.indexOf("setRemainingTicks(remaining - 1);") > battery.indexOf("if (remaining <= 0) {"),
                "The decrement must follow the expiry check so the last tick bursts instead of underflowing");
    }

    // ------------------------------------------------------------------
    // (6) The burst happens exactly once
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(6) The burst is latched and can only ever run once")
    void burstRunsExactlyOnce() {
        assertTrue(battery.contains("private boolean hasBurst = false;"), "A burst latch must exist");
        assertTrue(battery.contains("if (hasBurst) return;"), "burst() must return early once it has fired");
        assertTrue(battery.indexOf("if (hasBurst) return;") < battery.indexOf("hasBurst = true;"),
                "The latch must be checked before it is set");
        assertEquals(1, count(battery, "\\bburst\\s*\\(\\s*\\)\\s*;"), "burst() must have exactly one call site");
        assertTrue(battery.contains("private boolean primed = false;"), "The prime tell must be latched too");
    }

    // ------------------------------------------------------------------
    // (7) The final burst is the chain, and the chain matches the direct hit
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(7) The burst chains Lightning through the shared, capped splash path")
    void finalBurstDealsTheDamage() {
        assertEquals(2.0f, constFloat("ZAP_DAMAGE"), 0.001f, "Chain damage per victim");
        assertEquals(3.0, constDouble("ZAP_RADIUS"), 0.001, "Chain reach - arcs travel, petals do not");

        // The chain is the same zap the direct hit deals: one figure, two deliveries, exactly the
        // identity the interim statement promised and the balance table pins.
        assertEquals(reactionFloat("ZAP_DAMAGE"), constFloat("ZAP_DAMAGE"), 0.001f,
                "the battery's chain and the executor's direct hit must be the same figure");

        assertTrue(battery.contains(
                        "ReactionSplash.splash(this, ElementIds.LIGHTNING, ZAP_RADIUS, ZAP_TARGETS, ZAP_DAMAGE"),
                "The burst must splash Lightning at its own radius, cap and damage");
        assertTrue(battery.contains("public static final int ZAP_TARGETS = ReactionSplash.DEFAULT_MAX_TARGETS;"),
                "The cap must be the shared reaction cap, not a number of this class's own");
        assertEquals(3, splashConstInt("DEFAULT_MAX_TARGETS"),
                "The shared cap the burst inherits stays at three bodies");

        // The loop must not come back in any form. A battery popping in a mob farm pays out over
        // the three nearest bodies, not over however many happen to be standing in the radius.
        for (String rolled : new String[]{
                "getEntitiesOfClass", "inflate(ZAP_RADIUS)", "invulnerableTime", "AABB", "gather("}) {
            assertFalse(battery.contains(rolled),
                    "SporeBattery must not hand-roll its area damage again (" + rolled + ")");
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
                "The edge of the chain must be worth less than its centre");
        assertEquals(0, count(splashCode, Pattern.quote("invulnerableTime")),
                "Splash must leave vanilla i-frames alone, so batteries popping together land once, not once each");
    }

    // ------------------------------------------------------------------
    // (8) The battery removes itself after bursting
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(8) The battery discards itself after the burst, and only there")
    void batteryIsRemovedAfterBursting() {
        assertEquals(1, count(battery, "\\bdiscard\\s*\\(\\s*\\)\\s*;"), "discard() must be called exactly once");
        assertTrue(battery.indexOf("discard();") > battery.indexOf("ReactionSplash.splash("),
                "Removal must come after the damage, not before it");
        assertTrue(battery.indexOf("discard();") > battery.indexOf("private void burst()"),
                "Removal must live inside burst()");
        assertEquals(0, count(battery, Pattern.quote("kill()")), "The battery must not use kill()");

        // A chunk reload must not strand an invisible battery.
        assertTrue(battery.contains("tag.putInt(\"remaining_ticks\", getRemainingTicks());"),
                "Lifetime must persist");
        assertTrue(battery.contains("setRemainingTicks(tag.getInt(\"remaining_ticks\"));"),
                "Lifetime must reload");
    }

    // ------------------------------------------------------------------
    // (9) No TNT / explosion behaviour anywhere
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(9) Nothing in the battery path resembles TNT: no explosion API, particle, or sound")
    void noExplosionBehaviour() {
        for (String forbidden : new String[]{
                "explode", "Explosion", "EXPLOSION", "EXPLODE", "TNT", "PrimedTnt",
                "createFireworks", "destroyBlocks", "BlockInteraction"}) {
            assertFalse(battery.contains(forbidden),
                    "SporeBattery must not reference " + forbidden + " - the burst is a seed pop, not a blast");
            assertFalse(reaction.contains(forbidden),
                    "GalvanicGrowthReaction must not reference " + forbidden);
        }

        // The discharge is a short electric crack through a haze of spores - vanilla cues on the
        // nature-spore palette the battery shares with the frost spore patch, not new assets.
        assertTrue(battery.contains("ParticleTypes.ELECTRIC_SPARK"), "The chain is drawn with electric sparks");
        assertTrue(battery.contains("ParticleTypes.SPORE_BLOSSOM_AIR"),
                "The charge shares the nature-spore palette with its sibling hazards");
        assertTrue(battery.contains("SoundEvents.AMETHYST_BLOCK_CHIME"), "The prime tell is a rising chime");
        assertTrue(battery.contains("ModSounds.HAZARD_SPORE_BATTERY.get()"),
                "The burst is the layered spore-battery event - a zap over a composter rustle, both "
                        + "vanilla cues stacked in sounds.json, no new .ogg - so the chain is the "
                        + "battery's own voice, distinct from the storm cell's discharge");
    }

    // ------------------------------------------------------------------
    // Server authority / client split
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Server authority: the spawn and the burst are server-only, the client only draws")
    void serverIsAuthoritative() {
        assertTrue(reaction.contains("if (target != null && !target.level().isClientSide())"),
                "The spawn must be guarded to the server, and null-guarded for the unit suites");
        assertTrue(battery.contains("if (level().isClientSide()) {") && battery.contains("clientTick();"),
                "tick() must split on side");
        assertTrue(battery.contains("level() instanceof ServerLevel serverLevel"),
                "Burst particles must go out through ServerLevel.sendParticles");

        // The client branch mutates nothing.
        int clientStart = battery.indexOf("private void clientTick()");
        int clientEnd = battery.indexOf("private void burst()");
        assertTrue(clientStart > 0 && clientEnd > clientStart, "clientTick() must precede burst()");
        String clientBody = battery.substring(clientStart, clientEnd);
        for (String mutation : new String[]{
                "hurt(", "ReactionSplash", "discard(", "setRemainingTicks(", "sendParticles("}) {
            assertFalse(clientBody.contains(mutation),
                    "clientTick() must not call " + mutation + " - presentation only");
        }
        assertTrue(clientBody.contains("addParticle("), "clientTick() draws the charging spore ball");
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    /**
     * Lightning already on the target, Nature arriving. The entity is null, matching the other
     * reaction suites, which is also why {@code SporeBattery} is never class-loaded here.
     */
    private static ReactionContext context() {
        ElementStorage storage = new ElementStorage();
        ElementAffliction existing =
                new ElementAffliction(ElementIds.LIGHTNING, 100, 1, 1, AfflictionSource.unknown(), 0L, new CompoundTag());
        storage.setAfflictionDirect(existing);
        assertEquals(1, storage.size(), "Exactly one aura may pre-exist for Galvanic Growth to be reachable");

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
     * rather than "this file does not mention X". (Callers sanity-check that stripping left
     * recognisable code behind.)
     */
    private static String codeOnly(String body) {
        return body.replaceAll("(?s)/\\*.*?\\*/", " ").replaceAll("(?m)//.*$", " ");
    }

    private static int constInt(String name) {
        return Integer.parseInt(constValue(name, "(-?\\d+)", battery));
    }

    private static float constFloat(String name) {
        return Float.parseFloat(constValue(name, "(-?[\\d.]+)f", battery));
    }

    private static double constDouble(String name) {
        return Double.parseDouble(constValue(name, "(-?[\\d.]+)", battery));
    }

    private static float reactionFloat(String name) {
        return Float.parseFloat(constValue(name, "(-?[\\d.]+)f", reaction));
    }

    private static String constValue(String name, String valuePattern, String source) {
        Matcher m = Pattern.compile(Pattern.quote(name) + "\\s*=\\s*" + valuePattern).matcher(source);
        assertTrue(m.find(), "Missing constant " + name);
        return m.group(1);
    }

    /**
     * {@code ZAP_TARGETS} is a reference to the shared cap rather than a literal, so the effective
     * number has to be read out of {@code ReactionSplash} to be pinned at all.
     */
    private static int splashConstInt(String name) {
        Matcher m = Pattern.compile(Pattern.quote(name) + "\\s*=\\s*(-?\\d+)").matcher(splash);
        assertTrue(m.find(), "Missing constant " + name + " in ReactionSplash");
        return Integer.parseInt(m.group(1));
    }
}
