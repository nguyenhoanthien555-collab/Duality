package com.ember.duality.equipment.effect;

import com.ember.duality.Duality;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Registry of {@link EquipmentCondition} implementations, keyed by ResourceLocation.
 *
 * <p>Deliberately separate from {@link EquipmentEffectTypeRegistry}: conditions and effects are
 * independent axes, and keeping them apart means a new gating rule never touches effect code.
 */
public final class EquipmentConditionRegistry {

    private static final Map<ResourceLocation, EquipmentCondition> CONDITIONS = new LinkedHashMap<>();
    private static volatile boolean frozen = false;

    private EquipmentConditionRegistry() {
    }

    public static void register(@Nonnull EquipmentCondition condition) {
        if (frozen) {
            throw new IllegalStateException("EquipmentConditionRegistry is frozen; cannot register " + condition.id());
        }
        EquipmentCondition previous = CONDITIONS.put(condition.id(), condition);
        if (previous != null) {
            Duality.LOGGER.warn("EquipmentConditionRegistry: {} was registered twice; the later definition wins", condition.id());
        }
    }

    @Nullable
    public static EquipmentCondition get(@Nonnull ResourceLocation id) {
        return CONDITIONS.get(id);
    }

    @Nonnull
    public static Collection<EquipmentCondition> all() {
        return Collections.unmodifiableCollection(CONDITIONS.values());
    }

    public static int size() {
        return CONDITIONS.size();
    }

    public static boolean isFrozen() {
        return frozen;
    }

    public static void freeze() {
        frozen = true;
        Duality.LOGGER.debug("EquipmentConditionRegistry: frozen with {} conditions", CONDITIONS.size());
    }

    /**
     * Evaluates every condition on an effect as a logical AND.
     *
     * <p>An unresolvable condition id fails closed: the effect does not fire. A typo must not
     * silently promote a gated effect into an always-on one.
     */
    public static boolean allPass(@Nonnull EquipmentEffect effect, @Nonnull EquipmentEffectContext context) {
        for (ConditionSpec spec : effect.conditions()) {
            EquipmentCondition condition = get(spec.conditionId());
            if (condition == null) {
                Duality.LOGGER.warn("Unknown equipment condition {} referenced by {}; effect suppressed",
                        spec.conditionId(), effect.typeId());
                return false;
            }
            if (!condition.test(context, spec.params())) {
                return false;
            }
        }
        return true;
    }
}
