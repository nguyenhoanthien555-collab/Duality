package com.ember.duality.alignment;

import com.ember.duality.Duality;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import top.theillusivec4.curios.api.event.CurioChangeEvent;

import java.util.*;

/**
 * Validates equipment against alignment dominance.
 * Light-dominant cannot equip Dark items. Dark-dominant cannot equip Light items.
 * Balance items are always allowed.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class AlignmentValidator {

    private static final Map<String, AlignmentRequirement> requirements = new LinkedHashMap<>();
    static {
        requirements.put("duality:golden_gospel", AlignmentRequirement.light(0));
        requirements.put("duality:the_isolation", AlignmentRequirement.dark(0));
        requirements.put("duality:duality_codex", AlignmentRequirement.balanced(15));
        requirements.put("duality:holy_emblem", AlignmentRequirement.light(10));
        requirements.put("duality:shadow_fragment", AlignmentRequirement.dark(10));
        requirements.put("duality:warden_heart", AlignmentRequirement.dark(0));
        requirements.put("duality:eclipse_fragment", AlignmentRequirement.balanced(20));
        requirements.put("duality:abyssal_memory", AlignmentRequirement.dark(5));
        requirements.put("duality:darkness_core", AlignmentRequirement.dark(15));
        requirements.put("duality:celestial_core", AlignmentRequirement.light(15));
        requirements.put("duality:origin_fragment", AlignmentRequirement.balanced(15));
        requirements.put("duality:nether_soul", AlignmentRequirement.dark(10));
        requirements.put("duality:dragon_essence", AlignmentRequirement.balanced(20));
    }

    // Thematic rejection messages
    private static final String[] LIGHT_REJECTS_DARK = {
        "Something within you refuses this corruption.",
        "Your soul rejects the darkness.",
        "The light refuses to yield.",
        "You cannot accept this corruption."
    };
    private static final String[] DARK_REJECTS_LIGHT = {
        "Your corruption cannot accept the light.",
        "Darkness has already consumed your soul.",
        "Your heart rejects salvation.",
        "The void within you refuses."
    };
    private static final Random RNG = new Random();

    private AlignmentValidator() {}

    @SubscribeEvent
    public static void onCurioChange(CurioChangeEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        ItemStack stack = event.getTo();
        if (stack.isEmpty()) {
            // Unequip only — refresh immediately
            AlignmentManager.refreshImmediate(player);
            return;
        }

        var itemKey = net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (itemKey == null) return;
        com.ember.duality.equipment.EquipmentProfile profile = com.ember.duality.equipment.EquipmentProfileLookup.find(itemKey);
        if (profile == null) {
            AlignmentManager.refreshImmediate(player);
            return;
        }

        UUID pid = player.getUUID();
        String rejection = AlignmentManager.validateEquipment(pid, profile);
        if (rejection != null) {
            notifyIncompatible(player, rejection);
        }
        AlignmentManager.refreshImmediate(player);
    }

    /**
     * Tells the player the item they just equipped will not work for them.
     *
     * <p>Deliberately does not touch the stack. This used to pull the item out of its Curios slot and
     * push it into the inventory — or drop it on the floor when the inventory was full — which meant a
     * player could lose an artifact by walking their alignment in the wrong direction. The item now
     * stays exactly where they put it and is simply inactive: the alignment poll leaves it out of the
     * set it hands the effect engine and the resonance manager, so it carries no attributes, triggers
     * or bonuses until their dominance is compatible again, at which point it resumes on its own.
     */
    private static void notifyIncompatible(ServerPlayer player, String message) {
        player.displayClientMessage(
                Component.literal(message).withStyle(net.minecraft.ChatFormatting.RED), true);
        player.level().playSound(null, player.blockPosition(),
                SoundEvents.SOUL_ESCAPE, SoundSource.PLAYERS, 0.4f, 0.6f);
        player.level().playSound(null, player.blockPosition(),
                SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.PLAYERS, 0.3f, 0.3f);
    }

    public static void register(String profileId, AlignmentRequirement req) {
        requirements.put(profileId, req);
    }

    public static String check(String itemId, PlayerAlignmentData data) {
        AlignmentRequirement req = requirements.get(itemId);
        return req != null ? req.validate(data) : null;
    }
}
