package com.ember.duality.relic;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The voice system's per-player session state must not outlive the player's session. A whisper
 * queued before a logout is not owed to whoever logs back in hours later - {@code VoiceManager.tick}
 * never checks a request's age, so the stale queue played on relogin. The logout handler clears the
 * session maps (active voice, queue, profile) and deliberately keeps the cooldown map, which is
 * keyed on game time and would become a relog-to-reset exploit if it were cleared.
 *
 * <p>Asserted on source text because the maps are private with no accessors and the logout event
 * cannot be built in a headless test - the same convention as the Warden Dragon contract tests.
 */
class VoiceManagerLogoutTest {

    private static final String SOURCE = Path.of("src", "main", "java", "com",
            "ember", "duality", "relic", "voice", "VoiceManager.java").toString();

    private String source() throws IOException {
        return Files.readString(Path.of("src", "main", "java", "com",
                "ember", "duality", "relic", "voice", "VoiceManager.java"));
    }

    @Test
    void logoutClearsSessionStateButNotCooldowns() throws IOException {
        String src = source();
        assertTrue(src.contains("PlayerEvent.PlayerLoggedOutEvent"),
                "the voice system must hear logouts at all");
        assertTrue(src.contains("activeVoice.remove(pid)"),
                "an active voice cannot outlive its session");
        assertTrue(src.contains("queues.remove(pid)"),
                "a queued whisper is not owed to a later login");
        assertTrue(src.contains("profiles.remove(pid)"),
                "the profile map is per-session bookkeeping");

        Pattern cooldownCleared = Pattern.compile(
                "onPlayerLoggedOut[\\s\\S]{0,300}?cooldowns\\.remove");
        assertTrue(cooldownCleared.matcher(src).find() == false,
                "clearing cooldowns on logout would let a player reset voice cooldowns by relogging");
    }

    @Test
    void serverStopClearsCooldownsToo() throws IOException {
        String src = source();
        // Server stop is the one moment the cooldowns MUST go: they are absolute game time, and in
        // single-player this static map outlives the world in the shared JVM. Carried into a different
        // world after a quit-to-title, a stale stamp reads as "still cooling down" and silences the relic.
        // Server stop is not a relog, so this does not weaken the relog contract pinned above.
        assertTrue(src.contains("ServerStoppedEvent"),
                "the voice system must hear server stop, or its game-time cooldowns bleed across worlds");
        Pattern cooldownWiped = Pattern.compile(
                "onServerStop[\\s\\S]{0,300}?cooldowns\\.clear");
        assertTrue(cooldownWiped.matcher(src).find(),
                "server stop must wipe the game-time cooldown map so a new world starts silent-free");
    }

    @Test
    void theSourceLivesWhereThisTestExpects() {
        assertTrue(Files.exists(Path.of(SOURCE)),
                "the source-contract convention breaks if the file moves without this test");
    }
}
