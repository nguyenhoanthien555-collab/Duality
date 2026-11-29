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
 * <p>The throw orients the body along its trajectory, exactly like a vanilla trident: the tip leads
 * the flight, tracking both the throw yaw and pitch, so a trident lobbed at a zombie below points
 * down at that zombie instead of hovering flat or tumbling end over end. GeckoLib feeds a non-living
 * entity a rotationYaw of 0, so its default {@code YP(180 - yaw)} would ignore the heading entirely;
 * we override that below and feed the entity's own flight yaw and pitch, read the same way vanilla's
 * {@code ThrownTridentRenderer} reads them.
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
        // Rigid, tip-forward flight (vanilla ThrownTridentRenderer parity). Deliberately does NOT
        // call super: GeckoLib's default applies YP(180 - rotationYaw) with rotationYaw fixed at 0
        // for a non-living entity, which pins the model to one world heading. We supply the flight
        // yaw ourselves (GeckoLib's own 180 - yaw convention, so it tracks the throw correctly),
        // then tilt the +Y-authored tip down the trajectory with the pitch.
        float yaw = Mth.lerp(partialTick, animatable.yRotO, animatable.getYRot());
        float pitch = Mth.lerp(partialTick, animatable.xRotO, animatable.getXRot());
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - yaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F - pitch));
    }
}
