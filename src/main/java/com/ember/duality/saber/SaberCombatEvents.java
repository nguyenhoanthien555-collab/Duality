package com.ember.duality.saber;

import com.ember.duality.Duality;
import com.ember.duality.network.ModNetwork;
import com.ember.duality.registry.DualityConfig;
import com.ember.duality.registry.ModSounds;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.CriticalHitEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Physical-only vanilla-plus combat hooks, ignite cue, hit SFX, and purely cosmetic S2C hit VFX
 * dispatch for the Zero Sabers (Z Saber &amp; ZX Saber).
 *
 * <p>No elements, no afflictions, no reactions, no re-entrant {@code hurt()} calls: armor bypass
 * and crit scaling mutate the single vanilla {@code playerAttack} damage event directly so kill
 * credit, knockback, looting, and invulnerability frames remain 100% vanilla.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class SaberCombatEvents {

    private static final long IGNITE_COOLDOWN_TICKS = 10L;

    private record PendingCrit(int targetId, long gameTime, boolean isCrit) {}

    private static final Map<UUID, PendingCrit> PENDING_CRIT = new HashMap<>();
    private static final Map<UUID, Integer> LAST_SELECTED_SLOT = new HashMap<>();
    private static final Map<UUID, Long> LAST_IGNITE_TICK = new HashMap<>();

    private SaberCombatEvents() {}

    @SubscribeEvent
    public static void onCriticalHit(CriticalHitEvent event) {
        if (!DualityConfig.saberEnabled()) return;
        Player player = event.getEntity();
        if (player.level().isClientSide) return;
        ItemStack mainHand = player.getMainHandItem();
        if (!(mainHand.getItem() instanceof SecretSaberItem)) return;

        boolean crit = event.isVanillaCritical() || event.getResult() == net.minecraftforge.eventbus.api.Event.Result.ALLOW;
        int targetId = event.getTarget() != null ? event.getTarget().getId() : -1;
        PENDING_CRIT.put(player.getUUID(), new PendingCrit(targetId, player.level().getGameTime(), crit));

        if (crit) {
            SaberTier tier = SaberTier.of(mainHand);
            if (tier.critDamageMultiplier() > 1.0F) {
                event.setDamageModifier(event.getDamageModifier() * tier.critDamageMultiplier());
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLivingHurt(LivingHurtEvent event) {
        if (!DualityConfig.saberEnabled()) return;
        if (!(event.getSource().getEntity() instanceof Player player)) return;
        if (event.getSource().getDirectEntity() != player) return;
        Level level = player.level();
        if (level.isClientSide) return;

        ItemStack mainHand = player.getMainHandItem();
        if (!(mainHand.getItem() instanceof SecretSaberItem)) return;

        LivingEntity target = event.getEntity();
        SaberTier tier = SaberTier.of(mainHand);

        // Consume matching crit flag from CriticalHitEvent on the same tick.
        PendingCrit pending = PENDING_CRIT.remove(player.getUUID());
        boolean isCrit = pending != null
                && pending.targetId() == target.getId()
                && level.getGameTime() - pending.gameTime() <= 1L
                && pending.isCrit();

        // Crisp physical armor-bypass bonus cut (single vanilla playerAttack event, zero re-entrancy).
        float incoming = event.getAmount();
        float armor = target.getArmorValue();
        float toughness = (float) target.getAttributeValue(Attributes.ARMOR_TOUGHNESS);
        if (incoming > 0.0F && armor > 0.0F) {
            float afterArmor = CombatRules.getDamageAfterAbsorb(incoming, armor, toughness);
            float bonus = SaberTier.computeArmorBypassBonusPreArmor(
                    incoming, afterArmor, armor, tier.armorBypassFraction());
            if (bonus > 0.0F) {
                event.setAmount(incoming + bonus);
            }
        }

        if (event.getAmount() <= 0.0F) return;

        double hitY = target.getY() + target.getBbHeight() * 0.55D;
        float pitch = 0.94F + level.random.nextFloat() * 0.12F;
        if (isCrit) {
            level.playSound(null, target.getX(), hitY, target.getZ(),
                    ModSounds.SABER_CRIT.get(), SoundSource.PLAYERS, 0.95F, pitch);
        } else {
            level.playSound(null, target.getX(), hitY, target.getZ(),
                    tier == SaberTier.BLACK
                            ? ModSounds.SABER_HIT_ZX.get()
                            : ModSounds.SABER_HIT_Z.get(),
                    SoundSource.PLAYERS, 0.85F, pitch);
        }

        SaberHitVfxPacket packet = new SaberHitVfxPacket(
                target.getX(), hitY, target.getZ(),
                player.getYRot(), player.getXRot(),
                (byte) tier.ordinal(), isCrit);
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> target), packet);
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;
        if (!DualityConfig.saberEnabled()) return;

        UUID id = player.getUUID();
        int currentSlot = player.getInventory().selected;
        Integer previousSlot = LAST_SELECTED_SLOT.put(id, currentSlot);
        if (previousSlot == null || previousSlot == currentSlot) return;

        ItemStack held = player.getMainHandItem();
        if (!(held.getItem() instanceof SecretSaberItem)) return;

        long now = player.level().getGameTime();
        Long lastIgnite = LAST_IGNITE_TICK.get(id);
        if (lastIgnite != null && now - lastIgnite < IGNITE_COOLDOWN_TICKS) return;

        LAST_IGNITE_TICK.put(id, now);
        SaberTier tier = SaberTier.of(held);
        float pitch = tier == SaberTier.BLACK ? 0.90F : 1.02F;
        player.level().playSound(null, player.getX(), player.getY() + player.getBbHeight() * 0.6D,
                player.getZ(), ModSounds.SABER_IGNITE.get(), SoundSource.PLAYERS, 0.60F, pitch);
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Player player = event.getEntity();
        UUID id = player.getUUID();
        PENDING_CRIT.remove(id);
        LAST_SELECTED_SLOT.remove(id);
        LAST_IGNITE_TICK.remove(id);
        SecretSaberItem.clearSwingCooldown(player);
    }
}
