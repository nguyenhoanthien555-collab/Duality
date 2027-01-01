package com.ember.duality.skilltree.client.ui;

import com.ember.duality.client.gui.CodexScreen;
import com.ember.duality.network.ModNetwork;
import com.ember.duality.skilltree.AnimeBranchId;
import com.ember.duality.skilltree.C2SSkillTreeActionPacket;
import com.ember.duality.skilltree.SkillTreeCatalog;
import com.ember.duality.skilltree.client.ClientSkillTreeState;
import com.ember.duality.skilltree.client.ui.SkillTreeUiLayout.NodePos;
import com.ember.duality.skilltree.client.ui.SkillTreeUiLayout.NodeShape;
import com.ember.duality.skilltree.client.ui.SkillTreeUiLayout.PanelBounds;
import com.ember.duality.skilltree.client.ui.SkillTreeUiLayout.Point2D;
import com.ember.duality.skilltree.client.ui.SkillTreeUiLayout.Rect;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Locale;

/**
 * Celestial Constellation Anime Skill Tree screen.
 *
 * <p>Left/center interactive astrolabe canvas renders all 12 radial spokes (30 deg spacing)
 * and 72 shaped nodes around the central Equinox Origin medallion, with drag-pan, cursor-anchored
 * zoom, animated meridian light pulses along the committed path, and crisp padlocks on locked
 * spokes. Right-hand sleek inspector displays SP balance, Soul XP hairline meter, branch status,
 * wrapped node details, unlock action, and clean return to Living Codex.</p>
 */
public class AnimeSkillTreeScreen extends Screen {

    // Refined Celestial Constellation Palette (matched to Living Codex obsidian-indigo aesthetic)
    private static final int COL_BACKDROP        = 0xE605070E;
    private static final int COL_CANVAS_TOP      = 0xF507090F;
    private static final int COL_CANVAS_BOTTOM   = 0xF50C1220;
    private static final int COL_INSPECTOR_BG    = 0xF40E1320;
    private static final int COL_SURFACE_RAISED  = 0xD8141C2E;
    private static final int COL_BORDER_SLATE    = 0xFF2A364F;
    private static final int COL_BORDER_INNER    = 0x581E2A40;
    private static final int COL_DIVIDER         = 0xFF25324A;
    private static final int COL_GOLD            = 0xFFD4AF37;
    private static final int COL_GOLD_SOFT       = 0xFFF2E2B8;
    private static final int COL_CYAN            = 0xFF5CC8E8;
    private static final int COL_CYAN_SOFT       = 0xFFD7F3FC;
    private static final int COL_TEXT_PRIMARY    = 0xFFEAEFF7;
    private static final int COL_TEXT_SECONDARY  = 0xFFB8C2D4;
    private static final int COL_TEXT_MUTED      = 0xFF7B879B;
    private static final int COL_LOCKED_SLATE    = 0xFF47546C;
    private static final int COL_UNLOCKED_EMERALD = 0xFF4ED9A6;

    private static final String[] TIER_LABELS = {
            "NODE 1", "NODE 2", "NODE 3", "NODE 4", "MILESTONE I",
            "NODE 6", "NODE 7", "NODE 8", "NODE 9", "MILESTONE II",
            "NODE 11", "NODE 12", "NODE 13", "NODE 14", "MILESTONE III",
            "NODE 16", "NODE 17", "NODE 18", "NODE 19", "CAPSTONE"
    };

    private static final int STAR_COUNT = 84;
    private static final float[] STAR_X = new float[STAR_COUNT];
    private static final float[] STAR_Y = new float[STAR_COUNT];
    private static final float[] STAR_SIZE = new float[STAR_COUNT];
    private static final float[] STAR_PHASE = new float[STAR_COUNT];
    private static final int[] STAR_TINT = new int[STAR_COUNT];

    static {
        // Deterministic starfield distribution across normalized [-1..1] canvas coordinates
        long seed = 0x455155494E4F58L;
        for (int i = 0; i < STAR_COUNT; i++) {
            seed = seed * 6364136223846793005L + 1442695040888963407L;
            float rx = ((seed >>> 33) & 0xFFFFL) / 65535.0f;
            seed = seed * 6364136223846793005L + 1442695040888963407L;
            float ry = ((seed >>> 33) & 0xFFFFL) / 65535.0f;
            seed = seed * 6364136223846793005L + 1442695040888963407L;
            float r3 = ((seed >>> 33) & 0xFFFFL) / 65535.0f;
            STAR_X[i] = rx;
            STAR_Y[i] = ry;
            STAR_SIZE[i] = r3 > 0.84f ? 1.5f : (r3 > 0.45f ? 1.0f : 0.75f);
            STAR_PHASE[i] = r3 * 6.283185f;
            STAR_TINT[i] = (i % 7 == 0) ? 0xD4AF37 : ((i % 3 == 0) ? 0x5CC8E8 : 0xDCE6F7);
        }
    }

    private final Screen parentScreen;
    private final List<NodePos> layoutNodes = SkillTreeUiLayout.computeAllNodes();

    private PanelBounds bounds;
    private double panWorldX = 0.0;
    private double panWorldY = 0.0;
    private double zoom = SkillTreeUiLayout.DEFAULT_ZOOM;
    private boolean initializedView = false;

    private int selectedBranchIndex = 0;
    private int selectedNodeIndex = 0;
    private NodePos hoveredNode = null;

    private boolean draggingCanvas = false;
    private boolean dragMoved = false;
    private double dragStartX = 0.0;
    private double dragStartY = 0.0;
    private double dragLastX = 0.0;
    private double dragLastY = 0.0;

    private int inspectorScroll = 0;
    private int inspectorMaxScroll = 0;

    // Interactive button hitboxes updated each frame from current PanelBounds
    private Rect resetViewRect = new Rect(0, 0, 0, 0);
    private Rect actionButtonRect = new Rect(0, 0, 0, 0);
    private Rect backButtonRect = new Rect(0, 0, 0, 0);

    public AnimeSkillTreeScreen() {
        this(null);
    }

    public AnimeSkillTreeScreen(Screen parent) {
        super(Component.literal("Anime Skill Tree"));
        this.parentScreen = parent;
    }

    @Override
    protected void init() {
        super.init();
        this.bounds = SkillTreeUiLayout.computePanelBounds(this.width, this.height);
        this.resetViewRect = SkillTreeUiLayout.computeResetViewButton(this.bounds);

        if (!initializedView) {
            resetCameraToOverview();
            selectInitialNodeFromState();
            requestFreshServerSync();
            initializedView = true;
        }
    }

    private void requestFreshServerSync() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() != null) {
            ModNetwork.CHANNEL.sendToServer(new C2SSkillTreeActionPacket(
                    C2SSkillTreeActionPacket.ACTION_REQUEST_SYNC, "", -1));
        }
    }

    private void selectInitialNodeFromState() {
        String chosenId = ClientSkillTreeState.getChosenBranchId();
        if (chosenId != null && !chosenId.isEmpty()) {
            AnimeBranchId chosen = AnimeBranchId.byId(chosenId);
            if (chosen != null) {
                selectedBranchIndex = chosen.ordinal();
                int unlocked = ClientSkillTreeState.getUnlockedNodeCount();
                selectedNodeIndex = Math.max(0, Math.min(SkillTreeUiLayout.NODES_PER_BRANCH - 1, unlocked));
                return;
            }
        }
        selectedBranchIndex = 0;
        selectedNodeIndex = 0;
    }

    private void resetCameraToOverview() {
        // Open spacious & readable (~62% zoom, Path-of-Exile feel) instead of cramming all 240 nodes into 14%!
        this.zoom = SkillTreeUiLayout.DEFAULT_ZOOM;
        String chosenId = ClientSkillTreeState.getChosenBranchId();
        if (chosenId != null && !chosenId.isEmpty()) {
            AnimeBranchId chosen = AnimeBranchId.byId(chosenId);
            if (chosen != null) {
                int targetNode = Math.max(0, Math.min(SkillTreeUiLayout.NODES_PER_BRANCH - 1,
                        ClientSkillTreeState.getUnlockedNodeCount()));
                NodePos np = SkillTreeUiLayout.computeNode(chosen.ordinal(), targetNode);
                this.panWorldX = SkillTreeUiLayout.clampPan(-np.x() * 0.72);
                this.panWorldY = SkillTreeUiLayout.clampPan(-np.y() * 0.72);
                return;
            }
        }
        this.panWorldX = 0.0;
        this.panWorldY = 0.0;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        Minecraft mc = Minecraft.getInstance();
        if (this.parentScreen != null) {
            mc.setScreen(this.parentScreen);
        } else {
            super.onClose();
        }
    }

    private void returnToCodex() {
        Minecraft mc = Minecraft.getInstance();
        playClickSound(1.05f);
        if (this.parentScreen != null) {
            mc.setScreen(this.parentScreen);
        } else {
            mc.setScreen(new CodexScreen());
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.bounds = SkillTreeUiLayout.computePanelBounds(this.width, this.height);
        this.resetViewRect = SkillTreeUiLayout.computeResetViewButton(this.bounds);

        // Soft dark backdrop over world
        g.fill(0, 0, this.width, this.height, COL_BACKDROP);

        // Update hovered node cleanly (ignoring clicks over Reset View button)
        if (!resetViewRect.contains(mouseX, mouseY)) {
            this.hoveredNode = SkillTreeUiLayout.hitTestNode(
                    mouseX, mouseY, layoutNodes, bounds, panWorldX, panWorldY, zoom);
        } else {
            this.hoveredNode = null;
        }

        float timeSec = (System.currentTimeMillis() % 600_000L) / 1000.0f;

        renderStarMapCanvas(g, mouseX, mouseY, timeSec);
        renderInspectorPanel(g, mouseX, mouseY);

        super.render(g, mouseX, mouseY, partialTick);
    }

    // =========================================================================
    // LEFT / CENTER INTERACTIVE CONSTELLATION CANVAS
    // =========================================================================

    private void renderStarMapCanvas(GuiGraphics g, int mouseX, int mouseY, float timeSec) {
        int cx0 = bounds.canvasX();
        int cy0 = bounds.canvasY();
        int cw = bounds.canvasW();
        int ch = bounds.canvasH();

        // Outer frame & deep gradient space backdrop
        g.fill(cx0 - 1, cy0 - 1, cx0 + cw + 1, cy0 + ch + 1, 0x60000000);
        g.fillGradient(cx0, cy0, cx0 + cw, cy0 + ch, COL_CANVAS_TOP, COL_CANVAS_BOTTOM);
        drawBorder(g, cx0, cy0, cw, ch, COL_BORDER_SLATE);
        drawBorder(g, cx0 + 2, cy0 + 2, cw - 4, ch - 4, COL_BORDER_INNER);
        drawCornerBevels(g, cx0, cy0, cw, ch, 8, COL_GOLD, COL_CYAN);

        AnimeBranchId[] branches = AnimeBranchId.values();
        int branchCount = Math.min(branches.length, SkillTreeUiLayout.BRANCH_COUNT);
        String chosenBranchId = ClientSkillTreeState.getChosenBranchId();
        boolean hasCommittedBranch = chosenBranchId != null && !chosenBranchId.isEmpty();

        // Strictly scissor all constellation geometry inside canvas interior
        g.enableScissor(cx0 + 1, cy0 + 1, cx0 + cw - 1, cy0 + ch - 1);
        try {
            // Flush GuiGraphics managed draws before batched Blaze3D vector rendering
            g.flush();
            Matrix4f mat = g.pose().last().pose();

            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableCull();
            RenderSystem.setShader(GameRenderer::getPositionColorShader);

            Tesselator tess = Tesselator.getInstance();
            BufferBuilder buf = tess.getBuilder();
            buf.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

            // 1. Subtle parallax starfield dots
            emitStarfield(buf, mat, cx0, cy0, cw, ch, timeSec);

            // 2. Subtle concentric astrolabe meridian rings & 30-degree compass ticks
            emitAstrolabeMeridians(buf, mat, timeSec);

            // 3. 12 Radial spokes + animated meridian pulses on committed unlocked segments
            emitRadialSpokes(buf, mat, branches, branchCount, chosenBranchId, hasCommittedBranch, timeSec);

            // 4. All 72 shaped constellation nodes (Minor Circle, Ascendant Octagon, Capstone Star-Seal)
            emitConstellationNodes(buf, mat, branches, branchCount, hasCommittedBranch, timeSec);

            // 5. Crisp minimal padlock icons at the root of the 11 locked branches
            if (hasCommittedBranch) {
                emitBranchPadlocks(buf, mat, branches, branchCount);
            }

            // 6. Central EQUINOX ORIGIN core medallion
            emitEquinoxOriginMedallion(buf, mat, timeSec);

            tess.end();
            RenderSystem.enableCull();

            // 7. Crisp vector-aligned labels (Equinox Origin title + active/hovered/zoomed branch tags)
            renderCanvasWorldLabels(g, branches, branchCount, chosenBranchId, hasCommittedBranch);

            // 8. Non-overlapping canvas HUD micro-strip & Reset View button
            renderCanvasHudOverlays(g, mouseX, mouseY);
        } finally {
            g.disableScissor();
        }
    }

    private void emitStarfield(BufferBuilder buf, Matrix4f mat, int cx0, int cy0, int cw, int ch, float timeSec) {
        double parallaxX = panWorldX * zoom * 0.22;
        double parallaxY = panWorldY * zoom * 0.22;
        for (int i = 0; i < STAR_COUNT; i++) {
            float sx = cx0 + positiveMod((float) (STAR_X[i] * cw + parallaxX), cw);
            float sy = cy0 + positiveMod((float) (STAR_Y[i] * ch + parallaxY), ch);
            float twinkle = 0.45f + 0.55f * (float) Math.sin(timeSec * 1.15f + STAR_PHASE[i]);
            int alpha = clampByte((int) (26 + twinkle * 58));
            int col = (alpha << 24) | STAR_TINT[i];
            float sz = STAR_SIZE[i];
            emitRect(buf, mat, sx - sz * 0.5f, sy - sz * 0.5f, sz, sz, col);
        }
    }

    private void emitAstrolabeMeridians(BufferBuilder buf, Matrix4f mat, float timeSec) {
        Point2D origin = SkillTreeUiLayout.worldToScreen(0.0, 0.0, bounds, panWorldX, panWorldY, zoom);
        float ox = (float) origin.x();
        float oy = (float) origin.y();
        float ringStroke = Math.max(0.65f, (float) (0.95 * zoom));

        // Highlight ONLY the 4 major chapter rings (Nodes 5 / 10 / 15 / Capstone 20) for a clean, uncrowded astrolabe!
        int[] majorRings = {4, 9, 14, 19};
        for (int t : majorRings) {
            float r = (float) (SkillTreeUiLayout.RING_RADII[t] * zoom);
            int ringColor = (t == 19) ? 0x383F5478 : ((t == 9) ? 0x2C3A4E70 : 0x222D3F5E);
            emitRegularPolyRing(buf, mat, ox, oy, r - ringStroke * 0.5f, r + ringStroke * 0.5f, 84, 0.0f, ringColor);
        }

        // Outer astrolabe bezel ring & faint degree ticks
        float outerR = (float) ((SkillTreeUiLayout.RING_RADII[19] + 24.0) * zoom);
        emitRegularPolyRing(buf, mat, ox, oy, outerR - ringStroke, outerR + ringStroke * 0.3f, 84, 0.0f, 0x3A3A4E70);

        float innerTickR = outerR - Math.max(2.0f, (float) (4.5 * zoom));
        float majorTickR = outerR + Math.max(2.5f, (float) (5.5 * zoom));
        for (int deg = 0; deg < 360; deg += 10) {
            double rad = Math.toRadians(deg - 90.0);
            boolean major = (deg % 30 == 0);
            float r0 = major ? innerTickR : (outerR - Math.max(1.2f, (float) (2.5 * zoom)));
            float r1 = major ? majorTickR : outerR;
            int col = major ? 0x48D4AF37 : 0x26415578;
            float cos = (float) Math.cos(rad);
            float sin = (float) Math.sin(rad);
            emitSegment(buf, mat, ox + cos * r0, oy + sin * r0, ox + cos * r1, oy + sin * r1,
                    major ? Math.max(0.55f, (float) (0.75 * zoom)) : 0.45f, col);
        }

        // Slow rotating inner celestial halo ring around origin
        float haloR = (float) ((SkillTreeUiLayout.ORIGIN_RADIUS + 10.0) * zoom);
        float rot = timeSec * 0.08f;
        emitRegularPolyRing(buf, mat, ox, oy, haloR - 0.5f, haloR + 0.5f, 48, rot, 0x325CC8E8);
    }

    private void emitRadialSpokes(
            BufferBuilder buf,
            Matrix4f mat,
            AnimeBranchId[] branches,
            int branchCount,
            String chosenBranchId,
            boolean hasCommittedBranch,
            float timeSec
    ) {
        Point2D origin = SkillTreeUiLayout.worldToScreen(0.0, 0.0, bounds, panWorldX, panWorldY, zoom);
        float ox = (float) origin.x();
        float oy = (float) origin.y();
        float baseHalfW = Math.max(0.75f, (float) (1.25 * zoom));

        for (int b = 0; b < branchCount; b++) {
            AnimeBranchId branch = branches[b];
            boolean locked = ClientSkillTreeState.isBranchLocked(branch.id());
            boolean committed = hasCommittedBranch && branch.id().equals(chosenBranchId);
            boolean selectedBranch = (b == selectedBranchIndex);
            boolean hoveredBranch = (hoveredNode != null && hoveredNode.branchIndex() == b);

            int primaryRgb = branch.primaryRgb() & 0x00FFFFFF;
            int secondaryRgb = branch.secondaryRgb() & 0x00FFFFFF;
            double angle = SkillTreeUiLayout.spokeAngleRad(b);
            float cos = (float) Math.cos(angle);
            float sin = (float) Math.sin(angle);

            float prevX = ox + cos * (float) (SkillTreeUiLayout.ORIGIN_RADIUS * zoom);
            float prevY = oy + sin * (float) (SkillTreeUiLayout.ORIGIN_RADIUS * zoom);

            for (int n = 0; n < SkillTreeUiLayout.NODES_PER_BRANCH; n++) {
                NodePos node = layoutNodes.get(b * SkillTreeUiLayout.NODES_PER_BRANCH + n);
                Point2D sp = SkillTreeUiLayout.worldToScreen(node.x(), node.y(), bounds, panWorldX, panWorldY, zoom);
                float nx = (float) sp.x();
                float ny = (float) sp.y();

                boolean segUnlocked = committed && ClientSkillTreeState.isNodeUnlocked(branch.id(), n);
                boolean segNext = !locked && !segUnlocked && n == ClientSkillTreeState.getUnlockedNodeCount()
                        && (!hasCommittedBranch || committed);

                if (locked) {
                    // Dimmed, quiet slate spoke
                    int dimCol = (hoveredBranch || selectedBranch) ? 0x623B4963 : 0x3A253147;
                    emitSegment(buf, mat, prevX, prevY, nx, ny, Math.max(0.6f, baseHalfW * 0.65f), dimCol);
                } else if (segUnlocked) {
                    // Luminous committed unlocked meridian + soft outer glow + animated traveling light pulse
                    emitSegment(buf, mat, prevX, prevY, nx, ny, baseHalfW * 2.5f, withAlpha(primaryRgb, 0x34));
                    emitSegment(buf, mat, prevX, prevY, nx, ny, baseHalfW * 1.25f, withAlpha(primaryRgb, 0xEC));
                    emitSegment(buf, mat, prevX, prevY, nx, ny, Math.max(0.55f, baseHalfW * 0.45f), 0xCCF7F0D4);

                    // Animated traveling meridian spark along each unlocked segment
                    float phase = positiveMod(timeSec * 0.72f - n * 0.16f, 1.0f);
                    float tail = Math.max(0.0f, phase - 0.28f);
                    float px0 = prevX + (nx - prevX) * tail;
                    float py0 = prevY + (ny - prevY) * tail;
                    float px1 = prevX + (nx - prevX) * phase;
                    float py1 = prevY + (ny - prevY) * phase;
                    emitGradientSegment(buf, mat,
                            px0, py0, withAlpha(secondaryRgb, 0x00),
                            px1, py1, withAlpha(0xFFF6D6, 0xF0),
                            baseHalfW * 1.45f);
                } else {
                    // Available branch before commitment OR future locked tier on committed branch
                    int auraAlpha = (hoveredBranch || selectedBranch) ? 0x36 : (committed ? 0x26 : 0x1A);
                    int coreAlpha = (hoveredBranch || selectedBranch) ? 0xC8 : (committed ? 0x98 : 0x68);
                    if (segNext) {
                        coreAlpha = Math.min(0xE8, coreAlpha + 0x28);
                    }
                    emitSegment(buf, mat, prevX, prevY, nx, ny, baseHalfW * 2.0f, withAlpha(primaryRgb, auraAlpha));
                    emitSegment(buf, mat, prevX, prevY, nx, ny, baseHalfW * 0.85f, withAlpha(primaryRgb, coreAlpha));
                }

                prevX = nx;
                prevY = ny;
            }
        }
    }

    private void emitConstellationNodes(
            BufferBuilder buf,
            Matrix4f mat,
            AnimeBranchId[] branches,
            int branchCount,
            boolean hasCommittedBranch,
            float timeSec
    ) {
        float pulse = 0.5f + 0.5f * (float) Math.sin(timeSec * 3.4f);

        for (int b = 0; b < branchCount; b++) {
            AnimeBranchId branch = branches[b];
            boolean branchLocked = ClientSkillTreeState.isBranchLocked(branch.id());
            int primaryRgb = branch.primaryRgb() & 0x00FFFFFF;
            int secondaryRgb = branch.secondaryRgb() & 0x00FFFFFF;

            for (int n = 0; n < SkillTreeUiLayout.NODES_PER_BRANCH; n++) {
                NodePos node = layoutNodes.get(b * SkillTreeUiLayout.NODES_PER_BRANCH + n);
                Point2D sp = SkillTreeUiLayout.worldToScreen(node.x(), node.y(), bounds, panWorldX, panWorldY, zoom);
                float cx = (float) sp.x();
                float cy = (float) sp.y();
                float minDrawR = switch (node.shape()) {
                    case MINOR_CIRCLE -> 1.8f;
                    case ASCENDANT_OCTAGON -> 3.6f;
                    case CAPSTONE_STAR -> 5.2f;
                };
                float r = Math.max(minDrawR, (float) (node.radius() * zoom));

                boolean unlocked = ClientSkillTreeState.isNodeUnlocked(branch.id(), n);
                boolean canUnlock = ClientSkillTreeState.canUnlockNode(branch.id(), n);
                boolean isNextSequential = !branchLocked && !unlocked && n == ClientSkillTreeState.getUnlockedNodeCount();
                boolean selected = (b == selectedBranchIndex && n == selectedNodeIndex);
                boolean hovered = (hoveredNode != null
                        && hoveredNode.branchIndex() == b
                        && hoveredNode.nodeIndex() == n);

                // Soft outer aura halo for unlocked, next-unlockable, selected, or hovered nodes
                if (unlocked) {
                    emitRegularPolyFill(buf, mat, cx, cy, r * 1.55f, 20, 0.0f, withAlpha(primaryRgb, 0x2E));
                } else if (canUnlock) {
                    int a = (int) (0x20 + pulse * 0x2C);
                    emitRegularPolyFill(buf, mat, cx, cy, r * (1.42f + pulse * 0.16f), 20, 0.0f, withAlpha(primaryRgb, a));
                } else if (!branchLocked && (hovered || selected)) {
                    emitRegularPolyFill(buf, mat, cx, cy, r * 1.38f, 20, 0.0f, withAlpha(primaryRgb, 0x26));
                }

                // Node color hierarchy
                int fillCol;
                int borderCol;
                int coreCol;
                if (branchLocked) {
                    fillCol = (hovered || selected) ? 0xE8131A29 : 0xD80A0E17;
                    borderCol = (hovered || selected) ? 0xCC5A6B88 : 0x992D3A52;
                    coreCol = 0x5529354B;
                } else if (unlocked) {
                    fillCol = 0xF5121A2C;
                    borderCol = withAlpha(primaryRgb, 0xFF);
                    coreCol = blendColor(primaryRgb, secondaryRgb, 0.35f, 0xF5);
                } else if (canUnlock) {
                    fillCol = 0xF2121A2D;
                    borderCol = blendColor(primaryRgb, 0xF2E2B8, 0.35f * pulse, 0xFF);
                    coreCol = withAlpha(primaryRgb, (int) (0x85 + pulse * 0x55));
                } else if (isNextSequential) {
                    fillCol = 0xEC0E1422;
                    borderCol = withAlpha(primaryRgb, 0xC8);
                    coreCol = withAlpha(primaryRgb, 0x4C);
                } else {
                    fillCol = 0xE60B101C;
                    borderCol = withAlpha(primaryRgb, hasCommittedBranch ? 0x80 : 0x96);
                    coreCol = withAlpha(primaryRgb, 0x2C);
                }

                float stroke = Math.max(0.85f, r * 0.14f);

                // Distinct silhouette per tier shape!
                if (node.shape() == NodeShape.MINOR_CIRCLE) {
                    emitRegularPolyFill(buf, mat, cx, cy, r, 24, 0.0f, fillCol);
                    emitRegularPolyRing(buf, mat, cx, cy, r - stroke, r, 24, 0.0f, borderCol);
                    emitRegularPolyFill(buf, mat, cx, cy, r * (unlocked ? 0.54f : 0.36f), 16, 0.0f, coreCol);
                    if (unlocked) {
                        emitRegularPolyFill(buf, mat, cx, cy, r * 0.22f, 12, 0.0f, 0xEEFFF9E6);
                    }
                } else if (node.shape() == NodeShape.ASCENDANT_OCTAGON) {
                    float rot = (float) (Math.PI / 8.0);
                    // Crisp antique-gold Milestone diamond halo (Nodes 5 / 10 / 15)
                    emitRegularPolyRing(buf, mat, cx, cy, r * 1.24f - stroke * 0.55f, r * 1.24f, 4, 0.0f,
                            branchLocked ? 0x5547546C : withAlpha(unlocked ? 0xFFD4AF37 : primaryRgb, unlocked ? 0xE8 : 0x99));
                    emitRegularPolyFill(buf, mat, cx, cy, r, 8, rot, fillCol);
                    emitRegularPolyRing(buf, mat, cx, cy, r - stroke * 1.05f, r, 8, rot, borderCol);
                    // Crisp inner diamond facet
                    emitRegularPolyRing(buf, mat, cx, cy, r * 0.56f - stroke * 0.55f, r * 0.56f, 4, 0.0f,
                            branchLocked ? 0x663B4861 : withAlpha(primaryRgb, unlocked ? 0xDD : 0x66));
                    emitRegularPolyFill(buf, mat, cx, cy, r * (unlocked ? 0.44f : 0.28f), 4, 0.0f, coreCol);
                    if (unlocked) {
                        emitRegularPolyFill(buf, mat, cx, cy, r * 0.18f, 4, 0.0f, 0xF5FFF9E8);
                    }
                } else {
                    // CAPSTONE_STAR: Ornate double-ring star-seal node
                    float outerStroke = Math.max(0.95f, r * 0.11f);
                    emitRegularPolyFill(buf, mat, cx, cy, r, 28, 0.0f, fillCol);
                    // Outer antique-gold / branch ring
                    int outerRingCol = branchLocked ? borderCol : (unlocked ? COL_GOLD : borderCol);
                    emitRegularPolyRing(buf, mat, cx, cy, r - outerStroke, r, 28, 0.0f, outerRingCol);
                    // Spaced inner meridian ring
                    float innerRingR = r * 0.78f;
                    emitRegularPolyRing(buf, mat, cx, cy, innerRingR - outerStroke * 0.7f, innerRingR, 28, 0.0f, borderCol);
                    // 8-point celestial star-seal
                    float starRot = unlocked ? (timeSec * 0.25f) : 0.0f;
                    emitStarSealFill(buf, mat, cx, cy, r * 0.68f, r * 0.30f, 8, starRot, coreCol);
                    // Radiant core jewel
                    int jewelCol = branchLocked ? 0x7743516B : (unlocked ? 0xFFFDF5DA : withAlpha(secondaryRgb, 0xB8));
                    emitRegularPolyFill(buf, mat, cx, cy, r * 0.20f, 12, 0.0f, jewelCol);
                }

                // Hover & Selection reticles
                if (hovered && !selected) {
                    float hr = r + Math.max(2.0f, r * 0.24f);
                    emitRegularPolyRing(buf, mat, cx, cy, hr - 0.85f, hr, 24, 0.0f, 0xCC5CC8E8);
                }
                if (selected) {
                    float sr = r + Math.max(2.5f, r * 0.30f);
                    emitRegularPolyRing(buf, mat, cx, cy, sr - 1.15f, sr, 28, 0.0f, COL_GOLD);
                    // 4 crisp cardinal pointer ticks around selected node
                    float t0 = sr + 0.5f;
                    float t1 = sr + Math.max(2.4f, r * 0.24f);
                    for (int k = 0; k < 4; k++) {
                        double ka = k * Math.PI * 0.5;
                        float kc = (float) Math.cos(ka);
                        float ks = (float) Math.sin(ka);
                        emitSegment(buf, mat, cx + kc * t0, cy + ks * t0, cx + kc * t1, cy + ks * t1, 0.8f, COL_GOLD_SOFT);
                    }
                }
            }
        }
    }

    private void emitBranchPadlocks(BufferBuilder buf, Matrix4f mat, AnimeBranchId[] branches, int branchCount) {
        float scale = Math.max(0.55f, Math.min(1.25f, (float) zoom * 1.15f));
        for (int b = 0; b < branchCount; b++) {
            if (!ClientSkillTreeState.isBranchLocked(branches[b].id())) {
                continue;
            }
            Point2D worldAnchor = SkillTreeUiLayout.padlockAnchor(b);
            Point2D sp = SkillTreeUiLayout.worldToScreen(worldAnchor.x(), worldAnchor.y(), bounds, panWorldX, panWorldY, zoom);
            float lx = (float) sp.x();
            float ly = (float) sp.y();

            // Subtle dark backing medallion so padlock reads cleanly over spoke line
            emitRegularPolyFill(buf, mat, lx, ly, 6.2f * scale, 16, 0.0f, 0xE0090D16);
            emitRegularPolyRing(buf, mat, lx, ly, 5.4f * scale, 6.2f * scale, 16, 0.0f, 0x883A4760);
            emitPadlockVector(buf, mat, lx, ly, scale, 0xCC7B8AA4, 0xCC99A8C2);
        }
    }

    private void emitEquinoxOriginMedallion(BufferBuilder buf, Matrix4f mat, float timeSec) {
        Point2D origin = SkillTreeUiLayout.worldToScreen(0.0, 0.0, bounds, panWorldX, panWorldY, zoom);
        float ox = (float) origin.x();
        float oy = (float) origin.y();
        float r = Math.max(11.0f, (float) (SkillTreeUiLayout.ORIGIN_RADIUS * zoom));
        float stroke = Math.max(1.0f, r * 0.065f);

        // Soft ambient celestial aura
        emitRegularPolyFill(buf, mat, ox, oy, r * 1.28f, 32, 0.0f, 0x1E5CC8E8);
        emitRegularPolyFill(buf, mat, ox, oy, r * 1.12f, 32, 0.0f, 0x20D4AF37);

        // Obsidian medallion core
        emitRegularPolyFill(buf, mat, ox, oy, r, 36, 0.0f, 0xFA090D17);

        // Double ornate antique-gold + cyan astrolabe rings
        emitRegularPolyRing(buf, mat, ox, oy, r - stroke * 1.2f, r, 36, 0.0f, COL_GOLD);
        emitRegularPolyRing(buf, mat, ox, oy, r * 0.84f - stroke * 0.65f, r * 0.84f, 36, 0.0f, 0xB85CC8E8);

        // Subtle 4-point equinox compass diamond behind text
        float rot = timeSec * 0.12f;
        emitStarSealFill(buf, mat, ox, oy, r * 0.68f, r * 0.22f, 4, rot, 0x22D4AF37);
        emitStarSealFill(buf, mat, ox, oy, r * 0.56f, r * 0.18f, 4, rot + (float) (Math.PI * 0.25), 0x1A5CC8E8);
    }

    private void renderCanvasWorldLabels(
            GuiGraphics g,
            AnimeBranchId[] branches,
            int branchCount,
            String chosenBranchId,
            boolean hasCommittedBranch
    ) {
        // Central EQUINOX ORIGIN text inside core medallion
        Point2D origin = SkillTreeUiLayout.worldToScreen(0.0, 0.0, bounds, panWorldX, panWorldY, zoom);
        float medallionR = Math.max(11.0f, (float) (SkillTreeUiLayout.ORIGIN_RADIUS * zoom));
        if (medallionR >= 13.0f) {
            float labelScale = Math.max(0.45f, Math.min(0.88f, medallionR / 30.0f));
            var pose = g.pose();
            pose.pushPose();
            pose.translate(origin.x(), origin.y(), 0.0);
            pose.scale(labelScale, labelScale, 1.0f);
            String topWord = "EQUINOX";
            String botWord = "ORIGIN";
            g.drawString(font, topWord, -font.width(topWord) / 2, -8, COL_GOLD_SOFT, false);
            g.drawString(font, botWord, -font.width(botWord) / 2, 1, COL_CYAN, false);
            pose.popPose();
        }

        // Always display sleek branch labels around the outer astrolabe rim so players recognize all 12 paths
        boolean showAllTags = zoom >= 0.16;
        for (int b = 0; b < branchCount; b++) {
            AnimeBranchId branch = branches[b];
            boolean committed = hasCommittedBranch && branch.id().equals(chosenBranchId);
            boolean selected = (b == selectedBranchIndex);
            boolean hovered = (hoveredNode != null && hoveredNode.branchIndex() == b);
            if (!showAllTags && !committed && !selected && !hovered) {
                continue;
            }

            Point2D worldTag = SkillTreeUiLayout.branchTagAnchor(b);
            Point2D sp = SkillTreeUiLayout.worldToScreen(worldTag.x(), worldTag.y(), bounds, panWorldX, panWorldY, zoom);
            String label = branch.displayName();
            float tagScale = Math.max(0.66f, Math.min(0.92f, (float) zoom * 0.85f));
            int textW = font.width(label);
            boolean locked = ClientSkillTreeState.isBranchLocked(branch.id());
            int textCol = locked
                    ? 0xBB7B879B
                    : ((selected || hovered || committed) ? COL_GOLD_SOFT : withAlpha(branch.primaryRgb() & 0x00FFFFFF, 0xDF));

            var pose = g.pose();
            pose.pushPose();
            pose.translate(sp.x(), sp.y(), 0.0);
            pose.scale(tagScale, tagScale, 1.0f);
            int halfW = textW / 2;
            g.fill(-halfW - 3, -5, halfW + 3, 5, 0xB807090F);
            g.drawString(font, label, -halfW, -4, textCol, false);
            pose.popPose();
        }

        // Subtle, quiet M5 / M10 / M15 milestone ring labels tucked near the top axis (zoom >= 0.45)
        if (zoom >= 0.45) {
            int[] ringIndices = {
                    SkillTreeCatalog.MILESTONE_1_INDEX,
                    SkillTreeCatalog.MILESTONE_2_INDEX,
                    SkillTreeCatalog.MILESTONE_3_INDEX
            };
            String[] ringNames = {"M5", "M10", "M15"};
            double labelAngle = Math.toRadians(-75.0);
            float labelCos = (float) Math.cos(labelAngle);
            float labelSin = (float) Math.sin(labelAngle);
            float ringLabelScale = Math.max(0.62f, Math.min(0.80f, (float) zoom * 0.78f));
            for (int i = 0; i < ringIndices.length; i++) {
                double r = SkillTreeUiLayout.RING_RADII[ringIndices[i]];
                Point2D sp = SkillTreeUiLayout.worldToScreen(
                        labelCos * r, labelSin * r, bounds, panWorldX, panWorldY, zoom);
                String rLabel = ringNames[i];
                int halfW = font.width(rLabel) / 2;
                var pose = g.pose();
                pose.pushPose();
                pose.translate(sp.x(), sp.y(), 0.0);
                pose.scale(ringLabelScale, ringLabelScale, 1.0f);
                g.fill(-halfW - 2, -4, halfW + 2, 5, 0x9907090F);
                g.drawString(font, rLabel, -halfW, -3, 0x99D4AF37, false);
                pose.popPose();
            }
        }
    }

    private void renderCanvasHudOverlays(GuiGraphics g, int mouseX, int mouseY) {
        int cx0 = bounds.canvasX();
        int cy0 = bounds.canvasY();
        int cw = bounds.canvasW();

        // Top-left subtle interaction hint
        String hint = cw < 270 ? "Drag pan · Scroll zoom" : "Drag to pan · Scroll to zoom";
        float hintScale = 0.78f;
        int hintW = Math.round(font.width(hint) * hintScale);
        int pillW = Math.min(cw - 14, hintW + 10);
        g.fill(cx0 + 6, cy0 + 6, cx0 + 6 + pillW, cy0 + 18, 0xB8080C15);
        drawBorder(g, cx0 + 6, cy0 + 6, pillW, 12, 0x602A364F);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(cx0 + 11, cy0 + 9, 0.0);
        pose.scale(hintScale, hintScale, 1.0f);
        g.drawString(font, clip(hint, Math.round((pillW - 10) / hintScale)), 0, 0, COL_TEXT_MUTED, false);
        pose.popPose();

        // Bottom-left subtle zoom readout
        int zoomPct = Math.max(1, (int) Math.round(zoom * 100.0));
        String zoomLabel = zoomPct + "%";
        pose.pushPose();
        pose.translate(cx0 + 8, bounds.canvasBottom() - 13, 0.0);
        pose.scale(0.76f, 0.76f, 1.0f);
        g.drawString(font, zoomLabel, 0, 0, 0x997B879B, false);
        pose.popPose();

        // Bottom-right tiny "Reset View" button
        boolean hoverReset = resetViewRect.contains(mouseX, mouseY);
        int btnBg = hoverReset ? 0xE618243A : 0xCC0D1321;
        int btnBorder = hoverReset ? COL_CYAN : COL_BORDER_SLATE;
        int btnText = hoverReset ? COL_CYAN_SOFT : COL_TEXT_SECONDARY;

        g.fill(resetViewRect.x(), resetViewRect.y(), resetViewRect.right(), resetViewRect.bottom(), btnBg);
        drawBorder(g, resetViewRect.x(), resetViewRect.y(), resetViewRect.w(), resetViewRect.h(), btnBorder);
        String resetLabel = "Reset View";
        float rScale = (font.width(resetLabel) > resetViewRect.w() - 6) ? 0.74f : 0.80f;
        pose.pushPose();
        pose.translate(resetViewRect.x() + resetViewRect.w() * 0.5, resetViewRect.y() + resetViewRect.h() * 0.5, 0.0);
        pose.scale(rScale, rScale, 1.0f);
        g.drawString(font, resetLabel, -font.width(resetLabel) / 2, -4, btnText, false);
        pose.popPose();
    }

    // =========================================================================
    // RIGHT-HAND SLEEK INSPECTOR PANEL
    // =========================================================================

    private void renderInspectorPanel(GuiGraphics g, int mouseX, int mouseY) {
        int ix = bounds.inspectorX();
        int iy = bounds.inspectorY();
        int iw = bounds.inspectorW();
        int ih = bounds.inspectorH();

        // Crisp inspector frame
        g.fill(ix - 1, iy - 1, ix + iw + 1, iy + ih + 1, 0x60000000);
        g.fill(ix, iy, ix + iw, iy + ih, COL_INSPECTOR_BG);
        drawBorder(g, ix, iy, iw, ih, COL_BORDER_SLATE);
        drawBorder(g, ix + 2, iy + 2, iw - 4, ih - 4, COL_BORDER_INNER);
        drawCornerBevels(g, ix, iy, iw, ih, 7, COL_GOLD, COL_CYAN);

        int padX = iw < 175 ? 7 : 10;
        int innerX = ix + padX;
        int innerW = Math.max(40, iw - padX * 2);
        int y = iy + 7;

        // 1. Top Header: "Skill Tree" + crisp SP balance pill
        int availableSp = ClientSkillTreeState.getAvailablePoints();
        String spText = availableSp + " SP";
        int spPillW = font.width(spText) + 10;
        int spPillX = innerX + innerW - spPillW;
        g.fill(spPillX, y, spPillX + spPillW, y + 12, availableSp > 0 ? 0x38D4AF37 : 0x301B2336);
        drawBorder(g, spPillX, y, spPillW, 12, availableSp > 0 ? COL_GOLD : COL_BORDER_SLATE);
        g.drawString(font, spText, spPillX + 5, y + 2, availableSp > 0 ? COL_GOLD_SOFT : COL_TEXT_MUTED, false);

        String headerTitle = clip("SKILL TREE", Math.max(24, innerW - spPillW - 5));
        g.drawString(font, headerTitle, innerX, y + 2, COL_GOLD_SOFT, false);
        y += 16;

        // 2. Soul XP thin hairline progress bar
        int soulXp = ClientSkillTreeState.getSoulXp();
        int soulXpNext = Math.max(1, ClientSkillTreeState.getSoulXpToNextPoint());
        float xpRatio = Math.max(0.0f, Math.min(1.0f, (float) soulXp / (float) soulXpNext));
        String xpCountStr = soulXp + " / " + soulXpNext;

        drawScaledText(g, "Soul XP", innerX, y, 0.78f, COL_TEXT_MUTED);
        int xpCountW = Math.round(font.width(xpCountStr) * 0.78f);
        drawScaledText(g, xpCountStr, innerX + innerW - xpCountW, y, 0.78f, COL_CYAN);
        y += 9;

        g.fill(innerX, y, innerX + innerW, y + 2, 0xFF1A2438);
        int fillW = Math.round(innerW * xpRatio);
        if (fillW > 0) {
            g.fill(innerX, y, innerX + fillW, y + 2, COL_CYAN);
            int tipX = Math.max(innerX, innerX + fillW - 2);
            g.fill(tipX, y, innerX + fillW, y + 2, COL_GOLD_SOFT);
        }
        y += 6;

        drawDividerRule(g, innerX, y, innerW, COL_DIVIDER, COL_GOLD);
        y += 5;

        // Resolve selected branch & node safely
        AnimeBranchId[] branches = AnimeBranchId.values();
        int safeBranchIdx = Math.max(0, Math.min(branches.length - 1, selectedBranchIndex));
        AnimeBranchId branch = branches[safeBranchIdx];
        List<SkillTreeCatalog.SkillNodeDef> branchNodes = SkillTreeCatalog.nodesOf(branch);
        int safeNodeIdx = Math.max(0, Math.min(branchNodes.size() - 1, selectedNodeIndex));
        SkillTreeCatalog.SkillNodeDef nodeDef = branchNodes.isEmpty() ? null : branchNodes.get(safeNodeIdx);

        String chosenBranchId = ClientSkillTreeState.getChosenBranchId();
        boolean committed = chosenBranchId != null && chosenBranchId.equals(branch.id());
        boolean branchLocked = ClientSkillTreeState.isBranchLocked(branch.id());
        int branchAccent = withAlpha(branch.primaryRgb() & 0x00FFFFFF, 0xFF);

        // 3. Selected Branch Header: Path Title + Status Chip + Origin Credit + Tier Pips
        String statusText = committed ? "COMMITTED" : (branchLocked ? "LOCKED" : "AVAILABLE");
        float chipScale = 0.70f;
        int chipW = Math.round(font.width(statusText) * chipScale) + 8;
        int chipX = innerX + innerW - chipW;
        int chipBg = committed ? 0x38D4AF37 : (branchLocked ? 0x351B2231 : 0x325CC8E8);
        int chipBorder = committed ? COL_GOLD : (branchLocked ? COL_LOCKED_SLATE : COL_CYAN);
        int chipTextCol = committed ? COL_GOLD_SOFT : (branchLocked ? COL_TEXT_MUTED : COL_CYAN_SOFT);

        g.fill(chipX, y, chipX + chipW, y + 11, chipBg);
        drawBorder(g, chipX, y, chipW, 11, chipBorder);
        drawScaledText(g, statusText, chipX + 4, y + 3, chipScale, chipTextCol);

        String pathTitle = clip(branch.pathTitle(), Math.max(24, innerW - chipW - 5));
        g.drawString(font, pathTitle, innerX, y + 1, COL_TEXT_PRIMARY, false);
        y += 12;

        String originCredit = clip(branch.originLabel(), Math.round(innerW / 0.84f));
        drawScaledText(g, originCredit, innerX, y, 0.84f, branchLocked ? COL_TEXT_MUTED : COL_CYAN);
        y += 10;

        // Continuous slim 20-node progress bar with 4 antique-gold milestone diamonds (M5 / M10 / M15 / Capstone)
        int unlockedInBranch = committed ? ClientSkillTreeState.getUnlockedNodeCount() : 0;
        String progStr = unlockedInBranch + " / " + SkillTreeUiLayout.NODES_PER_BRANCH;
        float progScale = 0.78f;
        int progW = Math.round(font.width(progStr) * progScale);
        int barX = innerX;
        int barW = Math.max(40, innerW - progW - 8);
        int barH = 3;
        int barY = y + 3;
        int barCenterY = barY + 1;

        // Track background + subtle slate bezel
        g.fill(barX, barY, barX + barW, barY + barH, branchLocked ? 0xFF121826 : 0xFF1A2438);
        drawBorder(g, barX, barY - 1, barW, barH + 2, 0x702A364F);

        // Unlocked progress fill
        float progRatio = Math.max(0.0f, Math.min(1.0f, (float) unlockedInBranch / (float) SkillTreeUiLayout.NODES_PER_BRANCH));
        int filledW = Math.round(barW * progRatio);
        if (filledW > 0) {
            int fillCol = branchLocked ? 0xFF39465E : branchAccent;
            g.fill(barX, barY, barX + filledW, barY + barH, fillCol);
            g.fill(barX, barY, barX + filledW, barY + 1, 0x44FFFFFF);
            if (unlockedInBranch < SkillTreeUiLayout.NODES_PER_BRANCH) {
                int tipX = Math.max(barX, barX + filledW - 2);
                g.fill(tipX, barY, barX + filledW, barY + barH, COL_GOLD_SOFT);
            }
        }

        // 4 antique-gold diamond milestone notches at 25% (M5), 50% (M10), 75% (M15), and 100% (Capstone)
        int[] milestoneIndices = {
                SkillTreeCatalog.MILESTONE_1_INDEX,
                SkillTreeCatalog.MILESTONE_2_INDEX,
                SkillTreeCatalog.MILESTONE_3_INDEX,
                SkillTreeCatalog.CAPSTONE_NODE_INDEX
        };
        float[] milestoneRatios = {0.25f, 0.50f, 0.75f, 1.00f};
        for (int m = 0; m < milestoneIndices.length; m++) {
            int mx = barX + Math.round((barW - 1) * milestoneRatios[m]);
            boolean mUnlocked = unlockedInBranch > milestoneIndices[m];
            boolean mSelected = safeNodeIdx == milestoneIndices[m];
            int dRadius = (m == 3) ? 3 : 2;
            int dBorder = mSelected ? 0xFFFFF8DC : (mUnlocked ? COL_GOLD_SOFT : (branchLocked ? COL_LOCKED_SLATE : COL_GOLD));
            int dFill = mUnlocked ? (m == 3 ? COL_GOLD_SOFT : COL_GOLD) : 0xFF0E1320;
            drawDiamondNotch(g, mx, barCenterY, dRadius, dFill, dBorder);
        }

        // Subtle bright gold cursor tick marking the currently selected node (safeNodeIdx)
        float cursorRatio = (safeNodeIdx + 1) / (float) SkillTreeUiLayout.NODES_PER_BRANCH;
        int cursorX = barX + Math.round((barW - 1) * cursorRatio);
        g.fill(cursorX, barY - 3, cursorX + 1, barY + barH + 2, 0xFFFFF6D6);
        g.fill(cursorX - 1, barY - 3, cursorX + 2, barY - 2, COL_GOLD_SOFT);

        drawScaledText(g, progStr, innerX + innerW - progW, y + 1, progScale, COL_TEXT_SECONDARY);
        y += 11;

        drawDividerRule(g, innerX, y, innerW, COL_DIVIDER, branchLocked ? COL_LOCKED_SLATE : branchAccent);
        int detailTop = y + 5;

        // 4. Bottom Fixed Action Dock (measured upward from bottom so ZERO overlap is ever possible)
        int bottom = iy + ih;
        int backBtnH = 15;
        int backBtnY = bottom - 6 - backBtnH;
        this.backButtonRect = new Rect(innerX, backBtnY, innerW, backBtnH);

        // Footer note: "Reset Path: Reincarnation Seal (Craftable)"
        String footerNote = "Reset Path: Reincarnation Seal (Craftable)";
        float footerScale = 0.72f;
        List<FormattedCharSequence> wrappedFooter = null;
        int footerH;
        if (font.width(footerNote) * footerScale <= innerW) {
            footerH = 9;
        } else {
            footerScale = 0.76f;
            wrappedFooter = font.split(Component.literal(footerNote), Math.max(40, Math.round(innerW / footerScale)));
            footerH = Math.min(2, wrappedFooter.size()) * 8 + 1;
        }
        int footerY = backBtnY - 3 - footerH;

        int actionBtnH = 18;
        int actionBtnY = footerY - 5 - actionBtnH;
        this.actionButtonRect = new Rect(innerX, actionBtnY, innerW, actionBtnH);

        g.fill(innerX, actionBtnY - 4, innerX + innerW, actionBtnY - 3, 0x7025324A);
        int detailBottom = actionBtnY - 7;

        // 5. Middle Scissored Node Detail Region
        if (nodeDef != null && detailBottom > detailTop + 12) {
            renderNodeDetailSection(g, branch, nodeDef, innerX, detailTop, innerW, detailBottom - detailTop, branchLocked, branchAccent);
        }

        // 6. Render Primary Action Button
        renderPrimaryActionButton(g, branch, nodeDef, mouseX, mouseY, branchAccent);

        // 7. Render Footer Note
        if (wrappedFooter == null) {
            int nw = Math.round(font.width(footerNote) * footerScale);
            drawScaledText(g, footerNote, innerX + (innerW - nw) / 2, footerY, footerScale, COL_TEXT_MUTED);
        } else {
            int maxLines = Math.min(2, wrappedFooter.size());
            var pose = g.pose();
            pose.pushPose();
            pose.translate(innerX, footerY, 0.0);
            pose.scale(footerScale, footerScale, 1.0f);
            for (int i = 0; i < maxLines; i++) {
                FormattedCharSequence line = wrappedFooter.get(i);
                int lw = font.width(line);
                int centeredX = Math.max(0, (Math.round(innerW / footerScale) - lw) / 2);
                g.drawString(font, line, centeredX, i * 10, COL_TEXT_MUTED, false);
            }
            pose.popPose();
        }

        // 8. Render "← Back to Codex" Button
        boolean hoverBack = backButtonRect.contains(mouseX, mouseY);
        g.fill(backButtonRect.x(), backButtonRect.y(), backButtonRect.right(), backButtonRect.bottom(),
                hoverBack ? 0xE01A263D : 0xB80B101C);
        drawBorder(g, backButtonRect.x(), backButtonRect.y(), backButtonRect.w(), backButtonRect.h(),
                hoverBack ? COL_CYAN : COL_BORDER_SLATE);
        String backLabel = "\u2190 Back to Codex";
        int bw = font.width(backLabel);
        if (bw > backButtonRect.w() - 8) {
            float bs = 0.82f;
            int sbw = Math.round(bw * bs);
            drawScaledText(g, backLabel, backButtonRect.x() + (backButtonRect.w() - sbw) / 2,
                    backButtonRect.y() + 4, bs, hoverBack ? COL_CYAN_SOFT : COL_TEXT_SECONDARY);
        } else {
            g.drawString(font, backLabel, backButtonRect.x() + (backButtonRect.w() - bw) / 2,
                    backButtonRect.y() + 3, hoverBack ? COL_CYAN_SOFT : COL_TEXT_SECONDARY, false);
        }
    }

    private void renderNodeDetailSection(
            GuiGraphics g,
            AnimeBranchId branch,
            SkillTreeCatalog.SkillNodeDef nodeDef,
            int x,
            int y,
            int w,
            int h,
            boolean branchLocked,
            int branchAccent
    ) {
        int contentW = w - 4;
        boolean nodeUnlocked = ClientSkillTreeState.isNodeUnlocked(branch.id(), nodeDef.index());
        String tierTag = TIER_LABELS[Math.max(0, Math.min(TIER_LABELS.length - 1, nodeDef.index()))];
        String costBadge = nodeUnlocked ? "OWNED" : (nodeDef.costSp() + " SP");
        int costW = font.width(costBadge) + 8;

        List<FormattedCharSequence> statLines = font.split(Component.literal(nodeDef.statSummary()), Math.max(40, contentW - 8));
        List<FormattedCharSequence> detailLines = font.split(Component.literal(nodeDef.detail()), Math.max(40, contentW));

        String milestonePill = milestoneMetricPill(nodeDef.index());
        String capstoneModeBadge = nodeDef.isCapstone()
                ? (branch.castMode() == AnimeBranchId.CastMode.TOGGLE_DRAIN
                        ? "AoE / DoT \u00B7 Soft-Floor Mana Scaling"
                        : "ID BURST \u00B7 Mana Scales DMG/Pierce/Debuff")
                : null;
        float pillScale = 0.74f;
        List<FormattedCharSequence> capstoneBadgeLines = (capstoneModeBadge != null)
                ? font.split(Component.literal(capstoneModeBadge), Math.max(40, Math.round((contentW - 8) / pillScale)))
                : null;
        int milestonePillH = (milestonePill != null) ? 11 : 0;
        int capstoneBadgeH = (capstoneBadgeLines != null) ? Math.max(12, capstoneBadgeLines.size() * 8 + 4) : 0;

        // Measure total content height for clean scroll clamping
        int totalH = 0;
        totalH += 9;  // tier label
        totalH += 13; // node title + cost badge
        totalH += statLines.size() * 10 + 7; // stat summary accent block
        if (milestonePillH > 0) {
            totalH += milestonePillH + 4;
        }
        if (capstoneBadgeH > 0) {
            totalH += capstoneBadgeH + 4;
        }
        totalH += detailLines.size() * 10 + 4; // wrapped detail body
        if (nodeDef.isCapstone()) {
            totalH += 27; // capstone key hint & mana/cd callout
        }

        this.inspectorMaxScroll = Math.max(0, totalH - h);
        if (this.inspectorScroll > this.inspectorMaxScroll) {
            this.inspectorScroll = this.inspectorMaxScroll;
        }

        g.enableScissor(x - 1, y, x + w + 1, y + h);
        try {
            int cy = y - inspectorScroll;

            // Tier badge
            int tierCol = nodeDef.isCapstone() ? COL_GOLD : (branchLocked ? COL_TEXT_MUTED : (nodeDef.isMilestone() ? COL_GOLD_SOFT : COL_CYAN));
            drawScaledText(g, tierTag, x, cy, 0.74f, tierCol);
            cy += 9;

            // Node Title + right-aligned SP Cost Badge
            int badgeX = x + contentW - costW;
            int badgeBg = nodeUnlocked ? 0x354ED9A6 : (nodeDef.isCapstone() ? 0x38D4AF37 : 0x35253552);
            int badgeBorder = nodeUnlocked ? COL_UNLOCKED_EMERALD : (nodeDef.isCapstone() ? COL_GOLD : COL_BORDER_SLATE);
            int badgeText = nodeUnlocked ? COL_UNLOCKED_EMERALD : (nodeDef.isCapstone() ? COL_GOLD_SOFT : COL_TEXT_PRIMARY);
            g.fill(badgeX, cy - 1, badgeX + costW, cy + 10, badgeBg);
            drawBorder(g, badgeX, cy - 1, costW, 11, badgeBorder);
            g.drawString(font, costBadge, badgeX + 4, cy + 1, badgeText, false);

            String titleClipped = clip(nodeDef.title(), Math.max(24, contentW - costW - 5));
            g.drawString(font, titleClipped, x, cy, nodeDef.isCapstone() ? COL_GOLD_SOFT : COL_TEXT_PRIMARY, false);
            cy += 13;

            // Stat summary highlight block
            int statBlockH = Math.max(12, statLines.size() * 10 + 4);
            g.fill(x, cy, x + contentW, cy + statBlockH, COL_SURFACE_RAISED);
            g.fill(x, cy, x + 2, cy + statBlockH, branchLocked ? COL_LOCKED_SLATE : branchAccent);
            for (int i = 0; i < statLines.size(); i++) {
                g.drawString(font, statLines.get(i), x + 6, cy + 2 + i * 10,
                        branchLocked ? COL_TEXT_SECONDARY : COL_CYAN_SOFT, false);
            }
            cy += statBlockH + 4;

            // Compact Milestone DMG/Pierce metric pill (M5 / M10 / M15)
            if (milestonePill != null) {
                int pillTextW = Math.round(font.width(milestonePill) * pillScale);
                int pillW = Math.min(contentW, pillTextW + 8);
                int pillBg = branchLocked ? 0x301B2231 : 0x34D4AF37;
                int pillBorder = branchLocked ? COL_LOCKED_SLATE : COL_GOLD;
                int pillTextCol = branchLocked ? COL_TEXT_MUTED : COL_GOLD_SOFT;
                g.fill(x, cy, x + pillW, cy + milestonePillH, pillBg);
                drawBorder(g, x, cy, pillW, milestonePillH, pillBorder);
                drawScaledText(g, clip(milestonePill, Math.round((pillW - 8) / pillScale)),
                        x + 4, cy + 3, pillScale, pillTextCol);
                cy += milestonePillH + 4;
            }

            // Capstone cast-mode & Mana scaling badge (synced to branch.castMode())
            if (capstoneBadgeLines != null) {
                boolean isToggle = branch.castMode() == AnimeBranchId.CastMode.TOGGLE_DRAIN;
                int bW = contentW;
                if (capstoneBadgeLines.size() == 1) {
                    int singleLineW = Math.round(font.width(capstoneBadgeLines.get(0)) * pillScale);
                    bW = Math.min(contentW, singleLineW + 8);
                }
                int bBg = branchLocked ? 0x301B2231 : (isToggle ? 0x305CC8E8 : 0x36D4AF37);
                int bBorder = branchLocked ? COL_LOCKED_SLATE : (isToggle ? COL_CYAN : COL_GOLD);
                int bTextCol = branchLocked ? COL_TEXT_MUTED : (isToggle ? COL_CYAN_SOFT : COL_GOLD_SOFT);
                g.fill(x, cy, x + bW, cy + capstoneBadgeH, bBg);
                drawBorder(g, x, cy, bW, capstoneBadgeH, bBorder);
                var pose = g.pose();
                pose.pushPose();
                pose.translate(x + 4, cy + 3, 0.0);
                pose.scale(pillScale, pillScale, 1.0f);
                for (int i = 0; i < capstoneBadgeLines.size(); i++) {
                    g.drawString(font, capstoneBadgeLines.get(i), 0, i * 11, bTextCol, false);
                }
                pose.popPose();
                cy += capstoneBadgeH + 4;
            }

            // Word-wrapped detail text
            for (FormattedCharSequence line : detailLines) {
                g.drawString(font, line, x, cy, COL_TEXT_SECONDARY, false);
                cy += 10;
            }

            // Capstone Signature key hint & resource card
            if (nodeDef.isCapstone()) {
                cy += 3;
                int boxH = 23;
                g.fill(x, cy, x + contentW, cy + boxH, 0xCC12192A);
                drawBorder(g, x, cy, contentW, boxH, 0x99D4AF37);
                String keyHint = clip("Cast: V · Wheel: R", contentW - 8);
                g.drawString(font, keyHint, x + 4, cy + 3, COL_GOLD_SOFT, false);

                double cdSec = branch.cooldownTicks() / 20.0;
                String resLine = String.format(Locale.ROOT, "%.0f Mana · %.1fs CD", branch.manaCost(), cdSec);
                drawScaledText(g, clip(resLine, Math.round((contentW - 8) / 0.80f)), x + 4, cy + 13, 0.80f, COL_CYAN);
            }
        } finally {
            g.disableScissor();
        }

        // Subtle vertical scroll indicator when detail overflows on small screens
        if (inspectorMaxScroll > 0) {
            int trackX = x + w - 2;
            int trackH = Math.max(8, h - 2);
            int thumbH = Math.max(12, (int) ((float) h / (h + inspectorMaxScroll) * trackH));
            int thumbY = y + 1 + (int) ((float) inspectorScroll / inspectorMaxScroll * (trackH - thumbH));
            g.fill(trackX, y + 1, trackX + 2, y + h - 1, 0x28FFFFFF);
            g.fill(trackX, thumbY, trackX + 2, thumbY + thumbH, 0xA85CC8E8);
        }
    }

    private void renderPrimaryActionButton(
            GuiGraphics g,
            AnimeBranchId branch,
            SkillTreeCatalog.SkillNodeDef nodeDef,
            int mouseX,
            int mouseY,
            int branchAccent
    ) {
        if (nodeDef == null) {
            return;
        }
        String label;
        boolean enabled = false;
        int bgCol;
        int borderCol;
        int textCol;

        boolean unlocked = ClientSkillTreeState.isNodeUnlocked(branch.id(), nodeDef.index());
        boolean branchLocked = ClientSkillTreeState.isBranchLocked(branch.id());
        boolean canUnlock = ClientSkillTreeState.canUnlockNode(branch.id(), nodeDef.index());
        int unlockedCount = ClientSkillTreeState.getUnlockedNodeCount();
        int availableSp = ClientSkillTreeState.getAvailablePoints();

        if (unlocked) {
            label = "Unlocked";
            bgCol = 0x35224B3E;
            borderCol = 0xAA4ED9A6;
            textCol = COL_UNLOCKED_EMERALD;
        } else if (branchLocked) {
            label = "Locked by Path";
            bgCol = 0x50161C29;
            borderCol = COL_LOCKED_SLATE;
            textCol = COL_TEXT_MUTED;
        } else if (canUnlock) {
            enabled = true;
            label = "Unlock Node";
            boolean hover = actionButtonRect.contains(mouseX, mouseY);
            bgCol = hover ? blendColor(branchAccent & 0x00FFFFFF, 0xD4AF37, 0.35f, 0xDC) : 0xD81D2B45;
            borderCol = hover ? COL_GOLD_SOFT : COL_GOLD;
            textCol = 0xFFFFFFFF;
        } else if (nodeDef.index() > unlockedCount) {
            if (availableSp < nodeDef.costSp()) {
                label = "Need " + nodeDef.costSp() + " SP";
            } else {
                label = "Unlock Tier " + (unlockedCount + 1) + " First";
            }
            bgCol = 0x50171E2E;
            borderCol = COL_BORDER_SLATE;
            textCol = COL_TEXT_MUTED;
        } else {
            label = "Need " + nodeDef.costSp() + " SP";
            bgCol = 0x50231B24;
            borderCol = 0xFF6B4854;
            textCol = 0xFFD99AA6;
        }

        g.fill(actionButtonRect.x(), actionButtonRect.y(), actionButtonRect.right(), actionButtonRect.bottom(), bgCol);
        drawBorder(g, actionButtonRect.x(), actionButtonRect.y(), actionButtonRect.w(), actionButtonRect.h(), borderCol);
        if (enabled) {
            g.fill(actionButtonRect.x() + 1, actionButtonRect.y() + 1,
                    actionButtonRect.right() - 1, actionButtonRect.y() + 2, 0x50FFF5D6);
        }

        String clipped = clip(label, actionButtonRect.w() - 8);
        int tw = font.width(clipped);
        g.drawString(font, clipped, actionButtonRect.x() + (actionButtonRect.w() - tw) / 2,
                actionButtonRect.y() + (actionButtonRect.h() - font.lineHeight) / 2 + 1, textCol, false);
    }

    // =========================================================================
    // INPUT HANDLING (PAN, ZOOM, SELECT, UNLOCK, KEYBOARD NAV)
    // =========================================================================

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            if (resetViewRect.contains(mouseX, mouseY)) {
                resetCameraToOverview();
                playClickSound(1.2f);
                return true;
            }
            if (backButtonRect.contains(mouseX, mouseY)) {
                returnToCodex();
                return true;
            }
            if (actionButtonRect.contains(mouseX, mouseY)) {
                tryTriggerUnlockSelected();
                return true;
            }
            if (bounds != null && bounds.containsCanvas(mouseX, mouseY)) {
                draggingCanvas = true;
                dragMoved = false;
                dragStartX = mouseX;
                dragStartY = mouseY;
                dragLastX = mouseX;
                dragLastY = mouseY;
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button == 0 && draggingCanvas) {
            double totalMoved = Math.hypot(mouseX - dragStartX, mouseY - dragStartY);
            if (totalMoved > 3.0) {
                dragMoved = true;
            }
            double dx = mouseX - dragLastX;
            double dy = mouseY - dragLastY;
            dragLastX = mouseX;
            dragLastY = mouseY;
            if (dragMoved) {
                panWorldX = SkillTreeUiLayout.clampPan(panWorldX + dx / Math.max(0.1, zoom));
                panWorldY = SkillTreeUiLayout.clampPan(panWorldY + dy / Math.max(0.1, zoom));
            }
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && draggingCanvas) {
            boolean wasClick = !dragMoved;
            draggingCanvas = false;
            dragMoved = false;
            if (wasClick && bounds != null && bounds.containsCanvas(mouseX, mouseY)) {
                NodePos hit = SkillTreeUiLayout.hitTestNode(
                        mouseX, mouseY, layoutNodes, bounds, panWorldX, panWorldY, zoom);
                if (hit != null) {
                    selectedBranchIndex = hit.branchIndex();
                    selectedNodeIndex = hit.nodeIndex();
                    inspectorScroll = 0;
                    playClickSound(1.15f);
                    return true;
                }
            }
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (bounds == null) {
            return super.mouseScrolled(mouseX, mouseY, delta);
        }
        if (bounds.containsInspector(mouseX, mouseY)) {
            int step = delta > 0 ? -14 : 14;
            inspectorScroll = Math.max(0, Math.min(inspectorMaxScroll, inspectorScroll + step));
            return true;
        }
        if (bounds.containsCanvas(mouseX, mouseY)) {
            // Cursor-anchored smooth zoom so the constellation stays pinned beneath the pointer
            Point2D beforeWorld = SkillTreeUiLayout.screenToWorld(mouseX, mouseY, bounds, panWorldX, panWorldY, zoom);
            double factor = delta > 0 ? 1.14 : (1.0 / 1.14);
            double nextZoom = SkillTreeUiLayout.clampZoom(zoom * factor);
            if (Math.abs(nextZoom - zoom) > 1.0e-5) {
                zoom = nextZoom;
                Point2D afterWorld = SkillTreeUiLayout.screenToWorld(mouseX, mouseY, bounds, panWorldX, panWorldY, zoom);
                panWorldX = SkillTreeUiLayout.clampPan(panWorldX + (afterWorld.x() - beforeWorld.x()));
                panWorldY = SkillTreeUiLayout.clampPan(panWorldY + (afterWorld.y() - beforeWorld.y()));
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_A) {
            selectedBranchIndex = (selectedBranchIndex + SkillTreeUiLayout.BRANCH_COUNT - 1) % SkillTreeUiLayout.BRANCH_COUNT;
            inspectorScroll = 0;
            playClickSound(1.05f);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_RIGHT || keyCode == GLFW.GLFW_KEY_D) {
            selectedBranchIndex = (selectedBranchIndex + 1) % SkillTreeUiLayout.BRANCH_COUNT;
            inspectorScroll = 0;
            playClickSound(1.05f);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_UP || keyCode == GLFW.GLFW_KEY_W) {
            selectedNodeIndex = Math.min(SkillTreeUiLayout.NODES_PER_BRANCH - 1, selectedNodeIndex + 1);
            inspectorScroll = 0;
            playClickSound(1.12f);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_DOWN || keyCode == GLFW.GLFW_KEY_S) {
            selectedNodeIndex = Math.max(0, selectedNodeIndex - 1);
            inspectorScroll = 0;
            playClickSound(0.96f);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER || keyCode == GLFW.GLFW_KEY_SPACE) {
            tryTriggerUnlockSelected();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_R) {
            resetCameraToOverview();
            playClickSound(1.2f);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void tryTriggerUnlockSelected() {
        AnimeBranchId[] branches = AnimeBranchId.values();
        if (selectedBranchIndex < 0 || selectedBranchIndex >= branches.length) {
            return;
        }
        AnimeBranchId branch = branches[selectedBranchIndex];
        if (!ClientSkillTreeState.canUnlockNode(branch.id(), selectedNodeIndex)) {
            return;
        }
        ModNetwork.CHANNEL.sendToServer(new C2SSkillTreeActionPacket(
                C2SSkillTreeActionPacket.ACTION_UNLOCK_NODE,
                branch.id(),
                selectedNodeIndex
        ));
        Minecraft.getInstance().getSoundManager().play(
                SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, 1.25f, 0.70f));
    }

    private void playClickSound(float pitch) {
        Minecraft.getInstance().getSoundManager().play(
                SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), pitch, 0.45f));
    }

    // =========================================================================
    // BATCHED VECTOR PRIMITIVES (POSITION_COLOR TRIANGLES)
    // =========================================================================

    private static void emitTriangle(
            BufferBuilder buf, Matrix4f mat,
            float x0, float y0, float x1, float y1, float x2, float y2,
            int argb
    ) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        buf.vertex(mat, x0, y0, 0.0f).color(r, g, b, a).endVertex();
        buf.vertex(mat, x1, y1, 0.0f).color(r, g, b, a).endVertex();
        buf.vertex(mat, x2, y2, 0.0f).color(r, g, b, a).endVertex();
    }

    private static void emitQuad(
            BufferBuilder buf, Matrix4f mat,
            float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3,
            int argb
    ) {
        emitTriangle(buf, mat, x0, y0, x1, y1, x2, y2, argb);
        emitTriangle(buf, mat, x0, y0, x2, y2, x3, y3, argb);
    }

    private static void emitRect(BufferBuilder buf, Matrix4f mat, float x, float y, float w, float h, int argb) {
        emitQuad(buf, mat, x, y, x + w, y, x + w, y + h, x, y + h, argb);
    }

    private static void emitSegment(
            BufferBuilder buf, Matrix4f mat,
            float x0, float y0, float x1, float y1,
            float halfWidth, int argb
    ) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float len = (float) Math.hypot(dx, dy);
        if (len < 1.0e-4f) {
            return;
        }
        float nx = (-dy / len) * halfWidth;
        float ny = (dx / len) * halfWidth;
        emitQuad(buf, mat,
                x0 + nx, y0 + ny,
                x1 + nx, y1 + ny,
                x1 - nx, y1 - ny,
                x0 - nx, y0 - ny,
                argb);
    }

    private static void emitGradientSegment(
            BufferBuilder buf, Matrix4f mat,
            float x0, float y0, int argb0,
            float x1, float y1, int argb1,
            float halfWidth
    ) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float len = (float) Math.hypot(dx, dy);
        if (len < 1.0e-4f) {
            return;
        }
        float nx = (-dy / len) * halfWidth;
        float ny = (dx / len) * halfWidth;

        int a0 = (argb0 >>> 24) & 0xFF, r0 = (argb0 >>> 16) & 0xFF, g0 = (argb0 >>> 8) & 0xFF, b0 = argb0 & 0xFF;
        int a1 = (argb1 >>> 24) & 0xFF, r1 = (argb1 >>> 16) & 0xFF, g1 = (argb1 >>> 8) & 0xFF, b1 = argb1 & 0xFF;

        // Triangle 1
        buf.vertex(mat, x0 + nx, y0 + ny, 0.0f).color(r0, g0, b0, a0).endVertex();
        buf.vertex(mat, x1 + nx, y1 + ny, 0.0f).color(r1, g1, b1, a1).endVertex();
        buf.vertex(mat, x1 - nx, y1 - ny, 0.0f).color(r1, g1, b1, a1).endVertex();
        // Triangle 2
        buf.vertex(mat, x0 + nx, y0 + ny, 0.0f).color(r0, g0, b0, a0).endVertex();
        buf.vertex(mat, x1 - nx, y1 - ny, 0.0f).color(r1, g1, b1, a1).endVertex();
        buf.vertex(mat, x0 - nx, y0 - ny, 0.0f).color(r0, g0, b0, a0).endVertex();
    }

    private static void emitRegularPolyFill(
            BufferBuilder buf, Matrix4f mat,
            float cx, float cy, float radius, int sides, float angleOffset, int argb
    ) {
        double step = (Math.PI * 2.0) / sides;
        for (int i = 0; i < sides; i++) {
            double a0 = angleOffset + i * step;
            double a1 = angleOffset + (i + 1) * step;
            emitTriangle(buf, mat,
                    cx, cy,
                    cx + (float) Math.cos(a0) * radius, cy + (float) Math.sin(a0) * radius,
                    cx + (float) Math.cos(a1) * radius, cy + (float) Math.sin(a1) * radius,
                    argb);
        }
    }

    private static void emitRegularPolyRing(
            BufferBuilder buf, Matrix4f mat,
            float cx, float cy, float innerR, float outerR, int sides, float angleOffset, int argb
    ) {
        float clampedInner = Math.max(0.0f, innerR);
        double step = (Math.PI * 2.0) / sides;
        for (int i = 0; i < sides; i++) {
            double a0 = angleOffset + i * step;
            double a1 = angleOffset + (i + 1) * step;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            emitQuad(buf, mat,
                    cx + c0 * outerR, cy + s0 * outerR,
                    cx + c1 * outerR, cy + s1 * outerR,
                    cx + c1 * clampedInner, cy + s1 * clampedInner,
                    cx + c0 * clampedInner, cy + s0 * clampedInner,
                    argb);
        }
    }

    private static void emitStarSealFill(
            BufferBuilder buf, Matrix4f mat,
            float cx, float cy, float outerR, float innerR, int points, float angleOffset, int argb
    ) {
        int verts = points * 2;
        double step = (Math.PI * 2.0) / verts;
        for (int i = 0; i < verts; i++) {
            double a0 = angleOffset + i * step;
            double a1 = angleOffset + (i + 1) * step;
            float r0 = (i % 2 == 0) ? outerR : innerR;
            float r1 = ((i + 1) % 2 == 0) ? outerR : innerR;
            emitTriangle(buf, mat,
                    cx, cy,
                    cx + (float) Math.cos(a0) * r0, cy + (float) Math.sin(a0) * r0,
                    cx + (float) Math.cos(a1) * r1, cy + (float) Math.sin(a1) * r1,
                    argb);
        }
    }

    private static void emitPadlockVector(
            BufferBuilder buf, Matrix4f mat,
            float cx, float cy, float scale, int bodyCol, int shackleCol
    ) {
        // Minimalist U-shackle arch above lock body
        float archR = 1.9f * scale;
        float archCy = cy - 1.1f * scale;
        float shackleHalfW = 0.52f * scale;
        int archSegs = 6;
        for (int i = 0; i < archSegs; i++) {
            double a0 = Math.PI + (Math.PI * i) / archSegs;
            double a1 = Math.PI + (Math.PI * (i + 1)) / archSegs;
            emitSegment(buf, mat,
                    cx + (float) Math.cos(a0) * archR, archCy + (float) Math.sin(a0) * archR,
                    cx + (float) Math.cos(a1) * archR, archCy + (float) Math.sin(a1) * archR,
                    shackleHalfW, shackleCol);
        }
        // Short vertical shackle legs
        emitSegment(buf, mat, cx - archR, archCy, cx - archR, cy - 0.1f * scale, shackleHalfW, shackleCol);
        emitSegment(buf, mat, cx + archR, archCy, cx + archR, cy - 0.1f * scale, shackleHalfW, shackleCol);

        // Crisp rectangular lock body
        float bw = 5.6f * scale;
        float bh = 4.2f * scale;
        emitRect(buf, mat, cx - bw * 0.5f, cy - 0.2f * scale, bw, bh, bodyCol);

        // Tiny dark keyhole dot centered inside body
        float kh = 1.15f * scale;
        emitRect(buf, mat, cx - kh * 0.5f, cy + 1.25f * scale, kh, kh * 1.25f, 0xF007090F);
    }

    // =========================================================================
    // UI CHROME & COLOR HELPERS
    // =========================================================================

    private void drawScaledText(GuiGraphics g, String text, int x, int y, float scale, int color) {
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x, y, 0.0);
        pose.scale(scale, scale, 1.0f);
        g.drawString(font, text, 0, 0, color, false);
        pose.popPose();
    }

    private String clip(String text, int maxWidth) {
        if (text == null) {
            return "";
        }
        if (maxWidth <= 8) {
            return "";
        }
        if (font.width(text) <= maxWidth) {
            return text;
        }
        return font.plainSubstrByWidth(text, Math.max(8, maxWidth - 8)) + "..";
    }

    private static String milestoneMetricPill(int nodeIndex) {
        return switch (nodeIndex) {
            case SkillTreeCatalog.MILESTONE_1_INDEX -> "M1: +0.18x AD \u00B7 25% Pierce";
            case SkillTreeCatalog.MILESTONE_2_INDEX -> "M2: +0.28x AD \u00B7 32% Pierce";
            case SkillTreeCatalog.MILESTONE_3_INDEX -> "M3: +0.40x AD \u00B7 40% Pierce";
            default -> null;
        };
    }

    private static void drawDiamondNotch(GuiGraphics g, int cx, int cy, int radius, int fillCol, int borderCol) {
        for (int dy = -radius; dy <= radius; dy++) {
            int span = radius - Math.abs(dy);
            g.fill(cx - span, cy + dy, cx + span + 1, cy + dy + 1, borderCol);
        }
        if (radius >= 2) {
            int innerR = radius - 1;
            for (int dy = -innerR; dy <= innerR; dy++) {
                int span = innerR - Math.abs(dy);
                g.fill(cx - span, cy + dy, cx + span + 1, cy + dy + 1, fillCol);
            }
        }
    }

    private static void drawBorder(GuiGraphics g, int x, int y, int w, int h, int color) {
        if (w <= 0 || h <= 0) {
            return;
        }
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }

    private static void drawDividerRule(GuiGraphics g, int x, int y, int w, int baseColor, int accentColor) {
        g.fill(x, y, x + w, y + 1, baseColor);
        int accentW = Math.max(12, Math.min(44, w / 4));
        g.fill(x, y, x + accentW, y + 1, accentColor);
    }

    private static void drawCornerBevels(GuiGraphics g, int x, int y, int w, int h, int arm, int gold, int cyan) {
        // Top-left (Gold)
        g.fill(x - 1, y - 1, x + arm, y, gold);
        g.fill(x - 1, y - 1, x, y + arm, gold);
        // Top-right (Cyan)
        g.fill(x + w - arm, y - 1, x + w + 1, y, cyan);
        g.fill(x + w, y - 1, x + w + 1, y + arm, cyan);
        // Bottom-left (Cyan)
        g.fill(x - 1, y + h, x + arm, y + h + 1, cyan);
        g.fill(x - 1, y + h - arm, x, y + h + 1, cyan);
        // Bottom-right (Gold)
        g.fill(x + w - arm, y + h, x + w + 1, y + h + 1, gold);
        g.fill(x + w, y + h - arm, x + w + 1, y + h + 1, gold);
    }

    private static int withAlpha(int rgb, int alpha) {
        return ((clampByte(alpha) & 0xFF) << 24) | (rgb & 0x00FFFFFF);
    }

    private static int blendColor(int rgbA, int rgbB, float t, int alpha) {
        float clamped = Math.max(0.0f, Math.min(1.0f, t));
        int rA = (rgbA >>> 16) & 0xFF, gA = (rgbA >>> 8) & 0xFF, bA = rgbA & 0xFF;
        int rB = (rgbB >>> 16) & 0xFF, gB = (rgbB >>> 8) & 0xFF, bB = rgbB & 0xFF;
        int r = Math.round(rA + (rB - rA) * clamped);
        int g = Math.round(gA + (gB - gA) * clamped);
        int b = Math.round(bA + (bB - bA) * clamped);
        return ((clampByte(alpha) & 0xFF) << 24) | (r << 16) | (g << 8) | b;
    }

    private static int clampByte(int v) {
        return Math.max(0, Math.min(255, v));
    }

    private static float positiveMod(float val, float mod) {
        if (mod <= 0.0f) {
            return 0.0f;
        }
        float r = val % mod;
        return r < 0.0f ? r + mod : r;
    }
}
