package com.ember.duality.item;

import com.ember.duality.capability.DualityCapability;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

/**
 * Canonical combat-activity tracker for weapons and systems that ramp while fighting.
 *
 * <p>Records {@link #KEY_LAST_COMBAT} and {@link #KEY_LAST_DAMAGE} directly on the player's
 * persistent data (and mirrors to {@link DualityCapability} when present) so combat state works
 * identically whether or not the player has equipped {@code The Call of God}, and refreshes on
 * attacks, incoming damage, and shield blocks alike.
 */
public final class CombatState {

    /** Default ticks of quiet before a fight is considered over -- five seconds. */
    public static final int COMBAT_WINDOW = 100;

    public static final String KEY_LAST_COMBAT = "duality_last_combat_time";
    public static final String KEY_LAST_DAMAGE = "duality_last_damage_time";

    private CombatState() {
    }

    /** Record offensive or defensive combat activity (attack or shield block) at the current tick. */
    public static void markCombat(Player player) {
        if (player == null) {
            return;
        }
        long now = player.level().getGameTime();
        player.getPersistentData().putLong(KEY_LAST_COMBAT, now);
        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data ->
                data.setLastCombatTime(now));
    }

    /** Record incoming damage (which also counts as combat activity) at the current tick. */
    public static void markDamage(Player player) {
        if (player == null) {
            return;
        }
        long now = player.level().getGameTime();
        CompoundTag tag = player.getPersistentData();
        tag.putLong(KEY_LAST_DAMAGE, now);
        tag.putLong(KEY_LAST_COMBAT, now);
        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            data.setLastDamageTime(now);
            data.setLastCombatTime(now);
        });
    }

    /** Whether {@code player} has attacked, blocked, or been hurt inside {@value #COMBAT_WINDOW} ticks. */
    public static boolean inCombat(Player player) {
        return inCombat(player, COMBAT_WINDOW);
    }

    /** Whether {@code player} has attacked, blocked, or been hurt inside {@code windowTicks}. */
    public static boolean inCombat(Player player, int windowTicks) {
        if (player == null || windowTicks <= 0) {
            return false;
        }
        long now = player.level().getGameTime();
        CompoundTag tag = player.getPersistentData();

        if (isWithinWindow(tag, KEY_LAST_COMBAT, now, windowTicks)
                || isWithinWindow(tag, KEY_LAST_DAMAGE, now, windowTicks)) {
            return true;
        }

        boolean[] fighting = {false};
        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            long lastCombat = data.getLastCombatTime();
            long lastDamage = data.getLastDamageTime();
            fighting[0] = (lastCombat > 0L && isElapsedWithin(now - lastCombat, windowTicks))
                    || (lastDamage > 0L && isElapsedWithin(now - lastDamage, windowTicks));
        });
        return fighting[0];
    }

    /** Pure helper testable without a live player or world. */
    public static boolean isElapsedWithin(long elapsed, int windowTicks) {
        return elapsed >= 0L && elapsed < windowTicks;
    }

    private static boolean isWithinWindow(CompoundTag tag, String key, long now, int windowTicks) {
        if (!tag.contains(key)) {
            return false;
        }
        return isElapsedWithin(now - tag.getLong(key), windowTicks);
    }
}
