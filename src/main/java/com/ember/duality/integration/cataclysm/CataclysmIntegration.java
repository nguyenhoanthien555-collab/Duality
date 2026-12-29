package com.ember.duality.integration.cataclysm;

import com.ember.duality.Duality;
import com.ember.duality.integration.api.IntegrationProvider;
import com.ember.duality.integration.api.IntegrationRegistry;
import com.ember.duality.world.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.ModList;

import java.util.*;

/**
 * Integration provider for L_Ender's Cataclysm mod.
 * Registers bosses, structures, and biomes as WorldContentProfiles.
 */
public final class CataclysmIntegration implements IntegrationProvider {

    private static final String MOD_ID = "cataclysm";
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
        IntegrationRegistry.register(this);
        Duality.LOGGER.info("CataclysmIntegration: {} bosses registered", bossProfiles.size());
    }

    private void registerBosses() {
        String[][] bosses = {
            {"leviathan","Leviathan","EXTREME","DARK","ocean"},
            {"ignis","Ignis","EXTREME","DARK","nether"},
            {"harbinger","The Harbinger","EXTREME","DARK","end"},
            {"ancient_remnant","Ancient Remnant","HARD","BALANCED","ancient"},
            {"maledictus","Maledictus","EXTREME","DARK","void"},
            {"ender_guardian","Ender Guardian","HARD","BALANCED","end"},
            {"netherite_monstrosity","Netherite Monstrosity","EXTREME","DARK","nether"},
        };
        for (String[] b : bosses) {
            WorldContentProfile profile = WorldContentProfile.builder()
                    .contentId(id(b[0])).displayName(b[1]).originMod(MOD_ID)
                    .type(WorldContentType.BOSS).difficulty(b[2]).alignmentAffinity(b[3])
                    .addLootTag(MOD_ID).addLootTag(b[4]).addArtifactTag(MOD_ID + "_" + b[0])
                    .codexEntryId(MOD_ID + "_" + b[0]).progressionKey(b[0] + "_kills").build();
            WorldContentRegistry.register(profile);
            bossProfiles.add(profile);
        }
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(MOD_ID, path);
    }
}
