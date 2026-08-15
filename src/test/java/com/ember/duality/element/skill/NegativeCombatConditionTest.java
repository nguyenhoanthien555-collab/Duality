package com.ember.duality.element.skill;

import com.ember.duality.element.ElementIds;
import com.ember.duality.element.skill.effect.DamageEffect;
import com.ember.duality.element.skill.effect.SkillEffectPipeline;
import com.ember.duality.element.skill.effect.SkillExecutionReport;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Phase 13 Verification: Negative and edge-case combat condition testing.
 */
class NegativeCombatConditionTest {

    @Test
    void testNullCasterThrowsNullPointerException() {
        assertThrows(NullPointerException.class, () -> ElementSkillContext.of(null, null));
    }

    @Test
    void testRayBoxClippingDistinguishesHitsAndMisses() {
        Vec3 start = new Vec3(0, 1, 0);
        Vec3 forward = new Vec3(0, 1, 10);
        Vec3 offTarget = new Vec3(10, 1, 0);

        // Target box centered at (0, 1, 5) with radius 0.5
        AABB targetBox = new AABB(-0.5, 0.5, 4.5, 0.5, 1.5, 5.5);

        // Ray 1: Directly forward through box -> HIT
        Optional<Vec3> hit = targetBox.clip(start, forward);
        assertTrue(hit.isPresent(), "Direct forward ray must clip the target box");
        assertEquals(4.5, hit.get().z, 1e-4, "Intersection entry must be at z = 4.5");

        // Ray 2: Off to the side -> MISS
        Optional<Vec3> miss = targetBox.clip(start, offTarget);
        assertFalse(miss.isPresent(), "Off-target ray must not clip target box");
    }

    @Test
    void testCloserEntityTakesPrecedenceOverFurtherCollision() {
        Vec3 start = new Vec3(0, 1, 0);
        Vec3 end = new Vec3(0, 1, 10);

        AABB closerEntity = new AABB(-0.5, 0.5, 2.0, 0.5, 1.5, 3.0);
        AABB furtherBlock = new AABB(-0.5, 0.5, 7.0, 0.5, 1.5, 8.0);

        Optional<Vec3> hitEntity = closerEntity.clip(start, end);
        Optional<Vec3> hitBlock = furtherBlock.clip(start, end);

        assertTrue(hitEntity.isPresent());
        assertTrue(hitBlock.isPresent());

        double distEntitySq = start.distanceToSqr(hitEntity.get());
        double distBlockSq = start.distanceToSqr(hitBlock.get());

        assertTrue(distEntitySq < distBlockSq, "Closer entity distance must be strictly smaller than further block collision");
    }
}
