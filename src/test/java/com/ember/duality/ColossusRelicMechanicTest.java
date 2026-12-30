package com.ember.duality;

import com.ember.duality.artifact.RelicProfile;
import com.ember.duality.artifact.RelicRegistry;
import com.ember.duality.equipment.EquipmentProfile;
import com.ember.duality.equipment.EquipmentProfileLookup;
import com.ember.duality.equipment.effect.EffectParams;
import com.ember.duality.equipment.effect.EffectStackStore;
import com.ember.duality.equipment.effect.EquipmentEffect;
import com.ember.duality.equipment.effect.builtin.StackingProcEffectType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

public class ColossusRelicMechanicTest {

    private final UUID wearerId = UUID.randomUUID();
    private final UUID target1Id = UUID.randomUUID();
    private final UUID target2Id = UUID.randomUUID();
    private final ResourceLocation colossusId = new ResourceLocation("duality", "colossus");

    @BeforeEach
    public void setup() {
        com.ember.duality.artifact.effect.ArtifactEffectRegistry.onCommonSetup(null);
        EffectStackStore.clear(wearerId);
    }

    @Test
    public void testColossusRelicRegistrationAndProfile() {
        EquipmentProfile profile = EquipmentProfileLookup.find(colossusId);
        assertNotNull(profile, "Colossus profile must be registered in RelicRegistry");
        assertEquals("Colossus", profile.getDisplayName());
        assertEquals("MYTHIC", profile.getRarity());

        List<EquipmentEffect> effects = profile.getEquipmentEffects();
        assertFalse(effects.isEmpty(), "Colossus must declare equipment effects");

        EquipmentEffect proc = effects.stream()
                .filter(e -> StackingProcEffectType.ID.equals(e.typeId()))
                .findFirst().orElseThrow(() -> new AssertionError("Colossus must declare stacking_proc"));
        assertEquals(6, proc.params().getInt("max", 0));
        assertEquals(120, proc.params().getInt("window", 0));
        assertEquals(0.12, proc.params().getDouble("health_scale", 0.0), 0.001);
        assertEquals(12.0, proc.params().getDouble("damage", 0.0), 0.001);
        assertTrue(proc.params().getBoolean("bind_target", false));
        assertEquals(120, proc.cooldownTicks());
    }

    @Test
    public void testStackAccumulationAndThreshold() {
        String key = "colossus_resonance";
        String qualified = EffectStackStore.qualify(colossusId, key);
        long gameTime = 1000L;
        int window = 120;

        // 1 to 9 hits accumulate
        for (int i = 1; i <= 9; i++) {
            int stacks = EffectStackStore.add(wearerId, qualified, target1Id, gameTime + i * 10, window);
            assertEquals(i, stacks, "Stack count should match hit index");
        }

        // 10th hit reaches threshold
        int stacks10 = EffectStackStore.add(wearerId, qualified, target1Id, gameTime + 100, window);
        assertEquals(10, stacks10, "10th hit reaches threshold");

        // Consume / reset on proc
        EffectStackStore.consume(wearerId, qualified, gameTime + 100);

        // Next hit starts from 1 again
        int nextHit = EffectStackStore.add(wearerId, qualified, target1Id, gameTime + 110, window);
        assertEquals(1, nextHit, "Stacks reset after detonation");
    }

    @Test
    public void testTargetSwitchingResetsStacks() {
        String key = "colossus_resonance";
        String qualified = EffectStackStore.qualify(colossusId, key);
        long gameTime = 1000L;
        int window = 120;

        // Hit target 1 for 4 stacks
        for (int i = 1; i <= 4; i++) {
            EffectStackStore.add(wearerId, qualified, target1Id, gameTime + i * 10, window);
        }

        // Switch to target 2 -> stacks reset to 1 on new target
        int switchedStacks = EffectStackStore.add(wearerId, qualified, target2Id, gameTime + 50, window);
        assertEquals(1, switchedStacks, "Switching target must reset accumulated stacks");
    }

    @Test
    public void testDecayWindowResetsStacks() {
        String key = "colossus_resonance";
        String qualified = EffectStackStore.qualify(colossusId, key);
        long gameTime = 1000L;
        int window = 120;

        // Hit 3 times
        for (int i = 1; i <= 3; i++) {
            EffectStackStore.add(wearerId, qualified, target1Id, gameTime + i * 10, window);
        }

        // Wait 130 ticks (> 120 window)
        int decayedStacks = EffectStackStore.add(wearerId, qualified, target1Id, gameTime + 200, window);
        assertEquals(1, decayedStacks, "Exceeding window must decay stacks");
    }

    @Test
    public void testColossusDescriptionFormatting() {
        EquipmentProfile profile = EquipmentProfileLookup.find(colossusId);
        assertNotNull(profile);

        EquipmentEffect proc = profile.getEquipmentEffects().stream()
                .filter(e -> StackingProcEffectType.ID.equals(e.typeId()))
                .findFirst().orElseThrow(() -> new AssertionError("Colossus must declare stacking_proc"));
        List<Component> desc = StackingProcEffectType.INSTANCE.describe(proc);
        assertFalse(desc.isEmpty());

        String fullText = desc.stream().map(Component::getString).reduce("", (a, b) -> a + " " + b);
        assertTrue(fullText.contains("6th"), "Must mention 6th hit threshold");
        assertTrue(fullText.contains("max health"), "Must mention max health scaling");
        assertTrue(fullText.contains("blocks"), "Must mention burst radius");
    }
}
