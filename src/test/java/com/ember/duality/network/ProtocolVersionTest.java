package com.ember.duality.network;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The channel's protocol version and packet ordering.
 *
 * <p>Asserted against the source rather than the class. {@code ModNetwork}'s static initialiser builds its
 * {@code SimpleChannel} through {@code NetworkRegistry}, which needs a Forge launch, so the class cannot be
 * initialised in a plain JVM; {@code PROTOCOL_VERSION} is private as well. Reading the declaration is the
 * only way to check it here, and it is also the only way to assert the ordering property — that nothing was
 * inserted ahead of an existing packet — since packet IDs are assigned by position at registration time.
 */
class ProtocolVersionTest {

    private static final Path MOD_NETWORK =
            Path.of("src", "main", "java", "com", "ember", "duality", "network", "ModNetwork.java");

    /** Registrations at the time the saber plunge-impact packet was appended. */
    private static final int EXPECTED_PACKET_COUNT = 30;

    private static String source() {
        assertTrue(Files.isRegularFile(MOD_NETWORK),
                "Cannot read " + MOD_NETWORK.toAbsolutePath() + " — tests must run from the project directory");
        try {
            return Files.readString(MOD_NETWORK, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new AssertionError("Could not read " + MOD_NETWORK, e);
        }
    }

    private static int occurrences(String haystack, String needle) {
        int count = 0;
        for (int i = haystack.indexOf(needle); i >= 0; i = haystack.indexOf(needle, i + needle.length())) {
            count++;
        }
        return count;
    }

    @Test
    @DisplayName("The protocol version is 12")
    void protocolVersionIsTwelve() {
        // Bumped from 11 when the saber plunge-impact packet was appended — registered last, so no
        // existing ID moved; but a client on 11 has no ID 29 and must be refused at handshake rather
        // than silently never drawing the plunge shockwave ring.
        assertTrue(source().contains("PROTOCOL_VERSION = \"12\""),
                "ModNetwork must declare protocol version 12");
        assertFalse(source().contains("PROTOCOL_VERSION = \"11\""));
    }

    @Test
    @DisplayName("Both sides accept only the exact version, so a mismatch cannot connect")
    void versionIsStrictInBothDirections() {
        String source = source();
        assertEquals(2, occurrences(source, "PROTOCOL_VERSION::equals"),
                "Client and server acceptance must both be exact equality");
        assertFalse(source.contains("NetworkRegistry.acceptMissingOr"),
                "Accepting a missing or vanilla version would defeat the bump");
    }

    @Test
    @DisplayName("No trace of the removed trident command packet remains")
    void removedCommandPacketIsGone() {
        // The packet was appended last, so its removal shifts no other ID — but a stale reference
        // anywhere (a registration, a send call, an import) would break the build or, worse, keep
        // a class alive that mentions a packet that no longer has an ID.
        assertFalse(source().contains("C2STridentCommandPacket"),
                "The command packet was removed with the autonomous strike design; the "
                        + "vanilla-style throw crosses no wire");
        assertEquals(EXPECTED_PACKET_COUNT, occurrences(source(), "registerMessage(packetId++"),
                "A changed packet count means IDs moved; the version bump alone would not describe it");
    }

    @Test
    @DisplayName("Every packet takes its ID from the shared counter, in declaration order")
    void everyPacketUsesTheCounter() {
        String source = source();
        // A literal ID anywhere would pin one packet while the others shift around it.
        assertEquals(occurrences(source, "registerMessage("), occurrences(source, "registerMessage(packetId++"),
                "No registration may pass a hard-coded packet ID");
        assertEquals(1, occurrences(source, "private static int packetId = 0;"),
                "One counter, starting at zero");
    }
}
