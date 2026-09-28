package com.ember.duality.wardendragon.client;

/** Explicit startup-only renderer selection; never a failure fallback. */
public enum WardenDragonRendererMode {
    WEIGHTED("weighted", "duality_warden_dragon"),
    ROLLBACK("rollback", "duality");

    public static final String PROPERTY =
            "duality.wardenDragon.rendererMode";

    private final String propertyValue;
    private final String namespace;

    WardenDragonRendererMode(String propertyValue, String namespace) {
        this.propertyValue = propertyValue;
        this.namespace = namespace;
    }

    public String propertyValue() {
        return propertyValue;
    }

    public String namespace() {
        return namespace;
    }

    public static WardenDragonRendererMode current() {
        return parse(System.getProperty(PROPERTY));
    }

    public static WardenDragonRendererMode parse(String value) {
        if (value == null || value.equals("weighted")) {
            return WEIGHTED;
        }
        if (value.equals("rollback")) {
            return ROLLBACK;
        }
        throw new IllegalArgumentException("Unknown " + PROPERTY + " value '"
                + value + "'; expected weighted or rollback");
    }
}
