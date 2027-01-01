package com.ember.duality.entity.mob;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class V4MobSkillExpansionTest {

    @Test
    void allSevenWispVariantsHaveUniqueSignatureSkillsAndVfxKinds() {
        Set<String> names = new HashSet<>();
        Set<Byte> kinds = new HashSet<>();
        for (int v = 0; v < ElementalWispEntity.VARIANT_COUNT; v++) {
            String name = ElementalWispSignatureSkills.signatureName(v);
            byte kind = ElementalWispSignatureSkills.signatureVfxKind(v);
            assertNotNull(name);
            assertFalse(name.isBlank());
            assertTrue(names.add(name), "Duplicate Wisp signature name for variant " + v);
            assertTrue(kinds.add(kind), "Duplicate Wisp signature VFX kind for variant " + v);
        }
        assertEquals(7, names.size());
        assertEquals(7, kinds.size());
    }

    @Test
    void fireWispCinderRingHasSafeCenterAndOuterCutoff() {
        assertFalse(ElementalWispSignatureSkills.isInFireRingAnnulus(0.5));
        assertFalse(ElementalWispSignatureSkills.isInFireRingAnnulus(1.0));
        assertTrue(ElementalWispSignatureSkills.isInFireRingAnnulus(2.5));
        assertTrue(ElementalWispSignatureSkills.isInFireRingAnnulus(3.5));
        assertFalse(ElementalWispSignatureSkills.isInFireRingAnnulus(4.5));
    }

    @Test
    void v4MobVfxPacketRoundTripsAllNewSkillAndHazardKinds() {
        for (byte kind = V4MobVfxPacket.KIND_WISP_FIRE_RING; kind <= V4MobVfxPacket.KIND_WD_CRYSTAL_SHARD; kind++) {
            V4MobVfxPacket out = new V4MobVfxPacket(kind, 1.25, 64.5, -9.75, 4.5, 1.0, 2.5, 0xFF9C4BFF);
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            V4MobVfxPacket.encode(out, buf);
            V4MobVfxPacket in = V4MobVfxPacket.decode(buf);
            assertEquals(kind, in.kind);
            assertEquals(1.25, in.x, 1e-6);
            assertEquals(64.5, in.y, 1e-6);
            assertEquals(-9.75, in.z, 1e-6);
            assertEquals(4.5, in.tx, 1e-6);
            assertEquals(0xFF9C4BFF, in.argb);
        }
    }

    @Test
    void allNewSkillAnimationClipsAreFluidAndRigValidated() throws IOException {
        Map<String, String[]> required = Map.of(
                "umbral_stalker", new String[]{"idle", "walk", "cross_lunge", "phantom_decoy", "void_guillotine"},
                "elemental_wisp", new String[]{"signature"},
                "solar_sentinel", new String[]{"slam", "javelin", "phalanx"},
                "astral_acolyte", new String[]{"repulse", "star_orbs", "gravity_well"}
        );
        for (var entry : required.entrySet()) {
            String entity = entry.getKey();
            JsonObject geo = JsonParser.parseString(Files.readString(
                    Path.of("src/main/resources/assets/duality_v4/geo/entity", entity + ".geo.json"))).getAsJsonObject();
            Set<String> validBones = new HashSet<>();
            for (JsonElement b : geo.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones")) {
                validBones.add(b.getAsJsonObject().get("name").getAsString());
            }

            JsonObject anims = JsonParser.parseString(Files.readString(
                    Path.of("src/main/resources/assets/duality/animations/entity", entity + ".animation.json")))
                    .getAsJsonObject().getAsJsonObject("animations");

            for (String clipName : entry.getValue()) {
                assertTrue(anims.has(clipName), entity + " missing clip " + clipName);
                JsonObject clip = anims.getAsJsonObject(clipName);
                JsonObject bones = clip.getAsJsonObject("bones");
                int maxKeys = 0;
                for (String bn : bones.keySet()) {
                    assertTrue(validBones.contains(bn), entity + "." + clipName + " references unknown bone " + bn);
                    JsonObject channels = bones.getAsJsonObject(bn);
                    for (String ch : channels.keySet()) {
                        maxKeys = Math.max(maxKeys, channels.getAsJsonObject(ch).size());
                    }
                }
                assertTrue(maxKeys >= 24, entity + "." + clipName + " should have >= 24 smooth keyframes, got " + maxKeys);
            }
        }
    }
}
