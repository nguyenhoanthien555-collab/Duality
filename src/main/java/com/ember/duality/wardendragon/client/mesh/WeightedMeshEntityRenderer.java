package com.ember.duality.wardendragon.client.mesh;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.core.animatable.GeoAnimatable;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** Shared weighted-mesh renderer used by preview and production bindings. */
public abstract class WeightedMeshEntityRenderer<T extends Entity & GeoAnimatable>
        extends GeoEntityRenderer<T> {
    private static final int MAX_BATCH_TRIANGLES = 16_383;
    private static final double FULL_RATE_DISTANCE_SQR = 24.0 * 24.0;
    private static final double HALF_RATE_DISTANCE_SQR = 48.0 * 48.0;
    private static final double QUARTER_RATE_DISTANCE_SQR = 80.0 * 80.0;
    /** Minimum wall-clock gap between CPU skinning passes (30 Hz cap) so high-FPS shaders never burn CPU re-skinning a 20 TPS boss. */
    private static final long MIN_CPU_SKIN_NANOS = 33_333_333L;
    private static final java.util.concurrent.atomic.AtomicBoolean LOGGED_GPU_BYPASS =
            new java.util.concurrent.atomic.AtomicBoolean(false);

    private final boolean requireFullMesh;
    private final TrackedBoneBindingCache bindings = new TrackedBoneBindingCache();
    private final WeightedRenderInvocationStack invocations =
            new WeightedRenderInvocationStack();
    private final ArrayDeque<RenderState> renderStates = new ArrayDeque<>();
    private final Map<T, SkinCache> skinCaches = new WeakHashMap<>();

    protected WeightedMeshEntityRenderer(EntityRendererProvider.Context context,
            GeoModel<T> model, boolean requireFullMesh) {
        super(context, model);
        this.requireFullMesh = requireFullMesh;
    }

    @Override
    public RenderType getRenderType(T animatable, ResourceLocation texture,
            MultiBufferSource bufferSource, float partialTick) {
        return WeightedMeshRenderTypes.G1_ENTITY_SOLID_TRIANGLES;
    }

    @Override
    public void actuallyRender(PoseStack poseStack, T animatable,
            BakedGeoModel model, RenderType renderType,
            MultiBufferSource bufferSource, VertexConsumer buffer,
            boolean isReRender, float partialTick, int packedLight,
            int packedOverlay, float red, float green, float blue, float alpha) {
        // Skip heavy boss geometry in Oculus/Iris shadow passes on weak PCs (unless opted in via JVM flag).
        if (requireFullMesh && OculusShadowDetector.shouldSkipShadowPass()) {
            return;
        }
        WeightedMeshSnapshot snapshot = WeightedMeshReloadListener.INSTANCE.snapshot();
        if (requireFullMesh && (!"full".equals(snapshot.stage())
                || !snapshot.productionActivated())) {
            throw new IllegalStateException(
                    "Production Warden Dragon requires an activated full G1 mesh");
        }
        WeightedMeshData mesh = snapshot.mesh();
        WardenDragonPerformanceRecorder recorder =
                WardenDragonPerformanceRecorder.INSTANCE;
        boolean profile = requireFullMesh && recorder.enabled() && !isReRender;
        long totalStart = profile ? System.nanoTime() : 0;
        long bindingStart = profile ? System.nanoTime() : 0;
        TrackedBoneBinding binding = bindings.bindingFor(mesh, model);
        long bindingNs = profile ? System.nanoTime() - bindingStart : -1;
        float glowStrength = glowFade(entityRenderDispatcher.distanceToSqr(animatable))
                * (0.80f + 0.20f * (float) Math.sin((animatable.tickCount + partialTick) * 0.10));
        RenderState state = new RenderState(snapshot, binding, buffer,
                packedLight, packedOverlay, red, green, blue, alpha,
                glowStrength, profile, bindingNs, totalStart);
        renderStates.push(state);
        boolean success = false;
        try (WeightedRenderInvocationStack.Invocation ignored =
                invocations.begin(model, mesh.boneCount(), isReRender)) {
            super.actuallyRender(poseStack, animatable, model, renderType,
                    bufferSource, buffer, isReRender, partialTick, packedLight,
                    packedOverlay, red, green, blue, alpha);
            success = true;
        } finally {
            if (renderStates.peek() != state) {
                throw new IllegalStateException(
                        "G1 weighted render states must close in stack order");
            }
            renderStates.pop();
            if (success && profile && state.emitted) {
                recorder.recordWeighted(animatable, snapshot.generation(),
                        mesh.vertexCount(), mesh.indexCount() / 3,
                        mesh.indexCount(),
                        (mesh.indexCount() / 3 + MAX_BATCH_TRIANGLES - 1)
                                / MAX_BATCH_TRIANGLES,
                        state.bindingNs, state.matrixCopyNs, state.skinningNs,
                        state.emissionNs, System.nanoTime() - state.totalStart,
                        mesh.packedPayloadBytes());
            }
        }
    }

    @Override
    public void renderRecursively(PoseStack poseStack, T animatable, GeoBone bone,
            RenderType renderType, MultiBufferSource bufferSource,
            VertexConsumer buffer, boolean isReRender, float partialTick,
            int packedLight, int packedOverlay, float red, float green,
            float blue, float alpha) {
        WeightedRenderInvocationStack.Invocation invocation = invocations.current();
        invocation.visit(bone);
        super.renderRecursively(poseStack, animatable, bone, renderType,
                bufferSource, buffer, isReRender, partialTick, packedLight,
                packedOverlay, red, green, blue, alpha);
        if (invocation.afterBone(bone)) {
            emitWeightedMesh(poseStack, animatable, renderType, bufferSource);
        }
    }

    private void emitWeightedMesh(PoseStack poseStack, T animatable,
            RenderType renderType, MultiBufferSource bufferSource) {
        RenderState state = renderStates.peek();
        if (state == null) {
            throw new IllegalStateException("Missing G1 weighted render state");
        }
        SkinCache cache = skinCaches.computeIfAbsent(animatable,
                ignored -> new SkinCache());
        int interval = skinInterval(entityRenderDispatcher.distanceToSqr(animatable));
        boolean capture = WeightedMeshDiagnosticLogger.shouldCapture(animatable);
        // The GPU path draws the static bind-pose VBO directly, so the CPU
        // skin pass, the 376,308-chain emission and the per-frame upload all
        // collapse into one uniform upload. Diagnostic capture frames keep the
        // CPU path because the frame analysis runs on the skinned data, and
        // non-immediate buffer sources have no batch to bypass.
        boolean isBufferSource = bufferSource instanceof MultiBufferSource.BufferSource;
        if (!capture
                && isBufferSource
                && GpuSkinningPipeline.INSTANCE.enabled()
                && drawGpuSkinned(state, cache, poseStack)) {
            return;
        }
        if (!capture && !isBufferSource && GpuSkinningPipeline.INSTANCE.enabled()
                && LOGGED_GPU_BYPASS.compareAndSet(false, true)) {
            com.ember.duality.Duality.LOGGER.info(
                    "WD_G1_GPU_SKINNING bypassed for wrapped BufferSource ({}); using throttled CPU skinning cache",
                    bufferSource.getClass().getName());
        }
        long gameTime = animatable.level() != null ? animatable.level().getGameTime() : Long.MIN_VALUE;
        long nowNanos = System.nanoTime();
        boolean skinNow = capture || cache.shouldSkin(state.snapshot, interval, gameTime, nowNanos);
        SkinnedMesh skinned;
        if (skinNow) {
            // The bone matrices feed only the skin pass and the diagnostic frame that rides it,
            // so a reuse frame skips the copy entirely: the reused skinned data already holds
            // everything emission reads, and the next skin pass overwrites every bone slot
            // anyway. Every consumer of the matrices - the skinner and the capture's analysis -
            // sits inside this branch.
            long matrixStart = state.profile ? System.nanoTime() : 0;
            Matrix4f[] matrices = cache.matrices(state.snapshot.mesh().boneCount());
            state.binding.copyModelSpaceMatrices(matrices);
            state.matrixCopyNs = state.profile
                    ? System.nanoTime() - matrixStart : -1;
            long skinningStart = state.profile ? System.nanoTime() : 0;
            skinned = CpuLinearBlendSkinner.skin(state.snapshot.mesh(), matrices,
                    cache.scratch);
            cache.update(state.snapshot, skinned, gameTime, nowNanos);
            state.skinningNs = state.profile
                    ? System.nanoTime() - skinningStart : -1;
            if (capture) {
                WeightedMeshDiagnosticLogger.log(animatable,
                        WeightedMeshFrameDiagnostic.analyze(
                                state.snapshot, List.of(matrices), skinned));
            }
        } else {
            skinned = cache.skinned;
            cache.reused();
            // No copy and no skin pass ran, so the honest measurement of both is zero work.
            state.matrixCopyNs = 0;
            state.skinningNs = 0;
        }
        long emissionStart = state.profile ? System.nanoTime() : 0;
        if (bufferSource instanceof MultiBufferSource.BufferSource immediate) {
            emitBoundedBatches(poseStack, animatable, renderType,
                    immediate, state, skinned, capture);
            // Emissive glow pass reuses the exact same already-skinned mesh (zero extra skinning cost!).
            if (requireFullMesh && !capture && state.glowStrength > 0.01f) {
                emitGlowBatches(poseStack, immediate, state, skinned);
            }
        } else {
            WeightedMeshEmitter.emit(state.snapshot.mesh(), skinned,
                    poseStack.last(), state.buffer, state.packedLight,
                    state.packedOverlay, state.red, state.green, state.blue,
                    state.alpha);
            if (requireFullMesh && !capture && state.glowStrength > 0.01f) {
                VertexConsumer glowConsumer = bufferSource.getBuffer(
                        WeightedMeshRenderTypes.G1_ENTITY_GLOW_TRIANGLES);
                float gs = Math.min(1.0f, state.glowStrength);
                WeightedMeshEmitter.emit(state.snapshot.mesh(), skinned,
                        poseStack.last(), glowConsumer,
                        net.minecraft.client.renderer.LightTexture.FULL_BRIGHT,
                        net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,
                        gs, gs, gs, 1.0f);
            }
        }
        state.emissionNs = state.profile
                ? System.nanoTime() - emissionStart : -1;
        state.emitted = true;
    }

    /**
     * Runs one GPU-skinned frame through {@link GpuSkinningPipeline}. Returns
     * {@code false} - leaving the CPU path to run - when the pipeline is not
     * usable; the timings and the emitted flag transfer on success so the
     * performance recorder keeps its honest per-frame record.
     */
    private boolean drawGpuSkinned(RenderState state, SkinCache cache,
            PoseStack poseStack) {
        long matrixStart = state.profile ? System.nanoTime() : 0;
        Matrix4f[] matrices = cache.matrices(state.snapshot.mesh().boneCount());
        state.binding.copyModelSpaceMatrices(matrices);
        long matrixCopyNs = state.profile ? System.nanoTime() - matrixStart : -1;
        GpuSkinningPipeline.GpuFrame frame = GpuSkinningPipeline.INSTANCE.draw(
                state.snapshot, matrices, poseStack.last(), state.packedLight,
                state.packedOverlay, state.red, state.green, state.blue,
                state.alpha, requireFullMesh ? state.glowStrength : 0.0f,
                state.profile);
        if (frame == null) {
            return false;
        }
        state.matrixCopyNs = matrixCopyNs;
        state.skinningNs = frame.skinningNs();
        state.emissionNs = frame.emissionNs();
        state.emitted = true;
        return true;
    }

    private static void emitGlowBatches(PoseStack poseStack,
            MultiBufferSource.BufferSource bufferSource, RenderState state,
            SkinnedMesh skinned) {
        WeightedMeshData mesh = state.snapshot.mesh();
        RenderType glowType = WeightedMeshRenderTypes.G1_ENTITY_GLOW_TRIANGLES;
        int triangles = mesh.indexCount() / 3;
        float gs = Math.min(1.0f, state.glowStrength);
        for (int start = 0; start < triangles;) {
            int count = Math.min(MAX_BATCH_TRIANGLES, triangles - start);
            VertexConsumer consumer = bufferSource.getBuffer(glowType);
            WeightedMeshEmitter.emitRange(mesh, skinned, poseStack.last(),
                    consumer, start, count,
                    net.minecraft.client.renderer.LightTexture.FULL_BRIGHT,
                    net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,
                    gs, gs, gs, 1.0f);
            start += count;
            bufferSource.endBatch(glowType);
        }
    }

    private static void emitBoundedBatches(PoseStack poseStack,
            Entity animatable, RenderType renderType,
            MultiBufferSource.BufferSource bufferSource, RenderState state,
            SkinnedMesh skinned, boolean capture) {
        WeightedMeshData mesh = state.snapshot.mesh();
        boolean diagnostics = WeightedMeshDiagnosticLogger.enabled();
        int triangles = mesh.indexCount() / 3;
        int emitted = 0;
        int batchCount = 0;
        int largestBatch = 0;
        // The name is only read by the emission diagnostic, so it is only built on a capture
        // frame - never a steady-state allocation.
        String consumerType = capture ? state.buffer.getClass().getName() : null;
        for (int start = 0; start < triangles;) {
            int count = Math.min(MAX_BATCH_TRIANGLES, triangles - start);
            VertexConsumer delegate = bufferSource.getBuffer(renderType);
            VertexConsumer consumer = delegate;
            CountingVertexConsumer counter = null;
            if (diagnostics) {
                counter = new CountingVertexConsumer(delegate);
                consumer = counter;
            }
            int expected = WeightedMeshEmitter.emitRange(mesh, skinned,
                    poseStack.last(), consumer, start, count, state.packedLight,
                    state.packedOverlay, state.red, state.green, state.blue,
                    state.alpha);
            if (counter != null && counter.vertices != expected) {
                throw new IllegalStateException("G1 bounded batch " + batchCount
                        + " emitted " + counter.vertices + " of " + expected
                        + " expected vertices");
            }
            emitted += expected;
            largestBatch = Math.max(largestBatch, expected);
            batchCount++;
            start += count;
            bufferSource.endBatch(renderType);
        }
        int expected = triangles * 3;
        if (emitted != expected) {
            throw new IllegalStateException("G1 bounded batches emitted "
                    + emitted + " of " + expected + " expected vertices");
        }
        if (capture) {
            WeightedMeshDiagnosticLogger.logEmission(animatable,
                    state.snapshot.generation(), expected, emitted, batchCount,
                    largestBatch, objectCounts(state.snapshot), consumerType);
        }
    }

    // Spare the CPU fallback a full second emission for distant dragons.
    static float glowFade(double distanceSqr) {
        return (float) Math.max(0, Math.min(1,
                (HALF_RATE_DISTANCE_SQR - distanceSqr) / (HALF_RATE_DISTANCE_SQR - FULL_RATE_DISTANCE_SQR)));
    }

    static int skinInterval(double distanceSqr) {
        if (distanceSqr <= FULL_RATE_DISTANCE_SQR) {
            return 1;
        }
        if (distanceSqr <= HALF_RATE_DISTANCE_SQR) {
            return 2;
        }
        if (distanceSqr <= QUARTER_RATE_DISTANCE_SQR) {
            return 3;
        }
        return 4;
    }

    private static String objectCounts(WeightedMeshSnapshot snapshot) {
        StringBuilder objects = new StringBuilder();
        for (Map.Entry<String, WeightedMeshSnapshot.ObjectRange> entry
                : snapshot.objectRanges().entrySet()) {
            if (!objects.isEmpty()) {
                objects.append(';');
            }
            objects.append(entry.getKey()).append('=')
                    .append(entry.getValue().triangleCount() * 3);
        }
        return objects.toString();
    }

    private static final class SkinCache {
        private final CpuLinearBlendSkinner.Scratch scratch =
                new CpuLinearBlendSkinner.Scratch();
        private Matrix4f[] matrices = new Matrix4f[0];
        private long generation = Long.MIN_VALUE;
        private int vertexCount = -1;
        private int rendersSinceSkin = Integer.MAX_VALUE;
        private long lastSkinGameTime = Long.MIN_VALUE;
        private long lastSkinNanos = 0L;
        private SkinnedMesh skinned;

        private Matrix4f[] matrices(int boneCount) {
            if (matrices.length != boneCount) {
                matrices = new Matrix4f[boneCount];
            }
            return matrices;
        }

        private boolean shouldSkin(WeightedMeshSnapshot snapshot, int interval,
                long gameTime, long nowNanos) {
            boolean invalid = skinned == null
                    || generation != snapshot.generation()
                    || vertexCount != snapshot.mesh().vertexCount();
            if (invalid) {
                return true;
            }
            // Never double-skin within the same game tick (e.g., Oculus shadow pass + main pass).
            if (gameTime != Long.MIN_VALUE && gameTime == lastSkinGameTime) {
                return false;
            }
            // Cap CPU skinning at ~30 Hz (scaled up by distance interval) since boss animations tick at 20 TPS.
            long minIntervalNanos = MIN_CPU_SKIN_NANOS * Math.max(1, interval);
            if (lastSkinNanos != 0L && nowNanos - lastSkinNanos < minIntervalNanos) {
                return false;
            }
            return rendersSinceSkin >= interval;
        }

        private void update(WeightedMeshSnapshot snapshot,
                SkinnedMesh skinned, long gameTime, long nowNanos) {
            this.generation = snapshot.generation();
            this.vertexCount = snapshot.mesh().vertexCount();
            this.rendersSinceSkin = 1;
            this.lastSkinGameTime = gameTime;
            this.lastSkinNanos = nowNanos;
            this.skinned = skinned;
        }

        private void reused() {
            rendersSinceSkin++;
        }
    }

    private static final class CountingVertexConsumer implements VertexConsumer {
        private final VertexConsumer delegate;
        private int vertices;

        private CountingVertexConsumer(VertexConsumer delegate) {
            this.delegate = delegate;
        }

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            delegate.vertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha) {
            delegate.color(red, green, blue, alpha);
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            delegate.uv(u, v);
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            delegate.overlayCoords(u, v);
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            delegate.uv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            delegate.normal(x, y, z);
            return this;
        }

        @Override
        public void endVertex() {
            delegate.endVertex();
            vertices++;
        }

        @Override
        public void defaultColor(int red, int green, int blue, int alpha) {
            delegate.defaultColor(red, green, blue, alpha);
        }

        @Override
        public void unsetDefaultColor() {
            delegate.unsetDefaultColor();
        }
    }

    private static final class RenderState {
        private final WeightedMeshSnapshot snapshot;
        private final TrackedBoneBinding binding;
        private final VertexConsumer buffer;
        private final int packedLight;
        private final int packedOverlay;
        private final float red;
        private final float green;
        private final float blue;
        private final float alpha;
        private final float glowStrength;
        private final boolean profile;
        private final long bindingNs;
        private final long totalStart;
        private long matrixCopyNs = -1;
        private long skinningNs = -1;
        private long emissionNs = -1;
        private boolean emitted;

        private RenderState(WeightedMeshSnapshot snapshot,
                TrackedBoneBinding binding, VertexConsumer buffer,
                int packedLight, int packedOverlay, float red, float green,
                float blue, float alpha, float glowStrength, boolean profile,
                long bindingNs, long totalStart) {
            this.snapshot = snapshot;
            this.binding = binding;
            this.buffer = buffer;
            this.packedLight = packedLight;
            this.packedOverlay = packedOverlay;
            this.red = red;
            this.green = green;
            this.blue = blue;
            this.alpha = alpha;
            this.glowStrength = glowStrength;
            this.profile = profile;
            this.bindingNs = bindingNs;
            this.totalStart = totalStart;
        }
    }
}
