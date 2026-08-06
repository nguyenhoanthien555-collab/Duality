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

    public PlayerAlignmentData() {
        this.currentPath = AlignmentType.BALANCED;
    }

    public int getLightScore() { return lightScore; }
    public int getDarkScore() { return darkScore; }
    public int getBalanceScore() { return balanceScore; }
    public int getEffectiveDiff() { return effectiveDiff; }
    public int getLightItems() { return lightItems; }
    public int getDarkItems() { return darkItems; }
    public int getBalanceItems() { return balanceItems; }
    public AlignmentType getCurrentPath() { return currentPath; }

    public void setScores(int light, int dark, int balance, int effDiff) {
        this.lightScore = light;
        this.darkScore = dark;
        this.balanceScore = balance;
        this.effectiveDiff = effDiff;
        // effDiff is clamped to max(0, |light-dark| - balance), so it can never exceed |light-dark|.
        // The correction term this line used to subtract was therefore always zero.
        this.currentPath = AlignmentType.fromScores(light, dark);
    }

    /** The number of equipped items leaning each way, as counted by the alignment poll. */
    public void setItemCounts(int light, int dark, int balance) {
        this.lightItems = light;
        this.darkItems = dark;
        this.balanceItems = balance;
    }
}
