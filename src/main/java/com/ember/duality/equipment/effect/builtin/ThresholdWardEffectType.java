package com.ember.duality.equipment.effect.builtin;

import com.ember.duality.Duality;
import com.ember.duality.equipment.effect.DamageInteraction;
import com.ember.duality.equipment.effect.EffectParams;
import com.ember.duality.equipment.effect.EquipmentEffect;
import com.ember.duality.equipment.effect.EquipmentEffectContext;
import com.ember.duality.equipment.effect.EquipmentEffectType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;

/**
 * Intercepts the hit that would drop the wearer past a health threshold.
 *
 * <p>A defensive reaction rather than a defensive statistic, and the distinction is the whole point.
 * {@link DamageScaleEffectType} shaves a fraction off every hit, which is invisible in play — the
 * player never learns whether it saved them. This fires once, loudly, at the moment it matters, and
 * then goes away for a long cooldown. What it changes is the decision: a fight the wearer would have
 * disengaged from becomes one they can commit to, exactly once.
 *
 * <p>The threshold is evaluated against the hit in flight, not against the wearer's current health.
 * Checking afterwards would be too late for a hit large enough to kill outright, and checking
 * current health alone would fire on a scratch taken while already low.
 *
 * <p>Returns false whenever the reaction does not trigger, so the engine leaves the cooldown
 * untouched and the ward stays available for the hit it was meant for.
 *
 * <p>Params:
 * <ul>
 *   <li>{@code fraction} — health fraction the incoming hit must cross (default 0.35)</li>
 *   <li>{@code absorb} — fraction of that hit prevented (default 0.5, clamped to 0.9)</li>
 *   <li>{@code absorption} — absorption health granted afterwards (default 6, i.e. 3 hearts)</li>
 *   <li>{@code duration} — ticks of the resistance that follows (default 100)</li>
 *   <li>{@code resistance} — amplifier of that resistance, or below zero for none (default 1)</li>
 *   <li>{@code particle}, {@code sound} — feedback tokens, see {@link EffectFeedback}</li>
 * </ul>
 */
public final class ThresholdWardEffectType implements EquipmentEffectType {

    public static final ResourceLocation ID = new ResourceLocation(Duality.MOD_ID, "threshold_ward");
    public static final ThresholdWardEffectType INSTANCE = new ThresholdWardEffectType();

    /** Ceiling on prevention, so no authored value can turn the ward into total immunity. */
    private static final double MAX_ABSORB = 0.9;

    private ThresholdWardEffectType() {
    }

    @Nonnull
    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public boolean execute(@Nonnull EquipmentEffectContext context, @Nonnull EffectParams params) {
        DamageInteraction damage = context.damage();
        if (damage == null || !damage.isIncoming() || damage.amount() <= 0.0f) {
            return false;
        }
        ServerPlayer wearer = context.wearer();
        float max = wearer.getMaxHealth();
        if (max <= 0.0f) {
            return false;
        }
        double minDamageFraction = params.getDouble("min_damage_fraction", 0.0);
        if (minDamageFraction > 0.0) {
            if (damage.amount() < max * minDamageFraction) {
                return false;
            }
        } else {
            double fraction = params.getDouble("fraction", 0.35);
            float after = wearer.getHealth() - damage.amount();
            if (after > max * fraction) {
                return false;
            }
        }

        double absorb = Math.min(MAX_ABSORB, Math.max(0.0, params.getDouble("absorb", 0.5)));
        if (absorb > 0.0) {
            damage.multiply((float) (1.0 - absorb));
        }

        float absorption = params.getFloat("absorption", 6.0f);
        if (absorption > 0.0f) {
            // Added to whatever the wearer already has rather than overwriting it, so a ward never
            // removes absorption granted by something else.
            wearer.setAbsorptionAmount(wearer.getAbsorptionAmount() + absorption);
        }

        double knockback = params.getDouble("knockback", 0.0);
        if (knockback > 0.0) {
            double kbRadius = Math.max(1.0, params.getDouble("knockback_radius", 5.0));
            Vec3 origin = wearer.position();
            AABB box = wearer.getBoundingBox().inflate(kbRadius);
            for (LivingEntity nearby : context.level().getEntitiesOfClass(LivingEntity.class, box,
                    entity -> entity.isAlive() && entity != wearer && !(entity instanceof Player))) {
                double dx = nearby.getX() - origin.x;
                double dz = nearby.getZ() - origin.z;
                double dist = Math.sqrt(dx * dx + dz * dz);
                if (dist > kbRadius) {
                    continue;
                }
                double nx = dist > 1.0e-4 ? dx / dist : 1.0;
                double nz = dist > 1.0e-4 ? dz / dist : 0.0;
                nearby.knockback(knockback, -nx, -nz);
                nearby.hurtMarked = true;
            }
        }

        float allyHeal = params.getFloat("ally_heal", 0.0f);
        if (allyHeal > 0.0f) {
            double allyRadius = Math.max(1.0, params.getDouble("ally_radius", 8.0));
            AABB box = wearer.getBoundingBox().inflate(allyRadius);
            for (Player ally : context.level().getEntitiesOfClass(Player.class, box,
                    p -> p.isAlive() && p != wearer && p.distanceToSqr(wearer) <= allyRadius * allyRadius)) {
                ally.heal(allyHeal);
            }
        }

        int duration = params.getInt("duration", 100);
        int amplifier = params.getInt("resistance", 1);
        if (duration > 0 && amplifier >= 0) {
            wearer.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, duration, amplifier, false, true));
        }

        EffectFeedback.burst(context.level(), wearer.position().add(0.0, wearer.getBbHeight() * 0.5, 0.0),
                EffectFeedback.particle(params.getString("particle", "totem")), 20, 0.6);
        EffectFeedback.play(context.level(), wearer.position(),
                EffectFeedback.sound(params.getString("sound", "ward")), 0.6f, 1.4f);
        return true;
    }

    @Nonnull
    @Override
    public List<Component> describe(@Nonnull EquipmentEffect effect) {
        EffectParams params = effect.params();
        double minDamageFraction = params.getDouble("min_damage_fraction", 0.0);
        double fraction = params.getDouble("fraction", 0.35);
        double absorb = Math.min(MAX_ABSORB, Math.max(0.0, params.getDouble("absorb", 0.5)));
        float absorption = params.getFloat("absorption", 6.0f);
        int duration = params.getInt("duration", 100);
        int amplifier = params.getInt("resistance", 1);
        double knockback = params.getDouble("knockback", 0.0);
        float allyHeal = params.getFloat("ally_heal", 0.0f);

        List<Component> lines = new ArrayList<>(4);
        if (minDamageFraction > 0.0) {
            lines.add(EffectDescriptions.benefit("Hits dealing at least "
                    + EffectDescriptions.percent(minDamageFraction).substring(1) + " max health are cut by "
                    + EffectDescriptions.percent(absorb).substring(1)));
        } else if (absorb > 0.0) {
            lines.add(EffectDescriptions.benefit("A hit that would drop you below "
                    + EffectDescriptions.percent(fraction).substring(1) + " health is cut by "
                    + EffectDescriptions.percent(absorb).substring(1)));
        } else {
            lines.add(EffectDescriptions.benefit("Below "
                    + EffectDescriptions.percent(fraction).substring(1) + " health, triggers a protective surge"));
        }
        if (absorption > 0.0f || (duration > 0 && amplifier >= 0) || knockback > 0.0 || allyHeal > 0.0f) {
            StringBuilder aftermath = new StringBuilder("Grants ");
            if (absorption > 0.0f) {
                aftermath.append(EffectDescriptions.amount(absorption)).append(" absorption");
            }
            if (duration > 0 && amplifier >= 0) {
                aftermath.append(absorption > 0.0f ? " and " : "")
                        .append("Resistance ").append(roman(amplifier + 1))
                        .append(" for ").append(EffectDescriptions.seconds(duration));
            }
            if (knockback > 0.0) {
                aftermath.append(aftermath.length() > 7 ? ", " : "")
                        .append("knocks back nearby foes");
            }
            if (allyHeal > 0.0f) {
                aftermath.append(aftermath.length() > 7 ? ", " : "")
                        .append("heals nearby allies for ").append(EffectDescriptions.amount(allyHeal));
            }
            lines.add(EffectDescriptions.benefit(aftermath.toString()));
        }
        if (effect.cooldownTicks() > 0) {
            lines.add(EffectDescriptions.drawback("Once every "
                    + EffectDescriptions.seconds(effect.cooldownTicks())));
        }
        return List.copyOf(lines);
    }

    /** Potion levels read as roman numerals everywhere else in the game, so they do here too. */
    private static String roman(int level) {
        return switch (level) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> String.valueOf(level);
        };
    }
}
