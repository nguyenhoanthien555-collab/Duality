package com.ember.duality.codex;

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
            CodexEntry entry = CodexEntry.builder()
                    .entryId(id)
                    .category(new ResourceLocation(entryTag.getString("Category")))
                    .state(CodexDiscoveryState.valueOf(entryTag.getString("State")))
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
        CodexEntry entry = entries.computeIfAbsent(entryId, k ->
                CodexEntry.builder().entryId(k).category(category).unlockTimestamp(gameTime).state(CodexDiscoveryState.DISCOVERED).build());
        if (entry.getState() == CodexDiscoveryState.UNKNOWN) {
            entry.setState(CodexDiscoveryState.DISCOVERED);
            setDirty();
        }
    }

    public void completeEntry(String entryId, ResourceLocation category) {
        CodexEntry entry = entries.computeIfAbsent(entryId, k ->
                CodexEntry.builder().entryId(k).category(category).state(CodexDiscoveryState.MASTERED).build());
        if (!entry.getState().isMastered()) {
            entry.setState(CodexDiscoveryState.MASTERED);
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
