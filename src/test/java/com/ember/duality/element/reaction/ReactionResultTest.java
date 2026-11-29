package com.ember.duality.element.reaction;

import com.ember.duality.element.reaction.effect.ReactionEffects;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReactionResultTest {

    @Test
    void representsConsumptionStateChangeAndNonDamageEffectsTogether() {
        CompoundTag metadata = new CompoundTag();
        metadata.putBoolean("frozen", true);

        ReactionResult result = ReactionResult.of(true, true, false, false, true, metadata,
                List.of(ReactionEffects.freeze(40), ReactionEffects.slow(40, -0.30)));

        assertTrue(result.triggered());
        assertTrue(result.consumePrimary());
        assertFalse(result.consumeSecondary());
        assertTrue(result.stateChanged());
        assertTrue(result.metadata().getBoolean("frozen"));
        assertEquals(2, result.effects().size());
    }
}
