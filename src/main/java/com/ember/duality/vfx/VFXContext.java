package com.ember.duality.vfx;

import com.ember.duality.boss.BossContext;
import com.ember.duality.combat.CombatProfile;
import com.ember.duality.encounter.EncounterContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.*;

/**
 * Immutable runtime context for a visual effect request.
 *
 * Contains everything the VFXManager needs to decide WHERE and HOW
 * to place an effect: position, direction, attached entities,
 * and the full gameplay context. The context travels with the effect
 * through the pipeline — request → play → update → stop.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 12_VFX_GUIDELINES.md §1-5 — Visual Philosophy, Readability
 */
public class VFXContext {

    private final LivingEntity sourceEntity;
    private final LivingEntity targetEntity;
    private final Player player;
    private final BossContext boss;
    private final CombatProfile combatProfile;
    private final EncounterContext encounter;
    private final ResourceLocation presence;
    private final ResourceLocation balance;
    private final ResourceLocation worldEvent;
    private final BlockPos position;
    private final Vec3 direction;
    private final ResourceLocation dimension;
    private final Map<String, Object> metadata;

    private VFXContext(Builder builder) {
        this.sourceEntity = builder.sourceEntity;
        this.targetEntity = builder.targetEntity;
        this.player = builder.player;
        this.boss = builder.boss;
        this.combatProfile = builder.combatProfile;
        this.encounter = builder.encounter;
        this.presence = builder.presence;
        this.balance = builder.balance;
        this.worldEvent = builder.worldEvent;
        this.position = builder.position;
        this.direction = builder.direction;
        this.dimension = builder.dimension;
        this.metadata = Collections.unmodifiableMap(new HashMap<>(builder.metadata));
    }

    public LivingEntity getSourceEntity() { return sourceEntity; }
    public LivingEntity getTargetEntity() { return targetEntity; }
    public Player getPlayer() { return player; }
    public BossContext getBoss() { return boss; }
    public CombatProfile getCombatProfile() { return combatProfile; }
    public EncounterContext getEncounter() { return encounter; }
    public ResourceLocation getPresence() { return presence; }
    public ResourceLocation getBalance() { return balance; }
    public ResourceLocation getWorldEvent() { return worldEvent; }
    public BlockPos getPosition() { return position; }
    public Vec3 getDirection() { return direction; }
    public ResourceLocation getDimension() { return dimension; }

    @SuppressWarnings("unchecked")
    public <T> T getMetadata(String key, Class<T> type) {
        Object v = metadata.get(key);
        return type.isInstance(v) ? (T) v : null;
    }

    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private LivingEntity sourceEntity;
        private LivingEntity targetEntity;
        private Player player;
        private BossContext boss;
        private CombatProfile combatProfile;
        private EncounterContext encounter;
        private ResourceLocation presence;
        private ResourceLocation balance;
        private ResourceLocation worldEvent;
        private BlockPos position;
        private Vec3 direction;
        private ResourceLocation dimension;
        private final Map<String, Object> metadata = new HashMap<>();

        public Builder sourceEntity(LivingEntity e) { this.sourceEntity = e; return this; }
        public Builder targetEntity(LivingEntity e) { this.targetEntity = e; return this; }
        public Builder player(Player p) { this.player = p; return this; }
        public Builder boss(BossContext b) { this.boss = b; return this; }
        public Builder combatProfile(CombatProfile p) { this.combatProfile = p; return this; }
        public Builder encounter(EncounterContext e) { this.encounter = e; return this; }
        public Builder presence(ResourceLocation p) { this.presence = p; return this; }
        public Builder balance(ResourceLocation b) { this.balance = b; return this; }
        public Builder worldEvent(ResourceLocation e) { this.worldEvent = e; return this; }
        public Builder position(BlockPos p) { this.position = p; return this; }
        public Builder direction(Vec3 d) { this.direction = d; return this; }
        public Builder dimension(ResourceLocation d) { this.dimension = d; return this; }
        public Builder putMetadata(String k, Object v) { this.metadata.put(k, v); return this; }

        public VFXContext build() { return new VFXContext(this); }
    }
}
