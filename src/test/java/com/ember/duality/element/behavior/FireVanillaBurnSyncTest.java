package com.ember.duality.element.behavior;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The vanilla-fire sync (owner rule, 2026-09-13 smoke): lava + fire element must never print two
 * fire damage streams on one health bar — "không dmg lava của vanilla + dmg từ fire element".
 *
 * <p><b>The rule as answered by the owner (option a, display retained).</b> While the target is under
 * a vanilla burn — lava, set-fire, the element's own opening ignite — the fire element deals NO
 * damage; the vanilla burn is the fire damage. The affliction still displays, and when the vanilla
 * burn expires while the affliction is live, the element's damage resumes for the remaining window.
 *
 * <p><b>Where the gate lives.</b> One place: {@link FireBehavior#onTick}, the element DoT seam every
 * fire application flows through — not per-reaction (the Burning reaction state is Duality-owned
 * magic that never sets vanilla fire, pinned separately in {@code BurningZombieRegressionTest}).
 *
 * <p><b>Headless seam.</b> {@code LivingEntity.hurt} cannot run in a plain unit test, so the gate is
 * pinned against the source {@link FireBehavior} compiles from — the same technique
 * {@code ElementIntensityScalingTest} uses. The one constant that must stay live
 * ({@link FireBehavior#FIRE_IGNITE_SECONDS}) is read directly: {@code FireBehavior}'s class init is
 * Minecraft-free, so referencing it bootstraps nothing.
 */
@DisplayName("Fire element ↔ vanilla fire sync (owner rule, 2026-09-13 smoke)")
class FireVanillaBurnSyncTest {

    private static final Path BEHAVIOR = Path.of(
            "src", "main", "java", "com", "ember", "duality", "element", "behavior");
    private static final Path STATE_MANAGER = Path.of(
            "src", "main", "java", "com", "ember", "duality", "element", "reaction",
            "ReactionStateManager.java");

    private static final Pattern ON_TICK_BODY = Pattern.compile(
            "TickResult onTick\\(ElementTickContext context\\) \\{(.*?)\n    \\}", Pattern.DOTALL);
    private static final Pattern ON_APPLIED_BODY = Pattern.compile(
            "void onApplied\\(LivingEntity entity, ElementAffliction affliction\\) \\{(.*?)\n    \\}",
            Pattern.DOTALL);

    private static String read(Path path) {
        try {
            return Files.readString(path, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new AssertionError("Could not read " + path, e);
        }
    }

    private static String body(String source, Pattern method, String owner) {
        Matcher m = method.matcher(source);
        assertTrue(m.find(), owner + " no longer has the method this pin reads - update the pin "
                + "when the signature changes");
        return m.group(1);
    }

    // ----------------------------------------------------------------------------------------------------
    // The gate itself: present, first, and silent (PASS, never EXPIRE).
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("the gate sits at the element DoT seam: vanilla burn active means no element damage")
    void theGateSitsAtTheDoTSeam() {
        String tick = body(read(BEHAVIOR.resolve("FireBehavior.java")), ON_TICK_BODY, "FireBehavior");

        assertTrue(tick.contains("entity.getRemainingFireTicks() > 0 || entity.isInLava()"),
                "the gate must test both vanilla burn streams the owner named: the burn timer and "
                        + "lava contact");
        // The gate must return PASS - silence - and it must do so before any damage is scheduled.
        int gate = tick.indexOf("getRemainingFireTicks()");
        int silence = tick.indexOf("return TickResult.PASS;", gate);
        int damage = tick.indexOf("damageSources().inFire()");
        assertNotEquals(-1, gate, "the gate is gone from the tick - the two-stream bug is back");
        assertNotEquals(-1, silence, "the gate must return PASS while suppressed");
        assertNotEquals(-1, damage, "the afterglow damage line is gone");
        assertTrue(gate < damage, "the gate must run before the damage line, or it gates nothing");
        assertTrue(silence < damage, "the gate's PASS must precede the damage line");
    }

    @Test
    @DisplayName("suppression is silence, not removal - the affliction persists and keeps displaying")
    void suppressionIsSilenceNotRemoval() {
        String src = read(BEHAVIOR.resolve("FireBehavior.java"));
        assertFalse(src.contains("TickResult.EXPIRE"),
                "the gate must never expire the affliction - the owner kept the display on purpose: "
                        + "the player sees they are afflicted even while the vanilla burn speaks");
        assertFalse(src.contains("ElementStorage"),
                "the gate must not reach into storage - display and reactions ride the affliction, "
                        + "and the gate only silences this behavior's own damage");
        assertFalse(src.contains("removeAffliction"),
                "the gate must not remove the affliction it is suppressing");
    }

    // ----------------------------------------------------------------------------------------------------
    // The gate is narrow: fire only. No other element's DoT is zeroed by a burn check.
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("the gate is narrow to Fire - no other behavior consults the vanilla burn")
    void theGateIsNarrowToFire() throws IOException {
        List<String> offenders = new ArrayList<>();
        try (var files = Files.list(BEHAVIOR)) {
            for (Path file : files.sorted().toList()) {
                String name = file.getFileName().toString();
                if (!name.endsWith("Behavior.java") || name.equals("FireBehavior.java")) continue;
                String src = read(file);
                if (src.contains("getRemainingFireTicks") || src.contains("isInLava")) {
                    offenders.add(name);
                }
            }
        }
        assertTrue(offenders.isEmpty(),
                "the sync rule is about the FIRE element's two streams - these behaviors zero their "
                        + "own damage off a vanilla burn check they have no business consulting: "
                        + offenders);
    }

    // ----------------------------------------------------------------------------------------------------
    // The rebalance: a short flat opening ignite so the afterglow window exists at every rung.
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("the opening ignite is two seconds, flat - the afterglow window must exist")
    void theOpeningIgniteIsShortAndFlat() {
        assertEquals(2, FireBehavior.FIRE_IGNITE_SECONDS,
                "the opening ignite is the rebalance's headline: the old five-second scaled ignite "
                        + "covered the whole 100-tick affliction, which under the sync rule would "
                        + "leave the element's own damage no window to exist in");
        String applied = body(read(BEHAVIOR.resolve("FireBehavior.java")), ON_APPLIED_BODY,
                "FireBehavior");
        assertTrue(applied.contains("setSecondsOnFire(FIRE_IGNITE_SECONDS)"),
                "the ignite must ride the constant, not a buried literal");
        assertFalse(applied.contains("scaleByIntensity"),
                "the ignite must stay flat: scaling it eats the afterglow window the charm ladder "
                        + "sells, so a Masterwork charm would buy almost nothing");
    }

    @Test
    @DisplayName("the afterglow keeps scaling with the ladder and stays fire-flavoured")
    void theAfterglowScalesAndStaysFire() {
        String tick = body(read(BEHAVIOR.resolve("FireBehavior.java")), ON_TICK_BODY, "FireBehavior");
        assertTrue(tick.contains("scaleByIntensity"),
                "the afterglow is the element's own damage - the charm ladder's intensity must keep "
                        + "reaching it (also pinned by ElementIntensityScalingTest)");
        assertTrue(tick.contains("damageSources().inFire()"),
                "the afterglow must stay inFire-tagged so the Hoarfrost counterplay - any IS_FIRE "
                        + "hurt thaws the curse - covers the element stream and the vanilla one alike");
        // And the counterplay seam itself must keep listening for the tag, not for one source.
        String stateManager = read(STATE_MANAGER);
        assertTrue(stateManager.contains("event.getSource().is(DamageTypeTags.IS_FIRE)"),
                "the Hoarfrost thaw must keep matching the IS_FIRE tag so both streams clear the "
                        + "curse: vanilla burn (onFire) and element afterglow (inFire) alike");
    }
}
