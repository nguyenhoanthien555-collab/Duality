package com.ember.duality.client.gui;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The inventory alignment panel: its arithmetic, and the constraints it was built under.
 *
 * <p>The drawing itself needs a live {@code GuiGraphics}, a font and a screen, none of which exist in a unit
 * test. What can be checked without them is the part that would actually be wrong — the bar scale and the
 * rung positions — plus the three structural promises the brief made: no new packet, nothing drawn over the
 * inventory, and no player-facing English in the class.
 */
public class AlignmentInventoryOverlayTest {

    private static final String OVERLAY =
            "src/main/java/com/ember/duality/client/gui/AlignmentInventoryOverlay.java";

    // ===== THE BAR SCALE =====

    @Test
    public void anEmptyLedgerFillsNothingAndTheMythicRungFillsEverything() {
        assertEquals(0, AlignmentInventoryOverlay.barFill(0));
        assertEquals(0, AlignmentInventoryOverlay.barFill(-5), "a negative total cannot draw backwards");

        int full = AlignmentInventoryOverlay.barFill(32);
        assertTrue(full > 0);
        assertEquals(full, AlignmentInventoryOverlay.barFill(64),
                "past MYTHIC the bar is full and must clamp rather than overrun the panel");
    }

    @Test
    public void theBarIsMonotonicInTheScore() {
        // A player who gains alignment must never see the bar shrink.
        int previous = -1;
        for (int score = 0; score <= 40; score++) {
            int fill = AlignmentInventoryOverlay.barFill(score);
            assertTrue(fill >= previous, "bar went backwards at score " + score);
            previous = fill;
        }
    }

    @Test
    public void theRungsSitInAscendingOrderAndInsideTheBar() {
        // 8 / 16 / 24 are the RARE / EPIC / LEGENDARY requirements, and the bar spans MYTHIC's 32. The ticks
        // must therefore land in order, strictly inside the track, and at fixed pixels — the scale is tied to
        // 32 rather than to the largest score seen, so a rung does not move as the player progresses.
        int rare = AlignmentInventoryOverlay.barFill(8);
        int epic = AlignmentInventoryOverlay.barFill(16);
        int legendary = AlignmentInventoryOverlay.barFill(24);
        int mythic = AlignmentInventoryOverlay.barFill(32);

        assertTrue(0 < rare, "the RARE rung must not sit at the bar's origin");
        assertTrue(rare < epic);
        assertTrue(epic < legendary);
        assertTrue(legendary < mythic, "the LEGENDARY rung must sit short of a full bar");

        // Halfway up the ladder is halfway along the bar, give or take integer division.
        assertEquals(mythic / 2, epic, 1);
    }

    @Test
    public void thePanelIsTallEnoughForEveryRowInTheWorstCase() {
        // Sized for three rows plus the title, the stance line and the strain line, with every row inert —
        // so the background does not change height when a stance change makes a pole go inert.
        int height = AlignmentInventoryOverlay.panelHeight();
        assertTrue(height > 3 * 10, "the panel must fit three ledger rows: " + height);
        assertTrue(height < 200, "the panel must not run off a default-scale window: " + height);
    }

    // ===== THE STRUCTURAL PROMISES =====

    @Test
    public void noNewPacketWasAddedForThis() throws IOException {
        // The brief was explicit: the client already has the alignment state, so the overlay must read it
        // rather than ask for it. Nothing here may send, register or define a packet.
        String source = code(OVERLAY);
        assertFalse(source.contains("Packet"), "the overlay must not reference any packet type");
        assertFalse(source.contains("ModNetwork"), "the overlay must not touch the network channel");
        assertFalse(source.contains("sendToServer"));

        // What it reads instead: the caches the existing sync already fills.
        assertTrue(source.contains("AlignmentManager.getStance("));
        assertTrue(source.contains("AlignmentManager.get("));
    }

    @Test
    public void itDrawsOutsideTheInventoryOrNotAtAll() throws IOException {
        // Existing overlays and slots must keep working. The panel goes to the left of the GUI, and when the
        // window is too narrow for it to fit there the overlay bails rather than covering a slot.
        String source = code(OVERLAY);
        assertTrue(source.contains("screen.getGuiLeft() - PANEL_WIDTH - GAP_FROM_GUI"),
                "the panel must be positioned outside the inventory panel");
        assertTrue(source.contains("if (x < 0) return;"),
                "a window too narrow for the panel must skip it, not overlap the GUI");
    }

    @Test
    public void itRendersAfterTheScreenAndOnlyForTheInventory() throws IOException {
        String source = code(OVERLAY);
        assertTrue(source.contains("ScreenEvent.Render.Post"),
                "drawing after the screen is what keeps it from being covered, and from covering slots");
        assertTrue(source.contains("instanceof InventoryScreen"),
                "a chest or a furnace must not get an alignment panel");
        assertFalse(source.contains("AbstractContainerScreen"),
                "filtering on the base class would catch every container screen");
    }

    @Test
    public void itShowsAllThreeLedgersAndTheStance() throws IOException {
        // The four figures the brief asked for by name.
        String source = code(OVERLAY);
        assertTrue(source.contains("data.getLightScore()"));
        assertTrue(source.contains("data.getDarkScore()"));
        assertTrue(source.contains("data.getBalanceScore()"));
        assertTrue(source.contains("stance.langKey()"));
    }

    @Test
    public void anInertPoleIsDimmedNotCaptioned() throws IOException {
        // Suppression is a state of the stance, not a stat. The row may read the activity rule to grey
        // itself out, but the "inert" caption was a pseudo-stat — a fifth line that read like a ledger
        // value — and the actionable version lives in the per-item tooltip instead. So: the dimming
        // read stays, the label and the taller row it required are gone.
        String source = code(OVERLAY);
        assertTrue(source.contains("affinity.isSuppressedBy(stance)"),
                "the grey treatment must still be read from the one activity rule, not recomputed");
        assertFalse(source.contains("gui.duality.alignment.inert"),
                "the inert caption was a pseudo-stat and must not come back");
    }

    @Test
    public void itHoldsNoPlayerFacingEnglish() throws IOException {
        String source = code(OVERLAY);
        for (String literal : new String[]{"\"Alignment\"", "\"Stance", "\"Light\"", "\"Dark\"",
                "\"Balance\"", "\"Strain", "\"inert\""}) {
            assertFalse(source.contains(literal), "found an untranslated literal: " + literal);
        }
    }

    @Test
    public void everyKeyItEmitsIsDefined() throws IOException {
        String lang = read("src/main/resources/assets/duality/lang/en_us.json");
        for (String key : new String[]{
                "gui.duality.alignment.title",
                "gui.duality.alignment.stance",
                "gui.duality.alignment.strain"}) {
            assertTrue(lang.contains('"' + key + '"'), key + " must be defined in en_us.json");
        }
        assertFalse(lang.contains("gui.duality.alignment.inert"),
                "the caption key is dead now and should not linger in the language file");
    }

    @Test
    public void thePanelCanBeToggledOffWithoutTouchingGameplay() throws IOException {
        // The user-controlled display switch. The gate must be a render-time check on the config value,
        // default true (so the panel's presence is unchanged for existing players), and nothing in the
        // class may carry gameplay consequences for the disabled state.
        String source = code(OVERLAY);
        assertTrue(source.contains("showAlignmentOverlay()"),
                "rendering must consult the toggle before drawing");
        String config = code("src/main/java/com/ember/duality/registry/DualityConfig.java");
        assertTrue(config.contains("alignment_overlay_enabled"),
                "the toggle must be a named config option");
        assertTrue(config.contains("define(\"alignment_overlay_enabled\", true)"),
                "the default must preserve the current display");
        assertTrue(config.contains("showAlignmentOverlay == null ||"),
                "a not-yet-loaded config must default to showing, not hiding");
    }

    @Test
    public void theExistingHudOverlaysWereNotTouched() throws IOException {
        // The panel is additive. The hotbar HUD still suppresses itself whenever a screen is open, which is
        // what keeps the two from ever drawing at the same time.
        String hud = code("src/main/java/com/ember/duality/client/hud/DualityHudOverlay.java");
        assertTrue(hud.contains("mc.screen != null"),
                "the hotbar HUD must still stand down while a screen is open");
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
