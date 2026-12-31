package com.ember.duality.skilltree;

import com.ember.duality.weapon.skill.WeaponSkillEntry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pure, Minecraft-free bridge unifying the radial Skill Wheel ({@code R}) and cast key ({@code V})
 * between {@code SkillWheelProvider} weapons (e.g. Equinox Staff-Scythe) and the player's unlocked
 * Anime Capstone Ultimate.
 *
 * <p>Critical context rule:
 * <ul>
 *   <li>When holding a {@code SkillWheelProvider}, the wheel displays that weapon's skills plus
 *       the unlocked Anime Capstone (if unlocked).</li>
 *   <li>When NOT holding a {@code SkillWheelProvider} (empty hand, Eclipse Blade, vanilla sword,
 *       etc.), weapon skills are strictly hidden; if a Capstone is unlocked, the wheel displays
 *       only the Capstone and {@code V} casts it directly.</li>
 * </ul>
 */
public final class AnimeCapstoneWheelBridge {

    /**
     * Sentinel skill index outside every weapon's {@code 0..N-1} range so selecting the Capstone
     * while holding a {@code SkillWheelProvider} never collides with any weapon skill index.
     */
    public static final int ANIME_CAPSTONE_SKILL_INDEX = 999;

    /** Virtual form key used when opening the standalone Capstone wheel with no SkillWheelProvider held. */
    public static final String STANDALONE_CAPSTONE_FORM_KEY = "duality:anime_capstone";

    /** Prefix marking {@link WeaponSkillEntry#id()} values synthesized for an unlocked Anime Capstone. */
    public static final String CAPSTONE_ENTRY_ID_PREFIX = "anime_capstone:";

    private AnimeCapstoneWheelBridge() {}

    /**
     * Builds the radial wheel {@link WeaponSkillEntry} for an unlocked Anime Capstone branch,
     * or returns {@code null} when {@code branchId} is blank/unknown.
     */
    public static WeaponSkillEntry buildCapstoneEntry(String branchId) {
        AnimeBranchId branch = AnimeBranchId.byId(branchId);
        if (branch == null) {
            return null;
        }
        String manaLabel = branch.manaCost() > 0.0
                ? "Mana: " + (int) Math.round(branch.manaCost())
                : "Passive + Active";
        return new WeaponSkillEntry(
                CAPSTONE_ENTRY_ID_PREFIX + branch.id(),
                branch.displayName(),
                "Signature Technique",
                manaLabel,
                false,
                branch.primaryRgb() & 0x00FFFFFF
        );
    }

    /** Returns {@code true} when {@code entry} represents an Anime Capstone wheel entry. */
    public static boolean isCapstoneEntry(WeaponSkillEntry entry) {
        return entry != null
                && entry.id() != null
                && entry.id().startsWith(CAPSTONE_ENTRY_ID_PREFIX);
    }

    /** Extracts the canonical branch ID from a Capstone entry, or returns {@code ""} otherwise. */
    public static String extractCapstoneBranchId(WeaponSkillEntry entry) {
        if (!isCapstoneEntry(entry)) {
            return "";
        }
        return entry.id().substring(CAPSTONE_ENTRY_ID_PREFIX.length());
    }

    /**
     * Resolves the exact ordered list of skills to display on the radial wheel for the current
     * held-item context.
     *
     * @param weaponSkills             skills exposed by the held {@code SkillWheelProvider}, or empty/null when not holding one
     * @param unlockedCapstoneBranchId committed branch ID when Capstone (Node 5) is unlocked, or blank/null
     */
    public static List<WeaponSkillEntry> resolveWheelSkills(List<WeaponSkillEntry> weaponSkills,
                                                            String unlockedCapstoneBranchId) {
        WeaponSkillEntry capstone = buildCapstoneEntry(unlockedCapstoneBranchId);
        if (weaponSkills == null || weaponSkills.isEmpty()) {
            return capstone != null ? List.of(capstone) : Collections.emptyList();
        }
        if (capstone == null) {
            return List.copyOf(weaponSkills);
        }
        List<WeaponSkillEntry> combined = new ArrayList<>(weaponSkills.size() + 1);
        combined.addAll(weaponSkills);
        combined.add(capstone);
        return Collections.unmodifiableList(combined);
    }

    /** Returns {@code true} when {@code selectionIndex} points to the Anime Capstone sentinel. */
    public static boolean isCapstoneSelection(int selectionIndex) {
        return selectionIndex == ANIME_CAPSTONE_SKILL_INDEX;
    }

    /**
     * Converts a stored selection ({@code 0..weaponSkillCount-1} or {@link #ANIME_CAPSTONE_SKILL_INDEX})
     * into a valid visual wheel slot index for {@link #resolveWheelSkills}. Returns {@code -1} when
     * neither weapon skills nor a Capstone are available.
     */
    public static int slotIndexForSelection(int storedSelection, int weaponSkillCount, boolean hasCapstone) {
        if (weaponSkillCount <= 0) {
            return hasCapstone ? 0 : -1;
        }
        if (storedSelection == ANIME_CAPSTONE_SKILL_INDEX) {
            return hasCapstone ? weaponSkillCount : 0;
        }
        return Math.max(0, Math.min(weaponSkillCount - 1, storedSelection));
    }

    /**
     * Converts a visual wheel slot index back into a stored selection index (mapping the Capstone
     * slot to {@link #ANIME_CAPSTONE_SKILL_INDEX}).
     */
    public static int selectionForSlotIndex(int wheelSlotIndex, int weaponSkillCount, boolean hasCapstone) {
        if (weaponSkillCount <= 0) {
            return hasCapstone ? ANIME_CAPSTONE_SKILL_INDEX : -1;
        }
        if (hasCapstone && wheelSlotIndex == weaponSkillCount) {
            return ANIME_CAPSTONE_SKILL_INDEX;
        }
        return Math.max(0, Math.min(weaponSkillCount - 1, wheelSlotIndex));
    }
}
