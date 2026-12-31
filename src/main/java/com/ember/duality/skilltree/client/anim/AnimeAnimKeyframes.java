package com.ember.duality.skilltree.client.anim;

import java.util.List;

/**
 * Pure-math keyframe and interpolation data structures for full-body third-person and dual-arm
 * first-person anime skill choreographies.
 *
 * <p>Intentionally free of Minecraft/OpenGL imports so every easing curve, pose transform, and
 * choreography timeline can be exhaustively verified in headless JUnit tests.</p>
 */
public final class AnimeAnimKeyframes {

    private static final float DEG_TO_RAD = (float) (Math.PI / 180.0);

    private AnimeAnimKeyframes() {}

    /**
     * Smooth and impact-weighted easing curves tailored for martial-arts animation timing.
     */
    public enum Easing {
        LINEAR {
            @Override
            public float evaluate(float t) {
                return t;
            }
        },
        EASE_IN_CUBIC {
            @Override
            public float evaluate(float t) {
                return t * t * t;
            }
        },
        EASE_OUT_CUBIC {
            @Override
            public float evaluate(float t) {
                float u = 1.0f - t;
                return 1.0f - u * u * u;
            }
        },
        EASE_IN_OUT_CUBIC {
            @Override
            public float evaluate(float t) {
                if (t < 0.5f) {
                    return 4.0f * t * t * t;
                }
                float f = -2.0f * t + 2.0f;
                return 1.0f - (f * f * f) * 0.5f;
            }
        },
        EASE_OUT_BACK {
            @Override
            public float evaluate(float t) {
                final float c1 = 1.70158f;
                final float c3 = c1 + 1.0f;
                float u = t - 1.0f;
                return 1.0f + c3 * u * u * u + c1 * u * u;
            }
        },
        /**
         * Explosive martial strike whip: brief tension compression followed by violent quartic snap
         * into peak extension.
         */
        SNAP_STRIKE {
            @Override
            public float evaluate(float t) {
                if (t < 0.22f) {
                    float u = t / 0.22f;
                    return 0.10f * u * u;
                }
                float u = (t - 0.22f) / 0.78f;
                float inv = 1.0f - u;
                return 0.10f + 0.90f * (1.0f - inv * inv * inv * inv);
            }
        },
        /**
         * Anime hit-stop freeze frame: pins motion near the strike impact pose for the majority of
         * the segment before releasing cleanly into follow-through.
         */
        HIT_STOP {
            @Override
            public float evaluate(float t) {
                if (t < 0.72f) {
                    return 0.05f * (t / 0.72f);
                }
                float u = (t - 0.72f) / 0.28f;
                float smooth = u * u * (3.0f - 2.0f * u);
                return 0.05f + 0.95f * smooth;
            }
        };

        protected abstract float evaluate(float clampedT);

        public float apply(float t) {
            if (t <= 0.0f) {
                return 0.0f;
            }
            if (t >= 1.0f) {
                return 1.0f;
            }
            return evaluate(t);
        }
    }

    /**
     * Third-person articulated bone pose for a Minecraft {@code ModelPart}.
     * Rotations are stored in radians; translations are model-pixel offsets added to initial pivots.
     */
    public record BonePose(float rx, float ry, float rz, float tx, float ty, float tz) {

        public static final BonePose ZERO = new BonePose(0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f);

        public static BonePose deg(float rxDeg, float ryDeg, float rzDeg) {
            return new BonePose(
                    rxDeg * DEG_TO_RAD,
                    ryDeg * DEG_TO_RAD,
                    rzDeg * DEG_TO_RAD,
                    0.0f, 0.0f, 0.0f);
        }

        public static BonePose deg(float rxDeg, float ryDeg, float rzDeg, float tx, float ty, float tz) {
            return new BonePose(
                    rxDeg * DEG_TO_RAD,
                    ryDeg * DEG_TO_RAD,
                    rzDeg * DEG_TO_RAD,
                    tx, ty, tz);
        }

        public static BonePose lerp(BonePose a, BonePose b, float t) {
            return new BonePose(
                    lerpF(a.rx, b.rx, t),
                    lerpF(a.ry, b.ry, t),
                    lerpF(a.rz, b.rz, t),
                    lerpF(a.tx, b.tx, t),
                    lerpF(a.ty, b.ty, t),
                    lerpF(a.tz, b.tz, t));
        }

        /** Mirrors left/right chirality for left-handed players. */
        public BonePose mirrorX() {
            return new BonePose(rx, -ry, -rz, -tx, ty, tz);
        }
    }

    /**
     * First-person view-space hand pose: position in view units ({@code tx, ty, tz}) and Euler
     * rotation in degrees ({@code rx, ry, rz}).
     */
    public record HandPose(float tx, float ty, float tz, float rx, float ry, float rz) {

        public static final HandPose NEUTRAL_MAIN = new HandPose(0.52f, -0.46f, -0.68f, 0.0f, 0.0f, 0.0f);
        public static final HandPose NEUTRAL_OFF = new HandPose(-0.56f, -0.56f, -0.64f, 6.0f, 10.0f, -8.0f);

        public static HandPose lerp(HandPose a, HandPose b, float t) {
            return new HandPose(
                    lerpF(a.tx, b.tx, t),
                    lerpF(a.ty, b.ty, t),
                    lerpF(a.tz, b.tz, t),
                    lerpF(a.rx, b.rx, t),
                    lerpF(a.ry, b.ry, t),
                    lerpF(a.rz, b.rz, t));
        }

        /** Mirrors view-space chirality for left-handed players. */
        public HandPose mirrorX() {
            return new HandPose(-tx, ty, tz, rx, -ry, -rz);
        }
    }

    /**
     * Full-body third-person keyframe.
     *
     * @param t            Normalized timeline position in {@code [0.0, 1.0]}.
     * @param ease         Easing curve used when transitioning into this keyframe.
     * @param torsoPitch   Forward (+)/backward (-) full-body lean in degrees.
     * @param torsoYaw     Body twist around vertical axis in degrees (- right shoulder back, + right shoulder forward).
     * @param torsoRoll    Lateral body lean in degrees (+ lean right, - lean left).
     * @param bodyOffsetY  Vertical displacement in blocks (- crouch, + levitate).
     * @param headPitch    Head pitch offset in degrees (+ look down, - look up).
     * @param headYaw      Head yaw counter-rotation in degrees to keep eyes locked on target.
     * @param rightArm     Right arm {@link BonePose}.
     * @param leftArm      Left arm {@link BonePose}.
     * @param rightLeg     Right leg {@link BonePose}.
     * @param leftLeg      Left leg {@link BonePose}.
     * @param vfxPhase     Normalized attached VFX progression phase in {@code [0.0, 1.0]}.
     * @param vfxIntensity Attached VFX intensity multiplier.
     */
    public record ThirdPersonKeyframe(
            float t,
            Easing ease,
            float torsoPitch,
            float torsoYaw,
            float torsoRoll,
            float bodyOffsetY,
            float headPitch,
            float headYaw,
            BonePose rightArm,
            BonePose leftArm,
            BonePose rightLeg,
            BonePose leftLeg,
            float vfxPhase,
            float vfxIntensity) {}

    /**
     * First-person dual-hand and camera-dynamics keyframe.
     *
     * @param t                 Normalized timeline position in {@code [0.0, 1.0]}.
     * @param ease              Easing curve used when transitioning into this keyframe.
     * @param mainHand          View-space pose of the primary hand.
     * @param offHand           View-space pose of the off-hand.
     * @param showBareHands     True to show bare fists/palms even when holding an item; false to render held weapon too.
     * @param cameraRoll        Subtle camera roll angle in degrees.
     * @param cameraPitchOffset Subtle camera pitch recoil/lift in degrees.
     * @param fovDelta          FOV delta in degrees (negative = tension zoom-in, positive = impact punch-out).
     * @param vfxPhase          Normalized attached VFX progression phase in {@code [0.0, 1.0]}.
     * @param vfxIntensity      Attached VFX intensity multiplier.
     */
    public record FirstPersonKeyframe(
            float t,
            Easing ease,
            HandPose mainHand,
            HandPose offHand,
            boolean showBareHands,
            float cameraRoll,
            float cameraPitchOffset,
            float fovDelta,
            float vfxPhase,
            float vfxIntensity) {}

    /** Interpolated full-body third-person pose returned by {@link BranchChoreography#sample3P(float)}. */
    public record Sampled3P(
            float torsoPitch,
            float torsoYaw,
            float torsoRoll,
            float bodyOffsetY,
            float headPitch,
            float headYaw,
            BonePose rightArm,
            BonePose leftArm,
            BonePose rightLeg,
            BonePose leftLeg,
            float vfxPhase,
            float vfxIntensity) {}

    /** Interpolated first-person pose returned by {@link BranchChoreography#sample1P(float)}. */
    public record Sampled1P(
            HandPose mainHand,
            HandPose offHand,
            boolean showBareHands,
            float cameraRoll,
            float cameraPitchOffset,
            float fovDelta,
            float vfxPhase,
            float vfxIntensity) {}

    /**
     * Complete animation choreography for one anime skill branch across both third-person and
     * first-person viewpoints.
     */
    public record BranchChoreography(
            String branchId,
            int durationTicks,
            int climaxTick,
            int primaryRgb,
            int secondaryRgb,
            boolean showBareHandsDefault,
            List<ThirdPersonKeyframe> thirdPerson,
            List<FirstPersonKeyframe> firstPerson) {

        public BranchChoreography {
            if (branchId == null || branchId.isBlank()) {
                throw new IllegalArgumentException("branchId must be non-blank");
            }
            if (durationTicks <= 0) {
                throw new IllegalArgumentException("durationTicks must be > 0 for " + branchId);
            }
            if (climaxTick <= 0 || climaxTick >= durationTicks) {
                throw new IllegalArgumentException("climaxTick must be strictly inside (0, durationTicks) for " + branchId);
            }
            if (thirdPerson == null || thirdPerson.isEmpty()) {
                throw new IllegalArgumentException("thirdPerson keyframes must be non-empty for " + branchId);
            }
            if (firstPerson == null || firstPerson.isEmpty()) {
                throw new IllegalArgumentException("firstPerson keyframes must be non-empty for " + branchId);
            }
            thirdPerson = List.copyOf(thirdPerson);
            firstPerson = List.copyOf(firstPerson);
        }

        /**
         * Samples the interpolated third-person pose at normalized time {@code normalizedT} in {@code [0, 1]}.
         */
        public Sampled3P sample3P(float normalizedT) {
            float t = clamp01(normalizedT);
            int n = thirdPerson.size();
            if (n == 1 || t <= thirdPerson.get(0).t()) {
                return toSampled3P(thirdPerson.get(0));
            }
            ThirdPersonKeyframe last = thirdPerson.get(n - 1);
            if (t >= last.t()) {
                return toSampled3P(last);
            }
            for (int i = 0; i < n - 1; i++) {
                ThirdPersonKeyframe k0 = thirdPerson.get(i);
                ThirdPersonKeyframe k1 = thirdPerson.get(i + 1);
                if (t <= k1.t()) {
                    float span = k1.t() - k0.t();
                    float raw = span <= 1.0e-6f ? 1.0f : (t - k0.t()) / span;
                    float e = (k1.ease() != null ? k1.ease() : Easing.LINEAR).apply(raw);
                    return new Sampled3P(
                            lerpF(k0.torsoPitch(), k1.torsoPitch(), e),
                            lerpF(k0.torsoYaw(), k1.torsoYaw(), e),
                            lerpF(k0.torsoRoll(), k1.torsoRoll(), e),
                            lerpF(k0.bodyOffsetY(), k1.bodyOffsetY(), e),
                            lerpF(k0.headPitch(), k1.headPitch(), e),
                            lerpF(k0.headYaw(), k1.headYaw(), e),
                            BonePose.lerp(k0.rightArm(), k1.rightArm(), e),
                            BonePose.lerp(k0.leftArm(), k1.leftArm(), e),
                            BonePose.lerp(k0.rightLeg(), k1.rightLeg(), e),
                            BonePose.lerp(k0.leftLeg(), k1.leftLeg(), e),
                            lerpF(k0.vfxPhase(), k1.vfxPhase(), e),
                            lerpF(k0.vfxIntensity(), k1.vfxIntensity(), e));
                }
            }
            return toSampled3P(last);
        }

        /**
         * Samples the interpolated first-person pose at normalized time {@code normalizedT} in {@code [0, 1]}.
         */
        public Sampled1P sample1P(float normalizedT) {
            float t = clamp01(normalizedT);
            int n = firstPerson.size();
            if (n == 1 || t <= firstPerson.get(0).t()) {
                return toSampled1P(firstPerson.get(0));
            }
            FirstPersonKeyframe last = firstPerson.get(n - 1);
            if (t >= last.t()) {
                return toSampled1P(last);
            }
            for (int i = 0; i < n - 1; i++) {
                FirstPersonKeyframe k0 = firstPerson.get(i);
                FirstPersonKeyframe k1 = firstPerson.get(i + 1);
                if (t <= k1.t()) {
                    float span = k1.t() - k0.t();
                    float raw = span <= 1.0e-6f ? 1.0f : (t - k0.t()) / span;
                    float e = (k1.ease() != null ? k1.ease() : Easing.LINEAR).apply(raw);
                    boolean bare = e < 0.5f ? k0.showBareHands() : k1.showBareHands();
                    return new Sampled1P(
                            HandPose.lerp(k0.mainHand(), k1.mainHand(), e),
                            HandPose.lerp(k0.offHand(), k1.offHand(), e),
                            bare,
                            lerpF(k0.cameraRoll(), k1.cameraRoll(), e),
                            lerpF(k0.cameraPitchOffset(), k1.cameraPitchOffset(), e),
                            lerpF(k0.fovDelta(), k1.fovDelta(), e),
                            lerpF(k0.vfxPhase(), k1.vfxPhase(), e),
                            lerpF(k0.vfxIntensity(), k1.vfxIntensity(), e));
                }
            }
            return toSampled1P(last);
        }

        private static Sampled3P toSampled3P(ThirdPersonKeyframe k) {
            return new Sampled3P(
                    k.torsoPitch(), k.torsoYaw(), k.torsoRoll(), k.bodyOffsetY(),
                    k.headPitch(), k.headYaw(),
                    k.rightArm(), k.leftArm(), k.rightLeg(), k.leftLeg(),
                    k.vfxPhase(), k.vfxIntensity());
        }

        private static Sampled1P toSampled1P(FirstPersonKeyframe k) {
            return new Sampled1P(
                    k.mainHand(), k.offHand(), k.showBareHands(),
                    k.cameraRoll(), k.cameraPitchOffset(), k.fovDelta(),
                    k.vfxPhase(), k.vfxIntensity());
        }
    }

    public static float lerpF(float a, float b, float t) {
        return a + (b - a) * t;
    }

    public static float clamp01(float v) {
        if (v <= 0.0f) {
            return 0.0f;
        }
        return Math.min(1.0f, v);
    }
}
