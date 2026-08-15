package com.ember.duality.element.skill;

import com.ember.duality.element.ElementIds;
import com.ember.duality.element.skill.effect.*;
import com.ember.duality.element.skill.target.TargetMode;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Phase 1 & 2 Verification: Proves skill construction, damage pipeline, and elemental application
 * across all 9 elemental charm skills.
 */
class NineElementsSkillExecutionTest {

    record SkillSpec(ResourceLocation skillId, ResourceLocation elementId, double baseDamage, TargetMode mode, boolean isProjectile) {}

    private static final List<SkillSpec> ALL_NINE_SKILLS = List.of(
            new SkillSpec(new ResourceLocation("duality", "fireball"), ElementIds.FIRE, 8.0, TargetMode.PROJECTILE, true),
            new SkillSpec(new ResourceLocation("duality", "water_blade"), ElementIds.WATER, 10.0, TargetMode.PROJECTILE, true),
            new SkillSpec(new ResourceLocation("duality", "rock_spike"), ElementIds.EARTH, 11.0, TargetMode.PROJECTILE, true),
            new SkillSpec(new ResourceLocation("duality", "lightning_strike"), ElementIds.LIGHTNING, 18.0, TargetMode.SINGLE, false),
            new SkillSpec(new ResourceLocation("duality", "thorn_whip"), ElementIds.NATURE, 9.0, TargetMode.PROJECTILE, true),
            new SkillSpec(new ResourceLocation("duality", "ice_spear"), ElementIds.ICE, 12.0, TargetMode.PROJECTILE, true),
            new SkillSpec(new ResourceLocation("duality", "wind_blade"), ElementIds.WIND, 10.0, TargetMode.PROJECTILE, true),
            new SkillSpec(new ResourceLocation("duality", "radiant_beam"), ElementIds.LIGHT, 14.0, TargetMode.PROJECTILE, true),
            new SkillSpec(new ResourceLocation("duality", "void_burst"), ElementIds.DARKNESS, 16.0, TargetMode.AREA, false)
    );

    @Test
    void testAllNineElementalSkillsHavePositiveDirectDamage() {
        for (SkillSpec spec : ALL_NINE_SKILLS) {
            DamageEffect dmg = new DamageEffect(spec.baseDamage());
            ApplyElementEffect apply = new ApplyElementEffect(spec.elementId(), 200, 1);

            ElementSkill skill = new ElementSkillBuilder(spec.skillId())
                    .elementId(spec.elementId())
                    .displayName(Component.literal(spec.skillId().getPath()))
                    .description(Component.literal("Skill " + spec.skillId()))
                    .baseDamage(spec.baseDamage())
                    .range(20.0)
                    .targetMode(spec.mode())
                    .projectile(spec.isProjectile())
                    .instant(true)
                    .addEffect(dmg)
                    .addEffect(apply)
                    .build();

            assertNotNull(skill, "Skill failed to build for " + spec.skillId());
            assertEquals(spec.skillId(), skill.getId());
            assertEquals(spec.elementId(), skill.getElementId());
            assertTrue(skill.getBaseDamage() > 0.0, "Skill base damage must be > 0 for " + spec.skillId());
            assertTrue(skill.isInstant(), "Skill must be instant for active charm casting");
            assertEquals(spec.mode(), skill.getTargetMode());

            List<SkillEffect> effects = skill.getPipeline().getEffects();
            assertEquals(2, effects.size());
            assertTrue(effects.get(0) instanceof DamageEffect);
            assertTrue(effects.get(1) instanceof ApplyElementEffect);

            DamageEffect damageEffect = (DamageEffect) effects.get(0);
            assertEquals(spec.baseDamage(), damageEffect.getBaseDamage());

            ApplyElementEffect applyEffect = (ApplyElementEffect) effects.get(1);
            assertEquals(spec.elementId(), applyEffect.getElementId());
            assertTrue(applyEffect.getDurationTicks() >= 20);
            assertTrue(applyEffect.getIntensity() >= 1);
        }
    }
}
