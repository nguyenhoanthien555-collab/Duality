package com.ember.duality.integration;

import net.minecraftforge.eventbus.api.Event;
import net.minecraft.resources.ResourceLocation;

/**
 * Forge events for external (non-Duality-native) boss lifecycle.
 * Integration providers fire these; Duality systems consume them.
 */
public final class ExternalBossEvents {

    private ExternalBossEvents() {}

    /** Fired when an external boss is detected/spawned. */
    public static class BossDetected extends Event {
        private final BossKillContext context;
        public BossDetected(BossKillContext ctx) { this.context = ctx; }
        public BossKillContext getContext() { return context; }
    }

    /** Fired when an external boss is defeated. */
    public static class BossDefeated extends Event {
        private final BossKillContext context;
        public BossDefeated(BossKillContext ctx) { this.context = ctx; }
        public BossKillContext getContext() { return context; }
    }
}
