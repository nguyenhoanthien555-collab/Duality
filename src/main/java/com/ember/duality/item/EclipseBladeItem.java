package com.ember.duality.item;

import com.ember.duality.capability.DualityCapability;
import com.ember.duality.network.BladeMarksSyncPacket;
import com.ember.duality.network.ModNetwork;
import com.ember.duality.state.DualityState;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Eclipse Blade — Legendary weapon with Holy/Unholy mark stacking and detonation.
 * <p>
 * Basic attacks, mark stacking, and detonation work independently.
 * Full passive potential (state biasing, Corrupted Edge, Soul Harvest, Eclipse Presence)
 * requires The Call of God relic equipped.
 * <p>
 * Audio-free and visual-subtle per design specifications.
 */
public class EclipseBladeItem extends SwordItem {

    private static final int MAX_MARKS = 5;
    private static final float BASE_BURST_DMG = 10f;

    // target UUID -> list of marks: true=Holy(☀), false=Unholy(☾)
    private static final Map<UUID, List<Boolean>> MARKS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_FAIL = new ConcurrentHashMap<>();

    public EclipseBladeItem() {
        super(Tiers.NETHERITE, 3, -2.2F, new Item.Properties()
                .stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    }

    /** Clear marks when a target is dead or combat ends. */
    public static void clearTargetMarks(UUID targetUuid) {
        MARKS.remove(targetUuid);
    }

    // ---- Attack: apply mark ----
    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!(attacker instanceof ServerPlayer player)) return super.hurtEnemy(stack, target, attacker);
        if (player.level().isClientSide()) return super.hurtEnemy(stack, target, attacker);

        UUID tid = target.getUUID();
        List<Boolean> marks = MARKS.computeIfAbsent(tid, k -> new ArrayList<>());
        if (marks.size() >= MAX_MARKS) return super.hurtEnemy(stack, target, attacker);

        // Mark type biased by player's duality state when relic is equipped
        boolean isHoly = rollHolyMark(player);
        marks.add(isHoly);

        // 1-2 subtle particles at target center (Holy: END_ROD, Unholy: SOUL)
        applyMarkParticle(player, target, isHoly, marks.size());
        syncMarksToClient(player, target, marks);

        if (marks.size() >= MAX_MARKS) {
            onMaxStacksReached(player, target, marks);
        }

        return super.hurtEnemy(stack, target, attacker);
    }

    private void applyMarkParticle(ServerPlayer player, LivingEntity target, boolean isHoly, int count) {
        var particle = isHoly ? ParticleTypes.END_ROD : ParticleTypes.SOUL;
        // 1-2 particles max directly at target center
        for (int i = 0; i < 2; i++) {
            double a = Math.PI * 2 * i / 2.0;
            player.serverLevel().sendParticles(particle,
                    target.getX() + Math.cos(a) * 0.4,
                    target.getY() + target.getBbHeight() * 0.5,
                    target.getZ() + Math.sin(a) * 0.4,
                    1, 0.01, 0.01, 0.01, 0.0);
        }
    }

    private void onMaxStacksReached(ServerPlayer player, LivingEntity target, List<Boolean> marks) {
        float holyRatio = (float) marks.stream().filter(b -> b).count() / MAX_MARKS;
        float unholyRatio = 1f - holyRatio;

        // Subtle 2-particle burst around target on reaching 5 stacks
        for (int i = 0; i < 2; i++) {
            double a = Math.PI * 2 * i / 2.0;
            player.serverLevel().sendParticles(ParticleTypes.END_ROD,
                    target.getX() + Math.cos(a) * 0.6,
                    target.getY() + target.getBbHeight() * 0.5,
                    target.getZ() + Math.sin(a) * 0.6,
                    1, 0.0, 0.02, 0.0, 0.0);
        }

        // Apply debuffs based on dominant type
        if (holyRatio >= 0.6f) {
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 2, false, false));
        }
        if (unholyRatio >= 0.6f) {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 2, false, false));
        }
    }

    // ---- Right-click: Eclipse Burst ----
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer sp)) return InteractionResultHolder.pass(stack);
        if (sp.getCooldowns().isOnCooldown(this)) return InteractionResultHolder.pass(stack);

        LivingEntity target = findLookTarget(sp);
        if (target == null) return InteractionResultHolder.pass(stack);

        List<Boolean> marks = MARKS.get(target.getUUID());
        if (marks == null || marks.size() < MAX_MARKS) {
            long now = sp.level().getGameTime();
            Long last = LAST_FAIL.get(sp.getUUID());
            if (last == null || (now - last) > 30) {
                LAST_FAIL.put(sp.getUUID(), now);
                sp.displayClientMessage(Component.literal("Both forces must reach 5 marks to detonate.")
                        .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC), true);
            }
            return InteractionResultHolder.pass(stack);
        }

        // Detonate Burst!
        MARKS.remove(target.getUUID());
        syncMarksClear(sp, target);
        triggerEclipse(sp, target, marks);
        sp.getCooldowns().addCooldown(this, 30);
        return InteractionResultHolder.success(stack);
    }

    private void triggerEclipse(ServerPlayer player, LivingEntity target, List<Boolean> marks) {
        long holyCount = marks.stream().filter(b -> b).count();
        long unholyCount = MAX_MARKS - holyCount;
        float holyRatio = (float) holyCount / MAX_MARKS;
        float unholyRatio = (float) unholyCount / MAX_MARKS;

        boolean fullAlign = (holyCount == MAX_MARKS || unholyCount == MAX_MARKS);
        float mult = fullAlign ? 2.0f : 1.0f;

        float holyDmg = BASE_BURST_DMG * holyRatio * mult;
        float unholyDmg = BASE_BURST_DMG * unholyRatio * mult;
        float totalDmg = holyDmg + unholyDmg;

        AABB area = target.getBoundingBox().inflate(3.0);
        for (LivingEntity e : target.level().getEntitiesOfClass(LivingEntity.class, area,
                e -> e != player && e.isAlive())) {
            e.hurt(player.level().damageSources().magic(), e == target ? totalDmg : totalDmg * 0.5f);
            e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, fullAlign ? 3 : 2, false, false));
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, fullAlign ? 3 : 2, false, false));
        }

        // SFX: Detonation audio dispatch based on alignment
        if (fullAlign) {
            player.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                    net.minecraft.sounds.SoundEvents.WITHER_DEATH, net.minecraft.sounds.SoundSource.PLAYERS, 0.6f, 1.6f);
            player.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                    net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME, net.minecraft.sounds.SoundSource.PLAYERS, 0.9f, 1.5f);
        } else {
            player.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                    net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE, net.minecraft.sounds.SoundSource.PLAYERS, 0.7f, 1.2f);
            player.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                    net.minecraft.sounds.SoundEvents.END_PORTAL_SPAWN, net.minecraft.sounds.SoundSource.PLAYERS, 0.5f, 1.5f);
        }

        // VFX: Vibrant radial 12-particle burst ring + central FLASH core
        player.serverLevel().sendParticles(ParticleTypes.FLASH,
                target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                1, 0, 0, 0, 0);

        var burstParticle = holyRatio >= 0.5f ? ParticleTypes.END_ROD : ParticleTypes.SOUL_FIRE_FLAME;
        for (int i = 0; i < 12; i++) {
            double angle = Math.PI * 2 * i / 12.0;
            double vx = Math.cos(angle) * 0.25;
            double vz = Math.sin(angle) * 0.25;
            player.serverLevel().sendParticles(burstParticle,
                    target.getX() + Math.cos(angle) * 0.4,
                    target.getY() + target.getBbHeight() * 0.5,
                    target.getZ() + Math.sin(angle) * 0.4,
                    1, vx, 0.05, vz, 0.08);
        }
    }

    private void syncMarksToClient(ServerPlayer player, LivingEntity target, List<Boolean> marks) {
        ModNetwork.CHANNEL.send(
                net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> player),
                new BladeMarksSyncPacket(target.getId(), marks));
    }

    private void syncMarksClear(ServerPlayer player, LivingEntity target) {
        ModNetwork.CHANNEL.send(
                net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> player),
                new BladeMarksSyncPacket(target.getId(), null));
    }

    private boolean rollHolyMark(ServerPlayer player) {
        DualityState state = player.getCapability(DualityCapability.PLAYER_DUALITY_DATA)
                .map(data -> data.hasRelicEquipped() ? data.getActiveState() : null)
                .orElse(null);

        float holyChance;
        if (state == DualityState.HOLY) {
            holyChance = 0.75f;
        } else if (state == DualityState.UNHOLY) {
            holyChance = 0.25f;
        } else {
            holyChance = 0.50f;
        }

        return player.getRandom().nextFloat() < holyChance;
    }

    @Nullable
    private LivingEntity findLookTarget(ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        for (double d = 0.5; d < 8.0; d += 0.5) {
            Vec3 pos = eye.add(look.scale(d));
            AABB box = new AABB(pos.x - 0.5, pos.y - 0.5, pos.z - 0.5, pos.x + 0.5, pos.y + 0.5, pos.z + 0.5);
            List<LivingEntity> hits = player.level().getEntitiesOfClass(LivingEntity.class, box,
                    e -> e != player && e.isAlive());
            if (!hits.isEmpty()) return hits.get(0);
        }
        return null;
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Eclipse Blade").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
        tooltip.add(Component.literal("Requires The Call of God for full potential").withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());
        tooltip.add(Component.literal("\"Two forces exist within this blade.").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.literal("Neither can overcome the other.\"").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());
        tooltip.add(Component.literal("• Eclipse Marks  [On Hit]").withStyle(ChatFormatting.WHITE));
        tooltip.add(Component.literal("  Applies ☀ Holy or ☾ Unholy mark (up to 5)").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("  Holy: 75% ☀  |  Unholy: 75% ☾  (50/50 without relic)").withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.empty());
        tooltip.add(Component.literal("• Eclipse Detonation  [Right-Click]").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.literal("  Detonates 5 marks for burst magic damage").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("  Full 5☀ or 5☾ alignment = x2 damage bonus").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.empty());
        tooltip.add(Component.literal("• Relic Passives  [Requires The Call of God]").withStyle(ChatFormatting.DARK_PURPLE));
        tooltip.add(Component.literal("  Corrupted Edge: Damage scales with soul corruption").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("  Soul Harvest: Kills restore health / cleanse corruption").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("  Eclipse Presence: 6-block aura (Haste / Slowness)").withStyle(ChatFormatting.GRAY));
    }
}
