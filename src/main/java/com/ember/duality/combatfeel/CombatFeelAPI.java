package com.ember.duality.combatfeel;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

/**
 * Public API for the Combat Feel Framework.
 *
 * All other systems interact with combat feel through this interface.
 * Never access CombatFeelManager directly.
 *
 * === USAGE ===
 * // Request a hit-stop on attack
 * CombatFeelContext ctx = CombatFeelContext.builder()
 *     .player(player).targetEntity(target).damage(12f).comboIndex(2).comboLength(4).build();
 * CombatFeelAPI.requestHitStop(player, ctx, "heavy_hit");
 *
 * // Request a perfect dodge effect
 * CombatFeelAPI.requestPerfectDodge(player, ctx);
 *
 * === DESIGN PHILOSOPHY ===
 * Gameplay code calls CombatFeelAPI instead of directly manipulating
 * cameras, particles, or animations. The framework handles everything.
 */
public final class CombatFeelAPI {

    private CombatFeelAPI() {}

    // ===== PLAY / STOP =====

    public static boolean play(CombatFeelProfile profile, CombatFeelContext context) {
        return CombatFeelManager.play(profile, context);
    }

    public static boolean play(ResourceLocation feelId, CombatFeelContext context) {
        CombatFeelProfile profile = CombatFeelRegistry.get(feelId);
        if (profile == null) return false;
        return CombatFeelManager.play(profile, context);
    }

    public static void stop(ResourceLocation feelId, String reason) {
        CombatFeelManager.stop(feelId, reason);
    }

    public static void stopCategory(CombatFeelCategory category, String reason) {
        CombatFeelManager.stopCategory(category, reason);
    }

    // ===== QUERIES =====

    public static boolean isPlaying(ResourceLocation feelId) {
        return CombatFeelManager.isPlaying(feelId);
    }

    public static boolean isCategoryActive(CombatFeelCategory category) {
        return CombatFeelManager.isCategoryActive(category);
    }

    // ===== CONVENIENCE METHODS =====

    /** Request a hit-stop effect (brief time freeze on impact). */
    public static boolean requestHitStop(Player player, CombatFeelContext ctx, String presetTag) {
        CombatFeelProfile profile = CombatFeelRegistry.findByCategoryAndTag(
                CombatFeelCategory.HIT_STOP, presetTag);
        if (profile == null) return false;
        return play(profile, CombatFeelContext.builder()
                .player(player).sourceEntity(ctx.getSourceEntity())
                .targetEntity(ctx.getTargetEntity()).damage(ctx.getDamage()).build());
    }

    /** Request a camera impulse (directional nudge on hit). */
    public static boolean requestCameraImpulse(Player player, CombatFeelContext ctx, String presetTag) {
        CombatFeelProfile profile = CombatFeelRegistry.findByCategoryAndTag(
                CombatFeelCategory.CAMERA_IMPULSE, presetTag);
        if (profile == null) return false;
        return play(profile, CombatFeelContext.builder()
                .player(player).attackDirection(ctx.getAttackDirection())
                .damage(ctx.getDamage()).critical(ctx.isCritical()).build());
    }

    /** Request hit sparks at an impact position. */
    public static boolean requestSpark(Player player, CombatFeelContext ctx, String presetTag) {
        CombatFeelProfile profile = CombatFeelRegistry.findByCategoryAndTag(
                CombatFeelCategory.HIT_SPARK, presetTag);
        if (profile == null) return false;
        return play(profile, CombatFeelContext.builder()
                .player(player).impactPosition(ctx.getImpactPosition())
                .critical(ctx.isCritical()).blocked(ctx.isBlocked()).build());
    }

    /** Request a weapon trail during a swing. */
    public static boolean requestTrail(Player player, CombatFeelContext ctx, String presetTag) {
        CombatFeelProfile profile = CombatFeelRegistry.findByCategoryAndTag(
                CombatFeelCategory.WEAPON_TRAIL, presetTag);
        if (profile == null) return false;
        return play(profile, CombatFeelContext.builder()
                .player(player).sourceEntity(ctx.getSourceEntity())
                .weapon(ctx.getWeapon()).attackDirection(ctx.getAttackDirection()).build());
    }

    /** Request an execution cinematic. */
    public static boolean requestExecution(Player player, CombatFeelContext ctx, String presetTag) {
        CombatFeelProfile profile = CombatFeelRegistry.findByCategoryAndTag(
                CombatFeelCategory.EXECUTION, presetTag);
        if (profile == null) return false;
        return play(profile, CombatFeelContext.builder()
                .player(player).targetEntity(ctx.getTargetEntity())
                .boss(ctx.getBoss()).damage(ctx.getDamage()).build());
    }

    /** Trigger a perfect dodge event. */
    public static void triggerPerfectDodge(Player player, CombatFeelContext ctx) {
        CombatFeelEvents.PerfectDodgeTriggered event = new CombatFeelEvents.PerfectDodgeTriggered(ctx);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
        if (!event.isCanceled()) {
            CombatFeelProfile profile = CombatFeelRegistry.findByCategoryAndTag(
                    CombatFeelCategory.PERFECT_DODGE, "default");
            if (profile != null) play(profile, ctx);
        }
    }

    /** Trigger a perfect parry event. */
    public static void triggerPerfectParry(Player player, CombatFeelContext ctx) {
        CombatFeelEvents.PerfectParryTriggered event = new CombatFeelEvents.PerfectParryTriggered(ctx);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
        if (!event.isCanceled()) {
            CombatFeelProfile profile = CombatFeelRegistry.findByCategoryAndTag(
                    CombatFeelCategory.PERFECT_PARRY, "default");
            if (profile != null) play(profile, ctx);
        }
    }
}
