package com.ember.duality.weapon.skill;

import com.ember.duality.element.reaction.ReactionStateManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;

import java.util.List;
import java.util.function.Supplier;

/**
 * C2S packet for radial Weapon Skill Wheel selection ({@code R} release) and execution ({@code V} press/release).
 */
public final class C2SWeaponSkillPacket {

    public static final byte ACTION_SELECT = 0;
    public static final byte ACTION_PRESS = 1;
    public static final byte ACTION_RELEASE = 2;
    public static final int MAX_HELD_TICKS = 400;

    public final byte action;
    public final int skillIndex;
    public final int heldTicks;

    public C2SWeaponSkillPacket(byte action, int skillIndex, int heldTicks) {
        this.action = action;
        this.skillIndex = skillIndex;
        this.heldTicks = Math.max(0, Math.min(MAX_HELD_TICKS, heldTicks));
    }

    public static void encode(C2SWeaponSkillPacket msg, FriendlyByteBuf buf) {
        buf.writeByte(msg.action);
        buf.writeVarInt(msg.skillIndex);
        buf.writeVarInt(Math.max(0, Math.min(MAX_HELD_TICKS, msg.heldTicks)));
    }

    public static C2SWeaponSkillPacket decode(FriendlyByteBuf buf) {
        byte act = buf.readByte();
        int idx = buf.readVarInt();
        int held = Math.max(0, Math.min(MAX_HELD_TICKS, buf.readVarInt()));
        return new C2SWeaponSkillPacket(act, idx, held);
    }

    public static void handle(C2SWeaponSkillPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null || !player.isAlive() || player.isSpectator()) return;
            ItemStack main = player.getMainHandItem();
            if (!(main.getItem() instanceof SkillWheelProvider provider)) return;
            List<WeaponSkillEntry> skills = provider.getWheelSkills(main);
            if (skills.isEmpty()) return;
            if (msg.skillIndex == WeaponSkillSelection.ANIME_CAPSTONE_SKILL_INDEX) return;
            String formKey = provider.getWheelFormKey(main);
            int idx = WeaponSkillSelection.clampIndex(msg.skillIndex, skills.size());
            int held = Math.max(0, Math.min(MAX_HELD_TICKS, msg.heldTicks));
            switch (msg.action) {
                case ACTION_SELECT -> {
                    WeaponSkillSelection.setServer(player.getUUID(), formKey, idx, skills.size());
                    provider.onWeaponSkillSelected(player, main, idx);
                }
                case ACTION_PRESS -> {
                    if (ReactionStateManager.isFrozen(player)) return;
                    WeaponSkillSelection.setServer(player.getUUID(), formKey, idx, skills.size());
                    provider.onWeaponSkillPress(player, main, idx);
                }
                case ACTION_RELEASE -> {
                    if (ReactionStateManager.isFrozen(player)) return;
                    provider.onWeaponSkillRelease(player, main, idx, held);
                }
                default -> {}
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
