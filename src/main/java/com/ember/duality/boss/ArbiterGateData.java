package com.ember.duality.boss;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * The one-per-world gate on the Arbiter encounter — the {@code WorldMemoryData} SavedData pattern,
 * holding only what is true about this world's Threshold.
 *
 * <p>The gate is <b>not</b> a "has the fight started" flag: manifestation is re-attemptable any
 * number of times. It is consumed exactly once, on the first kill (doc 09 §17.4 — "The Arbiter's
 * death must be permanent"), and from that moment the Threshold is silent forever. Player death
 * never touches the gate (D5): the attempt resets, the Arbiter despawns, and the manifested arena
 * stays in place as a scar until the next manifestation.
 *
 * <p>=== DESIGN BIBLE REFERENCE ===
 * 09_THE_ARBITER.md §17 — Non-Negotiable Rules (rule 4: death is permanent)
 */
public class ArbiterGateData extends SavedData {

    private static final String FILE_NAME = "duality_arbiter_gate";

    private boolean defeated;
    private boolean everManifested;
    private int manifestCount;
    private BlockPos arenaCenter = BlockPos.ZERO;
    private ResourceLocation arenaDimension;

    /**
     * The positions the manifest route actually placed platform blocks at, as packed
     * {@link BlockPos#asLong()}s — the D4 ledger. Arena evolution (cracks, rim breaks, the
     * remembrance lock) may only ever touch these columns; original terrain inside the disc is
     * never recorded and therefore never un-placed.
     */
    private long[] platformBlocks = new long[0];

    public static ArbiterGateData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
                ArbiterGateData::load, ArbiterGateData::new, FILE_NAME);
    }

    public ArbiterGateData() {}

    public static ArbiterGateData load(CompoundTag tag) {
        ArbiterGateData data = new ArbiterGateData();
        data.defeated = tag.getBoolean("Defeated");
        data.everManifested = tag.getBoolean("EverManifested");
        data.manifestCount = tag.getInt("ManifestCount");
        if (tag.contains("ArenaX")) {
            data.arenaCenter = new BlockPos(
                    tag.getInt("ArenaX"), tag.getInt("ArenaY"), tag.getInt("ArenaZ"));
        }
        if (tag.contains("ArenaDimension")) {
            // SavedData loads run unguarded at the vanilla layer: one corrupt string here would
            // throw inside computeIfAbsent and make the whole world unloadable. tryParse's null
            // is the field's own "never recorded" state, which every use site already handles.
            data.arenaDimension = ResourceLocation.tryParse(tag.getString("ArenaDimension"));
        }
        if (tag.contains("PlatformBlocks")) {
            data.platformBlocks = tag.getLongArray("PlatformBlocks");
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putBoolean("Defeated", defeated);
        tag.putBoolean("EverManifested", everManifested);
        tag.putInt("ManifestCount", manifestCount);
        tag.putInt("ArenaX", arenaCenter.getX());
        tag.putInt("ArenaY", arenaCenter.getY());
        tag.putInt("ArenaZ", arenaCenter.getZ());
        if (arenaDimension != null) tag.putString("ArenaDimension", arenaDimension.toString());
        tag.putLongArray("PlatformBlocks", platformBlocks);
        return tag;
    }

    // ===== THE GATE =====

    /** True once the Arbiter has been killed in this world. Permanent — never cleared. */
    public boolean isDefeated() { return defeated; }

    /** Consumes the gate. Called from exactly one place: the Arbiter's death. */
    public void markDefeated() {
        if (!defeated) {
            defeated = true;
            setDirty();
        }
    }

    /** True once any manifestation has happened — used for stats and debug output, never to gate. */
    public boolean hasEverManifested() { return everManifested; }

    /**
     * Records a manifestation: the newest arena position wins; older scars are never un-placed.
     * The platform ledger follows the same rule — re-manifesting at the <em>same</em> scar merges
     * (the new placement may re-floor rim columns a lost attempt's phase-3 evolution removed),
     * while a manifestation elsewhere starts a fresh ledger, so the new fight's evolution can
     * never reach back and un-place the old scar's blocks (D4).
     */
    public void recordManifestation(BlockPos center, ResourceLocation dimension, long[] placedBlocks) {
        everManifested = true;
        manifestCount++;
        if (center.equals(arenaCenter) && platformBlocks.length > 0) {
            platformBlocks = union(platformBlocks, placedBlocks);
        } else {
            platformBlocks = placedBlocks.clone();
        }
        arenaCenter = center;
        arenaDimension = dimension;
        setDirty();
    }

    /** The D4 ledger: packed positions this world's current Threshold was placed at. */
    public long[] getPlatformBlocks() { return platformBlocks.clone(); }

    /** Sorted union of two packed-position arrays, without duplicates. */
    private static long[] union(long[] a, long[] b) {
        long[] merged = new long[a.length + b.length];
        System.arraycopy(a, 0, merged, 0, a.length);
        System.arraycopy(b, 0, merged, a.length, b.length);
        java.util.Arrays.sort(merged);
        int write = 0;
        for (int read = 0; read < merged.length; read++) {
            if (write == 0 || merged[read] != merged[write - 1]) {
                merged[write++] = merged[read];
            }
        }
        return java.util.Arrays.copyOf(merged, write);
    }

    public int getManifestCount() { return manifestCount; }
    public BlockPos getArenaCenter() { return arenaCenter; }
    public ResourceLocation getArenaDimension() { return arenaDimension; }
}
