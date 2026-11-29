package com.ember.duality.wardendragon;

import com.ember.duality.Duality;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;

import java.util.concurrent.CompletableFuture;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Development-gated command access to animation-only Warden Dragon previews. */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class WardenDragonDevelopmentCommands {
    private WardenDragonDevelopmentCommands() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        register(event.getDispatcher(), WardenDragonAnimationPreview.enabled());
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher,
            boolean enabled) {
        if (!enabled) {
            return;
        }
        dispatcher.register(Commands.literal("duality")
                .then(Commands.literal("warden_dragon")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("animation")
                                .then(Commands.literal("play")
                                        .then(Commands.argument("target",
                                                        EntityArgument.entity())
                                                .then(Commands.argument("clip",
                                                                StringArgumentType.word())
                                                        .suggests(WardenDragonDevelopmentCommands::suggestClips)
                                                        .executes(WardenDragonDevelopmentCommands::play))))
                                .then(Commands.literal("clear")
                                        .then(Commands.argument("target",
                                                        EntityArgument.entity())
                                                .executes(WardenDragonDevelopmentCommands::clear))))));
    }

    private static int play(CommandContext<CommandSourceStack> context)
            throws CommandSyntaxException {
        String name = StringArgumentType.getString(context, "clip");
        WardenDragonAnimationPreview.Clip clip =
                WardenDragonAnimationPreview.clip(name);
        if (clip == null) {
            context.getSource().sendFailure(Component.literal(
                    "Unknown Warden Dragon animation clip '" + name + "'"));
            return 0;
        }
        WardenDragonEntity dragon = dragon(context);
        dragon.playDevelopmentAnimation(clip);
        context.getSource().sendSuccess(() -> Component.literal(
                "Previewing " + clip.name() + " ("
                        + (clip.loop() ? "loop" : "one-shot")
                        + ") on Warden Dragon " + dragon.getId()), true);
        return 1;
    }

    private static int clear(CommandContext<CommandSourceStack> context)
            throws CommandSyntaxException {
        WardenDragonEntity dragon = dragon(context);
        dragon.clearDevelopmentAnimation();
        context.getSource().sendSuccess(() -> Component.literal(
                "Cleared animation preview on Warden Dragon "
                        + dragon.getId()), true);
        return 1;
    }

    private static WardenDragonEntity dragon(
            CommandContext<CommandSourceStack> context)
            throws CommandSyntaxException {
        Entity entity = EntityArgument.getEntity(context, "target");
        if (entity instanceof WardenDragonEntity dragon) {
            return dragon;
        }
        context.getSource().sendFailure(Component.literal(
                "Target is not a Warden Dragon"));
        throw CommandSyntaxException.BUILT_IN_EXCEPTIONS
                .dispatcherUnknownArgument().create();
    }

    private static CompletableFuture<Suggestions> suggestClips(
            CommandContext<CommandSourceStack> context,
            SuggestionsBuilder builder) {
        for (WardenDragonAnimationPreview.Clip clip
                : WardenDragonAnimationPreview.clips()) {
            builder.suggest(clip.name());
        }
        return builder.buildFuture();
    }
}
