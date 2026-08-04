package com.ember.duality.api.element;

import com.ember.duality.element.ai.skill.*;
import com.ember.duality.element.ai.skill.loader.SkillAiProfile;
import com.ember.duality.element.projectile.ProjectileDefinition;
import com.ember.duality.element.projectile.ProjectileEvents;
import com.ember.duality.element.projectile.ProjectileRegistry;
import com.ember.duality.element.projectile.SkillProjectile;
import com.ember.duality.element.skill.*;
import com.ember.duality.element.skill.effect.SkillEffect;
import com.ember.duality.element.skill.effect.SkillEffectPipeline;
import com.ember.duality.element.skill.effect.SkillEffectRegistry;
import com.ember.duality.element.skill.effect.SkillExecutionReport;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.MinecraftForge;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Public developer API gateway for registering elemental skills, custom effects, projectiles, Skill AI evaluation, and decision management.
 */
public final class ElementSkillApi {

    private ElementSkillApi() {}

    public static void registerSkill(@Nonnull ElementSkill skill) {
        ElementSkillRegistry.register(skill);
    }

    public static boolean removeSkill(@Nonnull ResourceLocation skillId) {
        return ElementSkillRegistry.remove(skillId);
    }

    @Nullable
    public static ElementSkill getSkill(@Nonnull ResourceLocation skillId) {
        return ElementSkillRegistry.lookup(skillId);
    }

    @Nonnull
    public static Collection<ElementSkill> getSkills() {
        return ElementSkillRegistry.getAll();
    }

    public static void registerEffect(@Nonnull ResourceLocation id, @Nonnull SkillEffect effect) {
        SkillEffectRegistry.register(id, effect);
    }

    @Nullable
    public static SkillEffect getEffect(@Nonnull ResourceLocation id) {
        return SkillEffectRegistry.lookup(id);
    }

    public static void registerProjectile(@Nonnull ProjectileDefinition def) {
        ProjectileRegistry.register(def);
    }

    @Nullable
    public static ProjectileDefinition getProjectile(@Nonnull ResourceLocation id) {
        return ProjectileRegistry.lookup(id);
    }

    @Nonnull
    public static Collection<ProjectileDefinition> getProjectiles() {
        return ProjectileRegistry.getAll();
    }

    public static boolean spawnProjectile(@Nonnull ResourceLocation projectileId, @Nonnull LivingEntity caster, @Nullable ElementSkill skill) {
        Objects.requireNonNull(projectileId, "Projectile ID cannot be null");
        Objects.requireNonNull(caster, "Caster cannot be null");

        if (caster.level().isClientSide()) return false;

        ProjectileDefinition def = ProjectileRegistry.lookup(projectileId);
        if (def == null) return false;

        SkillProjectile projectile = new SkillProjectile(caster.level(), caster, def, skill);
        if (MinecraftForge.EVENT_BUS.post(new ProjectileEvents.ProjectileSpawnEvent(projectile))) return false;

        return caster.level().addFreshEntity(projectile);
    }

    // Skill AI Public API Extensions
    @Nonnull
    public static List<ElementSkillScore> evaluateSkills(@Nonnull LivingEntity caster, @Nonnull ElementSkillContext context, @Nonnull SkillAiProfile profile) {
        return ElementSkillEvaluator.evaluateAll(caster, context, profile);
    }

    @Nullable
    public static ElementSkillDecision chooseSkill(@Nonnull LivingEntity caster, @Nonnull ElementSkillContext context, @Nonnull SkillAiProfile profile) {
        return ElementSkillBrain.evaluateAndSelect(caster, context, profile);
    }

    public static void forceSkill(@Nonnull UUID uuid, @Nonnull ElementSkillDecision decision) {
        ElementSkillBrain.forceSkill(uuid, decision);
    }

    @Nonnull
    public static ElementSkillMemory.MemoryEntry getSkillMemory(@Nonnull UUID uuid, @Nonnull ResourceLocation skillId) {
        return ElementSkillMemory.getMemory(uuid, skillId);
    }

    @Nullable
    public static ElementSkillDecision getCurrentDecision(@Nonnull UUID uuid) {
        return ElementSkillBrain.getCurrentDecision(uuid);
    }

    @Nonnull
    public static SkillExecutionReport executePipeline(
            @Nonnull SkillEffectPipeline pipeline,
            @Nonnull ElementSkillContext context,
            @Nonnull ElementSkill skill,
            @Nonnull List<LivingEntity> targets
    ) {
        Objects.requireNonNull(pipeline, "Pipeline cannot be null");
        return pipeline.execute(context, skill, targets);
    }

    @Nonnull
    public static ElementSkillResult castSkill(@Nonnull ResourceLocation skillId, @Nonnull ElementSkillContext context) {
        return ElementSkillExecutor.executeSkill(skillId, context);
    }

    public static boolean isOnCooldown(@Nonnull LivingEntity entity, @Nonnull ResourceLocation skillId) {
        return ElementSkillCooldownManager.isOnCooldown(entity, skillId);
    }

    public static void setCooldown(@Nonnull LivingEntity entity, @Nonnull ResourceLocation skillId, int ticks) {
        ElementSkillCooldownManager.setCooldown(entity, skillId, ticks);
    }
}
