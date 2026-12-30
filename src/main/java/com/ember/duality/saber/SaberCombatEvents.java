package com.ember.duality.saber;

import com.ember.duality.Duality;
import com.ember.duality.item.WeaponTargeting;
import com.ember.duality.network.ModNetwork;
import com.ember.duality.registry.DualityConfig;
import com.ember.duality.registry.ModSounds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.ShieldBlockEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.CriticalHitEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Pure-physical combat hooks, ignite cue, hit/passive SFX, and purely cosmetic S2C VFX dispatch
 * for the Zero Sabers (Z Saber &amp; ZX Saber).
 *
 * <p>Strictly outside every elemental and alignment system: zero {@code ElementAPI}, zero
 * {@code ReactionManager}, zero alignment hooks. Primary-target damage scaling and armor bypass
 * mutate the single vanilla {@code playerAttack} event directly; Z Saber's Plasma Cleave guards
 * bystander {@code hurt()} calls with a {@link ThreadLocal} flag to prevent re-entrancy.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class SaberCombatEvents {

    private static final long IGNITE_COOLDOWN_TICKS = 10L;

    private record PendingCrit(int targetId, long gameTime, boolean isCrit) {}
    private record PendingCharge(int targetId, long gameTime, float chargeScale) {}
    private record StackState(int stacks, long expiresAtTick) {}

    private static final Map<UUID, PendingCrit> PENDING_CRIT = new HashMap<>();
    private static final Map<UUID, PendingCharge> PENDING_CHARGE = new HashMap<>();
    private static final Map<UUID, Integer> LAST_SELECTED_SLOT = new HashMap<>();
    private static final Map<UUID, Long> LAST_IGNITE_TICK = new HashMap<>();

    // PersistentData keys so Severed & Tempo survive server restarts cleanly.
    private static final String KEY_TEMPO_STACKS = "duality_saber_tempo_stacks";
    private static final String KEY_TEMPO_EXPIRES = "duality_saber_tempo_expires";
    private static final String KEY_SEVERED_STACKS = "duality_saber_severed_stacks";
    private static final String KEY_SEVERED_EXPIRES = "duality_saber_severed_expires";

    // Z Saber — Emerald Cadence (per-player Tempo stacks).
    private static final Map<UUID, StackState> TEMPO_STATE = new HashMap<>();

    // ZX Saber — Void Severance (per-target Severed marks & Rupture cooldown).
    private static final Map<UUID, StackState> SEVERED_MARKS = new HashMap<>();
    private static final Map<UUID, Long> RUPTURE_COOLDOWN = new HashMap<>();

    // ZX Saber — Counter Edge (per-player guaranteed-crit window & cooldown).
    private static final Map<UUID, Long> COUNTER_EDGE_EXPIRES = new HashMap<>();
    private static final Map<UUID, Long> COUNTER_EDGE_LAST_TICK = new HashMap<>();

    private static final ThreadLocal<Boolean> IN_CLEAVE = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private SaberCombatEvents() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttackEntity(AttackEntityEvent event) {
        if (!DualityConfig.saberEnabled()) return;
        Player player = event.getEntity();
        if (player.level().isClientSide) return;
        if (!(event.getTarget() instanceof LivingEntity target)) return;

        ItemStack mainHand = player.getMainHandItem();
        if (!(mainHand.getItem() instanceof SecretSaberItem)) return;

        // Capture attack strength BEFORE vanilla Player#attack resets attackStrengthTicker.
        float chargeScale = player.getAttackStrengthScale(0.5F);
        PENDING_CHARGE.put(player.getUUID(),
                new PendingCharge(target.getId(), player.level().getGameTime(), chargeScale));
    }

    @SubscribeEvent
    public static void onCriticalHit(CriticalHitEvent event) {
        if (!DualityConfig.saberEnabled()) return;
        Player player = event.getEntity();
        if (player.level().isClientSide) return;
        ItemStack mainHand = player.getMainHandItem();
        if (!(mainHand.getItem() instanceof SecretSaberItem)) return;

        SaberTier tier = SaberTier.of(mainHand);
        long now = player.level().getGameTime();
        boolean vanillaCrit = event.isVanillaCritical();
        boolean counterCrit = false;

        if (tier == SaberTier.BLACK && event.getTarget() instanceof LivingEntity
                && consumeCounterEdge(player.getUUID(), now)) {
            counterCrit = true;
            event.setResult(Event.Result.ALLOW);
            if (!vanillaCrit) {
                // Forge initializes damageModifier to 1.0F when vanillaCritical is false.
                event.setDamageModifier(Math.max(event.getDamageModifier(), 1.5F));
            }
        }

        boolean crit = vanillaCrit || counterCrit || event.getResult() == Event.Result.ALLOW;
        int targetId = event.getTarget() != null ? event.getTarget().getId() : -1;
        PENDING_CRIT.put(player.getUUID(), new PendingCrit(targetId, now, crit));

        if (crit && tier.critDamageMultiplier() > 1.0F) {
            event.setDamageModifier(event.getDamageModifier() * tier.critDamageMultiplier());
        }
    }

    @SubscribeEvent
    public static void onShieldBlock(ShieldBlockEvent event) {
        if (!DualityConfig.saberEnabled()) return;
        if (!(event.getEntity() instanceof Player player)) return;
        if (player.level().isClientSide) return;
        if (!isHoldingZxSaber(player)) return;
        grantCounterEdge(player, player.level().getGameTime());
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLivingHurt(LivingHurtEvent event) {
        if (!DualityConfig.saberEnabled()) return;
        LivingEntity target = event.getEntity();
        Level level = target.level();
        if (level.isClientSide) return;

        long now = level.getGameTime();

        // Victim-side ZX Saber: Void Deflect 14t window halves any incoming direct/ranged hit and grants Counter Edge.
        if (target instanceof Player victim
                && event.getAmount() > 0.0F
                && event.getSource().getDirectEntity() != null
                && isHoldingZxSaber(victim)) {
            long deflectUntil = victim.getPersistentData().getLong(SecretSaberItem.KEY_VOID_DEFLECT_UNTIL);
            if (deflectUntil > now) {
                victim.getPersistentData().remove(SecretSaberItem.KEY_VOID_DEFLECT_UNTIL);
                event.setAmount(event.getAmount() * 0.5F);
            }
            grantCounterEdge(victim, now);
        }

        if (Boolean.TRUE.equals(IN_CLEAVE.get())) return;
        if (!(event.getSource().getEntity() instanceof Player player)) return;
        if (event.getSource().getDirectEntity() != player) return;

        ItemStack mainHand = player.getMainHandItem();
        if (!(mainHand.getItem() instanceof SecretSaberItem)) return;

        SaberTier tier = SaberTier.of(mainHand);
        UUID playerId = player.getUUID();
        UUID targetId = target.getUUID();

        // Consume matching crit & charge snapshots captured earlier in this same Player#attack.
        PendingCrit pendingCrit = PENDING_CRIT.remove(playerId);
        boolean isCrit = pendingCrit != null
                && pendingCrit.targetId() == target.getId()
                && now - pendingCrit.gameTime() <= 1L
                && pendingCrit.isCrit();

        PendingCharge pendingCharge = PENDING_CHARGE.remove(playerId);
        float chargeScale = (pendingCharge != null
                && pendingCharge.targetId() == target.getId()
                && now - pendingCharge.gameTime() <= 1L)
                ? pendingCharge.chargeScale()
                : 0.0F;
        boolean fullCharge = chargeScale >= SaberTier.FULL_CHARGE_THRESHOLD;

        float incoming = event.getAmount();
        if (incoming <= 0.0F) return;

        float bypassFraction = tier.armorBypassFraction();
        byte fxType = SaberHitVfxPacket.FX_HIT;
        boolean triggeredCleave = false;
        boolean triggeredRupture = false;

        if (tier == SaberTier.GREEN) {
            // Emerald Cadence: full-charge hits build Tempo (persisted on PersistentData, max 3, 80 ticks).
            if (fullCharge) {
                int currentTempo = activeStacksPersistent(player, KEY_TEMPO_STACKS, KEY_TEMPO_EXPIRES, TEMPO_STATE, playerId, now);
                int nextTempo = currentTempo + 1;
                if (nextTempo >= SaberTier.TEMPO_MAX_STACKS) {
                    clearStacksPersistent(player, KEY_TEMPO_STACKS, KEY_TEMPO_EXPIRES, TEMPO_STATE, playerId);
                    incoming += SaberTier.CLEAVE_BONUS_DAMAGE;
                    fxType = SaberHitVfxPacket.FX_CLEAVE_Z;
                    triggeredCleave = true;
                } else {
                    putStacksPersistent(player, KEY_TEMPO_STACKS, KEY_TEMPO_EXPIRES, TEMPO_STATE, playerId,
                            nextTempo, now + SaberTier.TEMPO_DURATION_TICKS);
                }
            }
        } else {
            // Void Severance: persisted Severed marks grant +6% physical damage each (+18% at 3).
            int currentMarks = activeStacksPersistent(target, KEY_SEVERED_STACKS, KEY_SEVERED_EXPIRES, SEVERED_MARKS, targetId, now);
            if (currentMarks > 0) {
                incoming *= (1.0F + SaberTier.SEVERED_DAMAGE_PER_STACK * currentMarks);
            }

            long lastRupture = target.getPersistentData().getLong("duality_saber_rupture_cd");
            boolean ruptureReady = lastRupture == 0L || now - lastRupture >= SaberTier.RUPTURE_COOLDOWN_TICKS;

            if (isCrit && currentMarks >= SaberTier.SEVERED_MAX_STACKS && ruptureReady) {
                // Zero-Point Rupture: consume 3 marks, deal capped max-HP bonus, 30% bypass, break guard.
                clearStacksPersistent(target, KEY_SEVERED_STACKS, KEY_SEVERED_EXPIRES, SEVERED_MARKS, targetId);
                target.getPersistentData().putLong("duality_saber_rupture_cd", now);
                RUPTURE_COOLDOWN.put(targetId, now);
                incoming += SaberTier.computeRuptureDamage(target.getMaxHealth());
                bypassFraction = SaberTier.RUPTURE_ARMOR_BYPASS;
                if (target instanceof Player targetPlayer && targetPlayer.isBlocking()) {
                    targetPlayer.disableShield(true);
                } else if (target.isBlocking()) {
                    target.stopUsingItem();
                }
                fxType = SaberHitVfxPacket.FX_RUPTURE_ZX;
                triggeredRupture = true;
            } else if (isCrit || fullCharge) {
                int nextMarks = Math.min(SaberTier.SEVERED_MAX_STACKS, currentMarks + 1);
                putStacksPersistent(target, KEY_SEVERED_STACKS, KEY_SEVERED_EXPIRES, SEVERED_MARKS, targetId,
                        nextMarks, now + SaberTier.SEVERED_DURATION_TICKS);
            }
        }

        // Pure physical armor-bypass bonus cut (single vanilla playerAttack event, zero re-entrancy).
        float armor = target.getArmorValue();
        float toughness = (float) target.getAttributeValue(Attributes.ARMOR_TOUGHNESS);
        if (incoming > 0.0F && armor > 0.0F) {
            float afterArmor = CombatRules.getDamageAfterAbsorb(incoming, armor, toughness);
            float bonus = SaberTier.computeArmorBypassBonusPreArmor(incoming, afterArmor, armor, bypassFraction);
            if (bonus > 0.0F) {
                incoming += bonus;
            }
        }

        event.setAmount(incoming);
        if (event.getAmount() <= 0.0F) return;

        if (triggeredCleave) {
            applyPlasmaCleave(player, target, level);
        }

        double hitY = target.getY() + target.getBbHeight() * 0.55D;
        float pitch = 0.94F + level.random.nextFloat() * 0.12F;
        if (triggeredRupture) {
            level.playSound(null, target.getX(), hitY, target.getZ(),
                    ModSounds.SABER_RUPTURE_ZX.get(), SoundSource.PLAYERS, 1.0F, pitch);
        } else if (triggeredCleave) {
            level.playSound(null, target.getX(), hitY, target.getZ(),
                    ModSounds.SABER_CLEAVE_Z.get(), SoundSource.PLAYERS, 0.95F, pitch);
        } else if (isCrit) {
            level.playSound(null, target.getX(), hitY, target.getZ(),
                    ModSounds.SABER_CRIT.get(), SoundSource.PLAYERS, 0.95F, pitch);
        } else {
            level.playSound(null, target.getX(), hitY, target.getZ(),
                    tier == SaberTier.BLACK
                            ? ModSounds.SABER_HIT_ZX.get()
                            : ModSounds.SABER_HIT_Z.get(),
                    SoundSource.PLAYERS, 0.85F, pitch);
        }

        SaberHitVfxPacket packet = new SaberHitVfxPacket(
                target.getX(), hitY, target.getZ(),
                player.getYRot(), player.getXRot(),
                (byte) tier.ordinal(), isCrit, fxType);
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> target), packet);
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide) return;

        UUID victimId = victim.getUUID();
        SEVERED_MARKS.remove(victimId);
        RUPTURE_COOLDOWN.remove(victimId);

        if (!DualityConfig.saberEnabled()) return;
        // Phase Step (Z Saber): killing an enemy grants Speed I (+20%) for 40 ticks (2s).
        if (event.getSource().getEntity() instanceof Player killer
                && event.getSource().getDirectEntity() == killer) {
            ItemStack mainHand = killer.getMainHandItem();
            if (mainHand.getItem() instanceof SecretSaberItem
                    && SaberTier.of(mainHand) == SaberTier.GREEN) {
                killer.addEffect(new MobEffectInstance(
                        MobEffects.MOVEMENT_SPEED,
                        SaberTier.PHASE_STEP_DURATION_TICKS,
                        0, false, true, true));
            }
        }
    }

    @SubscribeEvent
    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide) return;
        UUID id = event.getEntity().getUUID();
        SEVERED_MARKS.remove(id);
        RUPTURE_COOLDOWN.remove(id);
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;
        if (!DualityConfig.saberEnabled()) return;

        UUID id = player.getUUID();
        int currentSlot = player.getInventory().selected;
        Integer previousSlot = LAST_SELECTED_SLOT.put(id, currentSlot);
        if (previousSlot == null || previousSlot == currentSlot) return;

        ItemStack held = player.getMainHandItem();
        if (!(held.getItem() instanceof SecretSaberItem)) return;

        long now = player.level().getGameTime();
        Long lastIgnite = LAST_IGNITE_TICK.get(id);
        if (lastIgnite != null && now - lastIgnite < IGNITE_COOLDOWN_TICKS) return;

        LAST_IGNITE_TICK.put(id, now);
        SaberTier tier = SaberTier.of(held);
        float pitch = tier == SaberTier.BLACK ? 0.90F : 1.02F;
        player.level().playSound(null, player.getX(), player.getY() + player.getBbHeight() * 0.6D,
                player.getZ(), ModSounds.SABER_IGNITE.get(), SoundSource.PLAYERS, 0.60F, pitch);
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Player player = event.getEntity();
        UUID id = player.getUUID();
        PENDING_CRIT.remove(id);
        PENDING_CHARGE.remove(id);
        LAST_SELECTED_SLOT.remove(id);
        LAST_IGNITE_TICK.remove(id);
        TEMPO_STATE.remove(id);
        COUNTER_EDGE_EXPIRES.remove(id);
        COUNTER_EDGE_LAST_TICK.remove(id);
        SEVERED_MARKS.remove(id);
        RUPTURE_COOLDOWN.remove(id);
        SecretSaberItem.clearSwingCooldown(player);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        PENDING_CRIT.clear();
        PENDING_CHARGE.clear();
        LAST_SELECTED_SLOT.clear();
        LAST_IGNITE_TICK.clear();
        TEMPO_STATE.clear();
        SEVERED_MARKS.clear();
        RUPTURE_COOLDOWN.clear();
        COUNTER_EDGE_EXPIRES.clear();
        COUNTER_EDGE_LAST_TICK.clear();
        IN_CLEAVE.remove();
    }

    private static void applyPlasmaCleave(Player player, LivingEntity primaryTarget, Level level) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        double range = SaberTier.CLEAVE_RANGE;
        double rangeSqr = range * range;
        AABB sweepBox = player.getBoundingBox().inflate(range);

        List<LivingEntity> candidates = new ArrayList<>();
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, sweepBox)) {
            if (!isValidCleaveTarget(player, primaryTarget, entity)) continue;
            Vec3 center = entity.position().add(0.0D, entity.getBbHeight() * 0.5D, 0.0D);
            Vec3 delta = center.subtract(eye);
            double distSqr = delta.lengthSqr();
            if (distSqr < 1.0e-6D || distSqr > rangeSqr) continue;
            if (delta.normalize().dot(look) <= SaberTier.CLEAVE_DOT_THRESHOLD) continue;
            candidates.add(entity);
        }

        if (candidates.isEmpty()) return;
        candidates.sort(Comparator.comparingDouble(e -> e.distanceToSqr(player)));

        int limit = Math.min(SaberTier.CLEAVE_MAX_TARGETS, candidates.size());
        IN_CLEAVE.set(Boolean.TRUE);
        try {
            for (int i = 0; i < limit; i++) {
                LivingEntity bystander = candidates.get(i);
                float base = SaberTier.CLEAVE_BONUS_DAMAGE;
                float armor = bystander.getArmorValue();
                float toughness = (float) bystander.getAttributeValue(Attributes.ARMOR_TOUGHNESS);
                float amount = base;
                if (armor > 0.0F) {
                    float after = CombatRules.getDamageAfterAbsorb(base, armor, toughness);
                    amount += SaberTier.computeArmorBypassBonusPreArmor(
                            base, after, armor, SaberTier.CLEAVE_ARMOR_BYPASS);
                }
                bystander.hurt(player.damageSources().playerAttack(player), amount);
            }
        } finally {
            IN_CLEAVE.remove();
        }
    }

    private static boolean isValidCleaveTarget(Player player, LivingEntity primaryTarget, LivingEntity candidate) {
        if (candidate == primaryTarget || !candidate.isAttackable()) return false;
        return WeaponTargeting.isHostile(player, candidate);
    }

    private static int activeStacksPersistent(LivingEntity holder, String stackKey, String expireKey,
                                              Map<UUID, StackState> cache, UUID id, long now) {
        CompoundTag tag = holder.getPersistentData();
        if (tag.contains(stackKey) && tag.contains(expireKey)) {
            long exp = tag.getLong(expireKey);
            if (now >= exp) {
                clearStacksPersistent(holder, stackKey, expireKey, cache, id);
                return 0;
            }
            return tag.getInt(stackKey);
        }
        return activeStacks(cache, id, now);
    }

    private static void putStacksPersistent(LivingEntity holder, String stackKey, String expireKey,
                                            Map<UUID, StackState> cache, UUID id, int stacks, long expiresAt) {
        CompoundTag tag = holder.getPersistentData();
        tag.putInt(stackKey, stacks);
        tag.putLong(expireKey, expiresAt);
        cache.put(id, new StackState(stacks, expiresAt));
    }

    private static void clearStacksPersistent(LivingEntity holder, String stackKey, String expireKey,
                                              Map<UUID, StackState> cache, UUID id) {
        CompoundTag tag = holder.getPersistentData();
        tag.remove(stackKey);
        tag.remove(expireKey);
        cache.remove(id);
    }

    private static int activeStacks(Map<UUID, StackState> map, UUID id, long now) {
        StackState state = map.get(id);
        if (state == null) return 0;
        if (now >= state.expiresAtTick()) {
            map.remove(id);
            return 0;
        }
        return state.stacks();
    }

    private static boolean isHoldingZxSaber(Player player) {
        return isZxSaber(player.getMainHandItem()) || isZxSaber(player.getOffhandItem());
    }

    private static boolean isZxSaber(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof SecretSaberItem
                && SaberTier.of(stack) == SaberTier.BLACK;
    }

    private static void grantCounterEdge(Player player, long now) {
        UUID playerId = player.getUUID();
        Long last = COUNTER_EDGE_LAST_TICK.get(playerId);
        if (last != null && now - last < SaberTier.COUNTER_EDGE_COOLDOWN_TICKS) return;
        COUNTER_EDGE_LAST_TICK.put(playerId, now);
        COUNTER_EDGE_EXPIRES.put(playerId, now + SaberTier.COUNTER_EDGE_WINDOW_TICKS);
        // Counter Edge VFX/SFX cue so the 1.2s guaranteed-crit window is unmistakable.
        player.level().playSound(null, player.getX(), player.getY() + player.getBbHeight() * 0.6D,
                player.getZ(), ModSounds.SABER_CRIT.get(), SoundSource.PLAYERS, 0.85F, 1.55F);
        if (player instanceof ServerPlayer serverPlayer) {
            ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> serverPlayer),
                    new SaberHitVfxPacket(player.getX(), player.getY() + player.getBbHeight() * 0.55D,
                            player.getZ(), player.getYRot(), player.getXRot(),
                            (byte) SaberTier.BLACK.ordinal(), true, SaberHitVfxPacket.FX_HIT));
        }
    }

    private static boolean consumeCounterEdge(UUID playerId, long now) {
        Long expires = COUNTER_EDGE_EXPIRES.get(playerId);
        if (expires == null) return false;
        if (now >= expires) {
            COUNTER_EDGE_EXPIRES.remove(playerId);
            return false;
        }
        COUNTER_EDGE_EXPIRES.remove(playerId);
        return true;
    }
}
