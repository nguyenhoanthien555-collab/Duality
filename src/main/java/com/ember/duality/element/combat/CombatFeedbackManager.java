package com.ember.duality.element.combat;

import com.ember.duality.network.ModNetwork;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

import javax.annotation.Nonnull;

/**
 * Server and Client combat feedback manager handling Hit Stop, Camera Shake hooks, and Combat Popup broadcasts.
 */
public final class CombatFeedbackManager {

    private CombatFeedbackManager() {}

    public enum PopupType {
        DAMAGE,
        CRITICAL,
        REACTION,
        /**
         * A kill that a mechanic decided rather than damage: Soulreaper's execute.
         *
         * <p>Appended, never inserted. {@link S2CCombatPopupPacket} puts this enum on the wire as an ordinal, so
         * adding a constant anywhere but the end would silently renumber the three above it.
         */
        EXECUTE
    }

    public static void applyHitStop(@Nonnull LivingEntity target, int ticks) {
        // Freeze target briefly on server/client tick
        target.invulnerableTime = Math.max(target.invulnerableTime, ticks);
    }

    public static void broadcastCombatPopup(
            @Nonnull LivingEntity target,
            @Nonnull String text,
            @Nonnull PopupType type,
            double value
    ) {
        if (target.level().isClientSide()) return;
        Vec3 pos = target.position().add(0, target.getBbHeight() * 0.8, 0);
        S2CCombatPopupPacket packet = new S2CCombatPopupPacket(target.getId(), text, type.ordinal(), (float) value, pos.x, pos.y, pos.z);
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> target), packet);
    }
}
