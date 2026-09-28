package com.ember.duality.trident;

import com.ember.duality.trident.client.TridentGeoModelFactory;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 2.9 — the vanilla whole-weapon throw contract. This inverts the Phase 2.65 head-only
 * deployment model this suite used to prove. There is no detachable head, no {@code Deployed}/
 * {@code StrikeId} tether, no shaft-swap render, and no reassembly flourish. The trident now fights
 * like a vanilla Minecraft trident: HOLD → CHARGE → THROW (the <em>entire</em> weapon leaves the
 * hand) → flies as one body → IMPACT → <em>always returns</em> (loyal by design) and is caught the
 * vanilla way, so exactly one stack comes home.
 *
 * <p>What this suite can prove is the <em>wiring and the delivery</em>, not the live render: the
 * item and entity classes cannot be loaded in a plain unit test (they throw {@code Not bootstrapped}
 * — the same wall {@link TridentAssetIntegrityTest} and the Aethernox wiring suite hit), and a live
 * render/lifecycle needs a running game (proven instead by the {@code TridentGameTests} on a live
 * server). So the render/throw/return wiring is pinned against the source that GeckoLib and the
 * throw path actually consume, and the full geo is validated as the intact locked rig.
 *
 * <p>The Phase 2.65 head and shaft subset geos are <em>retained on disk</em> (Phase 2.9 §22 — assets
 * are not deleted merely because they are unused), so this suite also proves they are still intact
 * and, crucially, that no render code references them any longer.
 */
@DisplayName("Primordial Trident vanilla whole-weapon throw (Phase 2.9)")
class TridentWholeThrowTest {

    private static final Path ASSETS = Path.of("src", "main", "resources", "assets");
    private static final Path GEO_DIR =
            ASSETS.resolve(TridentGeoModelFactory.NAMESPACE).resolve("geo/entity");
    private static final Path FULL_GEO = GEO_DIR.resolve("primordial_trident.geo.json");
    private static final Path HEAD_GEO = GEO_DIR.resolve("primordial_trident_head.geo.json");
    private static final Path SHAFT_GEO = GEO_DIR.resolve("primordial_trident_shaft.geo.json");

    private static final Path SRC = Path.of("src", "main", "java", "com", "ember", "duality", "trident");
    private static final Path STRIKE_MODEL = SRC.resolve("client/TridentStrikeModel.java");
    private static final Path ITEM_MODEL = SRC.resolve("client/PrimordialTridentItemModel.java");
    private static final Path ITEM = SRC.resolve("PrimordialTridentItem.java");
    private static final Path ENTITY = SRC.resolve("TridentStrikeEntity.java");

    /** The one locked rig, all eleven bones — the whole weapon the strike now flies. */
    private static final Set<String> LOCKED_RIG = Set.of(
            "ROOT", "SHAFT", "POMMEL", "CORE", "HEAD", "PRONG_L", "PRONG_C", "PRONG_R",
            "PRONG_L_TIP", "PRONG_C_TIP", "PRONG_R_TIP");

    private static JsonObject parse(Path path) throws IOException {
        try (var reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private static String read(Path path) throws IOException {
        return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
    }

    private static JsonObject geometry(JsonObject geo) {
        return geo.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
    }

    private static Set<String> boneNames(JsonObject geo) {
        Set<String> names = new TreeSet<>();
        for (JsonElement bone : geometry(geo).getAsJsonArray("bones")) {
            names.add(bone.getAsJsonObject().get("name").getAsString());
        }
        return names;
    }

    // ----------------------------------------------------------------------------------------------------
    // Render: both renderers show the whole weapon — the full geo, never a head or shaft subset.
    // ----------------------------------------------------------------------------------------------------

    /**
     * The geo sub-path both models must resolve: the production full-weapon geo. Phase 2.16 promoted
     * the verified Phase 2.13 candidate to the production path and removed the Phase 2.14 preview
     * seam, so the models name the production sub-path directly and must never reference the seam or
     * the scratch candidate location again.
     */
    private static final String PRODUCTION_GEO_SUB_PATH = "primordial_trident";

    @Test
    @DisplayName("(1) the strike model renders the full weapon geo, never the head or shaft subset")
    void strikeModelRendersTheWholeWeapon() throws IOException {
        String src = read(STRIKE_MODEL);
        assertTrue(Pattern.compile(
                        "super\\(\\s*ResourceLocation\\.fromNamespaceAndPath\\(\\s*"
                                + "TridentGeoModelFactory\\.NAMESPACE,\\s*"
                                + "\"" + PRODUCTION_GEO_SUB_PATH + "\"\\)")
                        .matcher(src).find(),
                "the strike model must resolve the full primordial_trident geo directly "
                        + "(the whole weapon flies)");
        assertFalse(src.contains("TridentCandidatePreview"),
                "the Phase 2.14 candidate-preview seam was removed in Phase 2.16 — the strike model "
                        + "must not route the geo sub-path through it");
        assertFalse(src.contains("primordial_trident_candidate"),
                "the strike model must resolve the production geo, never the scratch candidate "
                        + "resource location");
        assertFalse(src.contains("\"primordial_trident_head\""),
                "the thrown weapon is the whole trident — it must not render the head-only subset");
        assertFalse(src.contains("\"primordial_trident_shaft\""),
                "the thrown weapon is the whole trident — it must not render the shaft-only subset");
        assertTrue(src.contains("withAltAnimations"), "the whole weapon keeps the shared animation set");
    }

    @Test
    @DisplayName("(2) the held item model is the full geo with no per-stack shaft-swap")
    void heldItemModelHasNoShaftSwap() throws IOException {
        String src = read(ITEM_MODEL);
        assertTrue(Pattern.compile(
                        "super\\(\\s*ResourceLocation\\.fromNamespaceAndPath\\(\\s*"
                                + "TridentGeoModelFactory\\.NAMESPACE,\\s*"
                                + "\"" + PRODUCTION_GEO_SUB_PATH + "\"\\)")
                        .matcher(src).find(),
                "the held item must resolve the full primordial_trident geo directly");
        assertFalse(src.contains("TridentCandidatePreview"),
                "the Phase 2.14 candidate-preview seam was removed in Phase 2.16 — the held model "
                        + "must not route the geo sub-path through it");
        assertFalse(src.contains("primordial_trident_candidate"),
                "the held item must resolve the production geo, never the scratch candidate "
                        + "resource location");
        // Phase 3.2: getModelResource is the per-Aspect SILHOUETTE seam (the same shape of
        // seam as getTextureResource below — identity is the aspect, resolved per item). The
        // old blanket ban was the Phase 2.16 contract; what stays banned is keying the model
        // off deploy state or rendering a weapon subset.
        assertTrue(src.contains("getModelResource"),
                "the per-Aspect silhouette seam is retained — identity is the aspect's geo");
        assertFalse(Pattern.compile("getModelResource[\\s\\S]{0,400}isDeployed").matcher(src).find(),
                "the model override must not key off any deploy flag — there is no deploy state "
                        + "anymore");
        assertFalse(src.contains("primordial_trident_shaft"),
                "the held item must never render the shaft-only subset");
        assertTrue(src.contains("getTextureResource"),
                "the per-Aspect texture seam is retained — identity is still the texture");
    }

    @Test
    @DisplayName("(2b) both Aspect model ids resolve GeckoLib's baked-model key format")
    void aspectModelIdsUseTheBakedMapKeyFormat() throws IOException {
        // GeckoLib keys its baked-model map by the full resource path the ResourceManager
        // listed (geo/entity/<name>.geo.json), and DefaultedGeoModel.buildFormattedModelPath
        // is what produces that key for the neutral base geo. The per-Aspect overrides used
        // to return a bare <namespace>:primordial_trident_<aspect> id — a miss on the map and
        // a GeckoLibException "Unable to find model" at the first GUI render (the 2026-09-13
        // creative-tab crash on water_trident). Both overrides must format through the same
        // path builder, so an Aspect id and the neutral id can never diverge in format again.
        for (Path model : new Path[] {STRIKE_MODEL, ITEM_MODEL}) {
            String src = read(model);
            assertTrue(Pattern.compile(
                            "return buildFormattedModelPath\\(ResourceLocation\\.fromNamespaceAndPath\\(")
                            .matcher(src).find(),
                    model.getFileName() + " must format the Aspect geo id through "
                            + "buildFormattedModelPath — a bare id misses GeckoLib's baked-model "
                            + "map (geo/entity/<name>.geo.json) and crashes the first render");
        }
    }

    // ----------------------------------------------------------------------------------------------------
    // Throw: the whole weapon leaves the hand exactly as vanilla, and no deploy layer survives.
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("(3) releaseUsing throws the whole weapon out of the hand, guarded like vanilla")
    void releaseThrowsTheWholeWeapon() throws IOException {
        String src = read(ITEM);
        assertTrue(src.contains("new TridentStrikeEntity(level, player, stack)"),
                "the throw must spawn the weapon's own body as a TridentStrikeEntity");
        assertTrue(Pattern.compile("if \\(!player\\.getAbilities\\(\\)\\.instabuild\\) \\{\\s*"
                        + "player\\.getInventory\\(\\)\\.removeItem\\(stack\\);")
                        .matcher(src).find(),
                "the whole weapon must leave the hand in survival (removeItem), exactly as vanilla "
                        + "TridentItem.releaseUsing — kept in creative");
    }

    @Test
    @DisplayName("(4) the deploy layer is gone — no isDeployed/markDeployed/clearDeployed, no gate")
    void deployLayerIsGone() throws IOException {
        String src = read(ITEM);
        for (String symbol : new String[] {
                "isDeployed", "markDeployed", "clearDeployed", "TAG_DEPLOYED", "TAG_STRIKE_ID",
                "getStrikeId"}) {
            assertFalse(src.contains(symbol),
                    "the head-only deploy layer must be fully removed; found leftover: " + symbol);
        }
        assertFalse(src.contains("StrikeId"),
                "the strike-id tether must be gone — the whole weapon flies, nothing is tethered");
    }

    // ----------------------------------------------------------------------------------------------------
    // Return: the vanilla catch is inherited (no tryPickup→false); owner-gone drops exactly one item.
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("(5) the entity state machine is exactly FLYING/RETURNING — no REASSEMBLING, no arrive()")
    void stateMachineIsFlyingAndReturningOnly() throws IOException {
        String src = read(ENTITY);
        assertTrue(src.contains("enum State { FLYING, RETURNING }"),
                "the state enum must be exactly the two vanilla-flight states");
        // The reassembly state/flourish is gone. Forbid the CODE forms, not the bare word — the
        // persistence read carries a comment explaining that an old save's removed REASSEMBLING state
        // clamps to RETURNING, and that backward-compat documentation must be allowed to name it.
        for (String reassemblyCode : new String[] {
                "State.REASSEMBLING", "TRIGGER_REASSEMBLE", "emitReassemble(",
                "REASSEMBLING_TICKS", "reassemblingTicks"}) {
            assertFalse(src.contains(reassemblyCode),
                    "the reassembly code path must be gone; found leftover: " + reassemblyCode);
        }
        assertFalse(src.contains("arrive("),
                "there is no separate arrival hand-off — the inherited vanilla catch collects it");
        assertFalse(src.contains("clearOwnerDeployFlag"),
                "there is no deploy flag on the wielder to clear anymore");
    }

    @Test
    @DisplayName("(6) the flying weapon is caught by inherited vanilla pickup — no tryPickup→false override")
    void catchIsInheritedVanilla() throws IOException {
        String src = read(ENTITY);
        assertFalse(src.contains("boolean tryPickup("),
                "the weapon must be collectable on return — overriding tryPickup to false would break "
                        + "the vanilla loyalty catch that hands the one stack back");
        assertFalse(src.contains("getInventory().add"),
                "the entity must not hand-roll its own inventory insert — the inherited "
                        + "ThrownTrident.tryPickup/playerTouch is the single catch path");
        assertTrue(src.contains("return this.tridentStack.copy();"),
                "getPickupItem must hand back the real wielder's stack the catch (and the drop) uses");
    }

    @Test
    @DisplayName("(7) an unclaimed flight drops exactly one recoverable item, guarded on pickup==ALLOWED")
    void ownerGoneDropsExactlyOne() throws IOException {
        String src = read(ENTITY);
        assertTrue(src.contains("private void endStrike()"),
                "the owner-gone path must terminate the flight through endStrike()");
        assertTrue(Pattern.compile("if \\(!level\\(\\)\\.isClientSide && this\\.pickup == "
                        + "AbstractArrow\\.Pickup\\.ALLOWED\\) \\{\\s*"
                        + "spawnAtLocation\\(getPickupItem\\(\\), 0\\.1F\\);")
                        .matcher(src).find(),
                "endStrike must drop exactly one recoverable item, and only for an ALLOWED (survival) "
                        + "throw — a creative throw (CREATIVE_ONLY) keeps its copy and drops nothing");
        assertTrue(src.contains("discard();"),
                "endStrike must vanish the entity after the drop decision");
    }

    // ----------------------------------------------------------------------------------------------------
    // GeckoLib 4.8 trigger contract: every triggerAnim the flight state machine fires must be
    // registered on the controller, naming a shipped clip. GeckoLib 4.8's tryTriggerAnimation returns
    // false for an unregistered triggerable with no log — a lost registration here means the one-shot
    // beat silently never plays again, which is exactly how the DETACH/IMPACT/RETURN beats were once
    // lost. PLAYED_BY_ENTITY in TridentAssetIntegrityTest only proves the clips ship; THIS proves they
    // are wired.
    // ----------------------------------------------------------------------------------------------------

    private static final Path ANIM_JSON =
            ASSETS.resolve("duality/animations/entity/primordial_trident.animation.json");

    @Test
    @DisplayName("(wiring) every triggerAnim verb is registered verb->clip and its clip ships")
    void everyTriggerAnimIsRegisteredAndShipsItsClip() throws IOException {
        JsonObject animations = parse(ANIM_JSON).getAsJsonObject("animations");
        String src = read(ENTITY);
        String[][] verbs = {
                {"TRIGGER_DETACH", "ANIM_DETACH", "DETACH"},
                {"TRIGGER_IMPACT", "ANIM_IMPACT", "IMPACT"},
                {"TRIGGER_RETURN", "ANIM_RETURN", "RETURN"},
        };
        for (String[] verb : verbs) {
            String constant = verb[0];
            String anim = verb[1];
            String clip = verb[2];
            assertTrue(Pattern.compile("triggerableAnim\\(" + constant + ",\\s*" + anim + "\\)")
                            .matcher(src).find(),
                    constant + " must be registered on the main controller as " + anim
                            + " — GeckoLib 4.8 silently no-ops a triggerAnim for an unregistered "
                            + "triggerable, so an unregistered beat plays nothing, ever");
            assertTrue(Pattern.compile(anim + "\\s*=\\s*RawAnimation\\.begin\\(\\)\\.thenPlay\\(\""
                            + clip + "\"\\)").matcher(src).find(),
                    anim + " must name the shipped clip " + clip);
            assertTrue(animations.has(clip),
                    clip + " is wired by the strike entity but missing from the animation file");
        }
    }

    // ----------------------------------------------------------------------------------------------------
    // The full production rig is intact — the whole weapon the strike flies is the eleven-bone
    // Phase 2.16 production mesh (the promoted Phase 2.13 candidate).
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("(8) the full geo is still the intact eleven-bone locked rig")
    void fullGeoIsTheLockedElevenBoneRig() throws IOException {
        assertTrue(Files.isRegularFile(FULL_GEO), "missing " + FULL_GEO.toAbsolutePath());
        JsonObject geo = parse(FULL_GEO);
        assertEquals("geometry.primordial_trident",
                geometry(geo).getAsJsonObject("description").get("identifier").getAsString(),
                "the strike now flies the full weapon, so its geo must be the whole-weapon identifier");
        assertEquals(new TreeSet<>(LOCKED_RIG), boneNames(geo),
                "the flown weapon must be the complete eleven-bone rig — shaft and pommel included");
    }

    // ----------------------------------------------------------------------------------------------------
    // Retained-but-unused (§22): the head and shaft subset geos survive on disk, referenced by no code.
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("(retained) the head/shaft subset geos are kept on disk but wired to nothing")
    void retainedSubsetGeosSurviveButAreUnreferenced() throws IOException {
        assertTrue(Files.isRegularFile(HEAD_GEO),
                "the head subset geo must be retained on disk (§22 — assets are not deleted for disuse)");
        assertTrue(Files.isRegularFile(SHAFT_GEO),
                "the shaft subset geo must be retained on disk (§22 — assets are not deleted for disuse)");
        assertEquals("geometry.primordial_trident_head",
                geometry(parse(HEAD_GEO)).getAsJsonObject("description").get("identifier").getAsString());
        assertEquals("geometry.primordial_trident_shaft",
                geometry(parse(SHAFT_GEO)).getAsJsonObject("description").get("identifier").getAsString());
        // The only code that used to name the subsets was the two client models; both now resolve the
        // full geo, so the retained subsets are genuinely unreferenced by any render path.
        for (Path model : new Path[] {STRIKE_MODEL, ITEM_MODEL}) {
            String src = read(model);
            assertFalse(src.contains("primordial_trident_head"),
                    model + " must not reference the retained head subset");
            assertFalse(src.contains("primordial_trident_shaft"),
                    model + " must not reference the retained shaft subset");
        }
    }
}
