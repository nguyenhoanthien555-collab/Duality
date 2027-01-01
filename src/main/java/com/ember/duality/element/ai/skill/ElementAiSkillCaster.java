package com.ember.duality.element.ai.skill;

import com.ember.duality.Duality;
import com.ember.duality.element.ai.skill.loader.SkillAiLoader;
import com.ember.duality.element.ai.skill.loader.SkillAiProfile;
import com.ember.duality.element.debug.ElementProfiler;
import com.ember.duality.element.skill.ElementSkillContext;
import com.ember.duality.element.skill.ElementSkillExecutor;
import com.ember.duality.element.skill.ElementSkillResult;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Server-side AI tick hook evaluating mob Skill AI decisions and triggering actual in-game skill executions.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class ElementAiSkillCaster {

    private ElementAiSkillCaster() {}

    @SubscribeEvent
    public static void onMobTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || !(entity instanceof Mob mob)) return;

        // Safeguard: Hostile mobs are NOT skill users; only Players and explicit Bosses cast skills
        if (!com.ember.duality.element.skill.ElementSkillUser.isSkillUser(mob)) return;

        if (mob.getTarget() == null || !mob.getTarget().isAlive()) return;

        // Evaluate at most every 160 ticks (8s) for living mobs with a target
        if (mob.tickCount % 160 != 0) return;

        try (var scope = ElementProfiler.profile(ElementProfiler.Operation.SKILL_AI)) {
            ResourceLocation mobId = ForgeRegistries.ENTITY_TYPES.getKey(mob.getType());
            ResourceLocation profileId = mobId != null ? mobId : new ResourceLocation("duality", "zombie");
            SkillAiProfile profile = SkillAiLoader.getProfile(profileId);

            ElementSkillContext context = ElementSkillContext.of(mob, mob.getTarget());
            ElementSkillDecision decision = ElementSkillBrain.evaluateAndSelect(mob, context, profile);

            if (decision != null && decision.score() > 0.5) {
                ElementSkillResult result = ElementSkillExecutor.executeSkill(decision.skill().getId(), context);
                if (result.success()) {
                    ElementSkillMemory.recordSuccess(mob.getUUID(), decision.skill().getId(), mob.level().getGameTime());
                } else {
                    ElementSkillMemory.recordFailure(mob.getUUID(), decision.skill().getId(), mob.level().getGameTime());
                }
            }
        }
    }
}
