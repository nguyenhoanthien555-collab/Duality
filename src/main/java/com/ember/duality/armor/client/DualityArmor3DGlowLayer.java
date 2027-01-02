package com.ember.duality.armor.client;

import com.ember.duality.Duality;
import com.ember.duality.armor.DualityArmorItem;
import com.ember.duality.armor.DualityArmorTier;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * True 3D sculpted physical armor plate renderer for all 11 {@link DualityArmorTier} sets!
 *
 * <p><b>Zero floating or detached parts:</b> Every 3D armor piece — layered shoulder pauldrons,
 * raised breastplate reliefs, armored collars, waist belts &amp; buckles, hip tassets, gauntlet
 * cuffs, knee-cop shields, armored sabaton toe-caps, and welded helmet crests/crowns/horns —
 * is physically rooted directly into its parent armor surface (local pivot translated to the exact
 * attachment weld point before any angle) and rendered with real directional shading + fullbright
 * true-color glowing inlays (zero blown-out white additive sticks!).
 */
public class DualityArmor3DGlowLayer<T extends LivingEntity, M extends HumanoidModel<T>>
        extends RenderLayer<T, M> {

    private static final ResourceLocation SOLID_WHITE =
            new ResourceLocation(Duality.MOD_ID, "textures/misc/solid_white.png");

    private record TierColors(int plate, int plateDark, int trim, int glowLeft, int glowRight) {}

    private static TierColors colorsOf(DualityArmorTier tier) {
        return switch (tier) {
            case GILDED -> new TierColors(0xDB9E26, 0x9C6512, 0xFFF0B0, 0xFFE470, 0xFFE470);
            case REINFORCED_IRON -> new TierColors(0x8896A8, 0x4E5B6B, 0xDCE6F0, 0xDCE6F0, 0xDCE6F0);
            case REINFORCED_DIAMOND -> new TierColors(0x2EAAC2, 0x16687D, 0xA8F7FF, 0x5CEEFF, 0x5CEEFF);
            case REINFORCED_NETHERITE -> new TierColors(0x3D3644, 0x221D27, 0xD4A238, 0xE8B442, 0xE8B442);
            case CELESTIAL -> new TierColors(0xDCE5EE, 0x99A9BA, 0xE6B532, 0xFFD852, 0xFFD852);
            case EQUILIBRIUM -> new TierColors(0x9BA6BA, 0x566073, 0xD4C08A, 0xF0BE3A, 0x8F5AE8);
            case UNHOLY -> new TierColors(0x2A2536, 0x15121C, 0xB81D3A, 0xE62244, 0xE62244);
            case HEAVY_CELESTIAL -> new TierColors(0xCED8E4, 0x8495A8, 0xF0BC30, 0xFFDC5A, 0xFFDC5A);
            case HEAVY_EQUILIBRIUM -> new TierColors(0x69748C, 0x3A4254, 0xD6B45A, 0xF5C43D, 0x854CE0);
            case HEAVY_UNHOLY -> new TierColors(0x221F2D, 0x110F18, 0xC91E3F, 0xF2264B, 0xF2264B);
            case ECLIPSE -> new TierColors(0x1D202E, 0x0E1018, 0xD9B55A, 0xF5CE5B, 0xF5CE5B);
        };
    }

    public DualityArmor3DGlowLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack ps, MultiBufferSource buffer, int packedLight, T entity,
                       float limbSwing, float limbSwingAmount, float partialTick,
                       float ageInTicks, float netHeadYaw, float headPitch) {
        if (entity.isInvisible()) {
            return;
        }
        DualityArmorTier headTier = tierIn(entity, EquipmentSlot.HEAD);
        DualityArmorTier chestTier = tierIn(entity, EquipmentSlot.CHEST);
        DualityArmorTier legsTier = tierIn(entity, EquipmentSlot.LEGS);
        DualityArmorTier feetTier = tierIn(entity, EquipmentSlot.FEET);
        if (headTier == null && chestTier == null && legsTier == null && feetTier == null) {
            return;
        }

        M parent = this.getParentModel();
        // Single clean solid cutout buffer: normal plates use world packedLight, glowing inlays use FULL_BRIGHT!
        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(SOLID_WHITE));

        if (headTier != null) {
            ps.pushPose();
            parent.head.translateAndRotate(ps);
            renderHelmet3D(ps, vc, packedLight, headTier);
            ps.popPose();
        }
        if (chestTier != null) {
            ps.pushPose();
            parent.body.translateAndRotate(ps);
            renderTorso3D(ps, vc, packedLight, chestTier);
            ps.popPose();

            ps.pushPose();
            parent.rightArm.translateAndRotate(ps);
            renderArm3D(ps, vc, packedLight, chestTier, true);
            ps.popPose();

            ps.pushPose();
            parent.leftArm.translateAndRotate(ps);
            renderArm3D(ps, vc, packedLight, chestTier, false);
            ps.popPose();
        }
        if (legsTier != null) {
            ps.pushPose();
            parent.rightLeg.translateAndRotate(ps);
            renderLeg3D(ps, vc, packedLight, legsTier, true);
            ps.popPose();

            ps.pushPose();
            parent.leftLeg.translateAndRotate(ps);
            renderLeg3D(ps, vc, packedLight, legsTier, false);
            ps.popPose();
        }
        if (feetTier != null) {
            ps.pushPose();
            parent.rightLeg.translateAndRotate(ps);
            renderBoot3D(ps, vc, packedLight, feetTier, true);
            ps.popPose();

            ps.pushPose();
            parent.leftLeg.translateAndRotate(ps);
            renderBoot3D(ps, vc, packedLight, feetTier, false);
            ps.popPose();
        }
    }

    private static DualityArmorTier tierIn(LivingEntity e, EquipmentSlot slot) {
        ItemStack st = e.getItemBySlot(slot);
        return st.getItem() instanceof DualityArmorItem item ? item.tier() : null;
    }

    // =========================================================================
    // 1. HELMET 3D SCULPTED GEOMETRY (100% WELDED TO HELMET SKULL — ZERO FLOATING!)
    // =========================================================================
    private static void renderHelmet3D(PoseStack ps, VertexConsumer vc, int light, DualityArmorTier tier) {
        TierColors c = colorsOf(tier);
        // Vanilla outer helmet skull occupies [-0.3125..0.3125] x [-0.5625..0.0625] x [-0.3125..0.3125]
        switch (tier) {
            case GILDED -> {
                // Flush royal 24K golden brow diadem + welded crown finial + tight temple cheek reliefs
                box(ps, vc, light, -0.32F, -0.58F, -0.35F, 0.64F, 0.10F, 0.07F, c.trim);
                box(ps, vc, light, -0.09F, -0.66F, -0.355F, 0.18F, 0.11F, 0.07F, c.trim);
                box(ps, vc, light, -0.345F, -0.48F, -0.22F, 0.05F, 0.24F, 0.34F, c.trim);
                box(ps, vc, light, 0.295F, -0.48F, -0.22F, 0.05F, 0.24F, 0.34F, c.trim);
            }
            case REINFORCED_IRON -> {
                // Welded steel knight comb crest + overhanging visor brow + armored cheek guards
                box(ps, vc, light, -0.065F, -0.64F, -0.30F, 0.13F, 0.10F, 0.62F, c.plate);
                box(ps, vc, light, -0.035F, -0.665F, -0.26F, 0.07F, 0.035F, 0.54F, c.trim);
                box(ps, vc, light, -0.335F, -0.49F, -0.365F, 0.67F, 0.09F, 0.09F, c.trim);
                box(ps, vc, light, -0.35F, -0.38F, -0.28F, 0.06F, 0.28F, 0.24F, c.plateDark);
                box(ps, vc, light, 0.29F, -0.38F, -0.28F, 0.06F, 0.28F, 0.24F, c.plateDark);
            }
            case REINFORCED_DIAMOND -> {
                // Flush faceted diamond brow + welded central crest + glowing crystal brow gem + tight cheek plates
                box(ps, vc, light, -0.075F, -0.66F, -0.28F, 0.15F, 0.12F, 0.58F, c.plate);
                box(ps, vc, light, -0.34F, -0.52F, -0.365F, 0.68F, 0.095F, 0.09F, c.trim);
                box(ps, vc, LightTexture.FULL_BRIGHT, -0.065F, -0.57F, -0.385F, 0.13F, 0.11F, 0.05F, c.glowLeft);
                box(ps, vc, light, -0.355F, -0.46F, -0.24F, 0.06F, 0.30F, 0.34F, c.plate);
                box(ps, vc, light, 0.295F, -0.46F, -0.24F, 0.06F, 0.30F, 0.34F, c.plate);
            }
            case REINFORCED_NETHERITE -> {
                // Heavy volcanic sallet dorsal crest + brushed-gold brow bar + forged obsidian jaw bevor
                box(ps, vc, light, -0.09F, -0.64F, -0.31F, 0.18F, 0.10F, 0.64F, c.plateDark);
                box(ps, vc, light, -0.045F, -0.665F, -0.28F, 0.09F, 0.04F, 0.58F, c.trim);
                box(ps, vc, light, -0.345F, -0.52F, -0.37F, 0.69F, 0.095F, 0.10F, c.trim);
                box(ps, vc, light, -0.335F, -0.17F, -0.36F, 0.67F, 0.17F, 0.10F, c.plate);
                box(ps, vc, LightTexture.FULL_BRIGHT, -0.20F, -0.50F, -0.385F, 0.40F, 0.038F, 0.025F, c.glowLeft);
            }
            case CELESTIAL, HEAVY_CELESTIAL -> {
                boolean heavy = tier == DualityArmorTier.HEAVY_CELESTIAL;
                // Welded solar crown crest + tightly-attached swept golden wing-reliefs hugging the helmet temples!
                float crestH = heavy ? 0.19F : 0.14F;
                box(ps, vc, light, -0.34F, -0.54F, -0.365F, 0.68F, 0.095F, 0.09F, c.trim);
                box(ps, vc, light, -0.095F, -0.56F - crestH, -0.32F, 0.19F, crestH + 0.04F, 0.64F, c.trim);
                box(ps, vc, LightTexture.FULL_BRIGHT, -0.06F, -0.585F - crestH, -0.30F, 0.12F, 0.045F, 0.60F, c.glowLeft);
                if (heavy) {
                    box(ps, vc, light, -0.335F, -0.16F, -0.36F, 0.67F, 0.16F, 0.10F, c.plate);
                    box(ps, vc, light, -0.055F, -0.49F, -0.375F, 0.11F, 0.34F, 0.05F, c.trim);
                }
                // Welded side temple wing-fins pivoted DIRECTLY at the helmet side wall (±0.31, -0.46, -0.10) — ZERO GAP!
                for (int side : new int[]{-1, 1}) {
                    ps.pushPose();
                    ps.translate(side * 0.31F, -0.44F, -0.08F);
                    ps.mulPose(Axis.XP.rotation(0.24F));
                    ps.mulPose(Axis.YP.rotation(side * 0.18F));
                    float ox = side < 0 ? -0.065F : 0.0F;
                    box(ps, vc, light, ox, -0.08F, -0.06F, 0.065F, 0.22F, 0.34F, c.plate);
                    box(ps, vc, LightTexture.FULL_BRIGHT, ox + (side < 0 ? -0.025F : 0.025F), -0.14F, 0.06F, 0.045F, heavy ? 0.20F : 0.16F, 0.26F, c.glowLeft);
                    ps.popPose();
                }
            }
            case EQUILIBRIUM, HEAVY_EQUILIBRIUM -> {
                boolean heavy = tier == DualityArmorTier.HEAVY_EQUILIBRIUM;
                // Welded bilateral Gold (left) / Amethyst (right) twin helmet ridges + cheek plates + central nasal
                box(ps, vc, light, -0.345F, -0.54F, -0.37F, 0.69F, 0.095F, 0.095F, c.plateDark);
                box(ps, vc, light, -0.045F, -0.54F, -0.385F, 0.09F, 0.42F, 0.06F, c.trim);
                // Left ridge & cheek (Gold)
                box(ps, vc, light, -0.23F, heavy ? -0.68F : -0.64F, -0.30F, 0.11F, heavy ? 0.14F : 0.10F, 0.60F, c.glowLeft);
                box(ps, vc, LightTexture.FULL_BRIGHT, -0.215F, heavy ? -0.70F : -0.66F, -0.28F, 0.08F, 0.035F, 0.56F, c.glowLeft);
                box(ps, vc, light, -0.355F, -0.44F, -0.24F, 0.055F, 0.30F, 0.30F, c.glowLeft);
                // Right ridge & cheek (Amethyst)
                box(ps, vc, light, 0.12F, heavy ? -0.68F : -0.64F, -0.30F, 0.11F, heavy ? 0.14F : 0.10F, 0.60F, c.glowRight);
                box(ps, vc, LightTexture.FULL_BRIGHT, 0.135F, heavy ? -0.70F : -0.66F, -0.28F, 0.08F, 0.035F, 0.56F, c.glowRight);
                box(ps, vc, light, 0.30F, -0.44F, -0.24F, 0.055F, 0.30F, 0.30F, c.glowRight);
                if (heavy) {
                    box(ps, vc, light, -0.345F, -0.17F, -0.37F, 0.69F, 0.17F, 0.11F, c.plate);
                }
            }
            case UNHOLY, HEAVY_UNHOLY -> {
                boolean heavy = tier == DualityArmorTier.HEAVY_UNHOLY;
                // Welded horned obsidian helm + glowing crimson eyes + horns pivoted DIRECTLY at brow root (ZERO GAP!)
                box(ps, vc, light, -0.345F, -0.54F, -0.37F, 0.69F, 0.105F, 0.10F, c.plate);
                box(ps, vc, light, -0.335F, -0.17F, -0.36F, 0.67F, 0.17F, 0.10F, c.plateDark);
                box(ps, vc, light, -0.055F, -0.62F, -0.375F, 0.11F, 0.14F, 0.08F, c.trim);
                // Crisp fullbright blood-crimson twin eye-slits
                box(ps, vc, LightTexture.FULL_BRIGHT, -0.20F, -0.385F, -0.36F, 0.12F, 0.05F, 0.03F, c.glowLeft);
                box(ps, vc, LightTexture.FULL_BRIGHT, 0.08F, -0.385F, -0.36F, 0.12F, 0.05F, 0.03F, c.glowLeft);
                // Physically welded curved horns rooted directly into the helmet top-sides (±0.26, -0.54, -0.18)
                for (int side : new int[]{-1, 1}) {
                    ps.pushPose();
                    ps.translate(side * 0.26F, -0.52F, -0.16F);
                    ps.mulPose(Axis.XP.rotation(-0.22F));
                    ps.mulPose(Axis.ZP.rotation(side * (heavy ? 0.28F : 0.20F)));
                    float w1 = heavy ? 0.11F : 0.095F;
                    float h1 = heavy ? 0.22F : 0.17F;
                    box(ps, vc, light, -w1 * 0.5F, -h1, -w1 * 0.5F, w1, h1 + 0.04F, w1, c.plateDark);
                    // Tapered crimson horn tip welded directly onto the top of the horn base
                    ps.translate(0.0F, -h1 + 0.01F, 0.0F);
                    ps.mulPose(Axis.ZP.rotation(side * -0.18F));
                    float w2 = heavy ? 0.075F : 0.065F;
                    float h2 = heavy ? 0.15F : 0.11F;
                    box(ps, vc, LightTexture.FULL_BRIGHT, -w2 * 0.5F, -h2, -w2 * 0.5F, w2, h2 + 0.02F, w2, c.glowLeft);
                    ps.popPose();
                }
            }
            case ECLIPSE -> {
                // Apex Sovereign Obsidian Helm: Welded golden crown spire + flush swept brow diadem + piercing golden eyes!
                box(ps, vc, light, -0.35F, -0.55F, -0.375F, 0.70F, 0.095F, 0.11F, c.trim);
                box(ps, vc, light, -0.34F, -0.17F, -0.365F, 0.68F, 0.17F, 0.11F, c.plate);
                box(ps, vc, light, -0.095F, -0.66F, -0.30F, 0.19F, 0.12F, 0.62F, c.plateDark);
                // Welded central golden crown spire rooted cleanly into brow & crown
                box(ps, vc, light, -0.085F, -0.76F, -0.375F, 0.17F, 0.24F, 0.10F, c.trim);
                box(ps, vc, LightTexture.FULL_BRIGHT, -0.05F, -0.79F, -0.385F, 0.10F, 0.22F, 0.05F, c.glowLeft);
                // Piercing fullbright golden eye slits
                box(ps, vc, LightTexture.FULL_BRIGHT, -0.20F, -0.385F, -0.365F, 0.12F, 0.05F, 0.03F, c.glowLeft);
                box(ps, vc, LightTexture.FULL_BRIGHT, 0.08F, -0.385F, -0.365F, 0.12F, 0.05F, 0.03F, c.glowLeft);
                // Tightly welded sovereign temple crests hugging the helmet sides (ZERO GAP!)
                for (int side : new int[]{-1, 1}) {
                    ps.pushPose();
                    ps.translate(side * 0.315F, -0.48F, -0.12F);
                    ps.mulPose(Axis.XP.rotation(0.20F));
                    float ox = side < 0 ? -0.06F : 0.0F;
                    box(ps, vc, light, ox, -0.10F, -0.04F, 0.06F, 0.24F, 0.34F, c.plateDark);
                    box(ps, vc, LightTexture.FULL_BRIGHT, ox + (side < 0 ? -0.02F : 0.02F), -0.14F, 0.02F, 0.04F, 0.16F, 0.24F, c.glowLeft);
                    ps.popPose();
                }
            }
        }
    }

    // =========================================================================
    // 2. CHESTPLATE TORSO 3D SCULPTING (raised breastplate, medallions, belt, hip tassets)
    // =========================================================================
    private static void renderTorso3D(PoseStack ps, VertexConsumer vc, int light, DualityArmorTier tier) {
        TierColors c = colorsOf(tier);
        boolean heavy = tier.isHeavy() || tier == DualityArmorTier.ECLIPSE;
        boolean mid = tier.isAnimated() && !heavy;

        float depth = heavy ? 0.10F : (mid ? 0.08F : 0.06F);
        box(ps, vc, light, -0.27F, 0.06F, -0.19F - depth, 0.54F, 0.34F, depth, c.plate);
        box(ps, vc, light, -0.25F, 0.08F, 0.19F, 0.50F, 0.34F, depth * 0.85F, c.plateDark);
        // Sculpted collar + waist belt & buckle
        box(ps, vc, light, -0.30F, 0.00F, -0.225F, 0.60F, 0.075F, 0.45F, c.trim);
        box(ps, vc, light, -0.305F, 0.53F, -0.225F, 0.61F, 0.105F, 0.45F, c.plateDark);
        box(ps, vc, light, -0.105F, 0.505F, -0.255F, 0.21F, 0.155F, 0.07F, c.trim);

        // Tier-signature raised 3D sternum centerpiece (100% welded onto breastplate!)
        switch (tier) {
            case GILDED -> box(ps, vc, light, -0.13F, 0.12F, -0.285F, 0.26F, 0.22F, 0.055F, c.trim);
            case REINFORCED_IRON -> box(ps, vc, light, -0.065F, 0.08F, -0.285F, 0.13F, 0.32F, 0.055F, c.trim);
            case REINFORCED_DIAMOND -> {
                box(ps, vc, light, -0.135F, 0.11F, -0.285F, 0.27F, 0.23F, 0.055F, c.trim);
                box(ps, vc, LightTexture.FULL_BRIGHT, -0.085F, 0.15F, -0.31F, 0.17F, 0.15F, 0.04F, c.glowLeft);
            }
            case REINFORCED_NETHERITE -> {
                box(ps, vc, light, -0.145F, 0.12F, -0.285F, 0.29F, 0.095F, 0.055F, c.trim);
                box(ps, vc, light, -0.075F, 0.20F, -0.285F, 0.15F, 0.11F, 0.055F, c.trim);
                box(ps, vc, LightTexture.FULL_BRIGHT, -0.055F, 0.14F, -0.305F, 0.11F, 0.09F, 0.035F, c.glowLeft);
            }
            case CELESTIAL, HEAVY_CELESTIAL -> {
                box(ps, vc, light, -0.15F, 0.11F, -0.305F, 0.30F, 0.25F, 0.055F, c.trim);
                box(ps, vc, LightTexture.FULL_BRIGHT, -0.10F, 0.15F, -0.335F, 0.20F, 0.17F, 0.045F, c.glowLeft);
            }
            case EQUILIBRIUM, HEAVY_EQUILIBRIUM -> {
                box(ps, vc, light, -0.038F, 0.07F, -0.305F, 0.076F, 0.36F, 0.06F, c.trim);
                box(ps, vc, LightTexture.FULL_BRIGHT, -0.16F, 0.13F, -0.32F, 0.12F, 0.23F, 0.045F, c.glowLeft);
                box(ps, vc, LightTexture.FULL_BRIGHT, 0.04F, 0.13F, -0.32F, 0.12F, 0.23F, 0.045F, c.glowRight);
            }
            case UNHOLY, HEAVY_UNHOLY -> {
                box(ps, vc, light, -0.15F, 0.12F, -0.305F, 0.30F, 0.25F, 0.045F, c.plateDark);
                ps.pushPose();
                ps.translate(0.0F, 0.24F, -0.32F);
                ps.mulPose(Axis.ZP.rotation((float) (Math.PI / 4.0)));
                box(ps, vc, LightTexture.FULL_BRIGHT, -0.095F, -0.095F, -0.025F, 0.19F, 0.19F, 0.05F, c.glowLeft);
                ps.popPose();
            }
            case ECLIPSE -> {
                // Raised 3D Solar-Eclipse Ring (crisp fullbright golden ring around pitch-black void center!)
                box(ps, vc, light, -0.17F, 0.105F, -0.32F, 0.34F, 0.30F, 0.05F, c.trim);
                box(ps, vc, LightTexture.FULL_BRIGHT, -0.145F, 0.13F, -0.345F, 0.29F, 0.25F, 0.045F, c.glowLeft);
                box(ps, vc, light, -0.085F, 0.185F, -0.365F, 0.17F, 0.145F, 0.035F, 0x050508);
            }
        }

        // Welded hip tassets pivoted directly at the belt sides (±0.28, 0.60, 0)
        if (heavy || mid || tier == DualityArmorTier.REINFORCED_NETHERITE) {
            float tLen = heavy ? 0.26F : 0.20F;
            for (int side : new int[]{-1, 1}) {
                ps.pushPose();
                ps.translate(side * 0.285F, 0.60F, 0.0F);
                ps.mulPose(Axis.ZP.rotation(side * -0.12F));
                float tx = side < 0 ? -0.075F : 0.0F;
                int tCol = (tier == DualityArmorTier.EQUILIBRIUM || tier == DualityArmorTier.HEAVY_EQUILIBRIUM)
                        ? (side < 0 ? c.glowLeft : c.glowRight) : c.plate;
                box(ps, vc, light, tx, 0.0F, -0.195F, 0.075F, tLen, 0.39F, tCol);
                box(ps, vc, light, tx + (side < 0 ? -0.01F : 0.01F), tLen - 0.045F, -0.205F, 0.075F, 0.045F, 0.41F, c.trim);
                ps.popPose();
            }
        }
    }

    // =========================================================================
    // 3. SHOULDER PAULDRONS & GAUNTLETS (100% WELDED LAYERED PAULDRONS — ZERO FLOATING!)
    // =========================================================================
    private static void renderArm3D(PoseStack ps, VertexConsumer vc, int light,
                                    DualityArmorTier tier, boolean rightArm) {
        TierColors c = colorsOf(tier);
        boolean heavy = tier.isHeavy() || tier == DualityArmorTier.ECLIPSE;
        boolean mid = tier.isAnimated() && !heavy;

        float armCenterX = rightArm ? -0.0625F : 0.0625F;
        float pW = heavy ? 0.40F : (mid ? 0.36F : 0.33F);
        float pH = heavy ? 0.29F : (mid ? 0.25F : 0.21F);
        float pD = heavy ? 0.41F : (mid ? 0.37F : 0.34F);
        float sideSign = rightArm ? -1.0F : 1.0F;
        float px0 = armCenterX - pW * 0.5F + sideSign * 0.03F;

        int pauldronColor = (tier == DualityArmorTier.EQUILIBRIUM || tier == DualityArmorTier.HEAVY_EQUILIBRIUM)
                ? (rightArm ? c.glowLeft : c.glowRight) : c.plate;

        // Main sculpted arched shoulder pauldron + upper trim cap + overlapping second lame
        box(ps, vc, light, px0, -0.20F, -pD * 0.5F, pW, pH, pD, pauldronColor);
        box(ps, vc, light, px0 + 0.03F, -0.25F, -pD * 0.44F, pW - 0.06F, 0.065F, pD * 0.88F, c.trim);
        if (heavy || tier == DualityArmorTier.REINFORCED_IRON || tier == DualityArmorTier.REINFORCED_NETHERITE) {
            box(ps, vc, light, px0 + (rightArm ? -0.015F : 0.015F), -0.20F + pH - 0.03F, -pD * 0.47F,
                    pW, 0.095F, pD * 0.94F, c.plateDark);
        }

        // Welded tiered outer shoulder flange (pivoted DIRECTLY at pauldron top outer corner — ZERO GAP!)
        if (tier != DualityArmorTier.GILDED && tier != DualityArmorTier.REINFORCED_IRON) {
            float hingeX = rightArm ? px0 + 0.04F : (px0 + pW - 0.04F);
            ps.pushPose();
            ps.translate(hingeX, -0.20F, 0.0F);
            ps.mulPose(Axis.ZP.rotation(sideSign * 0.22F));
            float fx = rightArm ? -0.085F : 0.0F;
            float fh = heavy ? 0.16F : 0.12F;
            int flangeCol = (tier == DualityArmorTier.EQUILIBRIUM || tier == DualityArmorTier.HEAVY_EQUILIBRIUM)
                    ? (rightArm ? c.glowLeft : c.glowRight)
                    : (tier == DualityArmorTier.CELESTIAL || tier == DualityArmorTier.HEAVY_CELESTIAL ? c.trim : c.plateDark);
            int tipLight = tier.isAnimated() ? LightTexture.FULL_BRIGHT : light;
            int tipCol = (tier == DualityArmorTier.EQUILIBRIUM || tier == DualityArmorTier.HEAVY_EQUILIBRIUM)
                    ? (rightArm ? c.glowLeft : c.glowRight) : c.glowLeft;
            box(ps, vc, light, fx, -fh, -0.14F, 0.085F, fh + 0.05F, 0.28F, flangeCol);
            box(ps, vc, tipLight, fx + (rightArm ? -0.015F : 0.015F), -fh - 0.035F, -0.11F, 0.055F, 0.055F, 0.22F, tipCol);
            ps.popPose();
        }

        // Sculpted 3D forearm vambrace gauntlet cuff
        box(ps, vc, light, armCenterX - 0.17F, 0.34F, -0.17F, 0.34F, 0.21F, 0.34F, c.plateDark);
        box(ps, vc, light, armCenterX - 0.18F, 0.48F, -0.18F, 0.36F, 0.065F, 0.36F, c.trim);
    }

    // =========================================================================
    // 4. LEGGINGS 3D KNEE-COP SHIELDS & OUTER THIGH PLATES
    // =========================================================================
    private static void renderLeg3D(PoseStack ps, VertexConsumer vc, int light,
                                    DualityArmorTier tier, boolean rightLeg) {
        TierColors c = colorsOf(tier);
        boolean heavy = tier.isHeavy() || tier == DualityArmorTier.ECLIPSE;
        int sideAccent = (tier == DualityArmorTier.EQUILIBRIUM || tier == DualityArmorTier.HEAVY_EQUILIBRIUM)
                ? (rightLeg ? c.glowLeft : c.glowRight) : c.trim;

        float kW = heavy ? 0.26F : 0.22F;
        float kH = heavy ? 0.20F : 0.16F;
        box(ps, vc, light, -kW * 0.5F, 0.23F, -0.215F, kW, kH, 0.075F, c.plate);
        box(ps, vc, light, -kW * 0.35F, 0.26F, -0.24F, kW * 0.70F, kH * 0.62F, 0.045F, sideAccent);
        float tx = rightLeg ? -0.205F : 0.14F;
        box(ps, vc, light, tx, 0.05F, -0.14F, 0.065F, 0.28F, 0.28F, c.plateDark);

        if (tier.isAnimated()) {
            int kGlow = (tier == DualityArmorTier.EQUILIBRIUM || tier == DualityArmorTier.HEAVY_EQUILIBRIUM)
                    ? (rightLeg ? c.glowLeft : c.glowRight) : c.glowLeft;
            box(ps, vc, LightTexture.FULL_BRIGHT, -0.055F, 0.28F, -0.258F, 0.11F, 0.075F, 0.03F, kGlow);
        }
    }

    // =========================================================================
    // 5. BOOTS 3D SABATON TOE-CAPS, ANKLE CUFFS & WELDED ANKLE SPURS
    // =========================================================================
    private static void renderBoot3D(PoseStack ps, VertexConsumer vc, int light,
                                     DualityArmorTier tier, boolean rightLeg) {
        TierColors c = colorsOf(tier);
        int spurCol = (tier == DualityArmorTier.EQUILIBRIUM || tier == DualityArmorTier.HEAVY_EQUILIBRIUM)
                ? (rightLeg ? c.glowLeft : c.glowRight) : c.trim;

        // Raised armored ankle cuff + sculpted armored sabaton toe-cap
        box(ps, vc, light, -0.185F, 0.45F, -0.185F, 0.37F, 0.105F, 0.37F, c.trim);
        box(ps, vc, light, -0.165F, 0.62F, -0.255F, 0.33F, 0.135F, 0.115F, c.plate);

        // Flush welded ankle guard relief (ZERO floating!)
        if (tier.isAnimated()) {
            float sx = rightLeg ? -0.225F : 0.175F;
            box(ps, vc, light, sx, 0.46F, -0.04F, 0.05F, 0.13F, 0.20F, spurCol);
        }
    }

    // =========================================================================
    // LOW-LEVEL DIRECTIONALLY-SHADED 3D BOX HELPER
    // =========================================================================
    private static void box(PoseStack ps, VertexConsumer vc, int light,
                            float x0, float y0, float z0, float w, float h, float d, int rgb) {
        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;
        Matrix4f m = ps.last().pose();
        Matrix3f n = ps.last().normal();
        float x1 = x0 + w;
        float y1 = y0 + h;
        float z1 = z0 + d;

        litQuad(m, n, vc, light, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, 0, 0, -1, r, g, b, 1.0F);
        litQuad(m, n, vc, light, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1, 0, 0, 1, r * 0.94F, g * 0.94F, b * 0.94F, 1.0F);
        litQuad(m, n, vc, light, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1, -1, 0, 0, r * 0.88F, g * 0.88F, b * 0.88F, 1.0F);
        litQuad(m, n, vc, light, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, 1, 0, 0, r * 0.88F, g * 0.88F, b * 0.88F, 1.0F);
        litQuad(m, n, vc, light, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, 0, -1, 0, Math.min(1.0F, r * 1.08F), Math.min(1.0F, g * 1.08F), Math.min(1.0F, b * 1.08F), 1.0F);
        litQuad(m, n, vc, light, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, 0, 1, 0, r * 0.76F, g * 0.76F, b * 0.76F, 1.0F);
    }

    private static void litQuad(Matrix4f m, Matrix3f n, VertexConsumer vc, int light,
                                float x0, float y0, float z0, float x1, float y1, float z1,
                                float x2, float y2, float z2, float x3, float y3, float z3,
                                float nx, float ny, float nz, float r, float g, float b, float a) {
        vc.vertex(m, x0, y0, z0).color(r, g, b, a).uv(0.0F, 0.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
        vc.vertex(m, x1, y1, z1).color(r, g, b, a).uv(1.0F, 0.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
        vc.vertex(m, x2, y2, z2).color(r, g, b, a).uv(1.0F, 1.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
        vc.vertex(m, x3, y3, z3).color(r, g, b, a).uv(0.0F, 1.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
    }
}
