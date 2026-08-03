package com.ember.duality.content;

import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Describes where content came from and what it contains.
 *
 * Each content source maps to a directory in a resource/data pack.
 * Sources define a namespace, a type of content, and the individual
 * entry IDs they provide. Tracking this enables hot reload to
 * precisely replace only changed files.
 */
public final class ContentSource implements Comparable<ContentSource> {

    private final String namespace;
    private final String sourcePath;
    private final ContentType contentType;
    private final Set<String> entryIds;
    private final int priority;
    private final Map<String, Object> metadata;

    private ContentSource(Builder builder) {
        this.namespace = builder.namespace;
        this.sourcePath = builder.sourcePath;
        this.contentType = builder.contentType;
        this.entryIds = Collections.unmodifiableSet(new HashSet<>(builder.entryIds));
        this.priority = builder.priority;
        this.metadata = Collections.unmodifiableMap(new HashMap<>(builder.metadata));
    }

    public String getNamespace() { return namespace; }
    public String getSourcePath() { return sourcePath; }
    public ContentType getContentType() { return contentType; }
    public Set<String> getEntryIds() { return entryIds; }
    public int getPriority() { return priority; }

    @Override
    public int compareTo(ContentSource o) {
        return Integer.compare(o.priority, this.priority);
    }

    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private String namespace = "duality";
        private String sourcePath;
        private ContentType contentType;
        private final Set<String> entryIds = new HashSet<>();
        private int priority;
        private final Map<String, Object> metadata = new HashMap<>();

        public Builder namespace(String n) { this.namespace = n; return this; }
        public Builder sourcePath(String p) { this.sourcePath = p; return this; }
        public Builder contentType(ContentType t) { this.contentType = t; return this; }
        public Builder addEntryId(String id) { this.entryIds.add(id); return this; }
        public Builder priority(int p) { this.priority = p; return this; }
        public ContentSource build() { return new ContentSource(this); }
    }

    /**
     * Content type enum matching framework registries.
     */
    public enum ContentType {
        BOSS("bosses"),
        LOOT("loot"),
        SOUND("sounds"),
        VFX("vfx"),
        COMBAT_FEEL("combat_feel"),
        UI("ui"),
        CODEX("codex"),
        WORLD_EVENT("world_events"),
        ENCOUNTER("encounters"),
        THREAT("threats"),
        PRESENCE("presences"),
        ELITES("elites"),
        WORLD_CONTENT("world_content");

        public final String folderName;
        ContentType(String f) { folderName = f; }

        public static ContentType fromFolder(String folder) {
            for (ContentType t : values()) {
                if (t.folderName.equals(folder)) return t;
            }
            return null;
        }
    }
}
