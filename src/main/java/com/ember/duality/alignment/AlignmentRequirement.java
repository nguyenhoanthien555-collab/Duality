package com.ember.duality.alignment;

/**
 * Equipment restriction based on player alignment path and score.
 */
public class AlignmentRequirement {

    private final AlignmentType requiredPath;
    private final int minimumScore;
    private final int maximumDifference;

    private AlignmentRequirement(AlignmentType requiredPath, int minimumScore, int maximumDifference) {
        this.requiredPath = requiredPath;
        this.minimumScore = minimumScore;
        this.maximumDifference = maximumDifference;
    }

    public AlignmentType getRequiredPath() { return requiredPath; }
    public int getMinimumScore() { return minimumScore; }
    public int getMaximumDifference() { return maximumDifference; }

    /** Returns null if the requirement is met, or a rejection reason message. */
    public String validate(PlayerAlignmentData data) {
        AlignmentType current = data.getCurrentPath();
        // BALANCED players can equip anything — they walk both paths
        if (requiredPath != null && current != requiredPath && current != AlignmentType.BALANCED && requiredPath != AlignmentType.BALANCED) {
            return switch (requiredPath) {
                case LIGHT -> "Your soul has strayed too far from the light.";
                case DARK -> "Your corruption is not deep enough for this.";
                case BALANCED -> "Your soul is too divided to wield this artifact.";
            };
        }
        if (minimumScore > 0) {
            int score = switch (requiredPath != null ? requiredPath : current) {
                case LIGHT -> data.getLightScore();
                case DARK -> data.getDarkScore();
                case BALANCED -> data.getBalanceScore();
            };
            if (score < minimumScore) {
                return "Your alignment is not strong enough to wield this.";
            }
        }
        if (maximumDifference > 0) {
            int diff = Math.abs(data.getLightScore() - data.getDarkScore());
            if (diff > maximumDifference) {
                return "Your soul is too imbalanced for this artifact.";
            }
        }
        return null;
    }

    public static AlignmentRequirement light(int minScore) {
        return new AlignmentRequirement(AlignmentType.LIGHT, minScore, 0);
    }

    public static AlignmentRequirement dark(int minScore) {
        return new AlignmentRequirement(AlignmentType.DARK, minScore, 0);
    }

    public static AlignmentRequirement balanced(int maxDiff) {
        return new AlignmentRequirement(AlignmentType.BALANCED, 0, maxDiff);
    }
}
