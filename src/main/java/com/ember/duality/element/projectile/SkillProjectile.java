package com.ember.duality.element.projectile;

import com.ember.duality.element.debug.ElementDebugManager;
import com.ember.duality.element.debug.ElementProfiler;
import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillRegistry;
import com.ember.duality.element.skill.effect.SkillEffectPipeline;
import com.ember.duality.element.skill.effect.SpawnProjectileEffect;
import com.ember.duality.registry.ModEntities;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.network.NetworkHooks;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Collections;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Universal data-driven projectile entity executing movement controllers, collision handling, and skill effect pipelines.
 */
public class SkillProjectile extends Entity {

    public static final AtomicInteger ACTIVE_PROJECTILE_COUNT = new AtomicInteger(0);

    /**
     * Ticks between trail particle emissions. Trails used to spawn every tick, which put 60
     * particles a second on screen per projectile and washed out the target behind them.
     */
    private static final int TRAIL_INTERVAL_TICKS = 2;
    /** Particles per trail emission at close range. */
    private static final int TRAIL_PARTICLE_COUNT = 2;
    /** Past this distance from the nearest viewer the trail is dropped: nobody can read it anyway. */
    private static final double TRAIL_CULL_DISTANCE = 24.0;
    /** Past this distance the trail thins to a single particle so it reads as a line, not a cloud. */
    private static final double TRAIL_THIN_DISTANCE = 12.0;
    /** Particles in the impact burst. Kept small so the hit point stays visible through it. */
    private static final int IMPACT_PARTICLE_COUNT = 6;

    /** Ticks between travel sound plays, preventing a per-tick audio stream from each projectile. */
    private static final int TRAVEL_SOUND_INTERVAL_TICKS = 8;
    /** Travel audio sits well under vanilla combat sounds; it is ambience, not an event. */
    private static final float TRAVEL_SOUND_VOLUME = 0.35f;
    /** Impact audio is an event and may be louder, but stays at the sprint's 0.6 ceiling. */
    private static final float IMPACT_SOUND_VOLUME = 0.6f;

    private static final EntityDataAccessor<String> PROJECTILE_ID =
            SynchedEntityData.defineId(SkillProjectile.class, EntityDataSerializers.STRING);

    private static final EntityDataAccessor<Optional<UUID>> CASTER_UUID =
            SynchedEntityData.defineId(SkillProjectile.class, EntityDataSerializers.OPTIONAL_UUID);

    private ResourceLocation skillId;
    private SkillEffectPipeline pipeline = new SkillEffectPipeline(Collections.emptyList());
    private int remainingLifetime = 100;
    private int pierceCount = 0;
    private int ricochetCount = 0;

    public SkillProjectile(EntityType<? extends SkillProjectile> type, Level level) {
        super(type, level);
        this.noPhysics = false;
        ACTIVE_PROJECTILE_COUNT.incrementAndGet();
    }

    public SkillProjectile(Level level, LivingEntity caster, ProjectileDefinition definition, ElementSkill skill) {
        this(ModEntities.SKILL_PROJECTILE.get(), level);
        setCaster(caster);
        setProjectileDefinition(definition);
        if (skill != null) {
            this.skillId = skill.getId();
            this.pipeline = impactPipelineOf(skill);
        }
        if (definition != null) {
            this.remainingLifetime = definition.getLifetime();
            this.pierceCount = definition.getPierce();
            this.ricochetCount = definition.getRicochet();
        }
        if (caster != null) {
            Vec3 pos = caster.getEyePosition().add(caster.getLookAngle().scale(0.5));
            setPos(pos.x, pos.y, pos.z);
            setDeltaMovement(caster.getLookAngle().scale(definition != null ? definition.getSpeed() : 1.5));
        }
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(PROJECTILE_ID, "");
        this.entityData.define(CASTER_UUID, Optional.empty());
    }

    public void setProjectileDefinition(@Nullable ProjectileDefinition definition) {
        if (definition != null) {
            this.entityData.set(PROJECTILE_ID, definition.getId().toString());
        }
    }

    @Nullable
    public ProjectileDefinition getDefinition() {
        String idStr = this.entityData.get(PROJECTILE_ID);
        if (idStr == null || idStr.isEmpty()) return null;
        return ProjectileRegistry.lookup(new ResourceLocation(idStr));
    }

    public void setCaster(@Nullable LivingEntity caster) {
        this.entityData.set(CASTER_UUID, caster != null ? Optional.of(caster.getUUID()) : Optional.empty());
    }

    @Nullable
    public LivingEntity getCaster() {
        Optional<UUID> uuid = this.entityData.get(CASTER_UUID);
        if (uuid.isPresent() && level() instanceof ServerLevel serverLevel) {
            Entity e = serverLevel.getEntity(uuid.get());
            if (e instanceof LivingEntity living) return living;
        }
        return null;
    }

    public ResourceLocation getSkillId() { return skillId; }
    public SkillEffectPipeline getPipeline() { return pipeline; }

    /**
     * Impact-phase pipeline: the skill pipeline minus spawn steps. Spawn effects run once at
     * launch ({@link com.ember.duality.element.skill.ElementSkillExecutor}); keeping them out of
     * the impact pipeline prevents projectiles from chain-spawning new projectiles on hit.
     */
    private static SkillEffectPipeline impactPipelineOf(@Nonnull ElementSkill skill) {
        return new SkillEffectPipeline(
                skill.getPipeline().getEffects().stream()
                        .filter(e -> !(e instanceof SpawnProjectileEffect))
                        .toList());
    }

    public int getRemainingLifetime() { return remainingLifetime; }
    public int getPierceCount() { return pierceCount; }
    public int getRicochetCount() { return ricochetCount; }

    public void decrementPierce() { this.pierceCount = Math.max(0, this.pierceCount - 1); }
    public void decrementRicochet() { this.ricochetCount = Math.max(0, this.ricochetCount - 1); }

    @Override
    public void tick() {
        super.tick();

        try (var scope = ElementProfiler.profile(ElementProfiler.Operation.PROJECTILE_TICK)) {

            MinecraftForge.EVENT_BUS.post(new ProjectileEvents.ProjectileTickEvent(this));

            if (!level().isClientSide()) {
                remainingLifetime--;
                if (remainingLifetime <= 0) {
                    destroy("Lifetime expired");
                    return;
                }

                // Process Movement & Collisions
                ProjectileMovementController.tickMovement(this);
                ProjectileCollisionHandler.checkCollisions(this);

                ProjectileDefinition def = getDefinition();

                // Spawn Trail Particles. Throttled by interval and by viewer distance so the trail
                // still reads as this element's colour without covering the player's screen.
                if (def != null && def.getTrailParticle() != null
                        && tickCount % TRAIL_INTERVAL_TICKS == 0
                        && level() instanceof ServerLevel serverLevel) {
                    int count = trailCountForViewer(serverLevel);
                    if (count > 0) {
                        ParticleType<?> pType = BuiltInRegistries.PARTICLE_TYPE.get(def.getTrailParticle());
                        if (pType instanceof ParticleOptions options) {
                            serverLevel.sendParticles(options, getX(), getY(), getZ(), count, 0.05, 0.05, 0.05, 0.02);
                        }
                    }
                }

                // Travel sound, throttled so a projectile hums rather than buzzing every tick.
                if (def != null && def.getTravelSound() != null
                        && tickCount % TRAVEL_SOUND_INTERVAL_TICKS == 0) {
                    SoundEvent sound = BuiltInRegistries.SOUND_EVENT.get(def.getTravelSound());
                    if (sound != null) {
                        level().playSound(null, getX(), getY(), getZ(), sound,
                                SoundSource.PLAYERS, TRAVEL_SOUND_VOLUME, 1.0f);
                    }
                }
            }
        }
    }

    /**
     * Trail particles to emit this tick, based on how far the nearest player is. Returns 0 past
     * {@link #TRAIL_CULL_DISTANCE}, where the trail is out of particle render range regardless.
     */
    private int trailCountForViewer(@Nonnull ServerLevel serverLevel) {
        Player nearest = serverLevel.getNearestPlayer(this, TRAIL_CULL_DISTANCE);
        if (nearest == null) return 0;
        return distanceToSqr(nearest) > TRAIL_THIN_DISTANCE * TRAIL_THIN_DISTANCE ? 1 : TRAIL_PARTICLE_COUNT;
    }

    public void destroy(String reason) {
        if (level().isClientSide() || !isAlive()) return;

        MinecraftForge.EVENT_BUS.post(new ProjectileEvents.ProjectileDestroyEvent(this, reason));

        ProjectileDefinition def = getDefinition();
        if (def != null && def.getImpactParticle() != null && level() instanceof ServerLevel serverLevel) {
            ParticleType<?> pType = BuiltInRegistries.PARTICLE_TYPE.get(def.getImpactParticle());
            if (pType instanceof ParticleOptions options) {
                serverLevel.sendParticles(options, getX(), getY(), getZ(),
                        IMPACT_PARTICLE_COUNT, 0.2, 0.2, 0.2, 0.05);
            }
        }

        // Impact sound. Fires once per projectile, so it needs no throttle.
        if (def != null && def.getImpactSound() != null) {
            SoundEvent sound = BuiltInRegistries.SOUND_EVENT.get(def.getImpactSound());
            if (sound != null) {
                level().playSound(null, getX(), getY(), getZ(), sound,
                        SoundSource.PLAYERS, IMPACT_SOUND_VOLUME, 1.0f);
            }
        }

        LivingEntity caster = getCaster();
        if (caster != null) {
            ElementDebugManager.recordTraceStage(caster.getUUID(), "Projectile Destroy", "Destroyed projectile: " + reason, 1_000L);
        }

        this.discard();
    }

    @Override
    public void remove(@Nonnull RemovalReason reason) {
        super.remove(reason);
        ACTIVE_PROJECTILE_COUNT.decrementAndGet();
    }

    @Override
    protected void readAdditionalSaveData(@Nonnull CompoundTag tag) {
        if (tag.contains("projectile_id")) {
            this.entityData.set(PROJECTILE_ID, tag.getString("projectile_id"));
        }
        if (tag.contains("skill_id")) {
            this.skillId = new ResourceLocation(tag.getString("skill_id"));
            ElementSkill skill = ElementSkillRegistry.lookup(this.skillId);
            if (skill != null) this.pipeline = impactPipelineOf(skill);
        }
        this.remainingLifetime = tag.getInt("remaining_lifetime");
        this.pierceCount = tag.getInt("pierce");
        this.ricochetCount = tag.getInt("ricochet");
    }

    @Override
    protected void addAdditionalSaveData(@Nonnull CompoundTag tag) {
        tag.putString("projectile_id", this.entityData.get(PROJECTILE_ID));
        if (skillId != null) tag.putString("skill_id", skillId.toString());
        tag.putInt("remaining_lifetime", remainingLifetime);
        tag.putInt("pierce", pierceCount);
        tag.putInt("ricochet", ricochetCount);
    }

    @Nonnull
    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
