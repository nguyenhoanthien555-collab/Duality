package com.ember.duality.alignment;

import com.ember.duality.Duality;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import top.theillusivec4.curios.api.event.CurioChangeEvent;

import java.util.UUID;

/**
 * Tells a player, at the moment they equip something, that it will not work for them.
 *
 * <p>The rule itself lives in {@link AlignmentManager#checkEquip} and is not restated here. This class is
 * only the equip-time notification: it reacts to a Curios change, asks the one gate, and relays the answer.
 *
 * <p>It used to carry a second, competing requirement system — a 13-entry static map of
 * {@code AlignmentRequirement} objects reached through {@code check(itemId, data)}, which nothing called.
 * That map encoded a third policy ("BALANCED players can equip anything — they walk both paths") which
 * contradicted both the stance rule and the rarity ladder, and it named thirteen items with per-item score
 * minimums that no longer exist anywhere else. It has been deleted along with the {@code AlignmentRequirement}
 * class, its {@code register} entry point, and the two arrays of hand-written rejection strings that the
 * localised {@link EquipRejection#message()} replaced. One source of truth.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class AlignmentValidator {

    private AlignmentValidator() {}

    @SubscribeEvent
    public static void onCurioChange(CurioChangeEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        ItemStack stack = event.getTo();
        if (stack.isEmpty()) {
            // Unequip only — refresh immediately
            AlignmentManager.refreshImmediate(player);
            return;
        }

        var itemKey = net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (itemKey == null) return;
        com.ember.duality.equipment.EquipmentProfile profile = com.ember.duality.equipment.EquipmentProfileLookup.find(itemKey);
        if (profile == null) {
            AlignmentManager.refreshImmediate(player);
            return;
        }

        UUID pid = player.getUUID();
        EquipRejection rejection = AlignmentManager.checkEquip(pid, profile);
        if (rejection != null) {
            notifyIncompatible(player, rejection.message());
        }
        AlignmentManager.refreshImmediate(player);
    }

    /**
     * Tells the player the item they just equipped will not work for them.
     *
     * <p>Deliberately does not touch the stack. This used to pull the item out of its Curios slot and
     * push it into the inventory — or drop it on the floor when the inventory was full — which meant a
     * player could lose an artifact by walking their alignment in the wrong direction. The item now
     * stays exactly where they put it and is simply inactive: the alignment poll leaves it out of the
     * set it hands the effect engine and the resonance manager, so it carries no attributes, triggers
     * or bonuses until their dominance is compatible again, at which point it resumes on its own.
     *
     * <p>Takes a {@link Component} rather than a {@code String}, so the figures behind the refusal —
     * requirement, current total, shortfall — survive into the message the player reads. The old signature
     * forced {@code getString()} at the call site, which resolved the translation on the server against
     * whatever language the server happened to have, and discarded the styling.
     */
    private static void notifyIncompatible(ServerPlayer player, Component message) {
        player.displayClientMessage(message, true);
        player.level().playSound(null, player.blockPosition(),
                SoundEvents.SOUL_ESCAPE, SoundSource.PLAYERS, 0.4f, 0.6f);
        player.level().playSound(null, player.blockPosition(),
                SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.PLAYERS, 0.3f, 0.3f);
    }
}
