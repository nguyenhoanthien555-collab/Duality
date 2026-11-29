package com.ember.duality.keybind;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Default keybinds must not land on keys vanilla has already claimed, and must not collide with each other.
 *
 * <p>{@code SWITCH_STATE} shipped on {@code GLFW_KEY_TAB}, which is vanilla's {@code key.playerlist}.
 * {@code KeybindHandler} reads {@code isDown()} rather than consuming the click and fires after a 20-tick
 * hold, and vanilla's player list is a hold gesture too, so both answered the same press: holding TAB to
 * read the scoreboard in multiplayer flipped the player's alignment state, and there was no way to see the
 * scoreboard without flipping it.
 *
 * <p>Two registrar classes share the simple name {@code ModKeybinds} — one in {@code keybind}, one in
 * {@code client.keybind} — and each subscribes {@code RegisterKeyMappingsEvent} independently, so neither
 * can see the other's defaults. That is precisely why this check reads both files at once.
 */
class KeybindDefaultsTest {

    private static final Path JAVA = Path.of("src", "main", "java", "com", "ember", "duality");
    private static final Path COMMON = JAVA.resolve(Path.of("keybind", "ModKeybinds.java"));
    private static final Path CLIENT = JAVA.resolve(Path.of("client", "keybind", "ModKeybinds.java"));

    /**
     * Vanilla 1.20.1 defaults a mod must stay off. Movement, hotbar and the function keys are omitted
     * because they are not plausible mod defaults; these are the letter and modifier keys vanilla owns.
     */
    private static final Set<String> VANILLA_CLAIMED = Set.of(
            "GLFW_KEY_TAB",     // key.playerlist
            "GLFW_KEY_E",       // key.inventory
            "GLFW_KEY_Q",       // key.drop
            "GLFW_KEY_F",       // key.swapOffhand
            "GLFW_KEY_T",       // key.chat
            "GLFW_KEY_SLASH",   // key.command
            "GLFW_KEY_ESCAPE",
            "GLFW_KEY_SPACE",   // key.jump
            "GLFW_KEY_W", "GLFW_KEY_A", "GLFW_KEY_S", "GLFW_KEY_D",
            "GLFW_KEY_LEFT_SHIFT", "GLFW_KEY_LEFT_CONTROL");

    private static final Pattern BINDING = Pattern.compile(
            "\"(key\\.duality\\.[a-z_0-9]+)\"\\s*,\\s*InputConstants\\.Type\\.KEYSYM\\s*,\\s*"
                    + "GLFW\\.(GLFW_KEY_[A-Z_0-9]+)", Pattern.DOTALL);

    private record Binding(String translationKey, String glfwKey, String file) {}

    private static List<Binding> bindings() throws IOException {
        List<Binding> found = new ArrayList<>();
        for (Path path : List.of(COMMON, CLIENT)) {
            assertTrue(Files.isRegularFile(path),
                    "Cannot read " + path.toAbsolutePath() + " — tests must run from the project directory");
            Matcher m = BINDING.matcher(Files.readString(path, StandardCharsets.UTF_8));
            while (m.find()) {
                found.add(new Binding(m.group(1), m.group(2), path.getParent().getFileName().toString()));
            }
        }
        assertEquals(6, found.size(),
                "expected the two charm casts plus switch state, equinox slash, codex and the "
                        + "threshold ritual: " + found);
        return found;
    }

    @Test
    @DisplayName("No default sits on a key vanilla already binds")
    void noVanillaCollision() throws IOException {
        for (Binding b : bindings()) {
            assertFalse(VANILLA_CLAIMED.contains(b.glfwKey()),
                    b.translationKey() + " defaults to " + b.glfwKey() + ", which vanilla already binds. "
                            + "KeybindHandler reads isDown() rather than consuming the click, so a mod "
                            + "default on a vanilla key means one press drives both features");
        }
    }

    @Test
    @DisplayName("Switch State is off TAB specifically")
    void switchStateIsNotTab() throws IOException {
        Binding switchState = bindings().stream()
                .filter(b -> b.translationKey().equals("key.duality.switch_state"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("key.duality.switch_state is no longer registered"));

        assertFalse("GLFW_KEY_TAB".equals(switchState.glfwKey()),
                "Switch State is a one-second hold and vanilla's player list is a hold too, so sharing "
                        + "TAB made the scoreboard unreadable without changing alignment");
    }

    @Test
    @DisplayName("The two registrars do not hand out the same key twice")
    void noInternalCollision() throws IOException {
        List<Binding> all = bindings();
        Set<String> keys = new LinkedHashSet<>();
        for (Binding b : all) {
            assertTrue(keys.add(b.glfwKey()),
                    b.glfwKey() + " is bound twice. The two ModKeybinds classes register on the same event "
                            + "without seeing each other, so a duplicate default shows as a red conflict "
                            + "in Controls and fires both actions: " + all);
        }
    }
}
