package com.ember.duality.saber.client;

import com.ember.duality.Duality;
import com.ember.duality.network.ModNetwork;
import com.ember.duality.saber.SaberCombat;
import com.ember.duality.saber.SaberSwingRequestPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The saber's client-side input wiring.
 *
 * <p>{@code LeftClickEmpty} is client-only by nature — vanilla has no server story for punching
 * air — so the client that owns the input is the only side that can report it. This handler
 * decides nothing except whether a report is worth the wire: the local player exists, is the one
 * who clicked, and is holding the saber. Everything else — whether a swing actually begins — is
 * re-derived server-side in {@link SaberCombat#beginSwing}, because the request packet carries no
 * authority. An entity click never arrives here (it resolves through the server's
 * {@code AttackEntityEvent}), so the two halves of the trigger cannot double-fire a swing.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class SaberClientEvents {

    private SaberClientEvents() {}

    /** A slash at empty air: report it, let the server decide whether the blade ignites. */
    @SubscribeEvent
    public static void onLeftClickEmpty(PlayerInteractEvent.LeftClickEmpty event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || player != event.getEntity()) return;
        if (SaberCombat.held(player).isEmpty()) return;
        ModNetwork.CHANNEL.sendToServer(new SaberSwingRequestPacket());
    }
}
