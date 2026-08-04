package com.ember.duality.element.skill.effect;

import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillContext;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;

/**
 * Skill effect playing audio sound events at target entity location.
 */
public final class SoundEffect implements SkillEffect {

    private final ResourceLocation soundId;
    private final float volume;
    private final float pitch;

    public SoundEffect(ResourceLocation soundId, float volume, float pitch) {
        this.soundId = soundId;
        this.volume = Math.max(0.0f, volume);
        this.pitch = Math.max(0.1f, pitch);
    }

    public ResourceLocation getSoundId() { return soundId; }
    public float getVolume() { return volume; }
    public float getPitch() { return pitch; }

    @Nonnull
    @Override
    public SkillEffectType getType() {
        return SkillEffectType.SOUND;
    }

    @Override
    public boolean execute(@Nonnull ElementSkillContext context, @Nonnull ElementSkill skill, @Nonnull LivingEntity target) {
        ResourceLocation id = soundId != null ? soundId : skill.getSoundId();
        if (id == null) return true;

        SoundEvent event = BuiltInRegistries.SOUND_EVENT.get(id);
        if (event != null) {
            double x = target != null ? target.getX() : context.position().x;
            double y = target != null ? target.getY() : context.position().y;
            double z = target != null ? target.getZ() : context.position().z;
            context.level().playSound(null, x, y, z, event, SoundSource.PLAYERS, volume, pitch);
        }
        return true;
    }
}
