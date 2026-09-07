package com.ember.duality.wardendragon;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * The Warden Dragon. Phase 3 scope: it exists, it is registered, and it animates.
 *
 * <p>WHAT THIS CLASS DOES AND DOES NOT DO. It has attributes, a hostile target list, an animation
 * controller that selects a locomotion cycle from real movement and plays one-shot clips when the
 * server triggers them, a {@link WardenDragonCombat} that owns the animation and commitment state on the
 * server, and - since Phase 5 - the wiring that turns the markers that machine reports into real damage.
 * It does <em>not</em> carry a boss bar, phase progression, loot or VFX: those are Phases 6 and 7, and
 * putting stubs for them here would be code written to be deleted.
 *
 * <p>THE ONE RULE THIS CLASS ENFORCES. Damage happens because an authored marker fired, and for no other
 * reason. {@link #tick()} is the only place that dispatches one, it dispatches only what
 * {@link WardenDragonCombat#tick()} just returned, and it refuses to dispatch unless the clip that
 * reported it is one of the four attacks <em>and</em> the dragon was attacking. Both halves matter: every
 * stagger clip carries an {@code IMPACT} marker too - that is the impact of being hit - and a stagger must
 * not hurt anybody.
 *
 * <p>WHY THE ANIMATION SPLIT LOOKS LIKE THIS. Locomotion is chosen on the client from the entity's own
 * movement, exactly as vanilla does: it is cosmetic, it is derivable from data the client already has,
 * and a wrong guess costs a wrong walk cycle for one frame. One-shot clips are the opposite - an
 * attack clip is the visual half of a server decision that also applies damage - so they are pushed
 * from the server through {@link #triggerAnim}, never guessed. The server's copy of the timing is
 * {@link WardenDragonTimings}; the client's copy is the {@code timeline} block in
 * {@code assets/duality/animations/entity/warden_dragon.animation.json}. Both are generated from one
 * list in one pass and {@code WardenDragonTimingsTest} fails if they ever disagree by a tick.
 *
 * <p>KNOWN BLOCKER. There is no {@code geo/entity/warden_dragon.geo.json} and no
 * {@code textures/entity/warden_dragon.png} yet: the Blender source is 76 poly meshes and GeckoLib
 * renders axis-aligned cubes only, so the model has to be authored rather than exported (blocker B1,
 * see {@code docs/WardenDragon/EXPORT_MAPPING.md} §11.1-§11.2). Registration, attributes and the
 * animation table are all independent of it - GeckoLib animations bind to bone names and never
 * reference geometry - but <em>rendering a spawned Warden Dragon will fail until that file exists</em>.
 * That is why nothing spawns one yet: there is no spawn egg, no natural spawn entry, and no structure
 * spawner reference.
 *
 * === DESIGN BIBLE REFERENCE ===
 * docs/WardenDragon/EXPORT_MAPPING.md §7-§9 (loop policy, tick table), §11 (what is not exportable)
 */
public class WardenDragonEntity extends Monster implements GeoEntity {

    /** The single animation controller. One controller, because one skeleton plays one clip at a time. */
    public static final String CONTROLLER_MAIN = "main";

    /**
     * Trigger keys for the server-pushed one-shots. These are the names {@link #triggerAnim} takes, and
     * they are deliberately <em>not</em> the clip names: a trigger is a gameplay verb the server owns,
     * a clip name is an asset the artist owns, and letting them drift apart is what allows the death
     * trigger to be honest about playing a hit clip (see {@link #ANIM_DEATH}).
     */
    public static final String TRIGGER_CLAW_L = "claw_l";
    public static final String TRIGGER_BITE = "bite";
    public static final String TRIGGER_GROUND_POUND = "ground_pound";
    public static final String TRIGGER_SONIC_ROAR = "sonic_roar";
    public static final String TRIGGER_HIT = "hit";
    public static final String TRIGGER_DEATH = "death";

    // Locomotion. All eight cycling clips carry no markers by construction, so looping them is safe -
    // a cycle containing an IMPACT would re-apply damage on every pass. WardenDragonTimingsTest proves
    // the marker-absence half of that claim; these four are the clips it applies to here.
    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("WD_IDLE");
    private static final RawAnimation ANIM_WALK = RawAnimation.begin().thenLoop("WD_WALK");
    private static final RawAnimation ANIM_HEAVY_WALK = RawAnimation.begin().thenLoop("WD_HEAVY_WALK");
    private static final RawAnimation ANIM_RUN = RawAnimation.begin().thenLoop("WD_RUN");
    private static final RawAnimation ANIM_TURN_LEFT = RawAnimation.begin().thenLoop("WD_TURN_LEFT");
    private static final RawAnimation ANIM_TURN_RIGHT = RawAnimation.begin().thenLoop("WD_TURN_RIGHT");

    // The Phase 5 slice one-shots, and only those, per strict rule 5. The other 27 marker-bearing
    // clips exist in the animation file and in the tick table; they are simply not reachable yet.
    private static final RawAnimation ANIM_CLAW_L = RawAnimation.begin().thenPlay("WD_CLAW_L");
    private static final RawAnimation ANIM_BITE = RawAnimation.begin().thenPlay("WD_BITE");
    private static final RawAnimation ANIM_GROUND_POUND = RawAnimation.begin().thenPlay("WD_GROUND_POUND");
    private static final RawAnimation ANIM_SONIC_ROAR = RawAnimation.begin().thenPlay("WD_SONIC_ROAR");

    /**
     * The stagger clip, named rather than only wrapped, because the server has to look its timing up in
     * {@link WardenDragonTimings} to know how long the dragon is committed to it.
     */
    private static final String CLIP_HIT_LIGHT = "WD_HIT_LIGHT";
    private static final RawAnimation ANIM_HIT = RawAnimation.begin().thenPlay(CLIP_HIT_LIGHT);

    /**
     * Death plays {@code WD_HIT_HEAVY} and holds its last frame, because <em>the E4 asset contains no
     * death clip</em> - searching all 43 action names for DEATH or DIE returns nothing. Holding the last
     * frame of the heaviest stagger is the closest honest reading of the authored material; it is not a
     * placeholder system, it is one clip reference that changes to {@code WD_DEATH} the day that clip is
     * authored. See EXPORT_MAPPING.md §11.3.
     */
    private static final RawAnimation ANIM_DEATH = RawAnimation.begin().thenPlayAndHold("WD_HIT_HEAVY");

    /** Squared horizontal speed above which the run cycle replaces the walk cycle. */
    private static final double RUN_SPEED_SQR = 0.0225;
    /** Degrees of yaw change in one tick above which a standing dragon reads as turning. */
    private static final float TURN_YAW_THRESHOLD = 1.5f;
    /**
     * Squared horizontal speed above which the server calls the dragon moving. Only separates
     * {@code IDLE} from {@code MOVING} on the state axis; it is not a gameplay number and nothing reads
     * it but {@link WardenDragonCombat#setMoving}. Horizontal, so falling does not read as movement.
     */
    private static final double MOVING_SPEED_SQR = 1.0E-6;

    /**
     * Whether the heavy locomotion cycle replaces the ordinary one. Synched because it changes what the
     * client draws, and server-owned because it is a consequence of the encounter phase. Nothing writes
     * it yet - the phase system in Phase 7 is its writer - so it is false in every current code path,
     * and {@code WD_HEAVY_WALK} is reachable through {@link #setHeavyStance} in the meantime.
     */
    private static final EntityDataAccessor<Boolean> HEAVY_STANCE =
            SynchedEntityData.defineId(WardenDragonEntity.class, EntityDataSerializers.BOOLEAN);

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    /**
     * Server-side animation and commitment state. Not synched: the client already derives its own
     * locomotion from movement it can see, and one-shots reach it as triggers, so a second copy of this
     * on the client would be a second source of truth for no gain.
     */
    private final WardenDragonCombat combat = new WardenDragonCombat();

    public WardenDragonEntity(EntityType<? extends WardenDragonEntity> type, Level level) {
        super(type, level);
        // A boss does not wander off to be re-simulated somewhere else. This also matters for the
        // known persistence issue tracked as B3: an entity that never despawns cannot lose its own
        // progression state by despawning.
        this.setPersistenceRequired();
        this.xpReward = 500;
    }

    /**
     * Provisional combat numbers, chosen for parity with the vanilla Warden rather than invented, and
     * owned by Phase 7 (boss foundation) to tune. Health at Warden parity, knockback resistance at the
     * standard boss value of 1.0 so the encounter cannot be shoved around, and follow range wide enough
     * to cover an arena rather than a cave corridor.
     */
    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 500.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.3D)
                .add(Attributes.ATTACK_DAMAGE, 30.0D)
                .add(Attributes.ATTACK_KNOCKBACK, 1.5D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D)
                .add(Attributes.FOLLOW_RANGE, 48.0D);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(HEAVY_STANCE, false);
    }

    public boolean isHeavyStance() {
        return this.entityData.get(HEAVY_STANCE);
    }

    public void setHeavyStance(boolean heavy) {
        this.entityData.set(HEAVY_STANCE, heavy);
    }

    /**
     * Sensing, reaction, and one goal that closes distance and starts attacks.
     *
     * <p>There is still deliberately no {@code MeleeAttackGoal}. Vanilla's applies damage on its own
     * schedule from its own countdown, which is the one thing the marker table exists to prevent;
     * {@link WardenDragonAttackGoal} replaces the countdown with {@link WardenDragonCombat} and keeps the
     * approach. It sits above the two look goals and holds the {@code LOOK} flag, so it aims the dragon
     * itself while a target is live and hands looking back when there is none.
     */
    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new WardenDragonAttackGoal(this));
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 32.0F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, CONTROLLER_MAIN, 5, this::locomotion)
                .triggerableAnim(TRIGGER_CLAW_L, ANIM_CLAW_L)
                .triggerableAnim(TRIGGER_BITE, ANIM_BITE)
                .triggerableAnim(TRIGGER_GROUND_POUND, ANIM_GROUND_POUND)
                .triggerableAnim(TRIGGER_SONIC_ROAR, ANIM_SONIC_ROAR)
                .triggerableAnim(TRIGGER_HIT, ANIM_HIT)
                .triggerableAnim(TRIGGER_DEATH, ANIM_DEATH));
    }

    /**
     * Locomotion selection, run on the client every frame. A triggered one-shot takes the controller
     * over while it plays, so this only decides what the dragon does when nothing has been pushed to it.
     */
    private PlayState locomotion(AnimationState<WardenDragonEntity> state) {
        WardenDragonEntity dragon = state.getAnimatable();

        if (state.isMoving()) {
            if (dragon.getDeltaMovement().horizontalDistanceSqr() > RUN_SPEED_SQR) {
                return state.setAndContinue(ANIM_RUN);
            }
            return state.setAndContinue(dragon.isHeavyStance() ? ANIM_HEAVY_WALK : ANIM_WALK);
        }

        // Standing still but rotating. Mth.degreesDifference gives the signed shortest arc, so this
        // survives the 360-degree wrap that a raw subtraction turns into a full-speed spin.
        float yawDelta = Mth.degreesDifference(dragon.yRotO, dragon.getYRot());
        if (Math.abs(yawDelta) > TURN_YAW_THRESHOLD) {
            return state.setAndContinue(yawDelta < 0.0F ? ANIM_TURN_LEFT : ANIM_TURN_RIGHT);
        }

        return state.setAndContinue(ANIM_IDLE);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }

    /**
     * Advances the state machine once per server tick and spends whatever it reports.
     *
     * <p>THE ORDER IS THE POINT. The clip and the state are read <em>before</em> {@link
     * WardenDragonCombat#tick()}, because that call releases a finished clip, and a marker must be
     * attributed to the clip that fired it rather than to whatever the dragon is doing afterwards.
     *
     * <p>Two guards decide whether a marker can hurt anything, and both are needed.
     * {@link WardenDragonAttack#byClip} is null for 39 of the 43 clips, which is what stops
     * {@code WD_HIT_LIGHT}'s own {@code IMPACT} marker - the moment the stagger reads as landing - from
     * dealing the dragon's melee damage to bystanders. {@link WardenDragonState#isAttacking()} is what
     * stops a Phase 7 phase transition that happens to play an attack clip from doing the same.
     */
    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            return;
        }
        this.combat.setMoving(this.getDeltaMovement().horizontalDistanceSqr() > MOVING_SPEED_SQR);

        WardenDragonAttack attack = this.combat.state().isAttacking()
                ? WardenDragonAttack.byClip(this.combat.clipName())
                : null;
        for (WardenDragonMarker marker : this.combat.tick()) {
            if (attack != null) {
                WardenDragonImpact.apply(this, attack, marker);
            }
        }
    }

    /**
     * Plays a stagger when damage actually lands, subject to the machine's commitment rules.
     *
     * <p>Two things are deliberately absent. There is no light/heavy split, because the threshold that
     * would choose between {@code WD_HIT_LIGHT} and {@code WD_HIT_HEAVY} is a tuning number this phase has
     * no basis for. And there is no anti-spam counter, because the stagger clip's own {@code CHARGE}-less
     * timing already provides one: {@code WD_HIT_LIGHT} refuses to restart until tick 8 of 16, so a player
     * hitting every tick sees one stagger, not sixteen.
     */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean landed = super.hurt(source, amount);
        if (landed && !this.level().isClientSide && this.isAlive()
                && this.combat.beginHitReaction(CLIP_HIT_LIGHT)) {
            this.triggerAnim(CONTROLLER_MAIN, TRIGGER_HIT);
        }
        return landed;
    }

    /**
     * Enters the terminal state and pushes the death clip before the entity starts dying, so the trigger
     * reaches tracking clients while there is still an entity for them to play it on.
     *
     * <p>KNOWN MISMATCH, not a bug to fix here: {@code WD_HIT_HEAVY} is 32 ticks and vanilla removes a mob
     * 20 ticks into its death, so the held last frame is cut short. Extending that is death handling, which
     * belongs with the boss foundation in Phase 7 along with the loot and progression timing it moves.
     */
    @Override
    public void die(DamageSource cause) {
        if (!this.level().isClientSide && this.combat.die()) {
            this.triggerAnim(CONTROLLER_MAIN, TRIGGER_DEATH);
        }
        super.die(cause);
    }

    /**
     * Starts one of the four slice attacks: the state machine first, and the client's copy of the clip only
     * if the machine accepted it.
     *
     * <p>That order is what keeps the animation honest. The machine refuses an attack that is cooling down,
     * that the dragon is committed away from, or that a dead dragon asked for, and returns false; pushing
     * the trigger first would leave clients playing a swing the server is not going to resolve.
     *
     * <p>Public because {@link WardenDragonAttackGoal} is not the only caller it will ever have - Phase 7's
     * phase abilities start attacks too - and because the mapping from attack to trigger key belongs here,
     * next to the trigger keys.
     *
     * @return true if the attack began
     */
    public boolean startAttack(WardenDragonAttack attack) {
        if (this.level().isClientSide
                || !this.combat.beginAttack(attack.clipName(), attack.cooldownTicks())) {
            return false;
        }
        this.triggerAnim(CONTROLLER_MAIN, triggerFor(attack));
        return true;
    }

    /** Attack to trigger key. Exhaustive by construction: a fifth attack will not compile until listed. */
    private static String triggerFor(WardenDragonAttack attack) {
        return switch (attack) {
            case BITE -> TRIGGER_BITE;
            case CLAW_L -> TRIGGER_CLAW_L;
            case GROUND_POUND -> TRIGGER_GROUND_POUND;
            case SONIC_ROAR -> TRIGGER_SONIC_ROAR;
        };
    }

    /**
     * The server's animation and commitment state. The attack selection in Phase 5 and the phase system in
     * Phase 7 drive the dragon through this rather than through fields of their own.
     */
    public WardenDragonCombat getCombat() {
        return this.combat;
    }

    /** A boss stays loaded. Overridden rather than left to {@code setPersistenceRequired} alone. */
    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    /**
     * No portals. This is the one boss-integrity rule worth setting before the boss foundation exists,
     * because a dragon carried into another dimension is the sharpest form of the known progression
     * issue: encounter state lives in the level the encounter started in.
     */
    @Override
    public boolean canChangeDimensions() {
        return false;
    }
}
