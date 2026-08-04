package com.ember.duality.element.skill;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe registry maintaining all registered {@link ElementSkill} definitions.
 */
public final class ElementSkillRegistry {

    private static final Map<ResourceLocation, ElementSkill> SKILLS = new ConcurrentHashMap<>();
    private static volatile boolean frozen = false;

    private ElementSkillRegistry() {}

    public static synchronized void register(@Nonnull ElementSkill skill) {
        Objects.requireNonNull(skill, "Skill definition cannot be null");
        SKILLS.put(skill.getId(), skill);
    }

    public static synchronized boolean remove(@Nonnull ResourceLocation id) {
        if (id == null) return false;
        return SKILLS.remove(id) != null;
    }

    @Nullable
    public static ElementSkill get(@Nonnull ResourceLocation id) {
        if (id == null) return null;
        return SKILLS.get(id);
    }

    @Nullable
    public static ElementSkill lookup(@Nonnull ResourceLocation id) {
        return get(id);
    }

    public static boolean contains(@Nonnull ResourceLocation id) {
        return id != null && SKILLS.containsKey(id);
    }

    @Nonnull
    public static Collection<ElementSkill> getAll() {
        return Collections.unmodifiableCollection(new ArrayList<>(SKILLS.values()));
    }

    @Nonnull
    public static Iterable<ElementSkill> iterate() {
        return getAll();
    }

    public static synchronized void clear() {
        SKILLS.clear();
    }

    public static synchronized void reload(@Nonnull Map<ResourceLocation, ElementSkill> newSkills) {
        clear();
        if (newSkills != null) {
            SKILLS.putAll(newSkills);
        }
    }

    public static void freeze() {
        frozen = true;
    }

    public static boolean isFrozen() {
        return frozen;
    }
}
