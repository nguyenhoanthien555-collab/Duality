package com.ember.duality.element.network;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ClientElementCacheSyncTest {

    private static final ResourceLocation FIRE = new ResourceLocation("duality", "fire");
    private static final ResourceLocation WIND = new ResourceLocation("duality", "wind");
    private static final ResourceLocation ICE = new ResourceLocation("duality", "ice");

    @BeforeEach
    void setUp() {
        ClientElementCache.clearAll();
    }

    @Test
    void updatesCanonicalCacheByUuidAndEntityId() {
        UUID entityUuid = UUID.randomUUID();
        int entityId = 42;
        AfflictionSnapshot fireSnap = new AfflictionSnapshot(FIRE, 100, 1, 1, 10L);

        ClientElementCache.updateSnapshot(entityUuid, entityId, List.of(fireSnap), 50L);

        List<AfflictionSnapshot> byUuid = ClientElementCache.getAfflictions(entityUuid);
        List<AfflictionSnapshot> byId = ClientElementCache.getAfflictions(entityId);

        assertEquals(1, byUuid.size());
        assertEquals(1, byId.size());
        assertEquals(FIRE, byUuid.get(0).elementId());
        assertEquals(FIRE, byId.get(0).elementId());
        assertTrue(ClientElementCache.hasElement(entityUuid, FIRE));

        // Test client package delegation
        var clientSnap = com.ember.duality.element.client.ClientElementCache.getElement(entityUuid, FIRE);
        assertNotNull(clientSnap);
        assertEquals(FIRE, clientSnap.elementId());
        assertTrue(com.ember.duality.element.client.ClientElementCache.hasElement(entityUuid, FIRE));
    }

    @Test
    void caseA_normalUpdate_advancesTimestamp() {
        UUID entityUuid = UUID.randomUUID();
        int entityId = 100;
        AfflictionSnapshot snap1 = new AfflictionSnapshot(FIRE, 100, 1, 1, 10L);
        AfflictionSnapshot snap2 = new AfflictionSnapshot(WIND, 80, 1, 1, 20L);

        ClientElementCache.updateSnapshot(entityUuid, entityId, List.of(snap1), 100L);
        assertEquals(1, ClientElementCache.getAfflictions(entityUuid).size());
        assertEquals(FIRE, ClientElementCache.getAfflictions(entityUuid).get(0).elementId());

        ClientElementCache.updateSnapshot(entityUuid, entityId, List.of(snap2), 110L);
        assertEquals(1, ClientElementCache.getAfflictions(entityUuid).size());
        assertEquals(WIND, ClientElementCache.getAfflictions(entityUuid).get(0).elementId());
    }

    @Test
    void caseB_oldPacket_rejected() {
        UUID entityUuid = UUID.randomUUID();
        int entityId = 100;
        AfflictionSnapshot snap100 = new AfflictionSnapshot(FIRE, 100, 1, 1, 10L);
        AfflictionSnapshot snap110 = new AfflictionSnapshot(WIND, 80, 1, 1, 20L);
        AfflictionSnapshot snap105 = new AfflictionSnapshot(ICE, 60, 1, 1, 15L);

        ClientElementCache.updateSnapshot(entityUuid, entityId, List.of(snap100), 100L);
        ClientElementCache.updateSnapshot(entityUuid, entityId, List.of(snap110), 110L);
        assertEquals(1, ClientElementCache.getAfflictions(entityUuid).size());
        assertEquals(WIND, ClientElementCache.getAfflictions(entityUuid).get(0).elementId());

        // Stale packet at 105 arrives after 110 -> must be rejected
        ClientElementCache.updateSnapshot(entityUuid, entityId, List.of(snap105), 105L);
        assertEquals(1, ClientElementCache.getAfflictions(entityUuid).size());
        assertEquals(WIND, ClientElementCache.getAfflictions(entityUuid).get(0).elementId());
    }

    @Test
    void caseC_removeThenStaleUpdate_rejected_stateRemainsAbsent() {
        UUID entityUuid = UUID.randomUUID();
        int entityId = 100;
        AfflictionSnapshot snap100 = new AfflictionSnapshot(FIRE, 100, 1, 1, 10L);
        AfflictionSnapshot snap110 = new AfflictionSnapshot(WIND, 80, 1, 1, 20L);

        // CREATE 100
        ClientElementCache.updateSnapshot(entityUuid, entityId, List.of(snap100), 100L);
        assertEquals(1, ClientElementCache.getAfflictions(entityUuid).size());

        // REMOVE / EMPTY 120 (e.g. element expired or cleared on death)
        ClientElementCache.updateSnapshot(entityUuid, entityId, Collections.emptyList(), 120L);
        assertTrue(ClientElementCache.getAfflictions(entityUuid).isEmpty());
        assertFalse(ClientElementCache.hasElement(entityUuid, FIRE));

        // Delayed stale UPDATE 110 arrives after REMOVE 120 -> MUST BE REJECTED, MUST NOT RESURRECT STATE
        ClientElementCache.updateSnapshot(entityUuid, entityId, List.of(snap110), 110L);
        assertTrue(ClientElementCache.getAfflictions(entityUuid).isEmpty(), "Stale packet must not resurrect cleared state");
        assertFalse(ClientElementCache.hasElement(entityUuid, WIND));
    }

    @Test
    void caseD_removeThenNewUpdate_accepted_stateRecreated() {
        UUID entityUuid = UUID.randomUUID();
        int entityId = 100;
        AfflictionSnapshot snap100 = new AfflictionSnapshot(FIRE, 100, 1, 1, 10L);
        AfflictionSnapshot snap130 = new AfflictionSnapshot(ICE, 60, 1, 1, 30L);

        // CREATE 100 -> REMOVE 120
        ClientElementCache.updateSnapshot(entityUuid, entityId, List.of(snap100), 100L);
        ClientElementCache.updateSnapshot(entityUuid, entityId, Collections.emptyList(), 120L);
        assertTrue(ClientElementCache.getAfflictions(entityUuid).isEmpty());

        // Fresh CREATE/UPDATE 130 arrives after REMOVE 120 -> MUST BE ACCEPTED
        ClientElementCache.updateSnapshot(entityUuid, entityId, List.of(snap130), 130L);
        assertEquals(1, ClientElementCache.getAfflictions(entityUuid).size());
        assertEquals(ICE, ClientElementCache.getAfflictions(entityUuid).get(0).elementId());
        assertTrue(ClientElementCache.hasElement(entityUuid, ICE));
    }

    @Test
    void caseE_entityIdReuse_independentState() {
        UUID uuidA = UUID.randomUUID();
        UUID uuidB = UUID.randomUUID();
        int sharedEntityId = 42;
        AfflictionSnapshot snapA = new AfflictionSnapshot(FIRE, 100, 1, 1, 10L);
        AfflictionSnapshot snapB = new AfflictionSnapshot(ICE, 80, 1, 1, 25L);

        // Entity A is active on ID 42 at tick 100
        ClientElementCache.updateSnapshot(uuidA, sharedEntityId, List.of(snapA), 100L);
        assertEquals(1, ClientElementCache.getAfflictions(uuidA).size());
        assertEquals(1, ClientElementCache.getAfflictions(sharedEntityId).size());
        assertEquals(FIRE, ClientElementCache.getAfflictions(sharedEntityId).get(0).elementId());

        // Entity A leaves/unloads
        ClientElementCache.clear(uuidA);
        ClientElementCache.clear(sharedEntityId);
        assertTrue(ClientElementCache.getAfflictions(uuidA).isEmpty());
        assertTrue(ClientElementCache.getAfflictions(sharedEntityId).isEmpty());

        // Entity B spawns and reuses entity ID 42 at tick 130
        ClientElementCache.updateSnapshot(uuidB, sharedEntityId, List.of(snapB), 130L);

        // Lookups on entity ID 42 must return ONLY Entity B's state (ICE), not A (FIRE)
        assertEquals(1, ClientElementCache.getAfflictions(sharedEntityId).size());
        assertEquals(ICE, ClientElementCache.getAfflictions(sharedEntityId).get(0).elementId());
        assertEquals(1, ClientElementCache.getAfflictions(uuidB).size());
        assertTrue(ClientElementCache.getAfflictions(uuidA).isEmpty());
    }

    @Test
    void caseF_stalePacketAfterEntityReplacement_cannotAffectNewEntity() {
        UUID uuidA = UUID.randomUUID();
        UUID uuidB = UUID.randomUUID();
        int sharedEntityId = 42;
        AfflictionSnapshot snapA_old = new AfflictionSnapshot(FIRE, 100, 1, 1, 10L);
        AfflictionSnapshot snapB_current = new AfflictionSnapshot(ICE, 80, 1, 1, 25L);

        // Entity B is active on ID 42 at tick 130
        ClientElementCache.updateSnapshot(uuidB, sharedEntityId, List.of(snapB_current), 130L);

        // Delayed out-of-order packet for UUID A at tick 110 arrives
        ClientElementCache.updateSnapshot(uuidA, sharedEntityId, List.of(snapA_old), 110L);

        // ID 42 must still map to Entity B's state (ICE)
        List<AfflictionSnapshot> currentIdAfflictions = ClientElementCache.getAfflictions(sharedEntityId);
        assertEquals(1, currentIdAfflictions.size());
        assertEquals(ICE, currentIdAfflictions.get(0).elementId());
        assertTrue(ClientElementCache.hasElement(uuidB, ICE));
    }

    @Test
    void resistanceArrivingBeforeAfflictionsIsNotShadowedAndSurvivesExpiry() {
        UUID entityUuid = UUID.randomUUID();
        int entityId = 77;
        com.ember.duality.element.resistance.ResistanceProfile profile =
                new com.ember.duality.element.resistance.ResistanceProfile.Builder()
                        .genericDamageMultiplier(0.5f)
                        .resistance(FIRE, 0.25f)
                        .vulnerability(ICE, 1.5f)
                        .blacklistPair(FIRE, ICE)
                        .build();

        // Resistance arrives before any affliction snapshot
        ClientElementCache.updateResistance(entityId, profile);
        assertEquals(0.5f, ClientElementCache.getResistance(entityId).getGenericDamageMultiplier(), 1e-6f);

        // Affliction arrives — must NOT shadow RESISTANCE_CACHE with ResistanceProfile.DEFAULT
        ClientElementCache.updateSnapshot(entityUuid, entityId, List.of(new AfflictionSnapshot(FIRE, 100, 1, 1, 10L)), 20L);
        assertEquals(0.5f, ClientElementCache.getResistance(entityId).getGenericDamageMultiplier(), 1e-6f);
        assertEquals(0.5f, ClientElementCache.getResistance(entityUuid).getGenericDamageMultiplier(), 1e-6f);
        assertEquals(0.25f, ClientElementCache.getResistance(entityUuid).getResistance(FIRE), 1e-6f);

        // Affliction expires — must NOT wipe entity resistance
        ClientElementCache.updateSnapshot(entityUuid, entityId, Collections.emptyList(), 40L);
        assertTrue(ClientElementCache.getAfflictions(entityUuid).isEmpty());
        assertEquals(0.5f, ClientElementCache.getResistance(entityId).getGenericDamageMultiplier(), 1e-6f);
        assertEquals(0.5f, ClientElementCache.getResistance(entityUuid).getGenericDamageMultiplier(), 1e-6f);
        assertEquals(1.5f, ClientElementCache.getResistance(entityUuid).getVulnerability(ICE), 1e-6f);
        assertTrue(ClientElementCache.getResistance(entityUuid).isPairBlacklisted(FIRE, ICE, true));
    }

    @Test
    void resistanceProfileNbtRoundTripsAllFields() {
        com.ember.duality.element.resistance.ResistanceProfile original =
                new com.ember.duality.element.resistance.ResistanceProfile.Builder()
                        .genericDamageMultiplier(0.6f)
                        .reactionMultiplier(0.4f)
                        .damageOverTimeMultiplier(1.2f)
                        .healingMultiplier(0.8f)
                        .resistance(FIRE, 0.35f)
                        .vulnerability(ICE, 1.75f)
                        .immunity(WIND)
                        .blacklistReaction(new ResourceLocation("duality", "collapse"))
                        .blacklistPair(FIRE, ICE)
                        .build();

        com.ember.duality.element.resistance.ResistanceProfile restored =
                com.ember.duality.element.resistance.ResistanceProfile.fromNBT(original.toNBT());

        assertEquals(0.6f, restored.getGenericDamageMultiplier(), 1e-6f);
        assertEquals(0.4f, restored.getReactionMultiplier(), 1e-6f);
        assertEquals(1.2f, restored.getDamageOverTimeMultiplier(), 1e-6f);
        assertEquals(0.8f, restored.getHealingMultiplier(), 1e-6f);
        assertEquals(0.35f, restored.getResistance(FIRE), 1e-6f);
        assertEquals(1.75f, restored.getVulnerability(ICE), 1e-6f);
        assertTrue(restored.isImmune(WIND));
        assertTrue(restored.isReactionBlacklisted(new ResourceLocation("duality", "collapse")));
        assertTrue(restored.isPairBlacklisted(FIRE, ICE, true));
    }

    @Test
    void clientAdapterPreservesMaxDurationSourceAndMetadata() {
        UUID entityUuid = UUID.randomUUID();
        UUID casterId = UUID.randomUUID();
        net.minecraft.nbt.CompoundTag meta = new net.minecraft.nbt.CompoundTag();
        meta.putBoolean("duality:wet", true);
        com.ember.duality.element.AfflictionSource src =
                com.ember.duality.element.AfflictionSource.ability(casterId, new ResourceLocation("duality", "tidal_wave"));
        AfflictionSnapshot netSnap = new AfflictionSnapshot(FIRE, 40, 120, 3, 2, 100L, src, meta);

        ClientElementCache.updateSnapshot(entityUuid, 55, List.of(netSnap), 110L);

        var adapted = com.ember.duality.element.client.ClientElementCache.getElement(entityUuid, FIRE);
        assertNotNull(adapted);
        assertEquals(120, adapted.maxDuration());
        assertEquals(40, adapted.remainingDuration());
        assertEquals(3, adapted.stackCount());
        assertEquals(2, adapted.intensity());
        assertEquals(src, adapted.source());
        assertTrue(adapted.metadata().getBoolean("duality:wet"));
    }
}
