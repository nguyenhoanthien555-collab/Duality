package com.ember.duality.debug;

import com.ember.duality.Duality;
import com.ember.duality.alignment.AlignmentManager;
import com.ember.duality.alignment.PlayerAlignmentData;
import com.ember.duality.worldevent.WorldEventManager;
import com.ember.duality.worldevent.WorldEventProfile;
import com.ember.duality.worldevent.WorldEventRegistry;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/**
 * TEMPORARY DEBUG COMMANDS — REMOVE BEFORE RELEASE
 *
 * These commands exist solely for live-verification of two behaviors
 * that were compilation-verified but not runtime-tested during
 * Sprints 24-25:
 *
 * 1. Wave-spawned mobs rolling elite through the natural spawn pipeline
 * 2. Periodic world event triggers firing independently of reactive triggers
 *
 * Both commands call into the EXACT same code paths used by the
 * production systems — they do not implement separate test logic.
 *
 * === REMOVAL INSTRUCTIONS ===
 * Delete this entire file (DebugCommands.java) after both behaviors
 * are confirmed in a live game session. Also revert any visibility
 * changes made to production classes to support these commands
 * (see comments at each call site).
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class DebugCommands {

    private DebugCommands() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();

        var duality = Commands.literal("duality")
                .requires(src -> src.hasPermission(2));

        // Sprint 36: each subtree carries its own permission gate rather than relying on the root's.
        // Three classes register a root "duality" literal, and Brigadier's CommandNode.addChild
        // merges same-named nodes by keeping the FIRST registered node's requirement — only the
        // command is overwritten. Registration order across FORGE-bus subscribers is not specified,
        // so a root-only gate here was silently conditional on which class happened to register
        // first. These are op-only debug tools; they must not depend on that.
        var debug = Commands.literal("debug")
                .requires(src -> src.hasPermission(2));

        var forcewave = Commands.literal("forcewave")
                .then(Commands.argument("mobType", StringArgumentType.word())
                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 50))
                                .executes(ctx -> forceWave(
                                        ctx.getSource(),
                                        StringArgumentType.getString(ctx, "mobType"),
                                        IntegerArgumentType.getInteger(ctx, "count")))));

        var forceperiodic = Commands.literal("forceperiodic")
                .then(Commands.argument("eventTypeId", StringArgumentType.word())
                        .executes(ctx -> forcePeriodic(
                                ctx.getSource(),
                                StringArgumentType.getString(ctx, "eventTypeId"))));

        debug.then(forcewave);
        debug.then(forceperiodic);
        duality.then(debug);

        // /duality alignment — show alignment state
        var alignment = Commands.literal("alignment")
                .requires(src -> src.hasPermission(2))
                .executes(ctx -> showAlignment(ctx.getSource()));
        duality.then(alignment);

        // /duality event — world event management
        var eventCmd = Commands.literal("event")
                .requires(src -> src.hasPermission(2));

        var eventList = Commands.literal("list")
                .executes(ctx -> listEvents(ctx.getSource()));

        var eventStart = Commands.literal("start")
                .then(Commands.argument("eventId", StringArgumentType.word())
                        .executes(ctx -> startEvent(
                                ctx.getSource(),
                                StringArgumentType.getString(ctx, "eventId"))));

        var eventStop = Commands.literal("stop")
                .then(Commands.argument("eventId", StringArgumentType.word())
                        .executes(ctx -> stopEvent(
                                ctx.getSource(),
                                StringArgumentType.getString(ctx, "eventId"))));

        eventCmd.then(eventList);
        eventCmd.then(eventStart);
        eventCmd.then(eventStop);
        duality.then(eventCmd);

        // /duality test combatfeel <preset>
        var testCmd = Commands.literal("test")
                .requires(src -> src.hasPermission(2));

        var testCombatFeel = Commands.literal("combatfeel")
                .then(Commands.argument("preset", StringArgumentType.word())
                        .executes(ctx -> testCombatFeel(
                                ctx.getSource(),
                                StringArgumentType.getString(ctx, "preset"))));

        var testCapstone = Commands.literal("capstone")
                .then(Commands.argument("branchId", StringArgumentType.word())
                        .executes(ctx -> testCapstone(
                                ctx.getSource(),
                                StringArgumentType.getString(ctx, "branchId"))));

        testCmd.then(testCombatFeel);
        testCmd.then(testCapstone);
        duality.then(testCmd);

        // /duality skilltree max [branchId] | sp <amount> | reset
        var skillTreeCmd = Commands.literal("skilltree")
                .requires(src -> src.hasPermission(2))
                .then(Commands.literal("max")
                        .executes(ctx -> skillTreeMax(ctx.getSource(), null))
                        .then(Commands.argument("branchId", StringArgumentType.word())
                                .executes(ctx -> skillTreeMax(ctx.getSource(), StringArgumentType.getString(ctx, "branchId")))))
                .then(Commands.literal("sp")
                        .then(Commands.argument("amount", IntegerArgumentType.integer(1, 70))
                                .executes(ctx -> skillTreeAddSp(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "amount")))))
                .then(Commands.literal("reset")
                        .executes(ctx -> skillTreeReset(ctx.getSource())));
        duality.then(skillTreeCmd);

        d.register(duality);
    }

    /**
     * Forces a single wave spawn at the executing player's position.
     * Calls through the EXACT same spawnWave() path WorldEventManager uses.
     */
    private static int forceWave(CommandSourceStack src, String mobType, int count) {
        if (!(src.getEntity() instanceof ServerPlayer player)) {
            src.sendFailure(Component.literal("This command must be run by a player."));
            return 0;
        }

        // Build a minimal WaveConfig matching the production path
        WorldEventProfile.WaveConfig waves = new WorldEventProfile.WaveConfig(
                mobType, count, 0, 1);

        // Build a minimal WorldEventContext for the spawnWave call
        // to use the player's position as the event center
        com.ember.duality.worldevent.WorldEventContext ctx =
                com.ember.duality.worldevent.WorldEventContext.builder()
                        .eventType(new ResourceLocation("duality", "debug_forcewave"))
                        .center(player.blockPosition())
                        .dimension(player.level().dimension().location())
                        .radius(16.0)
                        .startTime(System.currentTimeMillis())
                        .build();

        // Call the real spawnWave through WorldEventManager's test hook
        WorldEventManager.debugSpawnWave(ctx, waves);

        src.sendSuccess(() -> Component.literal(
                "Force-spawned wave: " + count + "x " + mobType
                + " at " + player.blockPosition().toShortString()
                + " — check logs for rollElite() trace."), true);
        return 1;
    }

    /**
     * Forces a periodic world event to fire immediately, skipping
     * the triggerChance roll and interval wait.
     * Calls through the EXACT same create/start path evaluatePeriodicTriggers() uses.
     */
    private static int forcePeriodic(CommandSourceStack src, String eventTypeId) {
        // Resolve the profile
        WorldEventProfile profile = WorldEventRegistry.getByEventType(eventTypeId);
        if (profile == null) {
            src.sendFailure(Component.literal("No WorldEventProfile found for eventType '"
                    + eventTypeId + "'. Check that the JSON is loaded."));
            return 0;
        }

        if (!"periodic".equals(profile.getTriggerType())) {
            src.sendFailure(Component.literal("Event '" + eventTypeId
                    + "' has triggerType '" + profile.getTriggerType()
                    + "', not 'periodic'. Use a periodic event for this test."));
            return 0;
        }

        // Resolve center using the player as source, falling back to the
        // same resolveCenter logic the production path uses
        net.minecraft.core.BlockPos center;
        if (src.getEntity() instanceof ServerPlayer player) {
            center = player.blockPosition();
        } else {
            center = WorldEventManager.debugResolveCenter(profile);
            if (center == null) {
                src.sendFailure(Component.literal("Could not resolve center for event."));
                return 0;
            }
        }

        // Build context and fire through the EXACT same create/start path
        com.ember.duality.worldevent.WorldEventContext ctx =
                com.ember.duality.worldevent.WorldEventContext.builder()
                        .eventType(profile.getEventId())
                        .threatTier(profile.getThreatTier())
                        .dimension(new ResourceLocation("overworld"))
                        .center(center)
                        .radius(profile.getRadius())
                        .startTime(System.currentTimeMillis())
                        .putMetadata("profile_id", profile.getEventId().toString())
                        .putMetadata("debug_forced", "true")
                        .build();

        java.util.UUID eventId = com.ember.duality.worldevent.WorldEventAPI.createEvent(ctx);
        com.ember.duality.worldevent.WorldEventAPI.startEvent(eventId);

        src.sendSuccess(() -> Component.literal(
                "Force-triggered periodic event: " + eventTypeId
                + " (ID: " + eventId + ") at " + center.toShortString()
                + " — this fired WITHOUT any reactive trigger (presence/encounter/threat)."), true);
        return 1;
    }

    // ===== WORLD EVENT COMMANDS =====

    /** /duality event list — show registered events and active state. */
    private static int listEvents(CommandSourceStack src) {
        src.sendSuccess(() -> Component.literal("═══ Registered World Events ═══")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);

        // Runtime events (DualityWorldEvent instances)
        var runtimeEvents = WorldEventRegistry.getAll();
        if (!runtimeEvents.isEmpty()) {
            src.sendSuccess(() -> Component.literal("── Runtime Events ──")
                    .withStyle(ChatFormatting.YELLOW), false);
        }

        // Profile-based events (from WorldEventRegistry)
        for (WorldEventProfile profile : runtimeEvents) {
            String status = com.ember.duality.worldevent.WorldEventAPI.isEventTypeActive(profile.getEventId())
                    ? "§a[ACTIVE]" : "§7[INACTIVE]";
            src.sendSuccess(() -> Component.literal("  " + profile.getEventId().getPath() + " ")
                    .withStyle(ChatFormatting.WHITE)
                    .append(Component.literal(status)), false);
        }

        // Also list DualityWorldEvent runtime instances
        String[] runtimeIds = {"blood_moon", "eclipse", "holy_rain", "corruption_storm"};
        src.sendSuccess(() -> Component.literal("── Living World Events ──")
                .withStyle(ChatFormatting.YELLOW), false);
        for (String id : runtimeIds) {
            var event = WorldEventRegistry.getRuntimeEvent(id);
            String status;
            if (event != null && event.isActive()) {
                int secs = event.getTicksRemaining() / 20;
                status = "§a[ACTIVE " + secs + "s remaining]";
            } else {
                status = "§7[INACTIVE]";
            }
            String finalStatus = status;
            src.sendSuccess(() -> Component.literal("  " + id + " ")
                    .withStyle(ChatFormatting.WHITE)
                    .append(Component.literal(finalStatus)), false);
        }

        // Active API events
        var activeApi = com.ember.duality.worldevent.WorldEventAPI.getActiveEvents();
        if (!activeApi.isEmpty()) {
            src.sendSuccess(() -> Component.literal("── Active API Events ──")
                    .withStyle(ChatFormatting.YELLOW), false);
            for (var ctx : activeApi) {
                src.sendSuccess(() -> Component.literal("  " + ctx.getEventType().getPath()
                        + " at " + ctx.getCenter().toShortString()
                        + " [" + ctx.getEventId().toString().substring(0, 8) + "...]")
                        .withStyle(ChatFormatting.GREEN), false);
            }
        }

        return 1;
    }

    /** /duality event start <id> — start a world event by ID. */
    private static int startEvent(CommandSourceStack src, String eventId) {
        // Try runtime events first (blood_moon, eclipse, etc.)
        var runtimeEvent = WorldEventRegistry.getRuntimeEvent(eventId);
        if (runtimeEvent != null) {
            if (runtimeEvent.isActive()) {
                src.sendFailure(Component.literal("Event '" + eventId + "' is already active."));
                return 0;
            }
            if (src.getLevel() != null) {
                runtimeEvent.start(src.getLevel());
                src.sendSuccess(() -> Component.literal("Started runtime event: " + eventId)
                        .withStyle(ChatFormatting.GREEN), true);
                return 1;
            }
        }

        // Try profile-based events
        WorldEventProfile profile = WorldEventRegistry.getByEventType(eventId);
        if (profile != null) {
            net.minecraft.core.BlockPos center = src.getEntity() instanceof ServerPlayer player
                    ? player.blockPosition()
                    : net.minecraft.core.BlockPos.ZERO;

            com.ember.duality.worldevent.WorldEventContext ctx =
                    com.ember.duality.worldevent.WorldEventContext.builder()
                            .eventType(profile.getEventId())
                            .threatTier(profile.getThreatTier())
                            .dimension(src.getLevel().dimension().location())
                            .center(center)
                            .radius(profile.getRadius())
                            .startTime(System.currentTimeMillis())
                            .putMetadata("debug_forced", "true")
                            .build();

            java.util.UUID eid = com.ember.duality.worldevent.WorldEventAPI.createEvent(ctx);
            com.ember.duality.worldevent.WorldEventAPI.startEvent(eid);
            src.sendSuccess(() -> Component.literal("Started profile event: " + eventId + " (ID: " + eid + ")")
                    .withStyle(ChatFormatting.GREEN), true);
            return 1;
        }

        src.sendFailure(Component.literal("No event found with ID '" + eventId
                + "'. Use /duality event list to see available events."));
        return 0;
    }

    /** /duality event stop <id> — stop a world event by ID. */
    private static int stopEvent(CommandSourceStack src, String eventId) {
        // Try runtime events first
        var runtimeEvent = WorldEventRegistry.getRuntimeEvent(eventId);
        if (runtimeEvent != null && runtimeEvent.isActive()) {
            if (src.getLevel() != null) {
                runtimeEvent.stop(src.getLevel());
                src.sendSuccess(() -> Component.literal("Stopped runtime event: " + eventId)
                        .withStyle(ChatFormatting.YELLOW), true);
                return 1;
            }
        }

        // Try aborting active API events of this type
        var activeEvents = com.ember.duality.worldevent.WorldEventAPI.getActiveEvents();
        boolean found = false;
        for (var ctx : activeEvents) {
            if (ctx.getEventType().getPath().equalsIgnoreCase(eventId)
                    || ctx.getEventType().toString().equalsIgnoreCase(eventId)) {
                com.ember.duality.worldevent.WorldEventAPI.abortEvent(ctx.getEventId(), "Admin command");
                found = true;
            }
        }

        if (found) {
            src.sendSuccess(() -> Component.literal("Aborted API event(s): " + eventId)
                    .withStyle(ChatFormatting.YELLOW), true);
            return 1;
        }

        src.sendFailure(Component.literal("No active event found with ID '" + eventId + "'."));
        return 0;
    }

    /** /duality alignment — display current alignment state. */
    private static int showAlignment(CommandSourceStack src) {
        if (!(src.getEntity() instanceof ServerPlayer player)) {
            src.sendFailure(Component.literal("Player-only command."));
            return 0;
        }
        UUID pid = player.getUUID();
        PlayerAlignmentData data = AlignmentManager.get(pid);
        AlignmentManager.Dominance dom = AlignmentManager.getDominance(pid);

        src.sendSuccess(() -> Component.literal("")
                .append(Component.literal("═══ Duality Alignment ═══\n").withStyle(ChatFormatting.GOLD)),
                false);
        src.sendSuccess(() -> Component.literal("")
                .append(Component.literal("Light:   ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(String.valueOf(data.getLightScore())).withStyle(ChatFormatting.GOLD)),
                false);
        src.sendSuccess(() -> Component.literal("")
                .append(Component.literal("Dark:    ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(String.valueOf(data.getDarkScore())).withStyle(ChatFormatting.DARK_PURPLE)),
                false);
        src.sendSuccess(() -> Component.literal("")
                .append(Component.literal("Balance: ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(String.valueOf(data.getBalanceScore())).withStyle(ChatFormatting.WHITE)),
                false);
        src.sendSuccess(() -> Component.literal("")
                .append(Component.literal("Eff.Diff: ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(String.valueOf(data.getEffectiveDiff())).withStyle(ChatFormatting.AQUA)),
                false);
        src.sendSuccess(() -> Component.literal("")
                .append(Component.literal("Dominance: ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(dom.name()).withStyle(
                    dom == AlignmentManager.Dominance.LIGHT ? ChatFormatting.GOLD :
                    dom == AlignmentManager.Dominance.DARK ? ChatFormatting.DARK_PURPLE :
                    ChatFormatting.WHITE)),
                false);
        src.sendSuccess(() -> Component.literal("")
                .append(Component.literal("Path: ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(data.getCurrentPath().name()).withStyle(ChatFormatting.YELLOW)),
                false);
        return 1;
    }

    private static int testCombatFeel(CommandSourceStack src, String preset) {
        if (!(src.getEntity() instanceof ServerPlayer player)) {
            src.sendFailure(Component.literal("Player-only command."));
            return 0;
        }

        net.minecraft.world.entity.LivingEntity target = player;
        net.minecraft.world.phys.Vec3 eye = player.getEyePosition();
        net.minecraft.world.phys.Vec3 look = player.getLookAngle();
        for (double d = 0.5; d < 8.0; d += 0.5) {
            net.minecraft.world.phys.Vec3 pos = eye.add(look.scale(d));
            net.minecraft.world.phys.AABB box = new net.minecraft.world.phys.AABB(pos.x - 0.5, pos.y - 0.5, pos.z - 0.5, pos.x + 0.5, pos.y + 0.5, pos.z + 0.5);
            var hits = player.level().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, box, e -> e != player && e.isAlive());
            if (!hits.isEmpty()) {
                target = hits.get(0);
                break;
            }
        }

        final net.minecraft.world.entity.LivingEntity finalTarget = target;
        switch (preset.toLowerCase()) {
            case "hit", "flinch" -> {
                com.ember.duality.client.combatfeel.EnemyReactionRenderer.triggerDirect(finalTarget, "flinch", 3, 0.3f);
            }
            case "stagger" -> {
                com.ember.duality.client.combatfeel.EnemyReactionRenderer.triggerDirect(finalTarget, "stagger", 4, 0.4f);
            }
            case "knock", "knock_reaction" -> {
                com.ember.duality.client.combatfeel.EnemyReactionRenderer.triggerDirect(finalTarget, "knock_reaction", 5, 0.5f);
            }
            case "trail" -> {
                com.ember.duality.client.combatfeel.WeaponTrailRenderer.triggerDirect(player, net.minecraft.core.particles.ParticleTypes.CRIT, 4);
            }
            case "execution" -> {
                com.ember.duality.client.combatfeel.EnemyReactionRenderer.triggerDirect(finalTarget, "execution_pose", 6, 0.6f);
            }
            default -> {
                src.sendFailure(Component.literal("Unknown preset: " + preset + ". Options: hit, flinch, stagger, knock, trail, execution"));
                return 0;
            }
        }

        src.sendSuccess(() -> Component.literal("Triggered combatfeel preset '" + preset + "' on " + finalTarget.getDisplayName().getString()), true);
        return 1;
    }

    private static int testCapstone(CommandSourceStack src, String branchId) {
        if (!(src.getEntity() instanceof ServerPlayer player)) {
            src.sendFailure(Component.literal("Player-only command."));
            return 0;
        }
        com.ember.duality.skilltree.AnimeBranchId branch = com.ember.duality.skilltree.AnimeBranchId.byId(branchId);
        if (branch == null) {
            src.sendFailure(Component.literal("Unknown capstone branch: " + branchId));
            return 0;
        }
        boolean ok = com.ember.duality.skilltree.skill.AnimeCapstoneExecutor.scheduleCast(player, branch.id());
        if (!ok) {
            src.sendFailure(Component.literal("Could not schedule capstone '" + branch.id() + "' (busy or frozen)."));
            return 0;
        }
        src.sendSuccess(() -> Component.literal("Cast capstone: " + branch.displayName() + " (" + branch.id() + ")"), false);
        return 1;
    }

    private static int skillTreeMax(CommandSourceStack src, @javax.annotation.Nullable String branchId) {
        if (!(src.getEntity() instanceof ServerPlayer player)) {
            src.sendFailure(Component.literal("Player-only command."));
            return 0;
        }
        var data = com.ember.duality.skilltree.SkillTreeManager.get(player);
        com.ember.duality.skilltree.AnimeBranchId target;
        if (branchId != null && !branchId.isBlank()) {
            target = com.ember.duality.skilltree.AnimeBranchId.byId(branchId);
            if (target == null) {
                src.sendFailure(Component.literal("Unknown branch: " + branchId));
                return 0;
            }
            if (data.hasCommittedBranch() && data.getChosenBranch() != target) {
                com.ember.duality.skilltree.SkillTreeManager.resetPlayerTree(player);
            }
        } else {
            target = data.getChosenBranch();
            if (target == null) {
                target = com.ember.duality.skilltree.AnimeBranchId.BLACK_FLASH;
            }
        }
        // Grant enough bonus SP to max the full 20-node ladder cleanly
        com.ember.duality.skilltree.SkillTreeManager.grantBonusPointsAndSync(
                player, 50, "debug_max_" + System.nanoTime());
        while (data.getUnlockedNodeCount() < com.ember.duality.skilltree.SkillTreeCatalog.NODES_PER_BRANCH) {
            if (!com.ember.duality.skilltree.SkillTreeManager.tryUnlockNode(player, target, data.getUnlockedNodeCount())) {
                break;
            }
        }
        data.setUltimateCooldownTicks(0);
        var st = com.ember.duality.element.skill.controller.PlayerSkillController.getState(player);
        if (st != null) {
            st.setCurrentMana(st.getMaxMana());
            com.ember.duality.element.skill.controller.PlayerSkillController.syncToClient(player);
        }
        com.ember.duality.skilltree.SkillTreeManager.syncToClient(player);
        final String doneName = target.displayName();
        final int unlocked = data.getUnlockedNodeCount();
        src.sendSuccess(() -> Component.literal("Skill Tree maxed: " + doneName + " (" + unlocked + "/20)"), true);
        return 1;
    }

    private static int skillTreeAddSp(CommandSourceStack src, int amount) {
        if (!(src.getEntity() instanceof ServerPlayer player)) {
            src.sendFailure(Component.literal("Player-only command."));
            return 0;
        }
        com.ember.duality.skilltree.SkillTreeManager.grantBonusPointsAndSync(
                player, amount, "debug_sp_" + System.nanoTime());
        final int avail = com.ember.duality.skilltree.SkillTreeManager.get(player).getAvailablePoints();
        src.sendSuccess(() -> Component.literal("Granted +" + amount + " SP (" + avail + " available)"), true);
        return 1;
    }

    private static int skillTreeReset(CommandSourceStack src) {
        if (!(src.getEntity() instanceof ServerPlayer player)) {
            src.sendFailure(Component.literal("Player-only command."));
            return 0;
        }
        int refunded = com.ember.duality.skilltree.SkillTreeManager.resetPlayerTree(player);
        src.sendSuccess(() -> Component.literal("Skill Tree reset! Refunded " + refunded + " SP."), true);
        return 1;
    }
}
