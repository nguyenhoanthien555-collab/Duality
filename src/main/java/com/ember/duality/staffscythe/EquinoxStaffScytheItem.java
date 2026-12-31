package com.ember.duality.staffscythe;

import com.ember.duality.item.EclipseBladeItem;
import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementApplication;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.skill.controller.PlayerSkillController;
import com.ember.duality.item.DualityDamageTypes;
import com.ember.duality.registry.ModItems;
import com.ember.duality.registry.ModSounds;
import com.ember.duality.staffscythe.client.EquinoxStaffScytheClientBridge;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.SingletonGeoAnimatable;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Dual-form Mage / Spellblade signature weapon: <b>Equinox Staff-Scythe</b>.
 * <ul>
 *   <li><b>Staff (Solar / Light):</b> -22% mana cost (-28% Awakened), +15% cast speed on Sigils/Rituals,
 *       RMB Astral Bolt (18b, +8 mana on hit), LMB +5 mana.</li>
 *   <li><b>Scythe (Lunar / Dark):</b> 9.5 AD (11.5 Awakened) sweeping 135°/4.0b cleave siphoning +16 (+6/extra, cap +32) mana,
 *       RMB Eclipse Reap (5.5b/160° pull-slash, 1.8× AD, Weakness, +35/+50 mana).</li>
 *   <li><b>Equinox Flow:</b> Shifting Scythe → Staff within 8s of siphoning ≥40 mana grants Harmonic Surge (+15% next Sigil/Ritual power, 5s).</li>
 * </ul>
 */
public class EquinoxStaffScytheItem extends Item implements GeoItem {

    public static final String KEY_FORM = "DualityForm";
    public static final String FORM_STAFF = "staff";
    public static final String FORM_SCYTHE = "scythe";
    public static final String KEY_AWAKENED = "awakened";

    private static final String PD_SIPHON_MANA = "duality_ss_siphon_mana";
    private static final String PD_SIPHON_UNTIL = "duality_ss_siphon_until";
    private static final String PD_LAST_SIPHON_TICK = "duality_ss_last_siphon";
    private static final String PD_SURGE_UNTIL = "duality_ss_surge_until";
    private static final String PD_REAP_READY = "duality_ss_reap_ready";

    public static final int TRANSFORM_CD_TICKS = 12;
    public static final int BOLT_CD_TICKS = 14;
    public static final int REAP_CD_TICKS = 90;
    public static final int SIPHON_ICD_TICKS = 8;
    public static final int SIPHON_SWING_CAP = 32;
    public static final int SURGE_TRIGGER_MANA = 40;
    public static final int SURGE_WINDOW_TICKS = 160; // 8s
    public static final int SURGE_DURATION_TICKS = 100; // 5s

    private static final UUID AD_UUID = UUID.fromString("91c7d410-63b2-4e77-8a15-2b4d90c3e401");
    private static final UUID AS_UUID = UUID.fromString("91c7d410-63b2-4e77-8a15-2b4d90c3e402");
    private static final ResourceLocation ABILITY_ID = new ResourceLocation("duality", "equinox_staff_scythe");

    private static final RawAnimation IDLE_STAFF = RawAnimation.begin().thenLoop("idle_staff");
    private static final RawAnimation IDLE_SCYTHE = RawAnimation.begin().thenLoop("idle_scythe");
    private static final RawAnimation TRANSFORM_TO_SCYTHE = RawAnimation.begin().thenPlay("transform_to_scythe");
    private static final RawAnimation TRANSFORM_TO_STAFF = RawAnimation.begin().thenPlay("transform_to_staff");
    private static final RawAnimation CAST_PULSE = RawAnimation.begin().thenPlay("cast_pulse");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public EquinoxStaffScytheItem() {
        super(new Properties().durability(2800).rarity(Rarity.EPIC).fireResistant());
        SingletonGeoAnimatable.registerSyncedAnimatable(this);
    }

    public static boolean isScythe(ItemStack stack) {
        if (stack.isEmpty() || !stack.hasTag() || stack.getTag() == null) return false;
        return FORM_SCYTHE.equals(stack.getTag().getString(KEY_FORM));
    }

    public static boolean isAwakened(ItemStack stack) {
        return stack.hasTag() && stack.getTag() != null && stack.getTag().getBoolean(KEY_AWAKENED);
    }

    public static void setForm(ItemStack stack, String form) {
        stack.getOrCreateTag().putString(KEY_FORM, FORM_SCYTHE.equals(form) ? FORM_SCYTHE : FORM_STAFF);
    }

    /** Pure formula: mana multiplier while held in mainhand in Staff form. */
    public static float manaCostMultiplierFor(boolean holdingStaff, boolean awakened) {
        return EquinoxStaffScytheMath.manaCostMultiplierFor(holdingStaff, awakened);
    }

    public static float manaCostMultiplier(@Nullable Player player) {
        if (player == null) return 1.0F;
        ItemStack main = player.getMainHandItem();
        if (!(main.getItem() instanceof EquinoxStaffScytheItem) || isScythe(main)) return 1.0F;
        return manaCostMultiplierFor(true, isAwakened(main));
    }

    public static float castTimeMultiplier(@Nullable Player player) {
        if (player == null) return 1.0F;
        ItemStack main = player.getMainHandItem();
        if (!(main.getItem() instanceof EquinoxStaffScytheItem) || isScythe(main)) return 1.0F;
        return 0.85F;
    }

    public static float peekHarmonicSurgePowerMultiplier(@Nullable Player player) {
        if (player == null || player.level().isClientSide()) return 1.0F;
        CompoundTag pd = player.getPersistentData();
        long until = pd.getLong(PD_SURGE_UNTIL);
        if (until > 0L && player.level().getGameTime() <= until) {
            return 1.15F;
        }
        return 1.0F;
    }

    public static void clearHarmonicSurge(@Nullable Player player) {
        if (player != null) {
            player.getPersistentData().remove(PD_SURGE_UNTIL);
        }
    }

    public static float consumeHarmonicSurgePowerMultiplier(@Nullable Player player) {
        float m = peekHarmonicSurgePowerMultiplier(player);
        clearHarmonicSurge(player);
        return m;
    }

    public static int clampSwingSiphon(int extraTargets) {
        return EquinoxStaffScytheMath.clampSwingSiphon(extraTargets);
    }

    @Override
    public boolean isDamageable(ItemStack stack) {
        return !isAwakened(stack) && super.isDamageable(stack);
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getAttributeModifiers(EquipmentSlot slot, ItemStack stack) {
        if (slot != EquipmentSlot.MAINHAND) {
            return super.getAttributeModifiers(slot, stack);
        }
        boolean scythe = isScythe(stack);
        boolean awak = isAwakened(stack);
        double dmg = scythe ? (awak ? 10.5 : 8.5) : 4.5; // +1 base hand = 11.5 / 9.5 / 5.5 AD
        double spd = scythe ? -2.55 : -2.50;              // 4 - 2.55 = 1.45 / 1.50 SPD
        ImmutableMultimap.Builder<Attribute, AttributeModifier> builder = ImmutableMultimap.builder();
        builder.put(Attributes.ATTACK_DAMAGE, new AttributeModifier(AD_UUID, "Equinox Weapon Damage", dmg, AttributeModifier.Operation.ADDITION));
        builder.put(Attributes.ATTACK_SPEED, new AttributeModifier(AS_UUID, "Equinox Weapon Speed", spd, AttributeModifier.Operation.ADDITION));
        return builder.build();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND) return InteractionResultHolder.pass(stack);
        if (player.getCooldowns().isOnCooldown(this)) return InteractionResultHolder.fail(stack);

        if (player.isShiftKeyDown()) {
            // Transform Staff <-> Scythe
            boolean toStaff = isScythe(stack);
            setForm(stack, toStaff ? FORM_STAFF : FORM_SCYTHE);
            player.getCooldowns().addCooldown(this, TRANSFORM_CD_TICKS);
            if (!level.isClientSide() && level instanceof ServerLevel sLevel && player instanceof ServerPlayer sp) {
                triggerAnim(player, GeoItem.getOrAssignId(stack, sLevel), "main",
                        toStaff ? "transform_to_staff" : "transform_to_scythe");
                sLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
                        ModSounds.STAFF_SCYTHE_TRANSFORM.get(), SoundSource.PLAYERS, 0.9F, toStaff ? 1.15F : 0.85F);
                StaffScytheVfxPacket.send(sLevel,
                        toStaff ? StaffScytheVfxPacket.KIND_TRANSFORM_STAFF : StaffScytheVfxPacket.KIND_TRANSFORM_SCYTHE,
                        player.getX(), player.getY() + 1.0, player.getZ(),
                        player.getX(), player.getY() + 1.0, player.getZ(), isAwakened(stack));
                if (toStaff && tryActivateHarmonicSurge(sp, sLevel)) {
                    sLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
                            ModSounds.STAFF_SCYTHE_SURGE.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
                    StaffScytheVfxPacket.send(sLevel, StaffScytheVfxPacket.KIND_HARMONIC_SURGE,
                            player.getX(), player.getY() + 0.3, player.getZ(),
                            player.getX(), player.getY() + 0.3, player.getZ(), isAwakened(stack));
                    sp.displayClientMessage(Component.translatable("message.duality.staff_scythe.surge")
                            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), true);
                }
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }

        if (!level.isClientSide() && level instanceof ServerLevel sLevel && player instanceof ServerPlayer sp) {
            if (isScythe(stack)) {
                long now = sLevel.getGameTime();
                long ready = sp.getPersistentData().getLong(PD_REAP_READY);
                if (now < ready) {
                    return InteractionResultHolder.fail(stack);
                }
                sp.getPersistentData().putLong(PD_REAP_READY, now + REAP_CD_TICKS);
                castEclipseReap(sp, sLevel, stack);
                player.getCooldowns().addCooldown(this, 6); // Keep Shift+RMB transform responsive!
            } else {
                castAstralBolt(sp, sLevel, stack);
                player.getCooldowns().addCooldown(this, BOLT_CD_TICKS);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!attacker.level().isClientSide() && attacker instanceof ServerPlayer player
                && EclipseBladeItem.isDetonatableTarget(player, target)) {
            long now = attacker.level().getGameTime();
            if (isScythe(stack)) {
                CompoundTag pd = player.getPersistentData();
                if (now - pd.getLong(PD_LAST_SIPHON_TICK) >= SIPHON_ICD_TICKS) {
                    pd.putLong(PD_LAST_SIPHON_TICK, now);
                    // Sweep cleave nearby targets in front (XZ-flattened 135° / 4.0b)
                    Vec3 look = player.getLookAngle().multiply(1, 0, 1);
                    if (look.lengthSqr() < 1e-4) look = new Vec3(0, 0, 1);
                    look = look.normalize();
                    AABB box = player.getBoundingBox().inflate(4.2);
                    List<LivingEntity> others = player.level().getEntitiesOfClass(LivingEntity.class, box,
                            e -> e != target && EclipseBladeItem.isDetonatableTarget(player, e));
                    int extra = 0;
                    float cleaveDmg = isAwakened(stack) ? 6.5F : 5.0F;
                    for (LivingEntity e : others) {
                        Vec3 to = e.position().subtract(player.position()).multiply(1, 0, 1);
                        if (to.lengthSqr() > 16.0) continue;
                        if (to.lengthSqr() > 0.04 && to.normalize().dot(look) < Math.cos(Math.toRadians(67.5))) continue;
                        DualityDamageTypes.through(e, e.damageSources().indirectMagic(null, player), cleaveDmg);
                        extra++;
                    }
                    int gained = clampSwingSiphon(extra);
                    grantManaAndTrackSiphon(player, gained, now);
                    // Emit sleek melee cleave arc (shorter 2.4b span -> tighter razor crescent)
                    Vec3 slashOrigin = player.position().add(0, 1.05, 0);
                    StaffScytheVfxPacket.send(player.serverLevel(), StaffScytheVfxPacket.KIND_ECLIPSE_REAP,
                            slashOrigin.x, slashOrigin.y, slashOrigin.z,
                            slashOrigin.x + look.x * 2.4, slashOrigin.y, slashOrigin.z + look.z * 2.4,
                            isAwakened(stack));
                }
            } else {
                grantMana(player, 5.0);
            }
        }
        return super.hurtEnemy(stack, target, attacker);
    }

    private static void castAstralBolt(ServerPlayer player, ServerLevel level, ItemStack stack) {
        boolean awak = isAwakened(stack);
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        double range = 18.0;
        Vec3 rawEnd = eye.add(look.scale(range));
        var blockHit = level.clip(new net.minecraft.world.level.ClipContext(
                eye, rawEnd,
                net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE,
                player));
        Vec3 end = blockHit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? rawEnd : blockHit.getLocation();

        LivingEntity best = null;
        double bestDist = end.distanceTo(eye) + 0.2;
        AABB search = new AABB(eye, end).inflate(1.5);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, search,
                cand -> EclipseBladeItem.isDetonatableTarget(player, cand))) {
            var hitOpt = e.getBoundingBox().inflate(0.65).clip(eye, end);
            if (hitOpt.isPresent()) {
                double d = hitOpt.get().distanceTo(eye);
                if (d < bestDist) {
                    bestDist = d;
                    best = e;
                    end = hitOpt.get();
                }
            }
        }

        level.playSound(null, eye.x, eye.y, eye.z,
                ModSounds.STAFF_SCYTHE_BOLT.get(), SoundSource.PLAYERS, 0.75F, awak ? 1.15F : 1.0F);
        StaffScytheVfxPacket.send(level, StaffScytheVfxPacket.KIND_ASTRAL_BOLT,
                eye.x + look.x * 0.6, eye.y - 0.15 + look.y * 0.6, eye.z + look.z * 0.6,
                end.x, end.y, end.z, awak);

        if (best != null) {
            float dmg = awak ? 8.0F : 6.5F;
            DualityDamageTypes.through(best, best.damageSources().indirectMagic(null, player), dmg);
            ElementAPI.apply(ElementApplication.fromAbility(
                    best, ElementIds.LIGHT, 1, 70, player, ABILITY_ID));
            grantMana(player, 8.0);
            level.sendParticles(ParticleTypes.END_ROD, best.getX(), best.getEyeY(), best.getZ(), 5, 0.2, 0.2, 0.2, 0.05);
        }
    }

    private static void castEclipseReap(ServerPlayer player, ServerLevel level, ItemStack stack) {
        boolean awak = isAwakened(stack);
        double range = 5.5;
        Vec3 origin = player.position().add(0, 1.0, 0);
        Vec3 look = player.getLookAngle().multiply(1, 0, 1);
        if (look.lengthSqr() < 1e-4) look = new Vec3(0, 0, 1);
        look = look.normalize();
        Vec3 focus = origin.add(look.scale(2.8));

        AABB box = player.getBoundingBox().inflate(range + 0.5);
        List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> EclipseBladeItem.isDetonatableTarget(player, e));
        float dmg = (awak ? 11.5F : 9.5F) * 1.8F;
        int hit = 0;
        for (LivingEntity e : targets) {
            Vec3 flat = e.position().subtract(player.position()).multiply(1, 0, 1);
            if (flat.lengthSqr() > range * range) continue;
            if (flat.lengthSqr() > 0.04 && flat.normalize().dot(look) < Math.cos(Math.toRadians(80.0))) continue;
            DualityDamageTypes.through(e, e.damageSources().indirectMagic(null, player), dmg);
            e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0, false, true, true));
            if (!(e instanceof com.ember.duality.wardendragon.WardenDragonEntity)
                    && !(e instanceof com.ember.duality.dawnseraph.DawnSeraphEntity)
                    && !(e instanceof com.ember.duality.dawnseraph.SolarPylonEntity)
                    && !(e instanceof net.minecraft.world.entity.boss.wither.WitherBoss)
                    && !(e instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon)) {
                Vec3 pull = focus.subtract(e.position()).multiply(0.32, 0.0, 0.32);
                e.setDeltaMovement(e.getDeltaMovement().add(pull.x, 0.12, pull.z));
                e.hurtMarked = true;
            }
            hit++;
        }

        level.playSound(null, origin.x, origin.y, origin.z,
                ModSounds.STAFF_SCYTHE_REAP.get(), SoundSource.PLAYERS, 1.0F, awak ? 1.05F : 0.95F);
        StaffScytheVfxPacket.send(level, StaffScytheVfxPacket.KIND_ECLIPSE_REAP,
                origin.x, origin.y, origin.z,
                origin.x + look.x * 4.0, origin.y, origin.z + look.z * 4.0, awak);

        if (hit > 0) {
            int mana = hit >= 3 ? 50 : 35;
            grantManaAndTrackSiphon(player, mana, level.getGameTime());
        }
    }

    private static void grantMana(ServerPlayer player, double amount) {
        var state = PlayerSkillController.getState(player);
        state.setCurrentMana(state.getCurrentMana() + amount);
        PlayerSkillController.syncToClient(player);
    }

    private static void grantManaAndTrackSiphon(ServerPlayer player, int amount, long now) {
        grantMana(player, amount);
        CompoundTag pd = player.getPersistentData();
        long until = pd.getLong(PD_SIPHON_UNTIL);
        int acc = (now <= until) ? pd.getInt(PD_SIPHON_MANA) : 0;
        pd.putInt(PD_SIPHON_MANA, acc + amount);
        pd.putLong(PD_SIPHON_UNTIL, now + SURGE_WINDOW_TICKS);
    }

    private static boolean tryActivateHarmonicSurge(ServerPlayer player, ServerLevel level) {
        CompoundTag pd = player.getPersistentData();
        long now = level.getGameTime();
        if (now <= pd.getLong(PD_SIPHON_UNTIL) && pd.getInt(PD_SIPHON_MANA) >= SURGE_TRIGGER_MANA) {
            pd.putInt(PD_SIPHON_MANA, 0);
            pd.putLong(PD_SIPHON_UNTIL, 0L);
            pd.putLong(PD_SURGE_UNTIL, now + SURGE_DURATION_TICKS);
            return true;
        }
        return false;
    }

    @Override
    public boolean isValidRepairItem(ItemStack toRepair, ItemStack repair) {
        return repair.is(ModItems.CELESTIAL_INGOT.get()) || repair.is(ModItems.ABYSSAL_INGOT.get());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        boolean scythe = isScythe(stack);
        boolean awak = isAwakened(stack);
        tooltip.add(Component.translatable(scythe ? "tooltip.duality.staff_scythe.form_scythe" : "tooltip.duality.staff_scythe.form_staff")
                .withStyle(scythe ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.GOLD, ChatFormatting.BOLD));
        if (awak) {
            tooltip.add(Component.translatable("tooltip.duality.staff_scythe.awakened")
                    .withStyle(ChatFormatting.AQUA));
        }
        tooltip.add(Component.translatable(scythe ? "tooltip.duality.staff_scythe.scythe_desc" : "tooltip.duality.staff_scythe.staff_desc")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.duality.staff_scythe.shift")
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        EquinoxStaffScytheClientBridge.initializeClient(consumer);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 2, state -> {
            ItemStack stack = state.getData(DataTickets.ITEMSTACK);
            boolean scythe = stack != null && isScythe(stack);
            return state.setAndContinue(scythe ? IDLE_SCYTHE : IDLE_STAFF);
        })
                .triggerableAnim("transform_to_scythe", TRANSFORM_TO_SCYTHE)
                .triggerableAnim("transform_to_staff", TRANSFORM_TO_STAFF)
                .triggerableAnim("cast_pulse", CAST_PULSE));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
