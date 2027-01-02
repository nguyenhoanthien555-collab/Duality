package com.ember.duality.armor;

import com.ember.duality.Duality;
import com.ember.duality.alignment.DualityStateResolver.ResonantState;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Every piece of Duality armour.
 *
 * <p><b>Armour is always equippable.</b> This class implements no {@code canEquip}, is not an
 * {@link top.theillusivec4.curios.api.type.capability.ICurioItem}, and is registered in no
 * {@code ArtifactRegistry} or {@code RelicRegistry} — so
 * {@link com.ember.duality.alignment.AlignmentManager#validateEquipment} is never consulted for it and
 * the artifact/relic rarity gate can never reach it. A Dark-aligned player puts on Celestial plate the
 * same way they put on iron. What alignment changes is what the set <em>does</em>, and that lives in
 * {@link DualityArmorPassives} and {@link DualityArmorEvents}.
 *
 * <p>The worn animation is a texture-path cycle rather than a shader or a custom renderer. Armour layer
 * textures are standalone rather than atlas sprites, so a {@code .png.mcmeta} animation block — the
 * convention the item icons use — has no effect on them; swapping the path per frame is the mechanism
 * Forge actually offers, through {@link #getArmorTexture}. Frame timing matches the item icons' own
 * {@code frametime: 8}, so a piece in the inventory and the same piece on the body shimmer together.
 */
public class DualityArmorItem extends ArmorItem {

    /**
     * Ticks per animation frame, and frame count.
     *
     * <p>Six frames matches the strip length every animated Duality item icon already uses, so the worn
     * plate and the icon in the hotbar are cut from the same sheet layout. The dwell is longer than the
     * icons' though — 8 ticks against their 4 — because a worn set fills the screen: 48 ticks is a
     * two-and-a-half second breath, which reads as a shimmer, where the icon cadence would read as a
     * flicker at body size.
     */
    private static final int FRAME_TICKS = 8;
    private static final int FRAME_COUNT = 6;

    private final DualityArmorTier tier;

    public DualityArmorItem(DualityArmorTier tier, ArmorItem.Type type) {
        super(tier, type, properties(tier));
        this.tier = tier;
    }

    private static Item.Properties properties(DualityArmorTier tier) {
        Item.Properties properties = new Item.Properties().rarity(tier.rarity());
        return tier.isFireResistant() ? properties.fireResistant() : properties;
    }

    public DualityArmorTier tier() {
        return tier;
    }

    @Override
    public boolean makesPiglinsNeutral(ItemStack stack, net.minecraft.world.entity.LivingEntity wearer) {
        return tier == DualityArmorTier.GILDED || tier == DualityArmorTier.CELESTIAL
                || tier == DualityArmorTier.HEAVY_CELESTIAL || tier == DualityArmorTier.ECLIPSE;
    }

    /**
     * The worn texture for this frame, or null to let vanilla derive the static path from
     * {@link DualityArmorTier#getName()}.
     *
     * <p>{@code type} is non-null only for dyeable overlays, which Duality armour has none of. The layer
     * number follows vanilla: leggings render on layer 2, everything else on layer 1.
     */
    @Override
    @Nullable
    public String getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, String type) {
        if (type != null || !tier.isAnimated()) {
            return null;
        }
        int layer = slot == EquipmentSlot.LEGS ? 2 : 1;
        int frame = frameFor(entity);
        return Duality.MOD_ID + ":textures/models/armor/" + tier.id()
                + "_layer_" + layer + "_" + frame + ".png";
    }

    /**
     * Which animation frame to draw. Derived from the wearer's tick count so it advances client-side
     * without any per-frame state of its own, and so a whole set shimmers in step rather than each piece
     * drifting on its own phase.
     */
    private static int frameFor(@Nullable Entity entity) {
        if (entity == null) return 0;
        int tick = entity.tickCount;
        if (tick < 0) tick = -tick;
        return (tick / FRAME_TICKS) % FRAME_COUNT;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("armor.duality.tier." + tier.id())
                .withStyle(tier.alignment().color(), ChatFormatting.BOLD));

        if (tier.alignment().isDualityAligned()) {
            tooltip.add(Component.translatable("armor.duality.alignment_line", tier.alignment().label())
                    .withStyle(ChatFormatting.GRAY));
            // Stated on every aligned piece because it is the rule players are most likely to assume the
            // opposite of, having met the artifact and relic gate first.
            tooltip.add(Component.translatable("armor.duality.always_equippable")
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        }

        DualityArmorPassives passives = tier.passives(ResonantState.BALANCED);
        if (tier == DualityArmorTier.ECLIPSE) {
            tooltip.add(Component.empty());
            tooltip.add(Component.translatable("armor.duality.eclipse.resonance")
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
            if (passives.hasMaxHealthBonus()) {
                tooltip.add(bonus("max_health", trim((float) passives.maxHealthBonus())));
            }
            tooltip.add(Component.translatable("armor.duality.eclipse.resonance.light")
                    .withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.translatable("armor.duality.eclipse.resonance.balanced")
                    .withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.translatable("armor.duality.eclipse.resonance.dark")
                    .withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.empty());
            tooltip.add(Component.translatable("armor.duality.eclipse.ward",
                            pct(EclipseWard.TRIGGER_HEALTH_FRACTION),
                            EclipseWard.WARD_DURATION_TICKS / 20,
                            pct(EclipseWard.WARD_DAMAGE_REDUCTION),
                            EclipseWard.COOLDOWN_TICKS / 20)
                    .withStyle(ChatFormatting.AQUA));
            return;
        }

        if (passives.isEmpty()) {
            return;
        }

        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("armor.duality.set_bonus").withStyle(ChatFormatting.AQUA));
        // The figures below are the complete-set figures, but they do not all arrive the same way:
        // {@link DualityArmorSets} accrues element damage and resistance a quarter per worn piece, while
        // everything else is gated on {@link DualityArmorSets#fullSetTier}. Said once here rather than
        // qualifying each of the four scaling lines, which would crowd the tooltip to say less.
        if (passives.lightDamage() > 0 || passives.darkDamage() > 0
                || passives.lightResistance() > 0 || passives.darkResistance() > 0) {
            tooltip.add(Component.translatable("armor.duality.set_bonus.scaling")
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        }
        if (passives.hasMaxHealthBonus()) {
            tooltip.add(bonus("max_health", trim((float) passives.maxHealthBonus())));
        }
        if (passives.lightDamage() > 0) {
            tooltip.add(bonus("light_damage", pct(passives.lightDamage())));
        }
        if (passives.darkDamage() > 0) {
            tooltip.add(bonus("dark_damage", pct(passives.darkDamage())));
        }
        if (passives.lightResistance() > 0) {
            tooltip.add(bonus("light_resistance", pct(passives.lightResistance())));
        }
        if (passives.darkResistance() > 0) {
            tooltip.add(bonus("dark_resistance", pct(passives.darkResistance())));
        }
        if (passives.damageReduction() > 0) {
            tooltip.add(bonus("damage_reduction", pct(passives.damageReduction())));
        }
        if (passives.hasRegeneration()) {
            tooltip.add(Component.translatable("armor.duality.bonus.regeneration",
                            trim(passives.regenAmount()), trim(passives.regenCycleTicks() / 20f))
                    .withStyle(ChatFormatting.GRAY));
        }
        if (passives.hasLifesteal()) {
            tooltip.add(Component.translatable("armor.duality.bonus.lifesteal",
                            pct(passives.lifestealFraction()), trim(passives.lifestealCap()))
                    .withStyle(ChatFormatting.GRAY));
        }
        if (passives.attackDamageBonus() > 0) {
            tooltip.add(bonus("attack_damage", trim((float) passives.attackDamageBonus())));
        }
        if (passives.nightVision()) {
            tooltip.add(Component.translatable("armor.duality.bonus.night_vision")
                    .withStyle(ChatFormatting.GRAY));
        }
        if (passives.movementSpeedFactor() > 0) {
            tooltip.add(bonus("movement_speed", pct(passives.movementSpeedFactor())));
        } else if (passives.movementSpeedFactor() < 0) {
            tooltip.add(Component.translatable("armor.duality.bonus.movement_penalty",
                            pct(-passives.movementSpeedFactor()))
                    .withStyle(ChatFormatting.RED));
        }
    }

    private static Component bonus(String key, Object value) {
        return Component.translatable("armor.duality.bonus." + key, value).withStyle(ChatFormatting.GRAY);
    }

    /** {@code 0.15} as "15", so a tooltip percentage reads the way a player writes it. */
    private static int pct(double fraction) {
        return (int) Math.round(fraction * 100.0);
    }

    /** {@code 1.0f} as "1" and {@code 2.5f} as "2.5". */
    private static String trim(float value) {
        return value == Math.rint(value) ? String.valueOf((int) value) : String.valueOf(value);
    }
}
