package com.ember.duality.codex;

/**
 * Knowledge progression level queries determining what details are revealed per state.
 */
public final class CodexKnowledgeHelper {

    private CodexKnowledgeHelper() {}

    public static boolean revealsName(CodexDiscoveryState state) {
        return state.isAtLeast(CodexDiscoveryState.DISCOVERED);
    }

    public static boolean revealsHealthAndDrops(CodexDiscoveryState state) {
        return state.isAtLeast(CodexDiscoveryState.UNDERSTOOD);
    }

    public static boolean revealsBehaviorAndWeakness(CodexDiscoveryState state) {
        return state.isAtLeast(CodexDiscoveryState.MASTERED);
    }

    public static boolean revealsAbilitiesAndLore(CodexDiscoveryState state) {
        return state.isAtLeast(CodexDiscoveryState.LEGENDARY);
    }

    public static CodexDiscoveryState getStateFromKills(int totalKills) {
        if (totalKills >= 200) return CodexDiscoveryState.LEGENDARY;
        if (totalKills >= 50) return CodexDiscoveryState.MASTERED;
        if (totalKills >= 10) return CodexDiscoveryState.UNDERSTOOD;
        if (totalKills >= 1) return CodexDiscoveryState.DISCOVERED;
        return CodexDiscoveryState.UNKNOWN;
    }
}
