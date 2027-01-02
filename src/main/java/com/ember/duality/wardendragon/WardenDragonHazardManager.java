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
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Sovereign Deep-Abyss arena hazards &amp; 5 redesigned AAA active boss skills for
 * {@link WardenDragonEntity}, preserving {@code WardenDragonTimingsTest}'s 1:1 21-clip contract
 * while elevating Warden Dragon into an awe-inspiring endgame rival to Dawn Seraph (Solariel):
 * <ol>
 *   <li><b>Resonant Sculk Mines</b> (Phase 2+): seeded by {@code SCULK_TENDRIL_CAST} &amp; {@code SCULK_BURST}.</li>
 *   <li><b>Tectonic Aftershock Wave</b> (Phase 2+): jumpable expanding tremor ring after {@code GROUND_POUND} &amp; {@code DIVE_IMPACT}.</li>
 *   <li><b>Echoing Sonic Rift</b> (Phase 3+): lingering sonic fissure echoing {@code SONIC_ROAR} after 36 ticks.</li>
 *   <li><b>Prismatic Crystal Volley</b> (Phase 3+): 4 staggered crystal shards launched after {@code CRYSTAL_ERUPTION}.</li>
 *   <li><b>Abyssal Obliteration Beam</b> (All Phases): 3D-aimed 8-sided volumetric sonic cannon with runic jaw aperture &amp; double helix.</li>
 *   <li><b>Sculk Monolith Cataclysm</b> (All Phases): 3 towering 9m sculpted obsidian-sculk obelisks erupting under ground/burrowed/low-hover foes.</li>
 *   <li><b>Phantom Sculk Spear Volley</b> (All Phases): 5 sculpted 3D obsidian-cyan void spears hovering in a dorsal crown then arcing into target.</li>
 *   <li><b>Abyssal Singularity Collapse</b> (All Phases): black-hole event horizon dragging aerial/kiting foes down &amp; inward before imploding.</li>
 *   <li><b>Sovereign Echo Nova</b> (All Phases vs high-HP rivals / Phase 2+): colossal dome + 8 sky-lashing sculk lightning arcs + pylon shatter.</li>
 * </ol>
 */
public final class WardenDragonHazardManager {

    private static final ResourceLocation HAZARD_ABILITY_ID =
            new ResourceLocation("duality", "warden_dragon_hazard");

    private static final int COLOR_SCULK_CYAN = 0xFF1FE8D2;
    private static final int COLOR_TECTONIC = 0xFF39B8C8;
    private static final int COLOR_SONIC_RIFT = 0xFF66F6FF;
    private static final int COLOR_CRYSTAL = 0xFF8BE2FF;
    private static final int COLOR_ABYSSAL_BEAM = 0xFF1AEFE0;
    private static final int COLOR_MONOLITH = 0xFF1AD8C8;
    private static final int COLOR_VOID_SPEAR = 0xFF38F2E6;
    private static final int COLOR_SINGULARITY = 0xFF4E2AE0;
    private static final int COLOR_ECHO_NOVA = 0xFF28F5E6;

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

    public static final int ANTIAIR_CHARGE_TICKS = 18;
    public static final double ANTIAIR_BEAM_RADIUS = 1.75;
    public static final int BURROW_WARN_TICKS = 15;
    public static final double BURROW_BLAST_RADIUS = 3.15;
    public static final int VOID_SPEAR_COUNT = 5;
    public static final int VOID_SPEAR_LOCK_TICKS = 8;
    public static final int VOID_SPEAR_FLIGHT_TICKS = 11;
    public static final int GRAVITY_DRAG_DURATION_TICKS = 24;
    public static final double GRAVITY_DRAG_RADIUS = 5.6;
    public static final double ECHO_NOVA_RADIUS = 16.5;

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

    private static final class AbyssalBeam {
        Vec3 origin;
        Vec3 targetPoint;
        LivingEntity target;
        int ticksLeft;
        AbyssalBeam(Vec3 origin, Vec3 targetPoint, LivingEntity target) {
            this.origin = origin;
            this.targetPoint = targetPoint;
            this.target = target;
            this.ticksLeft = ANTIAIR_CHARGE_TICKS;
        }
    }

    private static final class MonolithSpire {
        int spawnDelay;
        int warnTicks;
        double x, y, z;
        boolean warned;
        LivingEntity trackTarget;
        MonolithSpire(int spawnDelay, LivingEntity trackTarget, Vec3 fallbackPos) {
            this.spawnDelay = spawnDelay;
            this.warnTicks = BURROW_WARN_TICKS;
            this.trackTarget = trackTarget;
            this.x = fallbackPos.x;
            this.y = fallbackPos.y;
            this.z = fallbackPos.z;
        }
    }

    private static final class VoidSpear {
        int spawnDelay;
        int arrivalTicks;
        int index;
        Vec3 aim;
        LivingEntity target;
        VoidSpear(int index, int spawnDelay, LivingEntity target) {
            this.index = index;
            this.spawnDelay = spawnDelay;
            this.target = target;
        }
    }

    private static final class SingularityVortex {
        double x, y, z;
        int ticksLeft;
        SingularityVortex(double x, double y, double z) {
            this.x = x; this.y = y; this.z = z;
            this.ticksLeft = GRAVITY_DRAG_DURATION_TICKS;
        }
    }

    private final List<SculkMine> mines = new ArrayList<>(8);
    private final List<AftershockWave> aftershocks = new ArrayList<>(4);
    private final List<SonicRift> rifts = new ArrayList<>(4);
    private final List<CrystalShard> shards = new ArrayList<>(8);

    private final List<AbyssalBeam> abyssalBeams = new ArrayList<>(2);
    private final List<MonolithSpire> monolithSpires = new ArrayList<>(6);
    private final List<VoidSpear> voidSpears = new ArrayList<>(8);
    private final Map<UUID, Integer> volleyHitCount = new HashMap<>();
    private final List<SingularityVortex> singularities = new ArrayList<>(2);

    private int activeGlobalCooldown = 22;
    private int abyssalBeamCooldown = 16;
    private int monolithCooldown = 34;
    private int voidSpearCooldown = 44;
    private int singularityCooldown = 58;
    private int echoNovaCooldown = 78;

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

    /** True when target is flying, perched high, or kiting far enough to trigger Abyssal Obliteration Beam. */
    public static boolean shouldTriggerAntiAirSonic(double targetY, double dragonY,
                                                    boolean targetOnGround, double horizDist) {
        double dy = targetY - dragonY;
        return dy >= 2.0 || (!targetOnGround && dy >= 1.2) || horizDist >= 11.5;
    }

    /** True when target has burrowed below the dragon or hidden behind terrain/walls. */
    public static boolean shouldTriggerBurrowEruption(double targetY, double dragonY, boolean hasLineOfSight) {
        return targetY <= dragonY - 1.2 || !hasLineOfSight;
    }

    /** 3D segment-vs-AABB hit test for the block-piercing Abyssal Obliteration Beam. */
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
        abyssalBeams.clear();
        monolithSpires.clear();
        voidSpears.clear();
        volleyHitCount.clear();
        singularities.clear();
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
        tickAbyssalBeams(dragon, sl);
        tickMonolithSpires(dragon, sl);
        tickVoidSpears(dragon, sl);
        tickSingularities(dragon, sl);
        tickProactiveSovereignSkills(dragon, sl);
    }

    /**
     * Applies Darkness element FIRST (enabling 2.2x Radiant Aegis poise counterplay against Dawn Seraph)
     * and scales fair player damage cleanly alongside Sovereign boss-vs-boss sonic resonance parity.
     */
    private static void dealSovereignSkillDamage(WardenDragonEntity dragon, LivingEntity victim,
                                                 float playerBaseDmg, float bossTrueResonance) {
        ElementAPI.apply(ElementApplication.fromAbility(victim, ElementIds.DARKNESS, 1, 90, dragon, HAZARD_ABILITY_ID));
        boolean isPlayer = victim instanceof Player;
        float mult = isPlayer ? 1.0F : 1.35F;
        DualityDamageTypes.through(victim, victim.damageSources().sonicBoom(dragon), playerBaseDmg * mult);
        if (!isPlayer && bossTrueResonance > 0.0F && victim.isAlive()) {
            DualityDamageTypes.strike(victim, dragon, bossTrueResonance * 0.65F);
        }
    }

    private void tickProactiveSovereignSkills(WardenDragonEntity dragon, ServerLevel sl) {
        if (activeGlobalCooldown > 0) activeGlobalCooldown--;
        if (abyssalBeamCooldown > 0) abyssalBeamCooldown--;
        if (monolithCooldown > 0) monolithCooldown--;
        if (voidSpearCooldown > 0) voidSpearCooldown--;
        if (singularityCooldown > 0) singularityCooldown--;
        if (echoNovaCooldown > 0) echoNovaCooldown--;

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
        if (horizDist > 46.0) {
            return;
        }

        WardenDragonBossPhase phase = dragon.currentBossPhase();
        boolean highPhase = phase.atLeast(WardenDragonBossPhase.WARDENS_FURY);
        boolean midPhase = phase.atLeast(WardenDragonBossPhase.WRATH);
        boolean fightingTitan = !(target instanceof Player) && target.getMaxHealth() >= 200.0F;

        // 1. Abyssal Obliteration Beam (3D volumetric anti-air / long-range sonic cannon!)
        if (abyssalBeamCooldown <= 0 && abyssalBeams.isEmpty()
                && shouldTriggerAntiAirSonic(target.getY(), dragon.getY(), target.onGround(), horizDist)) {
            Vec3 mouth = WardenDragonHitVolume.mouthOrigin(dragon.position(), dragon.getBbHeight(), dragon.yBodyRot);
            Vec3 aim = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
            abyssalBeams.add(new AbyssalBeam(mouth, aim, target));
            sl.playSound(null, mouth.x, mouth.y, mouth.z, ModSounds.WD_ABYSSAL_BEAM_CHARGE.get(),
                    SoundSource.HOSTILE, 2.2F, 1.0F);
            V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WD_ANTIAIR_SONIC,
                    mouth.x, mouth.y, mouth.z, aim.x, aim.y, aim.z, COLOR_ABYSSAL_BEAM);
            abyssalBeamCooldown = highPhase ? 56 : (midPhase ? 66 : 74);
            activeGlobalCooldown = 34;
            return;
        }

        // 2. Sculk Monolith Cataclysm (3 colossal 9m obsidian obelisks: anti-burrow + anti-low-hover!)
        boolean burrowedOrHidden = shouldTriggerBurrowEruption(target.getY(), dragon.getY(), dragon.hasLineOfSight(target));
        if (monolithCooldown <= 0 && monolithSpires.isEmpty() && (burrowedOrHidden || horizDist <= 26.0)) {
            Vec3 fallback = target.position();
            for (int i = 0; i < 3; i++) {
                monolithSpires.add(new MonolithSpire(i * 9, target, fallback));
            }
            sl.playSound(null, dragon.getX(), dragon.getY() + 2.0, dragon.getZ(),
                    ModSounds.WD_STEP_HEAVY.get(), SoundSource.HOSTILE, 1.8F, 0.72F);
            monolithCooldown = burrowedOrHidden ? 60 : (highPhase ? 76 : 92);
            activeGlobalCooldown = 38;
            return;
        }

        // 3. Sovereign Echo Nova (Colossal cathedral dome + 8 sky-lashing sculk lightning arcs + pylon shatter!)
        if (echoNovaCooldown <= 0 && horizDist <= ECHO_NOVA_RADIUS && (midPhase || fightingTitan)) {
            triggerSovereignEchoNova(dragon, sl);
            echoNovaCooldown = highPhase ? 96 : 120;
            activeGlobalCooldown = 40;
            return;
        }

        // 4. Abyssal Singularity Collapse (Black-hole event horizon dragging flyers/kiters down & inward!)
        if (singularityCooldown <= 0 && singularities.isEmpty()
                && ((target.getY() - dragon.getY() >= 1.8) || (horizDist >= 7.0 && horizDist <= 26.0))) {
            singularities.add(new SingularityVortex(target.getX(), target.getY() + target.getBbHeight() * 0.4, target.getZ()));
            sl.playSound(null, target.getX(), target.getY(), target.getZ(),
                    ModSounds.WD_SINGULARITY_COLLAPSE.get(), SoundSource.HOSTILE, 2.2F, 1.0F);
            V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WD_GRAVITY_DRAG,
                    target.getX(), target.getY() + 0.25, target.getZ(),
                    GRAVITY_DRAG_RADIUS, GRAVITY_DRAG_DURATION_TICKS, 0.0, COLOR_SINGULARITY);
            singularityCooldown = highPhase ? 92 : 114;
            activeGlobalCooldown = 36;
            return;
        }

        // 5. Phantom Sculk Spear Volley (Crown of 5 sculpted 3D Abyssal Void Spears!)
        if (voidSpearCooldown <= 0 && voidSpears.isEmpty() && horizDist <= 34.0) {
            volleyHitCount.clear();
            for (int i = 0; i < VOID_SPEAR_COUNT; i++) {
                voidSpears.add(new VoidSpear(i, i * 4, target));
            }
            sl.playSound(null, dragon.getX(), dragon.getY() + 4.5, dragon.getZ(),
                    ModSounds.WD_VOID_SPEAR_SALVO.get(), SoundSource.HOSTILE, 2.0F, 0.96F);
            voidSpearCooldown = highPhase ? 72 : (midPhase ? 84 : 98);
            activeGlobalCooldown = 36;
        }
    }

    private void triggerSovereignEchoNova(WardenDragonEntity dragon, ServerLevel sl) {
        double cx = dragon.getX(), cy = dragon.getY(), cz = dragon.getZ();
        sl.playSound(null, cx, cy + 2.5, cz, ModSounds.WD_ECHO_NOVA.get(), SoundSource.HOSTILE, 2.6F, 1.0F);
        V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WD_ECHO_NOVA,
                cx, cy + 0.12, cz, ECHO_NOVA_RADIUS, 0.0, 0.0, COLOR_ECHO_NOVA);

        AABB box = new AABB(cx - ECHO_NOVA_RADIUS, cy - 3.0, cz - ECHO_NOVA_RADIUS,
                cx + ECHO_NOVA_RADIUS, cy + 12.0, cz + ECHO_NOVA_RADIUS);
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box)) {
            if (!isValidVictim(dragon, e)) continue;
            double hd = Math.hypot(e.getX() - cx, e.getZ() - cz);
            if (hd > ECHO_NOVA_RADIUS + e.getBbWidth() * 0.45) continue;
            // Shatter Solar Pylons swiftly when Solariel summons them near Warden Dragon!
            if (e instanceof com.ember.duality.dawnseraph.SolarPylonEntity) {
                DualityDamageTypes.strike(e, dragon, 36.0F);
                continue;
            }
            dealSovereignSkillDamage(dragon, e, 14.0F, 20.0F);
            e.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 65, 0));
            e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0));
            if (!e.onGround()) {
                Vec3 v = e.getDeltaMovement();
                e.setDeltaMovement(v.x * 0.5, Math.min(v.y, -0.52), v.z * 0.5);
                e.hurtMarked = true;
            }
        }
    }

    private void tickAbyssalBeams(WardenDragonEntity dragon, ServerLevel sl) {
        Iterator<AbyssalBeam> it = abyssalBeams.iterator();
        while (it.hasNext()) {
            AbyssalBeam s = it.next();
            s.ticksLeft--;
            // Track smoothly during first half of charge, then lock final 6t for fair player counterplay
            if (s.ticksLeft > 6 && s.target != null && s.target.isAlive()) {
                s.origin = WardenDragonHitVolume.mouthOrigin(dragon.position(), dragon.getBbHeight(), dragon.yBodyRot);
                s.targetPoint = s.target.position().add(0.0, s.target.getBbHeight() * 0.5, 0.0);
            }
            if (s.ticksLeft <= 0) {
                Vec3 dir = s.targetPoint.subtract(s.origin);
                double len = Math.max(6.0, dir.length() + 4.5);
                Vec3 norm = dir.lengthSqr() > 1e-4 ? dir.normalize() : Vec3.directionFromRotation(0.0F, dragon.yBodyRot);
                Vec3 beamEnd = s.origin.add(norm.scale(len));

                sl.playSound(null, s.origin.x, s.origin.y, s.origin.z,
                        ModSounds.WD_ABYSSAL_BEAM_FIRE.get(), SoundSource.HOSTILE, 2.6F, 1.0F);
                sl.playSound(null, s.targetPoint.x, s.targetPoint.y, s.targetPoint.z,
                        ModSounds.WD_SONIC_BLAST.get(), SoundSource.HOSTILE, 1.4F, 0.92F);

                AABB search = new AABB(s.origin, beamEnd).inflate(ANTIAIR_BEAM_RADIUS + 2.0);
                for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, search)) {
                    if (!isValidVictim(dragon, e)) continue;
                    if (!antiAirSonicHitsBox(s.origin, beamEnd, e.getBoundingBox())) continue;
                    dealSovereignSkillDamage(dragon, e, 15.5F, 24.0F);
                    e.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 65, 0));
                    if (!e.onGround()) {
                        double resist = Math.max(0.30, 1.0 - e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
                        Vec3 v = e.getDeltaMovement();
                        e.setDeltaMovement(v.x * 0.60, Math.min(v.y, -0.55 * resist), v.z * 0.60);
                        e.hurtMarked = true;
                    }
                }
                it.remove();
            }
        }
    }

    private void tickMonolithSpires(WardenDragonEntity dragon, ServerLevel sl) {
        Iterator<MonolithSpire> it = monolithSpires.iterator();
        while (it.hasNext()) {
            MonolithSpire b = it.next();
            if (b.spawnDelay > 0) {
                b.spawnDelay--;
                continue;
            }
            if (!b.warned) {
                b.warned = true;
                if (b.trackTarget != null && b.trackTarget.isAlive()) {
                    b.x = b.trackTarget.getX();
                    // Ground slightly below hovering targets so the 9m towering obelisk skewers them from below!
                    b.y = Math.min(b.trackTarget.getY(), dragon.getY() + 0.25);
                    b.z = b.trackTarget.getZ();
                }
                V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WD_BURROW_ERUPTION,
                        b.x, b.y + 0.08, b.z, BURROW_BLAST_RADIUS, 0.0, 0.0, COLOR_MONOLITH);
                continue;
            }
            if (--b.warnTicks <= 0) {
                sl.playSound(null, b.x, b.y + 1.5, b.z, ModSounds.WD_MONOLITH_ERUPT.get(),
                        SoundSource.HOSTILE, 2.0F, 0.96F + dragon.getRandom().nextFloat() * 0.12F);
                V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WD_BURROW_ERUPTION,
                        b.x, b.y + 0.08, b.z, BURROW_BLAST_RADIUS, 1.0, 0.0, COLOR_MONOLITH);
                // Colossal 9.5m vertical reach skewers BOTH subterranean burrowers AND low-hovering flyers!
                AABB blast = new AABB(
                        b.x - BURROW_BLAST_RADIUS, b.y - 2.5, b.z - BURROW_BLAST_RADIUS,
                        b.x + BURROW_BLAST_RADIUS, b.y + 9.5, b.z + BURROW_BLAST_RADIUS);
                for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, blast)) {
                    if (!isValidVictim(dragon, e)) continue;
                    double hd = Math.hypot(e.getX() - b.x, e.getZ() - b.z);
                    if (hd > BURROW_BLAST_RADIUS + e.getBbWidth() * 0.45) continue;
                    dealSovereignSkillDamage(dragon, e, 12.0F, 18.0F);
                    e.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 55, 0));
                    double resist = 1.0 - e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
                    if (resist > 0.05) {
                        e.push(0.0, 0.45 * resist, 0.0);
                        e.hurtMarked = true;
                    }
                }
                it.remove();
            }
        }
    }

    private void tickVoidSpears(WardenDragonEntity dragon, ServerLevel sl) {
        Iterator<VoidSpear> it = voidSpears.iterator();
        while (it.hasNext()) {
            VoidSpear sp = it.next();
            if (sp.spawnDelay > 0) {
                sp.spawnDelay--;
                if (sp.spawnDelay == 0) {
                    LivingEntity tgt = sp.target != null && sp.target.isAlive() ? sp.target : dragon.getTarget();
                    if (tgt != null && tgt.isAlive() && isValidVictim(dragon, tgt)) {
                        sp.target = tgt;
                        // Fan 5 spears in a regal dorsal crown arc above Warden Dragon's spines!
                        double spread = (sp.index - 2) * 0.42;
                        double facingRad = Math.toRadians(dragon.yBodyRot);
                        double rightX = Math.cos(facingRad), rightZ = Math.sin(facingRad);
                        double sx = dragon.getX() + rightX * (spread * 4.8);
                        double sy = dragon.getY() + dragon.getBbHeight() * 0.88 + (2 - Math.abs(sp.index - 2)) * 0.95;
                        double sz = dragon.getZ() + rightZ * (spread * 4.8);
                        sp.aim = tgt.position().add(0.0, tgt.getBbHeight() * 0.5, 0.0);
                        sp.arrivalTicks = VOID_SPEAR_LOCK_TICKS + VOID_SPEAR_FLIGHT_TICKS;
                        sl.playSound(null, sx, sy, sz, ModSounds.WD_VOID_SPEAR_SALVO.get(),
                                SoundSource.HOSTILE, 1.35F, 0.92F + sp.index * 0.06F);
                        V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WD_SEEKING_ORB,
                                sx, sy, sz, sp.aim.x, sp.aim.y, sp.aim.z, COLOR_VOID_SPEAR);
                    } else {
                        it.remove();
                    }
                }
            } else if (sp.arrivalTicks > 0 && --sp.arrivalTicks == 0) {
                if (sp.target != null && sp.aim != null && sp.target.isAlive() && isValidVictim(dragon, sp.target)) {
                    int prevHits = volleyHitCount.getOrDefault(sp.target.getUUID(), 0);
                    int cap = (sp.target instanceof Player) ? 3 : 5;
                    if (prevHits < cap) {
                        Vec3 c = sp.target.position().add(0.0, sp.target.getBbHeight() * 0.5, 0.0);
                        double hitR = 2.6 + sp.target.getBbWidth() * 0.45;
                        if (c.distanceToSqr(sp.aim) <= hitR * hitR) {
                            volleyHitCount.put(sp.target.getUUID(), prevHits + 1);
                            dealSovereignSkillDamage(dragon, sp.target, 7.5F, 12.0F);
                            sp.target.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0));
                            sl.playSound(null, sp.aim.x, sp.aim.y, sp.aim.z, ModSounds.ABYSSAL_SUNDER.get(),
                                    SoundSource.HOSTILE, 1.05F, 1.12F);
                        }
                    }
                }
                it.remove();
            }
        }
    }

    private void tickSingularities(WardenDragonEntity dragon, ServerLevel sl) {
        Iterator<SingularityVortex> it = singularities.iterator();
        while (it.hasNext()) {
            SingularityVortex g = it.next();
            g.ticksLeft--;
            AABB box = new AABB(
                    g.x - GRAVITY_DRAG_RADIUS, g.y - 4.0, g.z - GRAVITY_DRAG_RADIUS,
                    g.x + GRAVITY_DRAG_RADIUS, g.y + 6.5, g.z + GRAVITY_DRAG_RADIUS);
            boolean pulsePull = (g.ticksLeft % 4 == 0);
            boolean finalBurst = (g.ticksLeft <= 0);
            if (pulsePull || finalBurst) {
                for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box)) {
                    if (!isValidVictim(dragon, e)) continue;
                    double hd = Math.hypot(e.getX() - g.x, e.getZ() - g.z);
                    if (hd > GRAVITY_DRAG_RADIUS + e.getBbWidth() * 0.4) continue;
                    if (pulsePull) {
                        Vec3 towardDragon = dragon.position().subtract(e.position()).multiply(1.0, 0.0, 1.0);
                        Vec3 pullH = towardDragon.lengthSqr() > 1e-4 ? towardDragon.normalize().scale(0.24) : Vec3.ZERO;
                        double pullY = !e.onGround() || e.getY() > dragon.getY() + 1.0 ? -0.32 : 0.0;
                        e.setDeltaMovement(e.getDeltaMovement().add(pullH.x, pullY, pullH.z));
                        e.hurtMarked = true;
                    }
                    if (finalBurst) {
                        dealSovereignSkillDamage(dragon, e, 10.5F, 18.0F);
                        e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 55, 1));
                        e.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0));
                    }
                }
            }
            if (finalBurst) {
                sl.playSound(null, g.x, g.y, g.z, ModSounds.WD_HEAVY_SLAM.get(),
                        SoundSource.HOSTILE, 1.35F, 0.72F);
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
                    dealSovereignSkillDamage(dragon, e, 8.0F, 8.0F);
                    e.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0));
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
                        dealSovereignSkillDamage(dragon, e, 9.5F, 10.0F);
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
