package com.ember.duality.progression;

import com.ember.duality.Duality;
import com.ember.duality.element.skill.controller.PlayerSkillController;
import com.ember.duality.element.skill.controller.PlayerSkillState;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.server.ServerLifecycleHooks;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Permanent boss-defeat progression bonuses ("Soul Resonance").
 *
 * <p>Each of the six major boss milestones permanently awakens flat Max Health, flat Max Mana,
 * and multiplicative all-damage resonance on the player. At all six milestones unlocked, the
 * cumulative total is {@code +12.0 HP}, {@code +100.0 Max Mana}, and {@code +22%} all damage.
 *
 * <p>The {@link BonusProfile} calculation is pure Java with no Minecraft bootstrap dependency so
 * unit tests can validate every milestone combination directly.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class PlayerMilestoneBonuses {

    /** Stable transient attribute modifier UUID for Soul Resonance Max Health. */
    public static final UUID MILESTONE_MAX_HEALTH_ID =
            UUID.fromString("d0a11751-a121-4000-8000-000000000004");

    /** Persistent player NBT key storing live health across logout/login so transient Max HP modifiers do not clamp HP down to 20. */
    public static final String TAG_SAVED_HEALTH = "duality_saved_health";

    /** Pure, Minecraft-free summary of a player's active Soul Resonance bonuses. */
    public record BonusProfile(double maxHealthBonus, double maxManaBonus, double allDamageBonus) {
        public static final BonusProfile ZERO = new BonusProfile(0.0, 0.0, 0.0);

        public boolean isEmpty() {
            return maxHealthBonus == 0.0 && maxManaBonus == 0.0 && allDamageBonus == 0.0;
        }
    }

    private record MilestoneReward(String displayName, double maxHealthBonus,
                                   double maxManaBonus, int damagePercent) {
        double allDamageBonus() {
            return damagePercent / 100.0;
        }

        BonusProfile toProfile() {
            return new BonusProfile(maxHealthBonus, maxManaBonus, allDamageBonus());
        }
    }

    private static final Map<String, MilestoneReward> REWARDS;

    static {
        Map<String, MilestoneReward> map = new LinkedHashMap<>();
        map.put("first_legendary_kill", new MilestoneReward("Legendary Foe", 2.0, 10.0, 2));
        map.put("first_wither_kill", new MilestoneReward("The Wither", 2.0, 15.0, 3));
        map.put("first_dragon_kill", new MilestoneReward("Ender Dragon", 2.0, 15.0, 3));
        map.put("first_warden_kill", new MilestoneReward("The Warden", 2.0, 20.0, 4));
        map.put("first_solariel_kill", new MilestoneReward("Solariel, The Gilded Arbiter", 2.0, 20.0, 5));
        map.put("first_warden_dragon_kill", new MilestoneReward("The Warden Dragon", 2.0, 20.0, 5));
        REWARDS = Collections.unmodifiableMap(map);
    }

    private PlayerMilestoneBonuses() {}

    /** Returns the cumulative Soul Resonance bonuses for the given unlocked milestone IDs. */
    @Nonnull
    public static BonusProfile computeBonuses(@Nullable Collection<String> unlockedMilestones) {
        if (unlockedMilestones == null || unlockedMilestones.isEmpty()) {
            return BonusProfile.ZERO;
        }
        Set<String> unique = unlockedMilestones instanceof Set<String> set
                ? set
                : new HashSet<>(unlockedMilestones);
        double hp = 0.0;
        double mana = 0.0;
        int dmgPercent = 0;
        for (String id : unique) {
            if (id == null) continue;
            MilestoneReward reward = REWARDS.get(id);
            if (reward != null) {
                hp += reward.maxHealthBonus();
                mana += reward.maxManaBonus();
                dmgPercent += reward.damagePercent();
            }
        }
        if (hp == 0.0 && mana == 0.0 && dmgPercent == 0) {
            return BonusProfile.ZERO;
        }
        return new BonusProfile(hp, mana, dmgPercent / 100.0);
    }

    /** Zero-allocation fast path for combat hit scaling when reading an already-unique milestone set. */
    public static double computeDamageBonus(@Nullable PlayerProgressionData data) {
        if (data == null) {
            return 0.0;
        }
        Set<String> milestones = data.getMilestones();
        if (milestones.isEmpty()) {
            return 0.0;
        }
        int dmgPercent = 0;
        for (String id : milestones) {
            if (id == null) continue;
            MilestoneReward reward = REWARDS.get(id);
            if (reward != null) {
                dmgPercent += reward.damagePercent();
            }
        }
        return dmgPercent / 100.0;
    }

    /**
     * Pure helper resolving health to restore on login after transient Max Health modifiers are synced.
     * Returns {@code -1.0f} when the saved value is invalid or non-positive and should be ignored.
     */
    public static float resolveRestoredHealth(float savedHealth, float currentMaxHealth) {
        if (!Float.isFinite(savedHealth) || savedHealth <= 0.0f
                || !Float.isFinite(currentMaxHealth) || currentMaxHealth <= 0.0f) {
            return -1.0f;
        }
        return Math.min(savedHealth, currentMaxHealth);
    }

    /** Returns the cumulative Soul Resonance bonuses for the given progression record. */
    @Nonnull
    public static BonusProfile computeBonuses(@Nullable PlayerProgressionData data) {
        if (data == null) {
            return BonusProfile.ZERO;
        }
        return computeBonuses(data.getMilestones());
    }

    /** Returns the single-milestone bonus contribution, or {@link BonusProfile#ZERO} if unrelated. */
    @Nonnull
    public static BonusProfile bonusForMilestone(@Nullable String milestoneId) {
        if (milestoneId == null) {
            return BonusProfile.ZERO;
        }
        MilestoneReward reward = REWARDS.get(milestoneId);
        return reward != null ? reward.toProfile() : BonusProfile.ZERO;
    }

    /** Returns true when {@code milestoneId} is one of the six Soul Resonance milestones. */
    public static boolean isSoulResonanceMilestone(@Nullable String milestoneId) {
        return milestoneId != null && REWARDS.containsKey(milestoneId);
    }

    /** Applies the player's current Soul Resonance max health and max mana bonuses. */
    public static void syncPlayer(@Nonnull ServerPlayer player) {
        syncPlayer(player, computeBonuses(ProgressionManager.get(player)));
    }

    /** Applies an explicit {@link BonusProfile} to {@code player} idempotently. */
    public static void syncPlayer(@Nonnull ServerPlayer player, @Nonnull BonusProfile bonuses) {
        AttributeInstance maxHealth = player.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealth != null) {
            AttributeModifier existing = maxHealth.getModifier(MILESTONE_MAX_HEALTH_ID);
            double target = bonuses.maxHealthBonus();
            if (Math.abs(target) < 1.0e-9) {
                if (existing != null) {
                    maxHealth.removeModifier(MILESTONE_MAX_HEALTH_ID);
                }
            } else if (existing == null || Math.abs(existing.getAmount() - target) >= 1.0e-9) {
                if (existing != null) {
                    maxHealth.removeModifier(MILESTONE_MAX_HEALTH_ID);
                }
                maxHealth.addTransientModifier(new AttributeModifier(
                        MILESTONE_MAX_HEALTH_ID,
                        "Duality soul resonance max health",
                        target,
                        AttributeModifier.Operation.ADDITION));
            }
            if (player.isAlive() && player.getHealth() > player.getMaxHealth()) {
                player.setHealth(player.getMaxHealth());
            }
        }

        PlayerSkillState skillState = PlayerSkillController.getState(player);
        if (Math.abs(skillState.getMilestoneMaxManaBonus() - bonuses.maxManaBonus()) >= 1.0e-9) {
            skillState.setMilestoneMaxManaBonus(bonuses.maxManaBonus());
            PlayerSkillController.syncToClient(player);
        }
    }

    // ===== FORGE EVENT HOOKS =====

    /**
     * Saves the player's current health on logout before transient Max Health modifiers vanish,
     * preventing vanilla load from clamping health above 20 down to 20 on the next login.
     */
    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            if (player.isAlive() && player.getHealth() > 0.0f) {
                player.getPersistentData().putFloat(TAG_SAVED_HEALTH, player.getHealth());
            } else {
                player.getPersistentData().remove(TAG_SAVED_HEALTH);
            }
        }
    }

    /**
     * Runs at LOWEST priority so {@link ProgressionManager#onPlayerLogin} (NORMAL) and
     * {@code DualityArmorEvents.onPlayerLoggedIn} (NORMAL) both finish before we sync milestone
     * modifiers and restore saved health above 20 HP.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        syncPlayer(player);
        if (player.getPersistentData().contains(TAG_SAVED_HEALTH)) {
            float saved = player.getPersistentData().getFloat(TAG_SAVED_HEALTH);
            player.getPersistentData().remove(TAG_SAVED_HEALTH);
            if (player.isAlive()) {
                float restored = resolveRestoredHealth(saved, player.getMaxHealth());
                if (restored > 0.0f) {
                    player.setHealth(restored);
                }
            }
        }
    }

    /** Runs at LOW priority so {@link ProgressionManager#onPlayerClone} preserves data first. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (event.getEntity() instanceof ServerPlayer newPlayer) {
            if (event.isWasDeath()) {
                newPlayer.getPersistentData().remove(TAG_SAVED_HEALTH);
            }
            syncPlayer(newPlayer);
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            player.getPersistentData().remove(TAG_SAVED_HEALTH);
            syncPlayer(player);
        }
    }

    @SubscribeEvent
    public static void onMilestoneUnlocked(ProgressionEvents.MilestoneUnlocked event) {
        String milestoneId = event.getMilestoneId();
        MilestoneReward reward = REWARDS.get(milestoneId);
        if (reward == null) {
            return;
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayer(event.getPlayerId());
        if (player == null) {
            return;
        }

        syncPlayer(player, computeBonuses(event.getData()));

        int hp = (int) Math.round(reward.maxHealthBonus());
        int mana = (int) Math.round(reward.maxManaBonus());
        int dmgPct = (int) Math.round(reward.allDamageBonus() * 100.0);
        player.sendSystemMessage(Component.literal(
                        "Soul Resonance Awakened: " + reward.displayName()
                                + " (+" + hp + " Max HP, +" + mana + " Max Mana, +" + dmgPct + "% Damage)")
                .withStyle(ChatFormatting.GOLD));
    }

    @SubscribeEvent
    public static void onLivingDamage(LivingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        DamageSource source = event.getSource();
        if (victim == null || source == null || victim.level().isClientSide()) {
            return;
        }
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return;
        }
        if (!(source.getEntity() instanceof ServerPlayer attacker) || victim == attacker) {
            return;
        }
        double damageBonus = computeDamageBonus(ProgressionManager.get(attacker));
        if (damageBonus <= 0.0) {
            return;
        }
        float amount = event.getAmount();
        if (amount <= 0.0f) {
            return;
        }
        event.setAmount((float) (amount * (1.0 + damageBonus)));
    }
}
