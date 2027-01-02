package com.ember.duality.wardendragon;

import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementApplication;
import com.ember.duality.element.ElementIds;
import com.ember.duality.entity.mob.V4MobVfxPacket;
import com.ember.duality.item.DualityDamageTypes;
import com.ember.duality.registry.ModSounds;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Phase-escalating arena hazards &amp; proactive tactical combat skills for {@link WardenDragonEntity},
 * keeping {@code WardenDragonTimingsTest}'s 1:1 21-clip contract intact while giving the boss
 * commanding anti-air, anti-underground/anti-cheese, and ranged-pressure capabilities:
 * <ol>
 *   <li><b>Resonant Sculk Mines</b> (Phase 2+): seeded by {@code SCULK_TENDRIL_CAST} &amp; {@code SCULK_BURST}.</li>
 *   <li><b>Tectonic Aftershock Wave</b> (Phase 2+): jumpable expanding tremor ring after {@code GROUND_POUND} &amp; {@code DIVE_IMPACT}.</li>
 *   <li><b>Echoing Sonic Rift</b> (Phase 3+): lingering sonic fissure echoing {@code SONIC_ROAR} after 36 ticks.</li>
 *   <li><b>Prismatic Crystal Volley</b> (Phase 3+): 4 staggered crystal shards launched after {@code CRYSTAL_ERUPTION}.</li>
 *   <li><b>Sky-Piercing Anti-Air Sonic Boom</b> (All Phases): 3D-aimed piercing beam punishing flying/elevated/far targets.</li>
 *   <li><b>Abyssal Burrow Eruption</b> (All Phases): 3 tracking subterranean sculk spires erupting directly under burrowed/occluded targets.</li>
 *   <li><b>Sculk Seeking Orbs</b> (All Phases): 3 dorsal sculk-soul spheres curving onto 3D targets so the boss never feels passive.</li>
 *   <li><b>Abyssal Gravity Drag</b> (All Phases): swirling abyssal vortex pulling flying/kiting foes downward and inward.</li>
 * </ol>
 */
public final class WardenDragonHazardManager {

    private static final ResourceLocation HAZARD_ABILITY_ID =
            new ResourceLocation("duality", "warden_dragon_hazard");

    private static final int COLOR_SCULK_CYAN = 0xFF1FE8D2;
    private static final int COLOR_TECTONIC = 0xFF39B8C8;
    private static final int COLOR_SONIC_RIFT = 0xFF66F6FF;
    private static final int COLOR_CRYSTAL = 0xFF8BE2FF;
    private static final int COLOR_ANTIAIR_SONIC = 0xFF42F8FF;
    private static final int COLOR_BURROW_SPIRE = 0xFF22D8C4;
    private static final int COLOR_SEEKING_ORB = 0xFF5AF2E0;
    private static final int COLOR_GRAVITY_DRAG = 0xFF3CA6F0;

    public static final int MINE_LIFE_TICKS = 70;
    public static final double MINE_TRIGGER_RADIUS = 1.85;
    public static final double MINE_BLAST_RADIUS = 2.85;
    public static final int AFTERSHOCK_DELAY_TICKS = 14;
    public static final int AFTERSHOCK_DURATION_TICKS = 28;
    public static final double AFTERSHOCK_START_RADIUS = 4.0;
    public static final double AFTERSHOCK_END_RADIUS = 14.5;
    public static final double AFTERSHOCK_JUMP_CLEARANCE = 0.95;
    public static final int SONIC_RIFT_DELAY_TICKS = 36;
    public static final int CRYSTAL_SHARD_COUNT = 4;
    public static final int CRYSTAL_SHARD_FLIGHT = 10;

    public static final int ANTIAIR_CHARGE_TICKS = 16;
    public static final double ANTIAIR_BEAM_RADIUS = 1.45;
    public static final int BURROW_WARN_TICKS = 14;
    public static final double BURROW_BLAST_RADIUS = 2.65;
    public static final int SEEKING_ORB_FLIGHT_TICKS = 14;
    public static final int GRAVITY_DRAG_DURATION_TICKS = 24;
    public static final double GRAVITY_DRAG_RADIUS = 5.2;

    private static final class SculkMine {
        final double x, y, z;
        int ticksLeft;
        SculkMine(double x, double y, double z, int ticksLeft) {
            this.x = x; this.y = y; this.z = z; this.ticksLeft = ticksLeft;
        }
    }

    private static final class AftershockWave {
        final double x, y, z;
        int delayTicks;
        int elapsedTicks;
        boolean emittedVfx;
        final Set<UUID> hit = new HashSet<>();
        AftershockWave(double x, double y, double z) {
            this.x = x; this.y = y; this.z = z;
            this.delayTicks = AFTERSHOCK_DELAY_TICKS;
        }
    }

    private static final class SonicRift {
        final double ox, oy, oz, ex, ey, ez;
        int ticksLeft;
        SonicRift(double ox, double oy, double oz, double ex, double ey, double ez) {
            this.ox = ox; this.oy = oy; this.oz = oz;
            this.ex = ex; this.ey = ey; this.ez = ez;
            this.ticksLeft = SONIC_RIFT_DELAY_TICKS;
        }
    }

    private static final class CrystalShard {
        final double sx, sy, sz;
        int launchDelay;
        int flightTicks;
        Vec3 aim;
        LivingEntity target;
        CrystalShard(double sx, double sy, double sz, int launchDelay) {
            this.sx = sx; this.sy = sy; this.sz = sz; this.launchDelay = launchDelay;
        }
    }

    private static final class AntiAirSonic {
        Vec3 origin;
        Vec3 targetPoint;
        LivingEntity target;
        int ticksLeft;
        AntiAirSonic(Vec3 origin, Vec3 targetPoint, LivingEntity target) {
            this.origin = origin;
            this.targetPoint = targetPoint;
            this.target = target;
            this.ticksLeft = ANTIAIR_CHARGE_TICKS;
        }
    }

    private static final class BurrowSpire {
        int spawnDelay;
        int warnTicks;
        double x, y, z;
        boolean warned;
        LivingEntity trackTarget;
        BurrowSpire(int spawnDelay, LivingEntity trackTarget, Vec3 fallbackPos) {
            this.spawnDelay = spawnDelay;
            this.warnTicks = BURROW_WARN_TICKS;
            this.trackTarget = trackTarget;
            this.x = fallbackPos.x;
            this.y = fallbackPos.y;
            this.z = fallbackPos.z;
        }
    }

    private static final class SeekingOrb {
        int launchDelay;
        int flightTicks;
        int index;
        Vec3 aim;
        LivingEntity target;
        SeekingOrb(int index, int launchDelay, LivingEntity target) {
            this.index = index;
            this.launchDelay = launchDelay;
            this.target = target;
        }
    }

    private static final class GravityVortex {
        double x, y, z;
        int ticksLeft;
        GravityVortex(double x, double y, double z) {
            this.x = x; this.y = y; this.z = z;
            this.ticksLeft = GRAVITY_DRAG_DURATION_TICKS;
        }
    }

    private final List<SculkMine> mines = new ArrayList<>(8);
    private final List<AftershockWave> aftershocks = new ArrayList<>(4);
    private final List<SonicRift> rifts = new ArrayList<>(4);
    private final List<CrystalShard> shards = new ArrayList<>(8);

    private final List<AntiAirSonic> antiAirSonics = new ArrayList<>(2);
    private final List<BurrowSpire> burrowSpires = new ArrayList<>(6);
    private final List<SeekingOrb> seekingOrbs = new ArrayList<>(6);
    private final List<GravityVortex> gravityVortices = new ArrayList<>(2);

    private int activeGlobalCooldown = 28;
    private int antiAirSonicCooldown = 20;
    private int burrowCooldown = 36;
    private int seekingOrbsCooldown = 48;
    private int gravityDragCooldown = 64;

    // ---- Pure math helpers for headless unit testing ----

    public static boolean enablesSculkMines(WardenDragonBossPhase phase) {
        return phase != null && phase.atLeast(WardenDragonBossPhase.WRATH);
    }

    public static boolean enablesAftershockWave(WardenDragonBossPhase phase) {
        return phase != null && phase.atLeast(WardenDragonBossPhase.WRATH);
    }

    public static boolean enablesSonicRift(WardenDragonBossPhase phase) {
        return phase != null && phase.atLeast(WardenDragonBossPhase.WARDENS_FURY);
    }

    public static boolean enablesCrystalVolley(WardenDragonBossPhase phase) {
        return phase != null && phase.atLeast(WardenDragonBossPhase.WARDENS_FURY);
    }

    public static double aftershockRadiusAt(int elapsedTicks) {
        double frac = Math.max(0.0, Math.min(1.0, elapsedTicks / (double) AFTERSHOCK_DURATION_TICKS));
        return AFTERSHOCK_START_RADIUS + (AFTERSHOCK_END_RADIUS - AFTERSHOCK_START_RADIUS) * frac;
    }

    public static boolean aftershockHits(double distFromCenter, double targetY, double ringY, double ringRadius) {
        if (targetY > ringY + AFTERSHOCK_JUMP_CLEARANCE) {
            return false; // Cleanly jumped over the ground shockwave!
        }
        return Math.abs(distFromCenter - ringRadius) <= 1.15;
    }

    /** True when target is flying, perched high, or kiting far enough to warrant a 3D Anti-Air Sonic Boom. */
    public static boolean shouldTriggerAntiAirSonic(double targetY, double dragonY,
                                                    boolean targetOnGround, double horizDist) {
        double dy = targetY - dragonY;
        return dy >= 2.0 || (!targetOnGround && dy >= 1.2) || horizDist >= 11.5;
    }

    /** True when target has burrowed below the dragon or hidden behind terrain/walls. */
    public static boolean shouldTriggerBurrowEruption(double targetY, double dragonY, boolean hasLineOfSight) {
        return targetY <= dragonY - 1.2 || !hasLineOfSight;
    }

    /** 3D segment-vs-AABB hit test for the block-piercing Anti-Air Sonic Boom. */
    public static boolean antiAirSonicHitsBox(Vec3 origin, Vec3 beamEnd, AABB targetBox) {
        AABB expanded = targetBox.inflate(ANTIAIR_BEAM_RADIUS);
        return expanded.contains(origin)
                || expanded.contains(beamEnd)
                || expanded.clip(origin, beamEnd).isPresent();
    }

    public void clear() {
        mines.clear();
        aftershocks.clear();
        rifts.clear();
        shards.clear();
        antiAirSonics.clear();
        burrowSpires.clear();
        seekingOrbs.clear();
        gravityVortices.clear();
    }

    /** Hook invoked on server-side {@link WardenDragonMarker#IMPACT}. */
    public void onImpactMarker(WardenDragonEntity dragon, WardenDragonAttack attack) {
        if (!(dragon.level() instanceof ServerLevel sl) || !dragon.isAlive()) return;
        WardenDragonBossPhase phase = dragon.currentBossPhase();
        Vec3 origin = WardenDragonImpact.volumeOrigin(dragon, attack);

        if ((attack == WardenDragonAttack.SCULK_TENDRIL_CAST || attack == WardenDragonAttack.SCULK_BURST)
                && enablesSculkMines(phase)) {
            int count = phase.atLeast(WardenDragonBossPhase.WARDENS_FURY) ? 5 : 3;
            double baseAngle = dragon.getRandom().nextDouble() * Math.PI * 2.0;
            for (int i = 0; i < count; i++) {
                if (mines.size() >= 10) mines.remove(0);
                double ang = baseAngle + (Math.PI * 2.0 * i / count);
                double dist = 4.2 + dragon.getRandom().nextDouble() * 4.5;
                double mx = origin.x + Math.cos(ang) * dist;
                double mz = origin.z + Math.sin(ang) * dist;
                double my = dragon.getY();
                mines.add(new SculkMine(mx, my, mz, MINE_LIFE_TICKS));
                V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WD_SCULK_MINE,
                        mx, my + 0.15, mz, MINE_BLAST_RADIUS, 0.0, 0.0, COLOR_SCULK_CYAN);
            }
        }

        if ((attack == WardenDragonAttack.GROUND_POUND || attack == WardenDragonAttack.DIVE_IMPACT)
                && enablesAftershockWave(phase)) {
            if (aftershocks.size() < 4) {
                aftershocks.add(new AftershockWave(origin.x, dragon.getY(), origin.z));
            }
        }

        if (attack == WardenDragonAttack.SONIC_ROAR && enablesSonicRift(phase)) {
            Vec3 axis = WardenDragonHitVolume.axis(attack, dragon.yBodyRot);
            double len = 18.0;
            Vec3 start = origin.add(axis.scale(2.0));
            Vec3 end = origin.add(axis.scale(len));
            rifts.add(new SonicRift(start.x, dragon.getY() + 0.3, start.z, end.x, dragon.getY() + 0.3, end.z));
            V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WD_SONIC_RIFT,
                    start.x, dragon.getY() + 0.35, start.z, end.x, dragon.getY() + 0.35, end.z, COLOR_SONIC_RIFT);
        }

        if (attack == WardenDragonAttack.CRYSTAL_ERUPTION && enablesCrystalVolley(phase)) {
            double baseAngle = dragon.getRandom().nextDouble() * Math.PI * 2.0;
            for (int i = 0; i < CRYSTAL_SHARD_COUNT; i++) {
                double ang = baseAngle + (Math.PI * 2.0 * i / CRYSTAL_SHARD_COUNT);
                double sx = origin.x + Math.cos(ang) * 4.5;
                double sy = dragon.getY() + 3.2;
                double sz = origin.z + Math.sin(ang) * 4.5;
                shards.add(new CrystalShard(sx, sy, sz, 6 + i * 6));
            }
        }
    }

    public void tick(WardenDragonEntity dragon) {
        if (!(dragon.level() instanceof ServerLevel sl) || !dragon.isAlive()) {
            clear();
            return;
        }
        tickMines(dragon, sl);
        tickAftershocks(dragon, sl);
        tickRifts(dragon, sl);
        tickShards(dragon, sl);
        tickAntiAirSonics(dragon, sl);
        tickBurrowSpires(dragon, sl);
        tickSeekingOrbs(dragon, sl);
        tickGravityVortices(dragon, sl);
        tickProactiveTacticalSkills(dragon, sl);
    }

    private void tickProactiveTacticalSkills(WardenDragonEntity dragon, ServerLevel sl) {
        if (activeGlobalCooldown > 0) activeGlobalCooldown--;
        if (antiAirSonicCooldown > 0) antiAirSonicCooldown--;
        if (burrowCooldown > 0) burrowCooldown--;
        if (seekingOrbsCooldown > 0) seekingOrbsCooldown--;
        if (gravityDragCooldown > 0) gravityDragCooldown--;

        if (dragon.getCombat().state() == WardenDragonState.PHASE_TRANSITION
                || dragon.getCombat().state().isTerminal()) {
            return;
        }
        LivingEntity target = dragon.getTarget();
        if (target == null || !target.isAlive() || !isValidVictim(dragon, target)) {
            return;
        }
        if (activeGlobalCooldown > 0) {
            return;
        }

        double horizDist = Math.hypot(target.getX() - dragon.getX(), target.getZ() - dragon.getZ());
        if (horizDist > 42.0) {
            return;
        }

        WardenDragonBossPhase phase = dragon.currentBossPhase();
        boolean highPhase = phase.atLeast(WardenDragonBossPhase.WARDENS_FURY);
        boolean midPhase = phase.atLeast(WardenDragonBossPhase.WRATH);

        // 1. Sky-Piercing Anti-Air Sonic Boom: fires directly in 3D at flying, elevated, or distant targets!
        if (antiAirSonicCooldown <= 0 && antiAirSonics.isEmpty()
                && shouldTriggerAntiAirSonic(target.getY(), dragon.getY(), target.onGround(), horizDist)) {
            Vec3 mouth = WardenDragonHitVolume.mouthOrigin(dragon.position(), dragon.getBbHeight(), dragon.yBodyRot);
            Vec3 aim = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
            antiAirSonics.add(new AntiAirSonic(mouth, aim, target));
            sl.playSound(null, mouth.x, mouth.y, mouth.z, ModSounds.WD_SONIC_CHARGE.get(),
                    SoundSource.HOSTILE, 1.35F, 1.15F);
            V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WD_ANTIAIR_SONIC,
                    mouth.x, mouth.y, mouth.z, aim.x, aim.y, aim.z, COLOR_ANTIAIR_SONIC);
            antiAirSonicCooldown = highPhase ? 56 : (midPhase ? 66 : 76);
            activeGlobalCooldown = 36;
            return;
        }

        // 2. Abyssal Burrow Eruption: punishes subterranean tunneling, wall-hiding, or periodic pressure!
        boolean burrowedOrHidden = shouldTriggerBurrowEruption(target.getY(), dragon.getY(), dragon.hasLineOfSight(target));
        if (burrowCooldown <= 0 && burrowSpires.isEmpty() && (burrowedOrHidden || horizDist <= 24.0)) {
            Vec3 fallback = target.position();
            for (int i = 0; i < 3; i++) {
                burrowSpires.add(new BurrowSpire(i * 9, target, fallback));
            }
            sl.playSound(null, dragon.getX(), dragon.getY() + 2.0, dragon.getZ(),
                    ModSounds.WD_STEP_HEAVY.get(), SoundSource.HOSTILE, 1.35F, 0.72F);
            burrowCooldown = burrowedOrHidden ? 62 : (highPhase ? 78 : 96);
            activeGlobalCooldown = 40;
            return;
        }

        // 3. Abyssal Gravity Drag: pulls hovering/kiting targets downward and inward toward melee reach!
        if (gravityDragCooldown <= 0 && gravityVortices.isEmpty()
                && ((target.getY() - dragon.getY() >= 1.8) || (horizDist >= 7.5 && horizDist <= 24.0))) {
            gravityVortices.add(new GravityVortex(target.getX(), target.getY() + target.getBbHeight() * 0.4, target.getZ()));
            sl.playSound(null, target.getX(), target.getY(), target.getZ(),
                    ModSounds.MILESTONE_GRAVITY_TUG.get(), SoundSource.HOSTILE, 1.20F, 0.78F);
            V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WD_GRAVITY_DRAG,
                    target.getX(), target.getY() + 0.25, target.getZ(),
                    GRAVITY_DRAG_RADIUS, GRAVITY_DRAG_DURATION_TICKS, 0.0, COLOR_GRAVITY_DRAG);
            gravityDragCooldown = highPhase ? 98 : 122;
            activeGlobalCooldown = 36;
            return;
        }

        // 4. Sculk Seeking Orbs: active 3D homing pressure so Warden Dragon is never passive!
        if (seekingOrbsCooldown <= 0 && seekingOrbs.isEmpty() && horizDist <= 32.0) {
            for (int i = 0; i < 3; i++) {
                seekingOrbs.add(new SeekingOrb(i, i * 6, target));
            }
            sl.playSound(null, dragon.getX(), dragon.getY() + 3.5, dragon.getZ(),
                    ModSounds.WD_SONIC_CHARGE.get(), SoundSource.HOSTILE, 1.05F, 1.42F);
            seekingOrbsCooldown = highPhase ? 76 : (midPhase ? 90 : 108);
            activeGlobalCooldown = 38;
        }
    }

    private void tickAntiAirSonics(WardenDragonEntity dragon, ServerLevel sl) {
        Iterator<AntiAirSonic> it = antiAirSonics.iterator();
        while (it.hasNext()) {
            AntiAirSonic s = it.next();
            s.ticksLeft--;
            // Track target gently during first half of charge, then lock final 6t for fair dodge counterplay
            if (s.ticksLeft > 6 && s.target != null && s.target.isAlive()) {
                s.origin = WardenDragonHitVolume.mouthOrigin(dragon.position(), dragon.getBbHeight(), dragon.yBodyRot);
                s.targetPoint = s.target.position().add(0.0, s.target.getBbHeight() * 0.5, 0.0);
            }
            if (s.ticksLeft <= 0) {
                Vec3 dir = s.targetPoint.subtract(s.origin);
                double len = Math.max(4.0, dir.length() + 4.0);
                Vec3 norm = dir.lengthSqr() > 1e-4 ? dir.normalize() : Vec3.directionFromRotation(0.0F, dragon.yBodyRot);
                Vec3 beamEnd = s.origin.add(norm.scale(len));

                sl.playSound(null, s.origin.x, s.origin.y, s.origin.z,
                        ModSounds.WD_SONIC_BLAST.get(), SoundSource.HOSTILE, 1.65F, 1.08F);
                sl.playSound(null, s.targetPoint.x, s.targetPoint.y, s.targetPoint.z,
                        ModSounds.WD_SONIC_BLAST.get(), SoundSource.HOSTILE, 1.25F, 1.18F);

                AABB search = new AABB(s.origin, beamEnd).inflate(ANTIAIR_BEAM_RADIUS + 1.5);
                for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, search)) {
                    if (!isValidVictim(dragon, e)) continue;
                    if (!antiAirSonicHitsBox(s.origin, beamEnd, e.getBoundingBox())) continue;
                    DualityDamageTypes.through(e, e.damageSources().sonicBoom(dragon), 13.0F);
                    e.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 55, 0));
                    ElementAPI.apply(ElementApplication.fromAbility(e, ElementIds.DARKNESS, 1, 80, dragon, HAZARD_ABILITY_ID));
                    // Ground aerial targets with a downward sonic slam!
                    if (!e.onGround()) {
                        double resist = Math.max(0.25, 1.0 - e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
                        Vec3 v = e.getDeltaMovement();
                        e.setDeltaMovement(v.x * 0.65, Math.min(v.y, -0.45 * resist), v.z * 0.65);
                        e.hurtMarked = true;
                    }
                }
                it.remove();
            }
        }
    }

    private void tickBurrowSpires(WardenDragonEntity dragon, ServerLevel sl) {
        Iterator<BurrowSpire> it = burrowSpires.iterator();
        while (it.hasNext()) {
            BurrowSpire b = it.next();
            if (b.spawnDelay > 0) {
                b.spawnDelay--;
                continue;
            }
            if (!b.warned) {
                b.warned = true;
                if (b.trackTarget != null && b.trackTarget.isAlive()) {
                    b.x = b.trackTarget.getX();
                    b.y = b.trackTarget.getY();
                    b.z = b.trackTarget.getZ();
                }
                V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WD_BURROW_ERUPTION,
                        b.x, b.y + 0.08, b.z, BURROW_BLAST_RADIUS, 0.0, 0.0, COLOR_BURROW_SPIRE);
                continue;
            }
            if (--b.warnTicks <= 0) {
                sl.playSound(null, b.x, b.y, b.z, ModSounds.WD_HEAVY_SLAM.get(),
                        SoundSource.HOSTILE, 1.10F, 1.15F);
                V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WD_BURROW_ERUPTION,
                        b.x, b.y + 0.08, b.z, BURROW_BLAST_RADIUS, 1.0, 0.0, COLOR_BURROW_SPIRE);
                AABB blast = new AABB(
                        b.x - BURROW_BLAST_RADIUS, b.y - 1.5, b.z - BURROW_BLAST_RADIUS,
                        b.x + BURROW_BLAST_RADIUS, b.y + 4.2, b.z + BURROW_BLAST_RADIUS);
                for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, blast)) {
                    if (!isValidVictim(dragon, e)) continue;
                    double hd = Math.hypot(e.getX() - b.x, e.getZ() - b.z);
                    if (hd > BURROW_BLAST_RADIUS + e.getBbWidth() * 0.45) continue;
                    DualityDamageTypes.through(e, e.damageSources().sonicBoom(dragon), 10.5F);
                    e.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 45, 0));
                    ElementAPI.apply(ElementApplication.fromAbility(e, ElementIds.DARKNESS, 1, 75, dragon, HAZARD_ABILITY_ID));
                    double resist = 1.0 - e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
                    if (resist > 0.05) {
                        e.push(0.0, 0.38 * resist, 0.0);
                        e.hurtMarked = true;
                    }
                }
                it.remove();
            }
        }
    }

    private void tickSeekingOrbs(WardenDragonEntity dragon, ServerLevel sl) {
        Iterator<SeekingOrb> it = seekingOrbs.iterator();
        while (it.hasNext()) {
            SeekingOrb orb = it.next();
            if (orb.launchDelay > 0) {
                orb.launchDelay--;
                if (orb.launchDelay == 0) {
                    LivingEntity tgt = orb.target != null && orb.target.isAlive() ? orb.target : dragon.getTarget();
                    if (tgt != null && tgt.isAlive() && isValidVictim(dragon, tgt)) {
                        orb.target = tgt;
                        double ang = Math.toRadians(dragon.yBodyRot + (orb.index - 1) * 55.0);
                        double sx = dragon.getX() - Math.sin(ang) * 2.6;
                        double sy = dragon.getY() + dragon.getBbHeight() * 0.72;
                        double sz = dragon.getZ() + Math.cos(ang) * 2.6;
                        orb.aim = tgt.position().add(0.0, tgt.getBbHeight() * 0.5, 0.0);
                        orb.flightTicks = SEEKING_ORB_FLIGHT_TICKS;
                        sl.playSound(null, sx, sy, sz, ModSounds.WISP_CAST.get(),
                                SoundSource.HOSTILE, 0.90F, 0.78F + orb.index * 0.09F);
                        V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WD_SEEKING_ORB,
                                sx, sy, sz, orb.aim.x, orb.aim.y, orb.aim.z, COLOR_SEEKING_ORB);
                    } else {
                        it.remove();
                    }
                }
            } else if (orb.flightTicks > 0 && --orb.flightTicks == 0) {
                if (orb.target != null && orb.aim != null && orb.target.isAlive() && isValidVictim(dragon, orb.target)) {
                    Vec3 c = orb.target.position().add(0.0, orb.target.getBbHeight() * 0.5, 0.0);
                    double hitR = 2.4 + orb.target.getBbWidth() * 0.45;
                    if (c.distanceToSqr(orb.aim) <= hitR * hitR) {
                        DualityDamageTypes.through(orb.target, orb.target.damageSources().sonicBoom(dragon), 6.5F);
                        orb.target.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 35, 0));
                        ElementAPI.apply(ElementApplication.fromAbility(orb.target, ElementIds.DARKNESS, 1, 65, dragon, HAZARD_ABILITY_ID));
                        sl.playSound(null, orb.aim.x, orb.aim.y, orb.aim.z, ModSounds.ABYSSAL_SUNDER.get(),
                                SoundSource.HOSTILE, 0.85F, 1.15F);
                    }
                }
                it.remove();
            }
        }
    }

    private void tickGravityVortices(WardenDragonEntity dragon, ServerLevel sl) {
        Iterator<GravityVortex> it = gravityVortices.iterator();
        while (it.hasNext()) {
            GravityVortex g = it.next();
            g.ticksLeft--;
            AABB box = new AABB(
                    g.x - GRAVITY_DRAG_RADIUS, g.y - 3.5, g.z - GRAVITY_DRAG_RADIUS,
                    g.x + GRAVITY_DRAG_RADIUS, g.y + 5.5, g.z + GRAVITY_DRAG_RADIUS);
            boolean pulsePull = (g.ticksLeft % 4 == 0);
            boolean finalBurst = (g.ticksLeft <= 0);
            if (pulsePull || finalBurst) {
                for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box)) {
                    if (!isValidVictim(dragon, e)) continue;
                    double hd = Math.hypot(e.getX() - g.x, e.getZ() - g.z);
                    if (hd > GRAVITY_DRAG_RADIUS + e.getBbWidth() * 0.4) continue;
                    if (pulsePull) {
                        Vec3 towardDragon = dragon.position().subtract(e.position()).multiply(1.0, 0.0, 1.0);
                        Vec3 pullH = towardDragon.lengthSqr() > 1e-4 ? towardDragon.normalize().scale(0.18) : Vec3.ZERO;
                        double pullY = !e.onGround() || e.getY() > dragon.getY() + 1.0 ? -0.24 : 0.0;
                        e.setDeltaMovement(e.getDeltaMovement().add(pullH.x, pullY, pullH.z));
                        e.hurtMarked = true;
                    }
                    if (finalBurst) {
                        DualityDamageTypes.through(e, e.damageSources().sonicBoom(dragon), 6.5F);
                        e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 45, 0));
                        ElementAPI.apply(ElementApplication.fromAbility(e, ElementIds.DARKNESS, 1, 70, dragon, HAZARD_ABILITY_ID));
                    }
                }
            }
            if (finalBurst) {
                sl.playSound(null, g.x, g.y, g.z, ModSounds.WD_HEAVY_SLAM.get(),
                        SoundSource.HOSTILE, 0.90F, 0.80F);
                it.remove();
            }
        }
    }

    private void tickMines(WardenDragonEntity dragon, ServerLevel sl) {
        Iterator<SculkMine> it = mines.iterator();
        while (it.hasNext()) {
            SculkMine m = it.next();
            m.ticksLeft--;
            boolean triggered = m.ticksLeft <= 0;
            if (!triggered && m.ticksLeft <= MINE_LIFE_TICKS - 14) {
                AABB trigBox = new AABB(m.x - MINE_TRIGGER_RADIUS, m.y - 1.0, m.z - MINE_TRIGGER_RADIUS,
                        m.x + MINE_TRIGGER_RADIUS, m.y + 2.4, m.z + MINE_TRIGGER_RADIUS);
                for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, trigBox)) {
                    if (isValidVictim(dragon, e)) {
                        triggered = true;
                        break;
                    }
                }
            }
            if (triggered) {
                sl.playSound(null, m.x, m.y, m.z, ModSounds.WD_HEAVY_SLAM.get(),
                        SoundSource.HOSTILE, 0.95F, 1.35F);
                V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WD_SCULK_MINE,
                        m.x, m.y + 0.25, m.z, MINE_BLAST_RADIUS, 1.0, 0.0, COLOR_SCULK_CYAN);
                AABB blast = new AABB(m.x - MINE_BLAST_RADIUS, m.y - 1.2, m.z - MINE_BLAST_RADIUS,
                        m.x + MINE_BLAST_RADIUS, m.y + 3.0, m.z + MINE_BLAST_RADIUS);
                for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, blast)) {
                    if (!isValidVictim(dragon, e)) continue;
                    if (Math.hypot(e.getX() - m.x, e.getZ() - m.z) > MINE_BLAST_RADIUS) continue;
                    DualityDamageTypes.through(e, e.damageSources().sonicBoom(dragon), 8.0F);
                    e.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0));
                    ElementAPI.apply(ElementApplication.fromAbility(e, ElementIds.DARKNESS, 1, 70, dragon, HAZARD_ABILITY_ID));
                }
                it.remove();
            }
        }
    }

    private void tickAftershocks(WardenDragonEntity dragon, ServerLevel sl) {
        Iterator<AftershockWave> it = aftershocks.iterator();
        while (it.hasNext()) {
            AftershockWave w = it.next();
            if (w.delayTicks > 0) {
                w.delayTicks--;
                continue;
            }
            if (!w.emittedVfx) {
                w.emittedVfx = true;
                sl.playSound(null, w.x, w.y, w.z, ModSounds.WD_STEP_HEAVY.get(),
                        SoundSource.HOSTILE, 1.4F, 0.72F);
                V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WD_AFTERSHOCK_RING,
                        w.x, w.y + 0.16, w.z, AFTERSHOCK_END_RADIUS, AFTERSHOCK_DURATION_TICKS, 0.0, COLOR_TECTONIC);
            }
            double r = aftershockRadiusAt(w.elapsedTicks);
            AABB box = new AABB(w.x - r - 1.5, w.y - 1.2, w.z - r - 1.5,
                    w.x + r + 1.5, w.y + 2.0, w.z + r + 1.5);
            for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box)) {
                if (!isValidVictim(dragon, e) || w.hit.contains(e.getUUID())) continue;
                double dist = Math.hypot(e.getX() - w.x, e.getZ() - w.z);
                if (aftershockHits(dist, e.getY(), w.y, r)) {
                    w.hit.add(e.getUUID());
                    DualityDamageTypes.through(e, dragon.damageSources().mobAttack(dragon), 9.0F);
                    Vec3 away = e.position().subtract(w.x, w.y, w.z).multiply(1.0, 0.0, 1.0);
                    if (away.lengthSqr() > 1e-4) {
                        Vec3 n = away.normalize();
                        e.push(n.x * 0.55, 0.28, n.z * 0.55);
                        e.hurtMarked = true;
                    }
                    ElementAPI.apply(ElementApplication.fromAbility(e, ElementIds.EARTH, 1, 80, dragon, HAZARD_ABILITY_ID));
                }
            }
            w.elapsedTicks++;
            if (w.elapsedTicks > AFTERSHOCK_DURATION_TICKS) {
                it.remove();
            }
        }
    }

    private void tickRifts(WardenDragonEntity dragon, ServerLevel sl) {
        Iterator<SonicRift> it = rifts.iterator();
        while (it.hasNext()) {
            SonicRift r = it.next();
            if (--r.ticksLeft <= 0) {
                sl.playSound(null, (r.ox + r.ex) * 0.5, r.oy, (r.oz + r.ez) * 0.5,
                        ModSounds.WD_SONIC_BLAST.get(), SoundSource.HOSTILE, 1.15F, 1.25F);
                Vec3 a = new Vec3(r.ox, r.oy, r.oz);
                Vec3 b = new Vec3(r.ex, r.ey, r.ez);
                AABB box = new AABB(a, b).inflate(2.2);
                for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box)) {
                    if (!isValidVictim(dragon, e)) continue;
                    Vec3 center = e.position().add(0.0, e.getBbHeight() * 0.5, 0.0);
                    if (distToSegSq(center, a, b) <= 2.1 * 2.1) {
                        DualityDamageTypes.through(e, e.damageSources().sonicBoom(dragon), 9.5F);
                        ElementAPI.apply(ElementApplication.fromAbility(e, ElementIds.DARKNESS, 1, 80, dragon, HAZARD_ABILITY_ID));
                    }
                }
                it.remove();
            }
        }
    }

    private void tickShards(WardenDragonEntity dragon, ServerLevel sl) {
        LivingEntity target = dragon.getTarget();
        Iterator<CrystalShard> it = shards.iterator();
        while (it.hasNext()) {
            CrystalShard s = it.next();
            if (s.launchDelay > 0) {
                s.launchDelay--;
                if (s.launchDelay == 0) {
                    if (target != null && target.isAlive() && isValidVictim(dragon, target)) {
                        s.target = target;
                        s.aim = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
                        s.flightTicks = CRYSTAL_SHARD_FLIGHT;
                        sl.playSound(null, s.sx, s.sy, s.sz, ModSounds.TRIDENT_THROW.get(),
                                SoundSource.HOSTILE, 0.75F, 1.28F);
                        V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WD_CRYSTAL_SHARD,
                                s.sx, s.sy, s.sz, s.aim.x, s.aim.y, s.aim.z, COLOR_CRYSTAL);
                    } else {
                        it.remove();
                    }
                }
            } else if (s.flightTicks > 0 && --s.flightTicks == 0) {
                if (s.target != null && s.aim != null && s.target.isAlive() && isValidVictim(dragon, s.target)) {
                    Vec3 c = s.target.position().add(0.0, s.target.getBbHeight() * 0.55, 0.0);
                    if (c.distanceToSqr(s.aim) <= 4.0) {
                        DualityDamageTypes.through(s.target, s.target.damageSources().indirectMagic(dragon, dragon), 7.0F);
                        ElementAPI.apply(ElementApplication.fromAbility(s.target, ElementIds.ICE, 1, 70, dragon, HAZARD_ABILITY_ID));
                        sl.playSound(null, s.aim.x, s.aim.y, s.aim.z, ModSounds.ELEMENT_ICE_IMPACT.get(),
                                SoundSource.HOSTILE, 0.75F, 1.15F);
                    }
                }
                it.remove();
            }
        }
    }

    private static boolean isValidVictim(WardenDragonEntity dragon, LivingEntity e) {
        if (e == dragon || !e.isAlive() || e.isAlliedTo(dragon)) return false;
        return !(e instanceof Player pl && (pl.isCreative() || pl.isSpectator()));
    }

    private static double distToSegSq(Vec3 p, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a);
        double lenSq = ab.lengthSqr();
        if (lenSq < 1e-6) return p.distanceToSqr(a);
        double t = Math.max(0.0, Math.min(1.0, p.subtract(a).dot(ab) / lenSq));
        return p.distanceToSqr(a.add(ab.scale(t)));
    }
}
