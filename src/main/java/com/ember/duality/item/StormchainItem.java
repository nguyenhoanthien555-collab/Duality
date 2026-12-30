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
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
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
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Stormchain — a Light weapon that banks Electric Charge on every swing and spends a full bar on lightning
 * that jumps between enemies.
 *
 * <p>The charge lives on the stack rather than on the player, so it is the weapon that is charged and not
 * its owner: a Stormchain handed to someone else arrives with whatever it had, and a player carrying two of
 * them fills two separate bars at half the rate each rather than alternating one full bar between them.
 *
 * <p>Charge per swing is deliberately random, which makes the bar something a player watches rather than
 * counts. It also means the number of swings to a discharge varies between four and ten, so the weapon does
 * not settle into a rhythm the way a fixed counter would — and a fixed counter is what Leviathan's Fang
 * already is, so making this one a second fixed counter would have been the same mechanic twice.
 *
 * <p>The chain is a bounded walk, not a recursion. Each jump searches for the nearest enemy it has not
 * already hit, and the loop runs a fixed number of times. Nothing in the walk calls back into
 * {@link #hurtEnemy} or re-enters the chain, and the damage it deals is an indirect-magic instance rather
 * than a melee hit, so no on-hit handler anywhere in the mod can read a link as a swing and start the whole
 * thing again. That was the failure mode worth designing against: a chain that procs weapons is a chain that
 * procs itself.
 */
public class StormchainItem extends SwordItem {

    /** A full bar. Charge is stated out of this on the tooltip, so it is the scale the player sees. */
    public static final int CHARGE_FULL = LegendaryRules.Stormchain.CHARGE_FULL;

    /**
     * Charge gained per landed hit, rolled inclusively between the two.
     *
     * <p>Four swings at best and ten at worst, averaging 5.7. That average is what the discharge is balanced
     * against, and the spread is what keeps the weapon from feeling like a metronome.
     */
    private static final int CHARGE_PER_HIT_MIN = LegendaryRules.Stormchain.CHARGE_PER_HIT_MIN;
    private static final int CHARGE_PER_HIT_MAX = LegendaryRules.Stormchain.CHARGE_PER_HIT_MAX;

    /**
     * Discharge cooldown in ticks, and the window in which swings bank nothing.
     *
     * <p>Charge does not accumulate while this is running. Without that the bar would refill during the
     * cooldown and every discharge would be followed immediately by another, which turns a cooldown into a
     * delay and makes the charge bar decorative. Dead banking is the cost of the discharge, and it is why the
     * average 5.7-swing fill matters: at 1.8 swings a second that is 3.2 seconds of filling on top of the
     * cooldown itself.
     *
     * <p>Five seconds down to four. The fill is unchanged -- how long the weapon takes to arm is its
     * identity -- so the whole of the buff to its pace comes from the lockout, moving the real cycle from one
     * discharge every 8.2 seconds to one every 7.2.
     */
    private static final int COOLDOWN_TICKS = LegendaryRules.Stormchain.COOLDOWN_TICKS;

    /**
     * How many enemies one discharge can touch, counting the one that was struck.
     *
     * <p>A limit rather than a radius sweep, because falloff without a cap is still unbounded in a mob farm.
     *
     * <p>Four links to six. Four at the old numbers totalled 20.3 across four separate entities -- one and a
     * half ordinary swings, for six hits of banking and a five second lockout, which is not what a weapon that
     * saves up is supposed to pay. Six links at the numbers below total 44.3, about 6.2 damage per second of
     * extra output in a crowd at the 7.2 second cycle, and the cap is still what keeps that from being
     * unbounded.
     */
    private static final int MAX_TARGETS = LegendaryRules.Stormchain.MAX_TARGETS;

    /**
     * First bolt's damage and the fraction each jump keeps of the one before it.
     *
     * <p>12.0, 9.6, 7.68, 6.14, 4.92, 3.93. The first bolt lands on the enemy that was actually hit — not on
     * a neighbour — because a discharge that does nothing at all against a single target would mean the player
     * fills a bar in a boss fight and is paid nothing for it. Against a lone boss the discharge is therefore
     * 12.0 every 7.2 seconds, which is a real but small reward, and the weapon's crowd identity is preserved
     * by the five jumps being worth more together than the bolt that starts them.
     *
     * <p>The falloff was softened from 30% a jump to 20% for the same reason the link count went up: at 30%
     * the fourth link was 2.7 damage, less than a third of the first, so the back half of the chain was
     * decoration. At 20% the sixth link is still 3.9, which means every link the walk manages to find is worth
     * finding.
     *
     * <p>The largest instant Stormchain can put on one entity is 19.0 — a 7.0 swing plus the first bolt.
     * That is well under Thunderheart's 32.0, the ceiling of the other weapon that fills a bar and spends it,
     * which is the correct trade for the one that scales with how many enemies are present instead.
     */
    private static final float CHAIN_BASE_DAMAGE = LegendaryRules.Stormchain.CHAIN_BASE_DAMAGE;
    private static final float CHAIN_FALLOFF = LegendaryRules.Stormchain.CHAIN_FALLOFF;

    /**
     * How far each jump may reach for its next enemy, in blocks.
     *
     * <p>Five blocks to six and a half. The link count is worth nothing if the walk cannot find anything to
     * spend it on, and five blocks between two mobs is closer than a crowd usually stands -- the chain was
     * dying on its second link in exactly the fights it exists for.
     */
    private static final double CHAIN_JUMP_RANGE = LegendaryRules.Stormchain.CHAIN_JUMP_RANGE;

    /** Charge and cooldown both live on the stack, for the reason in this class's javadoc. */
    private static final String KEY_CHARGE = "duality_storm_charge";
    private static final String KEY_COOLDOWN = "duality_storm_cooldown";

    /**
     * 7.0 damage at 1.8 swings a second.
     *
     * <p>Diamond tier, not netherite, and that is the recipe ladder made visible on the tooltip: Stormchain
     * is one of the two Medium-cost weapons and it should read as the cheaper thing it is. 12.6 melee against
     * Leviathan's Fang's 14.0 and the Eclipse Blade's 16.2 puts it beneath both High-tier Light weapons.
     *
     * <p>Its total is 14.3 against a lone enemy and about 18.8 in a crowd. The single-target figure is still
     * the lowest of the Light weapons, which is correct -- what the buff bought is the crowd figure, and a
     * crowd is the only place this weapon is supposed to lead.
     */
    /** v3.2.0 stat line, anytime Tempest Lash, and Overloaded Tempest Tether tuning. */
    public static final float ATTACK_DAMAGE = 8.5f;
    public static final float ATTACK_SPEED = 1.85f;
    public static final int LASH_COOLDOWN_TICKS = 60;
    public static final int LASH_WHIFF_COOLDOWN_TICKS = 25;
    public static final int LASH_MAX_TARGETS = 3;
    public static final float LASH_DAMAGE = 10.0f;
    public static final float LASH_FALLOFF = 0.85f;
    public static final double LASH_RANGE = 10.0D;
    public static final int LASH_CHARGE_GAIN = 25;

    public static final int TETHER_COOLDOWN_TICKS = 70;
    public static final int TETHER_MAX_TARGETS = 6;
    public static final float TETHER_DAMAGE = 16.0f;
    public static final float TETHER_FALLOFF = 0.90f;
    public static final double TETHER_RANGE = 12.0D;
    public static final double TETHER_JUMP_RANGE = 8.0D;

    public StormchainItem() {
        super(Tiers.DIAMOND, 4, -2.15F, new Item.Properties()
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

    /** Whether Stormchain is holding full Overload charge (100/100) for {@code duality:overload} and RMB Tempest Tether. */
    public static boolean isOverloaded(ItemStack stack) {
        return charge(stack) >= CHARGE_FULL;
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
        boolean overloaded = isOverloaded(stack);
        int cd = overloaded ? TETHER_COOLDOWN_TICKS : LASH_COOLDOWN_TICKS;
        if (!level.isClientSide && level instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer) {
            boolean hitAny = performTempestTether(serverLevel, serverPlayer, stack, overloaded);
            if (!hitAny) {
                cd = LASH_WHIFF_COOLDOWN_TICKS;
            }
        }
        player.getCooldowns().addCooldown(this, cd);
        player.swing(hand, true);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    private boolean performTempestTether(ServerLevel level, ServerPlayer player, ItemStack stack, boolean overloaded) {
        double reachRadius = overloaded ? TETHER_RANGE : LASH_RANGE;
        double jumpRange = overloaded ? TETHER_JUMP_RANGE : CHAIN_JUMP_RANGE;
        int maxTargets = overloaded ? TETHER_MAX_TARGETS : LASH_MAX_TARGETS;
        float baseDmg = overloaded ? TETHER_DAMAGE : LASH_DAMAGE;
        float falloff = overloaded ? TETHER_FALLOFF : LASH_FALLOFF;

        Vec3 eye = player.getEyePosition().add(0, -0.2D, 0);
        Vec3 look = player.getLookAngle().normalize();
        AABB reach = player.getBoundingBox().inflate(reachRadius);
        List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class, reach,
                e -> EclipseBladeItem.isDetonatableTarget(player, e));
        if (candidates.isEmpty()) {
            Vec3 end = eye.add(look.scale(7.0D));
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    ModSounds.STORMCHAIN_ARC.get(), SoundSource.PLAYERS, 0.75f, 1.35f);
            FactionWeaponVfxPacket.send(level, FactionWeaponVfxPacket.line(
                    FactionWeaponVfxPacket.KIND_STORMCHAIN_TETHER,
                    eye.x, eye.y, eye.z, end.x, end.y, end.z,
                    player.getYRot(), overloaded ? 1.15f : 0.85f, 1));
            return false;
        }

        // Prioritize target closest to the player's aim ray, falling back to nearest valid mob.
        candidates.sort((a, b) -> {
            Vec3 toA = a.getBoundingBox().getCenter().subtract(eye).normalize();
            Vec3 toB = b.getBoundingBox().getCenter().subtract(eye).normalize();
            double dotA = toA.dot(look);
            double dotB = toB.dot(look);
            boolean aimA = dotA > 0.35D;
            boolean aimB = dotB > 0.35D;
            if (aimA != aimB) return aimA ? -1 : 1;
            if (aimA) return Double.compare(dotB, dotA);
            return Double.compare(a.distanceToSqr(player), b.distanceToSqr(player));
        });

        // Spend Overload ONLY now that at least 1 valid target is guaranteed to be struck.
        if (overloaded) {
            setCharge(stack, 0);
            stack.getOrCreateTag().putLong(KEY_COOLDOWN, level.getGameTime());
        } else {
            setCharge(stack, charge(stack) + LASH_CHARGE_GAIN);
        }

        List<UUID> visited = new ArrayList<>();
        LivingEntity node = candidates.get(0);
        visited.add(node.getUUID());
        Vec3 fromPos = eye;
        float linkDmg = baseDmg;

        for (int link = 0; link < maxTargets; link++) {
            if (link > 0) {
                LivingEntity next = nearestUnvisited(level, player, node, visited, jumpRange);
                if (next == null) break;
                fromPos = node.getBoundingBox().getCenter();
                node = next;
                visited.add(node.getUUID());
                linkDmg *= falloff;
            }
            Vec3 toPos = node.getBoundingBox().getCenter();
            DualityDamageTypes.through(node, level.damageSources().indirectMagic(null, player), linkDmg);
            if (node.isAlive()) {
                ElementAPI.addElement(node, ElementIds.LIGHTNING, overloaded ? 100 : 60, overloaded ? 2 : 1,
                        AfflictionSource.weapon(player.getUUID(), new ResourceLocation("duality", "stormchain")));
                if (overloaded) {
                    node.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 16, 1, false, true, true));
                }
            }
            FactionWeaponVfxPacket.send(level, FactionWeaponVfxPacket.line(
                    FactionWeaponVfxPacket.KIND_STORMCHAIN_TETHER,
                    fromPos.x, fromPos.y, fromPos.z, toPos.x, toPos.y, toPos.z,
                    player.getYRot(), overloaded ? 1.25f : 0.95f, link + 1));
            burst(level, node);
        }
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                ModSounds.STORMCHAIN_ARC.get(), SoundSource.PLAYERS, overloaded ? 1.0f : 0.85f, overloaded ? 1.05f : 1.22f);
        if (overloaded) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    ModSounds.STORMCHAIN_DISCHARGE.get(), SoundSource.PLAYERS, 0.8f, 1.15f);
        }
        return true;
    }

    // ---- Charge store ----

    /** Current charge, clamped on read so a hand-edited or legacy tag cannot report a full bar of 900. */
    public static int charge(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag == null ? 0 : Mth.clamp(tag.getInt(KEY_CHARGE), 0, CHARGE_FULL);
    }

    private static void setCharge(ItemStack stack, int value) {
        stack.getOrCreateTag().putInt(KEY_CHARGE, Mth.clamp(value, 0, CHARGE_FULL));
    }

    /**
     * Whether the discharge is still cooling.
     *
     * <p>Reads low as well as high: a negative elapsed time means the stack has met a lower game time than
     * the one it was stamped in — a restored backup, or a level whose clock is behind — and treating that as
     * "cooling" would disable the weapon until the clock caught up.
     */
    private static boolean cooling(ItemStack stack, long now) {
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(KEY_COOLDOWN)) {
            return false;
        }
        long since = now - tag.getLong(KEY_COOLDOWN);
        return since >= 0 && since < COOLDOWN_TICKS;
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!(attacker instanceof ServerPlayer player)) return super.hurtEnemy(stack, target, attacker);
        if (player.level().isClientSide()) return super.hurtEnemy(stack, target, attacker);

        long now = player.level().getGameTime();

        // The cooldown gate is on banking, not on spending, and it is checked before anything is added. A
        // gate on spending alone would let the bar refill during the cooldown and fire the instant it
        // lapsed, which is the behaviour the constant's javadoc explains this exists to prevent.
        if (cooling(stack, now)) {
            return super.hurtEnemy(stack, target, attacker);
        }

        int prev = charge(stack);
        if (prev >= CHARGE_FULL) {
            // v3.0.0: Hold Overload at 100 so stormchain_overload sprite and isFoil stay active
            // until the player discharges Tempest Tether with RMB (still triggers a chain bolt on hit).
            return super.hurtEnemy(stack, target, attacker);
        }

        int gained = CHARGE_PER_HIT_MIN
                + player.getRandom().nextInt(CHARGE_PER_HIT_MAX - CHARGE_PER_HIT_MIN + 1);
        int charge = prev + gained;

        if (charge < CHARGE_FULL) {
            setCharge(stack, charge);
            spawnChargeTell(player.serverLevel(), target, charge);
            return super.hurtEnemy(stack, target, attacker);
        }

        // Reach 100 charge -> HOLD Overload state for RMB Tempest Tether AND trigger passive chain arc!
        setCharge(stack, CHARGE_FULL);
        stack.getOrCreateTag().putLong(KEY_COOLDOWN, now);
        discharge(player, target);
        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.NOTE_BLOCK_CHIME.get(), SoundSource.PLAYERS, 0.9f, 1.55f);

        return super.hurtEnemy(stack, target, attacker);
    }

    /**
     * The bounded chain walk.
     *
     * <p>{@code visited} is what makes it terminate independently of the loop bound: without it the nearest
     * unvisited search would return the enemy the walk just came from and the chain would oscillate between
     * two mobs, spending all four links on the pair.
     */
    private void discharge(ServerPlayer player, LivingEntity struck) {
        ServerLevel level = player.serverLevel();

        // The target is the direct entity and the player is the cause, the same shape the Eclipse Blade's
        // detonation uses. The player as cause is what gives kill credit, XP and player-credited loot; the
        // target as direct entity is what keeps every "was this a melee swing" check in the mod from
        // treating a bolt as one.
        DamageSource bolt = level.damageSources().indirectMagic(struck, player);

        List<UUID> visited = new ArrayList<>();
        visited.add(struck.getUUID());

        LivingEntity node = struck;

        for (int link = 0; link < MAX_TARGETS; link++) {
            if (link > 0) {
                LivingEntity next = nearestUnvisited(level, player, node, visited, CHAIN_JUMP_RANGE);
                if (next == null) {
                    break;
                }
                visited.add(next.getUUID());
                Vec3 a = node.getBoundingBox().getCenter();
                Vec3 b = next.getBoundingBox().getCenter();
                FactionWeaponVfxPacket.send(level, FactionWeaponVfxPacket.line(
                        FactionWeaponVfxPacket.KIND_STORMCHAIN_TETHER,
                        a.x, a.y, a.z, b.x, b.y, b.z,
                        player.getYRot(), 1.0f, link + 1));
                node = next;
            }

            // Asked of LegendaryRules by index and wrapped in DualityDamageTypes.through so link 0
            // is never swallowed by the melee hit's invulnerability frames.
            DualityDamageTypes.through(node, bolt, LegendaryRules.Stormchain.linkDamage(link));
            if (link == 0 && node.isAlive()) {
                ElementAPI.addElement(node, ElementIds.LIGHTNING, 80, 1,
                        AfflictionSource.weapon(player.getUUID(), new ResourceLocation("duality", "stormchain")));
            }
            burst(level, node);
        }

        level.playSound(null, struck.getX(), struck.getY(), struck.getZ(),
                ModSounds.STORMCHAIN_DISCHARGE.get(), SoundSource.PLAYERS, 0.9f, 1.1f);
        level.sendParticles(ParticleTypes.FLASH,
                struck.getX(), struck.getY() + struck.getBbHeight() * 0.6, struck.getZ(),
                1, 0, 0, 0, 0);
    }

    /** Nearest non-allied living mob within {@code jumpRange} of {@code from} not yet visited. */
    @Nullable
    private LivingEntity nearestUnvisited(ServerLevel level, ServerPlayer player,
                                          LivingEntity from, List<UUID> visited, double jumpRange) {
        AABB reach = from.getBoundingBox().inflate(jumpRange);
        List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class, reach,
                e -> EclipseBladeItem.isDetonatableTarget(player, e) && !visited.contains(e.getUUID()));

        LivingEntity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (LivingEntity candidate : candidates) {
            double distance = candidate.distanceToSqr(from);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = candidate;
            }
        }
        return best;
    }

    /** Where a bolt lands. */
    private void burst(ServerLevel level, LivingEntity at) {
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                at.getX(), at.getY() + at.getBbHeight() * 0.5, at.getZ(),
                8, 0.2, 0.3, 0.2, 0.05);
        level.sendParticles(ParticleTypes.GLOW,
                at.getX(), at.getY() + at.getBbHeight() * 0.5, at.getZ(),
                2, 0.12, 0.18, 0.12, 0.01);
    }

    /** Charge readout: a small node brightens as the bar approaches overload. */
    private void spawnChargeTell(ServerLevel level, LivingEntity target, int charge) {
        int nodes = Math.max(1, Math.min(4, (charge + 24) / 25));
        double y = target.getY() + target.getBbHeight() * 0.7;
        for (int i = 0; i < nodes; i++) {
            double a = Math.PI * 2.0 * i / nodes + charge * 0.02;
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                    target.getX() + Math.cos(a) * 0.45,
                    y,
                    target.getZ() + Math.sin(a) * 0.45,
                    1, 0.02, 0.02, 0.02, 0.02);
        }
    }

    /**
     * The charge bar is on the tooltip because it is the weapon's whole state and nothing else shows it.
     *
     * <p>A player cannot see stack NBT, and a bar that fills by a random amount is unguessable — without the
     * number the mechanic is a discharge that happens at times the player has no model for.
     */
    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        FactionWeaponTooltip.appendIdentity(tooltip, Affinity.LIGHT, EquipmentRarity.LEGENDARY);
        tooltip.add(Component.translatable("item.duality.stormchain.tooltip.title")
                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("item.duality.stormchain.tooltip.lore")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());

        int charge = charge(stack);
        tooltip.add(Component.translatable("item.duality.stormchain.tooltip.charge", charge, CHARGE_FULL)
                .withStyle(charge >= CHARGE_FULL ? ChatFormatting.YELLOW : ChatFormatting.WHITE));
        tooltip.add(Component.translatable("item.duality.stormchain.tooltip.gain",
                        CHARGE_PER_HIT_MIN, CHARGE_PER_HIT_MAX)
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.duality.stormchain.tooltip.discharge",
                        plain(CHAIN_BASE_DAMAGE), MAX_TARGETS)
                .withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("item.duality.stormchain.tooltip.falloff", pct(CHAIN_FALLOFF))
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.duality.stormchain.tooltip.cooldown",
                        String.format("%.1f", COOLDOWN_TICKS / 20.0))
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.duality.stormchain.tooltip.no_banking")
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    /**
     * A charged Stormchain glints, so a full bar is legible in the hotbar and not only on the tooltip -- and an
     * enchanted one glints for the ordinary reason as well.
     *
     * <p>The second clause is the point. Overriding {@code isFoil} without it replaces the vanilla glint instead
     * of adding to it, so an enchanted Stormchain looked unenchanted; the overload state has its own model to
     * announce itself with and never needed the glint to itself. This is what the three legendaries that already
     * OR with {@code super} do, and Stormchain is now the same.
     */
    @Override
    public boolean isFoil(ItemStack stack) {
        return isOverloaded(stack) || super.isFoil(stack);
    }

    private static String plain(float value) {
        return value == Math.rint(value) ? String.valueOf((int) value) : String.valueOf(value);
    }

    /** {@code 0.7f} as "70", so the falloff line reads as the percentage each jump keeps. */
    private static int pct(float fraction) {
        return Math.round(fraction * 100f);
    }
}
