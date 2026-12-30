package com.ember.duality.item;

import com.ember.duality.capability.DualityCapability;
import com.ember.duality.capability.PlayerDualityData;
import com.ember.duality.eclipse.EclipseBurstVfxPacket;
import com.ember.duality.eclipse.EclipseMartialData;
import com.ember.duality.eclipse.EclipseMartialState;
import com.ember.duality.eclipse.EclipseMartialSyncPacket;
import com.ember.duality.eclipse.EclipseMartialVfxPacket;
import com.ember.duality.eclipse.EclipseVisualState;
import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementIds;
import com.ember.duality.equipment.EquipmentRarity;
import com.ember.duality.network.ModNetwork;
import com.ember.duality.registry.ModItems;
import com.ember.duality.registry.ModSounds;
import com.ember.duality.wardendragon.WardenDragonEntity;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Eclipse Blade v3.0.0 — "Nhật Nguyệt Kiếm Pháp" (Where Winds Meet Martial Arts Rework +
 * Flagship Anti-Warden Dragon Weapon).
 *
 * <p>Keeps the sculpted 3D {@code poly_mesh} dual-tone model ({@code EclipseBladeItemRenderer})
 * and 7-layer Celestial Eclipse Burst VFX ({@code EclipseBurstVfxRenderer}) while reworking
 * combat around three clean Minecraft inputs:
 * <ol>
 *   <li><b>Left-Click 4-Hit Combo</b> ({@code Khởi -> Thừa -> Chuyển -> Hợp}): builds Kiếm Ý
 *       ({@code 0..300}) and unleashes a 5-block Sword-Qi wave on step #4.</li>
 *   <li><b>Right-Click Tap / Hold</b>: tap ({@code < 7t}) opens {@code Hóa Kình} soft parry
 *       (resets CD to 0 on deflect, bisects Warden Dragon Sonic Roar); hold charges
 *       {@code Vận Công} through Tier 1 ({@code Kiếm Khí Lướt}), Tier 2
 *       ({@code Bán Nguyệt Kiếm Ba}), and Tier 3 ({@code Tuyệt Kỹ}) with a Perfect Timing window
 *       at {@code 26..31t}.</li>
 *   <li><b>Shift + Right-Click</b> ({@code Thân Pháp Đổi Thế}): 4.5-block i-frame dash toggling
 *       {@code SOLAR <-> LUNAR} stance and granting {@code Hòa Khí}.</li>
 * </ol>
 *
 * <p>All martial arts mechanics and Forge Stage I/II/III passives work independently without
 * {@code The Call of God}; equipping the relic adds an optional resonance bonus (+15% charge
 * speed, +20% Kiếm Ý gain, softened Corrupted Edge, Soul Harvest, Eclipse Presence).
 */
public class EclipseBladeItem extends SwordItem implements GeoItem {

    private static final UUID REACH_MODIFIER_UUID =
            UUID.fromString("e3f27b94-8a4e-4d7c-9c12-6b54a8e01f3a");

    private static final MobEffect[] SOLAR_CLEANSE_ORDER = {
            MobEffects.WITHER,
            MobEffects.POISON,
            MobEffects.WEAKNESS,
            MobEffects.MOVEMENT_SLOWDOWN
    };

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    /**
     * Stage I baseline: 10.0 attack damage (Tiers.NETHERITE 4 + 5 + vanilla base 1) at 1.8 swings/s.
     * Stage II and III override attributes per stack in {@link #getAttributeModifiers}.
     */
    public EclipseBladeItem() {
        super(Tiers.NETHERITE, 5, -2.2F, new Item.Properties()
                .stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    }

    // ===== Stage-Scaled Stats, Durability & Repair =====

    public static EclipseMartialState.StageStats statsOf(ItemStack stack) {
        int stage = LegendaryStage.of(stack);
        return EclipseMartialState.statsFor(
                stage,
                LegendaryStage.isHolyBranch(stack),
                LegendaryStage.isUnholyBranch(stack));
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getAttributeModifiers(EquipmentSlot slot, ItemStack stack) {
        if (slot != EquipmentSlot.MAINHAND) {
            return super.getAttributeModifiers(slot, stack);
        }
        EclipseMartialState.StageStats stats = statsOf(stack);
        ImmutableMultimap.Builder<Attribute, AttributeModifier> builder = ImmutableMultimap.builder();
        builder.put(Attributes.ATTACK_DAMAGE, new AttributeModifier(
                BASE_ATTACK_DAMAGE_UUID, "Weapon modifier",
                stats.attackDamage() - 1.0, AttributeModifier.Operation.ADDITION));
        builder.put(Attributes.ATTACK_SPEED, new AttributeModifier(
                BASE_ATTACK_SPEED_UUID, "Weapon modifier",
                stats.attackSpeed() - 4.0, AttributeModifier.Operation.ADDITION));
        if (stats.reachBonus() > 0.0 && ForgeMod.ENTITY_REACH.isPresent()) {
            builder.put(ForgeMod.ENTITY_REACH.get(), new AttributeModifier(
                    REACH_MODIFIER_UUID, "Eclipse reach modifier",
                    stats.reachBonus(), AttributeModifier.Operation.ADDITION));
        }
        return builder.build();
    }

    @Override
    public int getMaxDamage(ItemStack stack) {
        EclipseMartialState.StageStats stats = statsOf(stack);
        return stats.unbreakable() ? 0 : stats.maxDurability();
    }

    @Override
    public boolean isDamageable(ItemStack stack) {
        return !statsOf(stack).unbreakable();
    }

    @Override
    public void setDamage(ItemStack stack, int damage) {
        if (statsOf(stack).unbreakable()) return;
        super.setDamage(stack, damage);
    }

    @Override
    public boolean isValidRepairItem(ItemStack toRepair, ItemStack repair) {
        return !statsOf(toRepair).unbreakable() && repair.is(ModItems.ECLIPSE_WHETSTONE.get());
    }

    // ===== 3-Input Martial Arts Controls =====

    @Override
    public int getUseDuration(ItemStack stack) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BLOCK;
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        // Always fall through to use() so right-clicking a mob cleanly initiates Parry / Vận Công / Stance Swap.
        return InteractionResult.PASS;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResultHolder.pass(stack);
        }

        // Shift + Right-Click: Thân Pháp Đổi Thế (4.5-block i-frame dash + SOLAR <-> LUNAR stance swap)
        if (player.isShiftKeyDown()) {
            if (level.isClientSide) {
                return InteractionResultHolder.sidedSuccess(stack, true);
            }
            if (!(player instanceof ServerPlayer sp)) return InteractionResultHolder.pass(stack);
            return performStanceSwapDash(sp, stack)
                    ? InteractionResultHolder.success(stack)
                    : InteractionResultHolder.fail(stack);
        }

        // Right-Click hold: Vận Công (tap < 7t -> Hóa Kình soft parry; hold -> Tier 1 / 2 / 3)
        player.startUsingItem(hand);
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            EclipseMartialData.setPerfectPinged(sp, false);
            sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                    ModSounds.ECLIPSE_QI_CHARGE.get(), SoundSource.PLAYERS, 0.55f, 1.0f);
            EclipseMartialState state = EclipseMartialData.read(sp);
            EclipseMartialSyncPacket.sendIfChanged(sp, state, sp.level().getGameTime(), 1);
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remainingUseDuration) {
        if (level.isClientSide || !(entity instanceof ServerPlayer sp)) return;
        int rawTicks = getUseDuration(stack) - remainingUseDuration;
        if (rawTicks <= 0) return;

        long now = sp.level().getGameTime();
        EclipseMartialState state = EclipseMartialData.read(sp);
        boolean harmony = state.isHarmonyActive(now);
        boolean relic = hasRelic(sp);
        int effectiveTicks = EclipseMartialState.effectiveChargeTicks(rawTicks, harmony, relic);

        int stage = LegendaryStage.of(stack);
        EclipseVisualState visual = EclipseMartialState.visualStateForStance(state.stance(), harmony, stage);

        // Contracting Qi convergence ring every 6 ticks while charging
        if (rawTicks >= 6 && rawTicks % 6 == 0) {
            int tier = effectiveTicks >= EclipseMartialState.PERFECT_WINDOW_START ? 3
                    : effectiveTicks >= EclipseMartialState.TIER2_MIN_TICKS ? 2 : 1;
            EclipseMartialVfxPacket.broadcast(sp.serverLevel(), sp.getX(), sp.getY(), sp.getZ(),
                    new EclipseMartialVfxPacket(
                            EclipseMartialVfxPacket.KIND_QI_CHARGE_RING,
                            sp.getX(), sp.getY(), sp.getZ(),
                            sp.getX(), sp.getY(), sp.getZ(),
                            sp.getYRot(), sp.getXRot(),
                            visual, tier, 1.0f));
        }

        // Perfect Timing entry ping (26..31t)
        if (effectiveTicks >= EclipseMartialState.PERFECT_WINDOW_START && !EclipseMartialData.isPerfectPinged(sp)) {
            EclipseMartialData.setPerfectPinged(sp, true);
            sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                    ModSounds.ECLIPSE_PERFECT_PING.get(), SoundSource.PLAYERS, 0.95f, 1.06f);
            EclipseMartialVfxPacket.broadcast(sp.serverLevel(), sp.getX(), sp.getY() + 1.0, sp.getZ(),
                    new EclipseMartialVfxPacket(
                            EclipseMartialVfxPacket.KIND_PERFECT_STAR,
                            sp.getX(), sp.getY() + 1.0, sp.getZ(),
                            sp.getX(), sp.getY() + 1.0, sp.getZ(),
                            sp.getYRot(), sp.getXRot(),
                            EclipseVisualState.BALANCED, 3, 1.15f));
        }

        EclipseMartialSyncPacket.sendIfChanged(sp, state, now, effectiveTicks);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeCharged) {
        if (level.isClientSide || !(entity instanceof ServerPlayer sp)) return;

        int rawTicks = getUseDuration(stack) - timeCharged;
        EclipseMartialData.setPerfectPinged(sp, false);

        long now = sp.level().getGameTime();
        EclipseMartialState state = EclipseMartialData.read(sp);
        boolean harmony = state.isHarmonyActive(now);
        boolean relic = hasRelic(sp);
        int effectiveTicks = EclipseMartialState.effectiveChargeTicks(rawTicks, harmony, relic);
        int tier = EclipseMartialState.resolveReleaseTier(rawTicks, effectiveTicks);

        switch (tier) {
            case EclipseMartialState.TIER_PARRY -> openSoftParry(sp, state, stack, now);
            case EclipseMartialState.TIER_1_DASH -> executeTier1Dash(sp, state, stack, now);
            case EclipseMartialState.TIER_2_WAVE -> executeTier2Wave(sp, state, stack, now);
            case EclipseMartialState.TIER_3_FINISHER -> {
                boolean perfect = EclipseMartialState.isPerfectTiming(effectiveTicks);
                executeTier3Finisher(sp, state, stack, now, perfect, harmony);
            }
            default -> {}
        }

        EclipseMartialData.write(sp, state);
        EclipseMartialSyncPacket.send(sp, state.qi(), state.stance(), state.comboStep(),
                state.isHarmonyActive(now), state.isDragonSlayerActive(now), 0);
    }

    // ===== Martial Technique Implementations =====

    private boolean performStanceSwapDash(ServerPlayer player, ItemStack stack) {
        long now = player.level().getGameTime();
        int stage = LegendaryStage.of(stack);
        EclipseMartialState state = EclipseMartialData.read(player);
        if (!state.tryStanceSwapDash(now, stage)) {
            return false;
        }

        boolean relic = hasRelic(player);
        trySculkResonance(player, state, now, relic);

        Vec3 origin = player.position();
        Vec3 dir = horizontalDashDirection(player);
        Vec3 dest = computeSafeDashDestination(player, origin, dir, EclipseMartialState.DASH_DISTANCE);

        EclipseVisualState visual = EclipseMartialState.visualStateForStance(
                state.stance(), state.isHarmonyActive(now), stage);

        // Spawn 3 afterimage VFX cues along the dash path
        for (int i = 0; i < 3; i++) {
            double t = i * 0.38;
            Vec3 p = origin.lerp(dest, t);
            EclipseMartialVfxPacket.broadcast(player.serverLevel(), p.x, p.y, p.z,
                    new EclipseMartialVfxPacket(
                            EclipseMartialVfxPacket.KIND_DASH_AFTERIMAGE,
                            p.x, p.y, p.z, dest.x, dest.y, dest.z,
                            player.getYRot(), player.getXRot(),
                            visual, i, 1.0f));
        }

        player.teleportTo(dest.x, dest.y, dest.z);
        player.setDeltaMovement(dir.scale(0.32).add(0.0, 0.08, 0.0));
        player.hurtMarked = true;
        player.fallDistance = 0.0f;

        player.level().playSound(null, dest.x, dest.y, dest.z,
                ModSounds.ECLIPSE_DASH.get(), SoundSource.PLAYERS, 0.85f,
                state.stance() == EclipseMartialState.STANCE_SOLAR ? 1.12f : 0.92f);

        EclipseMartialData.write(player, state);
        EclipseMartialSyncPacket.send(player, state.qi(), state.stance(), state.comboStep(),
                state.isHarmonyActive(now), state.isDragonSlayerActive(now), 0);
        return true;
    }

    private void openSoftParry(ServerPlayer player, EclipseMartialState state, ItemStack stack, long now) {
        if (!state.tryOpenParry(now)) return;

        int stage = LegendaryStage.of(stack);
        EclipseVisualState visual = EclipseMartialState.visualStateForStance(
                state.stance(), state.isHarmonyActive(now), stage);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.55f, 1.35f);
        EclipseMartialVfxPacket.broadcast(player.serverLevel(), player.getX(), player.getY() + 1.0, player.getZ(),
                new EclipseMartialVfxPacket(
                        EclipseMartialVfxPacket.KIND_QI_CHARGE_RING,
                        player.getX(), player.getY() + 0.15, player.getZ(),
                        player.getX(), player.getY() + 0.15, player.getZ(),
                        player.getYRot(), player.getXRot(),
                        visual, 1, 0.78f));
    }

    /** Tier 1 (8–16t, CD 24t): Kiếm Khí Lướt — 5-block dash slashing hostiles along path for 1.8x dmg. */
    private void executeTier1Dash(ServerPlayer player, EclipseMartialState state, ItemStack stack, long now) {
        if (now < state.skillCooldownUntilTick()) return;
        state.setSkillCooldownUntilTick(now + EclipseMartialState.TIER1_COOLDOWN_TICKS);
        state.setLastCombatTick(now);
        state.setLastDecayTick(now);

        int stage = LegendaryStage.of(stack);
        EclipseMartialState.StageStats stats = statsOf(stack);
        boolean unholyBranch = stage >= LegendaryStage.STAGE_ADVANCED && LegendaryStage.isUnholyBranch(stack);
        EclipseVisualState visual = EclipseMartialState.visualStateForStance(
                state.stance(), state.isHarmonyActive(now), stage);

        Vec3 origin = player.position();
        Vec3 dir = horizontalLookDirection(player);
        Vec3 dest = computeSafeDashDestination(player, origin, dir, EclipseMartialState.TIER1_DASH_DISTANCE);

        AABB corridor = new AABB(origin, dest).inflate(1.6, 1.4, 1.6);
        List<LivingEntity> victims = player.level().getEntitiesOfClass(LivingEntity.class, corridor,
                e -> WeaponTargeting.isHostile(player, e));

        float dmg = (float) (stats.attackDamage() * EclipseMartialState.TIER1_DMG_MULT);
        float totalDealt = 0.0f;
        for (LivingEntity target : victims) {
            float dealt = dealMartialDamage(player, stack, state, now, target, dmg,
                    stats.armorPierce(), unholyBranch, true);
            totalDealt += dealt;
        }
        if (unholyBranch && totalDealt > 0.0f) {
            player.heal(Math.min(6.0f, totalDealt * EclipseMartialState.LUNAR_MELEE_LIFESTEAL));
        }

        player.teleportTo(dest.x, dest.y, dest.z);
        player.setDeltaMovement(dir.scale(0.35).add(0.0, 0.06, 0.0));
        player.hurtMarked = true;
        player.fallDistance = 0.0f;

        player.level().playSound(null, dest.x, dest.y, dest.z,
                ModSounds.ECLIPSE_DASH.get(), SoundSource.PLAYERS, 0.90f, 1.05f);
        EclipseMartialVfxPacket.broadcast(player.serverLevel(), origin.x, origin.y, origin.z,
                new EclipseMartialVfxPacket(
                        EclipseMartialVfxPacket.KIND_DASH_AFTERIMAGE,
                        origin.x, origin.y, origin.z, dest.x, dest.y, dest.z,
                        player.getYRot(), player.getXRot(), visual, 1, 1.1f));
        EclipseMartialVfxPacket.broadcast(player.serverLevel(), dest.x, dest.y + 1.0, dest.z,
                new EclipseMartialVfxPacket(
                        EclipseMartialVfxPacket.KIND_COMBO_ARC,
                        dest.x, dest.y + 1.0, dest.z, dest.x, dest.y + 1.0, dest.z,
                        player.getYRot(), player.getXRot(), visual, 2, 1.25f));
    }

    /** Tier 2 (17–25t, CD 40t): Bán Nguyệt Kiếm Ba — 12-block crescent wave (spends 50 Qi for +40%). */
    private void executeTier2Wave(ServerPlayer player, EclipseMartialState state, ItemStack stack, long now) {
        if (now < state.skillCooldownUntilTick()) return;
        state.setSkillCooldownUntilTick(now + EclipseMartialState.TIER2_COOLDOWN_TICKS);
        state.setLastCombatTick(now);
        state.setLastDecayTick(now);

        int stage = LegendaryStage.of(stack);
        EclipseMartialState.StageStats stats = statsOf(stack);
        boolean holyBranch = stage >= LegendaryStage.STAGE_ADVANCED && LegendaryStage.isHolyBranch(stack);
        boolean unholyBranch = stage >= LegendaryStage.STAGE_ADVANCED && LegendaryStage.isUnholyBranch(stack);

        boolean empowered = state.spendQi(EclipseMartialState.TIER2_EMPOWER_QI_COST);
        float dmg = (float) (stats.attackDamage() * EclipseMartialState.TIER2_DMG_MULT
                * (empowered ? EclipseMartialState.TIER2_EMPOWER_MULT : 1.0f));
        double width = empowered ? 2.5 : 1.8;
        float vfxScale = empowered ? 1.45f : 1.05f;

        float dealt = launchSwordQiWave(
                player, stack, state, now,
                EclipseMartialState.TIER2_WAVE_RANGE, width, dmg, stats.armorPierce(),
                EclipseMartialState.TIER2_MAX_TARGETS, EclipseMartialState.POISE_TIER2_WAVE,
                vfxScale, holyBranch || stage >= LegendaryStage.STAGE_ABSOLUTE, unholyBranch);

        if (unholyBranch && dealt > 0.0f) {
            player.heal(Math.min(EclipseMartialState.LUNAR_FINISHER_LIFESTEAL_CAP,
                    dealt * EclipseMartialState.LUNAR_MELEE_LIFESTEAL));
        }

        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                ModSounds.ECLIPSE_WAVE.get(), SoundSource.PLAYERS, empowered ? 1.0f : 0.85f,
                empowered ? 1.12f : 1.0f);
    }

    /** Tier 3 (>= 26t, CD 70t / Stage III 56t): Stage-evolving Tuyệt Kỹ + Điểm Hoàn Mỹ (+35% & echo). */
    private void executeTier3Finisher(ServerPlayer player, EclipseMartialState state, ItemStack stack,
                                      long now, boolean perfectTiming, boolean harmonyActive) {
        if (now < state.skillCooldownUntilTick()) return;
        int stage = LegendaryStage.of(stack);
        state.setSkillCooldownUntilTick(now + EclipseMartialState.tier3Cooldown(stage));
        state.setLastCombatTick(now);
        state.setLastDecayTick(now);

        boolean holyBranch = stage >= LegendaryStage.STAGE_ADVANCED && LegendaryStage.isHolyBranch(stack);
        boolean unholyBranch = stage >= LegendaryStage.STAGE_ADVANCED && LegendaryStage.isUnholyBranch(stack);
        EclipseMartialState.StageStats stats = statsOf(stack);
        float totalDamage = EclipseMartialState.computeFinisherDamage(
                stage, holyBranch, unholyBranch, perfectTiming, harmonyActive);
        float poise = EclipseMartialState.computeFinisherPoise(perfectTiming);

        if (stage >= LegendaryStage.STAGE_ABSOLUTE) {
            // Stage III — Nhật Thực Quy Nguyên: dimensional cleave -> 0.3s quiet sheathe pause -> 7-layer Eclipse Burst!
            Vec3 center = resolveFinisherCenter(player, 4.0);
            AABB area = new AABB(center, center).inflate(7.0, 3.5, 7.0);
            List<LivingEntity> victims = player.level().getEntitiesOfClass(LivingEntity.class, area,
                    e -> WeaponTargeting.isHostile(player, e));
            int[] ids = victims.stream().mapToInt(Entity::getId).toArray();

            // Hairline dimensional slash cues during the quiet 6-tick pause
            EclipseMartialVfxPacket.broadcast(player.serverLevel(), center.x, center.y + 1.0, center.z,
                    new EclipseMartialVfxPacket(
                            EclipseMartialVfxPacket.KIND_SHEATHE_SLASH,
                            center.x, center.y + 1.0, center.z,
                            center.x, center.y + 1.0, center.z,
                            player.getYRot(), player.getXRot(),
                            EclipseVisualState.BALANCED, 3, 2.2f));
            for (int i = 0; i < Math.min(4, victims.size()); i++) {
                LivingEntity v = victims.get(i);
                EclipseMartialVfxPacket.broadcast(player.serverLevel(), v.getX(), v.getY() + v.getBbHeight() * 0.5, v.getZ(),
                        new EclipseMartialVfxPacket(
                                EclipseMartialVfxPacket.KIND_SHEATHE_SLASH,
                                v.getX(), v.getY() + v.getBbHeight() * 0.5, v.getZ(),
                                v.getX(), v.getY() + v.getBbHeight() * 0.5, v.getZ(),
                                player.getYRot(), player.getXRot(),
                                EclipseVisualState.BALANCED, i + 1, 1.4f));
            }
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                    ModSounds.ECLIPSE_DASH.get(), SoundSource.PLAYERS, 0.70f, 1.35f);

            EclipseMartialData.scheduleSheathePop(player, new EclipseMartialData.PendingSheathePop(
                    now + EclipseMartialState.SHEATHE_POP_DELAY_TICKS,
                    EclipseMartialData.SHEATHE_KIND_ABSOLUTE,
                    center.x, center.y + 1.0, center.z,
                    player.getYRot(), player.getXRot(),
                    totalDamage, stats.armorPierce(), 7.0,
                    harmonyActive, perfectTiming, stage, holyBranch, unholyBranch, ids));
            if (perfectTiming) {
                emitPerfectEchoSlash(player, center, EclipseVisualState.BALANCED);
            }
            return;
        }

        if (stage == LegendaryStage.STAGE_ADVANCED && unholyBranch) {
            // Stage II Lunar — U Nguyệt Đoạn Hồn: blink/slash through up to 5 targets across 12 blocks -> 0.3s sheathe pop!
            Vec3 eye = player.getEyePosition();
            Vec3 look = player.getLookAngle();
            AABB search = player.getBoundingBox().expandTowards(look.scale(12.0)).inflate(3.0);
            List<LivingEntity> candidates = player.level().getEntitiesOfClass(LivingEntity.class, search,
                    e -> WeaponTargeting.isHostile(player, e) && e.distanceToSqr(player) <= 144.0);
            candidates.sort(Comparator.comparingDouble(e -> e.distanceToSqr(player)));
            List<LivingEntity> selected = candidates.subList(0, Math.min(5, candidates.size()));

            Vec3 prev = player.position();
            int[] ids = new int[selected.size()];
            for (int i = 0; i < selected.size(); i++) {
                LivingEntity target = selected.get(i);
                ids[i] = target.getId();
                Vec3 pos = target.position();
                EclipseMartialVfxPacket.broadcast(player.serverLevel(), prev.x, prev.y, prev.z,
                        new EclipseMartialVfxPacket(
                                EclipseMartialVfxPacket.KIND_DASH_AFTERIMAGE,
                                prev.x, prev.y, prev.z, pos.x, pos.y, pos.z,
                                player.getYRot(), player.getXRot(), EclipseVisualState.LUNAR, i, 1.0f));
                EclipseMartialVfxPacket.broadcast(player.serverLevel(), target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                        new EclipseMartialVfxPacket(
                                EclipseMartialVfxPacket.KIND_SHEATHE_SLASH,
                                target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                                target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                                player.getYRot(), player.getXRot(), EclipseVisualState.LUNAR, i, 1.35f));
                prev = pos;
            }

            Vec3 finalPos = selected.isEmpty()
                    ? computeSafeDashDestination(player, player.position(), horizontalLookDirection(player), 6.0)
                    : computeSafeDashDestination(player, prev, horizontalLookDirection(player), 1.8);
            player.teleportTo(finalPos.x, finalPos.y, finalPos.z);
            player.fallDistance = 0.0f;
            player.level().playSound(null, finalPos.x, finalPos.y, finalPos.z,
                    ModSounds.ECLIPSE_DASH.get(), SoundSource.PLAYERS, 0.90f, 0.88f);

            EclipseMartialData.scheduleSheathePop(player, new EclipseMartialData.PendingSheathePop(
                    now + EclipseMartialState.SHEATHE_POP_DELAY_TICKS,
                    EclipseMartialData.SHEATHE_KIND_LUNAR,
                    finalPos.x, finalPos.y + 1.0, finalPos.z,
                    player.getYRot(), player.getXRot(),
                    totalDamage, stats.armorPierce(), 4.5,
                    harmonyActive, perfectTiming, stage, false, true, ids));
            if (perfectTiming) {
                emitPerfectEchoSlash(player, finalPos, EclipseVisualState.LUNAR);
            }
            return;
        }

        if (stage == LegendaryStage.STAGE_ADVANCED && holyBranch) {
            // Stage II Solar — Đại Nhật Phần Thiên: 6-block solar pillar + team heal + Solar Scorch
            Vec3 center = resolveFinisherCenter(player, 3.5);
            AABB area = new AABB(center, center).inflate(6.0, 3.5, 6.0);
            List<LivingEntity> victims = player.level().getEntitiesOfClass(LivingEntity.class, area,
                    e -> WeaponTargeting.isHostile(player, e));
            for (LivingEntity e : victims) {
                dealMartialDamage(player, stack, state, now, e, totalDamage, stats.armorPierce(), false, true);
                EclipseMartialData.applySolarScorch(e, player, now);
                applyWardenDragonPoise(e, player, poise);
            }
            triggerSolarTeamHeal(player);
            player.level().playSound(null, center.x, center.y, center.z,
                    ModSounds.ECLIPSE_DETONATE_HOLY.get(), SoundSource.PLAYERS, 1.0f, 1.05f);
            sendBurstPacket(player.serverLevel(), center.x, center.y + 1.0, center.z,
                    player.getYRot(), player.getXRot(), EclipseVisualState.SOLAR, stage, perfectTiming, false);
            if (perfectTiming) {
                emitPerfectEchoSlash(player, center, EclipseVisualState.SOLAR);
            }
            return;
        }

        // Stage I — Nhật Nguyệt Trảm: dual gold-violet vortex (4.5-block radius, 3.8x dmg)
        Vec3 center = resolveFinisherCenter(player, 3.0);
        AABB area = new AABB(center, center).inflate(4.5, 3.0, 4.5);
        List<LivingEntity> victims = player.level().getEntitiesOfClass(LivingEntity.class, area,
                e -> WeaponTargeting.isHostile(player, e));
        for (LivingEntity e : victims) {
            dealMartialDamage(player, stack, state, now, e, totalDamage, stats.armorPierce(), false, true);
            applyWardenDragonPoise(e, player, poise);
        }
        player.level().playSound(null, center.x, center.y, center.z,
                ModSounds.ECLIPSE_DETONATE_BALANCE.get(), SoundSource.PLAYERS, 0.95f, 1.15f);
        sendBurstPacket(player.serverLevel(), center.x, center.y + 1.0, center.z,
                player.getYRot(), player.getXRot(), EclipseVisualState.BALANCED, stage, perfectTiming, true);
        if (perfectTiming) {
            emitPerfectEchoSlash(player, center, EclipseVisualState.BALANCED);
        }
    }

    /**
     * Resolves a scheduled 0.3s quiet sheathe pause (Stage II Lunar &amp; Stage III Absolute).
     */
    public static void executePendingSheathePop(ServerPlayer player, EclipseMartialData.PendingSheathePop pop) {
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        EclipseMartialState state = EclipseMartialData.read(player);
        ItemStack stack = player.getMainHandItem();
        float poise = EclipseMartialState.computeFinisherPoise(pop.perfect());

        level.playSound(null, pop.x(), pop.y(), pop.z(),
                ModSounds.ECLIPSE_SHEATHE_POP.get(), SoundSource.PLAYERS, 1.0f, 1.0f);

        Set<LivingEntity> victims = new HashSet<>();
        for (int id : pop.targetIds()) {
            Entity ent = level.getEntity(id);
            if (ent instanceof LivingEntity living && WeaponTargeting.isHostile(player, living)) {
                victims.add(living);
            }
        }
        if (pop.kind() == EclipseMartialData.SHEATHE_KIND_ABSOLUTE || victims.isEmpty()) {
            AABB area = new AABB(pop.x(), pop.y(), pop.z(), pop.x(), pop.y(), pop.z())
                    .inflate(pop.radius(), 3.5, pop.radius());
            victims.addAll(level.getEntitiesOfClass(LivingEntity.class, area,
                    e -> WeaponTargeting.isHostile(player, e)));
        }

        float totalDealt = 0.0f;
        for (LivingEntity e : victims) {
            float dmg = pop.damage();
            if (pop.unholyBranch() && e.getMaxHealth() > 0f
                    && (e.getHealth() / e.getMaxHealth()) < EclipseMartialState.LUNAR_EXECUTE_HP_THRESHOLD) {
                dmg *= EclipseMartialState.LUNAR_EXECUTE_DMG_MULT;
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                        EclipseMartialState.LUNAR_EXECUTE_SLOW_TICKS, 1, false, true));
            }
            if (state.isDragonSlayerActive(now) && (e instanceof WardenDragonEntity || e instanceof Warden)) {
                dmg *= EclipseMartialState.DRAGON_SLAYER_DMG_MULT;
            }
            float dealt = dealSplitSkillDamage(player, e, dmg, pop.armorPierce());
            totalDealt += dealt;
            applyWardenDragonPoise(e, player, poise);

            if (pop.kind() == EclipseMartialData.SHEATHE_KIND_ABSOLUTE) {
                // Stage III Nhật Thực Quy Nguyên always applies Solar Scorch + Slowness!
                EclipseMartialData.applySolarScorch(e, player, now);
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1, false, true));
            }

            // Crisp radial shockwave knockback
            double kx = e.getX() - pop.x();
            double kz = e.getZ() - pop.z();
            double len = Math.sqrt(kx * kx + kz * kz);
            if (len > 1.0e-4) {
                e.push((kx / len) * 0.55, 0.22, (kz / len) * 0.55);
                e.hurtMarked = true;
            }
        }

        if (pop.holyBranch()) {
            triggerSolarTeamHeal(player);
        }
        if (pop.unholyBranch() && totalDealt > 0.0f) {
            player.heal(EclipseMartialState.computeLunarLifesteal(totalDealt, true));
        }

        if (pop.kind() == EclipseMartialData.SHEATHE_KIND_ABSOLUTE) {
            level.playSound(null, pop.x(), pop.y(), pop.z(),
                    ModSounds.ECLIPSE_DETONATE_BALANCE.get(), SoundSource.PLAYERS, 1.0f, 1.0f);
            level.sendParticles(ParticleTypes.FLASH, pop.x(), pop.y(), pop.z(), 1, 0, 0, 0, 0);
            sendBurstPacket(level, pop.x(), pop.y(), pop.z(), pop.yaw(), pop.pitch(),
                    EclipseVisualState.BALANCED, pop.stage(), true, true);
        } else {
            level.playSound(null, pop.x(), pop.y(), pop.z(),
                    ModSounds.ECLIPSE_DETONATE_UNHOLY.get(), SoundSource.PLAYERS, 0.95f, 1.15f);
            sendBurstPacket(level, pop.x(), pop.y(), pop.z(), pop.yaw(), pop.pitch(),
                    EclipseVisualState.LUNAR, pop.stage(), pop.perfect(), false);
        }

        if (stack.getItem() instanceof EclipseBladeItem) {
            EclipseMartialSyncPacket.sendIfChanged(player, state, now, 0);
        }
    }

    // ===== Shared Martial Combat Helpers =====

    /**
     * Explicit primary-target eligibility for Eclipse Blade melee combos.
     * Works on all living non-player/non-allied mobs (including golems, neutral mobs, test dummies,
     * villagers, and bosses), while AoE waves/finishers remain gated on {@link WeaponTargeting#isHostile}.
     */
    public static boolean isDetonatableTarget(@Nullable Player wielder, @Nullable LivingEntity target) {
        if (target == null || !target.isAlive() || target.isSpectator()) return false;
        if (target instanceof Player) return false;
        if (target instanceof ArmorStand) return false;
        if (wielder != null) {
            if (target == wielder) return false;
            if (target.isAlliedTo(wielder) || wielder.isAlliedTo(target)) return false;
        }
        return true;
    }

    public static boolean hasRelic(Player player) {
        PlayerDualityData data = player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).orElse(null);
        return data != null && data.hasRelicEquipped();
    }

    public static float launchSwordQiWave(ServerPlayer player, ItemStack stack, EclipseMartialState state,
                                          long now, double range, double halfWidth, float baseDamage,
                                          float armorPierce, int maxTargets, float poisePerHit,
                                          float vfxScale, boolean applySolarScorch, boolean applyLunarExecute) {
        Vec3 eye = player.getEyePosition().subtract(0.0, 0.25, 0.0);
        Vec3 look = player.getLookAngle().normalize();
        Vec3 end = eye.add(look.scale(range));

        AABB sweepBox = new AABB(eye, end).inflate(halfWidth);
        List<LivingEntity> candidates = player.level().getEntitiesOfClass(LivingEntity.class, sweepBox,
                e -> WeaponTargeting.isHostile(player, e));
        candidates.sort(Comparator.comparingDouble(e -> e.distanceToSqr(player)));

        int stage = LegendaryStage.of(stack);
        EclipseVisualState visual = EclipseMartialState.visualStateForStance(
                state.stance(), state.isHarmonyActive(now), stage);

        EclipseMartialVfxPacket.broadcast(player.serverLevel(), eye.x, eye.y, eye.z,
                new EclipseMartialVfxPacket(
                        EclipseMartialVfxPacket.KIND_CRESCENT_WAVE,
                        eye.x, eye.y, eye.z, end.x, end.y, end.z,
                        player.getYRot(), player.getXRot(), visual, stage, vfxScale));

        int hits = 0;
        float totalDealt = 0.0f;
        for (LivingEntity e : candidates) {
            if (hits >= maxTargets) break;
            Vec3 toTarget = e.getBoundingBox().getCenter().subtract(eye);
            double proj = toTarget.dot(look);
            if (proj < -0.5 || proj > range + 1.0) continue;
            Vec3 closest = eye.add(look.scale(Mth.clamp(proj, 0.0, range)));
            if (closest.distanceToSqr(e.getBoundingBox().getCenter()) > (halfWidth + e.getBbWidth() * 0.6) * (halfWidth + e.getBbWidth() * 0.6)) {
                continue;
            }
            float dealt = dealMartialDamage(player, stack, state, now, e, baseDamage,
                    armorPierce, applyLunarExecute, true);
            totalDealt += dealt;
            if (applySolarScorch) {
                EclipseMartialData.applySolarScorch(e, player, now);
            }
            if (poisePerHit > 0.0f) {
                applyWardenDragonPoise(e, player, poisePerHit);
            }
            hits++;
        }
        return totalDealt;
    }

    public static float dealMartialDamage(ServerPlayer player, ItemStack stack, EclipseMartialState state,
                                          long now, LivingEntity target, float baseDamage,
                                          float armorPierce, boolean lunarExecute, boolean allowCrit) {
        float dmg = baseDamage;
        if (lunarExecute && target.getMaxHealth() > 0f
                && (target.getHealth() / target.getMaxHealth()) < EclipseMartialState.LUNAR_EXECUTE_HP_THRESHOLD) {
            dmg *= EclipseMartialState.LUNAR_EXECUTE_DMG_MULT;
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                    EclipseMartialState.LUNAR_EXECUTE_SLOW_TICKS, 1, false, true));
        }
        if (state.isDragonSlayerActive(now) && (target instanceof WardenDragonEntity || target instanceof Warden)) {
            dmg *= EclipseMartialState.DRAGON_SLAYER_DMG_MULT;
        }
        if (allowCrit && LegendaryStage.of(stack) >= LegendaryStage.STAGE_ABSOLUTE
                && player.getRandom().nextFloat() < EclipseMartialState.ABSOLUTE_CRIT_CHANCE) {
            dmg *= EclipseMartialState.ABSOLUTE_CRIT_MULT;
            player.serverLevel().sendParticles(ParticleTypes.CRIT,
                    target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(),
                    6, 0.25, 0.25, 0.25, 0.12);
        }
        return dealSplitSkillDamage(player, target, dmg, armorPierce);
    }

    /** Re-entrancy guard so Eclipse Blade skill splits never trigger melee {@code onAttack}. */
    private static final ThreadLocal<Boolean> IN_MARTIAL_SKILL = ThreadLocal.withInitial(() -> Boolean.FALSE);

    public static boolean isInMartialSkill() {
        return Boolean.TRUE.equals(IN_MARTIAL_SKILL.get());
    }

    public static void runInMartialSkill(Runnable action) {
        boolean prev = Boolean.TRUE.equals(IN_MARTIAL_SKILL.get());
        IN_MARTIAL_SKILL.set(Boolean.TRUE);
        try {
            action.run();
        } finally {
            if (prev) {
                IN_MARTIAL_SKILL.set(Boolean.TRUE);
            } else {
                IN_MARTIAL_SKILL.remove();
            }
        }
    }

    /**
     * Deals skill damage split cleanly between physical and armor-piercing {@code indirectMagic},
     * bypassing i-frames via {@link DualityDamageTypes#through} so multi-step combos and detonations
     * always register full damage without re-entering {@code EclipseBladeEvents.onAttack}.
     */
    public static float dealSplitSkillDamage(ServerPlayer player, LivingEntity e, float totalDamage, float armorPierce) {
        if (totalDamage <= 0.0f || !e.isAlive()) return 0.0f;
        float pierceFrac = Mth.clamp(armorPierce, 0.0f, 1.0f);
        float magicPart = totalDamage * pierceFrac;
        float physPart = totalDamage - magicPart;

        var physSource = player.level().damageSources().mobAttack(player);
        var magicSource = player.level().damageSources().indirectMagic(null, player);

        runInMartialSkill(() -> {
            if (physPart > 0.0f) {
                DualityDamageTypes.through(e, physSource, physPart);
            }
            if (magicPart > 0.0f && e.isAlive()) {
                DualityDamageTypes.through(e, magicSource, magicPart);
            }
        });
        return totalDamage;
    }

    /** Stage II Solar passive — Dương Viêm Hộ Tâm: +4 HP self, +3 HP allies in 7 blocks, cleanse 1 debuff. */
    public static void triggerSolarTeamHeal(ServerPlayer player) {
        player.heal(EclipseMartialState.SOLAR_HEAL_SELF);
        cleanseOneNegativeDebuff(player);
        AABB area = player.getBoundingBox().inflate(EclipseMartialState.SOLAR_ALLY_RADIUS);
        for (LivingEntity ally : player.level().getEntitiesOfClass(LivingEntity.class, area,
                e -> WeaponTargeting.isAlly(player, e))) {
            ally.heal(EclipseMartialState.SOLAR_HEAL_ALLY);
            cleanseOneNegativeDebuff(ally);
        }
    }

    private static void cleanseOneNegativeDebuff(LivingEntity entity) {
        for (MobEffect effect : SOLAR_CLEANSE_ORDER) {
            if (entity.hasEffect(effect)) {
                entity.removeEffect(effect);
                return;
            }
        }
    }

    /**
     * Sculk Resonance (Hấp Thụ Long Tức): converts Darkness effect / DARKNESS elemental aura
     * into +105 Kiếm Ý and 5s Sát Long (+20% dmg vs Warden Dragon &amp; Warden).
     */
    public static boolean trySculkResonance(ServerPlayer player, EclipseMartialState state, long now, boolean hasRelic) {
        boolean hadEffect = player.hasEffect(MobEffects.DARKNESS);
        boolean hadAura = ElementAPI.hasElement(player, ElementIds.DARKNESS);
        if (!hadEffect && !hadAura) return false;

        if (hadEffect) player.removeEffect(MobEffects.DARKNESS);
        if (hadAura) ElementAPI.removeElement(player, ElementIds.DARKNESS);

        state.grantSculkResonance(now, hasRelic);
        player.serverLevel().sendParticles(ParticleTypes.SCULK_SOUL,
                player.getX(), player.getY() + 1.0, player.getZ(),
                8, 0.35, 0.4, 0.35, 0.04);
        return true;
    }

    public static void applyWardenDragonPoise(LivingEntity target, ServerPlayer player, float poise) {
        if (poise <= 0.0f) return;
        if (target instanceof WardenDragonEntity dragon) {
            dragon.applySonicPoiseDamage(poise, player);
        }
    }

    public static void sendBurstPacket(ServerLevel level, double x, double y, double z,
                                       float yaw, float pitch, EclipseVisualState state,
                                       int stage, boolean fullAlign, boolean equilibrium) {
        ModNetwork.CHANNEL.send(
                PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(x, y, z, 64.0, level.dimension())),
                new EclipseBurstVfxPacket(x, y, z, yaw, pitch, state, 5, stage, fullAlign, equilibrium));
    }

    private static void emitPerfectEchoSlash(ServerPlayer player, Vec3 center, EclipseVisualState visual) {
        EclipseMartialVfxPacket.broadcast(player.serverLevel(), center.x, center.y + 1.0, center.z,
                new EclipseMartialVfxPacket(
                        EclipseMartialVfxPacket.KIND_COMBO_ARC,
                        center.x, center.y + 1.0, center.z,
                        center.x, center.y + 1.0, center.z,
                        player.getYRot(), player.getXRot(), visual, 3, 1.85f));
    }

    private static Vec3 resolveFinisherCenter(ServerPlayer player, double forwardOffset) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        Vec3 far = eye.add(look.scale(10.0));
        BlockHitResult wall = player.level().clip(new ClipContext(
                eye, far, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        double reach = wall.getType() == HitResult.Type.MISS ? 10.0 : eye.distanceTo(wall.getLocation());

        AABB box = player.getBoundingBox().inflate(10.0);
        List<LivingEntity> candidates = player.level().getEntitiesOfClass(LivingEntity.class, box,
                e -> WeaponTargeting.isHostile(player, e) && player.hasLineOfSight(e));
        if (!candidates.isEmpty()) {
            List<AABB> boxes = new ArrayList<>(candidates.size());
            for (LivingEntity c : candidates) boxes.add(c.getBoundingBox());
            int picked = EclipseBladeTargeting.pick(eye, look, reach, 10.0, boxes);
            if (picked != EclipseBladeTargeting.NONE) {
                return candidates.get(picked).position();
            }
        }
        Vec3 horiz = horizontalLookDirection(player);
        return player.position().add(horiz.scale(Math.min(forwardOffset, reach)));
    }

    private static Vec3 horizontalLookDirection(Player player) {
        Vec3 look = player.getLookAngle();
        Vec3 horiz = new Vec3(look.x, 0.0, look.z);
        return horiz.lengthSqr() > 1.0e-4 ? horiz.normalize() : new Vec3(0.0, 0.0, 1.0);
    }

    private static Vec3 horizontalDashDirection(Player player) {
        Vec3 vel = player.getDeltaMovement();
        Vec3 horizVel = new Vec3(vel.x, 0.0, vel.z);
        if (horizVel.lengthSqr() > 0.02) {
            return horizVel.normalize();
        }
        return horizontalLookDirection(player);
    }

    private static Vec3 computeSafeDashDestination(Player player, Vec3 origin, Vec3 dir, double distance) {
        Vec3 startEye = origin.add(0.0, 0.9, 0.0);
        Vec3 targetEye = startEye.add(dir.scale(distance));
        BlockHitResult hit = player.level().clip(new ClipContext(
                startEye, targetEye, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        double safeDist = hit.getType() == HitResult.Type.MISS
                ? distance
                : Math.max(0.0, startEye.distanceTo(hit.getLocation()) - 0.65);
        return origin.add(dir.scale(safeDist));
    }

    // ===== Display & Tooltip =====

    @Override
    public Component getName(ItemStack stack) {
        int stage = LegendaryStage.of(stack);
        if (stage >= LegendaryStage.STAGE_ABSOLUTE) {
            return Component.translatable("item.duality.eclipse_blade.stage3");
        }
        if (stage == LegendaryStage.STAGE_ADVANCED) {
            if (LegendaryStage.isHolyBranch(stack)) {
                return Component.translatable("item.duality.eclipse_blade.stage2.holy");
            }
            if (LegendaryStage.isUnholyBranch(stack)) {
                return Component.translatable("item.duality.eclipse_blade.stage2.unholy");
            }
        }
        return super.getName(stack);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return LegendaryStage.of(stack) >= LegendaryStage.STAGE_ADVANCED || super.isFoil(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        FactionWeaponTooltip.appendDualIdentity(tooltip, EquipmentRarity.LEGENDARY);
        int stage = LegendaryStage.of(stack);
        boolean absolute = stage >= LegendaryStage.STAGE_ABSOLUTE;
        EclipseMartialState.StageStats stats = statsOf(stack);

        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.title")
                .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.stage",
                        stage, LegendaryStage.STAGE_ABSOLUTE, stageName(stack, stage))
                .withStyle(ChatFormatting.AQUA));
        ForgeTooltip.appendNextForge(tooltip, stack);
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.lore1")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.lore2")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());

        // Martial Arts Controls (Nhật Nguyệt Kiếm Pháp)
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.martial.header")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.martial.combo")
                .withStyle(ChatFormatting.WHITE));
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.martial.parry",
                        pct(EclipseMartialState.parryDamageNegation(stage)))
                .withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.martial.charge",
                        pct(stats.armorPierce()))
                .withStyle(ChatFormatting.YELLOW));
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.martial.stance",
                        String.format("%.1f", EclipseMartialState.dashCooldown(stage, false) / 20.0))
                .withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.martial.dragonslayer")
                .withStyle(ChatFormatting.DARK_AQUA));
        tooltip.add(Component.empty());

        if (stage >= LegendaryStage.STAGE_ADVANCED && LegendaryStage.isHolyBranch(stack)) {
            tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.branch.solar_v3")
                    .withStyle(ChatFormatting.YELLOW));
        } else if (stage >= LegendaryStage.STAGE_ADVANCED && LegendaryStage.isUnholyBranch(stack)) {
            tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.branch.lunar_v3")
                    .withStyle(ChatFormatting.DARK_PURPLE));
        }
        if (absolute) {
            tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.branch.absolute_v3")
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        if (stage >= LegendaryStage.STAGE_ADVANCED) {
            tooltip.add(Component.empty());
        }

        // Optional Relic Resonance Bonus (never required for core martial gameplay)
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.passives.header")
                .withStyle(ChatFormatting.DARK_PURPLE));
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.passives.resonance",
                        pct(EclipseMartialState.RELIC_CHARGE_SPEED_BONUS),
                        pct(EclipseMartialState.RELIC_QI_GAIN_MULT - 1.0f))
                .withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.passives.edge_unholy",
                        pct(EclipseBladeEvents.UNHOLY_MAX_BONUS))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.passives.edge_holy",
                        pct(EclipseBladeEvents.HOLY_MAX_PENALTY))
                .withStyle(ChatFormatting.RED));
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.passives.harvest_holy",
                        EclipseBladeEvents.HARVEST_HOLY_CLEANSE)
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.passives.harvest_unholy",
                        plain(EclipseBladeEvents.HARVEST_UNHOLY_HEAL / 2f),
                        EclipseBladeEvents.HARVEST_UNHOLY_CORRUPTION)
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.passives.presence",
                        plain((float) EclipseBladeEvents.PRESENCE_RADIUS))
                .withStyle(ChatFormatting.GRAY));
    }

    private static String plain(float value) {
        return value == Math.rint(value) ? String.valueOf((int) value) : String.valueOf(value);
    }

    private static int pct(float fraction) {
        return Math.round(fraction * 100f);
    }

    private static Component stageName(ItemStack stack, int stage) {
        if (stage >= LegendaryStage.STAGE_ABSOLUTE) {
            return Component.translatable("item.duality.eclipse_blade.stage3");
        }
        if (stage == LegendaryStage.STAGE_ADVANCED) {
            if (LegendaryStage.isHolyBranch(stack)) {
                return Component.translatable("item.duality.eclipse_blade.stage2.holy");
            }
            if (LegendaryStage.isUnholyBranch(stack)) {
                return Component.translatable("item.duality.eclipse_blade.stage2.unholy");
            }
        }
        return Component.translatable("item.duality.eclipse_blade");
    }

    // ===== 3D GeckoLib poly_mesh item renderer =====

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private final BlockEntityWithoutLevelRenderer renderer =
                    new com.ember.duality.eclipse.client.EclipseBladeItemRenderer();

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return this.renderer;
            }
        });
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // Static sculpted solar-lunar greatsword uses clean vanilla swings + coded 3D VFX.
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }
}
