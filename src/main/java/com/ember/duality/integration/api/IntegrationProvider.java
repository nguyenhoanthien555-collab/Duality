package com.ember.duality.integration.api;

import com.ember.duality.world.WorldContentProfile;
import java.util.Collection;

/**
 * Base interface for all integration providers.
 * Implementations register WorldContentProfiles for external mod content.
 */
public interface IntegrationProvider {

    /** The mod ID this provider integrates. */
    String modId();

    /** Whether the target mod is currently loaded. */
    boolean isLoaded();

    /** Register all WorldContentProfiles for this mod's content. */
    void registerContent();

    /** All boss profiles this mod provides. Default empty. */
    default Collection<WorldContentProfile> getBossProfiles() { return java.util.Collections.emptyList(); }
}
