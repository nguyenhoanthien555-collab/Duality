package com.ember.duality.item;

import com.ember.duality.Duality;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/**
 * The mod's own damage types, and the one thing they are for.
 *
 * <p>Duality had no way to deal damage that ignores armour. Everything it dealt went out as one of
 * vanilla's types, and of those only {@code out_of_world} and {@code generic_kill} carry both
 * {@code bypasses_armor} and {@code bypasses_resistance} — the first kills through walls with a void
 * death message and the second is what {@code /kill} uses. Neither is a weapon proc. So a weapon whose
 * whole identity is "this part cannot be armoured against" had nothing to be dealt with, and the honest
 * options were a datapack damage type or a lie in a tooltip.
 *
 * <p>A damage type is a datapack registry entry in 1.20.1, so this needs no registration code and no
 * mixin: {@code data/duality/damage_type/true_strike.json} declares it and three
 * {@code data/minecraft/tags/damage_type} files put it in the bypass tags. This class is only the key
 * and the lookup, because a {@code ResourceKey} spelled twice is a {@code getHolderOrThrow} away from a
 * crash at the moment a player procs the weapon.
 *
 * <p>{@code bypasses_invulnerability} is deliberately <em>not</em> among those tags. A proc that fires
 * from {@code hurtEnemy} lands inside the melee hit's own invulnerability window and would be swallowed
 * whole, so the caller zeroes {@link LivingEntity#invulnerableTime} across the strike and puts it back —
 * the same thing {@code ReactionEffectExecutor} does for direct reaction damage, and for the same
 * reason. Tagging the type instead would also have let it hurt genuinely invulnerable entities, which
 * is a different and much larger promise than ignoring armour.
 */
public final class DualityDamageTypes {

    /**
     * Damage that armour, Protection and Resistance do not reduce.
     *
     * <p>Its scaling is {@code never}, so difficulty does not touch it: the number in the tooltip is the
     * number dealt, which is the only reason a player would accept a mechanic this conditional.
     */
    public static final ResourceKey<DamageType> TRUE_STRIKE =
            ResourceKey.create(Registries.DAMAGE_TYPE,
                    new ResourceLocation(Duality.MOD_ID, "true_strike"));

    private DualityDamageTypes() {
    }

    /**
     * A true-strike source attributed to {@code attacker} both directly and as the cause.
     *
     * <p>Both slots are the attacker so kill credit, advancement triggers and boss participant tracking
     * all resolve to the player. That does mean handlers gating on {@code getDirectEntity() == player}
     * see this instance, which is why every one of them that must not compound a proc gates on the held
     * item as well rather than on the entity alone.
     */
    public static DamageSource trueStrike(Level level, Entity attacker) {
        Holder<DamageType> type = level.registryAccess()
                .registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(TRUE_STRIKE);
        return new DamageSource(type, attacker, attacker);
    }

    /**
     * Deal {@code amount} of true damage through the invulnerability window of the hit that caused it.
     */
    public static void strike(LivingEntity target, Entity attacker, float amount) {
        through(target, trueStrike(target.level(), attacker), amount);
    }

    /**
     * Land one damage instance inside the invulnerability window of the melee hit that triggered it.
     *
     * <p>Any weapon proc that fires from {@code hurtEnemy} needs this, not just the true-damage ones: the
     * swing that caused it has already set {@code invulnerableTime}, so an untreated follow-up instance is
     * compared against the swing's own damage and silently discarded for being no larger. That is the same
     * problem {@code ReactionEffectExecutor} solves the same way for direct reaction damage.
     *
     * <p>The saved tick is restored rather than zeroed, so a proc does not quietly hand every <em>other</em>
     * attacker on the server a free hit on the same tick as a side effect of the wielder's mechanic.
     */
    public static void through(LivingEntity target, DamageSource source, float amount) {
        int saved = target.invulnerableTime;
        target.invulnerableTime = 0;
        target.hurt(source, amount);
        target.invulnerableTime = saved;
    }
}
