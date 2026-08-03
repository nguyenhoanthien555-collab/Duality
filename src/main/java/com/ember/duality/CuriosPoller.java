package com.ember.duality;

import com.ember.duality.Duality;
import com.ember.duality.alignment.AlignmentManager;
import com.ember.duality.artifact.effect.ArtifactEffectManager;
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
 * and distributes results to AlignmentManager, ArtifactEffectManager,
 * and ResonanceManager. Cuts Curios API calls from 3 to 1 per cycle.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class CuriosPoller {

    private static final int POLL_INTERVAL = 40;

    private CuriosPoller() {}

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;
        if (player.tickCount % POLL_INTERVAL != 0) return;

        Set<ResourceLocation> equipped = scanAll(player);

        // Feed to registered consumers (allows empty set to clear un-equipped items)
        try { AlignmentManager.onCuriosPoll(player, equipped); } catch (Exception ignored) {}
        try { ArtifactEffectManager.onCuriosPoll(player, equipped); } catch (Exception ignored) {}
        try { ResonanceManager.onCuriosPoll(player, equipped); } catch (Exception ignored) {}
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
