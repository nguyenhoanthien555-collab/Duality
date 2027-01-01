package com.ember.duality.element.skill.controller;

import com.ember.duality.Duality;
import com.ember.duality.curios.CuriosSetup;
import com.ember.duality.element.combat.CombatFeedbackManager;
import com.ember.duality.element.debug.ElementProfiler;
import com.ember.duality.element.skill.*;
import com.ember.duality.element.skill.cast.CastState;
import com.ember.duality.item.ElementCharmItem;
import com.ember.duality.network.ModNetwork;
import com.ember.duality.resonance.ResonanceBonuses;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative Player Skill Controller managing active casting, mana, ultimate energy, combo windows, and interrupt triggers.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class PlayerSkillController {

    private static final Map<UUID, PlayerSkillState> PLAYER_STATES = new ConcurrentHashMap<>();

    /**
     * Element Charm casts arrive as {@code CHARM_SLOT_BASE + charmSlot}, keeping them clear of the
     * legacy Vision slots 0-4. Slot 0 is the G keybind, slot 1 is H.
     */
    public static final int CHARM_SLOT_BASE = 10;

    private PlayerSkillController() {}

    @Nonnull
    public static PlayerSkillState getState(@Nonnull Player player) {
        return PLAYER_STATES.computeIfAbsent(player.getUUID(), k -> new PlayerSkillState());
    }

    /** Drops one player's skill state. Called on logout; see {@link #onLogout}. */
    public static void clearPlayer(@Nonnull UUID pid) {
        PLAYER_STATES.remove(pid);
    }

    /** Drops every player's skill state. Called on server stop; see {@link #onServerStop}. */
    public static void clearAll() {
        PLAYER_STATES.clear();
    }

    public static void handleCastInput(@Nonnull ServerPlayer player, int slotIndex, boolean isRelease, int chargeTicks) {
        try (var scope = ElementProfiler.profile(ElementProfiler.Operation.PLAYER_CONTROLLER)) {
            PlayerSkillState state = getState(player);

            if (state.getCastState() != CastState.IDLE && !isRelease) {
                return; // Already casting or preparing
            }

            // The authoritative one-cast-at-a-time gate, asked of the system that actually owns channel
            // state rather than of the mirror above.
            //
            // This is the fix for the reported defect. Nothing in this mod ever wrote CASTING or PREPARING,
            // so the guard above could never fire and every cast attempt made mid-channel walked straight
            // past it into the mana deduction below. That deduction calls recordManaCharge, which holds one
            // slot -- so the second attempt overwrote the live channel's record, was then rejected by the
            // executor's own channel check, and cleared the record outright in the failure branch. The
            // running Ritual was left with no record of what it had paid, so when it was interrupted the
            // refund fell through to a guess, and the player's mana no longer described what they had spent.
            // Refusing the attempt here, before a single point of mana moves, is what makes the cast
            // transactional: an in-flight channel's record cannot be touched by a cast that never starts.
            if (ElementSkillCastManager.isChannelActive(player)) {
                com.ember.duality.Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=SKILL_VALIDATION player={} slot={} result=FAIL failureCode=ALREADY_CHANNELING reason=A channel is already in progress", player.getUUID(), slotIndex);
                player.displayClientMessage(Component.translatable("message.duality.cast.already_channeling"), true);
                return;
            }

            if (com.ember.duality.element.reaction.ReactionStateManager.isFrozen(player)) {
                com.ember.duality.Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=SKILL_VALIDATION player={} slot={} result=FAIL failureCode=FROZEN reason=Player is currently frozen", player.getUUID(), slotIndex);
                player.displayClientMessage(Component.literal("Cannot cast skills while Frozen!"), true);
                return;
            }

            // Element Charms are the only elemental casting system. Legacy Vision slots (0-4) are
            // rejected here rather than at the keybind alone, so that no remaining entry point --
            // a stale client sending the old packet, or the debug cast command -- can reach a
            // Vision skill and spend resources.
            com.ember.duality.Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=PLAYER_INPUT player={} slot={}", player.getUUID(), slotIndex);

            if (!isCharmSlot(slotIndex)) {
                com.ember.duality.Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=SKILL_VALIDATION player={} slot={} result=FAIL failureCode=INVALID_SLOT reason=Slot is not a charm slot", player.getUUID(), slotIndex);
                return;
            }

            ElementCharmItem charm = resolveCharm(player, slotIndex - CHARM_SLOT_BASE);
            if (charm == null) {
                com.ember.duality.Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=SKILL_VALIDATION player={} slot={} result=FAIL failureCode=NO_CHARM_EQUIPPED reason=No element charm equipped in slot", player.getUUID(), slotIndex);
                return; // Empty Charm slot; feedback already sent
            }
            ResourceLocation skillId = charm.getSkillId();

            ElementSkill skill = ElementSkillRegistry.lookup(skillId);
            if (skill == null) {
                com.ember.duality.Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=SKILL_VALIDATION player={} skill={} result=FAIL failureCode=UNREGISTERED_SKILL reason=Skill not registered", player.getUUID(), skillId);
                player.displayClientMessage(Component.literal("Skill not registered: " + skillId), true);
                return;
            }

            // Cooldown check
            if (ElementSkillCooldownManager.isOnCooldown(player, skillId)) {
                com.ember.duality.Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=SKILL_VALIDATION player={} skill={} result=FAIL failureCode=ON_COOLDOWN reason=Skill is currently on cooldown", player.getUUID(), skillId);
                player.displayClientMessage(Component.literal("Skill on cooldown!"), true);
                return;
            }

            // Mana check. Charm skills are mana-only; the Ultimate Energy cost belonged to the
            // retired Vision slot 4 and is unreachable now that only Charm slots cast.
            //
            // The Charm's tier surcharges the cost, and the surcharged figure is the only one used from
            // here on -- for the affordability check, the deduction, and every refund. Checking the list
            // price would let a cast through that the player cannot actually pay for, and refunding it
            // would pay out less than was taken.
            //
            // state.getCurrentMana() is the authoritative pool and is read here, at the moment of the
            // check, rather than carried from anywhere earlier. Nothing between the read and the deduction
            // below can move it: both happen inside this call, on the server thread, and the channel gate
            // above has already refused the one case that used to interleave with a live channel's
            // bookkeeping.
            double manaCost = ElementSkillContext.scaleManaCost(skill.getManaCost(), charm.getManaCostMultiplier());
            double resonanceManaMult = ResonanceBonuses.manaCostMultiplier(player);
            if (resonanceManaMult != 1.0) {
                manaCost *= resonanceManaMult;
            }
            float staffManaMult = com.ember.duality.staffscythe.EquinoxStaffScytheItem.manaCostMultiplier(player);
            if (staffManaMult != 1.0F) {
                manaCost *= staffManaMult;
            }
            if (state.getCurrentMana() < manaCost) {
                com.ember.duality.Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=SKILL_VALIDATION player={} skill={} result=FAIL failureCode=INSUFFICIENT_MANA reason=Not enough mana (current={} required={})",
                        player.getUUID(), skillId, state.getCurrentMana(), manaCost);
                player.displayClientMessage(Component.literal("Insufficient Mana! (" + (int) state.getCurrentMana() + "/" + (int) Math.ceil(manaCost) + ")"), true);
                return;
            }

            // Deduct resource cost
            state.setCurrentMana(state.getCurrentMana() - manaCost);
            state.recordManaCharge(skillId, manaCost);

            // No combo bonus. A "COMBO!" popup here once claimed a "50% Combo Damage Boost" for a second
            // cast within 40 ticks, but the 1.5x it computed was never threaded into ElementSkillContext —
            // the only damage channel a Charm cast has is withCharmPower — so the multiplier was dead and
            // the popup advertised a buff the player never received. Retracting the claim rather than wiring
            // it: a live 1.5x would stack on the MASTERWORK power multiplier (1.75x) to 2.625x on the
            // trivially-maintained case of casting every two seconds, an uncapped mod-wide DPS inflation that
            // needs a balance pass and a cap decided deliberately, not switched on in passing.

            // Execute Skill via Runtime Executor
            boolean canUseSurge = skillId.getPath().endsWith("_sigil") || skillId.getPath().endsWith("_ritual");
            double surgeMult = canUseSurge
                    ? com.ember.duality.staffscythe.EquinoxStaffScytheItem.peekHarmonicSurgePowerMultiplier(player)
                    : 1.0;
            double skillTreeCdMult = com.ember.duality.skilltree.SkillTreeStatEngine.getSkillCooldownMultiplier(player);
            double temperingCdMult = com.ember.duality.forge.tempering.TemperingEvents.getCooldownMultiplier(player);
            double skillTreePowerMult = 1.0 + com.ember.duality.skilltree.SkillTreeStatEngine.getSpellPowerBonus(player);
            ElementSkillContext context = ElementSkillContext.of(player, null)
                    .withElementalApplication(
                            charm.getApplicationIntensityBonus(),
                            charm.getApplicationDurationMultiplier()
                    )
                    .withCharmEfficiency(
                            charm.getCooldownMultiplier() * skillTreeCdMult * temperingCdMult,
                            charm.getManaCostMultiplier()
                    )
                    // The rung as well as what it buys: without it the executor cannot tell a Masterwork
                    // cast from a Basic one, and all five rungs threw the same seven particles and played
                    // at the same volume -- an upgrade the player could read on a tooltip and never see.
                    .withCharmRung(charm.getTier().getRung())
                    // And what the rung is worth in the spell itself. Without this the ladder moved only
                    // cooldown, mana and aura uptime, so every rung resolved for identical damage -- the
                    // upgrade the player could feel least of all. DamageEffect and HealEffect read it
                    // through ElementSkillContext.scaledPower.
                    .withCharmPower(charm.getPowerMultiplier() * surgeMult * skillTreePowerMult)
                    // And what the rung costs in commitment. Every Charm skill is authored instant, so
                    // this is the only thing that gives an above-Basic cast a wind-up at all: the executor
                    // reads it to decide whether the cast channels, and a channel telegraphs and can be
                    // interrupted. Basic contributes zero and stays exactly as instant as it shipped.
                    .withCharmCastTime(charm.getTier().getCastTimeBonusTicks());
            ElementSkillResult result = ElementSkillExecutor.executeSkill(skillId, context);

            com.ember.duality.Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=SKILL_EXECUTION player={} slot={} skill={} success={}",
                    player.getUUID(), slotIndex, skillId, result.success());

            if (result.success()) {
                if (surgeMult > 1.0) {
                    com.ember.duality.staffscythe.EquinoxStaffScytheItem.clearHarmonicSurge(player);
                }
                // Cooldown is deliberately NOT set here. A channeled skill returns success the moment
                // its channel starts, so setting it here charged a full cooldown for a cast that had
                // not happened yet and could still be interrupted. ElementSkillExecutor sets the
                // cooldown when the skill actually resolves, which is the same tick for an instant
                // cast and the release tick for a channel -- one authority, one semantic.

                // Success means one of two different things, and the difference is the whole reason the
                // cast state machine had been dead: a channel has started and is still owed a resolution,
                // or an instant skill has already resolved and this cast is over. Only the cast manager
                // can tell them apart -- ElementSkillResult cannot, since a channel start and an instant
                // resolve both report success -- so it is asked rather than guessed at.
                if (ElementSkillCastManager.isChannelActive(player)) {
                    // A live channel, so the player is genuinely mid-cast and must be refused a second one.
                    // The charge record stays: it is what the refund will pay back if this channel breaks.
                    state.setCastState(CastState.CASTING);
                } else {
                    // Resolved on the spot. Nothing is owed, so the record is dropped -- leaving it would
                    // let a later refund for the same skill id pay out a cast that had already been paid
                    // for and delivered.
                    state.clearManaCharge();
                }
            } else {
                // Refund mana if skill execution failed or was cancelled by pre-cast event. This is
                // the only refund path for a cast that never entered ACTIVE_CASTS; a channel that
                // started and then failed is refunded by refundChannelCost below. Clearing the record
                // here is what stops a later stray refund from paying for this cast a second time.
                state.setCurrentMana(state.getCurrentMana() + manaCost);
                state.clearManaCharge();
            }

            // Always sync: the resource cost above was already deducted, so the client must see the
            // new mana immediately even when execution failed, otherwise the HUD shows a stale
            // value until the next periodic tick sync and then jumps.
            syncToClient(player);
        }
    }

    /** True when the incoming slot index addresses an Element Charm rather than a legacy Vision slot. */
    public static boolean isCharmSlot(int slotIndex) {
        return slotIndex >= CHARM_SLOT_BASE
                && slotIndex < CHARM_SLOT_BASE + CuriosSetup.ELEMENT_CHARM_SLOT_COUNT;
    }

    /**
     * Resolves the skill granted by the Element Charm equipped in the given Charm slot.
     * Returns null when the slot is empty or does not hold an {@link ElementCharmItem}.
     */
    @Nullable
    private static ElementCharmItem resolveCharm(@Nonnull ServerPlayer player, int charmSlot) {
        ItemStack stack = CuriosSetup.getCharmInSlot(player, charmSlot);
        if (stack.isEmpty() || !(stack.getItem() instanceof ElementCharmItem charm)) {
            player.displayClientMessage(
                    Component.translatable("message.duality.charm.empty_slot", charmSlot + 1), true);
            return null;
        }
        return charm;
    }

    /**
     * Ends whatever this player is casting, refunds it, and returns them to a state they can cast from.
     *
     * <p>Was unreachable dead code. It only acted when the player's {@code castState} was CASTING or
     * PREPARING, and nothing in this mod ever wrote either — so a player hit mid-Ritual had their channel
     * torn down by {@code ElementSkillCastManager}'s own hurt subscriber while this method, the one the
     * controller calls, looked at an IDLE state and did nothing. The channel vanished, the mana was gone,
     * and no part of the player's authoritative state recorded that anything had happened.
     *
     * <p>So the teardown is delegated rather than duplicated: {@code interruptCast} on the cast manager
     * removes the cast and refunds through the same single-shot gate every other terminal path uses, which
     * is why calling this on a player with no channel is a harmless no-op and why calling it twice refunds
     * once. The state reset comes back through {@link #onChannelEnded}, which that teardown calls.
     *
     * <p>An uninterruptible channel is left standing. Waking this method up means it now runs alongside the
     * cast manager's own damage subscriber, which has always honoured {@code isInterruptible}; without the
     * same check here, making the controller live would have quietly made every uninterruptible skill
     * interruptible after all.
     *
     * <p>With no channel in flight the state is still reconciled, because a {@code castState} stuck above
     * IDLE is the one failure worse than the dead machine this replaces: the guard at the top of
     * {@link #handleCastInput} only forgives a non-IDLE state on a release, which the only sender never
     * sets, so a stuck state locks the player out of casting for the rest of the session. Nothing is ever
     * parked on INTERRUPTED for the same reason — the popup is the feedback, the state is permission to act
     * again.
     */
    public static void interruptCast(@Nonnull ServerPlayer player, @Nonnull String reason) {
        if (ElementSkillCastManager.isChannelActive(player)) {
            if (!ElementSkillCastManager.isChannelInterruptible(player)) {
                return;
            }
            ElementSkillCastManager.interruptCast(player.getUUID(), reason);
            CombatFeedbackManager.broadcastCombatPopup(player, "INTERRUPTED!", CombatFeedbackManager.PopupType.DAMAGE, 0);
            return;
        }

        if (getState(player).getCastState() != CastState.IDLE) {
            onChannelEnded(player);
        }
    }

    /**
     * Returns a caster to a state they can cast from, once the channel they were holding has ended.
     *
     * <p>Called from both of {@code ElementSkillCastManager}'s terminal paths — the cancel funnel and the
     * release branch — because a cast state that is only ever set is a cast state that eventually sticks.
     * With the machine live, a channel that ended without clearing CASTING would refuse the player every
     * subsequent cast, which is a worse failure than the dead machine it replaces.
     *
     * <p>Also drops any charge record the channel still held. On the release path the spell resolved, so
     * nothing is owed; on the cancel path the refund has already been paid and consuming the record is what
     * paid it, so there is nothing left to drop. Clearing unconditionally is the cheaper invariant: no
     * record outlives the cast that made it, whatever ended it.
     *
     * <p>Non-player casters no-op. Mobs channel through the same manager but have no
     * {@link PlayerSkillState} to reconcile and never paid for a cast.
     */
    public static void onChannelEnded(@Nonnull LivingEntity caster) {
        if (!(caster instanceof ServerPlayer player)) return;

        PlayerSkillState state = getState(player);
        state.setCastState(CastState.IDLE);
        state.clearManaCharge();
        syncToClient(player);
    }

    /**
     * Returns the mana a channel already paid for, because that channel will never resolve.
     *
     * <p>Mana is charged up front in {@link #handleCastInput} — before the channel starts — so that a
     * player cannot queue a Ritual they cannot afford and cannot regenerate into it for free. The cost
     * therefore has to come back on every path that ends a channel without a release, and it must come
     * back exactly once. The single-shot guarantee is not implemented here: each caller reaches this
     * only after it has itself removed the cast from {@code ACTIVE_CASTS}, and that removal is atomic,
     * so two paths racing on the same channel produce exactly one refund.
     *
     * <p>Non-player casters no-op: mana lives in {@link PlayerSkillState}, which only players have, and
     * mobs never paid anything for their casts.
     *
     * <p>What comes back is what was recorded as charged, and <em>only</em> that. An upgraded Charm pays a
     * surcharged price, so refunding {@code skill.getManaCost()} would hand back less than the cast took and
     * silently tax the player for holding a better Charm; while the tier was a discount the same mismatch
     * ran the other way and made every interruptible channel a mana pump. Either way the list price is the
     * one figure that is certain to be wrong.
     *
     * <p>With nothing recorded, nothing is paid. That is the case for a channel that was never charged here
     * at all — a mob-originated cast — and for a refund arriving a second time for the same skill, since the
     * record is cleared on read. Paying out a figure this method has no record of taking is how mana comes
     * to describe something other than what the player spent, which is precisely the defect this path
     * exists to prevent.
     */
    /** Fraction of charged mana returned when a channel ends without resolving. */
    public static double refundRatioFor(@Nonnull ElementSkill skill, @Nonnull String reason) {
        if (skill.getId().getPath().endsWith("_ritual")
                && reason != null && reason.startsWith("Interrupted:")) {
            return 0.85;
        }
        return 1.0;
    }

    public static void refundChannelCost(@Nonnull LivingEntity caster, @Nonnull ElementSkill skill,
                                        @Nonnull String reason) {
        if (!(caster instanceof ServerPlayer player)) return;
        if (skill.getManaCost() <= 0.0) return;

        PlayerSkillState state = getState(player);
        double recorded = state.consumeManaCharge(skill.getId());
        if (recorded <= 0.0) {
            Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=CHANNEL_REFUND player={} skill={} mana=0.0 reason={} note=NO_CHARGE_RECORDED",
                    player.getUUID(), skill.getId(), reason);
            return;
        }
        double ratio = refundRatioFor(skill, reason);
        double refunded = recorded * ratio;
        // setCurrentMana clamps to the pool, so a refund arriving after regen cannot overfill it.
        state.setCurrentMana(state.getCurrentMana() + refunded);
        if (ratio < 1.0) {
            player.displayClientMessage(
                    Component.translatable("message.duality.ritual.interrupted_backlash",
                            (int) Math.round(refunded)), true);
        }
        Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=CHANNEL_REFUND player={} skill={} mana={} ratio={} reason={}",
                player.getUUID(), skill.getId(), refunded, ratio, reason);
        syncToClient(player);
    }

    /**
     * Keeps the player's mirrored cast state honest against the system that owns the real thing.
     *
     * <p>Belt to {@link #onChannelEnded}'s braces. The state is written on cast and cleared on every
     * terminal channel path, so in principle it cannot drift — but it is a field in a memory-only map and
     * the thing it mirrors lives in another map keyed the same way, and the cost of the two disagreeing is
     * asymmetric: a stale CASTING locks the player out of casting entirely, where a stale IDLE costs one
     * redundant gate check that {@link #handleCastInput} makes against the cast manager anyway. Reconciling
     * every tick means no drift can outlive the tick that caused it, whatever caused it.
     */
    private static void reconcileCastState(@Nonnull ServerPlayer player, @Nonnull PlayerSkillState state) {
        boolean channeling = ElementSkillCastManager.isChannelActive(player);
        if (channeling && state.getCastState() == CastState.IDLE) {
            state.setCastState(CastState.CASTING);
        } else if (!channeling && state.getCastState() != CastState.IDLE) {
            state.setCastState(CastState.IDLE);
        }
    }

    /** Restores mana directly to a player's pool (used by Elemental Pair Resonances) and syncs immediately. */
    public static void grantMana(@Nonnull ServerPlayer player, double amount) {
        if (amount <= 0.0) return;
        PlayerSkillState state = getState(player);
        state.setCurrentMana(state.getCurrentMana() + amount);
        syncToClient(player);
    }

    /** Grants a temporary mana regeneration boost (used by Catalyst Flow) if off internal cooldown. */
    public static void grantManaRegenBoost(@Nonnull ServerPlayer player, int durationTicks, int cooldownTicks) {
        if (getState(player).grantManaRegenBoost(durationTicks, cooldownTicks)) {
            syncToClient(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !event.player.level().isClientSide()) {
            PlayerSkillState state = getState(event.player);
            state.setSkillTreeMaxManaBonus(com.ember.duality.skilltree.SkillTreeStatEngine.getMaxManaBonus(event.player));
            double masteryManaMult = com.ember.duality.mastery.CodexMasteryBlessings.manaRegenMultiplier(event.player);
            double skillTreeManaMult = com.ember.duality.skilltree.SkillTreeStatEngine.getManaRegenMultiplier(event.player);
            double temperingManaMult = com.ember.duality.forge.tempering.TemperingEvents.getManaRegenMultiplier(event.player);
            // Pause natural mana regen while a TOGGLE_DRAIN domain/aura is active so upkeep drains steeply
            if (!com.ember.duality.skilltree.skill.AnimeCapstoneExecutor.isToggleActive(event.player.getUUID())) {
                state.tickManaRegen(masteryManaMult * skillTreeManaMult * temperingManaMult);
            }
            if (event.player instanceof ServerPlayer serverPlayer) {
                reconcileCastState(serverPlayer, state);
                boolean channeling = ElementSkillCastManager.isChannelActive(serverPlayer);
                if (event.player.tickCount % (channeling ? 2 : 10) == 0) {
                    syncToClient(serverPlayer);
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onPlayerHurt(LivingHurtEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            if (event.getAmount() > 4.0f) {
                interruptCast(player, "Heavy damage");
            }
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer serverPlayer) {
            syncToClient(serverPlayer);
        }
    }

    /**
     * Drop a player's skill state when they log out. Without this, {@link #PLAYER_STATES} — a static map
     * that outlives any single world in the shared integrated-server JVM — carried transient mana and cast
     * state into the next world loaded after a quit-to-title. Same fix pattern as
     * {@code ResonanceManager.Lifecycle} and {@code ElementSkillCooldownManager.Lifecycle}.
     */
    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        clearPlayer(event.getEntity().getUUID());
    }

    /** Full wipe on server stop, so single-player world switches start clean. */
    @SubscribeEvent
    public static void onServerStop(ServerStoppedEvent event) {
        clearAll();
    }

    public static void syncToClient(@Nonnull ServerPlayer player) {
        PlayerSkillState state = getState(player);
        S2CPlayerSkillStatePacket.SlotSync slot0 = buildSlotSync(player, 0);
        S2CPlayerSkillStatePacket.SlotSync slot1 = buildSlotSync(player, 1);

        ResourceLocation activeChannelSkill = ElementSkillCastManager.getActiveSkillId(player);
        float channelProgress = 0.0f;
        int activeChannelSlot = -1;
        if (activeChannelSkill != null) {
            channelProgress = ElementSkillCastManager.getChannelProgress(player);
            if (slot0.isEquipped() && activeChannelSkill.toString().equals(slot0.skillId())) {
                activeChannelSlot = 0;
            } else if (slot1.isEquipped() && activeChannelSkill.toString().equals(slot1.skillId())) {
                activeChannelSlot = 1;
            }
        }

        S2CPlayerSkillStatePacket packet = new S2CPlayerSkillStatePacket(
                state.getCastState().ordinal(),
                state.getCurrentMana(),
                state.getMaxMana(),
                channelProgress,
                activeChannelSlot,
                slot0,
                slot1
        );
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    @Nonnull
    private static S2CPlayerSkillStatePacket.SlotSync buildSlotSync(@Nonnull ServerPlayer player, int charmSlot) {
        ItemStack stack = CuriosSetup.getCharmInSlot(player, charmSlot);
        if (stack.isEmpty() || !(stack.getItem() instanceof ElementCharmItem charm)) {
            return S2CPlayerSkillStatePacket.SlotSync.EMPTY;
        }
        ResourceLocation skillId = charm.getSkillId();
        ElementSkill skill = ElementSkillRegistry.lookup(skillId);
        int remainingCd = ElementSkillCooldownManager.getRemainingTicks(player, skillId);
        if (skill == null) {
            return new S2CPlayerSkillStatePacket.SlotSync(
                    skillId.toString(),
                    charm.getElementId().toString(),
                    remainingCd,
                    0,
                    0.0,
                    0,
                    true,
                    0.0,
                    ""
            );
        }
        int totalCd = ElementSkillContext.scaleCooldownTicks(
                skill.getCooldownTicks(),
                charm.getCooldownMultiplier()
                        * com.ember.duality.skilltree.SkillTreeStatEngine.getSkillCooldownMultiplier(player)
                        * com.ember.duality.forge.tempering.TemperingEvents.getCooldownMultiplier(player));
        return new S2CPlayerSkillStatePacket.SlotSync(
                skillId.toString(),
                skill.getElementId().toString(),
                remainingCd,
                totalCd,
                skill.getBaseDamage(),
                skill.getCastTimeTicks(),
                skill.isInstant(),
                skill.getManaCost(),
                skill.getDisplayName().getString()
        );
    }
}
