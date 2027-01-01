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
 * Phase-escalating tactical arena hazards for {@link WardenDragonEntity}, triggered strictly from
 * authored animation markers ({@link WardenDragonMarker#IMPACT}) so {@code WardenDragonTimingsTest}
 * 1:1 clip-to-marker contracts remain untouched while Phases 2–4 gain rich battlefield mechanics:
 * <ol>
 *   <li><b>Resonant Sculk Mines</b> (Phase 2+): seeded by {@code SCULK_TENDRIL_CAST} &amp; {@code SCULK_BURST}.</li>
 *   <li><b>Tectonic Aftershock Wave</b> (Phase 2+): jumpable expanding tremor ring after {@code GROUND_POUND} &amp; {@code DIVE_IMPACT}.</li>
 *   <li><b>Echoing Sonic Rift</b> (Phase 3+): lingering sonic fissure echoing {@code SONIC_ROAR} after 36 ticks.</li>
 *   <li><b>Prismatic Crystal Volley</b> (Phase 3+): 4 staggered crystal shards launched after {@code CRYSTAL_ERUPTION}.</li>
 * </ol>
 */
public final class WardenDragonHazardManager {

    private static final ResourceLocation HAZARD_ABILITY_ID =
            new ResourceLocation("duality", "warden_dragon_hazard");

    private static final int COLOR_SCULK_CYAN = 0xFF1FE8D2;
    private static final int COLOR_TECTONIC = 0xFF39B8C8;
    private static final int COLOR_SONIC_RIFT = 0xFF66F6FF;
    private static final int COLOR_CRYSTAL = 0xFF8BE2FF;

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

    private final List<SculkMine> mines = new ArrayList<>(8);
    private final List<AftershockWave> aftershocks = new ArrayList<>(4);
    private final List<SonicRift> rifts = new ArrayList<>(4);
    private final List<CrystalShard> shards = new ArrayList<>(8);

    // Pure math helpers for headless unit testing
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

    public void clear() {
        mines.clear();
        aftershocks.clear();
        rifts.clear();
        shards.clear();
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
                    DualityDamageTypes.through(e, e.damageSources().sonicBoom(dragon), 10.0F);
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
                    DualityDamageTypes.through(e, dragon.damageSources().mobAttack(dragon), 11.0F);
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
                        DualityDamageTypes.through(e, e.damageSources().sonicBoom(dragon), 12.0F);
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
                        DualityDamageTypes.through(s.target, s.target.damageSources().indirectMagic(dragon, dragon), 9.0F);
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
