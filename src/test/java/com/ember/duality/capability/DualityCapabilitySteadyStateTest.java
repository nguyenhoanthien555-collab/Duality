package com.ember.duality.capability;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The steady-state contract for the duality state's attribute modifiers: a per-tick writer whose
 * value did not change must cost nothing.
 *
 * <p>WHY THIS IS PINNED AS SOURCE. {@code DualityCapability} is a Minecraft event subscriber -
 * nothing in this source set can construct a {@code ServerPlayer} to drive it headless, so the
 * guarantee is asserted as source tokens, the same convention the other entity-level suites use.
 *
 * <p>THE COST BEING PINNED OUT. The tick handler calls {@code applyModifier} every tick per
 * player from up to three sites (Holy attack damage; Unholy attack damage, max health, movement
 * speed). The old body removed and re-added the transient modifier unconditionally: two attribute
 * dirties per modifier per tick - each one a client sync packet and a value recompute - for a
 * value that only moves when corruption or equipment does. A player in Unholy was generating up
 * to six attribute packets per tick, ~120 per second, of pure no-change churn. The guard is the
 * idiom the codebase's other two modifier-writer sites ({@code DualityArmorEvents.applyAttribute}
 * and {@code BalanceManager}) already use; this suite exists so the third site can never quietly
 * go back to the unconditional rewrite.
 */
@DisplayName("Duality state attribute modifiers are free in steady state")
class DualityCapabilitySteadyStateTest {
    private static final Path CAPABILITY = Path.of("src", "main", "java", "com",
            "ember", "duality", "capability", "DualityCapability.java");

    @Test
    @DisplayName("an unchanged modifier is left untouched: no dirty, no packet, no recompute")
    void anUnchangedModifierIsLeftUntouched() throws IOException {
        String source = Files.readString(CAPABILITY).replace("\r\n", "\n");
        // The guard itself: read the live modifier, and return when it already carries exactly
        // this operation and amount.
        assertTrue(source.contains("AttributeModifier existing = instance.getModifier(id);"),
                "the live modifier is read before anything is written");
        assertTrue(source.contains(
                "if (existing.getOperation() == op && Math.abs(existing.getAmount() - value) < 1.0e-9) {\n"
                        + "                return;\n"
                        + "            }"),
                "an existing modifier with the same operation and amount returns without touching "
                        + "the instance - the 1e-9 epsilon is the house idiom the armour and "
                        + "balance writers already use");
        // And the changed-value path keeps its order: remove the stale one, then add.
        assertTrue(source.contains(
                "            instance.removeModifier(id);\n"
                        + "        }\n"
                        + "        instance.addTransientModifier(new AttributeModifier(id, name, value, op));"),
                "a changed value still removes before it adds");
    }

    @Test
    @DisplayName("a trivial value removes and adds nothing; a vanished modifier is re-added")
    void trivialValuesRemoveAndVanishedModifiersReAdd() throws IOException {
        String source = Files.readString(CAPABILITY).replace("\r\n", "\n");
        // The zero branch: strips the modifier if present, never adds one.
        assertTrue(source.contains("if (Math.abs(value) < 1.0e-9) {\n"
                        + "            if (existing != null) {\n"
                        + "                instance.removeModifier(id);\n"
                        + "            }\n"
                        + "            return;\n"
                        + "        }"),
                "a trivial value (the Unholy health penalty with no dark items) removes any "
                        + "existing modifier and adds nothing");
        // The guard only short-circuits when the modifier EXISTS with the right value: a
        // modifier that vanished - death resets attributes, a relog - is absent, not equal, so
        // the add branch fires and the next tick restores it exactly as the old body did.
        assertTrue(source.contains("if (existing != null) {"),
                "the guard sits inside the existing-modifier branch, so an absent modifier still "
                        + "gets added");
    }

    @Test
    @DisplayName("the per-tick writers are unchanged: the guard owns the cost, not the cadence")
    void thePerTickWritersAreUnchanged() throws IOException {
        String source = Files.readString(CAPABILITY).replace("\r\n", "\n");
        // The tick handler still applies the Holy damage modifier and all three Unholy modifiers
        // every tick - the value tracks corruption and equipment continuously. What changed is
        // what an unchanged tick costs, not how often the writer runs.
        int writers = source.split("applyModifier\\(sp,", -1).length - 1;
        assertTrue(writers >= 4,
                "the four per-tick modifier writers (Holy damage; Unholy damage, health, speed) "
                        + "remain in the tick handler - found " + writers);
        // And the transient choice survives: a worn/borne state modifier must never land in the
        // saved attribute map.
        assertTrue(source.contains("instance.addTransientModifier(new AttributeModifier(id, name, value, op));"));
    }
}
