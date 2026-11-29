package com.ember.duality.element.skill.audio;

import com.ember.duality.element.skill.ElementSkill;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Which tier of spell is making the noise.
 *
 * <p>Read from the tags a skill already declares rather than from a new field, because the tags are
 * already the thing the datapack states about tier: every Sigil carries {@code "sigil"} and every Ritual
 * carries {@code "ritual"}. A skill that claims neither is a Basic Charm as far as audio is concerned,
 * and Basic Charms keep the single authored {@code sound_id} they have always played — the tiers below
 * are deliberately untouched by this.
 */
public enum SpellAudioTier {

    /** Basic Charms and every other pre-existing skill: no layered profile, authored sound only. */
    CHARM,
    /** The nine Sigils. */
    SIGIL,
    /** The nine Rituals. */
    RITUAL;

    private static final String SIGIL_TAG = "sigil";
    private static final String RITUAL_TAG = "ritual";

    /**
     * The tier a skill belongs to. Ritual wins if a definition somehow claims both, so a mis-tagged
     * skill errs towards the rarer, more deliberate sound rather than the commoner one.
     */
    @Nonnull
    public static SpellAudioTier of(@Nullable ElementSkill skill) {
        if (skill == null) return CHARM;
        if (skill.getTags().contains(RITUAL_TAG)) return RITUAL;
        if (skill.getTags().contains(SIGIL_TAG)) return SIGIL;
        return CHARM;
    }
}
