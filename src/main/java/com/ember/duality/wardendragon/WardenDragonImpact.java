package com.ember.duality.wardendragon;

import com.ember.duality.Duality;
import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementManager;
import com.ember.duality.item.DualityDamageTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * What an {@code IMPACT} does. Called on exactly the ticks {@link WardenDragonCombat#tick()} names, and on
 * no others.
 *
 * <p>WHY THERE IS NO TIMER IN THIS FILE. The whole point of the Phase 4 clock is that damage happens
 * because the authored animation said so. So this class has no notion of how far into a clip it is, no
 * countdown, and no way to fire itself: {@link WardenDragonEntity#tick()} hands it a marker that already
 * fell, and the marker is the only thing that can make damage happen. That also makes duplicate protection
 * a property of the machine rather than a counter bolted on here - {@code elapsed} advances once per tick
 * and a marker sits on one tick, so {@code IMPACT} is reported once per execution and this runs once.
 * The one exception is the sustained stream, whose pulses are the entity's own arithmetic on the same
 * authored window - the entity fires {@link #applySustained} only at multiples of an interval the attack
 * table names, inside the impact-to-recovery window the animation drew.
 *
 * <p>THE ONE VANILLA RULE THAT HAD TO BE WORKED AROUND. {@code LivingEntity.hurt} refuses a second hit
 * while {@code invulnerableTime > 10} unless the new amount exceeds the last one, and a hit sets that to
 * 20. So a second instance lands cleanly only ten ticks after the first. {@code WD_GROUND_POUND} authors
 * its {@code SECONDARY_IMPACT} seven ticks after its {@code IMPACT} (44 then 51), which is inside that
 * gate: left alone, the artist's second shockwave would be a marker that fires and does nothing.
 * {@code WD_SONIC_ROAR}'s fourteen-tick gap (42 then 56) happens to clear it. Rather than let one attack
 * work by luck and the other silently fail, every second instance - a secondary impact, a sustained pulse
 * - is spent through the window using {@link DualityDamageTypes#through}'s technique - save, zero, deal,
 * restore - so all of them behave the same and none depends on the gap the animator chose.
 *
 * <p>NO NUMBERS LIVE HERE EITHER. Reach, arc, height, damage kind, displacement magnitudes and the snare
 * all come from {@link WardenDragonAttack}; the shape test is {@link WardenDragonHitVolume}; melee damage
 * is the dragon's own {@code ATTACK_DAMAGE} attribute spent through vanilla's {@code doHurtTarget}, so
 * melee introduces no damage constant at all.
 *
 * === DESIGN BIBLE REFERENCE ===
 * docs/WardenDragon/PHASE5_FIRST_COMBAT_SLICE.md (§4 damage, §6 duplicate-impact protection)
 */
public final class WardenDragonImpact {

    private WardenDragonImpact() {
    }

    /**
     * Applies {@code attack}'s damage to everything inside its volume, and returns how many were hit.
     *
     * <p>Server-side only, and a no-op for any marker that is not one of the two damage markers - so the
     * caller can hand over whatever {@link WardenDragonCombat#tick()} returned without filtering first.
     *
     * <p>An anchored attack measures its volume at the position the goal captured at cast, and a scaled
     * secondary marker measures an expanding ring whose inner hole is the first impact's radius. Both
     * resolve here so the caller, and the presentation layer, agree on one origin.
     *
     * @param marker the marker that just fired; {@link WardenDragonMarker#SECONDARY_IMPACT} is what
     *               selects the invulnerability-window treatment and the ring geometry
     */
    public static int apply(WardenDragonEntity dragon, WardenDragonAttack attack, WardenDragonMarker marker) {
        if (marker != WardenDragonMarker.IMPACT && marker != WardenDragonMarker.SECONDARY_IMPACT) {
            return 0;
        }
        Level level = dragon.level();
        if (level.isClientSide) {
            return 0;
        }

        double bbWidth = dragon.getBbWidth();
        Vec3 origin = volumeOrigin(dragon, attack);
        Vec3 axis = attack.isRadial() ? null : WardenDragonHitVolume.axis(attack, dragon.yBodyRot);
        double reachScale = marker == WardenDragonMarker.SECONDARY_IMPACT
                ? attack.secondaryReachScale() : 1.0;
        double innerReach = reachScale > 1.0 ? attack.horizontalReach(bbWidth) : 0.0;

        // Gather from a box, then re-test against the real shape. The box is only a broad phase: its
        // corners reach sqrt(2) of the reach, which is the overreach SkillTargetSelector documents fixing.
        List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class,
                WardenDragonHitVolume.gatheringBox(attack, origin, bbWidth, reachScale));
        List<LivingEntity> victims = victims(attack, origin, axis, bbWidth, dragon, candidates,
                candidate -> candidate.isAlive() && !candidate.isSpectator() && !candidate.isAlliedTo(dragon),
                LivingEntity::getBoundingBox, reachScale, innerReach);

        boolean secondary = marker == WardenDragonMarker.SECONDARY_IMPACT;
        boolean checkOcclusion = attack.emitsFromMouth()
                && attack != WardenDragonAttack.WORLD_BREAK;
        int hit = 0;
        for (LivingEntity victim : victims) {
            if (checkOcclusion && isOccluded(level, dragon, origin, victim.getEyePosition())) {
                continue;
            }
            spend(dragon, attack, victim, origin, secondary);
            effect(attack, marker, dragon, victim, origin);
            applySkillDebuffs(attack, marker, dragon, victim, origin);
            // The authored elemental moment of a marker attack is its second marker - "AoE @I,
            // elemental @S" - so the element rides the ring, never the blast that preceded it.
            if (secondary) {
                afflict(dragon, attack, victim);
            }
            hit++;
        }
        if (!secondary && isShockSlashAttack(attack)) {
            hit += applyShockSlashExtension(level, dragon, attack, origin, axis, bbWidth, victims);
        }
        return hit;
    }

    /**
     * One pulse of a sustained stream: the attack's flat sonic damage to everything inside its volume,
     * every victim spent through the invulnerability window so the stream is not eaten by its own
     * opening blast.
     *
     * <p>Fired by the entity only at authored positions - multiples of the attack's interval inside the
     * impact-to-recovery window - so the stream inherits the same no-timer-here rule as the markers:
     * the window and the interval are the animation's and the tuning table's, and this class only spends
     * what the caller says has arrived.
     */
    public static int applySustained(WardenDragonEntity dragon, WardenDragonAttack attack) {
        Level level = dragon.level();
        if (level.isClientSide || attack.sustainIntervalTicks() <= 0) {
            return 0;
        }

        double bbWidth = dragon.getBbWidth();
        Vec3 origin = volumeOrigin(dragon, attack);
        Vec3 axis = attack.isRadial() ? null : WardenDragonHitVolume.axis(attack, dragon.yBodyRot);

        List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class,
                WardenDragonHitVolume.gatheringBox(attack, origin, bbWidth));
        List<LivingEntity> victims = victims(attack, origin, axis, bbWidth, dragon, candidates,
                candidate -> candidate.isAlive() && !candidate.isSpectator() && !candidate.isAlliedTo(dragon),
                LivingEntity::getBoundingBox);

        boolean checkOcclusion = attack.emitsFromMouth()
                && attack != WardenDragonAttack.WORLD_BREAK;
        float rageMult = com.ember.duality.boss.BossRageFormula.outgoingDamageMultiplier(
                dragon.getHealth(), dragon.getMaxHealth());
        int hit = 0;
        for (LivingEntity victim : victims) {
            if (checkOcclusion && isOccluded(level, dragon, origin, victim.getEyePosition())) {
                continue;
            }
            int saved = victim.invulnerableTime;
            victim.invulnerableTime = 0;
            victim.hurt(dragon.level().damageSources().sonicBoom(dragon), attack.sustainDamage() * rageMult);
            victim.invulnerableTime = saved;
            if (attack == WardenDragonAttack.ELEMENTAL_BREATH) {
                victim.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 50, 0), dragon);
                victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40, 0), dragon);
            } else if (attack == WardenDragonAttack.CORE_VENT) {
                victim.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 30, 0), dragon);
            }
            // The stream's element rides every pulse, which is the authored semantics of the breath:
            // standing in the lane is what builds the aura, and stepping out is what ends it.
            afflict(dragon, attack, victim);
            hit++;
        }
        return hit;
    }

    /**
     * Where this attack's volume is measured from: the captured position for an anchored attack, the
     * dragon itself for everything else.
     *
     * <p>An anchored volume raises the anchor by the attack's own height fraction, so a ground zone
     * authored at fraction 0 sits on the ground the target stood on rather than at the dragon's feet
     * blocks away. A missing anchor falls back to the dragon's own origin rather than throwing - the
     * capture always precedes the cast in the goal's path, so the fallback is a safety net for a
     * hand-started attack, not a second code path the fight can take.
     */
    static Vec3 volumeOrigin(WardenDragonEntity dragon, WardenDragonAttack attack) {
        if (attack.emitsFromMouth()) {
            return WardenDragonHitVolume.mouthOrigin(
                    dragon.position(), dragon.getBbHeight(), dragon.yBodyRot);
        }
        if (!attack.isAnchoredVolume()) {
            return WardenDragonHitVolume.origin(attack, dragon.position(), dragon.getBbHeight());
        }
        Vec3 anchor = dragon.impactAnchor();
        if (anchor == null) {
            return WardenDragonHitVolume.origin(attack, dragon.position(), dragon.getBbHeight());
        }
        return new Vec3(anchor.x,
                anchor.y + dragon.getBbHeight() * attack.originHeightFraction(), anchor.z);
    }

    /**
     * The filter, separated from the query so it can be tested without a {@code Level}.
     *
     * <p>Generic over the candidate type for exactly that reason: nothing in the test source set can build
     * a {@code LivingEntity}, but the three properties worth proving here - the volume decides, the
     * attacker is never its own victim, and the same candidate listed twice is hurt once - are all
     * independent of what a candidate <em>is</em>. Production passes entities and their bounding boxes;
     * {@code WardenDragonImpactTest} passes names and a lookup.
     *
     * <p>De-duplication is by identity, not by {@code equals}. Two distinct entities that happen to
     * compare equal are two victims; the same entity reached twice is one.
     *
     * @param self      never a victim of its own attack, whatever the geometry says
     * @param eligible  the liveness and allegiance test, which needs Minecraft and so is the caller's
     * @param boxOf     how to get a collision box out of a candidate
     */
    static <T> List<T> victims(WardenDragonAttack attack, Vec3 origin, Vec3 axis, double bbWidth,
                               T self, Iterable<T> candidates,
                               Predicate<T> eligible, Function<T, AABB> boxOf) {
        return victims(attack, origin, axis, bbWidth, self, candidates, eligible, boxOf, 1.0, 0.0);
    }

    /** The scaled form of {@link #victims}, for the second marker of an expanding-ring attack. */
    static <T> List<T> victims(WardenDragonAttack attack, Vec3 origin, Vec3 axis, double bbWidth,
                               T self, Iterable<T> candidates,
                               Predicate<T> eligible, Function<T, AABB> boxOf,
                               double reachScale, double innerReach) {
        List<T> victims = new ArrayList<>();
        Set<T> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (T candidate : candidates) {
            if (candidate == null || candidate == self || !seen.add(candidate) || !eligible.test(candidate)) {
                continue;
            }
            if (WardenDragonHitVolume.covers(attack, origin, axis, bbWidth, boxOf.apply(candidate),
                    reachScale, innerReach)) {
                victims.add(candidate);
            }
        }
        return victims;
    }

    /**
     * One damage instance, with the invulnerability window opened first if this is a second instance.
     *
     * <p>The saved tick is put back rather than left at zero, which is {@link DualityDamageTypes#through}'s
     * reasoning verbatim: the dragon's second shockwave is not a reason to hand every other attacker on the
     * server a free hit on the same tick. This cannot simply call {@code through} because
     * {@code doHurtTarget} owns the melee amount - the point of routing melee through vanilla is that this
     * phase invents no melee damage number - so the technique is reproduced around the switch instead.
     */
    private static void spend(WardenDragonEntity dragon, WardenDragonAttack attack, LivingEntity victim,
                              Vec3 origin, boolean secondary) {
        if (!secondary) {
            deal(dragon, attack, victim, origin, false);
            return;
        }
        int saved = victim.invulnerableTime;
        victim.invulnerableTime = 0;
        deal(dragon, attack, victim, origin, true);
        victim.invulnerableTime = saved;
    }

    private static void deal(WardenDragonEntity dragon, WardenDragonAttack attack, LivingEntity victim,
                             Vec3 origin, boolean secondary) {
        float rageMult = com.ember.duality.boss.BossRageFormula.outgoingDamageMultiplier(
                dragon.getHealth(), dragon.getMaxHealth());
        switch (attack.damageKind()) {
            case MELEE -> {
                if (attack == WardenDragonAttack.WORLD_BREAK) {
                    if (victim instanceof net.minecraft.world.entity.player.Player p && p.isBlocking()) {
                        p.disableShield(true);
                    }
                    double base = dragon.getAttributeValue(Attributes.ATTACK_DAMAGE) * rageMult;
                    victim.hurt(dragon.level().damageSources().mobAttack(dragon), (float) (base * 1.30D));
                    int savedI = victim.invulnerableTime;
                    victim.invulnerableTime = 0;
                    victim.hurt(dragon.level().damageSources().sonicBoom(dragon), (secondary ? 4.5F : 6.0F) * rageMult);
                    victim.invulnerableTime = savedI;
                } else if (attack == WardenDragonAttack.DIVE_IMPACT) {
                    if (victim instanceof net.minecraft.world.entity.player.Player p && p.isBlocking()) {
                        p.disableShield(false);
                    }
                    double base = dragon.getAttributeValue(Attributes.ATTACK_DAMAGE) * rageMult;
                    victim.hurt(dragon.level().damageSources().mobAttack(dragon), (float) (base * 1.15D));
                    int savedI = victim.invulnerableTime;
                    victim.invulnerableTime = 0;
                    victim.hurt(dragon.level().damageSources().sonicBoom(dragon), 3.0F * rageMult);
                    victim.invulnerableTime = savedI;
                } else if (attack == WardenDragonAttack.CRYSTAL_ERUPTION) {
                    if (victim instanceof net.minecraft.world.entity.player.Player p && p.isBlocking()) {
                        p.disableShield(false);
                    }
                    double base = dragon.getAttributeValue(Attributes.ATTACK_DAMAGE) * rageMult;
                    victim.hurt(dragon.level().damageSources().mobAttack(dragon), (float) (base * 1.10D));
                    int savedI = victim.invulnerableTime;
                    victim.invulnerableTime = 0;
                    victim.hurt(dragon.level().damageSources().sonicBoom(dragon), 4.0F * rageMult);
                    victim.invulnerableTime = savedI;
                } else if (attack == WardenDragonAttack.STONE_GRAB && secondary) {
                    double base = dragon.getAttributeValue(Attributes.ATTACK_DAMAGE) * rageMult;
                    victim.hurt(dragon.level().damageSources().mobAttack(dragon), (float) (base * 1.15D));
                    int savedI = victim.invulnerableTime;
                    victim.invulnerableTime = 0;
                    victim.hurt(dragon.level().damageSources().sonicBoom(dragon), 3.0F * rageMult);
                    victim.invulnerableTime = savedI;
                } else if (attack == WardenDragonAttack.GROUND_POUND
                        || attack == WardenDragonAttack.ELEMENTAL_POUND
                        || attack == WardenDragonAttack.SCULK_BURST
                        || attack == WardenDragonAttack.DASH) {
                    if (victim instanceof net.minecraft.world.entity.player.Player p && p.isBlocking()) {
                        p.disableShield(false);
                    }
                    double base = dragon.getAttributeValue(Attributes.ATTACK_DAMAGE) * rageMult;
                    victim.hurt(dragon.level().damageSources().mobAttack(dragon), (float) (base * 1.08D));
                    if (attack == WardenDragonAttack.SCULK_BURST) {
                        int savedI = victim.invulnerableTime;
                        victim.invulnerableTime = 0;
                        victim.hurt(dragon.level().damageSources().sonicBoom(dragon), 3.0F * rageMult);
                        victim.invulnerableTime = savedI;
                    }
                } else if (attack == WardenDragonAttack.SCULK_TENDRIL_CAST) {
                    double base = dragon.getAttributeValue(Attributes.ATTACK_DAMAGE) * rageMult;
                    victim.hurt(dragon.level().damageSources().mobAttack(dragon), (float) base);
                    int savedI = victim.invulnerableTime;
                    victim.invulnerableTime = 0;
                    victim.hurt(dragon.level().damageSources().sonicBoom(dragon), 3.0F * rageMult);
                    victim.invulnerableTime = savedI;
                } else {
                    double base = dragon.getAttributeValue(Attributes.ATTACK_DAMAGE) * rageMult;
                    victim.hurt(dragon.level().damageSources().mobAttack(dragon), (float) base);
                }
            }
            case SONIC -> sonic(dragon, victim, origin, secondary);
        }
    }

    /**
     * Secondary skill-signature status effects and vertical knock-ups that give each phase's
     * skills distinct tactical identity beyond raw damage numbers.
     */
    private static void applySkillDebuffs(WardenDragonAttack attack, WardenDragonMarker marker,
                                          WardenDragonEntity dragon, LivingEntity victim, Vec3 origin) {
        switch (attack) {
            case BITE -> victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 0), dragon);
            case CLAW_L, CLAW_R, TAIL_SWEEP_L, TAIL_SWEEP_R ->
                    victim.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 30, 0), dragon);
            case GROUND_POUND -> {
                victim.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0), dragon);
                victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 0), dragon);
            }
            case SONIC_ROAR -> victim.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0), dragon);
            case DIVE_IMPACT -> victim.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 50, 0), dragon);
            case SCULK_BURST -> victim.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0), dragon);
            case SCULK_TENDRIL_CAST -> victim.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0), dragon);
            case CRYSTAL_ERUPTION -> {
                double resisted = 1.0D - victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
                push(victim, victim.getX() - origin.x, victim.getZ() - origin.z,
                        0.45D, 0.72D, resisted);
                victim.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 50, 0), dragon);
            }
            case STONE_GRAB -> {
                if (marker == WardenDragonMarker.IMPACT) {
                    victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0), dragon);
                }
            }
            case WORLD_BREAK -> victim.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0), dragon);
            default -> { }
        }
    }

    private static boolean isShockSlashAttack(WardenDragonAttack attack) {
        return attack == WardenDragonAttack.CLAW_L
                || attack == WardenDragonAttack.CLAW_R
                || attack == WardenDragonAttack.TAIL_SWEEP_L
                || attack == WardenDragonAttack.TAIL_SWEEP_R;
    }

    /**
     * Projects a +1.2m outer sculk-sonic shock-slash crescent beyond physical claw and tail
     * sweeps so micro-spacing just outside the limb tip still meets the sonic blade wave.
     */
    private static int applyShockSlashExtension(Level level, WardenDragonEntity dragon,
                                                WardenDragonAttack attack, Vec3 origin, Vec3 axis,
                                                double bbWidth, List<LivingEntity> alreadyHit) {
        double baseReach = attack.horizontalReach(bbWidth);
        double extendedScale = (baseReach + 1.2D) / Math.max(0.1D, baseReach);
        List<LivingEntity> outerCandidates = level.getEntitiesOfClass(LivingEntity.class,
                WardenDragonHitVolume.gatheringBox(attack, origin, bbWidth, extendedScale));
        Set<LivingEntity> excluded = Collections.newSetFromMap(new IdentityHashMap<>());
        excluded.addAll(alreadyHit);
        List<LivingEntity> waveVictims = victims(attack, origin, axis, bbWidth, dragon,
                outerCandidates,
                candidate -> !excluded.contains(candidate) && candidate.isAlive()
                        && !candidate.isSpectator() && !candidate.isAlliedTo(dragon),
                LivingEntity::getBoundingBox, extendedScale, baseReach);
        int extraHits = 0;
        for (LivingEntity victim : waveVictims) {
            int saved = victim.invulnerableTime;
            victim.invulnerableTime = 0;
            victim.hurt(dragon.level().damageSources().sonicBoom(dragon), 3.5F);
            victim.invulnerableTime = saved;
            victim.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 30, 0), dragon);
            extraHits++;
        }
        return extraHits;
    }

    /**
     * The kit's displacement and snare effects: what a marker does to a victim beyond damage.
     *
     * <p>Every push is a horizontal magnitude from {@link WardenDragonAttack}, scaled down by the
     * victim's knockback resistance exactly the way the sonic push is, because "the boss ignores your
     * knockback resistance" is not a rule this kit wants. A pull is measured toward the volume's origin -
     * the grab's origin, the dragon's front - and a launch away from it, so both read as extensions of
     * the shape that selected the victim. The snare is a vanilla Slowness effect with the dragon as its
     * source, so attribute modifiers, cleansing and immunity all behave the way they already do.
     */
    private static void effect(WardenDragonAttack attack, WardenDragonMarker marker,
                               WardenDragonEntity dragon, LivingEntity victim, Vec3 origin) {
        WardenDragonAttack.ImpactEffect effect = marker == WardenDragonMarker.SECONDARY_IMPACT
                ? attack.secondaryEffect() : attack.impactEffect();
        double resisted = 1.0 - victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
        switch (effect) {
            case PULL -> push(victim, origin.x - victim.getX(), origin.z - victim.getZ(),
                    WardenDragonAttack.EFFECT_PULL_HORIZONTAL, WardenDragonAttack.EFFECT_PULL_VERTICAL,
                    resisted);
            case LAUNCH -> push(victim, victim.getX() - origin.x, victim.getZ() - origin.z(),
                    WardenDragonAttack.EFFECT_LAUNCH_HORIZONTAL, WardenDragonAttack.EFFECT_LAUNCH_VERTICAL,
                    resisted);
            case SNARE -> victim.addEffect(new MobEffectInstance(
                    MobEffects.MOVEMENT_SLOWDOWN,
                    WardenDragonAttack.EFFECT_SNARE_TICKS,
                    WardenDragonAttack.EFFECT_SNARE_AMPLIFIER), dragon);
            case NONE -> { }
        }
    }

    /**
     * The attack's element, inflicted through the authoritative element system and nothing beside it.
     *
     * <p>{@code ElementManager.applyElement} owns the two-aura limit, the third-element reset, stacking,
     * capacity displacement, priority, events and every registered behaviour, and this path runs them
     * exactly as they run for any other caller - the boss tunes nothing here, not even a duration or an
     * intensity, because passing the system's own defaults is what keeps the dragon playing by the same
     * rules as a sigil or a charm. The source is the boss seam the element system already provides, with
     * the attack's own clip as the mechanic id, so an affliction can always be traced back to the skill
     * that caused it.
     */
    private static void afflict(WardenDragonEntity dragon, WardenDragonAttack attack, LivingEntity victim) {
        if (attack.elementId() == null) {
            return;
        }
        ElementManager.applyElement(victim, attack.elementId(), 0, 1,
                AfflictionSource.boss(dragon.getUUID(),
                        new ResourceLocation(Duality.MOD_ID,
                                attack.clipName().toLowerCase(Locale.ROOT))));
    }

    /** One resisted push along a horizontal direction. A zero-length direction is no push at all. */
    private static void push(LivingEntity victim, double dx, double dz,
                             double horizontal, double vertical, double resisted) {
        double lengthSqr = dx * dx + dz * dz;
        if (lengthSqr < 1.0e-4) {
            return;
        }
        double length = Math.sqrt(lengthSqr);
        victim.push(dx / length * horizontal * resisted, vertical * resisted,
                dz / length * horizontal * resisted);
    }

    /**
     * Sonic boom impact with reduced primary knockback and a softer secondary shockwave to prevent
     * the Phase I knockback treadmill.
     */
    private static void sonic(WardenDragonEntity dragon, LivingEntity victim, Vec3 origin,
                              boolean secondary) {
        float rageMult = com.ember.duality.boss.BossRageFormula.outgoingDamageMultiplier(
                dragon.getHealth(), dragon.getMaxHealth());
        float damage = (secondary
                ? WardenDragonAttack.SONIC_SECONDARY_DAMAGE
                : WardenDragonAttack.SONIC_DAMAGE) * rageMult;
        double pushH = secondary
                ? WardenDragonAttack.SONIC_SECONDARY_PUSH_HORIZONTAL
                : WardenDragonAttack.SONIC_PUSH_HORIZONTAL;
        double pushV = secondary
                ? WardenDragonAttack.SONIC_SECONDARY_PUSH_VERTICAL
                : WardenDragonAttack.SONIC_PUSH_VERTICAL;

        victim.hurt(dragon.level().damageSources().sonicBoom(dragon), damage);

        double resisted = 1.0 - victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
        Vec3 delta = victim.getEyePosition().subtract(origin);
        if (delta.lengthSqr() < 1.0e-4) {
            return;
        }
        Vec3 push = delta.normalize();
        victim.push(push.x * pushH * resisted, push.y * pushV * resisted, push.z * pushH * resisted);
    }

    /** Line-of-sight collider raycast so thick arena piers block sonic and breath streams. */
    private static boolean isOccluded(Level level, WardenDragonEntity dragon, Vec3 from, Vec3 to) {
        HitResult result = level.clip(new ClipContext(from, to,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, dragon));
        return result.getType() == HitResult.Type.BLOCK;
    }
}
