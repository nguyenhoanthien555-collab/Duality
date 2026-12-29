package com.ember.duality.element.skill.controller;

import com.ember.duality.element.skill.client.ClientSkillData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Network packet synchronizing player skill state (Mana, Cast State, live channel progress,
 * and equipped [G] / [H] Charm slot cooldown + skill summary data) to the client.
 *
 * <p>Replaces the dead {@code activeVisionId} / {@code ultimateEnergy} fields on the same packet ID.
 * Coordinator bumps {@code ModNetwork.PROTOCOL_VERSION} when integrating wire changes.
 */
public record S2CPlayerSkillStatePacket(
        int castStateOrdinal,
        double currentMana,
        double maxMana,
        float channelProgress,
        int activeChannelSlot,
        SlotSync slot0,
        SlotSync slot1
) {

    public record SlotSync(
            String skillId,
            String elementId,
            int remainingCooldownTicks,
            int totalCooldownTicks,
            double baseDamage,
            int castTimeTicks,
            boolean isInstant,
            double manaCost,
            String displayName
    ) {
        public static final SlotSync EMPTY = new SlotSync("", "", 0, 0, 0.0, 0, true, 0.0, "");

        public boolean isEquipped() {
            return skillId != null && !skillId.isEmpty();
        }

        public static void encode(SlotSync slot, FriendlyByteBuf buf) {
            boolean equipped = slot != null && slot.isEquipped();
            buf.writeBoolean(equipped);
            if (!equipped) return;
            buf.writeUtf(slot.skillId, 128);
            buf.writeUtf(slot.elementId == null ? "" : slot.elementId, 64);
            buf.writeVarInt(Math.max(0, slot.remainingCooldownTicks));
            buf.writeVarInt(Math.max(0, slot.totalCooldownTicks));
            buf.writeDouble(slot.baseDamage);
            buf.writeVarInt(Math.max(0, slot.castTimeTicks));
            buf.writeBoolean(slot.isInstant);
            buf.writeDouble(slot.manaCost);
            buf.writeUtf(slot.displayName == null ? "" : slot.displayName, 128);
        }

        public static SlotSync decode(FriendlyByteBuf buf) {
            if (!buf.readBoolean()) return EMPTY;
            return new SlotSync(
                    buf.readUtf(128),
                    buf.readUtf(64),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readDouble(),
                    buf.readVarInt(),
                    buf.readBoolean(),
                    buf.readDouble(),
                    buf.readUtf(128)
            );
        }
    }

    public static void encode(S2CPlayerSkillStatePacket pkt, FriendlyByteBuf buf) {
        buf.writeVarInt(pkt.castStateOrdinal);
        buf.writeDouble(pkt.currentMana);
        buf.writeDouble(pkt.maxMana);
        buf.writeFloat(pkt.channelProgress);
        buf.writeByte(pkt.activeChannelSlot);
        SlotSync.encode(pkt.slot0, buf);
        SlotSync.encode(pkt.slot1, buf);
    }

    public static S2CPlayerSkillStatePacket decode(FriendlyByteBuf buf) {
        return new S2CPlayerSkillStatePacket(
                buf.readVarInt(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readFloat(),
                buf.readByte(),
                SlotSync.decode(buf),
                SlotSync.decode(buf)
        );
    }

    public static void handle(S2CPlayerSkillStatePacket pkt, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientSkillData.updatePlayerState(pkt)));
        ctx.setPacketHandled(true);
    }
}
