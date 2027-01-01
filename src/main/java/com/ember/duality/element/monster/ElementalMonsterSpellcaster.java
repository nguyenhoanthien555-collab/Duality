package com.ember.duality.element.monster;

import com.ember.duality.Duality;
import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.ElementalMonsterCapability;
import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillContext;
import com.ember.duality.element.skill.ElementSkillCooldownManager;
import com.ember.duality.element.skill.ElementSkillExecutor;
import com.ember.duality.element.skill.ElementSkillRegistry;
import com.ember.duality.element.skill.ElementSkillResult;
import com.ember.duality.element.skill.ElementSkillUser;
import com.ember.duality.registry.ModItems;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Server-side cast path for an Elemental Monster.
 *
 * <p>Not a spell engine. Every cast is handed to {@link ElementSkillExecutor}, the existing skill runtime,
 * with the same {@link ElementSkillContext} shape a player cast uses; this class only decides <i>whether</i>
 * a cast may happen and applies the monster's cooldown penalty afterwards.
 *
 * <p>Cooldowns live in {@link ElementSkillCooldownManager}, which is already entity-agnostic. No second
 * cooldown store exists.
 */
public final class ElementalMonsterSpellcaster {

    /** Why a cast attempt was refused. {@link #NONE} means every check passed. */
    public enum CastRejection {
        NONE,
        INVALID_CASTER,
        CASTER_NOT_ELIGIBLE,
        NO_SPELLCASTING_PERMISSION,
        SPELL_NOT_FOUND,
        ELEMENT_MISMATCH,
        ON_COOLDOWN,
        INVALID_TARGET,
        TARGET_NOT_ELIGIBLE,
        NO_LINE_OF_SIGHT;

        public boolean allowed() {
            return this == NONE;
        }
    }

    private ElementalMonsterSpellcaster() {}

    /**
     * The spell a monster of {@code elementId} casts: that element's Basic Charm skill.
     *
     * <p>Read from {@link ModItems#getBasicCharmSkill}, the registry that already owns the element-to-Charm
     * mapping, so a Fire Monster casts whatever the Fire Basic Charm casts and the two can never disagree.
     */
    @Nullable
    public static ResourceLocation resolveSpell(@Nullable ResourceLocation elementId) {
        return ModItems.getBasicCharmSkill(elementId);
    }

    /**
     * Runs the nine cast validations in order and reports the first failure.
     *
     * <p>Server-authoritative and side-effect free: nothing here mutates the monster, the target or the
     * cooldown store, so it is safe to call speculatively and it can be asserted directly in a test.
     */
    @Nonnull
    public static CastRejection validate(@Nullable LivingEntity caster, @Nullable LivingEntity target,
                                         @Nullable ResourceLocation skillId) {
        // 1. Caster valid
        if (caster == null || caster.isRemoved() || caster.level().isClientSide()) {
            return CastRejection.INVALID_CASTER;
        }

        // 2. Caster alive and eligible
        ElementalMonsterCapability cap = ElementalMonsterApi.get(caster).orElse(null);
        if (!caster.isAlive() || cap == null || !cap.hasElement()) {
            return CastRejection.CASTER_NOT_ELIGIBLE;
        }

        // 3. Spellcasting permission: capability flag, Epic/Legendary rarity, and the master switch
        if (!ElementSkillUser.isMonsterSkillUser(caster)) {
            return CastRejection.NO_SPELLCASTING_PERMISSION;
        }

        // 4. Spell exists
        if (skillId == null) return CastRejection.SPELL_NOT_FOUND;
        ElementSkill skill = ElementSkillRegistry.lookup(skillId);
        if (skill == null) return CastRejection.SPELL_NOT_FOUND;

        // 5. Spell element matches the monster's element
        if (!matchesElement(skill, cap.getElementId())) {
            return CastRejection.ELEMENT_MISMATCH;
        }

        // 6. Cooldown allows the cast
        if (ElementSkillCooldownManager.isOnCooldown(caster, skillId)) {
            return CastRejection.ON_COOLDOWN;
        }

        // 7. Target valid
        if (target == null || target.isRemoved() || target == caster
                || target.level() != caster.level()) {
            return CastRejection.INVALID_TARGET;
        }

        // 8. Target eligible
        if (!isTargetEligible(caster, target, skill)) {
            return CastRejection.TARGET_NOT_ELIGIBLE;
        }

        // 9. Line of sight
        if (!caster.hasLineOfSight(target)) {
            return CastRejection.NO_LINE_OF_SIGHT;
        }

        return CastRejection.NONE;
    }

    /**
     * Whether a skill's element is the monster's own element (§8).
     *
     * <p>An exact match, both ways strict: a skill with no element and a monster with no element are both
     * refused, because "neither has an element" is not the same as "their elements agree". Named separately
     * from {@link #validate} so this one rule can be asserted on its own.
     */
    public static boolean matchesElement(@Nullable ElementSkill skill, @Nullable ResourceLocation monsterElement) {
        if (skill == null || monsterElement == null) return false;
        ResourceLocation skillElement = skill.getElementId();
        return skillElement != null && skillElement.equals(monsterElement);
    }

    /**
     * Whether a target may legally be cast at: alive, not a spectator, not invulnerable, and inside the
     * spell's authored range.
     */
    public static boolean isTargetEligible(@Nonnull LivingEntity caster, @Nullable LivingEntity target,
                                           @Nonnull ElementSkill skill) {
        if (target == null || !target.isAlive() || target.isInvulnerable()) return false;
        if (target instanceof Player player && player.isSpectator()) return false;
        double range = skill.getRange() > 0.0 ? skill.getRange() : 16.0;
        return caster.distanceToSqr(target) <= range * range;
    }

    /**
     * Attempts one cast, returning why it was refused or {@link CastRejection#NONE} on success.
     *
     * <p>The order matters. Validation runs first and mutates nothing. Only once it passes does the monster
     * turn to face the target's position <i>as it was at this instant</i> — that turn is what makes the
     * snapshot authoritative, because the skill runtime derives a projectile's velocity from the caster's
     * facing exactly once, at spawn. The target is deliberately passed as {@code null} to the context, the
     * same way a player's charm cast does: that routes a PROJECTILE skill down the launch-only branch, so
     * the spell travels and the target can walk out of it. Nothing re-aims after launch, there is no homing,
     * and no parallel projectile system exists.
     */
    @Nonnull
    public static CastRejection tryCast(@Nullable Mob mob) {
        if (mob == null) return CastRejection.INVALID_CASTER;

        ResourceLocation elementId = ElementalMonsterApi.getElement(mob);
        ResourceLocation skillId = resolveSpell(elementId);
        LivingEntity target = mob.getTarget();

        CastRejection rejection = validate(mob, target, skillId);
        if (!rejection.allowed()) return rejection;

        ElementSkill skill = ElementSkillRegistry.lookup(skillId);
        if (skill == null) return CastRejection.SPELL_NOT_FOUND;

        // Cast-time position snapshot. Read once, here, and never consulted again.
        Vec3 snapshot = target.getEyePosition();
        mob.lookAt(EntityAnchorArgument.Anchor.EYES, snapshot);
        mob.setYHeadRot(mob.getYRot());

        ElementSkillContext context = ElementSkillContext.of(mob, null);
        ElementSkillResult result = ElementSkillExecutor.executeSkill(skillId, context);
        if (!result.success()) {
            return CastRejection.SPELL_NOT_FOUND;
        }

        applyMonsterCooldown(mob, skill);
        ElementalMonsterApi.get(mob).ifPresent(cap -> cap.setLastCastTick(mob.level().getGameTime()));

        Duality.LOGGER.debug("[ElementalMonster] {} cast {} (element={})",
                mob.getName().getString(), skillId, elementId);
        return CastRejection.NONE;
    }

    /**
     * Replaces the cooldown the executor just set with the monster's longer one.
     *
     * <p>Re-setting rather than pre-setting is what keeps "the cooldown starts when the spell resolves"
     * true: {@link ElementSkillExecutor} already sets it at resolution — the same tick for an instant cast,
     * the release tick for a channel — and this scales that one authoritative value. A cast that failed
     * never reaches here, so a failed cast never charges a cooldown.
     */
    public static void applyMonsterCooldown(@Nonnull LivingEntity caster, @Nonnull ElementSkill skill) {
        int base = skill.getCooldownTicks();
        if (base <= 0) return;
        int scaled = monsterCooldownTicks(base, ElementalMonsterApi.getCooldownMultiplier(caster));
        ElementSkillCooldownManager.setCooldown(caster, skill, scaled);
    }

    /** Hard minimum cooldown enforced for any elemental monster spell cast (8.0s). */
    public static final int MIN_MONSTER_COOLDOWN_TICKS = 160;

    /**
     * The monster cooldown for a spell whose player cooldown is {@code baseTicks}.
     *
     * <p>Rounds up, floors at the base, and enforces {@link #MIN_MONSTER_COOLDOWN_TICKS} so no monster
     * tier or low-cooldown spell can ever spam faster than 8 seconds between casts.
     */
    public static int monsterCooldownTicks(int baseTicks, float multiplier) {
        if (baseTicks <= 0) return 0;
        float effective = Math.max(1.0f, multiplier);
        int scaled = Math.max(baseTicks, (int) Math.ceil(baseTicks * (double) effective));
        return Math.max(MIN_MONSTER_COOLDOWN_TICKS, scaled);
    }

    /** The configured monster cooldown multiplier, or the capability default when config is unavailable. */
    public static float configuredCooldownMultiplier() {
        if (ElementConfig.monsterCooldownMultiplier == null) {
            return ElementalMonsterCapability.DEFAULT_COOLDOWN_MULTIPLIER;
        }
        return Math.max(1.0f, ElementConfig.monsterCooldownMultiplier.get().floatValue());
    }
}
