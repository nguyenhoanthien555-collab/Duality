package com.ember.duality.trident;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Phase 2.19 source contract for Emberheart's minimal, canonical Fire application. */
@DisplayName("Emberheart Fire Aspect behavior (Phase 2.19)")
class FireTridentAspectBehaviorTest {

    private static final Path SRC = Path.of("src", "main", "java", "com", "ember", "duality");
    private static final Path FIRE = SRC.resolve("trident/FireTridentAspectBehavior.java");
    private static final Path INTERFACE = SRC.resolve("trident/TridentAspectBehavior.java");
    private static final Path EVENTS = SRC.resolve("trident/PrimordialTridentEvents.java");
    private static final Path ITEM = SRC.resolve("trident/PrimordialTridentItem.java");
    private static final Path ENTITY = SRC.resolve("trident/TridentStrikeEntity.java");

    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    private static int occurrences(String source, String token) {
        int count = 0;
        for (int offset = 0; (offset = source.indexOf(token, offset)) >= 0; offset += token.length()) {
            count++;
        }
        return count;
    }

    @Test
    @DisplayName("Fire is a singleton, hit-only behavior with stable application constants")
    void singletonHitOnlyBehaviorHasStableConstants() throws IOException {
        String src = read(FIRE);
        assertTrue(src.contains("public static final FireTridentAspectBehavior INSTANCE"));
        assertTrue(src.contains("private FireTridentAspectBehavior() {}"));
        assertEquals(2, occurrences(src, "void onHit("), "Fire exposes onHit(owner, target) and Awakened overload");
        assertFalse(src.contains("onSoakSecond("), "Fire must not invent timed soak behavior");
        assertFalse(src.contains("soakKey("), "Fire must opt out through the interface default");
        assertTrue(src.contains("public static final int FIRE_INTENSITY = 1;"));
        assertTrue(src.contains("public static final int FIRE_DURATION_TICKS = 100;"));
        assertTrue(src.contains("\"primordial_trident_fire\""), "ability attribution ID must be stable");
    }

    @Test
    @DisplayName("each Fire hit makes an attributed canonical Element application and triggers Molten Impale on 3rd hit")
    void hitMakesOneAttributedFireApplication() throws IOException {
        String src = read(FIRE);
        assertTrue(Pattern.compile("ElementAPI\\.apply\\(ElementApplication\\.fromAbility\\(\\s*"
                        + "target,\\s*ElementIds\\.FIRE,\\s*awakened \\? 2 : FIRE_INTENSITY,\\s*"
                        + "awakened \\? 140 : FIRE_DURATION_TICKS,\\s*owner,\\s*FIRE_TRIDENT_ABILITY_ID\\)\\);")
                .matcher(src).find(), "Fire must flow through ElementApplication and ElementAPI");
        assertTrue(src.contains("triggerMoltenImpale"), "v3.0.0: Fire must include Molten Impale");
        assertTrue(src.contains("DualityDamageTypes.through("), "Molten Impale must bypass i-frames");
        assertTrue(src.contains("MOLTEN_DAMAGE = 5.0f"), "Molten Impale must deal +5.0 Fire damage");
        assertTrue(src.contains("MOLTEN_RADIUS = 2.5D"), "Molten Impale ignite radius must be 2.5 blocks");
    }

    @Test
    @DisplayName("Emberheart uses WeaponTargeting for Molten Impale splash and never spawns LightningBolt")
    void behaviorContainsNoParallelGameplaySystem() throws IOException {
        String src = read(FIRE);
        assertTrue(src.contains("EclipseBladeItem.isDetonatableTarget"), "Molten Impale must guard friendly fire");
        assertTrue(src.contains("TridentImpactVfxPacket.STYLE_FIRE"), "Molten Impale must send Fire 3D VFX");
        for (String forbidden : new String[] {
                "ElementStorage", "ElementManager", "ReactionManager", "ReactionExecutor", "LightningBolt"
        }) {
            assertFalse(src.contains(forbidden), "canonical systems must retain ownership; found " + forbidden);
        }
    }

    @Test
    @DisplayName("the shared callers dispatch one server-owned callback per validated hit")
    void sharedCallersDispatchExactlyOnce() throws IOException {
        String item = read(ITEM);
        String entity = read(ENTITY);
        assertEquals(1, occurrences(item, ".onHit(player, target, awakened);"), "melee dispatch must occur once");
        assertTrue(Pattern.compile("if \\(!target\\.level\\(\\)\\.isClientSide\\s*"
                        + "&& attacker instanceof ServerPlayer player\\s*"
                        + "&& target\\.isAlive\\(\\)")
                .matcher(item).find(), "melee dispatch must remain server/player/alive gated");
        assertEquals(1, occurrences(entity, "behavior.onHit(player, living, awakened);"),
                "projectile dispatch must occur once");
        Matcher damage = Pattern.compile("if \\(target\\.hurt\\(source, damage\\)\\) \\{([\\s\\S]*?)"
                        + "setDeltaMovement\\(")
                .matcher(entity);
        assertTrue(damage.find(), "projectile success branch must be present");
        assertTrue(damage.group(1).contains("behavior.onHit(player, living, awakened);"),
                "projectile behavior must run only after damage succeeds");
    }

    @Test
    @DisplayName("returning tridents cannot deal another Aspect hit")
    void returningCollisionRemainsDisabled() throws IOException {
        String src = read(ENTITY);
        assertTrue(Pattern.compile("protected EntityHitResult findHitEntity\\(Vec3 from, Vec3 to\\) \\{\\s*"
                        + "return getState\\(\\) == State\\.FLYING \\? "
                        + "super\\.findHitEntity\\(from, to\\) : null;")
                .matcher(src).find(), "only outbound FLYING state may acquire an entity hit");
    }

    @Test
    @DisplayName("hit-only behaviors are skipped before the timed-state data lookup")
    void nullTimedStateKeyIsGuarded() throws IOException {
        String contract = read(INTERFACE);
        String events = read(EVENTS);
        assertTrue(Pattern.compile("@Nullable\\s*default String soakKey\\(\\) \\{\\s*return null;")
                .matcher(contract).find(), "timed state must be optional and null by default");
        assertTrue(srcIndex(events, "String soakKey = behavior.soakKey();")
                        < srcIndex(events, "entity.getPersistentData().contains(soakKey)"),
                "the key must be read before persistent data");
        assertTrue(srcIndex(events, "if (soakKey == null) continue;")
                        < srcIndex(events, "entity.getPersistentData().contains(soakKey)"),
                "hit-only Fire must exit before persistent-data lookup");
    }

    private static int srcIndex(String source, String token) {
        int index = source.indexOf(token);
        assertTrue(index >= 0, "missing source contract token: " + token);
        return index;
    }
}
