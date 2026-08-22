package com.ember.duality.item;

import com.ember.duality.Duality;
import com.ember.duality.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.ShieldBlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Void Ward: building the board through successful blocks while the fight lasts, and spending it when
 * something lands.
 *
 * <p>The ramp is on a tick handler rather than on {@code hurtEnemy} because the specification asks for a
 * stack per second <em>in combat</em>, not a stack per hit. Those are genuinely different mechanics: a stack
 * per hit would reward the wielder for attacking, and this is a defensive weapon whose whole point is that it
 * also works for a player who spent the fight running away.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class VoidforgedAegisEvents {

    private VoidforgedAegisEvents() {
    }

    /**
     * The Aegis this player is holding, or empty. Main hand wins and the search stops there, so a player
     * holding one in each hand gets one board rather than two.
     */
    public static ItemStack held(Player player) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.getItem() instanceof VoidforgedAegisItem) return stack;
        }
        return ItemStack.EMPTY;
    }

    /** Void Ward stacks {@code player} currently holds, after expiry. */
    public static int stacks(Player player) {
        return WeaponStacks.stacks(player, VoidforgedAegisItem.KEY_WARD, player.getUUID(),
                player.level().getGameTime());
    }

    // ------------------------------------------------------------------
    // Building
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;

        boolean holding = !held(player).isEmpty();
        boolean fighting = holding && CombatState.inCombat(player);

        if (!fighting) {
            // Reset on combat end, and on putting the weapon away. Both are the same instruction from the
            // player's point of view -- the board belongs to a fight being fought with this weapon -- and
            // clearing on either means a player cannot bank five stacks, swap to a bow and keep them.
            //
            // The stack window would lapse on its own shortly after this too. That redundancy is on purpose:
            // this is the mechanism, the window is the backstop, and a tick handler that stops running for
            // any reason should not be able to leave a permanent 30% damage reduction behind.
            if (stacks(player) > 0) {
                WeaponStacks.clear(player, VoidforgedAegisItem.KEY_WARD, player.getUUID());
            }
            return;
        }

    }

    /** A successful defensive interaction is the passive's stack trigger. */
    @SubscribeEvent
    public static void onShieldBlock(ShieldBlockEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!(event.getEntity().getUseItem().getItem() instanceof VoidforgedAegisItem)) return;

        int before = stacks(player);
        int after = WeaponStacks.add(player, VoidforgedAegisItem.KEY_WARD, player.getUUID(),
                player.level().getGameTime(), VoidforgedAegisItem.MAX_STACKS,
                VoidforgedAegisItem.STACK_DURATION);
        if (after >= VoidforgedAegisItem.MAX_STACKS && before < VoidforgedAegisItem.MAX_STACKS) {
            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                    ModSounds.VOIDFORGED_BULWARK.get(), SoundSource.PLAYERS, 0.7f, 1.0f);
        }
        spawnWardVfx(player.serverLevel(), player, after);
    }

    /** A ring that closes as the board fills, so the count is readable without opening a tooltip. */
    private static void spawnWardVfx(ServerLevel level, ServerPlayer player, int stacks) {
        for (int i = 0; i < stacks; i++) {
            double a = Math.PI * 2 * i / VoidforgedAegisItem.MAX_STACKS;
            level.sendParticles(ParticleTypes.REVERSE_PORTAL,
                    player.getX() + Math.cos(a) * 0.85,
                    player.getY() + 0.9,
                    player.getZ() + Math.sin(a) * 0.85,
                    1, 0.02, 0.05, 0.02, 0.0);
        }
    }

    // ------------------------------------------------------------------
    // Spending
    // ------------------------------------------------------------------

    /**
     * The reduction itself.
     *
     * <p>{@code LivingDamageEvent}, not {@code LivingHurtEvent}, and the reason is that this one is a promise
     * about a percentage. Forge fires {@code LivingDamageEvent} after armour and resistance have already been
     * taken off and before absorption hearts are consumed, so a 30% cut here is 30% of the damage that was
     * genuinely about to reach the wielder -- exactly what the tooltip says.
     *
     * <p>Applying it on {@code LivingHurtEvent} instead would have been quietly <em>stronger</em> than
     * advertised. The vanilla armour term is {@code clamp(armour - damage / f, ...)}, so it depends on the
     * size of the hit: shrinking the damage first makes armour pierce less and reduce more, and the two
     * effects would compound into more than 30% without either line saying so. This is also the event
     * {@code DualityArmorEvents} already uses for the same job, so the mod has one answer rather than two.
     *
     * <p>Priority is left at default. The Aegis reads the amount it is handed and multiplies it once, so it
     * composes correctly with any other handler regardless of ordering -- there is no ordering in which it
     * applies twice.
     */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onDamage(LivingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        // The void and /kill are meant to be unsurvivable, and no amount of ramp buys a way out of them.
        // DualityArmorEvents draws the same line for the same reason.
        if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;

        if (held(player).isEmpty()) return;

        int stacks = stacks(player);
        if (stacks <= 0) return;

        // The branch. Damage tagged bypasses_armor is what armour cannot help with, which is the honest
        // definition of the magic half; everything else is the physical half. One instance, one branch.
        boolean magic = event.getSource().is(DamageTypeTags.BYPASSES_ARMOR);

        float before = event.getAmount();
        float after = VoidforgedAegisItem.reduce(before, magic, stacks);
        if (after >= before) return;

        event.setAmount(after);
    }
}
