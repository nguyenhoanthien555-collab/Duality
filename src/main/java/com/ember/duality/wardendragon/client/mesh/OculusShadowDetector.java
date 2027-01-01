package com.ember.duality.wardendragon.client.mesh;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Zero-dependency detector for Oculus/Iris shadow-pass rendering.
 *
 * <p>Drawing a massive boss mesh twice per frame (once into the shader shadow map and once into
 * the main framebuffer) wrecks FPS on weak PCs running shaders such as Complementary Unbound.
 * When {@code -Dduality.wardenDragon.shaderShadows=true} is not explicitly set, the Warden
 * Dragon skips the shader shadow pass while keeping the full main-pass mesh and emissive glow.
 */
public final class OculusShadowDetector {
    public static final String SHADER_SHADOWS_PROPERTY = "duality.wardenDragon.shaderShadows";
    private static final boolean ALLOW_SHADER_SHADOWS =
            Boolean.parseBoolean(System.getProperty(SHADER_SHADOWS_PROPERTY, "false"));

    private static volatile boolean initialized;
    private static Object irisApiInstance;
    private static Method irisIsShadowPassMethod;
    private static Field shadowActiveField;

    private OculusShadowDetector() {}

    /** True when the current render call is inside an Oculus/Iris shadow pass that should be skipped. */
    public static boolean shouldSkipShadowPass() {
        if (ALLOW_SHADER_SHADOWS) {
            return false;
        }
        return isRenderingShadowPass();
    }

    /** True when Oculus or Iris reports that a shadow pass is currently active. */
    public static boolean isRenderingShadowPass() {
        if (!initialized) {
            init();
        }
        try {
            if (irisIsShadowPassMethod != null && irisApiInstance != null) {
                Object result = irisIsShadowPassMethod.invoke(irisApiInstance);
                if (result instanceof Boolean active && active) {
                    return true;
                }
            }
            if (shadowActiveField != null) {
                return shadowActiveField.getBoolean(null);
            }
        } catch (Throwable ignored) {
            // Never crash rendering due to shader mod internals changing across versions.
        }
        return false;
    }

    private static synchronized void init() {
        if (initialized) {
            return;
        }
        // 1. Official stable API (Iris 1.7+ / modern Oculus forks)
        for (String apiClass : new String[]{
                "net.irisshaders.iris.api.v0.IrisApi",
                "net.coderbot.iris.api.v0.IrisApi"
        }) {
            try {
                Class<?> cls = Class.forName(apiClass);
                Method getInstance = cls.getMethod("getInstance");
                Object instance = getInstance.invoke(null);
                Method isShadow = cls.getMethod("isRenderingShadowPass");
                if (instance != null) {
                    irisApiInstance = instance;
                    irisIsShadowPassMethod = isShadow;
                    break;
                }
            } catch (Throwable ignored) {
                // Absent or incompatible version.
            }
        }
        // 2. Fallback static field on ShadowRenderer (Oculus 1.6.x on Forge 1.20.1)
        if (irisIsShadowPassMethod == null) {
            for (String srClass : new String[]{
                    "net.coderbot.iris.shadows.ShadowRenderer",
                    "net.irisshaders.iris.shadows.ShadowRenderer"
            }) {
                try {
                    Class<?> cls = Class.forName(srClass);
                    Field active = cls.getField("ACTIVE");
                    if (active.getType() == boolean.class) {
                        shadowActiveField = active;
                        break;
                    }
                } catch (Throwable ignored) {
                    // Absent or incompatible version.
                }
            }
        }
        initialized = true;
    }
}
