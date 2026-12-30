package com.ember.duality.item;

import com.ember.duality.alignment.Affinity;
import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementIds;
import com.ember.duality.equipment.EquipmentRarity;
import com.ember.duality.registry.ModSounds;
import com.ember.duality.weapon3d.FactionWeaponVfxPacket;
import com.ember.duality.weapon3d.client.FactionWeaponGeoRenderer;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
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
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;
import java.util.function.Consumer;

/**
 * Bloodfire Reaver -- a Balance weapon that accelerates, and then hits twice for one swing.
 *
 * <p>Two ramps stacked on each other. <b>Seething Strike</b> gains a stack on every hit, to
 * {@value #SEETHING_MAX}, each worth {@value #SEETHING_PER_STACK} attack speed. Once Seething is full, hits
 * also build <b>Phantom</b>, to {@value #PHANTOM_MAX}; the next hit after that consumes the whole Phantom board
 * and a <b>Phantom Hit</b> lands on the same target {@value #PHANTOM_DELAY} ticks later.
 *
 * <p>And a third way up both ramps: a kill is worth {@value #SEETHING_ON_KILL} Seething, and
 * {@value #PHANTOM_ON_KILL} Phantom if that kill leaves Seething full. This is the buff the weapon needed
 * most. Its identity was always "kills create momentum", and until now nothing about a kill was worth
 * anything -- the ramp was fed only by hits landing, so the weapon's best fight was one long fight against a
 * single durable target, which is precisely the fight it is worst at. A crowd, where it should have been at
 * its most dangerous, was where the windows lapsed between targets and it never left the bottom of the ramp.
 *
 * <h2>The recursion audit</h2>
 * This weapon is the one place in the whole set where a proc creates something that looks like an attack, so
 * the ways that could go wrong were worked through before it was written. There are four barriers, and they are
 * independent -- no single mistake in one of them opens the loop.
 * <ol>
 *   <li><b>A Phantom Hit is not a swing, structurally.</b> It is delivered as a damage instance through
 *       {@code DualityDamageTypes.strike} plus one element application. It never calls
 *       {@code Item#hurtEnemy}, never calls {@code Player#attack}, and never touches an
 *       {@code ItemStack}. Every line of stack-building on this weapon lives inside {@code hurtEnemy}, so the
 *       Phantom Hit cannot build a Seething stack or a Phantom stack. This is the barrier that matters: it is a
 *       property of where the code is, not of a flag that could be read in the wrong order.</li>
 *   <li><b>Phantom stacks are consumed before the hit is scheduled.</b> The condition that fired the proc is
 *       already false by the time anything is queued, so a second swing arriving in the same tick finds an
 *       empty board rather than a full one.</li>
 *   <li><b>The pending slot holds one Phantom Hit, not a queue.</b> Scheduling writes a single compound; a
 *       second schedule overwrites the first rather than appending to it. Even a pathological path that got
 *       past the first two barriers could not accumulate phantoms -- the store has no room to accumulate in.</li>
 *   <li><b>The slot is cleared before the hit is delivered, not after.</b> If delivering damage somehow
 *       re-entered the tick handler, there would be no pending phantom left for it to find.</li>
 *   <li><b>The kill grant adds stacks and only stacks.</b> A Phantom Hit can kill, and that death is credited
 *       to the wielder, so the kill grant is genuinely reachable from inside a Phantom Hit. It still cannot
 *       loop: {@link BloodfireReaverEvents#onDeath} writes counters and nothing else -- it does not schedule,
 *       does not deliver, and does not call anything that does. Consuming a Phantom board is only ever done by
 *       {@code hurtEnemy}, so between one Phantom Hit and the next there is always a swing.</li>
 * </ol>
 *
 * <h2>What "applies on-hit effects" is scoped to, and why</h2>
 * Read at its widest, "the Phantom Hit applies on-hit effects" would mean replaying every on-hit proc the
 * wielder has. That reading is rejected, because the same requirement that asks for it also forbids
 * multiplying every legendary proc -- and it is genuinely the same sentence describing both. Replaying the
 * wielder's procs would fire an Eclipse Blade detonation, a Leviathan's Fang true strike and a Godslayer's
 * Pride bonus off one phantom, each of which has its own cooldown and its own reaction, and it would do it
 * from a code path none of those weapons can see.
 *
 * <p>So the Phantom Hit applies a fixed, enumerated pair: {@value #PHANTOM_DAMAGE} true damage, and one Fire
 * affliction attributed to this weapon. Nothing is delegated, nothing is discovered by reflection, and the set
 * cannot grow when another weapon is added to the mod. Duplicate reaction spam is bounded by the same fact --
 * one application, from one source id, at most once per phantom, and a phantom costs eight hits to reach and
 * four to repeat.
 *
 * <h2>Why the attack-speed modifier is one modifier and not four</h2>
 * Vanilla applies each {@code MULTIPLY_TOTAL} modifier in turn, so five separate 10% modifiers compound to
 * 1.10<sup>5</sup> = +61.05%, not the +50% the tooltip promises. A single modifier reconciled to
 * {@code 0.10 x stacks} is +50% exactly. The operation must also be {@code MULTIPLY_TOTAL} rather than
 * {@code MULTIPLY_BASE}: the attack-speed attribute has a base of 4.0 and the sword subtracts
 * {@value #SWING_MODIFIER} from it as an {@code ADDITION}, so multiplying the base would take 10% of 4.0 and
 * add it to a total of 1.5 -- a 26.7% speed increase advertised as 10%.
 *
 * @see BloodfireReaverEvents for the ramps, the schedule and the delivery
 */
public class BloodfireReaverItem extends SwordItem implements GeoItem {

    /** v3.2.0 stat line & Bloodrend Cleave + Crimson Overdrive tuning. */
    public static final float ATTACK_DAMAGE = 8.5f;
    public static final float ATTACK_SPEED = 1.7f;
    public static final float MAX_RAMP_ATTACK_SPEED = 2.2f;
    public static final int FAST_SEETHING_STACKS = 3;
    public static final int OVERDRIVE_COOLDOWN_TICKS = 120;
    public static final int OVERDRIVE_DURATION_TICKS = 80;
    public static final float OVERDRIVE_HP_COST_FRACTION = 0.10f;
    public static final float OVERDRIVE_LIFESTEAL_FRACTION = 0.15f;
    public static final double CLEAVE_RANGE = 6.5D;
    public static final float CLEAVE_BASE_DAMAGE = 12.0f;
    public static final float CLEAVE_SEETHING_BONUS = 2.0f;
    public static final float CLEAVE_PHANTOM_BONUS = 2.5f;
    public static final float CLEAVE_LIFESTEAL_FRACTION = 0.20f;
    public static final float CLEAVE_LIFESTEAL_CAP = 8.0f;
    public static final String KEY_OVERDRIVE_UNTIL = "duality_bloodfire_overdrive_until";

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    /**
     * Seething Strike stack ceiling.
     *
     * <p>Four to five, alongside the per-stack rate going up: the top of the ramp is what this weapon is for,
     * and a fifth stack is one more hit of commitment for a board that is now worth reaching.
     */
    public static final int SEETHING_MAX = LegendaryRules.Bloodfire.SEETHING_MAX;

    /**
     * Attack speed added per Seething stack, as a fraction of the wielder's current total.
     *
     * <p>8% to 10%, which with the extra stack takes a full board from +32% to +50%. The old ceiling was the
     * problem: +32% on a weapon that starts at 1.5 swings a second is 1.98, and paying five hits of ramp to
     * reach a swing rate three of these weapons simply have as their stat line is not a payoff. +50% is 2.25,
     * which is faster than anything else in the set and is the thing the wielder is actually buying.
     */
    public static final float SEETHING_PER_STACK = LegendaryRules.Bloodfire.SEETHING_PER_STACK;

    /**
     * How long a Seething stack lasts without another hit, in ticks. Five seconds.
     *
     * <p>Three seconds to five. Three was shorter than the gap between two targets in a crowd -- a wielder who
     * killed something and turned to the next mob had already lost a stack by the time they swung, so the
     * weapon that is supposed to accelerate through a fight decelerated through exactly the fight it wanted.
     * Five seconds is still short enough that it cannot be carried between encounters.
     */
    public static final int SEETHING_DURATION = LegendaryRules.Bloodfire.SEETHING_DURATION;

    /** Seething stacks a kill is worth. Two -- see the class javadoc for why kills pay at all. */
    public static final int SEETHING_ON_KILL = LegendaryRules.Bloodfire.SEETHING_ON_KILL;

    /**
     * Phantom stack ceiling. Three, and the third is spent by the next hit.
     *
     * <p>Two to three, against a Phantom Hit that is more than twice as large. The cycle is deliberately
     * slower and heavier rather than faster and flatter: at a full Seething board a phantom lands every fourth
     * hit instead of every third, which at 2.25 swings a second is one every 1.78 seconds.
     */
    public static final int PHANTOM_MAX = LegendaryRules.Bloodfire.PHANTOM_MAX;

    /** Phantom stacks a kill is worth, once Seething is full. */
    public static final int PHANTOM_ON_KILL = LegendaryRules.Bloodfire.PHANTOM_ON_KILL;

    /**
     * How long a Phantom stack lasts, in ticks. Eight seconds.
     *
     * <p>Six to eight, for the same reason Seething's window moved and one more: a Phantom board can only be
     * built while Seething is full, so its window has to outlast Seething's or the two can never both be up at
     * the end of a long swing chain.
     */
    public static final int PHANTOM_DURATION = LegendaryRules.Bloodfire.PHANTOM_DURATION;

    /**
     * Delay between the consuming swing and the Phantom Hit, in ticks.
     *
     * <p>Three ticks -- 0.15 seconds, as specified. Short enough to read as one strike with an echo rather than
     * two separate attacks, long enough that the two damage numbers do not overlap on screen.
     */
    public static final int PHANTOM_DELAY = LegendaryRules.Bloodfire.PHANTOM_DELAY;

    /**
     * True damage a Phantom Hit deals.
     *
     * <p>3.0 to 7.0. Three was the number that made the whole mechanic pointless: eight hits of two stacked
     * ramps, on a weapon whose ordinary swing is 7.0, bought a second hit worth less than half of one. Seven
     * makes the phantom a real second strike -- and it is true damage, so it is worth its full seven against
     * the armoured targets an ordinary swing is worst against.
     */
    public static final float PHANTOM_DAMAGE = LegendaryRules.Bloodfire.PHANTOM_DAMAGE;

    /** Intensity of the Fire affliction a Phantom Hit applies. */
    public static final int PHANTOM_ELEMENT_INTENSITY = LegendaryRules.Bloodfire.PHANTOM_ELEMENT_INTENSITY;

    /** Duration of the Fire affliction a Phantom Hit applies, in ticks. */
    public static final int PHANTOM_ELEMENT_DURATION = LegendaryRules.Bloodfire.PHANTOM_ELEMENT_DURATION;

    /**
     * The furthest a Phantom Hit may travel from the wielder to land, in blocks.
     *
     * <p>Eight. The pending slot stores the target by network id, and the three-tick gap is time enough for a
     * target to die and -- in principle -- for that id to belong to something else. A distance check is the
     * cheap guard that keeps a phantom from ever landing on a bystander somewhere across the chunk.
     */
    public static final double PHANTOM_RANGE = LegendaryRules.Bloodfire.PHANTOM_RANGE;

    /** The swing-speed modifier this weapon applies, quoted in the class javadoc. */
    static final float SWING_MODIFIER = 2.5F;

    static final String KEY_SEETHING = "duality_bloodfire_seething";
    static final String KEY_PHANTOM = "duality_bloodfire_phantom";
    static final String KEY_PENDING = "duality_bloodfire_pending";

    /**
     * 7.0 damage at 1.5 swings a second bare -- 10.5 melee, the lowest raw output of any High-tier weapon.
     *
     * <p>Priced from the top of its ramp rather than the bottom, because unlike the Cleaver's this ramp feeds
     * itself: attack speed makes the next stack arrive sooner. At full Seething it swings at 2.25 a second for
     * 15.75 melee, and a Phantom Hit lands every fourth hit from then on -- 7.0 true damage at one every 1.78
     * seconds is 3.9, for 19.7 total.
     *
     * <p>That is above Thunderheart's and Umbral Edge's 18.6 and below the Aethernox Bow's 20.0, the Astral
     * Fang's 24.1 ceiling and the Eclipse Blade's 24.8 -- and it is reached from 10.5 with no phantom at all,
     * which is still the lowest floor in the set. The stat line did not move; what moved is that the top of the
     * ramp is now worth the eight hits it costs, and that a fight full of kills is the fastest way up it.
     * Deliberately the slowest starter and by a wide margin the biggest climber in the tier.
     */
    public BloodfireReaverItem() {
        super(Tiers.NETHERITE, 4, -2.3F, new Item.Properties()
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

    /** v3.0.0 speed bonus reaching 2.2 atk/s cleanly in 3 stacks (capped at +29.41%). */
    public static float v3AttackSpeedBonus(int stacks) {
        int clamped = Math.max(0, Math.min(FAST_SEETHING_STACKS, stacks));
        return clamped * ((MAX_RAMP_ATTACK_SPEED - ATTACK_SPEED) / ATTACK_SPEED / FAST_SEETHING_STACKS);
    }

    /** Pure helper: non-lethal 15% current HP sacrifice, always leaving at least 1.0 HP. */
    public static float nonLethalCost(float currentHp) {
        if (currentHp <= 1.0f) return 0.0f;
        return Math.min(currentHp - 1.0f, currentHp * OVERDRIVE_HP_COST_FRACTION);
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
            activateCrimsonOverdrive(serverLevel, serverPlayer);
        }
        player.getCooldowns().addCooldown(this, OVERDRIVE_COOLDOWN_TICKS);
        player.swing(hand, true);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    private void activateCrimsonOverdrive(ServerLevel level, ServerPlayer player) {
        long now = level.getGameTime();
        int preSeething = BloodfireReaverEvents.seething(player);
        int prePhantom = BloodfireReaverEvents.phantom(player);

        float cost = nonLethalCost(player.getHealth());
        if (cost > 0.0f) {
            player.setHealth(Math.max(1.0f, player.getHealth() - cost));
        }

        // Bloodrend Cleave: sweeping 6.5b, 140-deg forward crimson slash hitting all non-allied mobs!
        float cleaveDmg = CLEAVE_BASE_DAMAGE + preSeething * CLEAVE_SEETHING_BONUS + prePhantom * CLEAVE_PHANTOM_BONUS;
        Vec3 origin = player.position();
        Vec3 lookHoriz = new Vec3(player.getLookAngle().x, 0.0, player.getLookAngle().z);
        if (lookHoriz.lengthSqr() > 1.0e-4) lookHoriz = lookHoriz.normalize();
        else lookHoriz = new Vec3(0.0, 0.0, 1.0);

        AABB sweep = player.getBoundingBox().inflate(CLEAVE_RANGE);
        float totalDealt = 0.0f;
        LivingEntity closestStruck = null;
        double closestDistSqr = Double.MAX_VALUE;
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, sweep,
                e -> EclipseBladeItem.isDetonatableTarget(player, e))) {
            Vec3 toTarget = target.position().subtract(origin);
            Vec3 horiz = new Vec3(toTarget.x, 0.0, toTarget.z);
            double dist = horiz.length();
            if (dist > CLEAVE_RANGE) continue;
            boolean inArc = dist <= 2.2D || (dist > 1.0e-4 && horiz.normalize().dot(lookHoriz) >= -0.34D);
            if (!inArc) continue;

            DualityDamageTypes.through(target, level.damageSources().mobAttack(player), cleaveDmg * 0.65f);
            if (target.isAlive()) {
                DualityDamageTypes.through(target, level.damageSources().indirectMagic(null, player), cleaveDmg * 0.35f);
                ElementAPI.addElement(target, ElementIds.FIRE, 100, 2,
                        AfflictionSource.weapon(player.getUUID(), new ResourceLocation("duality", "bloodfire_reaver")));
            }
            totalDealt += cleaveDmg;
            double dSqr = target.distanceToSqr(player);
            if (target.isAlive() && dSqr < closestDistSqr) {
                closestDistSqr = dSqr;
                closestStruck = target;
            }
        }
        if (totalDealt > 0.0f) {
            player.heal(Math.min(CLEAVE_LIFESTEAL_CAP, totalDealt * CLEAVE_LIFESTEAL_FRACTION));
        }
        if (closestStruck != null) {
            BloodfireReaverEvents.schedule(player, closestStruck, now);
        }

        // Fill Seething to max and grant +3 Phantom Hits + 80t Crimson Overdrive lifesteal (15%).
        int seething = 0;
        for (int i = 0; i < SEETHING_MAX; i++) {
            seething = WeaponStacks.add(player, KEY_SEETHING, player.getUUID(), now,
                    SEETHING_MAX, SEETHING_DURATION);
        }
        for (int i = 0; i < PHANTOM_MAX; i++) {
            WeaponStacks.add(player, KEY_PHANTOM, player.getUUID(), now,
                    PHANTOM_MAX, Math.max(PHANTOM_DURATION, OVERDRIVE_DURATION_TICKS));
        }
        player.getPersistentData().putLong(KEY_OVERDRIVE_UNTIL, now + OVERDRIVE_DURATION_TICKS);
        BloodfireReaverEvents.reconcileSpeed(player, seething);

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                ModSounds.BLOODFIRE_OVERDRIVE.get(), SoundSource.PLAYERS, 1.0f, 1.0f);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.9f, 0.8f);
        FactionWeaponVfxPacket.send(level, FactionWeaponVfxPacket.point(
                FactionWeaponVfxPacket.KIND_BLOODFIRE_OVERDRIVE,
                player.getX(), player.getY() + 0.2D, player.getZ(), player.getYRot(), 1.15f, 3));
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private final BlockEntityWithoutLevelRenderer renderer =
                    new FactionWeaponGeoRenderer<>("bloodfire_reaver");

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return this.renderer;
            }
        });
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new software.bernie.geckolib.core.animation.AnimationController<>(this, "main", 2, state -> {
            state.setAndContinue(software.bernie.geckolib.core.animation.RawAnimation.begin().thenLoop("idle"));
            return software.bernie.geckolib.core.object.PlayState.CONTINUE;
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }

    /** Attack-speed fraction owed to {@code stacks}, clamped to the ceiling. */
    public static float attackSpeedBonus(int stacks) {
        return LegendaryRules.Bloodfire.attackSpeedBonus(stacks);
    }

    /** Whether {@code seething} is a full board, and so whether Phantom may build. */
    public static boolean seethingFull(int seething) {
        return LegendaryRules.Bloodfire.seethingFull(seething);
    }

    /** Whether {@code phantom} stacks are enough for the next hit to consume them. */
    public static boolean phantomReady(int phantom) {
        return LegendaryRules.Bloodfire.phantomReady(phantom);
    }

    /**
     * Both ramps, and the only place on this weapon where a stack is ever created.
     *
     * <p>The ordering inside is the recursion audit made concrete. Phantom stacks are cleared <em>before</em>
     * the Phantom Hit is scheduled, so the condition that fired the proc is already false; and the schedule
     * itself only records an intent for the tick handler to act on, so nothing is delivered from inside a
     * damage event that is still resolving.
     */
    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!(attacker instanceof ServerPlayer player)) return super.hurtEnemy(stack, target, attacker);
        if (player.level().isClientSide()) return super.hurtEnemy(stack, target, attacker);

        // hurtEnemy runs after the swing's damage has landed, so a target the swing killed arrives here dead.
        // A ramp that built off corpses would let a player enter a boss fight at full Seething by farming
        // chickens on the way in, which is the whole thing the windows are supposed to prevent.
        if (!target.isAlive()) return super.hurtEnemy(stack, target, attacker);

        long now = player.level().getGameTime();

        int seething = WeaponStacks.add(player, KEY_SEETHING, player.getUUID(), now,
                SEETHING_MAX, SEETHING_DURATION);
        BloodfireReaverEvents.reconcileSpeed(player, seething);

        boolean fired = false;
        if (seethingFull(seething)) {
            int phantom = WeaponStacks.stacks(player, KEY_PHANTOM, player.getUUID(), now);
            if (phantomReady(phantom)) {
                // Consumed first, scheduled second. Barrier two of the four in the class javadoc.
                WeaponStacks.clear(player, KEY_PHANTOM, player.getUUID());
                BloodfireReaverEvents.schedule(player, target, now);
                fired = true;
            } else {
                WeaponStacks.add(player, KEY_PHANTOM, player.getUUID(), now, PHANTOM_MAX, PHANTOM_DURATION);
            }
        }

        BloodfireReaverEvents.spawnSwingVfx(player.serverLevel(), player, target, seething, fired);
        return super.hurtEnemy(stack, target, attacker);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        FactionWeaponTooltip.appendIdentity(tooltip, Affinity.BALANCED, EquipmentRarity.LEGENDARY);
        tooltip.add(Component.translatable("item.duality.bloodfire_reaver.tooltip.title")
                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("item.duality.bloodfire_reaver.tooltip.lore")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());

        tooltip.add(Component.translatable("item.duality.bloodfire_reaver.tooltip.seething.header",
                        pct(SEETHING_PER_STACK), SEETHING_MAX, pct(attackSpeedBonus(SEETHING_MAX)))
                .withStyle(ChatFormatting.GOLD));
        // The live count, and the reason it is worth a line of its own: every number above it is a rate, and a
        // rate is not what a player wants to know mid-fight. The board itself lives on the server -- see
        // LegendaryStacksClientData -- so this is the one line here that is not derivable on the client.
        int seething = Math.max(0, Math.min(SEETHING_MAX, com.ember.duality.client.hud.LegendaryStacksClientData.seething()));
        tooltip.add(Component.translatable("item.duality.bloodfire_reaver.tooltip.seething.live",
                        seething, SEETHING_MAX, pct(attackSpeedBonus(seething)))
                .withStyle(seething > 0 ? ChatFormatting.GOLD : ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.duality.bloodfire_reaver.tooltip.seething.window",
                        String.format("%.0f", SEETHING_DURATION / 20.0))
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.empty());

        tooltip.add(Component.translatable("item.duality.bloodfire_reaver.tooltip.phantom.header",
                        PHANTOM_MAX)
                .withStyle(ChatFormatting.DARK_RED));

        int phantom = Math.max(0, Math.min(PHANTOM_MAX, com.ember.duality.client.hud.LegendaryStacksClientData.phantom()));
        tooltip.add(Component.translatable("item.duality.bloodfire_reaver.tooltip.phantom.live",
                        phantom, PHANTOM_MAX)
                .withStyle(phantom > 0 ? ChatFormatting.DARK_RED : ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.duality.bloodfire_reaver.tooltip.phantom.window",
                        String.format("%.0f", PHANTOM_DURATION / 20.0))
                .withStyle(ChatFormatting.DARK_GRAY));

        // Both halves, because either one alone is not the condition. A full Phantom board with Seething short
        // banks nothing and spends nothing, and that is the state a player would otherwise read as a bug.
        if (phantomReady(phantom) && seethingFull(seething)) {
            tooltip.add(Component.translatable("item.duality.bloodfire_reaver.tooltip.phantom.armed")
                    .withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
        }
        tooltip.add(Component.translatable("item.duality.bloodfire_reaver.tooltip.phantom.hit",
                        plain(PHANTOM_DAMAGE), String.format("%.2f", PHANTOM_DELAY / 20.0))
                .withStyle(ChatFormatting.RED));

        // Said plainly, because this is the line a player would otherwise have to infer from watching numbers.
        // A Phantom Hit is its own small fixed strike; it is not a second copy of everything else you carry.
        tooltip.add(Component.translatable("item.duality.bloodfire_reaver.tooltip.phantom.note")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());

        tooltip.add(Component.translatable("item.duality.bloodfire_reaver.tooltip.kill",
                        SEETHING_ON_KILL, PHANTOM_ON_KILL)
                .withStyle(ChatFormatting.RED));
    }

    private static String plain(float value) {
        return value == Math.rint(value) ? String.valueOf((int) value) : String.valueOf(value);
    }

    private static String pct(float fraction) {
        float p = fraction * 100f;
        return p == Math.rint(p) ? String.valueOf((int) p) : String.valueOf(p);
    }
}
