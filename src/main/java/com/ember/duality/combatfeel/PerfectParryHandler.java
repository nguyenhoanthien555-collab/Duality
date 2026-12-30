package com.ember.duality.combatfeel;

import com.ember.duality.Duality;
import com.ember.duality.balance.BalanceManager;
import com.ember.duality.registry.DualityConfig;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.UseAnim;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.ShieldBlockEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The single gameplay authority on what is and is not a Perfect Parry — the first and only caller of
 * {@link CombatFeelAPI#triggerPerfectParry}, whose events, renderer, sound and profile have sat
 * registered and untriggered since the framework landed.
 *
 * <p>The verb is the vanilla shield raise (AD1): no new keybind, no packet, no client input. A block
 * that begins within {@link ParryRules#DEFAULT_WINDOW_TICKS} of the incoming hit is a parry — the
 * skill is <em>when</em> you raise, not what you press. The window arithmetic is
 * {@link ParryRules#isParry}; this class owns only the event plumbing and never re-derives the rule.
 *
 * <p>What vanilla already does for any blocked hit, and what the parry therefore inherits rather
 * than re-implements: the defender takes no damage and no knockback, and the melee attacker is
 * bounced 0.5 by {@code blockUsingShield}. The parry adds four things on top — the window rule
 * itself, a brief attacker stagger (movement slow, and an attack-charge reset for player attackers),
 * the gauge pull ({@link BalanceManager#onPerfectParry}: toward center, relic holders only), and the
 * CombatFeel trigger so the client flash and sound fire.
 *
 * <p>Per-player state is two tick maps in the {@code AlignmentManager} cache-lifecycle pattern:
 * written on the server thread, removed on logout, never keyed by anything but UUID.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class PerfectParryHandler {

    /** Game tick each player's current shield raise started. Absent means no raise was recorded. */
    private static final Map<UUID, Long> SHIELD_RAISE_TICK = new ConcurrentHashMap<>();

    /** Game tick each player last landed a parry. Absent means never. */
    private static final Map<UUID, Long> LAST_PARRY_TICK = new ConcurrentHashMap<>();

    private PerfectParryHandler() {
    }

    // ------------------------------------------------------------------
    // Raising
    // ------------------------------------------------------------------

    /**
     * Record when the shield starts rising. {@code LivingEntityUseItemEvent.Start} fires on both
     * logical sides; only the server's copy is kept, because the parry decision is
     * server-authoritative.
     *
     * <p>{@link UseAnim#BLOCK} rather than an {@code instanceof ShieldItem} check, so modded
     * shields and any blocking item get the same verb. A re-raise overwrites the previous tick:
     * only the raise in progress can be a parry window.
     */
    @SubscribeEvent
    public static void onItemUseStart(LivingEntityUseItemEvent.Start event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (event.getItem().getUseAnimation() != UseAnim.BLOCK) return;

        SHIELD_RAISE_TICK.put(player.getUUID(), player.level().getGameTime());
    }

    // ------------------------------------------------------------------
    // The parry
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onShieldBlock(ShieldBlockEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        long now = player.level().getGameTime();
        long raiseTick = SHIELD_RAISE_TICK.getOrDefault(player.getUUID(), ParryRules.NO_RAISE);
        long lastParryTick = LAST_PARRY_TICK.getOrDefault(player.getUUID(), ParryRules.NEVER_PARRIED);
        int windowTicks = DualityConfig.parryWindowTicks.get();
        int cooldownTicks = DualityConfig.parryCooldownTicks.get();
        if (player.getUseItem().getItem() instanceof com.ember.duality.item.VoidforgedAegisItem) {
            windowTicks = Math.max(windowTicks, ParryRules.DEFAULT_WINDOW_TICKS)
                    + com.ember.duality.item.VoidforgedAegisItem.AEGIS_PARRY_WINDOW_BONUS_TICKS;
            cooldownTicks = Math.min(cooldownTicks,
                    com.ember.duality.item.VoidforgedAegisItem.AEGIS_PARRY_COOLDOWN_TICKS);
        }
        if (!ParryRules.isParry(raiseTick, now, lastParryTick, windowTicks, cooldownTicks)) {
            return;
        }

        // A parry negates everything the block can negate. Vanilla already blocks the full amount
        // here; pinning it against getOriginalBlockedDamage() makes the contract explicit rather
        // than inherited, so no other handler trimming the blocked amount can quietly turn a parry
        // into a partial one.
        event.setBlockedDamage(event.getOriginalBlockedDamage());

        staggerAttacker(event);
        LAST_PARRY_TICK.put(player.getUUID(), now);

        // The gauge steadies before the parry is broadcast, so anything listening to the event
        // (A3 weapon passives) reads the post-pull gauge, not the pre-parry one.
        BalanceManager.onPerfectParry(player);

        CombatFeelContext ctx = CombatFeelContext.builder()
                .player(player)
                .sourceEntity(attacker(event))
                .damage(event.getOriginalBlockedDamage())
                .blocked(true)
                .parried(true)
                .perfectTiming(true)
                .build();
        CombatFeelAPI.triggerPerfectParry(player, ctx);
    }

    /**
     * The parried attacker falters: a movement slow for any living attacker, and — for player
     * attackers, who are the ones with an attack charge to lose — a reset of it. One beat of
     * breathing room, deliberately not a stun: no silence, no disarm, no knockback beyond the 0.5
     * bounce vanilla already applied.
     */
    private static void staggerAttacker(ShieldBlockEvent event) {
        if (!(event.getDamageSource().getEntity() instanceof LivingEntity attacker)) return;

        attacker.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                DualityConfig.parryStaggerTicks.get(), 2));
        if (attacker instanceof Player attackingPlayer) {
            attackingPlayer.resetAttackStrengthTicker();
        }
    }

    private static LivingEntity attacker(ShieldBlockEvent event) {
        return event.getDamageSource().getEntity() instanceof LivingEntity living
                ? living : null;
    }

    // ------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------

    /** The AlignmentManager cleanup pattern: a departing player leaves no ticks behind. */
    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID pid = event.getEntity().getUUID();
        SHIELD_RAISE_TICK.remove(pid);
        LAST_PARRY_TICK.remove(pid);
    }
}
