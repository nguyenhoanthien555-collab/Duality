package com.ember.duality.element;

import com.ember.duality.element.monster.ElementalMonsterState;
import com.ember.duality.element.network.ElementSyncManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.util.INBTSerializable;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Capability for elemental state on monsters.
 *
 * This is the core data structure for Elemental Monster system.
 * All elemental state mutations for monsters flow through this capability.
 *
 * The capability is attached to LivingEntity instances that qualify as Elemental Monsters
 * (determined by MobRarity or custom logic).
 *
 * <p>Server-authoritative. Every mutator below is expected to run on the server; each marks the entity
 * dirty with {@link ElementSyncManager}, which batches and dispatches the client copy on its existing
 * tick flush. Clients never mutate their copy — they only receive
 * {@link com.ember.duality.element.network.ElementalMonsterSnapshotPacket}.
 *
 * <p>This capability stores the monster's <i>declared</i> element, which is the type the monster is and
 * the type its spell must match. It is not a replacement for the affliction system: an element actually
 * <i>inflicted</i> on an entity still goes through {@link ElementManager#applyElement} and lives in
 * {@link ElementStorage} exactly as before.
 */
public class ElementalMonsterCapability implements INBTSerializable<CompoundTag> {

    /**
     * Capability token. Registered in {@code Duality.registerCapabilities} and attached by
     * {@link com.ember.duality.element.monster.ElementalMonsterEvents}.
     */
    public static final Capability<ElementalMonsterCapability> ELEMENTAL_MONSTER =
            CapabilityManager.get(new CapabilityToken<>() {});

    public static final String TAG_ELEMENT = "duality:monster_element";
    public static final String TAG_INTENSITY = "duality:monster_intensity";
    public static final String TAG_DURATION = "duality:monster_duration";
    public static final String TAG_SOURCE = "duality:monster_source";
    public static final String TAG_STATE = "duality:monster_state";
    public static final String TAG_LAST_CAST = "duality:monster_last_cast";
    public static final String TAG_COOLDOWN_MULTIPLIER = "duality:monster_cooldown_mult";
    public static final String TAG_STATE_TICKS = "duality:monster_state_ticks";
    public static final String TAG_SPELLCASTER = "duality:monster_spellcaster";

    /** Default monster cooldown multiplier. Never below 1.0 — see {@link #setCooldownMultiplier(float)}. */
    public static final float DEFAULT_COOLDOWN_MULTIPLIER = 2.5f;

    private ResourceLocation elementId;
    private int intensity = 1;
    private int durationTicks = 0;
    private String source = "";
    private ElementalMonsterState state = ElementalMonsterState.NORMAL;
    private int stateTicks = 0;
    private long lastCastTick = 0;
    private float cooldownMultiplier = DEFAULT_COOLDOWN_MULTIPLIER; // Default monster multiplier
    private boolean spellcaster = false;

    // For public API
    private LivingEntity entity;

    public ElementalMonsterCapability() {
        // Default constructor for serialization
    }

    public ElementalMonsterCapability(LivingEntity entity) {
        this.entity = entity;
    }

    /**
     * Binds the owning entity after construction.
     *
     * <p>Needed because a capability instance is built by its provider before Forge hands the entity
     * over, and without the owner no mutation could mark itself dirty for synchronization.
     */
    public void bindEntity(@Nullable LivingEntity owner) {
        this.entity = owner;
    }

    @Nullable
    public LivingEntity getEntity() {
        return entity;
    }

    @Nullable
    public ResourceLocation getElementId() {
        return elementId;
    }

    public int getIntensity() {
        return intensity;
    }

    /** Remaining ticks of the declared element, or 0 once it has run out. */
    public int getRemainingDuration() {
        return Math.max(0, durationTicks);
    }

    /** Retained alias of {@link #getRemainingDuration()}. */
    public int getDurationTicks() {
        return getRemainingDuration();
    }

    @Nonnull
    public ElementalMonsterState getState() {
        return state;
    }

    /** The state's persisted name, for NBT and network payloads. */
    @Nonnull
    public String getStateName() {
        return state.name();
    }

    /** Remaining ticks before a non-baseline state expires back to {@link ElementalMonsterState#NORMAL}. */
    public int getStateTicks() {
        return Math.max(0, stateTicks);
    }

    public float getCooldownMultiplier() {
        return cooldownMultiplier;
    }

    public boolean isSpellcaster() {
        return spellcaster;
    }

    @Nonnull
    public String getSource() {
        return source == null ? "" : source;
    }

    public long getLastCastTick() {
        return lastCastTick;
    }

    public void setElement(@Nullable ResourceLocation elementId) {
        this.elementId = elementId;
        markDirty();
    }

    public void setIntensity(int intensity) {
        this.intensity = Math.max(1, intensity);
        markDirty();
    }

    public void setDuration(int durationTicks) {
        this.durationTicks = Math.max(0, durationTicks);
        markDirty();
    }

    public void setSource(@Nullable String source) {
        this.source = source == null ? "" : source;
        markDirty();
    }

    public void setSpellcaster(boolean spellcaster) {
        this.spellcaster = spellcaster;
        markDirty();
    }

    public void setLastCastTick(long tick) {
        this.lastCastTick = tick;
    }

    /**
     * Moves to {@code next} when {@link ElementalMonsterState#canTransitionTo} permits it, and reports
     * whether the move happened. An illegal transition is a no-op rather than an exception, so a
     * behaviour that asks for a state it cannot have simply keeps the one it has.
     *
     * @param durationTicks ticks before the state expires back to baseline; ignored for
     *                      {@link ElementalMonsterState#NORMAL}, which never expires
     */
    public boolean setState(@Nullable ElementalMonsterState next, int durationTicks) {
        if (next == null || !state.canTransitionTo(next)) return false;
        this.state = next;
        this.stateTicks = next.isBaseline() ? 0 : Math.max(1, durationTicks);
        markDirty();
        return true;
    }

    /** Sets a state by its persisted name. Unknown names resolve to baseline. */
    public boolean setStateByName(@Nullable String name, int durationTicks) {
        return setState(ElementalMonsterState.fromName(name), durationTicks);
    }

    /**
     * Restores state directly from a persisted or received payload, bypassing the transition table.
     *
     * <p>Loading a save or accepting a server snapshot is not a transition — the value is already the
     * truth, and validating it against whatever the local copy happens to hold would silently discard it.
     */
    public void restoreState(@Nullable ElementalMonsterState restored, int remainingTicks) {
        this.state = restored == null ? ElementalMonsterState.NORMAL : restored;
        this.stateTicks = this.state.isBaseline() ? 0 : Math.max(0, remainingTicks);
    }

    /** Never reduces a cooldown: the monster multiplier is clamped to at least 1.0 (see §11). */
    public void setCooldownMultiplier(float multiplier) {
        this.cooldownMultiplier = Math.max(1.0f, multiplier);
    }

    public boolean hasElement() {
        return elementId != null;
    }

    public void clear() {
        this.elementId = null;
        this.intensity = 1;
        this.durationTicks = 0;
        this.source = "";
        this.state = ElementalMonsterState.NORMAL;
        this.stateTicks = 0;
        this.lastCastTick = 0;
        this.spellcaster = false;
        clearIdentityTag();
        markDirty();
    }

    /**
     * Advances the declared element's duration and expires a timed state back to baseline.
     *
     * <p>Returns true when something changed, so the caller can mark for synchronization once per tick
     * instead of once per field. A duration of 0 means "no timer": a monster's declared element is
     * permanent unless a duration was set for it, which is why 0 is not decremented here.
     */
    public boolean tick() {
        boolean changed = false;

        if (durationTicks > 0) {
            durationTicks--;
            changed = true;
            if (durationTicks == 0) {
                elementId = null;
                intensity = 1;
                source = "";
                clearIdentityTag();
            }
        }

        if (!state.isBaseline() && stateTicks > 0) {
            stateTicks--;
            changed = true;
            if (stateTicks == 0) {
                state = ElementalMonsterState.NORMAL;
            }
        }

        return changed;
    }

    private void clearIdentityTag() {
        if (entity != null && entity.level() != null && !entity.level().isClientSide()) {
            entity.getPersistentData().remove(com.ember.duality.element.monster.ElementalMonsterEvents.ELEMENT_NBT_KEY);
        }
    }

    // NBT serialization
    @Override
    public CompoundTag serializeNBT() {
        CompoundTag tag = new CompoundTag();
        if (elementId != null) {
            tag.putString(TAG_ELEMENT, elementId.toString());
        }
        tag.putInt(TAG_INTENSITY, intensity);
        tag.putInt(TAG_DURATION, durationTicks);
        tag.putString(TAG_SOURCE, getSource());
        tag.putString(TAG_STATE, state.name());
        tag.putInt(TAG_STATE_TICKS, stateTicks);
        tag.putFloat(TAG_COOLDOWN_MULTIPLIER, cooldownMultiplier);
        tag.putLong(TAG_LAST_CAST, lastCastTick);
        tag.putBoolean(TAG_SPELLCASTER, spellcaster);
        return tag;
    }

    @Override
    public void deserializeNBT(CompoundTag tag) {
        if (tag == null) return;
        elementId = tag.contains(TAG_ELEMENT) ? ResourceLocation.tryParse(tag.getString(TAG_ELEMENT)) : null;
        intensity = Math.max(1, tag.getInt(TAG_INTENSITY));
        durationTicks = Math.max(0, tag.getInt(TAG_DURATION));
        source = tag.getString(TAG_SOURCE);
        restoreState(ElementalMonsterState.fromName(tag.getString(TAG_STATE)), tag.getInt(TAG_STATE_TICKS));
        // A save written before the multiplier existed reads back as 0.0f, which would hand the monster a
        // shorter cooldown than the player's. Treat anything below 1.0 as absent, not as a real value.
        float storedMultiplier = tag.getFloat(TAG_COOLDOWN_MULTIPLIER);
        cooldownMultiplier = storedMultiplier < 1.0f ? DEFAULT_COOLDOWN_MULTIPLIER : storedMultiplier;
        lastCastTick = tag.getLong(TAG_LAST_CAST);
        spellcaster = tag.getBoolean(TAG_SPELLCASTER);
    }

    /**
     * Queues this monster for client synchronization through the existing element sync infrastructure.
     *
     * <p>Routed through {@link ElementSyncManager} rather than sending a packet here so monster state
     * rides the same dirty-set, the same {@code network_sync_interval} and the same per-tick entity cap
     * as afflictions and resistance already do.
     */
    private void markDirty() {
        if (entity != null) {
            syncToClient(entity);
        }
    }

    // Client sync helper
    private static void syncToClient(LivingEntity entity) {
        if (entity.level().isClientSide()) return;
        ElementSyncManager.markMonsterDirty(entity);
    }
}
