package com.ember.duality.alignment;

import com.ember.duality.network.SyncAlignmentPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * How alignment survives a save, a respawn and a trip over the wire.
 *
 * <p>The answer to all three is the same, and it is the reason there is nothing to test about a save file:
 * alignment is <i>derived</i> state. Nothing is written to player NBT, so nothing can be loaded stale. The
 * ledgers are recomputed from the worn set every poll, and the four caches in {@code AlignmentManager} are
 * dropped when a player logs out and refilled on login, respawn and dimension change.
 *
 * <p>What that leaves worth checking is the wire. The packet carries the three ledger totals and a
 * three-valued {@code Dominance} that cannot express CONTESTED — so the client has to recover the fourth
 * stance from the numbers rather than read it from a field. The tests below run real packets through
 * {@code encode}/{@code decode} and confirm the client's reconstruction agrees with what the server computed,
 * CONTESTED included.
 */
public class AlignmentSyncLifecycleTest {

    private static final String MANAGER = "src/main/java/com/ember/duality/alignment/AlignmentManager.java";
    private static final String HANDLER = "src/main/java/com/ember/duality/client/ClientPacketHandler.java";
    private static final String DATA = "src/main/java/com/ember/duality/alignment/PlayerAlignmentData.java";

    // ===== THE WIRE ROUND TRIP =====

    /** What the client does with an arriving packet, as {@code ClientPacketHandler.handleSyncAlignment} does it. */
    private static PlayerAlignmentData applyOnClient(SyncAlignmentPacket packet) {
        PlayerAlignmentData data = new PlayerAlignmentData();
        AlignmentStance stance = AlignmentStance.of(packet.getLightScore(), packet.getDarkScore());
        data.setScores(packet.getLightScore(), packet.getDarkScore(), packet.getBalanceScore(),
                packet.getEffectiveDiff(), stance);
        data.setItemCounts(packet.getLightItems(), packet.getDarkItems(), packet.getBalanceItems());
        return data;
    }

    private static SyncAlignmentPacket roundTrip(SyncAlignmentPacket packet) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        SyncAlignmentPacket.encode(packet, buf);
        SyncAlignmentPacket decoded = SyncAlignmentPacket.decode(buf);
        assertEquals(0, buf.readableBytes(), "decode must consume exactly what encode wrote");
        return decoded;
    }

    private static SyncAlignmentPacket sent(UUID pid, int light, int dark, int balance) {
        // Built the way the server builds it: the stance decides the dominance and the path, so a hand-made
        // packet cannot disagree with itself in a way the real one could not.
        AlignmentStance stance = AlignmentStance.of(light, dark);
        int strain = Math.max(0, Math.abs(light - dark) - balance);
        return new SyncAlignmentPacket(pid, light, dark, balance, strain, 0, 0, 0,
                stance.toDominance(), stance.toPath());
    }

    @Test
    public void theClientRecoversEveryStanceFromTheLedgersAlone() {
        // Across the whole grid, not just the four representative cases: the client's reconstruction must
        // equal the server's stance for every pair of ledger totals the server could send.
        UUID pid = UUID.randomUUID();
        for (int light = 0; light <= 32; light += 4) {
            for (int dark = 0; dark <= 32; dark += 4) {
                AlignmentStance server = AlignmentStance.of(light, dark);
                PlayerAlignmentData client = applyOnClient(roundTrip(sent(pid, light, dark, 12)));
                assertEquals(server, client.getStance(), light + "L/" + dark + "D");
            }
        }
    }

    @Test
    public void contestedSurvivesTheWireEvenThoughDominanceCannotCarryIt() {
        // The lossy field, and why it does not matter. Dominance has three constants, so a contested wearer
        // travels as BALANCED — but the ledgers travel intact, and CONTESTED is exactly "the poles are equal
        // and non-zero", which the client can see for itself.
        UUID pid = UUID.randomUUID();
        SyncAlignmentPacket decoded = roundTrip(sent(pid, 16, 16, 12));

        assertEquals(com.ember.duality.alignment.AlignmentManager.Dominance.BALANCED, decoded.getDominance(),
                "the wire cannot say CONTESTED, and is not being changed to");
        assertEquals(AlignmentStance.CONTESTED, applyOnClient(decoded).getStance(),
                "the client must reconstruct it from the two totals rather than trust the dominance");
    }

    @Test
    public void aBalancedWearerAndAContestedOneAreDistinguishableOnTheClient() {
        // The distinction the fourth stance exists to make, checked end to end: both send
        // Dominance.BALANCED, and the client must still tell them apart.
        UUID pid = UUID.randomUUID();
        PlayerAlignmentData uncommitted = applyOnClient(roundTrip(sent(pid, 0, 0, 24)));
        PlayerAlignmentData contested = applyOnClient(roundTrip(sent(pid, 8, 8, 24)));

        assertEquals(AlignmentStance.BALANCE, uncommitted.getStance());
        assertEquals(AlignmentStance.CONTESTED, contested.getStance());
        assertNotEquals(uncommitted.getStance(), contested.getStance());
    }

    @Test
    public void everyLedgerTotalArrivesUnchanged() {
        UUID pid = UUID.randomUUID();
        SyncAlignmentPacket decoded = roundTrip(new SyncAlignmentPacket(pid, 24, 8, 12, 4, 3, 1, 1,
                AlignmentManager.Dominance.LIGHT, AlignmentType.LIGHT));

        PlayerAlignmentData client = applyOnClient(decoded);
        assertEquals(24, client.getLightScore());
        assertEquals(8, client.getDarkScore());
        assertEquals(12, client.getBalanceScore());
        assertEquals(4, client.getEffectiveDiff());
        assertEquals(3, client.getLightItems());
        assertEquals(1, client.getDarkItems());
        assertEquals(1, client.getBalanceItems());
        assertEquals(pid, decoded.getPlayerId());
    }

    @Test
    public void theClientStanceAndDominanceCanNeverDisagree() {
        // setClientStance takes one value and derives the other, so the two caches cannot drift apart.
        UUID pid = UUID.randomUUID();
        for (AlignmentStance stance : AlignmentStance.values()) {
            AlignmentManager.setClientStance(pid, stance);
            assertEquals(stance, AlignmentManager.getStance(pid));
            assertEquals(stance.toDominance(), AlignmentManager.getDominance(pid), "derived from " + stance);
        }
    }

    @Test
    public void anUnknownPlayerReadsAsUncommittedRatherThanNull() {
        // Before the first poll, and on a client that has not received a packet yet. Reading as BALANCE is the
        // permissive answer: nothing is suppressed and nothing is gated on a stance that was never computed.
        UUID stranger = UUID.randomUUID();
        assertEquals(AlignmentStance.BALANCE, AlignmentManager.getStance(stranger));
        assertEquals(AlignmentManager.Dominance.BALANCED, AlignmentManager.getDominance(stranger));
        assertNotNull(AlignmentManager.get(stranger));
        assertEquals(0, AlignmentManager.get(stranger).getLightScore());
        assertTrue(AlignmentManager.activeEquipment(stranger).isEmpty());
    }

    @Test
    public void aNullStanceFromTheWireIsNotAllowedToPersistAsNull() {
        UUID pid = UUID.randomUUID();
        AlignmentManager.setClientStance(pid, null);
        assertEquals(AlignmentStance.BALANCE, AlignmentManager.getStance(pid));

        PlayerAlignmentData data = new PlayerAlignmentData();
        data.setScores(4, 4, 4, 0, null);
        assertEquals(AlignmentStance.BALANCE, data.getStance(), "a null stance must not reach a getter");
    }

    // ===== SAVE AND LOAD =====

    @Test
    public void alignmentIsNeverWrittenToASaveFile() throws IOException {
        // The reason there is no stale-load case to test. If any of this were persisted, a world loaded after
        // an item was removed by other means — a datapack change, a mod removal — would keep paying for it.
        String data = code(DATA);
        for (String persistence : new String[]{"CompoundTag", "serializeNBT", "deserializeNBT",
                "save(", "load(", "Capability"}) {
            assertFalse(data.contains(persistence),
                    "PlayerAlignmentData must stay derived state, found: " + persistence);
        }

        String manager = code(MANAGER);
        assertFalse(manager.contains("CompoundTag"), "the manager must not persist alignment either");
        assertFalse(manager.contains("getPersistentData"));
    }

    @Test
    public void everyRejoinPathRecomputesFromTheWornSet() throws IOException {
        // Login, respawn and dimension change all re-poll, which is what makes derived state safe: the first
        // thing a returning player gets is a fresh calculation over what they are actually wearing.
        String manager = code(MANAGER);
        for (String event : new String[]{"PlayerLoggedInEvent", "PlayerRespawnEvent",
                "PlayerChangedDimensionEvent"}) {
            int at = manager.indexOf(event);
            assertTrue(at > 0, event + " must be handled");
            assertTrue(manager.indexOf("refreshImmediate", at) > 0
                            && manager.indexOf("refreshImmediate", at) - at < 400,
                    event + " must trigger a refresh");
        }
    }

    @Test
    public void loggingOutDropsEveryCachedFigure() throws IOException {
        // Four caches, and leaving any one behind would hand a rejoining player — or, on a server, whoever
        // next occupies that UUID's entry — someone else's stance.
        String manager = code(MANAGER);
        int at = manager.indexOf("PlayerLoggedOutEvent");
        assertTrue(at > 0);
        String body = manager.substring(at, Math.min(manager.length(), at + 600));
        for (String cache : new String[]{"lastCombatTick.remove", "dominanceCache.remove",
                "stanceCache.remove", "activeCache.remove", "alignments.remove"}) {
            assertTrue(body.contains(cache), "logout must clear " + cache);
        }
    }

    @Test
    public void theServerSendsAPacketOnEveryPoll() throws IOException {
        // Equipment changes reach the client because the poll that recomputes the ledgers also syncs them.
        // Without this the inventory panel and the tooltips would show the state at login forever.
        String manager = code(MANAGER);
        int poll = manager.indexOf("public static void onCuriosPoll");
        assertTrue(poll > 0);
        assertTrue(manager.indexOf("ModNetwork.syncAlignment", poll) > 0,
                "onCuriosPoll must sync, or the client never learns about an equipment change");
    }

    @Test
    public void theClientDerivesTheStanceRatherThanReadingItFromTheWire() throws IOException {
        // No new field was added to the packet for the fourth stance, and none is needed. Asserted on the
        // handler so that adding one later has to come past this test.
        String handler = code(HANDLER);
        int at = handler.indexOf("handleSyncAlignment");
        assertTrue(at > 0);
        String body = handler.substring(at, Math.min(handler.length(), at + 900));
        assertTrue(body.contains("AlignmentStance.of("),
                "the client must compute the stance from the ledger totals");
        assertTrue(body.contains("setClientStance"), "and cache it where the UI reads it");
        assertFalse(body.contains("getStance()"), "the packet has no stance field to read");
    }

    // ===== HELPERS =====

    private static String code(String path) throws IOException {
        return read(path)
                .replaceAll("(?s)/\\*.*?\\*/", "")
                .replaceAll("(?m)//.*$", "");
    }

    private static String read(String path) throws IOException {
        return new String(Files.readAllBytes(Path.of(path)), StandardCharsets.UTF_8);
    }
}
