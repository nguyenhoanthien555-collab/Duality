package com.ember.duality.network;

import com.ember.duality.client.ClientPacketHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class RelicWhisperPacket {

    private final String message;

    public RelicWhisperPacket(String message) {
        this.message = message;
    }

    public String getMessage() {
        return message;
    }

    public static void encode(RelicWhisperPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.message);
    }

    public static RelicWhisperPacket decode(FriendlyByteBuf buf) {
        return new RelicWhisperPacket(buf.readUtf());
    }

    public static void handle(RelicWhisperPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandler.handleRelicWhisper(msg));
        });
        ctx.get().setPacketHandled(true);
    }
}
