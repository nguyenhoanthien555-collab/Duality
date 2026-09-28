package com.ember.duality.saber;

import com.ember.duality.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.UseAnim;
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
 * The Secret Saber — a fast melee weapon whose whole identity is THE SLASH.
 *
 * <p>A compact hilt projects a long, clean energy blade: GREEN in the base form, BLACK once upgraded
 * (power, never Darkness). It is an independent secret weapon, deliberately outside every family the
 * mod already has: not a tenth Primordial Trident Aspect, not a faction weapon, not an elemental
 * focus. Its element and alignment are intentionally unresolved — the tooltip says {@code ???} and
 * nothing in this class ever calls {@code ElementAPI}, so the saber generates no afflictions and no
 * reaction, by construction rather than by discipline.
 *
 * <p><b>Combat.</b> The melee line is a vanilla Netherite-tier sword — a swing that connects deals
 * honest melee damage with no extra rider, so the saber is exactly as elemental as an iron sword. The
 * animation-driven chain lives in {@link SaberAttackState}: each swing cycles a direction
 * (horizontal → vertical → diagonal → reverse-diagonal), and the swing's own tick window — not the key
 * press — decides when the slash trail fires and when the bonus reach is live.
 *
 * <p><b>Presentation.</b> The held weapon is a GeckoLib mesh (hilt + projected blade): IDLE is the
 * rest state, and each swing direction has its own one-shot clip, triggered on every client by the
 * same S2C packet that drives the slash ribbon. The clips are authored to SaberArc — the arc the
 * trail samples and the hit window sweeps — so mesh, ribbon and damage all describe one cut; the
 * trajectory-driven ribbon itself is rendered by the client's saber trail renderer, not a particle
 * burst. Same rig, same clips, one material parameter — GREEN or BLACK — through
 * {@link SaberTier#energyColor()}.
 */
public class SecretSaberItem extends SwordItem implements GeoItem {

    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("IDLE");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public SecretSaberItem(Properties properties) {
        // Netherite tier, fast: -1.6F attack speed mod puts the saber at the quick end of the sword
        // family. The tier's own damage multiplier (SaberTier) applies to the bonus line in
        // SaberCombat, not to this base — the base is the weapon; the bonus is the variant.
        super(Tiers.NETHERITE, 3, -1.6F, properties.stacksTo(1).fireResistant());
    }

    // ------------------------------------------------------------------
    // Charged heavy slash (hold right-click)
    // ------------------------------------------------------------------

    /** No arm-lower pose while charging — the saber is held ready; the charge reads through its VFX. */
    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    /** Bow-length hold: the wielder charges for as long as right-click is held; the threshold is short. */
    @Override
    public int getUseDuration(ItemStack stack) {
        return 72000;
    }

    /**
     * Right-click begins charging the heavy slash. Gated on both the master switch and the charged-slash
     * toggle; when off, right-click is inert (an ordinary sword's right-click does nothing).
     */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!com.ember.duality.registry.DualityConfig.saberEnabled()
                || !com.ember.duality.registry.DualityConfig.saberChargedSlashEnabled()) {
            return InteractionResultHolder.pass(stack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    /**
     * Release: the server resolves the charged slash from how long right-click was held
     * ({@link SaberCombat#releaseCharge}). A hold below the charge threshold fizzles. Server-authoritative
     * — the client's release is only the trigger; only the server hurts anything.
     */
    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (level.isClientSide() || !(entity instanceof ServerPlayer player)) {
            return;
        }
        int heldTicks = getUseDuration(stack) - timeLeft;
        SaberCombat.releaseCharge(player, heldTicks);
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
        // One mechanic hint — the combo finisher — in the tier's own energy colour. Kept to a single
        // line so the element/alignment mystery above stays the tooltip's focus.
        if (com.ember.duality.registry.DualityConfig.saberComboBeamEnabled()) {
            tooltip.add(Component.translatable("tooltip.duality.secret_saber.combo")
                    .withStyle(SaberTier.of(stack) == SaberTier.BLACK
                            ? ChatFormatting.DARK_PURPLE : ChatFormatting.GREEN));
        }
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
    // Combat
    // ------------------------------------------------------------------

    /**
     * The one server-side hook on the melee line itself: a landed vanilla hit plays the saber's
     * contact cue. The swing state machine ({@code SaberCombat}) is driven from the attack event,
     * not from here — {@code hurtEnemy} only fires when vanilla already accepted the hit, which is
     * a subset of the swings the animation shows.
     */
    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!attacker.level().isClientSide && attacker.level() instanceof ServerLevel level) {
            level.playSound(null, target.getX(), target.getY(), target.getZ(),
                    ModSounds.SABER_IMPACT.get(), SoundSource.PLAYERS, 0.8F,
                    SaberTier.of(stack) == SaberTier.BLACK ? 0.8F : 1.1F);
        }
        return super.hurtEnemy(stack, target, attacker);
    }

    // ------------------------------------------------------------------
    // GeckoLib: the held weapon is the real mesh — idle at rest, one clip per cut
    // ------------------------------------------------------------------

    /** The clip name for a swing direction — the one spelling shared by the .blend, the JSON and this controller. */
    public static String slashClip(SaberAttackState.SlashDirection direction) {
        return "SLASH_" + direction.name();
    }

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
        // Transition 0: every slash clip opens and closes on the rest pose (IDLE's frame 0), so the
        // cut back to idle is seamless — and the strike lands on the trigger tick instead of
        // smearing in over a four-tick blend.
        AnimationController<SecretSaberItem> main =
                new AnimationController<>(this, "main", 0, this::idleAnimation);
        for (SaberAttackState.SlashDirection direction : SaberAttackState.SlashDirection.values()) {
            main.triggerableAnim(slashClip(direction), RawAnimation.begin().thenPlay(slashClip(direction)));
        }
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
