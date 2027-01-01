package com.ember.duality.network;

import com.ember.duality.balance.BalanceManager;
import com.ember.duality.capability.DualityCapability;
import com.ember.duality.registry.ModSounds;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class StateSwitchPacket {

    public StateSwitchPacket() {}

    public static void encode(StateSwitchPacket packet, FriendlyByteBuf buf) {}

    public static StateSwitchPacket decode(FriendlyByteBuf buf) {
        return new StateSwitchPacket();
    }

    public static void handle(StateSwitchPacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null) return;

            player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
                if (!data.hasRelicEquipped()) return;

                data.cycleState();
                BalanceManager.onStateSwitch(player);
                DualityCapability.onStateSwitched(player, data);
                data.setLastCombatTime(player.level().getGameTime());

                player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                        ModSounds.STATE_SWITCH.get(), SoundSource.PLAYERS, 0.6F,
                        data.getActiveState() == com.ember.duality.state.DualityState.HOLY ? 1.5F : 0.5F);
                ModNetwork.syncDualityData(player);

                // Task 2: Chronicle Record for First Alignment Shift
                var worldMemory = com.ember.duality.worldmemory.WorldMemoryData.get(player.serverLevel());
                if (!worldMemory.hasEventOccurred("first_alignment_shift")) {
                    worldMemory.recordEvent("first_alignment_shift");
                    worldMemory.addChronicleEntry("Duality Awakening", "Shifted alignment state for the first time.", player.level().getGameTime());
                    ModNetwork.sendNotification(player, "NEW CHRONICLE ENTRY", "Duality Awakening", 0x00FFCC);
                }
            });
        });
        ctx.get().setPacketHandled(true);
    }
}
