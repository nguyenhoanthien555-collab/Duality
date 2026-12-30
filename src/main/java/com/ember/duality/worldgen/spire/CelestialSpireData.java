package com.ember.duality.worldgen.spire;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashSet;
import java.util.Set;

/** Tracks which Celestial Spire sanctums have spawned or defeated Solariel (supports rematch altar). */
public class CelestialSpireData extends SavedData {

    private static final String NAME = "duality_celestial_spire";
    private final Set<Long> spawned = new HashSet<>();
    private final Set<Long> defeated = new HashSet<>();

    public static CelestialSpireData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
                CelestialSpireData::load, CelestialSpireData::new, NAME);
    }

    private static CelestialSpireData load(CompoundTag tag) {
        CelestialSpireData data = new CelestialSpireData();
        for (Tag t : tag.getList("Spawned", Tag.TAG_LONG)) data.spawned.add(((LongTag) t).getAsLong());
        for (Tag t : tag.getList("Defeated", Tag.TAG_LONG)) data.defeated.add(((LongTag) t).getAsLong());
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag s = new ListTag();
        spawned.forEach(k -> s.add(LongTag.valueOf(k)));
        ListTag d = new ListTag();
        defeated.forEach(k -> d.add(LongTag.valueOf(k)));
        tag.put("Spawned", s);
        tag.put("Defeated", d);
        return tag;
    }

    public boolean isSpawned(long key) { return spawned.contains(key); }
    public boolean isDefeated(long key) { return defeated.contains(key); }

    public void markSpawned(long key) {
        if (spawned.add(key)) setDirty();
    }

    public void markDefeated(long key) {
        if (defeated.add(key)) setDirty();
    }

    public boolean clearForRematch(long key) {
        boolean removed = defeated.remove(key);
        spawned.remove(key);
        if (removed) setDirty();
        return removed;
    }
}
