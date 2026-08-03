package com.ember.duality.boss;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.Event;

/**
 * Custom Forge events for the Boss Framework.
 *
 * Other systems subscribe to these events to react to boss
 * lifecycle changes without polling. Fired on the Forge EVENT_BUS.
 *
 * Every event carries BossContext — a full snapshot of the boss
 * at the moment the event fired.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 01_CORE_FRAMEWORK.md §5 — Event-Driven Architecture
 * 09_THE_ARBITER.md §5-6 — Encounter Structure, Phase Design
 */
public final class BossEvents {

    private BossEvents() {}

    /** Fired when a boss entity spawns into the world. */
    public static class BossSpawned extends Event {
        private final BossContext context;
        public BossSpawned(BossContext ctx) { this.context = ctx; }
        public BossContext getContext() { return context; }
    }

    /** Fired when a boss enters combat (IDLE → ENGAGED). */
    public static class BossEncounterStarted extends Event {
        private final BossContext context;
        public BossEncounterStarted(BossContext ctx) { this.context = ctx; }
        public BossContext getContext() { return context; }
    }

    /** Fired when a boss changes gameplay phase. */
    public static class BossPhaseChanged extends Event {
        private final BossContext context;
        private final ResourceLocation oldPhase;
        private final ResourceLocation newPhase;
        public BossPhaseChanged(BossContext ctx, ResourceLocation oldP, ResourceLocation newP) {
            this.context = ctx;
            this.oldPhase = oldP;
            this.newPhase = newP;
        }
        public BossContext getContext() { return context; }
        public ResourceLocation getOldPhase() { return oldPhase; }
        public ResourceLocation getNewPhase() { return newPhase; }
    }

    /** Fired on every boss state transition. */
    public static class BossStateChanged extends Event {
        private final BossContext context;
        private final BossState oldState;
        private final BossState newState;
        public BossStateChanged(BossContext ctx, BossState oldS, BossState newS) {
            this.context = ctx;
            this.oldState = oldS;
            this.newState = newS;
        }
        public BossContext getContext() { return context; }
        public BossState getOldState() { return oldState; }
        public BossState getNewState() { return newState; }
    }

    /** Fired when a boss enters the ENRAGED state. */
    public static class BossEnraged extends Event {
        private final BossContext context;
        private final String reason;
        public BossEnraged(BossContext ctx, String reason) {
            this.context = ctx;
            this.reason = reason;
        }
        public BossContext getContext() { return context; }
        public String getReason() { return reason; }
    }

    /** Fired when a boss is defeated (→ DEFEATED). */
    public static class BossDefeated extends Event {
        private final BossContext context;
        public BossDefeated(BossContext ctx) { this.context = ctx; }
        public BossContext getContext() { return context; }
    }

    /** Fired when a boss despawns from the world. */
    public static class BossDespawned extends Event {
        private final BossContext context;
        private final String reason;
        public BossDespawned(BossContext ctx, String reason) {
            this.context = ctx;
            this.reason = reason;
        }
        public BossContext getContext() { return context; }
        public String getReason() { return reason; }
    }
}
