package com.ember.duality.element.ai.behavior;

import net.minecraft.resources.ResourceLocation;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Built-in behavior profiles defining standard combat archetypes (AGGRESSIVE, DEFENSIVE, BALANCED, SUPPORT, BERSERKER, BOSS).
 */
public final class BuiltInBehaviorProfiles {

    private static final Map<ResourceLocation, ElementBehaviorProfile> PROFILES = new LinkedHashMap<>();

    public static final ElementBehaviorProfile AGGRESSIVE = register(
            new ElementBehaviorProfile.Builder(new ResourceLocation("duality", "aggressive"))
                    .reactionPriority(2.5f)
                    .damagePriority(3.0f)
                    .resistanceAvoidance(1.0f)
                    .cooldownUsage(0.8f)
                    .comboPreservation(1.5f)
                    .randomness(0.1f)
                    .retreatThreshold(0.1f)
                    .build()
    );

    public static final ElementBehaviorProfile DEFENSIVE = register(
            new ElementBehaviorProfile.Builder(new ResourceLocation("duality", "defensive"))
                    .reactionPriority(1.5f)
                    .damagePriority(1.0f)
                    .resistanceAvoidance(3.0f)
                    .cooldownUsage(1.5f)
                    .comboPreservation(2.0f)
                    .randomness(0.2f)
                    .retreatThreshold(0.4f)
                    .build()
    );

    public static final ElementBehaviorProfile BALANCED = register(
            new ElementBehaviorProfile.Builder(new ResourceLocation("duality", "balanced"))
                    .reactionPriority(2.0f)
                    .damagePriority(2.0f)
                    .resistanceAvoidance(2.0f)
                    .cooldownUsage(1.0f)
                    .comboPreservation(1.5f)
                    .randomness(0.2f)
                    .retreatThreshold(0.25f)
                    .build()
    );

    public static final ElementBehaviorProfile SUPPORT = register(
            new ElementBehaviorProfile.Builder(new ResourceLocation("duality", "support"))
                    .reactionPriority(1.0f)
                    .damagePriority(0.8f)
                    .resistanceAvoidance(2.5f)
                    .cooldownUsage(2.0f)
                    .comboPreservation(2.5f)
                    .randomness(0.3f)
                    .retreatThreshold(0.5f)
                    .build()
    );

    public static final ElementBehaviorProfile BERSERKER = register(
            new ElementBehaviorProfile.Builder(new ResourceLocation("duality", "berserker"))
                    .reactionPriority(3.0f)
                    .damagePriority(4.0f)
                    .resistanceAvoidance(0.2f)
                    .cooldownUsage(0.5f)
                    .comboPreservation(1.0f)
                    .randomness(0.4f)
                    .retreatThreshold(0.0f)
                    .build()
    );

    public static final ElementBehaviorProfile BOSS = register(
            new ElementBehaviorProfile.Builder(new ResourceLocation("duality", "boss"))
                    .reactionPriority(3.5f)
                    .damagePriority(3.5f)
                    .resistanceAvoidance(3.0f)
                    .cooldownUsage(0.8f)
                    .comboPreservation(3.0f)
                    .randomness(0.05f)
                    .retreatThreshold(0.05f)
                    .build()
    );

    private BuiltInBehaviorProfiles() {}

    private static ElementBehaviorProfile register(ElementBehaviorProfile profile) {
        PROFILES.put(profile.getId(), profile);
        return profile;
    }

    public static ElementBehaviorProfile get(ResourceLocation id) {
        return PROFILES.getOrDefault(id, BALANCED);
    }

    public static Collection<ElementBehaviorProfile> getAll() {
        return Collections.unmodifiableCollection(PROFILES.values());
    }
}
