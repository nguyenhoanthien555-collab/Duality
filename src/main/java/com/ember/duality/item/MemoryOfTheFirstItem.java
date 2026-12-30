package com.ember.duality.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * One of the Arbiter's three TRANSCENDENT remains (doc 09 §13.1): the memory of the First
 * Wielder — the being that forged The Call of God, achieved perfect Balance, and reached too far.
 *
 * <p>Using it plays the memory: the Arbiter's own account of its fall, §2.1's history spoken in
 * its fractured cadence, a line at a time. It is not consumed — the memory is the artifact, and
 * it can be heard as many times as its holder needs. The Relic does not speak here; this is the
 * one place the mod where the Arbiter speaks <b>at length</b>, which is exactly why the item
 * exists: §13.1 names it the encounter's narrative reward, the counterpart to the Fragment's
 * material one and the Essence's... essence one.
 *
 * <p>=== DESIGN BIBLE REFERENCE ===
 * 09_THE_ARBITER.md §2.1 — the First Wielder's history (the memory's content)
 * 09_THE_ARBITER.md §11.1 — the Arbiter's voice: direct, halting, final
 * 09_THE_ARBITER.md §13.1 — the loot trio
 */
public class MemoryOfTheFirstItem extends Item {

    /** The memory, line by line — doc 09 §2.1 as the Arbiter would say it. */
    private static final String[] MEMORY_LINES = {
            "I was the first.",
            "I forged it. I bound the Light and the Darkness together, and it answered.",
            "For a time, I held perfect Balance. No one has held it since.",
            "I reached further. I tried to become Balance itself... and the Relic refused me.",
            "It was right to refuse. What is left of me waited at the Threshold — for you."
    };

    /** Ticks between memory lines — slow enough to read, quiet enough to grieve. */
    private static final int LINE_SPACING_TICKS = 45;

    /** Use cooldown: the memory can be re-heard, but not re-flooded. */
    private static final int USE_COOLDOWN_TICKS = 600;

    public MemoryOfTheFirstItem() {
        super(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    }

    /** Persistent flag granting permanent +2% Universal Damage Mastery after first reading. */
    public static final String KEY_MEMORY_MASTERY = "duality_memory_of_the_first_mastery";
    public static final float MASTERY_DAMAGE_BONUS = 0.02f;

    public static boolean hasMemoryMastery(Player player) {
        return player != null && player.getPersistentData().getBoolean(KEY_MEMORY_MASTERY);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            level.playSound(null, player.blockPosition(),
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, 0.5f);
            // One line at a time, scheduled on the server's own tick queue — the memory is
            // remembered, not dumped. The TickTask runs on the main thread exactly like this
            // handler does, so no extra synchronization is needed.
            for (int i = 0; i < MEMORY_LINES.length; i++) {
                final String line = MEMORY_LINES[i];
                sp.getServer().tell(new TickTask(sp.getServer().getTickCount() + i * LINE_SPACING_TICKS,
                        () -> sp.sendSystemMessage(Component.literal("The Arbiter: \"" + line + "\"")
                                .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC))));
            }
            if (!sp.getPersistentData().getBoolean(KEY_MEMORY_MASTERY)) {
                sp.getPersistentData().putBoolean(KEY_MEMORY_MASTERY, true);
                sp.getServer().tell(new TickTask(sp.getServer().getTickCount() + MEMORY_LINES.length * LINE_SPACING_TICKS,
                        () -> sp.sendSystemMessage(Component.literal("Chronicle Mastery Unlocked: +2% Permanent Universal Damage")
                                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD))));
            }
            player.getCooldowns().addCooldown(this, USE_COOLDOWN_TICKS);
        }
        return InteractionResultHolder.success(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Unique Chronicle Relic").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC));
        tooltip.add(Component.literal("Use to hear the First Wielder's memory.")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("First reading permanently grants +2% Universal Damage.")
                .withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.literal("\"It remembers what it was.\"")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }
}
