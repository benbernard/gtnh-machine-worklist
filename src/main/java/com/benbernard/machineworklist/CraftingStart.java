package com.benbernard.machineworklist;

import net.minecraft.item.ItemStack;

import codechicken.nei.recipe.Recipe.RecipeId;

/** One activation's freshly calculated selection; physical readiness is still checked by the session. */
final class CraftingStart {

    private WorklistPlan.Step selected;
    private final ItemStack[] inventory;

    CraftingStart(WorklistPlan.Step selected, ItemStack[] inventory) {
        this.selected = selected;
        this.inventory = new ItemStack[inventory.length];
        for (int i = 0; i < inventory.length; i++)
            this.inventory[i] = inventory[i] == null ? null : inventory[i].copy();
    }

    WorklistPlan.Step take(RecipeId recipe, ItemStack[] current) {
        WorklistPlan.Step result = selected;
        selected = null;
        if (result == null || !result.id.equals(recipe) || current.length != inventory.length) return null;
        for (int i = 0; i < current.length; i++)
            if (!ItemStack.areItemStacksEqual(current[i], inventory[i])) return null;
        return result;
    }
}
