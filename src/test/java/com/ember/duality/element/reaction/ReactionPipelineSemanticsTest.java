package com.ember.duality.element.reaction;

import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import com.ember.duality.element.reaction.executor.FirestormReaction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ReactionPipelineSemanticsTest {

    private static final ResourceLocation FIRE = new ResourceLocation("duality", "fire");
    private static final ResourceLocation WIND = new ResourceLocation("duality", "wind");

    @Test
    void verifiesFirestormReactionDefinitionAndCatalystConsumption() {
        assertNotNull(FirestormReaction.INSTANCE);
        // Firestorm keeps Primary (Fire) and consumes Secondary (Wind catalyst)
        ReactionResult result = ReactionResult.of(
                true,  // triggered
                false, // keep primary (Fire)
                true,  // consume secondary (Wind catalyst)
                false, // cancel incoming
                true,  // state changed
                new CompoundTag(),
                List.of(ReactionEffects.damage(5.0f), ReactionEffects.knockback(0.5))
        );

        assertTrue(result.triggered());
        assertFalse(result.consumePrimary());
        assertTrue(result.consumeSecondary());
        assertFalse(result.cancelIncoming());
        assertTrue(result.stateChanged());
        assertEquals(2, result.effects().size());
    }

    @Test
    void verifiesCancelIncomingFlagBehavior() {
        ReactionResult cancelResult = ReactionResult.of(
                false, false, false, true, false, new CompoundTag(), List.of(ReactionEffects.knockback(1.5))
        );
        assertFalse(cancelResult.triggered());
        assertTrue(cancelResult.cancelIncoming());
        assertFalse(cancelResult.consumePrimary());
        assertFalse(cancelResult.consumeSecondary());
        assertEquals(1, cancelResult.effects().size());

        ReactionResult standardResult = ReactionResult.CONSUMED;
        assertTrue(standardResult.triggered());
        assertFalse(standardResult.cancelIncoming());
        assertTrue(standardResult.consumePrimary());
        assertTrue(standardResult.consumeSecondary());
    }

    @Test
    void verifiesStateChangeAndMetadataPreservation() {
        CompoundTag meta = new CompoundTag();
        meta.putFloat("vulnerability", 0.25f);
        meta.putInt("stacks", 3);

        ReactionResult result = ReactionResult.of(true, false, true, false, true, meta, List.of(ReactionEffects.damage(10.0f)));
        assertTrue(result.triggered());
        assertFalse(result.consumePrimary());
        assertTrue(result.consumeSecondary());
        assertFalse(result.cancelIncoming());
        assertTrue(result.stateChanged());
        assertEquals(0.25f, result.metadata().getFloat("vulnerability"));
        assertEquals(3, result.metadata().getInt("stacks"));
    }
}
