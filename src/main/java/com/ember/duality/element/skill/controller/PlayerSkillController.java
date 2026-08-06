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

            // Element Charms are the only elemental casting system. Legacy Vision slots (0-4) are
            // rejected here rather than at the keybind alone, so that no remaining entry point --
            // a stale client sending the old packet, or the debug cast command -- can reach a
            // Vision skill and spend resources.
            if (!isCharmSlot(slotIndex)) {
                return;
            }

            ResourceLocation skillId = resolveCharmSkill(player, slotIndex - CHARM_SLOT_BASE);
            if (skillId == null) {
                return; // Empty Charm slot; feedback already sent
            }

            ElementSkill skill = ElementSkillRegistry.lookup(skillId);
            if (skill == null) {
                player.displayClientMessage(Component.literal("Skill not registered: " + skillId), true);
                return;
            }

            // Cooldown check
            if (ElementSkillCooldownManager.isOnCooldown(player, skillId)) {
                player.displayClientMessage(Component.literal("Skill on cooldown!"), true);
                return;
            }

            // Mana check. Charm skills are mana-only; the Ultimate Energy cost belonged to the
            // retired Vision slot 4 and is unreachable now that only Charm slots cast.
            if (state.getCurrentMana() < skill.getManaCost()) {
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
            ElementSkillContext context = ElementSkillContext.of(player, null);
            ElementSkillResult result = ElementSkillExecutor.executeSkill(skillId, context);

            if (result.success()) {
                state.recordCast(skillId, player.level().getGameTime());
                ElementSkillCooldownManager.setCooldown(player, skillId, skill.getCooldownTicks());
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
    private static ResourceLocation resolveCharmSkill(@Nonnull ServerPlayer player, int charmSlot) {
        ItemStack stack = CuriosSetup.getCharmInSlot(player, charmSlot);
        if (stack.isEmpty() || !(stack.getItem() instanceof ElementCharmItem charm)) {
            player.displayClientMessage(
                    Component.translatable("message.duality.charm.empty_slot", charmSlot + 1), true);
            return null;
        }
        return charm.getSkillId();
    }

    public static void interruptCast(@Nonnull ServerPlayer player, @Nonnull String reason) {        PlayerSkillState state = getState(player);
        if (state.getCastState() == CastState.CASTING || state.getCastState() == CastState.PREPARING) {
            state.setCastState(CastState.INTERRUPTED);
            CombatFeedbackManager.broadcastCombatPopup(player, "INTERRUPTED!", CombatFeedbackManager.PopupType.DAMAGE, 0);
            syncToClient(player);
        }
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
