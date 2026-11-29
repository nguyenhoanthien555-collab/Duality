package com.ember.duality.content;

import com.ember.duality.Duality;
import com.ember.duality.boss.BossRegistry;
import com.ember.duality.client.DefaultProfiles;
import com.ember.duality.codex.CodexRegistry;
import com.ember.duality.combatfeel.CombatFeelRegistry;
import com.ember.duality.elite.EliteRegistry;
import com.ember.duality.resonance.ResonanceRegistry;
import com.ember.duality.sound.SoundRegistry;
import com.ember.duality.threat.ThreatRegistry;
import com.ember.duality.ui.UIRegistry;
import com.ember.duality.vfx.VFXRegistry;
import com.ember.duality.worldevent.WorldEventRegistry;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

/**
 * Forge resource reload listener for Duality JSON content.
 *
 * Registered on the server event bus during AddReloadListenerEvent.
 * On reload (including /reload command), this listener:
 * 1. Clears ContentRegistry
 * 2. Clears framework registries (Sound, VFX, CombatFeel, UI, Codex)
 * 3. Re-registers DefaultProfiles (built-in presets)
 * 4. Re-parses all JSON content from data packs
 * 5. Validates and registers into framework registries
 *
 * Renderer caches are invalidated via RendererManager automatically.
 *
 * <p>Not dist-filtered. {@link AddReloadListenerEvent} is fired by the server as it builds its
 * reloadable resources, so a {@code Dist.CLIENT} subscriber is never registered on a dedicated
 * server and no Duality content — world events, bosses, sounds, VFX, combat feel, UI, codex,
 * elites — loads there at all. Single-player hides this: its integrated server runs inside the
 * physical client. Every other reload listener in the project is registered unfiltered.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class ContentReloadListener {

    private ContentReloadListener() {}

    @SubscribeEvent
    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener(new DualityContentListener());
        Duality.LOGGER.debug("ContentReloadListener: registered");
    }

    /**
     * Internal listener that hooks into Forge's JSON reload pipeline.
     */
    private static class DualityContentListener extends SimpleJsonResourceReloadListener {

        private static final Gson GSON = new Gson();

        DualityContentListener() {
            // The directory is namespace-relative: "content" reads data/<ns>/content/** —
            // matching both the shipped layout (data/duality/content/...) and the key shape the
            // extractors below parse ("content/bosses/x.json"). "duality/content" matched nothing
            // and the whole JSON pipeline silently loaded zero entries on every server.
            super(GSON, "content");
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> elements,
                             ResourceManager manager, ProfilerFiller profiler) {
            // Convert JsonElement map to JsonObject map
            Map<ResourceLocation, JsonObject> objects = new LinkedHashMap<>();
            for (Map.Entry<ResourceLocation, JsonElement> e : elements.entrySet()) {
                if (e.getValue().isJsonObject()) {
                    objects.put(e.getKey(), e.getValue().getAsJsonObject());
                }
            }

            Duality.LOGGER.info("ContentReloadListener: reloading {} content files", objects.size());

            // Clear all registries to prevent stale entries
            ContentRegistry.clear();
            BossRegistry.clear(); SoundRegistry.clear();
            VFXRegistry.clear(); CombatFeelRegistry.clear(); UIRegistry.clear();
            CodexRegistry.clear(); ThreatRegistry.clear(); ResonanceRegistry.clear();
            EliteRegistry.clear();
            WorldEventRegistry.clear();

            // 3. Re-register built-in defaults
            DefaultProfiles.registerAll();
            // The hidden hunters' elite profiles are the one lane registerAll() cannot carry:
            // EliteRegistry's class-init binds vanilla entity types (live registries), while
            // registerAll() doubles as the headless tests' fixture entry point and must stay
            // constructible in a plain JVM.
            DefaultProfiles.registerHiddenHunterElites();

            // 3. Group by content type from the folder structure
            // Path format: duality/content/{type}/{entry_id}.json
            Map<ContentSource.ContentType, Map<String, JsonObject>> grouped = new EnumMap<>(ContentSource.ContentType.class);

            for (Map.Entry<ResourceLocation, JsonObject> entry : objects.entrySet()) {
                ResourceLocation key = entry.getKey();
                String path = key.getPath(); // "content/sounds/combat_melee.json"
                String folder = extractFolder(path);
                String entryId = key.getNamespace() + ":" + extractEntryId(path);

                ContentSource.ContentType type = ContentSource.ContentType.fromFolder(folder);
                if (type == null) {
                    ContentRegistry.addError(new ContentException("reload", entryId,
                            ContentException.ContentErrorType.INVALID_CATEGORY,
                            "Unknown content folder: " + folder));
                    continue;
                }

                grouped.computeIfAbsent(type, k -> new LinkedHashMap<>())
                        .put(entryId, entry.getValue());
            }

            // 4. Load each type
            int totalLoaded = 0;
            for (Map.Entry<ContentSource.ContentType, Map<String, JsonObject>> group : grouped.entrySet()) {
                String sourceId = "reload:" + group.getKey().folderName;
                int loaded = ContentLoader.load(sourceId, group.getKey(), group.getValue());
                totalLoaded += loaded;

                // Track source
                ContentSource.Builder src = ContentSource.builder()
                        .namespace("duality").sourcePath(group.getKey().folderName)
                        .contentType(group.getKey());
                for (String eid : group.getValue().keySet()) src.addEntryId(eid);
                ContentRegistry.registerSource(src.build());
            }

            Duality.LOGGER.info("ContentReloadListener: loaded {} entries, {} errors",
                    totalLoaded, ContentRegistry.getErrorCount());

            if (ContentRegistry.hasErrors()) {
                Duality.LOGGER.warn("ContentReloadListener: validation errors found:");
                for (ContentException err : ContentRegistry.getErrors()) {
                    Duality.LOGGER.warn("  {}", err.getMessage());
                }
            }
        }

        private static String extractFolder(String path) {
            // Key shape as the reload listener hands it over (FileToIdConverter.fileToId has
            // already stripped the "content/" prefix and the ".json" suffix): "sounds/combat_melee"
            // → "sounds"
            int slash = path.indexOf('/');
            return slash > 0 ? path.substring(0, slash) : "unknown";
        }

        private static String extractEntryId(String path) {
            // "sounds/combat_melee" → "combat_melee" — the ".json" suffix is already gone
            int slash = path.lastIndexOf('/');
            return slash >= 0 ? path.substring(slash + 1) : path;
        }
    }
}
