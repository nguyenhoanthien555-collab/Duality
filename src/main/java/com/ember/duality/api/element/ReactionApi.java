package com.ember.duality.api.element;

import com.ember.duality.api.element.event.ReactionApiEvent;
import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionDefinition;
import com.ember.duality.element.reaction.ReactionRegistry;
import com.ember.duality.element.reaction.ReactionResult;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.MinecraftForge;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Collection;
import java.util.List;

/**
 * Public static facade API for searching and triggering elemental reactions.
 */
public final class ReactionApi {

    private ReactionApi() {}

    @Nullable
    public static ReactionDefinition findReaction(@Nonnull ResourceLocation reactionId) {
        if (reactionId == null) return null;
        return ReactionRegistry.get(reactionId);
    }

    @Nonnull
    public static List<ReactionDefinition> findMatchingReactions(@Nonnull ResourceLocation primaryElement, @Nonnull ResourceLocation secondaryElement) {
        if (primaryElement == null || secondaryElement == null) return List.of();
        return ReactionRegistry.lookup(primaryElement, secondaryElement);
    }

    @Nonnull
    public static Collection<ReactionDefinition> getRegisteredReactions() {
        return ReactionRegistry.getAll();
    }

    public static boolean triggerReaction(@Nonnull LivingEntity target, @Nonnull ReactionDefinition reaction, @Nonnull ReactionContext context) {
        if (target == null || reaction == null || context == null || target.level().isClientSide()) {
            return false;
        }

        ReactionResult result = reaction.getExecutor().execute(context);
        if (result.triggered()) {
            MinecraftForge.EVENT_BUS.post(new ReactionApiEvent(target, reaction, result));
            return true;
        }
        return false;
    }
}
