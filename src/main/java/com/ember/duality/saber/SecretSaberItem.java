package com.ember.duality.saber;

import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;
import java.util.function.Consumer;

/**
 * The Secret Saber — a compact hilt that projects a long, clean energy blade: GREEN in the base
 * form (Z Saber), BLACK once upgraded (ZX Saber; power, never Darkness). It is an independent secret
 * weapon, deliberately outside every family the mod already has: not a tenth Primordial Trident
 * Aspect, not a faction weapon, not an elemental focus. Its element and alignment are intentionally
 * unresolved — the tooltip says {@code ???} and nothing in this class ever calls {@code ElementAPI},
 * so the saber generates no afflictions and no reaction, by construction rather than by discipline.
 *
 * <p><b>Combat.</b> A plain vanilla Netherite-tier sword: left-click connects for honest melee
 * damage with no extra rider and no custom swing engine, so the saber is exactly as elemental as an
 * iron sword. Right-click does nothing.
 *
 * <p><b>Presentation.</b> The held weapon is a GeckoLib mesh (hilt + projected blade) that loops a
 * single IDLE clip; the projected blade is emissive, drawn by an auto-glowing layer keyed to a
 * {@code _glowmask} companion texture. The only things that differ between the two variants are the
 * blade colour, the display name and the rarity — all a function of the stack's {@link SaberTier}.
 */
public class SecretSaberItem extends SwordItem implements GeoItem {

    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("IDLE");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public SecretSaberItem(Properties properties) {
        // Netherite tier, fast: -1.6F attack speed mod puts the saber at the quick end of the sword
        // family. Plain vanilla melee — no bonus line and no swing engine; the SaberTier is cosmetic
        // only (name, rarity, blade colour).
        super(Tiers.NETHERITE, 3, -1.6F, properties.stacksTo(1).fireResistant());
    }

    // ------------------------------------------------------------------
    // Identity
    // ------------------------------------------------------------------

    /**
     * The classification mystery, rendered. Element and alignment are shown as question marks — not
     * because they are hidden by progression, but because the weapon genuinely has neither. Two
     * lines, no more: a huge tooltip explaining the mystery would be an explanation, and the mystery
     * is the identity.
     */
    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        tooltip.add(Component.empty());
        tooltip.add(Component.literal("Element: ")
                .withStyle(ChatFormatting.GRAY)
                .append(Component.literal("???").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)));
        tooltip.add(Component.literal("Alignment: ")
                .withStyle(ChatFormatting.GRAY)
                .append(Component.literal("????").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.BOLD)));
        tooltip.add(Component.translatable("tooltip.duality.secret_saber.lore")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }

    /**
     * The display name, by tier: the base blade is the <b>Z Saber</b>, the upgraded blade the
     * <b>ZX Saber</b>. Overridden because both variants share one registered item id, so the name is
     * a function of the stack's {@link SaberTier} rather than of the registration — the same reason
     * {@link #getRarity(ItemStack)} below is stack-derived.
     */
    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable(SaberTier.of(stack) == SaberTier.BLACK
                ? "item.duality.secret_saber.black"
                : "item.duality.secret_saber");
    }

    /**
     * The saber's rarity, by tier: RARE as found, and the black upgrade reads as the EPIC
     * one-step-above it is. Overridden because {@code SwordItem} resolves rarity from the
     * properties the stack was registered with, and a stack that upgrades in place must be able
     * to grow past its registration.
     */
    @Override
    public Rarity getRarity(ItemStack stack) {
        return SaberTier.of(stack) == SaberTier.BLACK ? Rarity.EPIC : Rarity.RARE;
    }

    // ------------------------------------------------------------------
    // GeckoLib: the held weapon is the real mesh — a single looping idle
    // ------------------------------------------------------------------

    @Override
    public void initializeClient(Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(new net.minecraftforge.client.extensions.common.IClientItemExtensions() {
            private final BlockEntityWithoutLevelRenderer renderer =
                    new com.ember.duality.saber.client.SecretSaberItemRenderer();

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return this.renderer;
            }
        });
    }

    /**
     * The per-stack GeckoLib id, assigned once on the server. The renderer keys each held saber's
     * animation manager to this id, and the slash trigger resolves the same id on every client —
     * without it, distinct saber stacks would share one manager 0 and two wielders' swings would
     * fight over a single controller state.
     */
    @Override
    public void inventoryTick(ItemStack stack, Level level, net.minecraft.world.entity.Entity entity,
                              int slot, boolean selected) {
        if (level instanceof ServerLevel serverLevel) {
            GeoItem.getOrAssignId(stack, serverLevel);
        }
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // No swing engine — the held mesh just loops its rest pose. One controller, named "main"
        // (the id the renderer resolves), running the idle predicate.
        AnimationController<SecretSaberItem> main =
                new AnimationController<>(this, "main", 0, this::idleAnimation);
        controllers.add(main);
    }

    /** The rest state: whatever the controller is not busy doing, the saber idles. */
    protected PlayState idleAnimation(AnimationState<SecretSaberItem> state) {
        state.setAndContinue(ANIM_IDLE);
        return PlayState.CONTINUE;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }
}
