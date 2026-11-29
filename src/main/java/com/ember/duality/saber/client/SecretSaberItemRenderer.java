package com.ember.duality.saber.client;

import com.ember.duality.saber.SecretSaberItem;
import com.ember.duality.saber.SaberTier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * The held saber's renderer — the single point where the stack being rendered decides the tier's
 * texture.
 *
 * <p>GeckoLib hands the model the item <em>singleton</em>, which cannot see NBT; but the renderer
 * renders one {@link ItemStack} at a time, and {@link GeoItemRenderer#getCurrentItemStack()} is
 * exactly that stack (set by {@code renderByItem} before any texture is asked for). GREEN stacks
 * and BLACK stacks therefore draw the same rig in two materials, with no second item id, no
 * registration noise, and no way for the two tiers' animations to drift apart — they are literally
 * the same clips.
 *
 * <p>The blade is <em>energy</em>, not painted metal, so it self-illuminates: an
 * {@link AutoGlowingGeoLayer} re-renders the model full-bright through the tier texture's
 * {@code _glowmask} companion ({@code secret_saber_glowmask.png} / {@code secret_saber_black_glowmask.png}),
 * whose only opaque pixels are the blade islands. That additive pass is what stops the blade from
 * reading as a lambert-lit plastic box — the hot core and edges glow, the hilt (transparent in the
 * mask) stays normally lit. The glow colour is baked into the mask, so it follows the tier for free:
 * a GREEN stack glows green, a BLACK stack glows violet, with no tint code here.
 */
public final class SecretSaberItemRenderer extends GeoItemRenderer<SecretSaberItem> {

    public SecretSaberItemRenderer() {
        super(new SecretSaberItemModel());
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    public ResourceLocation getTextureLocation(SecretSaberItem animatable) {
        ItemStack stack = getCurrentItemStack();
        SaberTier tier = stack.isEmpty() ? SaberTier.GREEN : SaberTier.of(stack);
        return tier == SaberTier.BLACK
                ? SecretSaberItemModel.TEXTURE_BLACK
                : SecretSaberItemModel.TEXTURE_GREEN;
    }
}
