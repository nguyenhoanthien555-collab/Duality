package com.ember.duality.element.combat;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;

/**
 * Audio sound configuration for skill cast, projectile flight, hit impact, and looping sounds.
 */
public record SkillSoundData(
        @Nullable ResourceLocation castSound,
        @Nullable ResourceLocation travelSound,
        @Nullable ResourceLocation impactSound,
        @Nullable ResourceLocation loopSound
) {
    public static final SkillSoundData EMPTY = new SkillSoundData(null, null, null, null);
}
