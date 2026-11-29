package com.ember.duality.wardendragon.client.mesh;

import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

import com.ember.duality.Duality;
import net.minecraft.world.entity.Entity;

/** Opt-in logging for temporary G1 deformation evidence. */
public final class WeightedMeshDiagnosticLogger {
    public static final String ENABLE_PROPERTY = "duality.wardenDragon.g1Diagnostics";

    // Snapshotted once at class init, matching the performance recorder's launch-time contract:
    // the diagnostics flag arrives as a -D launch argument (nothing sets it at runtime), and
    // enabled() sits in the render path - once inside shouldCapture and once per emission pass -
    // where per-call Boolean.getBoolean lookups re-read system properties every frame for a
    // value that never changes within a run.
    private static final boolean ENABLED = Boolean.getBoolean(ENABLE_PROPERTY);

    private static final int SAMPLE_TICKS = 5;
    private static final Map<Entity, Integer> LAST_TICKS =
            new WeakHashMap<>();

    private WeightedMeshDiagnosticLogger() {}

    public static boolean enabled() {
        return ENABLED;
    }

    public static boolean shouldCapture(Entity entity) {
        if (!enabled() || entity.tickCount % SAMPLE_TICKS != 0) {
            return false;
        }
        synchronized (LAST_TICKS) {
            Integer previous = LAST_TICKS.put(entity, entity.tickCount);
            return previous == null || previous != entity.tickCount;
        }
    }

    public static void log(Entity entity,
            WeightedMeshFrameDiagnostic.Report report) {
        WeightedMeshFrameDiagnostic.Bounds whole = report.wholeBounds();
        WeightedMeshFrameDiagnostic.Bounds body = report.bodyBounds();
        WeightedMeshFrameDiagnostic.TriangleAudit wholeTriangles =
                report.wholeTriangles();
        WeightedMeshFrameDiagnostic.TriangleAudit bodyTriangles =
                report.bodyTriangles();
        StringBuilder central = new StringBuilder();
        for (WeightedMeshFrameDiagnostic.BoneAudit bone : report.centralBones()) {
            if (!central.isEmpty()) {
                central.append(';');
            }
            central.append(bone.name()).append('=')
                    .append(format(bone.determinant())).append('@')
                    .append(format(bone.translationX())).append(',')
                    .append(format(bone.translationY())).append(',')
                    .append(format(bone.translationZ())).append('#')
                    .append(Long.toUnsignedString(bone.matrixHash(), 16));
        }
        Duality.LOGGER.info(
                "WD_G1_FRAME entity={} tick={} generation={} whole={} body={} "
                        + "wholeTriangles={} bodyTriangles={} central={}",
                entity.getId(), entity.tickCount, report.generation(),
                bounds(whole), bounds(body), triangles(wholeTriangles),
                triangles(bodyTriangles), central);
        StringBuilder matrices = new StringBuilder();
        for (WeightedMeshFrameDiagnostic.BoneAudit bone : report.bones()) {
            if (!matrices.isEmpty()) {
                matrices.append(';');
            }
            matrices.append(bone.name()).append('=');
            float[] values = bone.matrix();
            for (int index = 0; index < values.length; index++) {
                if (index > 0) {
                    matrices.append(',');
                }
                matrices.append(format(values[index]));
            }
        }
        Duality.LOGGER.info("WD_G1_MATRICES entity={} tick={} generation={} bones={}",
                entity.getId(), entity.tickCount, report.generation(), matrices);
    }

    public static void logEmission(Entity entity,
            long generation, int expectedVertices, int emittedVertices,
            int batchCount, int largestBatch, String objectCounts,
            String consumerType) {
        Duality.LOGGER.info(
                "WD_G1_EMISSION entity={} tick={} generation={} expected={} "
                        + "emitted={} batches={} largestBatch={} consumer={} objects={}",
                entity.getId(), entity.tickCount, generation, expectedVertices,
                emittedVertices, batchCount, largestBatch, consumerType,
                objectCounts);
    }

    private static String bounds(WeightedMeshFrameDiagnostic.Bounds bounds) {
        return "[" + format(bounds.minX()) + "," + format(bounds.minY()) + ","
                + format(bounds.minZ()) + "]..[" + format(bounds.maxX()) + ","
                + format(bounds.maxY()) + "," + format(bounds.maxZ()) + "]#"
                + Long.toUnsignedString(bounds.positionHash(), 16);
    }

    private static String triangles(
            WeightedMeshFrameDiagnostic.TriangleAudit triangles) {
        return triangles.triangles() + "/zero=" + triangles.zeroArea()
                + "/opposite=" + triangles.oppositeNormals() + "/minArea2="
                + format(triangles.minimumAreaSquared()) + "/minDot="
                + format(triangles.minimumNormalDot());
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.9g", value);
    }
}
