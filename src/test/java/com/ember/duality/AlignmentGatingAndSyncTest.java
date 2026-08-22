package com.ember.duality;

import com.ember.duality.alignment.AlignmentManager;
import com.ember.duality.alignment.AlignmentType;
import com.ember.duality.alignment.PlayerAlignmentData;
import com.ember.duality.artifact.ArtifactProfile;
import com.ember.duality.equipment.EquipmentProfile;
import com.ember.duality.network.SyncAlignmentPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

public class AlignmentGatingAndSyncTest {

    private UUID playerId;

    @BeforeEach
    public void setup() {
        playerId = UUID.randomUUID();
        AlignmentManager.setClientDominance(playerId, AlignmentManager.Dominance.BALANCED);
        PlayerAlignmentData data = AlignmentManager.get(playerId);
        data.setScores(0, 0, 0, 0);
        data.setItemCounts(0, 0, 0);
    }

    @Test
    public void testRarityThresholdLadder() {
        PlayerAlignmentData data = AlignmentManager.get(playerId);

        EquipmentProfile rareLight = ArtifactProfile.builder()
                .artifactId(new ResourceLocation("duality", "test_rare"))
                .displayName("Test Rare")
                .rarity("RARE")
                .elementAffinity("light")
                .alignmentWeight(com.ember.duality.alignment.AlignmentWeight.light(8))
                .build();

        EquipmentProfile epicLight = ArtifactProfile.builder()
                .artifactId(new ResourceLocation("duality", "test_epic"))
                .displayName("Test Epic")
                .rarity("EPIC")
                .elementAffinity("light")
                .alignmentWeight(com.ember.duality.alignment.AlignmentWeight.light(8))
                .build();

        EquipmentProfile legLight = ArtifactProfile.builder()
                .artifactId(new ResourceLocation("duality", "test_leg"))
                .displayName("Test Legendary")
                .rarity("LEGENDARY")
                .elementAffinity("light")
                .alignmentWeight(com.ember.duality.alignment.AlignmentWeight.light(12))
                .build();

        // 0 light score -> cannot equip Rare, Epic, or Legendary
        assertNotNull(AlignmentManager.validateEquipment(playerId, rareLight));
        assertNotNull(AlignmentManager.validateEquipment(playerId, epicLight));
        assertNotNull(AlignmentManager.validateEquipment(playerId, legLight));

        // 8 light score -> can equip Rare, cannot equip Epic or Legendary
        data.setScores(8, 0, 0, 8);
        assertNull(AlignmentManager.validateEquipment(playerId, rareLight));
        assertNotNull(AlignmentManager.validateEquipment(playerId, epicLight));
        assertNotNull(AlignmentManager.validateEquipment(playerId, legLight));

        // 16 light score -> can equip Rare and Epic, cannot equip Legendary
        data.setScores(16, 0, 0, 16);
        assertNull(AlignmentManager.validateEquipment(playerId, rareLight));
        assertNull(AlignmentManager.validateEquipment(playerId, epicLight));
        assertNotNull(AlignmentManager.validateEquipment(playerId, legLight));

        // 24 light score -> can equip Rare, Epic, and Legendary
        data.setScores(24, 0, 0, 24);
        assertNull(AlignmentManager.validateEquipment(playerId, rareLight));
        assertNull(AlignmentManager.validateEquipment(playerId, epicLight));
        assertNull(AlignmentManager.validateEquipment(playerId, legLight));
    }

    @Test
    public void testDominanceRejection() {
        PlayerAlignmentData data = AlignmentManager.get(playerId);
        data.setScores(30, 0, 0, 30);
        AlignmentManager.setClientDominance(playerId, AlignmentManager.Dominance.LIGHT);

        EquipmentProfile darkArtifact = ArtifactProfile.builder()
                .artifactId(new ResourceLocation("duality", "test_dark"))
                .displayName("Test Dark")
                .rarity("RARE")
                .elementAffinity("darkness")
                .alignmentWeight(com.ember.duality.alignment.AlignmentWeight.dark(8))
                .build();

        // Light dominance blocks Dark items
        String rejection = AlignmentManager.validateEquipment(playerId, darkArtifact);
        assertNotNull(rejection);
        assertTrue(rejection.contains("soul rejects the darkness"));
    }

    @Test
    public void testSyncAlignmentPacketCodec() {
        SyncAlignmentPacket packet = new SyncAlignmentPacket(
                playerId, 24, 8, 12, 16, 2, 1, 1,
                AlignmentManager.Dominance.LIGHT, AlignmentType.LIGHT
        );

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        SyncAlignmentPacket.encode(packet, buf);

        SyncAlignmentPacket decoded = SyncAlignmentPacket.decode(buf);
        assertEquals(playerId, decoded.getPlayerId());
        assertEquals(24, decoded.getLightScore());
        assertEquals(8, decoded.getDarkScore());
        assertEquals(12, decoded.getBalanceScore());
        assertEquals(16, decoded.getEffectiveDiff());
        assertEquals(2, decoded.getLightItems());
        assertEquals(1, decoded.getDarkItems());
        assertEquals(1, decoded.getBalanceItems());
        assertEquals(AlignmentManager.Dominance.LIGHT, decoded.getDominance());
        assertEquals(AlignmentType.LIGHT, decoded.getCurrentPath());
    }

    @Test
    public void testSelfBootstrappingPrevention() {
        PlayerAlignmentData data = AlignmentManager.get(playerId);
        data.setScores(0, 0, 0, 0);
        data.setItemCounts(0, 0, 0);

        EquipmentProfile rareLight = ArtifactProfile.builder()
                .artifactId(new ResourceLocation("duality", "test_rare_bootstrap"))
                .displayName("Test Rare Bootstrap")
                .rarity("RARE")
                .elementAffinity("light")
                .alignmentWeight(com.ember.duality.alignment.AlignmentWeight.light(12))
                .build();

        // Player has 0 Light score, tries to equip rareLight (+12 Light, requires 8 Light)
        String rejection = AlignmentManager.validateEquipment(playerId, rareLight);
        assertNotNull(rejection, "Player with 0 baseline alignment cannot equip a RARE item without meeting the 8 score prerequisite");
        assertTrue(rejection.contains("Requires at least 8 Light Alignment"));
    }
}
