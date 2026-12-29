package com.ember.duality.element.resistance;

import com.ember.duality.element.reaction.ReactionDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

/**
 * Data-driven utility class evaluating reaction permissions, element pair blacklists,
 * and calculating layered damage, duration, and intensity based on entity resistance profiles.
 */
public final class ReactionRules {

    private ReactionRules() {}

    /**
     * Whether {@code reaction} is allowed to fire on {@code entity} at all.
     *
     * <p><b>Read this before adding an element to a profile's {@code immunities}.</b> An immunity here is
     * not only "this element's damage does nothing to me" — it is also a veto on <em>every reaction that
     * element takes part in</em>. That is deliberate for a boss whose identity is that a whole polarity
     * cannot touch it, and {@code ender_dragon.json} uses it that way on purpose. It is almost never what
     * an author means for an ordinary mob, and using it there produces the worst possible failure: nothing
     * stops the aura from landing, because {@code ElementManager} does not consult immunity, so the player
     * sees both auras sitting on the target and no reaction, with no feedback explaining why.
     *
     * <p>That is exactly how Fire + Nature stopped producing Burning on a zombie. {@code zombie.json}
     * listed {@code duality:nature} under {@code immunities} to express "plants do little to the undead",
     * and in doing so silently killed four reactions on the most common hostile in the game — Burning,
     * Bloom, Verdance and Blight — while its own {@code damageOverTimeMultiplier} of 1.2 and its Fire
     * vulnerability of 1.5 said the intent was the opposite: a zombie should burn <em>harder</em>. Vanilla
     * fire immunity was never involved; Duality's Burning hurts with {@code damageSources().magic()}, and
     * a zombie is not fire-immune in the first place.
     *
     * <p>So: to weaken an element against a mob, give it an {@code elementMultipliers} entry — the way
     * {@code warden.json} keeps Darkness at 0.2 and {@code zombie.json} now keeps Nature at 0.35. To stop
     * one specific reaction, name it in {@code blockedReactions}. To stop one specific pairing, name it in
     * {@code blockedPairs}. Reach for {@code immunities} only when a whole element genuinely must be inert
     * on that entity, reactions included.
     */
    public static boolean canReact(LivingEntity entity, ReactionDefinition reaction) {
        if (entity == null || reaction == null) return false;

        // Check reaction ID blacklist
        if (ResistanceManager.isReactionBlocked(entity, reaction.getId())) {
            return false;
        }

        // Check element pair blacklist
        if (ResistanceManager.isPairBlacklisted(entity, reaction.getPrimaryElement(), reaction.getSecondaryElement(), reaction.isAllowReverseOrder())) {
            return false;
        }

        // Check immunities to component elements
        if (ResistanceManager.hasImmunity(entity, reaction.getPrimaryElement()) ||
            ResistanceManager.hasImmunity(entity, reaction.getSecondaryElement())) {
            return false;
        }

        return true;
    }

    public static boolean canConsume(LivingEntity entity, ResourceLocation elementId) {
        if (entity == null || elementId == null) return false;
        return !ResistanceManager.hasImmunity(entity, elementId);
    }

    public static boolean canApplyEffects(LivingEntity entity, ReactionDefinition reaction) {
        return canReact(entity, reaction);
    }

    public static boolean canDealDamage(LivingEntity entity, ResourceLocation elementId) {
        if (entity == null || elementId == null) return false;
        return ResistanceManager.calculateReactionMultiplier(entity, elementId) > 0.0f;
    }

    public static float calculateDamage(LivingEntity entity, ResourceLocation elementId, float baseDamage) {
        if (entity == null || baseDamage <= 0.0f) return 0.0f;
        float mult = ResistanceManager.calculateReactionMultiplier(entity, elementId);
        return Math.min(10000.0f, Math.max(0.0f, baseDamage * mult));
    }

    public static int calculateDuration(LivingEntity entity, ResourceLocation elementId, int baseDuration) {
        if (entity == null || baseDuration <= 0) return 0;
        float mult = ResistanceManager.calculateReactionMultiplier(entity, elementId);
        return (int) Math.min(72000.0f, Math.max(0.0f, baseDuration * mult));
    }

    public static int calculateIntensity(LivingEntity entity, ResourceLocation elementId, int baseIntensity) {
        if (entity == null || baseIntensity <= 0) return 0;
        float mult = ResistanceManager.calculateReactionMultiplier(entity, elementId);
        return (int) Math.min(100.0f, Math.max(0.0f, baseIntensity * mult));
    }
}
