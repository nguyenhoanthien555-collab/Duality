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

    public static void clear() {
        MARKS.clear();
    }
}
