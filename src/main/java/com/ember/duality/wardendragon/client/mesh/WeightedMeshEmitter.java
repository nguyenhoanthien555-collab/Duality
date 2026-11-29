package com.ember.duality.wardendragon.client.mesh;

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
        // One vertex chain per corner: triangles mode's identity sequential index buffer draws
        // each triple as exactly one triangle, so there is no fourth closing vertex to write.
        for (int triangle = triangleStart * 3;
                triangle < triangleEnd * 3; triangle += 3) {
            emitVertex(mesh, skinned, pose, consumer, mesh.index(triangle), packedLight,
                    packedOverlay, red, green, blue, alpha);
            emitVertex(mesh, skinned, pose, consumer, mesh.index(triangle + 1),
                    packedLight, packedOverlay, red, green, blue, alpha);
            emitVertex(mesh, skinned, pose, consumer, mesh.index(triangle + 2),
                    packedLight, packedOverlay, red, green, blue, alpha);
        }
        return triangleCount * 3;
    }

    private static void emitVertex(WeightedMeshData mesh, SkinnedMesh skinned,
            PoseStack.Pose pose, VertexConsumer consumer, int vertex,
            int packedLight, int packedOverlay, float red, float green,
            float blue, float alpha) {
        int xyz = vertex * 3;
        int uv = vertex * 2;
        consumer.vertex(pose.pose(), skinned.position(xyz),
                        skinned.position(xyz + 1), skinned.position(xyz + 2))
                .color(red, green, blue, alpha)
                .uv(mesh.uv(uv), 1.0f - mesh.uv(uv + 1))
                .overlayCoords(packedOverlay)
                .uv2(packedLight)
                .normal(pose.normal(), skinned.normal(xyz),
                        skinned.normal(xyz + 1), skinned.normal(xyz + 2))
                .endVertex();
    }
}
