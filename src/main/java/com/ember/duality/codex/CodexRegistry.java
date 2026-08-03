package com.ember.duality.codex;

import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Central registry of Codex entry DEFINITIONS.
 *
 * Stores the static metadata for every possible Codex entry:
 * what it's called, what category it belongs to, how to unlock it,
 * and what priority it has.
 *
 * This is SEPARATE from player progress. The registry defines what
 * CAN be discovered. The manager tracks what HAS been discovered.
 *
 * Entries are registered by content packs, bosses, and future Relics
 * Ã¢â‚¬â€ never hardcoded into the framework.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 06_LIVING_CODEX.md Ã‚Â§5 Ã¢â‚¬â€ Codex Categories
 * 01_CORE_FRAMEWORK.md Ã‚Â§6 Ã¢â‚¬â€ Data Ownership
 */
public final class CodexRegistry {

    /** All registered entry definitions keyed by entry ID. */
    private static final Map<String, Definition> entries = new LinkedHashMap<>();

    private CodexRegistry() {}

    /**
     * Register a new entry definition.
     * Silently overwrites if the same ID is registered twice.
     */
    public static void register(Definition def) {
        entries.put(def.entryId, def);
    }

    /** Returns the definition for an entry ID, or null. */
    public static Definition get(String entryId) {
        return entries.get(entryId);
    }

    /** Returns all registered entry definitions. */
    public static Collection<Definition> getAll() {
        return Collections.unmodifiableCollection(entries.values());
    }

    /** Returns all definitions in a given category. */
    public static List<Definition> getByCategory(ResourceLocation category) {
        return entries.values().stream()
                .filter(d -> d.category.equals(category))
                .toList();
    }

    /** Returns true if an entry ID is registered. */
    public static boolean isRegistered(String entryId) {
        return entries.containsKey(entryId);
    }

    /** Returns the number of registered entries. */
    public static int size() {
        return entries.size();
    }

    // ===== DEFINITION TYPE =====

    /**
     * Static definition of a Codex entry.
     *
     * Contains everything that is the same for all players:
     * title, description, category, unlock requirements, priority.
     *
     * Does NOT contain per-player state Ã¢â‚¬â€ that lives in CodexEntry
     * and is managed by CodexManager.
     */
    public static class Definition {
        private final String entryId;
        private final ResourceLocation category;
        private final String titleKey;
        private final String descriptionKey;
        private final int priority;
        private final boolean isHidden;
        private final Map<String, Object> properties;

        private Definition(Builder builder) {
            this.entryId = builder.entryId;
            this.category = builder.category;
            this.titleKey = builder.titleKey;
            this.descriptionKey = builder.descriptionKey;
            this.priority = builder.priority;
            this.isHidden = builder.isHidden;
            this.properties = Collections.unmodifiableMap(new HashMap<>(builder.properties));
        }

        public String getEntryId() { return entryId; }
        public ResourceLocation getCategory() { return category; }
        public String getTitleKey() { return titleKey; }
        public String getDescriptionKey() { return descriptionKey; }
        public int getPriority() { return priority; }
        public boolean isHidden() { return isHidden; }

        @SuppressWarnings("unchecked")
        public <T> T getProperty(String key, Class<T> type) {
            Object v = properties.get(key);
            return type.isInstance(v) ? (T) v : null;
        }

        public static Builder builder() { return new Builder(); }

        public static class Builder {
            private String entryId;
            private ResourceLocation category = CodexCategory.CHRONICLE;
            private String titleKey;
            private String descriptionKey;
            private int priority;
            private boolean isHidden;
            private final Map<String, Object> properties = new HashMap<>();

            public Builder entryId(String id) { this.entryId = id; return this; }
            public Builder category(ResourceLocation c) { this.category = c; return this; }
            public Builder titleKey(String k) { this.titleKey = k; return this; }
            public Builder descriptionKey(String k) { this.descriptionKey = k; return this; }
            public Builder priority(int p) { this.priority = p; return this; }
            public Builder isHidden(boolean h) { this.isHidden = h; return this; }
            public Builder putProperty(String k, Object v) { this.properties.put(k, v); return this; }

            public Definition build() {
                if (entryId == null) throw new IllegalStateException("entryId is required");
                return new Definition(this);
            }
        }
    }
    public static void clear() { entries.clear(); }

}
