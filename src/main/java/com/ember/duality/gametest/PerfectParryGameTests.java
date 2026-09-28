package com.ember.duality.gametest;

import com.ember.duality.Duality;
import com.ember.duality.capability.DualityCapability;
import com.ember.duality.item.EverguardEvents;
import com.ember.duality.item.VoidforgedAegisEvents;
import com.ember.duality.registry.ModItems;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The todo.md "In game" verification bullets for Phase A (Active Defense), driven on the real
 * headless server instead of the owner's hands: a real shield raise through the vanilla use-item
 * pipeline, a real {@code hurt()} through the vanilla block pipeline, and the verdicts read back
 * from the same observable tells a player would see — health preserved, the attacker staggered,
 * the gauge pulled, Brace and Void Ward banked.
 *
 * <p>What these tests deliberately do NOT claim: the feel bullets (the flash reading as earned,
 * Everguard and Aegis reading as different hands, an elite fight staying elite) stay with the
 * owner — those are judgments, not behaviors.
 */
@GameTestHolder(Duality.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PerfectParryGameTests {

    private static final String TEMPLATE = "empty";

    /**
     * A raise at the test's tick 0 is hit at tick 8: past vanilla's 5-tick use gate, inside the
     * 11-tick window. Late-block tests wait 20 — outside the window but still a working block.
     */
    private static final int PARRY_HIT_AT = 8;
    private static final int LATE_HIT_AT = 20;

    // ----------------------------------------------------------------------------------------------------
    // A1: the verb itself
    // ----------------------------------------------------------------------------------------------------

    @GameTest(template = TEMPLATE, timeoutTicks = 100)
    public static void aParryNegatesAMeleeSwingAndStaggersTheAttacker(GameTestHelper helper) {
        GametestPlayers.Connected connected = null;
        Zombie attacker = null;
        boolean[] scheduled = {false};
        try {
            connected = GametestPlayers.connected(helper, false);
            ServerPlayer player = connected.player;
            attacker = frontZombie(helper, player);
            raiseVanillaShield(player, InteractionHand.MAIN_HAND);

            final ServerPlayer defender = player;
            final Zombie swung = attacker;
            scheduled[0] = true;
            helper.runAfterDelay(PARRY_HIT_AT, () -> {
                boolean landed = defender.hurt(
                        defender.damageSources().mobAttack(swung), 6.0f);
                GametestPlayers.check(defender.getHealth() == 20.0f, helper,
                        "a parry must fully negate the swing - health read "
                                + defender.getHealth() + ", hurt returned " + landed
                                + ", blocking " + defender.isBlocking());
                GametestPlayers.check(swung.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), helper,
                        "the parried attacker must carry the stagger slow - it is the parry's"
                                + " visible tell, and without it a parry is indistinguishable"
                                + " from a vanilla block");
                GametestPlayers.remove(swung);
                GametestPlayers.remove(defender);
                helper.succeed();
            });
        } finally {
            if (!scheduled[0]) {
                GametestPlayers.remove(attacker);
                if (connected != null) GametestPlayers.remove(connected.player);
            }
        }
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100)
    public static void aLateBlockIsAVanillaBlockNotAParry(GameTestHelper helper) {
        GametestPlayers.Connected connected = null;
        Zombie attacker = null;
        boolean[] scheduled = {false};
        try {
            connected = GametestPlayers.connected(helper, false);
            ServerPlayer player = connected.player;
            attacker = frontZombie(helper, player);
            raiseVanillaShield(player, InteractionHand.MAIN_HAND);

            final ServerPlayer defender = player;
            final Zombie swung = attacker;
            scheduled[0] = true;
            helper.runAfterDelay(LATE_HIT_AT, () -> {
                defender.hurt(defender.damageSources().mobAttack(swung), 6.0f);
                GametestPlayers.check(defender.getHealth() == 20.0f, helper,
                        "vanilla's block still protects a held shield - a late raise must"
                                + " block, not fail");
                GametestPlayers.check(!swung.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), helper,
                        "a block raised outside the window must not stagger the attacker -"
                                + " that payout is the parry's alone");
                GametestPlayers.remove(swung);
                GametestPlayers.remove(defender);
                helper.succeed();
            });
        } finally {
            if (!scheduled[0]) {
                GametestPlayers.remove(attacker);
                if (connected != null) GametestPlayers.remove(connected.player);
            }
        }
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100)
    public static void aParryCatchesAProjectileToo(GameTestHelper helper) {
        GametestPlayers.Connected connected = null;
        Zombie shooter = null;
        Arrow arrow = null;
        boolean[] scheduled = {false};
        try {
            connected = GametestPlayers.connected(helper, false);
            ServerPlayer player = connected.player;
            ServerLevel level = helper.getLevel();
            // The real arrow entity, in front of the defender (its position is the damage
            // source's vector, which the block-direction check reads), its owner a living
            // attacker the stagger can land on.
            shooter = frontZombie(helper, player);
            arrow = new Arrow(level, player.getX(), player.getEyeY(), player.getZ() + 3.0);
            arrow.setOwner(shooter);
            GametestPlayers.check(level.addFreshEntity(arrow), helper, "the arrow must spawn");
            raiseVanillaShield(player, InteractionHand.MAIN_HAND);

            final ServerPlayer defender = player;
            final Arrow flying = arrow;
            final Zombie owner = shooter;
            scheduled[0] = true;
            helper.runAfterDelay(PARRY_HIT_AT, () -> {
                defender.hurt(defender.damageSources().arrow(flying, owner), 5.0f);
                GametestPlayers.check(defender.getHealth() == 20.0f, helper,
                        "a parried arrow must deal no damage - health read "
                                + defender.getHealth());
                GametestPlayers.check(owner.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), helper,
                        "the parry is source-agnostic: the shooter carries the stagger even"
                                + " though the arrow flew the last three blocks");
                GametestPlayers.remove(flying);
                GametestPlayers.remove(owner);
                GametestPlayers.remove(defender);
                helper.succeed();
            });
        } finally {
            if (!scheduled[0]) {
                GametestPlayers.remove(arrow);
                GametestPlayers.remove(shooter);
                if (connected != null) GametestPlayers.remove(connected.player);
            }
        }
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100)
    public static void flickerReRaiseInsideTheCooldownDoesNotParryAgain(GameTestHelper helper) {
        GametestPlayers.Connected connected = null;
        Zombie first = null;
        Zombie second = null;
        boolean[] scheduled = {false};
        try {
            connected = GametestPlayers.connected(helper, false);
            ServerPlayer player = connected.player;
            first = frontZombie(helper, player);
            second = frontZombie(helper, player);
            raiseVanillaShield(player, InteractionHand.MAIN_HAND);

            final ServerPlayer defender = player;
            final Zombie firstSwing = first;
            final Zombie secondSwing = second;
            scheduled[0] = true;
            // Tick 8: a genuine parry, then the flicker - drop the shield and re-raise in the
            // same tick, so the second block has a fresh 8-tick-old raise.
            helper.runAfterDelay(PARRY_HIT_AT, () -> {
                defender.hurt(defender.damageSources().mobAttack(firstSwing), 6.0f);
                GametestPlayers.check(firstSwing.hasEffect(MobEffects.MOVEMENT_SLOWDOWN),
                        helper, "the first hit is a clean parry - the control leg of this test");
                defender.stopUsingItem();
                defender.startUsingItem(InteractionHand.MAIN_HAND);
            });
            // Tick 16: 8 ticks after the re-raise (inside the window), 8 ticks after the
            // parry (inside the 40-tick cooldown). The cooldown must win.
            helper.runAfterDelay(PARRY_HIT_AT + PARRY_HIT_AT, () -> {
                defender.hurt(defender.damageSources().mobAttack(secondSwing), 6.0f);
                GametestPlayers.check(defender.getHealth() == 20.0f, helper,
                        "the re-raised shield still blocks - only the parry payout is refused");
                GametestPlayers.check(!secondSwing.hasEffect(MobEffects.MOVEMENT_SLOWDOWN),
                        helper, "a flicker re-raise inside the cooldown must not parry - the"
                                + " cooldown is the whole anti-mash contract");
                GametestPlayers.remove(firstSwing);
                GametestPlayers.remove(secondSwing);
                GametestPlayers.remove(defender);
                helper.succeed();
            });
        } finally {
            if (!scheduled[0]) {
                GametestPlayers.remove(first);
                GametestPlayers.remove(second);
                if (connected != null) GametestPlayers.remove(connected.player);
            }
        }
    }

    // ----------------------------------------------------------------------------------------------------
    // A2: the gauge pull
    // ----------------------------------------------------------------------------------------------------

    @GameTest(template = TEMPLATE, timeoutTicks = 100)
    public static void aParryPullsTheGaugeTowardCenterForRelicHoldersOnly(GameTestHelper helper) {
        GametestPlayers.Connected wielder = null;
        GametestPlayers.Connected bystander = null;
        Zombie wielderAttacker = null;
        Zombie bystanderAttacker = null;
        boolean[] scheduled = {false};
        try {
            wielder = GametestPlayers.connected(helper, false);
            bystander = GametestPlayers.connected(helper, false);
            ServerPlayer relicHolder = wielder.player;
            ServerPlayer plain = bystander.player;
            wielderAttacker = frontZombie(helper, relicHolder);
            bystanderAttacker = frontZombie(helper, plain);

            relicHolder.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
                data.setRelicEquipped(true);
                data.setBalance(-50);
            });
            plain.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(
                    data -> data.setBalance(-50));
            raiseVanillaShield(relicHolder, InteractionHand.MAIN_HAND);
            raiseVanillaShield(plain, InteractionHand.MAIN_HAND);

            final ServerPlayer holder = relicHolder;
            final ServerPlayer bare = plain;
            final Zombie holderSwing = wielderAttacker;
            final Zombie bareSwing = bystanderAttacker;
            final long hitTick = helper.getLevel().getGameTime() + PARRY_HIT_AT;
            scheduled[0] = true;
            helper.runAfterDelay(PARRY_HIT_AT, () -> {
                holder.hurt(holder.damageSources().mobAttack(holderSwing), 6.0f);
                bare.hurt(bare.damageSources().mobAttack(bareSwing), 6.0f);
                holder.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
                    GametestPlayers.check(data.getBalance() == -47, helper,
                            "the parry must pull the relic holder's gauge 3 points toward"
                                    + " center (-50 -> -47), read " + data.getBalance());
                    GametestPlayers.check(data.getLastCombatTime() >= hitTick, helper,
                            "a fully negated hit never reaches the hurt pipeline - the parry"
                                    + " must stamp the combat clock itself, or parrying well"
                                    + " would read as leaving the fight");
                });
                bare.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data ->
                        GametestPlayers.check(data.getBalance() == -50, helper,
                                "a parry must not steady a gauge that is not there - the pull"
                                        + " is for relic holders, read " + data.getBalance()));
                GametestPlayers.remove(holderSwing);
                GametestPlayers.remove(bareSwing);
                GametestPlayers.remove(holder);
                GametestPlayers.remove(bare);
                helper.succeed();
            });
        } finally {
            if (!scheduled[0]) {
                GametestPlayers.remove(wielderAttacker);
                GametestPlayers.remove(bystanderAttacker);
                if (wielder != null) GametestPlayers.remove(wielder.player);
                if (bystander != null) GametestPlayers.remove(bystander.player);
            }
        }
    }

    // ----------------------------------------------------------------------------------------------------
    // A3: the weapon passives
    // ----------------------------------------------------------------------------------------------------

    @GameTest(template = TEMPLATE, timeoutTicks = 100)
    public static void everguardBanksTwoBraceOnAParry(GameTestHelper helper) {
        GametestPlayers.Connected connected = null;
        Zombie attacker = null;
        boolean[] scheduled = {false};
        try {
            connected = GametestPlayers.connected(helper, false);
            ServerPlayer player = connected.player;
            attacker = frontZombie(helper, player);
            player.setItemInHand(InteractionHand.MAIN_HAND,
                    new ItemStack(ModItems.EVERGUARD.get()));
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
            // In-combat, so the passive's own housekeeping tick (which clears the board when
            // the fight is over) cannot race the assertion - the same stamp every damage
            // exchange makes in production.
            player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data ->
                    data.setLastCombatTime(helper.getLevel().getGameTime()));
            raiseShield(player, InteractionHand.OFF_HAND);

            final ServerPlayer defender = player;
            final Zombie swung = attacker;
            scheduled[0] = true;
            helper.runAfterDelay(PARRY_HIT_AT, () -> {
                defender.hurt(defender.damageSources().mobAttack(swung), 6.0f);
                int brace = EverguardEvents.stacks(defender);
                GametestPlayers.check(brace == 2, helper,
                        "a parry with Everguard held must bank exactly 2 Brace (one per"
                                + " PARRY_STACKS unit), read " + brace);
                GametestPlayers.remove(swung);
                GametestPlayers.remove(defender);
                helper.succeed();
            });
        } finally {
            if (!scheduled[0]) {
                GametestPlayers.remove(attacker);
                if (connected != null) GametestPlayers.remove(connected.player);
            }
        }
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100)
    public static void theAegisBanksDoubleWardOnAParryAndSingleOnAPlainBlock(GameTestHelper helper) {
        GametestPlayers.Connected connected = null;
        Zombie attacker = null;
        boolean[] scheduled = {false};
        try {
            connected = GametestPlayers.connected(helper, false);
            ServerPlayer player = connected.player;
            attacker = frontZombie(helper, player);
            // The Aegis is itself the shield (UseAnim.BLOCK on a sword), so it is what rises.
            player.setItemInHand(InteractionHand.MAIN_HAND,
                    new ItemStack(ModItems.VOIDFORGED_AEGIS.get()));
            player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data ->
                    data.setLastCombatTime(helper.getLevel().getGameTime()));
            raiseShield(player, InteractionHand.MAIN_HAND);

            final ServerPlayer defender = player;
            final Zombie swung = attacker;
            scheduled[0] = true;
            // Tick 8: the parry - the block's own +1 plus the parry bonus +1 = 2.
            helper.runAfterDelay(PARRY_HIT_AT, () -> {
                defender.hurt(defender.damageSources().mobAttack(swung), 6.0f);
                GametestPlayers.check(VoidforgedAegisEvents.stacks(defender) == 2, helper,
                        "a parry with the Aegis raised must bank 2 Void Ward (block +1, parry"
                                + " bonus +1), read " + VoidforgedAegisEvents.stacks(defender));
            });
            // Tick 60: past the 40-tick parry cooldown. A second raise, held past the window,
            // is a plain block - exactly +1, the rate a parry doubles.
            helper.runAfterDelay(60, () -> {
                defender.stopUsingItem();
                defender.startUsingItem(InteractionHand.MAIN_HAND);
            });
            helper.runAfterDelay(60 + LATE_HIT_AT, () -> {
                defender.hurt(defender.damageSources().mobAttack(swung), 6.0f);
                GametestPlayers.check(VoidforgedAegisEvents.stacks(defender) == 3, helper,
                        "a plain block after the parry must add exactly 1 Ward (2 + 1), read "
                                + VoidforgedAegisEvents.stacks(defender));
                GametestPlayers.remove(swung);
                GametestPlayers.remove(defender);
                helper.succeed();
            });
        } finally {
            if (!scheduled[0]) {
                GametestPlayers.remove(attacker);
                if (connected != null) GametestPlayers.remove(connected.player);
            }
        }
    }

    // ----------------------------------------------------------------------------------------------------
    // fixtures
    // ----------------------------------------------------------------------------------------------------

    /** Raise the shield through the vanilla verb, so the raise-tick tracking hears it. */
    private static void raiseShield(ServerPlayer player, InteractionHand hand) {
        player.startUsingItem(hand);
    }

    /**
     * Equip a vanilla shield into the hand and raise it through the vanilla verb — the
     * {@code startUsingItem} call is a silent no-op with an empty hand, and the first gametest
     * run proved it: no use-item event, no block, no verdict.
     */
    private static void raiseVanillaShield(ServerPlayer player, InteractionHand hand) {
        player.setItemInHand(hand, new ItemStack(Items.SHIELD));
        player.startUsingItem(hand);
    }

    /**
     * A no-AI zombie three blocks south (+Z) of the player, facing them: the player faces +Z at
     * yaw 0, so the attacker stands in the frontal arc the block-direction check requires, at the
     * same elevation the ground-seeking fixture placed the defender on.
     */
    private static Zombie frontZombie(GameTestHelper helper, ServerPlayer player) {
        ServerLevel level = helper.getLevel();
        Zombie zombie = EntityType.ZOMBIE.create(level);
        zombie.setNoAi(true);
        zombie.moveTo(player.getX(), player.getY(), player.getZ() + 3.0, 180.0f, 0.0f);
        GametestPlayers.check(level.addFreshEntity(zombie), helper,
                "the parry GameTest zombie did not spawn");
        return zombie;
    }
}
