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
 * v3.0.0 Eclipse Blade martial arts authority contract ("Nhật Nguyệt Kiếm Pháp"):
 * server-authoritative parry/charge/dash dispatch, all-mob primary target eligibility
 * ({@code isDetonatableTarget}), no-relic independence, and clean fall-through in
 * {@code interactLivingEntity}.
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
        // Must NOT exclude passive/neutral mobs, golems, or villagers from primary combo eligibility
        assertFalse(fn.contains("WeaponTargeting.isHostile"));

        String eventsCode = code(EVENTS);
        assertTrue(eventsCode.contains("EclipseBladeItem.isDetonatableTarget(player, target)"),
                "EclipseBladeEvents.onAttack must gate primary melee combos on isDetonatableTarget");
    }

    @Test
    @DisplayName("interactLivingEntity passes through to use() so right-click cleanly starts parry / Vận Công / dash")
    void interactLivingEntityPassesThrough() throws IOException {
        String code = code(BLADE);
        String interact = body(code, "public InteractionResult interactLivingEntity(");
        assertEquals("return InteractionResult.PASS;", interact.trim(),
                "interactLivingEntity must always PASS so right-clicking a mob never eats the martial input");
        assertFalse(interact.contains("sidedSuccess"));
    }

    @Test
    @DisplayName("use() and releaseUsing() are strictly server-authoritative via ServerPlayer")
    void martialEntryPointsAreServerAuthoritative() throws IOException {
        String code = code(BLADE);
        String use = body(code, "public InteractionResultHolder<ItemStack> use(");
        assertTrue(use.contains("if (hand != InteractionHand.MAIN_HAND)"));
        assertTrue(use.contains("if (player.isShiftKeyDown())"));
        assertTrue(use.contains("if (!(player instanceof ServerPlayer sp))"));
        assertTrue(use.contains("performStanceSwapDash(sp, stack)"));
        assertTrue(use.contains("player.startUsingItem(hand)"));

        String release = body(code, "public void releaseUsing(");
        assertTrue(release.contains("if (level.isClientSide || !(entity instanceof ServerPlayer sp)) return;"));
        assertTrue(release.contains("EclipseMartialState.resolveReleaseTier("));
        assertTrue(release.contains("openSoftParry(sp, state, stack, now)"));
        assertTrue(release.contains("executeTier1Dash(sp, state, stack, now)"));
        assertTrue(release.contains("executeTier2Wave(sp, state, stack, now)"));
        assertTrue(release.contains("executeTier3Finisher(sp, state, stack, now, perfect, harmony)"));
        assertTrue(release.contains("EclipseMartialData.write(sp, state);"));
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
    @DisplayName("Core martial arts flow never requires The Call of God; relic is strictly optional bonus")
    void relicIsOptionalBonusOnly() throws IOException {
        String eventsCode = code(EVENTS);
        String onAttack = body(eventsCode, "public static void onAttack(");
        assertOrder(onAttack,
                "state.recordMeleeComboHit(now, hasRelic)",
                "state.consumeRiposte(now)",
                "if (hasRelic)");

        String onHurt = body(eventsCode, "public static void onPlayerHurt(");
        assertTrue(onHurt.contains("state.isParryActive(now)"));
        assertTrue(onHurt.contains("dragon.isSonicRoarImpactWindow()"));
        assertTrue(onHurt.contains("dragon.onSonicRoarBisected(player, counterDmg)"));
        assertTrue(onHurt.contains("dragon.interruptPendingFollowUp()"));
        assertTrue(onHurt.contains("EclipseMartialState.triggersAegisSave("));
    }

    // ===== Source helpers =====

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
