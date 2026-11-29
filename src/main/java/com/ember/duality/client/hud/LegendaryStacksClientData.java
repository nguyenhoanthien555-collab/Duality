package com.ember.duality.client.hud;

/**
 * The legendary stack counters that live on the wielder rather than on the item, mirrored for the local player
 * so a tooltip can show them.
 *
 * <p>Four of the legendaries keep their board on {@code player.getPersistentData()} through
 * {@link com.ember.duality.item.WeaponStacks}: the Aegis's Void Ward, the Everguard's Brace, and the Bloodfire
 * Reaver's Seething and Phantom. Persistent data is server state and is never synced, so a tooltip reading it
 * on the client sees nothing -- which is why those four tooltips could only ever state the rule and not the
 * number. The Astral Fang's stack count is derived rather than stored, but the derivation needs a player and
 * {@code appendHoverText} is not given one, so it travels here too.
 *
 * <p>Deliberately holds one set of values rather than a map keyed by player.
 * {@link com.ember.duality.network.S2CLegendaryStacksPacket} is sent with
 * {@code PacketDistributor.PLAYER}, so the only values that ever arrive are the local player's own, and
 * {@code appendHoverText} has no player to key on anyway. "Your current stacks" is exactly what the tooltip
 * means.
 *
 * <p>No Minecraft client class is referenced from here on purpose. The items that read it are common-side, so
 * this type loads on a dedicated server too; with nothing client-only in it that load is harmless and the
 * counters simply stay at zero, where no tooltip is ever drawn.
 */
public final class LegendaryStacksClientData {

    private static volatile int astral;
    private static volatile int ward;
    private static volatile int brace;
    private static volatile int seething;
    private static volatile int phantom;

    private LegendaryStacksClientData() {
    }

    public static void set(int astral, int ward, int brace, int seething, int phantom) {
        LegendaryStacksClientData.astral = astral;
        LegendaryStacksClientData.ward = ward;
        LegendaryStacksClientData.brace = brace;
        LegendaryStacksClientData.seething = seething;
        LegendaryStacksClientData.phantom = phantom;
    }

    /**
     * Forget everything.
     *
     * <p>Called on logout. Without it a board left standing at the moment of disconnect would still be showing
     * in the next world's tooltips until that world's server happened to send a value, and the server only
     * sends on change -- so a player who logs out at five Brace and back in at zero would be told five and
     * never corrected.
     */
    public static void reset() {
        set(0, 0, 0, 0, 0);
    }

    /** Astral Fang stacks: active Light items counted, already clamped to the weapon's maximum. */
    public static int astral() {
        return astral;
    }

    /** Voidforged Aegis Void Ward stacks. */
    public static int ward() {
        return ward;
    }

    /** Everguard Brace stacks. */
    public static int brace() {
        return brace;
    }

    /** Bloodfire Reaver Seething stacks. */
    public static int seething() {
        return seething;
    }

    /** Bloodfire Reaver Phantom stacks. */
    public static int phantom() {
        return phantom;
    }
}
