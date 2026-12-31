package com.ember.duality.item;

import com.ember.duality.eclipse.EclipseMartialState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * v3.0.0 Eclipse Blade stat-line &amp; balance benchmarks ("Nhật Nguyệt Kiếm Pháp").
 */
class EclipseBladeDamageBenchmarkTest {

    private static final Path MAIN = Path.of("src", "main", "java", "com", "ember", "duality");
    private static final Path BLADE_SRC = MAIN.resolve(Path.of("item", "EclipseBladeItem.java"));
    private static final Path EVENTS_SRC = MAIN.resolve(Path.of("item", "EclipseBladeEvents.java"));

    private static final double VANILLA_NETHERITE_HIT = 8.0;
    private static final double VANILLA_NETHERITE_DPS = 12.8;
    private static final double WEAKEST_VANILLA_BOSS_HEALTH = 200.0;

    private static String blade;
    private static String events;

    @BeforeAll
    static void readSources() throws IOException {
        blade = Files.readString(BLADE_SRC, StandardCharsets.UTF_8);
        events = Files.readString(EVENTS_SRC, StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("Stage I base stats declare 11.5 damage (5% crit) at 1.8 swings/s")
    void stage1BaseDeclarationMatchesPlan() {
        Matcher m = Pattern.compile("super\\(Tiers\\.NETHERITE,\\s*(-?[\\d.]+),\\s*(-?[\\d.]+)[fF]?\\s*,")
                .matcher(blade);
        assertTrue(m.find(), "EclipseBladeItem constructor SwordItem super() not found");
        assertEquals(5.0, Double.parseDouble(m.group(1)), 1e-9);
        assertEquals(-2.2, Double.parseDouble(m.group(2)), 1e-9);

        var s1 = EclipseMartialState.statsFor(1, false, false);
        assertEquals(11.5, s1.attackDamage(), 1e-9);
        assertEquals(1.8, s1.attackSpeed(), 1e-9);
        assertEquals(0.05f, s1.critChance(), 1e-6);
        double rawDps = s1.attackDamage() * s1.attackSpeed();
        assertEquals(20.7, rawDps, 1e-9);
        assertTrue(s1.attackDamage() > VANILLA_NETHERITE_HIT);
        assertTrue(rawDps > VANILLA_NETHERITE_DPS);
    }

    @Test
    @DisplayName("Stage I -> II -> III raw DPS strictly escalates and reaches 33.0 raw at Stage III Absolute")
    void stageProgressionEscalatesCleanly() {
        var s1 = EclipseMartialState.statsFor(1, false, false);
        var s2Solar = EclipseMartialState.statsFor(2, true, false);
        var s2Lunar = EclipseMartialState.statsFor(2, false, true);
        var s3 = EclipseMartialState.statsFor(3, true, true);

        double dps1 = s1.attackDamage() * s1.attackSpeed();
        double dps2Solar = s2Solar.attackDamage() * s2Solar.attackSpeed();
        double dps2Lunar = s2Lunar.attackDamage() * s2Lunar.attackSpeed();
        double dps3 = s3.attackDamage() * s3.attackSpeed();

        assertEquals(20.7, dps1, 1e-9);
        assertEquals(26.6, dps2Solar, 1e-9);
        assertEquals(27.3, dps2Lunar, 1e-9);
        assertEquals(33.0, dps3, 1e-9);
        assertTrue(dps1 < dps2Solar && dps2Solar < dps2Lunar && dps2Lunar < dps3);
    }

    @Test
    @DisplayName("Stage III Tier 3 Sword Qi hits hard (87.45 base + 30.6 echo) while staying boss-safe and direct-melee gated")
    void swordQiCeilingAndCorruptedEdgeGate() {
        float stage1Qi = EclipseMartialState.computeSwordQiBaseDamage(1, false, false, 3);
        float stage3Qi = EclipseMartialState.computeSwordQiBaseDamage(3, true, true, 3);
        assertEquals(60.95f, stage1Qi, 1e-4);
        assertEquals(87.45f, stage3Qi, 1e-4);

        // Even unbuffed Stage III Tier 3 Sword Qi requires >= 3 casts to kill the weakest vanilla boss (200 HP)
        assertTrue(Math.ceil(WEAKEST_VANILLA_BOSS_HEALTH / stage3Qi) >= 3);

        // Optional Corrupted Edge softened to -10% Holy / +50% Unholy and remains direct-melee only
        assertEquals(0.10f, constFloat(events, "HOLY_MAX_PENALTY"), 1e-6);
        assertEquals(0.50f, constFloat(events, "UNHOLY_MAX_BONUS"), 1e-6);
        assertTrue(events.contains("if (event.getSource().getDirectEntity() != player) return;"));
    }

    private static float constFloat(String source, String name) {
        Matcher m = Pattern.compile("\\b" + Pattern.quote(name) + "\\s*=\\s*(-?[\\d.]+)[fF]?").matcher(source);
        assertTrue(m.find(), "Missing constant " + name);
        return Float.parseFloat(m.group(1));
    }
}
