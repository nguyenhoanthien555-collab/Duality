package com.ember.duality.armor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link DualityArmorTier} read as source text, because it cannot be read any other way here.
 *
 * <p>Its enum constants evaluate {@code SoundEvents.ARMOR_EQUIP_GOLD} while the class initialises, so
 * {@code Class.forName("com.ember.duality.armor.DualityArmorTier")} throws
 * {@code ExceptionInInitializerError} in a unit-test JVM — the vanilla sound registry needs ModLauncher.
 * Every other class in this package loads fine ({@link DualityArmorPassives}, {@link ArmorAlignment} and
 * {@link EclipseWard} all have plain-Java initialisers), which is why only the tier table needs this.
 *
 * <p>Reading the numbers off disk rather than restating them is the whole point. A test that declared its
 * own copy of Celestial's profile would agree with itself forever; this one disagrees with the file the
 * moment the file changes, which is what makes assertions like "Equilibrium is weaker at everything than
 * the specialist it borrows from" mean something. The parsed arguments are fed through the real
 * {@link DualityArmorPassives} record, so the accessors doing the reasoning are the shipped ones.
 *
 * <p>The argument list is split at parenthesis depth zero rather than scraped with a number regex. That
 * costs a few lines and buys two things: the split asserts each constant passes exactly the sixteen
 * arguments the constructor declares, so a reordered or added parameter fails loudly here instead of
 * quietly shifting every stat by one; and an identifier containing a digit could never be mistaken for a
 * stat.
 *
 * <p>Not a test itself — a fixture two of them share. Kept separate so neither test has to widen its
 * surface for the other's convenience.
 */
final class ArmorTierSource {

    /** Ladder order, exactly as {@code DualityArmorTier} declares it. */
    static final List<String> LADDER = List.of(
            "gilded", "reinforced_iron", "reinforced_diamond", "reinforced_netherite",
            "celestial", "equilibrium", "unholy",
            "heavy_celestial", "heavy_equilibrium", "heavy_unholy",
            "eclipse");

    /** {@code ArmorItem.Type.values()} order, which is also the defence-array order. */
    static final List<String> PIECES = List.of("helmet", "chestplate", "leggings", "boots");

    private static final Pattern HEADER = Pattern.compile(
            "^    ([A-Z][A-Z0-9_]*)\\(", Pattern.MULTILINE);

    private static final int ARGUMENT_COUNT = 16;

    /** One tier as the source declares it. Defence is helmet, chestplate, leggings, boots. */
    record Tier(String constant, String id, ArmorAlignment alignment, String rarity,
                boolean fireResistant, boolean animated, List<Integer> defense,
                double toughness, double knockbackResistance,
                int durabilityMultiplier, int enchantmentValue,
                DualityArmorPassives passives) {

        int totalDefense() {
            return defense.stream().mapToInt(Integer::intValue).sum();
        }

        boolean isHeavy() {
            return passives.movementSpeedFactor() < 0.0;
        }
    }

    private ArmorTierSource() {
    }

    static String source() throws IOException {
        return Files.readString(Path.of("src", "main", "java", "com", "ember", "duality", "armor",
                "DualityArmorTier.java"));
    }

    static String source(String simpleName) throws IOException {
        return Files.readString(Path.of("src", "main", "java", "com", "ember", "duality", "armor",
                simpleName + ".java"));
    }

    /**
     * The Heavy penalty as the <em>text</em> of the file says it, not as the compiler inlined it.
     *
     * <p>{@code HEAVY_MOVEMENT_PENALTY} is a constant variable, so JLS 13.1 resolves any reference to it at
     * compile time: a test asserting {@code DualityArmorTier.HEAVY_MOVEMENT_PENALTY == -0.40} compiles down
     * to {@code -0.40 == -0.40} and would keep passing after someone edited the constant. Parsing the
     * declaration is the only way to check the design figure and actually mean it.
     */
    static double declaredHeavyPenalty() throws IOException {
        Matcher m = Pattern.compile(
                        "public static final double HEAVY_MOVEMENT_PENALTY\\s*=\\s*(-?[0-9.]+)\\s*;")
                .matcher(source());
        assertTrue(m.find(), "DualityArmorTier no longer declares HEAVY_MOVEMENT_PENALTY as a "
                + "double constant. If it moved, point this fixture at wherever it lives — do not delete "
                + "the check, it is the only non-tautological reading of the design figure available.");
        return Double.parseDouble(m.group(1));
    }

    /** Every tier in declaration order, which is ladder order. */
    static Map<String, Tier> tiers() throws IOException {
        String source = source();
        int constantsEnd = source.indexOf("public static final double HEAVY_MOVEMENT_PENALTY");
        assertTrue(constantsEnd > 0, "Cannot find where the enum constants stop");

        Map<String, Tier> tiers = new LinkedHashMap<>();
        Matcher header = HEADER.matcher(source);
        while (header.find()) {
            if (header.start() > constantsEnd) break;
            String constant = header.group(1);
            List<String> args = splitArguments(source, header.end());
            assertEquals(ARGUMENT_COUNT, args.size(), constant + " passes " + args.size()
                    + " arguments where DualityArmorTier's constructor declares " + ARGUMENT_COUNT
                    + ". Every stat below is read positionally, so this must be fixed before the rest of "
                    + "this fixture means anything: " + args);
            Tier tier = new Tier(
                    constant,
                    unquote(args.get(0)),
                    ArmorAlignment.valueOf(after(args.get(1), "ArmorAlignment.")),
                    after(args.get(2), "Rarity."),
                    Boolean.parseBoolean(args.get(3)),
                    Boolean.parseBoolean(args.get(4)),
                    List.of(integer(args.get(5)), integer(args.get(6)),
                            integer(args.get(7)), integer(args.get(8))),
                    number(args.get(9)),
                    number(args.get(10)),
                    integer(args.get(11)),
                    integer(args.get(12)),
                    passives(args.get(15)));
            assertTrue(tiers.put(tier.id(), tier) == null, "Two tiers share the id " + tier.id());
        }
        assertEquals(LADDER, new ArrayList<>(tiers.keySet()),
                "The armour ladder changed. LADDER above is the expected progression; update it "
                        + "deliberately, and check nothing in the spec's ladder order broke.");
        return Collections.unmodifiableMap(tiers);
    }

    /** {@code ECLIPSE_LIGHT}, {@code ECLIPSE_BALANCED} and {@code ECLIPSE_DARK}, by constant name. */
    static Map<String, DualityArmorPassives> eclipseProfiles() throws IOException {
        String source = source();
        Map<String, DualityArmorPassives> profiles = new LinkedHashMap<>();
        Matcher m = Pattern.compile(
                        "private static final DualityArmorPassives (ECLIPSE_[A-Z]+) = new DualityArmorPassives\\(")
                .matcher(source);
        while (m.find()) {
            List<String> args = splitArguments(source, m.end());
            profiles.put(m.group(1), record(args));
        }
        return profiles;
    }

    // ===== parsing =====

    /**
     * The argument list starting just past an opening parenthesis, split on top-level commas.
     *
     * <p>Comments and string literals are skipped rather than stripped up front, so a comma inside either
     * cannot split an argument and a {@code (} inside either cannot unbalance the depth count.
     */
    private static List<String> splitArguments(String source, int afterOpenParen) {
        List<String> args = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        int depth = 1;
        int i = afterOpenParen;
        while (i < source.length()) {
            char c = source.charAt(i);
            if (c == '/' && i + 1 < source.length() && source.charAt(i + 1) == '/') {
                i = source.indexOf('\n', i);
                if (i < 0) break;
                continue;
            }
            if (c == '/' && i + 1 < source.length() && source.charAt(i + 1) == '*') {
                int end = source.indexOf("*/", i + 2);
                i = end < 0 ? source.length() : end + 2;
                continue;
            }
            if (c == '"' || c == '\'') {
                int j = i + 1;
                while (j < source.length() && source.charAt(j) != c) {
                    j += source.charAt(j) == '\\' ? 2 : 1;
                }
                current.append(source, i, Math.min(j + 1, source.length()));
                i = j + 1;
                continue;
            }
            if (c == '(') depth++;
            if (c == ')') {
                depth--;
                if (depth == 0) {
                    args.add(current.toString().trim());
                    return args;
                }
            }
            if (c == ',' && depth == 1) {
                args.add(current.toString().trim());
                current.setLength(0);
                i++;
                continue;
            }
            current.append(c);
            i++;
        }
        throw new IllegalStateException("Unbalanced argument list at offset " + afterOpenParen);
    }

    /** A passives argument, whether written as the shared {@code NONE} or as a fresh record. */
    private static DualityArmorPassives passives(String argument) {
        if (argument.contains("DualityArmorPassives.NONE")) {
            return DualityArmorPassives.NONE;
        }
        int open = argument.indexOf("new DualityArmorPassives(");
        assertTrue(open >= 0, "Not a passives argument: " + argument);
        return record(splitArguments(argument, open + "new DualityArmorPassives(".length()));
    }

    /** Fourteen positional arguments through the shipped record, so its accessors do the reasoning. */
    private static DualityArmorPassives record(List<String> args) {
        assertEquals(14, args.size(), "DualityArmorPassives takes fourteen components; found "
                + args.size() + ": " + args);
        return new DualityArmorPassives(
                number(args.get(0)), number(args.get(1)),
                number(args.get(2)), number(args.get(3)),
                number(args.get(4)),
                (float) number(args.get(5)), integer(args.get(6)),
                number(args.get(7)), (float) number(args.get(8)),
                number(args.get(9)),
                number(args.get(10)),
                Boolean.parseBoolean(args.get(11)), Boolean.parseBoolean(args.get(12)),
                number(args.get(13)));
    }

    /**
     * A numeric argument, resolving the one symbolic value the table uses.
     *
     * <p>The Heavy tiers write {@code DualityArmorTier.HEAVY_MOVEMENT_PENALTY} instead of a literal —
     * class-qualified because the simple name would be an illegal forward reference inside an enum constant
     * argument (JLS 8.3.3). It resolves here to whatever the declaration in the file says, so the three
     * Heavy sets are checked against the same text {@link #declaredHeavyPenalty()} reads.
     */
    private static double number(String argument) {
        String token = argument.trim();
        if (token.endsWith("HEAVY_MOVEMENT_PENALTY")) {
            try {
                return declaredHeavyPenalty();
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }
        return Double.parseDouble(token.replaceAll("[fFdD]$", ""));
    }

    private static int integer(String argument) {
        return (int) number(argument);
    }

    private static String unquote(String argument) {
        assertTrue(argument.startsWith("\"") && argument.endsWith("\""),
                "Expected a string literal, found " + argument);
        return argument.substring(1, argument.length() - 1);
    }

    private static String after(String argument, String prefix) {
        assertTrue(argument.startsWith(prefix), "Expected " + prefix + "…, found " + argument);
        return argument.substring(prefix.length()).trim();
    }
}
