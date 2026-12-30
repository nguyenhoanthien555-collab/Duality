package com.ember.duality.imbue;

import com.ember.duality.element.ElementIds;
import com.ember.duality.trident.PrimordialTridentItem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.TridentItem;

import javax.annotation.Nullable;

/**
 * Pure NBT &amp; classification helper for universal Elemental Imbuing (Oils &amp; Runestones).
 * Works on any vanilla or modded melee weapon, bow, crossbow, or item granting mainhand attack damage.
 */
public final class ElementalImbueHelper {

    public static final String KEY_TEMP_EL = "duality_imbue_temp_el";
    public static final String KEY_TEMP_HITS = "duality_imbue_temp_hits";
    public static final String KEY_TEMP_EXPIRY = "duality_imbue_temp_expiry";
    public static final String KEY_PERM_EL = "duality_imbue_perm_el";

    public static final int TEMP_DURATION_TICKS = 3600; // 180s
    public static final int TEMP_MAX_HITS = 60;
    public static final int TEMP_INTENSITY = 1;
    public static final int PERM_INTENSITY = 2;
    public static final int TEMP_AURA_TICKS = 80;
    public static final int PERM_AURA_TICKS = 110;
    public static final int TEMP_ICD_TICKS = 15;
    public static final int PERM_ICD_TICKS = 12;

    private ElementalImbueHelper() {}

    public static boolean isImbuableWeapon(ItemStack stack) {
        if (stack.isEmpty()) return false;
        var item = stack.getItem();
        if (item instanceof PrimordialTridentItem) return false; // innate element takes priority
        if (item instanceof SwordItem
                || item instanceof AxeItem
                || item instanceof TridentItem
                || item instanceof BowItem
                || item instanceof CrossbowItem) {
            return true;
        }
        return !stack.getAttributeModifiers(EquipmentSlot.MAINHAND).get(Attributes.ATTACK_DAMAGE).isEmpty();
    }

    public static boolean isRangedWeapon(ItemStack stack) {
        if (stack.isEmpty()) return false;
        return stack.getItem() instanceof BowItem || stack.getItem() instanceof CrossbowItem;
    }

    public static void applyTemporary(ItemStack weapon, ResourceLocation elementId, long nowTick) {
        CompoundTag tag = weapon.getOrCreateTag();
        tag.putString(KEY_TEMP_EL, elementId.toString());
        tag.putInt(KEY_TEMP_HITS, TEMP_MAX_HITS);
        tag.putLong(KEY_TEMP_EXPIRY, nowTick + TEMP_DURATION_TICKS);
    }

    public static void applyPermanent(ItemStack weapon, ResourceLocation elementId) {
        CompoundTag tag = weapon.getOrCreateTag();
        tag.putString(KEY_PERM_EL, elementId.toString());
        tag.remove(KEY_TEMP_EL);
        tag.remove(KEY_TEMP_HITS);
        tag.remove(KEY_TEMP_EXPIRY);
    }

    public static void clearAll(ItemStack weapon) {
        if (!weapon.hasTag() || weapon.getTag() == null) return;
        CompoundTag tag = weapon.getTag();
        tag.remove(KEY_PERM_EL);
        tag.remove(KEY_TEMP_EL);
        tag.remove(KEY_TEMP_HITS);
        tag.remove(KEY_TEMP_EXPIRY);
    }

    public static boolean hasAnyImbue(ItemStack weapon) {
        if (!weapon.hasTag() || weapon.getTag() == null) return false;
        CompoundTag tag = weapon.getTag();
        return tag.contains(KEY_PERM_EL) || tag.contains(KEY_TEMP_EL);
    }

    /** Read-only tooltip lookup that never mutates ItemStack NBT. */
    @Nullable
    public static ActiveImbue peek(ItemStack weapon, long nowTick) {
        if (weapon.isEmpty() || !weapon.hasTag() || weapon.getTag() == null) return null;
        if (weapon.getItem() instanceof PrimordialTridentItem) return null;
        CompoundTag tag = weapon.getTag();
        if (tag.contains(KEY_TEMP_EL)) {
            int hits = tag.getInt(KEY_TEMP_HITS);
            long expiry = tag.getLong(KEY_TEMP_EXPIRY);
            ResourceLocation el = elementOrNull(tag.getString(KEY_TEMP_EL));
            if (el != null && hits > 0 && nowTick < expiry) {
                return new ActiveImbue(el, false, hits, expiry - nowTick);
            }
        }
        if (tag.contains(KEY_PERM_EL)) {
            ResourceLocation el = elementOrNull(tag.getString(KEY_PERM_EL));
            if (el != null) {
                return new ActiveImbue(el, true, -1, -1L);
            }
        }
        return null;
    }

    @Nullable
    public static ActiveImbue resolve(ItemStack weapon, long nowTick) {
        if (weapon.isEmpty() || !weapon.hasTag() || weapon.getTag() == null) return null;
        if (weapon.getItem() instanceof PrimordialTridentItem) return null;
        CompoundTag tag = weapon.getTag();
        if (tag.contains(KEY_TEMP_EL)) {
            int hits = tag.getInt(KEY_TEMP_HITS);
            long expiry = tag.getLong(KEY_TEMP_EXPIRY);
            ResourceLocation el = elementOrNull(tag.getString(KEY_TEMP_EL));
            if (el != null && hits > 0 && nowTick < expiry) {
                return new ActiveImbue(el, false, hits, expiry - nowTick);
            }
            tag.remove(KEY_TEMP_EL);
            tag.remove(KEY_TEMP_HITS);
            tag.remove(KEY_TEMP_EXPIRY);
        }
        if (tag.contains(KEY_PERM_EL)) {
            ResourceLocation el = elementOrNull(tag.getString(KEY_PERM_EL));
            if (el != null) {
                return new ActiveImbue(el, true, -1, -1L);
            }
            tag.remove(KEY_PERM_EL);
        }
        return null;
    }

    public static void consumeTempHit(ItemStack weapon, long nowTick) {
        if (!weapon.hasTag() || weapon.getTag() == null) return;
        CompoundTag tag = weapon.getTag();
        if (!tag.contains(KEY_TEMP_EL)) return;
        int left = tag.getInt(KEY_TEMP_HITS) - 1;
        long expiry = tag.getLong(KEY_TEMP_EXPIRY);
        if (left <= 0 || nowTick >= expiry) {
            tag.remove(KEY_TEMP_EL);
            tag.remove(KEY_TEMP_HITS);
            tag.remove(KEY_TEMP_EXPIRY);
        } else {
            tag.putInt(KEY_TEMP_HITS, left);
        }
    }

    public static int colorFor(ResourceLocation elementId) {
        if (elementId == null) return 0xE8D090;
        String path = elementId.getPath();
        return switch (path) {
            case "fire" -> 0xFF6B2B;
            case "water" -> 0x3BA6FF;
            case "ice" -> 0x8DE8FF;
            case "lightning" -> 0xC47CFF;
            case "earth" -> 0xD4A24E;
            case "nature" -> 0x52D669;
            case "wind" -> 0xA8F0D8;
            case "light" -> 0xFFE37A;
            case "darkness" -> 0x7A42D9;
            default -> 0xE8D090;
        };
    }

    public static String displayName(ResourceLocation elementId) {
        String p = elementId.getPath();
        return p.isEmpty() ? "Element" : Character.toUpperCase(p.charAt(0)) + p.substring(1);
    }

    public static ResourceLocation elementOrNull(String id) {
        if (id == null || id.isEmpty()) return null;
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null) return null;
        if (ElementIds.FIRE.equals(rl) || ElementIds.WATER.equals(rl) || ElementIds.ICE.equals(rl)
                || ElementIds.LIGHTNING.equals(rl) || ElementIds.EARTH.equals(rl) || ElementIds.NATURE.equals(rl)
                || ElementIds.WIND.equals(rl) || ElementIds.LIGHT.equals(rl) || ElementIds.DARKNESS.equals(rl)) {
            return rl;
        }
        return null;
    }

    public record ActiveImbue(ResourceLocation elementId, boolean permanent, int hitsLeft, long ticksLeft) {
        public int intensity() {
            return permanent ? PERM_INTENSITY : TEMP_INTENSITY;
        }

        public int auraTicks() {
            return permanent ? PERM_AURA_TICKS : TEMP_AURA_TICKS;
        }

        public int icdTicks() {
            return permanent ? PERM_ICD_TICKS : TEMP_ICD_TICKS;
        }
    }
}
