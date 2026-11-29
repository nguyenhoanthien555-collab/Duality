package com.ember.duality.artifact;

import com.ember.duality.alignment.AlignmentWeight;

import net.minecraft.resources.ResourceLocation;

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

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every artifact profile the mod ships, read out of the source that authors them.
 *
 * <p>The profiles live inside {@code ArtifactEffectRegistry.onCommonSetup}, a Forge lifecycle handler
 * that cannot run outside ModLauncher — {@code EquipmentEffectResolutionTest} already documents this and
 * works around it the same way. So the declarations are parsed, and then fed through the <em>real</em>
 * {@link ArtifactProfile#builder()} and the <em>real</em> {@link AlignmentWeight} factories. What comes
 * back is a genuine {@link com.ember.duality.equipment.EquipmentProfile}: its {@code rarity()} and
 * {@code affinity()} are the shipped methods, and it can be handed to the shipped equip gate. A test
 * that restated the balance table instead would agree with itself forever.
 *
 * <p>Effect magnitudes are deliberately <em>not</em> parsed. The legacy effect table in
 * {@code ArtifactEffectRegistry} is a plain static initialiser, so it loads here and
 * {@code ArtifactEffectRegistry.get("light_damage_common")} returns the real object with the real
 * number. Anything reachable at runtime is read at runtime; only the unreachable half is parsed.
 *
 * <p>Not a test itself — a fixture. Kept alongside the artifact package it reads.
 */
final class ArtifactProfileSource {

    private static final Path REGISTRY = Path.of("src", "main", "java", "com", "ember", "duality",
            "artifact", "effect", "ArtifactEffectRegistry.java");

    private static final String BLOCK_START = "ArtifactRegistry.register(ArtifactProfile.builder()";

    /** {@code healOn(EquipmentTrigger.KILL, 1.0f, 60)} — trigger, health restored, cooldown ticks. */
    private static final Pattern HEAL = Pattern.compile(
            "healOn\\(EquipmentTrigger\\.([A-Z_]+),\\s*([0-9.]+)f?,\\s*([0-9]+)\\)");

    /** {@code param("factor", 0.90f)} — an incoming or outgoing damage multiplier. */
    private static final Pattern FACTOR = Pattern.compile("param\\(\"factor\",\\s*([0-9.]+)f?\\)");

    /** A heal an artifact grants: how much, on what, how often. */
    record Heal(String trigger, double amount, int cooldownTicks) {
    }

    /**
     * One authored profile: the built object, plus the declarations that had to be parsed because they
     * are typed effects rather than profile fields.
     */
    record Profile(String id, ArtifactProfile built, List<String> effectIds, List<Heal> heals,
                   List<Double> factors, boolean cursed, String declaration) {

        /** The heal on a given trigger, or null. No shipped artifact declares two on the same trigger. */
        Heal healOn(String trigger) {
            return heals.stream().filter(h -> h.trigger().equals(trigger)).findFirst().orElse(null);
        }
    }

    private ArtifactProfileSource() {
    }

    /** Every artifact profile, by id, in declaration order. */
    static Map<String, Profile> profiles() throws IOException {
        String raw = Files.readString(REGISTRY);
        String code = redacted(raw);

        Map<String, Profile> profiles = new LinkedHashMap<>();
        int from = 0;
        while (true) {
            int start = code.indexOf(BLOCK_START, from);
            if (start < 0) break;
            int open = start + "ArtifactRegistry.register".length();
            int close = matchParen(code, open);
            String declaration = raw.substring(start, close + 1);
            from = close + 1;

            String id = one(declaration, "artifactId\\(id\\(\"([a-z0-9_]+)\"\\)\\)",
                    "an artifactId(id(\"…\")) call");
            ArtifactProfile.Builder builder = ArtifactProfile.builder()
                    .artifactId(new ResourceLocation("duality", id))
                    .displayName(one(declaration, "displayName\\(\"([^\"]+)\"\\)", "a displayName"))
                    .rarity(one(declaration, "rarity\\(\"([A-Z]+)\"\\)", "a rarity"))
                    .elementAffinity(one(declaration, "elementAffinity\\(\"([a-z]+)\"\\)", "an affinity"))
                    .alignmentWeight(weight(declaration, id));

            List<String> effectIds = all(declaration, "addEffect\\(\"([a-z0-9_]+)\"\\)");
            effectIds.forEach(builder::addEffect);

            List<Heal> heals = new ArrayList<>();
            Matcher heal = HEAL.matcher(declaration);
            while (heal.find()) {
                heals.add(new Heal(heal.group(1), Double.parseDouble(heal.group(2)),
                        Integer.parseInt(heal.group(3))));
            }

            List<Double> factors = new ArrayList<>();
            Matcher factor = FACTOR.matcher(declaration);
            while (factor.find()) {
                factors.add(Double.parseDouble(factor.group(1)));
            }

            assertTrue(profiles.put(id, new Profile(id, builder.build(), effectIds, heals, factors,
                    declaration.contains(".curse("), declaration)) == null,
                    "Two artifact profiles are registered under the id " + id + ". The second silently "
                            + "replaces the first in the registry map.");
        }
        assertTrue(profiles.size() > 30, "Only " + profiles.size() + " artifact profiles parsed out of "
                + "ArtifactEffectRegistry, which is fewer than the registry has ever held. The block "
                + "shape this fixture looks for has probably changed — fix the parser rather than "
                + "letting the tests above it pass on a nearly empty map.");
        return Collections.unmodifiableMap(profiles);
    }

    // ===== parsing =====

    /**
     * The alignment weight a profile declares, built by the shipped factory so {@code affinity()} is
     * derived the way it is at runtime rather than guessed at from the token.
     */
    private static AlignmentWeight weight(String declaration, String id) {
        if (declaration.contains("AlignmentWeight.NONE")) return AlignmentWeight.NONE;
        Matcher light = Pattern.compile("AlignmentWeight\\.light\\((\\d+)\\)").matcher(declaration);
        if (light.find()) return AlignmentWeight.light(Integer.parseInt(light.group(1)));
        Matcher dark = Pattern.compile("AlignmentWeight\\.dark\\((\\d+)\\)").matcher(declaration);
        if (dark.find()) return AlignmentWeight.dark(Integer.parseInt(dark.group(1)));
        Matcher balanced = Pattern.compile("AlignmentWeight\\.balanced\\((\\d+),\\s*(\\d+)\\)")
                .matcher(declaration);
        if (balanced.find()) {
            return AlignmentWeight.balanced(Integer.parseInt(balanced.group(1)),
                    Integer.parseInt(balanced.group(2)));
        }
        Matcher of = Pattern.compile("AlignmentWeight\\.of\\((\\d+),\\s*(\\d+),\\s*(\\d+)\\)")
                .matcher(declaration);
        if (of.find()) {
            return AlignmentWeight.of(Integer.parseInt(of.group(1)), Integer.parseInt(of.group(2)),
                    Integer.parseInt(of.group(3)));
        }
        throw new IllegalStateException(id + " declares an alignment weight this fixture cannot read. "
                + "Every shipped form is handled above; add the new one rather than defaulting to NONE, "
                + "because NONE would quietly exempt the item from every gating assertion.");
    }

    private static String one(String declaration, String pattern, String what) {
        Matcher m = Pattern.compile(pattern).matcher(declaration);
        assertTrue(m.find(), "A profile block has no " + what + ":\n" + declaration);
        return m.group(1);
    }

    private static List<String> all(String declaration, String pattern) {
        List<String> out = new ArrayList<>();
        Matcher m = Pattern.compile(pattern).matcher(declaration);
        while (m.find()) out.add(m.group(1));
        return out;
    }

    /**
     * The source with comments and string-literal bodies blanked to spaces, same length as the input.
     *
     * <p>Only used for finding block boundaries. Descriptions and curse strings are prose and several
     * contain parentheses, which would unbalance the depth count if they were left in.
     */
    private static String redacted(String source) {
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

    /** Index of the {@code )} closing the {@code (} at or after {@code from}. */
    private static int matchParen(String code, int from) {
        int open = code.indexOf('(', from);
        assertTrue(open >= 0, "No argument list at offset " + from);
        int depth = 0;
        for (int i = open; i < code.length(); i++) {
            if (code.charAt(i) == '(') depth++;
            if (code.charAt(i) == ')' && --depth == 0) return i;
        }
        throw new IllegalStateException("Unbalanced profile block at offset " + from);
    }
}
