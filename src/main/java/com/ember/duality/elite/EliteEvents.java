package com.ember.duality.elite;

import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Event;

/**
 * Custom Forge events for the Elite Mob System.
 *
 * Other systems subscribe to these events to react to elite
 * lifecycle changes without polling. Fired on the Forge EVENT_BUS.
 */
public final class EliteEvents {

    private EliteEvents() {}

    /** Fired when an elite profile is attached to a spawned entity. */
    public static class EliteSpawned extends Event {
        private final LivingEntity entity;
        private final EliteProfile profile;
        public EliteSpawned(LivingEntity e, EliteProfile p) { this.entity = e; this.profile = p; }
        public LivingEntity getEntity() { return entity; }
        public EliteProfile getProfile() { return profile; }
    }

    /** Fired when an elite uses an ability. */
    public static class EliteAbilityUsed extends Event {
        private final LivingEntity entity;
        private final EliteProfile profile;
        private final String abilityId;
        public EliteAbilityUsed(LivingEntity e, EliteProfile p, String abilityId) {
            this.entity = e; this.profile = p; this.abilityId = abilityId;
        }
        public LivingEntity getEntity() { return entity; }
        public EliteProfile getProfile() { return profile; }
        public String getAbilityId() { return abilityId; }
    }

    /** Fired when an elite is defeated. */
    public static class EliteDefeated extends Event {
        private final LivingEntity entity;
        private final EliteProfile profile;
        public EliteDefeated(LivingEntity e, EliteProfile p) { this.entity = e; this.profile = p; }
        public LivingEntity getEntity() { return entity; }
        public EliteProfile getProfile() { return profile; }
    }
}
