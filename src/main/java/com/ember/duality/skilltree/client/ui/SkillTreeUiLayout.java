package com.ember.duality.skilltree.client.ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pure, Minecraft-free layout math for the Celestial Constellation Anime Skill Tree UI.
 *
 * <p>Arranges 12 radial spokes spaced evenly every 30 degrees around the central Equinox Origin,
 * with 6 tiers per spoke (2 minor circular medallions, 3 ascendant octagonal/diamond nodes,
 * and 1 ornate capstone star-seal). Guarantees strict non-overlap clearance between every pair
 * of the 72 nodes at default zoom and responsive, non-overlapping canvas/inspector bounds across
 * all supported GUI scales and viewport sizes.</p>
 */
public final class SkillTreeUiLayout {

    public static final int BRANCH_COUNT = 12;
    public static final int NODES_PER_BRANCH = 20;
    public static final int TOTAL_NODES = BRANCH_COUNT * NODES_PER_BRANCH;

    public static final double SPOKE_ANGLE_STEP_DEG = 30.0;
    public static final double SPOKE_ANGLE_STEP_RAD = Math.toRadians(SPOKE_ANGLE_STEP_DEG);

    public static final double ORIGIN_RADIUS = 32.0;
    public static final double PADLOCK_ANCHOR_RADIUS = 62.0;

    // Dainty minor star nodes + bold Milestone diamonds + iconic Capstone star-seal
    public static final double MINOR_NODE_RADIUS = 5.0;
    public static final double ASCENDANT_NODE_RADIUS = 10.0;
    public static final double CAPSTONE_NODE_RADIUS = 15.0;

    public static final double MAX_NODE_DIAMETER = CAPSTONE_NODE_RADIUS * 2.0;
    public static final double MIN_EDGE_CLEARANCE = 12.0;
    public static final double REQUIRED_MIN_CENTER_DISTANCE = MAX_NODE_DIAMETER + MIN_EDGE_CLEARANCE;

    /**
     * Spacious radial ring distances (world px, zoom = 1.0) for all 20 nodes per branch.
     * Minor stars are spaced 42px apart (4.2x their 10px diameter — pure starry breathing room!),
     * with 52-60px clear gaps framing Milestones 4/9/14 (Nodes 5/10/15) and Capstone 19 (Node 20).
     */
    public static final double[] RING_RADII = {
            // Chapter I   (Nodes 0..3 minor, 4 Milestone I)
            104.0, 146.0, 188.0, 230.0, 282.0,
            // Chapter II  (Nodes 5..8 minor, 9 Milestone II)
            334.0, 376.0, 418.0, 460.0, 512.0,
            // Chapter III (Nodes 10..13 minor, 14 Milestone III)
            564.0, 606.0, 648.0, 690.0, 742.0,
            // Chapter IV  (Nodes 15..18 minor, 19 Capstone)
            794.0, 836.0, 878.0, 920.0, 980.0
    };

    /** Outer world radius enclosing all 240 airy nodes plus capstone halo/label margin. */
    public static final double CONSTELLATION_BOUND_RADIUS = 1035.0;

    public static final double DEFAULT_ZOOM = 0.62;
    public static final double MIN_ZOOM = 0.09;
    public static final double MAX_ZOOM = 2.40;

    private static final List<NodePos> CACHED_NODES = buildAllNodes();

    private SkillTreeUiLayout() {
    }

    public enum NodeShape {
        MINOR_CIRCLE,
        ASCENDANT_OCTAGON,
        CAPSTONE_STAR
    }

    public record NodePos(
            int branchIndex,
            int nodeIndex,
            double x,
            double y,
            double radius,
            double angleRad,
            NodeShape shape
    ) {
        public double diameter() {
            return radius * 2.0;
        }

        public double distanceTo(NodePos other) {
            double dx = this.x - other.x;
            double dy = this.y - other.y;
            return Math.hypot(dx, dy);
        }
    }

    public record PanelBounds(
            int canvasX,
            int canvasY,
            int canvasW,
            int canvasH,
            int inspectorX,
            int inspectorY,
            int inspectorW,
            int inspectorH
    ) {
        public int canvasRight() {
            return canvasX + canvasW;
        }

        public int canvasBottom() {
            return canvasY + canvasH;
        }

        public int inspectorRight() {
            return inspectorX + inspectorW;
        }

        public int inspectorBottom() {
            return inspectorY + inspectorH;
        }

        public double canvasCenterX() {
            return canvasX + canvasW * 0.5;
        }

        public double canvasCenterY() {
            return canvasY + canvasH * 0.5;
        }

        public boolean containsCanvas(double px, double py) {
            return px >= canvasX && px < canvasRight() && py >= canvasY && py < canvasBottom();
        }

        public boolean containsInspector(double px, double py) {
            return px >= inspectorX && px < inspectorRight() && py >= inspectorY && py < inspectorBottom();
        }
    }

    public record Rect(int x, int y, int w, int h) {
        public int right() {
            return x + w;
        }

        public int bottom() {
            return y + h;
        }

        public boolean contains(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }

    public record Point2D(double x, double y) {
    }

    public static NodeShape shapeForNode(int nodeIndex) {
        if (nodeIndex < 0 || nodeIndex >= NODES_PER_BRANCH) {
            throw new IllegalArgumentException("nodeIndex out of range [0..19]: " + nodeIndex);
        }
        if (nodeIndex == NODES_PER_BRANCH - 1) {
            return NodeShape.CAPSTONE_STAR;
        }
        if (nodeIndex == 4 || nodeIndex == 9 || nodeIndex == 14) {
            return NodeShape.ASCENDANT_OCTAGON;
        }
        return NodeShape.MINOR_CIRCLE;
    }

    public static double radiusForNode(int nodeIndex) {
        return switch (shapeForNode(nodeIndex)) {
            case MINOR_CIRCLE -> MINOR_NODE_RADIUS;
            case ASCENDANT_OCTAGON -> ASCENDANT_NODE_RADIUS;
            case CAPSTONE_STAR -> CAPSTONE_NODE_RADIUS;
        };
    }

    public static double diameterForNode(int nodeIndex) {
        return radiusForNode(nodeIndex) * 2.0;
    }

    /**
     * Spoke angle in radians. Branch 0 points straight up (-90 degrees, 12 o'clock)
     * and subsequent branches advance clockwise every 30 degrees.
     */
    public static double spokeAngleRad(int branchIndex) {
        if (branchIndex < 0 || branchIndex >= BRANCH_COUNT) {
            throw new IllegalArgumentException("branchIndex out of range [0..11]: " + branchIndex);
        }
        return -Math.PI * 0.5 + branchIndex * SPOKE_ANGLE_STEP_RAD;
    }

    public static NodePos computeNode(int branchIndex, int nodeIndex) {
        double baseAngle = spokeAngleRad(branchIndex);
        if (nodeIndex < 0 || nodeIndex >= NODES_PER_BRANCH) {
            throw new IllegalArgumentException("nodeIndex out of range [0..19]: " + nodeIndex);
        }
        // Gentle flowing constellation sway for minor stars; Milestones & Capstone stay anchored cleanly on spoke axis
        boolean anchored = (nodeIndex == 4 || nodeIndex == 9 || nodeIndex == 14 || nodeIndex == 19);
        double sway = anchored ? 0.0 : Math.sin((nodeIndex + 0.5) * 0.62) * Math.toRadians(2.4);
        double angle = baseAngle + sway;
        double r = RING_RADII[nodeIndex];
        double x = Math.cos(angle) * r;
        double y = Math.sin(angle) * r;
        NodeShape shape = shapeForNode(nodeIndex);
        double radius = radiusForNode(nodeIndex);
        return new NodePos(branchIndex, nodeIndex, x, y, radius, angle, shape);
    }

    public static List<NodePos> computeAllNodes() {
        return CACHED_NODES;
    }

    private static List<NodePos> buildAllNodes() {
        List<NodePos> list = new ArrayList<>(TOTAL_NODES);
        for (int b = 0; b < BRANCH_COUNT; b++) {
            for (int n = 0; n < NODES_PER_BRANCH; n++) {
                list.add(computeNode(b, n));
            }
        }
        return Collections.unmodifiableList(list);
    }

    /** World coordinates for the minimal padlock icon rendered at the root of a locked branch. */
    public static Point2D padlockAnchor(int branchIndex) {
        double angle = spokeAngleRad(branchIndex);
        return new Point2D(Math.cos(angle) * PADLOCK_ANCHOR_RADIUS, Math.sin(angle) * PADLOCK_ANCHOR_RADIUS);
    }

    /** World coordinates for a spoke's outer constellation tag beyond the capstone node. */
    public static Point2D branchTagAnchor(int branchIndex) {
        double angle = spokeAngleRad(branchIndex);
        double r = RING_RADII[NODES_PER_BRANCH - 1] + 24.0;
        return new Point2D(Math.cos(angle) * r, Math.sin(angle) * r);
    }

    /**
     * Computes responsive non-overlapping bounds for the left/center star-map canvas
     * and the right-hand inspector panel across all supported GUI scales and resolutions.
     */
    public static PanelBounds computePanelBounds(int screenW, int screenH) {
        int safeW = Math.max(4, screenW);
        int safeH = Math.max(4, screenH);

        int outerPad = (safeW < 500 || safeH < 280) ? 6 : 10;
        if (safeW <= outerPad * 2 + 12) {
            outerPad = Math.max(0, safeW / 16);
        }
        if (safeH <= outerPad * 2 + 12) {
            outerPad = Math.min(outerPad, Math.max(0, safeH / 16));
        }

        int gutter = (safeW < 500) ? 6 : 8;
        int innerSpanW = safeW - outerPad * 2;
        if (innerSpanW - gutter < 4) {
            gutter = Math.max(1, innerSpanW / 10);
        }

        int availW = Math.max(2, innerSpanW - gutter);
        int availH = Math.max(1, safeH - outerPad * 2);

        int desiredInspectorW = Math.round(availW * 0.35f);
        int minInspectorW = Math.min(158, Math.max(1, availW / 2));
        int maxInspectorW = Math.min(234, Math.max(minInspectorW, availW - 140));
        int inspectorW = Math.max(minInspectorW, Math.min(maxInspectorW, desiredInspectorW));
        int canvasW = Math.max(1, availW - inspectorW);

        int canvasX = outerPad;
        int canvasY = outerPad;
        int inspectorX = canvasX + canvasW + gutter;
        int inspectorY = outerPad;

        return new PanelBounds(
                canvasX, canvasY, canvasW, availH,
                inspectorX, inspectorY, inspectorW, availH
        );
    }

    /** Computes the initial overview zoom framing all 12 airy radial constellation branches cleanly. */
    public static double computeFitZoom(PanelBounds bounds) {
        int minDim = Math.max(1, Math.min(bounds.canvasW(), bounds.canvasH()));
        double diameterWorld = CONSTELLATION_BOUND_RADIUS * 2.0;
        double fit = (minDim - 18.0) / diameterWorld;
        return clampZoom(fit);
    }

    public static double clampZoom(double zoom) {
        if (!Double.isFinite(zoom)) {
            return DEFAULT_ZOOM;
        }
        return Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom));
    }

    public static double clampPan(double panWorld) {
        if (!Double.isFinite(panWorld)) {
            return 0.0;
        }
        double limit = CONSTELLATION_BOUND_RADIUS + 420.0;
        return Math.max(-limit, Math.min(limit, panWorld));
    }

    public static Point2D worldToScreen(
            double worldX,
            double worldY,
            PanelBounds bounds,
            double panWorldX,
            double panWorldY,
            double zoom
    ) {
        double sx = bounds.canvasCenterX() + (worldX + panWorldX) * zoom;
        double sy = bounds.canvasCenterY() + (worldY + panWorldY) * zoom;
        return new Point2D(sx, sy);
    }

    public static Point2D screenToWorld(
            double screenX,
            double screenY,
            PanelBounds bounds,
            double panWorldX,
            double panWorldY,
            double zoom
    ) {
        double safeZoom = Math.max(1.0e-4, zoom);
        double wx = (screenX - bounds.canvasCenterX()) / safeZoom - panWorldX;
        double wy = (screenY - bounds.canvasCenterY()) / safeZoom - panWorldY;
        return new Point2D(wx, wy);
    }

    /** Crisp tiny "Reset View" button tucked inside the bottom-right corner of the star-map canvas. */
    public static Rect computeResetViewButton(PanelBounds bounds) {
        int btnW = Math.min(64, Math.max(46, bounds.canvasW() - 12));
        int btnH = 14;
        int x = bounds.canvasRight() - btnW - 6;
        int y = bounds.canvasBottom() - btnH - 6;
        return new Rect(x, y, btnW, btnH);
    }

    /**
     * Finds the closest constellation node under the cursor (if within its scaled hit radius).
     * Enforces a minimum clickable screen radius so zoomed-out nodes remain effortless to select.
     */
    public static NodePos hitTestNode(
            double screenX,
            double screenY,
            List<NodePos> nodes,
            PanelBounds bounds,
            double panWorldX,
            double panWorldY,
            double zoom
    ) {
        if (!bounds.containsCanvas(screenX, screenY)) {
            return null;
        }
        NodePos best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (NodePos node : nodes) {
            Point2D sp = worldToScreen(node.x(), node.y(), bounds, panWorldX, panWorldY, zoom);
            double hitR = Math.max(node.radius() * zoom + 3.0, 6.5);
            double dx = screenX - sp.x();
            double dy = screenY - sp.y();
            double distSq = dx * dx + dy * dy;
            if (distSq <= hitR * hitR && distSq < bestDistSq) {
                bestDistSq = distSq;
                best = node;
            }
        }
        return best;
    }

    /** Computes the minimum pairwise Euclidean center-to-center distance across all given nodes. */
    public static double computeMinPairwiseDistance(List<NodePos> nodes) {
        double min = Double.POSITIVE_INFINITY;
        int size = nodes.size();
        for (int i = 0; i < size; i++) {
            NodePos a = nodes.get(i);
            for (int j = i + 1; j < size; j++) {
                double d = a.distanceTo(nodes.get(j));
                if (d < min) {
                    min = d;
                }
            }
        }
        return min;
    }
}
