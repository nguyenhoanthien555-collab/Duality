package com.ember.duality.client.gui;

import com.ember.duality.codex.CodexCategory;
import com.ember.duality.codex.CodexDiscoveryState;
import com.ember.duality.codex.CodexKnowledgeHelper;
import com.ember.duality.codex.CodexRegistry;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * Living Codex & Chronicle GUI — complete interactive interface displaying
 * Bestiary, Bosses, Relics, Artifacts, Locations, and Chronicle Timeline.
 */
public class CodexScreen extends Screen {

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
    private final List<CodexRegistry.Definition> filteredEntries = new ArrayList<>();
    private int selectedEntryIndex = -1;

    private int scrollOffsetLeft = 0;
    private int scrollOffsetRight = 0;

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

        this.searchBox = new EditBox(this.font, left + 14, top + 36, 120, 14, Component.literal("Search..."));
        this.searchBox.setResponder(s -> updateFilteredEntries());
        this.addRenderableWidget(this.searchBox);

        updateFilteredEntries();
    }

    private void updateFilteredEntries() {
        filteredEntries.clear();
        ResourceLocation currentCat = CATEGORIES[activeCategoryIndex];
        String filter = searchBox != null ? searchBox.getValue().toLowerCase().trim() : "";

        for (CodexRegistry.Definition def : CodexRegistry.getAll()) {
            if (def.getCategory().equals(currentCat)) {
                String title = def.getTitleKey() != null ? def.getTitleKey().toLowerCase() : "";
                if (filter.isEmpty() || def.getEntryId().toLowerCase().contains(filter) || title.contains(filter)) {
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

        // Dark Glassmorphism container & border
        g.fill(left, top, left + guiWidth, top + guiHeight, 0xE00D0D14);
        g.fill(left, top, left + guiWidth, top + 1, 0xFF3D4E6B);
        g.fill(left, top + guiHeight - 1, left + guiWidth, top + guiHeight, 0xFF3D4E6B);
        g.fill(left, top, left + 1, top + guiHeight, 0xFF3D4E6B);
        g.fill(left + guiWidth - 1, top, left + guiWidth, top + guiHeight, 0xFF3D4E6B);

        // Header Title
        g.drawString(font, "LIVING CODEX & CHRONICLE", left + 14, top + 10, 0xFFE0E0, false);

        // Render Category Tabs
        int tabWidth = (guiWidth - 28) / CATEGORIES.length;
        for (int i = 0; i < CATEGORIES.length; i++) {
            int tx = left + 14 + i * tabWidth;
            int ty = top + 22;
            boolean selected = i == activeCategoryIndex;

            int tabBg = selected ? 0xFF2A3A55 : 0x80151D2A;
            int textColor = selected ? 0xFFFFFF : 0xAAAAAA;

            g.fill(tx, ty, tx + tabWidth - 2, ty + 12, tabBg);
            String catName = CATEGORIES[i].getPath().toUpperCase();
            int availW = Math.max(12, tabWidth - 4);
            int textW = font.width(catName);
            if (textW > availW) {
                float scale = (float) availW / (float) textW;
                var pose = g.pose();
                pose.pushPose();
                pose.translate(tx + (tabWidth - 2) * 0.5f, ty + 6.0f, 0.0f);
                pose.scale(scale, scale, 1.0f);
                g.drawString(font, catName, -textW / 2, -font.lineHeight / 2, textColor, false);
                pose.popPose();
            } else {
                g.drawString(font, catName, tx + (tabWidth - 2 - textW) / 2, ty + 2, textColor, false);
            }
        }

        // Render Left Panel (Entry List or Search)
        int listLeft = left + 14;
        int listTop = top + 54;
        int listWidth = 120;
        int listHeight = guiHeight - 64;

        g.fill(listLeft, listTop, listLeft + listWidth, listTop + listHeight, 0x60000000);

        // Left Panel Entries
        for (int i = 0; i < filteredEntries.size(); i++) {
            int ey = listTop + 4 + i * 18 - scrollOffsetLeft;
            if (ey < listTop || ey + 16 > listTop + listHeight) continue;

            CodexRegistry.Definition def = filteredEntries.get(i);
            boolean isSelected = i == selectedEntryIndex;
            int itemBg = isSelected ? 0x803E5C8A : (i % 2 == 0 ? 0x20FFFFFF : 0x10FFFFFF);

            g.fill(listLeft + 2, ey, listLeft + listWidth - 2, ey + 16, itemBg);
            String entryName = def.getCategory().equals(CodexCategory.REACTIONS) && def.getTitleKey() != null
                    ? def.getTitleKey()
                    : formatDisplayName(def.getEntryId());
            if (font.width(entryName) > listWidth - 10) {
                entryName = font.plainSubstrByWidth(entryName, listWidth - 16) + "..";
            }
            g.drawString(font, entryName, listLeft + 6, ey + 4, isSelected ? 0xFFFFFF : 0xCCCCCC, false);
        }

        // Render Right Detailed Panel
        int rightLeft = left + 142;
        int rightTop = top + 36;
        int rightWidth = guiWidth - 156;
        int rightHeight = guiHeight - 46;

        g.fill(rightLeft, rightTop, rightLeft + rightWidth, rightTop + rightHeight, 0x60000000);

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
            g.drawString(font, "Select an entry to view details.", rightLeft + 10, rightTop + 10, 0x888888, false);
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
            if (net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.containsKey(loc)) {
                return net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getValue(loc)
                        .getDescription().getString();
            }
            if (net.minecraftforge.registries.ForgeRegistries.ITEMS.containsKey(loc)) {
                return net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(loc)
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

        // Entry Header & Name Formatting
        String rawName = formatDisplayName(id);
        String name = CodexKnowledgeHelper.revealsName(state) ? rawName.toUpperCase() : "???";
        int maxTitleW = w - 85;
        if (font.width(name) > maxTitleW) {
            name = font.plainSubstrByWidth(name, maxTitleW - 8) + "..";
        }
        g.drawString(font, name, x + 10, y + 10, 0xFFD700, false);

        // Discovery State Badge
        String badge = "[" + state.name() + "]";
        int badgeColor = state == CodexDiscoveryState.LEGENDARY ? 0xFFA000 : (state == CodexDiscoveryState.MASTERED ? 0x00FF88 : 0x00CCFF);
        g.drawString(font, badge, x + w - font.width(badge) - 10, y + 10, badgeColor, false);

        // Kill Count & Progression Bar
        g.drawString(font, "Kill Record: " + kills + " / 200", x + 10, y + 26, 0xAAAAAA, false);
        g.fill(x + 10, y + 36, x + w - 10, y + 40, 0x40FFFFFF);
        int progressW = (int) ((w - 20) * Math.min(1.0, (double) kills / 200));
        g.fill(x + 10, y + 36, x + 10 + progressW, y + 40, 0xFF00DD88);

        int curY = y + 48;

        // Health & Drops
        if (CodexKnowledgeHelper.revealsHealthAndDrops(state)) {
            g.drawString(font, "Health & Drops:", x + 10, curY, 0xFFFFFF, false);
            g.drawString(font, "• Max HP: Scaled  |  Drops: Standard + Duality", x + 16, curY + 10, 0xBBBBBB, false);
            curY += 24;
        } else {
            g.drawString(font, "• Health & Drops: ??? (Requires 10 Kills)", x + 10, curY, 0x666666, false);
            curY += 16;
        }

        // Behavior & Weakness
        if (CodexKnowledgeHelper.revealsBehaviorAndWeakness(state)) {
            g.drawString(font, "Behavior & Weakness:", x + 10, curY, 0xFFFFFF, false);
            String weaknessStr = com.ember.duality.codex.CodexWeaknessResolver.getWeakness(id);
            g.drawString(font, weaknessStr, x + 16, curY + 10, 0xBBBBBB, false);
            curY += 24;
        } else {
            g.drawString(font, "• Behavior: ??? (50 Kills)", x + 10, curY, 0x666666, false);
            curY += 16;
        }

        // Abilities & Lore
        if (CodexKnowledgeHelper.revealsAbilitiesAndLore(state)) {
            g.drawString(font, "Special Abilities & Lore:", x + 10, curY, 0xFFFFFF, false);
            g.drawString(font, "• Touched by Duality force. Tracked in World Memory.", x + 16, curY + 10, 0xBBBBBB, false);
        } else {
            g.drawString(font, "• Abilities & Lore: ??? (Requires 200 Kills)", x + 10, curY, 0x666666, false);
        }
    }

    /**
     * The MASTERY tab's detail panel: a challenge card, not a creature dossier. The requirement
     * line is what the player has to do; the reward is a title and a lore line — never power,
     * which is the §17 constraint and the reason there is no stat row here at all.
     */
    private void renderMasteryDetails(GuiGraphics g, CodexRegistry.Definition def, int x, int y,
                                      int w, int h) {
        String name = formatDisplayName(def.getEntryId()).toUpperCase();
        if (font.width(name) > w - 20) {
            name = font.plainSubstrByWidth(name, w - 28) + "..";
        }
        g.drawString(font, name, x + 10, y + 10, 0xFFD700, false);

        String requirement = def.getProperty("requirement", String.class);
        String rewardTitle = def.getProperty("rewardTitle", String.class);
        String rewardLore = def.getProperty("rewardLore", String.class);

        g.drawString(font, "Requirement:", x + 10, y + 26, 0xFFFFFF, false);
        g.drawString(font, "• " + clip(requirement, w - 26), x + 16, y + 36, 0xBBBBBB, false);

        int curY = y + 52;
        g.drawString(font, "Reward:", x + 10, curY, 0xFFFFFF, false);
        if (rewardTitle != null) {
            g.drawString(font, "• Title: " + clip(rewardTitle, w - 26), x + 16, curY + 10, 0xAA66FF, false);
        }
        if (rewardLore != null) {
            g.drawString(font, "• " + clip(rewardLore, w - 26), x + 16, curY + 20, 0x888888, false);
        }
        g.drawString(font, clip("Rewards are titles, lore and discovery — never power.", w - 20),
                x + 10, y + h - 18, 0x555555, false);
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

        String title = def.getTitleKey() != null ? def.getTitleKey() : formatDisplayName(id);
        g.drawString(font, (discovered ? title.toUpperCase() : "???"), x + 10, y + 10,
                discovered ? 0x66EEFF : 0x888888, false);

        String badge = discovered ? "[DISCOVERED]" : "[UNDISCOVERED]";
        g.drawString(font, badge, x + w - font.width(badge) - 10, y + 10,
                discovered ? 0x00FF88 : 0x777777, false);

        String elemA = def.getProperty("elementA", String.class);
        String elemB = def.getProperty("elementB", String.class);
        String pairText = formatDisplayName(elemA == null ? "?" : elemA)
                + " + " + formatDisplayName(elemB == null ? "?" : elemB);
        g.drawString(font, "Elements:", x + 10, y + 28, 0xFFFFFF, false);
        g.drawString(font, pairText, x + 16, y + 40, discovered ? 0xFFD700 : 0x999999, false);

        String desc = discovered && def.getDescriptionKey() != null
                ? def.getDescriptionKey()
                : "Trigger this elemental pairing in combat to record its response.";
        var lines = font.split(Component.literal(desc), Math.max(80, w - 24));
        int curY = y + 60;
        for (int i = 0; i < lines.size() && curY < y + h - 22; i++) {
            g.drawString(font, lines.get(i), x + 10, curY, discovered ? 0xCCCCCC : 0x666666, false);
            curY += 11;
        }
        g.drawString(font, clip("Counts toward Reaction Alchemist mastery.", w - 20),
                x + 10, y + h - 18, 0x555555, false);
    }

    /** Clip to the panel width the way the timeline clips its titles. */
    private String clip(String text, int maxWidth) {
        return font.width(text) > maxWidth
                ? font.plainSubstrByWidth(text, Math.max(40, maxWidth - 8)) + ".."
                : text;
    }

    private void renderChronicleTimeline(GuiGraphics g, int x, int y, int w, int h) {
        g.drawString(font, "CHRONICLE TIMELINE", x + 10, y + 10, 0xFFCC00, false);
        g.fill(x + 18, y + 26, x + 19, y + h - 10, 0xFF445577); // Timeline vertical line

        net.minecraft.nbt.CompoundTag cache = com.ember.duality.network.S2CSyncWorldMemoryPacket.ClientMemoryCache.getCache();
        net.minecraft.nbt.CompoundTag worldMemory = cache.getCompound("WorldMemory");
        net.minecraft.nbt.ListTag records = worldMemory.getList("ChronicleRecords", net.minecraft.nbt.Tag.TAG_COMPOUND);

        if (records.isEmpty()) {
            g.drawString(font, "No Chronicle entries recorded yet.", x + 28, y + 30, 0xAAAAAA, false);
            g.drawString(font, "Explore the world and slay bosses to forge history.", x + 28, y + 42, 0x666666, false);
            return;
        }

        for (int i = 0; i < records.size(); i++) {
            net.minecraft.nbt.CompoundTag rec = records.getCompound(i);
            String title = rec.getString("Title");
            String desc = rec.getString("Description");
            long time = rec.getLong("Time");
            long day = (time / 24000L) + 1;
            String dayStr = "Day " + day;

            int ey = y + 30 + i * 40 - scrollOffsetRight;
            if (ey < y + 24 || ey + 32 > y + h) continue;

            g.fill(x + 16, ey + 4, x + 21, ey + 9, 0xFF00FFCC); // Timeline node dot

            int titleMaxW = w - font.width(dayStr) - 40;
            String clippedTitle = font.plainSubstrByWidth(title, Math.max(40, titleMaxW));
            String clippedDesc = font.plainSubstrByWidth(desc, Math.max(40, w - 40));

            g.drawString(font, clippedTitle, x + 28, ey, 0xFFFFFF, false);
            g.drawString(font, clippedDesc, x + 28, ey + 10, 0xAAAAAA, false);
            g.drawString(font, dayStr, x + w - font.width(dayStr) - 10, ey, 0x6688AA, false);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int guiWidth = Math.min(width - 40, 420);
        int guiHeight = Math.min(height - 40, 260);
        int left = (width - guiWidth) / 2;
        int top = (height - guiHeight) / 2;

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
        int listTop = top + 54;
        int listWidth = 120;
        int listHeight = guiHeight - 64;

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
        if (delta > 0) {
            scrollOffsetLeft = Math.max(0, scrollOffsetLeft - 18);
            scrollOffsetRight = Math.max(0, scrollOffsetRight - 18);
        } else {
            scrollOffsetLeft += 18;
            scrollOffsetRight += 18;
        }
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
