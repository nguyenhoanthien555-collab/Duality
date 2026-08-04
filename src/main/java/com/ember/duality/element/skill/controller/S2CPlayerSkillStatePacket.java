package com.ember.duality.element.skill.controller;

import com.ember.duality.element.skill.client.ClientSkillData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Network packet synchronizing player skill state (Mana, Ultimate Energy, Cast State, Active Vision) to the client.
 */
public record S2CPlayerSkillStatePacket(
        String visionId,
        int castStateOrdinal,
        double currentMana,
        double maxMana,
        double ultimateEnergy
) {

    public static void encode(S2CPlayerSkillStatePacket pkt, FriendlyByteBuf buf) {
        buf.writeUtf(pkt.visionId, 64);
        buf.writeInt(pkt.castStateOrdinal);
        buf.writeDouble(pkt.currentMana);
        buf.writeDouble(pkt.maxMana);
        buf.writeDouble(pkt.ultimateEnergy);
    }

    public static S2CPlayerSkillStatePacket decode(FriendlyByteBuf buf) {
        return new S2CPlayerSkillStatePacket(
                buf.readUtf(64),
                buf.readInt(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble()
        );
    }

    public static void handle(S2CPlayerSkillStatePacket pkt, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientSkillData.updatePlayerState(pkt)));
        ctx.setPacketHandled(true);
    }
}
