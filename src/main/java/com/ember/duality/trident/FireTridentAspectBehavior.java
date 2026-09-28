package com.ember.duality.trident;

import com.ember.duality.Duality;
import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementApplication;
import com.ember.duality.element.ElementIds;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** Applies the canonical Fire affliction after a validated Emberheart strike. */
public final class FireTridentAspectBehavior implements TridentAspectBehavior {

    public static final FireTridentAspectBehavior INSTANCE = new FireTridentAspectBehavior();

    public static final int FIRE_INTENSITY = 1;
    public static final int FIRE_DURATION_TICKS = 100;
    public static final ResourceLocation FIRE_TRIDENT_ABILITY_ID =
            new ResourceLocation(Duality.MOD_ID, "primordial_trident_fire");

    private FireTridentAspectBehavior() {}

    @Override
    public void onHit(ServerPlayer owner, LivingEntity target) {
        ElementAPI.apply(ElementApplication.fromAbility(
                target,
                ElementIds.FIRE,
                FIRE_INTENSITY,
                FIRE_DURATION_TICKS,
                owner,
                FIRE_TRIDENT_ABILITY_ID));
    }
}
