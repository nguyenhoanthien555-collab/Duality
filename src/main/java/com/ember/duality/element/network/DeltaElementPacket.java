package com.ember.duality.element.network;

import com.ember.duality.element.client.ClientElementCache;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Server-to-Client packet carrying a single elemental delta update for an entity.
 */
public final class DeltaElementPacket {

    public enum Action {
        APPLIED((byte) 0),
        REMOVED((byte) 1),
        EXPIRED((byte) 2),
        REFRESHED((byte) 3),
        CLEARED((byte) 4);

        private final byte id;
        Action(byte id) { this.id = id; }
        public byte getId() { return id; }
        public static Action fromId(byte id) {
            for (Action a : values()) {
                if (a.id == id) return a;
            }
            return REMOVED;
        }
    }

    private final UUID entityUuid;
    private final ResourceLocation elementId;
    private final Action action;
    private final CompoundTag afflictionData;

    public DeltaElementPacket(UUID entityUuid, ResourceLocation elementId, Action action, CompoundTag afflictionData) {
        this.entityUuid = entityUuid;
        this.elementId = elementId;
        this.action = action;
        this.afflictionData = afflictionData == null ? new CompoundTag() : afflictionData;
    }

    public UUID getEntityUuid() { return entityUuid; }
    public ResourceLocation getElementId() { return elementId; }
    public Action getAction() { return action; }
    public CompoundTag getAfflictionData() { return afflictionData; }

    public static void encode(DeltaElementPacket packet, FriendlyByteBuf buf) {
        buf.writeUUID(packet.entityUuid);
        buf.writeResourceLocation(packet.elementId);
        buf.writeByte(packet.action.getId());
        buf.writeNbt(packet.afflictionData);
    }

    public static DeltaElementPacket decode(FriendlyByteBuf buf) {
        UUID entityUuid = buf.readUUID();
        ResourceLocation elementId = buf.readResourceLocation();
        Action action = Action.fromId(buf.readByte());
        CompoundTag afflictionData = buf.readNbt();
        return new DeltaElementPacket(entityUuid, elementId, action, afflictionData);
    }

    public static void handle(DeltaElementPacket packet, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                    ClientElementCache.handleDelta(packet.entityUuid, packet.elementId, packet.action, packet.afflictionData));
        });
        ctx.setPacketHandled(true);
    }
}
