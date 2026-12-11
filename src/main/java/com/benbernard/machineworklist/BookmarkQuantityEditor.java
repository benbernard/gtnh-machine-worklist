package com.benbernard.machineworklist;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Slot;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import codechicken.nei.BookmarkPanel;
import codechicken.nei.BookmarkPanel.BookmarkViewMode;
import codechicken.nei.ItemPanels;
import codechicken.nei.LayoutManager;
import codechicken.nei.NEIClientConfig;
import codechicken.nei.NEIClientUtils;
import codechicken.nei.Widget;
import codechicken.nei.bookmark.BookmarkGrid;
import codechicken.nei.bookmark.BookmarkGroup;
import codechicken.nei.bookmark.BookmarkItem;
import codechicken.nei.bookmark.BookmarkItem.BookmarkItemType;
import codechicken.nei.bookmark.BookmarksGridSlot;
import codechicken.nei.guihook.IContainerDrawHandler;
import codechicken.nei.recipe.Recipe.RecipeId;

final class BookmarkQuantityEditor extends Widget implements IContainerDrawHandler {

    static final int MAX_CRAFTS = 1_000_000;
    private static final int WIDTH = 182;
    private static final int TOP = 12;

    private GuiContainer container;
    private BookmarkGrid grid;
    private RecipeId recipe;
    private int groupId;
    private GuiTextField field;
    private boolean invalid;

    BookmarkQuantityEditor() {
        z = Integer.MAX_VALUE;
    }

    @Override
    public boolean contains(int mouseX, int mouseY) {
        return container != null && mouseX >= left() && mouseX < left() + WIDTH && mouseY >= TOP && mouseY < TOP + 54;
    }

    @Override
    public void onGuiClick(int mouseX, int mouseY) {
        if (container != null && !contains(mouseX, mouseY)) close();
    }

    @Override
    public boolean handleClick(int mouseX, int mouseY, int button) {
        field.mouseClicked(mouseX, mouseY, button);
        return true;
    }

    @Override
    public boolean handleClickExt(int mouseX, int mouseY, int button) {
        if (button != 2 || !NEIClientUtils.controlKey()
            || !NEIClientUtils.shiftKey()
            || NEIClientUtils.altKey()
            || !(Minecraft.getMinecraft().currentScreen instanceof GuiContainer)
            || NEIClientConfig.isBookmarkPanelHidden()) return false;

        GuiContainer gui = (GuiContainer) Minecraft.getMinecraft().currentScreen;
        BookmarkPanel panel = ItemPanels.bookmarkPanel;
        if (panel == null || LayoutManager.instance()
            .getWidgetUnderMouse(mouseX, mouseY) != panel
            || panel.inEditingState()
            || ItemPanels.itemPanel.draggedStack != null
            || CraftingSession.blocksInput(gui)
            || StationGridDump.blocksInput(gui)
            || gui.mc.thePlayer == null
            || gui.mc.thePlayer.inventory.getItemStack() != null) return false;

        BookmarksGridSlot slot = panel.getSlotMouseOver(mouseX, mouseY);
        if (slot == null || slot.getGroup().collapsed || slot.getType() != BookmarkItemType.RESULT) return false;

        RecipeId selected = slot.getRecipeId();
        BookmarkGroup group = slot.getGroup();
        // In TODO view, NEI routes a collapsed chain's visible output to its parent recipe.
        if (group.crafting != null && group.viewMode == BookmarkViewMode.TODO_LIST)
            selected = group.crafting.itemToRecipe.getOrDefault(slot.itemIndex, selected);
        if (selected == null) return false;

        BookmarkGrid selectedGrid = panel.getGrid();
        long crafts = currentCrafts(selectedGrid, slot.getGroupId(), selected);
        if (crafts < 0) return false;

        container = gui;
        grid = selectedGrid;
        recipe = selected;
        groupId = slot.getGroupId();
        field = new GuiTextField(gui.mc.fontRenderer, left() + 8, TOP + 20, WIDTH - 16, 16);
        field.setMaxStringLength(32);
        field.setCanLoseFocus(false);
        field.setFocused(true);
        field.setText(Long.toString(crafts));
        field.setSelectionPos(0);
        LayoutManager.setInputFocused(this);
        return true;
    }

    @Override
    public boolean handleKeyPress(int key, char character) {
        if (field == null) return false;
        if (key == Keyboard.KEY_ESCAPE) {
            close();
        } else if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
            int crafts = parseCrafts(field.getText());
            BookmarkPanel panel = ItemPanels.bookmarkPanel;
            if (panel == null || panel.getGrid() != grid) {
                close();
                return true;
            }
            invalid = !setCrafts(grid, groupId, recipe, crafts);
            if (!invalid) close();
        } else if (field.textboxKeyTyped(character, key)) {
            invalid = false;
        }
        return true;
    }

    @Override
    public void postRenderObjects(GuiContainer gui, int mouseX, int mouseY) {
        if (LayoutManager.instance() == null || NEIClientConfig.isHidden() || !NEIClientConfig.isEnabled()) return;
        // NEI rebuilds its widget sets when laying out a container each frame.
        LayoutManager.addWidget(this);
        if (gui != container) return;
        field.updateCursorCounter();
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT);
        try {
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_LIGHTING);
            int left = left();
            Gui.drawRect(left, TOP, left + WIDTH, TOP + 54, 0xff18202b);
            container.mc.fontRenderer.drawString("Bookmark crafts", left + 8, TOP + 7, 0xffffff);
            field.drawTextBox();
            container.mc.fontRenderer.drawString(
                invalid ? "Enter 1 to 1,000,000 crafts" : "Enter applies   Esc cancels",
                left + 8,
                TOP + 41,
                invalid ? 0xffa68b : 0xc5d0dc);
        } finally {
            GL11.glPopAttrib();
        }
    }

    @Override
    public void draw(int mouseX, int mouseY) {}

    @Override
    public void onPreDraw(GuiContainer gui) {}

    @Override
    public void renderObjects(GuiContainer gui, int mouseX, int mouseY) {}

    @Override
    public void renderSlotUnderlay(GuiContainer gui, Slot slot) {}

    @Override
    public void renderSlotOverlay(GuiContainer gui, Slot slot) {}

    private int left() {
        return (container.width - WIDTH) / 2;
    }

    void close() {
        if (LayoutManager.getInputFocused() == this) LayoutManager.setInputFocused(null);
        else loseFocus();
    }

    @Override
    public void loseFocus() {
        container = null;
        grid = null;
        recipe = null;
        field = null;
        invalid = false;
    }

    static int parseCrafts(String text) {
        if (!text.matches("[0-9]+")) return 0;
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException invalid) {
            return 0;
        }
    }

    private static long currentCrafts(BookmarkGrid grid, int groupId, RecipeId recipe) {
        long crafts = -1;
        for (int i = 0; i < grid.size(); i++) {
            BookmarkItem item = grid.getBookmarkItem(i);
            if (item.factor > 0 && item.equalsRecipe(recipe, groupId))
                crafts = crafts < 0 ? item.getMultiplier() : Math.min(crafts, item.getMultiplier());
        }
        return crafts;
    }

    static boolean setCrafts(BookmarkGrid grid, int groupId, RecipeId recipe, int crafts) {
        if (crafts < 1 || crafts > MAX_CRAFTS) return false;
        boolean found = false;
        for (int i = 0; i < grid.size(); i++) {
            BookmarkItem item = grid.getBookmarkItem(i);
            if (item.factor <= 0 || !item.equalsRecipe(recipe, groupId)) continue;
            if (item.factor > Long.MAX_VALUE / crafts || item.getFactor() > Integer.MAX_VALUE / crafts) return false;
            found = true;
        }
        if (!found) return false;

        // Match NEI's wheel edit, including all results and ingredients that scale with the recipe.
        for (int i = 0; i < grid.size(); i++) {
            BookmarkItem item = grid.getBookmarkItem(i);
            if (item.factor > 0 && item.equalsRecipe(recipe, groupId)) item.amount = item.factor * crafts;
        }
        grid.onItemsChanged();
        return true;
    }
}
