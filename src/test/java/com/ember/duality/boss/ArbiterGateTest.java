package com.ember.duality.boss;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The one-per-world gate on the Arbiter encounter, as a piece of saved data.
 *
 * <p>Two contracts live here. The first is ordinary persistence: everything the gate remembers —
 * defeated, ever-manifested, the scar's position, the attempt count — must survive a
 * save/load cycle, because the gate's whole promise is that it outlives relogs, crashes and
 * world restarts. The second is the D5 state machine: manifestation never consumes the gate,
 * player death never touches it, and exactly one event — the Arbiter's death — ever does.
 *
 * <p>The headless route is the class's own {@code save}/{@code load}; {@code get(ServerLevel)} is
 * the only Minecraft-bound part and is exercised in live verification.
 *
 * <p>=== DESIGN BIBLE REFERENCE ===
 * 09_THE_ARBITER.md §17 — Non-Negotiable Rules (rule 4: death is permanent)
 */
class ArbiterGateTest {

    private static final ResourceLocation OVERWORLD = new ResourceLocation("minecraft", "overworld");
    private static final ResourceLocation THE_END = new ResourceLocation("minecraft", "the_end");

    // ===== DEFAULT STATE =====

    @Test
    @DisplayName("A fresh world's gate is open, unscarred and unconsumed")
    void freshGateIsOpen() {
        ArbiterGateData gate = new ArbiterGateData();

        assertFalse(gate.isDefeated(), "the Threshold starts answering");
        assertFalse(gate.hasEverManifested());
        assertEquals(0, gate.getManifestCount());
        assertEquals(BlockPos.ZERO, gate.getArenaCenter());
        assertNull(gate.getArenaDimension());
    }

    // ===== THE D5 STATE MACHINE =====

    @Test
    @DisplayName("Player death never consumes the gate: attempts stay re-openable until the kill")
    void playerDeathNeverConsumesTheGate() {
        ArbiterGateData gate = new ArbiterGateData();

        // Attempt one: manifest, the wielder falls, the fight resets. D5's exact semantics — the
        // gate has no notion of a player death, so this test never touches it between
        // manifestations. That absence is the contract; see ArbiterSpawnRouteTest for the source
        // pin that markDefeated() is called from exactly one place.
        gate.recordManifestation(new BlockPos(0, 64, 0), OVERWORLD, new long[]{1L, 2L});
        assertFalse(gate.isDefeated(), "manifestation itself must never consume the gate");

        // Attempt two: a fresh manifestation at a new scar, still open.
        gate.recordManifestation(new BlockPos(500, 40, -300), THE_END, new long[]{3L});
        assertFalse(gate.isDefeated());
        assertEquals(2, gate.getManifestCount(), "each attempt is recorded, so the gate stays honest");

        // The kill — the only consuming event.
        gate.markDefeated();
        assertTrue(gate.isDefeated(), "the first kill consumes the gate");
    }

    @Test
    @DisplayName("markDefeated is idempotent: the flag cannot be un-set or re-counted")
    void defeatIsIdempotent() {
        ArbiterGateData gate = new ArbiterGateData();
        gate.recordManifestation(new BlockPos(10, 70, 10), OVERWORLD, new long[0]);
        gate.markDefeated();
        gate.markDefeated();

        assertTrue(gate.isDefeated(), "once consumed, always consumed — nothing can reopen it");
        assertEquals(1, gate.getManifestCount(), "markDefeated never counts as a manifestation");
        assertEquals(new BlockPos(10, 70, 10), gate.getArenaCenter(),
                "markDefeated leaves the scar where the kill happened");
        // The data class does not police a defeated gate's other setters — refusing a
        // post-defeat manifestation is the handler's job (its manifest() checks isDefeated()
        // first; ArbiterSpawnRouteTest pins the source). A gate that must defend itself would
        // be a second copy of that rule drifting out of sync.
    }

    @Test
    @DisplayName("The newest manifestation's scar wins; older scars are simply left in the world")
    void newestArenaWins() {
        ArbiterGateData gate = new ArbiterGateData();
        gate.recordManifestation(new BlockPos(0, 64, 0), OVERWORLD, new long[]{1L});
        gate.recordManifestation(new BlockPos(200, 30, 200), THE_END, new long[]{2L});

        assertEquals(new BlockPos(200, 30, 200), gate.getArenaCenter());
        assertEquals(THE_END, gate.getArenaDimension());
        assertEquals(2, gate.getManifestCount());
    }

    // ===== THE D4 PLATFORM LEDGER (B4) =====

    @Test
    @DisplayName("Re-manifesting at the same scar merges the platform ledger; a new scar replaces it")
    void platformLedgerFollowsTheScar() {
        ArbiterGateData gate = new ArbiterGateData();

        // Attempt one at the scar: the route places two columns, then a lost attempt's phase-3
        // evolution removes one of them from the world. The ledger keeps both — removal never
        // edits the ledger, only the world.
        gate.recordManifestation(new BlockPos(0, 64, 0), OVERWORLD, new long[]{10L, 20L});

        // Attempt two at the same scar: the route re-floors what fell (10 again) plus a new
        // column. Same center means merge — 10 must not vanish, or the re-placed rim could never
        // be removed again.
        gate.recordManifestation(new BlockPos(0, 64, 0), OVERWORLD, new long[]{10L, 30L});
        assertArrayEquals(new long[]{10L, 20L, 30L}, sorted(gate.getPlatformBlocks()),
                "a re-manifestation at the same scar merges its placements into the ledger");

        // A manifestation elsewhere starts a fresh ledger — the new fight's evolution must never
        // reach back and un-place the old scar's blocks (D4: nothing is ever un-placed but by
        // the fight that owns it).
        gate.recordManifestation(new BlockPos(500, 40, -300), THE_END, new long[]{77L});
        assertArrayEquals(new long[]{77L}, sorted(gate.getPlatformBlocks()),
                "a new scar owns its own ledger alone");
    }

    @Test
    @DisplayName("The platform ledger survives the save/load cycle — the scar stays revocable-free forever")
    void platformLedgerRoundTrips() {
        ArbiterGateData gate = new ArbiterGateData();
        gate.recordManifestation(new BlockPos(120, -32, 45), THE_END, new long[]{5L, 9L, 400L});
        gate.markDefeated();

        ArbiterGateData restored = ArbiterGateData.load(gate.save(new CompoundTag()));

        assertArrayEquals(new long[]{5L, 9L, 400L}, sorted(restored.getPlatformBlocks()),
                "the D4 ledger must survive relogs — it is the only thing standing between the "
                        + "remembrance lock and someone's original terrain");
    }

    @Test
    @DisplayName("The ledger is handed out defensively: callers cannot rewrite history")
    void ledgerIsClonedOnRead() {
        ArbiterGateData gate = new ArbiterGateData();
        gate.recordManifestation(new BlockPos(0, 64, 0), OVERWORLD, new long[]{1L, 2L});

        long[] stolen = gate.getPlatformBlocks();
        stolen[0] = 999L;
        assertArrayEquals(new long[]{1L, 2L}, sorted(gate.getPlatformBlocks()),
                "mutating the returned ledger must not change the gate's");
    }

    /** Sorted copy — union() returns sorted output, and tests compare against sorted expectations. */
    private static long[] sorted(long[] values) {
        long[] copy = values.clone();
        java.util.Arrays.sort(copy);
        return copy;
    }

    // ===== PERSISTENCE =====

    @Test
    @DisplayName("A consumed gate round-trips exactly: the death is permanent across saves")
    void consumedGateRoundTrips() {
        ArbiterGateData gate = new ArbiterGateData();
        gate.recordManifestation(new BlockPos(120, -32, 45), THE_END, new long[0]);
        gate.markDefeated();

        ArbiterGateData restored = ArbiterGateData.load(gate.save(new CompoundTag()));

        assertTrue(restored.isDefeated(), "a relog must not resurrect the Arbiter (doc 09 §17.4)");
        assertTrue(restored.hasEverManifested());
        assertEquals(1, restored.getManifestCount());
        assertEquals(new BlockPos(120, -32, 45), restored.getArenaCenter());
        assertEquals(THE_END, restored.getArenaDimension());
    }

    @Test
    @DisplayName("An untouched gate round-trips as untouched")
    void freshGateRoundTrips() {
        ArbiterGateData restored = ArbiterGateData.load(new ArbiterGateData().save(new CompoundTag()));

        assertFalse(restored.isDefeated());
        assertFalse(restored.hasEverManifested());
        assertEquals(0, restored.getManifestCount());
        assertEquals(BlockPos.ZERO, restored.getArenaCenter());
        assertNull(restored.getArenaDimension());
    }
}
