package com.ember.duality.element.network;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Client-only handler receiving element snapshots, resistance snapshots, and reaction notifications.
 * Executed safely on the client thread.
 */
@OnlyIn(Dist.CLIENT)
public final class ClientElementNetworkHandler {

    private ClientElementNetworkHandler() {}

    public static void handleElementSnapshot(ElementSnapshotPacket packet) {
        if (packet == null) return;
        // Update client-side render cache for entity elemental visuals
        ClientElementCache.updateSnapshot(packet.entityId(), packet.snapshots());
    }

    public static void handleResistanceSnapshot(ResistanceSnapshotPacket packet) {
        if (packet == null) return;
        // Update client-side resistance profile cache for HUD inspection
        ClientElementCache.updateResistance(packet.entityId(), packet.profileSnapshot());
    }

    public static void handleReactionTriggered(ReactionTriggeredPacket packet) {
        if (packet == null) return;
        // Trigger client-side particle effects, sound events, and HUD notifications
        ClientElementCache.onReactionVisual(packet.entityId(), packet.reactionId(), packet.primaryElement(), packet.secondaryElement());
    }
}
