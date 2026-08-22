package com.ember.duality.item;

import com.ember.duality.Duality;
import com.ember.duality.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Godslayer Pride: recording trophies, and spending them.
 *
 * <p>Two handlers with nothing in common except the weapon. The death handler is the progression; the hurt
 * handler is what the progression buys.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class GodslayersPrideEvents {

    private GodslayersPrideEvents() {
    }

    /**
     * The Pride stack this player is holding, or empty.
     *
     * <p>Main hand takes precedence and the search stops there, so a player holding one in each hand gets one
     * bonus rather than two. Off hand counts at all because the bonus is universal by design: carrying it in the
     * off hand while using a bow is the intended way to apply it to something other than its own swing, and it
     * costs a shield slot to do so.
     */
    public static ItemStack held(Player player) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.getItem() instanceof GodslayersPrideItem) return stack;
        }
        return ItemStack.EMPTY;
    }

    // ------------------------------------------------------------------
    // Earning
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;
        if (!(victim.level() instanceof ServerLevel level)) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        if (player == victim) return;

        ItemStack pride = held(player);
        if (pride.isEmpty()) return;
        if (!GodslayersPrideItem.qualifies(victim)) return;

        String identity = GodslayersPrideItem.identityOf(victim);
        if (!GodslayersPrideItem.addTrophy(pride, identity)) {
            // Already recorded, or the set is full. Silent on purpose: a message every time a player re-kills a
            // boss they have already claimed would be noise on the most repeated action in the game.
            return;
        }

        announce(player, level, GodslayersPrideItem.trophies(pride));
    }

    private static void announce(ServerPlayer player, ServerLevel level, int trophies) {
        boolean complete = trophies >= GodslayersPrideItem.MAX_TROPHIES;

        player.displayClientMessage(Component.translatable(
                complete ? "item.duality.godslayers_pride.message.complete"
                         : "item.duality.godslayers_pride.message.trophy",
                trophies, GodslayersPrideItem.MAX_TROPHIES)
                .withStyle(complete ? ChatFormatting.GOLD : ChatFormatting.YELLOW), true);

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                ModSounds.GODSLAYER_ASCEND.get(), SoundSource.PLAYERS,
                complete ? 1.0f : 0.7f, complete ? 1.0f : 1.2f);

        int count = complete ? 40 : 16;
        for (int i = 0; i < count; i++) {
            double a = Math.PI * 2 * i / count;
            level.sendParticles(ParticleTypes.END_ROD,
                    player.getX() + Math.cos(a) * 1.1,
                    player.getY() + 0.4,
                    player.getZ() + Math.sin(a) * 1.1,
                    1, 0.0, 0.12, 0.0, 0.02);
        }
    }

    // ------------------------------------------------------------------
    // Spending
    // ------------------------------------------------------------------

    /**
     * The universal damage bonus.
     *
     * <p>{@code LivingHurtEvent} rather than an {@code ATTACK_DAMAGE} attribute modifier, and that choice is
     * what makes the bonus actually universal. An attribute would only ever touch melee swings; this fires for
     * every damage instance the player is responsible for -- swings, arrows, and the mod own procs -- which is
     * what "universal damage" has to mean to be worth a MYTHIC slot.
     *
     * <p>It is also the correct point in the pipeline. Forge fires this from the top of
     * {@code LivingEntity.actuallyHurt}, before armour and resistance are applied, so the bonus is added to the
     * raw damage and is then reduced by the target defences exactly as the base hit is. Adding it after
     * absorption -- {@code LivingDamageEvent} -- would have made it ignore armour, which is a different and much
     * stronger promise than the one on the tooltip.
     *
     * <p>No recursion is possible: the handler adjusts the amount of a damage event already in flight and never
     * calls {@code hurt} itself, so there is no path back into this method from within it.
     */
    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;
        if (!(event.getSource().getEntity() instanceof Player player)) return;

        // Never amplify damage a player is doing to themselves. Fall damage and the like do not reach here with
        // a player attacker, but self-inflicted splash and a few proc paths do, and turning the wielder own
        // weapon against them harder is nobody idea of a reward.
        if (victim == player) return;

        ItemStack pride = held(player);
        if (pride.isEmpty()) return;

        int trophies = GodslayersPrideItem.trophies(pride);
        if (trophies <= 0) return;

        float bonus = GodslayersPrideItem.bonusFor(event.getAmount(), trophies);
        if (bonus <= 0f) return;

        event.setAmount(event.getAmount() + bonus);
    }
}
