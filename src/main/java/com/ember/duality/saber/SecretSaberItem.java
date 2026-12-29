package com.ember.duality.saber;

import com.ember.duality.registry.DualityConfig;
import com.ember.duality.registry.ModSounds;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;

/**
 * The Secret Saber — a sculpted cyber-katana projecting a dual-layer energy blade:
 * <b>Z Saber</b> ({@link SaberTier#GREEN}: emerald plasma, 8.5 dmg, 2.1 spd, 15% armor bypass,
 * Emerald Cadence &amp; Phase Step) and
 * <b>ZX Saber</b> ({@link SaberTier#BLACK}: obsidian-black core with white-violet edge, 10.0 dmg,
 * 2.2 spd, 15% armor bypass, +20% crit, Void Severance &amp; Counter Edge).
 *
 * <p>Deliberately outside every elemental and alignment system: no {@code ElementAPI}, no
 * afflictions, no reactions. Presentation uses a static sculpted {@code poly_mesh} rig with clean
 * vanilla arm swings only — zero sword-mesh slash clips and zero {@code getOrAssignId} NBT spam.
 */
public class SecretSaberItem extends SwordItem implements GeoItem {

    private static final Multimap<Attribute, AttributeModifier> Z_MODIFIERS = buildModifiers(SaberTier.GREEN);
    private static final Multimap<Attribute, AttributeModifier> ZX_MODIFIERS = buildModifiers(SaberTier.BLACK);
    private static final Map<LivingEntity, Long> LAST_SWING_SOUND_TICK = new WeakHashMap<>();

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public SecretSaberItem(Properties properties) {
        super(Tiers.NETHERITE, 4, (float) SaberTier.GREEN.attackSpeedModifier(),
                properties.stacksTo(1).fireResistant());
    }

    private static Multimap<Attribute, AttributeModifier> buildModifiers(SaberTier tier) {
        ImmutableMultimap.Builder<Attribute, AttributeModifier> builder = ImmutableMultimap.builder();
        builder.put(Attributes.ATTACK_DAMAGE, new AttributeModifier(
                BASE_ATTACK_DAMAGE_UUID, "Weapon modifier",
                tier.attackDamageModifier(), AttributeModifier.Operation.ADDITION));
        builder.put(Attributes.ATTACK_SPEED, new AttributeModifier(
                BASE_ATTACK_SPEED_UUID, "Weapon modifier",
                tier.attackSpeedModifier(), AttributeModifier.Operation.ADDITION));
        return builder.build();
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getAttributeModifiers(EquipmentSlot slot, ItemStack stack) {
        if (slot == EquipmentSlot.MAINHAND) {
            return SaberTier.of(stack) == SaberTier.BLACK ? ZX_MODIFIERS : Z_MODIFIERS;
        }
        return super.getAttributeModifiers(slot, stack);
    }

    @Override
    public boolean onEntitySwing(ItemStack stack, LivingEntity entity) {
        Level level = entity.level();
        if (!level.isClientSide && DualityConfig.saberEnabled()) {
            long now = level.getGameTime();
            Long last = LAST_SWING_SOUND_TICK.get(entity);
            if (last == null || now - last >= 5L) {
                LAST_SWING_SOUND_TICK.put(entity, now);
                SaberTier tier = SaberTier.of(stack);
                float pitch = 0.94F + level.random.nextFloat() * 0.12F;
                level.playSound(null, entity.getX(), entity.getY() + entity.getBbHeight() * 0.6D,
                        entity.getZ(),
                        tier == SaberTier.BLACK
                                ? ModSounds.SABER_SWING_ZX.get()
                                : ModSounds.SABER_SWING_Z.get(),
                        SoundSource.PLAYERS, 0.55F, pitch);
            }
        }
        return false;
    }

    static void clearSwingCooldown(LivingEntity entity) {
        LAST_SWING_SOUND_TICK.remove(entity);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        SaberTier tier = SaberTier.of(stack);
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("tooltip.duality.secret_saber.element")
                .withStyle(ChatFormatting.GRAY)
                .append(Component.literal("???").withStyle(
                        tier == SaberTier.BLACK ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.GREEN,
                        ChatFormatting.BOLD)));
        tooltip.add(Component.translatable("tooltip.duality.secret_saber.alignment")
                .withStyle(ChatFormatting.GRAY)
                .append(Component.literal("????").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.BOLD)));
        boolean zx = tier == SaberTier.BLACK;
        tooltip.add(Component.translatable(zx
                        ? "tooltip.duality.secret_saber.passive.zx"
                        : "tooltip.duality.secret_saber.passive.z")
                .withStyle(zx ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.GREEN));
        tooltip.add(Component.translatable(zx
                        ? "tooltip.duality.secret_saber.passive.zx.desc"
                        : "tooltip.duality.secret_saber.passive.z.desc")
                .withStyle(zx ? ChatFormatting.DARK_PURPLE : ChatFormatting.DARK_GREEN));
        tooltip.add(Component.translatable("tooltip.duality.secret_saber.lore")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable(SaberTier.of(stack) == SaberTier.BLACK
                ? "item.duality.secret_saber.black"
                : "item.duality.secret_saber");
    }

    @Override
    public Rarity getRarity(ItemStack stack) {
        return SaberTier.of(stack) == SaberTier.BLACK ? Rarity.EPIC : Rarity.RARE;
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private final BlockEntityWithoutLevelRenderer renderer =
                    new com.ember.duality.saber.client.SecretSaberItemRenderer();

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return this.renderer;
            }
        });
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // Intentionally empty: static sculpted cyber-katana rig uses clean vanilla arm swings only.
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }
}
