package com.ember.duality.item;

import com.ember.duality.Duality;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/**
 * Keeps Astral Fang's two attribute bonuses in step with the wielder's Light loadout.
 *
 * <p>A tick handler rather than an equipment-change listener, because the thing being tracked is not one event.
 * The stack count moves when a Curios slot changes, when the alignment system's suppression pass re-decides
 * what is active, when the Fang is drawn or sheathed, and when the player dies and respawns. Reconciling against
 * the current truth every quarter second covers all of those without needing a subscription to each, and the
 * reconcile writes nothing when nothing differs, which is the common case.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class AstralFangEvents {

    /**
     * How often the loadout is re-read, in ticks.
     *
     * <p>Five, so a player who swaps a charm sees the number move in a quarter second. The alignment system
     * itself only refreshes its active set on a Curios poll, so checking faster than that would read the same
     * answer repeatedly at more cost.
     */
    private static final int INTERVAL = 5;

    private static final UUID SPEED_ID = UUID.fromString("6f1a2c7e-9d43-4b18-8f52-a1c0d3e47b91");
    private static final UUID DAMAGE_ID = UUID.fromString("0b3d84f6-27ac-41e9-9c6b-5e82f70da4c3");

    private AstralFangEvents() {
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;
        if (player.tickCount % INTERVAL != 0) return;

        // Not held means not bonused, and it has to be checked every pass rather than only on a swap. A player
        // who sheathes the Fang and keeps the modifiers would carry +25% attack speed onto every other weapon
        // they own, which is a far larger bug than the one this whole class exists to prevent.
        if (!AstralFangItem.isWielding(player)) {
            reconcile(player, Attributes.ATTACK_SPEED, SPEED_ID, "Astral Fang speed", null);
            reconcile(player, Attributes.ATTACK_DAMAGE, DAMAGE_ID, "Astral Fang damage", null);
            return;
        }

        int stacks = AstralFangItem.stacks(player);
        if (stacks <= 0) {
            reconcile(player, Attributes.ATTACK_SPEED, SPEED_ID, "Astral Fang speed", null);
            reconcile(player, Attributes.ATTACK_DAMAGE, DAMAGE_ID, "Astral Fang damage", null);
            return;
        }

        reconcile(player, Attributes.ATTACK_SPEED, SPEED_ID, "Astral Fang speed",
                (double) (AstralFangItem.SPEED_PER_STACK * stacks));
        reconcile(player, Attributes.ATTACK_DAMAGE, DAMAGE_ID, "Astral Fang damage",
                (double) (AstralFangItem.PHYSICAL_PER_STACK * stacks));
    }

    /**
     * Bring one modifier to the desired amount, writing only when it actually differs.
     *
     * <p>{@code MULTIPLY_TOTAL}, and this is the part that had to be got right rather than copied.
     * {@code BalanceManager} reconciles its own modifiers with {@code MULTIPLY_BASE}, which multiplies the
     * attribute's <em>base</em> value and not its current total — and for these two attributes the base is not
     * where the weapon's numbers live. A player's attack speed base is 4.0 and the held sword contributes its
     * -2.4 as an addition on top, so a +25% {@code MULTIPLY_BASE} would add 0.25 x 4.0 = +1.0 to a total of
     * 1.6 and hand the wielder 2.6 swings a second: a 62% increase advertised as 25%. Attack damage fails the
     * other way, where a base of 1.0 would make +17.5% worth 0.175 damage against a total of 6.0, or under 3%.
     * {@code MULTIPLY_TOTAL} scales the finished total, so +25% and +17.5% are the +25% and +17.5% the tooltip
     * promises.
     *
     * @param amount the fraction the modifier should hold, or null if it should not be present at all
     */
    private static void reconcile(ServerPlayer player, Attribute attribute, UUID id, String name, Double amount) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;

        AttributeModifier existing = instance.getModifier(id);

        if (amount == null) {
            if (existing != null) instance.removeModifier(id);
            return;
        }
        if (existing != null && Double.compare(existing.getAmount(), amount) == 0) {
            return;
        }
        if (existing != null) instance.removeModifier(id);

        instance.addTransientModifier(
                new AttributeModifier(id, name, amount, AttributeModifier.Operation.MULTIPLY_TOTAL));
    }
}
