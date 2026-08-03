package com.ember.duality.content;

import java.util.*;

/**
 * Tracks all loaded content sources and their registration status.
 *
 * This is a load-time registry — it tracks WHAT was loaded,
 * from WHERE, and whether it passed validation. Framework
 * registries (BossRegistry, SoundRegistry, etc.) hold the
 * actual profile objects. This registry tracks the metadata.
 */
public final class ContentRegistry {

    /** Source ID → ContentSource. */
    private static final Map<String, ContentSource> sources = new LinkedHashMap<>();

    /** Entry ID → source ID. */
    private static final Map<String, String> entryOwners = new LinkedHashMap<>();

    /** Validation errors collected during load. */
    private static final List<ContentException> errors = new ArrayList<>();

    /** Load statistics. */
    private static int totalLoaded;
    private static int totalSkipped;

    private ContentRegistry() {}

    // ===== REGISTRATION =====

    /** Register a content source and its entries. */
    public static void registerSource(ContentSource source) {
        String key = source.getNamespace() + ":" + source.getSourcePath();
        sources.put(key, source);
        for (String entryId : source.getEntryIds()) {
            entryOwners.put(entryId, key);
        }
        totalLoaded += source.getEntryIds().size();
    }

    /** Remove a source and its entries (for hot reload). */
    public static void unregisterSource(String namespace, String sourcePath) {
        String key = namespace + ":" + sourcePath;
        ContentSource src = sources.remove(key);
        if (src != null) {
            for (String entryId : src.getEntryIds()) {
                entryOwners.remove(entryId);
            }
        }
    }

    /** Record a validation error. */
    public static void addError(ContentException error) {
        errors.add(error);
        totalSkipped++;
    }

    // ===== QUERIES =====

    /** Returns the source that owns an entry, or null. */
    public static ContentSource getSourceFor(String entryId) {
        String key = entryOwners.get(entryId);
        return key != null ? sources.get(key) : null;
    }

    /** Returns all registered content sources. */
    public static Collection<ContentSource> getAllSources() {
        return Collections.unmodifiableCollection(sources.values());
    }

    /** Returns all validation errors. */
    public static List<ContentException> getErrors() {
        return Collections.unmodifiableList(errors);
    }

    /** Clear all state (before reload). */
    public static void clear() {
        sources.clear();
        entryOwners.clear();
        errors.clear();
        totalLoaded = 0;
        totalSkipped = 0;
    }

    // ===== STATS =====

    public static int getTotalLoaded() { return totalLoaded; }
    public static int getTotalSkipped() { return totalSkipped; }
    public static int getErrorCount() { return errors.size(); }
    public static boolean hasErrors() { return !errors.isEmpty(); }
}
