package com.ember.duality.integration;

import com.ember.duality.world.WorldContentProfile;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

import java.util.*;

/**
 * Immutable context for an external boss kill event.
 * Built by IntegrationHooks, consumed by BossIntegrationBridge.
 */
public class BossKillContext {

    private final ResourceLocation bossId;
    private final LivingEntity boss;
    private final ServerPlayer killer;
    private final Set<UUID> participants;
    private final WorldContentProfile profile;
    private final DamageSource source;
    private final long fightDuration;

    private BossKillContext(Builder builder) {
        this.bossId = builder.bossId;
        this.boss = builder.boss;
        this.killer = builder.killer;
        this.participants = Collections.unmodifiableSet(new HashSet<>(builder.participants));
        this.profile = builder.profile;
        this.source = builder.source;
        this.fightDuration = builder.fightDuration;
    }

    public ResourceLocation getBossId() { return bossId; }
    public LivingEntity getBoss() { return boss; }
    public ServerPlayer getKiller() { return killer; }
    public Set<UUID> getParticipants() { return participants; }
    public WorldContentProfile getProfile() { return profile; }
    public DamageSource getSource() { return source; }
    public long getFightDuration() { return fightDuration; }

    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private ResourceLocation bossId;
        private LivingEntity boss;
        private ServerPlayer killer;
        private final Set<UUID> participants = new HashSet<>();
        private WorldContentProfile profile;
        private DamageSource source;
        private long fightDuration;

        public Builder bossId(ResourceLocation id) { this.bossId = id; return this; }
        public Builder boss(LivingEntity e) { this.boss = e; return this; }
        public Builder killer(ServerPlayer p) { this.killer = p; return this; }
        public Builder addParticipant(UUID id) { this.participants.add(id); return this; }
        public Builder profile(WorldContentProfile p) { this.profile = p; return this; }
        public Builder source(DamageSource s) { this.source = s; return this; }
        public Builder fightDuration(long ms) { this.fightDuration = ms; return this; }

        public BossKillContext build() {
            if (bossId == null) throw new IllegalStateException("bossId is required");
            return new BossKillContext(this);
        }
    }
}
