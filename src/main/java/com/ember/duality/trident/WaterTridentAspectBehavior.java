package com.ember.duality.trident;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.particles.ParticleTypes;

import java.util.List;
import java.util.UUID;

import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementApplication;
import com.ember.duality.element.ElementIds;
import com.ember.duality.item.DualityDamageTypes;
import com.ember.duality.item.WeaponStacks;

/**
 * Water, the reference Aspect. Everything the other eight Aspects will ever do is proven here:
 * an element application through the ElementAPI, a soak counter through WeaponStacks, bounded
 * attribute control, a disarm with no duplication path, and a proc that is pure server math plus
 * particles — never a LightningBolt entity, which sets fires and converts mobs.
 *
 * <p>THE PASSIVE. Every hit — melee or thrown — applies Wet at intensity 2 (Wet II) through the
 * normal element pipeline — WaterBehavior already marks {@code duality:wet} and clears fire, so
 * nothing here duplicates that — and adds one Soaked stack, 1 to 10, window 200 ticks, per wielder.
 * While a target carries stacks: −4% movement and −2% attack speed per stack as transient modifiers
 * under stable UUIDs, removed the first sweep that reads zero. At 3+ stacks the target takes
 * drowning pressure: 1.0 × (1 + stacks/10) magic damage per second. At 5+ stacks the weapon is slick
 * in the target's hands: a 5% chance per second that the mainhand item drops.
 *
 * <p>THE ARC. Every hit rolls a 15% chance (per-target, 60-tick cooldown) of a water arc — 4.0
 * damage as direct magic plus an ELECTRIC_SPARK burst. The arc is server damage and server-sent
 * particles only; it cannot touch blocks, and it cannot hit the wielder because the target set was
 * already filtered by WeaponTargeting before any of this runs.
 */
public final class WaterTridentAspectBehavior implements TridentAspectBehavior {

    public static final WaterTridentAspectBehavior INSTANCE = new WaterTridentAspectBehavior();

    // ---- Soak (per target, per wielder, on WeaponStacks) ----
    public static final String SOAK_KEY = "duality_water_soaked";
    public static final int SOAK_MAX = 10;
    public static final int SOAK_WINDOW_TICKS = 200;
    public static final int SOAK_DOT_THRESHOLD = 3;
    public static final int SOAK_SLIPPERY_THRESHOLD = 5;
    public static final float SOAK_DOT_BASE = 1.0f;

    // ---- Control modifiers (transient, stable UUIDs, one per attribute) ----
    private static final UUID SLOW_UUID = UUID.fromString("5c1e6c9a-7a2d-4e8b-9f3a-2d6b8c1e4a10");
    private static final UUID ATTACK_SLOW_UUID = UUID.fromString("8b3f2d7c-1e5a-4c9b-a7d8-6f0e2c4b8d31");
    private static final double SLOW_PER_STACK = -0.04;
    private static final double ATTACK_SLOW_PER_STACK = -0.02;

    // ---- Slippery (Soaked 5+) ----
    public static final float SLIPPERY_CHANCE_PER_SECOND = 0.05f;

    // ---- the water arc (a proc on every hit) ----
    public static final String ARC_COOLDOWN_KEY = "duality_water_arc";
    public static final int ARC_COOLDOWN_TICKS = 60;
    public static final float ARC_CHANCE = 0.15f;
    public static final float ARC_DAMAGE = 4.0f;

    private static final ResourceLocation ABILITY_ID =
            new ResourceLocation(com.ember.duality.Duality.MOD_ID, "primordial_trident_water");

    private WaterTridentAspectBehavior() {}

    @Override
    public String soakKey() {
        return SOAK_KEY;
    }

    @Override
    public void onHit(ServerPlayer owner, LivingEntity target) {
        onHit(owner, target, false);
    }

    @Override
    public void onHit(ServerPlayer owner, LivingEntity target, boolean awakened) {
        long now = owner.serverLevel().getGameTime();

        // Wet II (III when Awakened), through the one pipeline elemental state is allowed to change through.
        ElementAPI.apply(ElementApplication.fromAbility(
                target, ElementIds.WATER, awakened ? 3 : 2, awakened ? 140 : 100, owner, ABILITY_ID));

        // One soak stack: capped at 10, window refreshed even at the cap.
        WeaponStacks.add(target, SOAK_KEY, owner.getUUID(), now, SOAK_MAX, SOAK_WINDOW_TICKS);

        float chance = awakened ? 0.25f : ARC_CHANCE;
        int cd = awakened ? 45 : ARC_COOLDOWN_TICKS;
        if (WeaponStacks.stacks(target, ARC_COOLDOWN_KEY, owner.getUUID(), now) == 0
                && owner.getRandom().nextFloat() < chance) {
            WeaponStacks.add(target, ARC_COOLDOWN_KEY, owner.getUUID(), now, 1, cd);
            waterArc(owner, target, awakened);
        }
    }

    @Override
    public void onSoakSecond(ServerLevel level, LivingEntity target, long now) {
        List<UUID> owners = WeaponStacks.owners(target, SOAK_KEY, now);
        if (owners.isEmpty()) {
            // Nobody's soak survives on this target; the modifiers (if any) belong to a lapsed
            // wielder and come off now. The sweep reads every living entity once a second, so a
            // missed removal here would strand a slow forever.
            removeControl(target);
            return;
        }

        // The strongest surviving wielder owns the control state — stacks are per-wielder, but two
        // tridents on one target must not double the slow.
        int stacks = 0;
        for (UUID owner : owners) {
            stacks = Math.max(stacks, WeaponStacks.stacks(target, SOAK_KEY, owner, now));
        }
        applyControl(target, stacks);

        if (!target.isAlive() || target.isDeadOrDying()) return;

        // Drowning pressure at 3+, attributed to strongest online owner when present.
        if (stacks >= SOAK_DOT_THRESHOLD) {
            net.minecraft.world.damagesource.DamageSource src = target.damageSources().magic();
            if (level.getServer() != null) {
                for (UUID ownerId : owners) {
                    ServerPlayer owner = level.getServer().getPlayerList().getPlayer(ownerId);
                    if (owner != null) {
                        src = target.damageSources().indirectMagic(null, owner);
                        break;
                    }
                }
            }
            DualityDamageTypes.through(target, src,
                    SOAK_DOT_BASE * (1.0f + stacks / 10.0f));
            level.sendParticles(ParticleTypes.BUBBLE, target.getX(), target.getEyeY(), target.getZ(),
                    4, 0.2, 0.3, 0.2, 0.02);
        }

        // Slippery at 5+: the mainhand slips on mobs only (never grief-drops player weapons in PvP).
        if (stacks >= SOAK_SLIPPERY_THRESHOLD
                && !(target instanceof net.minecraft.world.entity.player.Player)
                && level.random.nextFloat() < SLIPPERY_CHANCE_PER_SECOND) {
            slipMainhand(level, target);
        }
    }

    // ------------------------------------------------------------------
    // internals
    // ------------------------------------------------------------------

    private static void waterArc(ServerPlayer owner, LivingEntity target, boolean awakened) {
        ServerLevel level = owner.serverLevel();
        float dmg = awakened ? 6.0f : ARC_DAMAGE;
        // Wrapped in DualityDamageTypes.through so melee/throw i-frames never swallow the proc.
        DualityDamageTypes.through(target, target.damageSources().indirectMagic(owner, owner), dmg);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                target.getX(), target.getBbHeight() * 0.75 + target.getY(), target.getZ(),
                6, 0.25, 0.35, 0.25, 0.08);
        level.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.TRIDENT_THUNDER, SoundSource.PLAYERS, 0.5f, awakened ? 1.75f : 1.6f);
        TridentImpactVfxPacket.send(level, target.getX(), target.getY() + target.getBbHeight() * 0.5,
                target.getZ(), TridentAspectRegistry.WATER.accentColor(),
                TridentImpactVfxPacket.STYLE_WATER, awakened);
    }

    /**
     * Refresh the two control modifiers to the value {@code stacks} implies, or leave them be when
     * they already say it — the sweep runs every second per entity, so the steady state must be a
     * no-op, matching the IceBehaviour zero-allocation pattern.
     */
    private static void applyControl(LivingEntity target, int stacks) {
        if (target.level().isClientSide()) return;

        AttributeInstance move = target.getAttribute(Attributes.MOVEMENT_SPEED);
        if (move != null) {
            double amount = SLOW_PER_STACK * stacks;
            AttributeModifier existing = move.getModifier(SLOW_UUID);
            if (existing == null && stacks > 0) {
                move.addTransientModifier(new AttributeModifier(SLOW_UUID,
                        "Duality Water Soaked Slow", amount, AttributeModifier.Operation.MULTIPLY_BASE));
            } else if (existing != null && Double.compare(existing.getAmount(), amount) != 0) {
                move.removeModifier(SLOW_UUID);
                if (stacks > 0) {
                    move.addTransientModifier(new AttributeModifier(SLOW_UUID,
                            "Duality Water Soaked Slow", amount, AttributeModifier.Operation.MULTIPLY_BASE));
                }
            }
        }

        AttributeInstance attack = target.getAttribute(Attributes.ATTACK_SPEED);
        if (attack != null) {
            double amount = ATTACK_SLOW_PER_STACK * stacks;
            AttributeModifier existing = attack.getModifier(ATTACK_SLOW_UUID);
            if (existing == null && stacks > 0) {
                attack.addTransientModifier(new AttributeModifier(ATTACK_SLOW_UUID,
                        "Duality Water Soaked Attack Slow", amount, AttributeModifier.Operation.MULTIPLY_BASE));
            } else if (existing != null && Double.compare(existing.getAmount(), amount) != 0) {
                attack.removeModifier(ATTACK_SLOW_UUID);
                if (stacks > 0) {
                    attack.addTransientModifier(new AttributeModifier(ATTACK_SLOW_UUID,
                            "Duality Water Soaked Attack Slow", amount, AttributeModifier.Operation.MULTIPLY_BASE));
                }
            }
        }
    }

    private static void removeControl(LivingEntity target) {
        if (target.level().isClientSide()) return;
        AttributeInstance move = target.getAttribute(Attributes.MOVEMENT_SPEED);
        if (move != null && move.getModifier(SLOW_UUID) != null) move.removeModifier(SLOW_UUID);
        AttributeInstance attack = target.getAttribute(Attributes.ATTACK_SPEED);
        if (attack != null && attack.getModifier(ATTACK_SLOW_UUID) != null) attack.removeModifier(ATTACK_SLOW_UUID);
    }

    /**
     * The bounded disarm: exactly the mainhand slot, exactly one copy of the item, exactly the
     * cases the design named.
     *
     * <p>No-held-item: nothing happens. Player: drops through the vanilla {@code drop}, which
     * respects creative players (they cannot lose items) and produces a proper pickup delay.
     * Multi-hand: the offhand is untouched by design. Dead: unreachable — the sweep returns before
     * this for anything dead or dying. Immune: invulnerable entities never accumulated the stacks
     * in the first place (hits on them were rejected upstream), and a player in creative or
     * spectator is skipped here explicitly. Duplication: the slot is emptied on the server in the
     * same expression that spawns the ItemEntity, and mobs with an {@code ItemEntity}-safe drop are
     * handled by spawning the entity directly — equipment is never re-rolled, so no loot-table
     * second copy can appear.
     */
    private static void slipMainhand(ServerLevel level, LivingEntity target) {
        ItemStack held = target.getMainHandItem();
        if (held.isEmpty()) return;

        if (target instanceof Player player) {
            if (player.isCreative() || player.isSpectator() || player.isInvulnerable()) return;
            player.drop(held.copy(), true, false);
            player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            level.playSound(null, target.getX(), target.getY(), target.getZ(),
                    SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.PLAYERS, 0.7f, 0.8f);
        } else if (target instanceof net.minecraft.world.entity.Mob mob) {
            // Mobs re-equip from their own inventory on the next tick if they still have gear, which
            // is honest behaviour — the slip cost them the item in hand, not their whole kit.
            ItemEntity drop = new ItemEntity(level, mob.getX(), mob.getEyeY(), mob.getZ(), held.copy());
            drop.setDefaultPickUpDelay();
            if (level.addFreshEntity(drop)) {
                mob.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                level.playSound(null, target.getX(), target.getY(), target.getZ(),
                        SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.PLAYERS, 0.7f, 0.8f);
            }
        }
    }
}
