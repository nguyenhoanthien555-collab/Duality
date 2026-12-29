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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Source-text contracts for the redesigned Zero Sabers (Z Saber &amp; ZX Saber).
 * Strips comments before matching so javadoc prose cannot falsely satisfy or fail a rule.
 */
@DisplayName("Zero Saber source contracts")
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
            assertTrue(files.size() >= 10, "expected redesigned saber package classes, found " + files.size());
            return files;
        } catch (IOException e) {
            throw new IllegalStateException("Cannot walk saber package", e);
        }
    }

    @Test
    @DisplayName("registration, secret creative tab gate, and config defaults stay intact")
    void registrationAndConfig() {
        String modItems = read(MAIN.resolve(Path.of("com", "ember", "duality", "registry", "ModItems.java")));
        assertContains(modItems, "ITEMS.register(\"secret_saber\", () -> new com.ember.duality.saber.SecretSaberItem",
                "registered under duality:secret_saber");

        String tab = read(MAIN.resolve(Path.of("com", "ember", "duality", "registry", "ModCreativeTab.java")));
        int gate = tab.indexOf("DualityConfig.saberEnabled() && DualityConfig.saberCreativeTabVisible.get()");
        int entry = tab.indexOf("output.accept(ModItems.SECRET_SABER.get())");
        assertTrue(gate >= 0 && entry > gate, "creative tab entry stays gated");

        String config = read(MAIN.resolve(Path.of("com", "ember", "duality", "registry", "DualityConfig.java")));
        assertContains(config, "B.push(\"saber\")", "saber config section");
        assertContains(config, ".define(\"enabled\", true)", "enabled by default");
        assertContains(config, ".define(\"creative_tab_visible\", false)", "hidden from creative by default");
    }

    @Test
    @DisplayName("element & alignment mystery isolation: no ElementAPI, ReactionManager, Alignment, or projectile")
    void systemIsolation() {
        for (Path path : saberSources()) {
            String code = stripComments(read(path));
            for (String forbidden : new String[]{
                    "ElementAPI", "ElementManager", "ReactionManager", "applyElement",
                    "Alignment", "LightningBolt", "spawnParticle", "Projectile"
            }) {
                assertFalse(code.contains(forbidden),
                        path.getFileName() + " must not reference " + forbidden);
            }
        }
    }

    @Test
    @DisplayName("no slash animations, no AutoGlowingGeoLayer, and no GeoItem.getOrAssignId NBT spam")
    void noSlashAnimationsOrBrokenGlowLayer() {
        for (Path path : saberSources()) {
            String code = stripComments(read(path));
            for (String forbidden : new String[]{
                    "AutoGlowingGeoLayer", "getOrAssignId", "triggerableAnim",
                    "slashClip", "SLASH_", "ANIM_IDLE", "setAndContinue",
                    "SaberBeamProjectile", "SaberAttackState",
                    "SaberComboState", "SaberChargeState", "SaberArc", "SaberTrailRenderer"
            }) {
                assertFalse(code.contains(forbidden),
                        path.getFileName() + " must not reference '" + forbidden + "'");
            }
            assertFalse(java.util.regex.Pattern.compile("\\bSaberCombat\\b").matcher(code).find(),
                    path.getFileName() + " must not reference deleted 'SaberCombat'");
        }
    }

    @Test
    @DisplayName("SecretSaberItem keeps translatable mystery tooltip, attribute modifiers, and swing SFX")
    void itemContracts() {
        String code = stripComments(read(SABER_PACKAGE.resolve("SecretSaberItem.java")));
        assertContains(code, "tooltip.duality.secret_saber.element", "translatable element key");
        assertContains(code, "tooltip.duality.secret_saber.alignment", "translatable alignment key");
        assertContains(code, "tooltip.duality.secret_saber.passive.z", "Z passive key");
        assertContains(code, "tooltip.duality.secret_saber.passive.z.desc", "Z passive desc key");
        assertContains(code, "tooltip.duality.secret_saber.passive.zx", "ZX passive key");
        assertContains(code, "tooltip.duality.secret_saber.passive.zx.desc", "ZX passive desc key");
        assertContains(code, "Component.literal(\"???\")", "element remains ???");
        assertContains(code, "Component.literal(\"????\")", "alignment remains ????");
        assertContains(code, "getAttributeModifiers(EquipmentSlot slot, ItemStack stack)", "per-tier attributes");
        assertContains(code, "ModSounds.SABER_SWING_Z", "Z swing SFX");
        assertContains(code, "ModSounds.SABER_SWING_ZX", "ZX swing SFX");
    }

    @Test
    @DisplayName("renderer guards null stack and uses custom true-additive no-lightmap RenderTypes")
    void rendererContracts() {
        String renderer = stripComments(read(SABER_PACKAGE.resolve(Path.of("client", "SecretSaberItemRenderer.java"))));
        assertContains(renderer, "stack == null || stack.isEmpty()", "null/empty ItemStack guard");
        assertContains(renderer, "SaberRenderTypes.BLADE_CORE_Z", "fullbright Z blade core");
        assertContains(renderer, "SaberRenderTypes.BLADE_CORE_ZX", "fullbright ZX blade core");
        assertContains(renderer, "SaberRenderTypes.BLADE_AURA_Z", "additive Z blade aura");
        assertContains(renderer, "SaberRenderTypes.BLADE_AURA_ZX", "additive ZX blade aura");

        String types = stripComments(read(SABER_PACKAGE.resolve(Path.of("client", "SaberRenderTypes.java"))));
        assertContains(types, "GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE",
                "true alpha-weighted additive blend");
        assertContains(types, "NO_LIGHTMAP", "zero Sampler2 lightmap dependency");
        assertContains(types, "POSITION_COLOR_TEX_SHADER", "unlit texture shader");

        String model = stripComments(read(SABER_PACKAGE.resolve(Path.of("client", "SecretSaberItemModel.java"))));
        assertContains(model, "SaberGeoModelFactory.NAMESPACE", "isolated duality_saber namespace");

        String factory = stripComments(read(SABER_PACKAGE.resolve(Path.of("client", "SaberGeoModelFactory.java"))));
        assertContains(factory, "NAMESPACE = \"duality_saber\"", "factory namespace matches model");
    }

    @Test
    @DisplayName("combat events wire pure-physical passives, SFX, VFX, guards, and full cleanup safely")
    void combatAndVfxContracts() {
        String combat = stripComments(read(SABER_PACKAGE.resolve("SaberCombatEvents.java")));
        assertContains(combat, "ModSounds.SABER_IGNITE", "ignite sound on switch-to");
        assertContains(combat, "ModSounds.SABER_HIT_Z", "Z hit sound");
        assertContains(combat, "ModSounds.SABER_HIT_ZX", "ZX hit sound");
        assertContains(combat, "ModSounds.SABER_CRIT", "crit sound");
        assertContains(combat, "ModSounds.SABER_CLEAVE_Z", "Z Plasma Cleave sound");
        assertContains(combat, "ModSounds.SABER_RUPTURE_ZX", "ZX Zero-Point Rupture sound");
        assertContains(combat, "MobEffects.MOVEMENT_SPEED", "Z Phase Step speed buff");
        assertContains(combat, "AttackEntityEvent", "captures attack strength before vanilla ticker reset");
        assertContains(combat, "ShieldBlockEvent", "ZX Counter Edge shield trigger");
        assertContains(combat, "LivingDeathEvent", "Phase Step trigger and dead-target cleanup");
        assertContains(combat, "EntityLeaveLevelEvent", "server-side target map cleanup");
        assertContains(combat, "event.getLevel().isClientSide", "guards leave-level cleanup to server");
        assertContains(combat, "ServerStoppedEvent", "clears all static maps on server stop");
        assertContains(combat, "PlayerLoggedOutEvent", "cleans per-player tracking state");
        assertContains(combat, "IN_CLEAVE", "re-entrancy guard for cleave bystanders");
        assertContains(combat, "disableShield(true)", "ZX Rupture disables target player shield");
        assertContains(combat, "DualityConfig.saberEnabled()", "respects config master switch");

        String vfx = stripComments(read(SABER_PACKAGE.resolve(Path.of("client", "SaberHitVfxRenderer.java"))));
        assertContains(vfx, "MAX_ACTIVE = 24", "bounded VFX queue");
        assertContains(vfx, "if (ACTIVE.isEmpty()) return;", "zero work when empty");
        assertContains(vfx, "FX_CLEAVE_Z", "Z cleave arc ribbon VFX");
        assertContains(vfx, "FX_RUPTURE_ZX", "ZX rupture fissure + shock ring VFX");
        assertContains(vfx, "public static void clear()", "logout clear hook");

        String addMod = stripComments(read(MAIN.resolve(Path.of("com", "ember", "duality", "loot", "AddItemModifier.java"))));
        assertContains(addMod, "optionalFieldOf(\"saber_tier\", \"\")", "optional saber_tier codec field");
        assertContains(addMod, "SaberTier.fromId(this.saberTier).applyTo(stack)", "applies saber tier when present");
    }

    @Test
    @DisplayName("upgrade recipe checks saberEnabled, copies count 1, requires exact GREEN + ingredients")
    void upgradeRecipeContract() {
        String recipe = stripComments(read(SABER_PACKAGE.resolve("SaberUpgradeRecipe.java")));
        assertContains(recipe, "DualityConfig.saberEnabled()", "respects master switch");
        assertContains(recipe, "Items.ECHO_SHARD, 1", "echo shard cost");
        assertContains(recipe, "Items.NETHERITE_INGOT, 1", "netherite ingot cost");
        assertContains(recipe, "SaberTier.of(weapon) != SaberTier.GREEN", "only GREEN upgrades");
        assertContains(recipe, "weapon.copyWithCount(1)", "copies stack count 1 preserving NBT");
        assertContains(recipe, "SaberTier.BLACK.applyTo(upgraded);", "stamps BLACK tier");

        String serializers = read(MAIN.resolve(Path.of("com", "ember", "duality", "registry", "ModRecipeSerializers.java")));
        assertContains(serializers, "register(\"saber_upgrade\"", "serializer registered");
    }
}
