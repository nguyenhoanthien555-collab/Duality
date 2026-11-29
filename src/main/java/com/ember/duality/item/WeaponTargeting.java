package com.ember.duality.item;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Friendly-fire filter shared by the Eclipse Blade's detonation and the Aethernox Bow's area effects.
 *
 * <p>Both weapons previously selected with {@code e -> e != player && e.isAlive()}, which is every
 * living thing in range that is not the wielder: another player standing next to the target, the
 * wielder's own wolf, a villager, a team-mate. An area attack that hits your allies is not a
 * difficulty knob, it is a bug, and it was in the AoE and the aim-assist on both weapons.
 *
 * <p>The exclusion list is deliberately the specific one the design calls for — other players, tamed
 * companions, villagers and traders, village golems, and anything in an allied relationship with the
 * wielder. Wild animals stay targetable: excluding {@code Animal} wholesale would also exclude polar
 * bears, pandas, llamas and bees, which are genuinely hostile, and quietly losing real enemies is the
 * same class of mistake in the other direction.
 */
public final class WeaponTargeting {

    private WeaponTargeting() {}

    /** True when the wielder's own area effect may legitimately hit {@code candidate}. */
    public static boolean isHostile(@Nullable Player wielder, @Nullable Entity candidate) {
        if (!(candidate instanceof LivingEntity living)) return false;
        if (!living.isAlive() || living.isSpectator()) return false;
        if (living instanceof ArmorStand) return false;
        if (living instanceof Player) return false;
        if (living instanceof AbstractVillager) return false;
        if (living instanceof IronGolem || living instanceof SnowGolem) return false;
        if (living instanceof TamableAnimal tame && tame.isTame()) return false;
        if (living instanceof AbstractHorse horse && horse.isTamed()) return false;
        if (wielder != null) {
            if (living == wielder) return false;
            // Checked both ways: team membership is symmetric, ownership is not.
            if (living.isAlliedTo(wielder) || wielder.isAlliedTo(living)) return false;
        }
        return true;
    }

    /** True when {@code candidate} is someone a Holy detonation should mend rather than break. */
    public static boolean isAlly(@Nullable Player wielder, @Nullable Entity candidate) {
        if (wielder == null) return false;
        if (!(candidate instanceof LivingEntity living)) return false;
        if (!living.isAlive() || living == wielder || living.isSpectator()) return false;
        if (living instanceof Player) return true;
        if (living instanceof TamableAnimal tame && tame.isTame() && tame.getOwner() == wielder) return true;
        if (living instanceof AbstractHorse horse && horse.isTamed()) return true;
        return living.isAlliedTo(wielder);
    }

    /**
     * True when the wielder's <em>auto-targeting</em> may pick {@code candidate} on its own.
     *
     * <p>Stricter than {@link #isHostile}, and deliberately so. The Eclipse Blade's detonation uses
     * {@code isHostile} because the player chose the target and the blast merely spreads from it;
     * excluding wild animals there would quietly drop polar bears and hoglins. The Aethernox Bow's
     * charged skills pick their own targets, so the same permissiveness would have the bow open fire
     * on a cow that wandered into the aim cone.
     *
     * <p>What survives the filter: anything tagged {@link Enemy} — every monster, plus hostile-by-
     * nature animals like the hoglin — and any mob that has actually been provoked, whether through
     * {@link Mob#getTarget()} or the persistent anger a {@link NeutralMob} carries. Idle livestock is
     * not a threat and is not shot at.
     */
    public static boolean isAutoTargetable(@Nullable Player wielder, @Nullable Entity candidate) {
        if (!isHostile(wielder, candidate)) return false;
        if (candidate instanceof Enemy) return true;
        if (candidate instanceof NeutralMob neutral && neutral.isAngry()) return true;
        return candidate instanceof Mob mob && mob.getTarget() != null;
    }

    /**
     * True when {@code candidate} sits inside the wielder's aim cone.
     *
     * @param cosThreshold cosine of the cone's half-angle; larger is tighter. 0.94 is roughly 20
     *                     degrees, which is a shot the player has visibly lined up rather than
     *                     anything within a sphere of them.
     */
    public static boolean isInLookCone(Player wielder, Entity candidate, double cosThreshold) {
        Vec3 look = wielder.getLookAngle().normalize();
        Vec3 toward = candidate.getBoundingBox().getCenter().subtract(wielder.getEyePosition());
        double length = toward.length();
        if (length < 1.0E-4) return true; // occupying the same point counts as aimed at
        return look.dot(toward.scale(1.0 / length)) >= cosThreshold;
    }
}
