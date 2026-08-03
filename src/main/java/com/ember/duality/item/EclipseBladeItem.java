package com.ember.duality.item;

import com.ember.duality.capability.DualityCapability;
import com.ember.duality.network.BladeMarksSyncPacket;
import com.ember.duality.network.ModNetwork;
import com.ember.duality.state.DualityState;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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

public class EclipseBladeItem extends SwordItem {

    private static final int MAX_MARKS = 5;
    private static final float BASE_BURST_DMG = 10f;

    // target UUID -> list of marks: true=Holy(☀), false=Unholy(☾)
    private static final Map<UUID, List<Boolean>> MARKS = new WeakHashMap<>();
    // player UUID -> last fail message tick (anti-spam)
    private static final Map<UUID, Long> LAST_FAIL = new WeakHashMap<>();

    public EclipseBladeItem() {
        super(Tiers.NETHERITE, 3, -2.2F, new Item.Properties()
                .stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    }

    // ---- Attack: apply random mark ----
    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!(attacker instanceof ServerPlayer player)) return super.hurtEnemy(stack, target, attacker);
        if (player.level().isClientSide()) return super.hurtEnemy(stack, target, attacker);

        UUID tid = target.getUUID();
        List<Boolean> marks = MARKS.computeIfAbsent(tid, k -> new ArrayList<>());
        if (marks.size() >= MAX_MARKS) return super.hurtEnemy(stack, target, attacker); // already full

        // Mark type biased by player's duality state
        boolean isHoly = rollHolyMark(player);
        marks.add(isHoly);
        applyMarkParticle(player, target, isHoly, marks.size());
        syncMarksToClient(player, target, marks);

        // Update visual stack display above target
        showMarkIcons(player, target, marks);

        if (marks.size() >= MAX_MARKS) {
            onMaxStacksReached(player, target, marks);
        }

        return super.hurtEnemy(stack, target, attacker);
    }

    private void applyMarkParticle(ServerPlayer player, LivingEntity target, boolean isHoly, int count) {
        double r = 0.8 + count * 0.15;
        var particle = isHoly ? ParticleTypes.END_ROD : ParticleTypes.SOUL;
        player.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                isHoly ? SoundEvents.AMETHYST_BLOCK_CHIME : SoundEvents.WARDEN_HEARTBEAT,
                SoundSource.PLAYERS, 0.25F, isHoly ? 1.8F : 0.4F);
        for (int i = 0; i < 5; i++) {
            double a = Math.PI * 2 * i / 5;
            player.serverLevel().sendParticles(particle,
                    target.getX() + Math.cos(a) * r, target.getY() + target.getBbHeight() * 0.6, target.getZ() + Math.sin(a) * r,
                    1, 0.0, 0.02, 0.0, 0.0);
        }
    }

    private void showMarkIcons(ServerPlayer player, LivingEntity target, List<Boolean> marks) {
        double baseY = target.getY() + target.getBbHeight() + 1.4;
        double spacing = 0.5;
        double startX = target.getX() - (marks.size() - 1) * spacing / 2.0;
        for (int i = 0; i < marks.size(); i++) {
            boolean isHoly = marks.get(i);
            var particle = isHoly ? ParticleTypes.END_ROD : ParticleTypes.SOUL;
            double px = startX + i * spacing;
            // Send to all nearby players so everyone sees the icons
            player.serverLevel().sendParticles(particle, px, baseY, target.getZ(),
                    1, 0.0, 0.0, 0.0, 0.0);
        }
    }

    private void onMaxStacksReached(ServerPlayer player, LivingEntity target, List<Boolean> marks) {
        float holyRatio = (float) marks.stream().filter(b -> b).count() / MAX_MARKS;
        float unholyRatio = 1f - holyRatio;

        player.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 0.5F, 1.5F);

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
            // Anti-spam fail sound: max once per 1.5s
            long now = sp.level().getGameTime();
            Long last = LAST_FAIL.get(sp.getUUID());
            if (last == null || (now - last) > 30) {
                LAST_FAIL.put(sp.getUUID(), now);
                sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                        SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.15F, 0.4F);
                sp.displayClientMessage(Component.literal("Both forces must reach their peak.")
                        .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC), true);
            }
            return InteractionResultHolder.pass(stack);
        }

        // Burst!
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

        // Full alignment bonus
        boolean fullAlign = (holyCount == MAX_MARKS || unholyCount == MAX_MARKS);
        float mult = fullAlign ? 2.0f : 1.0f;

        float holyDmg = BASE_BURST_DMG * holyRatio * mult;
        float unholyDmg = BASE_BURST_DMG * unholyRatio * mult;
        float totalDmg = holyDmg + unholyDmg;

        // Sound — Light=heavenly choir, Dark=abyssal scream
        if (holyCount > unholyCount) {
            target.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                    SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, fullAlign ? 1.5f : 0.8f, 2.0f);
            target.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                    SoundEvents.CONDUIT_ACTIVATE, SoundSource.PLAYERS, fullAlign ? 1.2f : 0.7f, 1.5f);
            target.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, fullAlign ? 1.0f : 0.6f, 2.5f);
            target.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                    SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, fullAlign ? 0.8f : 0.4f, 2.0f);
        } else if (unholyCount > holyCount) {
            target.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                    SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, fullAlign ? 0.7f : 0.4f, 0.2f);
            target.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                    SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, fullAlign ? 0.6f : 0.3f, 0.3f);
            target.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                    SoundEvents.WITHER_HURT, SoundSource.PLAYERS, fullAlign ? 0.5f : 0.3f, 0.4f);
        } else {
            target.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                    SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, fullAlign ? 0.5f : 0.3f, 0.5f);
            target.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                    SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, fullAlign ? 0.4f : 0.25f, 2.0f);
        }

        // Damage: AoE 4 blocks
        AABB area = target.getBoundingBox().inflate(4.0);
        for (LivingEntity e : target.level().getEntitiesOfClass(LivingEntity.class, area,
                e -> e != player && e.isAlive())) {
            e.hurt(player.level().damageSources().magic(), e == target ? totalDmg : totalDmg * 0.5f);
            e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, fullAlign ? 3 : 2, false, false));
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, fullAlign ? 3 : 2, false, false));
        }

        // Visual
        int ringCount = fullAlign ? 24 : 18;
        double ringRadius = fullAlign ? 5.5 : 4.0;
        for (int i = 0; i < ringCount; i++) {
            double a = Math.PI * 2 * i / ringCount;
            player.serverLevel().sendParticles(ParticleTypes.END_ROD,
                    target.getX() + Math.cos(a) * ringRadius, target.getY() + 1.0, target.getZ() + Math.sin(a) * ringRadius,
                    1, 0.0, 0.06, 0.0, 0.0);
        }
        for (int i = 0; i < ringCount; i++) {
            double a = Math.PI * 2 * i / ringCount;
            player.serverLevel().sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                    target.getX() + Math.cos(a) * ringRadius, target.getY() + 1.0, target.getZ() + Math.sin(a) * ringRadius,
                    1, 0.0, 0.06, 0.0, 0.0);
        }
        for (int i = 0; i < 10; i++) {
            double a = Math.PI * 2 * i / 10;
            double r = fullAlign ? 3.5 : 2.5;
            player.serverLevel().sendParticles(ParticleTypes.DRAGON_BREATH,
                    target.getX() + Math.cos(a) * r, target.getY() + 0.5, target.getZ() + Math.sin(a) * r,
                    1, 0.0, 0.03, 0.0, 0.0);
        }
        // Center column - extra tall for full alignment
        int colH = fullAlign ? 15 : 10;
        for (int i = 0; i < colH; i++) {
            player.serverLevel().sendParticles(ParticleTypes.FIREWORK,
                    target.getX(), target.getY() + i * 0.25, target.getZ(),
                    1, 0.05, 0.1, 0.05, 0.0);
        }

        // Full alignment: extra visual effects
        if (fullAlign) {
            boolean isHoly = holyCount == MAX_MARKS;
            var extraParticle = isHoly ? ParticleTypes.INSTANT_EFFECT : ParticleTypes.DRAGON_BREATH;
            for (int i = 0; i < 50; i++) {
                double a = Math.PI * 2 * i / 50;
                double r = 6.0;
                player.serverLevel().sendParticles(extraParticle,
                        target.getX() + Math.cos(a) * r, target.getY() + 0.3, target.getZ() + Math.sin(a) * r,
                        1, 0.0, 0.08, 0.0, 0.0);
            }
            player.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                    isHoly ? SoundEvents.BELL_RESONATE : SoundEvents.WITHER_DEATH,
                    SoundSource.PLAYERS, 0.4f, isHoly ? 1.5f : 0.4f);
        }
    }

    // ---- Helpers ----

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
        tooltip.add(Component.empty());
        tooltip.add(Component.literal("\"Two forces exist within this blade.").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.literal("Neither can overcome the other.\"").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());
        tooltip.add(Component.literal("☀ Holy Mark  —  ☾ Unholy Mark").withStyle(ChatFormatting.WHITE));
        tooltip.add(Component.literal("Your duality state biases the mark type.").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Holy: 75% ☀  |  Unholy: 75% ☾").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Without relic: 50/50.").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Up to 5 marks per target.").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.empty());
        tooltip.add(Component.literal("Eclipse  [Right-Click]").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.literal("Detonate all 5 marks at once.").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Damage scales with mark ratio.").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Full alignment: ☀☀☀☀☀ or ☾☾☾☾☾ = x2 damage!").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.empty());
        tooltip.add(Component.literal("Passives  [requires The Call of God]").withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.literal("Corrupted Edge: Unholy dmg +corruption%").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("  Holy dmg -corruption%. Cleanse before battle!").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Soul Harvest: Kill cleanses 15 in Holy,").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("  heals 2♥ +5 corruption in Unholy.").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Eclipse Presence: 6-block aura.").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("  Holy: allies haste. Unholy: enemies slowed.").withStyle(ChatFormatting.GRAY));
    }
}
