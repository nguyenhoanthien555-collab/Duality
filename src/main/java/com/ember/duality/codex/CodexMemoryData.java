package com.ember.duality.codex;

import com.ember.duality.Duality;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Backend architecture for Living Codex entries.
 */
public class CodexMemoryData extends SavedData {

    private static final String FILE_NAME = "duality_codex_memory";
    private final Map<String, CodexEntry> entries = new ConcurrentHashMap<>();

    public static CodexMemoryData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
                CodexMemoryData::load,
                CodexMemoryData::new,
                FILE_NAME
        );
    }

    public CodexMemoryData() {}

    public static CodexMemoryData load(CompoundTag tag) {
        CodexMemoryData data = new CodexMemoryData();
        CompoundTag entriesTag = tag.getCompound("Entries");
        for (String id : entriesTag.getAllKeys()) {
            CompoundTag entryTag = entriesTag.getCompound(id);
            // SavedData loads run unguarded at the vanilla layer: one corrupt entry must not
            // make the whole world unloadable. A bad category id skips the entry (the next
            // unlock recreates it); a bad state resets to UNKNOWN, which costs one re-unlock.
            ResourceLocation category = ResourceLocation.tryParse(entryTag.getString("Category"));
            if (category == null) {
                Duality.LOGGER.warn("Skipping unreadable codex entry '{}' — bad category id", id);
                continue;
            }
            CodexDiscoveryState state;
            try {
                state = CodexDiscoveryState.valueOf(entryTag.getString("State"));
            } catch (IllegalArgumentException badState) {
                Duality.LOGGER.warn("Codex entry '{}' has an unreadable state — resetting to UNKNOWN", id);
                state = CodexDiscoveryState.UNKNOWN;
            }
            CodexEntry entry = CodexEntry.builder()
                    .entryId(id)
                    .category(category)
                    .state(state)
                    .unlockTimestamp(entryTag.getLong("UnlockTimestamp"))
                    .build();
            data.entries.put(id, entry);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        CompoundTag entriesTag = new CompoundTag();
        entries.forEach((id, entry) -> {
            CompoundTag entryTag = new CompoundTag();
            entryTag.putString("Category", entry.getCategory().toString());
            entryTag.putString("State", entry.getState().name());
            entryTag.putLong("UnlockTimestamp", entry.getUnlockTimestamp());
            entriesTag.put(id, entryTag);
        });
        tag.put("Entries", entriesTag);
        return tag;
    }

    public void discoverEntry(String entryId, ResourceLocation category, long gameTime) {
        updateEntryState(entryId, category, CodexDiscoveryState.DISCOVERED, gameTime);
    }

    public void completeEntry(String entryId, ResourceLocation category) {
        updateEntryState(entryId, category, CodexDiscoveryState.MASTERED, 0L);
    }

    public void updateEntryState(String entryId, ResourceLocation category, CodexDiscoveryState state, long gameTime) {
        CodexEntry entry = entries.computeIfAbsent(entryId, k ->
                CodexEntry.builder().entryId(k).category(category).unlockTimestamp(gameTime).state(state).build());
        if (entry.getState() != state) {
            entry.setState(state);
            setDirty();
        }
    }

    public CodexDiscoveryState getEntryState(String entryId) {
        CodexEntry entry = entries.get(entryId);
        return entry != null ? entry.getState() : CodexDiscoveryState.UNKNOWN;
    }

    public Map<String, CodexEntry> getAllEntries() {
        return Collections.unmodifiableMap(entries);
    }
}
