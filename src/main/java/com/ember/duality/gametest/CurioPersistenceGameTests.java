package com.ember.duality.gametest;

import com.ember.duality.Duality;
import com.ember.duality.alignment.AlignmentManager;
import com.ember.duality.alignment.AlignmentStance;
import com.ember.duality.registry.ModItems;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

@GameTestHolder(Duality.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CurioPersistenceGameTests {
    private static final String MARKER = "duality_test_sentinel";
    private static final String TEMPLATE = "empty";
    private static final List<Fixture> FIXTURES = List.of(
            new Fixture("duality_artifact", 2, ModItems.TWIN_COIN.get(), "artifact"),
            new Fixture("duality_relic", 4, ModItems.LEVEL_STONE.get(), "relic"),
            new Fixture("duality_book", 1, ModItems.DUALITY_CODEX.get(), "book"),
            new Fixture("duality_necklace", 3, ModItems.ANCIENT_MEMORY.get(), "necklace"),
            new Fixture("duality_ring", 2, ModItems.ELEMENTAL_CORE.get(), "ring"),
            new Fixture("duality_charm", 1, ModItems.PILGRIMS_CHARM.get(), "charm"),
            new Fixture("duality_element_charm", 1, ModItems.FIRE_CHARM.get(), "element_charm"));

    private CurioPersistenceGameTests() {}

    @GameTest(template = TEMPLATE, timeoutTicks = 100)
    public static void validStacksSurviveFreshCapabilityRoundTrip(GameTestHelper helper) {
        ServerPlayer source = null;
        ServerPlayer destination = null;
        try {
            source = connectedPlayer(helper);
            destination = connectedPlayer(helper);
            prepareBalancedAlignment(source);
            prepareBalancedAlignment(destination);
            ICuriosItemHandler sourceCurios = curios(source, helper);
            ICuriosItemHandler destinationCurios = curios(destination, helper);
            ItemStack inventoryControl = marked(Items.DIAMOND, "inventory_control");
            destination.getInventory().setItem(0, inventoryControl.copy());

            Map<String, ExpectedSlot> expected = new LinkedHashMap<>();
            for (Fixture fixture : FIXTURES) {
                IDynamicStackHandler sourceStacks = stacks(sourceCurios, fixture.slot(),
                        fixture.index(), helper);
                IDynamicStackHandler destinationStacks = stacks(destinationCurios,
                        fixture.slot(), fixture.index(), helper);
                ItemStack stack = marked(fixture.item(), fixture.marker());
                check(destinationStacks.isItemValid(fixture.index(), stack), helper,
                        fixture + " must pass the destination handler's real validation");
                sourceStacks.setStackInSlot(fixture.index(), stack.copy());
                expected.put(fixture.slot(), new ExpectedSlot(fixture.index(), stack.copy()));
            }

            Tag saved = sourceCurios.writeTag().copy();
            remove(helper, source);
            source = null;
            destinationCurios.readTag(saved);
            destinationCurios.handleInvalidStacks();

            for (Map.Entry<String, ExpectedSlot> entry : expected.entrySet()) {
                ICurioStacksHandler handler = handler(destinationCurios, entry.getKey(), helper);
                ExpectedSlot value = entry.getValue();
                for (int index = 0; index < handler.getSlots(); index++) {
                    ItemStack actual = handler.getStacks().getStackInSlot(index);
                    if (index == value.index()) {
                        check(ItemStack.matches(value.stack(), actual), helper,
                                entry.getKey() + " changed item, count, NBT, or index");
                    } else {
                        check(actual.isEmpty(), helper,
                                entry.getKey() + " unexpectedly filled slot " + index);
                    }
                }
            }
            check(ItemStack.matches(inventoryControl,
                    destination.getInventory().getItem(0)), helper,
                    "ordinary-inventory control changed");
            check(countMarkedInventory(destination, "inventory_control") == 1, helper,
                    "ordinary-inventory control was duplicated or lost");
            for (Fixture fixture : FIXTURES) {
                check(countEverywhere(destinationCurios, destination, helper,
                        fixture.marker()) == 1, helper,
                        fixture.marker() + " must exist globally exactly once");
                check(countMarkedInventory(destination, fixture.marker()) == 0, helper,
                        fixture.marker() + " escaped into ordinary inventory");
            }
            check(countMarkedDrops(helper) == 0, helper,
                    "valid round-trip produced an ItemEntity");
            helper.succeed();
        } finally {
            remove(helper, destination);
            remove(helper, source);
        }
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100)
    public static void invalidStackIsRecoveredOnceWithoutDisturbingValidState(
            GameTestHelper helper) {
        ServerPlayer source = null;
        ServerPlayer destination = null;
        try {
            source = connectedPlayer(helper);
            destination = connectedPlayer(helper);
            prepareBalancedAlignment(source);
            prepareBalancedAlignment(destination);
            ICuriosItemHandler sourceCurios = curios(source, helper);
            ICuriosItemHandler destinationCurios = curios(destination, helper);

            IDynamicStackHandler sourceArtifacts = stacks(sourceCurios,
                    "duality_artifact", 0, helper);
            IDynamicStackHandler destinationArtifacts = stacks(destinationCurios,
                    "duality_artifact", 0, helper);
            ItemStack valid = marked(ModItems.TWIN_COIN.get(), "valid_control");
            ItemStack invalid = marked(Items.COBBLESTONE, "invalid_control");
            check(destinationArtifacts.isItemValid(0, valid), helper,
                    "valid control must pass destination validation");
            check(!destinationArtifacts.isItemValid(1, invalid), helper,
                    "vanilla malformed stack must fail destination validation");
            sourceArtifacts.setStackInSlot(0, valid.copy());
            sourceArtifacts.setStackInSlot(1, invalid.copy());
            ItemStack inventoryControl = marked(Items.DIAMOND, "inventory_control");
            destination.getInventory().setItem(0, inventoryControl.copy());

            Tag saved = sourceCurios.writeTag().copy();
            remove(helper, source);
            source = null;
            destinationCurios.readTag(saved);
            destinationCurios.handleInvalidStacks();

            destinationArtifacts = stacks(destinationCurios, "duality_artifact", 1,
                    helper);
            check(ItemStack.matches(valid,
                    destinationArtifacts.getStackInSlot(0)), helper,
                    "valid neighbouring Curio changed during invalid recovery");
            check(destinationArtifacts.getStackInSlot(1).isEmpty(), helper,
                    "invalid stack remained equipped");
            check(ItemStack.matches(inventoryControl,
                    destination.getInventory().getItem(0)), helper,
                    "unrelated inventory slot changed");
            check(countEverywhere(destinationCurios, destination, helper,
                    "valid_control") == 1, helper,
                    "valid control was duplicated or lost");
            check(countEverywhere(destinationCurios, destination, helper,
                    "invalid_control") == 1, helper,
                    "invalid stack was not recovered exactly once");
            check(countMarkedInventory(destination, "invalid_control") == 1, helper,
                    "invalid stack was not moved to available ordinary inventory");
            check(countMarkedDrops(helper) == 0, helper,
                    "invalid recovery dropped an item despite available inventory");
            helper.succeed();
        } finally {
            remove(helper, destination);
            remove(helper, source);
        }
    }

    private static ServerPlayer connectedPlayer(GameTestHelper helper) {
        ServerPlayer player = new ServerPlayer(helper.getLevel().getServer(),
                helper.getLevel(), new GameProfile(UUID.randomUUID(),
                "duality-curio-test")) {
            @Override
            public boolean isSpectator() {
                return false;
            }

            @Override
            public boolean isCreative() {
                return true;
            }
        };
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        EmbeddedChannel channel = new EmbeddedChannel(connection);
        try {
            helper.getLevel().getServer().getPlayerList().placeNewPlayer(
                    connection, player);
            return player;
        } catch (RuntimeException | Error failure) {
            channel.finishAndReleaseAll();
            throw failure;
        }
    }

    private static void prepareBalancedAlignment(ServerPlayer player) {
        AlignmentManager.setClientStance(player.getUUID(), AlignmentStance.BALANCE);
        AlignmentManager.get(player.getUUID()).setScores(0, 0, 64, 0,
                AlignmentStance.BALANCE);
    }

    private static ICuriosItemHandler curios(ServerPlayer player,
            GameTestHelper helper) {
        ICuriosItemHandler result = CuriosApi.getCuriosInventory(player)
                .resolve().orElse(null);
        check(result != null, helper, "Curios capability was not attached");
        return result;
    }

    private static ICurioStacksHandler handler(ICuriosItemHandler curios,
            String slot, GameTestHelper helper) {
        ICurioStacksHandler result = curios.getStacksHandler(slot).orElse(null);
        check(result != null, helper, "missing Curios slot " + slot);
        return result;
    }

    private static IDynamicStackHandler stacks(ICuriosItemHandler curios,
            String slot, int requiredIndex, GameTestHelper helper) {
        ICurioStacksHandler handler = handler(curios, slot, helper);
        check(requiredIndex >= 0 && requiredIndex < handler.getSlots(), helper,
                slot + " lacks required index " + requiredIndex);
        return handler.getStacks();
    }

    private static ItemStack marked(Item item, String marker) {
        ItemStack stack = new ItemStack(item);
        CompoundTag markerPayload = new CompoundTag();
        markerPayload.putString("id", marker);
        markerPayload.putInt("proof", 0xD0A17);
        stack.getOrCreateTag().put(MARKER, markerPayload);
        return stack;
    }

    private static String marker(ItemStack stack) {
        if (!stack.hasTag() || !stack.getTag().contains(MARKER, Tag.TAG_COMPOUND)) {
            return "";
        }
        return stack.getTag().getCompound(MARKER).getString("id");
    }

    private static int countEverywhere(ICuriosItemHandler curios,
            ServerPlayer player, GameTestHelper helper, String marker) {
        int count = countMarkedCurios(curios, marker)
                + countMarkedInventory(player, marker);
        for (Entity entity : helper.getLevel().getAllEntities()) {
            if (entity instanceof ItemEntity itemEntity
                    && marker.equals(marker(itemEntity.getItem()))) {
                count += itemEntity.getItem().getCount();
            }
        }
        return count;
    }

    private static int countMarkedCurios(ICuriosItemHandler curios,
            String marker) {
        int count = 0;
        for (ICurioStacksHandler handler : curios.getCurios().values()) {
            count += countMarked(handler.getStacks(), marker);
            count += countMarked(handler.getCosmeticStacks(), marker);
        }
        return count;
    }

    private static int countMarked(IDynamicStackHandler stacks, String marker) {
        int count = 0;
        for (int index = 0; index < stacks.getSlots(); index++) {
            ItemStack stack = stacks.getStackInSlot(index);
            if (marker.equals(marker(stack))) count += stack.getCount();
        }
        return count;
    }

    private static int countMarkedInventory(ServerPlayer player, String marker) {
        int count = 0;
        for (int index = 0; index < player.getInventory().getContainerSize(); index++) {
            ItemStack stack = player.getInventory().getItem(index);
            if (marker.equals(marker(stack))) count += stack.getCount();
        }
        return count;
    }

    private static int countMarkedDrops(GameTestHelper helper) {
        int count = 0;
        for (Entity entity : helper.getLevel().getAllEntities()) {
            if (entity instanceof ItemEntity itemEntity
                    && !marker(itemEntity.getItem()).isEmpty()) {
                count += itemEntity.getItem().getCount();
            }
        }
        return count;
    }

    private static void check(boolean condition, GameTestHelper helper,
            String message) {
        if (!condition) helper.fail(message);
    }

    private static void remove(GameTestHelper helper, ServerPlayer player) {
        if (player == null) return;
        if (!player.isRemoved()) {
            helper.getLevel().getServer().getPlayerList().remove(player);
        }
        if (player.connection != null) {
            player.connection.connection.channel().close().syncUninterruptibly();
        }
    }

    private record Fixture(String slot, int index, Item item, String marker) {}

    private record ExpectedSlot(int index, ItemStack stack) {}
}

