package com.ember.duality.boss;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * The proxy body the Arbiter manifests through in B2 — the fight logic is real, the form is not
 * (D3: the custom GeckoLib entity lands with the art; this stands in so the lifecycle is testable
 * first).
 *
 * <p>WHAT THIS CLASS DOES. It is a boss-shaped {@link Monster}: a health pool, a boss bar, basic
 * melee pressure so an attempt can genuinely be lost, and persistence — the Arbiter never
 * despawns by distance and never spawns naturally (MobCategory.MISC, no spawn egg, no spawn
 * table; {@link com.ember.duality.threat.ThreatTier#TRANSCENDENT} maps to no {@code MobRarity}
 * at all). Its boss lifecycle — engagement, phases, the gate — lives in {@link ArbiterBossHandler},
 * exactly the division the Warden/Wither/Dragon handlers follow: the entity is the body, the
 * handler is the observation.
 *
 * <p>WHAT IT DELIBERATELY DOES NOT DO. It has no attacks of its own, no telegraphs, no Equinox
 * Annihilation, no Balance Inversion — that moveset is authored in {@link ArbiterRules} and driven
 * by {@link ArbiterAttackEngine}. Its own numbers (the HP pool, the melee touch) are defined in
 * ArbiterRules with the rest of the encounter's budget. It makes no ambient sound: doc 09 §4.2,
 * the Threshold is silent except the hum.
 *
 * <p>=== DESIGN BIBLE REFERENCE ===
 * 09_THE_ARBITER.md §3.3 — Visual Identity (what the real form must be)
 * 09_THE_ARBITER.md §4.2 — the silent void
 */
public class ArbiterProxyEntity extends Monster {

    /**
     * The body's numbers live in {@link ArbiterRules} with the rest of the encounter's budget —
     * the HP pool and the melee touch are fairness numbers, and the tests pin them where the
     * fairness table is.
     */
    private static final float PROXY_MAX_HEALTH = ArbiterRules.ARBITER_MAX_HEALTH;

    private final ServerBossEvent bossBar = new ServerBossEvent(
            Component.translatable("entity.duality.arbiter"),
            BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.NOTCHED_10);

    public ArbiterProxyEntity(EntityType<? extends ArbiterProxyEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setCustomName(Component.translatable("entity.duality.arbiter"));
        setCustomNameVisible(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMobAttributes()
                .add(Attributes.MAX_HEALTH, PROXY_MAX_HEALTH)
                .add(Attributes.MOVEMENT_SPEED, 0.3d)
                .add(Attributes.ATTACK_DAMAGE, ArbiterRules.PROXY_MELEE_DAMAGE)
                .add(Attributes.FOLLOW_RANGE, 48.0d)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0d);
    }

    @Override
    protected void registerGoals() {
        // The proxy's whole kit: walk at the wielder, swing. Everything else about the Arbiter's
        // fight is authored in ArbiterRules and driven by ArbiterAttackEngine — this is the
        // minimum that makes an attempt losable.
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0d, true));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 32.0f));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, ServerPlayer.class, false));
    }

    // ===== LIFECYCLE =====

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide) {
            bossBar.setProgress(getHealth() / getMaxHealth());
        }
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        bossBar.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bossBar.removePlayer(player);
    }

    /** The Arbiter is bound to the Threshold. It never wanders off by distance. */
    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return false;
    }

    @Override
    public boolean canBeLeashed(Player player) {
        return false;
    }

    /** Bosses do not beg. No ambient plea, no death rattle — the void is silent (doc 09 §4.2). */
    @Override
    protected SoundEvent getAmbientSound() { return null; }
    @Override
    protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.WARDEN_HURT; }
    @Override
    protected SoundEvent getDeathSound() { return SoundEvents.WARDEN_DEATH; }

    @Override
    public int getExperienceReward() {
        return 500;
    }
}
