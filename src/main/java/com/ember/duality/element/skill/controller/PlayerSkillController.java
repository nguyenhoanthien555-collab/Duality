package com.ember.duality.element.skill.controller;

import com.ember.duality.Duality;
import com.ember.duality.curios.CuriosSetup;
import com.ember.duality.element.combat.CombatFeedbackManager;
import com.ember.duality.element.debug.ElementProfiler;
import com.ember.duality.element.skill.*;
import com.ember.duality.element.skill.cast.CastState;
import com.ember.duality.item.ElementCharmItem;
import com.ember.duality.network.ModNetwork;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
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

    public static void handleCastInput(@Nonnull ServerPlayer player, int slotIndex, boolean isRelease, int chargeTicks) {
        try (var scope = ElementProfiler.profile(ElementProfiler.Operation.PLAYER_CONTROLLER)) {
            PlayerSkillState state = getState(player);

            if (state.getCastState() != CastState.IDLE && !isRelease) {
                return; // Already casting or preparing
            }

            if (com.ember.duality.element.reaction.ReactionStateManager.isFrozen(player)) {
                com.ember.duality.Duality.LOGGER.warn("[DUALITY-ELEMENT-TRACE] stage=SKILL_VALIDATION player={} slot={} result=FAIL failureCode=FROZEN reason=Player is currently frozen", player.getUUID(), slotIndex);
                player.displayClientMessage(Component.literal("Cannot cast skills while Frozen!"), true);
                return;
            }

            // Element Charms are the only elemental casting system. Legacy Vision slots (0-4) are
            // rejected here rather than at the keybind alone, so that no remaining entry point --
            // a stale client sending the old packet, or the debug cast command -- can reach a
            // Vision skill and spend resources.
            com.ember.duality.Duality.LOGGER.info("[DUALITY-ELEMENT-TRACE] stage=PLAYER_INPUT player={} slot={}", player.getUUID(), slotIndex);

            if (!isCharmSlot(slotIndex)) {
                com.ember.duality.Duality.LOGGER.warn("[DUALITY-ELEMENT-TRACE] stage=SKILL_VALIDATION player={} slot={} result=FAIL failureCode=INVALID_SLOT reason=Slot is not a charm slot", player.getUUID(), slotIndex);
                return;
            }

            ElementCharmItem charm = resolveCharm(player, slotIndex - CHARM_SLOT_BASE);
            if (charm == null) {
                com.ember.duality.Duality.LOGGER.warn("[DUALITY-ELEMENT-TRACE] stage=SKILL_VALIDATION player={} slot={} result=FAIL failureCode=NO_CHARM_EQUIPPED reason=No element charm equipped in slot", player.getUUID(), slotIndex);
                return; // Empty Charm slot; feedback already sent
            }
            ResourceLocation skillId = charm.getSkillId();

            ElementSkill skill = ElementSkillRegistry.lookup(skillId);
            if (skill == null) {
                com.ember.duality.Duality.LOGGER.warn("[DUALITY-ELEMENT-TRACE] stage=SKILL_VALIDATION player={} skill={} result=FAIL failureCode=UNREGISTERED_SKILL reason=Skill not registered", player.getUUID(), skillId);
                player.displayClientMessage(Component.literal("Skill not registered: " + skillId), true);
                return;
            }

            // Cooldown check
            if (ElementSkillCooldownManager.isOnCooldown(player, skillId)) {
                com.ember.duality.Duality.LOGGER.warn("[DUALITY-ELEMENT-TRACE] stage=SKILL_VALIDATION player={} skill={} result=FAIL failureCode=ON_COOLDOWN reason=Skill is currently on cooldown", player.getUUID(), skillId);
                player.displayClientMessage(Component.literal("Skill on cooldown!"), true);
                return;
            }

            // Mana check. Charm skills are mana-only; the Ultimate Energy cost belonged to the
            // retired Vision slot 4 and is unreachable now that only Charm slots cast.
            if (state.getCurrentMana() < skill.getManaCost()) {
                com.ember.duality.Duality.LOGGER.warn("[DUALITY-ELEMENT-TRACE] stage=SKILL_VALIDATION player={} skill={} result=FAIL failureCode=INSUFFICIENT_MANA reason=Not enough mana (current={} required={})",
                        player.getUUID(), skillId, state.getCurrentMana(), skill.getManaCost());
                player.displayClientMessage(Component.literal("Insufficient Mana! (" + (int) state.getCurrentMana() + "/" + (int) skill.getManaCost() + ")"), true);
                return;
            }

            // Deduct resource cost
            state.setCurrentMana(state.getCurrentMana() - skill.getManaCost());

            // Apply Combo Bonus if executed within 40 ticks (2.0s)
            double comboBonus = 1.0;
            if (state.getLastCastSkillId() != null && player.level().getGameTime() - state.getLastCastTick() <= 40) {
                comboBonus = 1.5; // 50% Combo Damage Boost!
                CombatFeedbackManager.broadcastCombatPopup(player, "COMBO!", CombatFeedbackManager.PopupType.REACTION, 1.5);
            }

            // Execute Skill via Runtime Executor
            ElementSkillContext context = ElementSkillContext.of(player, null)
                    .withElementalApplication(
                            charm.getApplicationIntensityBonus(),
                            charm.getApplicationDurationMultiplier()
                    );
            ElementSkillResult result = ElementSkillExecutor.executeSkill(skillId, context);

            com.ember.duality.Duality.LOGGER.info("[DUALITY-ELEMENT-TRACE] stage=SKILL_EXECUTION player={} slot={} skill={} success={}",
                    player.getUUID(), slotIndex, skillId, result.success());

            if (result.success()) {
                state.recordCast(skillId, player.level().getGameTime());
                // Cooldown is deliberately NOT set here. A channeled skill returns success the moment
                // its channel starts, so setting it here charged a full cooldown for a cast that had
                // not happened yet and could still be interrupted. ElementSkillExecutor sets the
                // cooldown when the skill actually resolves, which is the same tick for an instant
                // cast and the release tick for a channel -- one authority, one semantic.
            } else {
                // Refund mana if skill execution failed or was cancelled by pre-cast event. This is
                // the only refund path for a cast that never entered ACTIVE_CASTS; a channel that
                // started and then failed is refunded by refundChannelCost below.
                state.setCurrentMana(state.getCurrentMana() + skill.getManaCost());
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

    public static void interruptCast(@Nonnull ServerPlayer player, @Nonnull String reason) {        PlayerSkillState state = getState(player);
        if (state.getCastState() == CastState.CASTING || state.getCastState() == CastState.PREPARING) {
            state.setCastState(CastState.INTERRUPTED);
            CombatFeedbackManager.broadcastCombatPopup(player, "INTERRUPTED!", CombatFeedbackManager.PopupType.DAMAGE, 0);
            syncToClient(player);
        }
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
     */
    public static void refundChannelCost(@Nonnull LivingEntity caster, @Nonnull ElementSkill skill,
                                        @Nonnull String reason) {
        if (!(caster instanceof ServerPlayer player)) return;
        if (skill.getManaCost() <= 0.0) return;

        PlayerSkillState state = getState(player);
        // setCurrentMana clamps to the pool, so a refund arriving after regen cannot overfill it.
        state.setCurrentMana(state.getCurrentMana() + skill.getManaCost());
        Duality.LOGGER.info("[DUALITY-ELEMENT-TRACE] stage=CHANNEL_REFUND player={} skill={} mana={} reason={}",
                player.getUUID(), skill.getId(), skill.getManaCost(), reason);
        syncToClient(player);
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !event.player.level().isClientSide()) {
            PlayerSkillState state = getState(event.player);
            state.tickManaRegen();
            if (event.player.tickCount % 10 == 0 && event.player instanceof ServerPlayer serverPlayer) {
                syncToClient(serverPlayer);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerHurt(LivingHurtEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            if (event.getAmount() > 4.0f) {
                interruptCast(player, "Heavy damage");
            }
            // Add Ultimate Energy on taking damage
            getState(player).addUltimateEnergy(event.getAmount() * 0.5);
        }
        if (event.getSource().getEntity() instanceof ServerPlayer attacker) {
            // Add Ultimate Energy on dealing damage
            getState(attacker).addUltimateEnergy(event.getAmount() * 0.8);
        }
    }

    public static void syncToClient(@Nonnull ServerPlayer player) {
        PlayerSkillState state = getState(player);
        S2CPlayerSkillStatePacket packet = new S2CPlayerSkillStatePacket(
                state.getActiveVisionId().toString(),
                state.getCastState().ordinal(),
                state.getCurrentMana(),
                state.getMaxMana(),
                state.getUltimateEnergy()
        );
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }
}
