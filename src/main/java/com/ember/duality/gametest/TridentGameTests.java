package com.ember.duality.gametest;

import com.ember.duality.Duality;
import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementIds;
import com.ember.duality.item.WeaponStacks;
import com.ember.duality.registry.ModItems;
import com.ember.duality.trident.PrimordialTridentItem;
import com.ember.duality.trident.TridentStrikeEntity;
import com.ember.duality.trident.WaterTridentAspectBehavior;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Water, the reference Aspect, exercised against real entities in a real level. The unit suite pins
 * the registry contract and the exported assets; this is the behaviour half - the soak ladder, the
 * bounded control modifiers, the arc's read-gate, the mainhand-only disarm, and the vanilla-throw
 * lifecycle: the release spawns the weapon's own entity, the entity fights like a vanilla trident,
 * and the stack comes home without duplication.
 *
 * <p>Every assertion here is server-side on purpose: the Phase 3 contract is server-authoritative
 * gameplay, and these tests drive the same {@code ServerPlayer}/{@code LivingEntity} surfaces the
 * live game drives.
 */
@GameTestHolder(Duality.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TridentGameTests {

    private static final String TEMPLATE = "empty";
    private static final BlockPos ARENA = BlockPos.ZERO;

    private TridentGameTests() {}

    // ----------------------------------------------------------------------------------------------------
    // soak ladder
    // ----------------------------------------------------------------------------------------------------

    @GameTest(template = TEMPLATE, timeoutTicks = 100)
    public static void soakStacksCapAtTenAndApplyWetTwo(GameTestHelper helper) {
        ServerPlayer player = null;
        Zombie target = null;
        try {
            player = connectedPlayer(helper, true);
            target = zombie(helper);
            long now = helper.getLevel().getGameTime();

            for (int i = 0; i < 15; i++) {
                WaterTridentAspectBehavior.INSTANCE.onHit(player, target);
            }
            check(WeaponStacks.stacks(target, WaterTridentAspectBehavior.SOAK_KEY,
                    player.getUUID(), now) == 10, helper,
                    "15 hits must land exactly 10 stacks - the cap, not 15");
            check(ElementAPI.hasElement(target, ElementIds.WATER), helper,
                    "every hit applies Water through the ElementAPI");
            var wet = ElementAPI.getElement(target, ElementIds.WATER);
            check(wet != null && wet.intensity() >= 2, helper,
                    "the element application must be Wet II (intensity 2), got "
                            + (wet == null ? "none" : wet.intensity()));

            // a different wielder's stacks are a different counter, on the same target
            ServerPlayer rival = connectedPlayer(helper, true);
            try {
                WaterTridentAspectBehavior.INSTANCE.onHit(rival, target);
                check(WeaponStacks.stacks(target, WaterTridentAspectBehavior.SOAK_KEY,
                        rival.getUUID(), now) == 1, helper,
                        "soak is per-wielder: the rival starts at 1, not 11");
                check(WeaponStacks.stacks(target, WaterTridentAspectBehavior.SOAK_KEY,
                        player.getUUID(), now) == 10, helper,
                        "the rival's hit must not touch the first wielder's stacks");
            } finally {
                remove(helper, rival);
            }
            helper.succeed();
        } finally {
            remove(helper, player);
            remove(helper, target);
        }
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100)
    public static void soakControlIsBoundedTransientAndRemovedOnExpiry(GameTestHelper helper) {
        ServerPlayer player = null;
        ServerPlayer target = null;
        try {
            // The soak target is a player rather than a zombie because zombies do not register
            // ATTACK_SPEED (they swing on their own AI cooldown, not the attribute), and this test
            // asserts BOTH control modifiers. The behaviour's null-guard means a zombie simply
            // never gets the attack slow - correct, but untestable there.
            player = connectedPlayer(helper, true);
            target = connectedPlayer(helper, true);
            ServerLevel level = helper.getLevel();
            long now = level.getGameTime();

            for (int i = 0; i < 4; i++) {
                WaterTridentAspectBehavior.INSTANCE.onHit(player, target);
            }
            WaterTridentAspectBehavior.INSTANCE.onSoakSecond(level, target, now);

            AttributeModifier slow = modifier(target, Attributes.MOVEMENT_SPEED, helper);
            check(slow != null, helper, "4 stacks must apply the movement slow");
            check(Math.abs(slow.getAmount() - 4 * -0.04) < 1.0e-9, helper,
                    "the slow is -4% per stack: expected -0.16, got " + slow.getAmount());
            check(slow.getOperation() == AttributeModifier.Operation.MULTIPLY_BASE, helper,
                    "the slow must be MULTIPLY_BASE - ADDITION would stack with itself across sweeps");
            AttributeModifier attackSlow = modifier(target, Attributes.ATTACK_SPEED, helper);
            check(attackSlow != null
                            && Math.abs(attackSlow.getAmount() - 4 * -0.02) < 1.0e-9, helper,
                    "the attack slow is -2% per stack");

            // the window lapses; the sweep with no surviving owners must take the modifiers off
            WaterTridentAspectBehavior.INSTANCE.onSoakSecond(level, target,
                    now + WaterTridentAspectBehavior.SOAK_WINDOW_TICKS + 1);
            check(modifier(target, Attributes.MOVEMENT_SPEED, helper) == null, helper,
                    "a lapsed soak must remove the movement slow - this is the bounded-modifier "
                            + "contract, a transient that can never become permanent");
            check(modifier(target, Attributes.ATTACK_SPEED, helper) == null, helper,
                    "a lapsed soak must remove the attack slow");
            helper.succeed();
        } finally {
            remove(helper, player);
            remove(helper, target);
        }
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100)
    public static void drowningPressureStartsAtThreeStacks(GameTestHelper helper) {
        ServerPlayer player = null;
        Zombie target = null;
        try {
            player = connectedPlayer(helper, true);
            target = zombie(helper);
            ServerLevel level = helper.getLevel();
            long now = level.getGameTime();

            // Pin the arc's read-gate closed for the whole test. The arc is a 15% random roll on
            // hit with its own contract (arcCooldownIsAReadGateNotARefresh); firing inside this
            // test's synchronous same-tick hurt bursts collides with vanilla invulnerability
            // frames and can starve the drown damage this test exists to measure.
            WeaponStacks.add(target, WaterTridentAspectBehavior.ARC_COOLDOWN_KEY,
                    player.getUUID(), now, 1, WaterTridentAspectBehavior.ARC_COOLDOWN_TICKS);

            for (int i = 0; i < 2; i++) {
                WaterTridentAspectBehavior.INSTANCE.onHit(player, target);
            }
            float beforeTwo = target.getHealth();
            WaterTridentAspectBehavior.INSTANCE.onSoakSecond(level, target, now);
            check(target.getHealth() == beforeTwo, helper,
                    "2 stacks must not drown yet - the threshold is 3");

            WaterTridentAspectBehavior.INSTANCE.onHit(player, target);
            float beforeThree = target.getHealth();
            WaterTridentAspectBehavior.INSTANCE.onSoakSecond(level, target, now);
            float expected = WaterTridentAspectBehavior.SOAK_DOT_BASE
                    * (1.0f + 3 / 10.0f);
            check(beforeThree - target.getHealth() >= expected - 0.01f, helper,
                    "3 stacks must apply drowning pressure of " + expected + " (health went "
                            + beforeThree + " -> " + target.getHealth() + ")");
            helper.succeed();
        } finally {
            remove(helper, player);
            remove(helper, target);
        }
    }

    // ----------------------------------------------------------------------------------------------------
    // arc cooldown + slippery
    // ----------------------------------------------------------------------------------------------------

    @GameTest(template = TEMPLATE, timeoutTicks = 100)
    public static void arcCooldownIsAReadGateNotARefresh(GameTestHelper helper) {
        ServerPlayer player = null;
        Zombie target = null;
        try {
            player = connectedPlayer(helper, true);
            target = zombie(helper);
            long now = helper.getLevel().getGameTime();

            // the marker a fired arc would leave
            WeaponStacks.add(target, WaterTridentAspectBehavior.ARC_COOLDOWN_KEY,
                    player.getUUID(), now, 1, WaterTridentAspectBehavior.ARC_COOLDOWN_TICKS);

            // hits inside the cooldown window - a hit that REFRESHED the marker would push its
            // expiry past now+60 and the arc could never fire twice on one target
            for (int i = 0; i < 5; i++) {
                WaterTridentAspectBehavior.INSTANCE.onHit(player, target);
            }
            check(WeaponStacks.stacks(target, WaterTridentAspectBehavior.ARC_COOLDOWN_KEY,
                    player.getUUID(), now + WaterTridentAspectBehavior.ARC_COOLDOWN_TICKS - 1) == 1,
                    helper, "hits inside the cooldown must not extend it");
            check(WeaponStacks.stacks(target, WaterTridentAspectBehavior.ARC_COOLDOWN_KEY,
                    player.getUUID(), now + WaterTridentAspectBehavior.ARC_COOLDOWN_TICKS + 1) == 0,
                    helper, "the cooldown must lapse at exactly now+60 - a refresh bug pins it "
                            + "open forever");
            helper.succeed();
        } finally {
            remove(helper, player);
            remove(helper, target);
        }
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 200)
    public static void slipperyDropsMainhandOnceAndNothingElse(GameTestHelper helper) {
        ServerPlayer player = null;
        Zombie target = null;
        try {
            player = connectedPlayer(helper, true);
            target = zombie(helper);
            ServerLevel level = helper.getLevel();
            long now = level.getGameTime();

            ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
            target.setItemSlot(EquipmentSlot.MAINHAND, sword.copy());
            target.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING));
            target.setDropChance(EquipmentSlot.MAINHAND, 0.0f); // no loot-table second copy

            for (int i = 0; i < WaterTridentAspectBehavior.SOAK_SLIPPERY_THRESHOLD; i++) {
                WaterTridentAspectBehavior.INSTANCE.onHit(player, target);
            }
            // 5% per sweep at 5+ stacks: 250 sweeps leaves a no-slip run at ~3e-6, and the
            // drowning pressure cannot kill the target because same-tick hurts land inside
            // vanilla invulnerability frames after the first
            for (int i = 0; i < 250 && !target.getMainHandItem().isEmpty(); i++) {
                WaterTridentAspectBehavior.INSTANCE.onSoakSecond(level, target, now);
            }
            check(target.getMainHandItem().isEmpty(), helper,
                    "at 5+ stacks the mainhand must eventually slip");
            check(!target.getItemBySlot(EquipmentSlot.OFFHAND).isEmpty(), helper,
                    "the offhand is never touched by the disarm");
            List<ItemEntity> drops = dropsOf(helper, target, Items.DIAMOND_SWORD);
            check(drops.size() == 1, helper,
                    "exactly one dropped copy of the mainhand item - " + drops.size()
                            + " means duplication or loss");
            helper.succeed();
        } finally {
            remove(helper, player);
            remove(helper, target);
        }
    }

    // ----------------------------------------------------------------------------------------------------
    // the vanilla-throw lifecycle
    // ----------------------------------------------------------------------------------------------------

    @GameTest(template = TEMPLATE, timeoutTicks = 200)
    public static void releaseThrowsTheWeaponAndItComesHome(GameTestHelper helper) {
        ServerPlayer player = null;
        boolean[] scheduled = {false};
        try {
            // Survival, because the throw's inventory contract is what this test exists for: the
            // stack leaves the hand, and the homecoming puts exactly that stack back.
            player = connectedPlayer(helper, false);
            ServerLevel level = helper.getLevel();

            ItemStack stack = new ItemStack(ModItems.WATER_TRIDENT.get());
            PrimordialTridentItem item = (PrimordialTridentItem) stack.getItem();
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            // Straight down into the arena floor: the flight is over within a tick or two, the
            // grounded delay is 5, the homecoming is a few more, the flourish 10.
            player.moveTo(player.getX(), player.getY(), player.getZ(), 0.0f, 90.0f);

            // The exact call vanilla's charge-and-release path makes: 20 ticks of charge.
            item.releaseUsing(stack, level, player, item.getUseDuration(stack) - 20);

            // The arenas sit 5-6 blocks apart and all 12 tests run concurrently, so a box search
            // alone sees every other throw test's strike; scope it to this wielder's entity.
            final ServerPlayer wielder = player;
            List<TridentStrikeEntity> strikes = level.getEntitiesOfClass(
                    TridentStrikeEntity.class, player.getBoundingBox().inflate(32.0),
                    strike -> strike.getOwner() == wielder);
            check(strikes.size() == 1, helper,
                    "the release must spawn exactly one trident entity, got " + strikes.size());
            check(player.getMainHandItem().isEmpty(), helper,
                    "a survival throw must take the stack out of the hand");
            check(strikes.get(0).pickup == AbstractArrow.Pickup.ALLOWED, helper,
                    "a survival throw's entity is pick-up-allowed, like vanilla's");

            final TridentStrikeEntity strike = strikes.get(0);
            scheduled[0] = true;
            helper.runAfterDelay(60, () -> {
                int owned = 0;
                for (int i = 0; i < wielder.getInventory().getContainerSize(); i++) {
                    if (wielder.getInventory().getItem(i).is(ModItems.WATER_TRIDENT.get())) {
                        owned++;
                    }
                }
                check(owned == 1, helper,
                        "the homecoming must return the stack exactly once - " + owned
                                + " copies means loss or duplication");
                check(!strike.isAlive(), helper,
                        "the entity must finish its arc and be gone - a survivor would let the "
                                + "next throw mint a second weapon");
                remove(helper, wielder);
                helper.succeed();
            });
        } finally {
            if (!scheduled[0]) {
                remove(helper, player);
            }
        }
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 200)
    public static void thrownImpactCarriesTheWaterPassive(GameTestHelper helper) {
        ServerPlayer player = null;
        Zombie target = null;
        boolean[] scheduled = {false};
        try {
            player = connectedPlayer(helper, false);
            ServerLevel level = helper.getLevel();

            // A still zombie three blocks south at eye height, so the throw is a flat shot the
            // projectile cannot miss.
            target = new Zombie(level);
            target.setNoAi(true);
            target.moveTo(player.getX(), player.getY(), player.getZ() + 3.0, 180.0f, 0.0f);
            check(level.addFreshEntity(target), helper, "the zombie must spawn");

            Vec3 eye = player.getEyePosition();
            Vec3 to = target.position().add(0, target.getBbHeight() * 0.5, 0).subtract(eye);
            double flat = Math.sqrt(to.x * to.x + to.z * to.z);
            float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
            float pitch = (float) -Math.toDegrees(Math.atan2(to.y, flat));

            ItemStack stack = new ItemStack(ModItems.WATER_TRIDENT.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            TridentStrikeEntity strike = new TridentStrikeEntity(level, player, stack);
            strike.shootFromRotation(player, pitch, yaw, 0.0F, 2.5F, 0.0F);
            check(level.addFreshEntity(strike), helper, "the strike entity must spawn");

            final ServerPlayer wielder = player;
            final Zombie victim = target;
            scheduled[0] = true;
            helper.runAfterDelay(40, () -> {
                check(ElementAPI.hasElement(victim, ElementIds.WATER), helper,
                        "a thrown hit must apply Water through the ElementAPI");
                var wet = ElementAPI.getElement(victim, ElementIds.WATER);
                check(wet != null && wet.intensity() >= 2, helper,
                        "a thrown hit applies Wet II, like a melee hit");
                check(WeaponStacks.stacks(victim, WaterTridentAspectBehavior.SOAK_KEY,
                        wielder.getUUID(), helper.getLevel().getGameTime()) >= 1, helper,
                        "a thrown hit lands at least one soak stack");
                check(victim.getHealth() < victim.getMaxHealth(), helper,
                        "the throw must deal its vanilla trident damage");
                remove(helper, wielder);
                remove(helper, victim);
                helper.succeed();
            });
        } finally {
            if (!scheduled[0]) {
                remove(helper, player);
                remove(helper, target);
            }
        }
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 200)
    public static void fullInventoryKeepsHomingWithoutDuplicationOrLoss(GameTestHelper helper) {
        ServerPlayer player = null;
        boolean[] scheduled = {false};
        try {
            // Survival: the loyal weapon comes home, but there is nowhere to put it. Vanilla's catch
            // (ThrownTrident.tryPickup -> inventory.add) fails on a full pack, so the weapon must keep
            // homing forever - never duplicated into a slot, never dropped, never lost.
            player = connectedPlayer(helper, false);
            ServerLevel level = helper.getLevel();

            ItemStack stack = new ItemStack(ModItems.WATER_TRIDENT.get());
            PrimordialTridentItem item = (PrimordialTridentItem) stack.getItem();
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            player.moveTo(player.getX(), player.getY(), player.getZ(), 0.0f, 90.0f);

            item.releaseUsing(stack, level, player, item.getUseDuration(stack) - 20);
            // Scope the search to this wielder's entity - the concurrent arenas sit 5-6 blocks apart.
            final ServerPlayer wielder = player;
            List<TridentStrikeEntity> strikes = level.getEntitiesOfClass(
                    TridentStrikeEntity.class, player.getBoundingBox().inflate(32.0),
                    strike -> strike.getOwner() == wielder);
            check(strikes.size() == 1, helper,
                    "the release must spawn exactly one trident entity, got " + strikes.size());
            check(player.getMainHandItem().isEmpty(), helper,
                    "a survival throw must take the stack out of the hand");

            // Now jam every one of the 36 main slots the freed hand slot included, so the returning
            // weapon has no slot to be caught into.
            for (int i = 0; i < 36; i++) {
                player.getInventory().setItem(i, new ItemStack(Items.STONE, 64));
            }

            final TridentStrikeEntity strike = strikes.get(0);
            scheduled[0] = true;
            helper.runAfterDelay(60, () -> {
                int tridents = 0;
                for (int i = 0; i < wielder.getInventory().getContainerSize(); i++) {
                    if (wielder.getInventory().getItem(i).is(ModItems.WATER_TRIDENT.get())) {
                        tridents++;
                    }
                }
                check(tridents == 0, helper,
                        "a full pack cannot receive the weapon - " + tridents
                                + " tridents means the catch minted one into an occupied inventory");
                check(dropsOf(helper, wielder, ModItems.WATER_TRIDENT.get()).isEmpty(), helper,
                        "the uncatchable weapon must not fall to the ground either - that would be a "
                                + "second copy the wielder never threw");
                check(strike.isAlive(), helper,
                        "the one weapon must survive as the still-homing entity - no dupe, no loss");
                remove(helper, wielder);
                helper.succeed();
            });
        } finally {
            if (!scheduled[0]) {
                remove(helper, player);
            }
        }
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 200)
    public static void ownerGoneMidFlightDropsExactlyOne(GameTestHelper helper) {
        ServerPlayer player = null;
        Zombie anchor = null;
        boolean[] scheduled = {false};
        try {
            player = connectedPlayer(helper, false);
            ServerLevel level = helper.getLevel();

            // A planted anchor a few blocks aside - never in the trident's path - only so the existing
            // dropsOf() helper has a LivingEntity to search around after the wielder is gone.
            anchor = zombie(helper);
            anchor.setNoAi(true);
            anchor.moveTo(helper.absolutePos(ARENA).getX() + 3.5,
                    helper.absolutePos(ARENA).getY() + 1.0,
                    helper.absolutePos(ARENA).getZ() + 0.5, 0.0f, 0.0f);

            ItemStack stack = new ItemStack(ModItems.WATER_TRIDENT.get());
            PrimordialTridentItem item = (PrimordialTridentItem) stack.getItem();
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            player.moveTo(player.getX(), player.getY(), player.getZ(), 0.0f, 90.0f);

            item.releaseUsing(stack, level, player, item.getUseDuration(stack) - 20);
            // Scope the search to this wielder's entity - the concurrent arenas sit 5-6 blocks apart.
            final ServerPlayer thrower = player;
            List<TridentStrikeEntity> strikes = level.getEntitiesOfClass(
                    TridentStrikeEntity.class, player.getBoundingBox().inflate(32.0),
                    strike -> strike.getOwner() == thrower);
            check(strikes.size() == 1, helper,
                    "the release must spawn exactly one trident entity, got " + strikes.size());
            check(strikes.get(0).pickup == AbstractArrow.Pickup.ALLOWED, helper,
                    "a survival throw's entity is pick-up-allowed, like vanilla's");

            // The wielder vanishes mid-flight: no one to catch the loyal weapon. It must drop a single
            // recoverable copy (endStrike, guarded on pickup==ALLOWED) - never nothing, never two.
            final TridentStrikeEntity strike = strikes.get(0);
            remove(helper, player);

            final Zombie searchAnchor = anchor;
            scheduled[0] = true;
            helper.runAfterDelay(60, () -> {
                List<ItemEntity> drops = dropsOf(helper, searchAnchor, ModItems.WATER_TRIDENT.get());
                check(drops.size() == 1, helper,
                        "owner-gone must drop exactly one recoverable trident - " + drops.size()
                                + " means loss or duplication");
                check(!strike.isAlive(), helper,
                        "the entity must be gone after dropping its weapon - a survivor would drop again");
                remove(helper, searchAnchor);
                helper.succeed();
            });
        } finally {
            if (!scheduled[0]) {
                remove(helper, player);
                remove(helper, anchor);
            }
        }
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 200)
    public static void creativeThrowKeepsTheStackAndDropsNothing(GameTestHelper helper) {
        ServerPlayer player = null;
        boolean[] scheduled = {false};
        try {
            // Creative: the throw keeps the wielder's copy (instabuild), the entity is CREATIVE_ONLY,
            // and the vanilla catch adds nothing on return. Exactly one stack throughout, no drop.
            player = connectedPlayer(helper, true);
            ServerLevel level = helper.getLevel();

            ItemStack stack = new ItemStack(ModItems.WATER_TRIDENT.get());
            PrimordialTridentItem item = (PrimordialTridentItem) stack.getItem();
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            player.moveTo(player.getX(), player.getY(), player.getZ(), 0.0f, 90.0f);

            item.releaseUsing(stack, level, player, item.getUseDuration(stack) - 20);
            // Scope the search to this wielder's entity - the concurrent arenas sit 5-6 blocks apart.
            final ServerPlayer thrower = player;
            List<TridentStrikeEntity> strikes = level.getEntitiesOfClass(
                    TridentStrikeEntity.class, player.getBoundingBox().inflate(32.0),
                    strike -> strike.getOwner() == thrower);
            check(strikes.size() == 1, helper,
                    "the release must spawn exactly one trident entity, got " + strikes.size());
            check(!player.getMainHandItem().isEmpty(), helper,
                    "a creative throw must KEEP the stack in the hand, exactly as vanilla");
            check(strikes.get(0).pickup == AbstractArrow.Pickup.CREATIVE_ONLY, helper,
                    "a creative throw's entity is creative-only pickup");

            final TridentStrikeEntity strike = strikes.get(0);
            final ServerPlayer wielder = player;
            scheduled[0] = true;
            helper.runAfterDelay(60, () -> {
                int tridents = 0;
                for (int i = 0; i < wielder.getInventory().getContainerSize(); i++) {
                    if (wielder.getInventory().getItem(i).is(ModItems.WATER_TRIDENT.get())) {
                        tridents++;
                    }
                }
                check(tridents == 1, helper,
                        "creative keeps exactly the one stack it started with - " + tridents
                                + " means the catch minted a copy");
                check(dropsOf(helper, wielder, ModItems.WATER_TRIDENT.get()).isEmpty(), helper,
                        "a creative throw drops nothing - CREATIVE_ONLY adds nothing on catch and "
                                + "endStrike's drop is guarded on ALLOWED");
                check(!strike.isAlive(), helper,
                        "the entity must finish its arc and be caught, not linger");
                remove(helper, wielder);
                helper.succeed();
            });
        } finally {
            if (!scheduled[0]) {
                remove(helper, player);
            }
        }
    }

    // ----------------------------------------------------------------------------------------------------
    // fixtures
    // ----------------------------------------------------------------------------------------------------

    private static ServerPlayer connectedPlayer(GameTestHelper helper, boolean creative) {
        ServerPlayer player = new ServerPlayer(helper.getLevel().getServer(),
                helper.getLevel(), new GameProfile(UUID.randomUUID(), "duality-trident-test")) {
            // ServerPlayer.tick() deliberately skips Player.tick(); the full LivingEntity pass -
            // which contains the entity touch/pickup dispatch the returning weapon's catch
            // (ThrownTrident.tryPickup via playerTouch) depends on - runs in doTick(), driven by
            // the network listener. The mock's Connection sits on an EmbeddedChannel that is never
            // registered with ServerConnectionListener, so that driver never fires and a mock
            // player would never run aiStep or touch anything. Run both here, once per game tick,
            // exactly as a real player receives.
            @Override
            public void tick() {
                super.tick();
                doTick();
            }

            @Override
            public boolean isSpectator() {
                return false;
            }

            @Override
            public boolean isCreative() {
                return creative;
            }
        };
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        EmbeddedChannel channel = new EmbeddedChannel(connection);
        try {
            helper.getLevel().getServer().getPlayerList().placeNewPlayer(connection, player);
            // placeNewPlayer settles the game mode from the server's own settings — in a dev run
            // that can be creative, and abilities.instabuild is what the throw's inventory
            // contract actually reads. Pin it, so survival tests stay survival.
            player.setGameMode(creative
                    ? net.minecraft.world.level.GameType.CREATIVE
                    : net.minecraft.world.level.GameType.SURVIVAL);
            // After placeNewPlayer, which settles the player wherever the server wants it: the
            // throw tests need the wielder standing in the arena.
            player.moveTo(helper.absolutePos(ARENA).getX() + 0.5,
                    helper.absolutePos(ARENA).getY() + 1.0,
                    helper.absolutePos(ARENA).getZ() + 0.5, 0.0f, 0.0f);
            return player;
        } catch (RuntimeException | Error failure) {
            channel.finishAndReleaseAll();
            throw failure;
        }
    }

    private static Zombie zombie(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Zombie zombie = new Zombie(level);
        zombie.moveTo(helper.absolutePos(ARENA).getX() + 0.5,
                helper.absolutePos(ARENA).getY() + 1.0,
                helper.absolutePos(ARENA).getZ() + 0.5, 0.0f, 0.0f);
        if (!level.addFreshEntity(zombie)) {
            throw new IllegalStateException("the trident GameTest zombie did not spawn");
        }
        return zombie;
    }

    private static AttributeModifier modifier(LivingEntity target,
            net.minecraft.world.entity.ai.attributes.Attribute attribute,
            GameTestHelper helper) {
        AttributeInstance instance = target.getAttribute(attribute);
        check(instance != null, helper, target.getType().toShortString()
                + " lacks the " + attribute.getDescriptionId() + " attribute");
        // the behaviour owns two stable-UUID transient modifiers; find any modifier the soak
        // could have left by matching its name prefix
        for (AttributeModifier candidate : instance.getModifiers()) {
            if (candidate.getName().startsWith("Duality Water Soaked")) {
                return candidate;
            }
        }
        return null;
    }

    private static List<ItemEntity> dropsOf(GameTestHelper helper, LivingEntity near,
            net.minecraft.world.item.Item item) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                        near.getBoundingBox().inflate(8.0))
                .stream()
                .filter(drop -> drop.getItem().is(item))
                .toList();
    }

    private static void check(boolean condition, GameTestHelper helper, String message) {
        if (!condition) {
            helper.fail(message);
        }
    }

    private static void remove(GameTestHelper helper, LivingEntity entity) {
        if (entity != null && entity.isAlive()) {
            entity.discard();
        }
    }
}
