package com.ember.duality.api.element;

import com.ember.duality.api.element.event.ResistanceChangedApiEvent;
import com.ember.duality.element.resistance.ResistanceManager;
import com.ember.duality.element.resistance.ResistanceProfile;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.MinecraftForge;

import javax.annotation.Nonnull;

/**
 * Public static facade API for managing entity resistance profiles and calculating damage multipliers.
 */
public final class ResistanceApi {

    private ResistanceApi() {}

    @Nonnull
    public static ResistanceProfile getProfile(@Nonnull LivingEntity target) {
        if (target == null) return ResistanceProfile.DEFAULT;
        return ResistanceManager.getProfile(target);
    }

    public static void setProfile(@Nonnull LivingEntity target, @Nonnull ResistanceProfile profile) {
        if (target == null || target.level().isClientSide()) return;
        ResistanceProfile prev = ResistanceManager.getProfile(target);
        ResistanceManager.setProfile(target, profile);
        MinecraftForge.EVENT_BUS.post(new ResistanceChangedApiEvent(target, prev, profile));
    }

    public static float calculateMultiplier(@Nonnull LivingEntity target, @Nonnull ResourceLocation elementOrReactionId) {
        if (target == null || elementOrReactionId == null) return 1.0f;
        return ResistanceManager.calculateMultiplier(target, elementOrReactionId);
    }
}
