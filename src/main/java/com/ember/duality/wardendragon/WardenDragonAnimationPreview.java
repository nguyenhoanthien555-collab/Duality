package com.ember.duality.wardendragon;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import software.bernie.geckolib.core.animation.RawAnimation;

/** Canonical, development-only access to the authored Warden Dragon clips. */
public final class WardenDragonAnimationPreview {
    public static final String ENABLE_PROPERTY =
            "duality.wardenDragon.animationPreview";

    // Snapshotted once at class init, the same launch-time contract the performance recorder
    // uses: the preview flag arrives as a -D launch argument (nothing sets it at runtime), and
    // enabled() is consulted from the entity's tick every frame, where a per-call
    // System.getProperty was a repeated hash lookup in the hot path for a value that never
    // changes within a run.
    private static final boolean ENABLED =
            enabled(System.getProperty(ENABLE_PROPERTY));

    private static final Map<String, Clip> CLIPS;
    private static final Map<Integer, Clip> LOOPS;

    static {
        LinkedHashMap<String, Clip> clips = new LinkedHashMap<>();
        LinkedHashMap<Integer, Clip> loops = new LinkedHashMap<>();
        int loopState = 0;
        for (WardenDragonTimings.Clip timing : WardenDragonTimings.all()) {
            int state = timing.loop() ? ++loopState : 0;
            String trigger = timing.loop() ? null
                    : "dev_preview_" + timing.name().toLowerCase(java.util.Locale.ROOT);
            RawAnimation animation = timing.loop()
                    ? RawAnimation.begin().thenLoop(timing.name())
                    : RawAnimation.begin().thenPlay(timing.name());
            Clip clip = new Clip(timing.name(), timing.loop(), state,
                    trigger, animation);
            clips.put(clip.name(), clip);
            if (clip.loop()) {
                loops.put(clip.loopState(), clip);
            }
        }
        if (clips.size() != 43 || loops.size() != 8) {
            throw new IllegalStateException(
                    "Warden Dragon preview requires exactly 43 clips and 8 loops");
        }
        CLIPS = Collections.unmodifiableMap(clips);
        LOOPS = Collections.unmodifiableMap(loops);
    }

    private WardenDragonAnimationPreview() {}

    public static boolean enabled() {
        return ENABLED;
    }

    static boolean enabled(String value) {
        return "true".equals(value);
    }

    public static Clip clip(String name) {
        return CLIPS.get(name);
    }

    public static Clip requireClip(String name) {
        Clip clip = clip(name);
        if (clip == null) {
            throw new IllegalArgumentException(
                    "Unknown Warden Dragon animation clip '" + name + "'");
        }
        return clip;
    }

    public static Clip loop(int state) {
        return LOOPS.get(state);
    }

    public static Collection<Clip> clips() {
        return CLIPS.values();
    }

    public static Collection<Clip> loops() {
        return LOOPS.values();
    }

    public static record Clip(String name, boolean loop, int loopState,
            String triggerKey, RawAnimation animation) {
        public Clip {
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException("Clip name must not be blank");
            }
            Objects.requireNonNull(animation, "animation");
            if (loop != (loopState > 0)) {
                throw new IllegalArgumentException(
                        "Only loop clips may have a loop state");
            }
            if (loop == (triggerKey != null)) {
                throw new IllegalArgumentException(
                        "Only one-shot clips may have a trigger key");
            }
        }
    }
}
