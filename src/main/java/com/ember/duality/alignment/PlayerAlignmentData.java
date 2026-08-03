package com.ember.duality.alignment;

/**
 * Per-player alignment scores computed from equipped items.
 */
public class PlayerAlignmentData {

    private int lightScore;
    private int darkScore;
    private int balanceScore;
    private int effectiveDiff;
    private AlignmentType currentPath;

    public PlayerAlignmentData() {
        this.currentPath = AlignmentType.BALANCED;
    }

    public int getLightScore() { return lightScore; }
    public int getDarkScore() { return darkScore; }
    public int getBalanceScore() { return balanceScore; }
    public int getEffectiveDiff() { return effectiveDiff; }
    public AlignmentType getCurrentPath() { return currentPath; }

    public void setScores(int light, int dark, int balance, int effDiff) {
        this.lightScore = light;
        this.darkScore = dark;
        this.balanceScore = balance;
        this.effectiveDiff = effDiff;
        this.currentPath = AlignmentType.fromScores(light - Math.max(0, effDiff - Math.abs(light-dark)),
                                                       dark - Math.max(0, effDiff - Math.abs(light-dark)));
    }
}
