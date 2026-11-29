package com.ember.duality.item;

import com.ember.duality.capability.DualityCapability;
import net.minecraft.world.entity.player.Player;

/**
 * One answer to "is this player in combat right now", borrowed rather than invented.
 *
 * <p>Three of the new Balance weapons ramp while fighting and reset when the fight ends, so all three need
 * that question answered the same way. The mod already answers it: {@code DualityCapability} decides whether
 * to tick down balance drift using the last combat time and the last damage time against a 100-tick window,
 * and that is the definition the player has already learned from every other system that respects it.
 *
 * <p>Re-deriving it here with a different window would have been the quiet kind of inconsistency that is
 * impossible to debug from inside the game -- an Everguard board resetting while a balance drift timer said
 * the fight was still on, with nothing on screen to explain the disagreement. So this class is a single
 * delegation and deliberately nothing more. If the canonical window ever changes, it changes in one place and
 * these weapons follow.
 *
 * @see com.ember.duality.capability.DualityCapability the owner of the rule this mirrors
 */
public final class CombatState {

    /**
     * Ticks of quiet before a fight is considered over -- five seconds.
     *
     * <p>The same constant {@code DualityCapability} uses. Named here so the weapons that read it can say in
     * their tooltips how long their board survives without hard-coding the number three more times.
     */
    public static final int COMBAT_WINDOW = 100;

    private CombatState() {
    }

    /**
     * Whether {@code player} has fought or been hurt inside the last {@value #COMBAT_WINDOW} ticks.
     *
     * <p>A player without the capability reads as out of combat. That is the safe direction: a missing
     * capability makes a ramp fail to build, which is visible and harmless, where the other default would
     * leave a defensive board permanently at full strength on an entity the mod cannot see the state of.
     */
    public static boolean inCombat(Player player) {
        if (player == null) {
            return false;
        }
        long now = player.level().getGameTime();

        // A one-element holder rather than a mapped Optional, because ifPresent is the access idiom every
        // other capability read in this mod uses and consistency there is worth more than concision here.
        boolean[] fighting = {false};
        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data ->
                fighting[0] = (now - data.getLastCombatTime()) < COMBAT_WINDOW
                        || (now - data.getLastDamageTime()) < COMBAT_WINDOW);
        return fighting[0];
    }
}
