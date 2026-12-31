package com.ember.duality.skilltree;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * C2S action packet for the 12-Branch Committed Anime Skill Tree.
 *
 * <p>Supports unlocking the next sequential node ({@link #ACTION_UNLOCK_NODE}), casting the
 * unlocked Capstone Ultimate ({@link #ACTION_CAST_CAPSTONE}), and requesting a fresh state
 * snapshot ({@link #ACTION_REQUEST_SYNC}).</p>
 */
public final class C2SSkillTreeActionPacket {

    public static final int ACTION_UNLOCK_NODE = 0;
    public static final int ACTION_CAST_CAPSTONE = 1;
    public static final int ACTION_REQUEST_SYNC = 2;
    public static final int ACTION_CAPSTONE_HOLD_START = 3;
    public static final int ACTION_CAPSTONE_HOLD_RELEASE = 4;
    public static final int ACTION_CAPSTONE_TOGGLE = 5;

    public final int action;
    public final String branchId;
    public final int nodeIndex;

    public C2SSkillTreeActionPacket(int action, String branchId, int nodeIndex) {
        this.action = action;
        this.branchId = branchId != null ? branchId : "";
        this.nodeIndex = nodeIndex;
    }

    public C2SSkillTreeActionPacket(int action) {
        this(action, "", -1);
    }

    public static C2SSkillTreeActionPacket unlockNode(String branchId, int nodeIndex) {
        return new C2SSkillTreeActionPacket(ACTION_UNLOCK_NODE, branchId, nodeIndex);
    }

    public static C2SSkillTreeActionPacket castCapstone() {
        return new C2SSkillTreeActionPacket(ACTION_CAST_CAPSTONE, "", -1);
    }

    public static C2SSkillTreeActionPacket capstoneHoldStart(String branchId) {
        return new C2SSkillTreeActionPacket(ACTION_CAPSTONE_HOLD_START, branchId, 0);
    }

    public static C2SSkillTreeActionPacket capstoneHoldRelease(String branchId) {
        return new C2SSkillTreeActionPacket(ACTION_CAPSTONE_HOLD_RELEASE, branchId, 0);
    }

    public static C2SSkillTreeActionPacket capstoneToggle(String branchId) {
        return new C2SSkillTreeActionPacket(ACTION_CAPSTONE_TOGGLE, branchId, 0);
    }

    public static C2SSkillTreeActionPacket requestSync() {
        return new C2SSkillTreeActionPacket(ACTION_REQUEST_SYNC, "", -1);
    }

    public static void encode(C2SSkillTreeActionPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.action);
        buf.writeUtf(msg.branchId, 64);
        buf.writeVarInt(msg.nodeIndex);
    }

    public static C2SSkillTreeActionPacket decode(FriendlyByteBuf buf) {
        int action = buf.readVarInt();
        String branchId = buf.readUtf(64);
        int nodeIndex = buf.readVarInt();
        return new C2SSkillTreeActionPacket(action, branchId, nodeIndex);
    }

    public static void handle(C2SSkillTreeActionPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null) {
                return;
            }
            switch (msg.action) {
                case ACTION_UNLOCK_NODE -> {
                    AnimeBranchId branch = AnimeBranchId.byId(msg.branchId);
                    if (branch != null) {
                        SkillTreeManager.tryUnlockNode(player, branch, msg.nodeIndex);
                    }
                }
                case ACTION_CAST_CAPSTONE -> SkillTreeManager.tryCastCapstone(player);
                case ACTION_REQUEST_SYNC -> SkillTreeManager.syncToClient(player);
                case ACTION_CAPSTONE_HOLD_START -> SkillTreeManager.tryStartCapstoneHold(player);
                case ACTION_CAPSTONE_HOLD_RELEASE -> SkillTreeManager.tryReleaseCapstoneHold(player);
                case ACTION_CAPSTONE_TOGGLE -> SkillTreeManager.tryToggleCapstone(player);
                default -> {}
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
