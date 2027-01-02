package com.ember.duality.wardendragon;

import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Shared terrain ray-clipping helper for all Warden Dragon beams, sonic shots, breath cones,
 * and sky pillars — eliminating wall, floor, and ceiling bleed-through on both server and client.
 */
public final class VfxRayClip {

    public static final double DEFAULT_WALL_PULLBACK = 0.25D;

    private VfxRayClip() {}

    /**
     * Clips the segment {@code start -> end} against solid world block colliders and pulls back
     * slightly along {@code -dir} so volumetric beam shells never protrude through the far face
     * of a 1-block wall.
     */
    public static Vec3 clipRay(Level level, Vec3 start, Vec3 end, double pullback) {
        if (level == null) return end;
        if (start.distanceToSqr(end) < 1.0E-5D) return end;
        BlockHitResult hit = level.clip(new ClipContext(
                start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, null));
        if (hit.getType() != HitResult.Type.BLOCK) {
            return end;
        }
        return pullbackPoint(start, hit.getLocation(), pullback);
    }

    /** Pure math helper: pulls {@code hitPos} back toward {@code start} without inverting past {@code start}. */
    public static Vec3 pullbackPoint(Vec3 start, Vec3 hitPos, double pullback) {
        Vec3 delta = hitPos.subtract(start);
        double dist = delta.length();
        if (dist <= 1.0E-5D) return start;
        double clampedDist = Math.max(0.15D, dist - Math.max(0.0D, pullback));
        if (clampedDist >= dist) return hitPos;
        return start.add(delta.scale(clampedDist / dist));
    }

    /**
     * Clips a vertical pillar starting at {@code (x, y, z)} rising up to {@code maxHeight} against
     * solid overhead blocks so sky beams stop cleanly at dungeon ceilings and cave roofs.
     */
    public static double clipVerticalHeight(Level level, double x, double y, double z, double maxHeight) {
        if (level == null || maxHeight <= 0.25D) return Math.max(0.0D, maxHeight);
        Vec3 start = new Vec3(x, y + 0.25D, z);
        Vec3 end = new Vec3(x, y + maxHeight, z);
        BlockHitResult hit = level.clip(new ClipContext(
                start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, null));
        if (hit.getType() != HitResult.Type.BLOCK) {
            return maxHeight;
        }
        return Math.max(0.4D, hit.getLocation().y - y - 0.15D);
    }
}
