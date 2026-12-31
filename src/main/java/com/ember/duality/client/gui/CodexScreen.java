package com.ember.duality.client.gui;

import com.ember.duality.codex.CodexCategory;
import com.ember.duality.codex.CodexDiscoveryState;
import com.ember.duality.codex.CodexKnowledgeHelper;
import com.ember.duality.codex.CodexRegistry;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Living Codex & Chronicle GUI — v2.0 Gothic/Celestial interface displaying
 * Bestiary, Bosses, Weapons, Relics, Artifacts, Locations, Reactions, Mastery,
 * and Chronicle Timeline, with safe rotating 3D previews for Bosses and Weapons.
 */
public class CodexScreen extends Screen {

    // v2.0 Gothic/Celestial Palette (muted obsidian, antique gold, calm celestial cyan)
    private static final int COL_BG_OUTER       = 0xEB0A0C14;
    private static final int COL_BG_PANEL       = 0x7A07090F;
    private static final int COL_BG_PEDESTAL    = 0xA805070D;
    private static final int COL_BORDER_SLATE   = 0xFF3A4A66;
    private static final int COL_BORDER_INNER   = 0x60202C42;
    private static final int COL_GOLD           = 0xFFD4AF37;
    private static final int COL_GOLD_SOFT      = 0xFFF2E2B8;
    private static final int COL_CYAN           = 0xFF5CC8E8;
    private static final int COL_CYAN_GLOW      = 0x385CC8E8;
    private static final int COL_DIVIDER        = 0xFF28354D;
    private static final int COL_TAB_ACTIVE     = 0xFF21314A;
    private static final int COL_TAB_IDLE       = 0x90101723;
    private static final int COL_ROW_SELECTED   = 0x902E4A72;
    private static final int COL_ROW_EVEN       = 0x1CFFFFFF;
    private static final int COL_ROW_ODD        = 0x0CFFFFFF;
    private static final int COL_TEXT_PRIMARY   = 0xFFEAEFF7;
    private static final int COL_TEXT_SECONDARY = 0xFFB8C2D4;
    private static final int COL_TEXT_MUTED     = 0xFF7B879B;

    private static final ResourceLocation[] CATEGORIES = {
            CodexCategory.BESTIARY,
            CodexCategory.BOSSES,
            CodexCategory.WEAPONS,
            CodexCategory.RELICS,
            CodexCategory.ARTIFACTS,
            CodexCategory.LOCATIONS,
            CodexCategory.REACTIONS,
            CodexCategory.MASTERY,
            CodexCategory.CHRONICLE
    };

    private int activeCategoryIndex = 0;
    private EditBox searchBox;
    private Button skillTreeButton;
    private final List<CodexRegistry.Definition> filteredEntries = new ArrayList<>();
    private int selectedEntryIndex = -1;

    private int scrollOffsetLeft = 0;
    private int scrollOffsetRight = 0;

    // Safe caches for 3D preview box so entities/items are never recreated per-frame or crash the screen
    private final Map<String, LivingEntity> previewEntityCache = new HashMap<>();
    private final Map<String, ItemStack> previewItemCache = new HashMap<>();
    private final Set<String> failedPreviewIds = new HashSet<>();

    public CodexScreen() {
        super(Component.literal("Living Codex"));
    }

    @Override
    protected void init() {
        super.init();
        int guiWidth = Math.min(width - 40, 420);
        int guiHeight = Math.min(height - 40, 260);
        int left = (width - guiWidth) / 2;
        int top = (height - guiHeight) / 2;

        String prevQuery = this.searchBox != null ? this.searchBox.getValue() : "";
        this.searchBox = new EditBox(this.font, left + 14, top + 37, 120, 14, Component.literal("Search..."));
        this.searchBox.setHint(Component.literal("Search codex..."));
        this.searchBox.setMaxLength(48);
        this.searchBox.setValue(prevQuery);
        this.searchBox.setResponder(s -> {
            this.scrollOffsetLeft = 0;
            updateFilteredEntries();
        });
        this.addRenderableWidget(this.searchBox);

        // Sleek obsidian & antique-gold "Skill Tree" header button (sits cleanly left of version tag)
        int verWidth = this.font.width("v4.4");
        int stBtnW = Math.max(66, this.font.width("Skill Tree") + 16);
        int stBtnH = 13;
        int stBtnX = left + guiWidth - verWidth - 24 - stBtnW - 8;
        int stBtnY = top + 5;
        this.skillTreeButton = new SkillTreeHeaderButton(stBtnX, stBtnY, stBtnW, stBtnH,
                btn -> Minecraft.getInstance().setScreen(
                        new com.ember.duality.skilltree.client.ui.AnimeSkillTreeScreen(this)));
        this.addRenderableWidget(this.skillTreeButton);

        updateFilteredEntries();
    }

    @Override
    public void removed() {
        super.removed();
        previewEntityCache.clear();
        previewItemCache.clear();
        failedPreviewIds.clear();
    }

    private void updateFilteredEntries() {
        filteredEntries.clear();
        ResourceLocation currentCat = CATEGORIES[activeCategoryIndex];
        String filter = searchBox != null ? searchBox.getValue().toLowerCase().trim() : "";

        for (CodexRegistry.Definition def : CodexRegistry.getAll()) {
            if (def.getCategory().equals(currentCat)) {
                String title = def.getTitleKey() != null ? def.getTitleKey().toLowerCase() : "";
                String display = formatDisplayName(def.getEntryId()).toLowerCase();
                if (filter.isEmpty()
                        || def.getEntryId().toLowerCase().contains(filter)
                        || title.contains(filter)
                        || display.contains(filter)) {
                    filteredEntries.add(def);
                }
            }
        }

        if (selectedEntryIndex >= filteredEntries.size()) {
            selectedEntryIndex = filteredEntries.isEmpty() ? -1 : 0;
        } else if (selectedEntryIndex == -1 && !filteredEntries.isEmpty()) {
            selectedEntryIndex = 0;
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g);

        int guiWidth = Math.min(width - 40, 420);
        int guiHeight = Math.min(height - 40, 260);
        int left = (width - guiWidth) / 2;
        int top = (height - guiHeight) / 2;

        RenderSystem.enableBlend();

        // Outer Gothic/Celestial panel frame
        g.fill(left - 2, top - 2, left + guiWidth + 2, top + guiHeight + 2, 0x55000000);
        g.fill(left, top, left + guiWidth, top + guiHeight, COL_BG_OUTER);
        drawBorder(g, left, top, guiWidth, guiHeight, COL_BORDER_SLATE);
        drawBorder(g, left + 2, top + 2, guiWidth - 4, guiHeight - 4, COL_BORDER_INNER);

        // Gothic/Celestial corner bevels (Gold TL/BR, Cyan TR/BL)
        drawCornerBevels(g, left, top, guiWidth, guiHeight, 9, COL_GOLD, COL_CYAN);

        // Header Title & subtle v4.0 edition tag (clipped cleanly left of Skill Tree button)
        String verTag = "v4.4";
        int titleRightLimit = this.skillTreeButton != null
                ? this.skillTreeButton.getX() - 8
                : (left + guiWidth - font.width(verTag) - 30);
        String headerTitle = clip("LIVING CODEX & CHRONICLE", Math.max(40, titleRightLimit - (left + 14)));
        g.drawString(font, headerTitle, left + 14, top + 8, COL_GOLD_SOFT, false);
        g.drawString(font, verTag, left + guiWidth - font.width(verTag) - 24, top + 8, 0xFF6FA8C8, false);
        g.drawString(font, "×", left + guiWidth - 16, top + 7, 0xFFBB7788, false);

        // Subtle crest divider rule under header
        drawDividerRule(g, left + 14, top + 19, guiWidth - 28, COL_DIVIDER, COL_GOLD);

        // Render Category Tabs
        int tabWidth = (guiWidth - 28) / CATEGORIES.length;
        for (int i = 0; i < CATEGORIES.length; i++) {
            int tx = left + 14 + i * tabWidth;
            int ty = top + 22;
            int tw = Math.max(12, tabWidth - 2);
            boolean selected = i == activeCategoryIndex;
            boolean hovered = mouseX >= tx && mouseX <= tx + tw && mouseY >= ty && mouseY <= ty + 13;

            int tabBg = selected ? COL_TAB_ACTIVE : (hovered ? 0xB0192538 : COL_TAB_IDLE);
            int textColor = selected ? 0xFFFFFFFF : (hovered ? 0xFFD0DAE8 : 0xFF96A3B8);

            g.fill(tx, ty, tx + tw, ty + 13, tabBg);
            if (selected) {
                // Soft celestial upper sheen + crisp antique-gold active glow bar
                g.fill(tx, ty, tx + tw, ty + 1, COL_CYAN_GLOW);
                g.fill(tx + 1, ty + 11, tx + tw - 1, ty + 13, COL_GOLD);
                g.fill(tx + tw / 4, ty + 10, tx + (tw * 3) / 4, ty + 11, 0x60D4AF37);
            } else {
                g.fill(tx, ty + 12, tx + tw, ty + 13, 0x4532445F);
            }

            String catName = CATEGORIES[i].getPath().toUpperCase();
            int availW = Math.max(10, tw - 3);
            int textW = font.width(catName);
            if (textW > availW) {
                float scale = (float) availW / (float) textW;
                var pose = g.pose();
                pose.pushPose();
                pose.translate(tx + tw * 0.5f, ty + 5.8f, 0.0f);
                pose.scale(scale, scale, 1.0f);
                g.drawString(font, catName, -textW / 2, -font.lineHeight / 2, textColor, false);
                pose.popPose();
            } else {
                g.drawString(font, catName, tx + (tw - textW) / 2, ty + 2, textColor, false);
            }
        }

        // Clean search box highlight frame
        if (searchBox != null) {
            boolean focused = searchBox.isFocused();
            int frameColor = focused ? COL_GOLD : 0xFF334766;
            drawBorder(g, left + 13, top + 36, 122, 16, frameColor);
            if (focused) {
                g.fill(left + 14, top + 35, left + 134, top + 36, 0x35D4AF37);
            }
        }

        // Render Left Panel (Entry List)
        int listLeft = left + 14;
        int listTop = top + 55;
        int listWidth = 120;
        int listHeight = guiHeight - 66;

        g.fill(listLeft, listTop, listLeft + listWidth, listTop + listHeight, COL_BG_PANEL);
        drawBorder(g, listLeft, listTop, listWidth, listHeight, 0x70344664);

        int maxLeftScroll = Math.max(0, filteredEntries.size() * 18 + 6 - listHeight);
        if (scrollOffsetLeft > maxLeftScroll) scrollOffsetLeft = maxLeftScroll;

        // Left Panel Entries (scissored cleanly inside panel bounds)
        g.enableScissor(listLeft + 1, listTop + 1, listLeft + listWidth - 1, listTop + listHeight - 1);
        try {
            if (filteredEntries.isEmpty()) {
                g.drawString(font, clip("No matches.", listWidth - 12), listLeft + 6, listTop + 8, COL_TEXT_MUTED, false);
            } else {
                for (int i = 0; i < filteredEntries.size(); i++) {
                    int ey = listTop + 4 + i * 18 - scrollOffsetLeft;
                    if (ey + 16 < listTop || ey > listTop + listHeight) continue;

                    CodexRegistry.Definition def = filteredEntries.get(i);
                    boolean isSelected = i == selectedEntryIndex;
                    boolean rowHover = mouseX >= listLeft + 2 && mouseX <= listLeft + listWidth - 2
                            && mouseY >= ey && mouseY <= ey + 16;
                    int itemBg = isSelected ? COL_ROW_SELECTED : (rowHover ? 0x353E5C8A : (i % 2 == 0 ? COL_ROW_EVEN : COL_ROW_ODD));

                    g.fill(listLeft + 2, ey, listLeft + listWidth - 2, ey + 16, itemBg);
                    if (isSelected) {
                        g.fill(listLeft + 2, ey + 1, listLeft + 4, ey + 15, COL_CYAN);
                    }
                    String entryName = def.getCategory().equals(CodexCategory.REACTIONS) && def.getTitleKey() != null
                            ? def.getTitleKey()
                            : formatDisplayName(def.getEntryId());
                    entryName = clip(entryName, listWidth - 14);
                    g.drawString(font, entryName, listLeft + 7, ey + 4, isSelected ? 0xFFFFFFFF : COL_TEXT_SECONDARY, false);
                }
            }
        } finally {
            g.disableScissor();
        }

        // Subtle left list scrollbar indicator if scrollable
        if (maxLeftScroll > 0) {
            int trackH = listHeight - 4;
            int thumbH = Math.max(12, (int) ((float) listHeight / (listHeight + maxLeftScroll) * trackH));
            int thumbY = listTop + 2 + (int) ((float) scrollOffsetLeft / maxLeftScroll * (trackH - thumbH));
            g.fill(listLeft + listWidth - 3, listTop + 2, listLeft + listWidth - 2, listTop + listHeight - 2, 0x30FFFFFF);
            g.fill(listLeft + listWidth - 3, thumbY, listLeft + listWidth - 2, thumbY + thumbH, 0x905CC8E8);
        }

        // Vertical separator between Left and Right panes
        g.fill(left + 138, top + 38, left + 139, top + guiHeight - 13, 0x552E3F5C);

        // Render Right Detailed Panel
        int rightLeft = left + 142;
        int rightTop = top + 37;
        int rightWidth = guiWidth - 156;
        int rightHeight = guiHeight - 48;

        g.fill(rightLeft, rightTop, rightLeft + rightWidth, rightTop + rightHeight, COL_BG_PANEL);
        drawBorder(g, rightLeft, rightTop, rightWidth, rightHeight, 0x70344664);
        drawTinyCorners(g, rightLeft, rightTop, rightWidth, rightHeight, 4, 0x90D4AF37);

        if (CATEGORIES[activeCategoryIndex].equals(CodexCategory.CHRONICLE)) {
            renderChronicleTimeline(g, rightLeft, rightTop, rightWidth, rightHeight);
        } else if (selectedEntryIndex >= 0 && selectedEntryIndex < filteredEntries.size()) {
            CodexRegistry.Definition selected = filteredEntries.get(selectedEntryIndex);
            if (CATEGORIES[activeCategoryIndex].equals(CodexCategory.MASTERY)) {
                renderMasteryDetails(g, selected, rightLeft, rightTop, rightWidth, rightHeight);
            } else if (CATEGORIES[activeCategoryIndex].equals(CodexCategory.REACTIONS)) {
                renderReactionDetails(g, selected, rightLeft, rightTop, rightWidth, rightHeight);
            } else {
                renderEntryDetails(g, selected, rightLeft, rightTop, rightWidth, rightHeight);
            }
        } else {
            g.drawString(font, clip("Select an entry to view details.", rightWidth - 20),
                    rightLeft + 10, rightTop + 10, COL_TEXT_MUTED, false);
        }

        super.render(g, mouseX, mouseY, partialTick);
    }

    /**
     * One entry id, as a human name.
     *
     * <p>Membership is checked with {@code containsKey} before every {@code getValue}, because the
     * entity-type registry is a {@code DefaultedRegistry} whose default is {@code minecraft:pig}:
     * {@code ENTITY_TYPES.getValue} never returns null, and answers Pig for every unknown id —
     * including every {@code duality:} item id. An entity-first lookup that trusted a null check
     * therefore rendered "Pig" for all of them, which is exactly the bug this replaced. Real entity
     * ids (the bestiary and boss tabs) are still resolved through the registry so their names stay
     * vanilla-localized.
     */
    private String formatDisplayName(String rawId) {
        ResourceLocation loc = ResourceLocation.tryParse(rawId);
        if (loc != null) {
            if (ForgeRegistries.ENTITY_TYPES.containsKey(loc)) {
                return ForgeRegistries.ENTITY_TYPES.getValue(loc)
                        .getDescription().getString();
            }
            if (ForgeRegistries.ITEMS.containsKey(loc)) {
                return ForgeRegistries.ITEMS.getValue(loc)
                        .getDescription().getString();
            }
            String path = loc.getPath().replace('_', ' ');
            StringBuilder sb = new StringBuilder();
            for (String word : path.split(" ")) {
                if (!word.isEmpty()) {
                    sb.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1)).append(" ");
                }
            }
            return sb.toString().trim();
        }
        return rawId.replace("duality:", "").replace('_', ' ');
    }

    private void renderEntryDetails(GuiGraphics g, CodexRegistry.Definition def, int x, int y, int w, int h) {
        String id = def.getEntryId();
        net.minecraft.nbt.CompoundTag cache = com.ember.duality.network.S2CSyncWorldMemoryPacket.ClientMemoryCache.getCache();
        net.minecraft.nbt.CompoundTag enemyMemory = cache.getCompound("EnemyMemory").getCompound("Entries");
        net.minecraft.nbt.CompoundTag codexMemory = cache.getCompound("CodexMemory").getCompound("Entries");

        net.minecraft.nbt.CompoundTag mobData = enemyMemory.getCompound(id);
        int kills = mobData.contains("TimesKilled") ? mobData.getInt("TimesKilled") : 0;

        net.minecraft.nbt.CompoundTag codexData = codexMemory.getCompound(id);
        CodexDiscoveryState state = CodexDiscoveryState.UNKNOWN;
        if (codexData.contains("State")) {
            try {
                state = CodexDiscoveryState.valueOf(codexData.getString("State"));
            } catch (Exception ignored) {}
        }
        if (state == CodexDiscoveryState.UNKNOWN && kills > 0) {
            state = CodexKnowledgeHelper.getStateFromKills(kills);
        }

        // Discovery State Badge
        String badge = "[" + state.name() + "]";
        int badgeW = font.width(badge);
        int badgeColor = state == CodexDiscoveryState.LEGENDARY ? 0xFFE6A428
                : (state == CodexDiscoveryState.MASTERED ? 0xFF39E69B : COL_CYAN);
        g.drawString(font, badge, x + w - badgeW - 10, y + 9, badgeColor, false);

        // Entry Header & Name Formatting (clipped safely against badge width)
        String rawName = formatDisplayName(id);
        String name = CodexKnowledgeHelper.revealsName(state) ? rawName.toUpperCase() : "???";
        int maxTitleW = Math.max(40, w - badgeW - 26);
        g.drawString(font, clip(name, maxTitleW), x + 10, y + 9, COL_GOLD_SOFT, false);

        // Subtle divider rule beneath title
        drawDividerRule(g, x + 10, y + 20, w - 20, COL_DIVIDER, COL_CYAN);

        // Kill Count & Progression Bar
        g.drawString(font, clip("Kill Record: " + kills + " / 200", w - 20), x + 10, y + 25, COL_TEXT_SECONDARY, false);
        g.fill(x + 10, y + 35, x + w - 10, y + 39, 0x35FFFFFF);
        int progressW = (int) ((w - 20) * Math.min(1.0, (double) kills / 200.0));
        if (progressW > 0) {
            g.fill(x + 10, y + 35, x + 10 + progressW, y + 39, 0xFF2CC896);
            g.fill(x + 10 + Math.max(0, progressW - 2), y + 35, x + 10 + progressW, y + 39, 0xFF9DF2D6);
        }

        // Compact rotating 3D preview box on BOSSES and WEAPONS tabs
        boolean showPreview = (def.getCategory().equals(CodexCategory.BOSSES)
                || def.getCategory().equals(CodexCategory.WEAPONS))
                && w >= 170 && h >= 120;
        int previewSize = 0;
        int previewX = 0;
        int previewY = y + 45;
        if (showPreview) {
            previewSize = Math.min(62, Math.max(46, Math.min(w / 4, h - 92)));
            previewX = x + w - previewSize - 10;
            renderPreviewBox(g, def, previewX, previewY, previewSize);
        }

        int curY = y + 47 - scrollOffsetRight * 10;
        int topClip = y + 45;
        int bottomLimit = y + h - 8;

        // Health & Drops
        int lineW = textWidthForRow(curY, w, showPreview, previewSize, previewY);
        if (CodexKnowledgeHelper.revealsHealthAndDrops(state)) {
            curY = drawWrappedLine(g, "Health & Drops:", x + 10, curY, lineW, COL_TEXT_PRIMARY, topClip, bottomLimit);
            int subW = textWidthForRow(curY, w, showPreview, previewSize, previewY) - 4;
            curY = drawWrappedLine(g, "• Drops: Standard + Duality (check JEI / Loot)",
                    x + 14, curY, Math.max(40, subW), COL_TEXT_SECONDARY, topClip, bottomLimit);
            curY += 5;
        } else {
            curY = drawWrappedLine(g, "• Health & Drops: ??? (Requires 2 Kills)",
                    x + 10, curY, lineW, COL_TEXT_MUTED, topClip, bottomLimit);
            curY += 5;
        }

        // Behavior & Weakness
        lineW = textWidthForRow(curY, w, showPreview, previewSize, previewY);
        if (CodexKnowledgeHelper.revealsBehaviorAndWeakness(state)) {
            curY = drawWrappedLine(g, "Behavior & Weakness:", x + 10, curY, lineW, COL_TEXT_PRIMARY, topClip, bottomLimit);
            String weaknessStr = com.ember.duality.codex.CodexWeaknessResolver.getWeakness(id);
            int subW = textWidthForRow(curY, w, showPreview, previewSize, previewY) - 4;
            curY = drawWrappedLine(g, weaknessStr, x + 14, curY, Math.max(40, subW), COL_TEXT_SECONDARY, topClip, bottomLimit);
            curY += 5;
        } else {
            curY = drawWrappedLine(g, "• Behavior: ??? (5 Kills)",
                    x + 10, curY, lineW, COL_TEXT_MUTED, topClip, bottomLimit);
            curY += 5;
        }

        // Abilities & Lore
        lineW = textWidthForRow(curY, w, showPreview, previewSize, previewY);
        if (CodexKnowledgeHelper.revealsAbilitiesAndLore(state)) {
            curY = drawWrappedLine(g, "Special Abilities & Lore:", x + 10, curY, lineW, COL_TEXT_PRIMARY, topClip, bottomLimit);
            String lore = def.getDescriptionKey() != null && !def.getDescriptionKey().isBlank()
                    ? def.getDescriptionKey()
                    : "Touched by Duality force. Tracked in World Memory.";
            int subW = textWidthForRow(curY, w, showPreview, previewSize, previewY) - 4;
            drawWrappedLine(g, "• " + lore, x + 14, curY, Math.max(40, subW), COL_TEXT_SECONDARY, topClip, bottomLimit);
        } else {
            drawWrappedLine(g, "• Abilities & Lore: ??? (Requires 10 Kills)",
                    x + 10, curY, lineW, COL_TEXT_MUTED, topClip, bottomLimit);
        }
    }

    private int textWidthForRow(int rowY, int panelW, boolean hasPreview, int previewSize, int previewY) {
        if (hasPreview && rowY < previewY + previewSize + 6) {
            return Math.max(50, panelW - previewSize - 28);
        }
        return Math.max(50, panelW - 20);
    }

    private int drawWrappedLine(GuiGraphics g, String text, int x, int y, int maxWidth, int color, int bottomLimit) {
        return drawWrappedLine(g, text, x, y, maxWidth, color, Integer.MIN_VALUE, bottomLimit);
    }

    private int drawWrappedLine(GuiGraphics g, String text, int x, int y, int maxWidth, int color, int topLimit, int bottomLimit) {
        if (text == null || text.isEmpty() || y >= bottomLimit) return y;
        List<FormattedCharSequence> lines = font.split(Component.literal(text), Math.max(40, maxWidth));
        for (FormattedCharSequence line : lines) {
            if (y + font.lineHeight > bottomLimit) break;
            if (y >= topLimit) {
                g.drawString(font, line, x, y, color, false);
            }
            y += 10;
        }
        return y;
    }

    /**
     * Compact rotating 3D entity/item preview box for BOSSES and WEAPONS tabs.
     * Fully guarded against null levels, unbootstrapped registries, missing models,
     * and modded entity rendering exceptions so it can never crash the client.
     */
    private void renderPreviewBox(GuiGraphics g, CodexRegistry.Definition def, int px, int py, int size) {
        // Recessed obsidian pedestal frame
        g.fill(px, py, px + size, py + size, COL_BG_PEDESTAL);
        drawBorder(g, px, py, size, size, 0xFF344562);
        drawBorder(g, px + 1, py + 1, size - 2, size - 2, 0x355CC8E8);
        drawTinyCorners(g, px, py, size, size, 4, COL_GOLD);

        // Subtle pedestal base highlight line
        g.fill(px + 8, py + size - 7, px + size - 8, py + size - 6, 0x455CC8E8);
        g.fill(px + 12, py + size - 6, px + size - 12, py + size - 5, 0x25D4AF37);

        String id = def.getEntryId();
        boolean isBoss = def.getCategory().equals(CodexCategory.BOSSES);
        boolean rendered = false;

        g.enableScissor(px + 2, py + 2, px + size - 2, py + size - 2);
        try {
            if (!failedPreviewIds.contains(id)) {
                if (isBoss) {
                    rendered = tryRenderEntityPreview(g, id, px, py, size);
                }
                if (!rendered) {
                    rendered = tryRenderItemPreview(g, id, px, py, size);
                }
            }
            g.flush();
        } catch (Throwable ignored) {
            failedPreviewIds.add(id);
            rendered = false;
        } finally {
            g.disableScissor();
        }

        if (!rendered) {
            String placeholder = "?";
            g.drawString(font, placeholder,
                    px + (size - font.width(placeholder)) / 2,
                    py + (size - font.lineHeight) / 2,
                    COL_TEXT_MUTED, false);
        }

        // Tiny label beneath pedestal inside box bottom corner
        String label = isBoss ? "3D" : "ITEM";
        int lw = font.width(label);
        if (lw < size - 6) {
            var pose = g.pose();
            pose.pushPose();
            pose.translate(px + size - 4, py + 4, 200.0f);
            pose.scale(0.65f, 0.65f, 1.0f);
            g.drawString(font, label, -lw, 0, 0xAA6FA8C8, false);
            pose.popPose();
        }
    }

    private boolean tryRenderEntityPreview(GuiGraphics g, String id, int px, int py, int size) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) return false;

        LivingEntity living = previewEntityCache.get(id);
        if (living == null) {
            ResourceLocation loc = ResourceLocation.tryParse(id);
            if (loc == null || !ForgeRegistries.ENTITY_TYPES.containsKey(loc)) {
                return false;
            }
            EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(loc);
            Entity created = type.create(mc.level);
            if (!(created instanceof LivingEntity le)) {
                failedPreviewIds.add(id);
                return false;
            }
            living = le;
            previewEntityCache.put(id, living);
        }

        float maxDim = Math.max(0.8f, Math.max(living.getBbWidth(), living.getBbHeight()));
        int entityScale;
        int centerY;
        if ("minecraft:ender_dragon".equals(id)) {
            entityScale = Math.max(3, Math.round(size * 0.09f));
            centerY = py + size / 2 + 6;
        } else {
            entityScale = Math.max(6, Math.min(26, Math.round((size * 0.60f) / maxDim)));
            centerY = py + size - 9;
        }

        float yawRad = ((System.currentTimeMillis() % 10000L) / 10000.0f) * (float) (Math.PI * 2.0);
        living.yBodyRot = 180.0F;
        living.yBodyRotO = 180.0F;
        living.setYRot(180.0F);
        living.yRotO = 180.0F;
        living.yHeadRot = 180.0F;
        living.yHeadRotO = 180.0F;
        living.setXRot(0.0F);
        living.xRotO = 0.0F;

        Quaternionf poseQ = new Quaternionf()
                .rotateZ((float) Math.PI)
                .rotateX(-0.16f)
                .rotateY(yawRad);
        Quaternionf camQ = new Quaternionf();

        InventoryScreen.renderEntityInInventory(g, px + size / 2, centerY, entityScale, poseQ, camQ, living);
        return true;
    }

    private boolean tryRenderItemPreview(GuiGraphics g, String id, int px, int py, int size) {
        ItemStack stack = previewItemCache.get(id);
        if (stack == null) {
            ResourceLocation loc = ResourceLocation.tryParse(id);
            if (loc == null || !ForgeRegistries.ITEMS.containsKey(loc)) {
                return false;
            }
            Item item = ForgeRegistries.ITEMS.getValue(loc);
            stack = new ItemStack(item);
            if (stack.isEmpty()) {
                failedPreviewIds.add(id);
                return false;
            }
            previewItemCache.put(id, stack);
        }

        double t = (System.currentTimeMillis() % 6000L) / 6000.0 * Math.PI * 2.0;
        float bobPx = (float) Math.sin(t * 2.0) * 1.5f;
        float itemScale = Math.max(1.5f, (size * 0.56f) / 16.0f);

        // Render via vanilla GuiGraphics at neutral Z (avoid multiplying renderItem's internal +150 Z
        // off the GUI frustum and avoid Y-skewing flat sprites into zero-width lines).
        com.mojang.blaze3d.systems.RenderSystem.enableDepthTest();
        var pose = g.pose();
        pose.pushPose();
        try {
            pose.translate(px + size * 0.5f, py + size * 0.5f - 1.0f + bobPx, 10.0f);
            pose.scale(itemScale, itemScale, 1.0f);
            g.renderFakeItem(stack, -8, -8);
            g.flush();
        } finally {
            pose.popPose();
        }
        return true;
    }

    /**
     * The MASTERY tab's detail panel: a challenge card, not a creature dossier. The requirement
     * line is what the player has to do; the reward is a title and a lore line — never power,
     * which is the §17 constraint and the reason there is no stat row here at all.
     */
    private void renderMasteryDetails(GuiGraphics g, CodexRegistry.Definition def, int x, int y,
                                      int w, int h) {
        String name = clip(formatDisplayName(def.getEntryId()).toUpperCase(), w - 20);
        g.drawString(font, name, x + 10, y + 9, COL_GOLD_SOFT, false);
        drawDividerRule(g, x + 10, y + 20, w - 20, COL_DIVIDER, COL_GOLD);

        String requirement = def.getProperty("requirement", String.class);
        String rewardTitle = def.getProperty("rewardTitle", String.class);
        String rewardLore = def.getProperty("rewardLore", String.class);

        int bottomLimit = y + h - 22;
        int curY = y + 26;
        g.drawString(font, "Requirement:", x + 10, curY, COL_TEXT_PRIMARY, false);
        curY += 10;
        if (requirement != null) {
            curY = drawWrappedLine(g, "• " + requirement, x + 14, curY, w - 26, COL_TEXT_SECONDARY, bottomLimit);
        }

        curY += 6;
        if (curY < bottomLimit) {
            g.drawString(font, "Reward:", x + 10, curY, COL_TEXT_PRIMARY, false);
            curY += 10;
            if (rewardTitle != null) {
                curY = drawWrappedLine(g, "• Title: " + rewardTitle, x + 14, curY, w - 26, 0xFFBC8CFF, bottomLimit);
            }
            if (rewardLore != null) {
                drawWrappedLine(g, "• " + rewardLore, x + 14, curY, w - 26, COL_TEXT_MUTED, bottomLimit);
            }
        }
        g.drawString(font, clip("Rewards are titles, lore and discovery — never power.", w - 20),
                x + 10, y + h - 15, 0xFF606D82, false);
    }

    private void renderReactionDetails(GuiGraphics g, CodexRegistry.Definition def, int x, int y, int w, int h) {
        String id = def.getEntryId();
        net.minecraft.nbt.CompoundTag cache = com.ember.duality.network.S2CSyncWorldMemoryPacket.ClientMemoryCache.getCache();
        net.minecraft.nbt.CompoundTag codexData = cache.getCompound("CodexMemory").getCompound("Entries").getCompound(id);
        boolean discovered = false;
        if (codexData.contains("State")) {
            try {
                discovered = CodexDiscoveryState.valueOf(codexData.getString("State")).isDiscovered();
            } catch (Exception ignored) {}
        }

        String badge = discovered ? "[DISCOVERED]" : "[UNDISCOVERED]";
        int badgeW = font.width(badge);
        g.drawString(font, badge, x + w - badgeW - 10, y + 9,
                discovered ? 0xFF39E69B : COL_TEXT_MUTED, false);

        String title = def.getTitleKey() != null ? def.getTitleKey() : formatDisplayName(id);
        g.drawString(font, clip(discovered ? title.toUpperCase() : "???", Math.max(36, w - badgeW - 26)),
                x + 10, y + 9, discovered ? COL_CYAN : COL_TEXT_MUTED, false);
        drawDividerRule(g, x + 10, y + 20, w - 20, COL_DIVIDER, discovered ? COL_CYAN : 0xFF3A4558);

        String elemA = def.getProperty("elementA", String.class);
        String elemB = def.getProperty("elementB", String.class);
        String pairText = formatDisplayName(elemA == null ? "?" : elemA)
                + " + " + formatDisplayName(elemB == null ? "?" : elemB);
        g.drawString(font, "Elements:", x + 10, y + 28, COL_TEXT_PRIMARY, false);
        g.drawString(font, clip(pairText, w - 28), x + 14, y + 39,
                discovered ? COL_GOLD : COL_TEXT_MUTED, false);

        String desc = discovered && def.getDescriptionKey() != null
                ? def.getDescriptionKey()
                : "Trigger this elemental pairing in combat to record its response.";
        drawWrappedLine(g, desc, x + 10, y + 58, Math.max(60, w - 22),
                discovered ? COL_TEXT_SECONDARY : COL_TEXT_MUTED, y + h - 22);

        g.drawString(font, clip("Counts toward Reaction Alchemist mastery.", w - 20),
                x + 10, y + h - 15, 0xFF606D82, false);
    }

    /** Clip to the panel width the way the timeline clips its titles. */
    private String clip(String text, int maxWidth) {
        if (text == null) return "";
        if (font.width(text) <= maxWidth) return text;
        return font.plainSubstrByWidth(text, Math.max(20, maxWidth - 8)) + "..";
    }

    private void renderChronicleTimeline(GuiGraphics g, int x, int y, int w, int h) {
        g.drawString(font, clip("CHRONICLE TIMELINE", w - 20), x + 10, y + 9, COL_GOLD_SOFT, false);
        drawDividerRule(g, x + 10, y + 20, w - 20, COL_DIVIDER, COL_GOLD);
        g.fill(x + 18, y + 26, x + 19, y + h - 10, 0xFF3A4E6E); // Timeline vertical line

        net.minecraft.nbt.CompoundTag cache = com.ember.duality.network.S2CSyncWorldMemoryPacket.ClientMemoryCache.getCache();
        net.minecraft.nbt.CompoundTag worldMemory = cache.getCompound("WorldMemory");
        net.minecraft.nbt.ListTag records = worldMemory.getList("ChronicleRecords", net.minecraft.nbt.Tag.TAG_COMPOUND);

        if (records.isEmpty()) {
            g.drawString(font, clip("No Chronicle entries recorded yet.", w - 36),
                    x + 28, y + 30, COL_TEXT_SECONDARY, false);
            drawWrappedLine(g, "Explore the world and slay bosses to forge history.",
                    x + 28, y + 42, Math.max(60, w - 36), COL_TEXT_MUTED, y + h - 10);
            return;
        }

        int maxRightScroll = Math.max(0, records.size() * 40 - (h - 32));
        if (scrollOffsetRight > maxRightScroll) scrollOffsetRight = maxRightScroll;

        g.enableScissor(x + 2, y + 24, x + w - 2, y + h - 2);
        try {
            for (int i = 0; i < records.size(); i++) {
                net.minecraft.nbt.CompoundTag rec = records.getCompound(i);
                String title = rec.getString("Title");
                String desc = rec.getString("Description");
                long time = rec.getLong("Time");
                long day = (time / 24000L) + 1;
                String dayStr = "Day " + day;

                int ey = y + 30 + i * 40 - scrollOffsetRight;
                if (ey + 32 < y + 24 || ey > y + h) continue;

                g.fill(x + 16, ey + 4, x + 21, ey + 9, COL_CYAN);
                g.fill(x + 17, ey + 5, x + 20, ey + 8, COL_GOLD_SOFT);

                int titleMaxW = Math.max(40, w - font.width(dayStr) - 44);
                g.drawString(font, clip(title, titleMaxW), x + 28, ey, COL_TEXT_PRIMARY, false);
                drawWrappedLine(g, desc, x + 28, ey + 10, Math.max(40, w - 38), COL_TEXT_SECONDARY, ey + 34);
                g.drawString(font, dayStr, x + w - font.width(dayStr) - 10, ey, 0xFF6FA8C8, false);
            }
        } finally {
            g.disableScissor();
        }
    }

    // ===== DRAWING HELPERS =====

    private void drawBorder(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }

    private void drawDividerRule(GuiGraphics g, int x, int y, int w, int baseColor, int accentColor) {
        g.fill(x, y, x + w, y + 1, baseColor);
        int accentW = Math.max(12, Math.min(48, w / 4));
        g.fill(x, y, x + accentW, y + 1, accentColor);
    }

    private void drawCornerBevels(GuiGraphics g, int x, int y, int w, int h, int arm, int gold, int cyan) {
        // Top-left (Gold bevel)
        g.fill(x - 1, y - 1, x + arm, y, gold);
        g.fill(x - 1, y - 1, x, y + arm, gold);
        g.fill(x + 2, y + 2, x + 4, y + 3, gold);
        g.fill(x + 2, y + 2, x + 3, y + 4, gold);
        // Top-right (Cyan bevel)
        g.fill(x + w - arm, y - 1, x + w + 1, y, cyan);
        g.fill(x + w, y - 1, x + w + 1, y + arm, cyan);
        g.fill(x + w - 4, y + 2, x + w - 2, y + 3, cyan);
        g.fill(x + w - 3, y + 2, x + w - 2, y + 4, cyan);
        // Bottom-left (Cyan bevel)
        g.fill(x - 1, y + h, x + arm, y + h + 1, cyan);
        g.fill(x - 1, y + h - arm, x, y + h + 1, cyan);
        g.fill(x + 2, y + h - 3, x + 4, y + h - 2, cyan);
        g.fill(x + 2, y + h - 4, x + 3, y + h - 2, cyan);
        // Bottom-right (Gold bevel)
        g.fill(x + w - arm, y + h, x + w + 1, y + h + 1, gold);
        g.fill(x + w, y + h - arm, x + w + 1, y + h + 1, gold);
        g.fill(x + w - 4, y + h - 3, x + w - 2, y + h - 2, gold);
        g.fill(x + w - 3, y + h - 4, x + w - 2, y + h - 2, gold);
    }

    private void drawTinyCorners(GuiGraphics g, int x, int y, int w, int h, int arm, int color) {
        g.fill(x, y, x + arm, y + 1, color);
        g.fill(x, y, x + 1, y + arm, color);
        g.fill(x + w - arm, y, x + w, y + 1, color);
        g.fill(x + w - 1, y, x + w, y + arm, color);
        g.fill(x, y + h - 1, x + arm, y + h, color);
        g.fill(x, y + h - arm, x + 1, y + h, color);
        g.fill(x + w - arm, y + h - 1, x + w, y + h, color);
        g.fill(x + w - 1, y + h - arm, x + w, y + h, color);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int guiWidth = Math.min(width - 40, 420);
        int guiHeight = Math.min(height - 40, 260);
        int left = (width - guiWidth) / 2;
        int top = (height - guiHeight) / 2;

        // Top-right close button click
        if (button == 0 && mouseX >= left + guiWidth - 20 && mouseX <= left + guiWidth - 6
                && mouseY >= top + 4 && mouseY <= top + 18) {
            this.onClose();
            return true;
        }

        // Check Tab clicks
        int tabWidth = (guiWidth - 28) / CATEGORIES.length;
        for (int i = 0; i < CATEGORIES.length; i++) {
            int tx = left + 14 + i * tabWidth;
            int ty = top + 22;
            if (mouseX >= tx && mouseX <= tx + tabWidth && mouseY >= ty && mouseY <= ty + 14) {
                this.activeCategoryIndex = i;
                this.selectedEntryIndex = -1;
                this.scrollOffsetLeft = 0;
                this.scrollOffsetRight = 0;
                updateFilteredEntries();
                return true;
            }
        }

        // Check Left List item clicks
        int listLeft = left + 14;
        int listTop = top + 55;
        int listWidth = 120;
        int listHeight = guiHeight - 66;

        if (mouseX >= listLeft && mouseX <= listLeft + listWidth && mouseY >= listTop && mouseY <= listTop + listHeight) {
            int index = (int) ((mouseY - listTop + scrollOffsetLeft) / 18);
            if (index >= 0 && index < filteredEntries.size()) {
                this.selectedEntryIndex = index;
                return true;
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        int guiWidth = Math.min(width - 40, 420);
        int guiHeight = Math.min(height - 40, 260);
        int left = (width - guiWidth) / 2;
        int rightLeft = left + 142;

        if (mouseX >= rightLeft) {
            scrollOffsetRight = Math.max(0, scrollOffsetRight + (delta > 0 ? -18 : 18));
        } else {
            scrollOffsetLeft = Math.max(0, scrollOffsetLeft + (delta > 0 ? -18 : 18));
        }
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /**
     * Refined obsidian &amp; antique-gold header button matching Living Codex's celestial palette.
     */
    private final class SkillTreeHeaderButton extends Button {
        SkillTreeHeaderButton(int x, int y, int width, int height, OnPress onPress) {
            super(x, y, width, height, Component.literal("Skill Tree"), onPress, DEFAULT_NARRATION);
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int x = getX();
            int y = getY();
            int w = getWidth();
            int h = getHeight();
            boolean hovered = isHoveredOrFocused();
            boolean hasSp = com.ember.duality.skilltree.client.ClientSkillTreeState.getAvailablePoints() > 0;

            int bg = hovered ? 0xE622314A : 0xD8111827;
            int border = hovered ? COL_GOLD_SOFT : (hasSp ? COL_GOLD : 0xFF475C7D);
            int textCol = hovered ? 0xFFFFFFFF : COL_GOLD_SOFT;

            g.fill(x, y, x + w, y + h, bg);
            drawBorder(g, x, y, w, h, border);
            g.fill(x + 1, y + 1, x + w - 1, y + 2, hovered ? 0x45D4AF37 : 0x265CC8E8);

            String label = "Skill Tree";
            int tw = font.width(label);
            int tx = x + (w - tw) / 2;
            int ty = y + (h - font.lineHeight) / 2 + 1;
            g.drawString(font, label, tx, ty, textCol, false);

            if (hasSp) {
                g.fill(x + w - 5, y + 2, x + w - 2, y + 5, COL_GOLD);
            }
        }
    }
}
