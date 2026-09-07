package com.ember.duality.item;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The lifecycle of the legendary stack mirror: when it sends, when it must send anyway, and in what order.
 *
 * <p>Two separate things are pinned here and they fail in opposite directions.
 *
 * <p>The first is <em>staleness</em>. {@code LegendaryStackSync} sends only when a counter changes, which is what
 * keeps it off the wire, and the change test is blind to the one transition that changes the counters without
 * changing anything it can read: a respawn. {@code PlayerList.respawn} builds a new {@code ServerPlayer}, Forge
 * carries only the {@code PlayerPersisted} sub-tag over, and the new instance is a new key in a
 * {@code WeakHashMap} whose missing entries read as zero -- so a player who dies on a full board and respawns
 * holding none of the four weapons is never read again, and the client goes on displaying the board from before
 * the death. That is a tooltip stating something false about live gameplay, so the correction is a forced send
 * rather than a shorter interval.
 *
 * <p>The second is <em>traffic</em>. The forced sends are one per life and one per join; the steady state is
 * still one read every five ticks and a packet only on change. A test that let the interval or the change test
 * go would let the fix pay for itself in bandwidth, so both are asserted to still be there.
 *
 * <p>And the order. Five counters travel as five bare varints with nothing on the wire to distinguish them, so
 * the only thing keeping Everguard's brace out of the Aegis slot is that four separate files list them in the
 * same sequence. The last test walks that sequence end to end.
 */
@DisplayName("Legendary stack sync - lifecycle and ordering")
class LegendaryStackSyncLifecycleTest {

    private static final String SYNC_SOURCE = "com/ember/duality/item/LegendaryStackSync.java";
    private static final String NETWORK_SOURCE = "com/ember/duality/network/ModNetwork.java";
    private static final String PACKET_SOURCE = "com/ember/duality/network/S2CLegendaryStacksPacket.java";

    // ----------------------------------------------------------------------------------------------------
    // The transitions the change test cannot see
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("a respawn forces a send, because the counters are gone and the client was never told")
    void respawnForcesASend() throws Exception {
        String source = javaSource(SYNC_SOURCE);

        int handler = source.indexOf("public static void onRespawn(PlayerEvent.PlayerRespawnEvent event)");
        assertTrue(handler > 0,
                "The respawn handler is gone. Without it a player who dies on a non-zero board and respawns "
                        + "holding none of the four weapons keeps the pre-death numbers on their tooltips: the "
                        + "new ServerPlayer is a new key in LAST, a missing entry reads as zero, and the "
                        + "read-one-more-time clause in onPlayerTick never fires");
        assertTrue(source.lastIndexOf("@SubscribeEvent", handler) > 0,
                "onRespawn is no longer subscribed to the event bus");
        assertTrue(source.indexOf("force(event.getEntity())", handler) > handler,
                "The respawn handler no longer forces a send, so it is back to obeying the change test that "
                        + "cannot see a respawn");
    }

    @Test
    @DisplayName("a join forces a send, because these boards are saved with the player")
    void loginForcesASend() throws Exception {
        String source = javaSource(SYNC_SOURCE);

        int handler = source.indexOf("public static void onLogin(PlayerEvent.PlayerLoggedInEvent event)");
        assertTrue(handler > 0,
                "The login handler is gone. The counters live in the player's ForgeData and are restored on "
                        + "login, so a player who quit mid-fight can join with a non-zero board while the "
                        + "client's copy starts at zero");
        assertTrue(source.indexOf("force(event.getEntity())", handler) > handler,
                "The login handler no longer forces a send");
    }

    @Test
    @DisplayName("the forced path skips the change test rather than reimplementing it")
    void forcedSendIsUnconditional() throws Exception {
        String source = javaSource(SYNC_SOURCE);

        int force = source.indexOf("private static void force(Player entity)");
        assertTrue(force > 0, "The forced-send helper is gone");

        String body = source.substring(force, source.indexOf("private static int[] read(", force));
        assertTrue(body.contains("send(player, read(player))"),
                "The forced send no longer reads and sends in one step");
        assertTrue(!body.contains("Arrays.equals") && !body.contains("LAST.get("),
                "The forced send consults the last-sent values. That is the test it exists to bypass -- after a "
                        + "respawn the freshly read counters and the missing map entry both look like zero from "
                        + "here, so any comparison suppresses the one packet that matters");
    }

    // ----------------------------------------------------------------------------------------------------
    // What the fix must not cost
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("the steady state is still one read every five ticks, sent only on change")
    void steadyStateTrafficIsUnchanged() throws Exception {
        String source = javaSource(SYNC_SOURCE);

        assertTrue(source.contains("private static final int INTERVAL = 5;"),
                "The sync interval moved. Five matches the reconcile interval the weapons themselves run on; "
                        + "faster is sending the same numbers twice");
        assertTrue(source.contains("if (player.tickCount % INTERVAL != 0) return;"),
                "The interval gate is gone from the tick handler, so the counters are read every tick");
        assertTrue(source.contains("if (last != null && Arrays.equals(last, now)) return;"),
                "The change test is gone from the tick handler. Every player holding one of these weapons "
                        + "would then be sent a packet four times a second whether anything moved or not");
        assertTrue(source.contains("if (!holdsAny(player) && isZero(LAST.get(player))) return;"),
                "The early-out is gone, so every player on the server pays a full counter read -- which prunes "
                        + "lapsed boards, so it is not free -- four times a second");
    }

    // ----------------------------------------------------------------------------------------------------
    // Five unlabelled varints, four files
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("the counters are read in the order the packet carries them")
    void counterOrderSurvivesTheWholePath() throws Exception {
        String sync = javaSource(SYNC_SOURCE);
        int read = sync.indexOf("private static int[] read(ServerPlayer player)");
        assertTrue(read > 0, "The counter read is gone from LegendaryStackSync");
        String reader = sync.substring(read, sync.indexOf("private static void send(", read));

        assertInOrder(reader, "the counters are read into the array",
                "AstralFangItem.stacks(",
                "VoidforgedAegisEvents.stacks(",
                "EverguardEvents.stacks(",
                "BloodfireReaverEvents.seething(",
                "BloodfireReaverEvents.phantom(");

        assertTrue(sync.contains(
                        "syncLegendaryStacks(player, values[0], values[1], values[2], values[3], values[4])"),
                "The array is no longer handed to the sender slot for slot, so the read order above stops "
                        + "meaning anything");

        assertInOrder(javaSource(NETWORK_SOURCE), "the sender takes its parameters",
                "int astral, int ward, int brace,", "int seething, int phantom");

        String packet = javaSource(PACKET_SOURCE);
        assertInOrder(packet, "the packet writes its fields",
                "writeVarInt(packet.astral)",
                "writeVarInt(packet.ward)",
                "writeVarInt(packet.brace)",
                "writeVarInt(packet.seething)",
                "writeVarInt(packet.phantom)");
        assertTrue(packet.contains("LegendaryStacksClientData.set(packet.astral, packet.ward, packet.brace,"),
                "The handler no longer unpacks the fields into the client holder by name, which is the last "
                        + "place the five anonymous varints get their identities back");
    }

    /** Assert {@code needles} occur in {@code haystack} in the order given. */
    private static void assertInOrder(String haystack, String what, String... needles) {
        int previous = -1;
        for (String needle : needles) {
            int at = haystack.indexOf(needle);
            assertTrue(at >= 0, "Missing from " + what + ": " + needle);
            assertTrue(at > previous,
                    "The order in which " + what + " changed, at: " + needle + ". These five counters travel "
                            + "as five bare varints with nothing on the wire to tell them apart, so a swap "
                            + "anywhere along the path puts one weapon's board on another weapon's tooltip and "
                            + "breaks no compile");
            previous = at;
        }
    }

    private static String javaSource(String relativePath) throws Exception {
        Path file = Path.of("src", "main", "java").resolve(relativePath);
        assertTrue(Files.isRegularFile(file), "Missing source file: " + file);
        return Files.readString(file, StandardCharsets.UTF_8);
    }
}
