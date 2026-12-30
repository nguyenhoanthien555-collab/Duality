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
        // Firestorm (fire+wind) leaves volcanic ash (ashen_blight): tactical Wither I debuff that
        // works cleanly without requiring a missing Nature aura.
        ChainReactionRegistry.register(new ChainReactionRule.Builder(
                id("firestorm_sparks_ashen_blight"),
                id("firestorm"),
                id("ashen_blight"))
                .priority(100)
                .probability(0.30f)
                .delayTicks(10)
                .allowRepeat(false)
                .build());

        // Overcharge (lightning+fire) triggers a light magnetic pull (magnetize) instead of blind Burning.
        ChainReactionRegistry.register(new ChainReactionRule.Builder(
                id("overcharge_triggers_magnetize"),
                id("overcharge"),
                id("magnetize"))
                .priority(95)
                .probability(0.25f)
                .delayTicks(8)
                .allowRepeat(false)
                .build());

        // Magma (earth+fire) smothers the target in ash (ashen_blight) instead of aborting Burning.
        ChainReactionRegistry.register(new ChainReactionRule.Builder(
                id("magma_smothers_ashen_blight"),
                id("magma"),
                id("ashen_blight"))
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

        // Eclipse (light+darkness) is capped to a single utility follow-up (void_current):
        // no secondary Collapse burst spike on top of Eclipse's own multiplier burst.
        ChainReactionRegistry.register(new ChainReactionRule.Builder(
                id("eclipse_spawns_void_current"),
                id("eclipse"),
                id("void_current"))
                .priority(90)
                .probability(0.25f)
                .delayTicks(10)
                .allowRepeat(false)
                .build());

        // Storm Cell (lightning+wind) whips up a chilling gale (rime_gale) instead of aborting Electro-Charged.
        ChainReactionRegistry.register(new ChainReactionRule.Builder(
                id("storm_cell_whips_rime_gale"),
                id("storm_cell"),
                id("rime_gale"))
                .priority(95)
                .probability(0.25f)
                .delayTicks(8)
                .allowRepeat(false)
                .build());

        // Radiant Gale (light+wind) arcs into Aurora, which re-seeds/refreshes Light cleanly.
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
