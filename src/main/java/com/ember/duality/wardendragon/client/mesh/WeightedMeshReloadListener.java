package com.ember.duality.wardendragon.client.mesh;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.LongSupplier;

import com.ember.duality.Duality;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/** Atomically replaces the validated G1 mesh snapshot on client resource reload. */
public final class WeightedMeshReloadListener
        extends SimplePreparableReloadListener<WeightedMeshReloadListener.Candidate> {
    public static final WeightedMeshReloadListener INSTANCE =
            new WeightedMeshReloadListener();
    public static final ResourceLocation MESH = ResourceLocation.fromNamespaceAndPath(
            WardenDragonG1ModelFactory.NAMESPACE,
            "weighted_mesh/entity/warden_dragon.weighted_mesh.json");
    public static final ResourceLocation GEO = ResourceLocation.fromNamespaceAndPath(
            WardenDragonG1ModelFactory.NAMESPACE,
            "geo/entity/warden_dragon.geo.json");
    public static final ResourceLocation ATLAS = ResourceLocation.fromNamespaceAndPath(
            WardenDragonG1ModelFactory.NAMESPACE,
            "textures/entity/warden_dragon.png");
    public static final ResourceLocation GLOW_ATLAS = ResourceLocation.fromNamespaceAndPath(
            WardenDragonG1ModelFactory.NAMESPACE,
            "textures/entity/warden_dragon_glow.png");

    private final AtomicLong nextGeneration = new AtomicLong();
    private final AtomicReference<WeightedMeshSnapshot> current =
            new AtomicReference<>();
    private final LongSupplier clock;
    private final boolean profile;

    private WeightedMeshReloadListener() {
        this(Boolean.getBoolean(WardenDragonPerformanceRecorder.ENABLE_PROPERTY));
    }

    private WeightedMeshReloadListener(boolean profile) {
        this(profile ? System::nanoTime : null, profile);
    }

    private WeightedMeshReloadListener(LongSupplier clock, boolean profile) {
        this.clock = profile ? Objects.requireNonNull(clock, "clock") : null;
        this.profile = profile;
    }

    static WeightedMeshReloadListener createForTest() {
        return new WeightedMeshReloadListener(null, false);
    }

    static WeightedMeshReloadListener createForTest(LongSupplier clock,
            boolean profile) {
        return new WeightedMeshReloadListener(clock, profile);
    }

    public WeightedMeshSnapshot snapshot() {
        WeightedMeshSnapshot snapshot = current.get();
        if (snapshot == null) {
            throw new IllegalStateException(
                    "Warden Dragon G1 weighted mesh has not loaded successfully");
        }
        return snapshot;
    }

    @Override
    protected Candidate prepare(ResourceManager manager, ProfilerFiller profiler) {
        Objects.requireNonNull(manager, "manager");
        profiler.startTick();
        profiler.push("warden_dragon_weighted_mesh");
        long generation = nextGeneration.incrementAndGet();
        long prepareStarted = now();
        TimingsBuilder timings = new TimingsBuilder();
        try {
            byte[] meshBytes = timedRead(manager, MESH,
                    value -> timings.meshReadNs = value);
            byte[] geoBytes = timedRead(manager, GEO,
                    value -> timings.geoReadNs = value);
            byte[] atlasBytes = timedRead(manager, ATLAS,
                    value -> timings.atlasReadNs = value);
            timings.meshBytes = meshBytes.length;
            timings.geoBytes = geoBytes.length;
            timings.atlasBytes = atlasBytes.length;
            long parseStarted = now();
            String json = new String(meshBytes, StandardCharsets.UTF_8);
            boolean verifyDigests = Boolean.getBoolean(
                    WeightedMeshParser.VERIFY_DIGESTS_PROPERTY);
            WeightedMeshSnapshot snapshot = WeightedMeshParser.parse(json,
                    geoBytes, atlasBytes, generation, verifyDigests);
            timings.parseNs = elapsed(parseStarted);
            timings.prepareNs = elapsed(prepareStarted);
            return Candidate.success(snapshot, timings.freeze());
        } catch (RuntimeException exception) {
            timings.prepareNs = elapsed(prepareStarted);
            return Candidate.failure(generation, exception, timings.freeze());
        } finally {
            profiler.pop();
            profiler.endTick();
        }
    }

    @Override
    protected void apply(Candidate candidate, ResourceManager manager,
            ProfilerFiller profiler) {
        Objects.requireNonNull(candidate, "candidate");
        long applyStarted = now();
        if (candidate.failure != null) {
            current.set(null);
            logPerformance(candidate, elapsed(applyStarted), false);
            throw new IllegalStateException("Warden Dragon G1 mesh generation "
                    + candidate.generation + " failed validation",
                    candidate.failure);
        }
        WeightedMeshSnapshot replacement = candidate.snapshot;
        current.set(replacement);
        long applyNs = elapsed(applyStarted);
        logPerformance(candidate, applyNs, true);
        Duality.LOGGER.info("Loaded Warden Dragon G1 {} mesh generation {}: "
                        + "{} vertices, {} triangles, {} bones",
                replacement.stage(), replacement.generation(),
                replacement.mesh().vertexCount(),
                replacement.mesh().indexCount() / 3,
                replacement.mesh().boneCount());
    }

    private byte[] timedRead(ResourceManager manager, ResourceLocation location,
            java.util.function.LongConsumer duration) {
        long started = now();
        byte[] bytes = readExactResource(manager, location);
        duration.accept(elapsed(started));
        return bytes;
    }

    private long now() {
        return profile ? clock.getAsLong() : 0;
    }

    private long elapsed(long started) {
        return profile ? clock.getAsLong() - started : -1;
    }

    private void logPerformance(Candidate candidate, long applyNs,
            boolean success) {
        if (!profile) {
            return;
        }
        ReloadTimings timing = candidate.timings;
        Duality.LOGGER.info("WD_G1_RELOAD_PERF generation={} success={} "
                        + "meshBytes={} geoBytes={} atlasBytes={} "
                        + "meshReadNs={} geoReadNs={} atlasReadNs={} "
                        + "decodeParseNs={} prepareNs={} applyNs={} reason={}",
                candidate.generation, success, timing.meshBytes,
                timing.geoBytes, timing.atlasBytes, timing.meshReadNs,
                timing.geoReadNs, timing.atlasReadNs, timing.parseNs,
                timing.prepareNs, applyNs,
                success ? "none" : candidate.failure.getClass().getSimpleName());
    }

    private static byte[] readExactResource(ResourceManager manager,
            ResourceLocation location) {
        java.util.List<Resource> stack = manager.getResourceStack(location);
        if (stack.isEmpty()) {
            throw new IllegalStateException("Missing Warden Dragon G1 resource "
                    + location);
        }
        Resource resource = stack.get(stack.size() - 1);
        try (InputStream stream = resource.open()) {
            return stream.readAllBytes();
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to read Warden Dragon G1 resource "
                    + location + " from " + resource.sourcePackId(), exception);
        }
    }

    static record Candidate(long generation, WeightedMeshSnapshot snapshot,
            RuntimeException failure, ReloadTimings timings) {
        Candidate {
            if (generation <= 0) {
                throw new IllegalArgumentException("Generation must be positive");
            }
            if ((snapshot == null) == (failure == null)) {
                throw new IllegalArgumentException(
                        "Candidate must contain exactly one result");
            }
            if (snapshot != null && snapshot.generation() != generation) {
                throw new IllegalArgumentException(
                        "Candidate snapshot generation mismatch");
            }
            Objects.requireNonNull(timings, "timings");
        }

        static Candidate success(WeightedMeshSnapshot snapshot,
                ReloadTimings timings) {
            Objects.requireNonNull(snapshot, "snapshot");
            return new Candidate(snapshot.generation(), snapshot, null, timings);
        }

        static Candidate failure(long generation, RuntimeException failure,
                ReloadTimings timings) {
            return new Candidate(generation, null,
                    Objects.requireNonNull(failure, "failure"), timings);
        }
    }

    static record ReloadTimings(long meshBytes, long geoBytes, long atlasBytes,
            long meshReadNs, long geoReadNs, long atlasReadNs, long parseNs,
            long prepareNs) {}

    private static final class TimingsBuilder {
        private long meshBytes = -1;
        private long geoBytes = -1;
        private long atlasBytes = -1;
        private long meshReadNs = -1;
        private long geoReadNs = -1;
        private long atlasReadNs = -1;
        private long parseNs = -1;
        private long prepareNs = -1;

        private ReloadTimings freeze() {
            return new ReloadTimings(meshBytes, geoBytes, atlasBytes,
                    meshReadNs, geoReadNs, atlasReadNs, parseNs, prepareNs);
        }
    }
}
