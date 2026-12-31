package com.ember.duality.skilltree;

import com.ember.duality.Duality;
import com.ember.duality.dawnseraph.DawnSeraphEntity;
import com.ember.duality.element.reaction.ReactionStateManager;
import com.ember.duality.element.skill.controller.PlayerSkillController;
import com.ember.duality.element.skill.controller.PlayerSkillState;
import com.ember.duality.mastery.MasteryEvents;
import com.ember.duality.mob.rarity.MobRarity;
import com.ember.duality.mob.rarity.MobRarityManager;
import com.ember.duality.progression.ProgressionEvents;
import com.ember.duality.skilltree.skill.AnimeCapstoneExecutor;
import com.ember.duality.wardendragon.WardenDragonEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.server.ServerLifecycleHooks;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative manager for the 12-Branch Committed Anime Skill Tree.
 *
 * <p>Persists {@link PlayerSkillTreeData} inside {@code player.getPersistentData()} under
 * {@link PlayerSkillTreeData#NBT_KEY} across login, logout, death, and End-portal cloning
 * (exact {@code ProgressionManager} pattern). Credits Soul XP on enemy kills (never lost on
 * death), awards deduplicated bonus Skill Points on first-time Rare/Epic/Legendary/Godlike kills,
 * Boss Milestones, and Mastery completions, and drives node unlocking, Reincarnation Seal resets,
 * and Capstone Ultimate casting.</p>
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class SkillTreeManager {

    private static final String TAG_BRANCH = "chosenBranch";
    private static final String TAG_NODES = "unlockedNodes";
    private static final String TAG_AVAILABLE = "availablePoints";
    private static final String TAG_TOTAL = "totalPointsEarned";
    private static final String TAG_SOUL_XP = "soulXp";
    private static final String TAG_ULT_CD = "ultimateCooldownTicks";
    private static final String TAG_MILESTONES = "grantedMilestones";

    private static final Set<String> MAJOR_BOSS_MILESTONES = Set.of(
            "first_boss_defeat",
            "first_warden_kill",
            "first_wither_kill",
            "first_dragon_kill",
            "first_solariel_kill",
            "first_warden_dragon_kill"
    );

    private static final Map<UUID, PlayerSkillTreeData> PLAYER_DATA = new ConcurrentHashMap<>();

    private SkillTreeManager() {}

    // ===== QUERIES & NBT SERIALIZATION =====

    @Nonnull
    public static PlayerSkillTreeData get(@Nullable Player player) {
        if (player == null) {
            return new PlayerSkillTreeData();
        }
        return PLAYER_DATA.computeIfAbsent(player.getUUID(), id -> loadOrCreate(player));
    }

    @Nullable
    public static PlayerSkillTreeData getByUuid(@Nullable UUID playerId) {
        return playerId != null ? PLAYER_DATA.get(playerId) : null;
    }

    @Nonnull
    public static CompoundTag serialize(@Nonnull PlayerSkillTreeData data) {
        CompoundTag root = new CompoundTag();
        root.putString(TAG_BRANCH, data.getChosenBranchId());
        root.putInt(TAG_NODES, data.getUnlockedNodeCount());
        root.putInt(TAG_AVAILABLE, data.getAvailablePoints());
        root.putInt(TAG_TOTAL, data.getTotalPointsEarned());
        root.putInt(TAG_SOUL_XP, data.getSoulXp());
        root.putInt(TAG_ULT_CD, data.getUltimateCooldownTicks());
        ListTag milestones = new ListTag();
        for (String key : data.getGrantedMilestones()) {
            milestones.add(StringTag.valueOf(key));
        }
        root.put(TAG_MILESTONES, milestones);
        return root;
    }

    @Nonnull
    public static PlayerSkillTreeData deserialize(@Nullable CompoundTag root) {
        if (root == null || root.isEmpty()) {
            return new PlayerSkillTreeData();
        }
        String branch = root.getString(TAG_BRANCH);
        int nodes = root.getInt(TAG_NODES);
        int available = root.getInt(TAG_AVAILABLE);
        int total = root.getInt(TAG_TOTAL);
        int soulXp = root.getInt(TAG_SOUL_XP);
        int ultCd = root.getInt(TAG_ULT_CD);
        Set<String> milestones = new LinkedHashSet<>();
        ListTag list = root.getList(TAG_MILESTONES, Tag.TAG_STRING);
        for (int i = 0; i < list.size(); i++) {
            milestones.add(list.getString(i));
        }
        return PlayerSkillTreeData.restore(branch, nodes, available, total, soulXp, ultCd, milestones);
    }

    private static PlayerSkillTreeData loadOrCreate(Player player) {
        CompoundTag persisted = player.getPersistentData().getCompound(PlayerSkillTreeData.NBT_KEY);
        if (!persisted.isEmpty()) {
            return deserialize(persisted);
        }
        PlayerSkillTreeData fresh = new PlayerSkillTreeData();
        player.getPersistentData().put(PlayerSkillTreeData.NBT_KEY, serialize(fresh));
        return fresh;
    }

    private static void saveToPersistentData(Player player, PlayerSkillTreeData data) {
        if (player != null && data != null) {
            player.getPersistentData().put(PlayerSkillTreeData.NBT_KEY, serialize(data));
        }
    }

    // ===== CORE SERVER ACTIONS =====

    /**
     * Attempts to unlock {@code nodeIndex} on {@code branch} for {@code player}.
     * Enforces commitment lock, sequential progression, and SP cost.
     */
    public static boolean tryUnlockNode(@Nullable ServerPlayer player,
                                        @Nullable AnimeBranchId branch,
                                        int nodeIndex) {
        if (player == null || branch == null) {
            return false;
        }
        PlayerSkillTreeData data = get(player);
        if (!data.unlockNode(branch, nodeIndex)) {
            if (data.isBranchLocked(branch)) {
                player.displayClientMessage(
                        Component.literal("Path locked — shatter a Reincarnation Seal to switch paths."), true);
            }
            return false;
        }

        saveToPersistentData(player, data);
        SkillTreeStatEngine.syncAttributes(player);
        PlayerSkillState state = PlayerSkillController.getState(player);
        if (state != null) {
            state.setSkillTreeMaxManaBonus(SkillTreeStatEngine.getMaxManaBonus(player));
            PlayerSkillController.syncToClient(player);
        }
        syncToClient(player);

        SkillTreeCatalog.SkillNodeDef node = SkillTreeCatalog.nodeOf(branch, nodeIndex);
        boolean capstone = node != null && node.isCapstone();
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                capstone ? SoundEvents.PLAYER_LEVELUP : SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.PLAYERS, capstone ? 0.9f : 0.75f, capstone ? 1.15f : 1.25f);

        String message = capstone
                ? "Capstone Awakened: " + branch.displayName() + "!"
                : "Unlocked: " + (node != null ? node.title() : ("Node " + (nodeIndex + 1)))
                + " (" + branch.displayName() + ")";
        player.displayClientMessage(Component.literal(message), true);
        return true;
    }

    /**
     * Resets {@code player}'s Skill Tree via a {@link ReincarnationSealItem}, refunding 100% of
     * earned Skill Points, unlocking all 12 branches, and stripping all transient stat modifiers.
     */
    public static int resetPlayerTree(@Nullable ServerPlayer player) {
        if (player == null) {
            return 0;
        }
        PlayerSkillTreeData data = get(player);
        int refunded = data.resetWithReincarnationSeal();
        saveToPersistentData(player, data);
        SkillTreeStatEngine.stripAllModifiers(player);
        AnimeCapstoneExecutor.clearPlayerTransientState(player);
        PlayerSkillState state = PlayerSkillController.getState(player);
        if (state != null) {
            state.setSkillTreeMaxManaBonus(0.0);
            PlayerSkillController.syncToClient(player);
        }
        syncToClient(player);
        return refunded;
    }

    /**
     * Attempts to cast the player's unlocked Capstone Ultimate (Node 5).
     * Verifies Capstone unlock, cooldown, frozen state, and mana cost before delegating to
     * {@code AnimeCapstoneExecutor.scheduleCast(player, branch.id())}.
     */
    public static boolean tryCastCapstone(@Nullable ServerPlayer player) {
        if (player == null || !player.isAlive() || player.isSpectator()) {
            return false;
        }
        if (ReactionStateManager.isFrozen(player)) {
            player.displayClientMessage(Component.literal("Cannot cast Capstone while Frozen!"), true);
            return false;
        }

        PlayerSkillTreeData data = get(player);
        AnimeBranchId branch = data.getChosenBranch();
        if (!data.hasUnlockedCapstone() || branch == null) {
            player.displayClientMessage(Component.literal("Unlock a Capstone node first to cast an Ultimate."), true);
            return false;
        }

        if (branch.castMode() == AnimeBranchId.CastMode.TOGGLE_DRAIN) {
            return tryToggleCapstone(player);
        }

        if (data.getUltimateCooldownTicks() > 0) {
            double sec = data.getUltimateCooldownTicks() / 20.0;
            player.displayClientMessage(
                    Component.literal(String.format("%s on cooldown (%.1fs)", branch.displayName(), sec)), true);
            return false;
        }

        PlayerSkillState skillState = PlayerSkillController.getState(player);
        double manaCost = branch.manaCost();
        if (skillState.getCurrentMana() < manaCost) {
            player.displayClientMessage(
                    Component.literal("Insufficient Mana! (" + (int) skillState.getCurrentMana()
                            + "/" + (int) Math.ceil(manaCost) + ")"), true);
            return false;
        }

        boolean scheduled = AnimeCapstoneExecutor.scheduleCast(player, branch.id());
        if (!scheduled) {
            return false;
        }

        skillState.setCurrentMana(skillState.getCurrentMana() - manaCost);
        PlayerSkillController.syncToClient(player);
        applyCapstoneCooldown(player, branch.cooldownTicks());
        return true;
    }

    /**
     * Starts a mana-draining Hold-V charge for a {@link AnimeBranchId.CastMode#HOLD_CHARGE} Capstone.
     */
    public static boolean tryStartCapstoneHold(@Nullable ServerPlayer player) {
        if (player == null || !player.isAlive() || player.isSpectator()) {
            return false;
        }
        if (ReactionStateManager.isFrozen(player)) {
            player.displayClientMessage(Component.literal("Cannot cast Capstone while Frozen!"), true);
            return false;
        }
        PlayerSkillTreeData data = get(player);
        AnimeBranchId branch = data.getChosenBranch();
        if (!data.hasUnlockedCapstone() || branch == null) {
            player.displayClientMessage(Component.literal("Unlock a Capstone node first to cast an Ultimate."), true);
            return false;
        }
        if (branch.castMode() != AnimeBranchId.CastMode.HOLD_CHARGE) {
            return tryToggleCapstone(player);
        }
        if (data.getUltimateCooldownTicks() > 0) {
            double sec = data.getUltimateCooldownTicks() / 20.0;
            player.displayClientMessage(
                    Component.literal(String.format("%s on cooldown (%.1fs)", branch.displayName(), sec)), true);
            return false;
        }
        PlayerSkillState skillState = PlayerSkillController.getState(player);
        if (skillState.getCurrentMana() < AnimeCapstoneExecutor.HOLD_MIN_START_MANA) {
            player.displayClientMessage(
                    Component.literal("Insufficient Mana! (" + (int) skillState.getCurrentMana()
                            + "/" + (int) Math.ceil(AnimeCapstoneExecutor.HOLD_MIN_START_MANA) + ")"), true);
            return false;
        }
        return AnimeCapstoneExecutor.startHoldCharge(player, branch.id());
    }

    /**
     * Releases an active Hold-V charge and unleashes the mana-scaled Capstone skill.
     */
    public static boolean tryReleaseCapstoneHold(@Nullable ServerPlayer player) {
        if (player == null) {
            return false;
        }
        return AnimeCapstoneExecutor.releaseHoldCharge(player);
    }

    /**
     * Toggles a {@link AnimeBranchId.CastMode#TOGGLE_DRAIN} continuous Capstone on or immediately off.
     */
    public static boolean tryToggleCapstone(@Nullable ServerPlayer player) {
        if (player == null || !player.isAlive() || player.isSpectator()) {
            return false;
        }
        PlayerSkillTreeData data = get(player);
        AnimeBranchId branch = data.getChosenBranch();
        if (!data.hasUnlockedCapstone() || branch == null) {
            player.displayClientMessage(Component.literal("Unlock a Capstone node first to cast an Ultimate."), true);
            return false;
        }
        if (branch.castMode() != AnimeBranchId.CastMode.TOGGLE_DRAIN) {
            return false;
        }

        // Always allow immediate cancel when already active
        if (AnimeCapstoneExecutor.isToggleActive(player.getUUID())) {
            return AnimeCapstoneExecutor.toggleContinuousSkill(player, branch.id());
        }

        if (ReactionStateManager.isFrozen(player)) {
            player.displayClientMessage(Component.literal("Cannot cast Capstone while Frozen!"), true);
            return false;
        }
        if (data.getUltimateCooldownTicks() > 0) {
            double sec = data.getUltimateCooldownTicks() / 20.0;
            player.displayClientMessage(
                    Component.literal(String.format("%s on cooldown (%.1fs)", branch.displayName(), sec)), true);
            return false;
        }
        PlayerSkillState skillState = PlayerSkillController.getState(player);
        if (skillState.getCurrentMana() < AnimeCapstoneExecutor.TOGGLE_MIN_START_MANA) {
            player.displayClientMessage(
                    Component.literal("Insufficient Mana! (" + (int) skillState.getCurrentMana()
                            + "/" + (int) Math.ceil(AnimeCapstoneExecutor.TOGGLE_MIN_START_MANA) + ")"), true);
            return false;
        }
        return AnimeCapstoneExecutor.toggleContinuousSkill(player, branch.id());
    }

    /**
     * Applies a cooldown-reduction-scaled Capstone cooldown, persists it, and syncs to client.
     */
    public static void applyCapstoneCooldown(@Nullable ServerPlayer player, int baseCooldownTicks) {
        if (player == null || baseCooldownTicks <= 0) {
            return;
        }
        PlayerSkillTreeData data = get(player);
        double cdMult = SkillTreeStatEngine.getSkillCooldownMultiplier(player);
        int scaledCd = Math.max(40, (int) Math.round(baseCooldownTicks * cdMult));
        data.setUltimateCooldownTicks(scaledCd);
        saveToPersistentData(player, data);
        syncToClient(player);
    }

    /** Sends the authoritative Skill Tree state snapshot to {@code player}'s client. */
    public static void syncToClient(@Nullable ServerPlayer player) {
        if (player == null) {
            return;
        }
        PlayerSkillTreeData data = get(player);
        S2CSyncSkillTreePacket.send(player, data);
    }

    // ===== PROGRESSION & SOUL XP HOOKS =====

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity living = event.getEntity();
        if (living == null || living.level().isClientSide()) {
            return;
        }
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (living instanceof Player) {
            return;
        }

        boolean isMajorBoss = isMajorBoss(living);
        if (!(living instanceof Enemy) && !isMajorBoss) {
            return;
        }

        PlayerSkillTreeData data = get(player);
        int beforePoints = data.getAvailablePoints();

        int soulXpAward = computeKillSoulXp(living, isMajorBoss);
        data.addSoulXp(soulXpAward);

        if (MobRarityManager.hasRarity(living)) {
            MobRarity rarity = MobRarityManager.getRarity(living);
            grantFirstRarityKillBonus(data, rarity);
        }

        saveToPersistentData(player, data);
        syncToClient(player);

        int gained = data.getAvailablePoints() - beforePoints;
        if (gained > 0) {
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.8f, 1.3f);
            player.displayClientMessage(
                    Component.literal("Skill Point Gained! (" + data.getAvailablePoints() + " SP available)"), true);
        }
    }

    private static int computeKillSoulXp(LivingEntity living, boolean isMajorBoss) {
        if (isMajorBoss) {
            return 150;
        }
        if (MobRarityManager.hasRarity(living)) {
            MobRarity rarity = MobRarityManager.getRarity(living);
            return switch (rarity) {
                case COMMON -> 10;
                case UNCOMMON -> 20;
                case RARE -> 45;
                case EPIC -> 90;
                case LEGENDARY -> 180;
                case GODLIKE -> 320;
            };
        }
        return 10;
    }

    private static void grantFirstRarityKillBonus(PlayerSkillTreeData data, MobRarity rarity) {
        switch (rarity) {
            case RARE -> data.grantBonusPoints(1, "rarity_first_rare");
            case EPIC -> data.grantBonusPoints(1, "rarity_first_epic");
            case LEGENDARY -> data.grantBonusPoints(2, "rarity_first_legendary");
            case GODLIKE -> data.grantBonusPoints(3, "rarity_first_godlike");
            default -> {}
        }
    }

    private static boolean isMajorBoss(LivingEntity entity) {
        return entity instanceof EnderDragon
                || entity instanceof WitherBoss
                || entity instanceof Warden
                || entity instanceof WardenDragonEntity
                || entity instanceof DawnSeraphEntity;
    }

    @SubscribeEvent
    public static void onMilestoneUnlocked(ProgressionEvents.MilestoneUnlocked event) {
        UUID playerId = event.getPlayerId();
        String milestoneId = event.getMilestoneId();
        if (playerId == null || milestoneId == null || milestoneId.isBlank()) {
            return;
        }

        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        ServerPlayer online = server != null ? server.getPlayerList().getPlayer(playerId) : null;
        PlayerSkillTreeData data = online != null
                ? get(online)
                : PLAYER_DATA.computeIfAbsent(playerId, id -> new PlayerSkillTreeData());

        int before = data.getAvailablePoints();
        int reward = MAJOR_BOSS_MILESTONES.contains(milestoneId) ? 2 : 1;
        data.grantBonusPoints(reward, "milestone:" + milestoneId);

        if (online != null) {
            saveToPersistentData(online, data);
            syncToClient(online);
            int gained = data.getAvailablePoints() - before;
            if (gained > 0) {
                online.displayClientMessage(
                        Component.literal("Milestone Bonus: +" + gained + " Skill Point" + (gained > 1 ? "s" : "") + "!"),
                        true);
            }
        }
    }

    @SubscribeEvent
    public static void onMasteryEarned(MasteryEvents.Earned event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || event.getEntry() == null) {
            return;
        }
        PlayerSkillTreeData data = get(player);
        int before = data.getAvailablePoints();
        data.grantBonusPoints(1, "mastery:" + event.getEntry().id());
        saveToPersistentData(player, data);
        syncToClient(player);

        if (data.getAvailablePoints() > before) {
            player.displayClientMessage(
                    Component.literal("Mastery Bonus: +1 Skill Point!"), true);
        }
    }

    // ===== TICK & LIFECYCLE PERSISTENCE =====

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (!(event.player instanceof ServerPlayer player)) {
            return;
        }
        PlayerSkillTreeData data = PLAYER_DATA.get(player.getUUID());
        if (data == null) {
            return;
        }
        if (data.tickUltimateCooldown()) {
            int remaining = data.getUltimateCooldownTicks();
            if (remaining == 0 || player.tickCount % 5 == 0) {
                syncToClient(player);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        Player player = event.getEntity();
        PlayerSkillTreeData data = loadOrCreate(player);
        PLAYER_DATA.put(player.getUUID(), data);
        if (player instanceof ServerPlayer serverPlayer) {
            SkillTreeStatEngine.syncAttributes(serverPlayer);
            syncToClient(serverPlayer);
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Player player = event.getEntity();
        PlayerSkillTreeData data = PLAYER_DATA.remove(player.getUUID());
        if (data != null) {
            saveToPersistentData(player, data);
        }
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        Player oldPlayer = event.getOriginal();
        Player newPlayer = event.getEntity();
        PlayerSkillTreeData oldData = PLAYER_DATA.get(oldPlayer.getUUID());
        if (oldData != null) {
            PLAYER_DATA.put(newPlayer.getUUID(), oldData);
            saveToPersistentData(newPlayer, oldData);
        } else {
            CompoundTag persisted = oldPlayer.getPersistentData().getCompound(PlayerSkillTreeData.NBT_KEY);
            if (!persisted.isEmpty()) {
                newPlayer.getPersistentData().put(PlayerSkillTreeData.NBT_KEY, persisted.copy());
                PLAYER_DATA.put(newPlayer.getUUID(), deserialize(persisted));
            }
        }
        if (newPlayer instanceof ServerPlayer serverPlayer) {
            SkillTreeStatEngine.syncAttributes(serverPlayer);
            syncToClient(serverPlayer);
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SkillTreeStatEngine.syncAttributes(player);
            syncToClient(player);
        }
    }

    @SubscribeEvent
    public static void onServerStop(ServerStoppedEvent event) {
        PLAYER_DATA.clear();
        Duality.LOGGER.debug("SkillTree: cleared in-memory player data on server stop");
    }
}
