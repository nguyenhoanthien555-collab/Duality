package com.ember.duality.wardendragon;

import com.ember.duality.item.DualityDamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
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
 *
 * <p>THE ONE VANILLA RULE THAT HAD TO BE WORKED AROUND. {@code LivingEntity.hurt} refuses a second hit
 * while {@code invulnerableTime > 10} unless the new amount exceeds the last one, and a hit sets that to
 * 20. So a second instance lands cleanly only ten ticks after the first. {@code WD_GROUND_POUND} authors
 * its {@code SECONDARY_IMPACT} seven ticks after its {@code IMPACT} (44 then 51), which is inside that
 * gate: left alone, the artist's second shockwave would be a marker that fires and does nothing.
 * {@code WD_SONIC_ROAR}'s fourteen-tick gap (42 then 56) happens to clear it. Rather than let one attack
 * work by luck and the other silently fail, every secondary impact is spent through the window using
 * {@link DualityDamageTypes#through}'s technique - save, zero, deal, restore - so both behave the same and
 * neither depends on the gap the animator chose.
 *
 * <p>NO NUMBERS LIVE HERE EITHER. Reach, arc, height and damage kind come from
 * {@link WardenDragonAttack}; the shape test is {@link WardenDragonHitVolume}; melee damage is the
 * dragon's own {@code ATTACK_DAMAGE} attribute spent through vanilla's {@code doHurtTarget}, so melee
 * introduces no damage constant at all.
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
     * @param marker the marker that just fired; {@link WardenDragonMarker#SECONDARY_IMPACT} is what
     *               selects the invulnerability-window treatment described on this class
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
        Vec3 origin = WardenDragonHitVolume.origin(attack, dragon.position(), dragon.getBbHeight());
        Vec3 axis = attack.isRadial() ? null : WardenDragonHitVolume.axis(attack, dragon.getYRot());

        // Gather from a box, then re-test against the real shape. The box is only a broad phase: its
        // corners reach sqrt(2) of the reach, which is the overreach SkillTargetSelector documents fixing.
        List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class,
                WardenDragonHitVolume.gatheringBox(attack, origin, bbWidth));
        List<LivingEntity> victims = victims(attack, origin, axis, bbWidth, dragon, candidates,
                candidate -> candidate.isAlive() && !candidate.isSpectator() && !candidate.isAlliedTo(dragon),
                LivingEntity::getBoundingBox);

        boolean secondary = marker == WardenDragonMarker.SECONDARY_IMPACT;
        for (LivingEntity victim : victims) {
            spend(dragon, attack, victim, origin, secondary);
        }
        return victims.size();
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
        List<T> victims = new ArrayList<>();
        Set<T> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (T candidate : candidates) {
            if (candidate == null || candidate == self || !seen.add(candidate) || !eligible.test(candidate)) {
                continue;
            }
            if (WardenDragonHitVolume.covers(attack, origin, axis, bbWidth, boxOf.apply(candidate))) {
                victims.add(candidate);
            }
        }
        return victims;
    }

    /**
     * One damage instance, with the invulnerability window opened first if this is a secondary impact.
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
            deal(dragon, attack, victim, origin);
            return;
        }
        int saved = victim.invulnerableTime;
        victim.invulnerableTime = 0;
        deal(dragon, attack, victim, origin);
        victim.invulnerableTime = saved;
    }

    private static void deal(WardenDragonEntity dragon, WardenDragonAttack attack, LivingEntity victim,
                             Vec3 origin) {
        switch (attack.damageKind()) {
            // The ATTACK_DAMAGE attribute and ATTACK_KNOCKBACK, spent by vanilla's own melee path so that
            // enchantments, mob effects, shields and kill credit all behave the way they do for any mob.
            case MELEE -> dragon.doHurtTarget(victim);
            case SONIC -> sonic(dragon, victim, origin);
        }
    }

    /**
     * Vanilla's sonic boom, reproduced: flat damage of a type armour does not reduce, then a push scaled
     * down by the target's knockback resistance.
     *
     * <p>The push is measured from the volume's own origin rather than from the dragon's eyes, so the
     * direction a victim is thrown matches the shape that selected it instead of being a second, slightly
     * different idea of where the roar came from. Pushed whether or not the damage landed, which is what
     * {@code SonicBoom.tick} does.
     */
    private static void sonic(WardenDragonEntity dragon, LivingEntity victim, Vec3 origin) {
        victim.hurt(dragon.level().damageSources().sonicBoom(dragon), WardenDragonAttack.SONIC_DAMAGE);

        double resisted = 1.0 - victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
        Vec3 push = victim.getEyePosition().subtract(origin).normalize();
        victim.push(push.x * WardenDragonAttack.SONIC_PUSH_HORIZONTAL * resisted,
                push.y * WardenDragonAttack.SONIC_PUSH_VERTICAL * resisted,
                push.z * WardenDragonAttack.SONIC_PUSH_HORIZONTAL * resisted);
    }
}
