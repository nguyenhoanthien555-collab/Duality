package com.ember.duality.forge.client;

import com.ember.duality.forge.EquinoxForgeBlockItem;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;

import java.util.function.Consumer;

/** Dedicated-server-safe client extension hook for the sculpted 3D Equinox Forge BlockItem. */
public final class EquinoxForgeClientItemBridge {

    private EquinoxForgeClientItemBridge() {}

    public static void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private GeoItemRenderer<EquinoxForgeBlockItem> renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (this.renderer == null) {
                    this.renderer = new GeoItemRenderer<>(new GeoModel<>() {
                        @Override
                        public ResourceLocation getModelResource(EquinoxForgeBlockItem a) {
                            return EquinoxForgeGeoModel.MODEL;
                        }

                        @Override
                        public ResourceLocation getTextureResource(EquinoxForgeBlockItem a) {
                            return EquinoxForgeGeoModel.TEXTURE;
                        }

                        @Override
                        public ResourceLocation getAnimationResource(EquinoxForgeBlockItem a) {
                            return EquinoxForgeGeoModel.ANIM;
                        }
                    });
                }
                return this.renderer;
            }
        });
    }
}
