package com.ember.duality.element.network;

import com.ember.duality.element.ElementIds;
import com.ember.duality.element.monster.ElementalMonsterState;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Server-to-client synchronization of Elemental Monster state (§6).
 *
 * <p>The packet rides the existing element sync infrastructure; what is asserted here is that its codec is
 * lossless and that the client table treats the payload as truth, including the cleared case.
 */
class ElementalMonsterSnapshotPacketTest {

    private static ElementalMonsterSnapshotPacket roundTrip(ElementalMonsterSnapshotPacket original) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        original.encode(buf);
        ElementalMonsterSnapshotPacket decoded = ElementalMonsterSnapshotPacket.decode(buf);
        assertEquals(0, buf.readableBytes(), "Decode must consume exactly what encode wrote");
        return decoded;
    }

    @BeforeEach
    void setUp() {
        ClientElementalMonsterCache.clear();
    }

    @Test
    @DisplayName("A populated snapshot survives the codec intact")
    void codecRoundTripWithElement() {
        ElementalMonsterSnapshotPacket original = new ElementalMonsterSnapshotPacket(
                77, ElementIds.FIRE, 3, 240, ElementalMonsterState.ENRAGED.ordinal(), 60, true, 1.5f);

        ElementalMonsterSnapshotPacket decoded = roundTrip(original);

        assertEquals(original, decoded);
        assertEquals(77, decoded.entityId());
        assertEquals(ElementIds.FIRE, decoded.elementId());
        assertEquals(3, decoded.intensity());
        assertEquals(240, decoded.remainingDuration());
        assertSame(ElementalMonsterState.ENRAGED, decoded.state());
        assertEquals(60, decoded.stateTicks());
        assertTrue(decoded.spellcaster());
        assertEquals(1.5f, decoded.cooldownMultiplier());
        assertTrue(decoded.hasElement());
    }

    @Test
    @DisplayName("A snapshot with no element survives the codec as having no element")
    void codecRoundTripWithoutElement() {
        ElementalMonsterSnapshotPacket original = new ElementalMonsterSnapshotPacket(
                5, null, 0, 0, ElementalMonsterState.NORMAL.ordinal(), 0, false, 1.0f);

        ElementalMonsterSnapshotPacket decoded = roundTrip(original);

        assertEquals(original, decoded);
        assertNull(decoded.elementId());
        assertFalse(decoded.hasElement());
    }

    @Test
    @DisplayName("Every element and every state survives the codec")
    void codecRoundTripAllElementsAndStates() {
        int entityId = 1;
        for (ResourceLocation elementId : ElementIds.getBuiltInElements()) {
            for (ElementalMonsterState state : ElementalMonsterState.values()) {
                ElementalMonsterSnapshotPacket original = new ElementalMonsterSnapshotPacket(
                        entityId++, elementId, 2, 100, state.ordinal(), 20, true, 2.0f);
                ElementalMonsterSnapshotPacket decoded = roundTrip(original);
                assertEquals(elementId, decoded.elementId());
                assertSame(state, decoded.state(), "Lost state " + state);
            }
        }
    }

    @Test
    @DisplayName("cleared() describes an entity with nothing to show")
    void clearedSnapshot() {
        ElementalMonsterSnapshotPacket cleared = ElementalMonsterSnapshotPacket.cleared(42);
        assertEquals(42, cleared.entityId());
        assertNull(cleared.elementId());
        assertFalse(cleared.hasElement());
        assertEquals(0, cleared.intensity());
        assertEquals(0, cleared.remainingDuration());
        assertSame(ElementalMonsterState.NORMAL, cleared.state());
        assertEquals(0, cleared.stateTicks());
        assertFalse(cleared.spellcaster());
        assertEquals(1.0f, cleared.cooldownMultiplier(),
                "A cleared entity must not carry a cooldown penalty");
        assertEquals(cleared, roundTrip(cleared));
    }

    @Test
    @DisplayName("An out-of-range state ordinal decodes as baseline rather than throwing")
    void unknownStateOrdinalIsBaseline() {
        ElementalMonsterSnapshotPacket packet = new ElementalMonsterSnapshotPacket(
                9, ElementIds.WIND, 1, 10, 99, 5, false, 1.5f);
        assertSame(ElementalMonsterState.NORMAL, packet.state());
        assertSame(ElementalMonsterState.NORMAL, roundTrip(packet).state());
    }

    @Test
    @DisplayName("The client cache stores what the server sent")
    void cacheAcceptsSnapshot() {
        ClientElementalMonsterCache.accept(new ElementalMonsterSnapshotPacket(
                12, ElementIds.ICE, 2, 180, ElementalMonsterState.ARMORED.ordinal(), 40, true, 1.5f));

        assertTrue(ClientElementalMonsterCache.isElementalMonster(12));
        assertEquals(ElementIds.ICE, ClientElementalMonsterCache.getElement(12));
        assertSame(ElementalMonsterState.ARMORED, ClientElementalMonsterCache.getState(12));
        assertTrue(ClientElementalMonsterCache.isSpellcaster(12));

        ClientElementalMonsterCache.MonsterView view = ClientElementalMonsterCache.get(12);
        assertNotNull(view);
        assertEquals(2, view.intensity());
        assertEquals(180, view.remainingDuration());
        assertEquals(40, view.stateTicks());
        assertEquals(1.5f, view.cooldownMultiplier());
        assertTrue(view.hasElement());
    }

    @Test
    @DisplayName("An elementless snapshot removes the entry rather than storing a hollow one")
    void cacheRemovesOnClearedSnapshot() {
        ClientElementalMonsterCache.accept(new ElementalMonsterSnapshotPacket(
                12, ElementIds.ICE, 2, 180, ElementalMonsterState.ARMORED.ordinal(), 40, true, 1.5f));
        assertEquals(1, ClientElementalMonsterCache.size());

        ClientElementalMonsterCache.accept(ElementalMonsterSnapshotPacket.cleared(12));

        assertEquals(0, ClientElementalMonsterCache.size());
        assertFalse(ClientElementalMonsterCache.isElementalMonster(12));
        assertNull(ClientElementalMonsterCache.get(12));
        assertNull(ClientElementalMonsterCache.getElement(12));
        assertFalse(ClientElementalMonsterCache.isSpellcaster(12));
        assertSame(ElementalMonsterState.NORMAL, ClientElementalMonsterCache.getState(12),
                "An absent entity reads as baseline");
    }

    @Test
    @DisplayName("A later snapshot replaces an earlier one for the same entity")
    void cacheOverwritesPerEntity() {
        ClientElementalMonsterCache.accept(new ElementalMonsterSnapshotPacket(
                3, ElementIds.FIRE, 1, 100, ElementalMonsterState.NORMAL.ordinal(), 0, false, 1.5f));
        ClientElementalMonsterCache.accept(new ElementalMonsterSnapshotPacket(
                3, ElementIds.WATER, 3, 50, ElementalMonsterState.EXPOSED.ordinal(), 12, true, 2.0f));

        assertEquals(1, ClientElementalMonsterCache.size());
        assertEquals(ElementIds.WATER, ClientElementalMonsterCache.getElement(3));
        assertSame(ElementalMonsterState.EXPOSED, ClientElementalMonsterCache.getState(3));
        assertTrue(ClientElementalMonsterCache.isSpellcaster(3));
    }

    @Test
    @DisplayName("Entities are cached independently, and remove/clear only affect what they name")
    void cacheIsPerEntity() {
        ClientElementalMonsterCache.accept(new ElementalMonsterSnapshotPacket(
                1, ElementIds.FIRE, 1, 100, 0, 0, false, 1.5f));
        ClientElementalMonsterCache.accept(new ElementalMonsterSnapshotPacket(
                2, ElementIds.ICE, 1, 100, 0, 0, false, 1.5f));
        assertEquals(2, ClientElementalMonsterCache.size());

        ClientElementalMonsterCache.remove(1);
        assertFalse(ClientElementalMonsterCache.isElementalMonster(1));
        assertTrue(ClientElementalMonsterCache.isElementalMonster(2));

        ClientElementalMonsterCache.clear();
        assertEquals(0, ClientElementalMonsterCache.size());
        assertFalse(ClientElementalMonsterCache.isElementalMonster(2));
    }

    @Test
    @DisplayName("An unknown entity reads as a non-monster instead of throwing")
    void unknownEntityIsInert() {
        assertFalse(ClientElementalMonsterCache.isElementalMonster(999));
        assertNull(ClientElementalMonsterCache.get(999));
        assertNull(ClientElementalMonsterCache.getElement(999));
        assertFalse(ClientElementalMonsterCache.isSpellcaster(999));
        assertSame(ElementalMonsterState.NORMAL, ClientElementalMonsterCache.getState(999));
    }

    @Test
    @DisplayName("A null packet is ignored")
    void nullPacketIgnored() {
        assertDoesNotThrow(() -> ClientElementalMonsterCache.accept(null));
        assertEquals(0, ClientElementalMonsterCache.size());
    }

    @Test
    @DisplayName("The monster cache is a separate table from the affliction cache")
    void monsterCacheDoesNotDisturbAfflictionCache() {
        // The two are fed from the same server flush but are independent tables; writing one must not be
        // observable in the other.
        ClientElementCache.clearAll();
        ClientElementalMonsterCache.accept(new ElementalMonsterSnapshotPacket(
                8, ElementIds.FIRE, 1, 100, 0, 0, false, 1.5f));

        assertEquals(1, ClientElementalMonsterCache.size());
        assertTrue(ClientElementCache.getAfflictions(8).isEmpty(),
                "Monster state must not appear as an affliction");
    }
}
