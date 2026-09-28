package com.ember.duality.trident.client;

import com.ember.duality.Duality;
import com.ember.duality.trident.TridentAspect;
import com.ember.duality.trident.TridentAspectRegistry;
import com.ember.duality.trident.TridentStrikeEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * The ONE renderer behind all nine Aspects. Same model, same rig, same animation set; the only
 * per-Aspect input is the texture, chosen from the entity's synched aspect id.
 *
 * <p>Phase 3 ships two textures: the neutral Phase 1 palette and Water's cyan-accented variant of
 * it — a recolour of the same UV atlas, never a second model. The eight unimplemented Aspects fall
 * back to the neutral texture; they throw and fly like the real weapon, they just have no
 * elemental identity to show yet.
 *
 * <p>The throw pitches the body along its trajectory: a trident lobbed at a zombie below should
 * point down at that zombie, not hover flat at whatever yaw it left the hand with. GeckoLib's
 * default rotation handles the yaw; the pitch is the flight's own, read the same way vanilla's
 * own trident renderer reads it.
 */
public final class TridentStrikeRenderer
        extends GeoEntityRenderer<TridentStrikeEntity> {

    private static final ResourceLocation NEUTRAL = ResourceLocation.fromNamespaceAndPath(
            Duality.MOD_ID, "textures/entity/primordial_trident.png");

    public TridentStrikeRenderer(EntityRendererProvider.Context context) {
        super(context, new TridentStrikeModel());
        // The entity's shadow is the weapon's, not a full block's; the strike flies and a big
        // blob under it reads as a bug rather than a weapon.
        this.shadowRadius = 0.35f;
    }

    @Override
    public ResourceLocation getTextureLocation(TridentStrikeEntity entity) {
        TridentAspect aspect = entity.getAspect();
        if (aspect != null && aspect.implemented()) {
            return ResourceLocation.fromNamespaceAndPath(Duality.MOD_ID,
                    "textures/entity/primordial_trident_" + aspect.id().getPath() + ".png");
        }
        return NEUTRAL;
    }

    @Override
    protected void applyRotations(TridentStrikeEntity animatable, PoseStack poseStack,
                                  float ageInTicks, float rotationYaw, float partialTick) {
        super.applyRotations(animatable, poseStack, ageInTicks, rotationYaw, partialTick);
        float pitch = Mth.lerp(partialTick, animatable.xRotO, animatable.getXRot());
        poseStack.mulPose(Axis.ZP.rotationDegrees(pitch));
    }
}
