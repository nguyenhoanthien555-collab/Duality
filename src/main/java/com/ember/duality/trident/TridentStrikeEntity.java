package com.ember.duality.trident;

import com.ember.duality.registry.ModEntities;
import com.ember.duality.registry.ModSounds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;

/**
 * The thrown Primordial Trident: a {@link ThrownTrident} with the weapon's own body. The flight,
 * the hit, the crits, the knockback, the pickup, the death-drop — all of it is vanilla trident,
 * inherited. What this class adds is exactly three things: the GeckoLib body (the locked Phase 1
 * mesh, the locked Phase 2 animation set, one renderer for all nine Aspects), the Aspect's
 * effects riding the same hurt that carried the vanilla damage, and the weapon's nature — a
 * Primordial Trident is loyal by design, and comes home on its own.
 *
 * <p>NO CHANNELING. Vanilla {@code onHitEntity} summons a real {@code LightningBolt} under a
 * thunderstorm, and a real bolt sets fires, breaks blocks and converts villagers. That block is
 * deliberately absent from the reimplementation below; a Primordial Aspect proc is server damage
 * and server-sent particles, never a lightning entity, whatever enchantment a player anvils on.
 *
 * <p>OWNERSHIP. Every transition is decided server-side in this class's tick; the client renders
 * what the synched state says and plays what the server triggers. This entity <em>is</em> the whole
 * thrown weapon — the real stack left the wielder's hand on release (vanilla removal), and this
 * entity carries it. It flies as a vanilla trident, then homes back and is caught the vanilla way
 * ({@link ThrownTrident#tryPickup} through {@code playerTouch}), returning exactly one stack to the
 * inventory. If the owner is gone, dead, or spectating when the flight ends, it drops a single
 * recoverable item ({@link #endStrike()}); a creative throw keeps the wielder's copy and drops
 * nothing. No path mints a second copy and none loses the one.
 */
public class TridentStrikeEntity extends ThrownTrident implements GeoEntity {

    /** FLYING is the vanilla flight; RETURNING is the loyalty homing that brings the whole weapon back. */
    public enum State { FLYING, RETURNING }

    // ---- hard bounds (see the Phase 3 architecture contract) ----
    /** The Primordial's homing matches a vanilla Loyalty III trident: 0.05 * 3 acceleration. */
    public static final double RETURN_ACCELERATION = 0.05 * 3;
    public static final double RETURN_RISE = 0.015 * 3;
    /** A grounded trident comes home this many ticks after it lands, vanilla loyalty parity. */
    public static final int GROUNDED_RETURN_DELAY_TICKS = 4;

    // GeckoLib trigger verbs — gameplay verbs, not clip names, per the Warden Dragon convention.
    public static final String TRIGGER_DETACH = "detach";
    public static final String TRIGGER_IMPACT = "impact";
    public static final String TRIGGER_RETURN = "return";

    // The one-shot beats of the strike arc. Each RawAnimation names the shipped clip it plays; the
    // trigger verbs above name the server decision. GeckoLib 4.8 silently no-ops a triggerAnim for
    // an unregistered triggerable, so every verb MUST be registered on the controller below — that
    // registration is what the whole-throw suite pins, and its absence is exactly how these beats
    // were lost once before.
    private static final RawAnimation ANIM_DETACH = RawAnimation.begin().thenPlay("DETACH");
    private static final RawAnimation ANIM_IMPACT = RawAnimation.begin().thenPlay("IMPACT");
    private static final RawAnimation ANIM_RETURN = RawAnimation.begin().thenPlay("RETURN");

    // ---- synched data: written only on transitions, read by renderer + client controller ----
    private static final EntityDataAccessor<Byte> STATE =
            SynchedEntityData.defineId(TridentStrikeEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<String> ASPECT_ID =
            SynchedEntityData.defineId(TridentStrikeEntity.class, EntityDataSerializers.STRING);

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    /** A copy of the wielder's stack, kept only for the enchant damage bonus + Aspect id — never given out. */
    private ItemStack tridentStack = ItemStack.EMPTY;
    /** The vanilla-loyalty trigger: an entity hit, or grounded long enough that the flight is over. */
    private boolean flightOver;

    public TridentStrikeEntity(EntityType<? extends TridentStrikeEntity> type, Level level) {
        super(type, level);
    }

    public TridentStrikeEntity(Level level, LivingEntity wielder, ItemStack stack) {
        super(ModEntities.TRIDENT_STRIKE.get(), level);
        this.tridentStack = stack.copy();
        if (stack.getItem() instanceof PrimordialTridentItem trident) {
            this.entityData.set(ASPECT_ID, trident.getAspect().id().toString());
        }
        // The spawn placement and ownership handshake vanilla's own trident constructor performs.
        this.setPos(wielder.getX(), wielder.getEyeY() - 0.1D, wielder.getZ());
        this.setOwner(wielder);
        // Vanilla's (EntityType, LivingEntity, Level) arrow constructor sets pickup ALLOWED for a
        // player owner; this entity uses the (EntityType, Level) super, which does not, so set it
        // here. A creative wielder keeps the original stack and its thrown weapon is CREATIVE_ONLY,
        // so the vanilla catch adds nothing and no copy is minted.
        if (wielder instanceof Player wielderPlayer) {
            this.pickup = wielderPlayer.getAbilities().instabuild
                    ? AbstractArrow.Pickup.CREATIVE_ONLY : AbstractArrow.Pickup.ALLOWED;
        }
    }

    // ------------------------------------------------------------------
    // synched data + accessors
    // ------------------------------------------------------------------

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(STATE, (byte) State.FLYING.ordinal());
        this.entityData.define(ASPECT_ID, TridentAspectRegistry.WATER.id().toString());
    }

    public State getState() {
        return State.values()[this.entityData.get(STATE) & 0xFF];
    }

    private void setState(State state) {
        this.entityData.set(STATE, (byte) state.ordinal());
    }

    public TridentAspect getAspect() {
        return TridentAspectRegistry.get(ResourceLocation.tryParse(this.entityData.get(ASPECT_ID)));
    }

    @Nullable
    private TridentAspectBehavior behavior() {
        TridentAspect aspect = getAspect();
        return aspect != null ? aspect.behavior() : null;
    }

    // ------------------------------------------------------------------
    // the flight: vanilla physics, plus the homecoming
    // ------------------------------------------------------------------

    @Override
    public void tick() {
        if (this.inGroundTime > GROUNDED_RETURN_DELAY_TICKS) {
            this.flightOver = true;
        }

        if (getState() == State.FLYING && this.flightOver && !level().isClientSide) {
            if (ownerCanReceiveReturn()) {
                beginReturn();
            } else {
                // Owner gone, dead, or spectating before the flight ended: no one to catch it, so
                // endStrike() drops the weapon as a single recoverable item and it vanishes.
                endStrike();
                return;
            }
        }

        if (getState() == State.FLYING && !level().isClientSide && getY() < level().getMinBuildHeight() + 2.0D) {
            beginReturn();
        }

        if (getState() == State.RETURNING) {
            Entity owner = getOwner();
            if (!ownerCanReceiveReturn()) {
                endStrike();
                return;
            }
            double loyaltyMult = PrimordialTridentItem.isAwakened(this.tridentStack)
                    ? PrimordialTridentItem.AWAKENED_LOYALTY_SPEED_MULT : 1.0D;
            this.setNoPhysics(true);
            Vec3 toOwner = owner.getEyePosition().subtract(position());
            setPosRaw(getX(), getY() + toOwner.y * (RETURN_RISE * loyaltyMult), getZ());
            if (level().isClientSide) {
                this.yOld = getY();
            }
            setDeltaMovement(getDeltaMovement().scale(0.95D)
                    .add(toOwner.normalize().scale(RETURN_ACCELERATION * loyaltyMult)));
        }

        super.tick();

        // The launch presentation: fired on the first server tick rather than at spawn because a
        // pre-spawn triggerAnim reaches no tracking clients. The DETACH burst — the prongs snapping
        // into flight formation in the Aspect's own colour — rides the same first-tick beat.
        if (!level().isClientSide && this.tickCount == 1) {
            triggerAnim("main", TRIGGER_DETACH);
            if (level() instanceof ServerLevel serverLevel) {
                TridentAspectVfx.emitDetach(serverLevel, getAspect(), getX(), getY(), getZ());
            }
        }

        // The Aspect's flight trail — the ACTIVE state's presentation. Vision-diet budget: a single
        // tinted mote every third tick, enough to read the flight path without fogging the aim
        // behind the strike. Replaces the old single END_ROD idle mote with the per-Aspect colour
        // seam; both flight legs now draw the same calm tail.
        if (!level().isClientSide && this.tickCount % TridentAspectVfx.TRAIL_INTERVAL_TICKS == 0
                && level() instanceof ServerLevel serverLevel) {
            State state = getState();
            if (state == State.FLYING || state == State.RETURNING) {
                TridentAspectVfx.emitTrail(serverLevel, getAspect(), getX(), getY() + 0.1, getZ());
            }
        }
    }

    private void beginReturn() {
        setState(State.RETURNING);
        triggerAnim("main", TRIGGER_RETURN);
        playLocal(ModSounds.TRIDENT_RETURN.get(), 0.8f, 1.2f);
    }

    /**
     * The flight ends with no wielder to catch it — owner gone, dead, or spectating. Drop the weapon
     * as a single recoverable item (exactly as vanilla {@code ThrownTrident} does when its loyalty
     * owner is unreachable) and vanish. Guarded on {@code pickup == ALLOWED}, so a creative throw —
     * whose entity is {@code CREATIVE_ONLY} and whose wielder still holds the original — drops nothing.
     */
    private void endStrike() {
        if (!level().isClientSide && this.pickup == AbstractArrow.Pickup.ALLOWED) {
            spawnAtLocation(getPickupItem(), 0.1F);
        }
        discard();
    }

    private boolean ownerCanReceiveReturn() {
        Entity owner = getOwner();
        if (owner == null || !owner.isAlive()) {
            return false;
        }
        return !(owner instanceof ServerPlayer) || !owner.isSpectator();
    }

    // ------------------------------------------------------------------
    // the hit: vanilla damage, Aspect effects, no lightning ever
    // ------------------------------------------------------------------

    /**
     * Vanilla {@code ThrownTrident.onHitEntity}, reimplemented without the Channeling block — the
     * one part of vanilla behaviour a Primordial Aspect is not allowed to inherit, because it
     * spawns a real LightningBolt. The Aspect's effects ride the same hurt that carried the
     * vanilla damage, exactly once per throw.
     */
    @Override
    protected void onHitEntity(EntityHitResult result) {
        Entity target = result.getEntity();
        boolean awakened = PrimordialTridentItem.isAwakened(this.tridentStack);
        float damage = awakened
                ? PrimordialTridentItem.AWAKENED_THROWN_DAMAGE
                : PrimordialTridentItem.BASE_THROWN_DAMAGE;
        if (target instanceof LivingEntity living) {
            damage += EnchantmentHelper.getDamageBonus(this.tridentStack, living.getMobType());
        }

        Entity ownerEntity = getOwner();
        DamageSource source = damageSources().trident(this, ownerEntity == null ? this : ownerEntity);
        this.flightOver = true;
        SoundEvent sound = SoundEvents.TRIDENT_HIT;
        if (target.hurt(source, damage)) {
            if (target.getType() == EntityType.ENDERMAN) {
                return;
            }
            if (target instanceof LivingEntity living
                    && ownerEntity instanceof LivingEntity ownerLiving) {
                EnchantmentHelper.doPostHurtEffects(living, ownerLiving);
                EnchantmentHelper.doPostDamageEffects(ownerLiving, living);
            }
            if (ownerEntity instanceof ServerPlayer player && target instanceof LivingEntity living) {
                TridentAspect aspect = getAspect();
                TridentAspectBehavior behavior = behavior();
                boolean isFire = aspect != null && TridentAspectRegistry.FIRE.id().equals(aspect.id());
                long now = level().getGameTime();
                int fireStacksBefore = isFire
                        ? com.ember.duality.item.WeaponStacks.stacks(living,
                                FireTridentAspectBehavior.MOLTEN_STACK_KEY, player.getUUID(), now)
                        : 0;
                if (behavior != null) {
                    behavior.onHit(player, living, awakened);
                }
                boolean moltenTriggeredInOnHit = isFire
                        && com.ember.duality.item.WeaponStacks.stacks(living,
                                FireTridentAspectBehavior.MOLTEN_STACK_KEY, player.getUUID(), now) == 0
                        && fireStacksBefore + 1 >= FireTridentAspectBehavior.MOLTEN_HITS;
                if (isFire && !moltenTriggeredInOnHit) {
                    FireTridentAspectBehavior.triggerMoltenImpale(player, living, awakened);
                }
                if (level() instanceof ServerLevel serverLevel && aspect != null) {
                    double hitY = living.getY() + living.getBbHeight() * 0.5;
                    TridentAspectVfx.emitImpact(serverLevel, aspect,
                            living.getX(), hitY, living.getZ());
                    TridentAspectVfx.emitFleshImpactAccent(serverLevel,
                            living.getX(), hitY, living.getZ());
                    // Fire already emitted TridentImpactVfxPacket via triggerMoltenImpale.
                    if (!isFire) {
                        TridentImpactVfxPacket.send(serverLevel, living.getX(), hitY, living.getZ(),
                                aspect.accentColor(), styleFor(aspect), awakened);
                    }
                    playLocal(timbreFor(aspect), 0.72f, awakened ? 1.12f : 1.0f);
                }
            }
        }

        setDeltaMovement(getDeltaMovement().multiply(-0.01D, -0.1D, -0.01D));
        playSound(sound, 1.0F, 1.0F);
        playLocal(ModSounds.TRIDENT_IMPALE.get(), 0.95f, awakened ? 1.12f : 1.0f);
        playLocal(ModSounds.TRIDENT_IMPACT.get(), 0.9f, 1.05f);
        triggerAnim("main", TRIGGER_IMPACT);
    }

    /** A trident on its way home hits nothing — only a FLYING strike can strike. */
    @Nullable
    @Override
    protected EntityHitResult findHitEntity(Vec3 from, Vec3 to) {
        return getState() == State.FLYING ? super.findHitEntity(from, to) : null;
    }

    /**
     * The weapon this entity carries — the wielder's own stack. Read for the enchantment damage bonus
     * in {@link #onHitEntity}, handed back to the wielder by the inherited vanilla catch on return, and
     * dropped by {@link #endStrike()} when there is no wielder to catch it.
     */
    @Override
    protected ItemStack getPickupItem() {
        return this.tridentStack.copy();
    }

    private void playLocal(SoundEvent sound, float volume, float pitch) {
        level().playSound(null, getX(), getY(), getZ(), sound, SoundSource.PLAYERS, volume, pitch);
    }

    /** Maps each Aspect to its dedicated 3D impact silhouette style. */
    public static byte styleFor(TridentAspect aspect) {
        if (aspect == null) return TridentImpactVfxPacket.STYLE_RING;
        return switch (aspect.id().getPath()) {
            case "water" -> TridentImpactVfxPacket.STYLE_WATER;
            case "fire" -> TridentImpactVfxPacket.STYLE_FIRE;
            case "earth" -> TridentImpactVfxPacket.STYLE_EARTH;
            case "lightning" -> TridentImpactVfxPacket.STYLE_LIGHTNING;
            case "ice" -> TridentImpactVfxPacket.STYLE_ICE;
            case "nature" -> TridentImpactVfxPacket.STYLE_NATURE;
            case "light" -> TridentImpactVfxPacket.STYLE_LIGHT;
            case "darkness" -> TridentImpactVfxPacket.STYLE_DARKNESS;
            case "wind" -> TridentImpactVfxPacket.STYLE_WIND;
            default -> TridentImpactVfxPacket.STYLE_RING;
        };
    }

    /** Maps each Aspect to its layered elemental impact timbre sound event. */
    public static SoundEvent timbreFor(TridentAspect aspect) {
        if (aspect == null) return ModSounds.TRIDENT_IMPACT_KINETIC.get();
        return switch (aspect.id().getPath()) {
            case "fire", "darkness" -> ModSounds.TRIDENT_IMPACT_ABYSSAL.get();
            case "lightning", "light", "wind", "nature" -> ModSounds.TRIDENT_IMPACT_ARCANA.get();
            default -> ModSounds.TRIDENT_IMPACT_KINETIC.get();
        };
    }

    // ------------------------------------------------------------------
    // GeckoLib
    // ------------------------------------------------------------------

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 4, this::animationState)
                // Every one-shot beat registered, verb -> clip. Without these the triggerAnim calls
                // in the flight state machine are silent no-ops on GeckoLib 4.8.
                .triggerableAnim(TRIGGER_DETACH, ANIM_DETACH)
                .triggerableAnim(TRIGGER_IMPACT, ANIM_IMPACT)
                .triggerableAnim(TRIGGER_RETURN, ANIM_RETURN));
    }

    /**
     * The client's half. Flight itself carries NO looping clip: like a vanilla trident the weapon
     * flies rigid, tip leading, and its orientation is supplied entirely by the renderer's yaw/pitch
     * ({@code TridentStrikeRenderer#applyRotations}), never by a spin animation. Only the one-shot
     * beats (DETACH, IMPACT, RETURN) animate, and each is triggered by the server at the moment it
     * happens; a registered one-shot plays with priority over this predicate, so returning STOP here
     * never suppresses them.
     */
    protected PlayState animationState(AnimationState<TridentStrikeEntity> state) {
        return PlayState.STOP;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }

    // ------------------------------------------------------------------
    // persistence
    // ------------------------------------------------------------------

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("DualityTrident", 10)) {
            this.tridentStack = ItemStack.of(tag.getCompound("DualityTrident"));
        }
        this.flightOver = tag.getBoolean("FlightOver");
        if (tag.contains("Aspect")) {
            this.entityData.set(ASPECT_ID, tag.getString("Aspect"));
        }
        // Clamp to RETURNING: an entity saved by an older build under the removed REASSEMBLING state
        // (byte 2) collapses to RETURNING here, so it homes and is caught (or dropped) cleanly and
        // getState() never indexes past the two-value State enum.
        this.entityData.set(STATE, (byte) Math.min(State.RETURNING.ordinal(),
                Math.max(State.FLYING.ordinal(), tag.getByte("TridentState"))));
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (!this.tridentStack.isEmpty()) {
            tag.put("DualityTrident", this.tridentStack.save(new CompoundTag()));
        }
        tag.putBoolean("FlightOver", this.flightOver);
        tag.putByte("TridentState", (byte) getState().ordinal());
        tag.putString("Aspect", this.entityData.get(ASPECT_ID));
    }

    // ------------------------------------------------------------------
    // trivia
    // ------------------------------------------------------------------

    @Override
    public boolean isPickable() {
        // Vanilla's default lets a trident be attacked mid-flight; a Primordial Aspect is not a
        // thing you can swat out of the air, and a hit that clips the body should pass through.
        return false;
    }
}
