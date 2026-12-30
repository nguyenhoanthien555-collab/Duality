package com.ember.duality.trident;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 2.8 — the presentation/tooltip contract. ONE weapon platform, NINE identities: every aspect
 * must read as a Primordial Trident of its element — a distinct NAME, a platform+aspect tagline, the
 * shared charge-throw-return active, and lore — while only the implemented aspects advertise a passive.
 *
 * <p>The overriding rule is truthfulness (spec §16-18). The tooltip must never claim a mechanic the
 * build does not have: all nine Aspects — Water, Fire, Lightning, Ice, Earth, Darkness, Light,
 * Nature and Wind — carry their implemented passive/lore lines. This suite proves the identity is
 * complete for all nine, the gameplay claims are gated to what is real, and no path can render a raw
 * translation key. (Phase 2.9
 * removed the resource-status line — the weapon has no per-stack runtime state to report now that the
 * whole trident throws and always returns; the return promise lives in the shared active line.)
 *
 * <p>Split along the usual bootstrap seam: {@link PrimordialTridentItem#appendHoverText} cannot run
 * headless (the item throws {@code Not bootstrapped}), so the language file is checked directly with
 * Gson and the gating logic is pinned against the source the item compiles from — the technique
 * {@link TridentWholeThrowTest} uses for the throw contract.
 */
@DisplayName("Primordial Trident presentation & tooltip (Phase 2.8)")
class TridentPresentationTest {

    private static final Path LANG =
            Path.of("src", "main", "resources", "assets", "duality", "lang", "en_us.json");
    private static final Path ITEM = Path.of("src", "main", "java", "com", "ember", "duality",
            "trident", "PrimordialTridentItem.java");

    /** The nine aspect identities the design names — the display name each aspect's item must carry. */
    private static final Map<String, String> DISPLAY_NAMES = new LinkedHashMap<>();
    static {
        DISPLAY_NAMES.put("water", "Tideborn Trident");
        DISPLAY_NAMES.put("fire", "Emberheart Trident");
        DISPLAY_NAMES.put("earth", "Worldshard Trident");
        DISPLAY_NAMES.put("lightning", "Stormcall Trident");
        DISPLAY_NAMES.put("ice", "Frostveil Trident");
        DISPLAY_NAMES.put("nature", "Verdant Trident");
        DISPLAY_NAMES.put("light", "Dawnpiercer Trident");
        DISPLAY_NAMES.put("darkness", "Voidreaver Trident");
        DISPLAY_NAMES.put("wind", "Skydancer Trident");
    }

    private static JsonObject lang() throws IOException {
        try (var reader = Files.newBufferedReader(LANG, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private static String read(Path path) throws IOException {
        return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
    }

    private static String require(JsonObject lang, String key) {
        assertTrue(lang.has(key), "missing lang key, so the tooltip would render it raw: " + key);
        String value = lang.get(key).getAsString();
        assertFalse(value.isBlank(), "lang key is blank: " + key);
        return value;
    }

    private static String base(TridentAspect aspect) {
        return "item.duality." + aspect.id().getPath() + "_trident";
    }

    // ----------------------------------------------------------------------------------------------------
    // Identity: every aspect is a named Primordial Trident of its element — for all nine, not just Water.
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("every aspect has a distinct display name, and none is still a placeholder")
    void everyAspectHasADistinctName() throws IOException {
        JsonObject lang = lang();
        Set<String> names = new LinkedHashSet<>();
        for (TridentAspect aspect : TridentAspectRegistry.all()) {
            String name = require(lang, base(aspect));
            assertTrue(name.endsWith("Trident"), aspect.id() + " display name must read as a trident: " + name);
            assertFalse(name.contains("("), aspect.id() + " still carries the placeholder name: " + name);
            assertTrue(names.add(name), "two aspects share the display name " + name);
        }
        assertEquals(9, names.size(), "nine aspects must have nine distinct names");
    }

    @Test
    @DisplayName("the nine display names are the design's named identities")
    void displayNamesAreTheDesignedIdentities() throws IOException {
        JsonObject lang = lang();
        for (TridentAspect aspect : TridentAspectRegistry.all()) {
            String expected = DISPLAY_NAMES.get(aspect.id().getPath());
            assertEquals(expected, require(lang, base(aspect)),
                    aspect.id() + " must carry its designed identity name");
        }
    }

    @Test
    @DisplayName("every aspect has a platform+aspect tagline naming its element")
    void everyAspectHasATaglineNamingItsElement() throws IOException {
        JsonObject lang = lang();
        for (TridentAspect aspect : TridentAspectRegistry.all()) {
            String tagline = require(lang, base(aspect) + ".tagline");
            assertTrue(tagline.startsWith("Primordial Trident"),
                    aspect.id() + " tagline must read as the platform first: " + tagline);
            String element = require(lang, "element.duality." + aspect.id().getPath());
            assertTrue(tagline.contains(element),
                    aspect.id() + " tagline must name its element (" + element + "): " + tagline);
        }
    }

    // ----------------------------------------------------------------------------------------------------
    // Truthfulness: a gameplay claim reads only where the gameplay is real (spec §17-18).
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("only implemented aspects advertise a passive; the rest make no gameplay claim")
    void onlyImplementedAspectsAdvertiseAPassive() throws IOException {
        JsonObject lang = lang();
        for (TridentAspect aspect : TridentAspectRegistry.all()) {
            boolean hasPassive = lang.has(base(aspect) + ".passive");
            boolean hasOwnLore = lang.has(base(aspect) + ".lore");
            if (aspect.implemented()) {
                assertTrue(hasPassive, aspect.id() + " is implemented but advertises no passive");
                assertTrue(hasOwnLore, aspect.id() + " is implemented but has no lore of its own");
            } else {
                assertFalse(hasPassive, aspect.id() + " is not implemented yet must not promise a passive: "
                        + "that would claim a mechanic the build does not have");
                assertFalse(hasOwnLore, aspect.id() + " is not implemented yet must use the shared locked "
                        + "lore, not author its own");
            }
        }
    }

    @Test
    @DisplayName("Water's passive line is truthful to its implemented Soaked and Arc mechanics")
    void waterPassiveIsTruthful() throws IOException {
        String passive = require(lang(), "item.duality.water_trident.passive");
        assertTrue(passive.contains("Soaked"),
                "Water's passive must describe the Soaked mechanic its behaviour actually applies");
        // Phase 2.17: the arc (15% on-hit, 4.0 indirect magic, 60-tick read-gate cooldown) was
        // implemented long before this line mentioned it — a passive must document every significant
        // effect the behaviour actually applies, not just the headline one.
        assertTrue(passive.toLowerCase().contains("arc"),
                "Water's passive must also mention the electric arc its behaviour can proc on hit");
    }

    @Test
    @DisplayName("Emberheart's passive truthfully names its canonical Fire and reaction behavior")
    void firePassiveIsTruthful() throws IOException {
        String passive = require(lang(), "item.duality.fire_trident.passive");
        String normalized = passive.toLowerCase();
        assertTrue(passive.contains("Fire"),
                "Fire's passive must name the canonical affliction it applies");
        assertTrue(normalized.contains("every successful strike"),
                "Fire is deterministic on validated hits, not a random proc");
        assertTrue(normalized.contains("lingering burn"),
                "the passive must describe existing Fire behavior without promising direct bonus damage");
        assertTrue(normalized.contains("elemental reactions"),
                "the passive may claim the existing reaction pipeline it actually enters");
        for (String unimplemented : new String[] {
                "heat", "scorch", "explosion", "area", "nearby", "terrain", "chance"
        }) {
            assertFalse(normalized.contains(unimplemented),
                    "Fire's passive must not promise deferred gameplay: " + unimplemented);
        }
    }

    @Test
    @DisplayName("Stormcall's passive truthfully names its canonical Lightning and gated discharge")
    void lightningPassiveIsTruthful() throws IOException {
        String passive = require(lang(), "item.duality.lightning_trident.passive");
        String normalized = passive.toLowerCase();
        assertTrue(passive.contains("Lightning"),
                "Lightning's passive must name the canonical affliction it applies");
        assertTrue(normalized.contains("every successful strike"),
                "the application is deterministic on validated hits, not a random proc");
        assertTrue(normalized.contains("discharge"),
                "the passive must document the gated discharge its behaviour can proc on hit");
        assertTrue(normalized.contains("elemental reactions"),
                "the passive may claim the existing reaction pipeline it actually enters");
        for (String unimplemented : new String[] {
                "chain", "bolt", "weather", "area", "nearby", "terrain", "stack", "soak", "arc"
        }) {
            assertFalse(normalized.contains(unimplemented),
                    "Stormcall's passive must not promise deferred or borrowed gameplay: "
                            + unimplemented);
        }
    }

    @Test
    @DisplayName("Frostveil's passive truthfully names its canonical Ice and deterministic shatter")
    void icePassiveIsTruthful() throws IOException {
        String passive = require(lang(), "item.duality.ice_trident.passive");
        String normalized = passive.toLowerCase();
        assertTrue(passive.contains("Ice"),
                "Ice's passive must name the canonical affliction it applies");
        assertTrue(normalized.contains("every successful strike"),
                "the application is deterministic on validated hits, not a random proc");
        assertTrue(normalized.contains("slowing"),
                "the passive may claim the slow IceBehavior genuinely owns");
        assertTrue(normalized.contains("third"),
                "the shatter cadence is the Aspect's identity and must be stated");
        assertTrue(normalized.contains("shatter"),
                "the passive must document the shatter payoff its behaviour actually applies");
        assertTrue(normalized.contains("elemental reactions"),
                "the passive may claim the existing reaction pipeline it actually enters");
        for (String unimplemented : new String[] {
                "freeze", "frozen", "permanen", "root", "immobiliz", "chain", "terrain",
                "chance", "random", "soak", "arc", "discharge", "stronger slow"
        }) {
            assertFalse(normalized.contains(unimplemented),
                    "Frostveil's passive must not promise deferred, borrowed, or excluded gameplay: "
                            + unimplemented);
        }
    }

    @Test
    @DisplayName("Worldshard's passive truthfully names its canonical Earth and wielder-cadence heavy strike")
    void earthPassiveIsTruthful() throws IOException {
        String passive = require(lang(), "item.duality.earth_trident.passive");
        String normalized = passive.toLowerCase();
        assertTrue(passive.contains("Earth"),
                "Earth's passive must name the canonical affliction it applies");
        assertTrue(normalized.contains("every successful strike"),
                "the application is deterministic on validated hits, not a random proc");
        assertTrue(normalized.contains("staggering"),
                "the passive may claim the attack-speed stagger EarthBehavior genuinely owns");
        assertTrue(normalized.contains("heavy"),
                "the heavy strike is the Aspect's identity and must be stated");
        assertTrue(normalized.contains("grounding"),
                "the passive must frame the cooldown honestly: the wielder grounds the weapon");
        assertTrue(normalized.contains("elemental reactions"),
                "the passive may claim the existing reaction pipeline it actually enters");
        for (String unimplemented : new String[] {
                "knockback", "launch", "shockwave", "area", "nearby", "terrain",
                "chance", "random", "root", "immobiliz", "explosion", "stack", "shatter", "arc",
                "discharge"
        }) {
            assertFalse(normalized.contains(unimplemented),
                    "Worldshard's passive must not promise deferred or excluded gameplay: "
                            + unimplemented);
        }
    }

    @Test
    @DisplayName("Voidreaver's passive truthfully names its canonical Darkness and rising brand tithe")
    void darknessPassiveIsTruthful() throws IOException {
        String passive = require(lang(), "item.duality.darkness_trident.passive");
        String normalized = passive.toLowerCase();
        assertTrue(passive.contains("Darkness"),
                "Darkness's passive must name the canonical affliction it applies");
        assertTrue(normalized.contains("every successful strike"),
                "the application is deterministic on validated hits, not a random proc");
        assertTrue(normalized.contains("corrupting"),
                "the passive may claim the corruption DarknessBehavior genuinely marks");
        assertTrue(normalized.contains("brand"),
                "the brand is the Aspect's mechanic and must be stated");
        assertTrue(normalized.contains("rising"),
                "the tithe grows with the brand — a ramp, not a flat or random bonus");
        assertTrue(normalized.contains("elemental reactions"),
                "the passive may claim the existing reaction pipeline it actually enters");
        for (String forbidden : new String[] {
                "wither", "armor", "lifesteal", "heal", "execute", "cloud", "permanen",
                "chance", "random", "shatter", "arc", "discharge", "heavy", "root", "blind"
        }) {
            assertFalse(normalized.contains(forbidden),
                    "Voidreaver's passive must not promise excluded or borrowed gameplay: "
                            + forbidden);
        }
    }

    @Test
    @DisplayName("Dawnpiercer's passive truthfully names its canonical Light and anti-corruption verdict")
    void lightPassiveIsTruthful() throws IOException {
        String passive = require(lang(), "item.duality.light_trident.passive");
        String normalized = passive.toLowerCase();
        assertTrue(passive.contains("Light"),
                "Light's passive must name the canonical affliction it applies");
        assertTrue(normalized.contains("every successful strike"),
                "the application is deterministic on validated monster hits, not a random proc");
        assertTrue(normalized.contains("monster"),
                "the passive must scope its claim to non-player targets — players are excluded by "
                        + "the friend/foe separation");
        assertTrue(normalized.contains("corruption"),
                "the verdict is the Aspect's identity and must be stated");
        assertTrue(normalized.contains("bonus damage"),
                "the verdict's payoff must be described as damage, never as healing or cleansing");
        assertTrue(normalized.contains("elemental reactions"),
                "the passive may claim the existing reaction pipeline it actually enters");
        for (String forbidden : new String[] {
                "heal", "cleanse", "protect", "invulnerab", "blind", "chance", "random",
                "area", "nearby", "stack", "brand", "arc", "shatter", "discharge", "heavy",
                "undead", "smite"
        }) {
            assertFalse(normalized.contains(forbidden),
                    "Dawnpiercer's passive must not promise excluded or borrowed gameplay: "
                            + forbidden);
        }
    }

    @Test
    @DisplayName("Verdant's passive truthfully names its canonical Nature and wielder-side regrowth")
    void naturePassiveIsTruthful() throws IOException {
        String passive = require(lang(), "item.duality.nature_trident.passive");
        String normalized = passive.toLowerCase();
        assertTrue(passive.contains("Nature"),
                "Nature's passive must name the canonical affliction it applies");
        assertTrue(normalized.contains("every successful strike"),
                "the application is deterministic on validated monster hits, not a random proc");
        assertTrue(normalized.contains("monster"),
                "the passive must scope its claim to non-player targets — a struck player would be "
                        + "healed by the element, so players are excluded by the friend/foe "
                        + "separation");
        assertTrue(normalized.contains("entangl"),
                "the entangle is the element's control and may be claimed truthfully");
        assertTrue(normalized.contains("elemental reactions"),
                "the passive may claim the existing reaction pipeline it actually enters");
        assertTrue(normalized.contains("health to you"),
                "the regrowth is the Aspect's identity and must be stated as WIELDER-directed "
                        + "sustain, never as target healing");
        assertTrue(normalized.contains("wounds"),
                "the cap is the wielder's missing health — the passive must state the limit");
        for (String forbidden : new String[] {
                "chance", "random", "area", "nearby", "stack", "brand", "arc", "shatter",
                "discharge", "heavy", "verdict", "smite", "undead", "poison", "wither",
                "cleanse", "protect", "invulnerab", "summon", "crop", "tree", "bonus damage",
                "heals ", "healing "
        }) {
            assertFalse(normalized.contains(forbidden),
                    "Verdant's passive must not promise excluded or borrowed gameplay: "
                            + forbidden);
        }
    }

    @Test
    @DisplayName("Skydancer's passive truthfully names its canonical Wind and grounded gale shove")
    void windPassiveIsTruthful() throws IOException {
        String passive = require(lang(), "item.duality.wind_trident.passive");
        String normalized = passive.toLowerCase();
        assertTrue(passive.contains("Wind") || normalized.contains("wind"),
                "Wind's passive must name the canonical affliction it applies");
        assertTrue(normalized.contains("every successful strike"),
                "the application is deterministic on validated monster hits, not a random proc");
        assertTrue(normalized.contains("monster"),
                "the passive must scope its claim to non-player targets — players receive no extra "
                        + "push beyond the vanilla knockback every hit already carries");
        assertTrue(normalized.contains("slowing"),
                "the slow is the element's catalyst and may be claimed truthfully");
        assertTrue(normalized.contains("elemental reactions"),
                "the passive may claim the existing reaction pipeline it actually enters");
        assertTrue(normalized.contains("shove"),
                "the gale is the Aspect's identity and must be stated as displacement");
        assertTrue(normalized.contains("standing"),
                "the ground gate is a real restriction and must be stated — nothing airborne is "
                        + "touched");
        assertTrue(normalized.contains("away from you"),
                "the direction is wielder-relative spacing and must be stated");
        for (String forbidden : new String[] {
                "chance", "random", "area", "nearby", "stack", "brand", "arc", "shatter",
                "discharge", "heavy", "verdict", "smite", "undead", "poison", "wither",
                "cleanse", "protect", "invulnerab", "summon", "crop", "tree", "heal",
                "damage", "launch", "lift", "flying", "flight", "riptide", "reposition you"
        }) {
            assertFalse(normalized.contains(forbidden),
                    "Skydancer's passive must not promise excluded or borrowed gameplay: "
                            + forbidden);
        }
    }

    @Test
    @DisplayName("the shared platform presentation keys all exist")
    void sharedPresentationKeysExist() throws IOException {
        JsonObject lang = lang();
        require(lang, "item.duality.primordial_trident.active");
        require(lang, "item.duality.primordial_trident.awakened");
        require(lang, "item.duality.primordial_trident.unattuned");
        require(lang, "item.duality.primordial_trident.lore.locked");
        for (TridentAspect aspect : TridentAspectRegistry.all()) {
            require(lang, base(aspect) + ".wielder");
        }
    }

    // ----------------------------------------------------------------------------------------------------
    // Reachability: simulate the tooltip's key selection for every aspect in every state — no raw keys.
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("every key the tooltip would render resolves, for every aspect, deployed or not")
    void everyRenderedKeyResolves() throws IOException {
        JsonObject lang = lang();
        for (TridentAspect aspect : TridentAspectRegistry.all()) {
            List<String> rendered = new ArrayList<>();
            // Always: the tagline and the shared active line, for every aspect.
            rendered.add(base(aspect) + ".tagline");
            rendered.add("item.duality.primordial_trident.active");
            // Gated on implementation exactly as appendHoverText gates them.
            if (aspect.implemented()) {
                rendered.add(base(aspect) + ".passive");
                rendered.add(base(aspect) + ".lore");
            } else {
                rendered.add("item.duality.primordial_trident.unattuned");
                rendered.add("item.duality.primordial_trident.lore.locked");
            }
            for (String key : rendered) {
                require(lang, key);
            }
        }
    }

    // ----------------------------------------------------------------------------------------------------
    // Wiring: the source gates identity open and gameplay closed, and the status line reads true state.
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("the tooltip emits the tagline for all nine, before the implemented-only gate")
    void taglineIsUngatedIdentity() throws IOException {
        String src = read(ITEM);
        int tagline = src.indexOf("base + \".tagline\"");
        int firstGate = src.indexOf("if (this.aspect.implemented())");
        assertTrue(tagline >= 0, "the tooltip must emit the aspect tagline");
        assertTrue(firstGate >= 0, "the passive must be gated on implementation");
        assertTrue(tagline < firstGate,
                "the tagline (identity) must be emitted before the implemented-only gate, so all nine "
                        + "aspects show it");
    }

    @Test
    @DisplayName("the passive is gated to implemented aspects and the dev-state to unimplemented ones")
    void gameplayClaimsAreGatedByImplementation() throws IOException {
        String src = read(ITEM);
        assertTrue(Pattern.compile("if \\(this\\.aspect\\.implemented\\(\\)\\) \\{\\s*"
                        + "addWrappedTooltip\\(tooltip, Component\\.translatable\\(base \\+ \"\\.passive\"")
                        .matcher(src).find(),
                "the passive line must sit inside the implemented() gate");
        assertTrue(Pattern.compile("if \\(!this\\.aspect\\.implemented\\(\\)\\) \\{\\s*"
                        + "tooltip\\.add\\(Component\\.translatable\\("
                        + "\"item\\.duality\\.primordial_trident\\.unattuned\"")
                        .matcher(src).find(),
                "the honest dev-state line must sit inside the !implemented() gate");
        assertTrue(src.contains("item.duality.primordial_trident.active"),
                "the shared active must be emitted for every aspect");
    }

    @Test
    @DisplayName("the NAME line is the aspect's accent-tinted display name")
    void nameIsAccentTinted() throws IOException {
        String src = read(ITEM);
        assertTrue(src.contains("public net.minecraft.network.chat.Component getName(ItemStack stack)"),
                "the item must override getName to tint the name per aspect");
        assertTrue(src.contains("TextColor.fromRgb(this.aspect.accentColor())"),
                "the name must be tinted with the aspect's own accent colour — the one canonical colour");
    }

    @Test
    @DisplayName("the nine taglines are distinct — each names a different element")
    void taglinesAreDistinct() throws IOException {
        JsonObject lang = lang();
        Set<String> taglines = new LinkedHashSet<>();
        for (TridentAspect aspect : TridentAspectRegistry.all()) {
            assertTrue(taglines.add(require(lang, base(aspect) + ".tagline")),
                    aspect.id() + " shares a tagline with another aspect");
        }
        assertEquals(9, taglines.size(), "nine aspects must have nine distinct taglines");
    }

    @Test
    @DisplayName("every aspect's registry displayKey resolves to a real lang entry")
    void everyAspectDisplayKeyResolves() throws IOException {
        JsonObject lang = lang();
        for (TridentAspect aspect : TridentAspectRegistry.all()) {
            assertEquals(base(aspect), aspect.displayKey(),
                    aspect.id() + ": the display key must be the item's translation key");
            require(lang, aspect.displayKey());
        }
    }
}
