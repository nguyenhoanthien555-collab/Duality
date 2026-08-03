package com.ember.duality.codex;

import net.minecraftforge.eventbus.api.Event;

/**
 * Custom Forge events for the Living Codex Framework.
 *
 * Other systems subscribe to these events to react to discoveries
 * without polling. Fired on the Forge EVENT_BUS.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 01_CORE_FRAMEWORK.md §5 — Event-Driven Architecture
 * 06_LIVING_CODEX.md §4 — Discovery — How Knowledge Is Earned
 */
public final class CodexEvents {

    private CodexEvents() {}

    /** Fired when a new entry is unlocked (UNKNOWN → DISCOVERED). */
    public static class DiscoveryUnlocked extends Event {
        private final CodexEntry entry;
        public DiscoveryUnlocked(CodexEntry e) { this.entry = e; }
        public CodexEntry getEntry() { return entry; }
    }

    /** Fired when an existing entry deepens (DISCOVERED → UNDERSTOOD → MASTERED → LEGENDARY). */
    public static class DiscoveryProgressed extends Event {
        private final CodexEntry entry;
        private final CodexDiscoveryState oldState;
        private final CodexDiscoveryState newState;
        public DiscoveryProgressed(CodexEntry e, CodexDiscoveryState oldS, CodexDiscoveryState newS) {
            this.entry = e;
            this.oldState = oldS;
            this.newState = newS;
        }
        public CodexEntry getEntry() { return entry; }
        public CodexDiscoveryState getOldState() { return oldState; }
        public CodexDiscoveryState getNewState() { return newState; }
    }

    /** Fired when an entry reaches MASTERED or LEGENDARY. */
    public static class DiscoveryCompleted extends Event {
        private final CodexEntry entry;
        public DiscoveryCompleted(CodexEntry e) { this.entry = e; }
        public CodexEntry getEntry() { return entry; }
    }
}
