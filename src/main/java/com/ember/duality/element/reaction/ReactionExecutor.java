package com.ember.duality.element.reaction;

/**
 * Interface defining the execution logic for an elemental reaction.
 */
public interface ReactionExecutor {

    /**
     * Executes custom reaction logic for a matched pair of elemental afflictions.
     *
     * @param context Immutable reaction context.
     * @return Execution result indicating triggering, consumption, or cancellation flags.
     */
    ReactionResult execute(ReactionContext context);

    /**
     * Called immediately after {@link #execute(ReactionContext)} returns a triggered result.
     */
    default void onTriggered(ReactionContext context, ReactionResult result) {}

    /**
     * Called after elemental affliction removals and event dispatch complete.
     */
    default void onFinished(ReactionContext context, ReactionResult result) {}

    /**
     * Default No-Op executor returning {@link ReactionResult#CONSUMED}.
     */
    ReactionExecutor DEFAULT = context -> ReactionResult.CONSUMED;
}
