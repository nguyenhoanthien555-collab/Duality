package com.ember.duality.boss;

import com.ember.duality.Duality;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * {@code /duality arbiter manifest|status} — the operator route to the Threshold.
 *
 * <p>This is the B2 manifestation verb: the production player-facing route (the Relic ritual)
 * lands with B4's arena work, and when it does it calls the same
 * {@link ArbiterBossHandler#manifest(ServerPlayer)} — there is exactly one manifest path in the
 * codebase, and this command is a caller of it, not a parallel implementation.
 *
 * <p>Both subcommands gate on permission 2 and carry their own gate (Sprint 36: Brigadier merges
 * same-named root literals by keeping the first-registered requirement, so each subtree must be
 * self-gating).
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class ArbiterCommands {

    private ArbiterCommands() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();

        var arbiter = Commands.literal("arbiter")
                .requires(src -> src.hasPermission(2));

        // /duality arbiter manifest — open the Threshold at the executing player's position
        arbiter.then(Commands.literal("manifest")
                .executes(ctx -> manifest(ctx.getSource())));

        // /duality arbiter status — the gate, the scar, and any live attempt
        arbiter.then(Commands.literal("status")
                .executes(ctx -> status(ctx.getSource())));

        d.register(Commands.literal("duality")
                .requires(src -> src.hasPermission(2))
                .then(arbiter));
    }

    private static int manifest(CommandSourceStack src) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        boolean opened = ArbiterBossHandler.manifest(player);
        if (opened) {
            src.sendSuccess(() -> Component.literal(
                    "The Threshold opens at " + player.blockPosition().toShortString()
                            + " (" + player.serverLevel().dimension().location() + ")")
                    .withStyle(ChatFormatting.LIGHT_PURPLE), true);
            return 1;
        }
        src.sendFailure(Component.literal("The Threshold did not open — see the action bar for why."));
        return 0;
    }

    private static int status(CommandSourceStack src) {
        ArbiterGateData gate = ArbiterGateData.get(src.getLevel());

        Component gateLine = gate.isDefeated()
                ? Component.literal("Gate: CONSUMED — the Arbiter is dead in this world. Its death is permanent.")
                        .withStyle(ChatFormatting.DARK_PURPLE)
                : Component.literal("Gate: OPEN — the Threshold answers the first wielder who calls.")
                        .withStyle(ChatFormatting.GREEN);
        src.sendSuccess(() -> gateLine, false);

        if (gate.hasEverManifested()) {
            String dim = gate.getArenaDimension() != null ? gate.getArenaDimension().toString() : "?";
            src.sendSuccess(() -> Component.literal(
                    "Scar: " + gate.getArenaCenter().toShortString() + " in " + dim
                            + " (manifestations: " + gate.getManifestCount() + ")")
                    .withStyle(ChatFormatting.GRAY), false);
        }

        BossContext active = ArbiterBossHandler.findActiveArbiter(src.getServer());
        if (active != null) {
            src.sendSuccess(() -> Component.literal(
                    "Attempt LIVE: " + active.getState() + ", phase " + active.getPhase().getPath()
                            + ", HP " + (int) active.getCurrentHp() + "/" + (int) active.getMaxHp())
                    .withStyle(ChatFormatting.RED), false);
        } else {
            src.sendSuccess(() -> Component.literal("Attempt: none")
                    .withStyle(ChatFormatting.GRAY), false);
        }
        return gate.isDefeated() ? 2 : 1;
    }
}
