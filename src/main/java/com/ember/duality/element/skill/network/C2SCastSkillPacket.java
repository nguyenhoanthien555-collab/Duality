package com.ember.duality.element.skill.network;

import com.ember.duality.element.skill.controller.PlayerSkillController;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client-to-Server network packet triggered when an Element Charm cast keybind (G or H) is pressed
 * or released. The server rejects any slot index that does not address a Charm slot.
 */
public record C2SCastSkillPacket(
        int slotIndex,
        boolean isRelease,
        int chargeTicks
) {

    public static void encode(C2SCastSkillPacket pkt, FriendlyByteBuf buf) {
        buf.writeInt(pkt.slotIndex);
        buf.writeBoolean(pkt.isRelease);
        buf.writeInt(pkt.chargeTicks);
    }

    public static C2SCastSkillPacket decode(FriendlyByteBuf buf) {
        return new C2SCastSkillPacket(
                buf.readInt(),
                buf.readBoolean(),
                buf.readInt()
        );
    }

    public static void handle(C2SCastSkillPacket pkt, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player != null) {
                PlayerSkillController.handleCastInput(player, pkt.slotIndex(), pkt.isRelease(), pkt.chargeTicks());
            }
        });
        ctx.setPacketHandled(true);
    }
}
