package com.ember.duality.mastery;

import com.ember.duality.Duality;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Passive Codex Mastery Tier Blessings (Option A):
 * keeps {@link MasteryCatalog} purely lore/discovery while awarding milestone passive tiers
 * based on total completed Masteries tracked by {@link MasteryManager}:
 *
 * <ul>
 *   <li><b>&ge; 3 Masteries:</b> +8% Mana Regeneration ({@code 1.08x})</li>
 *   <li><b>&ge; 6 Masteries:</b> +5% Movement Speed (transient modifier)</li>
 *   <li><b>&ge; 9 Masteries:</b> -20% duration on harmful {@link MobEffect}s ({@code 0.80x})</li>
 *   <li><b>&ge; 11 Masteries:</b> +12% Elemental Reaction Damage ({@code +0.12})</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class CodexMasteryBlessings {

    /** Stable transient attribute modifier UUID for Codex Mastery +5% movement speed. */
    public static final UUID MASTERY_MOVE_SPEED_ID =
            UUID.fromString("d0a11751-a121-4000-8000-000000000005");

    public static final int TIER_1_THRESHOLD = 3;
    public static final int TIER_2_THRESHOLD = 6;
    public static final int TIER_3_THRESHOLD = 9;
    public static final int TIER_4_THRESHOLD = 11;

    public static final double MANA_REGEN_BONUS = 0.08;
    public static final double MOVE_SPEED_BONUS = 0.05;
    public static final double NEGATIVE_EFFECT_DURATION_FACTOR = 0.80;
    public static final double REACTION_DAMAGE_BONUS = 0.12;

    /** Pure, Minecraft-free snapshot of a player's active Codex Mastery tier blessings. */
    public record BlessingProfile(
            double manaRegenMultiplier,
            double moveSpeedBonus,
            double negativeEffectDurationFactor,
            double reactionDamageBonus) {
        public static final BlessingProfile NONE = new BlessingProfile(1.0, 0.0, 1.0, 0.0);
    }

    private static final ThreadLocal<Boolean> APPLYING_REDUCED_EFFECT =
            ThreadLocal.withInitial(() -> Boolean.FALSE);

    private CodexMasteryBlessings() {}

    /** Computes cumulative passive blessings for {@code completedMasteries}. Pure Java, Minecraft-free. */
    @Nonnull
    public static BlessingProfile computeBlessings(int completedMasteries) {
        int count = Math.max(0, completedMasteries);
        if (count < TIER_1_THRESHOLD) {
            return BlessingProfile.NONE;
        }
        double manaRegenMult = 1.0 + MANA_REGEN_BONUS;
        double moveSpeed = count >= TIER_2_THRESHOLD ? MOVE_SPEED_BONUS : 0.0;
        double negDurationFactor = count >= TIER_3_THRESHOLD ? NEGATIVE_EFFECT_DURATION_FACTOR : 1.0;
        double reactionDmgBonus = count >= TIER_4_THRESHOLD ? REACTION_DAMAGE_BONUS : 0.0;
        return new BlessingProfile(manaRegenMult, moveSpeed, negDurationFactor, reactionDmgBonus);
    }

    /**
     * Pure duration reduction helper for harmful effects. Preserves infinite ({@code -1}) and
     * non-positive durations untouched and always clamps positive durations to at least 1 tick.
     */
    public static int computeReducedHarmfulDuration(int originalDuration, double factor) {
        if (originalDuration <= 0 || !Double.isFinite(factor) || factor <= 0.0 || factor >= 1.0) {
            return originalDuration;
        }
        return Math.max(1, (int) Math.round(originalDuration * factor));
    }

    /** Resolves the live {@link BlessingProfile} for {@code player} via {@link MasteryManager}. */
    @Nonnull
    public static BlessingProfile forPlayer(@Nullable Player player) {
        if (player == null) {
            return BlessingProfile.NONE;
        }
        return computeBlessings(MasteryManager.earnedCount(player));
    }

    /** Fast lookup for mana regeneration scaling in {@code PlayerSkillController}. */
    public static double manaRegenMultiplier(@Nullable Player player) {
        return forPlayer(player).manaRegenMultiplier();
    }

    /** Fast lookup for elemental reaction damage scaling in reaction executors/splash/DoT. */
    public static double reactionDamageBonus(@Nullable Player player) {
        return forPlayer(player).reactionDamageBonus();
    }

    /** Applies or removes the transient movement speed modifier idempotently. */
    public static void syncMoveSpeed(@Nonnull ServerPlayer player) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        double target = forPlayer(player).moveSpeedBonus();
        AttributeModifier existing = speed.getModifier(MASTERY_MOVE_SPEED_ID);
        if (Math.abs(target) < 1.0e-9) {
            if (existing != null) {
                speed.removeModifier(MASTERY_MOVE_SPEED_ID);
            }
            return;
        }
        if (existing != null && Math.abs(existing.getAmount() - target) < 1.0e-9) {
            return;
        }
        if (existing != null) {
            speed.removeModifier(MASTERY_MOVE_SPEED_ID);
        }
        speed.addTransientModifier(new AttributeModifier(
                MASTERY_MOVE_SPEED_ID,
                "Duality codex mastery move speed",
                target,
                AttributeModifier.Operation.MULTIPLY_BASE));
    }

    // ===== Forge Event Hooks =====

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            syncMoveSpeed(player);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (event.getEntity() instanceof ServerPlayer newPlayer) {
            syncMoveSpeed(newPlayer);
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            syncMoveSpeed(player);
        }
    }

    @SubscribeEvent
    public static void onMasteryEarned(MasteryEvents.Earned event) {
        if (event.getPlayer() instanceof ServerPlayer player) {
            syncMoveSpeed(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;
        if (player.tickCount % 40 == 0) {
            syncMoveSpeed(player);
        }
    }

    /**
     * Tier 3 (&ge; 9 Masteries): reduces incoming harmful {@link MobEffect} duration by 20%.
     *
     * <p>Because Forge fires {@link MobEffectEvent.Added} before {@code activeEffects.put}, the
     * shortened replacement is scheduled on the server thread via {@code server.execute} behind a
     * {@link ThreadLocal} re-entrancy guard, and never modifies infinite ({@code -1}) effects.</p>
     */
    @SubscribeEvent
    public static void onMobEffectAdded(MobEffectEvent.Added event) {
        if (Boolean.TRUE.equals(APPLYING_REDUCED_EFFECT.get())) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player) || player.level().isClientSide()) {
            return;
        }

        double factor = forPlayer(player).negativeEffectDurationFactor();
        if (factor >= 1.0) {
            return;
        }

        MobEffectInstance incoming = event.getEffectInstance();
        if (incoming == null || incoming.isInfiniteDuration()) {
            return;
        }
        MobEffect effect = incoming.getEffect();
        if (effect == null || effect.getCategory() != MobEffectCategory.HARMFUL) {
            return;
        }

        int originalDuration = incoming.getDuration();
        if (originalDuration <= 1) {
            return;
        }

        int reducedDuration = computeReducedHarmfulDuration(originalDuration, factor);
        if (reducedDuration >= originalDuration) {
            return;
        }

        int amplifier = incoming.getAmplifier();
        boolean ambient = incoming.isAmbient();
        boolean visible = incoming.isVisible();
        boolean showIcon = incoming.showIcon();

        var server = player.getServer();
        if (server == null) {
            return;
        }
        server.execute(() -> {
            if (!player.isAlive() || player.hasDisconnected()) {
                return;
            }
            MobEffectInstance current = player.getEffect(effect);
            if (current == null || current.isInfiniteDuration()) {
                return;
            }
            if (current.getAmplifier() != amplifier || current.getDuration() <= reducedDuration
                    || current.getDuration() > originalDuration) {
                return;
            }

            MobEffectInstance shortened = new MobEffectInstance(
                    effect, reducedDuration, amplifier, ambient, visible, showIcon);
            shortened.setCurativeItems(current.getCurativeItems());

            APPLYING_REDUCED_EFFECT.set(Boolean.TRUE);
            try {
                player.forceAddEffect(shortened, null);
            } finally {
                APPLYING_REDUCED_EFFECT.remove();
            }
        });
    }
}
