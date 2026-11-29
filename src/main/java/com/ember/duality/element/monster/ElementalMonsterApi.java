package com.ember.duality.element.monster;

import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.ElementManager;
import com.ember.duality.element.ElementalMonsterCapability;
import com.ember.duality.element.SourceType;
import com.ember.duality.threat.ThreatAPI;
import com.ember.duality.threat.ThreatTier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.util.LazyOptional;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Optional;
import java.util.Set;

/**
 * Public read API for the Elemental Monster system, plus the two mutations callers legitimately need.
 *
 * <p>Every accessor is null-safe and side-effect free, and every one reads the monster's own capability
 * rather than a parallel store. Mutation stays narrow on purpose: an elemental application goes through
 * {@link ElementManager#applyElement}, which remains the authoritative elemental application path, and a
 * state change goes through the capability's transition table.
 *
 * <p>No Jade or other third-party integration: this is plain Java over the existing capability.
 */
public final class ElementalMonsterApi {

    /**
     * Tiers permitted to cast.
     *
     * <p>An exact set rather than an {@code isAtLeast(EPIC)} floor, because Godlike is deliberately
     * excluded. {@link ThreatAPI#isAtLeast} would have swept it in as a side effect of being the tier
     * above Legendary.
     */
    private static final Set<ThreatTier> SPELLCASTING_TIERS = Set.of(ThreatTier.EPIC, ThreatTier.LEGENDARY);

    private ElementalMonsterApi() {}

    /**
     * The monster's capability, empty when the entity has none attached.
     *
     * <p>Tolerates a null return from {@code getCapability}. Forge's contract says it cannot be null on a
     * real entity, but this method is now read from inside the damage path, where a headless or stubbed
     * entity must degrade to "not a monster" rather than throw.
     */
    @Nonnull
    public static Optional<ElementalMonsterCapability> get(@Nullable LivingEntity entity) {
        if (entity == null) return Optional.empty();
        LazyOptional<ElementalMonsterCapability> holder =
                entity.getCapability(ElementalMonsterCapability.ELEMENTAL_MONSTER);
        return holder == null ? Optional.empty() : holder.resolve();
    }

    /** True when the entity carries the capability and has been given an element. */
    public static boolean isElementalMonster(@Nullable LivingEntity entity) {
        return get(entity).map(ElementalMonsterCapability::hasElement).orElse(false);
    }

    /** The monster's declared element, or null when it has none. */
    @Nullable
    public static ResourceLocation getElement(@Nullable LivingEntity entity) {
        return get(entity).map(ElementalMonsterCapability::getElementId).orElse(null);
    }

    /** Declared intensity, or 0 for a non-monster so callers can treat 0 as "not applicable". */
    public static int getIntensity(@Nullable LivingEntity entity) {
        return get(entity).map(ElementalMonsterCapability::getIntensity).orElse(0);
    }

    /** Ticks left on the declared element; 0 means either expired or never timed. */
    public static int getRemainingDuration(@Nullable LivingEntity entity) {
        return get(entity).map(ElementalMonsterCapability::getRemainingDuration).orElse(0);
    }

    /** Combat status, defaulting to {@link ElementalMonsterState#NORMAL} for anything without one. */
    @Nonnull
    public static ElementalMonsterState getState(@Nullable LivingEntity entity) {
        return get(entity).map(ElementalMonsterCapability::getState).orElse(ElementalMonsterState.NORMAL);
    }

    /** Alias of {@link #getState}, matching the accessor name used in the specification. */
    @Nonnull
    public static ElementalMonsterState getMonsterState(@Nullable LivingEntity entity) {
        return getState(entity);
    }

    /**
     * Whether this monster may cast at all.
     *
     * <p>Both halves must hold: the capability's spellcaster flag, set when the monster was built, and
     * the live rarity check. Re-checking the rarity means a flag persisted from an earlier balance pass
     * cannot outlive the tier that justified it.
     */
    public static boolean isSpellcaster(@Nullable LivingEntity entity) {
        if (entity == null) return false;
        return get(entity).map(ElementalMonsterCapability::isSpellcaster).orElse(false)
                && hasSpellcastingRarity(entity);
    }

    /**
     * Whether the entity's rarity tier is permitted to cast: Epic and Legendary only.
     *
     * <p>Reads the tier through {@link ThreatAPI}, so the existing Epic and Legendary tiers stay
     * authoritative and no new tier is introduced.
     */
    public static boolean hasSpellcastingRarity(@Nullable LivingEntity entity) {
        if (entity == null) return false;
        return hasSpellcastingRarity(ThreatAPI.getTier(entity));
    }

    /**
     * Whether a tier is permitted to cast, independent of any entity.
     *
     * <p>The gate itself, separated from the entity lookup so it can be asserted directly: Common,
     * Uncommon, Rare and Godlike are refused, Epic and Legendary are allowed, and no new tier was
     * introduced to express that.
     */
    public static boolean hasSpellcastingRarity(@Nullable ThreatTier tier) {
        return tier != null && SPELLCASTING_TIERS.contains(tier);
    }

    /** The monster's cooldown multiplier, or 1.0 when it has no capability. */
    public static float getCooldownMultiplier(@Nullable LivingEntity entity) {
        return get(entity).map(ElementalMonsterCapability::getCooldownMultiplier).orElse(1.0f);
    }

    /**
     * Requests a state change, reporting whether the transition table allowed it.
     *
     * @param durationTicks ticks before the state expires back to baseline
     */
    public static boolean setState(@Nullable LivingEntity entity, @Nullable ElementalMonsterState next, int durationTicks) {
        if (entity == null || entity.level().isClientSide()) return false;
        return get(entity).map(cap -> cap.setState(next, durationTicks)).orElse(false);
    }

    /**
     * Declares a monster's element and inflicts the matching aura through the authoritative path.
     *
     * <p>The capability records what the monster <i>is</i>; {@link ElementManager#applyElement} does the
     * actual elemental application, so the two-aura limit, the third-element reset, the Wind exception,
     * priority displacement, the clamps, the {@code ElementApplying}/{@code ElementApplied} events and
     * every registered behaviour all run exactly as they do for any other caller. Nothing here
     * reimplements or bypasses that.
     *
     * @return whatever {@code applyElement} returned — false when it rejected the application
     */
    public static boolean applyMonsterElement(@Nullable LivingEntity entity, @Nullable ResourceLocation elementId,
                                              int durationTicks, int intensity) {
        if (entity == null || elementId == null || entity.level().isClientSide()) return false;
        if (!ElementIds.isBuiltIn(elementId)) return false;

        get(entity).ifPresent(cap -> {
            cap.setElement(elementId);
            cap.setIntensity(intensity);
            cap.setDuration(Math.max(0, durationTicks));
            cap.setSource(SourceType.ABILITY.name());
        });

        return ElementManager.applyElement(
                entity,
                elementId,
                durationTicks,
                intensity,
                AfflictionSource.ability(entity.getUUID(), elementId)
        );
    }

    /**
     * Declares a monster's element without inflicting an aura on itself.
     *
     * <p>Used when building a monster at spawn: a Fire Monster is of Fire, which is not the same as being
     * burned by Fire, and applying an aura to itself on spawn would start its own reaction clock.
     */
    public static boolean declareElement(@Nullable LivingEntity entity, @Nullable ResourceLocation elementId,
                                          int intensity, boolean spellcaster) {
        if (entity == null || elementId == null || entity.level().isClientSide()) return false;
        if (!ElementIds.isBuiltIn(elementId)) return false;

        return get(entity).map(cap -> {
            cap.setElement(elementId);
            cap.setIntensity(intensity);
            cap.setSpellcaster(spellcaster);
            return true;
        }).orElse(false);
    }
}
