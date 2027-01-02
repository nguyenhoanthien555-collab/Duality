package com.ember.duality.wardendragon;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies the Wave 16 Warden Dragon multi-part hitbox system (8 anatomical zones with
 * weakpoint/scale multipliers and full-body spatial coverage) and upgraded 3D VFX contracts.
 */
@DisplayName("Warden Dragon multi-part hitboxes and scale/weakpoint multipliers")
class WardenDragonMultiPartTest {

    private static final float EPS = 1.0e-5F;
    private static final Path ENTITY = Path.of("src", "main", "java", "com",
            "ember", "duality", "wardendragon", "WardenDragonEntity.java");
    private static final Path PART = Path.of("src", "main", "java", "com",
            "ember", "duality", "wardendragon", "WardenDragonPart.java");
    private static final Path PRESENTATION = Path.of("src", "main", "java", "com",
            "ember", "duality", "wardendragon", "WardenDragonPresentation.java");
    private static final Path VFX = Path.of("src", "main", "java", "com",
            "ember", "duality", "wardendragon", "client", "WardenDragonVfxRenderer.java");

    @Test
    @DisplayName("All 8 anatomical zones enforce HEAD > BELLY > NECK > WINGS > TAIL_BASE > TAIL_TIP == BACK_PLATES")
    void allEightZonesAndDamagePoiseMultipliersAreOrdered() {
        assertEquals(8, WardenDragonPartZone.values().length);

        assertEquals(1.45F, WardenDragonPartZone.HEAD.damageMultiplier(), EPS);
        assertEquals(1.35F, WardenDragonPartZone.BELLY.damageMultiplier(), EPS);
        assertEquals(1.10F, WardenDragonPartZone.NECK.damageMultiplier(), EPS);
        assertEquals(0.75F, WardenDragonPartZone.WING_L.damageMultiplier(), EPS);
        assertEquals(0.75F, WardenDragonPartZone.WING_R.damageMultiplier(), EPS);
        assertEquals(0.65F, WardenDragonPartZone.TAIL_BASE.damageMultiplier(), EPS);
        assertEquals(0.60F, WardenDragonPartZone.TAIL_TIP.damageMultiplier(), EPS);
        assertEquals(0.60F, WardenDragonPartZone.BACK_PLATES.damageMultiplier(), EPS);

        assertTrue(WardenDragonPartZone.HEAD.damageMultiplier()
                > WardenDragonPartZone.BELLY.damageMultiplier());
        assertTrue(WardenDragonPartZone.BELLY.damageMultiplier()
                > WardenDragonPartZone.NECK.damageMultiplier());
        assertTrue(WardenDragonPartZone.NECK.damageMultiplier()
                > WardenDragonPartZone.WING_L.damageMultiplier());
        assertEquals(WardenDragonPartZone.WING_L.damageMultiplier(),
                WardenDragonPartZone.WING_R.damageMultiplier(), EPS);
        assertTrue(WardenDragonPartZone.WING_L.damageMultiplier()
                > WardenDragonPartZone.TAIL_BASE.damageMultiplier());
        assertTrue(WardenDragonPartZone.TAIL_BASE.damageMultiplier()
                > WardenDragonPartZone.TAIL_TIP.damageMultiplier());
        assertEquals(WardenDragonPartZone.TAIL_TIP.damageMultiplier(),
                WardenDragonPartZone.BACK_PLATES.damageMultiplier(), EPS);

        // Sonic Poise multipliers
        assertEquals(1.40F, WardenDragonPartZone.HEAD.poiseMultiplier(), EPS);
        assertEquals(1.50F, WardenDragonPartZone.BELLY.poiseMultiplier(), EPS);
        assertEquals(1.10F, WardenDragonPartZone.NECK.poiseMultiplier(), EPS);
        assertEquals(0.55F, WardenDragonPartZone.BACK_PLATES.poiseMultiplier(), EPS);
        assertEquals(0.75F, WardenDragonPartZone.WING_L.poiseMultiplier(), EPS);
        assertEquals(0.75F, WardenDragonPartZone.WING_R.poiseMultiplier(), EPS);
        assertEquals(0.60F, WardenDragonPartZone.TAIL_BASE.poiseMultiplier(), EPS);
        assertEquals(0.55F, WardenDragonPartZone.TAIL_TIP.poiseMultiplier(), EPS);

        // Armor tier classification
        assertTrue(WardenDragonPartZone.HEAD.isWeakpoint());
        assertTrue(WardenDragonPartZone.BELLY.isWeakpoint());
        assertFalse(WardenDragonPartZone.NECK.isWeakpoint());
        assertFalse(WardenDragonPartZone.NECK.isArmored());
        assertTrue(WardenDragonPartZone.BACK_PLATES.isArmored());
        assertTrue(WardenDragonPartZone.WING_L.isArmored());
        assertTrue(WardenDragonPartZone.WING_R.isArmored());
        assertTrue(WardenDragonPartZone.TAIL_BASE.isArmored());
        assertTrue(WardenDragonPartZone.TAIL_TIP.isArmored());
    }

    @Test
    @DisplayName("Spatial coverage spans >= 12m length and >= 9m wingspan across all cardinal yaws")
    void spatialCoverageAndCardinalYawRotationMatchSculptedBody() {
        Vec3 base = new Vec3(10.0D, 64.0D, -20.0D);

        for (float yaw : new float[]{0.0F, 90.0F, 180.0F, 270.0F}) {
            Vec3 head = WardenDragonPartZone.HEAD.worldPosition(base, yaw);
            Vec3 tailTip = WardenDragonPartZone.TAIL_TIP.worldPosition(base, yaw);
            Vec3 wingL = WardenDragonPartZone.WING_L.worldPosition(base, yaw);
            Vec3 wingR = WardenDragonPartZone.WING_R.worldPosition(base, yaw);
            Vec3 belly = WardenDragonPartZone.BELLY.worldPosition(base, yaw);
            Vec3 back = WardenDragonPartZone.BACK_PLATES.worldPosition(base, yaw);

            double horizontalLength = Math.hypot(head.x - tailTip.x, head.z - tailTip.z);
            double horizontalWingspan = Math.hypot(wingR.x - wingL.x, wingR.z - wingL.z);

            assertTrue(horizontalLength >= 12.0D,
                    "HEAD-to-TAIL_TIP span must be >= 12m at yaw " + yaw + " (got " + horizontalLength + ")");
            assertEquals(13.6D, horizontalLength, 1.0e-4D);
            assertTrue(horizontalWingspan >= 9.0D,
                    "WING_L-to-WING_R wingspan must be >= 9m at yaw " + yaw + " (got " + horizontalWingspan + ")");
            assertEquals(10.0D, horizontalWingspan, 1.0e-4D);

            // Head must sit in front along directionFromRotation(0, yaw), tail tip behind.
            Vec3 forward = Vec3.directionFromRotation(0.0F, yaw);
            double headDot = (head.x - base.x) * forward.x + (head.z - base.z) * forward.z;
            double tailDot = (tailTip.x - base.x) * forward.x + (tailTip.z - base.z) * forward.z;
            assertEquals(5.8D, headDot, 1.0e-4D, "HEAD forward projection at yaw " + yaw);
            assertEquals(-7.8D, tailDot, 1.0e-4D, "TAIL_TIP rear projection at yaw " + yaw);

            // Belly sits low (melee reachable), dorsal back plates sit high on the 7.4m dragon.
            assertTrue(belly.y < back.y);
            assertEquals(base.y + 0.6D, belly.y, 1.0e-6D);
            assertEquals(base.y + 5.0D, back.y, 1.0e-6D);
        }

        // At yaw 0 (+Z forward), rendered G1 _L is -X and _R is +X.
        Vec3 wingL0 = WardenDragonPartZone.WING_L.worldPosition(Vec3.ZERO, 0.0F);
        Vec3 wingR0 = WardenDragonPartZone.WING_R.worldPosition(Vec3.ZERO, 0.0F);
        assertEquals(-5.0D, wingL0.x, 1.0e-6D);
        assertEquals(5.0D, wingR0.x, 1.0e-6D);
    }

    @Test
    @DisplayName("WardenDragonEntity and WardenDragonPart wire Forge PartEntity multipart hitboxes cleanly")
    void entityAndPartMultipartWiringContract() throws IOException {
        String partSrc = Files.readString(PART, StandardCharsets.UTF_8);
        assertTrue(partSrc.contains("extends PartEntity<WardenDragonEntity>"));
        assertTrue(partSrc.contains("public boolean isPickable()"));
        assertTrue(partSrc.contains("this.getParent().hurtPart(this, source, amount)"));
        assertTrue(partSrc.contains("public boolean shouldBeSaved()"));
        assertTrue(partSrc.contains("return false;"));

        String entitySrc = Files.readString(ENTITY, StandardCharsets.UTF_8);
        assertTrue(entitySrc.contains("private final WardenDragonPart[] subParts;"));
        assertTrue(entitySrc.contains("public void setId(int id)"));
        assertTrue(entitySrc.contains("this.subParts[i].setId(id + i + 1);"));
        assertFalse(entitySrc.contains("ENTITY_COUNTER"),
                "Entity IDs must follow Forge setId override without manually mutating ENTITY_COUNTER");
        assertTrue(entitySrc.contains("public boolean isMultipartEntity()"));
        assertTrue(entitySrc.contains("public PartEntity<?>[] getParts()"));
        assertTrue(entitySrc.contains("this.updatePartPositions();"));
        assertTrue(entitySrc.contains("public boolean hurtPart(WardenDragonPart part, DamageSource source, float amount)"));
        assertTrue(entitySrc.contains("float scaled = amount * zone.damageMultiplier();"));
        assertTrue(entitySrc.contains("zone.poiseMultiplier()"));
        assertTrue(entitySrc.contains("public AABB getBoundingBoxForCulling()"));

        String presentationSrc = Files.readString(PRESENTATION, StandardCharsets.UTF_8);
        assertTrue(presentationSrc.contains("static void onPartHit(WardenDragonEntity dragon, WardenDragonPart part)"));
        assertTrue(presentationSrc.contains("SoundEvents.AMETHYST_BLOCK_CHIME"));
        assertTrue(presentationSrc.contains("SoundEvents.SHIELD_BLOCK"));
    }

    @Test
    @DisplayName("Upgraded 3D VFX renderer defines closed crystal spires, 45m World Break pillar, Core Vent beacon, and LEQUAL depth test")
    void upgradedVfxRendererContract() throws IOException {
        String vfxSrc = Files.readString(VFX, StandardCharsets.UTF_8);
        assertTrue(vfxSrc.contains("drawSculkCrystalEruption("));
        assertTrue(vfxSrc.contains("drawClosedCrystalSpire("));
        assertTrue(vfxSrc.contains("drawCoreVentHeartBeacon("));
        assertTrue(vfxSrc.contains("VfxRayClip.clipVerticalHeight("),
                "World Break pillar height must be ceiling-clipped via VfxRayClip to prevent bleed-through");
        assertTrue(vfxSrc.contains("LEQUAL_DEPTH_TEST"));
        assertFalse(vfxSrc.contains("NO_DEPTH_TEST"), "3D VFX must never bleed through arena walls or clouds");
    }
}
