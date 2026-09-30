package com.ember.duality.wardendragon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

/**
 * The entity-level contract of the boss fight: the boss bar, the one-shot phase ladder, and the wiring
 * that carries the brain, the anchor, the dash, the sustained windows and the presentation through the
 * entity's own tick. Source-pinned because nothing in this source set can construct a {@code Level};
 * the tokens are the architecture, not comments about it.
 */
class WardenDragonBossContractTest {
    private static final Path ENTITY = Path.of("src", "main", "java", "com",
            "ember", "duality", "wardendragon", "WardenDragonEntity.java");
    private static final Path GOAL = Path.of("src", "main", "java", "com",
            "ember", "duality", "wardendragon", "WardenDragonAttackGoal.java");
    private static final Path PRESENTATION = Path.of("src", "main", "java", "com",
            "ember", "duality", "wardendragon", "WardenDragonPresentation.java");
    private static final Path LOOT = Path.of("src", "main", "resources", "data",
            "duality", "loot_tables", "entities", "warden_dragon.json");
    private static final Path LANG = Path.of("src", "main", "resources", "assets",
            "duality", "lang", "en_us.json");
    private static final Path RENDERER = Path.of("src", "main", "java", "com",
            "ember", "duality", "wardendragon", "client", "WardenDragonRenderer.java");
    private static final Path ROLLBACK_RENDERER = Path.of("src", "main", "java", "com",
            "ember", "duality", "wardendragon", "client", "WardenDragonRollbackRenderer.java");

    /**
     * The bar is built from {@code getDisplayName()}, which is a translation key until the lang file
     * carries it - and a missing key renders as the raw {@code entity.duality.warden_dragon} on the
     * bar, which is exactly what the first live pass of the boss reported.
     */
    @Test
    void theBossBarNameResolvesThroughALangKey() throws IOException {
        String json = Files.readString(LANG);
        assertTrue(json.contains("\"entity.duality.warden_dragon\": \"Warden Dragon\""),
                "en_us.json must name the entity, or the boss bar shows the raw translation key");
    }

    /**
     * The Blender source stands 37 blocks tall and 77 long; the registered hitbox is 10 by 8. Both
     * renderers must draw at the one scale that reconciles the two, read from the entity beside the
     * box it agrees with - a renderer that scales itself, or one renderer that scales and the other
     * that does not, is the dragon and its benchmark silently disagreeing about what they measure.
     */
    @Test
    void bothRenderersDrawTheDragonAtTheScaleOfItsRegisteredHitbox() throws IOException {
        String entity = Files.readString(ENTITY);
        assertTrue(entity.contains("public static final float RENDER_SCALE = 0.2F;"),
                "the visual scale constant must live on the entity, beside the hitbox it agrees with");

        String scaleCall = "withScale(WardenDragonEntity.RENDER_SCALE, WardenDragonEntity.RENDER_SCALE)";
        assertTrue(Files.readString(RENDERER).contains(scaleCall),
                "the weighted-mesh renderer must draw at the entity's render scale");
        assertTrue(Files.readString(ROLLBACK_RENDERER).contains(scaleCall),
                "the rollback renderer must draw at the same scale - it is the benchmark, not a different dragon");
    }

    @Test
    void bossBarTracksVisibilityHealthNameAndDeath() throws IOException {
        String source = Files.readString(ENTITY);
        assertTrue(source.contains("new ServerBossEvent(this.getDisplayName()"));
        assertTrue(source.contains("this.bossEvent.addPlayer(player)"));
        assertTrue(source.contains("this.bossEvent.removePlayer(player)"));
        assertTrue(source.contains("this.bossEvent.setName(this.getDisplayName())"));
        assertTrue(source.contains("this.bossEvent.setProgress(this.getMaxHealth() <= 0.0F"));
        assertTrue(source.contains("this.bossEvent.removeAllPlayers()"));
    }

    @Test
    void phasesAreOneShotPersistentAndUseAuthoredRoars() throws IOException {
        String source = Files.readString(ENTITY);
        assertEquals(88,
                WardenDragonTimings.of("WD_TERRITORIAL_ROAR").lengthTicks());
        assertEquals(112,
                WardenDragonTimings.of("WD_PRIMORDIAL_ROAR").lengthTicks());
        assertTrue(WardenDragonTimings.of("WD_ENRAGED_READY").loop());

        assertTrue(source.contains("HEAVY_PHASE_HEALTH_FRACTION = 0.66F"));
        assertTrue(source.contains("ENRAGED_PHASE_HEALTH_FRACTION = 0.33F"));
        assertTrue(source.contains("bossPhase < PHASE_HEAVY"));
        assertTrue(source.contains("bossPhase < PHASE_ENRAGED"));
        assertTrue(source.contains("beginPhaseTransition(CLIP_TERRITORIAL_ROAR)"));
        assertTrue(source.contains("beginPhaseTransition(CLIP_PRIMORDIAL_ROAR)"));
        assertTrue(source.contains("tag.putInt(TAG_BOSS_PHASE"));
        assertTrue(source.contains("this.entityData.set(BOSS_PHASE, bossPhase)"));
        assertTrue(source.contains("ANIM_ENRAGED_READY"));
    }

    @Test
    void theFinalPhaseIsACoreVentCataclysmAtFifteenPercent() throws IOException {
        String source = Files.readString(ENTITY);
        assertEquals(124, WardenDragonTimings.of("WD_CORE_VENT").lengthTicks());

        assertTrue(source.contains("FINAL_PHASE_HEALTH_FRACTION = 0.15F"));
        assertTrue(source.contains("PHASE_FINAL = 3"));
        assertTrue(source.contains("bossPhase < PHASE_FINAL"));
        assertTrue(source.contains("beginPhaseTransition(CLIP_CORE_VENT)"));
        assertTrue(source.contains("CLIP_CORE_VENT = \"WD_CORE_VENT\""));
        assertTrue(source.contains("TRIGGER_CORE_VENT"));

        // The ladder is checked highest threshold first, so a hit that skips a rung lands on the
        // highest phase it satisfies: the final check must come before the enraged one.
        assertTrue(source.indexOf("bossPhase < PHASE_FINAL")
                < source.indexOf("bossPhase < PHASE_ENRAGED"));

        // The vent's price is a real vulnerability window, not a resistance mechanic.
        assertTrue(source.contains("CORE_VENT_VULNERABILITY = 1.25F"));
        assertTrue(source.contains("amount *= CORE_VENT_VULNERABILITY"));
        assertTrue(source.contains("isCoreVentWindowOpen()"));

        // The phase id is clamped on read, so a corrupted save cannot address a phase that does not
        // exist, and the bar's colour follows the saved phase rather than resetting.
        assertTrue(source.contains("Mth.clamp(tag.getInt(TAG_BOSS_PHASE)"));
        assertTrue(source.contains("PHASE_BASE, PHASE_FINAL)"));
        assertTrue(source.contains("this.bossEvent.setColor(WardenDragonBossPhase.bySyncId(bossPhase).barColor())"));
    }

    /**
     * The mitigation the health clamp always assumed. Vanilla caps MAX_HEALTH at 1024, so the authored
     * 10,000 is a 1,024 ceiling in practice and the doctrine is explicit that a longer fight is bought
     * with damage mitigation - which nothing implemented until the flat multiplier here. It applies
     * outside the vent and yields to the vent's amplification inside it, so the two windows never stack.
     */
    @Test
    void incomingDamageIsMitigatedOutsideTheVentAndAmplifiedInsideIt() throws IOException {
        String source = Files.readString(ENTITY);
        assertTrue(source.contains("DAMAGE_TAKEN_MULTIPLIER = 0.6F"),
                "the mitigation multiplier the health clamp assumed must exist");
        assertTrue(source.contains("amount *= DAMAGE_TAKEN_MULTIPLIER"),
                "damage taken outside the vent must be scaled by the mitigation multiplier");
        // The vent's amplification is unchanged and mutually exclusive with the mitigation: one branch
        // or the other, never both, so running into the vent is a real trade and not a discount.
        assertTrue(source.contains("amount *= CORE_VENT_VULNERABILITY"));
        assertTrue(source.indexOf("if (this.isCoreVentWindowOpen())")
                        < source.indexOf("amount *= DAMAGE_TAKEN_MULTIPLIER"),
                "the vent window is checked first, and only its else branch mitigates");
    }

    /**
     * The heavy stagger. A hit worth at least the authored fraction of max health plays WD_HIT_HEAVY
     * through its own trigger, and a refused heavy hit does not fall back to the light clip - the same
     * hit cannot be both. WD_HIT_HEAVY is the clip death borrows, referenced under its own name so the
     * two uses can never be confused.
     */
    @Test
    void aBigHitPlaysTheHeavyStaggerThroughItsOwnClipAndTrigger() throws IOException {
        String source = Files.readString(ENTITY);
        assertTrue(source.contains("HEAVY_STAGGER_DAMAGE_FRACTION = 0.04F"),
                "the light/heavy threshold must be a named constant");
        assertTrue(source.contains("CLIP_HIT_HEAVY = \"WD_HIT_HEAVY\""),
                "the heavy stagger clip must be named for its own use, not only as death's substitute");
        assertTrue(source.contains("TRIGGER_HIT_HEAVY = \"hit_heavy\""));
        assertTrue(source.contains(".triggerableAnim(TRIGGER_HIT_HEAVY, ANIM_HIT_HEAVY)"),
                "the heavy stagger must be a registered one-shot or the client logs an unhandled trigger");
        assertTrue(source.contains("amount >= this.getMaxHealth() * HEAVY_STAGGER_DAMAGE_FRACTION"));
        assertTrue(source.contains("this.combat.beginHitReaction(CLIP_HIT_HEAVY)"));
        assertTrue(source.contains("this.triggerAnim(CONTROLLER_MAIN, TRIGGER_HIT_HEAVY)"));
        // Death still borrows the same authored clip, unchanged - the shared string is deliberate.
        assertTrue(source.contains("CLIP_DEATH = \"WD_HIT_HEAVY\""));
        // The light path survives intact: it is still the reaction to an ordinary hit, and the disarm
        // tests are anchored on its entry point.
        assertTrue(source.contains("this.combat.beginHitReaction(CLIP_HIT_LIGHT)"));
    }

    @Test
    void theBrainTheAnchorAndThePresentationAreWiredThroughTheEntity() throws IOException {
        String source = Files.readString(ENTITY);
        assertTrue(source.contains("private final WardenDragonBrain brain"));
        assertTrue(source.contains("public WardenDragonBrain combatBrain()"));
        assertTrue(source.contains("this.brain.onAttackBegan(attack, this.combat.age(), this.currentBossPhase())"));
        assertTrue(source.contains("this.brain.clearPendingFollowUp()"));
        assertTrue(source.contains("this.brain.pendingFollowUpClip()"));
        assertTrue(source.contains("public void captureImpactAnchor(Vec3 position)"));
        assertTrue(source.contains("public Vec3 impactAnchor()"));
        assertTrue(source.contains("@Nullable\n    private Vec3 impactAnchor;"));

        assertTrue(source.contains("WardenDragonPresentation.onMarker(this, attack, marker)"));
        assertTrue(source.contains("WardenDragonPresentation.onSustainedPulse(this, attack)"));
        assertTrue(source.contains("WardenDragonPresentation.onPhaseTransition(this, phase)"));
        assertTrue(source.contains("WardenDragonPresentation.onDeath(this)"));

        // The death sound is vanilla's own at exactly one place; the presentation deliberately
        // does not repeat it.
        assertTrue(source.contains("protected SoundEvent getDeathSound()"));
        assertTrue(source.contains("return SoundEvents.WARDEN_DEATH;"));
        assertTrue(source.contains("protected float getSoundVolume()"));
        assertFalse(Files.readString(PRESENTATION).contains("WARDEN_DEATH"));
    }

    @Test
    void attackTriggersAreGeneratedFromTheKitAndNothingIsHandListed() throws IOException {
        String source = Files.readString(ENTITY);
        assertTrue(source.contains("for (WardenDragonAttack attack : WardenDragonAttack.values())"));
        assertTrue(source.contains("triggerFor(attack)"));
        assertTrue(source.contains("attack.name().toLowerCase(Locale.ROOT)"));

        // The four hand-listed attack triggers of the Phase 5 slice are gone: deriving them means a
        // new kit entry cannot exist without its registration.
        assertFalse(source.contains("TRIGGER_CLAW_L"));
        assertFalse(source.contains("TRIGGER_BITE"));
        assertFalse(source.contains("TRIGGER_GROUND_POUND"));
        assertFalse(source.contains("TRIGGER_SONIC_ROAR"));
    }

    @Test
    void sustainedPulsesDashWindowsAndFollowUpsAreMarkerBounded() throws IOException {
        String source = Files.readString(ENTITY);

        // The pulse fires only at authored positions: multiples of the interval inside the window the
        // impact and recovery markers drew, read pre-tick so a pulse and a marker on the same tick are
        // the same moment.
        assertTrue(source.contains("this.tickSustainedAttack(attack);"));
        assertTrue(source.contains("position <= clip.impact() || position >= clip.recovery()"));
        assertTrue(source.contains("(position - clip.impact()) % attack.sustainIntervalTicks() != 0"));
        assertTrue(source.contains("WardenDragonImpact.applySustained(this, attack);"));

        // The dash is a constant-velocity window between the charge and impact markers, not an
        // impulse that friction eats in two blocks.
        assertTrue(source.contains("this.tickDashMovement("));
        assertTrue(source.contains("position < clip.charge() || position >= clip.impact()"));
        assertTrue(source.contains("attack.dashSpeed()"));

        // The second half of a two-clip skill starts the tick its wind-up released, and only then.
        assertTrue(source.contains("this.consumePendingFollowUp();"));
        assertTrue(source.contains("this.combat.state().isLocomotion()"));
    }

    @Test
    void theGoalGathersOneBoundedQueryOnDecisionTicksOnly() throws IOException {
        String source = Files.readString(GOAL);
        assertTrue(source.contains("private static final double MELEE_BAND_INFLATE = 9.0D;"));
        assertTrue(source.contains("brain.mayDecideOrChain(combat.age()) && this.decideAndBegin("));
        assertTrue(source.contains("this.countMeleeBand()"));
        assertTrue(source.contains("dragon.captureImpactAnchor(target.position())"));
        assertTrue(source.contains("attack.capturesTarget()"));
        assertTrue(source.contains("this.dragon.currentBossPhase().approachSpeed()"));

        // The goal holds no timing of its own and deals no damage of its own: the marker table and
        // the impact class own those, and nothing here may re-derive them.
        assertFalse(source.contains("WardenDragonTimings"));
        assertFalse(source.contains("lengthTicks"));
        assertFalse(source.contains(".hurt("));
        assertFalse(source.contains("doHurtTarget"));
    }

    @Test
    void entityLootTableProvidesTheWardenDepthsBossVocabulary()
            throws IOException {
        JsonObject root = JsonParser.parseString(Files.readString(LOOT))
                .getAsJsonObject();
        assertEquals("minecraft:entity", root.get("type").getAsString());
        String json = root.toString();
        assertTrue(json.contains("duality:warden_heart"));
        assertTrue(json.contains("duality:relic_fragment"));
        assertTrue(json.contains("duality:echo_core"));
        assertTrue(json.contains("duality:abyssal_crown"));
        assertTrue(json.contains("duality:void_crystal"));
    }
}
