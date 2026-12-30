package com.ember.duality.element.reaction;

import com.ember.duality.element.AfflictionSnapshot;
import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.ElementStorage;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.executor.StormCellReaction;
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
 * Lifecycle suite for the Storm Cell: Lightning + Wind spawns one roaming cell that drifts a
 * leashed wander for ~4 seconds and discharges a small capped splash twice.
 *
 * <p>{@code StormCell} cannot be instantiated headlessly - its static initialiser runs through
 * {@code SynchedEntityData.defineId}, which drags in the entity/registry bootstrap a plain JUnit
 * run does not have. The reaction contract is therefore asserted at runtime (with a null entity,
 * exactly as the other reaction suites do, which is also why {@code StormCell} never gets
 * class-loaded here), and the entity's lifecycle guarantees are asserted structurally against its
 * source, on the {@code BloomCoreLifecycleTest} pattern.
 *
 * <p>Where Bloom's suite pins stillness, this one pins the opposite: the cell's whole identity is
 * its bounded drift, so the assertions here require movement to exist, to stay horizontal, and to
 * be leashed - while still forbidding everything that would make it a mob or a projectile.
 */
class StormCellLifecycleTest {

    private static final Path MAIN = Path.of("src", "main", "java", "com", "ember", "duality");
    private static final Path CELL_SRC = MAIN.resolve(Path.of("element", "reaction", "entity", "StormCell.java"));
    private static final Path REACTION_SRC = MAIN.resolve(Path.of("element", "reaction", "executor", "StormCellReaction.java"));
    private static final Path MANAGER_SRC = MAIN.resolve(Path.of("element", "reaction", "ReactionManager.java"));
    /** The discharge delegates its damage here, so the guarantees it inherits are pinned here too. */
    private static final Path SPLASH_SRC = MAIN.resolve(Path.of("element", "reaction", "executor", "ReactionSplash.java"));

    private static String cell;
    private static String reaction;
    private static String manager;
    private static String splash;

    @BeforeAll
    static void readSources() throws IOException {
        cell = read(CELL_SRC);
        reaction = read(REACTION_SRC);
        manager = read(MANAGER_SRC);
        splash = read(SPLASH_SRC);
    }

    // ------------------------------------------------------------------
    // (1) Exactly one Storm Cell per reaction
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(1) Exactly one Storm Cell is spawned per triggered reaction")
    void exactlyOneCellIsSpawned() {
        assertEquals(1, count(reaction, Pattern.quote("new StormCell(")),
                "StormCellReaction must construct exactly one cell");
        assertEquals(1, count(reaction, Pattern.quote("addFreshEntity(")),
                "StormCellReaction must add exactly one entity to the level");
        assertEquals(0, count(reaction, "\\bfor\\s*\\(|\\bwhile\\s*\\("),
                "The spawn must not sit inside a loop");

        // The executor runs once per triggered match: ReactionManager holds a per-UUID
        // re-entrancy guard and breaks out of the match loop as soon as anything is consumed,
        // and Storm Cell consumes both auras.
        assertTrue(manager.contains("PROCESSING_ENTITIES"),
                "ReactionManager's re-entrancy guard is what keeps the spawn single");
        assertTrue(manager.contains("if (shouldRemovePrimary || shouldRemoveSecondary || result.cancelIncoming()) {"),
                "ReactionManager must still break once a reaction consumes an aura");
    }

    // ------------------------------------------------------------------
    // (2) The source Wind application is never cancelled
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(2) The Wind application that triggered Storm Cell is never cancelled or replaced")
    void windSourceApplicationIsNotCancelled() {
        ReactionResult result = StormCellReaction.INSTANCE.execute(context());

        assertTrue(result.triggered(), "Storm Cell must trigger");
        assertFalse(result.cancelIncoming(),
                "cancelIncoming must stay false so the incoming Wind application survives");

        assertFalse(reaction.contains("setCanceled"), "Storm Cell must not cancel any event");
        assertFalse(reaction.contains("LivingHurtEvent"), "Storm Cell must not touch the damage pipeline");
        assertTrue(result.consumePrimary() && result.consumeSecondary(),
                "Both Lightning and Wind are consumed by Storm Cell");
    }

    // ------------------------------------------------------------------
    // (3) No immediate damage
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(3) Storm Cell deals no damage on contact - the reaction emits no DIRECT_DAMAGE")
    void noImmediateDamage() {
        ReactionResult result = StormCellReaction.INSTANCE.execute(context());

        assertFalse(result.effects().stream().anyMatch(e -> e.getType() == ReactionEffect.Type.DIRECT_DAMAGE),
                "Storm Cell must emit no DIRECT_DAMAGE effect: all damage belongs to the discharges");
        assertEquals(1, result.effects().size(), "Storm Cell emits its metadata effect and nothing else");
        assertEquals(ReactionEffect.Type.CUSTOM_METADATA, result.effects().get(0).getType());
        assertTrue(result.metadata().getBoolean("storm_cell"),
                "Storm Cell must still tag its state so the client VFX routing fires");
    }

    // ------------------------------------------------------------------
    // (4) The cell drifts, and only through drift()
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(4) The cell's only movement is the leashed horizontal drift")
    void theOnlyMovementIsTheDrift() {
        // Drift exists at all - this is what separates the cell from Bloom's rooted core.
        assertTrue(cell.contains("private void drift()"), "The drift method must exist");
        assertTrue(cell.contains("this.move(MoverType.SELF, getDeltaMovement());"),
                "The drift is what moves the cell");

        // Every move() call must sit inside drift(): nowhere else may the cell reposition itself.
        int driftStart = cell.indexOf("private void drift()");
        int driftEnd = cell.indexOf("private void zap()");
        assertTrue(driftStart > 0 && driftEnd > driftStart, "drift() must precede zap()");
        String outsideDrift = cell.substring(0, driftStart) + cell.substring(driftEnd);
        assertEquals(0, count(outsideDrift, "\\bmove\\s*\\("),
                "move() may be called only from drift()");
        assertEquals(0, count(outsideDrift, "\\bsetPos\\s*\\(|\\bsetPosRaw\\s*\\(|\\bteleportTo\\s*\\("),
                "The cell must never reposition itself outside the drift");

        // The impulses are horizontal: nothing in the drift ever writes a vertical component.
        String driftBody = cell.substring(driftStart, driftEnd);
        assertTrue(driftBody.contains("new Vec3(dirX * DRIFT_SPEED, 0.0, dirZ * DRIFT_SPEED)"),
                "The drift impulse must be horizontal only - the cell holds its spawn height");

        // Physics: it passes through the world rather than colliding with it.
        assertTrue(cell.contains("this.noPhysics = true;"), "noPhysics must be set");
        assertTrue(cell.contains("this.setNoGravity(true);"), "gravity must be disabled");
    }

    // ------------------------------------------------------------------
    // (5) The wander is leashed
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(5) The wander is leashed: at the edge, impulses steer back toward the anchor")
    void theWanderIsLeashed() {
        assertEquals(2.5, constDouble("DRIFT_LEASH"), 0.001, "The leash radius stays small");
        // The leash is a radius, not a wall: the steering-home arm must exist and must produce a
        // unit direction back toward the anchor.
        assertTrue(cell.contains("if (distance >= DRIFT_LEASH) {"),
                "The leash must be checked on every impulse");
        assertTrue(cell.contains("dirX = -dx / distance;") && cell.contains("dirZ = -dz / distance;"),
                "Past the leash the impulse must point home, scaled to a unit vector");
        // The anchor survives a chunk reload.
        assertTrue(cell.contains("tag.putDouble(\"anchor_x\", anchorX);"),
                "The anchor must persist");
        assertTrue(cell.contains("this.anchorX = tag.getDouble(\"anchor_x\");"),
                "The anchor must reload");
        // A cell spawned with no anchor (a command, a spawn egg) adopts its own position rather
        // than leashing to the world origin.
        assertTrue(cell.contains("if (!hasAnchor) {"),
                "The anchor must self-adopt for spawn paths the executor does not serve");
    }

    // ------------------------------------------------------------------
    // (6) The cell follows nothing
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(6) The cell holds no owner, no target, and seeks nothing")
    void theCellFollowsNothing() {
        assertEquals(0, count(cell, "(?i)private[^;\\n]*\\bowner\\b"),
                "The cell must hold no owner reference");
        assertEquals(0, count(cell, "(?i)private[^;\\n]*\\btarget\\b"),
                "The cell must hold no target reference");
        assertEquals(0, count(reaction, Pattern.quote("setOwner")),
                "StormCellReaction must not give the cell an owner");
        assertEquals(0, count(cell, Pattern.quote("getNearestPlayer")) + count(cell, Pattern.quote("lookAt")),
                "The cell must not seek or aim at anything");
        // The random inside the cell is spent on drift direction and idle particles only.
        assertEquals(0, count(cell, Pattern.quote("EntitySelector")),
                "The cell must not select entities - it is not a targeting thing");
    }

    // ------------------------------------------------------------------
    // (7) Lifetime and cadence constants
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(7) The cell lives 2.5 seconds (50t) and discharges every 25 ticks")
    void lifetimeAndCadenceArePinned() {
        assertEquals(50, constInt("LIFETIME_TICKS"), "2.5 seconds at 20 tps");
        assertEquals(25, constInt("DISCHARGE_INTERVAL_TICKS"), "two discharges per cell, 25 ticks apart");
        assertTrue(constInt("DISCHARGE_INTERVAL_TICKS") < constInt("LIFETIME_TICKS"),
                "The mid-life discharge must happen inside the lifetime, not at spawn");

        // The countdown: expiry is an explicit branch, and the decrement follows it so the last
        // tick discharges instead of underflowing.
        assertTrue(cell.contains("if (remaining <= 0) {"), "Expiry must be an explicit branch");
        assertTrue(cell.contains("setRemainingTicks(remaining - 1);"),
                "The counter must decrement each server tick");
        assertTrue(cell.indexOf("setRemainingTicks(remaining - 1);") > cell.indexOf("if (remaining <= 0) {"),
                "The decrement must follow the expiry check");
    }

    // ------------------------------------------------------------------
    // (8) The discharge is latched at two
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(8) The discharge is latched: the cell can zap at most twice")
    void theDischargeIsLatched() {
        assertTrue(cell.contains("private int zapsFired = 0;"), "A discharge counter must exist");
        assertTrue(cell.contains("if (zapsFired >= 2) return;"),
                "zap() must return early once both discharges have fired");
        assertTrue(cell.indexOf("if (zapsFired >= 2) return;") < cell.indexOf("zapsFired++;"),
                "The latch must be checked before the counter moves");

        // The mid-life arm is cadence-driven, not free-running: it fires when the age reaches the
        // next multiple of the interval, which self-heals a skipped tick without ever firing twice.
        assertTrue(cell.contains("if (age >= DISCHARGE_INTERVAL_TICKS * (zapsFired + 1)) {"),
                "The mid-life discharge must be gated on the interval, not on the raw tick");

        // Expiry is the second discharge: the cell goes out with a zap, not a whimper.
        assertTrue(cell.contains("zap();\n            discard();"),
                "The expiry branch must discharge before discarding");
    }

    // ------------------------------------------------------------------
    // (9) The discharge goes through the shared, capped splash path
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(9) Each discharge is one capped Lightning splash (1.25f); no damage exists anywhere else")
    void theDischargeUsesTheSharedSplash() {
        assertEquals(1.25f, constFloat("ZAP_DAMAGE"), 0.001f, "Per-discharge damage stays at 1.25 (2x1.25 = 2.5)");
        assertEquals(3.0, constDouble("ZAP_RADIUS"), 0.001, "Discharge reach stays small");

        assertEquals(0, count(cell, "\\bhurt\\s*\\("),
                "StormCell must not call hurt() itself - the discharge delegates to ReactionSplash");
        assertEquals(1, count(cell, Pattern.quote("ReactionSplash.splash(")),
                "Exactly one damage call may exist");
        assertTrue(cell.contains("public static final int ZAP_TARGETS = ReactionSplash.DEFAULT_MAX_TARGETS;"),
                "The cap must be the shared reaction cap, not a number of this class's own");
        assertEquals(3, splashConstInt("DEFAULT_MAX_TARGETS"),
                "The shared cap the discharge inherits stays at three bodies");

        // The shove rides the same gather via onHit, so a body is pushed only by a zap that
        // actually damaged it - no second enumeration of the crowd.
        assertTrue(cell.contains("ReactionSplash.splash(this, ElementIds.LIGHTNING, ZAP_RADIUS, ZAP_TARGETS, ZAP_DAMAGE"),
                "The discharge must splash Lightning at its own radius, cap and damage");

        for (String rolled : new String[]{
                "getEntitiesOfClass", "invulnerableTime", "AABB", "gather("}) {
            assertFalse(cell.contains(rolled),
                    "StormCell must not hand-roll its area damage again (" + rolled + ")");
        }

        // The knockback strength reads the shared config with a literal fallback, like the gales.
        assertTrue(cell.contains("ElementConfig.knockbackStrength != null ? ElementConfig.knockbackStrength.get() : 0.5"),
                "The shove must read the shared knockback config, not a private number");
    }

    // ------------------------------------------------------------------
    // (10) The cell removes itself after the final discharge
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(10) The cell discards itself exactly once, at expiry, and never uses kill()")
    void theCellIsRemovedAtExpiry() {
        assertEquals(1, count(cell, "\\bdiscard\\s*\\(\\s*\\)\\s*;"), "discard() must be called exactly once");
        assertEquals(0, count(cell, Pattern.quote("kill()")), "The cell must not use kill()");

        // A chunk reload must not strand an invisible cell, and must not reset its discharge count.
        assertTrue(cell.contains("tag.putInt(\"remaining_ticks\", getRemainingTicks());"),
                "Lifetime must persist");
        assertTrue(cell.contains("setRemainingTicks(tag.getInt(\"remaining_ticks\"));"),
                "Lifetime must reload");
        assertTrue(cell.contains("tag.putInt(\"zaps_fired\", zapsFired);"),
                "The discharge count must persist, or a reloaded cell zaps a third time");
    }

    // ------------------------------------------------------------------
    // (11) No TNT / explosion behaviour anywhere
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(11) Nothing in the Storm Cell path resembles TNT: no explosion API, particle, or sound")
    void noExplosionBehaviour() {
        for (String forbidden : new String[]{
                "explode", "Explosion", "EXPLOSION", "EXPLODE", "TNT", "PrimedTnt",
                "createFireworks", "destroyBlocks", "BlockInteraction", "setBlocksOnFire"}) {
            assertFalse(cell.contains(forbidden),
                    "StormCell must not reference " + forbidden + " - the discharge is a spark crack, not a blast");
            assertFalse(reaction.contains(forbidden),
                    "StormCellReaction must not reference " + forbidden);
        }

        // The discharge sound is the mod's layered storm-cell event - a crack over a low thunder
        // bed, both vanilla cues from sounds.json - pitched up so two per cell do not boom.
        assertTrue(cell.contains("ModSounds.HAZARD_STORM_CELL.get()"),
                "The discharge is the layered storm-cell event, so a heard crack names its source");
        assertTrue(cell.contains("1.9f"), "The crack must be pitched up so two per cell do not boom");
    }

    // ------------------------------------------------------------------
    // Server authority / client split
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Server authority: spawn and discharge are server-only, the client only draws")
    void serverIsAuthoritative() {
        assertTrue(reaction.contains("if (target != null && !target.level().isClientSide())"),
                "The spawn must be guarded to the server, and null-guarded for the unit suites");
        assertTrue(cell.contains("if (level().isClientSide()) {") && cell.contains("clientTick();"),
                "tick() must split on side");
        assertTrue(cell.contains("level() instanceof ServerLevel serverLevel"),
                "Discharge particles must go out through ServerLevel.sendParticles");

        // The client branch mutates nothing.
        int clientStart = cell.indexOf("private void clientTick()");
        int clientEnd = cell.indexOf("private void drift()");
        assertTrue(clientStart > 0 && clientEnd > clientStart, "clientTick() must precede drift()");
        String clientBody = cell.substring(clientStart, clientEnd);
        for (String mutation : new String[]{
                "hurt(", "ReactionSplash", "discard(", "setRemainingTicks(", "sendParticles("}) {
            assertFalse(clientBody.contains(mutation),
                    "clientTick() must not call " + mutation + " - presentation only");
        }
        assertTrue(clientBody.contains("addParticle("), "clientTick() draws the idle spark particles");
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    /**
     * Lightning already on the target, Wind arriving - exactly one pre-existing non-Wind aura, so
     * the Two-Aura Limit's third-element reset path is never touched. The entity is null, matching
     * the other reaction suites, which is also why {@code StormCell} is never class-loaded here.
     */
    private static ReactionContext context() {
        ElementStorage storage = new ElementStorage();
        ElementAffliction existing =
                new ElementAffliction(ElementIds.LIGHTNING, 100, 1, 1, AfflictionSource.unknown(), 0L, new CompoundTag());
        storage.setAfflictionDirect(existing);
        assertEquals(1, storage.size(), "Exactly one aura may pre-exist for Storm Cell to be reachable");

        AfflictionSnapshot incoming =
                new AfflictionSnapshot(ElementIds.WIND, 100, 100, 1, 1, AfflictionSource.unknown(), 0L, new CompoundTag());
        return new ReactionContext(null, existing, incoming, storage, 0L, AfflictionSource.unknown());
    }

    private static String read(Path path) throws IOException {
        assertTrue(Files.exists(path), "Missing source file: " + path);
        return Files.readString(path, StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    private static int count(String body, String regex) {
        Matcher m = Pattern.compile(regex).matcher(body);
        int n = 0;
        while (m.find()) n++;
        return n;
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
        Matcher m = Pattern.compile(Pattern.quote(name) + "\\s*=\\s*" + valuePattern).matcher(cell);
        assertTrue(m.find(), "Missing constant " + name + " in StormCell");
        return m.group(1);
    }

    private static int splashConstInt(String name) {
        Matcher m = Pattern.compile(Pattern.quote(name) + "\\s*=\\s*(-?\\d+)").matcher(splash);
        assertTrue(m.find(), "Missing constant " + name + " in ReactionSplash");
        return Integer.parseInt(m.group(1));
    }
}
