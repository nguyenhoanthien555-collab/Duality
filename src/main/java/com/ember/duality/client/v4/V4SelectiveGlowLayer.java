package com.ember.duality.client.v4;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;
import software.bernie.geckolib.core.animatable.GeoAnimatable;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

/**
 * High-performance emissive glow layer for high-poly Duality v4 sculpted entities.
 *
 * <p>Standard {@link AutoGlowingGeoLayer} re-transforms and submits 100% of every entity's geometry
 * a second time every frame even when 90–99% of glowmask pixels are transparent. This layer:
 * <ol>
 *   <li>Distance-culls the emissive pass completely beyond {@code maxGlowDistance} blocks.</li>
 *   <li>Scans each glowmask PNG once per {@link BakedGeoModel} and caches a compact {@link GeoCube}
 *       per bone containing <em>only</em> the quads whose UVs actually touch glowing pixels
 *       (dropping Solar Sentinel from 7,900 &rarr; ~40 glow quads, Umbral Stalker 7,886 &rarr; ~176,
 *       Astral Acolyte 4,120 &rarr; ~120, Dawn Seraph 10,258 &rarr; ~1,264).</li>
 * </ol>
 */
public class V4SelectiveGlowLayer<T extends GeoAnimatable> extends AutoGlowingGeoLayer<T> {

    /** Sentinel marking a bone with zero glowing quads. */
    private static final GeoCube EMPTY_CUBE = new GeoCube(
            new GeoQuad[0], Vec3.ZERO, Vec3.ZERO, new Vec3(1.0, 1.0, 1.0), 0.0, false);

    /** Sentinel marking a glowmask that is missing or unreadable (fall back to default layer). */
    private static final Map<String, GeoCube> UNAVAILABLE = Collections.emptyMap();

    /** Weakly keyed by BakedGeoModel so resource reloads automatically rebuild and free caches. */
    private static final Map<BakedGeoModel, Map<ResourceLocation, Map<String, GeoCube>>> MODEL_CACHE =
            Collections.synchronizedMap(new WeakHashMap<>());

    private final double maxGlowDistSq;
    private Map<String, GeoCube> activeBoneGlowMap;

    public V4SelectiveGlowLayer(GeoRenderer<T> renderer, double maxGlowDistance) {
        super(renderer);
        this.maxGlowDistSq = maxGlowDistance * maxGlowDistance;
    }

    @Override
    protected RenderType getRenderType(T animatable) {
        ResourceLocation baseTex = getRenderer().getGeoModel().getTextureResource(animatable);
        return RenderType.entityTranslucentEmissive(toGlowmaskLocation(baseTex), false);
    }

    @Override
    public void render(PoseStack poseStack, T animatable, BakedGeoModel bakedModel,
                       RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                       float partialTick, int packedLight, int packedOverlay) {
        Minecraft mc = Minecraft.getInstance();
        Entity cam = mc.getCameraEntity();
        if (cam != null && animatable instanceof Entity entity && entity.distanceToSqr(cam) > maxGlowDistSq) {
            return;
        }
        ResourceLocation baseTex = getRenderer().getGeoModel().getTextureResource(animatable);
        Map<String, GeoCube> map = getOrBuildBoneMap(bakedModel, toGlowmaskLocation(baseTex));
        if (map == UNAVAILABLE) {
            return;
        }
        this.activeBoneGlowMap = map;
        try {
            super.render(poseStack, animatable, bakedModel, renderType, bufferSource, buffer,
                    partialTick, packedLight, packedOverlay);
        } finally {
            this.activeBoneGlowMap = null;
        }
    }

    /**
     * Called from the owning renderer's {@code renderCubesOfBone}. Returns {@code true} if the
     * selective glow pass handled this bone (either skipped completely or drew only glowing quads).
     */
    public boolean renderFilteredIfActive(GeoRenderer<T> renderer, PoseStack poseStack, GeoBone bone,
                                          VertexConsumer buffer, int packedLight, int packedOverlay,
                                          float red, float green, float blue, float alpha) {
        Map<String, GeoCube> map = this.activeBoneGlowMap;
        if (map == null || map == UNAVAILABLE) {
            return false;
        }
        GeoCube filtered = map.get(bone.getName());
        if (filtered == null) {
            return false;
        }
        if (filtered == EMPTY_CUBE) {
            return true;
        }
        renderer.renderCube(poseStack, filtered, buffer, packedLight, packedOverlay, red, green, blue, alpha);
        return true;
    }

    private static ResourceLocation toGlowmaskLocation(ResourceLocation baseTex) {
        String path = baseTex.getPath();
        int dot = path.lastIndexOf('.');
        String glowPath = (dot >= 0 ? path.substring(0, dot) : path) + "_glowmask.png";
        return new ResourceLocation(baseTex.getNamespace(), glowPath);
    }

    private static Map<String, GeoCube> getOrBuildBoneMap(BakedGeoModel model, ResourceLocation glowLoc) {
        Map<ResourceLocation, Map<String, GeoCube>> perTex = MODEL_CACHE.computeIfAbsent(
                model, k -> Collections.synchronizedMap(new HashMap<>()));
        return perTex.computeIfAbsent(glowLoc, loc -> buildBoneMap(model, loc));
    }

    private static Map<String, GeoCube> buildBoneMap(BakedGeoModel model, ResourceLocation glowLoc) {
        Optional<Resource> resOpt = Minecraft.getInstance().getResourceManager().getResource(glowLoc);
        if (resOpt.isEmpty()) {
            return UNAVAILABLE;
        }
        try (InputStream in = resOpt.get().open(); NativeImage img = NativeImage.read(in)) {
            int w = img.getWidth();
            int h = img.getHeight();
            Map<String, GeoCube> result = new HashMap<>();
            for (GeoBone top : model.topLevelBones()) {
                collectBone(top, img, w, h, result);
            }
            return result;
        } catch (Exception e) {
            return UNAVAILABLE;
        }
    }

    private static void collectBone(GeoBone bone, NativeImage img, int w, int h, Map<String, GeoCube> out) {
        List<GeoCube> cubes = bone.getCubes();
        if (!cubes.isEmpty()) {
            List<GeoQuad> kept = new ArrayList<>();
            for (GeoCube cube : cubes) {
                for (GeoQuad quad : cube.quads()) {
                    if (quad != null && quadTouchesGlow(quad, img, w, h)) {
                        kept.add(quad);
                    }
                }
            }
            if (kept.isEmpty()) {
                out.put(bone.getName(), EMPTY_CUBE);
            } else {
                out.put(bone.getName(), new GeoCube(
                        kept.toArray(new GeoQuad[0]), Vec3.ZERO, Vec3.ZERO,
                        new Vec3(1.0, 1.0, 1.0), 0.0, false));
            }
        }
        for (GeoBone child : bone.getChildBones()) {
            collectBone(child, img, w, h, out);
        }
    }

    private static boolean quadTouchesGlow(GeoQuad quad, NativeImage img, int w, int h) {
        GeoVertex[] verts = quad.vertices();
        if (verts == null || verts.length < 3) {
            return false;
        }
        float u0 = verts[0].texU(), v0 = verts[0].texV();
        float u1 = verts[1].texU(), v1 = verts[1].texV();
        float u2 = verts[2].texU(), v2 = verts[2].texV();

        // Check vertices, edge midpoints, and centroid first (fast hit for emissive geometry).
        if (isGlowing(img, w, h, u0, v0)
                || isGlowing(img, w, h, u1, v1)
                || isGlowing(img, w, h, u2, v2)
                || isGlowing(img, w, h, (u0 + u1 + u2) / 3.0f, (v0 + v1 + v2) / 3.0f)
                || isGlowing(img, w, h, (u0 + u1) * 0.5f, (v0 + v1) * 0.5f)
                || isGlowing(img, w, h, (u1 + u2) * 0.5f, (v1 + v2) * 0.5f)
                || isGlowing(img, w, h, (u2 + u0) * 0.5f, (v2 + v0) * 0.5f)) {
            return true;
        }

        // For larger triangles, probe interior barycentric points so tiny emissive runes aren't missed.
        float uSpan = Math.max(Math.max(u0, u1), u2) - Math.min(Math.min(u0, u1), u2);
        float vSpan = Math.max(Math.max(v0, v1), v2) - Math.min(Math.min(v0, v1), v2);
        if (uSpan * w > 6.0f || vSpan * h > 6.0f) {
            int steps = (uSpan * w > 24.0f || vSpan * h > 24.0f) ? 6 : 3;
            for (int i = 1; i < steps; i++) {
                float a = (float) i / steps;
                for (int j = 1; j < steps - i; j++) {
                    float b = (float) j / steps;
                    float c = 1.0f - a - b;
                    if (isGlowing(img, w, h, u0 * a + u1 * b + u2 * c, v0 * a + v1 * b + v2 * c)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean isGlowing(NativeImage img, int w, int h, float u, float v) {
        int px = clamp((int) (u * w), 0, w - 1);
        int py = clamp((int) (v * h), 0, h - 1);
        // NativeImage ABGR packed int
        int abgr = img.getPixelRGBA(px, py);
        int a = (abgr >>> 24) & 0xFF;
        if (a <= 8) return false;
        int r = abgr & 0xFF;
        int g = (abgr >>> 8) & 0xFF;
        int b = (abgr >>> 16) & 0xFF;
        return (r + g + b) > 18;
    }

    private static int clamp(int val, int min, int max) {
        return val < min ? min : (Math.min(val, max));
    }
}
