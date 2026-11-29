package com.ember.duality.element.skill;

import com.ember.duality.element.skill.controller.PlayerSkillController;
import com.ember.duality.element.skill.network.C2SCastSkillPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ServerAuthoritativeCastingTest {

    @Test
    @DisplayName("Verify only Curios Charm slot indices (10 and 11) are accepted by server")
    void testCharmSlotIndexAuthorization() {
        // Charm slot base is 10, Curios setup has 2 charm slots -> valid slots: 10, 11
        assertEquals(10, PlayerSkillController.CHARM_SLOT_BASE);
        assertTrue(PlayerSkillController.isCharmSlot(10), "Slot 10 (Charm 1) must be valid");
        assertTrue(PlayerSkillController.isCharmSlot(11), "Slot 11 (Charm 2) must be valid");

        // Any other slot index (e.g. legacy Vision slots 0-4 or invalid slots) must be rejected
        assertFalse(PlayerSkillController.isCharmSlot(0), "Slot 0 must be rejected");
        assertFalse(PlayerSkillController.isCharmSlot(1), "Slot 1 must be rejected");
        assertFalse(PlayerSkillController.isCharmSlot(2), "Slot 2 must be rejected");
        assertFalse(PlayerSkillController.isCharmSlot(3), "Slot 3 must be rejected");
        assertFalse(PlayerSkillController.isCharmSlot(4), "Slot 4 must be rejected");
        assertFalse(PlayerSkillController.isCharmSlot(5), "Slot 5 must be rejected");
        assertFalse(PlayerSkillController.isCharmSlot(12), "Slot 12 must be rejected");
        assertFalse(PlayerSkillController.isCharmSlot(-1), "Negative slots must be rejected");
    }

    @Test
    @DisplayName("Verify C2SCastSkillPacket carries only slot index and charge, preventing forged skill IDs")
    void testC2SCastSkillPacketCodec() {
        C2SCastSkillPacket packet = new C2SCastSkillPacket(5, false, 0);

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        C2SCastSkillPacket.encode(packet, buf);

        C2SCastSkillPacket decoded = C2SCastSkillPacket.decode(buf);
        assertEquals(5, decoded.slotIndex());
        assertFalse(decoded.isRelease());
        assertEquals(0, decoded.chargeTicks());
    }
}
