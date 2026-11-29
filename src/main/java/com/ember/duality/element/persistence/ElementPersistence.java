package com.ember.duality.element.persistence;

import com.ember.duality.Duality;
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
            // Dropping the whole list is the right call — a future schema is not safe to guess at — but
            // the log line this comment used to only describe was never actually written, so a player
            // moving a world back to an older Duality build lost every elemental affliction on every
            // entity with nothing anywhere to say it had happened.
            Duality.LOGGER.warn("Elemental data was saved by a newer format (v{} > v{}); "
                    + "discarding {} affliction(s) this version cannot read",
                    version, CURRENT_VERSION, root.getList("afflictions", Tag.TAG_COMPOUND).size());
            return storage;
        }

        ListTag list = root.getList("afflictions", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag aTag = list.getCompound(i);
            try {
                ElementAffliction affliction = ElementAffliction.load(aTag);
                storage.setAfflictionDirect(affliction);
            } catch (Exception e) {
                // Skipping one bad entry is better than failing the entity's whole load, but silence
                // made a recurring corruption indistinguishable from an affliction that had expired.
                Duality.LOGGER.warn("Skipping unreadable elemental affliction at index {} of {}: {}",
                        i, list.size(), e.getMessage());
            }
        }

        return storage;
    }
}
