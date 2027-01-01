package com.ember.duality.entity.mob;

import com.ember.duality.dawnseraph.DawnSeraphEntity;
import com.ember.duality.dawnseraph.SolarPylonEntity;
import com.ember.duality.wardendragon.WardenDragonEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.player.Player;

/**
 * Shared tactical combat orientation, client/server body-yaw synchronization, and hostile faction
 * helpers for all Duality custom mobs and bosses.
 *
 * <p>Solves the vanilla Minecraft + GeckoLib back-turning desync: vanilla's client-side
 * {@code LivingEntity.tickHeadTurn} twists {@code yBodyRot} toward movement velocity whenever a
 * mob backpedals, strafes, or teleports behind a target. By driving {@code yRot}/{@code yHeadRot}/
 * {@code yBodyRot} together on the server ({@link #faceTarget}) and pulling client {@code yBodyRot}
 * cleanly onto synced {@code yHeadRot} while {@link Mob#isAggressive()} ({@link #syncClientCombatBodyYaw}),
 * every mob and boss always faces its opponent cleanly in combat.</p>
 */
public final class MobCombatBrain {

    private MobCombatBrain() {}

    /** Computes exact Minecraft yaw in degrees pointing from {@code (ox, oz)} to {@code (tx, tz)}. */
    public static float yawToPoint(double ox, double oz, double tx, double tz) {
        double dx = tx - ox;
        double dz = tz - oz;
        if (dx * dx + dz * dz < 1.0e-6) {
            return 0.0F;
        }
        return (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
    }

    /** Smoothly aligns {@code yRot}, {@code yHeadRot}, and {@code yBodyRot} toward {@code target} on server. */
    public static void faceTarget(Mob mob, LivingEntity target, float maxTurnDeg) {
        if (mob == null || target == null) return;
        double dx = target.getX() - mob.getX();
        double dz = target.getZ() - mob.getZ();
        if (dx * dx + dz * dz < 1.0e-6) return;

        float desiredYaw = yawToPoint(mob.getX(), mob.getZ(), target.getX(), target.getZ());
        float nextYaw = Mth.approachDegrees(mob.getYRot(), desiredYaw, maxTurnDeg);
        mob.setYRot(nextYaw);
        mob.setYHeadRot(nextYaw);
        mob.yBodyRot = Mth.approachDegrees(mob.yBodyRot, desiredYaw, maxTurnDeg);
        mob.getLookControl().setLookAt(target, maxTurnDeg, 35.0F);
    }

    /** Immediately snaps all yaw channels toward {@code target} (used right after blinks/teleports). */
    public static void snapFaceTarget(Mob mob, LivingEntity target) {
        if (mob == null || target == null) return;
        double dx = target.getX() - mob.getX();
        double dz = target.getZ() - mob.getZ();
        if (dx * dx + dz * dz < 1.0e-6) return;

        float desiredYaw = yawToPoint(mob.getX(), mob.getZ(), target.getX(), target.getZ());
        mob.setYRot(desiredYaw);
        mob.yRotO = desiredYaw;
        mob.setYHeadRot(desiredYaw);
        mob.yHeadRotO = desiredYaw;
        mob.yBodyRot = desiredYaw;
        mob.yBodyRotO = desiredYaw;
        mob.getLookControl().setLookAt(target, 180.0F, 45.0F);
    }

    /**
     * Client-side tick hook: while {@link Mob#isAggressive()} is synced true, keeps {@code yBodyRot}
     * smoothly aligned to synced {@code yHeadRot} so backpedaling, strafing, or blinking never turns
     * the GeckoLib body away from the enemy.
     */
    public static void syncClientCombatBodyYaw(Mob mob) {
        if (mob != null && mob.level().isClientSide() && mob.isAggressive()) {
            mob.yBodyRot = Mth.approachDegrees(mob.yBodyRot, mob.yHeadRot, 42.0F);
        }
    }

    /** Returns true if {@code candidate} belongs to the allied Duality hostile faction. */
    public static boolean isDualityAlly(LivingEntity candidate) {
        return candidate instanceof UmbralStalkerEntity
                || candidate instanceof SolarSentinelEntity
                || candidate instanceof AstralAcolyteEntity
                || candidate instanceof ElementalWispEntity
                || candidate instanceof DawnSeraphEntity
                || candidate instanceof SolarPylonEntity
                || candidate instanceof WardenDragonEntity;
    }

    /** True for valid combat victims (non-creative Players, Iron Golems, or active target). */
    public static boolean isValidCombatVictim(Mob self, LivingEntity candidate) {
        if (candidate == null || candidate == self || !candidate.isAlive()) return false;
        if (isDualityAlly(candidate)) return false;
        if (candidate instanceof Player pl) {
            return !pl.isCreative() && !pl.isSpectator();
        }
        return candidate == self.getTarget() || candidate instanceof IronGolem;
    }
}
