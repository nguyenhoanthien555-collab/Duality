package com.ember.duality.sound;

import com.ember.duality.boss.BossContext;
import com.ember.duality.combat.CombatProfile;
import com.ember.duality.encounter.EncounterContext;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.*;

/**
 * Immutable runtime context for a sound request.
 *
 * Contains everything the SoundManager needs to decide HOW to play
 * a sound: where, for whom, in what gameplay context. The context
 * travels with the sound through the pipeline — request → play →
 * fade → stop.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 11_SOUND_DESIGN.md §2 — Dynamic Mixing
 */
public class SoundContext {

    private final LivingEntity sourceEntity;
    private final Player player;
    private final BlockPos position;
    private final EncounterContext encounter;
    private final BossContext boss;
    private final CombatProfile combatProfile;
    private final ResourceLocation worldEvent;
    private final ResourceLocation presenceLevel;
    private final Map<String, Object> metadata;

    private SoundContext(Builder builder) {
        this.sourceEntity = builder.sourceEntity;
        this.player = builder.player;
        this.position = builder.position;
        this.encounter = builder.encounter;
        this.boss = builder.boss;
        this.combatProfile = builder.combatProfile;
        this.worldEvent = builder.worldEvent;
        this.presenceLevel = builder.presenceLevel;
        this.metadata = Collections.unmodifiableMap(new HashMap<>(builder.metadata));
    }

    public LivingEntity getSourceEntity() { return sourceEntity; }
    public Player getPlayer() { return player; }
    public BlockPos getPosition() { return position; }
    public EncounterContext getEncounter() { return encounter; }
    public BossContext getBoss() { return boss; }
    public CombatProfile getCombatProfile() { return combatProfile; }
    public ResourceLocation getWorldEvent() { return worldEvent; }
    public ResourceLocation getPresenceLevel() { return presenceLevel; }

    @SuppressWarnings("unchecked")
    public <T> T getMetadata(String key, Class<T> type) {
        Object v = metadata.get(key);
        return type.isInstance(v) ? (T) v : null;
    }

    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private LivingEntity sourceEntity;
        private Player player;
        private BlockPos position;
        private EncounterContext encounter;
        private BossContext boss;
        private CombatProfile combatProfile;
        private ResourceLocation worldEvent;
        private ResourceLocation presenceLevel;
        private final Map<String, Object> metadata = new HashMap<>();

        public Builder sourceEntity(LivingEntity e) { this.sourceEntity = e; return this; }
        public Builder player(Player p) { this.player = p; return this; }
        public Builder position(BlockPos p) { this.position = p; return this; }
        public Builder encounter(EncounterContext e) { this.encounter = e; return this; }
        public Builder boss(BossContext b) { this.boss = b; return this; }
        public Builder combatProfile(CombatProfile p) { this.combatProfile = p; return this; }
        public Builder worldEvent(ResourceLocation e) { this.worldEvent = e; return this; }
        public Builder presenceLevel(ResourceLocation l) { this.presenceLevel = l; return this; }
        public Builder putMetadata(String k, Object v) { this.metadata.put(k, v); return this; }

        public SoundContext build() { return new SoundContext(this); }
    }
}
