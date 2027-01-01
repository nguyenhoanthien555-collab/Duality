package com.ember.duality.skilltree;

import com.ember.duality.element.skill.controller.PlayerSkillState;
import com.ember.duality.weapon.skill.WeaponSkillEntry;
import com.ember.duality.weapon.skill.WeaponSkillSelection;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies the unified {@code R} (Skill Wheel) and {@code V} (Cast) context rules:
 * <ul>
 *   <li>Staff-Scythe / weapon skills are 100% hidden whenever the player is NOT holding a {@code SkillWheelProvider}.</li>
 *   <li>Anime Capstone index ({@value AnimeCapstoneWheelBridge#ANIME_CAPSTONE_SKILL_INDEX}) never collides with weapon skill indices {@code 0..N-1}.</li>
 *   <li>{@code KeybindHandler} keeps {@code R} and {@code V} unified across both held-weapon and standalone Capstone contexts.</li>
 *   <li>{@code PlayerSkillState} combines Skill Tree flat max-mana bonuses cleanly without clobbering base/curio/milestone mana.</li>
 * </ul>
 */
class SkillWheelContextTest {

    private static final List<WeaponSkillEntry> MOCK_STAFF_SKILLS = List.of(
            new WeaponSkillEntry("starlance", "Starlance", "Piercing solar bolt", "Mana: 20", false, 0xF5C242),
            new WeaponSkillEntry("astral_convergence", "Astral Convergence", "Orbital beam", "Mana: 45", true, 0x62D8F5)
    );

    @AfterEach
    void cleanup() {
        WeaponSkillSelection.clearClient();
    }

    @Test
    @DisplayName("Not holding a SkillWheelProvider strictly hides all Staff-Scythe skills")
    void unequippedWeaponHidesStaffScytheSkills() {
        // No weapon + no Capstone -> empty wheel
        List<WeaponSkillEntry> none = AnimeCapstoneWheelBridge.resolveWheelSkills(List.of(), "");
        assertTrue(none.isEmpty(), "Empty hand with no Capstone must produce an empty wheel");

        // No weapon + unlocked Capstone -> ONLY the Capstone (never Staff-Scythe!)
        List<WeaponSkillEntry> standalone =
                AnimeCapstoneWheelBridge.resolveWheelSkills(List.of(), AnimeBranchId.BLACK_FLASH.id());
        assertEquals(1, standalone.size(), "Standalone Capstone wheel must contain exactly 1 entry (zero fake slots)");
        assertTrue(AnimeCapstoneWheelBridge.isCapstoneEntry(standalone.get(0)));
        assertEquals("Black Flash", standalone.get(0).displayName());
        assertEquals("Signature Technique", standalone.get(0).shortDesc());
        assertEquals("Mana: 50", standalone.get(0).manaLabel());
        assertFalse(standalone.get(0).holdable());

        // Null weapon list behaves identically
        List<WeaponSkillEntry> fromNull =
                AnimeCapstoneWheelBridge.resolveWheelSkills(null, AnimeBranchId.HOLLOW_COLLAPSE.id());
        assertEquals(1, fromNull.size());
        assertEquals("Hollow Collapse", fromNull.get(0).displayName());
    }

    @Test
    @DisplayName("Holding a SkillWheelProvider appends unlocked Capstone cleanly without index collision")
    void heldWeaponCombinesWithCapstoneSafely() {
        // Without Capstone -> exact weapon skills only
        List<WeaponSkillEntry> weaponOnly = AnimeCapstoneWheelBridge.resolveWheelSkills(MOCK_STAFF_SKILLS, "");
        assertEquals(2, weaponOnly.size());
        assertFalse(AnimeCapstoneWheelBridge.isCapstoneEntry(weaponOnly.get(0)));
        assertFalse(AnimeCapstoneWheelBridge.isCapstoneEntry(weaponOnly.get(1)));

        // With Capstone -> weapon skills 0..1 plus Capstone at slot 2
        List<WeaponSkillEntry> combined =
                AnimeCapstoneWheelBridge.resolveWheelSkills(MOCK_STAFF_SKILLS, AnimeBranchId.GETSUGA_ECLIPSE.id());
        assertEquals(3, combined.size());
        assertEquals("starlance", combined.get(0).id());
        assertEquals("astral_convergence", combined.get(1).id());
        assertTrue(AnimeCapstoneWheelBridge.isCapstoneEntry(combined.get(2)));
        assertEquals("getsuga_eclipse", AnimeCapstoneWheelBridge.extractCapstoneBranchId(combined.get(2)));

        // Sentinel index 999 is well outside any weapon's 0..N-1 range
        assertEquals(999, AnimeCapstoneWheelBridge.ANIME_CAPSTONE_SKILL_INDEX);
        assertEquals(999, WeaponSkillSelection.ANIME_CAPSTONE_SKILL_INDEX);
        assertTrue(AnimeCapstoneWheelBridge.ANIME_CAPSTONE_SKILL_INDEX > combined.size());
    }

    @Test
    @DisplayName("WeaponSkillSelection preserves Capstone selection (999) and falls back cleanly on reset")
    void selectionPreservesCapstoneAndFallsBackOnReset() {
        String formKey = "equinox_staff_scythe:staff";

        // Select Capstone while holding Staff-Scythe
        WeaponSkillSelection.setClientWithCapstone(formKey, WeaponSkillSelection.ANIME_CAPSTONE_SKILL_INDEX, 2);
        int selected = WeaponSkillSelection.getClientWithCapstone(formKey, 2, true);
        assertEquals(WeaponSkillSelection.ANIME_CAPSTONE_SKILL_INDEX, selected);
        assertTrue(AnimeCapstoneWheelBridge.isCapstoneSelection(selected));
        assertEquals(2, AnimeCapstoneWheelBridge.slotIndexForSelection(selected, 2, true));

        // Legacy getClient never returns out-of-bounds 999
        assertEquals(0, WeaponSkillSelection.getClient(formKey, 2));

        // If Reincarnation Seal removes Capstone, selection falls back cleanly to weapon skill 0
        int afterReset = WeaponSkillSelection.getClientWithCapstone(formKey, 2, false);
        assertEquals(0, afterReset);
        assertFalse(AnimeCapstoneWheelBridge.isCapstoneSelection(afterReset));

        // Selecting weapon skill 1 overwrites Capstone cleanly
        WeaponSkillSelection.setClientWithCapstone(formKey, 1, 2);
        assertEquals(1, WeaponSkillSelection.getClientWithCapstone(formKey, 2, true));
        assertEquals(1, AnimeCapstoneWheelBridge.slotIndexForSelection(1, 2, true));

        // Standalone (weaponSkillCount == 0)
        assertEquals(WeaponSkillSelection.ANIME_CAPSTONE_SKILL_INDEX,
                WeaponSkillSelection.getClientWithCapstone(AnimeCapstoneWheelBridge.STANDALONE_CAPSTONE_FORM_KEY, 0, true));
        assertEquals(-1,
                WeaponSkillSelection.getClientWithCapstone(AnimeCapstoneWheelBridge.STANDALONE_CAPSTONE_FORM_KEY, 0, false));
    }

    @Test
    @DisplayName("All 12 AnimeBranchId Capstones build valid English wheel entries")
    void allTwelveCapstonesBuildValidWheelEntries() {
        for (AnimeBranchId branch : AnimeBranchId.values()) {
            WeaponSkillEntry entry = AnimeCapstoneWheelBridge.buildCapstoneEntry(branch.id());
            assertNotNull(entry, "Expected valid wheel entry for " + branch.id());
            assertTrue(AnimeCapstoneWheelBridge.isCapstoneEntry(entry));
            assertEquals(branch.id(), AnimeCapstoneWheelBridge.extractCapstoneBranchId(entry));
            assertEquals(branch.displayName(), entry.displayName());
            assertEquals("Signature Technique", entry.shortDesc());
            assertTrue(entry.manaLabel().startsWith("Mana: ") || entry.manaLabel().equals("Passive + Active"));
            assertFalse(entry.holdable());
            assertEquals(branch.primaryRgb() & 0x00FFFFFF, entry.accentRgb());
        }
        assertNull(AnimeCapstoneWheelBridge.buildCapstoneEntry(""));
        assertNull(AnimeCapstoneWheelBridge.buildCapstoneEntry("unknown_branch"));
    }

    @Test
    @DisplayName("KeybindHandler keeps R (SKILL_WHEEL) and V (CAST_WEAPON_SKILL) unified with Capstone gating")
    void keybindHandlerKeepsRAndVUnified() throws Exception {
        String keybindSrc = Files.readString(
                Path.of("src/main/java/com/ember/duality/keybind/KeybindHandler.java"), StandardCharsets.UTF_8);
        assertTrue(keybindSrc.contains("ModKeybinds.SKILL_WHEEL.isDown()"),
                "R (SKILL_WHEEL) must remain the unified radial wheel key");
        assertTrue(keybindSrc.contains("ModKeybinds.CAST_WEAPON_SKILL.isDown()"),
                "V (CAST_WEAPON_SKILL) must remain the unified cast key");
        assertTrue(keybindSrc.contains("castCapstone()")
                        && keybindSrc.contains("ACTION_CAPSTONE_TOGGLE"),
                "KeybindHandler must dispatch instant Capstone casts and Toggle-V actions via C2SSkillTreeActionPacket");
        assertFalse(keybindSrc.contains("ACTION_CAPSTONE_HOLD_START")
                        || keybindSrc.contains("ACTION_CAPSTONE_HOLD_RELEASE"),
                "Hold-V charge-to-drain packets must not be dispatched by KeybindHandler");
        assertTrue(keybindSrc.contains("STANDALONE_CAPSTONE_FORM_KEY"),
                "KeybindHandler must support standalone Capstone wheel when not holding a SkillWheelProvider");

        String packetSrc = Files.readString(
                Path.of("src/main/java/com/ember/duality/weapon/skill/C2SWeaponSkillPacket.java"), StandardCharsets.UTF_8);
        assertTrue(packetSrc.contains("ANIME_CAPSTONE_SKILL_INDEX"),
                "C2SWeaponSkillPacket must reject Capstone sentinel index cleanly");
    }

    @Test
    @DisplayName("PlayerSkillState incorporates skillTreeMaxManaBonus cleanly in recomputeMaxMana")
    void playerSkillStateSkillTreeMaxManaBonus() {
        PlayerSkillState state = new PlayerSkillState();
        assertEquals(PlayerSkillState.BASE_MAX_MANA, state.getMaxMana(), 1.0e-6);

        state.setFlatMaxManaBonus(20.0);
        state.setMilestoneMaxManaBonus(10.0);
        state.setSkillTreeMaxManaBonus(40.0);
        state.setMaxManaMultiplierBonus(0.25);
        state.recomputeMaxMana();

        double expected = (PlayerSkillState.BASE_MAX_MANA + 20.0 + 10.0 + 40.0) * 1.25;
        assertEquals(expected, state.getMaxMana(), 1.0e-6);
        assertEquals(40.0, state.getSkillTreeMaxManaBonus(), 1.0e-6);

        // Resetting Skill Tree drops only the skillTreeMaxManaBonus
        state.setSkillTreeMaxManaBonus(0.0);
        assertEquals((PlayerSkillState.BASE_MAX_MANA + 20.0 + 10.0) * 1.25, state.getMaxMana(), 1.0e-6);
    }
}
