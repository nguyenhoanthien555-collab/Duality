package com.ember.duality.skilltree.skill.client;

import com.ember.duality.Duality;
import com.ember.duality.registry.ModSounds;
import com.ember.duality.skilltree.skill.AnimeCapstoneExecutor;
import com.ember.duality.skilltree.skill.AnimeCapstoneVfxPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Client-side state store, impact-frame trigger, and bespoke anime SFX dispatcher for all 12
 * Anime Signature Capstones.
 *
 * <p>Automatically clears active world effects, entity auras, and {@link AnimeImpactOverlay}
 * on logout, respawn clone, or dimension change so stale effects never bleed across worlds.</p>
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class ClientCapstoneVfxState {

    public static final int MAX_ACTIVE = 96;
    private static final double IMPACT_OVERLAY_RANGE_SQ = 28.0 * 28.0;

    public record ActiveVfx(
            String branchId,
            byte stage,
            int casterEntityId,
            double x, double y, double z,
            double tx, double ty, double tz,
            float radius,
            int durationTicks,
            float intensity,
            long startTick) {

        public boolean isLongLivedDomain() {
            return durationTicks >= 35 && (stage == AnimeCapstoneVfxPacket.STAGE_CLIMAX
                    || stage == AnimeCapstoneVfxPacket.STAGE_FINALE);
        }
    }

    public static final class EntityAura {
        public long zone120ExpireTick = 0L;
        public long sovereignAvatarExpireTick = 0L;

        public boolean isEmpty(long now) {
            return now >= zone120ExpireTick && now >= sovereignAvatarExpireTick;
        }
    }

    private record ScheduledClientCue(
            long fireTick,
            double x, double y, double z,
            @Nullable SoundEvent sound,
            float volume,
            float pitch,
            float shakeIntensity,
            int shakeDurationTicks) {}

    private static final int WINDUP_SFX_MIN_INTERVAL_TICKS = 22;
    private static final long DOMAIN_OPEN_MIN_INTERVAL_TICKS = 55L;
    private static final long SENBON_LOOP_MIN_INTERVAL_TICKS = 44L;
    private static final long AZURE_STRIKE_MIN_INTERVAL_TICKS = 14L;
    private static final List<ActiveVfx> ACTIVE = new CopyOnWriteArrayList<>();
    private static final List<ScheduledClientCue> SCHEDULED_CUES = new CopyOnWriteArrayList<>();
    private static final Map<Integer, EntityAura> AURAS = new ConcurrentHashMap<>();
    private static final Map<Integer, Long> LAST_WINDUP_SFX_TICK = new ConcurrentHashMap<>();
    private static final Map<String, Long> LAST_DOMAIN_OPEN_TICK = new ConcurrentHashMap<>();
    private static final Map<Integer, Long> LAST_SENBON_LOOP_TICK = new ConcurrentHashMap<>();
    private static final Map<Integer, Long> LAST_AZURE_STRIKE_TICK = new ConcurrentHashMap<>();
    @Nullable
    private static ResourceKey<Level> lastDimension = null;

    private ClientCapstoneVfxState() {}

    public static List<ActiveVfx> getActiveVfx() {
        return ACTIVE;
    }

    public static Map<Integer, EntityAura> getEntityAuras() {
        return AURAS;
    }

    public static void handlePacket(AnimeCapstoneVfxPacket msg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        lastDimension = mc.level.dimension();

        if (msg.stage == AnimeCapstoneVfxPacket.STAGE_AURA_SYNC) {
            EntityAura aura = AURAS.computeIfAbsent(msg.casterEntityId, k -> new EntityAura());
            long expire = msg.intensity > 0.01f ? now + msg.durationTicks : 0L;
            if ("black_flash".equals(msg.branchId)) {
                aura.zone120ExpireTick = expire;
            } else if ("sovereign_astral_avatar".equals(msg.branchId)) {
                aura.sovereignAvatarExpireTick = expire;
            }
            if (aura.isEmpty(now)) {
                AURAS.remove(msg.casterEntityId);
            }
            return;
        }

        // Clean up superseded projectiles/domains on early impact or finale so visuals never ghost
        cleanupSupersededVfx(msg, now);

        // Bound active count while preserving active domains and vortex domes
        while (ACTIVE.size() >= MAX_ACTIVE) {
            int dropIdx = 0;
            for (int i = 0; i < ACTIVE.size(); i++) {
                if (!ACTIVE.get(i).isLongLivedDomain()) {
                    dropIdx = i;
                    break;
                }
            }
            ACTIVE.remove(dropIdx);
        }

        ACTIVE.add(new ActiveVfx(
                msg.branchId,
                msg.stage,
                msg.casterEntityId,
                msg.x, msg.y, msg.z,
                msg.tx, msg.ty, msg.tz,
                msg.radius,
                msg.durationTicks,
                msg.intensity,
                now));

        maybeTriggerImpactOverlay(mc, msg);
        maybeTriggerCameraShake(mc, msg);
        playLayeredSfx(mc, msg);
    }

    private static void cleanupSupersededVfx(AnimeCapstoneVfxPacket msg, long now) {
        if (msg.stage == AnimeCapstoneVfxPacket.STAGE_FINALE) {
            switch (msg.branchId) {
                case "hollow_collapse", "rasenshuriken_spiral", "equinox_fury_lotus" ->
                        ACTIVE.removeIf(fx -> fx.casterEntityId() == msg.casterEntityId
                                && fx.branchId().equals(msg.branchId)
                                && fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX);
                case "senbonzakura_bloom" ->
                        ACTIVE.removeIf(fx -> fx.casterEntityId() == msg.casterEntityId
                                && "senbonzakura_bloom".equals(fx.branchId())
                                && (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX
                                || fx.stage() == AnimeCapstoneVfxPacket.STAGE_TICK));
                case "azure_lotus_domain" -> {
                    // Trim active domain ring lifetime so it dissolves smoothly right after the sky-spear lands
                    int maxRemaining = AnimeCapstoneExecutor.AZURE_FINALE_IMPACT_DELAY_TICKS + 10;
                    for (int i = 0; i < ACTIVE.size(); i++) {
                        ActiveVfx fx = ACTIVE.get(i);
                        if (fx.casterEntityId() == msg.casterEntityId
                                && "azure_lotus_domain".equals(fx.branchId())
                                && fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                            int elapsed = (int) Math.max(0L, now - fx.startTick());
                            int cappedDur = Math.min(fx.durationTicks(), elapsed + maxRemaining);
                            if (cappedDur < fx.durationTicks()) {
                                ACTIVE.set(i, new ActiveVfx(
                                        fx.branchId(), fx.stage(), fx.casterEntityId(),
                                        fx.x(), fx.y(), fx.z(),
                                        fx.tx(), fx.ty(), fx.tz(),
                                        fx.radius(), cappedDur, fx.intensity(), fx.startTick()));
                            }
                        }
                    }
                }
                default -> {}
            }
        } else if (msg.stage == AnimeCapstoneVfxPacket.STAGE_TICK && "equinox_fury_lotus".equals(msg.branchId)) {
            ACTIVE.removeIf(fx -> fx.casterEntityId() == msg.casterEntityId
                    && "equinox_fury_lotus".equals(fx.branchId())
                    && fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX);
        }
    }

    public static void clear() {
        ACTIVE.clear();
        SCHEDULED_CUES.clear();
        AURAS.clear();
        LAST_WINDUP_SFX_TICK.clear();
        LAST_DOMAIN_OPEN_TICK.clear();
        LAST_SENBON_LOOP_TICK.clear();
        LAST_AZURE_STRIKE_TICK.clear();
        AnimeImpactOverlay.clear();
        AnimeCameraShake.clear();
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
        lastDimension = null;
    }

    @SubscribeEvent
    public static void onClientClone(ClientPlayerNetworkEvent.Clone event) {
        clear();
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            if (!ACTIVE.isEmpty() || !AURAS.isEmpty()) {
                clear();
            }
            lastDimension = null;
            return;
        }

        ResourceKey<Level> currentDim = mc.level.dimension();
        if (lastDimension != null && !lastDimension.equals(currentDim)) {
            clear();
        }
        lastDimension = currentDim;

        long now = mc.level.getGameTime();
        if (!SCHEDULED_CUES.isEmpty()) {
            for (ScheduledClientCue cue : SCHEDULED_CUES) {
                if (now >= cue.fireTick()) {
                    SCHEDULED_CUES.remove(cue);
                    if (cue.sound() != null) {
                        play(mc, cue.x(), cue.y(), cue.z(), cue.sound(), cue.volume(), cue.pitch());
                    }
                    if (cue.shakeIntensity() > 0.0f && cue.shakeDurationTicks() > 0) {
                        AnimeCameraShake.triggerAt(cue.x(), cue.y(), cue.z(),
                                cue.shakeIntensity(), cue.shakeDurationTicks());
                    }
                }
            }
        }
        if ((now & 15L) == 0L && !AURAS.isEmpty()) {
            AURAS.entrySet().removeIf(e -> e.getValue().isEmpty(now));
        }
    }

    /**
     * Triggers restrained, distance-attenuated earthquake/impact camera tremors via
     * {@link AnimeCameraShake} synced to each Capstone's exact visual impact tick.
     * Note: {@code azure_lotus_domain STAGE_FINALE} schedules its tremor + plunge thud at +6 ticks
     * inside {@link #playLayeredSfx(Minecraft, AnimeCapstoneVfxPacket)}.
     */
    private static void maybeTriggerCameraShake(Minecraft mc, AnimeCapstoneVfxPacket msg) {
        if (mc.level == null || msg.stage == AnimeCapstoneVfxPacket.STAGE_WINDUP
                || msg.stage == AnimeCapstoneVfxPacket.STAGE_AURA_SYNC
                || msg.stage == AnimeCapstoneVfxPacket.STAGE_MILESTONE) {
            return;
        }
        switch (msg.branchId) {
            case "black_flash" -> {
                if (msg.stage == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    AnimeCameraShake.triggerAt(msg.x, msg.y, msg.z, 0.42f, 8);
                }
            }
            case "heavenly_flash" -> {
                if (msg.stage == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    AnimeCameraShake.triggerAt(msg.tx, msg.ty, msg.tz, 0.25f, 6);
                }
            }
            case "hollow_collapse" -> {
                if (msg.stage == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    AnimeCameraShake.triggerAt(msg.x, msg.y, msg.z, 0.28f, 8);
                } else if (msg.stage == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    AnimeCameraShake.triggerAt(msg.x, msg.y, msg.z, 0.58f, 14);
                }
            }
            case "senbonzakura_bloom" -> {
                if (msg.stage == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    AnimeCameraShake.triggerAt(msg.x, msg.y, msg.z, 0.24f, 8);
                }
            }
            case "rasenshuriken_spiral" -> {
                if (msg.stage == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    AnimeCameraShake.triggerAt(msg.x, msg.y, msg.z, 0.50f, 14);
                }
            }
            case "chidori_raikiri" -> {
                if (msg.stage == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    AnimeCameraShake.triggerAt(msg.tx, msg.ty, msg.tz, 0.36f, 8);
                }
            }
            case "solar_judgment" -> {
                if (msg.stage == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    AnimeCameraShake.triggerAt(msg.x, msg.y, msg.z, 0.48f, 12);
                }
            }
            case "conqueror_wrath" -> {
                if (msg.stage == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    AnimeCameraShake.triggerAt(msg.x, msg.y, msg.z, 0.52f, 14);
                }
            }
            case "equinox_fury_lotus" -> {
                if (msg.stage == AnimeCapstoneVfxPacket.STAGE_TICK) {
                    AnimeCameraShake.triggerAt(msg.x, msg.y, msg.z, 0.22f, 6);
                } else if (msg.stage == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    AnimeCameraShake.triggerAt(msg.x, msg.y, msg.z, 0.58f, 15);
                }
            }
            case "sovereign_astral_avatar" -> {
                if (msg.stage == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    AnimeCameraShake.triggerAt(msg.x, msg.y, msg.z, 0.28f, 8);
                } else if (msg.stage == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    AnimeCameraShake.triggerAt(msg.x, msg.y, msg.z, 0.48f, 12);
                }
            }
            default -> {}
        }
    }

    /**
     * Triggers the 2-3 frame perimeter anime impact overlay for Black Flash climaxes and
     * high-charge ({@code intensity >= 1.55f}) burst climaxes when the local player is the
     * caster or close to the epicenter.
     */
    private static void maybeTriggerImpactOverlay(Minecraft mc, AnimeCapstoneVfxPacket msg) {
        // Strictly reserve impact frames for Node 20 Capstone Ultimates — never Milestones 5/10/15!
        if (msg.stage == AnimeCapstoneVfxPacket.STAGE_MILESTONE) return;
        if (mc.player == null) return;
        boolean isCaster = mc.player.getId() == msg.casterEntityId;
        if (!isCaster) {
            double dx = mc.player.getX() - msg.x;
            double dy = mc.player.getY() - msg.y;
            double dz = mc.player.getZ() - msg.z;
            if (dx * dx + dy * dy + dz * dz > IMPACT_OVERLAY_RANGE_SQ) {
                return;
            }
        }

        switch (msg.branchId) {
            case "black_flash" -> {
                if (msg.stage == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    AnimeImpactOverlay.triggerImpact("black_flash", msg.intensity, 0xFFD92646);
                }
            }
            case "hollow_collapse" -> {
                if (msg.stage == AnimeCapstoneVfxPacket.STAGE_CLIMAX && msg.intensity >= AnimeImpactOverlay.HIGH_CHARGE_THRESHOLD) {
                    AnimeImpactOverlay.triggerImpact("hollow_collapse", msg.intensity, 0xFFA030FF);
                }
            }
            case "getsuga_eclipse" -> {
                if (msg.stage == AnimeCapstoneVfxPacket.STAGE_CLIMAX && msg.intensity >= AnimeImpactOverlay.HIGH_CHARGE_THRESHOLD) {
                    AnimeImpactOverlay.triggerImpact("getsuga_eclipse", msg.intensity, 0xFFE01834);
                }
            }
            case "conqueror_wrath" -> {
                if (msg.stage == AnimeCapstoneVfxPacket.STAGE_CLIMAX && msg.intensity >= AnimeImpactOverlay.HIGH_CHARGE_THRESHOLD) {
                    AnimeImpactOverlay.triggerImpact("conqueror_wrath", msg.intensity, 0xFFD9163A);
                }
            }
            case "chidori_raikiri" -> {
                if (msg.stage == AnimeCapstoneVfxPacket.STAGE_CLIMAX && msg.intensity >= AnimeImpactOverlay.HIGH_CHARGE_THRESHOLD) {
                    AnimeImpactOverlay.triggerImpact("chidori_raikiri", msg.intensity, 0xFF3CD6FF);
                }
            }
            case "rasenshuriken_spiral" -> {
                if (msg.stage == AnimeCapstoneVfxPacket.STAGE_FINALE && msg.intensity >= AnimeImpactOverlay.HIGH_CHARGE_THRESHOLD) {
                    AnimeImpactOverlay.triggerImpact("rasenshuriken_spiral", msg.intensity, 0xFF52ECFF);
                }
            }
            case "equinox_fury_lotus" -> {
                if (msg.stage == AnimeCapstoneVfxPacket.STAGE_FINALE && msg.intensity >= AnimeImpactOverlay.HIGH_CHARGE_THRESHOLD) {
                    AnimeImpactOverlay.triggerImpact("equinox_fury_lotus", msg.intensity, 0xFFFFA828);
                }
            }
            default -> {}
        }
    }

    /**
     * Dispatches bespoke {@code ModSounds.ANIME_*} SFX with subtle downward pitch shifting and
     * volume weight as Hold-V {@code msg.intensity} scales from {@code 1.0f -> 2.4f}.
     */
    private static void playLayeredSfx(Minecraft mc, AnimeCapstoneVfxPacket msg) {
        if (mc.level == null) return;
        double x = msg.x;
        double y = msg.y;
        double z = msg.z;

        float powerFrac = Mth.clamp((msg.intensity - 1.0f) / 1.4f, 0.0f, 1.0f);
        // Heavier, deeper pitch & slightly richer volume on high-charge Hold-V blasts
        float pitchScale = 1.0f - powerFrac * 0.20f;
        float volScale = 1.0f + powerFrac * 0.24f;

        if (msg.stage == AnimeCapstoneVfxPacket.STAGE_MILESTONE) {
            playMilestoneSfx(mc, msg.branchId, x, y, z, msg.intensity);
            return;
        }

        if (msg.stage == AnimeCapstoneVfxPacket.STAGE_WINDUP) {
            long now = mc.level.getGameTime();
            Long lastTick = LAST_WINDUP_SFX_TICK.get(msg.casterEntityId);
            if (lastTick != null && now >= lastTick && (now - lastTick) < WINDUP_SFX_MIN_INTERVAL_TICKS) {
                return;
            }
            LAST_WINDUP_SFX_TICK.put(msg.casterEntityId, now);
            playWindupSfx(mc, msg.branchId, x, y, z, volScale, pitchScale);
            return;
        }

        if (msg.stage == AnimeCapstoneVfxPacket.STAGE_CLIMAX || msg.stage == AnimeCapstoneVfxPacket.STAGE_FINALE) {
            LAST_WINDUP_SFX_TICK.remove(msg.casterEntityId);
        }

        switch (msg.branchId) {
            case "black_flash" -> {
                if (msg.stage == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    play(mc, x, y, z, ModSounds.ANIME_BLACK_FLASH_IMPACT.get(), 0.92f * volScale, 1.02f * pitchScale);
                }
            }
            case "heavenly_flash" -> {
                if (msg.stage == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    play(mc, x, y, z, ModSounds.ANIME_HEAVENLY_SLASH.get(), 0.85f * volScale, 1.00f * pitchScale);
                } else if (msg.stage == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    play(mc, x, y, z, ModSounds.ANIME_HEAVENLY_SLASH.get(), 0.72f * volScale, 1.24f * pitchScale);
                }
            }
            case "hollow_collapse" -> {
                if (msg.stage == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    play(mc, x, y, z, ModSounds.ANIME_HOLLOW_PURPLE_FIRE.get(), 0.94f * volScale, 1.00f * pitchScale);
                } else if (msg.stage == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    play(mc, x, y, z, ModSounds.ANIME_HOLLOW_PURPLE_BOOM.get(), 1.00f * volScale, 0.98f * pitchScale);
                }
            }
            case "getsuga_eclipse" -> {
                if (msg.stage == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    play(mc, x, y, z, ModSounds.ANIME_GETSUGA_FIRE.get(), 0.92f * volScale, 1.00f * pitchScale);
                }
            }
            case "senbonzakura_bloom" -> {
                long now = mc.level.getGameTime();
                String key = msg.casterEntityId + ":senbonzakura_bloom";
                if (msg.stage == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    Long prev = LAST_DOMAIN_OPEN_TICK.put(key, now);
                    if (prev == null || now < prev || (now - prev) > DOMAIN_OPEN_MIN_INTERVAL_TICKS) {
                        play(mc, x, y, z, ModSounds.ANIME_SENBONZAKURA_OPEN.get(), 0.46f * volScale, 1.00f * pitchScale);
                    }
                } else if (msg.stage == AnimeCapstoneVfxPacket.STAGE_TICK) {
                    Long prevLoop = LAST_SENBON_LOOP_TICK.get(msg.casterEntityId);
                    if (prevLoop == null || now < prevLoop || (now - prevLoop) >= SENBON_LOOP_MIN_INTERVAL_TICKS) {
                        LAST_SENBON_LOOP_TICK.put(msg.casterEntityId, now);
                        play(mc, x, y, z, ModSounds.ANIME_SENBONZAKURA_LOOP.get(), 0.24f, 1.00f);
                    }
                } else if (msg.stage == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    LAST_DOMAIN_OPEN_TICK.remove(key);
                    LAST_SENBON_LOOP_TICK.remove(msg.casterEntityId);
                    play(mc, x, y, z, ModSounds.ANIME_SENBONZAKURA_CLOSE.get(), 0.44f, 1.00f);
                }
            }
            case "rasenshuriken_spiral" -> {
                // Dedicated throw Doppler shriek — zero sound recycling!
                if (msg.stage == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    play(mc, x, y, z, ModSounds.ANIME_RASENSHURIKEN_THROW.get(), 0.92f * volScale, 1.00f * pitchScale);
                } else if (msg.stage == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    play(mc, x, y, z, ModSounds.ANIME_RASENSHURIKEN_BOOM.get(), 0.96f * volScale, 1.00f * pitchScale);
                }
            }
            case "chidori_raikiri" -> {
                if (msg.stage == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    play(mc, x, y, z, ModSounds.ANIME_CHIDORI_LUNGE.get(), 0.88f * volScale, 1.02f * pitchScale);
                }
            }
            case "solar_judgment" -> {
                if (msg.stage == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    play(mc, x, y, z, ModSounds.ANIME_SOLAR_JUDGMENT.get(), 0.86f * volScale, 1.06f * pitchScale);
                } else if (msg.stage == AnimeCapstoneVfxPacket.STAGE_TICK) {
                    play(mc, x, y, z, ModSounds.ANIME_SOLAR_JUDGMENT.get(), 0.62f * volScale, 1.20f * pitchScale);
                } else if (msg.stage == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    play(mc, x, y, z, ModSounds.ANIME_SOLAR_JUDGMENT.get(), 0.94f * volScale, 0.86f * pitchScale);
                }
            }
            case "conqueror_wrath" -> {
                if (msg.stage == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    play(mc, x, y, z, ModSounds.ANIME_CONQUEROR_WRATH.get(), 0.95f * volScale, 0.98f * pitchScale);
                }
            }
            case "azure_lotus_domain" -> {
                long now = mc.level.getGameTime();
                String key = msg.casterEntityId + ":azure_lotus_domain";
                if (msg.stage == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    Long prev = LAST_DOMAIN_OPEN_TICK.put(key, now);
                    if (prev == null || now < prev || (now - prev) > DOMAIN_OPEN_MIN_INTERVAL_TICKS) {
                        play(mc, x, y, z, ModSounds.ANIME_AZURE_LOTUS_OPEN.get(), 0.40f * volScale, 1.00f * pitchScale);
                    }
                } else if (msg.stage == AnimeCapstoneVfxPacket.STAGE_TICK) {
                    Long prevStrike = LAST_AZURE_STRIKE_TICK.get(msg.casterEntityId);
                    if (prevStrike == null || now < prevStrike || (now - prevStrike) >= AZURE_STRIKE_MIN_INTERVAL_TICKS) {
                        LAST_AZURE_STRIKE_TICK.put(msg.casterEntityId, now);
                        float organicPitch = 0.96f + ((now % 5) * 0.022f);
                        // Sync spear pierce audio to exact +6t impact tick at target coordinates (tx, ty, tz)
                        SCHEDULED_CUES.add(new ScheduledClientCue(
                                now + AnimeCapstoneExecutor.AZURE_SPEAR_IMPACT_DELAY_TICKS,
                                msg.tx, msg.ty, msg.tz,
                                ModSounds.ANIME_AZURE_LOTUS_STRIKE.get(),
                                0.28f, organicPitch,
                                0.0f, 0));
                    }
                } else if (msg.stage == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    LAST_DOMAIN_OPEN_TICK.remove(key);
                    LAST_AZURE_STRIKE_TICK.remove(msg.casterEntityId);
                    // Sync sky-spear impact thud + light earthquake tremor (0.55f, 14t, 24m) to exact +6t ground slam!
                    SCHEDULED_CUES.add(new ScheduledClientCue(
                            now + AnimeCapstoneExecutor.AZURE_FINALE_IMPACT_DELAY_TICKS,
                            msg.tx, msg.ty, msg.tz,
                            ModSounds.ANIME_AZURE_LOTUS_PLUNGE.get(),
                            0.72f * volScale, 0.96f * pitchScale,
                            0.55f, 14));
                }
            }
            case "equinox_fury_lotus" -> {
                // WINDUP already played CHARGE — avoid repeating CHARGE 3x!
                if (msg.stage == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    play(mc, x, y, z, ModSounds.ANIME_FLASH_DASH.get(), 0.56f * volScale, 0.96f * pitchScale);
                } else if (msg.stage == AnimeCapstoneVfxPacket.STAGE_TICK) {
                    play(mc, x, y, z, ModSounds.ANIME_FURY_LOTUS_CHARGE.get(), 0.48f * volScale, 0.86f * pitchScale);
                } else if (msg.stage == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    play(mc, x, y, z, ModSounds.ANIME_FURY_LOTUS_BOOM.get(), 0.94f * volScale, 0.96f * pitchScale);
                }
            }
            case "sovereign_astral_avatar" -> {
                if (msg.stage == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    play(mc, x, y, z, ModSounds.ANIME_SOVEREIGN_AVATAR_OPEN.get(), 0.84f * volScale, 1.00f * pitchScale);
                } else if (msg.stage == AnimeCapstoneVfxPacket.STAGE_TICK) {
                    play(mc, x, y, z, ModSounds.ANIME_SOVEREIGN_AVATAR_WAVE.get(), 0.72f * volScale, 1.02f * pitchScale);
                } else if (msg.stage == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    play(mc, x, y, z, ModSounds.ANIME_SOVEREIGN_AVATAR_WAVE.get(), 0.88f * volScale, 0.82f * pitchScale);
                }
            }
            default -> {}
        }
    }

    /** Bespoke studio-clean SFX for Milestones 5 / 10 / 15 — never reuses Capstone Ultimate audio. */
    private static void playMilestoneSfx(Minecraft mc, String branchId, double x, double y, double z, float tierIntensity) {
        int tier = tierIntensity >= 2.5f ? 3 : (tierIntensity >= 1.5f ? 2 : 1);
        float vol = tier == 3 ? 0.68f : (tier == 2 ? 0.60f : 0.52f);
        float pitchBump = tier == 3 ? 0.95f : (tier == 2 ? 1.00f : 1.06f);
        switch (branchId) {
            case "black_flash" ->
                    play(mc, x, y, z, ModSounds.MILESTONE_CURSED_SNAP.get(), vol, pitchBump);
            case "heavenly_flash" ->
                    play(mc, x, y, z, ModSounds.MILESTONE_PHANTOM_GRAZE.get(), vol, pitchBump);
            case "hollow_collapse" ->
                    play(mc, x, y, z, ModSounds.MILESTONE_GRAVITY_TUG.get(), vol * 0.94f, pitchBump);
            case "getsuga_eclipse" ->
                    play(mc, x, y, z, ModSounds.MILESTONE_CRESCENT_NICK.get(), vol, pitchBump);
            case "senbonzakura_bloom" ->
                    play(mc, x, y, z, ModSounds.MILESTONE_PETAL_CHIME.get(), vol * 0.92f, pitchBump);
            case "rasenshuriken_spiral" ->
                    play(mc, x, y, z, ModSounds.MILESTONE_WIND_PUFF.get(), vol * 0.96f, pitchBump);
            case "chidori_raikiri" ->
                    play(mc, x, y, z, ModSounds.MILESTONE_ARC_CRACKLE.get(), vol * 0.96f, pitchBump);
            case "solar_judgment" ->
                    play(mc, x, y, z, ModSounds.MILESTONE_SOLAR_ZING.get(), vol * 0.94f, pitchBump);
            case "conqueror_wrath" ->
                    play(mc, x, y, z, ModSounds.MILESTONE_HAKI_THUD.get(), vol * 1.02f, pitchBump);
            case "azure_lotus_domain" ->
                    play(mc, x, y, z, ModSounds.MILESTONE_JADE_DART.get(), vol * 0.90f, pitchBump);
            case "equinox_fury_lotus" ->
                    play(mc, x, y, z, ModSounds.MILESTONE_EMBER_POP.get(), vol * 0.95f, pitchBump);
            case "sovereign_astral_avatar" ->
                    play(mc, x, y, z, ModSounds.MILESTONE_BELL_RIPPLE.get(), vol * 0.92f, pitchBump);
            default -> {}
        }
    }

    private static void playWindupSfx(Minecraft mc, String branchId, double x, double y, double z,
                                      float volScale, float pitchScale) {
        switch (branchId) {
            case "black_flash" ->
                    play(mc, x, y, z, ModSounds.ANIME_BLACK_FLASH_CHARGE.get(), 0.68f * volScale, 1.00f * pitchScale);
            case "hollow_collapse" ->
                    play(mc, x, y, z, ModSounds.ANIME_HOLLOW_PURPLE_CHARGE.get(), 0.70f * volScale, 1.00f * pitchScale);
            case "rasenshuriken_spiral" ->
                    play(mc, x, y, z, ModSounds.ANIME_RASENSHURIKEN_CHARGE.get(), 0.68f * volScale, 1.00f * pitchScale);
            case "chidori_raikiri" ->
                    play(mc, x, y, z, ModSounds.ANIME_CHIDORI_CHARGE.get(), 0.70f * volScale, 1.00f * pitchScale);
            case "equinox_fury_lotus" ->
                    play(mc, x, y, z, ModSounds.ANIME_FURY_LOTUS_CHARGE.get(), 0.68f * volScale, 1.00f * pitchScale);
            case "senbonzakura_bloom" ->
                    play(mc, x, y, z, ModSounds.ANIME_SENBONZAKURA_OPEN.get(), 0.52f * volScale, 1.16f * pitchScale);
            case "azure_lotus_domain" ->
                    play(mc, x, y, z, ModSounds.ANIME_AZURE_LOTUS_STRIKE.get(), 0.22f * volScale, 1.10f * pitchScale);
            case "sovereign_astral_avatar" ->
                    play(mc, x, y, z, ModSounds.ANIME_FLASH_DASH.get(), 0.42f * volScale, 0.84f * pitchScale);
            case "getsuga_eclipse" ->
                    play(mc, x, y, z, ModSounds.ANIME_GETSUGA_CHARGE.get(), 0.72f * volScale, 1.00f * pitchScale);
            case "heavenly_flash" ->
                    play(mc, x, y, z, ModSounds.ANIME_HEAVENLY_CHARGE.get(), 0.68f * volScale, 1.00f * pitchScale);
            case "solar_judgment" ->
                    play(mc, x, y, z, ModSounds.ANIME_SOLAR_CHARGE.get(), 0.70f * volScale, 1.00f * pitchScale);
            case "conqueror_wrath" ->
                    play(mc, x, y, z, ModSounds.ANIME_CONQUEROR_CHARGE.get(), 0.76f * volScale, 1.00f * pitchScale);
            default -> {}
        }
    }

    private static void play(Minecraft mc, double x, double y, double z,
                             SoundEvent sound, float volume, float pitch) {
        if (mc.level != null && sound != null) {
            mc.level.playLocalSound(x, y, z, sound, SoundSource.PLAYERS,
                    Mth.clamp(volume, 0.05f, 1.50f),
                    Mth.clamp(pitch, 0.55f, 1.85f),
                    false);
        }
    }
}
