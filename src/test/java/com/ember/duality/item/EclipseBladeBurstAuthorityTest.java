package com.ember.duality.item;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * v3.1.0 Eclipse Blade 2-button Sword-Qi authority contract:
 * server-authoritative Hold-RMB charging & release spawning {@code EclipseSwordQiEntity},
 * zero Parry/Shift+RMB dash, all-mob LMB combo eligibility, and optional Relic bonus only.
 */
class EclipseBladeBurstAuthorityTest {

    private static final Path BLADE = Path.of("src", "main", "java", "com", "ember", "duality",
            "item", "EclipseBladeItem.java");
    private static final Path EVENTS = Path.of("src", "main", "java", "com", "ember", "duality",
            "item", "EclipseBladeEvents.java");

    @Test
    @DisplayName("isDetonatableTarget accepts all living non-player/non-allied/non-armor-stand mobs")
    void isDetonatableTargetCoversAllMobs() throws IOException {
        String code = code(BLADE);
        String fn = body(code, "public static boolean isDetonatableTarget(");

        assertTrue(fn.contains("if (target == null || !target.isAlive() || target.isSpectator()) return false;"));
        assertTrue(fn.contains("if (target instanceof Player) return false;"));
        assertTrue(fn.contains("if (target instanceof ArmorStand) return false;"));
        assertTrue(fn.contains("if (target.isAlliedTo(wielder) || wielder.isAlliedTo(target)) return false;"));
        assertTrue(fn.trim().endsWith("return true;"));
        assertFalse(fn.contains("WeaponTargeting.isHostile"));

        String eventsCode = code(EVENTS);
        assertTrue(eventsCode.contains("EclipseBladeItem.isDetonatableTarget(player, target)"));
    }

    @Test
    @DisplayName("interactLivingEntity passes through to use() so right-click always charges Sword Qi")
    void interactLivingEntityPassesThrough() throws IOException {
        String code = code(BLADE);
        String interact = body(code, "public InteractionResult interactLivingEntity(");
        assertEquals("return InteractionResult.PASS;", interact.trim());
    }

    @Test
    @DisplayName("use() and releaseUsing() are strictly server-authoritative 2-button Sword-Qi dispatch")
    void swordQiEntryPointsAreServerAuthoritative() throws IOException {
        String code = code(BLADE);
        String use = body(code, "public InteractionResultHolder<ItemStack> use(");
        assertTrue(use.contains("if (hand != InteractionHand.MAIN_HAND)"));
        assertFalse(use.contains("performStanceSwapDash"), "Shift+RMB dash removed in v3.1.0");
        assertFalse(use.contains("isShiftKeyDown"), "Only LMB + Hold RMB remain in v3.1.0");
        assertTrue(use.contains("EclipseMartialData.beginCharge("));
        assertTrue(use.contains("player.startUsingItem(hand)"));

        String release = body(code, "public void releaseUsing(");
        assertTrue(release.contains("if (level.isClientSide || !(entity instanceof ServerPlayer sp)) return;"));
        assertTrue(release.contains("EclipseMartialState.resolveChargeTier("));
        assertTrue(release.contains("EclipseMartialState.qiAfterHybridRelease("));
        assertTrue(release.contains("EclipseSwordQiEntity.spawn("));
        assertFalse(release.contains("openSoftParry"), "Parry removed in v3.1.0");
    }

    @Test
    @DisplayName("Repair uses ECLIPSE_WHETSTONE and Stage III Absolute is unbreakable")
    void repairAndUnbreakableContract() throws IOException {
        String code = code(BLADE);
        assertTrue(body(code, "public boolean isValidRepairItem(")
                .contains("ModItems.ECLIPSE_WHETSTONE.get()"));
        assertTrue(body(code, "public boolean isDamageable(")
                .contains("!statsOf(stack).unbreakable()"));
        assertTrue(body(code, "public void setDamage(")
                .contains("if (statsOf(stack).unbreakable()) return;"));
    }

    @Test
    @DisplayName("Core Sword-Qi flow never requires The Call of God; relic is strictly optional bonus")
    void relicIsOptionalBonusOnly() throws IOException {
        String eventsCode = code(EVENTS);
        String onAttack = body(eventsCode, "public static void onAttack(");
        assertOrder(onAttack,
                "state.recordMeleeComboHit(now, hasRelic)",
                "if (hasRelic)");
        assertFalse(onAttack.contains("consumeRiposte"), "Riposte removed in v3.1.0");

        String onHurt = body(eventsCode, "public static void onPlayerHurt(");
        assertFalse(onHurt.contains("isParryActive"), "Parry removed in v3.1.0");
        assertTrue(onHurt.contains("EclipseMartialState.triggersAegisSave("));
    }

    private static String code(Path file) throws IOException {
        String source = Files.readString(file).replace("\r\n", "\n");
        char[] out = source.toCharArray();
        int i = 0;
        while (i < out.length) {
            char c = out[i];
            if (c == '/' && i + 1 < out.length && out[i + 1] == '/') {
                while (i < out.length && out[i] != '\n') out[i++] = ' ';
            } else if (c == '/' && i + 1 < out.length && out[i + 1] == '*') {
                int end = source.indexOf("*/", i + 2);
                int stop = end < 0 ? out.length : end + 2;
                while (i < stop) {
                    if (out[i] != '\n') out[i] = ' ';
                    i++;
                }
            } else if (c == '"' || c == '\'') {
                int j = i + 1;
                while (j < out.length && source.charAt(j) != c) {
                    j += source.charAt(j) == '\\' ? 2 : 1;
                }
                for (int k = i + 1; k < Math.min(j, out.length); k++) out[k] = ' ';
                i = Math.min(j + 1, out.length);
            } else {
                i++;
            }
        }
        return new String(out);
    }

    private static String body(String code, String signature) {
        int start = code.indexOf(signature);
        assertTrue(start >= 0, "Missing signature: " + signature);
        int open = code.indexOf('{', start);
        assertTrue(open > 0, "No body after " + signature);
        int depth = 0;
        for (int i = open; i < code.length(); i++) {
            if (code.charAt(i) == '{') depth++;
            if (code.charAt(i) == '}' && --depth == 0) {
                return code.substring(open + 1, i);
            }
        }
        throw new IllegalStateException("Unbalanced body for " + signature);
    }

    private static void assertOrder(String body, String... fragments) {
        int previous = -1;
        for (String fragment : fragments) {
            int at = body.indexOf(fragment, previous + 1);
            assertTrue(at > previous, "Expected '" + fragment + "' after previous step");
            previous = at;
        }
    }
}
