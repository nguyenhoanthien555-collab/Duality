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
        // Update client-side canonical cache for entity elemental visuals & queries
        ClientElementCache.updateSnapshot(packet.entityUuid(), packet.entityId(), packet.snapshots(), packet.serverGameTime());
    }

    public static void handleResistanceSnapshot(ResistanceSnapshotPacket packet) {
        if (packet == null) return;
        // Update client-side resistance profile cache for HUD inspection
        ClientElementCache.updateResistance(packet.entityId(), packet.profileSnapshot());
    }

    /** An Elemental Monster's server state. Stored in its own client table, not the affliction cache. */
    public static void handleMonsterSnapshot(ElementalMonsterSnapshotPacket packet) {
        if (packet == null) return;
        ClientElementalMonsterCache.accept(packet);
    }

    public static void handleReactionTriggered(ReactionTriggeredPacket packet) {
        if (packet == null) return;
        com.ember.duality.Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=PACKET_RECEIVED entityId={} reaction={} x={} y={} z={}",
                packet.entityId(), packet.reactionId(), packet.x(), packet.y(), packet.z());
        // Trigger client-side particle effects, sound events, and HUD notifications
        ClientElementCache.onReactionVisual(packet.entityId(), packet.x(), packet.y(), packet.z(), packet.reactionId(), packet.primaryElement(), packet.secondaryElement());
    }

    public static void handleSpellCastVFX(S2CSpellCastVFXPacket packet) {
        if (packet == null) return;
        com.ember.duality.client.vfx.SpellCastAnimationController.startCastSequence(packet.casterEntityId(), packet.elementId(), packet.skillId());
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.level != null) {
            net.minecraft.world.entity.Entity caster = mc.level.getEntity(packet.casterEntityId());
            if (caster != null) {
                com.ember.duality.client.vfx.SigilRitualVfxRenderer.onCast(
                        caster.getX(), caster.getY(), caster.getZ(), packet.elementId(), packet.skillId());
            }
        }
    }

    public static void handleSpellImpactVFX(S2CSpellImpactVFXPacket packet) {
        if (packet == null) return;
        com.ember.duality.client.vfx.SpellVFXEngine.triggerImpactVFX(packet.x(), packet.y(), packet.z(), packet.elementId(), packet.skillId());
        com.ember.duality.client.vfx.SigilRitualVfxRenderer.onImpact(
                packet.x(), packet.y(), packet.z(), packet.elementId(), packet.skillId());
    }

    /** A spell circle phase the server reported. The renderer only interpolates inside the given window. */
    public static void handleSpellCircle(S2CSpellCirclePacket packet) {
        if (packet == null) return;
        com.ember.duality.client.spellcircle.SpellCircleRenderer.accept(packet);
    }
}
