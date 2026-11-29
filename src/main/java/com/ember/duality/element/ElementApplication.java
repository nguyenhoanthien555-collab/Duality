package com.ember.duality.element;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Objects;

/**
 * One request to put an element on an entity: who, which element, how hard, for how long, and on whose
 * authority.
 *
 * <p>This is the shape every producer of elemental state speaks in — a spell effect, an environmental
 * scan, a monster ability, a potion, another mod. It is deliberately <em>only</em> a description. Applying
 * it goes through {@link ElementAPI#apply(ElementApplication)} into {@link ElementManager}, which remains
 * the single place elemental state is allowed to change. A second pipeline that wrote to
 * {@link ElementStorage} directly would skip the Two-Aura Limit, the priority displacement, the
 * cancellable {@code ElementApplying} event and the dirty-marking that syncs the client — every one of
 * which is a rule the rest of the mod assumes holds.
 *
 * <p>{@code duration} and {@code intensity} of zero mean "the element's own default", resolved by
 * {@link ElementManager} rather than here, so a caller never has to reach into the registry to ask a
 * question the manager is about to answer anyway.
 */
public record ElementApplication(
        @Nonnull LivingEntity target,
        @Nonnull ResourceLocation element,
        int intensity,
        int durationTicks,
        @Nonnull AfflictionSource source
) {
    public ElementApplication {
        Objects.requireNonNull(target, "Target cannot be null");
        Objects.requireNonNull(element, "Element cannot be null");
        source = source == null ? AfflictionSource.unknown() : source;
        intensity = Math.max(0, intensity);
        durationTicks = Math.max(0, durationTicks);
    }

    /** An application attributed to an entity's ability, the shape a spell or monster cast produces. */
    public static ElementApplication fromAbility(@Nonnull LivingEntity target, @Nonnull ResourceLocation element,
                                                int intensity, int durationTicks,
                                                @Nonnull LivingEntity caster, @Nonnull ResourceLocation abilityId) {
        return new ElementApplication(target, element, intensity, durationTicks,
                AfflictionSource.ability(caster.getUUID(), abilityId));
    }

    /**
     * An application attributed to the world rather than to anything that chose to cast it — standing in
     * lava, swimming, being rained on.
     */
    public static ElementApplication fromEnvironment(@Nonnull LivingEntity target, @Nonnull ResourceLocation element,
                                                    int intensity, int durationTicks,
                                                    @Nonnull ResourceLocation environmentId) {
        return new ElementApplication(target, element, intensity, durationTicks,
                AfflictionSource.environment(environmentId));
    }

    /** This application with a different intensity, for a caller that scales one it was handed. */
    public ElementApplication withIntensity(int newIntensity) {
        return new ElementApplication(target, element, newIntensity, durationTicks, source);
    }

    /** This application with a different duration, for the same reason. */
    public ElementApplication withDuration(int newDurationTicks) {
        return new ElementApplication(target, element, intensity, newDurationTicks, source);
    }

    /** True when this application names an element the registry actually knows. */
    public boolean isResolvable() {
        return ElementRegistry.contains(element);
    }

    @Nullable
    public ElementDefinition definition() {
        return ElementRegistry.get(element);
    }
}
