package com.ember.duality.api.element;

import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.ElementRegistry;
import com.ember.duality.element.reaction.ReactionDefinition;
import com.ember.duality.element.reaction.ReactionRegistry;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;

/**
 * Generates an automated api.json documentation artifact reflecting current API version, registered elements,
 * reactions, and config options.
 */
public final class ApiJsonGenerator {

    private static final Logger LOGGER = LogManager.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private ApiJsonGenerator() {}

    public static JsonObject generateApiJson() {
        JsonObject root = new JsonObject();
        root.addProperty("apiVersion", ElementApiVersion.CURRENT.getVersionString());
        root.addProperty("minecraftVersion", "1.20.1");
        root.addProperty("forgeVersion", "47.4.22");

        // Registered elements
        JsonArray elementsArray = new JsonArray();
        ElementRegistry.getAll().forEach(def -> {
            JsonObject elemObj = new JsonObject();
            elemObj.addProperty("id", def.getId().toString());
            elemObj.addProperty("displayNameKey", def.getDisplayNameKey());
            elemObj.addProperty("color", String.format("#%06X", def.getColor()));
            elemObj.addProperty("defaultDuration", def.getDefaultDuration());
            elementsArray.add(elemObj);
        });
        root.add("elements", elementsArray);

        // Registered reactions
        JsonArray reactionsArray = new JsonArray();
        for (ReactionDefinition reaction : ReactionRegistry.getAll()) {
            JsonObject reactObj = new JsonObject();
            reactObj.addProperty("id", reaction.getId().toString());
            reactObj.addProperty("primaryElement", reaction.getPrimaryElement().toString());
            reactObj.addProperty("secondaryElement", reaction.getSecondaryElement().toString());
            reactObj.addProperty("priority", reaction.getPriority());
            reactObj.addProperty("cooldownTicks", reaction.getCooldownTicks());
            reactionsArray.add(reactObj);
        }
        root.add("reactions", reactionsArray);

        // Endpoints
        JsonArray endpointsArray = new JsonArray();
        endpointsArray.add("com.ember.duality.api.element.ElementApi");
        endpointsArray.add("com.ember.duality.api.element.ReactionApi");
        endpointsArray.add("com.ember.duality.api.element.ResistanceApi");
        endpointsArray.add("com.ember.duality.api.element.ElementApiRegistry");
        root.add("endpoints", endpointsArray);

        // Config summary
        JsonObject configObj = new JsonObject();
        configObj.addProperty("maxAfflictionsPerEntity", ElementConfig.maxAfflictionsPerEntity != null ? ElementConfig.maxAfflictionsPerEntity.get() : 9);
        configObj.addProperty("networkSyncInterval", ElementConfig.networkSyncInterval != null ? ElementConfig.networkSyncInterval.get() : 5);
        configObj.addProperty("enableReactionPackets", ElementConfig.enableReactionPackets != null ? ElementConfig.enableReactionPackets.get() : true);
        root.add("config", configObj);

        return root;
    }

    public static void exportToFile(File outputFile) {
        if (outputFile == null) return;
        try {
            if (!outputFile.getParentFile().exists()) {
                outputFile.getParentFile().mkdirs();
            }
            try (FileWriter writer = new FileWriter(outputFile)) {
                GSON.toJson(generateApiJson(), writer);
                LOGGER.info("Successfully exported Duality API documentation to {}", outputFile.getAbsolutePath());
            }
        } catch (IOException e) {
            LOGGER.error("Failed to export Duality API documentation to {}", outputFile.getAbsolutePath(), e);
        }
    }
}
