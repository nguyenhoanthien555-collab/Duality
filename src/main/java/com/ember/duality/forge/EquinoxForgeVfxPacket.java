package com.ember.duality.forge;

import com.ember.duality.forge.client.EquinoxForgeVfxRenderer;
import com.ember.duality.network.ModNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Supplier;

/** S2C VFX packet for Equinox Forge twin solar/lunar beams and completion shockwaves. */
public final class EquinoxForgeVfxPacket {

    public static final byte KIND_START = 0;
    public static final byte KIND_COMPLETE = 1;
    public static final byte KIND_IMBUE = 2;

    public final BlockPos pos;
    public final byte kind;
    public final int colorRgb;

    public EquinoxForgeVfxPacket(BlockPos pos, byte kind, int colorRgb) {
        this.pos = pos;
        this.kind = kind;
        this.colorRgb = colorRgb;
    }

    public static void send(ServerLevel level, BlockPos pos, byte kind, int colorRgb) {
        ModNetwork.CHANNEL.send(
                PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                        pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 64.0, level.dimension())),
                new EquinoxForgeVfxPacket(pos, kind, colorRgb));
    }

    public static void encode(EquinoxForgeVfxPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.pos);
        buf.writeByte(msg.kind);
        buf.writeInt(msg.colorRgb);
    }

    public static EquinoxForgeVfxPacket decode(FriendlyByteBuf buf) {
        return new EquinoxForgeVfxPacket(buf.readBlockPos(), buf.readByte(), buf.readInt());
    }

    public static void handle(EquinoxForgeVfxPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                EquinoxForgeVfxRenderer.enqueue(msg.pos, msg.kind, msg.colorRgb)));
        ctx.get().setPacketHandled(true);
    }
}
