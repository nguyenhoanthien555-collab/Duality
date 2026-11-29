package com.ember.duality.boss.client;

import com.ember.duality.boss.ArbiterProxyEntity;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;

/**
 * The B2 proxy renderer: no body, no texture of its own — the {@code ProjectileRenderer} pattern.
 *
 * <p>The proxy's visible presence is its always-on name tag (set on the entity) plus the
 * Light/Dark particle column the handler streams server-side around whatever stands there —
 * doc 09 §12.1's particles, honestly rendered by the server while the form itself does not exist.
 * The GeckoLib entity that replaces this proxy (D3) brings its own model, renderer and textures,
 * and this class is deleted with it.
 *
 * <p>{@link #getTextureLocation} is abstract and must return something, but nothing is drawn with
 * it — {@link EntityRenderer} renders only the name tag — so it points at an existing Duality
 * texture rather than minting a placeholder asset.
 */
public class ArbiterProxyRenderer extends EntityRenderer<ArbiterProxyEntity> {

    private static final ResourceLocation UNUSED_TEXTURE =
            new ResourceLocation("duality", "textures/entity/warden_dragon.png");

    public ArbiterProxyRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Nonnull
    @Override
    public ResourceLocation getTextureLocation(@Nonnull ArbiterProxyEntity entity) {
        return UNUSED_TEXTURE;
    }
}
