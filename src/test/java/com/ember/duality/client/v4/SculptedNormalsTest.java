package com.ember.duality.client.v4;

import net.minecraft.core.Direction;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;

import static org.junit.jupiter.api.Assertions.*;

class SculptedNormalsTest {

    private static GeoQuad makeTri(Vector3f a, Vector3f b, Vector3f c) {
        GeoVertex[] verts = {
                new GeoVertex(new Vector3f(a), 0f, 0f),
                new GeoVertex(new Vector3f(b), 1f, 0f),
                new GeoVertex(new Vector3f(c), 0.5f, 1f),
                new GeoVertex(new Vector3f(a), 0f, 0f)
        };
        Vector3f n = new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a)).normalize();
        return new GeoQuad(verts, n, Direction.getNearest(n.x, n.y, n.z));
    }

    @Test
    void smoothsGentleSeamBelowCreaseThreshold() {
        // Two triangles sharing edge (0,0,0)-(0,1,0) bent by 30 degrees (cos 30 = 0.866 >= 0.45)
        Vector3f p0 = new Vector3f(0f, 0f, 0f);
        Vector3f p1 = new Vector3f(0f, 1f, 0f);
        Vector3f p2 = new Vector3f(1f, 0f, 0f);
        Vector3f p3 = new Vector3f((float) -Math.cos(Math.toRadians(30)), 0f, (float) Math.sin(Math.toRadians(30)));
        GeoQuad[] faces = {
                makeTri(p0, p2, p1),
                makeTri(p0, p1, p3)
        };
        double[][][] polys = {
                {{0, 0, 0}, {2, 0, 0}, {1, 0, 0}},
                {{0, 0, 0}, {1, 0, 0}, {3, 0, 0}}
        };
        SculptedNormals.bake(faces, polys, 4);

        assertInstanceOf(SculptedNormals.Face.class, faces[0].normal());
        assertInstanceOf(SculptedNormals.Face.class, faces[1].normal());
        SculptedNormals.Face f0 = (SculptedNormals.Face) faces[0].normal();
        SculptedNormals.Face f1 = (SculptedNormals.Face) faces[1].normal();
        // Shared vertices (p0, p1) get identical smooth unit normals
        assertEquals(1.0f, f0.a.length(), 1e-4f);
        assertEquals(f0.a.x, f1.a.x, 1e-4f);
        assertEquals(f0.a.y, f1.a.y, 1e-4f);
        assertEquals(f0.a.z, f1.a.z, 1e-4f);
    }

    @Test
    void preservesSharpNinetyDegreeCrease() {
        // Two perpendicular triangles sharing edge (0,0,0)-(0,1,0) (dot = 0 < 0.45)
        Vector3f p0 = new Vector3f(0f, 0f, 0f);
        Vector3f p1 = new Vector3f(0f, 1f, 0f);
        Vector3f p2 = new Vector3f(1f, 0f, 0f);
        Vector3f p3 = new Vector3f(0f, 0f, 1f);
        GeoQuad[] faces = {
                makeTri(p0, p2, p1),
                makeTri(p0, p1, p3)
        };
        double[][][] polys = {
                {{0, 0, 0}, {2, 0, 0}, {1, 0, 0}},
                {{0, 0, 0}, {1, 0, 0}, {3, 0, 0}}
        };
        SculptedNormals.bake(faces, polys, 4);

        // Neither face should smooth across a 90-degree fold
        assertFalse(faces[0].normal() instanceof SculptedNormals.Face);
        assertFalse(faces[1].normal() instanceof SculptedNormals.Face);
    }
}
