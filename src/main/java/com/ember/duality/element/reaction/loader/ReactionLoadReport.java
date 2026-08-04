package com.ember.duality.element.reaction.loader;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Encapsulates statistics and pretty-printed logging reports for datapack reaction reloads.
 */
public final class ReactionLoadReport {

    private static final Logger LOGGER = LogManager.getLogger();

    private final int loadedCount;
    private final int skippedCount;
    private final int duplicateCount;
    private final int errorCount;
    private final long reloadDurationMs;

    public ReactionLoadReport(int loadedCount, int skippedCount, int duplicateCount, int errorCount, long reloadDurationMs) {
        this.loadedCount = loadedCount;
        this.skippedCount = skippedCount;
        this.duplicateCount = duplicateCount;
        this.errorCount = errorCount;
        this.reloadDurationMs = reloadDurationMs;
    }

    public int getLoadedCount() {
        return loadedCount;
    }

    public int getSkippedCount() {
        return skippedCount;
    }

    public int getDuplicateCount() {
        return duplicateCount;
    }

    public int getErrorCount() {
        return errorCount;
    }

    public long getReloadDurationMs() {
        return reloadDurationMs;
    }

    public void printReport() {
        LOGGER.info("==========================================");
        LOGGER.info("Duality Data-Driven Reaction Loader Report");
        LOGGER.info("Loaded   : {}", loadedCount);
        LOGGER.info("Skipped  : {}", skippedCount);
        LOGGER.info("Duplicates: {}", duplicateCount);
        LOGGER.info("Errors   : {}", errorCount);
        LOGGER.info("Duration : {} ms", reloadDurationMs);
        LOGGER.info("==========================================");
    }
}
