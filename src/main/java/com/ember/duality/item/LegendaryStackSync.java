package com.ember.duality.item;

import com.ember.duality.Duality;
import com.ember.duality.network.ModNetwork;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Arrays;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Mirrors the wielder-side legendary stack counters down to the player who owns them, so their tooltips can
 * show a live number instead of only the rule that produces it.
 *
 * <p>Separate from the four weapons' own event classes on purpose. Each of those reconciles one weapon's
 * effects and knows nothing about the others; this reads all five counters at once because they travel in one
 * packet, and putting the send in any one of them would mean either four packets a tick or one weapon's class
 * reaching into three others.
 *
 * <p>Nothing here changes what any weapon does. It only reports.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class LegendaryStackSync {

    /**
     * How often the counters are checked, in ticks.
     *
     * <p>Five, matching the reconcile interval the weapons themselves run on. Sending faster than the state
     * changes would be sending the same numbers twice; sending slower would let a tooltip opened straight after
     * a hit show the count from before it.
     */
    private static final int INTERVAL = 5;

    /**
     * The last values sent to each player, so unchanged values are not sent again.
     *
     * <p>Weak on the key: a {@link ServerPlayer} is discarded on logout, on death and on a dimension change, and
     * a map holding those strongly would keep every player who ever joined alive for the life of the server. A
     * dropped entry costs one redundant packet the next time that player's counters are read, which is the right
     * trade.
     */
    private static final Map<Player, int[]> LAST = new WeakHashMap<>();

    private LegendaryStackSync() {
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;
        if (player.tickCount % INTERVAL != 0) return;

        // Reading the counters prunes lapsed boards, so it is not free, and on a busy server most players are
        // holding none of these. The second half of the test is what makes putting the weapon away still send
        // the zeroes: a player who was last told a non-zero board is read one more time regardless.
        if (!holdsAny(player) && isZero(LAST.get(player))) return;

        int[] now = read(player);

        int[] last = LAST.get(player);
        if (last != null && Arrays.equals(last, now)) return;

        send(player, now);
    }

    /**
     * Send once on respawn, whatever the numbers are.
     *
     * <p>A respawn is the one transition that invalidates the client's copy without producing a change the tick
     * handler can see. {@code PlayerList.respawn} builds a new {@link ServerPlayer} and Forge carries only the
     * {@code PlayerPersisted} sub-tag across, so every counter read here is genuinely zero afterwards -- but the
     * new instance is also a new key in {@link #LAST}, and {@link #isZero} reads a missing entry as zero, so a
     * player who respawns holding none of the four weapons never trips the read-one-more-time clause in
     * {@link #onPlayerTick} and the client goes on displaying the board it was last told about. One packet per
     * life closes that.
     *
     * <p>Fires for the End portal return as well as for death. Both go through {@code PlayerList.respawn}, both
     * lose the counters, and both want the same correction.
     */
    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        force(event.getEntity());
    }

    /**
     * And once on join, because these counters outlive a session.
     *
     * <p>They live on {@code player.getPersistentData()}, which is saved inside the player's {@code ForgeData}
     * and restored on login, so a player who quits mid-fight can log in with a non-zero board while the client's
     * copy starts at zero. The tick handler corrects that only if they happen to be holding one of the four
     * weapons; reading an Everguard tooltip out of the inventory would otherwise show a board that is not the
     * one the server is holding.
     *
     * <p>A dimension change deliberately has no handler here. {@code ServerPlayer.changeDimension} keeps the same
     * instance in 1.20.1, so neither the counters nor the {@link #LAST} entry are lost and there is nothing to
     * correct.
     */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        force(event.getEntity());
    }

    /** Read and send unconditionally, skipping the change test the tick path relies on. */
    private static void force(Player entity) {
        if (!(entity instanceof ServerPlayer player)) return;
        send(player, read(player));
    }

    /** The five counters, in the order the packet carries them. */
    private static int[] read(ServerPlayer player) {
        return new int[] {
                AstralFangItem.stacks(player),
                VoidforgedAegisEvents.stacks(player),
                EverguardEvents.stacks(player),
                BloodfireReaverEvents.seething(player),
                BloodfireReaverEvents.phantom(player),
        };
    }

    private static void send(ServerPlayer player, int[] values) {
        LAST.put(player, values);
        ModNetwork.syncLegendaryStacks(player, values[0], values[1], values[2], values[3], values[4]);
    }

    /** Whether either hand holds one of the weapons whose counters this syncs. */
    private static boolean holdsAny(Player player) {
        for (InteractionHand hand : InteractionHand.values()) {
            Item item = player.getItemInHand(hand).getItem();
            if (item instanceof AstralFangItem
                    || item instanceof VoidforgedAegisItem
                    || item instanceof EverguardItem
                    || item instanceof BloodfireReaverItem) {
                return true;
            }
        }
        return false;
    }

    private static boolean isZero(int[] values) {
        if (values == null) return true;
        for (int value : values) {
            if (value != 0) return false;
        }
        return true;
    }
}
