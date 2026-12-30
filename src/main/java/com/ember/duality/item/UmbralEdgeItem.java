package com.ember.duality.item;

import com.ember.duality.alignment.Affinity;
import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementIds;
import com.ember.duality.equipment.EquipmentRarity;
import com.ember.duality.registry.ModSounds;
import com.ember.duality.weapon3d.FactionWeaponVfxPacket;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Umbral Edge — a Darkness weapon that hits hardest at the end of a fight and disappears when it finishes one.
 *
 * <p>Umbral Strike scales on the fraction of health the target is missing, not on the amount. That distinction
 * is the whole balance of the weapon. Scaling on the amount would have made it a boss weapon and nothing else:
 * a 500-health Warden at half health is missing 250, and any per-point coefficient large enough to matter
 * against a 20-health zombie would be catastrophic against that. On the fraction, a target at 10% health is
 * worth the same multiplier whether it is a zombie or the Warden, the ceiling is a fixed 25 regardless of the
 * pool, and the weapon reads the same way in every fight.
 *
 * <p>The takedown reward is handled by {@link UmbralEdgeEvents}, which also owns the concealment state, because
 * concealment is a thing that happens to a player over time rather than a number this class can return.
 */
public class UmbralEdgeItem extends SwordItem {

    /**
     * Umbral Strike's floor, and the most the missing-health term can add on top of it.
     *
     * <p>7 against a target at full health, rising to 25 against one on the edge of death, up from 4-to-14.
     * The old range was the problem the whole weapon had: 4 damage on a 4-second cooldown is a third of one
     * ordinary swing, so the strike was invisible in the fights that were going well and only ever noticeable
     * in the last second of the ones that were not. An assassination weapon whose assassination step is worth
     * less than the swing that carries it is a weapon with a stat line and a story.
     *
     * <p>Paced by the cooldown at roughly 5.3 damage per second on average, on top of 13.3 of melee — 18.6
     * total, level with Thunderheart and below the Eclipse Blade's 24.8.
     *
     * <p>25 is the largest instant it can add, for 32 with the swing that carries it, and the condition is what
     * makes that safe: it is only paid against a target with essentially nothing left, which is a target that
     * was about to die to anything. Against a healthy one the same strike is 7. Thunderheart's 32 arrives on a
     * full-health boss; this one arrives on something already finished, and the two being the same number is the
     * point rather than a collision -- it is what "hits hardest at the end of a fight" has to cost to be true.
     */
    private static final float UMBRAL_BASE = LegendaryRules.Umbral.BASE;
    private static final float UMBRAL_MAX_BONUS = LegendaryRules.Umbral.MAX_BONUS;

    /**
     * Umbral Strike's cooldown, in ticks.
     *
     * <p>Four seconds to three. The strike is the weapon, so how often it lands is most of how strong the weapon
     * is, and a four-second gate on a blade that swings at 1.9 a second meant seven or eight ordinary hits
     * between procs.
     */
    private static final int COOLDOWN_TICKS = LegendaryRules.Umbral.COOLDOWN_TICKS;

    /** Cooldown stamp on the wielder, and the claim stamp on whatever they hit. */
    private static final String KEY_COOLDOWN = "duality_umbral_cooldown";
    static final String KEY_MARK = "duality_umbral_mark";

    /**
     * How long a hit leaves a claim on a target, in ticks.
     *
     * <p>Five seconds. This is what makes the takedown an assist rather than a last-hit race: a wielder who
     * fought something and did not land the final blow still earns the concealment, and a wielder who wandered
     * past a dying mob five seconds ago does not. Unchanged by the buff -- how generous kill credit is was never
     * the thing wrong with this weapon.
     */
    static final int RECENT_TICKS = LegendaryRules.Umbral.RECENT_TICKS;

    /**
     * 7.0 damage at 1.9 swings a second.
     *
     * <p>A shade faster than the Eclipse Blade and two full points weaker per hit. The Edge's output is meant to
     * arrive at the end of a fight rather than across it, so the base line is unremarkable on purpose — if the
     * stat line were also strong the missing-health scaling would be a bonus on top of a good weapon instead of
     * the reason to carry this one.
     */
    /** v3.0.0 stat line & Phantom Blink active skill tuning. */
    public static final float ATTACK_DAMAGE = 8.5f;
    public static final float ATTACK_SPEED = 2.0f;
    public static final int BLINK_COOLDOWN_TICKS = 90;
    public static final double BLINK_RANGE = 8.0D;
    private static final String KEY_GUARANTEED_STRIKE = "duality_umbral_next_strike";

    public UmbralEdgeItem() {
        super(Tiers.NETHERITE, 4, -2.0F, new Item.Properties()
                .stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getAttributeModifiers(EquipmentSlot slot, ItemStack stack) {
        if (slot != EquipmentSlot.MAINHAND) {
            return super.getAttributeModifiers(slot, stack);
        }
        ImmutableMultimap.Builder<Attribute, AttributeModifier> builder = ImmutableMultimap.builder();
        builder.put(Attributes.ATTACK_DAMAGE, new AttributeModifier(
                BASE_ATTACK_DAMAGE_UUID, "Weapon modifier",
                ATTACK_DAMAGE - 1.0, AttributeModifier.Operation.ADDITION));
        builder.put(Attributes.ATTACK_SPEED, new AttributeModifier(
                BASE_ATTACK_SPEED_UUID, "Weapon modifier",
                ATTACK_SPEED - 4.0, AttributeModifier.Operation.ADDITION));
        return builder.build();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResultHolder.pass(stack);
        }
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        if (!level.isClientSide && level instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer) {
            performPhantomBlink(serverLevel, serverPlayer);
        }
        player.getCooldowns().addCooldown(this, BLINK_COOLDOWN_TICKS);
        player.swing(hand, true);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    private void performPhantomBlink(ServerLevel level, ServerPlayer player) {
        Vec3 oldPos = player.position().add(0, 0.9D, 0);
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();

        LivingEntity best = null;
        double bestDot = 0.70D;
        AABB box = player.getBoundingBox().inflate(BLINK_RANGE);
        for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> WeaponTargeting.isHostile(player, e))) {
            Vec3 delta = candidate.getBoundingBox().getCenter().subtract(eye);
            double dist = delta.length();
            if (dist < 1.0e-3 || dist > BLINK_RANGE) continue;
            double dot = delta.scale(1.0 / dist).dot(look);
            if (dot > bestDot) {
                bestDot = dot;
                best = candidate;
            }
        }

        Vec3 dest;
        if (best != null) {
            Vec3 targetLook = new Vec3(best.getLookAngle().x, 0.0D, best.getLookAngle().z);
            if (targetLook.lengthSqr() < 1.0e-4D) targetLook = look;
            targetLook = targetLook.normalize();
            dest = best.position().subtract(targetLook.scale(1.6D));
        } else {
            Vec3 flatLook = new Vec3(look.x, 0.0D, look.z);
            if (flatLook.lengthSqr() < 1.0e-4D) flatLook = new Vec3(0, 0, 1);
            dest = player.position().add(flatLook.normalize().scale(Math.min(BLINK_RANGE * 0.75D, 6.0D)));
        }

        boolean safeGround = false;
        net.minecraft.core.BlockPos destPos = net.minecraft.core.BlockPos.containing(dest);
        for (int dy = 0; dy <= 2; dy++) {
            var below = level.getBlockState(destPos.below(dy));
            if (below.isSolidRender(level, destPos.below(dy))
                    && below.getFluidState().isEmpty()) {
                safeGround = true;
                break;
            }
        }
        if (safeGround && level.noCollision(player.getDimensions(player.getPose()).makeBoundingBox(dest))) {
            player.teleportTo(dest.x, dest.y, dest.z);
        } else if (best != null) {
            Vec3 alt = best.position().add(0, 0.5D, 0);
            if (level.noCollision(player.getDimensions(player.getPose()).makeBoundingBox(alt))) {
                player.teleportTo(alt.x, alt.y, alt.z);
            }
        }
        if (best != null) {
            player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, best.getEyePosition());
        }

        player.getPersistentData().putBoolean(KEY_GUARANTEED_STRIKE, true);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                ModSounds.UMBRAL_BLINK.get(), SoundSource.PLAYERS, 0.95f, 1.05f);
        FactionWeaponVfxPacket.send(level, FactionWeaponVfxPacket.line(
                FactionWeaponVfxPacket.KIND_UMBRAL_BLINK,
                oldPos.x, oldPos.y, oldPos.z,
                player.getX(), player.getY() + 0.9D, player.getZ(),
                player.getYRot(), 1.0f, 1));
    }

    /**
     * Umbral Strike's damage against a target at the given health fraction.
     *
     * <p>Delegated rather than recomputed, so the clamp that keeps a hand-set health of 200/100 from paying a
     * bonus above the stated ceiling is the same clamp a test can exercise without a running game.
     */
    public static float strikeDamage(float missingFraction) {
        return LegendaryRules.Umbral.strikeDamage(missingFraction);
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!(attacker instanceof ServerPlayer player)) return super.hurtEnemy(stack, target, attacker);
        if (player.level().isClientSide()) return super.hurtEnemy(stack, target, attacker);

        long now = player.level().getGameTime();

        // The claim is stamped even when the target is already dying and even when the strike is on cooldown,
        // because it is not part of the strike -- it is the record that this wielder was in this fight, and a
        // wielder whose killing blow lands while the strike is cooling has still earned their takedown.
        WeaponStacks.add(target, KEY_MARK, player.getUUID(), now, 1, RECENT_TICKS);

        if (!target.isAlive()) return super.hurtEnemy(stack, target, attacker);
        boolean guaranteed = player.getPersistentData().getBoolean(KEY_GUARANTEED_STRIKE);
        if (!guaranteed && !WeaponStacks.ready(player, KEY_COOLDOWN, now, COOLDOWN_TICKS)) {
            return super.hurtEnemy(stack, target, attacker);
        }
        if (guaranteed) {
            player.getPersistentData().remove(KEY_GUARANTEED_STRIKE);
        }

        // Read after the swing has landed, which is the correct moment: hurtEnemy runs post-damage, so the
        // fraction already reflects the hit that triggered the strike and a target the swing brought low is
        // scaled on where it actually is rather than where it was.
        float max = target.getMaxHealth();
        float missing = max <= 0f ? 0f : 1f - (target.getHealth() / max);
        float damage = strikeDamage(missing);

        WeaponStacks.stamp(player, KEY_COOLDOWN, now);
        DualityDamageTypes.through(target,
                player.level().damageSources().indirectMagic(null, player), damage);
        if (target.isAlive()) {
            ElementAPI.addElement(target, ElementIds.DARKNESS, 80, 1,
                    AfflictionSource.weapon(player.getUUID(), new ResourceLocation("duality", "umbral_edge")));
        }
        player.serverLevel().playSound(null, target.getX(), target.getY(), target.getZ(),
                ModSounds.UMBRAL_VANISH.get(), SoundSource.PLAYERS, 0.75f, 0.78f);
        spawnStrikeVfx(player.serverLevel(), target, missing);

        return super.hurtEnemy(stack, target, attacker);
    }

    /**
     * The strike: a collapsing shell of smoke whose tightness reads the target's remaining health.
     *
     * <p>Radius shrinks as the target weakens, so the shape carries the one number the mechanic runs on. A
     * fixed-size burst would have told the player a strike happened while hiding whether it was worth 4 or 14,
     * which is the only thing about it they can act on.
     */
    private void spawnStrikeVfx(ServerLevel level, LivingEntity target, float missingFraction) {
        double radius = 1.2 - 0.8 * missingFraction;
        int count = 10 + (int) (10 * missingFraction);

        for (int i = 0; i < count; i++) {
            double a = Math.PI * 2 * i / count;
            level.sendParticles(ParticleTypes.SMOKE,
                    target.getX() + Math.cos(a) * radius,
                    target.getY() + target.getBbHeight() * 0.5,
                    target.getZ() + Math.sin(a) * radius,
                    1, 0.0, 0.0, 0.0, 0.02);
        }
        level.sendParticles(ParticleTypes.SCULK_SOUL,
                target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(),
                2, 0.1, 0.1, 0.1, 0.01);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        FactionWeaponTooltip.appendIdentity(tooltip, Affinity.DARK, EquipmentRarity.LEGENDARY);
        tooltip.add(Component.translatable("item.duality.umbral_edge.tooltip.title")
                .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD));
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("item.duality.umbral_edge.tooltip.lore")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());

        // Both ends of the range are stated. "Scales with missing health" is exactly the phrasing the Eclipse
        // Blade shipped for its own scaling passive, and it left players unable to tell whether the mechanic
        // was worth building around or worth ignoring.
        tooltip.add(Component.translatable("item.duality.umbral_edge.tooltip.strike.header",
                        plain(UMBRAL_BASE), plain(UMBRAL_BASE + UMBRAL_MAX_BONUS))
                .withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.translatable("item.duality.umbral_edge.tooltip.strike.fraction")
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.duality.umbral_edge.tooltip.strike.cooldown",
                        String.format("%.1f", COOLDOWN_TICKS / 20.0))
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.empty());

        tooltip.add(Component.translatable("item.duality.umbral_edge.tooltip.conceal.header",
                        String.format("%.1f", UmbralEdgeEvents.CONCEAL_TICKS / 20.0))
                .withStyle(ChatFormatting.DARK_PURPLE));
        tooltip.add(Component.translatable("item.duality.umbral_edge.tooltip.conceal.assist",
                        RECENT_TICKS / 20)
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.duality.umbral_edge.tooltip.conceal.breaks")
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    private static String plain(float value) {
        return value == Math.rint(value) ? String.valueOf((int) value) : String.valueOf(value);
    }
}
