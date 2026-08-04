package com.ember.duality.element.resistance.loader;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Pretty-printed report logger for data-driven resistance loading operations.
 */
public final class ResistanceLoadReport {

    private static final Logger LOGGER = LogManager.getLogger();

    private final int loaded;
    private final int skipped;
    private final int duplicates;
    private final int warnings;
    private final int errors;
    private final long reloadTimeMs;

    public ResistanceLoadReport(int loaded, int skipped, int duplicates, int warnings, int errors, long reloadTimeMs) {
        this.loaded = loaded;
        this.skipped = skipped;
        this.duplicates = duplicates;
        this.warnings = warnings;
        this.errors = errors;
        this.reloadTimeMs = reloadTimeMs;
    }

    public int getLoaded() { return loaded; }
    public int getSkipped() { return skipped; }
    public int getDuplicates() { return duplicates; }
    public int getWarnings() { return warnings; }
    public int getErrors() { return errors; }
    public long getReloadTimeMs() { return reloadTimeMs; }

    public void printReport() {
        LOGGER.info("==========================================");
        LOGGER.info("Duality Resistance Loader");
        LOGGER.info("Loaded  : {}", loaded);
        LOGGER.info("Skipped : {}", skipped);
        LOGGER.info("Warnings: {}", warnings);
        LOGGER.info("Errors  : {}", errors);
        LOGGER.info("Duration: {} ms", reloadTimeMs);
        LOGGER.info("==========================================");
    }
}
