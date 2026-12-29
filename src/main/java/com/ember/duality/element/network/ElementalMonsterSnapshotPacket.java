package com.ember.duality.element.network;

import com.ember.duality.element.ElementalMonsterCapability;
import com.ember.duality.element.monster.ElementalMonsterState;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.function.Supplier;

/**
 * Immutable network packet carrying an Elemental Monster's server-authoritative state.
 *
 * <p>Server to client only, and dispatched by {@link ElementSyncManager} on the same dirty-set flush that
 * already carries affliction and resistance snapshots. Clients treat the payload as truth: there is no
 * client-to-server counterpart, so a client cannot author monster state.
 *
 * <p>Follows {@link ElementSnapshotPacket}'s record/encode/decode/handle shape, which is the mod's existing
 * packet form.
 */
public record ElementalMonsterSnapshotPacket(
        int entityId,
        @Nullable ResourceLocation elementId,
        int intensity,
        int remainingDuration,
        int stateOrdinal,
        int stateTicks,
        boolean spellcaster,
        float cooldownMultiplier
) {

    /** Snapshot of a monster's current capability values. */
    @Nonnull
    public static ElementalMonsterSnapshotPacket of(@Nonnull LivingEntity entity,
                                                    @Nonnull ElementalMonsterCapability cap) {
        return new ElementalMonsterSnapshotPacket(
                entity.getId(),
                cap.getElementId(),
                cap.getIntensity(),
                cap.getRemainingDuration(),
                cap.getState().ordinal(),
                cap.getStateTicks(),
                cap.isSpellcaster(),
                cap.getCooldownMultiplier()
        );
    }

    /** An empty snapshot, telling the client to drop whatever it held for this entity. */
    @Nonnull
    public static ElementalMonsterSnapshotPacket cleared(int entityId) {
        return new ElementalMonsterSnapshotPacket(entityId, null, 0, 0,
                ElementalMonsterState.NORMAL.ordinal(), 0, false, 1.0f);
    }

    /** The transmitted state, resolved defensively so an unknown ordinal reads as baseline. */
    @Nonnull
    public ElementalMonsterState state() {
        return ElementalMonsterState.byOrdinal(stateOrdinal);
    }

    /** Whether this snapshot describes a monster with an element at all. */
    public boolean hasElement() {
        return elementId != null;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(entityId);
        buf.writeBoolean(elementId != null);
        if (elementId != null) {
            buf.writeResourceLocation(elementId);
        }
        buf.writeVarInt(Math.max(0, intensity));
        buf.writeVarInt(Math.max(0, remainingDuration));
        buf.writeVarInt(Math.max(0, stateOrdinal));
        buf.writeVarInt(Math.max(0, stateTicks));
        buf.writeBoolean(spellcaster);
        buf.writeFloat(cooldownMultiplier);
    }

    public static ElementalMonsterSnapshotPacket decode(FriendlyByteBuf buf) {
        int entityId = buf.readVarInt();
        ResourceLocation elementId = buf.readBoolean() ? buf.readResourceLocation() : null;
        int intensity = buf.readVarInt();
        int remainingDuration = buf.readVarInt();
        int stateOrdinal = buf.readVarInt();
        int stateTicks = buf.readVarInt();
        boolean spellcaster = buf.readBoolean();
        float cooldownMultiplier = buf.readFloat();
        return new ElementalMonsterSnapshotPacket(entityId, elementId, intensity, remainingDuration,
                stateOrdinal, stateTicks, spellcaster, cooldownMultiplier);
    }

    public static void handle(ElementalMonsterSnapshotPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ClientElementNetworkHandler.handleMonsterSnapshot(msg)));
        ctx.get().setPacketHandled(true);
    }
}
