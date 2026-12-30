package com.ember.duality.item;

import com.ember.duality.Duality;
import com.ember.duality.combatfeel.CombatFeelEvents;
import com.ember.duality.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/**
 * Brace: earning stacks by being hit, turning them into attribute modifiers, and taking them off again.
 *
 * <p>The lifecycle problem here is the same one the Abyssal Cleaver has and the mirror image of it. There, the
 * weapon could add a stack and nothing could remove one; here the weapon is not even involved in adding them,
 * and the modifiers are on the wielder rather than on a mob -- which means a leak does not wander off and
 * despawn, it follows the player forever. So the modifiers are reconciled from the stack count on a tick and
 * are never adjusted anywhere else.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class EverguardEvents {

    /**
     * How often the modifiers are brought in line, in ticks.
     *
     * <p>Five. Faster than the Cleaver's ten because this board is worth something on the very next hit taken
     * and a quarter-second of stale armour during a fight is a real difference, where a mob's armour coming
     * back half a second late is not.
     */
    private static final int INTERVAL = 5;

    private static final UUID ARMOR_ID = UUID.fromString("5e18c2b7-0d4a-4f31-9c76-2ab4e5d70f19");
    private static final UUID TOUGHNESS_ID = UUID.fromString("8a37f61d-4c92-4b58-83e0-16d9c4a2be75");
    private static final UUID KNOCKBACK_ID = UUID.fromString("b2d90ec4-7f16-4a83-95cb-3e0d84f1a6c2");

    private static final String ARMOR_NAME = "Everguard brace armor";
    private static final String TOUGHNESS_NAME = "Everguard brace toughness";
    private static final String KNOCKBACK_NAME = "Everguard brace knockback";

    private EverguardEvents() {
    }

    /** The Everguard this player is holding, or empty. Main hand wins and the search stops there. */
    public static ItemStack held(Player player) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.getItem() instanceof EverguardItem) return stack;
        }
        return ItemStack.EMPTY;
    }

    /** Brace stacks {@code player} currently holds, after expiry. */
    public static int stacks(Player player) {
        return WeaponStacks.stacks(player, EverguardItem.KEY_BRACE, player.getUUID(),
                player.level().getGameTime());
    }

    // ------------------------------------------------------------------
    // Earning
    // ------------------------------------------------------------------

    /**
     * One stack per hit taken.
     *
     * <p>{@code LivingDamageEvent} rather than {@code LivingHurtEvent}, so the stack a hit grants cannot
     * mitigate that same hit. Forge fires the hurt event before armour is applied; adding the modifier there
     * would have meant the first blow of a fight was partly defended by the buff it was in the middle of
     * creating, which is not what "each time you are hit, gain" describes and is impossible to reason about
     * from in-game.
     */
    @SubscribeEvent
    public static void onDamage(LivingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        // No stacks from the void or from /kill. Nothing this weapon does can matter to either, and awarding a
        // defensive stack for damage that is defined as unsurvivable is noise in the store at best.
        if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;

        if (held(player).isEmpty()) return;

        // v3.0.0: Keep Brace alive 200t even without The Call of God equipped.
        CombatState.markDamage(player);

        long now = player.level().getGameTime();
        int before = stacks(player);
        int after = WeaponStacks.add(player, EverguardItem.KEY_BRACE, player.getUUID(), now,
                EverguardItem.MAX_STACKS, EverguardItem.STACK_DURATION);

        // Applied here as well as on the tick handler so the new stack is live for the next incoming hit
        // rather than up to a quarter-second later. The handler exists to take them away, which nothing on
        // this path can do.
        reconcile(player, after);

        spawnBraceVfx(player.serverLevel(), player, after);
        if (after >= EverguardItem.MAX_STACKS && before < EverguardItem.MAX_STACKS) {
            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                    ModSounds.EVERGUARD_BRACE.get(), SoundSource.PLAYERS, 0.8f, 0.9f);
        }
    }

    /** A plate of light per stack -- the adaptive armour, read as a count rather than as a glow. */
    private static void spawnBraceVfx(ServerLevel level, ServerPlayer player, int stacks) {
        for (int i = 0; i < stacks; i++) {
            double a = Math.PI * 2 * i / EverguardItem.MAX_STACKS;
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                    player.getX() + Math.cos(a) * 0.6,
                    player.getY() + 1.1,
                    player.getZ() + Math.sin(a) * 0.6,
                    2, 0.03, 0.06, 0.03, 0.01);
        }
        if (stacks >= EverguardItem.MAX_STACKS) {
            level.sendParticles(ParticleTypes.END_ROD,
                    player.getX(), player.getY() + 1.0, player.getZ(),
                    6, 0.35, 0.4, 0.35, 0.01);
        }
    }

    // ------------------------------------------------------------------
    // The parry
    // ------------------------------------------------------------------

    /**
     * A perfect parry banks {@link EverguardItem#PARRY_STACKS} Brace while the weapon is held, in either hand.
     *
     * <p>This is the only way a parry builds Brace. A fully negated hit never reaches the
     * {@code LivingDamageEvent} the ramp feeds on, so without this listener a parry would be worth less to this
     * weapon than standing still and taking the swing -- the one inversion a defensive Balance weapon cannot
     * carry. The grant goes through the same {@link WeaponStacks#add} the ramp uses, so the cap and the window
     * refresh apply, and the board still clears on combat end exactly as before.
     *
     * <p>Subscribed to the parry event rather than to {@code ShieldBlockEvent}: the window rule is A1's to
     * decide, and this weapon reacts to the verdict instead of re-deriving it.
     */
    @SubscribeEvent
    public static void onPerfectParry(CombatFeelEvents.PerfectParryTriggered event) {
        if (!(event.getContext().getPlayer() instanceof ServerPlayer player)) return;
        if (held(player).isEmpty()) return;   // either hand, matching the ramp's own retention rule

        CombatState.markCombat(player);

        long now = player.level().getGameTime();
        int before = stacks(player);
        int after = before;
        for (int i = 0; i < EverguardItem.PARRY_STACKS; i++) {
            after = WeaponStacks.add(player, EverguardItem.KEY_BRACE, player.getUUID(), now,
                    EverguardItem.MAX_STACKS, EverguardItem.STACK_DURATION);
        }

        // Same shape as onDamage: live immediately for the next hit, the board legible as plates, and the
        // full-board tell fired once on the transition -- at a higher pitch than the hit-eaten one, so a
        // parry-built board is audible as a different event from a chewed-through one.
        reconcile(player, after);
        spawnBraceVfx(player.serverLevel(), player, after);
        if (after >= EverguardItem.MAX_STACKS && before < EverguardItem.MAX_STACKS) {
            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                    ModSounds.EVERGUARD_BRACE.get(), SoundSource.PLAYERS, 0.8f, 1.1f);
        }
    }

    // ------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;
        if (player.tickCount % INTERVAL != 0) return;

        boolean holding = !held(player).isEmpty();

        // Reset on combat end, and on putting the weapon away. Both clear the store rather than only dropping
        // the modifiers, so a player who leaves a fight at five stacks and re-enters one starts from zero as
        // the specification asks, instead of finding a full board waiting for them.
        if (!holding || !CombatState.inCombat(player, EverguardItem.BRACE_COMBAT_WINDOW)) {
            if (stacks(player) > 0) {
                WeaponStacks.clear(player, EverguardItem.KEY_BRACE, player.getUUID());
            }
            reconcile(player, 0);
            return;
        }

        reconcile(player, stacks(player));
    }

    /**
     * Bring all three modifiers in line with {@code stacks}.
     *
     * <p>Idempotent, and it has to be: it runs several times a second forever. A modifier already sitting at
     * the desired amount is left alone rather than removed and re-added, because re-adding is a full
     * recalculation of the attribute and doing that to three attributes five times a second on every player
     * holding the weapon is a cost with nothing to show for it.
     */
    static void reconcile(Player player, int stacks) {
        double fraction = EverguardItem.bonusFraction(stacks);

        // Armour and toughness are percentages of the total, because a player's base for both is 0 and the
        // real value arrives as ADDITION modifiers from worn equipment.
        apply(player, Attributes.ARMOR, ARMOR_ID, ARMOR_NAME, fraction,
                AttributeModifier.Operation.MULTIPLY_TOTAL);
        apply(player, Attributes.ARMOR_TOUGHNESS, TOUGHNESS_ID, TOUGHNESS_NAME, fraction,
                AttributeModifier.Operation.MULTIPLY_TOTAL);

        // Knockback resistance is an addition, because a player's is 0.0 and a percentage of 0.0 is 0.0 no
        // matter how many stacks are on the board. The attribute is already a 0-to-1 fraction, so adding
        // 0.08 per stack is the 8% per stack the tooltip states.
        apply(player, Attributes.KNOCKBACK_RESISTANCE, KNOCKBACK_ID, KNOCKBACK_NAME, fraction,
                AttributeModifier.Operation.ADDITION);
    }

    private static void apply(Player player, Attribute attribute, UUID id, String name,
                              double amount, AttributeModifier.Operation operation) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;

        AttributeModifier existing = instance.getModifier(id);

        if (amount <= 0.0) {
            if (existing != null) instance.removeModifier(id);
            return;
        }
        if (existing != null) {
            if (Double.compare(existing.getAmount(), amount) == 0) return;
            instance.removeModifier(id);
        }
        instance.addTransientModifier(new AttributeModifier(id, name, amount, operation));
    }
}
