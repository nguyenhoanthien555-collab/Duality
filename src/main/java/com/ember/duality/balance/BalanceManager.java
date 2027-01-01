package com.ember.duality.balance;

import com.ember.duality.Duality;
import com.ember.duality.boss.ArbiterAttackEngine;
import com.ember.duality.capability.DualityCapability;
import com.ember.duality.combatfeel.ParryRules;
import com.ember.duality.network.ModNetwork;
import com.ember.duality.network.BalanceBreakEffectPacket;
import com.ember.duality.registry.DualityConfig;
import com.ember.duality.registry.ModSounds;
import com.ember.duality.state.DualityState;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.List;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class BalanceManager {

    private static final UUID OVERLOAD_SPEED_ID = UUID.fromString("a1b2c3d4-e5f6-7890-abcd-ef1234567890");
    private static final UUID PERFECT_SPEED_ID = UUID.fromString("b2c3d4e5-f6a7-8901-bcde-f12345678901");
    private static final UUID PERFECT_ATK_SPEED_ID = UUID.fromString("c3d4e5f6-a7b8-9012-cdef-123456789012");
    private static final UUID PERFECT_DMG_ID = UUID.fromString("d4e5f6a7-b8c9-0123-defa-234567890123");

    @SubscribeEvent
    public static void onPlayerLoggedOut(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            clearAllModifiers(player);
        }
    }

    // ---- Tick: decay, timer, modifiers, sync ----
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;

        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            if (!data.hasRelicEquipped()) {
                clearAllModifiers(player);
                return;
            }

            long now = player.level().getGameTime();
            long lastCombat = data.getLastCombatTime();
            long lastDamage = data.getLastDamageTime();
            boolean inCombat = (now - lastCombat) < 100 || (now - lastDamage) < 100;

            // State-dependent drift: ONLY during combat, pulled toward player's state.
            // Inside the Threshold the Arbiter's presence destabilizes the Relic (doc 09 §7.1):
            // drift runs 1.5× normal. Under Balance Inversion the pull direction reverses —
            // Holy drifts toward Dark and Unholy toward Light — until the inversion ends. Both
            // are per-tick queries against the live fight, so leaving the arena or ending the
            // encounter restores honest drift with nothing to clean up. The multiplier rides
            // perSecond rather than the step, so the interval quantization is the drift loop's
            // own pre-existing behavior (3.0/s config realizes 20/7 ticks; 1.5× realizes 20/4).
            BalanceZone zone = data.getBalanceZone();
            if (inCombat && zone != BalanceZone.PERFECT_BALANCE && data.getActiveState() != null) {
                double perSecond = DualityConfig.balanceDecayPerSecond.get()
                        * ArbiterAttackEngine.arenaDriftMultiplierFor(player);
                int interval = Math.max(1, (int) Math.round(20.0 / perSecond));
                if (player.tickCount % interval == 0) {
                    var st = data.getActiveState();
                    int targetDir = (st == DualityState.HOLY) ? 1 : -1;
                    if (ArbiterAttackEngine.isInversionActive(player)) {
                        targetDir = -targetDir;
                    }
                    int curDir = Integer.compare(data.getBalance(), 0);
                    if (curDir != targetDir) {
                        data.addBalance(curDir * -1);
                    } else if (Math.abs(data.getBalance()) < 100) {
                        data.addBalance(targetDir);
                    }
                }
            }

            // Perfect Balance timer (during combat, not in break window)
            if (zone == BalanceZone.PERFECT_BALANCE && inCombat && !data.isBalanceBreakActive()) {
                data.setBalanceBreakTimer(data.getBalanceBreakTimer() + 1);
                if (data.getBalanceBreakTimer() >= DualityConfig.balanceBreakRequiredTicks.get()) {
                    triggerBalanceBreak(player, data);
                }
                // First time entering perfect balance zone
                if (data.getBalanceBreakTimer() == 1) {
                    data.setRelicPerfectCount(data.getRelicPerfectCount() + 1);
                    MinecraftForge.EVENT_BUS.post(new BalanceStateEvents.PerfectBalanceFirst(player));
                }
            } else if (!data.isBalanceBreakActive()) {
                data.setBalanceBreakTimer(0);
            }

            // Balance Break window expiry — timer counts up from 0 after break triggers
            if (data.isBalanceBreakActive()) {
                data.setBalanceBreakTimer(data.getBalanceBreakTimer() + 1);
                if (data.getBalanceBreakTimer() > DualityConfig.balanceBreakWindowTicks.get()) {
                    data.setBalanceBreakActive(false);
                    data.setBalanceBreakTimer(0);
                }
            }

            // Apply attribute modifiers
            applyBalanceModifiers(player, zone);

            // Overload pulse sound + whisper
            if ((zone == BalanceZone.LIGHT_OVERLOAD || zone == BalanceZone.DARK_OVERLOAD)
                    && player.tickCount % 40 == 0) {
                player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                        ModSounds.OVERLOAD_PULSE.get(), SoundSource.PLAYERS, 0.4F, 0.5F);
                if (player.tickCount % 120 == 0) { // Whisper every 6 seconds
                    MinecraftForge.EVENT_BUS.post(new BalanceStateEvents.Overload(player, zone.name()));
                }
            }

            // Perfect balance ambient
            if (zone == BalanceZone.PERFECT_BALANCE && inCombat && player.tickCount % 60 == 0) {
                player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                        ModSounds.PERFECT_BALANCE_AMBIENT.get(), SoundSource.PLAYERS, 0.15F, 1.8F);
            }

            // Periodic sync
            int interval = inCombat ? 10 : 40;
            if (player.tickCount % interval == 0) {
                ModNetwork.syncBalance(player, data, inCombat);
            }
        });
    }

    // ---- Attack: shift balance, overload scaling ----
    @SubscribeEvent
    public static void onPlayerAttack(LivingHurtEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;

        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            if (!data.hasRelicEquipped()) return;

            DualityState state = data.getActiveState();
            if (state == null) return;

            int oldBalance = data.getBalance();
            int delta = DualityConfig.balanceAttackDelta.get();
            if (state == DualityState.HOLY) data.addBalance(delta);
            else data.addBalance(-delta);

            // Overload damage scaling & life steal
            BalanceZone zone = data.getBalanceZone();
            float dmg = event.getAmount();
            if (zone == BalanceZone.LIGHT_OVERLOAD && state == DualityState.HOLY) {
                dmg *= DualityConfig.overloadDmgMultiplier.get().floatValue(); // +25% holy output
            } else if (zone == BalanceZone.LIGHT_OVERLOAD && state == DualityState.UNHOLY) {
                dmg *= DualityConfig.overloadDmgPenalty.get().floatValue();
            } else if (zone == BalanceZone.DARK_OVERLOAD && state == DualityState.UNHOLY) {
                dmg *= 1.40f; // +40% high offensive power
                player.heal(dmg * 0.25f); // 25% life steal on dark overload hit
            } else if (zone == BalanceZone.DARK_OVERLOAD && state == DualityState.HOLY) {
                dmg *= DualityConfig.overloadDmgPenalty.get().floatValue();
            }
            event.setAmount(dmg);

            // Sync on threshold crossing
            if (crossedThreshold(oldBalance, data.getBalance())) {
                ModNetwork.syncBalance(player, data, true);
            }
        });
    }

    // ---- Kill: shift balance ----
    @SubscribeEvent
    public static void onPlayerKill(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;

        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            if (!data.hasRelicEquipped()) return;
            DualityState state = data.getActiveState();
            if (state == null) return;

            int delta = DualityConfig.balanceKillDelta.get();
            if (state == DualityState.HOLY) data.addBalance(delta);
            else data.addBalance(-delta);

            long now = player.level().getGameTime();
            ModNetwork.syncBalance(player, data, (now - data.getLastCombatTime()) < 100);
        });
    }

    // ---- Player hurt: push toward center + Overload vulnerability ----
    @SubscribeEvent
    public static void onPlayerHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        // A fully negated hit — a perfect parry, a complete shield block — still fires this
        // event with amount 0 on its way out of the hurt pipeline. Nothing landed, so the
        // gauge must not move: the parry's own steadying pull is the reward, and a blocked
        // hit pushing toward center on top of it pays twice for one block.
        if (event.getAmount() <= 0) return;

        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            if (!data.hasRelicEquipped()) return;

            // Overload tradeoff: Light Overload instability increases incoming damage by +15%
            BalanceZone zone = data.getBalanceZone();
            if (zone == BalanceZone.LIGHT_OVERLOAD) {
                event.setAmount(event.getAmount() * 1.15f);
            }

            int delta = DualityConfig.balanceHurtDelta.get();
            if (data.getBalance() > 0) data.addBalance(-delta);
            else if (data.getBalance() < 0) data.addBalance(delta);

            long now = player.level().getGameTime();
            ModNetwork.syncBalance(player, data, (now - data.getLastCombatTime()) < 100);
        });
    }

    // ---- Called from StateSwitchPacket ----
    public static void onStateSwitch(ServerPlayer player) {
        // Posted for every switch, before the gauge moves: the Arbiter fight treats a switch as
        // both a defensive verb (§7.2 state matching) and an inversion-breaker (D7), and those
        // systems listen rather than poll.
        MinecraftForge.EVENT_BUS.post(new BalanceStateEvents.StateSwitched(player));
        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            if (!data.hasRelicEquipped()) return;
            int delta = DualityConfig.balanceSwitchDelta.get();
            if (data.getActiveState() == DualityState.HOLY) data.addBalance(delta);
            else data.addBalance(-delta);
            applyBalanceModifiers(player, data.getBalanceZone());
            long now = player.level().getGameTime();
            ModNetwork.syncBalance(player, data, (now - data.getLastCombatTime()) < 100);
        });
    }

    // ---- Called from PerfectParryHandler ----

    /**
     * A perfect parry steadies the wielder (A2): the gauge is pulled toward center by the
     * configured amount, stopping at center and never overshooting it.
     *
     * <p>The parry also refreshes the combat clock itself. A fully negated hit never reaches the
     * hurt pipeline, so the damage hook that normally stamps {@code lastCombatTime} never fires for
     * one — without this, parrying well would read as <em>leaving</em> combat, and the state drift
     * and Perfect Balance timer would stall out mid-fight. The pull is the reward; the clock is
     * what keeps the fight a fight.
     */
    public static void onPerfectParry(ServerPlayer player) {
        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            if (!data.hasRelicEquipped()) return;

            data.setLastCombatTime(player.level().getGameTime());

            int newBalance = ParryRules.pullTowardCenter(
                    data.getBalance(), DualityConfig.parryBalancePull.get());
            if (newBalance == data.getBalance()) return;   // already centered (or pull disabled)
            data.setBalance(newBalance);

            ModNetwork.syncBalance(player, data, true);
        });
    }

    // ---- Equinox Slash ----
    public static void executeEquinoxSlash(ServerPlayer player) {
        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            if (!data.hasRelicEquipped()) return;
            long now = player.level().getGameTime();
            if (now < data.getEquinoxCooldownEnd()) return;
            if (!data.isBalanceBreakActive()) return;

            int absBalance = Math.abs(data.getBalance());
            float base = DualityConfig.equinoxBaseDamage.get().floatValue();
            float per10 = DualityConfig.equinoxDamagePer10Balance.get().floatValue();
            float totalDmg = base + (absBalance / 10.0f) * per10;

            // Consume gauge BEFORE dealing damage so overload scaling does not apply
            data.setBalance(0);
            data.setBalanceBreakActive(false);
            data.setBalanceBreakTimer(0);
            data.setEquinoxCooldownEnd(now + DualityConfig.equinoxCooldownTicks.get());

            double radius = DualityConfig.equinoxRadius.get();
            AABB area = player.getBoundingBox().inflate(radius);
            List<LivingEntity> targets = player.level().getEntitiesOfClass(LivingEntity.class, area,
                    e -> e != player && e.isAlive());
            for (LivingEntity target : targets) {
                target.hurt(player.level().damageSources().magic(), totalDmg);
            }

            // Sound
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                    ModSounds.EQUINOX_SLASH.get(), SoundSource.PLAYERS, 1.0F, 1.0F);

            // Particles — throttled
            for (int i = 0; i < 24; i++) {
                double a = Math.PI * 2 * i / 24;
                double r = radius;
                player.serverLevel().sendParticles(ParticleTypes.END_ROD,
                        player.getX() + Math.cos(a) * r, player.getY() + 0.5, player.getZ() + Math.sin(a) * r,
                        1, 0, 0.15, 0, 0);
                player.serverLevel().sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                        player.getX() + Math.cos(a) * r, player.getY() + 0.5, player.getZ() + Math.sin(a) * r,
                        1, 0, 0.15, 0, 0);
            }
            for (int i = 0; i < 12; i++) {
                double a = Math.PI * 2 * i / 12;
                double r = radius * 0.6;
                player.serverLevel().sendParticles(ParticleTypes.FIREWORK,
                        player.getX() + Math.cos(a) * r, player.getY() + 0.3, player.getZ() + Math.sin(a) * r,
                        1, 0, 0.1, 0, 0);
            }

            ModNetwork.syncBalance(player, data, true);
            MinecraftForge.EVENT_BUS.post(new BalanceStateEvents.EquinoxSlash(player));
        });
    }

    // ---- Helpers ----

    private static void triggerBalanceBreak(ServerPlayer player, com.ember.duality.capability.PlayerDualityData data) {
        data.setBalanceBreakActive(true);
        data.setBalanceBreakTimer(0);  // reset to count window duration
        // Notify all players in range
        for (ServerPlayer nearby : player.serverLevel().players()) {
            if (nearby.distanceToSqr(player) < 64 * 64) {
                ModNetwork.CHANNEL.send(
                        PacketDistributor.PLAYER.with(() -> nearby),
                        new BalanceBreakEffectPacket(player.getId()));
            }
        }
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                ModSounds.BALANCE_BREAK.get(), SoundSource.PLAYERS, 0.8F, 1.0F);
        // Server-side particles — throttled
        for (int i = 0; i < 18; i++) {
            double a = Math.PI * 2 * i / 18;
            double r = 3.0;
            player.serverLevel().sendParticles(ParticleTypes.END_ROD,
                    player.getX() + Math.cos(a) * r, player.getY() + 1.0, player.getZ() + Math.sin(a) * r,
                    1, 0, 0.05, 0, 0);
            player.serverLevel().sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                    player.getX() + Math.cos(a) * r, player.getY() + 1.0, player.getZ() + Math.sin(a) * r,
                    1, 0, 0.05, 0, 0);
        }
        data.setRelicBreakCount(data.getRelicBreakCount() + 1);
        ModNetwork.syncBalance(player, data, true);
        MinecraftForge.EVENT_BUS.post(new BalanceStateEvents.BalanceBreak(player));
    }

    private static final UUID DARK_OVERLOAD_HP_ID = UUID.fromString("f5e4d3c2-b1a0-9876-5432-109876543210");

    /**
     * Reconcile the player's attribute modifiers with their current balance zone.
     *
     * <p>Sprint 36: this used to call {@link #clearAllModifiers} and re-add unconditionally, every
     * tick, for every relic-wearing player. Each removal and each addition marks the attribute
     * dirty, so vanilla queued attribute-sync packets to the client roughly twenty times a second
     * per player for modifiers whose values had not changed. MAX_HEALTH was the worst of the five:
     * dropping and restoring the player's maximum health each tick churns the health bar's
     * clamping path continuously.
     *
     * <p>It is now idempotent — a modifier already present with the right value is left completely
     * untouched, and only a genuine zone change writes anything. This mirrors the pattern the
     * element behaviors already use ({@code EarthBehavior.applyModifier} and friends), so there is
     * one reconciliation idiom in the codebase rather than two.
     */
    private static void applyBalanceModifiers(ServerPlayer player, BalanceZone zone) {
        boolean perfect = zone == BalanceZone.PERFECT_BALANCE;
        boolean lightOverload = zone == BalanceZone.LIGHT_OVERLOAD;
        boolean darkOverload = zone == BalanceZone.DARK_OVERLOAD;

        reconcile(player, Attributes.MOVEMENT_SPEED, PERFECT_SPEED_ID,
                "Perfect balance speed",
                perfect ? DualityConfig.perfectMoveSpeedBonus.get() : null);
        reconcile(player, Attributes.ATTACK_SPEED, PERFECT_ATK_SPEED_ID,
                "Perfect balance atk speed",
                perfect ? DualityConfig.perfectAtkSpeedBonus.get() : null);
        reconcile(player, Attributes.ATTACK_DAMAGE, PERFECT_DMG_ID,
                "Perfect balance dmg",
                perfect ? DualityConfig.perfectDmgBonus.get() : null);

        // Both overload zones carry the same speed penalty under the same UUID.
        reconcile(player, Attributes.MOVEMENT_SPEED, OVERLOAD_SPEED_ID,
                (lightOverload ? "Light" : "Dark") + " overload speed penalty",
                (lightOverload || darkOverload) ? -DualityConfig.overloadSpeedPenalty.get() : null);

        reconcile(player, Attributes.MAX_HEALTH, DARK_OVERLOAD_HP_ID,
                "Dark overload health penalty",
                darkOverload ? -4.0 : null); // -2 hearts max HP penalty
    }

    /**
     * Bring a single modifier to the desired state, writing only when something actually differs.
     *
     * @param value the amount the modifier should hold, or null if it should not be present at all
     */
    private static void reconcile(ServerPlayer player, net.minecraft.world.entity.ai.attributes.Attribute attr,
                                  UUID id, String name, Double value) {
        var inst = player.getAttribute(attr);
        if (inst == null) return;

        AttributeModifier existing = inst.getModifier(id);

        if (value == null) {
            if (existing != null) inst.removeModifier(id);
            return;
        }
        if (existing != null && Double.compare(existing.getAmount(), value) == 0) {
            return; // already correct — the common case, and the whole point of this method
        }
        if (existing != null) inst.removeModifier(id);

        AttributeModifier.Operation op = (attr == Attributes.MAX_HEALTH)
                ? AttributeModifier.Operation.ADDITION
                : AttributeModifier.Operation.MULTIPLY_BASE;
        inst.addTransientModifier(new AttributeModifier(id, name, value, op));
    }

    private static void clearAllModifiers(ServerPlayer player) {
        remove(player, Attributes.MOVEMENT_SPEED, OVERLOAD_SPEED_ID);
        remove(player, Attributes.MOVEMENT_SPEED, PERFECT_SPEED_ID);
        remove(player, Attributes.ATTACK_SPEED, PERFECT_ATK_SPEED_ID);
        remove(player, Attributes.ATTACK_DAMAGE, PERFECT_DMG_ID);
        remove(player, Attributes.MAX_HEALTH, DARK_OVERLOAD_HP_ID);
    }

    private static void remove(ServerPlayer player, net.minecraft.world.entity.ai.attributes.Attribute attr, UUID id) {
        var inst = player.getAttribute(attr);
        if (inst != null) inst.removeModifier(id);
    }

    private static boolean crossedThreshold(int oldVal, int newVal) {
        return (oldVal >= -10 && newVal < -10) || (oldVal < -10 && newVal >= -10)
                || (oldVal <= 10 && newVal > 10) || (oldVal > 10 && newVal <= 10)
                || (oldVal < 90 && newVal >= 90) || (oldVal >= 90 && newVal < 90)
                || (oldVal > -90 && newVal <= -90) || (oldVal <= -90 && newVal > -90);
    }
}
