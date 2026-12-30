package com.ember.duality.artifact;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.Event;

/**
 * Legacy event container retained for source compatibility. Active lifecycle dispatch runs through
 * {@link com.ember.duality.equipment.EquipmentEffectEngine} and {@code CuriosPoller}.
 */
@Deprecated(forRemoval = true)
public final class ArtifactEvents {

    private ArtifactEvents() {}

    public static class ArtifactEquipped extends Event {
        private final java.util.UUID playerId;
        private final ResourceLocation artifactId;
        public ArtifactEquipped(java.util.UUID playerId, ResourceLocation artifactId) {
            this.playerId = playerId; this.artifactId = artifactId;
        }
        public java.util.UUID getPlayerId() { return playerId; }
        public ResourceLocation getArtifactId() { return artifactId; }
    }

    public static class ArtifactCreated extends Event {
        private final java.util.UUID playerId;
        private final ResourceLocation artifactId;
        public ArtifactCreated(java.util.UUID playerId, ResourceLocation artifactId) {
            this.playerId = playerId; this.artifactId = artifactId;
        }
        public java.util.UUID getPlayerId() { return playerId; }
        public ResourceLocation getArtifactId() { return artifactId; }
    }

    public static class RelicCreated extends Event {
        private final java.util.UUID playerId;
        private final ResourceLocation relicId;
        public RelicCreated(java.util.UUID playerId, ResourceLocation relicId) {
            this.playerId = playerId; this.relicId = relicId;
        }
        public java.util.UUID getPlayerId() { return playerId; }
        public ResourceLocation getRelicId() { return relicId; }
    }

    /** Fired when a player discovers their first dungeon/boss artifact. */
    public static class ArtifactDiscovered extends Event {
        private final java.util.UUID playerId;
        private final ResourceLocation artifactId;
        private final ArtifactOrigin origin;
        public ArtifactDiscovered(java.util.UUID playerId, ResourceLocation artifactId, ArtifactOrigin origin) {
            this.playerId = playerId; this.artifactId = artifactId; this.origin = origin;
        }
        public java.util.UUID getPlayerId() { return playerId; }
        public ResourceLocation getArtifactId() { return artifactId; }
        public ArtifactOrigin getOrigin() { return origin; }
    }
}
