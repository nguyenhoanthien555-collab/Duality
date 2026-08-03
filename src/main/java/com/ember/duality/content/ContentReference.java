package com.ember.duality.content;

import net.minecraft.resources.ResourceLocation;

import java.util.Objects;

/**
 * Immutable typed reference from one content entry to another.
 *
 * All cross-content references use this type — never direct
 * object pointers. This ensures JSON content files can reference
 * each other by ID without creating Java-level coupling.
 *
 * References are validated at load time by ContentValidator.
 * Broken references produce ContentException with MISSING_REFERENCE.
 */
public final class ContentReference {

    private final ResourceLocation targetId;
    private final ContentRefType refType;

    private ContentReference(ResourceLocation id, ContentRefType type) {
        this.targetId = id;
        this.refType = type;
    }

    public ResourceLocation getTargetId() { return targetId; }
    public ContentRefType getRefType() { return refType; }

    public static ContentReference of(String id, ContentRefType type) {
        return new ContentReference(new ResourceLocation(id), type);
    }

    public static ContentReference of(ResourceLocation id, ContentRefType type) {
        return new ContentReference(id, type);
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof ContentReference that)) return false;
        return targetId.equals(that.targetId) && refType == that.refType;
    }

    @Override
    public int hashCode() {
        return Objects.hash(targetId, refType);
    }

    @Override
    public String toString() {
        return refType.prefix + ":" + targetId;
    }

    /**
     * Well-known reference types for validation.
     */
    public enum ContentRefType {
        BOSS("boss"),
        SOUND("sound"),
        VFX("vfx"),
        COMBAT_FEEL("combatfeel"),
        LOOT("loot"),
        UI("ui"),
        CODEX("codex"),
        WORLD_EVENT("worldevent"),
        ENCOUNTER("encounter"),
        THREAT("threat"),
        PRESENCE("presence"),
        RELIC("relic");

        public final String prefix;
        ContentRefType(String p) { prefix = p; }

        public static ContentRefType fromPrefix(String prefix) {
            for (ContentRefType t : values()) {
                if (t.prefix.equals(prefix)) return t;
            }
            return null;
        }
    }
}
