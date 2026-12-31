package com.ember.duality.skilltree;

import com.ember.duality.skilltree.client.ui.SkillTreeUiLayout;
import com.ember.duality.skilltree.client.ui.SkillTreeUiLayout.NodePos;
import com.ember.duality.skilltree.client.ui.SkillTreeUiLayout.NodeShape;
import com.ember.duality.skilltree.client.ui.SkillTreeUiLayout.PanelBounds;
import com.ember.duality.skilltree.client.ui.SkillTreeUiLayout.Point2D;
import com.ember.duality.skilltree.client.ui.SkillTreeUiLayout.Rect;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

public class SkillTreeUiLayoutTest {

    @Test
    public void allSeventyTwoNodesAreFiniteDistinctAndShapedByTier() {
        List<NodePos> nodes = SkillTreeUiLayout.computeAllNodes();
        assertEquals(72, nodes.size(), "Expected 12 branches x 6 nodes = 72 total constellation nodes");

        Set<String> seenCoords = new HashSet<>();
        for (NodePos node : nodes) {
            assertTrue(Double.isFinite(node.x()), "Node x must be finite");
            assertTrue(Double.isFinite(node.y()), "Node y must be finite");
            assertTrue(Double.isFinite(node.radius()) && node.radius() > 0.0, "Node radius must be positive finite");

            String quantKey = Math.round(node.x() * 1000.0) + ":" + Math.round(node.y() * 1000.0);
            assertTrue(seenCoords.add(quantKey), "Duplicate node coordinates detected at " + node);

            if (node.nodeIndex() <= 1) {
                assertEquals(NodeShape.MINOR_CIRCLE, node.shape());
            } else if (node.nodeIndex() <= 4) {
                assertEquals(NodeShape.ASCENDANT_OCTAGON, node.shape());
            } else {
                assertEquals(NodeShape.CAPSTONE_STAR, node.shape());
            }
        }
    }

    @Test
    public void minimumPairwiseDistanceExceedsNodeDiameterPlusTwelvePixels() {
        List<NodePos> nodes = SkillTreeUiLayout.computeAllNodes();
        double minDist = SkillTreeUiLayout.computeMinPairwiseDistance(nodes);

        assertTrue(Double.isFinite(minDist), "Minimum pairwise distance must be finite");
        assertTrue(
                minDist >= SkillTreeUiLayout.REQUIRED_MIN_CENTER_DISTANCE,
                "Expected min center-to-center distance >= " + SkillTreeUiLayout.REQUIRED_MIN_CENTER_DISTANCE
                        + " (max diameter + 12px), but found " + minDist
        );

        // Also assert per-pair clearance directly against each pair's own diameters
        for (int i = 0; i < nodes.size(); i++) {
            NodePos a = nodes.get(i);
            for (int j = i + 1; j < nodes.size(); j++) {
                NodePos b = nodes.get(j);
                double d = a.distanceTo(b);
                double required = Math.max(a.diameter(), b.diameter()) + SkillTreeUiLayout.MIN_EDGE_CLEARANCE;
                assertTrue(
                        d >= required,
                        "Nodes " + a + " and " + b + " are too close: " + d + " < " + required
                );
            }
        }
    }

    @Test
    public void panelBoundsFitCleanlyWithoutOverlapAcrossAllTargetViewports() {
        int[][] viewports = {
                {427, 240}, // GUI scale 2 @ 854x480
                {480, 270}, // GUI scale 4 @ 1920x1080
                {640, 360}, // GUI scale 3 @ 1920x1080
                {960, 540}  // GUI scale 2 @ 1920x1080
        };

        for (int[] vp : viewports) {
            int w = vp[0];
            int h = vp[1];
            PanelBounds b = SkillTreeUiLayout.computePanelBounds(w, h);

            assertTrue(b.canvasW() > 0 && b.canvasH() > 0, "Canvas must have positive dimensions at " + w + "x" + h);
            assertTrue(b.inspectorW() > 0 && b.inspectorH() > 0, "Inspector must have positive dimensions at " + w + "x" + h);

            assertTrue(b.canvasX() >= 0 && b.canvasY() >= 0, "Canvas origin must be inside viewport at " + w + "x" + h);
            assertTrue(b.canvasRight() <= w && b.canvasBottom() <= h, "Canvas must fit inside viewport at " + w + "x" + h);

            assertTrue(b.inspectorX() >= 0 && b.inspectorY() >= 0, "Inspector origin must be inside viewport at " + w + "x" + h);
            assertTrue(b.inspectorRight() <= w && b.inspectorBottom() <= h, "Inspector must fit inside viewport at " + w + "x" + h);

            assertTrue(b.canvasRight() < b.inspectorX(),
                    "Canvas and Inspector must have a positive gutter with zero overlap at " + w + "x" + h);

            Rect resetBtn = SkillTreeUiLayout.computeResetViewButton(b);
            assertTrue(resetBtn.x() >= b.canvasX() && resetBtn.right() <= b.canvasRight(),
                    "Reset View button must lie horizontally inside canvas at " + w + "x" + h);
            assertTrue(resetBtn.y() >= b.canvasY() && resetBtn.bottom() <= b.canvasBottom(),
                    "Reset View button must lie vertically inside canvas at " + w + "x" + h);

            double fitZoom = SkillTreeUiLayout.computeFitZoom(b);
            assertTrue(fitZoom >= SkillTreeUiLayout.MIN_ZOOM && fitZoom <= SkillTreeUiLayout.MAX_ZOOM,
                    "Fit zoom must remain clamped within bounds at " + w + "x" + h);
        }
    }

    @Test
    public void worldScreenTransformAndHitTestingRoundTripAccurately() {
        PanelBounds bounds = SkillTreeUiLayout.computePanelBounds(640, 360);
        List<NodePos> nodes = SkillTreeUiLayout.computeAllNodes();
        double panX = 18.5;
        double panY = -12.0;
        double zoom = 0.75;

        NodePos target = SkillTreeUiLayout.computeNode(3, 5);
        Point2D screen = SkillTreeUiLayout.worldToScreen(target.x(), target.y(), bounds, panX, panY, zoom);
        Point2D backToWorld = SkillTreeUiLayout.screenToWorld(screen.x(), screen.y(), bounds, panX, panY, zoom);

        assertEquals(target.x(), backToWorld.x(), 1e-6);
        assertEquals(target.y(), backToWorld.y(), 1e-6);

        if (bounds.containsCanvas(screen.x(), screen.y())) {
            NodePos hit = SkillTreeUiLayout.hitTestNode(screen.x(), screen.y(), nodes, bounds, panX, panY, zoom);
            assertNotNull(hit, "Hit test at exact screen center of node should succeed");
            assertEquals(target.branchIndex(), hit.branchIndex());
            assertEquals(target.nodeIndex(), hit.nodeIndex());
        }
    }
}
