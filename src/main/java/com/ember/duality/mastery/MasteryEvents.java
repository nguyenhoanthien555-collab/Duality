package com.ember.duality.mastery;

import net.minecraftforge.eventbus.api.Event;

/**
 * Custom Forge events for the Mastery system, in the {@link com.ember.duality.codex.CodexEvents}
 * shape: other systems subscribe rather than poll, so the unlock itself stays a single
 * server-authoritative transition.
 *
 * <p>Fired on the Forge EVENT_BUS, from the server thread only.
 */
public final class MasteryEvents {

    private MasteryEvents() {}

    /** Fired when a player earns a Mastery entry. Exactly once per player per entry. */
    public static class Earned extends Event {
        private final net.minecraft.world.entity.player.Player player;
        private final MasteryCatalog.MasteryEntry entry;

        public Earned(net.minecraft.world.entity.player.Player player, MasteryCatalog.MasteryEntry entry) {
            this.player = player;
            this.entry = entry;
        }

        public net.minecraft.world.entity.player.Player getPlayer() { return player; }
        public MasteryCatalog.MasteryEntry getEntry() { return entry; }
    }
}
