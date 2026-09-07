package com.ember.duality.alignment;

/**
 * Per-player alignment scores computed from equipped items.
 *
 * <p>Scores and item counts are stored separately because they answer different questions. A score is
 * the summed weight of everything worn; a count is how many items lean each way. Gameplay that scales
 * "per Light item" needs the count, and it cannot be recovered from the score — weights are not
 * uniform.
 */
public class PlayerAlignmentData {

    private int lightScore;
    private int darkScore;
    private int balanceScore;
    private int effectiveDiff;
    private int lightItems;
    private int darkItems;
    private int balanceItems;
    private AlignmentType currentPath;
    private AlignmentStance stance;

    public PlayerAlignmentData() {
        this.currentPath = AlignmentType.BALANCED;
        this.stance = AlignmentStance.BALANCE;
    }

    public int getLightScore() { return lightScore; }
    public int getDarkScore() { return darkScore; }
    public int getBalanceScore() { return balanceScore; }
    public int getEffectiveDiff() { return effectiveDiff; }
    public int getLightItems() { return lightItems; }
    public int getDarkItems() { return darkItems; }
    public int getBalanceItems() { return balanceItems; }
    public AlignmentType getCurrentPath() { return currentPath; }

    /** The four-valued stance this data was computed under. Never null. */
    public AlignmentStance getStance() { return stance; }

    /**
     * Records one poll's result.
     *
     * <p>The path is derived from the stance rather than re-derived from the scores. Those two used to be
     * separate calculations over the same numbers: {@code AlignmentType.fromScores} called a loadout
     * BALANCED whenever {@code |light - dark| <= 15}, so a player wearing 12 Light and nothing else had a
     * LIGHT stance and a BALANCED path at the same time — and the combat announcement fired off the path
     * while every gameplay rule read the stance. One source now.
     */
    public void setScores(int light, int dark, int balance, int effDiff, AlignmentStance stance) {
        this.lightScore = light;
        this.darkScore = dark;
        this.balanceScore = balance;
        this.effectiveDiff = effDiff;
        this.stance = stance != null ? stance : AlignmentStance.BALANCE;
        this.currentPath = this.stance.toPath();
    }

    /**
     * Records one poll's result, deriving the stance from the scores.
     *
     * <p>For the client, which receives ledger totals over the wire and can recompute the stance from them
     * exactly — {@link AlignmentStance#of} reads nothing but those two numbers, so no extra field has to be
     * sent and the client cannot hold a stance that disagrees with the scores beside it.
     */
    public void setScores(int light, int dark, int balance, int effDiff) {
        setScores(light, dark, balance, effDiff, AlignmentStance.of(light, dark));
    }

    /** The number of equipped items leaning each way, as counted by the alignment poll. */
    public void setItemCounts(int light, int dark, int balance) {
        this.lightItems = light;
        this.darkItems = dark;
        this.balanceItems = balance;
    }
}
