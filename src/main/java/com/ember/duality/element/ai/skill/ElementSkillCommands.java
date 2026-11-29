package com.ember.duality.element.ai.skill;

import com.ember.duality.Duality;
import com.ember.duality.element.ai.skill.loader.SkillAiLoader;
import com.ember.duality.element.ai.skill.loader.SkillAiProfile;
import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillContext;
import com.ember.duality.element.skill.ElementSkillExecutor;
import com.ember.duality.element.skill.ElementSkillRegistry;
import com.ember.duality.element.skill.controller.PlayerSkillController;
import com.ember.duality.element.skill.controller.PlayerSkillState;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * Brigadier command handler registering `/duality skill`, `/duality mana`, and `/duality energy` test & debug commands.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class ElementSkillCommands {

    private ElementSkillCommands() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();

        var skillRoot = Commands.literal("skill")
                .requires(src -> src.hasPermission(2));

        // /duality skill ai [target]
        var aiCmd = Commands.literal("ai")
                .executes(ctx -> showAi(ctx.getSource(), ctx.getSource().getEntity()))
                .then(Commands.argument("target", EntityArgument.entity())
                        .executes(ctx -> showAi(ctx.getSource(), EntityArgument.getEntity(ctx, "target"))));

        // /duality skill score [target]
        var scoreCmd = Commands.literal("score")
                .executes(ctx -> showScore(ctx.getSource(), ctx.getSource().getEntity()))
                .then(Commands.argument("target", EntityArgument.entity())
                        .executes(ctx -> showScore(ctx.getSource(), EntityArgument.getEntity(ctx, "target"))));

        // /duality skill memory [target]
        var memoryCmd = Commands.literal("memory")
                .executes(ctx -> showMemory(ctx.getSource(), ctx.getSource().getEntity()))
                .then(Commands.argument("target", EntityArgument.entity())
                        .executes(ctx -> showMemory(ctx.getSource(), EntityArgument.getEntity(ctx, "target"))));

        // /duality skill test <skillId>
        var testCmd = Commands.literal("test")
                .then(Commands.argument("skill", ResourceLocationArgument.id())
                        .executes(ctx -> testSkill(ctx.getSource(), ResourceLocationArgument.getId(ctx, "skill"))));

        // /duality skill cast <slotIndex>
        var castCmd = Commands.literal("cast")
                .then(Commands.argument("slot", IntegerArgumentType.integer(0, 4))
                        .executes(ctx -> castSlot(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "slot"))));

        // /duality skill force <skillId> [target]
        var forceCmd = Commands.literal("force")
                .then(Commands.argument("skill", ResourceLocationArgument.id())
                        .executes(ctx -> forceSkill(ctx.getSource(), ctx.getSource().getEntity(), ResourceLocationArgument.getId(ctx, "skill")))
                        .then(Commands.argument("target", EntityArgument.entity())
                                .executes(ctx -> forceSkill(ctx.getSource(), EntityArgument.getEntity(ctx, "target"), ResourceLocationArgument.getId(ctx, "skill")))));

        // /duality skill debug
        var debugCmd = Commands.literal("debug")
                .executes(ctx -> showDebug(ctx.getSource()));

        skillRoot.then(aiCmd).then(scoreCmd).then(memoryCmd).then(testCmd).then(castCmd).then(forceCmd).then(debugCmd);

        // /duality mana
        var manaRoot = Commands.literal("mana")
                .requires(src -> src.hasPermission(2));
        manaRoot.then(Commands.literal("set")
                .then(Commands.argument("amount", DoubleArgumentType.doubleArg(0, 1000))
                        .executes(ctx -> setMana(ctx.getSource(), DoubleArgumentType.getDouble(ctx, "amount")))));

        // /duality energy
        var energyRoot = Commands.literal("energy")
                .requires(src -> src.hasPermission(2));
        energyRoot.then(Commands.literal("set")
                .then(Commands.argument("amount", DoubleArgumentType.doubleArg(0, 100))
                        .executes(ctx -> setEnergy(ctx.getSource(), DoubleArgumentType.getDouble(ctx, "amount")))));

        // Sprint 36: the root carries a permission gate matching its siblings in DebugCommands and
        // ElementCommands. Brigadier merges same-named roots by keeping the first-registered node's
        // requirement, so an ungated root here could become the surviving one and drop the gate for
        // every /duality subtree that relied on it. The three subtrees below are gated individually
        // too, which is what makes the merge order irrelevant.
        var dualityCmd = Commands.literal("duality")
                .requires(src -> src.hasPermission(2))
                .then(skillRoot).then(manaRoot).then(energyRoot);
        dispatcher.register(dualityCmd);
    }

    private static int testSkill(CommandSourceStack src, ResourceLocation skillId) {
        if (!(src.getEntity() instanceof ServerPlayer player)) {
            src.sendFailure(Component.literal("Command must be run by a player."));
            return 0;
        }
        ElementSkillContext context = ElementSkillContext.of(player, null);
        var result = ElementSkillExecutor.executeSkill(skillId, context);
        src.sendSuccess(() -> Component.literal("Executed skill test for " + skillId + ": " + (result.success() ? "SUCCESS" : "FAILED (" + result.failureReason() + ")")).withStyle(result.success() ? ChatFormatting.GREEN : ChatFormatting.RED), true);
        return 1;
    }

    private static int castSlot(CommandSourceStack src, int slot) {
        if (!(src.getEntity() instanceof ServerPlayer player)) {
            src.sendFailure(Component.literal("Command must be run by a player."));
            return 0;
        }
        PlayerSkillController.handleCastInput(player, slot, false, 0);
        src.sendSuccess(() -> Component.literal("Triggered cast input for slot " + slot).withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setMana(CommandSourceStack src, double amount) {
        if (!(src.getEntity() instanceof ServerPlayer player)) return 0;
        PlayerSkillState state = PlayerSkillController.getState(player);
        state.setCurrentMana(amount);
        PlayerSkillController.syncToClient(player);
        src.sendSuccess(() -> Component.literal("Set Mana to " + amount).withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setEnergy(CommandSourceStack src, double amount) {
        if (!(src.getEntity() instanceof ServerPlayer player)) return 0;
        PlayerSkillState state = PlayerSkillController.getState(player);
        state.setUltimateEnergy(amount);
        PlayerSkillController.syncToClient(player);
        src.sendSuccess(() -> Component.literal("Set Ultimate Energy to " + amount).withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int showAi(CommandSourceStack src, Entity targetEntity) {
        if (!(targetEntity instanceof LivingEntity living)) {
            src.sendFailure(Component.literal("Target must be a living entity."));
            return 0;
        }
        ElementSkillDecision decision = ElementSkillBrain.getCurrentDecision(living.getUUID());
        if (decision == null) {
            src.sendSuccess(() -> Component.literal("No active Skill AI decision for " + living.getName().getString()).withStyle(ChatFormatting.YELLOW), false);
            return 1;
        }
        src.sendSuccess(() -> Component.literal("=== Skill AI Decision for " + living.getName().getString() + " ===").withStyle(ChatFormatting.GOLD), false);
        src.sendSuccess(() -> Component.literal("Chosen Skill: " + decision.skill().getId()).withStyle(ChatFormatting.GREEN), false);
        src.sendSuccess(() -> Component.literal("Score: " + String.format("%.2f", decision.score())).withStyle(ChatFormatting.AQUA), false);
        return 1;
    }

    private static int showScore(CommandSourceStack src, Entity targetEntity) {
        if (!(targetEntity instanceof LivingEntity living)) return 0;
        ElementSkillContext context = ElementSkillContext.of(living, null);
        List<ElementSkillScore> scores = ElementSkillEvaluator.evaluateAll(living, context, SkillAiProfile.DEFAULT);

        src.sendSuccess(() -> Component.literal("=== Skill AI Evaluation Scores ===").withStyle(ChatFormatting.GOLD), false);
        for (ElementSkillScore s : scores) {
            src.sendSuccess(() -> Component.literal("- " + s.skill().getId() + " => Score: " + String.format("%.2f", s.totalScore())).withStyle(ChatFormatting.WHITE), false);
        }
        return 1;
    }

    private static int showMemory(CommandSourceStack src, Entity targetEntity) {
        if (!(targetEntity instanceof LivingEntity living)) return 0;
        src.sendSuccess(() -> Component.literal("=== Skill AI Memory for " + living.getName().getString() + " ===").withStyle(ChatFormatting.GOLD), false);
        for (ElementSkill s : ElementSkillRegistry.getAll()) {
            ElementSkillMemory.MemoryEntry mem = ElementSkillMemory.getMemory(living.getUUID(), s.getId());
            if (mem.successfulCasts() > 0 || mem.failedCasts() > 0) {
                src.sendSuccess(() -> Component.literal("- " + s.getId() + ": Win=" + mem.successfulCasts() + " Fail=" + mem.failedCasts()).withStyle(ChatFormatting.GRAY), false);
            }
        }
        return 1;
    }

    private static int forceSkill(CommandSourceStack src, Entity targetEntity, ResourceLocation skillId) {
        if (!(targetEntity instanceof LivingEntity living)) return 0;
        ElementSkill skill = ElementSkillRegistry.lookup(skillId);
        if (skill == null) return 0;
        ElementSkillDecision decision = new ElementSkillDecision(skill, null, 100.0, "Forced", List.of(), living.level().getGameTime());
        ElementSkillBrain.forceSkill(living.getUUID(), decision);
        src.sendSuccess(() -> Component.literal("Forced Skill AI decision to " + skillId).withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int showDebug(CommandSourceStack src) {
        src.sendSuccess(() -> Component.literal("Skill Framework: ACTIVE. Vision Bindings: " + com.ember.duality.element.vision.VisionBindingRegistry.getAll().size()).withStyle(ChatFormatting.GREEN), false);
        return 1;
    }
}
