package com.ember.duality.alignment;

import net.minecraftforge.eventbus.api.Event;

/**
 * Events for alignment changes.
 */
public final class AlignmentEvents {
    private AlignmentEvents() {}

    public static class AlignmentChanged extends Event {
        private final java.util.UUID playerId;
        private final AlignmentType oldPath;
        private final AlignmentType newPath;
        private final int lightScore;
        private final int darkScore;
        private final int balanceScore;
        public AlignmentChanged(java.util.UUID pid, AlignmentType oldP, AlignmentType newP,
                                 int light, int dark, int balance) {
            this.playerId = pid; this.oldPath = oldP; this.newPath = newP;
            this.lightScore = light; this.darkScore = dark; this.balanceScore = balance;
        }
        public java.util.UUID getPlayerId() { return playerId; }
        public AlignmentType getOldPath() { return oldPath; }
        public AlignmentType getNewPath() { return newPath; }
        public int getLightScore() { return lightScore; }
        public int getDarkScore() { return darkScore; }
        public int getBalanceScore() { return balanceScore; }
    }
}
