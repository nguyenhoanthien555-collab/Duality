package com.ember.duality.util;

import com.ember.duality.Duality;
import com.ember.duality.boss.BossRegistry;
import com.ember.duality.combatfeel.CombatFeelRegistry;
import com.ember.duality.content.ContentManager;
import com.ember.duality.content.ContentRegistry;
import com.ember.duality.loot.LootRegistry;
import com.ember.duality.sound.SoundRegistry;
import com.ember.duality.ui.UIRegistry;
import com.ember.duality.vfx.VFXRegistry;

/**
 * System diagnostics for release readiness verification.
 *
 * Run at startup to validate registry state, memory usage,
 * and configuration. Logs a structured report at INFO level.
 * Zero overhead when not called.
 */
public final class SystemDiagnostics {

    private SystemDiagnostics() {}

    /** Run full diagnostics. Logs results to Duality.LOGGER. */
    public static void run() {
        Duality.LOGGER.info("═══════════════════════════════════════════════");
        Duality.LOGGER.info("  DUALITY SYSTEM DIAGNOSTICS");
        Duality.LOGGER.info("═══════════════════════════════════════════════");

        registryStatus();
        contentStatus();
        memoryStatus();
        configStatus();

        Duality.LOGGER.info("═══════════════════════════════════════════════");
    }

    private static void registryStatus() {
        int boss = BossRegistry.size();
        int loot = LootRegistry.size();
        int sound = SoundRegistry.size();
        int vfx = VFXRegistry.size();
        int feel = CombatFeelRegistry.size();
        int ui = UIRegistry.size();
        int total = boss + loot + sound + vfx + feel + ui;

        Duality.LOGGER.info("  [Registry] Boss={} Loot={} Sound={} VFX={} Feel={} UI={} Total={}",
                boss, loot, sound, vfx, feel, ui, total);
    }

    private static void contentStatus() {
        Duality.LOGGER.info("  [Content] State={} Version={} LoadTime={}ms Sources={} Errors={}",
                ContentManager.getState(),
                ContentManager.getActiveVersion(),
                ContentManager.getLastLoadTimeMs(),
                ContentRegistry.getAllSources().size(),
                ContentRegistry.getErrorCount());
    }

    private static void memoryStatus() {
        Runtime rt = Runtime.getRuntime();
        long used = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);
        long max = rt.maxMemory() / (1024 * 1024);
        Duality.LOGGER.info("  [Memory] Used={}MB Max={}MB Threads={}",
                used, max, Thread.activeCount());
    }

    private static void configStatus() {
        Duality.LOGGER.info("  [Config] DebugProfiling={} SyncValidation={} DevMode={}",
                com.ember.duality.registry.DualityConfig.debugProfilingEnabled.get(),
                com.ember.duality.registry.DualityConfig.syncValidationEnabled.get(),
                com.ember.duality.registry.DualityConfig.devModeEnabled.get());
    }
}
