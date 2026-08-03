package com.ember.duality.progression;

import net.minecraftforge.eventbus.api.Event;

/**
 * Custom Forge events for the Player Progression system.
 *
 * Lightweight — fired only on meaningful changes, not every tick.
 */
public final class ProgressionEvents {

    private ProgressionEvents() {}

    /** Fired when any boss kill count changes for a player. */
    public static class ProgressionUpdated extends Event {
        private final java.util.UUID playerId;
        private final PlayerProgressionData data;
        private final String bossId;
        private final int newCount;

        public ProgressionUpdated(java.util.UUID playerId, PlayerProgressionData data,
                                   String bossId, int newCount) {
            this.playerId = playerId;
            this.data = data;
            this.bossId = bossId;
            this.newCount = newCount;
        }
        public java.util.UUID getPlayerId() { return playerId; }
        public PlayerProgressionData getData() { return data; }
        public String getBossId() { return bossId; }
        public int getNewCount() { return newCount; }
    }

    /** Fired when a milestone is unlocked for the first time. */
    public static class MilestoneUnlocked extends Event {
        private final java.util.UUID playerId;
        private final PlayerProgressionData data;
        private final String milestoneId;

        public MilestoneUnlocked(java.util.UUID playerId, PlayerProgressionData data,
                                  String milestoneId) {
            this.playerId = playerId;
            this.data = data;
            this.milestoneId = milestoneId;
        }
        public java.util.UUID getPlayerId() { return playerId; }
        public PlayerProgressionData getData() { return data; }
        public String getMilestoneId() { return milestoneId; }
    }
}
