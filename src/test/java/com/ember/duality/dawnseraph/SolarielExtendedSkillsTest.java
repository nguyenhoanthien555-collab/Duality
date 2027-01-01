package com.ember.duality.dawnseraph;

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
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class SolarielExtendedSkillsTest {

    @Test
    void newSolarielAndPylonVfxKindsRoundTripCleanly() {
        byte[] kinds = {
                SolarielVfxPacket.KIND_FEATHER_STORM,
                SolarielVfxPacket.KIND_PRISM_BEAM,
                SolarielVfxPacket.KIND_DIVE_JUDGMENT,
                SolarielVfxPacket.KIND_PYLON_PULSE,
                SolarielVfxPacket.KIND_PYLON_BACKLASH
        };
        for (byte kind : kinds) {
            SolarielVfxPacket out = new SolarielVfxPacket(77, kind, 2.0, 70.0, -4.0, 10.0, 70.5, 4.0, 7.5F);
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            SolarielVfxPacket.encode(out, buf);
            SolarielVfxPacket in = SolarielVfxPacket.decode(buf);
            assertEquals(77, in.casterId);
            assertEquals(kind, in.kind);
            assertEquals(7.5F, in.param, 1e-6);
        }
    }

    @Test
    void timingConstantsAndPylonPulseExpansionAreConsistent() {
        assertTrue(SolarielTiming.FEATHER_WAVE1 < SolarielTiming.FEATHER_WAVE2);
        assertTrue(SolarielTiming.FEATHER_WAVE2 < SolarielTiming.FEATHER_TOTAL);
        assertTrue(SolarielTiming.PRISM_WINDUP + SolarielTiming.PRISM_SWEEP <= SolarielTiming.PRISM_TOTAL);
        assertTrue(SolarielTiming.DIVE_ASCENT < SolarielTiming.DIVE_IMPACT);
        assertTrue(SolarielTiming.DIVE_IMPACT < SolarielTiming.DIVE_TOTAL);
        assertTrue(SolarielTiming.PYLON_BACKLASH_POISE > 0.0F);
        assertTrue(SolarielTiming.PYLON_BACKLASH_POISE < DawnSeraphEntity.MAX_RADIANT_POISE);

        double r0 = SolarielTiming.pylonPulseRadiusAt(0);
        double rMid = SolarielTiming.pylonPulseRadiusAt(SolarielTiming.PYLON_PULSE_DURATION / 2);
        double rEnd = SolarielTiming.pylonPulseRadiusAt(SolarielTiming.PYLON_PULSE_DURATION);
        assertEquals(1.4, r0, 1e-6);
        assertTrue(rMid > r0 && rMid < rEnd);
        assertEquals(10.5, rEnd, 1e-6);
    }

    @Test
    void newSolarielAnimationClipsExistAreFluidAndMatchRig() throws IOException {
        JsonObject geo = JsonParser.parseString(Files.readString(
                Path.of("src/main/resources/assets/duality_v4/geo/entity/dawn_seraph.geo.json"))).getAsJsonObject();
        Set<String> validBones = new HashSet<>();
        for (JsonElement b : geo.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones")) {
            validBones.add(b.getAsJsonObject().get("name").getAsString());
        }

        JsonObject anims = JsonParser.parseString(Files.readString(
                Path.of("src/main/resources/assets/duality/animations/entity/dawn_seraph.animation.json")))
                .getAsJsonObject().getAsJsonObject("animations");

        for (String clipName : new String[]{"feather_storm", "prism_beam", "dive_judgment"}) {
            assertTrue(anims.has(clipName), "dawn_seraph missing clip " + clipName);
            JsonObject bones = anims.getAsJsonObject(clipName).getAsJsonObject("bones");
            int maxKeys = 0;
            for (String bn : bones.keySet()) {
                assertTrue(validBones.contains(bn), "dawn_seraph." + clipName + " unknown bone " + bn);
                JsonObject channels = bones.getAsJsonObject(bn);
                for (String ch : channels.keySet()) {
                    maxKeys = Math.max(maxKeys, channels.getAsJsonObject(ch).size());
                }
            }
            assertTrue(maxKeys >= 40, "dawn_seraph." + clipName + " should have >= 40 smooth keyframes, got " + maxKeys);
        }
    }
}
