package com.ember.duality.item;

import com.ember.duality.Duality;
import com.ember.duality.capability.DualityCapability;
import com.ember.duality.eclipse.EclipseMartialData;
import com.ember.duality.eclipse.EclipseMartialState;
import com.ember.duality.eclipse.EclipseMartialSyncPacket;
import com.ember.duality.eclipse.EclipseMartialVfxPacket;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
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

import java.util.UUID;

/**
 * Combat &amp; lifecycle event driver for the v3.0.0 Eclipse Blade ("Nhật Nguyệt Kiếm Pháp").
 *
 * <p>Handles:
 * <ul>
 *   <li>4-Hit Combo ({@code Khởi -> Thừa -> Chuyển -> Hợp}), Riposte ({@code Phản Kiếm}),
 *       Stage III Crit (+15%, 1.5x), Stage III {@code Song Ảnh} Dual Echo, Lunar lifesteal,
 *       Dragon Slayer (+20%), and optional Relic {@code Corrupted Edge} (softened to -10% Holy / +50% Unholy).</li>
 *   <li>Defensive {@code Hóa Kình} Soft Parry, {@code Trảm Thanh Ba} Sonic Bisect against
 *       {@link WardenDragonEntity} &amp; {@link Warden}, Melee Chain Interrupt, Sculk Resonance,
 *       20% frontal charge DR, Dash i-frames, and Stage III {@code Nhật Thực Hộ Mệnh} anti-one-shot.</li>
 *   <li>Delayed {@code Song Ảnh} &amp; {@code Sheathe Pop} ticks, Kiếm Ý out-of-combat decay,
 *       Stage II Solar {@code Quang Trạch} speed/blindness immunity, Solar Scorch DoT/armor shred,
 *       Lunar {@code Dạ Hành} de-aggro, and optional Relic {@code Soul Harvest} &amp; {@code Eclipse Presence}.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class EclipseBladeEvents {

    /**
     * Corrupted Edge (optional Relic Resonance bonus when wearing The Call of God).
     * v3.0.0 softens the Holy penalty from -25% to -10% while keeping Unholy at +50%.
     */
    public static final float HOLY_MAX_PENALTY = 0.10f;
    public static final float UNHOLY_MAX_BONUS = 0.50f;

    /** Radius of the Eclipse Presence aura, in blocks (Relic Resonance bonus). */
    public static final double PRESENCE_RADIUS = 6.0;

    /** Soul Harvest, per kill (Relic Resonance bonus). */
    public static final int HARVEST_HOLY_CLEANSE = 15;
    public static final float HARVEST_UNHOLY_HEAL = 4f;
    public static final int HARVEST_UNHOLY_CORRUPTION = 5;

    private static final float MAX_CORRUPTION = 100f;

    private EclipseBladeEvents() {}

    // ===== Outgoing Melee Attacks: 4-Hit Combo, Riposte, Crit, Dual Echo, Dragon Slayer, Corrupted Edge =====

    @SubscribeEvent
    public static void onAttack(LivingHurtEvent event) {
        if (EclipseBladeItem.isInMartialSkill()) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        // Melee only: indirect magic, arrows, and skill splits never enter melee scaling.
        if (event.getSource().getDirectEntity() != player) return;
        if (!event.getSource().is(DamageTypes.PLAYER_ATTACK)) return;
        if (event.getSource().is(DualityDamageTypes.TRUE_STRIKE)) return;
        if (!isHoldingBlade(player)) return;

        LivingEntity target = event.getEntity();
        if (!EclipseBladeItem.isDetonatableTarget(player, target)) return;

        ItemStack stack = player.getMainHandItem();
        int stage = LegendaryStage.of(stack);
        boolean unholyBranch = stage >= LegendaryStage.STAGE_ADVANCED && LegendaryStage.isUnholyBranch(stack);
        EclipseMartialState.StageStats stats = EclipseBladeItem.statsOf(stack);

        long now = player.level().getGameTime();
        EclipseMartialState state = EclipseMartialData.read(player);
        boolean hasRelic = EclipseBladeItem.hasRelic(player);
        boolean harmony = state.isHarmonyActive(now);

        // 1. Advance 4-hit combo (Khởi -> Thừa -> Chuyển -> Hợp)
        int step = state.recordMeleeComboHit(now, hasRelic);
        float amount = event.getAmount() * EclipseMartialState.comboMultiplier(step);

        // 2. Phản Kiếm (Riposte x1.8 within 1.5s after successful Hóa Kình)
        boolean riposte = state.consumeRiposte(now);
        if (riposte) {
            amount *= EclipseMartialState.RIPOSTE_DAMAGE_MULT;
            player.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                    ModSounds.ECLIPSE_PERFECT_PING.get(), SoundSource.PLAYERS, 0.85f, 1.25f);
            EclipseMartialVfxPacket.broadcast(player.serverLevel(),
                    target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                    new EclipseMartialVfxPacket(
                            EclipseMartialVfxPacket.KIND_PARRY_CLASH,
                            target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                            target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                            player.getYRot(), player.getXRot(), EclipseVisualState.BALANCED, 1, 1.15f));
        }

        // 3. Stage II Lunar / Stage III Lunar-branch: Trảm Sát Cô Lập (+35% on Combo #4 below 40% HP + 3s Slowness II)
        if (step == 3 && unholyBranch && target.getMaxHealth() > 0f
                && (target.getHealth() / target.getMaxHealth()) < EclipseMartialState.LUNAR_EXECUTE_HP_THRESHOLD) {
            amount *= EclipseMartialState.LUNAR_EXECUTE_DMG_MULT;
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                    EclipseMartialState.LUNAR_EXECUTE_SLOW_TICKS, 1, false, true));
        }

        // 4. Stage III Crit (+15% chance for 1.5x)
        if (stage >= LegendaryStage.STAGE_ABSOLUTE
                && player.getRandom().nextFloat() < EclipseMartialState.ABSOLUTE_CRIT_CHANCE) {
            amount *= EclipseMartialState.ABSOLUTE_CRIT_MULT;
            player.serverLevel().sendParticles(ParticleTypes.CRIT,
                    target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(),
                    6, 0.25, 0.25, 0.25, 0.12);
        }

        // 5. Sát Long (+20% dmg vs Warden Dragon & vanilla Warden)
        if (state.isDragonSlayerActive(now) && (target instanceof WardenDragonEntity || target instanceof Warden)) {
            amount *= EclipseMartialState.DRAGON_SLAYER_DMG_MULT;
        }

        // 6. Optional Relic Resonance: Corrupted Edge (-10% Holy / +50% Unholy at 100 corruption)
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

        // 7. Broadcast combo slash arc matching actual facing and step
        EclipseVisualState visual = EclipseMartialState.visualStateForStance(state.stance(), harmony, stage);
        EclipseMartialVfxPacket.broadcast(player.serverLevel(),
                player.getX(), player.getY() + 1.15, player.getZ(),
                new EclipseMartialVfxPacket(
                        EclipseMartialVfxPacket.KIND_COMBO_ARC,
                        player.getX(), player.getY() + 1.15, player.getZ(),
                        target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                        player.getYRot(), player.getXRot(), visual, step, 1.0f));

        // 8. Combo #4 (Hợp): 5-block Sword-Qi wave + +18 Warden Dragon Sonic Poise
        if (step == 3) {
            float waveDmg = (float) (stats.attackDamage() * EclipseMartialState.COMBO4_WAVE_DMG_MULT);
            EclipseBladeItem.launchSwordQiWave(
                    player, stack, state, now,
                    EclipseMartialState.COMBO4_WAVE_RANGE, 1.6, waveDmg, stats.armorPierce(),
                    4, 0.0f, 0.85f, false, unholyBranch);
            EclipseBladeItem.applyWardenDragonPoise(target, player, EclipseMartialState.POISE_COMBO_4);
        }

        // 9. Stage III Song Ảnh (Dual Echo): Combo #3 & #4 schedule delayed opposite-aspect echo strike (50% dmg)
        if (stage >= LegendaryStage.STAGE_ABSOLUTE && (step == 2 || step == 3)) {
            int echoStance = EclipseMartialState.toggleStance(state.stance());
            EclipseMartialData.scheduleEcho(player,
                    now + EclipseMartialState.DUAL_ECHO_DELAY_TICKS,
                    target.getId(),
                    amount * EclipseMartialState.DUAL_ECHO_DMG_MULT,
                    echoStance,
                    EclipseMartialState.POISE_DUAL_ECHO);
        }

        // 10. Stage II Lunar / Stage III Lunar-branch: U Ảnh Thôn Phệ (10% melee lifesteal)
        if (unholyBranch && amount > 0.0f) {
            player.heal(Math.min(4.0f, EclipseMartialState.computeLunarLifesteal(amount, false)));
        }

        EclipseMartialData.write(player, state);
        EclipseMartialSyncPacket.sendIfChanged(player, state, now, 0);
    }

    // ===== Incoming Damage: Dash i-frames, Hóa Kình Parry, Sonic Bisect, Frontal Charge DR, Anti-One-Shot =====

    @SubscribeEvent
    public static void onPlayerHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.level().isClientSide()) return;
        if (!isHoldingBlade(player)) return;
        DamageSource source = event.getSource();
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;

        ItemStack stack = player.getMainHandItem();
        int stage = LegendaryStage.of(stack);
        boolean holyBranch = stage >= LegendaryStage.STAGE_ADVANCED && LegendaryStage.isHolyBranch(stack);
        boolean unholyBranch = stage >= LegendaryStage.STAGE_ADVANCED && LegendaryStage.isUnholyBranch(stack);
        EclipseMartialState.StageStats stats = EclipseBladeItem.statsOf(stack);

        long now = player.level().getGameTime();
        EclipseMartialState state = EclipseMartialData.read(player);
        boolean hasRelic = EclipseBladeItem.hasRelic(player);
        Entity attacker = source.getEntity();

        // 1. Thân Pháp Đổi Thế 4t i-frames
        if (state.isDashIFramesActive(now)) {
            event.setCanceled(true);
            boolean absorbed = EclipseBladeItem.trySculkResonance(player, state, now, hasRelic);
            if (!absorbed && (attacker instanceof WardenDragonEntity || attacker instanceof Warden)) {
                state.grantSculkResonance(now, hasRelic);
            }
            EclipseMartialData.write(player, state);
            EclipseMartialSyncPacket.sendIfChanged(player, state, now, 0);
            return;
        }

        // 2. Hóa Kình (Active Soft Parry Window — 8t)
        if (state.isParryActive(now)) {
            boolean isSonicBisect = (attacker instanceof WardenDragonEntity dragon && dragon.isSonicRoarImpactWindow())
                    || source.is(DamageTypes.SONIC_BOOM);

            state.onParrySuccess(now, isSonicBisect, hasRelic);

            // Damage negation: 85% Stage I/II, 100% Stage III
            float dr = EclipseMartialState.parryDamageNegation(stage);
            if (dr >= 0.999f) {
                event.setCanceled(true);
            } else {
                event.setAmount(event.getAmount() * (1.0f - dr));
            }
            // Cancel knockback on clean deflect
            player.setDeltaMovement(player.getDeltaMovement().scale(0.15));
            player.hurtMarked = true;

            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                    ModSounds.ECLIPSE_PARRY.get(), SoundSource.PLAYERS, 1.0f, isSonicBisect ? 1.18f : 1.0f);

            if (isSonicBisect) {
                float counterDmg = (float) (stats.attackDamage() * EclipseMartialState.SONIC_BISECT_COUNTER_MULT);
                Vec3 pEye = player.getEyePosition().subtract(0.0, 0.2, 0.0);
                Vec3 dest = attacker != null
                        ? attacker.getEyePosition()
                        : pEye.add(player.getLookAngle().scale(10.0));

                if (attacker instanceof WardenDragonEntity dragon) {
                    EclipseBladeItem.runInMartialSkill(() -> dragon.onSonicRoarBisected(player, counterDmg));
                } else if (attacker instanceof Warden warden) {
                    EclipseBladeItem.runInMartialSkill(() -> DualityDamageTypes.through(warden,
                            player.level().damageSources().indirectMagic(null, player), counterDmg));
                }

                EclipseMartialVfxPacket.broadcast(player.serverLevel(), pEye.x, pEye.y, pEye.z,
                        new EclipseMartialVfxPacket(
                                EclipseMartialVfxPacket.KIND_SONIC_BISECT,
                                pEye.x, pEye.y, pEye.z, dest.x, dest.y, dest.z,
                                player.getYRot(), player.getXRot(), EclipseVisualState.BALANCED, stage, 1.35f));
            } else {
                EclipseMartialVfxPacket.broadcast(player.serverLevel(),
                        player.getX(), player.getY() + 1.1, player.getZ(),
                        new EclipseMartialVfxPacket(
                                EclipseMartialVfxPacket.KIND_PARRY_CLASH,
                                player.getX(), player.getY() + 1.1, player.getZ(),
                                player.getX(), player.getY() + 1.1, player.getZ(),
                                player.getYRot(), player.getXRot(),
                                EclipseMartialState.visualStateForStance(state.stance(), state.isHarmonyActive(now), stage),
                                stage, 1.15f));

                if (attacker instanceof WardenDragonEntity dragon) {
                    dragon.interruptPendingFollowUp();
                    dragon.applySonicPoiseDamage(EclipseMartialState.POISE_PARRY, player);
                } else if (attacker instanceof LivingEntity livingAttacker) {
                    double dx = livingAttacker.getX() - player.getX();
                    double dz = livingAttacker.getZ() - player.getZ();
                    double len = Math.sqrt(dx * dx + dz * dz);
                    if (len > 1.0e-4) {
                        livingAttacker.push((dx / len) * 0.65, 0.22, (dz / len) * 0.65);
                        livingAttacker.hurtMarked = true;
                    }
                }
            }

            // Stage II Solar: Dương Viêm Hộ Tâm (+4 HP self, +3 HP allies in 7 blocks, cleanse 1 debuff)
            if (holyBranch) {
                EclipseBladeItem.triggerSolarTeamHeal(player);
            }

            // Stage II Lunar: Dạ Hành (briefly drop aggro for 16t + subtle flanking step in LUNAR stance)
            if (unholyBranch && attacker instanceof Mob mob) {
                mob.setTarget(null);
                mob.getPersistentData().putLong(EclipseMartialData.KEY_DEAGGRO_UNTIL,
                        now + EclipseMartialState.LUNAR_DEAGGRO_TICKS);
                if (state.stance() == EclipseMartialState.STANCE_LUNAR) {
                    Vec3 toAttacker = mob.position().subtract(player.position());
                    Vec3 side = new Vec3(-toAttacker.z, 0.0, toAttacker.x);
                    if (side.lengthSqr() > 1.0e-4) {
                        Vec3 step = side.normalize().scale(2.0);
                        player.setDeltaMovement(step.x * 0.35, 0.12, step.z * 0.35);
                        player.hurtMarked = true;
                    }
                }
            }

            // Sculk Resonance check on parry
            EclipseBladeItem.trySculkResonance(player, state, now, hasRelic);

            EclipseMartialData.write(player, state);
            EclipseMartialSyncPacket.send(player, state.qi(), state.stance(), state.comboStep(),
                    state.isHarmonyActive(now), state.isDragonSlayerActive(now), 0);
            return;
        }

        // 3. Stage I+ Hộ Thể Nhật Thực: 20% frontal DR while charging Vận Công
        if (player.isUsingItem() && player.getUseItem().getItem() instanceof EclipseBladeItem) {
            Vec3 srcPos = source.getSourcePosition();
            if (srcPos == null && attacker != null) srcPos = attacker.position();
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

        // 4. Stage III Nhật Thực Hộ Mệnh (Anti-One-Shot: CD 45s)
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
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                    ModSounds.ECLIPSE_DETONATE_BALANCE.get(), SoundSource.PLAYERS, 0.9f, 1.15f);
            EclipseBladeItem.sendBurstPacket(player.serverLevel(),
                    player.getX(), player.getY() + 1.0, player.getZ(),
                    player.getYRot(), player.getXRot(), EclipseVisualState.BALANCED, stage, true, true);
            EclipseMartialVfxPacket.broadcast(player.serverLevel(),
                    player.getX(), player.getY() + 1.0, player.getZ(),
                    new EclipseMartialVfxPacket(
                            EclipseMartialVfxPacket.KIND_PARRY_CLASH,
                            player.getX(), player.getY() + 1.0, player.getZ(),
                            player.getX(), player.getY() + 1.0, player.getZ(),
                            player.getYRot(), player.getXRot(), EclipseVisualState.BALANCED, 3, 1.8f));

            EclipseMartialData.write(player, state);
            EclipseMartialSyncPacket.send(player, state.qi(), state.stance(), state.comboStep(),
                    state.isHarmonyActive(now), state.isDragonSlayerActive(now), 0);
        }
    }

    // ===== Soul Harvest (Optional Relic Resonance Bonus on Kill) =====

    @SubscribeEvent
    public static void onKill(LivingDeathEvent event) {
        // Clear pending delayed martial triggers if a player dies so echoes/sheathes never fire after respawn.
        if (event.getEntity() instanceof ServerPlayer dying) {
            CompoundTag root = dying.getPersistentData().getCompound(EclipseMartialData.ROOT_KEY);
            if (!root.isEmpty()) {
                root.remove(EclipseMartialData.KEY_PENDING_ECHO);
                root.remove(EclipseMartialData.KEY_PENDING_SHEATHE);
                dying.getPersistentData().put(EclipseMartialData.ROOT_KEY, root);
            }
        }
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        if (!isHoldingBlade(player)) return;

        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            if (!data.hasRelicEquipped()) return;
            DualityState state = data.getActiveState();
            if (state == null) return;

            if (state == DualityState.HOLY) {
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
        long now = player.level().getGameTime();
        EclipseMartialState state = EclipseMartialData.read(player);
        EclipseMartialSyncPacket.send(player, state.qi(), state.stance(), state.comboStep(),
                state.isHarmonyActive(now), state.isDragonSlayerActive(now), 0);
    }

    // ===== Per-Tick Player Maintenance: Delayed Echo, Sheathe Pop, Qi Decay, Quang Trạch, Relic Presence =====

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;

        long now = player.level().getGameTime();
        ServerLevel level = player.serverLevel();

        // 1. Resolve pending Stage III Song Ảnh (Dual Echo)
        EclipseMartialData.PendingEcho echo = EclipseMartialData.readPendingEcho(player);
        if (echo != null && now >= echo.triggerTick()) {
            EclipseMartialData.clearPendingEcho(player);
            Entity ent = level.getEntity(echo.targetId());
            if (ent instanceof LivingEntity target && target.isAlive()) {
                DualityDamageTypes.through(target,
                        level.damageSources().indirectMagic(target, player), echo.damage());
                EclipseBladeItem.applyWardenDragonPoise(target, player, echo.poise());
                EclipseVisualState echoVis = echo.stance() == EclipseMartialState.STANCE_LUNAR
                        ? EclipseVisualState.LUNAR : EclipseVisualState.SOLAR;
                EclipseMartialVfxPacket.broadcast(level,
                        target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                        new EclipseMartialVfxPacket(
                                EclipseMartialVfxPacket.KIND_COMBO_ARC,
                                target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                                target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                                player.getYRot(), player.getXRot(), echoVis, 3, 1.15f));
                level.playSound(null, target.getX(), target.getY(), target.getZ(),
                        ModSounds.ECLIPSE_DASH.get(), SoundSource.PLAYERS, 0.55f, 1.35f);
            }
        }

        // 2. Resolve pending 0.3s Sheathe Pop (Stage II Lunar & Stage III Absolute Finisher)
        EclipseMartialData.PendingSheathePop pop = EclipseMartialData.readPendingSheathePop(player);
        if (pop != null && now >= pop.triggerTick()) {
            EclipseMartialData.clearPendingSheathePop(player);
            EclipseBladeItem.executePendingSheathePop(player, pop);
        }

        // 3. Kiếm Ý decay out of combat (-25 every 60t after 120t)
        EclipseMartialState state = EclipseMartialData.read(player);
        if (state.tickQiDecay(now)) {
            EclipseMartialData.write(player, state);
            EclipseMartialSyncPacket.sendIfChanged(player, state, now, 0);
        }

        boolean holding = isHoldingBlade(player);
        if (!holding) {
            EclipseMartialData.setQuangTrachSpeed(player, false);
            return;
        }

        ItemStack stack = player.getMainHandItem();
        int stage = LegendaryStage.of(stack);
        boolean holyBranch = stage >= LegendaryStage.STAGE_ADVANCED && LegendaryStage.isHolyBranch(stack);

        // 4. Stage II Solar / Stage III Solar-branch: Quang Trạch (+10% speed + Blindness/Darkness immunity in SOLAR)
        boolean quangTrach = holyBranch && state.stance() == EclipseMartialState.STANCE_SOLAR;
        EclipseMartialData.setQuangTrachSpeed(player, quangTrach);
        if (quangTrach) {
            if (player.hasEffect(MobEffects.BLINDNESS)) player.removeEffect(MobEffects.BLINDNESS);
            if (player.hasEffect(MobEffects.DARKNESS)) player.removeEffect(MobEffects.DARKNESS);
        }

        // Sync HUD periodically when buffs expire
        if (player.tickCount % 5 == 0 && !player.isUsingItem()) {
            EclipseMartialSyncPacket.sendIfChanged(player, state, now, 0);
        }

        // 5. Optional Relic Resonance: Eclipse Presence aura & subtle particle
        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            if (!data.hasRelicEquipped()) return;
            DualityState active = data.getActiveState();
            if (active == null) return;

            if (player.tickCount % 60 == 0) {
                var p = (active == DualityState.HOLY) ? ParticleTypes.END_ROD : ParticleTypes.SOUL;
                level.sendParticles(p, player.getX(), player.getY() + 1.0, player.getZ(),
                        1, 0.05, 0.1, 0.05, 0.01);
            }

            if (player.tickCount % 30 != 0) return;

            if (active == DualityState.HOLY) {
                AABB allyArea = player.getBoundingBox().inflate(PRESENCE_RADIUS);
                for (LivingEntity ally : level.getEntitiesOfClass(LivingEntity.class, allyArea,
                        e -> WeaponTargeting.isAlly(player, e))) {
                    if (ally.getEffect(MobEffects.DIG_SPEED) == null
                            || ally.getEffect(MobEffects.DIG_SPEED).getDuration() < 40) {
                        ally.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 60, 0, true, false));
                    }
                }
            } else {
                AABB enemyArea = player.getBoundingBox().inflate(PRESENCE_RADIUS);
                for (LivingEntity enemy : level.getEntitiesOfClass(LivingEntity.class, enemyArea,
                        e -> WeaponTargeting.isHostile(player, e))) {
                    if (enemy.getEffect(MobEffects.MOVEMENT_SLOWDOWN) == null
                            || enemy.getEffect(MobEffects.MOVEMENT_SLOWDOWN).getDuration() < 30) {
                        enemy.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 0, true, false));
                    }
                }
            }
        });
    }

    // ===== Per-Tick Non-Player Maintenance: Solar Scorch DoT/Armor Debuff & Lunar De-Aggro =====

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || entity instanceof Player) return;
        if (!entity.isAlive()) return;

        CompoundTag data = entity.getPersistentData();
        long now = entity.level().getGameTime();

        // 1. Solar Scorch (-20% armor + 2.5/s Light magic DoT for 80t)
        if (data.contains(EclipseMartialData.KEY_SOLAR_SCORCH)) {
            CompoundTag scorch = data.getCompound(EclipseMartialData.KEY_SOLAR_SCORCH);
            long expire = scorch.getLong("expire");
            if (now >= expire) {
                EclipseMartialData.clearSolarScorch(entity);
            } else {
                long nextDot = scorch.getLong("nextDot");
                if (now >= nextDot) {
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
        }

        // 2. Lunar Dạ Hành brief de-aggro (16t)
        if (data.contains(EclipseMartialData.KEY_DEAGGRO_UNTIL)) {
            long until = data.getLong(EclipseMartialData.KEY_DEAGGRO_UNTIL);
            if (now >= until) {
                data.remove(EclipseMartialData.KEY_DEAGGRO_UNTIL);
            } else if (entity instanceof Mob mob && mob.getTarget() != null) {
                mob.setTarget(null);
            }
        }
    }

    private static boolean isHoldingBlade(Player player) {
        ItemStack main = player.getMainHandItem();
        return !main.isEmpty() && main.getItem() instanceof EclipseBladeItem;
    }
}
