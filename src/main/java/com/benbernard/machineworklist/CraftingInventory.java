package com.benbernard.machineworklist;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.inventory.Slot;
import net.minecraft.inventory.SlotCrafting;
import net.minecraft.item.ItemStack;

/** Optional integration with the exact pack version; no backpack dependency on other clients. */
final class CraftingInventory {

    static boolean fits(codechicken.nei.recipe.RecipeHandlerRef handler, GuiContainer gui) {
        if (station(gui))
            return handler.getOverlayHandler(gui) != null && new StationCraftingOverlay(gui.inventorySlots)
                .canFillCraftingGrid(gui, handler.handler, handler.recipeIndex);
        if (!backpack(gui)) return handler.canFillCraftingGrid(gui);
        return handler.getOverlayHandler(gui) != null
            && new BackpackCraftingOverlay().canFillCraftingGrid(gui, handler.handler, handler.recipeIndex);
    }

    static boolean canCraft(codechicken.nei.recipe.RecipeHandlerRef handler, GuiContainer gui) {
        if (station(gui)) return handler.getOverlayHandler(gui) != null
            && new StationCraftingOverlay(gui.inventorySlots).canCraft(gui, handler.handler, handler.recipeIndex);
        if (!backpack(gui)) return handler.canCraft(gui);
        return handler.getOverlayHandler(gui) != null
            && new BackpackCraftingOverlay().canCraft(gui, handler.handler, handler.recipeIndex);
    }

    static boolean craft(codechicken.nei.recipe.RecipeHandlerRef handler, GuiContainer gui, int batches,
        CraftingToolReturns tools) {
        Minecraft mc = Minecraft.getMinecraft();
        if (batches < 1 || batches > CraftingBurst.MAX_BATCHES
            || handler == null
            || mc.currentScreen != gui
            || !usableFrom(gui, mc.currentScreen, mc.thePlayer)) return false;
        if (station(gui))
            return handler.getOverlayHandler(gui) != null && new StationCraftingOverlay(gui.inventorySlots, tools)
                .craft(gui, handler.handler, handler.recipeIndex, batches);
        if (!backpack(gui)) {
            codechicken.nei.api.IOverlayHandler overlay = handler.getOverlayHandler(gui);
            if (overlay != null && overlay.getClass() == codechicken.nei.recipe.DefaultOverlayHandler.class) {
                codechicken.nei.recipe.DefaultOverlayHandler original = (codechicken.nei.recipe.DefaultOverlayHandler) overlay;
                return new ToolTrackingOverlay(original.offsetx, original.offsety, tools)
                    .craft(gui, handler.handler, handler.recipeIndex, batches);
            }
            return handler.craft(gui, batches);
        }
        return handler.getOverlayHandler(gui) != null
            && new BackpackCraftingOverlay(tools).craft(gui, handler.handler, handler.recipeIndex, batches);
    }

    static boolean backpack(GuiScreen screen) {
        Minecraft mc = Minecraft.getMinecraft();
        return mc.thePlayer != null && backpack(screen, mc.thePlayer.openContainer);
    }

    static boolean backpack(GuiScreen screen, Container active) {
        GuiContainer gui = activeGui(screen, active);
        return gui != null && gui.inventorySlots.getClass()
            .getName()
            .equals("com.darkona.adventurebackpack.inventory.ContainerBackpack")
            && gui.inventorySlots.inventorySlots.size() == 100;
    }

    /** Only unwrap an NEI recipe view while its original container is still active. */
    static GuiContainer activeGui(GuiScreen screen, Container active) {
        if (screen instanceof codechicken.nei.recipe.GuiRecipe)
            screen = ((codechicken.nei.recipe.GuiRecipe<?>) screen).firstGui;
        if (!(screen instanceof GuiContainer)) return null;
        GuiContainer gui = (GuiContainer) screen;
        return active != null && gui.inventorySlots == active ? gui : null;
    }

    /** A remembered GUI is not authority to reopen its container or use a hidden backpack. */
    static boolean usableFrom(GuiContainer gui, GuiScreen screen, net.minecraft.entity.player.EntityPlayer player) {
        if (gui == null || player == null
            || player.isDead
            || gui instanceof codechicken.nei.recipe.GuiRecipe
            || gui.inventorySlots != player.openContainer) return false;
        if (gui instanceof net.minecraft.client.gui.inventory.GuiInventory
            && gui.inventorySlots != player.inventoryContainer) return false;
        return screen == gui || screen instanceof WorklistGui && ((WorklistGui) screen).rootContainer() == gui;
    }

    static boolean station(GuiContainer gui) {
        return gui.inventorySlots.getClass()
            .getName()
            .equals("tconstruct.tools.inventory.CraftingStationContainer");
    }

    static String context(GuiScreen screen) {
        Minecraft mc = Minecraft.getMinecraft();
        GuiContainer gui = mc.thePlayer == null ? null : activeGui(screen, mc.thePlayer.openContainer);
        if (gui == null) return "Grid closed; reopen your table";
        if (backpack(gui)) return "Backpack 3x3 / Inventory + open backpack";
        if (station(gui)) return "Tinkers' station 3x3 / Inventory + attached storage";
        if (gui instanceof net.minecraft.client.gui.inventory.GuiInventory) return "Player 2x2 / Inventory + hotbar";
        if (gui instanceof net.minecraft.client.gui.inventory.GuiCrafting) return "Table 3x3 / Inventory + hotbar";
        return "Current container / Inventory + hotbar";
    }

    static ItemStack[] snapshot(GuiScreen screen) {
        List<ItemStack> stock = new ArrayList<>();
        for (ItemStack item : Minecraft.getMinecraft().thePlayer.inventory.mainInventory)
            stock.add(StackGuard.copy(item));
        GuiContainer gui = activeGui(screen, Minecraft.getMinecraft().thePlayer.openContainer);
        if (gui != null && (backpack(gui) || station(gui)))
            appendStorage(stock, ContainerStorage.slots(gui.inventorySlots, backpack(gui)), gui.mc.thePlayer);
        return stock.toArray(new ItemStack[0]);
    }

    static void appendStorage(List<ItemStack> stock, List<Slot> slots,
        net.minecraft.entity.player.EntityPlayer player) {
        for (Slot slot : slots) {
            ItemStack item = StackGuard.read(null, slot::getStack, null);
            stock.add(
                item == null || !StackGuard.read(item, () -> slot.canTakeStack(player), false) ? null
                    : StackGuard.copy(item));
        }
    }

    static boolean occupiedCraftingSlot(GuiContainer gui, Slot slot) {
        return occupiedCraftingSlot(gui, slot, Minecraft.getMinecraft().thePlayer.openContainer);
    }

    static boolean occupiedCraftingSlot(GuiContainer gui, Slot slot, Container active) {
        if (backpack(gui, active)) {
            return (BackpackLayout.craftingStorage(slot.slotNumber) || slot.slotNumber >= 90) && slot.getHasStack();
        }
        return occupiedGridSlot(slot);
    }

    static boolean occupiedGridSlot(Slot slot) {
        return (slot instanceof SlotCrafting || slot.inventory instanceof InventoryCrafting) && slot.getHasStack();
    }

    private CraftingInventory() {}
}
