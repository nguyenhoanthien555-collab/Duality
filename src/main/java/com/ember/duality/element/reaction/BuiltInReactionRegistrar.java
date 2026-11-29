package com.ember.duality.element.reaction;

import com.ember.duality.element.reaction.executor.*;
import com.ember.duality.element.reaction.loader.ReactionExecutorFactory;

/**
 * Utility registrar responsible for registering built-in reaction executor mappings into {@link ReactionExecutorFactory}.
 */
public final class BuiltInReactionRegistrar {

    private BuiltInReactionRegistrar() {}

    /**
     * Registers all 36 built-in elemental reaction executor suppliers into {@link ReactionExecutorFactory}.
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

        // Light row resonances (Light survives, partner consumed)
        ReactionExecutorFactory.register("cleanse", () -> CleanseReaction.INSTANCE);
        ReactionExecutorFactory.register("aurora", () -> AuroraReaction.INSTANCE);
        ReactionExecutorFactory.register("sanctum", () -> SanctumReaction.INSTANCE);
        ReactionExecutorFactory.register("verdance", () -> VerdanceReaction.INSTANCE);

        // Darkness row conflicts (both auras consumed)
        ReactionExecutorFactory.register("void_current", () -> VoidCurrentReaction.INSTANCE);
        ReactionExecutorFactory.register("blight", () -> BlightReaction.INSTANCE);

        // Signature conflict
        ReactionExecutorFactory.register("eclipse", () -> EclipseReaction.INSTANCE);

        // Wind row (Wind as catalyst, both auras consumed)
        ReactionExecutorFactory.register("squall", () -> SquallReaction.INSTANCE);
        ReactionExecutorFactory.register("rime_gale", () -> RimeGaleReaction.INSTANCE);
        ReactionExecutorFactory.register("sandstorm", () -> SandstormReaction.INSTANCE);
        ReactionExecutorFactory.register("radiant_gale", () -> RadiantGaleReaction.INSTANCE);
        ReactionExecutorFactory.register("umbral_maw", () -> UmbralMawReaction.INSTANCE);
        ReactionExecutorFactory.register("pollen_burst", () -> PollenBurstReaction.INSTANCE);

        // Wind row entity-spawner (Lightning + Wind)
        ReactionExecutorFactory.register("storm_cell", () -> StormCellReaction.INSTANCE);

        // Control quartet (both auras consumed, payoff is a state not a hit)
        ReactionExecutorFactory.register("ashen_blight", () -> AshenBlightReaction.INSTANCE);
        ReactionExecutorFactory.register("hoarfrost_curse", () -> HoarfrostCurseReaction.INSTANCE);
        ReactionExecutorFactory.register("overgrowth", () -> OvergrowthReaction.INSTANCE);
        ReactionExecutorFactory.register("mudslide", () -> MudslideReaction.INSTANCE);

        // Matrix-closing quartet (both auras consumed). Frost Spore and Galvanic Growth spawn their
        // entities (FrostSpore / SporeBattery) and are fully shipped.
        ReactionExecutorFactory.register("prism", () -> PrismReaction.INSTANCE);
        ReactionExecutorFactory.register("superconductor", () -> SuperconductorReaction.INSTANCE);
        ReactionExecutorFactory.register("frost_spore", () -> FrostSporeReaction.INSTANCE);
        ReactionExecutorFactory.register("galvanic_growth", () -> GalvanicGrowthReaction.INSTANCE);
    }
}
