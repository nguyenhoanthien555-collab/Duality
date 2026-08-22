package com.ember.duality.equipment;

import com.ember.duality.Duality;
import com.ember.duality.artifact.effect.ArtifactEffect;
import com.ember.duality.artifact.effect.ArtifactEffectRegistry;
import com.ember.duality.equipment.effect.EffectParams;
import com.ember.duality.equipment.effect.EquipmentEffect;
import com.ember.duality.equipment.effect.EquipmentTrigger;
import com.ember.duality.equipment.effect.builtin.AttributeEffectType;
import com.ember.duality.equipment.effect.builtin.DamageScaleEffectType;
import com.ember.duality.equipment.effect.builtin.ElementDamageEffectType;
import com.ember.duality.equipment.effect.builtin.ExperienceBonusEffectType;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Translates legacy string-id effects into typed {@link EquipmentEffect}s.
 *
 * <p>This is the backward-compatibility seam. Existing content registers effects by string id
 * ({@code "darkness_damage"}, {@code "max_health"}); rather than rewrite every registration, the
 * engine resolves those ids through the old {@link ArtifactEffectRegistry} once at setup and
 * produces typed effects. New content can skip this entirely and declare typed effects directly.
 *
 * <p>Resolution happens once per profile at registration, never per tick.
 */
public final class EquipmentEffectResolver {

    private EquipmentEffectResolver() {
    }

    /**
     * Returns the full effect list for a profile: typed effects as authored, plus anything
     * resolvable from its legacy string ids, plus the enforcement of its declared curse.
     */
    @Nonnull
    public static List<EquipmentEffect> resolve(@Nonnull EquipmentProfile profile) {
        List<EquipmentEffect> resolved = new ArrayList<>(profile.getEquipmentEffects());
        for (String legacyId : profile.getEffects()) {
            EquipmentEffect converted = convertLegacy(legacyId);
            if (converted != null) {
                resolved.add(converted);
            } else {
                Duality.LOGGER.warn("EquipmentEffectResolver: {} references unknown legacy effect '{}'",
                        profile.getEquipmentId(), legacyId);
            }
        }
        // The curse is part of the profile's declared behaviour, so it is resolved on the same pass
        // as everything else rather than being applied by a separate system.
        resolved.addAll(CurseEffectParser.parse(profile.getCurse(), profile.getEquipmentId()));
        return List.copyOf(resolved);
    }

    /**
     * Maps one legacy {@link ArtifactEffect} onto the engine vocabulary.
     *
     * <p>The declared element on a damage effect finally becomes meaningful here: it is carried
     * into {@link ElementDamageEffectType}, which is what makes an element-typed damage bonus apply
     * to Element Skills instead of melee alone.
     */
    @Nullable
    private static EquipmentEffect convertLegacy(@Nonnull String legacyId) {
        ArtifactEffect legacy = ArtifactEffectRegistry.get(legacyId);
        if (legacy == null) {
            return null;
        }
        double value = legacy.value();
        return switch (legacy.type()) {
            case DAMAGE_BONUS -> EquipmentEffect.builder(ElementDamageEffectType.ID)
                    .trigger(EquipmentTrigger.SKILL_DAMAGE)
                    .param("element", legacy.element())
                    .param("value", value)
                    .build();
            case EXPERIENCE_BONUS -> EquipmentEffect.builder(ExperienceBonusEffectType.ID)
                    .trigger(EquipmentTrigger.XP_GAIN)
                    .param("value", value)
                    .build();
            case DEFENSE_BONUS -> defense(value);
            case MOVEMENT_SPEED -> attribute("minecraft:generic.movement_speed", value, "MULTIPLY_BASE", "spd");
            case MAX_HEALTH -> attribute("minecraft:generic.max_health", value, "ADDITION", "hp");
            case KNOCKBACK_RESIST -> attribute("minecraft:generic.knockback_resistance", value, "ADDITION", "kb");
            case ARMOR_TOUGHNESS -> attribute("minecraft:generic.armor_toughness", value, "ADDITION", "tgh");
        };
    }

    /**
     * Converts a defense bonus into proportional damage reduction.
     *
     * <p>The authored magnitudes are percentage-shaped — {@code 0.10} and {@code 0.15} — and every
     * player-facing description states a percentage: the Patchouli guide's artifact table reads
     * "-10% taken, or -15% strong", and its Sacred Books entry spells the mapping out in as many
     * words ("It multiplies the damage you take by 0.90, before armour"). Mapping them onto
     * {@code generic.armor ADDITION} spent them as flat armor points instead, so
     * {@code defense_bonus} granted 0.1 of a point against a netherite chestplate's 8 — roughly a
     * fiftieth of the advertised value, across ten artifact declarations.
     *
     * <p>Reducing the incoming amount rather than raising armor also keeps the value truthful:
     * vanilla armor has diminishing returns and is bypassed entirely by several damage types, so an
     * armor-point mapping could not have delivered a stated percentage even if it were scaled up.
     * This composes with other {@code damage_scale} effects multiplicatively, matching how the
     * healing and resistance modifiers already layer.
     *
     * @param value fraction of damage prevented, e.g. {@code 0.10} for +10% Defense
     */
    private static EquipmentEffect defense(double value) {
        return EquipmentEffect.builder(DamageScaleEffectType.ID)
                .trigger(EquipmentTrigger.DAMAGE_TAKEN)
                .param("factor", 1.0 - value)
                .build();
    }

    private static EquipmentEffect attribute(@Nonnull String attributeId,
                                             double value,
                                             @Nonnull String operation,
                                             @Nonnull String slug) {
        return EquipmentEffect.builder(AttributeEffectType.ID)
                .trigger(EquipmentTrigger.PASSIVE)
                .param("attribute", attributeId)
                .param("value", value)
                .param("operation", operation)
                .param("slug", slug)
                .build();
    }
}
