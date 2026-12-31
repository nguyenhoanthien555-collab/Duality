package com.ember.duality.weapon.skill;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Implemented by weapons that expose a radial Skill Wheel ({@code R} hold) and cast key ({@code V} tap/hold).
 * Form-sensitive: {@link #getWheelSkills(ItemStack)} returns the skills for the stack's current stance.
 */
public interface SkillWheelProvider {

    /** Ordered list of skills displayed on the radial wheel for {@code stack}'s current form. */
    List<WeaponSkillEntry> getWheelSkills(ItemStack stack);

    /** Per-stance key used to store the player's selected Skill Wheel index independently per form. */
    default String getWheelFormKey(ItemStack stack) {
        return stack.getItem().toString();
    }

    /** Called on the server when the player selects {@code skillIndex} on the wheel. */
    default void onWeaponSkillSelected(ServerPlayer player, ItemStack stack, int skillIndex) {}

    /** Called on the server when the player presses {@code V} while holding this weapon. */
    void onWeaponSkillPress(ServerPlayer player, ItemStack stack, int skillIndex);

    /** Called on the server when the player releases {@code V} while holding this weapon. */
    default void onWeaponSkillRelease(ServerPlayer player, ItemStack stack, int skillIndex, int heldTicks) {}
}
