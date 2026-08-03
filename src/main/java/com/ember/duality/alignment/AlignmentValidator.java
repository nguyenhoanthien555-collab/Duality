package com.ember.duality.alignment;

import com.ember.duality.Duality;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import top.theillusivec4.curios.api.CuriosApi;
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

        // Always refresh alignment on ANY Curios change (equip or unequip)
        AlignmentManager.refreshImmediate(player);

        ItemStack stack = event.getTo();
        if (stack.isEmpty()) return; // Unequip only — no validation needed

        var itemKey = net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (itemKey == null) return;
        String itemId = itemKey.toString();
        String affinity = AlignmentManager.getItemAffinity(itemId);
        if (affinity.equals("neutral")) return;

        UUID pid = player.getUUID();
        AlignmentManager.Dominance dom = AlignmentManager.getDominance(pid);

        // Balance items are NEVER rejected by dominance (only numeric check)
        if (affinity.equals("balanced")) {
            AlignmentRequirement req = requirements.get(itemId);
            if (req != null) {
                PlayerAlignmentData data = AlignmentManager.get(pid);
                String rejection = req.validate(data);
                if (rejection != null) rejectAndReturn(player, stack, rejection);
            }
            return;
        }

        // Dominance-based rejection
        if (dom == AlignmentManager.Dominance.LIGHT && affinity.equals("dark")) {
            rejectAndReturn(player, stack, LIGHT_REJECTS_DARK[RNG.nextInt(LIGHT_REJECTS_DARK.length)]);
            return;
        }
        if (dom == AlignmentManager.Dominance.DARK && affinity.equals("light")) {
            rejectAndReturn(player, stack, DARK_REJECTS_LIGHT[RNG.nextInt(DARK_REJECTS_LIGHT.length)]);
            return;
        }

        // Numeric requirement check
        AlignmentRequirement req = requirements.get(itemId);
        if (req != null) {
            PlayerAlignmentData data = AlignmentManager.get(pid);
            String rejection = req.validate(data);
            if (rejection != null) rejectAndReturn(player, stack, rejection);
        }
    }

    private static void rejectAndReturn(ServerPlayer player, ItemStack stack, String message) {
        // Remove from Curios slots
        CuriosApi.getCuriosInventory(player).ifPresent(inv -> {
            inv.getCurios().values().forEach(handler -> {
                for (int i = 0; i < handler.getSlots(); i++) {
                    ItemStack equipped = handler.getStacks().getStackInSlot(i);
                    if (!equipped.isEmpty() && equipped.getItem() == stack.getItem()) {
                        if (!player.getInventory().add(equipped.copy())) {
                            player.drop(equipped.copy(), false);
                        }
                        handler.getStacks().setStackInSlot(i, ItemStack.EMPTY);
                        return;
                    }
                }
            });
        });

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
