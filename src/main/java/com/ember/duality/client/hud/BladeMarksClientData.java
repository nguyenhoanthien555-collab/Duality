package com.ember.duality.client.hud;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class BladeMarksClientData {

    private static final Map<Integer, List<Boolean>> MARKS = new HashMap<>();

    public static void setMarks(int entityId, List<Boolean> marks) {
        MARKS.put(entityId, marks);
    }

    public static void clearMarks(int entityId) {
        MARKS.remove(entityId);
    }

    public static List<Boolean> getMarks(int entityId) {
        return MARKS.get(entityId);
    }

    /**
     * Whether any entity carries marks at all. The HUD's cheap early-out: when nothing is marked, no
     * look-target can have marks, so the overlay skips its entity raycast entirely — which is the common
     * case for a player who is merely holding the blade.
     */
    public static boolean hasAnyMarks() {
        return !MARKS.isEmpty();
    }

    public static void clear() {
        MARKS.clear();
    }
}
