package com.ember.duality.element.combat;

import com.ember.duality.element.combat.client.ClientCombatFeedback;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Network packet synchronizing combat popups (damage numbers, crit popups, reaction names) to tracking clients.
 */
public record S2CCombatPopupPacket(
        int entityId,
        String text,
        int typeOrdinal,
        float value,
        double x,
        double y,
        double z
) {

    public static void encode(S2CCombatPopupPacket pkt, FriendlyByteBuf buf) {
        buf.writeInt(pkt.entityId);
        buf.writeUtf(pkt.text, 64);
        buf.writeInt(pkt.typeOrdinal);
        buf.writeFloat(pkt.value);
        buf.writeDouble(pkt.x);
        buf.writeDouble(pkt.y);
        buf.writeDouble(pkt.z);
    }

    public static S2CCombatPopupPacket decode(FriendlyByteBuf buf) {
        return new S2CCombatPopupPacket(
                buf.readInt(),
                buf.readUtf(64),
                buf.readInt(),
                buf.readFloat(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble()
        );
    }

    public static void handle(S2CCombatPopupPacket pkt, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientCombatFeedback.handlePopup(pkt)));
        ctx.setPacketHandled(true);
    }
}
