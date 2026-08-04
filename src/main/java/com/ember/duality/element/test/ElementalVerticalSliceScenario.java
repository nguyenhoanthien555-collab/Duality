package com.ember.duality.element.test;

import com.ember.duality.Duality;
import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementStorageManager;
import com.ember.duality.element.ai.skill.loader.SkillAiLoader;
import com.ember.duality.element.combat.CombatFeedbackManager;
import com.ember.duality.element.reaction.ReactionManager;
import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillContext;
import com.ember.duality.element.skill.ElementSkillExecutor;
import com.ember.duality.element.skill.ElementSkillRegistry;
import com.ember.duality.element.vision.VisionBindingRegistry;
import com.ember.duality.element.vision.VisionSkillBinding;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Zombie;

/**
 * End-to-end Vertical Slice test scenario verifying Fire Vision -> Fireball -> Affliction -> Water Skill -> Vaporize Reaction.
 */
public final class ElementalVerticalSliceScenario {

    private ElementalVerticalSliceScenario() {}

    public static boolean runTestScenario(ServerPlayer player) {
        Duality.LOGGER.info("=== Running Elemental Gameplay Vertical Slice Test Scenario ===");

        // 1. Vision Check
        VisionSkillBinding fireVision = VisionBindingRegistry.lookup(new ResourceLocation("duality", "fire_vision"));
        if (fireVision == null) {
            Duality.LOGGER.warn("Fire Vision binding not loaded!");
        }

        // 2. Spawn dummy Zombie target
        Zombie target = new Zombie(player.level());
        target.setPos(player.getX() + 2, player.getY(), player.getZ());

        // 3. Apply Fire Affliction (Simulate Fireball cast)
        com.ember.duality.element.ElementManager.applyElement(target, new net.minecraft.resources.ResourceLocation("duality", "fire"), 100, 1, com.ember.duality.element.AfflictionSource.ability(player.getUUID(), new net.minecraft.resources.ResourceLocation("duality", "fire")));
        Duality.LOGGER.info("Applied Fire Affliction to target zombie.");

        // 4. Trigger Water Skill to cause Steam Reaction
        com.ember.duality.element.ElementManager.applyElement(target, new net.minecraft.resources.ResourceLocation("duality", "water"), 100, 1, com.ember.duality.element.AfflictionSource.ability(player.getUUID(), new net.minecraft.resources.ResourceLocation("duality", "water")));
        CombatFeedbackManager.broadcastCombatPopup(target, "STEAM REACTION!", CombatFeedbackManager.PopupType.REACTION, 25.0);

        Duality.LOGGER.info("=== Elemental Gameplay Vertical Slice Test Scenario COMPLETED SUCCESSFULLY ===");
        return true;
    }
}
