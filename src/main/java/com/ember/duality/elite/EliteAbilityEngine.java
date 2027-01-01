package com.ember.duality.elite;

import com.ember.duality.Duality;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class EliteAbilityEngine {

    public static final int CHECK_INTERVAL = 40;
    public static final double TARGET_RANGE = 14.0;
    public static final float MAX_CAST_CHANCE = 0.65F;

    /** Ability ids already reported as unimplemented, so the warning is issued once and not every tick. */
    private static final java.util.Set<String> warnedUnknownAbilities =
            java.util.concurrent.ConcurrentHashMap.newKeySet();

    private EliteAbilityEngine() {}

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.level instanceof ServerLevel level)) return;
        if (level.getServer().getTickCount() % CHECK_INTERVAL != 0) return;

        for (LivingEntity elite : EliteManager.getActiveElites(level)) {
            if (!elite.isAlive()) continue;
            EliteProfile profile = EliteManager.getProfile(elite);
            if (profile == null) continue;
            LivingEntity target = getTarget(elite);
            if (target == null || !target.isAlive()) continue;
            if (elite.distanceToSqr(target) > TARGET_RANGE * TARGET_RANGE || !elite.hasLineOfSight(target)) continue;
            for (EliteProfile.AbilityRef ability : profile.getAbilities()) {
                if (tryExecute(elite, target, ability, level)) {
                    break; // At most one ability per check — prevents multi-skill burst chaining.
                }
            }
        }
    }

    private static LivingEntity getTarget(LivingEntity elite) {
        if (elite instanceof Mob mob && mob.getTarget() != null) return mob.getTarget();
        return elite.level().getNearestPlayer(elite, TARGET_RANGE);
    }

    private static boolean tryExecute(LivingEntity elite, LivingEntity target,
                                      EliteProfile.AbilityRef ability, ServerLevel level) {
        String abilityId = ability.abilityId();
        int cd = EliteManager.effectiveCooldownTicks(ability.cooldownTicks());
        double mag = ability.magnitude();
        if (!EliteManager.isAbilityReady(elite, abilityId, cd)) return false;
        if (elite.getRandom().nextFloat() >= MAX_CAST_CHANCE) return false;
        EliteManager.useAbility(elite, abilityId, cd);
        String shortId = abilityId.contains(":") ? abilityId.substring(abilityId.lastIndexOf(':') + 1) : abilityId;

        switch (shortId) {
            case "necrotic_strike" -> executeNecroticStrike(elite, target, mag, level);
            case "plague_aura" -> executePlagueAura(elite, mag, level);
            case "sand_burst" -> executeSandBurst(elite, mag, level);
            case "arrow_volley" -> executeArrowVolley(elite, target, mag, level);
            case "bone_shield" -> executeBoneShield(elite, mag, level);
            // Elite definitions are datapack-loadable through ContentLoader, so an ability id here can
            // be anything an author typed. Without this branch a misspelt id was indistinguishable from
            // a working one: the cooldown was spent, no ability ran, and nothing was logged — an elite
            // that simply never used the ability its own JSON declared. Warned once per id rather than
            // per attempt, because this runs every check for every elite that owns the ability.
            default -> {
                if (warnedUnknownAbilities.add(shortId)) {
                    Duality.LOGGER.warn("EliteAbilityEngine: elite ability '{}' has no implementation; "
                            + "declared by an elite definition but never executed", abilityId);
                }
            }
        }
        return true;
    }

    // ═══════════════════════════════════════════
    // NECROTIC STRIKE — Life drain melee
    // ═══════════════════════════════════════════
    private static void executeNecroticStrike(LivingEntity elite, LivingEntity target, double mag, ServerLevel level) {
        float dmg = (float)(8.0 * mag);
        target.hurt(level.damageSources().magic(), dmg);
        target.hurt(level.damageSources().wither(), dmg * 0.3f);
        elite.heal(dmg * 0.3f);

        // Dark energy beam visual
        Vec3 from = elite.getEyePosition();
        Vec3 to = target.getEyePosition();
        Vec3 dir = to.subtract(from).normalize();
        for (double d = 0; d < from.distanceTo(to); d += 0.3) {
            Vec3 p = from.add(dir.scale(d));
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.x, p.y, p.z, 1, 0.05, 0.05, 0.05, 0);
        }
        // Target explosion
        for (int i = 0; i < 20; i++) {
            double a = Math.random() * Math.PI * 2;
            double r = Math.random() * 1.5;
            level.sendParticles(ParticleTypes.SOUL, target.getX() + Math.cos(a) * r,
                    target.getY() + target.getBbHeight() / 2, target.getZ() + Math.sin(a) * r,
                    1, 0, 0.1, 0, 0.05);
        }
        // Elite absorb particles
        for (int i = 0; i < 8; i++) {
            level.sendParticles(ParticleTypes.DRAGON_BREATH, elite.getX(),
                    elite.getY() + 0.5 + Math.random(), elite.getZ(), 2, 0.3, 0.1, 0.3, 0);
        }
        level.playSound(null, target.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 0.4f, 0.3f);
        level.playSound(null, elite.blockPosition(), SoundEvents.SOUL_ESCAPE, SoundSource.HOSTILE, 0.6f, 1.0f);
    }

    // ═══════════════════════════════════════════
    // PLAGUE AURA — Death cloud AoE
    // ═══════════════════════════════════════════
    private static void executePlagueAura(LivingEntity elite, double mag, ServerLevel level) {
        AABB area = elite.getBoundingBox().inflate(6.0);
        int duration = (int)(120 * mag);

        for (Player player : level.players()) {
            if (area.contains(player.position()) && player.isAlive()) {
                player.addEffect(new MobEffectInstance(MobEffects.POISON, duration, 1));
                player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, duration / 2, 1));
                player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0));
            }
        }
        // Expanding death ring
        for (int ring = 0; ring < 3; ring++) {
            double r = ring * 2.0;
            for (int i = 0; i < 20; i++) {
                double angle = i * Math.PI * 2 / 20;
                level.sendParticles(ParticleTypes.ENTITY_EFFECT,
                        elite.getX() + Math.cos(angle) * r, elite.getY() + 0.3,
                        elite.getZ() + Math.sin(angle) * r, 1, 0, 0.02, 0, 0);
            }
        }
        // Green fog
        for (int i = 0; i < 40; i++) {
            double a = Math.random() * Math.PI * 2;
            double r = Math.random() * 6;
            level.sendParticles(ParticleTypes.SMOKE, elite.getX() + Math.cos(a) * r,
                    elite.getY() + Math.random() * 2, elite.getZ() + Math.sin(a) * r,
                    1, 0, 0.01, 0, 0);
        }
        level.playSound(null, elite.blockPosition(), SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.HOSTILE, 0.7f, 0.3f);
        level.playSound(null, elite.blockPosition(), SoundEvents.EVOKER_CAST_SPELL, SoundSource.HOSTILE, 0.4f, 0.2f);
    }

    // ═══════════════════════════════════════════
    // SAND BURST — Explosive sand blast
    // ═══════════════════════════════════════════
    private static void executeSandBurst(LivingEntity elite, double mag, ServerLevel level) {
        float dmg = (float)(6.0 * mag);
        int blindDuration = (int)(80 * mag);
        AABB area = elite.getBoundingBox().inflate(4.5);

        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, area,
                e -> e != elite && e.isAlive() && e instanceof Player)) {
            e.hurt(level.damageSources().explosion(elite, elite), dmg);
            // Knockback
            Vec3 knock = e.position().subtract(elite.position()).normalize().scale(1.5);
            e.setDeltaMovement(e.getDeltaMovement().add(knock.x, 0.4, knock.z));
            if (e instanceof Player player) {
                player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, blindDuration, 0));
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, blindDuration, 2));
            }
        }
        // Explosion ring
        for (int i = 0; i < 50; i++) {
            double a = Math.random() * Math.PI * 2;
            double r = Math.random() * 4.5;
            level.sendParticles(ParticleTypes.CRIT, elite.getX() + Math.cos(a) * r,
                    elite.getY() + 0.5, elite.getZ() + Math.sin(a) * r, 1, 0, 1.0, 0, 0.2);
        }
        // Dust cloud
        for (int i = 0; i < 30; i++) {
            double a = Math.random() * Math.PI * 2;
            double r = Math.random() * 3;
            level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, elite.getX() + Math.cos(a) * r,
                    elite.getY() + 0.5 + Math.random(), elite.getZ() + Math.sin(a) * r,
                    1, 0, 0.05, 0, 0);
        }
        level.playSound(null, elite.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 1.0f, 0.4f);
        level.playSound(null, elite.blockPosition(), SoundEvents.SAND_BREAK, SoundSource.HOSTILE, 0.9f, 0.2f);
    }

    // ═══════════════════════════════════════════
    // ARROW VOLLEY — Triple spread shot
    // ═══════════════════════════════════════════
    private static void executeArrowVolley(LivingEntity elite, LivingEntity target, double mag, ServerLevel level) {
        Vec3 origin = elite.getEyePosition();
        Vec3 dir = target.getEyePosition().subtract(origin).normalize();

        for (int i = 0; i < 3; i++) {
            Arrow arrow = new Arrow(level, elite);
            arrow.setPos(origin.x, origin.y, origin.z);
            double spreadAngle = (i - 1) * 0.3;
            Vec3 spreadDir = new Vec3(
                    dir.x * Math.cos(spreadAngle) - dir.z * Math.sin(spreadAngle),
                    dir.y,
                    dir.x * Math.sin(spreadAngle) + dir.z * Math.cos(spreadAngle));
            arrow.shoot(spreadDir.x, spreadDir.y, spreadDir.z, 2.5f, 3.0f);
            arrow.setBaseDamage(4.0 * mag);
            arrow.setCritArrow(true);
            arrow.setSecondsOnFire(3);
            level.addFreshEntity(arrow);
        }
        // Bow flash
        for (int i = 0; i < 10; i++) {
            level.sendParticles(ParticleTypes.CRIT, origin.x, origin.y, origin.z, 1, 0.3, 0.3, 0.3, 0.1);
        }
        level.playSound(null, elite.blockPosition(), SoundEvents.CROSSBOW_SHOOT, SoundSource.HOSTILE, 0.8f, 1.0f);
        level.playSound(null, elite.blockPosition(), SoundEvents.ARROW_SHOOT, SoundSource.HOSTILE, 0.6f, 1.5f);
    }

    // ═══════════════════════════════════════════
    // BONE SHIELD — Defensive barrier
    // ═══════════════════════════════════════════
    private static void executeBoneShield(LivingEntity elite, double mag, ServerLevel level) {
        int duration = (int)(140 * mag);
        elite.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, duration, 2));
        elite.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, duration, 0));
        elite.addEffect(new MobEffectInstance(MobEffects.REGENERATION, duration / 2, 0));

        // Bone ring rising
        for (int ring = 0; ring < 3; ring++) {
            double h = ring * 0.6;
            for (int i = 0; i < 16; i++) {
                double a = i * Math.PI * 2 / 16;
                level.sendParticles(ParticleTypes.ITEM_SLIME,
                        elite.getX() + Math.cos(a) * 1.5, elite.getY() + h, elite.getZ() + Math.sin(a) * 1.5,
                        1, 0, 0.03, 0, 0);
            }
        }
        // Shield flash
        for (int i = 0; i < 20; i++) {
            double a = Math.random() * Math.PI * 2;
            level.sendParticles(ParticleTypes.ENCHANT,
                    elite.getX() + Math.cos(a) * 1.5, elite.getY() + Math.random() * 2,
                    elite.getZ() + Math.sin(a) * 1.5, 1, 0, 0.1, 0, 0);
        }
        level.playSound(null, elite.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.HOSTILE, 0.8f, 0.5f);
        level.playSound(null, elite.blockPosition(), SoundEvents.ZOMBIE_VILLAGER_CURE, SoundSource.HOSTILE, 0.4f, 1.2f);
    }
}
