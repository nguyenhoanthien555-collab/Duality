package com.ember.duality.combat.dash;

import com.ember.duality.Duality;
import com.ember.duality.element.reaction.ReactionStateManager;
import com.ember.duality.element.skill.controller.PlayerSkillController;
import com.ember.duality.element.skill.controller.PlayerSkillState;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative handler for the Toji-style Phantom Flash Dash ({@code Left Alt}).
 *
 * <p>Executes collision-safe 3-tick burst movement with 1-block step-up, grants 5 ticks of
 * invulnerability frames, awards a single-shot Perfect Flash mana refund (+15) and 1.5s (+15%)
 * Counter Strike window on timed evade, and exposes clean extension hooks for Wave 3 skill upgrades.</p>
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class PhantomDashHandler {

    /**
     * Extension hook allowing Wave 3 skill trees (e.g., Heavenly Flash / Black Flash) to customize
     * dash charges, air-step cap, range, cooldown, and pass-through entity effects without modifying
     * core dash execution.
     */
    public interface DashModifierProvider {
        default int maxCharges(ServerPlayer player) {
            return PhantomDashMechanics.DEFAULT_MAX_CHARGES;
        }

        default int maxAirSteps(ServerPlayer player) {
            return PhantomDashMechanics.DEFAULT_MAX_AIR_STEPS;
        }

        default double rangeMultiplier(ServerPlayer player) {
            return 1.0;
        }

        default double cooldownMultiplier(ServerPlayer player) {
            return 1.0;
        }

        default void onDashPassThroughEntity(ServerPlayer player, LivingEntity target) {}
    }

    private static final DashModifierProvider DEFAULT_MODIFIER_PROVIDER = new DashModifierProvider() {};
    private static volatile DashModifierProvider modifierProvider = DEFAULT_MODIFIER_PROVIDER;

    private static final Map<UUID, DashState> STATES = new ConcurrentHashMap<>();

    private static final class DashState {
        int charges = PhantomDashMechanics.DEFAULT_MAX_CHARGES;
        int maxCharges = PhantomDashMechanics.DEFAULT_MAX_CHARGES;
        int cooldownTicks = 0;
        int maxCooldownTicks = 0;
        int airStepsUsed = 0;

        int activeDashTicksRemaining = 0;
        double dashDirX = 0.0;
        double dashDirZ = 1.0;
        double dashPerTickDist = PhantomDashMechanics.BASE_RANGE / PhantomDashMechanics.DASH_DURATION_TICKS;
        double lastDashOriginX = 0.0;
        double lastDashOriginY = 0.0;
        double lastDashOriginZ = 0.0;
        float lastDashYaw = 0.0f;

        int iframeTicksRemaining = 0;
        boolean perfectFlashTriggeredThisDash = false;
        int perfectFlashWindowTicks = 0;

        final Set<Integer> passedThroughEntityIds = new HashSet<>();
    }

    private PhantomDashHandler() {}

    // ===== Wave 3 Extension & Public Query Hooks =====

    public static void setModifierProvider(@Nullable DashModifierProvider provider) {
        modifierProvider = provider != null ? provider : DEFAULT_MODIFIER_PROVIDER;
    }

    @Nonnull
    public static DashModifierProvider getModifierProvider() {
        return modifierProvider;
    }

    /** Returns true when {@code playerId} currently holds an unconsumed Perfect Flash Counter window. */
    public static boolean isInPerfectFlashWindow(@Nullable UUID playerId) {
        if (playerId == null) return false;
        DashState state = STATES.get(playerId);
        return state != null && state.perfectFlashWindowTicks > 0;
    }

    /**
     * Consumes the player's Perfect Flash Counter Strike window if active.
     *
     * @return true if a live window was consumed (apply +15% Counter Strike damage), false otherwise
     */
    public static boolean consumePerfectFlashWindow(@Nullable UUID playerId) {
        if (playerId == null) return false;
        DashState state = STATES.get(playerId);
        if (state == null || state.perfectFlashWindowTicks <= 0) {
            return false;
        }
        state.perfectFlashWindowTicks = 0;
        return true;
    }

    /** Returns available dash charges for {@code playerId}. */
    public static int getDashCharges(@Nullable UUID playerId) {
        if (playerId == null) return PhantomDashMechanics.DEFAULT_MAX_CHARGES;
        DashState state = STATES.get(playerId);
        return state != null ? state.charges : PhantomDashMechanics.DEFAULT_MAX_CHARGES;
    }

    /**
     * Returns remaining recharge fraction in {@code [0.0, 1.0]} ({@code 0.0} when no recharge is active).
     */
    public static float getCooldownFraction(@Nullable UUID playerId) {
        if (playerId == null) return 0.0f;
        DashState state = STATES.get(playerId);
        if (state == null || state.cooldownTicks <= 0 || state.maxCooldownTicks <= 0) {
            return 0.0f;
        }
        return Math.max(0.0f, Math.min(1.0f, (float) state.cooldownTicks / (float) state.maxCooldownTicks));
    }

    // ===== Dash Execution =====

    public static void handleDashRequest(@Nonnull ServerPlayer player, double rawDx, double rawDz) {
        if (!player.isAlive() || player.isSpectator() || player.isPassenger()) {
            return;
        }
        if (ReactionStateManager.isFrozen(player)) {
            return;
        }

        DashModifierProvider mods = modifierProvider;
        DashState state = getOrCreateState(player, mods);

        // Reject overlapping dash requests while a 3-tick burst is already active
        if (state.activeDashTicksRemaining > 0) {
            return;
        }

        int maxCharges = Math.max(1, mods.maxCharges(player));
        int maxAirSteps = Math.max(0, mods.maxAirSteps(player));
        double rangeMult = Math.max(0.25, mods.rangeMultiplier(player));
        double cdMult = Math.max(0.20, mods.cooldownMultiplier(player));

        syncMaxCharges(state, maxCharges);

        if (player.onGround()) {
            state.airStepsUsed = 0;
        }
        if (!PhantomDashMechanics.canDash(player.onGround(), state.airStepsUsed, maxAirSteps, state.charges)) {
            return;
        }

        double[] dir = PhantomDashMechanics.normalizeDirectionOrFallback(rawDx, rawDz, player.getYRot());
        double dirX = dir[0];
        double dirZ = dir[1];

        // Spend mana if available; otherwise allow fallback longer cooldown so the player is never trapped
        PlayerSkillState skillState = PlayerSkillController.getState(player);
        double currentMana = skillState.getCurrentMana();
        int cooldownTicks = PhantomDashMechanics.selectCooldownTicks(currentMana, cdMult);
        if (currentMana >= PhantomDashMechanics.MANA_COST) {
            skillState.setCurrentMana(currentMana - PhantomDashMechanics.MANA_COST);
            PlayerSkillController.syncToClient(player);
        }

        state.charges = Math.max(0, state.charges - 1);
        if (state.cooldownTicks <= 0) {
            state.cooldownTicks = cooldownTicks;
            state.maxCooldownTicks = cooldownTicks;
        }
        if (!player.onGround()) {
            state.airStepsUsed++;
        }

        Vec3 origin = player.position();
        double perTickDist = PhantomDashMechanics.computePerTickDistance(rangeMult);

        state.activeDashTicksRemaining = PhantomDashMechanics.DASH_DURATION_TICKS;
        state.dashDirX = dirX;
        state.dashDirZ = dirZ;
        state.dashPerTickDist = perTickDist;
        state.lastDashOriginX = origin.x;
        state.lastDashOriginY = origin.y;
        state.lastDashOriginZ = origin.z;
        state.lastDashYaw = player.getYRot();
        state.iframeTicksRemaining = PhantomDashMechanics.IFRAME_TICKS;
        state.perfectFlashTriggeredThisDash = false;
        state.passedThroughEntityIds.clear();

        // Project collision-safe full endpoint so VFX trail spawns on frame 1 without entering walls
        Vec3 previewEnd = simulateCollisionEnd(player, origin, dirX, dirZ, perTickDist * PhantomDashMechanics.DASH_DURATION_TICKS);

        // Execute tick 1 of 3 immediately for zero-latency responsiveness
        executeDashBurstTick(player, state, mods);

        S2CPhantomDashVfxPacket.sendToTrackingAndSelf(player, new S2CPhantomDashVfxPacket(
                origin.x, origin.y, origin.z,
                previewEnd.x, previewEnd.y, previewEnd.z,
                player.getId(), dirX, dirZ, false, player.getYRot()));

        syncHud(player, state);
    }

    private static void executeDashBurstTick(ServerPlayer player, DashState state, DashModifierProvider mods) {
        if (state.activeDashTicksRemaining <= 0) {
            return;
        }
        state.activeDashTicksRemaining--;

        ServerLevel level = player.serverLevel();
        Vec3 start = player.position();
        double curX = start.x;
        double curY = start.y;
        double curZ = start.z;

        double dist = state.dashPerTickDist;
        int steps = PhantomDashMechanics.computeSubStepCount(dist);
        double stepLen = steps > 0 ? dist / steps : 0.0;
        double stepX = state.dashDirX * stepLen;
        double stepZ = state.dashDirZ * stepLen;

        AABB box = player.getBoundingBox();
        boolean blocked = false;
        for (int i = 0; i < steps; i++) {
            AABB nextBox = box.move(stepX, 0.0, stepZ);
            if (level.noCollision(player, nextBox)) {
                box = nextBox;
                curX += stepX;
                curZ += stepZ;
                continue;
            }

            // Try clean step-up onto slabs (0.55b) or full 1-block ledges (1.05b) without clipping ceilings
            double steppedY = findSafeStepUpHeight(level, player, box, stepX, stepZ);
            if (steppedY > 0.0) {
                box = box.move(stepX, steppedY, stepZ);
                curX += stepX;
                curY += steppedY;
                curZ += stepZ;
            } else {
                blocked = true;
                break;
            }
        }

        if (blocked) {
            // Stop cleanly flush against solid walls instead of grinding extra ticks
            state.activeDashTicksRemaining = 0;
        }

        // Notify Wave 3 pass-through hook for entities along this burst segment
        AABB swept = new AABB(start.x, start.y, start.z, curX, curY, curZ)
                .inflate(player.getBbWidth() * 0.6 + 0.35, player.getBbHeight() * 0.5 + 0.2, player.getBbWidth() * 0.6 + 0.35);
        List<LivingEntity> passed = level.getEntitiesOfClass(LivingEntity.class, swept,
                e -> e != player && e.isAlive() && !e.isSpectator() && !state.passedThroughEntityIds.contains(e.getId()));
        for (LivingEntity target : passed) {
            state.passedThroughEntityIds.add(target.getId());
            mods.onDashPassThroughEntity(player, target);
        }

        // Apply position cleanly preserving player camera orientation (zero mouse snap)
        float priorFallDistance = player.fallDistance;
        player.setPos(curX, curY, curZ);
        if (player.connection != null) {
            player.connection.teleport(curX, curY, curZ, player.getYRot(), player.getXRot(), RelativeMovement.ROTATION);
        }

        if (state.activeDashTicksRemaining == 0) {
            // Crisp Toji-style momentum halt + soft fall-distance forgiveness (-10 blocks max)
            player.setDeltaMovement(state.dashDirX * 0.18, 0.0, state.dashDirZ * 0.18);
            player.hurtMarked = true;
            player.fallDistance = PhantomDashMechanics.reduceFallDistance(priorFallDistance);
        } else {
            player.fallDistance = priorFallDistance;
            player.setDeltaMovement(state.dashDirX * 0.35, Math.max(0.0, player.getDeltaMovement().y * 0.2), state.dashDirZ * 0.35);
            player.hurtMarked = true;
        }
    }

    private static double findSafeStepUpHeight(ServerLevel level, ServerPlayer player,
                                               AABB currentBox, double stepX, double stepZ) {
        double[] heights = {0.55, 1.05};
        for (double dy : heights) {
            if (level.noCollision(player, currentBox.move(0.0, dy, 0.0))
                    && level.noCollision(player, currentBox.move(stepX, dy, stepZ))) {
                return dy;
            }
        }
        return 0.0;
    }

    private static Vec3 simulateCollisionEnd(ServerPlayer player, Vec3 start,
                                             double dirX, double dirZ, double totalDist) {
        ServerLevel level = player.serverLevel();
        int steps = PhantomDashMechanics.computeSubStepCount(totalDist);
        if (steps <= 0) return start;

        double stepLen = totalDist / steps;
        double stepX = dirX * stepLen;
        double stepZ = dirZ * stepLen;
        double x = start.x;
        double y = start.y;
        double z = start.z;
        AABB box = player.getBoundingBox();

        for (int i = 0; i < steps; i++) {
            AABB nextBox = box.move(stepX, 0.0, stepZ);
            if (level.noCollision(player, nextBox)) {
                box = nextBox;
                x += stepX;
                z += stepZ;
                continue;
            }
            double steppedY = findSafeStepUpHeight(level, player, box, stepX, stepZ);
            if (steppedY > 0.0) {
                box = box.move(stepX, steppedY, stepZ);
                x += stepX;
                y += steppedY;
                z += stepZ;
            } else {
                break;
            }
        }
        return new Vec3(x, y, z);
    }

    /**
     * Returns true when {@code source} represents a dodgeable combat/hazard hit eligible for
     * Perfect Flash (entity-sourced attack, direct entity, explosion, or projectile).
     * Environmental and passive DoT sources (fire, poison, wither, drowning, starving, fall) return false.
     */
    public static boolean isPerfectFlashEligibleSource(@Nullable DamageSource source) {
        if (source == null || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return false;
        }
        return PhantomDashMechanics.isPerfectFlashEligible(
                source.getEntity() != null,
                source.getDirectEntity() != null,
                source.is(DamageTypeTags.IS_EXPLOSION),
                source.is(DamageTypeTags.IS_PROJECTILE));
    }

    private static void triggerPerfectFlashIfEligible(ServerPlayer player, DashState state, DamageSource source) {
        if (state.perfectFlashTriggeredThisDash || !isPerfectFlashEligibleSource(source)) {
            return;
        }
        state.perfectFlashTriggeredThisDash = true;
        state.perfectFlashWindowTicks = PhantomDashMechanics.PERFECT_FLASH_WINDOW_TICKS;

        // Refund +15 mana (capped at maxMana, automatically synced to client)
        PlayerSkillController.grantMana(player, PhantomDashMechanics.PERFECT_FLASH_MANA_REFUND);

        // Broadcast gold-violet flash VFX + single client-side SFX pair to tracking players & self
        S2CPhantomDashVfxPacket.sendToTrackingAndSelf(player, new S2CPhantomDashVfxPacket(
                state.lastDashOriginX, state.lastDashOriginY, state.lastDashOriginZ,
                player.getX(), player.getY(), player.getZ(),
                player.getId(), state.dashDirX, state.dashDirZ, true, state.lastDashYaw));

        syncHud(player, state);
    }

    // ===== Forge Event Hooks =====

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;

        DashState state = STATES.get(player.getUUID());
        if (state == null) return;

        DashModifierProvider mods = modifierProvider;
        boolean hudDirty = false;

        int maxCharges = Math.max(1, mods.maxCharges(player));
        if (syncMaxCharges(state, maxCharges)) {
            hudDirty = true;
        }

        if (state.activeDashTicksRemaining > 0) {
            if (!player.isAlive() || player.isSpectator() || ReactionStateManager.isFrozen(player)) {
                state.activeDashTicksRemaining = 0;
            } else {
                executeDashBurstTick(player, state, mods);
            }
        } else if (player.onGround() && state.airStepsUsed > 0) {
            state.airStepsUsed = 0;
        }

        if (state.iframeTicksRemaining > 0) {
            state.iframeTicksRemaining--;
        }

        if (state.perfectFlashWindowTicks > 0) {
            state.perfectFlashWindowTicks--;
            if (state.perfectFlashWindowTicks == 0) {
                hudDirty = true;
            }
        }

        if (state.charges < state.maxCharges) {
            if (state.cooldownTicks > 0) {
                state.cooldownTicks--;
            }
            if (state.cooldownTicks <= 0) {
                state.charges = Math.min(state.maxCharges, state.charges + 1);
                if (state.charges < state.maxCharges) {
                    int nextCd = PhantomDashMechanics.selectCooldownTicks(
                            PlayerSkillController.getState(player).getCurrentMana(),
                            Math.max(0.20, mods.cooldownMultiplier(player)));
                    state.cooldownTicks = nextCd;
                    state.maxCooldownTicks = nextCd;
                } else {
                    state.maxCooldownTicks = 0;
                }
                hudDirty = true;
            } else if (player.tickCount % 5 == 0) {
                hudDirty = true;
            }
        }

        if (hudDirty) {
            syncHud(player, state);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingAttack(LivingAttackEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.level().isClientSide()) return;
        DamageSource source = event.getSource();
        if (source == null || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;

        DashState state = STATES.get(player.getUUID());
        if (state == null || state.iframeTicksRemaining <= 0) return;

        event.setCanceled(true);
        triggerPerfectFlashIfEligible(player, state, source);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingDamage(LivingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        DamageSource source = event.getSource();
        if (victim == null || source == null || victim.level().isClientSide()) return;
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;

        // Defense-in-depth i-frame guard if a damage source bypassed LivingAttackEvent
        if (victim instanceof ServerPlayer defender) {
            DashState defState = STATES.get(defender.getUUID());
            if (defState != null && defState.iframeTicksRemaining > 0) {
                event.setCanceled(true);
                triggerPerfectFlashIfEligible(defender, defState, source);
                return;
            }
        }

        // Perfect Flash Counter Strike (+15% damage on next outgoing hit within 1.5s)
        if (source.getEntity() instanceof ServerPlayer attacker && victim != attacker && event.getAmount() > 0.0f) {
            if (consumePerfectFlashWindow(attacker.getUUID())) {
                event.setAmount((float) (event.getAmount() * (1.0 + PhantomDashMechanics.PERFECT_FLASH_DAMAGE_BONUS)));
                attacker.serverLevel().sendParticles(ParticleTypes.CRIT,
                        victim.getX(), victim.getY() + victim.getBbHeight() * 0.6, victim.getZ(),
                        8, 0.25, 0.25, 0.25, 0.14);
                attacker.level().playSound(null, victim.getX(), victim.getY(), victim.getZ(),
                        SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 0.75f, 1.35f);
                DashState atkState = STATES.get(attacker.getUUID());
                if (atkState != null) {
                    syncHud(attacker, atkState);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            DashState state = getOrCreateState(player, modifierProvider);
            syncHud(player, state);
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            DashState state = getOrCreateState(player, modifierProvider);
            state.activeDashTicksRemaining = 0;
            state.iframeTicksRemaining = 0;
            state.perfectFlashWindowTicks = 0;
            state.airStepsUsed = 0;
            state.charges = state.maxCharges;
            state.cooldownTicks = 0;
            state.maxCooldownTicks = 0;
            syncHud(player, state);
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        STATES.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStop(ServerStoppedEvent event) {
        STATES.clear();
    }

    // ===== Helpers =====

    private static DashState getOrCreateState(ServerPlayer player, DashModifierProvider mods) {
        int maxCharges = Math.max(1, mods.maxCharges(player));
        return STATES.computeIfAbsent(player.getUUID(), id -> {
            DashState s = new DashState();
            s.maxCharges = maxCharges;
            s.charges = maxCharges;
            return s;
        });
    }

    private static boolean syncMaxCharges(DashState state, int newMax) {
        if (state.maxCharges == newMax) {
            return false;
        }
        int delta = newMax - state.maxCharges;
        state.maxCharges = newMax;
        if (delta > 0) {
            state.charges = Math.min(newMax, state.charges + delta);
        } else {
            state.charges = Math.min(newMax, state.charges);
        }
        return true;
    }

    private static void syncHud(ServerPlayer player, DashState state) {
        S2CPhantomDashHudPacket.send(player,
                state.charges,
                state.maxCharges,
                state.cooldownTicks,
                state.maxCooldownTicks,
                state.perfectFlashWindowTicks > 0);
    }
}
