package com.ember.duality.integration.alexscaves;

import com.ember.duality.Duality;
import com.ember.duality.integration.api.IntegrationProvider;
import com.ember.duality.integration.api.IntegrationRegistry;
import com.ember.duality.world.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.ModList;

import java.util.*;

/**
 * Integration provider for Alex's Caves mod.
 * Registers biomes and structures.
 */
public final class AlexsCavesIntegration implements IntegrationProvider {

    private static final String MOD_ID = "alexscaves";

    @Override public String modId() { return MOD_ID; }
    @Override public boolean isLoaded() { return ModList.get().isLoaded(MOD_ID); }

    @Override
    public void registerContent() {
        if (!isLoaded()) {
            return;
        }
        registerBiomes();
        IntegrationRegistry.register(this);
    }

    private void registerBiomes() {
        String[][] biomes = {
            {"primordial_caves","Primordial Caves","BALANCED"},
            {"toxic_caves","Toxic Caves","DARK"},
            {"abyssal_chasm","Abyssal Chasm","DARK"},
            {"forlorn_hollows","Forlorn Hollows","DARK"},
            {"candy_cavity","Candy Cavity","LIGHT"},
        };
        for (String[] b : biomes) {
            WorldContentRegistry.register(WorldContentProfile.builder()
                    .contentId(id(b[0])).displayName(b[1]).originMod(MOD_ID)
                    .type(WorldContentType.BIOME).alignmentAffinity(b[2])
                    .codexEntryId(MOD_ID + "_" + b[0]).progressionKey(MOD_ID + "_biome_" + b[0]).build());
        }
        Duality.LOGGER.info("AlexsCavesIntegration: {} biomes registered", biomes.length);
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(MOD_ID, path);
    }
}
