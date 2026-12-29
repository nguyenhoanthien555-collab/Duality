package com.ember.duality.integration.blueskies;

import com.ember.duality.Duality;
import com.ember.duality.integration.api.IntegrationProvider;
import com.ember.duality.integration.api.IntegrationRegistry;
import com.ember.duality.world.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.ModList;

import java.util.*;

/**
 * Integration provider for Blue Skies mod.
 * Registers bosses and dimensions.
 */
public final class BlueSkiesIntegration implements IntegrationProvider {

    private static final String MOD_ID = "blue_skies";
    private final List<WorldContentProfile> bossProfiles = new ArrayList<>();

    @Override public String modId() { return MOD_ID; }
    @Override public boolean isLoaded() { return ModList.get().isLoaded(MOD_ID); }
    @Override public Collection<WorldContentProfile> getBossProfiles() { return bossProfiles; }

    @Override
    public void registerContent() {
        if (!isLoaded()) {
            return;
        }
        registerBosses();
        registerDimensions();
        IntegrationRegistry.register(this);
    }

    private void registerBosses() {
        String[][] bosses = {
            {"summoner","Summoner","HARD","DARK"},
            {"alchemist","Alchemist","HARD","BALANCED"},
            {"arachnarch","Arachnarch","EXTREME","DARK"},
        };
        for (String[] b : bosses) {
            WorldContentProfile p = WorldContentProfile.builder()
                    .contentId(id(b[0])).displayName(b[1]).originMod(MOD_ID)
                    .type(WorldContentType.BOSS).difficulty(b[2]).alignmentAffinity(b[3])
                    .addLootTag(MOD_ID).codexEntryId(MOD_ID + "_" + b[0])
                    .progressionKey(b[0] + "_kills").build();
            WorldContentRegistry.register(p);
            bossProfiles.add(p);
        }
        Duality.LOGGER.info("BlueSkiesIntegration: {} bosses registered", bosses.length);
    }

    private void registerDimensions() {
        WorldContentRegistry.register(WorldContentProfile.builder()
                .contentId(id("everbright")).displayName("Everbright").originMod(MOD_ID)
                .type(WorldContentType.DIMENSION).alignmentAffinity("LIGHT")
                .codexEntryId(MOD_ID + "_everbright").progressionKey(MOD_ID + "_dim_everbright").build());
        WorldContentRegistry.register(WorldContentProfile.builder()
                .contentId(id("everdawn")).displayName("Everdawn").originMod(MOD_ID)
                .type(WorldContentType.DIMENSION).alignmentAffinity("DARK")
                .codexEntryId(MOD_ID + "_everdawn").progressionKey(MOD_ID + "_dim_everdawn").build());
    }

    private static ResourceLocation id(String path) { return new ResourceLocation(MOD_ID, path); }
}
