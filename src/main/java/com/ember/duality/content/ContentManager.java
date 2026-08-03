package com.ember.duality.content;

import com.ember.duality.Duality;
import com.google.gson.JsonObject;

import java.util.*;

/**
 * Central authority for data-driven content management.
 *
 * Responsibilities:
 * - Load content from JSON at startup
 * - Reload content on /reload without restart
 * - Unload content cleanly
 * - Validate all content before registration
 * - Resolve cross-references between content entries
 * - Track content versions and dependency ordering
 * - Report load statistics and errors
 *
 * ContentManager delegates JSON parsing to ContentLoader,
 * validation to ContentValidator, and tracking to ContentRegistry.
 * It never touches framework registries directly — ContentLoader
 * does that via the Builder pattern.
 *
 * === DESIGN PHILOSOPHY ===
 * Frameworks never know JSON exists.
 * ContentManager bridges data → profiles → registries.
 */
public final class ContentManager {

    private static State state = State.UNLOADED;
    private static String activeVersion = "1.0";
    private static long lastLoadTime;

    private ContentManager() {}

    // ===== LIFECYCLE =====

    /** Load all content from the provided entries. Called at startup or reload. */
    public static LoadResult load(Map<ContentSource.ContentType, Map<String, JsonObject>> groupedContent) {
        long start = System.currentTimeMillis();
        state = State.LOADING;
        ContentRegistry.clear();

        int totalLoaded = 0;
        int totalSources = 0;

        for (Map.Entry<ContentSource.ContentType, Map<String, JsonObject>> group : groupedContent.entrySet()) {
            ContentSource.ContentType type = group.getKey();
            String sourceId = type.folderName;
            int loaded = ContentLoader.load(sourceId, type, group.getValue());
            totalLoaded += loaded;
            totalSources++;

            ContentSource src = ContentSource.builder()
                    .namespace("duality").sourcePath(sourceId)
                    .contentType(type).priority(0).build();
            for (String eid : group.getValue().keySet()) src.getEntryIds(); // builder accumulates
            // Actually register source properly
            ContentSource.Builder sb = ContentSource.builder()
                    .namespace("duality").sourcePath(sourceId)
                    .contentType(type).priority(0);
            for (String eid : group.getValue().keySet()) sb.addEntryId(eid);
            ContentRegistry.registerSource(sb.build());
        }

        lastLoadTime = System.currentTimeMillis() - start;
        state = ContentRegistry.hasErrors() ? State.LOADED_WITH_ERRORS : State.READY;

        LoadResult result = new LoadResult(totalLoaded, ContentRegistry.getTotalSkipped(),
                ContentRegistry.getErrorCount(), lastLoadTime, activeVersion);
        Duality.LOGGER.info("ContentManager: load complete — {}", result);
        return result;
    }

    /** Unload all content — clear registries and cache. */
    public static void unload() {
        state = State.UNLOADING;
        ContentRegistry.clear();
        state = State.UNLOADED;
        Duality.LOGGER.info("ContentManager: unloaded all content");
    }

    // ===== HOT RELOAD =====

    /** Reload a specific content source without clearing everything. */
    public static void reloadSource(String namespace, String sourcePath,
                                     Map<String, JsonObject> entries) {
        ContentSource.ContentType type = ContentSource.ContentType.fromFolder(sourcePath);
        if (type == null) return;

        ContentRegistry.unregisterSource(namespace, sourcePath);
        ContentLoader.load(namespace + ":" + sourcePath, type, entries);
    }

    // ===== QUERIES =====

    public static State getState() { return state; }
    public static String getActiveVersion() { return activeVersion; }
    public static long getLastLoadTimeMs() { return lastLoadTime; }
    public static boolean isReady() { return state == State.READY; }

    // ===== RESULT TYPE =====

    public enum State {
        UNLOADED, LOADING, READY, LOADED_WITH_ERRORS, UNLOADING
    }

    public record LoadResult(int loaded, int skipped, int errors, long timeMs, String version) {
        public boolean isClean() { return errors == 0; }
        @Override public String toString() {
            return loaded + " loaded, " + skipped + " skipped, " + errors
                    + " errors in " + timeMs + "ms (v" + version + ")";
        }
    }
}
