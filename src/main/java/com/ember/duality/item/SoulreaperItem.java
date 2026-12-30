package com.ember.duality.item;

import com.ember.duality.alignment.Affinity;
import com.ember.duality.element.combat.CombatFeedbackManager;
import com.ember.duality.equipment.EquipmentRarity;
import com.ember.duality.registry.ModSounds;
import com.ember.duality.weapon3d.FactionWeaponVfxPacket;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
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
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Soulreaper -- a Darkness weapon that ends a fight the moment the fight is decided, and remembers every boss
 * it has ended.
 *
 * <p>Reap is a <em>true execute</em>. At or below a fraction of the target's own current health the target is
 * killed, full stop: no bonus damage, no capped instant, no percentage of anything. Below the threshold the
 * outcome is death; above it the swing is an ordinary swing and this class does nothing at all. There is no
 * middle behaviour to tune, which is the point -- an execute that "deals a lot" is a damage mechanic wearing an
 * execute's tooltip, and it reads as broken every time a target survives one.
 *
 * <p>The threshold is not fixed. It opens at {@code 5%} and widens by half a percentage point for every Soul
 * Reaped the weapon holds, to {@code 10%} at a full board of ten. Souls are the expensive part: one per
 * <em>Legendary or Godlike boss</em> that the wielder finishes themselves. Not elites, not Epic bosses, not
 * ordinary mobs, and not a boss somebody else landed the last hit on. Ten souls is therefore ten of the
 * hardest kills in the mod, and what they buy is the last five percent of every health bar afterwards.
 *
 * <p>Everything numeric lives in {@link SoulreaperRules}, which has no Minecraft in it and can therefore be
 * tested. What stays here is only what needs a server: reading the tag, sending the notice, killing the entity.
 *
 * @see SoulreaperEvents for soul acquisition
 */
public class SoulreaperItem extends SwordItem {

    /** Soul Reaped stacks the weapon can hold. */
    public static final int MAX_SOULS = SoulreaperRules.MAX_SOULS;

    /**
     * Health returned to the wielder on an execute.
     *
     * <p>Two hearts. This is the sustain half of the weapon, and it is why the stat line below is not priced as
     * if the execute were damage.
     */
    public static final float SOUL_HEAL = SoulreaperRules.SOUL_HEAL;

    /** Souls, held on the weapon rather than on the wielder, so the blade is what carries the history. */
    public static final String KEY_SOULS = "duality_soulreaper_souls";

    /**
     * Per-corpse flag that makes one death produce exactly one execute.
     *
     * <p>Written on the victim before the kill is attempted, not after. Killing an entity re-enters the mod --
     * {@code LivingDeathEvent} has several listeners, at least one of which can put damage back out -- and a
     * flag set afterwards would be set too late to stop a second notice from being sent for the same death.
     */
    public static final String KEY_EXECUTED = "duality_soulreaper_executed";

    /** The floating text an execute puts above the target. Sent from the server, never composed on a client. */
    public static final String EXECUTED_TEXT = "Executed";

    /**
     * 8.0 damage at 1.7 swings a second -- 13.6 melee, and 13.6 total.
     *
     * <p>The second-lowest total in the High tier, above only Everguard and below Umbral Edge, Leviathan Fang
     * and Thunderheart, and credited with no proc DPS at all. That is deliberate and it is still deliberate now
     * that the execute is unconditional below its threshold. An execute adds almost no damage that was not
     * already going to happen -- the swing after it would have killed a target at 5% health anyway -- so
     * counting it as damage would count the same damage twice. What the weapon is actually paid in is certainty
     * that a runner does not escape at one heart, two hearts per finish, and a threshold that
     * grows with the bosses it has killed.
     */
    /** v3.0.0 stat line & Soul Harvest Arc active skill tuning. */
    public static final float ATTACK_DAMAGE = 9.5f;
    public static final float ATTACK_SPEED = 1.75f;
    public static final int HARVEST_COOLDOWN_TICKS = 100;
    public static final double HARVEST_RADIUS = 5.0D;
    public static final float HARVEST_ARC_DAMAGE = 7.5f;
    public static final float HARVEST_KILL_HEAL = 4.0f;

    public SoulreaperItem() {
        super(Tiers.NETHERITE, 5, -2.25F, new Item.Properties()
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
            performSoulHarvestArc(serverLevel, serverPlayer, stack);
        }
        player.getCooldowns().addCooldown(this, HARVEST_COOLDOWN_TICKS);
        player.swing(hand, true);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    private void performSoulHarvestArc(ServerLevel level, ServerPlayer player, ItemStack stack) {
        int currentSouls = souls(stack);
        int harvested = 0;
        AABB box = player.getBoundingBox().inflate(HARVEST_RADIUS);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> WeaponTargeting.isHostile(player, e))) {
            if (isExecutable(stack, target)) {
                if (tryExecute(player, target, currentSouls)) {
                    harvested++;
                }
            } else {
                DualityDamageTypes.through(target,
                        level.damageSources().indirectMagic(null, player), HARVEST_ARC_DAMAGE);
                if (target.isAlive() && isExecutable(stack, target)) {
                    if (tryExecute(player, target, currentSouls)) {
                        harvested++;
                    }
                }
            }
        }
        if (harvested > 0) {
            player.heal(harvested * HARVEST_KILL_HEAL);
        }
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                ModSounds.SOULREAPER_ARC.get(), SoundSource.PLAYERS, 1.0f, 0.92f);
        FactionWeaponVfxPacket.send(level, FactionWeaponVfxPacket.point(
                FactionWeaponVfxPacket.KIND_SOULREAPER_ARC,
                player.getX(), player.getY() + 0.95D, player.getZ(),
                player.getYRot(), 1.0f, Math.max(1, currentSouls)));
    }

    /** True if {@code entity} holds a Totem of Undying in either hand (PvP/entity totem safety). */
    public static boolean holdsTotem(LivingEntity entity) {
        return entity.getMainHandItem().is(Items.TOTEM_OF_UNDYING)
                || entity.getOffhandItem().is(Items.TOTEM_OF_UNDYING);
    }

    /** Soul Reaped stacks on {@code stack}, clamped on the way out so a hand-edited tag cannot exceed the cap. */
    public static int souls(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null) {
            return 0;
        }
        return Mth.clamp(tag.getInt(KEY_SOULS), 0, MAX_SOULS);
    }

    /** Store {@code souls} on {@code stack}, clamped on the way in as well. */
    public static void setSouls(ItemStack stack, int souls) {
        stack.getOrCreateTag().putInt(KEY_SOULS, Mth.clamp(souls, 0, MAX_SOULS));
    }

    /**
     * Add one soul to {@code stack} and answer whether that changed anything.
     *
     * <p>False at a full board, so a caller can tell "the eleventh kill was ignored" from "the tenth landed"
     * without reading the tag twice.
     */
    public static boolean addSoul(ItemStack stack) {
        int before = souls(stack);
        int after = SoulreaperRules.gainSoul(before);
        if (after == before) {
            return false;
        }
        setSouls(stack, after);
        return true;
    }

    /**
     * The Soulreaper this player is holding, or {@link ItemStack#EMPTY}. Main hand wins and the search stops
     * there.
     *
     * <p>Either hand, because the soul is banked into the stack this returns and the passive that earns it is
     * not main-hand-only either. Main hand first is what keeps a player holding two Soulreapers from banking
     * twice: the search returns one stack, so one kill fills one board. Reading only the main hand -- which is
     * what the kill hook used to do -- meant an off-hand Soulreaper could execute but never gain a soul from
     * the boss it killed, which is the one combination that made the weapon's own ramp unreachable.
     */
    public static ItemStack held(Player player) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.getItem() instanceof SoulreaperItem) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    /** The execute threshold {@code stack} currently carries, as a fraction of the target's maximum health. */
    public static float threshold(ItemStack stack) {
        return SoulreaperRules.threshold(souls(stack));
    }

    /**
     * Whether {@code target} is inside {@code stack}'s execute window at this instant.
     *
     * <p>Reads {@link LivingEntity#getHealth()} live. Not a cached value, not the maximum, not anything the
     * client was last told -- the swing that calls this has already landed, and the number that matters is what
     * the target has left now.
     */
    public static boolean isExecutable(ItemStack stack, LivingEntity target) {
        return SoulreaperRules.isExecutable(target.getHealth(), target.getMaxHealth(), souls(stack));
    }

    /**
     * Execute {@code target} on {@code player}'s behalf if it is inside the window for {@code souls}, and answer
     * whether this call is what killed it.
     *
     * <p>The one entry point. Three callers reach it -- {@link #hurtEnemy} for a main-hand swing that landed,
     * {@code SoulreaperEvents.onAttack} before the swing resolves, and {@code SoulreaperEvents.onTick} for a
     * decision taken mid-{@code hurt} that had to wait for a safe moment -- and every one of them wants exactly
     * the same arithmetic, the same one-shot flag and the same ordering, so none of them owns a copy of it.
     *
     * <p>Health is read live rather than passed in. A caller that decided an execute a moment ago is asserting
     * that the target <em>was</em> inside the window, not that it still is, and something between then and now
     * may have healed it; the souls are the caller's snapshot, the health never is.
     */
    public static boolean tryExecute(ServerPlayer player, LivingEntity target, int souls) {
        if (player.level().isClientSide()) {
            return false;
        }
        return SoulreaperRules.tryExecute(victimState(target), target.isAlive(),
                target.getHealth(), target.getMaxHealth(), souls,
                new ExecuteOn(player, target));
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!(attacker instanceof ServerPlayer player)) return super.hurtEnemy(stack, target, attacker);
        if (player.level().isClientSide()) return super.hurtEnemy(stack, target, attacker);

        // The same-tick post-hit path, and only that. hurtEnemy runs after hurt() has fully returned -- after
        // vanilla's own totem check and its own die() -- so killing from here produces one LivingDeathEvent and
        // cannot strand a death-protected entity. What it cannot do is cover the swings vanilla never routes
        // through it: it is called only inside `if (flag5)` in Player.attack, and only ever with the main-hand
        // stack. Those two gaps are SoulreaperEvents' job.
        tryExecute(player, target, souls(stack));

        return super.hurtEnemy(stack, target, attacker);
    }

    /** The victim's one-shot executed flag, as {@link SoulreaperRules} wants to see it. */
    private static SoulreaperRules.VictimState victimState(LivingEntity target) {
        return new SoulreaperRules.VictimState() {
            @Override
            public boolean isExecuted() {
                return target.getPersistentData().getBoolean(KEY_EXECUTED);
            }

            @Override
            public void markExecuted() {
                target.getPersistentData().putBoolean(KEY_EXECUTED, true);
            }
        };
    }

    /** The two server-side halves of an execute: say so, then do it. Ordered by {@link SoulreaperRules}. */
    private record ExecuteOn(ServerPlayer player, LivingEntity target) implements SoulreaperRules.ExecuteSink {

        @Override
        public void announce() {
            announceExecution(target);
            spawnReapVfx(player.serverLevel(), target);
            player.serverLevel().playSound(null, target.getX(), target.getY(), target.getZ(),
                    ModSounds.SOULREAPER_EXECUTE.get(), SoundSource.PLAYERS, 0.9f, 0.8f);
        }

        @Override
        public void kill() {
            // Route Totem holders through lethal vanilla damage so death protection triggers.
            if (holdsTotem(target)) {
                float lethal = target.getMaxHealth() + target.getAbsorptionAmount() + 20.0f;
                DualityDamageTypes.through(target, player.damageSources().playerAttack(player), lethal);
                if (target.isAlive()) {
                    target.getPersistentData().remove(KEY_EXECUTED);
                } else {
                    player.heal(SOUL_HEAL);
                }
                return;
            }
            // Route PvP Players and Bosses through lethal damage so LivingHurtEvent defenses and phase gates hold.
            if (target instanceof Player || com.ember.duality.boss.BossAPI.isBoss(target)) {
                float lethal = target.getMaxHealth() + target.getAbsorptionAmount() + 20.0f;
                DualityDamageTypes.through(target, player.damageSources().playerAttack(player), lethal);
                if (target.isAlive()) {
                    target.getPersistentData().remove(KEY_EXECUTED);
                } else {
                    player.heal(SOUL_HEAL);
                }
                return;
            }
            // Not a damage event. A damage instance large enough to be certain would still be a damage
            // instance: absorption hearts would eat it, Resistance would scale it, and an execute that
            // any of those can survive is not an execute.
            target.setLastHurtByMob(player);
            target.setLastHurtByPlayer(player);
            target.setHealth(0f);
            target.die(player.damageSources().playerAttack(player));

            player.heal(SOUL_HEAL);
        }
    }

    /**
     * Put "Executed" above the target, from the server.
     *
     * <p>Through {@link CombatFeedbackManager}, which already owns world-space combat text and already sends it
     * to everyone tracking the entity plus the entity itself. The client end renders it on the same billboard
     * as an element reaction label, so the notice reads as part of the combat UI rather than as a new one.
     */
    private static void announceExecution(LivingEntity target) {
        CombatFeedbackManager.broadcastCombatPopup(target, EXECUTED_TEXT,
                CombatFeedbackManager.PopupType.EXECUTE, 0);
    }

    /** A rising column of soul flame -- the harvest, read upward rather than outward. */
    private static void spawnReapVfx(ServerLevel level, LivingEntity target) {
        double radius = Math.max(0.5, target.getBbWidth() * 0.8);
        double centerY = target.getY() + target.getBbHeight() * 0.55;
        for (int i = 0; i < 12; i++) {
            double a = Math.PI * 2.0 * i / 12.0;
            level.sendParticles(ParticleTypes.SOUL,
                    target.getX() + Math.cos(a) * radius,
                    centerY + Math.sin(a * 2.0) * 0.2,
                    target.getZ() + Math.sin(a) * radius,
                    1, -Math.cos(a) * 0.08, 0.04, -Math.sin(a) * 0.08, 0.02);
        }
        for (int i = 0; i < 12; i++) {
            level.sendParticles(ParticleTypes.SOUL,
                    target.getX(), target.getY() + target.getBbHeight() * (i / 12.0), target.getZ(),
                    1, 0.18, 0.0, 0.18, 0.04);
        }
        level.sendParticles(ParticleTypes.SCULK_SOUL,
                target.getX(), target.getY() + target.getBbHeight() * 0.7, target.getZ(),
                4, 0.2, 0.2, 0.2, 0.02);
        level.sendParticles(ParticleTypes.FLASH,
                target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(),
                1, 0, 0, 0, 0);
    }

    /** A full board is worth showing on the blade itself, the way Stormchain shows a full bar. */
    @Override
    public boolean isFoil(ItemStack stack) {
        return souls(stack) >= MAX_SOULS || super.isFoil(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        FactionWeaponTooltip.appendIdentity(tooltip, Affinity.DARK, EquipmentRarity.LEGENDARY);
        tooltip.add(Component.translatable("item.duality.soulreaper.tooltip.title")
                .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD));
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("item.duality.soulreaper.tooltip.lore")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());

        tooltip.add(Component.translatable("item.duality.soulreaper.tooltip.reap.header",
                        SoulreaperRules.thresholdPercent(0))
                .withStyle(ChatFormatting.DARK_GREEN));
        // Stated because it is the difference between an execute that works and one that looks broken: the
        // fraction is of what the target has left, so a boss with a large pool enters the window at a large
        // absolute number and still dies to it.
        tooltip.add(Component.translatable("item.duality.soulreaper.tooltip.reap.current")
                .withStyle(ChatFormatting.DARK_GRAY));

        tooltip.add(Component.translatable("item.duality.soulreaper.tooltip.souls.header",
                        String.format("%.1f", SoulreaperRules.PERMILLE_PER_SOUL / 10.0),
                        String.valueOf(MAX_SOULS),
                        SoulreaperRules.thresholdPercent(MAX_SOULS))
                .withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.translatable("item.duality.soulreaper.tooltip.souls.source")
                .withStyle(ChatFormatting.DARK_GRAY));

        int held = souls(stack);
        tooltip.add(Component.translatable("item.duality.soulreaper.tooltip.souls.held",
                        String.valueOf(held), SoulreaperRules.thresholdPercent(held))
                .withStyle(ChatFormatting.DARK_PURPLE));

        tooltip.add(Component.translatable("item.duality.soulreaper.tooltip.reap.heal",
                        plain(SOUL_HEAL / 2f))
                .withStyle(ChatFormatting.RED));
    }

    private static String plain(float value) {
        return value == Math.rint(value) ? String.valueOf((int) value) : String.valueOf(value);
    }
}
