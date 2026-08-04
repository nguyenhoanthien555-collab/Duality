package com.ember.duality.element.reaction;

import com.ember.duality.element.reaction.executor.*;
import com.ember.duality.element.reaction.loader.ReactionExecutorFactory;

/**
 * Utility registrar responsible for registering built-in reaction executor mappings into {@link ReactionExecutorFactory}.
 */
public final class BuiltInReactionRegistrar {

    private BuiltInReactionRegistrar() {}

    /**
     * Registers all 8 built-in elemental reaction executor suppliers into {@link ReactionExecutorFactory}.
     */
    public static void registerAll() {
        ReactionExecutorFactory.register("steam", () -> SteamReaction.INSTANCE);
        ReactionExecutorFactory.register("frozen", () -> FrozenReaction.INSTANCE);
        ReactionExecutorFactory.register("melt", () -> MeltReaction.INSTANCE);
        ReactionExecutorFactory.register("electro", () -> ElectroChargedReaction.INSTANCE);
        ReactionExecutorFactory.register("burning", () -> BurningReaction.INSTANCE);
        ReactionExecutorFactory.register("collapse", () -> CollapseReaction.INSTANCE);
        ReactionExecutorFactory.register("firestorm", () -> FirestormReaction.INSTANCE);
        ReactionExecutorFactory.register("magnetize", () -> MagnetizeReaction.INSTANCE);
        ReactionExecutorFactory.register("bloom", () -> BloomReaction.INSTANCE);
        ReactionExecutorFactory.register("magma", () -> MagmaReaction.INSTANCE);
        ReactionExecutorFactory.register("shatter", () -> ShatterReaction.INSTANCE);
        ReactionExecutorFactory.register("purify", () -> PurifyReaction.INSTANCE);
        ReactionExecutorFactory.register("abyssal_decay", () -> AbyssalDecayReaction.INSTANCE);
        ReactionExecutorFactory.register("overcharge", () -> OverchargeReaction.INSTANCE);
    }
}
