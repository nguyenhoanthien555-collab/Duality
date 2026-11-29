package com.ember.duality.item;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The two Balance-line parry passives (A3): the Everguard banks Brace on a parry, the Voidforged Aegis banks
 * Void Ward at double rate, and nothing else in the set reacts to a parry at all.
 *
 * <p>The grant arithmetic is exercised through {@link WeaponStacks} against a bare {@link CompoundTag} — the
 * same headless seam the other Legendary tests use — with the tuned numbers from {@link LegendaryRules}, the
 * single place they are written down. The weapon classes themselves extend {@code SwordItem} and cannot be
 * class-initialised in a plain JUnit run, so their side of the contract (the gate each passive holds, the
 * event each listens on, the alias each constant carries, the tooltip line each shows) is pinned on source
 * text, the way this repo pins every other Minecraft-touching rule.
 *
 * <p>The window itself is not tested here and must never be: {@code PerfectParryHandler} owns the decision,
 * these two weapons own only their reaction to the verdict, and the subscriber-set test below is what keeps
 * that division from quietly eroding into a second window detector.
 */
class BalanceWeaponParryPassiveTest {

    private static final String MAIN = "src/main/java";
    private static final String EVERGUARD_EVENTS = MAIN + "/com/ember/duality/item/EverguardEvents.java";
    private static final String AEGIS_EVENTS = MAIN + "/com/ember/duality/item/VoidforgedAegisEvents.java";
    private static final String EVERGUARD_ITEM = MAIN + "/com/ember/duality/item/EverguardItem.java";
    private static final String AEGIS_ITEM = MAIN + "/com/ember/duality/item/VoidforgedAegisItem.java";
    private static final String HANDLER = MAIN + "/com/ember/duality/combatfeel/PerfectParryHandler.java";
    private static final String CONFIG = MAIN + "/com/ember/duality/registry/DualityConfig.java";
    private static final String LANG = "src/main/resources/assets/duality/lang/en_us.json";
    /**
     * D7's third listener: the Arbiter's Balance Inversion ends early on a perfect parry. The
     * engine reacts to the verdict (it never re-detects the window); it is the one non-weapon
     * gameplay subscriber the roster allows.
     */
    private static final String ARBITER_ENGINE = MAIN + "/com/ember/duality/boss/ArbiterAttackEngine.java";

    private static final String KEY_BRACE = "duality_everguard_brace";
    private static final String KEY_WARD = "duality_void_ward";
    private static final UUID WIELDER = UUID.fromString("00000000-0000-0000-0000-0000000000a3");

    // ===== EVERGUARD: BRACE ON PARRY =====

    @Test
    @DisplayName("A parry banks PARRY_STACKS Brace through the store, and that is worth more than a hit eaten")
    void parryGrantsBraceThroughTheStore() {
        CompoundTag player = new CompoundTag();
        long now = 1000L;
        int stacks = 0;
        for (int i = 0; i < LegendaryRules.Everguard.PARRY_STACKS; i++) {
            stacks = WeaponStacks.addIn(player, KEY_BRACE, WIELDER, now,
                    LegendaryRules.Everguard.MAX_STACKS, LegendaryRules.Everguard.STACK_DURATION);
        }
        assertEquals(LegendaryRules.Everguard.PARRY_STACKS, stacks);
        assertTrue(LegendaryRules.Everguard.PARRY_STACKS > 1,
                "a read is the weapon's best moment; worth less than a hit merely eaten would invert the passive");
    }

    @Test
    @DisplayName("The parry grant respects the board's ceiling from every starting board")
    void parryBraceRespectsTheCap() {
        int max = LegendaryRules.Everguard.MAX_STACKS;
        for (int start = 0; start <= max; start++) {
            CompoundTag player = new CompoundTag();
            long now = 500L;
            for (int i = 0; i < start; i++) {
                WeaponStacks.addIn(player, KEY_BRACE, WIELDER, now, max, LegendaryRules.Everguard.STACK_DURATION);
            }
            int after = start;
            for (int i = 0; i < LegendaryRules.Everguard.PARRY_STACKS; i++) {
                after = WeaponStacks.addIn(player, KEY_BRACE, WIELDER, now, max,
                        LegendaryRules.Everguard.STACK_DURATION);
            }
            assertEquals(Math.min(max, start + LegendaryRules.Everguard.PARRY_STACKS), after,
                    "board at " + start + " banked past its ceiling on a parry");
        }
    }

    @Test
    @DisplayName("The parry grant refreshes the board's window, so a parry pauses the fade")
    void parryBraceRefreshesTheWindow() {
        // A board earned at tick 0 with the default 240-tick window would lapse at 240. A parry at tick 200
        // banks stacks through the same add(), and add() restamps the expiry to 440 -- so the board survives
        // its original expiry, which is the decay pause: a parry is a hit read, and reading one keeps the
        // brace alive.
        CompoundTag player = new CompoundTag();
        WeaponStacks.addIn(player, KEY_BRACE, WIELDER, 0L,
                LegendaryRules.Everguard.MAX_STACKS, LegendaryRules.Everguard.STACK_DURATION);
        for (int i = 0; i < LegendaryRules.Everguard.PARRY_STACKS; i++) {
            WeaponStacks.addIn(player, KEY_BRACE, WIELDER, 200L,
                    LegendaryRules.Everguard.MAX_STACKS, LegendaryRules.Everguard.STACK_DURATION);
        }
        int expected = 1 + LegendaryRules.Everguard.PARRY_STACKS;
        assertEquals(expected, WeaponStacks.stacksIn(player, KEY_BRACE, WIELDER, 240L),
                "the original stamp lapsed here; only the parry's restamp can be keeping the board alive");
        assertEquals(expected, WeaponStacks.stacksIn(player, KEY_BRACE, WIELDER, 439L),
                "the board is alive a tick before the restamped expiry");
        assertEquals(0, WeaponStacks.stacksIn(player, KEY_BRACE, WIELDER, 440L),
                "the board lapses at the restamped expiry, not before and not never");
    }

    // ===== VOIDFORGED AEGIS: WARD AT DOUBLE RATE =====

    @Test
    @DisplayName("A parry banks twice what a block banks: the block's grant plus the parry bonus")
    void parryBanksDoubleTheBlockRate() {
        int blockGrant = 1;   // onShieldBlock performs exactly one add per block
        int parryTotal = 1 + LegendaryRules.Aegis.PARRY_BONUS_STACKS;

        CompoundTag blocker = new CompoundTag();
        WeaponStacks.addIn(blocker, KEY_WARD, WIELDER, 0L,
                LegendaryRules.Aegis.MAX_STACKS, LegendaryRules.Aegis.STACK_DURATION);
        assertEquals(blockGrant, WeaponStacks.stacksIn(blocker, KEY_WARD, WIELDER, 0L));

        CompoundTag parrier = new CompoundTag();
        for (int i = 0; i < parryTotal; i++) {
            WeaponStacks.addIn(parrier, KEY_WARD, WIELDER, 0L,
                    LegendaryRules.Aegis.MAX_STACKS, LegendaryRules.Aegis.STACK_DURATION);
        }
        assertEquals(2 * blockGrant, WeaponStacks.stacksIn(parrier, KEY_WARD, WIELDER, 0L),
                "a parry is a block plus the bonus, and must land at exactly twice the block's rate");
    }

    @Test
    @DisplayName("The doubled parry grant respects the ward's ceiling from every starting board")
    void parryWardRespectsTheCap() {
        int max = LegendaryRules.Aegis.MAX_STACKS;
        int parryTotal = 1 + LegendaryRules.Aegis.PARRY_BONUS_STACKS;
        for (int start = 0; start <= max; start++) {
            CompoundTag player = new CompoundTag();
            for (int i = 0; i < start; i++) {
                WeaponStacks.addIn(player, KEY_WARD, WIELDER, 0L, max, LegendaryRules.Aegis.STACK_DURATION);
            }
            int after = start;
            for (int i = 0; i < parryTotal; i++) {
                after = WeaponStacks.addIn(player, KEY_WARD, WIELDER, 0L, max, LegendaryRules.Aegis.STACK_DURATION);
            }
            assertEquals(Math.min(max, start + parryTotal), after,
                    "ward at " + start + " banked past its ceiling on a parry");
        }
    }

    // ===== THE CONTRACTS =====

    @Test
    @DisplayName("The parry event's gameplay subscribers are the two Balance weapons plus D7's Arbiter")
    void exactlyTwoParrySubscribers() throws IOException {
        // No other weapon, artifact or relic may react to a parry. The event type and its poster are
        // framework; everyone else is a gameplay subscriber, and this is where that set is pinned —
        // the two Balance weapons' passives, and the Arbiter's inversion-ender (D7: a parry ends the
        // Balance Inversion early; the engine reacts to the verdict, it never detects the window).
        List<String> expected = new ArrayList<>(List.of(path(AEGIS_EVENTS), path(EVERGUARD_EVENTS), path(ARBITER_ENGINE)));
        List<String> subscribers = new ArrayList<>();
        for (String file : javaFilesUnder(MAIN)) {
            String source = code(file);
            if (source.contains("PerfectParryTriggered") && source.contains("@SubscribeEvent")) {
                subscribers.add(file);
            }
        }
        // Files.walk order is filesystem-dependent; both sides are sorted so the comparison is order-blind.
        expected.sort(String::compareTo);
        subscribers.sort(String::compareTo);
        assertEquals(expected, subscribers,
                "the parry event's gameplay subscribers must be exactly the two Balance weapons "
                        + "and the Arbiter's D7 listener");
    }

    @Test
    @DisplayName("Everguard gates on the weapon being held and grants through its own store")
    void everguardGateAndGrant() throws IOException {
        String events = code(EVERGUARD_EVENTS);
        assertTrue(events.contains("CombatFeelEvents.PerfectParryTriggered event"),
                "the passive must listen to the parry event, not to the block");
        assertTrue(events.contains("if (held(player).isEmpty()) return;"),
                "no Everguard in either hand means no Brace from the parry");
        assertTrue(events.contains("EverguardItem.KEY_BRACE"),
                "the grant must go through the same store the ramp uses, cap and window included");
        assertTrue(events.contains("reconcile(player, after)"),
                "the parry-banked board must be live for the very next hit, like any other add");
    }

    @Test
    @DisplayName("The Aegis gates on being the item that blocked, and grants through its own store")
    void aegisGateAndGrant() throws IOException {
        String events = code(AEGIS_EVENTS);
        assertTrue(events.contains("CombatFeelEvents.PerfectParryTriggered event"),
                "the passive must listen to the parry event, not re-derive the window");
        assertTrue(events.contains("getUseItem().getItem() instanceof VoidforgedAegisItem"),
                "the ward is earned by blocking with the Aegis, matching the block grant's own gate");
        assertTrue(events.contains("VoidforgedAegisItem.KEY_WARD"),
                "the grant must go through the same store the block ramp uses");
    }

    @Test
    @DisplayName("Neither weapon touches the window rule, and Everguard never sees ShieldBlockEvent")
    void noSecondWindowDetection() throws IOException {
        for (String events : List.of(EVERGUARD_EVENTS, AEGIS_EVENTS)) {
            String source = code(events);
            assertFalse(source.contains("ParryRules"),
                    events + " must not so much as reference the window arithmetic");
        }
        assertFalse(code(EVERGUARD_EVENTS).contains("ShieldBlockEvent"),
                "Everguard earns by damage taken and by parry verdict only -- never by the raw block");
    }

    @Test
    @DisplayName("The window config values are referenced only by the config and the handler")
    void windowConfigReferencedOnlyByTheHandler() throws IOException {
        for (String token : List.of("parryWindowTicks", "parryCooldownTicks")) {
            List<String> referencers = filesInCodeContaining(token, MAIN);
            referencers.sort(String::compareTo);
            List<String> expected = new ArrayList<>(List.of(path(CONFIG), path(HANDLER)));
            expected.sort(String::compareTo);
            assertEquals(expected, referencers,
                    token + " is the handler's to read and no one else's");
        }
    }

    @Test
    @DisplayName("Both items alias the parry constants and carry the new tooltip lines")
    void itemsAliasConstantsAndTooltips() throws IOException {
        String everguard = code(EVERGUARD_ITEM);
        assertTrue(everguard.contains(
                "public static final int PARRY_STACKS = LegendaryRules.Everguard.PARRY_STACKS;"));
        assertTrue(everguard.contains("item.duality.everguard.tooltip.brace.parry"));

        String aegis = code(AEGIS_ITEM);
        assertTrue(aegis.contains(
                "public static final int PARRY_BONUS_STACKS = LegendaryRules.Aegis.PARRY_BONUS_STACKS;"));
        assertTrue(aegis.contains("item.duality.voidforged_aegis.tooltip.ward.parry"));

        String lang = new String(Files.readAllBytes(Path.of(LANG)), StandardCharsets.UTF_8);
        assertTrue(lang.contains("item.duality.everguard.tooltip.brace.parry"),
                "the Everguard parry line must exist in en_us.json");
        assertTrue(lang.contains("item.duality.voidforged_aegis.tooltip.ward.parry"),
                "the Aegis parry line must exist in en_us.json");
    }

    // ===== HELPERS =====

    /**
     * A file's source with comments removed, for assertions about what the code does rather than what it
     * says -- these handlers' javadoc names the very tokens these tests look for.
     */
    private static String code(String path) throws IOException {
        return read(path)
                .replaceAll("(?s)/\\*.*?\\*/", "")
                .replaceAll("(?m)//.*$", "");
    }

    private static String read(String path) throws IOException {
        return new String(Files.readAllBytes(Path.of(path)), StandardCharsets.UTF_8);
    }

    /** Every .java under {@code dir} (recursively), as forward-slash relative paths. */
    private static List<String> javaFilesUnder(String dir) throws IOException {
        try (Stream<Path> walk = Files.walk(Path.of(dir))) {
            List<String> out = new ArrayList<>();
            walk.filter(p -> p.toString().endsWith(".java"))
                    .forEach(p -> out.add(p.toString().replace('\\', '/')));
            return out;
        }
    }

    /** Files under {@code dir} whose comment-stripped source contains {@code token}. */
    private static List<String> filesInCodeContaining(String token, String dir) throws IOException {
        List<String> hits = new ArrayList<>();
        for (String file : javaFilesUnder(dir)) {
            if (code(file).contains(token)) hits.add(file);
        }
        return hits;
    }

    private static String path(String relative) {
        return relative.replace('\\', '/');
    }
}
