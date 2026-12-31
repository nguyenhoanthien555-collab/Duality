package com.ember.duality.item;

import com.ember.duality.Duality;
import com.ember.duality.capability.DualityCapability;
import com.ember.duality.eclipse.EclipseMartialData;
import com.ember.duality.eclipse.EclipseMartialState;
import com.ember.duality.eclipse.EclipseMartialSyncPacket;
import com.ember.duality.eclipse.EclipseMartialVfxPacket;
import com.ember.duality.eclipse.EclipseSwordQiEntity;
import com.ember.duality.eclipse.EclipseVisualState;
import com.ember.duality.registry.ModSounds;
import com.ember.duality.state.DualityState;
import com.ember.duality.wardendragon.WardenDragonEntity;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Combat &amp; lifecycle event driver for the v3.1.0 Eclipse Blade (2-button Sword-Qi kit).
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class EclipseBladeEvents {

    public static final float HOLY_MAX_PENALTY = 0.10f;
    public static final float UNHOLY_MAX_BONUS = 0.50f;
    public static final double PRESENCE_RADIUS = 6.0;
    public static final int HARVEST_HOLY_CLEANSE = 15;
    public static final float HARVEST_UNHOLY_HEAL = 4f;
    public static final int HARVEST_UNHOLY_CORRUPTION = 5;
    private static final float MAX_CORRUPTION = 100f;

    private EclipseBladeEvents() {}

    // ===== Outgoing Melee Attacks: 4-Hit Combo (+20/+24/+26/+30 Qi), Stage Passives, Crit =====

    @SubscribeEvent
    public static void onAttack(LivingHurtEvent event) {
        if (EclipseBladeItem.isInMartialSkill()) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        if (event.getSource().getDirectEntity() != player) return;
        if (!event.getSource().is(DamageTypes.PLAYER_ATTACK)) return;
        if (event.getSource().is(DualityDamageTypes.TRUE_STRIKE)) return;
        if (!isHoldingBlade(player)) return;

        LivingEntity target = event.getEntity();
        if (!EclipseBladeItem.isDetonatableTarget(player, target)) return;

        ItemStack stack = player.getMainHandItem();
        int stage = LegendaryStage.of(stack);
        boolean holyAspect = (stage >= LegendaryStage.STAGE_ABSOLUTE)
                || (stage == LegendaryStage.STAGE_ADVANCED && LegendaryStage.isHolyBranch(stack));
        boolean unholyAspect = (stage >= LegendaryStage.STAGE_ABSOLUTE)
                || (stage == LegendaryStage.STAGE_ADVANCED && LegendaryStage.isUnholyBranch(stack));

        long now = player.level().getGameTime();
        EclipseMartialState state = EclipseMartialData.read(player);
        boolean hasRelic = EclipseBladeItem.hasRelic(player);

        // 1. Advance 4-hit combo (1 full cycle = +100 Qi = +1 Stack)
        int step = state.recordMeleeComboHit(now, hasRelic);
        float amount = event.getAmount() * EclipseMartialState.comboMultiplier(step);

        // 2. Solar Scorch on Stage II Solar / Stage III
        if (holyAspect) {
            EclipseMartialData.applySolarScorch(target, player, now);
        }

        // 3. Lunar Execute on Combo #4 (<40% HP -> +35% dmg + 3s Slowness II)
        if (step == 3 && unholyAspect && target.getMaxHealth() > 0f
                && (target.getHealth() / target.getMaxHealth()) < EclipseMartialState.LUNAR_EXECUTE_HP_THRESHOLD) {
            amount *= EclipseMartialState.LUNAR_EXECUTE_DMG_MULT;
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                    EclipseMartialState.LUNAR_EXECUTE_SLOW_TICKS, 1, false, true));
        }

        // 4. Stage-scaled Crit (Stage I 5%, Stage II 10%, Stage III 20% for 1.5x)
        float critChance = EclipseBladeItem.statsOf(stack).critChance();
        if (critChance > 0.0f && player.getRandom().nextFloat() < critChance) {
            amount *= EclipseMartialState.ABSOLUTE_CRIT_MULT;
            player.serverLevel().sendParticles(ParticleTypes.CRIT,
                    target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(),
                    6, 0.25, 0.25, 0.25, 0.12);
        }

        // 5. Sát Long (+20% vs Warden Dragon & Warden)
        if (state.isDragonSlayerActive(now) && (target instanceof WardenDragonEntity || target instanceof Warden)) {
            amount *= EclipseMartialState.DRAGON_SLAYER_DMG_MULT;
        }

        // 6. Optional Relic Resonance: Corrupted Edge
        if (hasRelic) {
            var data = player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).orElse(null);
            if (data != null && data.getActiveState() != null) {
                float scale = Mth.clamp(data.getSoulCorruption() / MAX_CORRUPTION, 0f, 1f);
                if (data.getActiveState() == DualityState.UNHOLY) {
                    amount *= (1f + UNHOLY_MAX_BONUS * scale);
                } else {
                    amount *= (1f - HOLY_MAX_PENALTY * scale);
                }
            }
        }

        event.setAmount(amount);

        // 7. Combo slash arc VFX aligned with facing & stage color
        EclipseVisualState visual = EclipseMartialState.visualStateForStack(
                stage, LegendaryStage.isHolyBranch(stack), LegendaryStage.isUnholyBranch(stack));
        EclipseMartialVfxPacket.broadcast(player.serverLevel(),
                player.getX(), player.getY() + 1.15, player.getZ(),
                new EclipseMartialVfxPacket(
                        EclipseMartialVfxPacket.KIND_COMBO_ARC,
                        player.getX(), player.getY() + 1.15, player.getZ(),
                        target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                        player.getYRot(), player.getXRot(), visual, step, 1.0f));

        // 8. Lunar / Stage III melee lifesteal (10%, capped 4 HP)
        if (unholyAspect && amount > 0.0f) {
            player.heal(EclipseMartialState.computeLunarLifesteal(amount, false));
        }

        EclipseMartialData.write(player, state);
        EclipseMartialSyncPacket.sendIfChanged(player, state, now, state.qi(), 0, 0);
    }

    // ===== Incoming Damage: Charge Frontal DR & Stage III Nhật Thực Hộ Mệnh =====

    @SubscribeEvent
    public static void onPlayerHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.level().isClientSide()) return;
        if (!isHoldingBlade(player)) return;
        DamageSource source = event.getSource();
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;

        ItemStack stack = player.getMainHandItem();
        int stage = LegendaryStage.of(stack);
        long now = player.level().getGameTime();
        EclipseMartialState state = EclipseMartialData.read(player);

        // 1. Light 20% frontal DR while charging Vận Công
        if (player.isUsingItem() && player.getUseItem().getItem() instanceof EclipseBladeItem) {
            Vec3 srcPos = source.getSourcePosition();
            if (srcPos == null && source.getEntity() != null) srcPos = source.getEntity().position();
            if (srcPos != null) {
                Vec3 toSrc = srcPos.subtract(player.position());
                Vec3 horizToSrc = new Vec3(toSrc.x, 0.0, toSrc.z);
                Vec3 look = new Vec3(player.getLookAngle().x, 0.0, player.getLookAngle().z);
                if (horizToSrc.lengthSqr() > 1.0e-4 && look.lengthSqr() > 1.0e-4
                        && look.normalize().dot(horizToSrc.normalize()) > 0.0) {
                    event.setAmount(event.getAmount() * (1.0f - EclipseMartialState.CHARGE_FRONTAL_DR));
                }
            }
        }

        // 2. Stage III Nhật Thực Hộ Mệnh (Anti-One-Shot, CD 45s)
        if (EclipseMartialState.triggersAegisSave(stage, player.getHealth(), player.getMaxHealth(),
                event.getAmount(), now, state.aegisSaveCooldownUntilTick())) {
            event.setCanceled(true);
            state.onAegisSaveTriggered(now);
            player.heal(player.getMaxHealth() * EclipseMartialState.AEGIS_HEAL_FRACTION);

            AABB area = player.getBoundingBox().inflate(EclipseMartialState.AEGIS_KNOCKBACK_RADIUS);
            for (LivingEntity hostile : player.level().getEntitiesOfClass(LivingEntity.class, area,
                    e -> WeaponTargeting.isHostile(player, e))) {
                double dx = hostile.getX() - player.getX();
                double dz = hostile.getZ() - player.getZ();
                double len = Math.sqrt(dx * dx + dz * dz);
                if (len > 1.0e-4) {
                    hostile.push((dx / len) * 1.1, 0.35, (dz / len) * 1.1);
                    hostile.hurtMarked = true;
                }
            }

            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                    ModSounds.ECLIPSE_PARRY.get(), SoundSource.PLAYERS, 1.0f, 0.85f);
            EclipseBladeItem.sendBurstPacket(player.serverLevel(),
                    player.getX(), player.getY() + 1.0, player.getZ(),
                    player.getYRot(), player.getXRot(), EclipseVisualState.BALANCED, stage, true, true);

            EclipseMartialData.write(player, state);
            EclipseMartialSyncPacket.send(player, state.qi(), state.comboStep(), 0, 0,
                    state.cooldownRemainingTicks(now), state.skillCooldownTotalTicks(),
                    state.isDragonSlayerActive(now));
        }
    }

    // ===== Soul Harvest & Death Cleanup =====

    @SubscribeEvent
    public static void onKill(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer dying) {
            EclipseMartialData.clearCharge(dying);
            EclipseMartialData.clearPendingWaveEcho(dying);
        }
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        if (!isHoldingBlade(player)) return;

        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            if (!data.hasRelicEquipped()) return;
            DualityState active = data.getActiveState();
            if (active == null) return;
            if (active == DualityState.HOLY) {
                data.addSoulCorruption(-HARVEST_HOLY_CLEANSE);
            } else {
                player.heal(HARVEST_UNHOLY_HEAL);
                data.addSoulCorruption(HARVEST_UNHOLY_CORRUPTION);
            }
        });
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        EclipseMartialData.clearCharge(player);
        EclipseMartialData.clearPendingWaveEcho(player);
        long now = player.level().getGameTime();
        EclipseMartialState state = EclipseMartialData.read(player);
        EclipseMartialSyncPacket.send(player, state.qi(), state.comboStep(), 0, 0,
                state.cooldownRemainingTicks(now), state.skillCooldownTotalTicks(),
                state.isDragonSlayerActive(now));
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        EclipseMartialData.clearCharge(player);
        EclipseMartialData.clearPendingWaveEcho(player);
    }

    // ===== Per-Tick Maintenance: Stage III Song Ảnh Echo, Qi Decay, Quang Trạch, HUD Sync =====

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;

        long now = player.level().getGameTime();
        ServerLevel level = player.serverLevel();

        boolean holding = isHoldingBlade(player);
        // Fast bail-out when player is not holding Eclipse Blade and has no stored martial data/echo.
        EclipseMartialData.PendingWaveEcho echo = EclipseMartialData.readPendingWaveEcho(player);
        if (echo != null && now >= echo.triggerTick()) {
            EclipseMartialData.clearPendingWaveEcho(player);
            EclipseSwordQiEntity.spawn(level, player,
                    new Vec3(echo.x(), echo.y(), echo.z()),
                    echo.yaw(), echo.pitch(),
                    EclipseMartialState.TIER_3, echo.stage(), echo.branch(), true,
                    echo.baseDamage(), echo.armorPierce(), 18.0f);
            level.playSound(null, echo.x(), echo.y(), echo.z(),
                    ModSounds.ECLIPSE_WAVE.get(), SoundSource.PLAYERS, 0.85f, 1.32f);
        }

        if (!holding && player.tickCount % 5 != 0) {
            return;
        }

        // 2. Out-of-combat Qi decay (-25 every 60t after 160t)
        EclipseMartialState state = EclipseMartialData.read(player);
        if (state.tickQiDecay(now)) {
            EclipseMartialData.write(player, state);
            EclipseMartialSyncPacket.sendIfChanged(player, state, now, state.qi(), 0, 0);
        }

        if (!holding) {
            EclipseMartialData.setQuangTrachSpeed(player, false);
            // Clear stale charge snapshot if player swapped hotbar slots mid-charge.
            if (EclipseMartialData.getChargeInitStacks(player) > 0
                    || EclipseMartialData.getChargeInitQi(player) > 0
                    || EclipseMartialData.getLastTierPing(player) > 0) {
                EclipseMartialData.clearCharge(player);
                EclipseMartialSyncPacket.sendIfChanged(player, state, now, state.qi(), 0, 0);
            }
            return;
        }

        // Clear charge snapshot if use stopped via stopUsingItem() instead of releaseUsing().
        if (!player.isUsingItem() && (EclipseMartialData.getChargeInitStacks(player) > 0
                || EclipseMartialData.getChargeInitQi(player) > 0
                || EclipseMartialData.getLastTierPing(player) > 0)) {
            EclipseMartialData.clearCharge(player);
            EclipseMartialSyncPacket.sendIfChanged(player, state, now, state.qi(), 0, 0);
        }

        ItemStack stack = player.getMainHandItem();
        int stage = LegendaryStage.of(stack);
        boolean quangTrach = (stage >= LegendaryStage.STAGE_ABSOLUTE)
                || (stage == LegendaryStage.STAGE_ADVANCED && LegendaryStage.isHolyBranch(stack));
        EclipseMartialData.setQuangTrachSpeed(player, quangTrach);
        if (quangTrach) {
            if (player.hasEffect(MobEffects.BLINDNESS)) player.removeEffect(MobEffects.BLINDNESS);
            if (player.hasEffect(MobEffects.DARKNESS)) {
                // Convert Darkness into Sculk Resonance before cleansing (gated by Sát Long active window to avoid pulse spam).
                if (!state.isDragonSlayerActive(now)) {
                    EclipseBladeItem.trySculkResonance(player, state, now, EclipseBladeItem.hasRelic(player));
                    EclipseMartialData.write(player, state);
                    EclipseMartialSyncPacket.sendIfChanged(player, state, now, state.qi(), 0, 0);
                }
                player.removeEffect(MobEffects.DARKNESS);
            }
        }

        // Sync HUD every 5 ticks (4 Hz) instead of 20 Hz during cooldown; send immediately on end/change.
        if (!player.isUsingItem() && player.tickCount % 5 == 0) {
            EclipseMartialSyncPacket.sendIfChanged(player, state, now, state.qi(), 0, 0);
        }

        // 3. Optional Relic Resonance: Eclipse Presence
        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            if (!data.hasRelicEquipped()) return;
            DualityState active = data.getActiveState();
            if (active == null || player.tickCount % 30 != 0) return;
            AABB area = player.getBoundingBox().inflate(PRESENCE_RADIUS);
            if (active == DualityState.HOLY) {
                for (LivingEntity ally : level.getEntitiesOfClass(LivingEntity.class, area,
                        e -> WeaponTargeting.isAlly(player, e))) {
                    if (ally.getEffect(MobEffects.DIG_SPEED) == null
                            || ally.getEffect(MobEffects.DIG_SPEED).getDuration() < 40) {
                        ally.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 60, 0, true, false));
                    }
                }
            } else {
                for (LivingEntity enemy : level.getEntitiesOfClass(LivingEntity.class, area,
                        e -> WeaponTargeting.isHostile(player, e))) {
                    if (enemy.getEffect(MobEffects.MOVEMENT_SLOWDOWN) == null
                            || enemy.getEffect(MobEffects.MOVEMENT_SLOWDOWN).getDuration() < 30) {
                        enemy.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 0, true, false));
                    }
                }
            }
        });
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || entity instanceof Player) return;
        if (!entity.isAlive()) return;

        CompoundTag data = entity.getPersistentData();
        if (!data.contains(EclipseMartialData.KEY_SOLAR_SCORCH)) return;

        long now = entity.level().getGameTime();
        CompoundTag scorch = data.getCompound(EclipseMartialData.KEY_SOLAR_SCORCH);
        if (now >= scorch.getLong("expire")) {
            EclipseMartialData.clearSolarScorch(entity);
            return;
        }
        if (now >= scorch.getLong("nextDot")) {
            scorch.putLong("nextDot", now + 20L);
            ServerLevel level = (ServerLevel) entity.level();
            Player attacker = scorch.hasUUID("attacker")
                    ? level.getPlayerByUUID(scorch.getUUID("attacker")) : null;
            DamageSource dot = attacker != null
                    ? level.damageSources().indirectMagic(null, attacker)
                    : level.damageSources().magic();
            EclipseBladeItem.runInMartialSkill(() ->
                    DualityDamageTypes.through(entity, dot, EclipseMartialState.SOLAR_SCORCH_DOT_PER_SEC));
            level.sendParticles(ParticleTypes.END_ROD,
                    entity.getX(), entity.getY() + entity.getBbHeight() * 0.6, entity.getZ(),
                    2, 0.25, 0.25, 0.25, 0.02);
        }
    }

    private static boolean isHoldingBlade(Player player) {
        ItemStack main = player.getMainHandItem();
        return !main.isEmpty() && main.getItem() instanceof EclipseBladeItem;
    }
}
