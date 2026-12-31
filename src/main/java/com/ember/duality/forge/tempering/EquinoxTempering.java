package com.ember.duality.forge.tempering;

import com.ember.duality.Duality;
import com.ember.duality.item.LegendaryStage;
import com.ember.duality.registry.ModItems;
import com.ember.duality.staffscythe.EquinoxStaffScytheItem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.TridentItem;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.Random;

/**
 * Clean ItemStack NBT read/write helper and eligibility rules for Equinox Forge Tempering.
 *
 * <p>Stored under {@code duality_tempering: { prefix: String, tier: 1..3, roll: 0.0..1.0 }}.</p>
 */
public final class EquinoxTempering {

    public static final String NBT_KEY = "duality_tempering";
    public static final String TAG_PREFIX = "prefix";
    public static final String TAG_TIER = "tier";
    public static final String TAG_ROLL = "roll";

    private EquinoxTempering() {}

    /**
     * Pure eligibility check for unit tests and runtime.
     */
    public static boolean isTemperableItemClass(@Nullable String namespace, boolean isEquipmentKind) {
        return Duality.MOD_ID.equals(namespace) && isEquipmentKind;
    }

    /**
     * Safely checks whether an {@link ItemStack} is a Duality weapon or armor piece eligible for Tempering.
     * Never throws on empty, null, or arbitrary third-party stacks.
     */
    public static boolean isTemperable(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        Item item = stack.getItem();
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(item);
        if (id == null) {
            return false;
        }
        boolean equipmentKind = item instanceof SwordItem
                || item instanceof BowItem
                || item instanceof CrossbowItem
                || item instanceof ArmorItem
                || item instanceof TridentItem
                || item instanceof DiggerItem
                || item instanceof ShieldItem
                || item instanceof TieredItem
                || item instanceof ProjectileWeaponItem
                || item instanceof EquinoxStaffScytheItem;
        return isTemperableItemClass(id.getNamespace(), equipmentKind);
    }

    public static boolean isCatalyst(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        return stack.is(ModItems.LIGHT_PIECE.get())
                || stack.is(ModItems.DARK_PIECE.get())
                || stack.is(ModItems.ASTRAL_TEMPERING_CORE.get());
    }

    public static boolean isMaxRollCatalyst(@Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.is(ModItems.ASTRAL_TEMPERING_CORE.get());
    }

    public static TemperingRoll rollPrefix(RandomSource rng, boolean guaranteedMaxRoll) {
        return TemperingRoll.rollPrefix(new Random(rng.nextLong()), guaranteedMaxRoll);
    }

    @Nullable
    public static TemperingRoll get(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag()) {
            return null;
        }
        CompoundTag root = stack.getTag();
        if (root == null || !root.contains(NBT_KEY, Tag.TAG_COMPOUND)) {
            return null;
        }
        return readFromTag(root.getCompound(NBT_KEY));
    }

    @Nullable
    public static TemperingRoll readFromTag(@Nullable CompoundTag tag) {
        if (tag == null || tag.isEmpty()) {
            return null;
        }
        TemperingPrefix prefix = TemperingPrefix.fromName(tag.getString(TAG_PREFIX));
        if (prefix == null) {
            return null;
        }
        int tier = tag.getInt(TAG_TIER);
        double roll = tag.getDouble(TAG_ROLL);
        return new TemperingRoll(prefix, tier, roll);
    }

    public static CompoundTag writeToTag(TemperingRoll roll) {
        CompoundTag tag = new CompoundTag();
        tag.putString(TAG_PREFIX, roll.prefix().name());
        tag.putInt(TAG_TIER, roll.tier());
        tag.putDouble(TAG_ROLL, roll.roll());
        return tag;
    }

    public static void apply(@Nullable ItemStack stack, @Nullable TemperingRoll roll) {
        if (stack == null || stack.isEmpty() || roll == null) {
            return;
        }
        stack.getOrCreateTag().put(NBT_KEY, writeToTag(roll));
    }

    public static void clear(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag()) {
            return;
        }
        CompoundTag tag = stack.getTag();
        if (tag != null) {
            tag.remove(NBT_KEY);
        }
    }

    /**
     * Computes a deterministic identity fingerprint for an {@link ItemStack} covering its registry ID,
     * existing {@code duality_tempering} tag, enchantments, damage value, and Eclipse stage/branch
     * so Accept-New can never be redirected onto a different item.
     */
    public static String computeStackFingerprint(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return "";
        }
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        String idStr = id != null ? id.toString() : "";
        String temperStr = "";
        String enchStr = "";
        if (stack.hasTag() && stack.getTag() != null) {
            CompoundTag tag = stack.getTag();
            if (tag.contains(NBT_KEY, Tag.TAG_COMPOUND)) {
                temperStr = tag.getCompound(NBT_KEY).toString();
            }
            if (tag.contains("Enchantments", Tag.TAG_LIST)) {
                enchStr = tag.getList("Enchantments", Tag.TAG_COMPOUND).toString();
            }
        }
        int stage = LegendaryStage.of(stack);
        String branch = LegendaryStage.branchOf(stack);
        return idStr + "|dmg=" + stack.getDamageValue()
                + "|stg=" + stage + "|br=" + (branch != null ? branch : "")
                + "|tmp=" + temperStr + "|enc=" + enchStr;
    }

    /**
     * Aggregates Tempering stats from the player's 4 worn armor slots, mainhand weapon, and offhand
     * Duality {@link ShieldItem} (offhand non-shield weapons are intentionally excluded).
     */
    public static TemperingStats computeEquippedStats(@Nullable Player player) {
        if (player == null) {
            return TemperingStats.ZERO;
        }
        TemperingStats total = TemperingStats.ZERO;
        for (EquipmentSlot slot : new EquipmentSlot[]{
                EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND}) {
            ItemStack stack = player.getItemBySlot(slot);
            if (!stack.isEmpty() && isTemperable(stack)) {
                TemperingRoll roll = get(stack);
                if (roll != null) {
                    total = total.combine(roll.stats());
                }
            }
        }
        ItemStack offhand = player.getItemBySlot(EquipmentSlot.OFFHAND);
        if (!offhand.isEmpty() && offhand.getItem() instanceof ShieldItem && isTemperable(offhand)) {
            TemperingRoll roll = get(offhand);
            if (roll != null) {
                total = total.combine(roll.stats());
            }
        }
        return total;
    }
}
