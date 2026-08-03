package com.ember.duality.network;

import com.ember.duality.client.gui.DiscoveryNotificationOverlay;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Server-to-Client packet for displaying subtle Duality discovery notifications.
 */
public class S2CDiscoveryNotificationPacket {

    private final String title;
    private final String subtitle;
    private final int color;

    public S2CDiscoveryNotificationPacket(String title, String subtitle, int color) {
        this.title = title;
        this.subtitle = subtitle;
        this.color = color;
    }

    public static void encode(S2CDiscoveryNotificationPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.title);
        buf.writeUtf(msg.subtitle);
        buf.writeInt(msg.color);
    }

    public static S2CDiscoveryNotificationPacket decode(FriendlyByteBuf buf) {
        return new S2CDiscoveryNotificationPacket(buf.readUtf(), buf.readUtf(), buf.readInt());
    }

    public static void handle(S2CDiscoveryNotificationPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                    DiscoveryNotificationOverlay.showNotification(msg.title, msg.subtitle, msg.color)
            );
        });
        ctx.get().setPacketHandled(true);
    }
}
