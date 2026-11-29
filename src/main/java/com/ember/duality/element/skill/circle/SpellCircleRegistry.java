package com.ember.duality.element.skill.circle;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Registry of magic circle visual definitions, keyed by skill id with a per-element fallback.
 *
 * <p>Populated in Java during common setup rather than from datapack JSON, and therefore present on
 * both logical sides. That is a requirement, not a shortcut: skill definitions are loaded by
 * {@code SkillLoader} from server datapacks and are never synced, so a client connected to a
 * dedicated server cannot look up a skill (see {@code ElementCharmItem#getSkill}). The circle packet
 * consequently carries a circle id that resolves identically on both sides.
 */
public final class SpellCircleRegistry {

    private static final Map<ResourceLocation, SpellCircleDefinition> BY_ID = new LinkedHashMap<>();
    private static final Map<ResourceLocation, SpellCircleDefinition> BY_SKILL = new LinkedHashMap<>();
    private static final Map<ResourceLocation, SpellCircleDefinition> BY_ELEMENT = new LinkedHashMap<>();

    private SpellCircleRegistry() {}

    /** Registers an element's baseline circle, used by every skill of that element without its own. */
    public static synchronized void registerElementDefault(@Nonnull SpellCircleDefinition definition) {
        Objects.requireNonNull(definition, "Definition cannot be null");
        BY_ID.put(definition.id(), definition);
        BY_ELEMENT.put(definition.elementId(), definition);
    }

    /** Registers a circle bound to one specific skill, so two spells of an element can look different. */
    public static synchronized void registerForSkill(@Nonnull ResourceLocation skillId, @Nonnull SpellCircleDefinition definition) {
        Objects.requireNonNull(skillId, "Skill id cannot be null");
        Objects.requireNonNull(definition, "Definition cannot be null");
        BY_ID.put(definition.id(), definition);
        BY_SKILL.put(skillId, definition);
    }

    /**
     * Resolves the circle to draw for a cast: the skill's own circle, else its element's baseline,
     * else null when neither exists (the caller then simply draws nothing).
     */
    @Nullable
    public static SpellCircleDefinition resolve(@Nullable ResourceLocation elementId, @Nullable ResourceLocation skillId) {
        SpellCircleDefinition bySkill = skillId != null ? BY_SKILL.get(skillId) : null;
        if (bySkill != null) return bySkill;
        return elementId != null ? BY_ELEMENT.get(elementId) : null;
    }

    /** Resolves a definition by its own id. Used on the client, which receives ids rather than skills. */
    @Nullable
    public static SpellCircleDefinition byId(@Nullable ResourceLocation circleId) {
        return circleId != null ? BY_ID.get(circleId) : null;
    }

    public static Collection<SpellCircleDefinition> getAll() {
        return Collections.unmodifiableCollection(BY_ID.values());
    }

    public static int size() {
        return BY_ID.size();
    }

    /** Test and reload support only; production code registers once during common setup. */
    public static synchronized void clear() {
        BY_ID.clear();
        BY_SKILL.clear();
        BY_ELEMENT.clear();
    }
}
