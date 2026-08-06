package com.ember.duality.worldevent;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/**
 * Reusable abstract base class for Living World events.
 *
 * <p>An event is bound to the level it was started in. The tick driver visits every loaded level
 * each server tick, so without that binding a single event would tick once per dimension —
 * counting its duration down several times faster than real time and applying its effects in
 * dimensions where it is not running.
 */
public abstract class DualityWorldEvent {

    private final String eventId;
    private final int durationTicks;
    private boolean active;
    private int ticksRemaining;
    private ResourceKey<Level> levelKey;

    public DualityWorldEvent(String eventId, int durationTicks) {
        this.eventId = eventId;
        this.durationTicks = durationTicks;
        this.active = false;
        this.ticksRemaining = 0;
    }

    public void start(ServerLevel level) {
        this.active = true;
        this.ticksRemaining = durationTicks;
        this.levelKey = level.dimension();
        onStart(level);
        // Sync active event to all players in the level so clients can render environmental effects
        for (net.minecraft.server.level.ServerPlayer player : level.players()) {
            com.ember.duality.network.ModNetwork.syncWorldEventState(player, eventId);
        }
    }

    public void tick(ServerLevel level) {
        if (!active) return;
        if (levelKey != null && !levelKey.equals(level.dimension())) return;
        onTick(level, ticksRemaining);
        // Re-broadcast periodically. A player who logs in, respawns or changes dimension mid-event
        // missed the start packet, and would otherwise see no environmental effects at all until
        // the next event began.
        //
        // This addresses every player on the server rather than level.players(), and sends the
        // clear to those outside the bound dimension. The event only ticks in the level it was
        // started in, so a player who walked into the Nether during a Blood Moon would otherwise
        // never receive another packet — the client keeps its last state and renders the red sky
        // over the wrong dimension until some later event happens to overwrite it. Same defect
        // class as the Corruption Storm cleanup gap, in the client-visual half of the system.
        if (ticksRemaining % 100 == 0) {
            for (net.minecraft.server.level.ServerPlayer player :
                    level.getServer().getPlayerList().getPlayers()) {
                boolean inBoundLevel = player.level().dimension().equals(levelKey);
                com.ember.duality.network.ModNetwork.syncWorldEventState(
                        player, inBoundLevel ? eventId : null);
            }
        }
        ticksRemaining--;
        if (ticksRemaining <= 0) {
            stop(level);
        }
    }

    public void stop(ServerLevel level) {
        if (active) {
            this.active = false;
            this.ticksRemaining = 0;
            this.levelKey = null;
            onEnd(level);
            // Clear the client's active event so environmental effects fade out. Server-wide for
            // the same reason as the re-broadcast above: a player who left the bound dimension
            // mid-event must still be told the event is over, or the tint never lifts.
            for (net.minecraft.server.level.ServerPlayer player :
                    level.getServer().getPlayerList().getPlayers()) {
                com.ember.duality.network.ModNetwork.syncWorldEventState(player, null);
            }
        }
    }

    /**
     * Clear all runtime state without firing {@link #onEnd}.
     *
     * <p>Used on server stop. These instances are static and outlive the server, so an event left
     * active at shutdown would resume ticking in the next world loaded. {@link #stop} is not usable
     * there: {@code onEnd} sends packets and particles into a level that is being torn down.
     */
    public void reset() {
        this.active = false;
        this.ticksRemaining = 0;
        this.levelKey = null;
    }

    protected abstract void onStart(ServerLevel level);
    protected abstract void onTick(ServerLevel level, int remainingTicks);
    protected abstract void onEnd(ServerLevel level);

    public String getEventId() { return eventId; }
    public int getDurationTicks() { return durationTicks; }
    public boolean isActive() { return active; }
    public int getTicksRemaining() { return ticksRemaining; }

    /** The level this event was started in, or null when inactive. */
    public ResourceKey<Level> getLevelKey() { return levelKey; }
}
