package com.ember.duality.network;

import com.ember.duality.alignment.AlignmentManager;
import com.ember.duality.alignment.AlignmentType;
import com.ember.duality.client.ClientPacketHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Synchronizes authoritative player alignment data from server to client.
 */
public class SyncAlignmentPacket {

    private final UUID playerId;
    private final int lightScore;
    private final int darkScore;
    private final int balanceScore;
    private final int effectiveDiff;
    private final int lightItems;
    private final int darkItems;
    private final int balanceItems;
    private final AlignmentManager.Dominance dominance;
    private final AlignmentType currentPath;

    public SyncAlignmentPacket(UUID playerId, int lightScore, int darkScore, int balanceScore,
                               int effectiveDiff, int lightItems, int darkItems, int balanceItems,
                               AlignmentManager.Dominance dominance, AlignmentType currentPath) {
        this.playerId = playerId;
        this.lightScore = lightScore;
        this.darkScore = darkScore;
        this.balanceScore = balanceScore;
        this.effectiveDiff = effectiveDiff;
        this.lightItems = lightItems;
        this.darkItems = darkItems;
        this.balanceItems = balanceItems;
        this.dominance = dominance != null ? dominance : AlignmentManager.Dominance.BALANCED;
        this.currentPath = currentPath != null ? currentPath : AlignmentType.BALANCED;
    }

    public UUID getPlayerId() { return playerId; }
    public int getLightScore() { return lightScore; }
    public int getDarkScore() { return darkScore; }
    public int getBalanceScore() { return balanceScore; }
    public int getEffectiveDiff() { return effectiveDiff; }
    public int getLightItems() { return lightItems; }
    public int getDarkItems() { return darkItems; }
    public int getBalanceItems() { return balanceItems; }
    public AlignmentManager.Dominance getDominance() { return dominance; }
    public AlignmentType getCurrentPath() { return currentPath; }

    public static void encode(SyncAlignmentPacket msg, FriendlyByteBuf buf) {
        buf.writeUUID(msg.playerId);
        buf.writeInt(msg.lightScore);
        buf.writeInt(msg.darkScore);
        buf.writeInt(msg.balanceScore);
        buf.writeInt(msg.effectiveDiff);
        buf.writeInt(msg.lightItems);
        buf.writeInt(msg.darkItems);
        buf.writeInt(msg.balanceItems);
        buf.writeEnum(msg.dominance);
        buf.writeEnum(msg.currentPath);
    }

    public static SyncAlignmentPacket decode(FriendlyByteBuf buf) {
        UUID pid = buf.readUUID();
        int light = buf.readInt();
        int dark = buf.readInt();
        int balance = buf.readInt();
        int effDiff = buf.readInt();
        int lightItems = buf.readInt();
        int darkItems = buf.readInt();
        int balanceItems = buf.readInt();
        AlignmentManager.Dominance dom = buf.readEnum(AlignmentManager.Dominance.class);
        AlignmentType path = buf.readEnum(AlignmentType.class);
        return new SyncAlignmentPacket(pid, light, dark, balance, effDiff, lightItems, darkItems, balanceItems, dom, path);
    }

    public static void handle(SyncAlignmentPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandler.handleSyncAlignment(msg));
        });
        ctx.get().setPacketHandled(true);
    }
}
