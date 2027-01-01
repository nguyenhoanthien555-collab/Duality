package com.ember.duality.wardendragon.client.mesh;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * Emits skinned triangles through Minecraft's entity format as consecutive vertex triples, for the
 * triangles-mode render type in {@link WeightedMeshRenderTypes}.
 */
public final class WeightedMeshEmitter {
    private WeightedMeshEmitter() {}

    public static void emit(WeightedMeshData mesh, SkinnedMesh skinned,
            PoseStack.Pose pose, VertexConsumer consumer, int packedLight,
            int packedOverlay, float red, float green, float blue, float alpha) {
        emitRange(mesh, skinned, pose, consumer, 0, mesh.indexCount() / 3,
                packedLight, packedOverlay, red, green, blue, alpha);
    }

    public static int emitRange(WeightedMeshData mesh, SkinnedMesh skinned,
            PoseStack.Pose pose, VertexConsumer consumer, int triangleStart,
            int triangleCount, int packedLight, int packedOverlay, float red,
            float green, float blue, float alpha) {
        if (mesh.vertexCount() != skinned.vertexCount()) {
            throw new IllegalArgumentException("Skinned vertex count does not match mesh");
        }
        int triangleEnd = triangleStart + triangleCount;
        if (triangleStart < 0 || triangleCount <= 0
                || triangleEnd > mesh.indexCount() / 3) {
            throw new IllegalArgumentException("Invalid triangle emission range");
        }
        // Hoist pose matrices and read raw arrays directly across the 376,308-vertex CPU emission loop.
        Matrix4f poseMatrix = pose.pose();
        Matrix3f normalMatrix = pose.normal();
        int[] indices = mesh.rawIndices();
        float[] uvs = mesh.rawUvs();
        int end = triangleEnd * 3;
        for (int triangle = triangleStart * 3; triangle < end; triangle += 3) {
            emitVertex(uvs, skinned, poseMatrix, normalMatrix, consumer, indices[triangle], packedLight,
                    packedOverlay, red, green, blue, alpha);
            emitVertex(uvs, skinned, poseMatrix, normalMatrix, consumer, indices[triangle + 1],
                    packedLight, packedOverlay, red, green, blue, alpha);
            emitVertex(uvs, skinned, poseMatrix, normalMatrix, consumer, indices[triangle + 2],
                    packedLight, packedOverlay, red, green, blue, alpha);
        }
        return triangleCount * 3;
    }

    private static void emitVertex(float[] uvs, SkinnedMesh skinned,
            Matrix4f poseMatrix, Matrix3f normalMatrix, VertexConsumer consumer, int vertex,
            int packedLight, int packedOverlay, float red, float green,
            float blue, float alpha) {
        int xyz = vertex * 3;
        int uv = vertex * 2;
        consumer.vertex(poseMatrix, skinned.position(xyz),
                        skinned.position(xyz + 1), skinned.position(xyz + 2))
                .color(red, green, blue, alpha)
                .uv(uvs[uv], 1.0f - uvs[uv + 1])
                .overlayCoords(packedOverlay)
                .uv2(packedLight)
                .normal(normalMatrix, skinned.normal(xyz),
                        skinned.normal(xyz + 1), skinned.normal(xyz + 2))
                .endVertex();
    }
}
