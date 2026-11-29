package com.ember.duality.network;

import com.ember.duality.client.hud.LegendaryStacksClientData;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The wire form of the legendary stack counters, and the client-side holder they land in.
 *
 * <p>Five ints in one packet is a shape where the only thing that can go wrong is order, and it goes wrong
 * silently: a transposed pair still encodes, still decodes, and still renders -- as a tooltip showing the
 * Everguard's board on the Aegis. So every field is given a distinct value and checked by name rather than the
 * buffer being checked for length.
 */
class S2CLegendaryStacksPacketTest {

    @AfterEach
    void clearHolder() {
        // Static holder, so a value left behind would be visible to whatever test runs next.
        LegendaryStacksClientData.reset();
    }

    @Test
    @DisplayName("Every counter survives the wire in its own slot")
    void roundTripKeepsEachFieldDistinct() {
        S2CLegendaryStacksPacket packet = new S2CLegendaryStacksPacket(1, 2, 3, 4, 5);

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        S2CLegendaryStacksPacket.encode(packet, buf);
        S2CLegendaryStacksPacket decoded = S2CLegendaryStacksPacket.decode(buf);

        assertEquals(1, decoded.astral(), "Astral Fang stacks");
        assertEquals(2, decoded.ward(), "Voidforged Aegis ward");
        assertEquals(3, decoded.brace(), "Everguard brace");
        assertEquals(4, decoded.seething(), "Bloodfire seething");
        assertEquals(5, decoded.phantom(), "Bloodfire phantom");
        assertEquals(0, buf.readableBytes(), "The whole message must be consumed, or the next read is skewed");
    }

    @Test
    @DisplayName("Zeroes round-trip too, because that is the message that clears a board")
    void zeroesRoundTrip() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        S2CLegendaryStacksPacket.encode(new S2CLegendaryStacksPacket(0, 0, 0, 0, 0), buf);
        S2CLegendaryStacksPacket decoded = S2CLegendaryStacksPacket.decode(buf);

        assertEquals(0, decoded.astral());
        assertEquals(0, decoded.ward());
        assertEquals(0, decoded.brace());
        assertEquals(0, decoded.seething());
        assertEquals(0, decoded.phantom());
    }

    @Test
    @DisplayName("The holder hands each counter back under its own name, and reset empties all five")
    void holderStoresAndClears() {
        LegendaryStacksClientData.set(1, 2, 3, 4, 5);

        assertEquals(1, LegendaryStacksClientData.astral());
        assertEquals(2, LegendaryStacksClientData.ward());
        assertEquals(3, LegendaryStacksClientData.brace());
        assertEquals(4, LegendaryStacksClientData.seething());
        assertEquals(5, LegendaryStacksClientData.phantom());

        LegendaryStacksClientData.reset();

        assertEquals(0, LegendaryStacksClientData.astral());
        assertEquals(0, LegendaryStacksClientData.ward());
        assertEquals(0, LegendaryStacksClientData.brace());
        assertEquals(0, LegendaryStacksClientData.seething());
        assertEquals(0, LegendaryStacksClientData.phantom());
    }

    @Test
    @DisplayName("The holder touches no client-only class, because common item code reads it")
    void holderIsSafeToLoadOnAServer() {
        // Four items call this from appendHoverText, and Item is common-side. One import of a class that only
        // exists in the client distribution turns that call into a NoClassDefFoundError on a dedicated server
        // -- not at tooltip time, which never happens there, but the moment the item class is linked. The
        // package name is no protection; only the absence of the reference is.
        Path holder = Path.of("src", "main", "java", "com", "ember", "duality", "client", "hud",
                "LegendaryStacksClientData.java");
        assertTrue(Files.isRegularFile(holder),
                "Cannot read " + holder.toAbsolutePath() + " — tests must run from the project directory");

        String source;
        try {
            source = Files.readString(holder, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new AssertionError("Could not read " + holder, e);
        }

        for (String line : source.split("\r?\n")) {
            String trimmed = line.trim();
            if (!trimmed.startsWith("import ")) continue;
            assertFalse(trimmed.contains("net.minecraft.client")
                            || trimmed.contains("net.minecraftforge.client")
                            || trimmed.contains("com.mojang.blaze3d"),
                    "LegendaryStacksClientData must not import a client-only class: " + trimmed);
        }
    }
}
