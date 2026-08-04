package com.ember.duality.element.skill.loader;

import com.ember.duality.Duality;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;

import javax.annotation.Nonnull;

/**
 * Standard reload listener hook for skill data reloading on server reload.
 */
public final class SkillReloadListener implements ResourceManagerReloadListener {

    public static final SkillReloadListener INSTANCE = new SkillReloadListener();

    private SkillReloadListener() {}

    @Override
    public void onResourceManagerReload(@Nonnull ResourceManager resourceManager) {
        Duality.LOGGER.info("SkillReloadListener: Datapack reload triggered for elemental skills.");
    }
}
