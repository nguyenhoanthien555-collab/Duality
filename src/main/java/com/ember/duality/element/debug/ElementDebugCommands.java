package com.ember.duality.element.debug;

import com.mojang.brigadier.builder.ArgumentBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;

import java.util.Map;

/**
 * Brigadier command registrar for element debugging, performance profiling, and execution tracing under `/duality element`.
 */
public final class ElementDebugCommands {

    private ElementDebugCommands() {}

    public static ArgumentBuilder<CommandSourceStack, ?> registerCommands() {
        var debugCmd = Commands.literal("debug");

        // /duality element debug on|off
        debugCmd.then(Commands.literal("on")
                .executes(ctx -> setDebug(ctx.getSource(), true)));
        debugCmd.then(Commands.literal("off")
                .executes(ctx -> setDebug(ctx.getSource(), false)));

        // /duality element profile [reset]
        var profileCmd = Commands.literal("profile")
                .executes(ctx -> showProfile(ctx.getSource()));
        profileCmd.then(Commands.literal("reset")
                .executes(ctx -> resetProfile(ctx.getSource())));

        // /duality element trace start|stop <target>
        var traceCmd = Commands.literal("trace");
        traceCmd.then(Commands.literal("start")
                .then(Commands.argument("target", EntityArgument.entity())
                        .executes(ctx -> startTrace(ctx.getSource(), EntityArgument.getEntity(ctx, "target")))));
        traceCmd.then(Commands.literal("stop")
                .then(Commands.argument("target", EntityArgument.entity())
                        .executes(ctx -> stopTrace(ctx.getSource(), EntityArgument.getEntity(ctx, "target")))));

        var root = Commands.literal("debug_root");
        // We will integrate these nodes into ElementCommands.java
        return debugCmd;
    }

    public static int setDebug(CommandSourceStack src, boolean enabled) {
        ElementDebugManager.setDebugModeEnabled(enabled);
        src.sendSuccess(() -> Component.literal("Elemental System Debug Mode set to: ")
                .append(Component.literal(enabled ? "ON" : "OFF").withStyle(enabled ? ChatFormatting.GREEN : ChatFormatting.RED)), true);
        return 1;
    }

    public static int showProfile(CommandSourceStack src) {
        src.sendSuccess(() -> Component.literal("=== Element Performance Profiling Summary ===").withStyle(ChatFormatting.GOLD), false);
        Map<ElementProfiler.Operation, ElementStatistics> stats = ElementProfiler.getSnapshots();

        if (stats.isEmpty()) {
            src.sendSuccess(() -> Component.literal("No profiling data recorded.").withStyle(ChatFormatting.GRAY), false);
            return 1;
        }

        stats.forEach((op, stat) -> {
            String msg = String.format("%s: Count=%d, Avg=%.3fms, Max=%.3fms, RollAvg=%.3fms",
                    op.getDisplayName(),
                    stat.totalExecutions(),
                    stat.getAverageTimeMillis(),
                    stat.getMaxTimeMillis(),
                    stat.rollingAverageNanos() / 1_000_000.0);
            src.sendSuccess(() -> Component.literal(" - ").withStyle(ChatFormatting.YELLOW).append(Component.literal(msg)), false);
        });
        return 1;
    }

    public static int resetProfile(CommandSourceStack src) {
        ElementProfiler.resetAll();
        src.sendSuccess(() -> Component.literal("Elemental profiler metrics reset.").withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    public static int startTrace(CommandSourceStack src, Entity target) {
        ElementDebugManager.startTracing(target.getUUID());
        src.sendSuccess(() -> Component.literal("Started elemental execution tracing for entity ")
                .append(target.getDisplayName()).withStyle(ChatFormatting.AQUA), true);
        return 1;
    }

    public static int stopTrace(CommandSourceStack src, Entity target) {
        ElementDebugManager.stopTracing(target.getUUID());
        src.sendSuccess(() -> Component.literal("Stopped elemental execution tracing for entity ")
                .append(target.getDisplayName()).withStyle(ChatFormatting.AQUA), true);
        return 1;
    }

    public static int setOverlay(CommandSourceStack src, boolean enabled) {
        if (com.ember.duality.element.client.debug.ElementOverlayConfig.enableDebugOverlay != null) {
            com.ember.duality.element.client.debug.ElementOverlayConfig.enableDebugOverlay.set(enabled);
        }
        ElementDebugManager.setDebugModeEnabled(enabled);
        src.sendSuccess(() -> Component.literal("Client Debug Overlay set to: ")
                .append(Component.literal(enabled ? "ON" : "OFF").withStyle(enabled ? ChatFormatting.GREEN : ChatFormatting.RED)), true);
        return 1;
    }

    public static int toggleOverlay(CommandSourceStack src) {
        boolean current = com.ember.duality.element.client.debug.ElementOverlayConfig.enableDebugOverlay != null && com.ember.duality.element.client.debug.ElementOverlayConfig.enableDebugOverlay.get();
        return setOverlay(src, !current);
    }
}
