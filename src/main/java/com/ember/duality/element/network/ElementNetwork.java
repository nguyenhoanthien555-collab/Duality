package com.ember.duality.element.network;

import com.ember.duality.network.ModNetwork;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.PacketDistributor;

import javax.annotation.Nonnull;
import java.util.Objects;

/**
 * Thread-safe network wrapper for dispatching elemental system packets across client/server boundaries.
 */
public final class ElementNetwork {

    private ElementNetwork() {}

    public static void sendTracking(@Nonnull Entity entity, @Nonnull Object packet) {
        Objects.requireNonNull(entity, "Entity cannot be null in sendTracking");
        Objects.requireNonNull(packet, "Packet cannot be null in sendTracking");
        if (!entity.level().isClientSide()) {
            ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> entity), packet);
        }
    }

    public static void sendTrackingAndSelf(@Nonnull Entity entity, @Nonnull Object packet) {
        Objects.requireNonNull(entity, "Entity cannot be null in sendTrackingAndSelf");
        Objects.requireNonNull(packet, "Packet cannot be null in sendTrackingAndSelf");
        if (!entity.level().isClientSide()) {
            ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> entity), packet);
        }
    }

    public static void sendPlayer(@Nonnull ServerPlayer player, @Nonnull Object packet) {
        Objects.requireNonNull(player, "Player cannot be null in sendPlayer");
        Objects.requireNonNull(packet, "Packet cannot be null in sendPlayer");
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    public static void broadcast(@Nonnull Level level, @Nonnull Object packet) {
        Objects.requireNonNull(level, "Level cannot be null in broadcast");
        Objects.requireNonNull(packet, "Packet cannot be null in broadcast");
        if (!level.isClientSide()) {
            ModNetwork.CHANNEL.send(PacketDistributor.DIMENSION.with(level::dimension), packet);
        }
    }
}
