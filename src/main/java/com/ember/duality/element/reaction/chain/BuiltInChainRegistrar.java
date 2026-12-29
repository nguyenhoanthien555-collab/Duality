package com.ember.duality.element.reaction.chain;

import com.ember.duality.Duality;
import net.minecraft.resources.ResourceLocation;

/**
 * Registers the built-in {@link ChainReactionRule}s: the shipped combo cascades that let one reaction,
 * once it triggers, seed a follow-up reaction on the same target.
 *
 * <p>A cascade is a scripted payoff, not a second aura hit: {@link ChainReactionManager} runs the
 * follow-up's executor against a context built for its own element pair (see
 * {@code ChainReactionManager#buildFollowUpContext}), and every link still pays what a reaction pays -
 * resistance/immunity checks, the reaction's own cooldown, and the chain-wide depth and activation caps
 * in {@code ElementConfig}. Rules are therefore intentionally conservative: a shared element with the
 * parent so the flow reads, a sub-1.0 probability so it does not fire every time, a short delay so the
 * cascade is visible rather than instantaneous, and {@code allowRepeat(false)} so a link cannot revisit
 * a reaction already in the chain.
 *
 * <p>This is the seam for authoring more cascades. The set ships small on purpose; widen it by adding
 * rules here (or, later, from datapack JSON) and the manager and caps carry them unchanged.
 */
public final class BuiltInChainRegistrar {

    private BuiltInChainRegistrar() {}

    private static ResourceLocation id(String path) {
        return new ResourceLocation(Duality.MOD_ID, path);
    }

    /**
     * Registers every built-in chain rule. Idempotent-safe only against a cleared registry; the caller
     * ({@code ElementRegistry.onCommonSetup}) invokes this once, before {@link ChainReactionRegistry#freeze()}.
     */
    public static void registerAll() {
        // Firestorm (fire+wind) reignites Burning (nature+fire): a wind-fed blaze throws embers that keep
        // burning. Shares fire with its parent; the follow-up is a lingering DoT, not a burst, which is why
        // it is safe as a free cascade link. Low probability and a short fuse keep it a flavourful payoff.
        ChainReactionRegistry.register(new ChainReactionRule.Builder(
                id("firestorm_reignites_burning"),
                id("firestorm"),
                id("burning"))
                .priority(100)
                .probability(0.35f)
                .delayTicks(10)
                .allowRepeat(false)
                .build());

        ChainReactionRegistry.register(new ChainReactionRule.Builder(
                id("overcharge_sparks_burning"),
                id("overcharge"),
                id("burning"))
                .priority(95)
                .probability(0.25f)
                .delayTicks(8)
                .allowRepeat(false)
                .build());

        ChainReactionRegistry.register(new ChainReactionRule.Builder(
                id("magma_kindles_burning"),
                id("magma"),
                id("burning"))
                .priority(95)
                .probability(0.25f)
                .delayTicks(10)
                .allowRepeat(false)
                .build());

        ChainReactionRegistry.register(new ChainReactionRule.Builder(
                id("frost_spore_chills_hoarfrost"),
                id("frost_spore"),
                id("hoarfrost_curse"))
                .priority(90)
                .probability(0.25f)
                .delayTicks(10)
                .allowRepeat(false)
                .build());

        ChainReactionRegistry.register(new ChainReactionRule.Builder(
                id("eclipse_triggers_collapse"),
                id("eclipse"),
                id("collapse"))
                .priority(100)
                .probability(0.30f)
                .delayTicks(8)
                .allowRepeat(false)
                .build());

        ChainReactionRegistry.register(new ChainReactionRule.Builder(
                id("eclipse_spawns_void_current"),
                id("eclipse"),
                id("void_current"))
                .priority(90)
                .probability(0.25f)
                .delayTicks(12)
                .allowRepeat(false)
                .build());

        ChainReactionRegistry.register(new ChainReactionRule.Builder(
                id("storm_cell_jolts_electro"),
                id("storm_cell"),
                id("electro_charged"))
                .priority(95)
                .probability(0.30f)
                .delayTicks(8)
                .allowRepeat(false)
                .build());

        ChainReactionRegistry.register(new ChainReactionRule.Builder(
                id("radiant_gale_sparks_aurora"),
                id("radiant_gale"),
                id("aurora"))
                .priority(95)
                .probability(0.25f)
                .delayTicks(8)
                .allowRepeat(false)
                .build());

        ChainReactionRegistry.register(new ChainReactionRule.Builder(
                id("blight_spreads_ashen"),
                id("blight"),
                id("ashen_blight"))
                .priority(90)
                .probability(0.25f)
                .delayTicks(10)
                .allowRepeat(false)
                .build());
    }
}
