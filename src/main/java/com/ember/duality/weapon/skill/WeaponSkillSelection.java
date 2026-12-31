package com.ember.duality.weapon.skill;

import com.ember.duality.Duality;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks each player's currently selected Skill Wheel index per weapon stance key.
 * Cleaned up on logout and server stop so memory stays strictly bounded.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class WeaponSkillSelection {

    private static final Map<UUID, Map<String, Integer>> SERVER_MAP = new ConcurrentHashMap<>();
    private static final Map<String, Integer> CLIENT_MAP = new ConcurrentHashMap<>();

    private WeaponSkillSelection() {}

    public static int getServer(UUID playerId, String formKey, int maxSize) {
        if (playerId == null || formKey == null || maxSize <= 0) return 0;
        Map<String, Integer> m = SERVER_MAP.get(playerId);
        int idx = m == null ? 0 : m.getOrDefault(formKey, 0);
        return clampIndex(idx, maxSize);
    }

    public static void setServer(UUID playerId, String formKey, int index, int maxSize) {
        if (playerId == null || formKey == null || maxSize <= 0) return;
        SERVER_MAP.computeIfAbsent(playerId, k -> new ConcurrentHashMap<>())
                .put(formKey, clampIndex(index, maxSize));
    }

    public static int getClient(String formKey, int maxSize) {
        if (formKey == null || maxSize <= 0) return 0;
        return clampIndex(CLIENT_MAP.getOrDefault(formKey, 0), maxSize);
    }

    public static void setClient(String formKey, int index, int maxSize) {
        if (formKey == null || maxSize <= 0) return;
        CLIENT_MAP.put(formKey, clampIndex(index, maxSize));
    }

    public static void clearClient() {
        CLIENT_MAP.clear();
    }

    public static int clampIndex(int idx, int maxSize) {
        if (maxSize <= 0) return 0;
        return Math.max(0, Math.min(maxSize - 1, idx));
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        SERVER_MAP.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        SERVER_MAP.clear();
    }
}
