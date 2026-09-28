package com.ember.duality.saber;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Source-text contracts for the Secret Saber — the house pattern from
 * {@code StaticStateLifecycleTest}: these are things a headless JVM cannot execute (registry
 * wiring, client render hooks, config defaults) but must never silently regress, so the source
 * is pinned by token, comments stripped first so javadoc prose cannot satisfy a contract.
 */
@DisplayName("Secret Saber source contracts")
class SaberSourceContractTest {

    private static final Path MAIN = Path.of("src", "main", "java");
    private static final Path SABER_PACKAGE = MAIN.resolve(Path.of("com", "ember", "duality", "saber"));

    private static String read(Path path) {
        try {
            return Files.readString(path);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read " + path, e);
        }
    }

    /** Source with block and line comments removed, so only code tokens can match. */
    private static String stripComments(String source) {
        String noBlocks = Pattern.compile("/\\*.*?\\*/", Pattern.DOTALL).matcher(source).replaceAll("");
        return Pattern.compile("//.*").matcher(noBlocks).replaceAll("");
    }

    private static void assertContains(String haystack, String needle, String because) {
        assertTrue(haystack.contains(needle), because + " — expected to find: " + needle);
    }

    private static List<Path> saberSources() {
        try (Stream<Path> walk = Files.walk(SABER_PACKAGE)) {
            List<Path> files = new ArrayList<>();
            walk.filter(p -> p.toString().endsWith(".java")).forEach(files::add);
            assertTrue(files.size() >= 12, "the saber package must keep its shape: " + files.size() + " files");
            return files;
        } catch (IOException e) {
            throw new IllegalStateException("Cannot walk saber package", e);
        }
    }

    // ---- Registration and presentation ----

    @Test
    @DisplayName("the saber is a registered item, constructed from its own class")
    void itemRegistration() {
        String modItems = read(MAIN.resolve(Path.of("com", "ember", "duality", "registry", "ModItems.java")));
        assertContains(modItems, "ITEMS.register(\"secret_saber\", () -> new com.ember.duality.saber.SecretSaberItem",
                "the saber must be registered under duality:secret_saber as its own item class");
    }

    @Test
    @DisplayName("creative tab entry is gated behind both the master switch and the visibility flag")
    void creativeTabIsSecret() {
        String tab = read(MAIN.resolve(Path.of("com", "ember", "duality", "registry", "ModCreativeTab.java")));
        int gate = tab.indexOf("DualityConfig.saberEnabled() && DualityConfig.saberCreativeTabVisible.get()");
        int entry = tab.indexOf("output.accept(ModItems.SECRET_SABER.get())");
        assertTrue(gate >= 0, "the saber entry must be gated");
        assertTrue(entry > gate, "the gated accept must come after the gate");
    }

    @Test
    @DisplayName("tooltip keeps the mystery: element ??? and alignment ????")
    void tooltipMystery() {
        String item = read(SABER_PACKAGE.resolve("SecretSaberItem.java"));
        String code = stripComments(item);
        assertContains(code, "Component.literal(\"???\")", "element reads as ???");
        assertContains(code, "Component.literal(\"????\")", "alignment reads as ????");
    }

    // ---- System isolation: pure melee, no elements, no status, no projectiles ----

    @Test
    @DisplayName("no saber source calls into the element or reaction systems")
    void elementSystemIsolation() {
        for (Path path : saberSources()) {
            String code = stripComments(read(path));
            for (String forbidden : new String[]{"ElementAPI", "ElementManager", "ReactionManager", "applyElement"}) {
                assertTrue(!code.contains(forbidden),
                        path.getFileName() + " must not reference " + forbidden
                                + " — the saber's element and alignment stay unresolved");
            }
        }
    }

    /** The one sanctioned projectile: the combo beam. Every other projectile reference is still forbidden. */
    private static final String BEAM_FILE = "SaberBeamProjectile.java";

    @Test
    @DisplayName("the moveset is melee + the combo beam: no status, no lightning, no particle spam, no foreign projectile")
    void meleePlusComboBeamContract() {
        boolean sawBeamFile = false;

        for (Path path : saberSources()) {
            String code = stripComments(read(path));

            // No status / element / particle-spam riders, anywhere in the saber — unchanged from the
            // original pure-melee identity. The slash (and now the beam) is the whole of it.
            for (String forbidden : new String[]{"MobEffect", "LightningBolt", "spawnParticle"}) {
                assertTrue(!code.contains(forbidden),
                        path.getFileName() + " must not reference " + forbidden
                                + " — the identity is the slash and its beam, not status/element riders");
            }

            // Projectiles: the saber may reference exactly one, its own SaberBeamProjectile. The beam's
            // own file is a projectile by design and exempt; every other file may name the beam but must
            // not reach for any other projectile type (arrows, fireballs, thrown tridents, ...).
            if (path.getFileName().toString().equals(BEAM_FILE)) {
                sawBeamFile = true;
                // The beam is a melee payoff at range: its damage must be a player attack, not an
                // element or a bespoke ranged source — vanilla kill credit, armour, balance.
                assertContains(code, "playerAttack",
                        "the combo beam must deal playerAttack damage — it is this player's melee-credit hit at range");
            } else {
                String withoutBeamRef = code.replace("SaberBeamProjectile", "");
                assertTrue(!withoutBeamRef.contains("Projectile"),
                        path.getFileName() + " references a projectile other than the saber's own beam"
                                + " — the combo beam is the only projectile the saber is allowed");
            }
        }

        assertTrue(sawBeamFile, BEAM_FILE + " is missing — the combo beam is part of the moveset contract now");
    }

    @Test
    @DisplayName("the combo beam is registered as duality:saber_beam and bounded by lifetime, range and speed")
    void comboBeamRegisteredAndBounded() {
        String modEntities = read(MAIN.resolve(Path.of("com", "ember", "duality", "registry", "ModEntities.java")));
        assertContains(modEntities, "ENTITY_TYPES.register(\"saber_beam\"",
                "the combo beam must be registered as duality:saber_beam");

        String beam = stripComments(read(SABER_PACKAGE.resolve(BEAM_FILE)));
        assertContains(beam, "SaberRules.BEAM_LIFETIME_TICKS",
                "the beam must expire by the lifetime cap, not linger");
        assertContains(beam, "SaberRules.BEAM_RANGE",
                "the beam must expire by the range cap so it reads as a sword wave, not a ranged weapon");
        assertContains(beam, "SaberRules.BEAM_SPEED",
                "the beam must fly at the configured speed");
        assertContains(beam, "tier().beamColor()",
                "the beam's colour must come from its tier (green for Z, black-purple for ZX)");
    }

    @Test
    @DisplayName("the fifth combo swing fires the beam server-side, then resets the combo")
    void comboFinisherFiresBeam() {
        String combat = stripComments(read(SABER_PACKAGE.resolve("SaberCombat.java")));
        assertContains(combat, "SaberComboState",
                "SaberCombat must track the flurry through SaberComboState");
        assertContains(combat, "combo.registerSwing(now)",
                "every swing performed must advance the combo (not gated on a landed hit)");
        assertContains(combat, "combo.isFinisher()",
                "the beam must be gated on the combo reaching its finisher count");
        assertContains(combat, "new SaberBeamProjectile(",
                "the finisher must spawn the combo beam");
        assertContains(combat, "SaberRules.BEAM_DAMAGE_FRACTION",
                "the beam damage must be 50% of the base slash line, from the single authority");
        assertContains(combat, "combo.resetAfterFinisher()",
                "firing the beam must reset the combo so the sixth swing opens a new one");
        assertContains(combat, "COMBOS.remove(wielder)",
                "the combo record must be pruned on clear (logout/death), like the swing record");
    }

    @Test
    @DisplayName("hold-right-click charges a heavy slash, released server-side on a cooldown")
    void chargedSlashWiring() {
        String item = stripComments(read(SABER_PACKAGE.resolve("SecretSaberItem.java")));
        assertContains(item, "startUsingItem(hand)",
                "right-click must begin charging via startUsingItem");
        assertContains(item, "SaberCombat.releaseCharge(",
                "release must hand the held duration to SaberCombat, server-side");

        String combat = stripComments(read(SABER_PACKAGE.resolve("SaberCombat.java")));
        assertContains(combat, "SaberChargeState.isReleasable(",
                "an incomplete charge must fizzle, not fire");
        assertContains(combat, "SaberRules.CHARGE_COOLDOWN_TICKS",
                "the charged slash must sit on its own cooldown");
        assertContains(combat, "SaberRules.CHARGED_DAMAGE_MULT",
                "the charged slash must deal the heavy multiplier over the base line");
        assertContains(combat, "SaberRules.CHARGED_SWEEP_ARC_DEGREES",
                "the charged slash must sweep the wider charged arc");
        assertContains(combat, "advanceCombo(wielder, weapon, now)",
                "the charged slash must advance the combo (it counts as one swing, per the design)");
    }

    @Test
    @DisplayName("an airborne attack plunges: dive down, then an AoE slam on landing, server-side")
    void plungeWiring() {
        String combat = stripComments(read(SABER_PACKAGE.resolve("SaberCombat.java")));
        assertContains(combat, "!wielder.onGround()",
                "the plunge must trigger only while airborne, ahead of the normal swing path");
        assertContains(combat, "startPlunge(",
                "an airborne attack must begin a plunge instead of a swing");
        assertContains(combat, "SaberRules.PLUNGE_DIVE_SPEED",
                "the plunge must drive the wielder straight down");
        assertContains(combat, "SaberRules.PLUNGE_RADIUS",
                "the slam must deal its AoE by the plunge radius");
        assertContains(combat, "SaberRules.PLUNGE_COOLDOWN_TICKS",
                "the plunge must sit on its own cooldown after it lands");
        assertContains(combat, "PLUNGING.remove(wielder)",
                "the plunge state must be pruned on clear (logout/death)");
    }

    // ---- Damage authority ----

    @Test
    @DisplayName("damage is applied server-side only, through the vanilla player attack source")
    void damageIsServerAuthoritative() {
        String combat = stripComments(read(SABER_PACKAGE.resolve("SaberCombat.java")));
        int clientGuard = combat.indexOf("player.level().isClientSide()");
        int swingStart = combat.indexOf("SWINGS.put(");
        int hurt = combat.indexOf("level.damageSources().playerAttack(wielder)");
        assertTrue(clientGuard >= 0, "the attack path must guard on isClientSide");
        assertTrue(swingStart > clientGuard, "swings are only recorded after the client guard");
        assertTrue(hurt > 0, "damage flows through damageSources().playerAttack — vanilla kill credit, armour, balance");
    }

    @Test
    @DisplayName("the slash packet carries no damage — presentation only, four fields")
    void packetCarriesNoDamage() {
        String packet = stripComments(read(SABER_PACKAGE.resolve("SaberSlashPacket.java")));
        int encodeStart = packet.indexOf("public static void encode(");
        int encodeEnd = packet.indexOf("public static", encodeStart + 1);
        String encodeBody = packet.substring(encodeStart, encodeEnd);

        assertContains(encodeBody, "buf.writeUUID(", "wielder id");
        assertContains(encodeBody, "buf.writeByte(msg.direction.ordinal())", "direction ordinal");
        assertContains(encodeBody, "buf.writeByte(msg.tier.ordinal())", "tier ordinal");
        assertContains(encodeBody, "buf.writeLong(", "start tick");

        long writeCalls = Pattern.compile("buf\\.write").matcher(encodeBody).results().count();
        assertTrue(writeCalls == 4,
                "encode must write exactly four fields (uuid, direction, tier, tick) — found " + writeCalls);
        assertTrue(!encodeBody.contains("damage"), "no damage field ever crosses the wire");
    }

    // ---- Networking and config wiring ----

    @Test
    @DisplayName("both saber packets are registered and the protocol version was bumped")
    void networkRegistration() {
        String network = read(MAIN.resolve(Path.of("com", "ember", "duality", "network", "ModNetwork.java")));
        assertContains(network, "PROTOCOL_VERSION = \"12\"", "protocol version bumped for the plunge-impact packet");
        assertContains(network, "com.ember.duality.saber.SaberSlashPacket.class",
                "the slash packet must be registered on the channel");
        assertContains(network, "com.ember.duality.saber.SaberSwingRequestPacket.class",
                "the air-swing request packet must be registered on the channel");
        assertContains(network, "com.ember.duality.saber.SaberPlungeImpactPacket.class",
                "the plunge-impact packet must be registered on the channel");
    }

    @Test
    @DisplayName("a swing at empty air ignites the blade: client reports, server decides")
    void airSwingsIgniteTheBlade() {
        // The client half: LeftClickEmpty is the only signal vanilla produces for a click that
        // resolves to nothing, and it never leaves the client — so the report must be sent from
        // here, filtered to saber wielders so every punch-air with any other item costs nothing.
        String events = stripComments(read(SABER_PACKAGE.resolve(Path.of("client", "SaberClientEvents.java"))));
        assertContains(events, "PlayerInteractEvent.LeftClickEmpty", "the client hook is the empty-click event");
        assertContains(events, "SaberCombat.held(player).isEmpty()", "a request is only worth the wire when holding the saber");
        assertContains(events, "ModNetwork.CHANNEL.sendToServer(new SaberSwingRequestPacket())",
                "the air swing rides the request packet to the server");

        // The wire half: the payload is empty because it carries no authority — the handler may
        // not read a single rule off the packet, only resolve the sender.
        String request = stripComments(read(SABER_PACKAGE.resolve("SaberSwingRequestPacket.java")));
        assertContains(request, "SaberCombat.beginSwing(player)",
                "the request funnels into the same begin as the entity-hit half");

        // The server half: both triggers converge on one begin, so cadence and presentation can
        // never diverge between a hit and a miss.
        String combat = stripComments(read(SABER_PACKAGE.resolve("SaberCombat.java")));
        int onAttackBegin = combat.indexOf("beginSwing(server)");
        int beginDecl = combat.indexOf("public static void beginSwing(ServerPlayer wielder)");
        int cadence = combat.indexOf("current.nextSwingAllowedAt()");
        assertTrue(onAttackBegin >= 0 && beginDecl > onAttackBegin,
                "the entity-hit trigger must call the shared begin");
        assertTrue(cadence > beginDecl,
                "the cadence law lives inside the shared begin — a request packet cannot bypass it");
    }

    @Test
    @DisplayName("config: saber section ships enabled, hidden from creative, damage from SaberRules")
    void configDefaults() {
        String config = read(MAIN.resolve(Path.of("com", "ember", "duality", "registry", "DualityConfig.java")));
        assertContains(config, "B.push(\"saber\")", "the saber has its own config section");
        assertContains(config, ".define(\"enabled\", true)", "the saber ships live");
        assertContains(config, ".define(\"creative_tab_visible\", false)", "hidden from creative by default");
        assertContains(config, ".defineInRange(\"bonus_damage\", com.ember.duality.saber.SaberRules.BONUS_DAMAGE, 0.0, 100.0)",
                "bonus damage defaults to the SaberRules authority");
        assertContains(config, "return saberEnabled == null || saberEnabled.get()",
                "an unloaded config never disarms a found saber");
    }

    @Test
    @DisplayName("sounds: slash and impact are registered sound events")
    void soundRegistration() {
        String sounds = read(MAIN.resolve(Path.of("com", "ember", "duality", "registry", "ModSounds.java")));
        assertContains(sounds, "SABER_SLASH = register(\"saber_slash\")", "slash sound");
        assertContains(sounds, "SABER_IMPACT = register(\"saber_impact\")", "impact sound");
    }

    // ---- Lifecycle and performance hygiene ----

    @Test
    @DisplayName("logout clears both ends of the swing state")
    void logoutClearsState() {
        String combat = stripComments(read(SABER_PACKAGE.resolve("SaberCombat.java")));
        assertContains(combat, "PlayerLoggedOutEvent", "the server listens for logout");
        assertContains(combat, "SWINGS.remove(", "a logging-out wielder's swing state is dropped");

        String rendererManager = read(MAIN.resolve(Path.of("com", "ember", "duality", "client", "RendererManager.java")));
        assertContains(rendererManager, "SaberTrailRenderer.clear()",
                "client logout must clear the trail — no ghost ribbons into the next world");
    }

    @Test
    @DisplayName("trail history is bounded and pruned, and idle frames do no work")
    void trailHygiene() {
        String trail = stripComments(read(SABER_PACKAGE.resolve(Path.of("client", "SaberTrailRenderer.java"))));
        assertContains(trail, "public static final int MAX_ACTIVE = 16;", "live slashes are hard-capped");
        assertContains(trail, "if (ACTIVE.size() >= MAX_ACTIVE)", "the cap is enforced on append");
        assertContains(trail, "ACTIVE.removeIf(", "expired slashes are pruned during render");
        assertContains(trail, "if (ACTIVE.isEmpty()) return;", "an idle frame costs one empty check, nothing else");
        assertContains(trail, "public static final int FADE_TICKS = 3;", "the fade tail is fixed and short");
    }

    @Test
    @DisplayName("server swing state is pruned every tick, never leaked")
    void serverSwingHygiene() {
        String combat = stripComments(read(SABER_PACKAGE.resolve("SaberCombat.java")));
        assertContains(combat, "if (SWINGS.isEmpty()) return;", "the tick handler early-outs when idle");
        assertContains(combat, "it.remove();", "finished or ownerless swings are pruned from SWINGS");

        // The hit set lives on the swing record, not in a parallel static table keyed by start tick:
        // two wielders swinging on the same game tick keep separate sets, and the set is freed with the
        // swing when SWINGS prunes it. No standalone hit-set map to leak.
        assertTrue(!combat.contains("HIT_SETS"),
                "there is no parallel static hit-set map — per-swing hits live on SaberAttackState");
        assertContains(combat, "swing.markHit(target.getUUID())", "a landed slash is recorded on the swing itself");

        String state = stripComments(read(SABER_PACKAGE.resolve("SaberAttackState.java")));
        assertContains(state, "public boolean hasHit(", "the swing answers whether it already hit a target");
        assertContains(state, "public void markHit(", "the swing records its own hits");
    }

    // ---- The held slash clips ----

    @Test
    @DisplayName("the held mesh plays the swing: four triggerable clips, hard-cut at rest")
    void heldClipsAreTriggerable() {
        String item = stripComments(read(SABER_PACKAGE.resolve("SecretSaberItem.java")));
        assertContains(item, "new AnimationController<>(this, \"main\", 0,",
                "transition 0 — every clip opens and closes at rest, and the strike must land on the"
                        + " trigger tick rather than smearing in over a blend");
        assertContains(item, ".triggerableAnim(slashClip(direction), RawAnimation.begin().thenPlay(slashClip(direction)))",
                "one triggerable verb per swing direction, spelled by the one helper both sides share");
        assertContains(item, "GeoItem.getOrAssignId(stack, serverLevel)",
                "per-stack GeckoLib ids, assigned server-side, so distinct sabers never share a controller");
    }

    @Test
    @DisplayName("the slash packet drives both halves of the rendering — ribbon and held mesh")
    void packetTriggersTheHeldClip() {
        String packet = stripComments(read(SABER_PACKAGE.resolve("SaberSlashPacket.java")));
        assertContains(packet, "SaberHeldAnimation.onSwing(msg)",
                "the held clip triggers from the same packet the ribbon does — one wire message, one clock");

        String trigger = stripComments(read(SABER_PACKAGE.resolve(Path.of("client", "SaberHeldAnimation.java"))));
        assertContains(trigger, "getManagerForId(GeoItem.getId(stack))",
                "the trigger resolves the same per-stack animation manager the renderer keys on");
        assertContains(trigger, ".tryTriggerAnimation(\"main\", SecretSaberItem.slashClip(packet.direction()))",
                "the trigger fires the direction's clip on the main controller, and nothing else");
    }

    // ---- The upgrade recipe ----

    @Test
    @DisplayName("the black upgrade demands the green saber and exact ingredients, and copies the stack")
    void upgradeRecipeContract() {
        String recipe = stripComments(read(SABER_PACKAGE.resolve("SaberUpgradeRecipe.java")));
        assertContains(recipe, "Items.ECHO_SHARD, 1, Items.NETHERITE_INGOT, 1",
                "echo shard + netherite ingot — an endgame act, not progression currency");
        assertContains(recipe, "if (SaberTier.of(weapon) != SaberTier.GREEN) return ItemStack.EMPTY;",
                "only the green saber can upgrade; nothing sits above BLACK");
        assertContains(recipe, "ItemStack upgraded = weapon.copy();", "the upgraded stack keeps its identity");
        assertContains(recipe, "SaberTier.BLACK.applyTo(upgraded);", "the result is the black tier of the same weapon");

        String serializers = read(MAIN.resolve(Path.of("com", "ember", "duality", "registry", "ModRecipeSerializers.java")));
        assertContains(serializers, "register(\"saber_upgrade\"", "the serializer is registered under duality:saber_upgrade");
    }
}
