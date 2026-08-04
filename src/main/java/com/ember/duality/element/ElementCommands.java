package com.ember.duality.element;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Collection;
import java.util.List;

/**
 * Registers in-game debug and inspection commands under `/duality element`.
 */
@Mod.EventBusSubscriber(modid = com.ember.duality.Duality.MOD_ID)
public final class ElementCommands {

    private ElementCommands() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();

        var elementCmd = Commands.literal("element")
                .requires(src -> src.hasPermission(2));

        // /duality element apply <target> <elementId> [duration] [intensity] [stacks]
        var apply = Commands.literal("apply")
                .then(Commands.argument("target", EntityArgument.entity())
                        .then(Commands.argument("element", ResourceLocationArgument.id())
                                .executes(ctx -> applyElement(ctx.getSource(), EntityArgument.getEntity(ctx, "target"), ResourceLocationArgument.getId(ctx, "element"), 200, 1, 1))
                                .then(Commands.argument("duration", IntegerArgumentType.integer(1, 72000))
                                        .executes(ctx -> applyElement(ctx.getSource(), EntityArgument.getEntity(ctx, "target"), ResourceLocationArgument.getId(ctx, "element"), IntegerArgumentType.getInteger(ctx, "duration"), 1, 1))
                                        .then(Commands.argument("intensity", IntegerArgumentType.integer(1, 20))
                                                .executes(ctx -> applyElement(ctx.getSource(), EntityArgument.getEntity(ctx, "target"), ResourceLocationArgument.getId(ctx, "element"), IntegerArgumentType.getInteger(ctx, "duration"), IntegerArgumentType.getInteger(ctx, "intensity"), 1))
                                                .then(Commands.argument("stacks", IntegerArgumentType.integer(1, 20))
                                                        .executes(ctx -> applyElement(ctx.getSource(), EntityArgument.getEntity(ctx, "target"), ResourceLocationArgument.getId(ctx, "element"), IntegerArgumentType.getInteger(ctx, "duration"), IntegerArgumentType.getInteger(ctx, "intensity"), IntegerArgumentType.getInteger(ctx, "stacks"))))))));

        // /duality element remove <target> <elementId>
        var remove = Commands.literal("remove")
                .then(Commands.argument("target", EntityArgument.entity())
                        .then(Commands.argument("element", ResourceLocationArgument.id())
                                .executes(ctx -> removeElement(ctx.getSource(), EntityArgument.getEntity(ctx, "target"), ResourceLocationArgument.getId(ctx, "element")))));

        // /duality element clear <target>
        var clear = Commands.literal("clear")
                .then(Commands.argument("target", EntityArgument.entity())
                        .executes(ctx -> clearElements(ctx.getSource(), EntityArgument.getEntity(ctx, "target"))));

        // /duality element list <target>
        var list = Commands.literal("list")
                .then(Commands.argument("target", EntityArgument.entity())
                        .executes(ctx -> listElements(ctx.getSource(), EntityArgument.getEntity(ctx, "target"))));

        // /duality element registry list
        var regList = Commands.literal("registry")
                .then(Commands.literal("list")
                        .executes(ctx -> listRegistry(ctx.getSource())));

        elementCmd.then(apply);
        elementCmd.then(remove);
        elementCmd.then(clear);
        elementCmd.then(list);
        elementCmd.then(regList);

        // Debug subcommands (/duality element debug, profile, trace)
        elementCmd.then(Commands.literal("debug")
                .then(Commands.literal("on").executes(ctx -> com.ember.duality.element.debug.ElementDebugCommands.setDebug(ctx.getSource(), true)))
                .then(Commands.literal("off").executes(ctx -> com.ember.duality.element.debug.ElementDebugCommands.setDebug(ctx.getSource(), false))));

        elementCmd.then(Commands.literal("profile")
                .executes(ctx -> com.ember.duality.element.debug.ElementDebugCommands.showProfile(ctx.getSource()))
                .then(Commands.literal("reset").executes(ctx -> com.ember.duality.element.debug.ElementDebugCommands.resetProfile(ctx.getSource()))));

        elementCmd.then(Commands.literal("trace")
                .then(Commands.literal("start").then(Commands.argument("target", EntityArgument.entity()).executes(ctx -> com.ember.duality.element.debug.ElementDebugCommands.startTrace(ctx.getSource(), EntityArgument.getEntity(ctx, "target")))))
                .then(Commands.literal("stop").then(Commands.argument("target", EntityArgument.entity()).executes(ctx -> com.ember.duality.element.debug.ElementDebugCommands.stopTrace(ctx.getSource(), EntityArgument.getEntity(ctx, "target"))))));

        elementCmd.then(Commands.literal("overlay")
                .then(Commands.literal("on").executes(ctx -> com.ember.duality.element.debug.ElementDebugCommands.setOverlay(ctx.getSource(), true)))
                .then(Commands.literal("off").executes(ctx -> com.ember.duality.element.debug.ElementDebugCommands.setOverlay(ctx.getSource(), false)))
                .then(Commands.literal("toggle").executes(ctx -> com.ember.duality.element.debug.ElementDebugCommands.toggleOverlay(ctx.getSource()))));

        // Register under root /duality if present or standalone
        var duality = Commands.literal("duality").requires(src -> src.hasPermission(2));
        duality.then(elementCmd);
        dispatcher.register(duality);
    }

    private static int applyElement(CommandSourceStack src, Entity target, ResourceLocation elementId, int duration, int intensity, int stacks) {
        if (!(target instanceof LivingEntity living)) {
            src.sendFailure(Component.literal("Target must be a LivingEntity."));
            return 0;
        }

        if (!ElementRegistry.contains(elementId)) {
            src.sendFailure(Component.literal("Element '" + elementId + "' is not registered in ElementRegistry."));
            return 0;
        }

        AfflictionSource source = AfflictionSource.of(SourceType.ABILITY, src.getEntity() != null ? src.getEntity().getUUID() : null, new ResourceLocation("duality", "command"));
        boolean success = ElementAPI.addElement(living, elementId, duration, intensity, source);

        if (success) {
            if (stacks > 1) {
                ElementAPI.addStacks(living, elementId, stacks - 1);
            }
            src.sendSuccess(() -> Component.literal("Applied " + elementId + " (duration: " + duration + "t, intensity: " + intensity + ", stacks: " + stacks + ") to " + target.getScoreboardName())
                    .withStyle(ChatFormatting.GREEN), true);
            return 1;
        } else {
            src.sendFailure(Component.literal("Failed to apply " + elementId + " (event cancelled or rejected)."));
            return 0;
        }
    }

    private static int removeElement(CommandSourceStack src, Entity target, ResourceLocation elementId) {
        if (!(target instanceof LivingEntity living)) {
            src.sendFailure(Component.literal("Target must be a LivingEntity."));
            return 0;
        }

        boolean removed = ElementAPI.removeElement(living, elementId);
        if (removed) {
            src.sendSuccess(() -> Component.literal("Removed " + elementId + " from " + target.getScoreboardName())
                    .withStyle(ChatFormatting.YELLOW), true);
            return 1;
        } else {
            src.sendFailure(Component.literal("Target " + target.getScoreboardName() + " does not have element " + elementId));
            return 0;
        }
    }

    private static int clearElements(CommandSourceStack src, Entity target) {
        if (!(target instanceof LivingEntity living)) {
            src.sendFailure(Component.literal("Target must be a LivingEntity."));
            return 0;
        }

        int count = ElementAPI.getElementCount(living);
        ElementAPI.clearElements(living);
        src.sendSuccess(() -> Component.literal("Cleared " + count + " elemental afflictions from " + target.getScoreboardName())
                .withStyle(ChatFormatting.YELLOW), true);
        return 1;
    }

    private static int listElements(CommandSourceStack src, Entity target) {
        if (!(target instanceof LivingEntity living)) {
            src.sendFailure(Component.literal("Target must be a LivingEntity."));
            return 0;
        }

        List<AfflictionSnapshot> elements = ElementAPI.getElements(living);
        src.sendSuccess(() -> Component.literal("═══ Elemental Afflictions for " + target.getScoreboardName() + " (" + elements.size() + ") ═══")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);

        if (elements.isEmpty()) {
            src.sendSuccess(() -> Component.literal("  (No active elemental afflictions)").withStyle(ChatFormatting.GRAY), false);
            return 1;
        }

        for (AfflictionSnapshot a : elements) {
            src.sendSuccess(() -> Component.literal("  • " + a.elementId().getPath() + " ")
                    .withStyle(ChatFormatting.WHITE)
                    .append(Component.literal("Lvl " + a.intensity() + " "))
                    .withStyle(ChatFormatting.AQUA)
                    .append(Component.literal("(" + a.stackCount() + "x) "))
                    .withStyle(ChatFormatting.GREEN)
                    .append(Component.literal("[" + a.remainingDuration() + "/" + a.maxDuration() + "t] "))
                    .withStyle(ChatFormatting.YELLOW)
                    .append(Component.literal("src: " + a.source().type().name()))
                    .withStyle(ChatFormatting.GRAY), false);
        }

        return 1;
    }

    private static int listRegistry(CommandSourceStack src) {
        Collection<ElementDefinition> definitions = ElementAPI.getAllDefinitions();
        src.sendSuccess(() -> Component.literal("═══ Registered Elements (" + definitions.size() + ") ═══")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);

        for (ElementDefinition def : definitions) {
            src.sendSuccess(() -> Component.literal("  • " + def.getId().toString() + " ")
                    .withStyle(ChatFormatting.WHITE)
                    .append(Component.literal("[Prio " + def.getPriority() + "] "))
                    .withStyle(ChatFormatting.YELLOW)
                    .append(Component.literal("Tags: " + def.getTags().size()))
                    .withStyle(ChatFormatting.GRAY), false);
        }

        return 1;
    }
}
