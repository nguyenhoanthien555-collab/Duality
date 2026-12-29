package com.ember.duality.integration.vanilla;

import com.ember.duality.Duality;
import com.ember.duality.integration.api.IntegrationProvider;
import com.ember.duality.integration.api.IntegrationRegistry;
import com.ember.duality.world.*;
import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Reference implementation of IntegrationProvider for vanilla Minecraft 1.20.1 content.
 * Registered deterministically by {@code IntegrationBootstrap} before {@code IntegrationValidator.validateAll()}.
 */
public final class VanillaIntegration implements IntegrationProvider {

    private final List<WorldContentProfile> bossProfiles = new ArrayList<>();

    public VanillaIntegration() {}

    @Override public String modId() { return "minecraft"; }
    @Override public boolean isLoaded() { return true; }

    @Override
    public Collection<WorldContentProfile> getBossProfiles() { return bossProfiles; }

    @Override
    public void registerContent() {
        registerBosses();
        registerStructures();
        registerBiomes();
        registerDimensions();
        IntegrationRegistry.register(this);
        Duality.LOGGER.info("VanillaIntegration: registered {} world content profiles", WorldContentRegistry.size());
    }

    private void registerBosses() {
        WorldContentProfile warden = WorldContentProfile.builder()
                .contentId(id("minecraft:warden")).displayName("The Warden")
                .type(WorldContentType.BOSS).difficulty("HARD").alignmentAffinity("DARK")
                .addLootTag("warden").addArtifactTag("warden_heart").addRelicTag("darkness_core")
                .codexEntryId("warden_bestiary").progressionKey("warden_kills").build();
        WorldContentRegistry.register(warden);
        bossProfiles.add(warden);

        WorldContentProfile wither = WorldContentProfile.builder()
                .contentId(id("minecraft:wither")).displayName("The Wither")
                .type(WorldContentType.BOSS).difficulty("HARD").alignmentAffinity("DARK")
                .addLootTag("wither").addRelicTag("nether_soul")
                .codexEntryId("wither_bestiary").progressionKey("wither_kills").build();
        WorldContentRegistry.register(wither);
        bossProfiles.add(wither);

        WorldContentProfile dragon = WorldContentProfile.builder()
                .contentId(id("minecraft:ender_dragon")).displayName("Ender Dragon")
                .type(WorldContentType.BOSS).difficulty("EXTREME").alignmentAffinity("BALANCED")
                .addLootTag("dragon").addRelicTag("dragon_essence")
                .codexEntryId("ender_dragon_bestiary").progressionKey("dragon_kills").build();
        WorldContentRegistry.register(dragon);
        bossProfiles.add(dragon);
    }

    private static void registerStructures() {
        String[] structures = {"ancient_city", "stronghold", "bastion_remnant", "nether_fortress", "end_city"};
        String[] names = {"Ancient City", "Stronghold", "Bastion Remnant", "Nether Fortress", "End City"};
        for (int i = 0; i < structures.length; i++) {
            WorldContentRegistry.register(WorldContentProfile.builder()
                    .contentId(id("minecraft:" + structures[i])).displayName(names[i])
                    .type(WorldContentType.STRUCTURE).alignmentAffinity("NONE")
                    .codexEntryId("structure_" + structures[i])
                    .progressionKey("structure_" + structures[i] + "_discovered").build());
        }
    }

    private static void registerBiomes() {
        String[][] biomes = {
                {"deep_dark", "Deep Dark", "DARK"},
                {"the_end", "The End", "BALANCED"},
                {"soul_sand_valley", "Soul Sand Valley", "DARK"},
                {"cherry_grove", "Cherry Grove", "LIGHT"}
        };
        for (String[] b : biomes) {
            WorldContentRegistry.register(WorldContentProfile.builder()
                    .contentId(id("minecraft:" + b[0])).displayName(b[1])
                    .type(WorldContentType.BIOME).alignmentAffinity(b[2])
                    .codexEntryId("biome_" + b[0])
                    .progressionKey("biome_" + b[0] + "_discovered").build());
        }
    }

    private static void registerDimensions() {
        WorldContentRegistry.register(WorldContentProfile.builder()
                .contentId(id("minecraft:overworld")).displayName("Overworld")
                .type(WorldContentType.DIMENSION).alignmentAffinity("NONE")
                .codexEntryId("dimension_overworld").progressionKey("dimension_overworld_discovered").build());
        WorldContentRegistry.register(WorldContentProfile.builder()
                .contentId(id("minecraft:the_nether")).displayName("The Nether")
                .type(WorldContentType.DIMENSION).alignmentAffinity("DARK")
                .codexEntryId("dimension_nether").progressionKey("dimension_nether_discovered").build());
        WorldContentRegistry.register(WorldContentProfile.builder()
                .contentId(id("minecraft:the_end")).displayName("The End")
                .type(WorldContentType.DIMENSION).alignmentAffinity("BALANCED")
                .codexEntryId("dimension_end").progressionKey("dimension_end_discovered").build());
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(path);
    }
}
