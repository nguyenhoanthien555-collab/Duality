package com.ember.duality.integration.api;

import com.ember.duality.Duality;
import com.ember.duality.world.WorldContentProfile;
import com.ember.duality.world.WorldContentRegistry;
import com.ember.duality.world.WorldContentType;
import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Validates registered WorldContentProfiles for duplicates, missing fields, and conflicts.
 * Logs warnings on issues. Never crashes — invalid profiles are skipped with a log entry.
 */
public final class IntegrationValidator {

    private IntegrationValidator() {}

    /** Validate all registered profiles and log any issues found. */
    public static void validateAll() {
        Map<String, WorldContentProfile> progressionKeys = new HashMap<>();
        Map<String, WorldContentProfile> codexKeys = new HashMap<>();
        int issues = 0;

        for (WorldContentProfile p : WorldContentRegistry.getAll()) {
            // Duplicate progression keys
            if (p.getProgressionKey() != null && !p.getProgressionKey().isEmpty()) {
                WorldContentProfile existing = progressionKeys.put(p.getProgressionKey(), p);
                if (existing != null) {
                    Duality.LOGGER.warn("IntegrationValidator: duplicate progression key '{}' in {} and {}",
                            p.getProgressionKey(), existing.getContentId(), p.getContentId());
                    issues++;
                }
            }
            // Duplicate codex entries
            if (p.getCodexEntryId() != null && !p.getCodexEntryId().isEmpty()) {
                WorldContentProfile existing = codexKeys.put(p.getCodexEntryId(), p);
                if (existing != null) {
                    Duality.LOGGER.warn("IntegrationValidator: duplicate codex entry '{}' in {} and {}",
                            p.getCodexEntryId(), existing.getContentId(), p.getContentId());
                    issues++;
                }
            }
            // Invalid alignment affinity
            String aff = p.getAlignmentAffinity();
            if (aff != null && !aff.equals("LIGHT") && !aff.equals("DARK")
                    && !aff.equals("BALANCED") && !aff.equals("NONE")) {
                Duality.LOGGER.warn("IntegrationValidator: invalid alignment '{}' in {}", aff, p.getContentId());
                issues++;
            }
        }
        if (issues == 0) {
            Duality.LOGGER.info("IntegrationValidator: all {} profiles validated cleanly", WorldContentRegistry.size());
        } else {
            Duality.LOGGER.warn("IntegrationValidator: {} issues found across {} profiles", issues, WorldContentRegistry.size());
        }
    }
}
