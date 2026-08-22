package com.ember.duality.element.environment;

import com.ember.duality.Duality;
import com.ember.duality.element.ElementIds;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.Locale;

/**
 * The world states that put an element on an entity, and how strong each one can get.
 *
 * <p>Five elements have an environmental presence: FIRE, WATER, ICE, LIGHTNING and NATURE. The other four
 * deliberately have none. Wind, Light, Darkness and Earth are not ambient conditions a player walks into —
 * Light and Darkness are boss-exclusive by the Design Bible's acquisition rules, Wind is a catalyst rather
 * than a state a place imposes, and Earth has no vanilla block state that means "you are being earthed".
 * Giving them ambient sources would hand out boss-gated auras from the terrain and make the Two-Aura Limit
 * fire constantly from standing still.
 *
 * <p>Each condition carries a <em>ceiling</em> rather than a fixed intensity, because the ladder is earned
 * by exposure time ({@link EnvironmentalExposureTracker}) and the condition only says how far that ladder
 * is allowed to climb. Standing in lava reaches FIRE V; merely burning reaches FIRE III. Both are Fire, and
 * when both are true the stronger one is what applies — see
 * {@link EnvironmentalElementResolver#dominantConditions}.
 *
 * <p>The ceilings stop short of the elements' registered {@code maxIntensity} of 10 on purpose. The
 * environment is a floor a player can stand on, not a substitute for casting: a spell, and especially a
 * Masterwork Charm's spell, must still be the strongest way to put an element on something.
 */
public enum EnvironmentalCondition {

    /** Standing in lava. The strongest ambient Fire source in the game. */
    LAVA(ElementIds.FIRE, "lava", 5),

    /** Burning, from any cause vanilla tracks — fire blocks, flint and steel, a fire aspect hit. */
    BURNING(ElementIds.FIRE, "burning", 3),

    /** Eyes under water: fully submerged, the strongest ambient Water source. */
    SUBMERGED(ElementIds.WATER, "submerged", 3),

    /** Actively swimming, wet through but not necessarily under. */
    SWIMMING(ElementIds.WATER, "swimming", 2),

    /** Feet in water — wading, or standing in a shallow pool. */
    STANDING_IN_WATER(ElementIds.WATER, "standing_in_water", 2),

    /** Out in the rain. The weakest Water source, and the one a player meets most often. */
    RAIN(ElementIds.WATER, "rain", 1),

    /** Inside powder snow, the only block in the game whose whole purpose is to freeze what enters it. */
    POWDER_SNOW(ElementIds.ICE, "powder_snow", 3),

    /** Accumulating vanilla freeze ticks, which is what a snowy biome does to an unarmoured entity. */
    FREEZING(ElementIds.ICE, "freezing", 2),

    /**
     * Struck by lightning.
     *
     * <p>The one environmental element that is an event rather than a place. Lightning is not modelled as
     * ambient thunderstorm exposure: a storm would then put a Lightning aura on every entity outdoors at
     * once, which is both a reaction-matrix flood and not what a player would call being struck. So this
     * condition is never produced by a scan of the surroundings — {@link EnvironmentalElementHandler}
     * raises it from the strike event itself, at its ceiling, because a strike has no weak version.
     */
    LIGHTNING_STRIKE(ElementIds.LIGHTNING, "lightning_strike", 4),

    /**
     * Standing in living vegetation — leaves, flowers, crops, saplings, tall grass.
     *
     * <p>Nature's behaviour in this mod heals rather than harms, so its ambient source is somewhere
     * growing. The ceiling is the lowest of any condition: a field of wheat should read as faintly alive,
     * not as a cast spell.
     */
    VEGETATION(ElementIds.NATURE, "vegetation", 2);

    private final ResourceLocation element;
    private final String sourceName;
    private final int maxIntensity;

    EnvironmentalCondition(ResourceLocation element, String sourceName, int maxIntensity) {
        this.element = element;
        this.sourceName = sourceName;
        this.maxIntensity = maxIntensity;
    }

    /** The element this condition applies. */
    @Nonnull
    public ResourceLocation element() {
        return element;
    }

    /**
     * The id recorded on the affliction's {@code AfflictionSource}, so a later reader can tell which world
     * state put the aura there — {@code duality:environment/lava} rather than an anonymous "environment".
     */
    @Nonnull
    public ResourceLocation sourceId() {
        return new ResourceLocation(Duality.MOD_ID, "environment/" + sourceName);
    }

    /** How far exposure to this condition alone can drive the element's intensity. */
    public int maxIntensity() {
        return maxIntensity;
    }

    /** Translation key for this condition, for the status UI's "why is this on me" line. */
    @Nonnull
    public String descriptionKey() {
        return "environment.duality." + name().toLowerCase(Locale.ROOT);
    }
}
