package com.ember.duality.equipment.effect.builtin;

import com.ember.duality.Duality;
import com.ember.duality.equipment.effect.EffectParams;
import com.ember.duality.equipment.effect.EquipmentEffect;
import com.ember.duality.equipment.effect.EquipmentEffectContext;
import com.ember.duality.equipment.effect.EquipmentEffectType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import javax.annotation.Nonnull;
import java.util.List;

/**
 * Emits a subtle ambient particle sparkle around the wearer on the equipment poll tick.
 * Used for prestige / trophy Curios such as {@code warden_dragon_trophy}.
 */
public final class AmbientSparkleEffectType implements EquipmentEffectType {

    public static final ResourceLocation ID = new ResourceLocation(Duality.MOD_ID, "ambient_sparkle");
    public static final AmbientSparkleEffectType INSTANCE = new AmbientSparkleEffectType();

    private AmbientSparkleEffectType() {
    }

    @Nonnull
    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public boolean execute(@Nonnull EquipmentEffectContext context, @Nonnull EffectParams params) {
        ServerPlayer wearer = context.wearer();
        if (wearer.isSpectator() || wearer.isInvisible()) {
            return false;
        }
        int count = Math.max(1, Math.min(4, params.getInt("count", 2)));
        String particle = params.getString("particle", "shadow");
        EffectFeedback.burst(context.level(),
                wearer.position().add(0.0, wearer.getBbHeight() * 0.65, 0.0),
                EffectFeedback.particle(particle), count, 0.45);
        return true;
    }

    @Nonnull
    @Override
    public List<Component> describe(@Nonnull EquipmentEffect effect) {
        String label = effect.params().getString("label", "");
        if (label.isEmpty()) {
            return List.of();
        }
        return List.of(EffectDescriptions.benefit(label));
    }
}
