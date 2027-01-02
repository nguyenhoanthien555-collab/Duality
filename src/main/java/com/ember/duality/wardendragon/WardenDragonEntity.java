package com.ember.duality.wardendragon;

import com.ember.duality.boss.WardenDragonBossHandler;
import com.ember.duality.item.DualityDamageTypes;
import com.ember.duality.registry.ModSounds;
import com.ember.duality.wardendragon.WardenDragonTimings.Clip;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.entity.PartEntity;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.keyframe.event.CustomInstructionKeyframeEvent;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * The Warden Dragon: a registered, animating, four-phase boss with a complete marker-driven skill kit.
 *
 * <p>WHAT THIS CLASS DOES AND DOES NOT DO. It has attributes, a hostile target list, an animation
 * controller that selects a locomotion cycle from real movement and plays one-shot clips when the
 * server triggers them, a {@link WardenDragonCombat} that owns the animation and commitment state on
 * the server, a {@link WardenDragonBrain} that owns which skill comes next, the boss bar with its
 * four phase colours, and the wiring that turns the markers the machine reports into real damage,
 * dash movement, sustained pulses and presentation. It does not invent timing of its own anywhere:
 * every tick this class acts on is a tick the generated table or the machine named first.
 *
 * <p>THE ONE RULE THIS CLASS ENFORCES. Damage happens because an authored marker fired, or because
 * the sustained window the markers bound was entered at an interval the attack table names - and for
 * no other reason. {@link #tick()} is the only place that dispatches either, it dispatches only what
 * {@link WardenDragonCombat#tick()} just returned, and it refuses to dispatch unless the clip that
 * reported it is one of the kit's attacks <em>and</em> the dragon was attacking. Both halves matter:
 * every stagger clip carries an {@code IMPACT} marker too - that is the impact of being hit - and a
 * stagger must not hurt anybody.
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
 * <p>BLOCKER B1, RESOLVED. {@code geo/entity/warden_dragon.geo.json} and {@code
 * textures/entity/warden_dragon.png} exist: the cube model is generated from the locked E4 {@code .blend}
 * by the {@code WardenDragon/blender/wd_mc_*.py} pipeline (voxelised sculpt, 111 bones, 4,998 cubes), and
 * {@code WardenDragonGeoModelTest} pins the geo/animation/texture contract. GeckoLib animations bind to
 * bone names and never reference geometry, so registration, attributes and the animation table were
 * always independent of the model - and rendering a spawned Warden Dragon works. The dragon is raised
 * by {@code WardenDepthsBossController} when a player enters the final chamber of a Warden Depths - once
 * per dungeon, its defeat recorded like any arena boss - and {@code /summon duality:warden_dragon}
 * remains for testing. There is still no spawn egg or natural spawn entry, which is deliberate: a boss
 * of this weight belongs to its arena, not to the night.
 *
 * === DESIGN BIBLE REFERENCE ===
 * docs/WardenDragon/EXPORT_MAPPING.md §7-§9 (loop policy, tick table), §11 (what is not exportable)
 */
public class WardenDragonEntity extends Monster implements GeoEntity {

    /** The single animation controller. One controller, because one skeleton plays one clip at a time. */
    public static final String CONTROLLER_MAIN = "main";

    /**
     * Trigger keys for the server-pushed one-shots that are not attacks: being hit, the phase
     * transitions, and death. Attack one-shots are generated from the kit itself in
     * {@link #registerControllers} - see {@link #triggerFor}.
     *
     * <p>These are the names {@link #triggerAnim} takes, and they are deliberately <em>not</em> the clip
     * names: a trigger is a gameplay verb the server owns, a clip name is an asset the artist owns, and
     * letting them drift apart is what allows the death trigger to be honest about playing a hit clip
     * (see {@link #ANIM_DEATH}).
     */
    public static final String TRIGGER_HIT = "hit";
    public static final String TRIGGER_HIT_HEAVY = "hit_heavy";
    public static final String TRIGGER_HIT_STAGGER = "hit_stagger";
    public static final String TRIGGER_TERRITORIAL_ROAR = "territorial_roar";
    public static final String TRIGGER_PRIMORDIAL_ROAR = "primordial_roar";
    public static final String TRIGGER_CORE_VENT = "core_vent";
    public static final String TRIGGER_DEATH = "death";

    /**
     * The uniform render scale that brings the Blender source down to the registered hitbox.
     * <p>
     * The geo asset is authored in raw Blender units and stands about 37 blocks tall, 77 long (its
     * bounds, measured over all 4,998 cubes). The collision box registered for the entity is 6 wide
     * by 8 tall - a box sized for a boss that must path through a dungeon's doorways and be reached
     * by melee - so the visual is scaled to meet the box rather than the box stretched to meet the
     * art: 0.2 draws the dragon about 7.4 blocks tall and 15.4 long, which both reads as a colossus
     * next to a player and leaves it room to move in a 131-block arena. The number is a render
     * concern but it lives here, on the entity, because the hitbox it has to agree with is
     * registered beside {@code ModEntities.WARDEN_DRAGON} and the two must never drift apart
     * silently - {@code WardenDragonBossContractTest} pins that both renderers read this constant.
     */
    public static final float RENDER_SCALE = 0.2F;

    // Locomotion. All eight cycling clips carry no markers by construction, so looping them is safe -
    // a cycle containing an IMPACT would re-apply damage on every pass. WardenDragonTimingsTest proves
    // the marker-absence half of that claim; these four are the clips it applies to here.
    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("WD_IDLE");
    private static final RawAnimation ANIM_WALK = RawAnimation.begin().thenLoop("WD_WALK");
    private static final RawAnimation ANIM_HEAVY_WALK = RawAnimation.begin().thenLoop("WD_HEAVY_WALK");
    private static final RawAnimation ANIM_ENRAGED_READY = RawAnimation.begin().thenLoop("WD_ENRAGED_READY");
    private static final RawAnimation ANIM_RUN = RawAnimation.begin().thenLoop("WD_RUN");
    private static final RawAnimation ANIM_TURN_LEFT = RawAnimation.begin().thenLoop("WD_TURN_LEFT");
    private static final RawAnimation ANIM_TURN_RIGHT = RawAnimation.begin().thenLoop("WD_TURN_RIGHT");

    /**
     * The phase transition one-shots, named rather than generated, because a transition is an event
     * the entity owns - not an attack the kit owns - and its trigger key is part of that contract.
     * {@code WD_CORE_VENT} is both the final phase's transition and a Warden's Fury attack; the two
     * share a clip and nothing else, which is safe because a transition runs in
     * {@code PHASE_TRANSITION} and damage dispatch requires {@code ATTACKING}.
     */
    private static final String CLIP_TERRITORIAL_ROAR = "WD_TERRITORIAL_ROAR";
    private static final String CLIP_PRIMORDIAL_ROAR = "WD_PRIMORDIAL_ROAR";
    private static final String CLIP_CORE_VENT = "WD_CORE_VENT";
    private static final RawAnimation ANIM_TERRITORIAL_ROAR =
            RawAnimation.begin().thenPlay(CLIP_TERRITORIAL_ROAR);
    private static final RawAnimation ANIM_PRIMORDIAL_ROAR =
            RawAnimation.begin().thenPlay(CLIP_PRIMORDIAL_ROAR);
    private static final RawAnimation ANIM_CORE_VENT =
            RawAnimation.begin().thenPlay(CLIP_CORE_VENT);

    /**
     * The stagger clip, named rather than only wrapped, because the server has to look its timing up in
     * {@link WardenDragonTimings} to know how long the dragon is committed to it.
     */
    private static final String CLIP_HIT_LIGHT = "WD_HIT_LIGHT";
    /**
     * The heavy stagger. The same authored clip {@link #CLIP_DEATH} borrows - {@code WD_HIT_HEAVY} is the
     * heaviest hit reaction the E4 asset carries - but referenced under its own name because the two use
     * it in opposite ways: death holds its last frame forever, a heavy stagger plays it once and releases
     * into locomotion like any other flinch. The shared string is deliberate, not a copy to keep in step:
     * when a real {@code WD_DEATH} clip is authored, {@link #CLIP_DEATH} changes to it and this one stays.
     */
    private static final String CLIP_HIT_HEAVY = "WD_HIT_HEAVY";
    private static final String CLIP_HIT_STAGGER = "WD_HIT_STAGGER";
    private static final String CLIP_DEATH = "WD_HIT_HEAVY";
    private static final RawAnimation ANIM_HIT = RawAnimation.begin().thenPlay(CLIP_HIT_LIGHT);
    private static final RawAnimation ANIM_HIT_HEAVY = RawAnimation.begin().thenPlay(CLIP_HIT_HEAVY);
    private static final RawAnimation ANIM_HIT_STAGGER = RawAnimation.begin().thenPlay(CLIP_HIT_STAGGER);

    /**
     * Death plays {@code WD_HIT_HEAVY} and holds its last frame, because <em>the E4 asset contains no
     * death clip</em> - searching all 43 action names for DEATH or DIE returns nothing. Holding the last
     * frame of the heaviest stagger is the closest honest reading of the authored material; it is not a
     * placeholder system, it is one clip reference that changes to {@code WD_DEATH} the day that clip is
     * authored. See EXPORT_MAPPING.md §11.3.
     */
    private static final RawAnimation ANIM_DEATH = RawAnimation.begin().thenPlayAndHold(CLIP_DEATH);

    /** Squared horizontal speed above which the run cycle replaces the walk cycle. */
    private static final double RUN_SPEED_SQR = 0.0225;
    /** Degrees of yaw change in one tick above which a standing dragon reads as turning. */
    private static final float TURN_YAW_THRESHOLD = 3.5f;
    /**
     * Squared horizontal speed above which the server calls the dragon moving. Only separates
     * {@code IDLE} from {@code MOVING} on the state axis; it is not a gameplay number and nothing reads
     * it but {@link WardenDragonCombat#setMoving}. Horizontal, so falling does not read as movement.
     */
    private static final double MOVING_SPEED_SQR = 1.0E-6;
    static final float HEAVY_PHASE_HEALTH_FRACTION = 0.66F;
    static final float ENRAGED_PHASE_HEALTH_FRACTION = 0.33F;
    /**
     * The final phase's threshold, at half the previous phase's distance from death. A boss at the end
     * of its health is one players are trying to finish; the final phase is short, loud and terminal,
     * not a second health bar's worth of attrition.
     */
    static final float FINAL_PHASE_HEALTH_FRACTION = 0.15F;
    /**
     * How much incoming damage the dragon takes while its own core vent window is open: 0.90F is a
     * true 3x multiplier relative to {@link #DAMAGE_TAKEN_MULTIPLIER} (0.30F).
     */
    static final float CORE_VENT_VULNERABILITY = com.ember.duality.boss.BossRageFormula.WD_CORE_VENT_CAP;
    /**
     * Baseline incoming damage multiplier at full health under {@link com.ember.duality.boss.BossRageFormula};
     * rises smoothly from {@code 0.42F} at 100% HP toward {@code 1.00F} as the dragon grows enraged.
     */
    static final float DAMAGE_TAKEN_MULTIPLIER = com.ember.duality.boss.BossRageFormula.WD_BASE_INCOMING;
    /**
     * Cracked outer sculk armor bonus cap while Resonance Shatter is active.
     */
    static final float RESONANCE_SHATTER_DAMAGE_MULTIPLIER = com.ember.duality.boss.BossRageFormula.WD_SHATTER_CAP;
    /**
     * Phase-roar armor during uninterruptible phase transition roars.
     */
    static final float PHASE_TRANSITION_DAMAGE_MULTIPLIER = com.ember.duality.boss.BossRageFormula.WD_PHASE_TRANSITION_MULT;
    /**
     * Minimum post-mitigation direct combat hit fraction required to play {@code WD_HIT_LIGHT}
     * (1.5% of the effective 1,024 pool = ~15.4 HP). Environmental ticks and chip hits never stagger.
     */
    static final float LIGHT_STAGGER_DAMAGE_FRACTION = 0.015F;
    /**
     * Minimum post-mitigation direct combat hit fraction required to play {@code WD_HIT_HEAVY}
     * (4.0% of the effective 1,024 pool = ~41.0 HP post-mitigation). At 0.30F outside the vent that
     * corresponds to ~137 raw damage before armor, or ~45 raw damage while the core vent is open.
     */
    static final float HEAVY_STAGGER_DAMAGE_FRACTION = 0.04F;
    public static final int VFX_NONE = 0;
    public static final int VFX_ATTACK_IMPACT = 1;
    public static final int VFX_PHASE_TRANSITION = 2;
    public static final int VFX_DEATH = 3;
    public static final int VFX_RESONANCE_SHATTER = 4;
    public static final int VFX_ATTACK_SECONDARY = 5;
    private static final String TAG_BOSS_PHASE = "WardenDragonBossPhase";
    private static final String TAG_COMBAT_AGE = "WardenDragonCombatAge";
    private static final String TAG_COMBAT_DEAD = "WardenDragonCombatDead";
    private static final String TAG_COOLDOWNS = "WardenDragonCooldowns";
    private static final String TAG_BRAIN_LAST = "WardenDragonBrainLast";
    private static final String TAG_BRAIN_RECENT = "WardenDragonBrainRecent";
    private static final String TAG_BRAIN_NEXT_DECISION = "WardenDragonBrainNextDecisionAge";
    private static final String TAG_SONIC_POISE = "WardenDragonSonicPoise";
    private static final String TAG_RESONANCE_SHATTER_TICKS = "WardenDragonResonanceShatterTicks";
    private static final int PHASE_BASE = 0;
    private static final int PHASE_HEAVY = 1;
    private static final int PHASE_ENRAGED = 2;
    private static final int PHASE_FINAL = 3;

    /**
     * Whether the heavy locomotion cycle replaces the ordinary one. Synched because it changes what the
     * client draws, and server-owned because it is a consequence of the encounter phase.
     */
    private static final EntityDataAccessor<Boolean> HEAVY_STANCE =
            SynchedEntityData.defineId(WardenDragonEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> BOSS_PHASE =
            SynchedEntityData.defineId(WardenDragonEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DEVELOPMENT_ANIMATION_LOOP =
            SynchedEntityData.defineId(WardenDragonEntity.class, EntityDataSerializers.INT);

    private static final EntityDataAccessor<Integer> TELEGRAPH_ATTACK =
            SynchedEntityData.defineId(WardenDragonEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> TELEGRAPH_PROGRESS =
            SynchedEntityData.defineId(WardenDragonEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Vector3f> TELEGRAPH_ANCHOR =
            SynchedEntityData.defineId(WardenDragonEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Integer> VFX_EVENT_TYPE =
            SynchedEntityData.defineId(WardenDragonEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> VFX_EVENT_ATTACK =
            SynchedEntityData.defineId(WardenDragonEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> VFX_EVENT_START_TICK =
            SynchedEntityData.defineId(WardenDragonEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Vector3f> VFX_EVENT_ANCHOR =
            SynchedEntityData.defineId(WardenDragonEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Boolean> CORE_VENT_ACTIVE =
            SynchedEntityData.defineId(WardenDragonEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> SONIC_POISE =
            SynchedEntityData.defineId(WardenDragonEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> RESONANCE_SHATTER_TICKS =
            SynchedEntityData.defineId(WardenDragonEntity.class, EntityDataSerializers.INT);
    // One atomic update per cast. Tracking clients also get this value if they missed the trigger.
    private static final EntityDataAccessor<Long> ATTACK_CLOCK =
            SynchedEntityData.defineId(WardenDragonEntity.class, EntityDataSerializers.LONG);
    private static final WardenDragonAttack[] ATTACKS = WardenDragonAttack.values();

    /**
     * The "nothing is landing anywhere" sentinel. Negative-infinity x is not a coordinate a captured
     * target position can ever hold, and testing the value - rather than the reference - survives the
     * client's deserialised copy of the vector, which is what an identity check would miss.
     */
    private static final Vector3f NO_ANCHOR = new Vector3f(Float.NEGATIVE_INFINITY, 0.0F, 0.0F);

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final ServerBossEvent bossEvent = new ServerBossEvent(this.getDisplayName(),
            WardenDragonBossPhase.AWAKENED.barColor(), BossEvent.BossBarOverlay.PROGRESS);

    /**
     * Server-side animation and commitment state. Not synched: the client already derives its own
     * locomotion from movement it can see, and one-shots reach it as triggers, so a second copy of this
     * on the client would be a second source of truth for no gain.
     */
    private final WardenDragonCombat combat = new WardenDragonCombat();
    private final WardenDragonHazardManager hazards = new WardenDragonHazardManager();

    /**
     * The boss's combat controller: which skill comes next, when one may come at all, and the armed
     * second half of a two-clip skill. Owned by the entity rather than the goal so it survives
     * retargeting and goal restarts, exactly like the machine does.
     */
    private final WardenDragonBrain brain = new WardenDragonBrain();

    /** Server-side Sonic Poise and Resonance Shatter tracker, synced via entityData. */
    private final WardenDragonPoise poise = new WardenDragonPoise();

    /** Eight Forge multi-part sub-hitboxes covering the entire sculpted dragon anatomy. */
    private final WardenDragonPart[] subParts;
    private boolean partsInitialized;

    /**
     * The position the current skill captured at cast, or null. A dashing skill steers at it and an
     * anchored volume is measured on it; it is written once per cast and never re-acquired, which is
     * both the performance rule and the counterplay rule - the attack commits to where the target
     * stood.
     */
    @Nullable
    private Vec3 impactAnchor;

    public WardenDragonEntity(EntityType<? extends WardenDragonEntity> type, Level level) {
        super(type, level);
        WardenDragonPartZone[] zones = WardenDragonPartZone.values();
        this.subParts = new WardenDragonPart[zones.length];
        for (int i = 0; i < zones.length; i++) {
            this.subParts[i] = new WardenDragonPart(this, zones[i]);
        }
        this.setId(this.getId());
        // A boss does not wander off to be re-simulated somewhere else. This also matters for the
        // known persistence issue tracked as B3: an entity that never despawns cannot lose its own
        // progression state by despawning.
        this.setPersistenceRequired();
        this.xpReward = 2500;
    }

    /**
     * Combat numbers. Health is authored at the raid-boss value of 10,000, but vanilla's
     * {@code MAX_HEALTH} is a ranged attribute whose ceiling of 1024 is applied when the value is
     * read - the pool a spawned dragon actually carries is the ceiling, which the first live pass
     * of this boss read straight back out of a summoned one. A phase's thresholds are fraction-based
     * by design, so the clamp moves nothing; a longer fight is bought with damage mitigation, never
     * a bigger number here, for the reasons {@code MobRarity}'s doctrine note spells out. Knockback
     * resistance at the standard boss value of 1.0 so the encounter cannot be shoved around, and
     * follow range wide enough to cover an arena rather than a cave corridor. The boss kit adds no
     * attribute changes anywhere: phases escalate through skill availability, cadence relief and
     * approach speed, never through inflated numbers.
     */
    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, com.ember.duality.boss.BossRageFormula.BOSS_MAX_HEALTH)
                .add(Attributes.MOVEMENT_SPEED, 0.23D)
                .add(Attributes.ATTACK_DAMAGE, 38.0D)
                .add(Attributes.ATTACK_KNOCKBACK, 1.5D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D)
                .add(Attributes.ARMOR, com.ember.duality.boss.BossRageFormula.BOSS_ARMOR)
                .add(Attributes.ARMOR_TOUGHNESS, com.ember.duality.boss.BossRageFormula.BOSS_TOUGHNESS)
                .add(Attributes.FOLLOW_RANGE, 110.0D)
                // Twice vanilla gravity for colossal body weight, paired with jump/buoyancy/step overrides.
                .add(ForgeMod.ENTITY_GRAVITY.get(), 0.16D)
                .add(ForgeMod.STEP_HEIGHT_ADDITION.get(), 1.5D);
    }

    /** Colossal immovable apex predator: 100% immune to knockback, explosions, and entity shoving. */
    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void push(double x, double y, double z) {
        // Immovable colossus: ignore all external velocity pushes.
    }

    @Override
    public void push(Entity entity) {
        // Immovable colossus: ignore entity-to-entity shoving.
    }

    @Override
    protected void doPush(Entity entity) {
        // Immovable colossus: never displaced by collision crowds.
    }

    @Override
    public void knockback(double strength, double x, double z) {
        // Immovable colossus: absolute knockback immunity.
    }

    @Override
    protected float getJumpPower() {
        // Clears >1.3 blocks at g=0.16 (vanilla 0.42F stalls below a 1-block ledge at 2x gravity).
        return 0.62F;
    }

    @Override
    protected void jumpInLiquid(TagKey<Fluid> fluidTag) {
        // Matched to 2x gravity so the dragon does not sink permanently in water.
        this.setDeltaMovement(this.getDeltaMovement().add(0.0D, 0.08D, 0.0D));
    }

    @Override
    protected float getStandingEyeHeight(Pose pose, EntityDimensions dimensions) {
        return 3.2F;
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean canBeAffected(MobEffectInstance effect) {
        if (effect.getEffect() == MobEffects.POISON || effect.getEffect() == MobEffects.WITHER) {
            return false;
        }
        if (effect.getEffect() == MobEffects.MOVEMENT_SLOWDOWN && effect.getAmplifier() <= 1) {
            return false;
        }
        return super.canBeAffected(effect);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(HEAVY_STANCE, false);
        this.entityData.define(BOSS_PHASE, PHASE_BASE);
        this.entityData.define(DEVELOPMENT_ANIMATION_LOOP, 0);
        this.entityData.define(TELEGRAPH_ATTACK, 0);
        this.entityData.define(TELEGRAPH_PROGRESS, 0.0F);
        this.entityData.define(TELEGRAPH_ANCHOR, NO_ANCHOR);
        this.entityData.define(VFX_EVENT_TYPE, VFX_NONE);
        this.entityData.define(VFX_EVENT_ATTACK, 0);
        this.entityData.define(VFX_EVENT_START_TICK, 0);
        this.entityData.define(VFX_EVENT_ANCHOR, NO_ANCHOR);
        this.entityData.define(CORE_VENT_ACTIVE, false);
        this.entityData.define(SONIC_POISE, 0.0F);
        this.entityData.define(RESONANCE_SHATTER_TICKS, 0);
        this.entityData.define(ATTACK_CLOCK, 0L);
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
     * {@link WardenDragonAttackGoal} replaces the countdown with {@link WardenDragonCombat} and the
     * decision with {@link WardenDragonBrain}, and keeps the approach. It sits above the two look goals
     * and holds the {@code LOOK} flag, so it aims the dragon itself while a target is live and hands
     * looking back when there is none.
     */
    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new WardenDragonAttackGoal(this));
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 32.0F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false));
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, net.minecraft.world.entity.animal.IronGolem.class, false));
        this.targetSelector.addGoal(4, new NearestAttackableTargetGoal<>(this, com.ember.duality.dawnseraph.DawnSeraphEntity.class, false));
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        AnimationController<WardenDragonEntity> controller =
                new AnimationController<>(this, CONTROLLER_MAIN, 5,
                        this::locomotion) {
                    private WardenDragonAttack triggeredAttack;

                    @Override
                    public boolean tryTriggerAnimation(String key) {
                        if (!super.tryTriggerAnimation(key)) {
                            return false;
                        }
                        triggeredAttack = null;
                        for (WardenDragonAttack attack : ATTACKS) {
                            if (triggerFor(attack).equals(key)) {
                                triggeredAttack = attack;
                                break;
                            }
                        }
                        transitionLength(triggeredAttack == null ? 3 : 2);
                        return true;
                    }

                    @Override
                    protected double adjustTick(double tick) {
                        double local = super.adjustTick(tick);
                        if (triggeredAttack == null || getTriggeredAnimation() == null
                                || getAnimationState() != AnimationController.State.RUNNING) {
                            return local;
                        }
                        long clock = WardenDragonEntity.this.entityData.get(ATTACK_CLOCK);
                        if (AttackClock.id(clock) != triggeredAttack.ordinal() + 1) {
                            return local;
                        }
                        // GeckoLib resets its local time after the crossfade. Recover those ticks
                        // gradually, then keep contact poses on the same clock as server damage.
                        return AttackClock.pose(local, tick, WardenDragonEntity.this.level().getGameTime(), clock);
                    }
                }.triggerableAnim(TRIGGER_HIT, ANIM_HIT)
                        .triggerableAnim(TRIGGER_HIT_HEAVY, ANIM_HIT_HEAVY)
                        .triggerableAnim(TRIGGER_HIT_STAGGER, ANIM_HIT_STAGGER)
                        .triggerableAnim(TRIGGER_TERRITORIAL_ROAR,
                                ANIM_TERRITORIAL_ROAR)
                        .triggerableAnim(TRIGGER_PRIMORDIAL_ROAR,
                                ANIM_PRIMORDIAL_ROAR)
                        .triggerableAnim(TRIGGER_CORE_VENT,
                                ANIM_CORE_VENT)
                        .triggerableAnim(TRIGGER_DEATH, ANIM_DEATH);
        // Every attack's one-shot is generated from the kit: one registration line per attack that
        // exists, and none for an attack that does not. A new kit entry compiles only by being wired
        // here, which is the same exhaustive-by-construction guarantee the trigger mapping gives.
        for (WardenDragonAttack attack : WardenDragonAttack.values()) {
            controller.triggerableAnim(triggerFor(attack),
                    RawAnimation.begin().thenPlay(attack.clipName()));
        }
        if (WardenDragonAnimationPreview.enabled()) {
            for (WardenDragonAnimationPreview.Clip clip
                    : WardenDragonAnimationPreview.clips()) {
                if (!clip.loop()) {
                    controller.triggerableAnim(clip.triggerKey(),
                            clip.animation());
                }
            }
        }
        controllers.add(controller.setCustomInstructionKeyframeHandler(
                this::onMarkerInstruction));
    }

    /**
     * The client's half of a published marker: an audible cue while the clip plays it.
     *
     * <p>The server has already acted on this moment - {@link #tick()} dispatched the same marker from
     * {@link WardenDragonTimings} - so this handler carries no gameplay and only runs on the client,
     * where the clip's {@code timeline} block reaches it as a custom instruction keyframe. Without a
     * handler registered GeckoLib logs {@code Custom Instruction Keyframe found ... but no keyframe
     * handler registered} for every marker of every clip, which is one warning per authored moment.
     *
     * <p>The cues are vanilla Warden sounds at boss volume, and they are the audio half of every
     * marker in every clip. The visual half, and the few sounds that are not marker cues - the
     * transition roar, the ultimate's layered boom - live in {@link WardenDragonPresentation} on the
     * server, which is deliberately built never to repeat one of these.
     * {@code RECOVERY} and {@code END} are state boundaries, not audible beats, and stagger
     * clips' own {@code IMPACT} - the moment the hit lands on the dragon - legitimately reads as one.
     */
    private void onMarkerInstruction(CustomInstructionKeyframeEvent<WardenDragonEntity> event) {
        // Attack telegraph, impact and phase sounds are broadcast authoritatively by
        // WardenDragonPresentation using ModSounds.WD_* so every cue plays exactly once.
    }

    /**
     * Locomotion selection, run on the client every frame. A triggered one-shot takes the controller
     * over while it plays, so this only decides what the dragon does when nothing has been pushed to it.
     */
    private PlayState locomotion(AnimationState<WardenDragonEntity> state) {
        state.getController().transitionLength(5);
        WardenDragonEntity dragon = state.getAnimatable();
        if (WardenDragonAnimationPreview.enabled()) {
            WardenDragonAnimationPreview.Clip preview =
                    WardenDragonAnimationPreview.loop(
                            dragon.entityData.get(DEVELOPMENT_ANIMATION_LOOP));
            if (preview != null) {
                return state.setAndContinue(preview.animation());
            }
        }

        double dx = dragon.getX() - dragon.xo;
        double dz = dragon.getZ() - dragon.zo;
        double horizSpeedSq = Math.max(dx * dx + dz * dz,
                dragon.getDeltaMovement().horizontalDistanceSqr());
        if (state.isMoving() || horizSpeedSq > 0.0004) {
            if (horizSpeedSq > RUN_SPEED_SQR) {
                return state.setAndContinue(ANIM_RUN);
            }
            return state.setAndContinue(dragon.isHeavyStance() ? ANIM_HEAVY_WALK : ANIM_WALK);
        }

        // Standing still but rotating. Single yaw authority: read yBodyRotO/yBodyRot.
        float yawDelta = Mth.degreesDifference(dragon.yBodyRotO, dragon.yBodyRot);
        if (Math.abs(yawDelta) > TURN_YAW_THRESHOLD) {
            return state.setAndContinue(yawDelta < 0.0F ? ANIM_TURN_LEFT : ANIM_TURN_RIGHT);
        }

        return state.setAndContinue(dragon.entityData.get(BOSS_PHASE) >= PHASE_ENRAGED
                ? ANIM_ENRAGED_READY : ANIM_IDLE);
    }

    @Override
    public void setCustomName(@Nullable Component name) {
        super.setCustomName(name);
        this.bossEvent.setName(this.getDisplayName());
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        this.bossEvent.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        this.bossEvent.removePlayer(player);
    }

    public void playDevelopmentAnimation(
            WardenDragonAnimationPreview.Clip clip) {
        if (!WardenDragonAnimationPreview.enabled()) {
            throw new IllegalStateException(
                    "Warden Dragon animation preview is disabled");
        }
        java.util.Objects.requireNonNull(clip, "clip");
        WardenDragonAnimationPreview.Clip registered =
                WardenDragonAnimationPreview.clip(clip.name());
        if (registered != clip) {
            throw new IllegalArgumentException(
                    "Clip is not registered for Warden Dragon preview");
        }
        if (clip.loop()) {
            this.entityData.set(DEVELOPMENT_ANIMATION_LOOP,
                    clip.loopState());
        } else {
            this.entityData.set(DEVELOPMENT_ANIMATION_LOOP, 0);
            this.triggerAnim(CONTROLLER_MAIN, clip.triggerKey());
        }
    }

    public void clearDevelopmentAnimation() {
        if (!WardenDragonAnimationPreview.enabled()) {
            throw new IllegalStateException(
                    "Warden Dragon animation preview is disabled");
        }
        this.entityData.set(DEVELOPMENT_ANIMATION_LOOP, 0);
        this.getAnimatableInstanceCache().getManagerForId(this.getId())
                .stopTriggeredAnimation(CONTROLLER_MAIN);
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
     * The sustained pulse reads the same pre-tick position, so a pulse and a marker on the same tick
     * are two effects of one authored position. After the machine advances: the follow-up of a
     * two-clip skill is consumed the same tick its wind-up released - there is no idle tick between
     * the rise and the dive - and the dash window is then evaluated against whatever clip is running
     * now, which may be the follow-up that just began.
     *
     * <p>Two guards decide whether a marker can hurt anything, and both are needed.
     * {@link WardenDragonAttack#byClip} is null for every clip that is not a kit attack, which is what
     * stops {@code WD_HIT_LIGHT}'s own {@code IMPACT} marker - the moment the stagger reads as landing -
     * from dealing the dragon's melee damage to bystanders. {@link WardenDragonState#isAttacking()} is
     * what stops a phase transition that happens to play an attack clip - the final phase plays
     * {@code WD_CORE_VENT} - from doing the same.
     */
    @Override
    public void tick() {
        super.tick();
        this.updatePartPositions();
        if (this.level().isClientSide) {
            return;
        }
        this.bossEvent.setProgress(this.getMaxHealth() <= 0.0F
                ? 0.0F : this.getHealth() / this.getMaxHealth());
        this.poise.tick();
        this.syncPoiseData();
        this.advanceBossPhase();
        this.combat.setMoving(this.getDeltaMovement().horizontalDistanceSqr() > MOVING_SPEED_SQR);

        WardenDragonAttack attack = this.combat.state().isAttacking()
                ? WardenDragonAttack.byClip(this.combat.clipName())
                : null;
        if (attack == null) {
            if (this.combat.clipName() == null && this.entityData.get(ATTACK_CLOCK) != 0L) {
                this.entityData.set(ATTACK_CLOCK, 0L);
            }
        } else if (this.combat.elapsed() == 0) {
            this.entityData.set(ATTACK_CLOCK, AttackClock.pack(attack, this.level().getGameTime()));
        }
        this.entityData.set(CORE_VENT_ACTIVE, this.isCoreVentWindowOpen());
        this.publishTelegraph(attack);
        this.tickWorldBreakImplosion(attack);
        this.tickSustainedAttack(attack);
        for (WardenDragonMarker marker : this.combat.tick()) {
            if (attack != null) {
                WardenDragonImpact.apply(this, attack, marker);
                WardenDragonPresentation.onMarker(this, attack, marker);
                if (marker == WardenDragonMarker.IMPACT) {
                    this.hazards.onImpactMarker(this, attack);
                    this.publishVfxEvent(VFX_ATTACK_IMPACT, attack);
                } else if (marker == WardenDragonMarker.SECONDARY_IMPACT) {
                    this.publishVfxEvent(VFX_ATTACK_SECONDARY, attack);
                }
            }
        }
        this.hazards.tick(this);
        this.consumePendingFollowUp();
        this.tickDashMovement(this.combat.state().isAttacking()
                ? WardenDragonAttack.byClip(this.combat.clipName())
                : null);
    }

    @Override
    public void setId(int id) {
        super.setId(id);
        if (this.subParts != null) {
            for (int i = 0; i < this.subParts.length; i++) {
                this.subParts[i].setId(id + i + 1);
            }
        }
    }

    @Override
    public boolean isMultipartEntity() {
        return true;
    }

    @Override
    public PartEntity<?>[] getParts() {
        return this.subParts;
    }

    /** Inflated culling bounds covering the full 15.4m length and 13.8m wingspan. */
    @Override
    public AABB getBoundingBoxForCulling() {
        return this.getBoundingBox().inflate(9.0D, 4.0D, 9.0D);
    }

    /**
     * Synchronizes all 8 anatomical {@link WardenDragonPart} sub-hitboxes from {@code yBodyRot}
     * on both client and server so F3+B overlays, client raycasts, and server damage align 1:1.
     */
    private void updatePartPositions() {
        if (this.subParts == null) {
            return;
        }
        double baseX = this.getX();
        double baseY = this.getY();
        double baseZ = this.getZ();
        float bodyYaw = this.yBodyRot;
        for (WardenDragonPart part : this.subParts) {
            WardenDragonPartZone zone = part.zone();
            double tx = zone.worldX(baseX, bodyYaw);
            double ty = zone.worldY(baseY);
            double tz = zone.worldZ(baseZ, bodyYaw);
            if (!this.partsInitialized) {
                part.xo = tx;
                part.yo = ty;
                part.zo = tz;
                part.xOld = tx;
                part.yOld = ty;
                part.zOld = tz;
            } else {
                double prevX = part.getX();
                double prevY = part.getY();
                double prevZ = part.getZ();
                part.xo = prevX;
                part.yo = prevY;
                part.zo = prevZ;
                part.xOld = prevX;
                part.yOld = prevY;
                part.zOld = prevZ;
            }
            part.setPos(tx, ty, tz);
        }
        this.partsInitialized = true;
    }

    /**
     * Routes incoming damage from one of the 8 anatomical {@link WardenDragonPart} hitboxes:
     * applies the zone's scale/weakpoint multiplier, delegates through {@link #hurt}, awards
     * zone-scaled Sonic Poise on direct hits, and plays weakpoint or heavy-scale feedback.
     */
    public boolean hurtPart(WardenDragonPart part, DamageSource source, float amount) {
        if (part == null || amount <= 0.0F || !this.isAlive()) {
            return false;
        }
        WardenDragonPartZone zone = part.zone();
        float scaled = amount * zone.damageMultiplier();
        boolean landed = this.hurt(source, scaled);
        if (landed && !this.level().isClientSide && this.isAlive()) {
            if (isDirectCombatDamage(source)) {
                float basePoise = zone.isWeakpoint()
                        ? Mth.clamp(amount * 0.28F, 4.5F, 18.0F)
                        : (zone.isArmored()
                                ? Mth.clamp(amount * 0.07F, 1.0F, 5.0F)
                                : Mth.clamp(amount * 0.14F, 2.5F, 10.0F));
                this.applySonicPoiseDamage(basePoise * zone.poiseMultiplier(), source.getEntity());
            }
            WardenDragonPresentation.onPartHit(this, part);
        }
        return landed;
    }

    /**
     * Gentle cataclysmic gravity implosion during {@code WORLD_BREAK}'s telegraph &amp; charge
     * window, pulling nearby targets inward so players feel the abyssal singularity building
     * before the 45m sky pillar erupts (still escapable by sprinting out).
     */
    private void tickWorldBreakImplosion(@Nullable WardenDragonAttack attack) {
        if (attack != WardenDragonAttack.WORLD_BREAK || !this.combat.state().isAttacking()) {
            return;
        }
        Clip clip = attack.clip();
        int position = this.combat.elapsed();
        if (position < clip.telegraph() || position >= clip.impact() || position % 3 != 0) {
            return;
        }
        double radius = attack.horizontalReach(this.getBbWidth()) * attack.secondaryReachScale();
        for (LivingEntity target : this.level().getEntitiesOfClass(LivingEntity.class,
                this.getBoundingBox().inflate(radius),
                other -> other != this && other.isAlive() && !other.isSpectator()
                        && !other.isAlliedTo(this))) {
            double dx = this.getX() - target.getX();
            double dz = this.getZ() - target.getZ();
            double dist = Math.hypot(dx, dz);
            if (dist < 3.0D || dist > radius) {
                continue;
            }
            double resist = 1.0D - target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
            double pull = 0.11D * resist;
            target.push(dx / dist * pull, 0.02D * resist, dz / dist * pull);
            target.hurtMarked = true;
        }
    }

    /**
     * One pulse of a sustained stream, fired only at authored positions: multiples of the attack's
     * interval inside the impact-to-recovery window the animation drew. The pre-tick position is the
     * position this tick's {@code combat.tick()} is about to process, so a pulse and a marker on the
     * same tick are the same authored moment.
     */
    private void tickSustainedAttack(@Nullable WardenDragonAttack attack) {
        if (attack == null || attack.sustainIntervalTicks() <= 0
                || !this.combat.state().isAttacking()) {
            return;
        }
        Clip clip = attack.clip();
        int position = this.combat.elapsed();
        if (position <= clip.impact() || position >= clip.recovery()
                || (position - clip.impact()) % attack.sustainIntervalTicks() != 0) {
            return;
        }
        WardenDragonImpact.applySustained(this, attack);
        WardenDragonPresentation.onSustainedPulse(this, attack);
    }

    /**
     * Publishes the telegraph window to the clients, from the same pre-tick machine position the
     * sustained pulse reads - so the warning the overlay draws and the damage the impact deals are
     * attributed to the same authored position, and the overlay disappears on exactly the tick the
     * damage lands.
     *
     * <p>The window is the clip's own: it opens at the {@code TELEGRAPH} marker, or at the first tick
     * for a wind-up with no markers, and closes at {@code IMPACT}, or at the clip's length for a clip
     * with no impact. The two guards damage dispatch uses are inherited from the caller's own
     * resolution - a stagger's or a transition's clip never resolves to a kit attack, so neither can
     * publish a warning.
     */
    private void publishTelegraph(@Nullable WardenDragonAttack attack) {
        WardenDragonAttack telegraphing =
                attack != null && this.isTelegraphWindowOpen(attack) ? attack : null;
        this.entityData.set(TELEGRAPH_ATTACK,
                telegraphing == null ? 0 : telegraphing.ordinal() + 1);
        this.entityData.set(TELEGRAPH_PROGRESS,
                telegraphing == null ? 0.0F : this.telegraphWindowProgress(telegraphing));
        if (telegraphing == null
                || !(telegraphing.isAnchoredVolume() || telegraphing.followUpClip() != null
                || telegraphing == WardenDragonAttack.DIVE_IMPACT)) {
            this.entityData.set(TELEGRAPH_ANCHOR, NO_ANCHOR);
            return;
        }
        Vec3 anchor = this.impactAnchor;
        this.entityData.set(TELEGRAPH_ANCHOR, anchor == null ? NO_ANCHOR
                : new Vector3f((float) anchor.x, (float) anchor.y, (float) anchor.z));
    }

    private float telegraphWindowProgress(WardenDragonAttack attack) {
        Clip clip = attack.clip();
        int open = clip.hasTelegraph() ? clip.telegraph() : 0;
        int close = clip.hasImpact() ? clip.impact() : clip.lengthTicks();
        int span = Math.max(1, close - open);
        return Mth.clamp((this.combat.elapsed() - open) / (float) span, 0.0F, 1.0F);
    }

    static final class AttackClock {
        private AttackClock() {}

        static long pack(WardenDragonAttack attack, long start) {
            return (start << 8) | (attack.ordinal() + 1L);
        }

        static int id(long clock) {
            return (int) (clock & 255L);
        }

        static double pose(double local, double tick, long now, long clock) {
            double elapsed = Math.max(0L, now - (clock >>> 8)) + tick - Math.floor(tick);
            double t = Math.min(1.0, local / 4.0);
            return local + (elapsed - local) * t * t * (3.0 - 2.0 * t);
        }
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (ATTACK_CLOCK.equals(key) && this.level().isClientSide) {
            long clock = this.entityData.get(ATTACK_CLOCK);
            int id = AttackClock.id(clock);
            long age = this.level().getGameTime() - (clock >>> 8);
            // A late tracker has no GeckoLib trigger packet for a cast already in flight.
            if (id > 0 && id <= ATTACKS.length && age > 2 && age < ATTACKS[id - 1].clip().lengthTicks()) {
                this.getAnimatableInstanceCache().getManagerForId(this.getId())
                        .tryTriggerAnimation(CONTROLLER_MAIN, triggerFor(ATTACKS[id - 1]));
            }
        }
    }

    private void publishVfxEvent(int type, @Nullable WardenDragonAttack attack) {
        this.entityData.set(VFX_EVENT_TYPE, type);
        this.entityData.set(VFX_EVENT_ATTACK, attack == null ? 0 : attack.ordinal() + 1);
        // Preserve the wire format. Integer subtraction wraps safely for these sub-50 tick effects.
        this.entityData.set(VFX_EVENT_START_TICK, (int) this.level().getGameTime());
        if (attack != null && (attack.isAnchoredVolume() || attack == WardenDragonAttack.DIVE_IMPACT)
                && this.impactAnchor != null) {
            this.entityData.set(VFX_EVENT_ANCHOR, new Vector3f(
                    (float) this.impactAnchor.x,
                    (float) this.impactAnchor.y,
                    (float) this.impactAnchor.z));
        } else {
            this.entityData.set(VFX_EVENT_ANCHOR, NO_ANCHOR);
        }
    }

    /** Whether the machine's pre-tick position sits inside the attack's authored warning window. */
    private boolean isTelegraphWindowOpen(WardenDragonAttack attack) {
        Clip clip = attack.clip();
        int open = clip.hasTelegraph() ? clip.telegraph() : 0;
        int close = clip.hasImpact() ? clip.impact() : clip.lengthTicks();
        int position = this.combat.elapsed();
        return position >= open && position < close;
    }

    /**
     * Starts the armed second half of a two-clip skill the same tick its wind-up released. The
     * wind-up's release is the only moment this runs: while the clip is still playing the state is not
     * locomotion, and once a phase transition, a stagger that replaced the wind-up, or death has cut
     * the sequence the brain's armed follow-up has been cleared by the same event.
     */
    private void consumePendingFollowUp() {
        String pending = this.brain.pendingFollowUpClip();
        if (pending == null || !this.combat.state().isLocomotion()) {
            return;
        }
        this.brain.clearPendingFollowUp();
        WardenDragonAttack followUp = WardenDragonAttack.byClip(pending);
        if (followUp != null) {
            this.startAttack(followUp);
        }
    }

    /**
     * The dash: constant velocity toward the captured position, applied only inside the attack's
     * charge-to-impact window.
     *
     * <p>Constant velocity rather than an impulse, because an impulse decays in under two blocks of
     * ground friction and a charge that does not close distance is a clip of a dragon waving. The
     * velocity is set, not added, so the window is a straight line at the attack's own speed and not
     * an accelerating slide. The window is the markers' own - from {@code CHARGE} to {@code IMPACT} -
     * and the position read is the post-tick one, which is the position whose <em>travel</em> happens
     * next tick, so the movement lands on exactly the ticks the authored window names.
     *
     * <p>Arrival stops the push: inside a quarter block of the anchor there is nothing left to close,
     * and the impact volume is anchored on the body by then. A missing anchor - only possible for an
     * attack started outside the goal's path - simply means no dash, never a crash.
     */
    private void tickDashMovement(@Nullable WardenDragonAttack attack) {
        if (attack == null || attack.dashSpeed() <= 0.0) {
            return;
        }
        Clip clip = attack.clip();
        if (!clip.hasCharge() || !this.combat.state().isAttacking()) {
            return;
        }
        int position = this.combat.elapsed();
        if (position < clip.charge() || position >= clip.impact()) {
            return;
        }
        Vec3 anchor = this.impactAnchor;
        if (anchor == null) {
            return;
        }
        double dx = anchor.x - this.getX();
        double dz = anchor.z - this.getZ();
        if (dx * dx + dz * dz < 0.25) {
            return;
        }
        double length = Math.sqrt(dx * dx + dz * dz);
        double speed;
        if (attack == WardenDragonAttack.DIVE_IMPACT) {
            int remainingDashTicks = Math.max(1, clip.impact() - position);
            speed = Math.min(length, Mth.clamp(length / remainingDashTicks, 0.8D, 2.2D));
        } else {
            speed = attack.dashSpeed();
        }
        // Preserve vertical velocity so stepping off ledges obeys 2x gravity instead of hovering flat.
        this.setDeltaMovement(dx / length * speed, this.getDeltaMovement().y,
                dz / length * speed);
    }

    /**
     * Advances the encounter phase when health crosses a threshold, at most one rung per crossing.
     *
     * <p>Checked highest threshold first, so a single hit that skips a rung lands on the highest phase
     * it satisfies and the skipped transitions simply never play - the same rule the two-phase ladder
     * already had, kept rather than silently changed. Every rung is one clip, one synched id, one bar
     * colour and one presentation burst, fired only inside a successful
     * {@link WardenDragonCombat#beginPhaseTransition}, which the machine guarantees happens at most
     * once per level: while a transition runs it refuses every other begin, and the boss-phase id has
     * already moved past the threshold by the time the next check runs.
     *
     * <p>The transition clears the armed follow-up and the captured anchor. A dive interrupted by its
     * own enrage must not fire its impact half after the moment that just overtook it.
     */
    private void advanceBossPhase() {
        if (!this.isAlive() || this.getMaxHealth() <= 0.0F) {
            return;
        }
        float healthFraction = this.getHealth() / this.getMaxHealth();
        int bossPhase = this.entityData.get(BOSS_PHASE);
        if (bossPhase < PHASE_FINAL
                && healthFraction <= FINAL_PHASE_HEALTH_FRACTION) {
            this.setHeavyStance(true);
            if (this.combat.beginPhaseTransition(CLIP_CORE_VENT)) {
                this.enterBossPhase(PHASE_FINAL, WardenDragonBossPhase.ENRAGED,
                        TRIGGER_CORE_VENT);
            }
        } else if (bossPhase < PHASE_ENRAGED
                && healthFraction <= ENRAGED_PHASE_HEALTH_FRACTION) {
            this.setHeavyStance(true);
            if (this.combat.beginPhaseTransition(CLIP_PRIMORDIAL_ROAR)) {
                this.enterBossPhase(PHASE_ENRAGED, WardenDragonBossPhase.WARDENS_FURY,
                        TRIGGER_PRIMORDIAL_ROAR);
            }
        } else if (bossPhase < PHASE_HEAVY
                && healthFraction <= HEAVY_PHASE_HEALTH_FRACTION) {
            this.setHeavyStance(true);
            if (this.combat.beginPhaseTransition(CLIP_TERRITORIAL_ROAR)) {
                this.enterBossPhase(PHASE_HEAVY, WardenDragonBossPhase.WRATH,
                        TRIGGER_TERRITORIAL_ROAR);
            }
        }
    }

    /** Everything every phase rung does once the machine has accepted its transition. */
    private void enterBossPhase(int syncId, WardenDragonBossPhase phase, String triggerKey) {
        this.brain.clearPendingFollowUp();
        this.clearImpactAnchor();
        this.entityData.set(BOSS_PHASE, syncId);
        this.bossEvent.setColor(phase.barColor());
        // Radial roar pushback so players cannot hug the dragon risk-free during phase transitions.
        if (!this.level().isClientSide) {
            for (LivingEntity e : this.level().getEntitiesOfClass(LivingEntity.class,
                    this.getBoundingBox().inflate(9.0D),
                    other -> other != this && other.isAlive() && !other.isSpectator() && !other.isAlliedTo(this))) {
                double dx = e.getX() - this.getX();
                double dz = e.getZ() - this.getZ();
                double len = Math.max(0.01D, Math.hypot(dx, dz));
                double resist = 1.0D - e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
                e.push(dx / len * 1.1D * resist, 0.35D * resist, dz / len * 1.1D * resist);
                e.hurtMarked = true;
            }
        }
        this.publishVfxEvent(VFX_PHASE_TRANSITION, null);
        WardenDragonPresentation.onPhaseTransition(this, phase);
        WardenDragonBossHandler.syncPhaseTransition(this, phase);
        this.triggerAnim(CONTROLLER_MAIN, triggerKey);
        this.refreshAscendedBossBar();
    }

    /** The encounter phase as the kit's own enum, which is what the brain and the goal read. */
    public WardenDragonBossPhase currentBossPhase() {
        return WardenDragonBossPhase.bySyncId(this.entityData.get(BOSS_PHASE));
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt(TAG_BOSS_PHASE, this.entityData.get(BOSS_PHASE));
        tag.putInt(TAG_COMBAT_AGE, this.combat.age());
        tag.putBoolean(TAG_COMBAT_DEAD, this.combat.state().isTerminal() || !this.isAlive());
        CompoundTag cooldowns = new CompoundTag();
        for (Map.Entry<String, Integer> entry : this.combat.snapshotReadyAt().entrySet()) {
            cooldowns.putInt(entry.getKey(), entry.getValue());
        }
        tag.put(TAG_COOLDOWNS, cooldowns);
        WardenDragonAttack last = this.brain.lastUsed();
        if (last != null) {
            tag.putString(TAG_BRAIN_LAST, last.name());
        }
        ListTag recentList = new ListTag();
        for (WardenDragonAttack recent : this.brain.snapshotRecent()) {
            recentList.add(StringTag.valueOf(recent.name()));
        }
        tag.put(TAG_BRAIN_RECENT, recentList);
        tag.putInt(TAG_BRAIN_NEXT_DECISION, this.brain.nextDecisionAge());
        tag.putFloat(TAG_SONIC_POISE, this.poise.poise());
        tag.putInt(TAG_RESONANCE_SHATTER_TICKS, this.poise.shatterTicks());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        int bossPhase = Mth.clamp(tag.getInt(TAG_BOSS_PHASE),
                PHASE_BASE, PHASE_FINAL);
        this.entityData.set(BOSS_PHASE, bossPhase);
        this.setHeavyStance(bossPhase >= PHASE_HEAVY);
        this.bossEvent.setName(this.getDisplayName());
        this.bossEvent.setColor(WardenDragonBossPhase.bySyncId(bossPhase).barColor());
        this.refreshAscendedBossBar();

        int savedAge = tag.getInt(TAG_COMBAT_AGE);
        boolean savedDead = tag.getBoolean(TAG_COMBAT_DEAD) || this.getHealth() <= 0.0F;
        Map<String, Integer> cooldowns = new HashMap<>();
        if (tag.contains(TAG_COOLDOWNS, Tag.TAG_COMPOUND)) {
            CompoundTag cooldownTag = tag.getCompound(TAG_COOLDOWNS);
            for (String key : cooldownTag.getAllKeys()) {
                cooldowns.put(key, cooldownTag.getInt(key));
            }
        }
        this.combat.restoreState(savedAge, cooldowns, savedDead);

        WardenDragonAttack last = parseAttackName(tag.getString(TAG_BRAIN_LAST));
        List<WardenDragonAttack> recent = new ArrayList<>();
        if (tag.contains(TAG_BRAIN_RECENT, Tag.TAG_LIST)) {
            ListTag recentList = tag.getList(TAG_BRAIN_RECENT, Tag.TAG_STRING);
            for (int i = 0; i < recentList.size(); i++) {
                WardenDragonAttack parsed = parseAttackName(recentList.getString(i));
                if (parsed != null) {
                    recent.add(parsed);
                }
            }
        }
        this.brain.restore(last, recent, tag.getInt(TAG_BRAIN_NEXT_DECISION));
        this.poise.restore(tag.getFloat(TAG_SONIC_POISE), tag.getInt(TAG_RESONANCE_SHATTER_TICKS));

        if (savedDead) {
            this.poise.reset();
            this.bossEvent.setProgress(0.0F);
            this.bossEvent.removeAllPlayers();
            this.entityData.set(TELEGRAPH_ATTACK, 0);
            this.entityData.set(TELEGRAPH_PROGRESS, 0.0F);
            this.entityData.set(TELEGRAPH_ANCHOR, NO_ANCHOR);
        }
        this.syncPoiseData();
    }

    @Nullable
    private static WardenDragonAttack parseAttackName(String name) {
        if (name == null || name.isEmpty()) {
            return null;
        }
        try {
            return WardenDragonAttack.valueOf(name);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    /**
     * Scales incoming damage, then plays the stagger the surviving amount earned, subject to the machine's
     * commitment rules.
     *
     * <p>TWO WINDOWS DECIDE THE AMOUNT. While the core vent is open the dragon takes
     * {@link #CORE_VENT_VULNERABILITY} times the damage - the vent's own price, the decision the skill
     * offers. Every other tick it takes {@link #DAMAGE_TAKEN_MULTIPLIER} of it: the mitigation the health
     * clamp always assumed and never had, so the four authored phases are a fight a Godlike boss actually
     * reaches rather than a health bar endgame gear deletes in one burst. The two never both apply - the
     * vent trades mitigation away for vulnerability - so punishing the vent is worth about three ordinary
     * hits, which is the whole point of running into it.
     *
     * <p>THE LIGHT/HEAVY SPLIT. A hit that lands at least {@link #HEAVY_STAGGER_DAMAGE_FRACTION} of the
     * dragon's max health plays {@code WD_HIT_HEAVY} rather than {@code WD_HIT_LIGHT} - the heavier flinch,
     * with the longer punish window its own markers draw. The threshold is high enough that only a charged
     * blow or a real skill reaches it, so the heavy stagger reads as the answer to an enormous hit, not the
     * routine reaction. A heavy hit that the machine refuses (mid-commitment, or cooling) does not fall back
     * to a light one: the same hit cannot be both, and forcing the light clip would be the stagger the
     * heavy path just declined. Neither clip carries a CHARGE, so each is committed from its first tick and
     * absorbs further hits until its own RECOVERY - the anti-spam the fight has always relied on.
     *
     * <p>THE DISARM. Whichever stagger plays replaced whatever the machine was doing, and when that was a
     * wind-up still short of CHARGE its armed follow-up and captured anchor just outlived their sequence.
     * Both branches drop them, the same disarm {@code enterBossPhase} and {@code die} perform, because a
     * replaced clip is one more thing that ends a sequence early.
     */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!this.level().isClientSide) {
            float rageIn = com.ember.duality.boss.BossRageFormula.wardenIncomingMultiplier(
                    this.getHealth(),
                    this.getMaxHealth(),
                    this.combat.state() == WardenDragonState.PHASE_TRANSITION,
                    this.isCoreVentWindowOpen(),
                    this.isResonanceShattered());
            amount *= rageIn;
            if (com.ember.duality.boss.ascension.AscensionBossHandler.isAscended(this)) {
                amount *= com.ember.duality.boss.ascension.AscensionMath.INCOMING_DAMAGE_MULT;
            }
        }
        float healthBefore = this.getHealth();
        boolean landed = super.hurt(source, amount);
        if (!landed || this.level().isClientSide || !this.isAlive()) {
            return landed;
        }
        if (!isDirectCombatDamage(source)) {
            return landed;
        }
        float dealt = Math.max(0.0F, healthBefore - this.getHealth());
        boolean heavy = dealt >= this.getMaxHealth() * HEAVY_STAGGER_DAMAGE_FRACTION;
        boolean light = !heavy && dealt >= this.getMaxHealth() * LIGHT_STAGGER_DAMAGE_FRACTION;
        if (!heavy && !light) {
            return landed;
        }
        boolean staggered = heavy
                ? this.combat.beginHitReaction(CLIP_HIT_HEAVY)
                : this.combat.beginHitReaction(CLIP_HIT_LIGHT);
        if (staggered) {
            this.brain.clearPendingFollowUp();
            this.clearImpactAnchor();
            if (heavy) {
                this.triggerAnim(CONTROLLER_MAIN, TRIGGER_HIT_HEAVY);
            } else {
                this.triggerAnim(CONTROLLER_MAIN, TRIGGER_HIT);
            }
        }
        return landed;
    }

    /** Direct combat hits may stagger; environmental DoTs and falls never interrupt the boss. */
    private static boolean isDirectCombatDamage(DamageSource source) {
        if (source.is(DamageTypeTags.IS_FIRE)
                || source.is(DamageTypeTags.IS_DROWNING)
                || source.is(DamageTypeTags.IS_FALL)
                || source.is(DamageTypes.CACTUS)
                || source.is(DamageTypes.WITHER)
                || source.is(DamageTypes.STARVE)
                || source.is(DamageTypes.SWEET_BERRY_BUSH)) {
            return false;
        }
        return !(source.is(DamageTypes.MAGIC) && source.getEntity() == null);
    }

    /**
     * Whether the core vent's aura-and-vulnerability window is open: the dragon is attacking the vent
     * clip and the machine's position is inside the impact-to-recovery window the pulse arithmetic
     * uses. One window, two meanings - the aura that pushes melee out and the price for staying in.
     */
    private boolean isCoreVentWindowOpen() {
        if (!this.combat.state().isAttacking()
                || !WardenDragonAttack.CORE_VENT.clipName().equals(this.combat.clipName())) {
            return false;
        }
        Clip clip = WardenDragonAttack.CORE_VENT.clip();
        int position = this.combat.elapsed();
        return position > clip.impact() && position < clip.recovery();
    }

    /**
     * Enters the terminal state and pushes the death clip before the entity starts dying, so the trigger
     * reaches tracking clients while there is still an entity for them to play it on.
     *
     * <p>Death also disarms the kit completely: the machine is terminal so nothing may begin, the
     * brain's armed follow-up is cleared, and the captured anchor is dropped. There is no post-death
     * attack path anywhere - the marker dispatch in {@link #tick()} stops with
     * {@code isAttacking()}, and {@code tickDeath} only counts the authored clip out and removes.
     */
    @Override
    public void die(DamageSource cause) {
        if (!this.level().isClientSide && this.combat.die()) {
            this.poise.reset();
            this.syncPoiseData();
            this.bossEvent.setProgress(0.0F);
            this.bossEvent.removeAllPlayers();
            this.brain.clearPendingFollowUp();
            this.clearImpactAnchor();
            if (this.level() instanceof net.minecraft.server.level.ServerLevel sl) {
                for (SculkSonicResonatorEntity r : sl.getEntitiesOfClass(SculkSonicResonatorEntity.class,
                        this.getBoundingBox().inflate(64.0), e -> this.getUUID().equals(e.getOwnerUuid()))) {
                    r.discard();
                }
                for (GlacialSculkCrystalEntity c : sl.getEntitiesOfClass(GlacialSculkCrystalEntity.class,
                        this.getBoundingBox().inflate(64.0), e -> this.getUUID().equals(e.getOwnerUuid()))) {
                    c.discard();
                }
            }
            this.publishVfxEvent(VFX_DEATH, null);
            WardenDragonPresentation.onDeath(this);
            this.triggerAnim(CONTROLLER_MAIN, TRIGGER_DEATH);
        }
        super.die(cause);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return ModSounds.WD_ROAR_PHASE.get();
    }

    @Override
    public int getAmbientSoundInterval() {
        return 280;
    }

    @Override
    public void playAmbientSound() {
        SoundEvent sound = this.getAmbientSound();
        if (sound != null) {
            this.playSound(sound, 1.8F, 0.55F + this.random.nextFloat() * 0.1F);
        }
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.WD_HURT.get();
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        this.playSound(ModSounds.WD_STEP_HEAVY.get(), 1.8F, 0.8F + this.random.nextFloat() * 0.15F);
    }

    /** Custom death sound owned solely by the entity; presentation never repeats it. */
    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.WD_DEATH.get();
    }

    /** Boss volume, matching the marker cues. Scales the sounds the entity itself owns. */
    @Override
    protected float getSoundVolume() {
        return 5.0F;
    }

    /** Keeps the corpse present through the complete authored heavy-hit death substitute. */
    @Override
    protected void tickDeath() {
        ++this.deathTime;
        int deathClipTicks = WardenDragonTimings.of(CLIP_DEATH).lengthTicks();
        if (this.deathTime >= deathClipTicks && !this.level().isClientSide
                && !this.isRemoved()) {
            this.level().broadcastEntityEvent(this, (byte) 60);
            this.remove(Entity.RemovalReason.KILLED);
        }
    }

    /**
     * Starts one of the kit's attacks: the state machine first, and the client's copy of the clip only
     * if the machine accepted it.
     *
     * <p>That order is what keeps the animation honest. The machine refuses an attack that is cooling down,
     * that the dragon is committed away from, or that a dead dragon asked for, and returns false; pushing
     * the trigger first would leave clients playing a swing the server is not going to resolve.
     *
     * <p>On success the brain is told, because the brain's cadence, rotation and armed follow-up are all
     * consequences of an attack beginning - and only of that. This is the single path every attack
     * begins through, whether the goal selected it or the follow-up consumer started it.
     *
     * @return true if the attack began
     */
    public boolean startAttack(WardenDragonAttack attack) {
        if (this.level().isClientSide
                || !this.combat.beginAttack(attack.clipName(), attack.cooldownTicks())) {
            return false;
        }
        this.triggerAnim(CONTROLLER_MAIN, triggerFor(attack));
        this.brain.onAttackBegan(attack, this.combat.age(), this.currentBossPhase());
        return true;
    }

    /**
     * Attack to trigger key: the attack's own name, lowercased. The Phase 5 keys already followed this
     * rule - "bite", "claw_l", "ground_pound", "sonic_roar" - so the kit's keys are that convention
     * applied to every attack rather than seventeen constants that must be kept in step by hand. The
     * registrations are generated from the same function, so a listed attack and a registered one
     * cannot drift apart.
     */
    private static String triggerFor(WardenDragonAttack attack) {
        return attack.name().toLowerCase(Locale.ROOT);
    }

    /**
     * The server's animation and commitment state. The brain's decisions and the phase system drive the
     * dragon through this rather than through fields of their own.
     */
    public WardenDragonCombat getCombat() {
        return this.combat;
    }

    /**
     * The boss's combat controller: rotation, chains, crowd answer, cadence, and the armed follow-up of
     * a two-clip skill. Public because the goal reads it every decision tick and the tests drive it
     * directly; it holds no Minecraft types and no per-tick work.
     */
    public WardenDragonBrain combatBrain() {
        return this.brain;
    }

    /** Server-side poise and Resonance Shatter tracker. */
    public WardenDragonPoise poiseTracker() {
        return this.poise;
    }

    // ===== ANTI-ECLIPSE COMBAT MECHANICS (POISE, SHATTER, PARRY INTERRUPT, SONIC BISECT) =====

    /**
     * Applies Sonic Poise damage to the Warden Dragon.
     *
     * <p>When accumulated poise reaches {@code 100.0F}, resets poise to {@code 0}, interrupts any
     * active non-phase-transition attack into {@code WD_HIT_STAGGER} (48 ticks), opens the
     * {@code 90}-tick (4.5s) Resonance Shatter vulnerability window ({@code 0.30F -> 0.65F}),
     * and plays the sculk-crystal shatter VFX & sound.
     *
     * @return {@code true} if this hit triggered a Resonance Shatter break
     */
    public boolean applySonicPoiseDamage(float amount, @Nullable Entity source) {
        if (this.level().isClientSide || !this.isAlive() || amount <= 0.0F) {
            return false;
        }
        boolean broken = this.poise.applyPoiseDamage(amount, this.combat);
        this.syncPoiseData();
        if (broken) {
            this.brain.clearPendingFollowUp();
            this.clearImpactAnchor();
            this.triggerAnim(CONTROLLER_MAIN, TRIGGER_HIT_STAGGER);
            this.publishVfxEvent(VFX_RESONANCE_SHATTER, null);
            WardenDragonPresentation.onResonanceShatter(this);
        }
        return broken;
    }

    /** Returns true while outer sculk armor is cracked by Resonance Shatter (4.5s window). */
    public boolean isResonanceShattered() {
        return this.entityData.get(RESONANCE_SHATTER_TICKS) > 0;
    }

    /** Current synced Sonic Poise value in {@code 0.0F..100.0F}. */
    public float getSonicPoise() {
        return this.entityData.get(SONIC_POISE);
    }

    /** Remaining ticks of Resonance Shatter vulnerability ({@code 0..90}). */
    public int getResonanceShatterTicks() {
        return this.entityData.get(RESONANCE_SHATTER_TICKS);
    }

    /**
     * Interrupts any armed melee/two-clip follow-up on the dragon's combat brain (called when
     * Eclipse Blade's Hua Jin / deflect parries a melee strike).
     */
    public void interruptPendingFollowUp() {
        this.brain.clearPendingFollowUp();
    }

    /**
     * Returns true when the dragon is actively executing {@code WD_SONIC_ROAR} inside its impact
     * bisect window ({@code 36..62} ticks, covering primary impact 42 and secondary impact 56).
     */
    public boolean isSonicRoarImpactWindow() {
        return WardenDragonPoise.isSonicRoarImpactWindow(this.combat);
    }

    /**
     * Handles a successful Eclipse Blade Sonic Bisect deflect against {@code WD_SONIC_ROAR}:
     * applies heavy Sonic Poise (+45F), deals reflected Eclipse counter damage through i-frames,
     * and plays bisect/shatter feedback.
     */
    public void onSonicRoarBisected(LivingEntity defender, float counterDamage) {
        if (this.level().isClientSide || !this.isAlive() || defender == null) {
            return;
        }
        boolean shattered = this.applySonicPoiseDamage(
                WardenDragonPoise.SONIC_ROAR_BISECT_POISE_DAMAGE, defender);
        if (counterDamage > 0.0F) {
            DualityDamageTypes.through(this,
                    this.level().damageSources().indirectMagic(defender, defender), counterDamage);
        }
        if (!shattered) {
            WardenDragonPresentation.onSonicRoarBisected(this, defender);
        }
    }

    /**
     * Handles Eclipse Blade v3.1.0 Sword-Qi Sonic Cleave (Trảm Thanh Ba):
     * Tier 2 interrupts follow-up and deals +20 bonus poise; Tier 3 performs a full Sonic Bisect.
     */
    public void onSonicRoarCleaved(LivingEntity attacker, int qiTier, float counterDamage) {
        if (this.level().isClientSide || !this.isAlive() || attacker == null) {
            return;
        }
        if (qiTier >= 3) {
            this.interruptPendingFollowUp();
            boolean shattered = this.applySonicPoiseDamage(
                    com.ember.duality.eclipse.EclipseMartialState.POISE_TIER3
                            + com.ember.duality.eclipse.EclipseMartialState.SONIC_CLEAVE_TIER3_BONUS_POISE,
                    attacker);
            if (counterDamage > 0.0F) {
                DualityDamageTypes.through(this,
                        this.level().damageSources().indirectMagic(attacker, attacker), counterDamage);
            }
            if (!shattered) {
                WardenDragonPresentation.onSonicRoarBisected(this, attacker);
            }
            return;
        }
        this.interruptPendingFollowUp();
        boolean shattered = this.applySonicPoiseDamage(
                com.ember.duality.eclipse.EclipseMartialState.POISE_TIER2
                        + com.ember.duality.eclipse.EclipseMartialState.SONIC_CLEAVE_TIER2_BONUS_POISE,
                attacker);
        if (counterDamage > 0.0F) {
            DualityDamageTypes.through(this,
                    this.level().damageSources().indirectMagic(attacker, attacker), counterDamage);
        }
        if (!shattered) {
            WardenDragonPresentation.onSonicRoarBisected(this, attacker);
        }
    }

    private void syncPoiseData() {
        this.entityData.set(SONIC_POISE, this.poise.poise());
        this.entityData.set(RESONANCE_SHATTER_TICKS, this.poise.shatterTicks());
    }

    /** Records the target's position for a skill that dashes at or anchors on where the target stood. */
    public void captureImpactAnchor(Vec3 position) {
        this.impactAnchor = java.util.Objects.requireNonNull(position, "position");
    }

    /** The position the current skill captured at cast, or null when nothing is anchored. */
    @Nullable
    public Vec3 impactAnchor() {
        return this.impactAnchor;
    }

    /**
     * The attack whose telegraph window the server says is open, or null. The renderer's overlay reads
     * this and nothing else about the dragon's intentions: a value that does not resolve to an attack -
     * a desync, a constant removed between versions - reads as nothing here rather than throwing in a
     * render loop.
     */
    @Nullable
    public WardenDragonAttack telegraphAttack() {
        int published = this.entityData.get(TELEGRAPH_ATTACK);
        if (published <= 0 || published > WardenDragonAttack.values().length) {
            return null;
        }
        return WardenDragonAttack.values()[published - 1];
    }

    /**
     * Where the telegraphing attack will land, or null. Meaningful only when {@link #telegraphAttack()}
     * is an anchored cast or a two-clip wind-up - the publication rule - and empty for everything else,
     * so a stale anchor from an earlier capture can never reach the overlay.
     */
    public float telegraphProgress() {
        return Mth.clamp(this.entityData.get(TELEGRAPH_PROGRESS), 0.0F, 1.0F);
    }

    public int vfxEventType() {
        return this.entityData.get(VFX_EVENT_TYPE);
    }

    @Nullable
    public WardenDragonAttack vfxEventAttack() {
        int published = this.entityData.get(VFX_EVENT_ATTACK);
        return published > 0 && published <= ATTACKS.length ? ATTACKS[published - 1] : null;
    }

    public int vfxEventStartTick() {
        return this.entityData.get(VFX_EVENT_START_TICK);
    }

    @Nullable
    public Vec3 vfxEventAnchor() {
        Vector3f anchor = this.entityData.get(VFX_EVENT_ANCHOR);
        if (Float.isInfinite(anchor.x) || Float.isNaN(anchor.x)) {
            return null;
        }
        return new Vec3(anchor.x, anchor.y, anchor.z);
    }

    /** True on both client and server while Core Vent's exposed ribcage heart window is active. */
    public boolean isCoreVentActive() {
        return this.entityData.get(CORE_VENT_ACTIVE);
    }

    @Nullable
    public Vec3 telegraphAnchor() {
        Vector3f anchor = this.entityData.get(TELEGRAPH_ANCHOR);
        // The sentinel test is on the value, never the reference: the client's copy arrives as a
        // deserialised instance. Infinity or NaN reads as "nothing is landing anywhere" rather than
        // as a position that would scatter the overlay's geometry off the world.
        if (Float.isInfinite(anchor.x) || Float.isNaN(anchor.x)) {
            return null;
        }
        return new Vec3(anchor.x, anchor.y, anchor.z);
    }

    private void clearImpactAnchor() {
        this.impactAnchor = null;
        this.entityData.set(ATTACK_CLOCK, 0L);
        this.entityData.set(CORE_VENT_ACTIVE, false);
        this.entityData.set(VFX_EVENT_TYPE, VFX_NONE);
        this.entityData.set(TELEGRAPH_ANCHOR, NO_ANCHOR);
        this.entityData.set(TELEGRAPH_ATTACK, 0);
        this.entityData.set(TELEGRAPH_PROGRESS, 0.0F);
    }

    /** Re-applies Ascended bossbar title and crimson tint after spawn or chunk reload. */
    public void refreshAscendedBossBar() {
        if (com.ember.duality.boss.ascension.AscensionBossHandler.isAscended(this)) {
            this.bossEvent.setName(Component.literal(com.ember.duality.boss.ascension.AscensionMath.ASCENDED_WARDEN_DRAGON_NAME)
                    .withStyle(net.minecraft.ChatFormatting.AQUA, net.minecraft.ChatFormatting.BOLD));
            this.bossEvent.setColor(BossEvent.BossBarColor.RED);
        }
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

    /**
     * Suppress vanilla's full-screen Sobel outline pass: {@code GLOWING} routes rendering through
     * {@code OutlineBufferSource}, which bypasses {@code GpuSkinningPipeline} and forces CPU
     * skinning of all 172,019 vertices every frame.
     */
    @Override
    public boolean isCurrentlyGlowing() {
        return false;
    }
}
