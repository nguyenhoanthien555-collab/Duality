package com.ember.duality.element.reaction.effect;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe registry for custom reaction effect handlers.
 */
public final class ReactionEffectRegistry {

    @FunctionalInterface
    public interface CustomEffectHandler {
        void handle(ReactionEffectContext context, ReactionEffect effect);
    }

    private static final Map<String, CustomEffectHandler> HANDLERS = new ConcurrentHashMap<>();

    private ReactionEffectRegistry() {}

    public static void register(String effectKey, CustomEffectHandler handler) {
        if (effectKey != null && handler != null) {
            HANDLERS.put(effectKey, handler);
        }
    }

    public static void handleCustom(String effectKey, ReactionEffectContext context, ReactionEffect effect) {
        if (effectKey != null && HANDLERS.containsKey(effectKey)) {
            HANDLERS.get(effectKey).handle(context, effect);
        }
    }
}
