package com.ember.duality.worldevent;

import net.minecraft.server.level.ServerLevel;

/**
 * Reusable abstract base class for Living World events.
 */
public abstract class DualityWorldEvent {

    private final String eventId;
    private final int durationTicks;
    private boolean active;
    private int ticksRemaining;

    public DualityWorldEvent(String eventId, int durationTicks) {
        this.eventId = eventId;
        this.durationTicks = durationTicks;
        this.active = false;
        this.ticksRemaining = 0;
    }

    public void start(ServerLevel level) {
        this.active = true;
        this.ticksRemaining = durationTicks;
        onStart(level);
    }

    public void tick(ServerLevel level) {
        if (!active) return;
        onTick(level, ticksRemaining);
        ticksRemaining--;
        if (ticksRemaining <= 0) {
            stop(level);
        }
    }

    public void stop(ServerLevel level) {
        if (active) {
            this.active = false;
            this.ticksRemaining = 0;
            onEnd(level);
        }
    }

    protected abstract void onStart(ServerLevel level);
    protected abstract void onTick(ServerLevel level, int remainingTicks);
    protected abstract void onEnd(ServerLevel level);

    public String getEventId() { return eventId; }
    public int getDurationTicks() { return durationTicks; }
    public boolean isActive() { return active; }
    public int getTicksRemaining() { return ticksRemaining; }
}
