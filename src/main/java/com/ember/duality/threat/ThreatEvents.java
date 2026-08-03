package com.ember.duality.threat;

import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.Event;

/**
 * Custom Forge events for the Threat Framework.
 *
 * Systems subscribe to these events instead of polling entity state.
 * This enables event-driven architecture as required by 01_CORE_FRAMEWORK.md §5.
 *
 * Usage:
 *   @SubscribeEvent
 *   public static void onThreatAssigned(ThreatEvents.Assigned event) {
 *       ThreatTier tier = event.getThreatTier();
 *       // React to threat assignment
 *   }
 */
public final class ThreatEvents {

    private ThreatEvents() {}

    /**
     * Fired when a ThreatTier is assigned to an entity for the first time.
     * Fired on MobSpawnEvent.FinalizeSpawn, after the rarity is rolled and stored.
     * Not fired on chunk reload (entity already has a ThreatTier).
     */
    public static class Assigned extends LivingEvent {
        private final ThreatTier threatTier;

        public Assigned(LivingEntity entity, ThreatTier tier) {
            super(entity);
            this.threatTier = tier;
        }

        public ThreatTier getThreatTier() { return threatTier; }
    }

    /**
     * Fired when a player or system first detects an entity's Threat.
     * Fired once per entity per player per encounter.
     * Used by Dialogue Engine, Voice Framework, and HUD.
     */
    public static class Detected extends Event {
        private final LivingEntity entity;
        private final ThreatTier threatTier;
        private final net.minecraft.world.entity.player.Player detector;

        public Detected(LivingEntity entity, ThreatTier tier, net.minecraft.world.entity.player.Player detector) {
            this.entity = entity;
            this.threatTier = tier;
            this.detector = detector;
        }

        public LivingEntity getEntity() { return entity; }
        public ThreatTier getThreatTier() { return threatTier; }
        public net.minecraft.world.entity.player.Player getDetector() { return detector; }
    }

    /**
     * Fired when an entity's ThreatTier changes (e.g., boss phase transition).
     * Currently rare — most entities have fixed ThreatTiers.
     * Reserved for future adaptive boss mechanics.
     */
    public static class Changed extends LivingEvent {
        private final ThreatTier oldTier;
        private final ThreatTier newTier;

        public Changed(LivingEntity entity, ThreatTier oldTier, ThreatTier newTier) {
            super(entity);
            this.oldTier = oldTier;
            this.newTier = newTier;
        }

        public ThreatTier getOldTier() { return oldTier; }
        public ThreatTier getNewTier() { return newTier; }
    }
}
