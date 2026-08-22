package com.ember.duality.compat;

import net.minecraftforge.fml.ModList;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Manager detecting optional third-party mod integrations at startup and safely initializing compatibility modules.
 *
 * <p>The four built-in entries are <b>presence probes only</b>. They report that a mod was found; they do not
 * implement anything. This is deliberately explicit because the log lines used to read "registered integration
 * with Jade HUD", which was untrue in a way that costs real debugging time — someone reading the log would
 * conclude Duality's auras should be visible in Jade's tooltip and go looking for a bug in the display code,
 * when no Jade provider has ever existed. A probe that says what it is beats a stub that flatters itself.
 *
 * <p>Where the real work lives, for the one of the four that has any: Curios support is in
 * {@code com.ember.duality.curios.CuriosSetup} and {@code com.ember.duality.CuriosPoller}, not here. Jade, The
 * One Probe and JEI have no integration code anywhere in the mod. {@link #registerCompat} remains the seam to
 * add one; a real provider registered through it will run in exactly the same loop.
 */
public final class ElementCompatManager {

    private static final Logger LOGGER = LogManager.getLogger();
    private static final List<CompatProvider> PROVIDERS = new ArrayList<>();

    private ElementCompatManager() {}

    public static void init() {
        probeFor("curios", "Curios API", "slot registration and artifact polling handled by com.ember.duality.curios");
        probeFor("jade", "Jade HUD", "no Duality provider registered; elemental auras will not appear in Jade tooltips");
        probeFor("theoneprobe", "The One Probe", "no Duality provider registered");
        probeFor("jei", "Just Enough Items", "no Duality plugin registered");

        for (CompatProvider provider : PROVIDERS) {
            if (provider.isLoaded()) {
                try {
                    LOGGER.info("Initializing compatibility module for optional mod: {}", provider.getModId());
                    provider.init();
                } catch (Exception e) {
                    LOGGER.error("Failed to initialize compatibility module for mod: {}", provider.getModId(), e);
                }
            } else {
                LOGGER.debug("Optional mod {} not detected. Skipping compatibility module.", provider.getModId());
            }
        }
    }

    public static void registerCompat(CompatProvider provider) {
        if (provider != null && !PROVIDERS.contains(provider)) {
            PROVIDERS.add(provider);
        }
    }

    /**
     * Registers a detection-only entry for an optional mod.
     *
     * @param status what Duality actually does about this mod, logged verbatim so the log cannot overstate it
     */
    private static void probeFor(String modId, String name, String status) {
        registerCompat(new CompatProvider() {
            @Override
            public String getModId() {
                return modId;
            }

            @Override
            public void init() {
                LOGGER.info("Detected optional mod {} ({}): {}", name, modId, status);
            }
        });
    }

    public static List<CompatProvider> getProviders() {
        return Collections.unmodifiableList(PROVIDERS);
    }
}
