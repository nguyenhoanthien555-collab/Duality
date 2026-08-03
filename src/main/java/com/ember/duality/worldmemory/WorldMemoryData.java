package com.ember.duality.worldmemory;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Server-authoritative persistent World Memory system.
 * Remembers defeated bosses, discovered structures, relics obtained, player choices, world events, and Chronicle records.
 */
public class WorldMemoryData extends SavedData {

    private static final String FILE_NAME = "duality_world_memory";

    private final Set<String> defeatedBosses = ConcurrentHashMap.newKeySet();
    private final Set<String> discoveredStructures = ConcurrentHashMap.newKeySet();
    private final Set<String> relicsObtained = ConcurrentHashMap.newKeySet();
    private final Map<String, String> playerChoices = new ConcurrentHashMap<>();
    private final Set<String> recordedEvents = ConcurrentHashMap.newKeySet();
    private final List<ChronicleRecord> chronicleRecords = new CopyOnWriteArrayList<>();

    public record ChronicleRecord(String title, String description, long gameTime) {
        public CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putString("Title", title);
            tag.putString("Description", description);
            tag.putLong("Time", gameTime);
            return tag;
        }

        public static ChronicleRecord load(CompoundTag tag) {
            return new ChronicleRecord(
                    tag.getString("Title"),
                    tag.getString("Description"),
                    tag.getLong("Time")
            );
        }
    }

    public static WorldMemoryData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
                WorldMemoryData::load,
                WorldMemoryData::new,
                FILE_NAME
        );
    }

    public WorldMemoryData() {}

    public static WorldMemoryData load(CompoundTag tag) {
        WorldMemoryData data = new WorldMemoryData();

        ListTag bosses = tag.getList("DefeatedBosses", Tag.TAG_STRING);
        for (int i = 0; i < bosses.size(); i++) data.defeatedBosses.add(bosses.getString(i));

        ListTag structs = tag.getList("DiscoveredStructures", Tag.TAG_STRING);
        for (int i = 0; i < structs.size(); i++) data.discoveredStructures.add(structs.getString(i));

        ListTag relics = tag.getList("RelicsObtained", Tag.TAG_STRING);
        for (int i = 0; i < relics.size(); i++) data.relicsObtained.add(relics.getString(i));

        CompoundTag choices = tag.getCompound("PlayerChoices");
        for (String key : choices.getAllKeys()) data.playerChoices.put(key, choices.getString(key));

        ListTag events = tag.getList("RecordedEvents", Tag.TAG_STRING);
        for (int i = 0; i < events.size(); i++) data.recordedEvents.add(events.getString(i));

        ListTag records = tag.getList("ChronicleRecords", Tag.TAG_COMPOUND);
        for (int i = 0; i < records.size(); i++) {
            data.chronicleRecords.add(ChronicleRecord.load(records.getCompound(i)));
        }

        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag bosses = new ListTag();
        for (String b : defeatedBosses) bosses.add(StringTag.valueOf(b));
        tag.put("DefeatedBosses", bosses);

        ListTag structs = new ListTag();
        for (String s : discoveredStructures) structs.add(StringTag.valueOf(s));
        tag.put("DiscoveredStructures", structs);

        ListTag relics = new ListTag();
        for (String r : relicsObtained) relics.add(StringTag.valueOf(r));
        tag.put("RelicsObtained", relics);

        CompoundTag choices = new CompoundTag();
        playerChoices.forEach(choices::putString);
        tag.put("PlayerChoices", choices);

        ListTag events = new ListTag();
        for (String e : recordedEvents) events.add(StringTag.valueOf(e));
        tag.put("RecordedEvents", events);

        ListTag records = new ListTag();
        for (ChronicleRecord r : chronicleRecords) records.add(r.save());
        tag.put("ChronicleRecords", records);

        return tag;
    }

    // === Public API ===

    public boolean isBossDefeated(String bossId) { return defeatedBosses.contains(bossId); }
    public void markBossDefeated(String bossId) { if (defeatedBosses.add(bossId)) setDirty(); }

    public boolean isStructureDiscovered(String structId) { return discoveredStructures.contains(structId); }
    public void markStructureDiscovered(String structId) { if (discoveredStructures.add(structId)) setDirty(); }

    public boolean isRelicObtained(String relicId) { return relicsObtained.contains(relicId); }
    public void markRelicObtained(String relicId) { if (relicsObtained.add(relicId)) setDirty(); }

    public String getChoice(String key, String fallback) { return playerChoices.getOrDefault(key, fallback); }
    public void setChoice(String key, String value) { playerChoices.put(key, value); setDirty(); }

    public boolean hasEventOccurred(String eventId) { return recordedEvents.contains(eventId); }
    public void recordEvent(String eventId) { if (recordedEvents.add(eventId)) setDirty(); }

    public void addChronicleEntry(String title, String description, long gameTime) {
        while (chronicleRecords.size() >= 200) {
            chronicleRecords.remove(0);
        }
        chronicleRecords.add(new ChronicleRecord(title, description, gameTime));
        setDirty();
    }

    public List<ChronicleRecord> getChronicleRecords() {
        return Collections.unmodifiableList(chronicleRecords);
    }
}
