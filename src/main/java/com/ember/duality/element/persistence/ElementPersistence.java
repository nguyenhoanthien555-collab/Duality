package com.ember.duality.element.persistence;

import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementStorage;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * Handles NBT serialization and deserialization for {@link ElementStorage}.
 * Uses integer versioning (v1) and putUUID()/getUUID() for entity UUID fields in NBT.
 */
public final class ElementPersistence {

    public static final String NBT_KEY = "duality:elements";
    public static final int CURRENT_VERSION = 1;

    private ElementPersistence() {}

    /**
     * Serializes an ElementStorage instance to CompoundTag.
     */
    public static CompoundTag save(ElementStorage storage) {
        CompoundTag root = new CompoundTag();
        root.putInt("version", CURRENT_VERSION);

        ListTag list = new ListTag();
        for (ElementAffliction affliction : storage.getAllAfflictions()) {
            list.add(affliction.save());
        }
        root.put("afflictions", list);

        return root;
    }

    /**
     * Deserializes an ElementStorage instance from CompoundTag.
     */
    public static ElementStorage load(CompoundTag root) {
        ElementStorage storage = new ElementStorage();
        if (root == null || !root.contains("afflictions", Tag.TAG_LIST)) {
            return storage;
        }

        int version = root.getInt("version");
        if (version > CURRENT_VERSION) {
            // Forward compatibility warning log fallback
            return storage;
        }

        ListTag list = root.getList("afflictions", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag aTag = list.getCompound(i);
            try {
                ElementAffliction affliction = ElementAffliction.load(aTag);
                storage.setAfflictionDirect(affliction);
            } catch (Exception ignored) {}
        }

        return storage;
    }
}
