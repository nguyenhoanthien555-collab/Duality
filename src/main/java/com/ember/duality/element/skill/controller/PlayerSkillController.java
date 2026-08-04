package com.ember.duality.element.skill.controller;

import com.ember.duality.Duality;
import com.ember.duality.element.combat.CombatFeedbackManager;
import com.ember.duality.element.debug.ElementProfiler;
import com.ember.duality.element.skill.*;
import com.ember.duality.element.skill.cast.CastState;
import com.ember.duality.element.vision.VisionBindingRegistry;
import com.ember.duality.element.vision.VisionSkillBinding;
import com.ember.duality.network.ModNetwork;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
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

            VisionSkillBinding binding = VisionBindingRegistry.lookup(state.getActiveVisionId());
            if (binding == null) {
                // Fallback to fire vision binding if unassigned
                binding = VisionBindingRegistry.lookup(new ResourceLocation("duality", "fire_vision"));
            }

            if (binding == null) {
                player.displayClientMessage(Component.literal("No Vision Skill Binding active!"), true);
                return;
            }

            ResourceLocation skillId = binding.getSkillForSlot(slotIndex);
            if (skillId == null) {
                player.displayClientMessage(Component.literal("No skill assigned to slot " + slotIndex), true);
                return;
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

            // Mana / Energy check
            if (slotIndex == 4) { // Ultimate slot
                if (state.getUltimateEnergy() < 100.0) {
                    player.displayClientMessage(Component.literal("Ultimate Energy not ready! (" + (int) state.getUltimateEnergy() + "/100)"), true);
                    return;
                }
            } else {
                if (state.getCurrentMana() < skill.getManaCost()) {
                    player.displayClientMessage(Component.literal("Insufficient Mana! (" + (int) state.getCurrentMana() + "/" + (int) skill.getManaCost() + ")"), true);
                    return;
                }
            }

            // Deduct resource costs
            if (slotIndex == 4) {
                state.setUltimateEnergy(0.0);
            } else {
                state.setCurrentMana(state.getCurrentMana() - skill.getManaCost());
            }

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
                syncToClient(player);
            }
        }
    }

    public static void interruptCast(@Nonnull ServerPlayer player, @Nonnull String reason) {
        PlayerSkillState state = getState(player);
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
