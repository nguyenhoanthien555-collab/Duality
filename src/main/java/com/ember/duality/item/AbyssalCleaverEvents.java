package com.ember.duality.item;

import com.ember.duality.Duality;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/**
 * Owns the lifecycle of Abyssal Cleaver armour shred: putting the modifier on, keeping it honest, taking it off.
 *
 * <p>The weapon can add a stack but nothing on the weapon can ever remove one -- stacks lapse on a timer, and a
 * player who walks away from a half-carved mob is not going to swing again to clean up after themselves. Without
 * something watching, a mob carved once would carry reduced armour for the rest of its life. That is what this
 * class is for, and it is the only reason it exists.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class AbyssalCleaverEvents {

    /**
     * How often a carved entity is re-checked, in ticks.
     *
     * <p>Ten. Armour coming back up to half a second late is imperceptible, and the alternative -- reconciling
     * every entity every tick -- is a cost paid by every mob in every loaded chunk forever, to fix a number
     * nobody can see change.
     */
    private static final int INTERVAL = 10;

    private static final UUID SHRED_ID = UUID.fromString("c47b19e0-58a3-42d6-9e15-7f3ad2b60c84");
    private static final String SHRED_NAME = "Abyssal Cleaver carve";

    private AbyssalCleaverEvents() {
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) return;
        if (entity.tickCount % INTERVAL != 0) return;

        // Two gates rather than one. Checking only for the carve tag would leak the modifier forever on any
        // entity whose last stack has already lapsed -- WeaponStacks removes the tag entirely once the final
        // owner entry expires, so by the time the shred needs removing the tag that would have told us to
        // remove it is gone. Checking the modifier too is what closes that.
        boolean tagged = entity.getPersistentData().contains(AbyssalCleaverItem.KEY_CARVE);
        AttributeInstance armor = entity.getAttribute(Attributes.ARMOR);
        if (armor == null) return;
        if (!tagged && armor.getModifier(SHRED_ID) == null) return;

        reconcileShred(entity);
    }

    /**
     * Bring the shred modifier in line with the stacks actually on {@code target}.
     *
     * <p>The reduction is the <em>largest</em> single owner board, not the sum of every owner. Summing would
     * mean five players each landing one hit strip 30% between them, and a full party stripping 150% -- which
     * with {@code MULTIPLY_TOTAL} would drive armour negative and start <em>adding</em> damage. Taking the
     * maximum means each wielder earns their own shred honestly and the ceiling is the ceiling regardless of
     * how many people are swinging.
     *
     * <p>{@code MULTIPLY_TOTAL}, not the {@code MULTIPLY_BASE} that {@code DarknessBehavior} uses for its own
     * shred. Mob armour arrives overwhelmingly as {@code ADDITION} modifiers from equipment and from this mod
     * scaling systems, on top of an attribute base that is 0 for most mob types. Multiplying that base takes a
     * percentage of nothing for precisely the armoured targets a shred is aimed at.
     */
    static void reconcileShred(LivingEntity target) {
        AttributeInstance armor = target.getAttribute(Attributes.ARMOR);
        if (armor == null) return;

        long now = target.level().getGameTime();
        int best = 0;
        for (UUID owner : WeaponStacks.owners(target, AbyssalCleaverItem.KEY_CARVE, now)) {
            best = Math.max(best, WeaponStacks.stacks(target, AbyssalCleaverItem.KEY_CARVE, owner, now));
        }

        double desired = -AbyssalCleaverItem.armorReduction(best);
        AttributeModifier existing = armor.getModifier(SHRED_ID);

        if (best <= 0) {
            if (existing != null) armor.removeModifier(SHRED_ID);
            return;
        }
        if (existing != null && Double.compare(existing.getAmount(), desired) == 0) {
            return;
        }
        if (existing != null) armor.removeModifier(SHRED_ID);

        armor.addTransientModifier(
                new AttributeModifier(SHRED_ID, SHRED_NAME, desired, AttributeModifier.Operation.MULTIPLY_TOTAL));
    }
}
