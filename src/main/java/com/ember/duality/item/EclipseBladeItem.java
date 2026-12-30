package com.ember.duality.item;

import com.ember.duality.capability.DualityCapability;
import com.ember.duality.capability.PlayerDualityData;
import com.ember.duality.eclipse.EclipseBurstVfxPacket;
import com.ember.duality.eclipse.EclipseMartialData;
import com.ember.duality.eclipse.EclipseMartialState;
import com.ember.duality.eclipse.EclipseMartialSyncPacket;
import com.ember.duality.eclipse.EclipseMartialVfxPacket;
import com.ember.duality.eclipse.EclipseSwordQiEntity;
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
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Eclipse Blade v3.1.0 — Streamlined 2-button Sword-Qi Greatsword:
 * <ol>
 *   <li><b>Left-Click 4-Hit Combo:</b> builds Nội Công stacks ({@code 0..3}, full 4-hit cycle = +1 stack).</li>
 *   <li><b>Hold Right-Click (Vận Công) &amp; Release:</b> self-charges cleanly from 0 -> 1 -> 2 -> 3
 *       stacks (twice as fast per tier already backed by an LMB stack!), then unleashes a real traveling
 *       horizontal {@link EclipseSwordQiEntity} slash. Releasing consumes only the released tier's
 *       stacks with matching cooldown; Tier 3 alone pierces solid blocks and suffers zero distance falloff.</li>
 * </ol>
 *
 * <p>No Parry, no Shift+RMB dash, and no crafting recipes cluttering the tooltip (recipes are now
 * fully visible in JEI via {@link LegendaryForgeRecipe}).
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

    // ===== 2-Button Sword-Qi Controls =====

    @Override
    public int getUseDuration(ItemStack stack) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE; // Clean custom 1P horizontal draw tilt lives in EclipseBladeItemRenderer.
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        return InteractionResult.PASS;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResultHolder.pass(stack);
        }

        if (level.isClientSide) {
            if (com.ember.duality.eclipse.EclipseMartialClientState.cooldownRemainingTicks() > 0) {
                return InteractionResultHolder.fail(stack);
            }
            player.startUsingItem(hand);
            return InteractionResultHolder.consume(stack);
        }

        if (player instanceof ServerPlayer sp) {
            long now = sp.level().getGameTime();
            EclipseMartialState state = EclipseMartialData.read(sp);
            if (state.isOnCooldown(now)) {
                EclipseMartialSyncPacket.sendIfChanged(sp, state, now, state.qi(), 0, 0);
                return InteractionResultHolder.fail(stack);
            }
            EclipseMartialData.beginCharge(sp, state.qi());
            sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                    ModSounds.ECLIPSE_QI_CHARGE.get(), SoundSource.PLAYERS, 0.45f, 0.90f);
            EclipseMartialSyncPacket.sendIfChanged(sp, state, now, state.qi(), 0,
                    EclipseMartialState.chargeProgressPercent(0, EclipseMartialState.qiTiers(state.qi())));
        }

        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remainingUseDuration) {
        if (level.isClientSide || !(entity instanceof ServerPlayer sp)) return;
        int rawTicks = getUseDuration(stack) - remainingUseDuration;
        if (rawTicks <= 0) return;

        long now = sp.level().getGameTime();
        EclipseMartialState state = EclipseMartialData.read(sp);
        int initQi = EclipseMartialData.getChargeInitQi(sp);
        int initStacks = EclipseMartialData.getChargeInitStacks(sp);

        int tier = EclipseMartialState.resolveChargeTier(rawTicks, initStacks);
        int progress = EclipseMartialState.chargeProgressPercent(rawTicks, initStacks);
        int displayedQi = EclipseMartialState.effectiveDisplayedQiWhileCharging(initQi, initStacks, rawTicks);

        int lastPing = EclipseMartialData.getLastTierPing(sp);
        if (tier > lastPing) {
            EclipseMartialData.setLastTierPing(sp, tier);
            int stage = LegendaryStage.of(stack);
            EclipseVisualState vis = EclipseMartialState.visualStateForStack(
                    stage, LegendaryStage.isHolyBranch(stack), LegendaryStage.isUnholyBranch(stack));

            if (tier == EclipseMartialState.TIER_1) {
                sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                        ModSounds.ECLIPSE_QI_CHARGE.get(), SoundSource.PLAYERS, 0.55f, 1.00f);
            } else if (tier == EclipseMartialState.TIER_2) {
                sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                        ModSounds.ECLIPSE_QI_CHARGE.get(), SoundSource.PLAYERS, 0.65f, 1.20f);
            } else if (tier >= EclipseMartialState.TIER_3) {
                sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                        ModSounds.ECLIPSE_PERFECT_PING.get(), SoundSource.PLAYERS, 0.90f, 1.05f);
            }

            // Single restrained ground ring cue upon crossing each charge tier (never covers camera!)
            EclipseMartialVfxPacket.broadcast(sp.serverLevel(), sp.getX(), sp.getY(), sp.getZ(),
                    new EclipseMartialVfxPacket(
                            EclipseMartialVfxPacket.KIND_QI_CHARGE_RING,
                            sp.getX(), sp.getY() + 0.08, sp.getZ(),
                            sp.getX(), sp.getY() + 0.08, sp.getZ(),
                            sp.getYRot(), sp.getXRot(),
                            vis, tier, tier >= 3 ? 0.65f : 0.55f));
        }

        EclipseMartialSyncPacket.sendIfChanged(sp, state, now, displayedQi, tier, progress);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeCharged) {
        if (level.isClientSide || !(entity instanceof ServerPlayer sp)) return;

        int rawTicks = getUseDuration(stack) - timeCharged;
        int initQi = EclipseMartialData.getChargeInitQi(sp);
        int initStacks = EclipseMartialData.getChargeInitStacks(sp);
        EclipseMartialData.clearCharge(sp);

        long now = sp.level().getGameTime();
        EclipseMartialState state = EclipseMartialData.read(sp);
        int tier = EclipseMartialState.resolveChargeTier(rawTicks, initStacks);

        if (tier <= EclipseMartialState.TIER_NONE || state.isOnCooldown(now)) {
            EclipseMartialSyncPacket.sendIfChanged(sp, state, now, state.qi(), 0, 0);
            return;
        }

        int stage = LegendaryStage.of(stack);
        boolean holyBranch = LegendaryStage.isHolyBranch(stack);
        boolean unholyBranch = LegendaryStage.isUnholyBranch(stack);
        int branch = EclipseMartialState.branchCodeForStack(stage, holyBranch, unholyBranch);
        EclipseMartialState.StageStats stats = statsOf(stack);

        // Consume ONLY the released tier's stacks and preserve any mid-charge Qi grant (e.g. Aegis Save -> 300 Qi).
        int effectiveQi = Math.max(initQi, state.qi());
        state.setQi(EclipseMartialState.qiAfterHybridRelease(effectiveQi, tier));
        state.startCooldown(now, tier, stage);

        // Sculk Resonance bonus if currently carrying Darkness aura/effect
        trySculkResonance(sp, state, now, hasRelic(sp));

        float baseDmg = EclipseMartialState.computeSwordQiBaseDamage(stage, holyBranch, unholyBranch, tier);
        float yaw = sp.getYRot();
        float pitch = sp.getXRot();
        Vec3 dir = EclipseSwordQiEntity.directionFromYawPitch(yaw, pitch);
        Vec3 origin = sp.getEyePosition().subtract(0.0, 0.25, 0.0).add(dir.scale(1.1));
        float rollDeg = (tier == 1 ? -10.0f : (tier == 2 ? 14.0f : -18.0f));

        EclipseSwordQiEntity.spawn(sp.serverLevel(), sp, origin, yaw, pitch,
                tier, stage, branch, false, baseDmg, stats.armorPierce(), rollDeg);

        sp.swing(InteractionHand.MAIN_HAND, true);

        EclipseVisualState vis = EclipseMartialState.visualStateForStack(stage, holyBranch, unholyBranch);
        // Crisp muzzle cleave arc scaled by tier
        EclipseMartialVfxPacket.broadcast(sp.serverLevel(), origin.x, origin.y, origin.z,
                new EclipseMartialVfxPacket(
                        EclipseMartialVfxPacket.KIND_COMBO_ARC,
                        origin.x, origin.y, origin.z,
                        origin.x + dir.x * 2.0, origin.y + dir.y * 2.0, origin.z + dir.z * 2.0,
                        yaw, pitch,
                        vis, tier >= EclipseMartialState.TIER_3 ? 3 : 0,
                        tier == EclipseMartialState.TIER_1 ? 1.15f : (tier == EclipseMartialState.TIER_2 ? 1.65f : 2.35f)));

        // Layered tier-scaled release SFX (+ shockwave flash on Tier 3)
        if (tier == EclipseMartialState.TIER_1) {
            sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                    ModSounds.ECLIPSE_WAVE.get(), SoundSource.PLAYERS, 0.75f, 1.22f);
            sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                    SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.55f, 1.30f);
        } else if (tier == EclipseMartialState.TIER_2) {
            sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                    ModSounds.ECLIPSE_WAVE.get(), SoundSource.PLAYERS, 1.00f, 0.88f);
            sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                    ModSounds.ECLIPSE_DASH.get(), SoundSource.PLAYERS, 0.75f, 0.85f);
        } else {
            Vec3 flash = origin.add(dir.scale(1.2));
            EclipseMartialVfxPacket.broadcast(sp.serverLevel(), flash.x, flash.y, flash.z,
                    new EclipseMartialVfxPacket(
                            EclipseMartialVfxPacket.KIND_PARRY_CLASH,
                            flash.x, flash.y, flash.z,
                            flash.x, flash.y, flash.z,
                            yaw, pitch,
                            vis, tier, 1.35f));
            sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                    ModSounds.ECLIPSE_WAVE.get(), SoundSource.PLAYERS, 1.25f, 0.65f);
            sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                    ModSounds.ECLIPSE_DETONATE_BALANCE.get(), SoundSource.PLAYERS, 0.95f, 0.92f);
            sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                    ModSounds.WD_HEAVY_SLAM.get(), SoundSource.PLAYERS, 0.60f, 1.25f);
        }

        // Stage III Eclipse Absolute: Song Ảnh trailing follow-up Sword Qi after 0.20s (4 ticks)
        if (stage >= LegendaryStage.STAGE_ABSOLUTE && tier >= EclipseMartialState.TIER_3) {
            EclipseMartialData.scheduleWaveEcho(sp, new EclipseMartialData.PendingWaveEcho(
                    now + EclipseMartialState.STAGE3_ECHO_DELAY_TICKS,
                    origin.x, origin.y, origin.z,
                    yaw, pitch,
                    baseDmg * EclipseMartialState.STAGE3_ECHO_DMG_MULT,
                    stats.armorPierce(),
                    stage, branch));
        }

        EclipseMartialData.write(sp, state);
        EclipseMartialSyncPacket.send(sp, state.qi(), state.comboStep(), 0, 0,
                state.cooldownRemainingTicks(now), state.skillCooldownTotalTicks(),
                state.isDragonSlayerActive(now));
    }

    // ===== Shared Combat Helpers =====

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
     * bypassing i-frames via {@link DualityDamageTypes#through} without re-entering {@code onAttack}.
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

    public static void cleanseOneNegativeDebuff(LivingEntity entity) {
        for (MobEffect effect : SOLAR_CLEANSE_ORDER) {
            if (entity.hasEffect(effect)) {
                entity.removeEffect(effect);
                return;
            }
        }
    }

    /**
     * Sculk Resonance: converts Darkness effect / DARKNESS aura into +100 Qi and 5s Sát Long.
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

    // ===== Display & Minimal Clean Tooltip (NO forge recipes inside tooltip — check JEI!) =====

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

        // Stage label ONLY — crafting/upgrade recipes live cleanly in JEI (duality:legendary_forge).
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.stage",
                        stage, LegendaryStage.STAGE_ABSOLUTE, stageName(stack, stage))
                .withStyle(ChatFormatting.AQUA));

        // Concise 2-button controls (kept compact so full tooltip fits even at 854x480 GUI scale 2)
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.martial.combo")
                .withStyle(ChatFormatting.WHITE));
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.martial.charge",
                        pct(stats.armorPierce()))
                .withStyle(ChatFormatting.YELLOW));
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.martial.dragonslayer")
                .withStyle(ChatFormatting.DARK_AQUA));

        if (stage == LegendaryStage.STAGE_ADVANCED && LegendaryStage.isHolyBranch(stack)) {
            tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.branch.solar_v3")
                    .withStyle(ChatFormatting.YELLOW));
        } else if (stage == LegendaryStage.STAGE_ADVANCED && LegendaryStage.isUnholyBranch(stack)) {
            tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.branch.lunar_v3")
                    .withStyle(ChatFormatting.DARK_PURPLE));
        } else if (absolute) {
            tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.branch.absolute_v3")
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
        }

        // Optional Relic Resonance Bonus (compact 1-line summary)
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.passives.resonance",
                        pct(EclipseMartialState.RELIC_QI_GAIN_MULT - 1.0f))
                .withStyle(ChatFormatting.GOLD));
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
        // Clean vanilla swing + subtle 1P draw pose in EclipseBladeItemRenderer + real Sword-Qi projectile.
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }
}
