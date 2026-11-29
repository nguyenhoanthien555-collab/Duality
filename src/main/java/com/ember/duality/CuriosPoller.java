package com.ember.duality;

import com.ember.duality.alignment.AlignmentManager;
import com.ember.duality.equipment.EquipmentEffectEngine;
import com.ember.duality.resonance.ResonanceManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import top.theillusivec4.curios.api.CuriosApi;

import java.util.*;

/**
 * Unified Curios poller — scans all equipment slots once per 40 ticks
 * and distributes results to AlignmentManager, EquipmentEffectEngine,
 * and ResonanceManager. Cuts Curios API calls from 3 to 1 per cycle.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class CuriosPoller {

    private static final int POLL_INTERVAL = 40;

    /** Consumers whose failure has already been reported, so a recurring fault logs once. */
    private static final Set<String> REPORTED_FAILURES = new HashSet<>();

    private CuriosPoller() {}

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;
        if (player.tickCount % POLL_INTERVAL != 0) return;

        refresh(player);
    }

    /**
     * Scans every Curios slot once and feeds all three consumers.
     *
     * <p>Extracted from the tick handler so an equip or unequip can drive the same sequence
     * immediately. It used to be the tick handler's body, and {@code AlignmentManager}'s immediate
     * refresh called only the alignment consumer — so a change that made an item inactive left its
     * attribute modifiers and resonance bonuses live for up to a full poll interval.
     */
    public static void refresh(ServerPlayer player) {
        Set<ResourceLocation> equipped = scanAll(player);

        // Feed to registered consumers (allows empty set to clear un-equipped items).
        // One consumer failing must not starve the others, but it must not vanish either.
        feed("alignment", () -> AlignmentManager.onCuriosPoll(player, equipped));

        // Equipped is not the same as active: an item whose affinity opposes the wearer's dominance
        // stays in its slot and does nothing. Both consumers below already strip everything an id
        // owns the moment it leaves their input set and restore it when it returns, so handing them
        // the active subset is the entire gate — neither needed a change of its own.
        Set<ResourceLocation> active = AlignmentManager.activeEquipment(player.getUUID(), equipped);
        feed("equipment", () -> EquipmentEffectEngine.onEquipmentPoll(player, active));
        feed("resonance", () -> ResonanceManager.onCuriosPoll(player, active));
    }

    private static void feed(String consumer, Runnable action) {
        try {
            action.run();
        } catch (Exception e) {
            if (REPORTED_FAILURES.add(consumer)) {
                Duality.LOGGER.error("Curios poll consumer '{}' failed; further failures suppressed",
                        consumer, e);
            }
        }
    }

    /** Scan ALL Curios slots once. Returns set of equipped item ResourceLocations. */
    public static Set<ResourceLocation> scanAll(ServerPlayer player) {
        Set<ResourceLocation> items = new HashSet<>();
        CuriosApi.getCuriosInventory(player).ifPresent(inv -> {
            inv.getCurios().values().forEach(handler -> {
                for (int i = 0; i < handler.getSlots(); i++) {
                    var stack = handler.getStacks().getStackInSlot(i);
                    if (!stack.isEmpty()) {
                        ResourceLocation id = net.minecraftforge.registries.ForgeRegistries.ITEMS
                                .getKey(stack.getItem());
                        if (id != null) items.add(id);
                    }
                }
            });
        });
        return items;
    }
}
