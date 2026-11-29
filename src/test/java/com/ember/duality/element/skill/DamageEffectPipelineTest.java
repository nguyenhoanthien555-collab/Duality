package com.ember.duality.element.skill;

import com.ember.duality.element.skill.effect.DamageEffect;
import com.ember.duality.element.skill.effect.SkillEffect;
import com.ember.duality.element.skill.effect.SkillEffectPipeline;
import com.ember.duality.element.skill.effect.SkillEffectType;
import com.ember.duality.element.skill.target.TargetMode;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DamageEffectPipelineTest {

    private static final ResourceLocation FIRE_CHARM_SKILL = new ResourceLocation("duality", "fireball");
    private static final ResourceLocation FIRE_ELEMENT = new ResourceLocation("duality", "fire");

    @Test
    void testDamageEffectProperties() {
        DamageEffect effect = new DamageEffect(12.5);
        assertEquals(SkillEffectType.DAMAGE, effect.getType());
        assertEquals(12.5, effect.getBaseDamage());

        DamageEffect zeroEffect = new DamageEffect(-5.0);
        assertEquals(0.0, zeroEffect.getBaseDamage());
    }

    @Test
    void testPipelineSequencing() {
        DamageEffect dmg = new DamageEffect(10.0);
        SkillEffectPipeline pipeline = new SkillEffectPipeline(List.of(dmg));

        assertEquals(1, pipeline.getEffects().size());
        assertEquals(SkillEffectType.DAMAGE, pipeline.getEffects().get(0).getType());
    }

    @Test
    void testSkillBuilderWithDamage() {
        ElementSkill skill = new ElementSkillBuilder(FIRE_CHARM_SKILL)
                .elementId(FIRE_ELEMENT)
                .displayName(Component.literal("Fireball"))
                .description(Component.literal("Launches a fireball"))
                .baseDamage(8.0)
                .range(24.0)
                .targetMode(TargetMode.PROJECTILE)
                .projectile(true)
                .addEffect(new DamageEffect(8.0))
                .build();

        assertNotNull(skill);
        assertEquals(8.0, skill.getBaseDamage());
        assertEquals(TargetMode.PROJECTILE, skill.getTargetMode());
        assertTrue(skill.isProjectile());
        assertEquals(1, skill.getPipeline().getEffects().size());
        assertEquals(SkillEffectType.DAMAGE, skill.getPipeline().getEffects().get(0).getType());
    }
}
