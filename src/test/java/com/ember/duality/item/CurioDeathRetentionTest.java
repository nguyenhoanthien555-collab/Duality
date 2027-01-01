package com.ember.duality.item;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Relics and Artifacts stay in their Curios slot when the wearer dies, and stay removable by hand.
 *
 * <p>Two halves, and the second is the one worth having tests for. {@code DropRule.ALWAYS_KEEP} is a small
 * change; the failure mode is reaching for {@code canUnequip} as well, which sounds like it protects the item
 * and in fact welds it to the player forever — that is exactly why {@code TheCallOfGodItem} cannot be taken
 * off. So these tests assert both the rule that was added and the method that must not be.
 *
 * <p>Asserted against the source rather than by invoking the methods, because the Curios API is a
 * {@code compileOnly} dependency and is therefore absent from the test compile classpath — naming
 * {@code SlotContext} or {@code DropRule} here would not compile, and adding the artifact to
 * {@code testImplementation} to satisfy one test would widen the build's dependency graph for no gameplay
 * reason. The properties being pinned are structural (which method exists, what it returns, what it must
 * never mention), which source inspection states directly.
 */
class CurioDeathRetentionTest {

    private static final String ARTIFACT = "src/main/java/com/ember/duality/item/ArtifactItem.java";
    private static final String RELIC = "src/main/java/com/ember/duality/item/RelicItem.java";
    private static final String CALL_OF_GOD = "src/main/java/com/ember/duality/item/TheCallOfGodItem.java";
    private static final String CHARM = "src/main/java/com/ember/duality/item/ElementCharmItem.java";

    // ===== RETENTION =====

    @Test
    @DisplayName("An Artifact is kept on death")
    void artifactIsKept() throws IOException {
        assertKeepsOnDeath(ARTIFACT);
    }

    @Test
    @DisplayName("A Relic is kept on death")
    void relicIsKept() throws IOException {
        assertKeepsOnDeath(RELIC);
    }

    /**
     * That a class declares the Curios death hook, overrides it, and answers ALWAYS_KEEP.
     *
     * <p>The signature is checked as well as the return, because Curios only consults a method whose
     * parameters match {@code ICurio.getDropRule} exactly — a near-miss would compile, carry
     * {@code @Override}, and never be called.
     */
    private static void assertKeepsOnDeath(String path) throws IOException {
        String source = read(path);
        assertTrue(source.contains("public DropRule getDropRule(SlotContext slotContext, DamageSource source,"
                        + " int lootingLevel,\n                                boolean recentlyHit, ItemStack stack)"),
                path + " must override getDropRule with the signature Curios calls");
        assertTrue(source.contains("@Override\n    public DropRule getDropRule"),
                path + " must mark the hook @Override so a signature drift fails the build");
        assertTrue(between(source, "public DropRule getDropRule", "}")
                        .contains("return DropRule.ALWAYS_KEEP;"),
                path + " must answer ALWAYS_KEEP");
        assertTrue(source.contains("import top.theillusivec4.curios.api.type.capability.ICurio.DropRule;"),
                path + " must import the Curios DropRule rather than declare its own");
    }

    @Test
    @DisplayName("Retention does not depend on how the wearer died")
    void retentionIsUnconditional() throws IOException {
        // A rule that read the damage source, the looting level or the recently-hit flag would keep the item
        // through some deaths and drop it through others, which is not what was asked for.
        for (String path : new String[]{ARTIFACT, RELIC}) {
            String body = between(read(path), "public DropRule getDropRule", "}");
            assertTrue(body.contains("return DropRule.ALWAYS_KEEP;"),
                    path + " must keep the item outright");
            assertFalse(body.contains("if ("), path + " must not make retention conditional");
        }
    }

    // ===== THE ITEM IS STILL REMOVABLE BY HAND =====

    @Test
    @DisplayName("Neither class declares canUnequip under any signature, so nothing is welded to the player")
    void neitherClassBlocksUnequipping() throws ClassNotFoundException {
        // Reflection over declared methods by name, which needs no Curios type on the classpath and catches
        // the override whatever its parameters are. getDeclaredMethods lists only what the class itself
        // declares, so an inherited default cannot satisfy this by accident.
        for (String type : new String[]{
                "com.ember.duality.item.ArtifactItem", "com.ember.duality.item.RelicItem"}) {
            // Loaded without initialisation: the classes reference Curios types in their signatures, and
            // resolving those would need the compileOnly artifact that is absent here.
            Class<?> loaded = Class.forName(type, false, CurioDeathRetentionTest.class.getClassLoader());
            for (var method : loaded.getDeclaredMethods()) {
                assertNotEquals("canUnequip", method.getName(),
                        type + " must not override canUnequip — death retention must not make the item "
                                + "permanently unremovable");
            }
        }
    }

    @Test
    @DisplayName("The code of both classes is free of every other way to pin an item in place")
    void noOtherRemovalBlockIsPresent() throws IOException {
        // Comment-stripped: the drop rule's javadoc explains why canUnequip is deliberately absent, and that
        // explanation is worth keeping. What must not appear is a call.
        for (String path : new String[]{ARTIFACT, RELIC}) {
            String code = code(path);
            assertFalse(code.contains("canUnequip"),
                    path + " must not override canUnequip");
            assertFalse(code.contains("isBindingCurio"),
                    path + " must not bind the curio to its wearer");
            assertFalse(code.contains("hasBindingCurse"),
                    path + " must not emulate the binding curse");
        }
    }

    @Test
    @DisplayName("Equipping is still gated by alignment, and only by alignment")
    void equipGateUnchanged() throws IOException {
        // canEquip is a different question again — whether it may go on — and this change must not have
        // touched it. Preserved verbatim on both classes.
        for (String path : new String[]{ARTIFACT, RELIC}) {
            String source = read(path);
            assertTrue(source.contains("AlignmentManager.isEquippable(sp.getUUID(), profile)"),
                    path + " must still consult the alignment gate on equip");
        }
    }

    // ===== BLAST RADIUS =====

    @Test
    @DisplayName("The Call of God is permanently bound, kept on death, and has no crafting recipe")
    void callOfGodUnchanged() throws IOException {
        // It keeps itself on death, refuses manual unequipping, and is loot-only (no crafting recipe).
        String source = read(CALL_OF_GOD);
        assertTrue(source.contains("return DropRule.ALWAYS_KEEP;"));
        String canUnequipBody = between(source, "public boolean canUnequip", "}");
        assertTrue(canUnequipBody.contains("return false;"),
                "The Call of God must refuse manual unequipping once bound");
        assertFalse(Files.exists(Path.of("src/main/resources/data/duality/recipes/the_call_of_god.json")),
                "The Call of God must not have a crafting recipe");
    }

    @Test
    @DisplayName("Element Charms are not swept in, since they are not Artifacts")
    void charmsAreNotAffected() throws IOException {
        // ElementCharmItem deliberately does not extend ArtifactItem, so it inherits neither the equip gate
        // nor this drop rule. Recorded here because that inheritance decision is what bounds this change.
        String source = read(CHARM);
        assertFalse(source.contains("extends ArtifactItem"),
                "charms must stay outside the artifact hierarchy");
        assertFalse(source.contains("getDropRule"),
                "charm drop behaviour is out of scope and unchanged");
    }

    @Test
    @DisplayName("Nothing globally disables item drops or item removal")
    void noGlobalDropSuppression() throws IOException {
        // The forbidden remedy: a keepInventory-style switch, or a blanket LivingDropsEvent cancel, would
        // have retained these items by changing every item's behaviour.
        for (String path : new String[]{ARTIFACT, RELIC}) {
            String code = code(path);
            assertFalse(code.contains("LivingDropsEvent"),
                    path + " must not intercept the death drop event");
            assertFalse(code.contains("keepInventory"),
                    path + " must not touch the keepInventory rule");
            assertFalse(code.contains("setCanceled"),
                    path + " must not cancel events to achieve retention");
        }
    }

    // ===== HELPERS =====

    /**
     * A file's source with comments removed, for assertions about what the code does rather than what it
     * says. These classes document the mechanism they deliberately avoid, so a bare text search for it
     * finds the explanation.
     */
    private static String code(String path) throws IOException {
        return read(path)
                .replaceAll("(?s)/\\*.*?\\*/", "")
                .replaceAll("(?m)//.*$", "");
    }

    /** The text from the first occurrence of {@code from} up to and including the next {@code to}. */
    private static String between(String source, String from, String to) {
        int start = source.indexOf(from);
        assertTrue(start >= 0, "could not find " + from);
        int end = source.indexOf(to, start);
        assertTrue(end >= 0, "could not find " + to + " after " + from);
        return source.substring(start, end + to.length());
    }

    private static String read(String path) throws IOException {
        return new String(Files.readAllBytes(Path.of(path)), StandardCharsets.UTF_8).replace("\r\n", "\n");
    }
}
