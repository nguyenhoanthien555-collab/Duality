package com.ember.duality.audit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * SavedData loads must survive a corrupted save file. Vanilla's {@code DimensionDataStorage} runs
 * the load factory ({@code computeIfAbsent(X::load, ...)}) with NO try/catch: any exception a
 * load method throws propagates out of world load — and since the same corrupt file is read on
 * every attempt, the world becomes permanently unloadable. The two SavedData classes that parsed
 * id strings with throwing constructors were exactly that trap: one bad string in
 * {@code duality_codex_memory.dat} or {@code duality_arbiter_gate.dat} and the save is dead.
 *
 * <p>WHY THIS IS PINNED AS SOURCE. Both classes are Minecraft-bound (SavedData, CompoundTag,
 * ResourceLocation) — the headless test source set cannot bootstrap them to drive load()
 * directly, so the hardening is asserted as source tokens, the house convention for entity-level
 * suites.
 */
@DisplayName("SavedData loads survive corrupted id strings")
class SavedDataCorruptionHardeningTest {
    private static final Path CODEX = Path.of("src", "main", "java", "com",
            "ember", "duality", "codex", "CodexMemoryData.java");
    private static final Path GATE = Path.of("src", "main", "java", "com",
            "ember", "duality", "boss", "ArbiterGateData.java");

    @Test
    @DisplayName("CodexMemoryData: a bad category skips the entry, a bad state resets to UNKNOWN")
    void codexMemoryDataLoadNeverThrows() throws IOException {
        String source = Files.readString(CODEX);
        // The throwing constructor is gone from the load path; tryParse's null is handled.
        assertTrue(source.contains("ResourceLocation.tryParse(entryTag.getString(\"Category\"))"),
                "the category id parses via tryParse, which rejects instead of throwing");
        assertTrue(source.contains("if (category == null)"),
                "a null category is handled — the corrupt entry is skipped, not thrown on");
        // The enum parse is guarded: valueOf throws IllegalArgumentException on any bad name.
        assertTrue(source.contains("catch (IllegalArgumentException badState)"),
                "the state enum parse is guarded");
        assertTrue(source.contains("state = CodexDiscoveryState.UNKNOWN;"),
                "a bad state falls back to UNKNOWN — the entry only costs one re-unlock");
        // And no other throwing constructor snuck into the load method body.
        String loadBody = source.substring(source.indexOf("public static CodexMemoryData load("),
                source.indexOf("@Override", source.indexOf("public static CodexMemoryData load(")));
        assertFalse(loadBody.contains("new ResourceLocation("),
                "the load body contains no throwing ResourceLocation constructor");
    }

    @Test
    @DisplayName("ArbiterGateData: a bad arena dimension falls back to the never-recorded null")
    void arbiterGateDataLoadNeverThrows() throws IOException {
        String source = Files.readString(GATE);
        assertTrue(source.contains("ResourceLocation.tryParse(tag.getString(\"ArenaDimension\"))"),
                "the arena dimension parses via tryParse");
        // tryParse's null is in-contract: the field starts null ("never recorded"), save guards
        // it with a null check, and the getter is nullable — every use site already handles it.
        String loadBody = source.substring(source.indexOf("public static ArbiterGateData load("),
                source.indexOf("@Override", source.indexOf("public static ArbiterGateData load(")));
        assertFalse(loadBody.contains("new ResourceLocation("),
                "the load body contains no throwing ResourceLocation constructor");
    }
}
