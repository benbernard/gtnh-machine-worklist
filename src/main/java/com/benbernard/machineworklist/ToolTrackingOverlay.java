package com.benbernard.machineworklist;

import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Slot;

import codechicken.nei.recipe.DefaultOverlayHandler;
import codechicken.nei.recipe.IRecipeHandler;

/** Observe NEI's sequential source visits without replacing its ingredient assignment or clicks. */
class ToolTrackingOverlay extends DefaultOverlayHandler {

    private final CraftingToolReturns tools;
    private boolean filling;
    private int batches;

    ToolTrackingOverlay(int x, int y, CraftingToolReturns tools) {
        super(x, y);
        this.tools = tools;
    }

    @Override
    public int transferRecipe(GuiContainer gui, IRecipeHandler handler, int recipe, int count) {
        try {
            return batches = super.transferRecipe(gui, handler, recipe, count);
        } finally {
            if (tools != null) tools.filled();
            filling = false;
        }
    }

    @Override
    public boolean canMoveFrom(Slot slot, GuiContainer gui) {
        observeSource(slot);
        return super.canMoveFrom(slot, gui);
    }

    protected final void observeSource(Slot slot) {
        if (filling && tools != null) tools.movingFrom(slot);
    }

    @Override
    protected boolean clearIngredients(GuiContainer gui, IRecipeHandler handler) {
        if (tools != null && tools.restore(CraftingSpace.transfer(gui), batches) == CraftingToolReturns.Result.STOPPED)
            return false;
        boolean cleared = super.clearIngredients(gui, handler);
        if (cleared && tools != null) tools.beginFill(getCraftMatrixSlots(gui, handler));
        filling = cleared;
        return cleared;
    }
}
