package com.benbernard.machineworklist;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetworkManager;
import net.minecraft.util.ChatComponentText;

import codechicken.nei.NEIClientConfig;
import codechicken.nei.recipe.AutoCraftingManager;

/** Replace the normal Crafting Tweaks Clear button while a Tinkers' station has open storage. */
final class StationGridDump {

    private static final int PLACEMENTS_PER_TRANSFER = 16;
    private static StationGridDump active;

    private final GuiContainer gui;
    private final EntityClientPlayerMP player;
    private final NetworkManager network;
    private final CraftingTransactions transactions;
    private ItemStack[] expected;
    private int ticks;
    private boolean failedPrediction;
    private boolean transferPending;

    private StationGridDump(GuiContainer gui, EntityClientPlayerMP player) {
        this.gui = gui;
        this.player = player;
        network = player.sendQueue.getNetworkManager();
        transactions = new CraftingTransactions(network, gui.inventorySlots);
    }

    private static boolean isClearButton(GuiButton button) {
        if (!button.getClass()
            .getName()
            .equals("net.blay09.mods.craftingtweaks.client.GuiTweakButton")) return false;
        try {
            Object option = button.getClass()
                .getMethod("getTweakOption")
                .invoke(button);
            return option instanceof Enum<?> && ((Enum<?>) option).name()
                .equals("Clear");
        } catch (ReflectiveOperationException failure) {
            return false;
        }
    }

    static boolean clear(GuiContainer gui, GuiButton button) {
        if (!CraftingInventory.station(gui) || !isClearButton(button)) return false;
        if (blocksInput(gui) || CraftingSession.blocksInput(gui)) return true;
        if (!Boolean.parseBoolean(System.getProperty("machineworklist.stationDumpToStorage", "true"))
            || GuiScreen.isShiftKeyDown()
            || !NEIClientConfig.hasSMPCounterPart()
            || ContainerStorage.outputSlots(gui.inventorySlots, false)
                .isEmpty())
            return false;
        Minecraft mc = Minecraft.getMinecraft();
        EntityClientPlayerMP player = mc.thePlayer;
        if (!CraftingInventory.usableFrom(gui, mc.currentScreen, player) || player.inventory.getItemStack() != null
            || player.getHealth() <= 0
            || active != null
            || CraftingSession.running()
            || AutoCraftingManager.processing()) return true;
        button.func_146113_a(mc.getSoundHandler());
        try {
            active = new StationGridDump(gui, player);
            active.transactions.begin();
            active.transactions.seal();
        } catch (RuntimeException failure) {
            if (active != null) active.finish("Could not synchronize the crafting station.");
            else player.addChatMessage(new ChatComponentText("Could not synchronize the crafting station."));
        }
        return true;
    }

    static boolean blocksInput(GuiContainer gui) {
        return active != null && active.gui == gui;
    }

    static boolean blocksClosing(GuiContainer gui) {
        return blocksInput(gui) && active.transferPending;
    }

    static void tick() {
        if (active == null) return;
        try {
            active.advance();
        } catch (RuntimeException failure) {
            active.finish("Clearing stopped. Check the station and cursor before retrying.");
        }
    }

    private void advance() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer != player || mc.getNetHandler() == null
            || mc.getNetHandler()
                .getNetworkManager() != network
            || mc.currentScreen != gui
            || player.openContainer != gui.inventorySlots
            || player.isDead
            || player.getHealth() <= 0) {
            finish(null);
            return;
        }
        if (transactions.rejected()) {
            finish("The station inventory changed during clearing. Check the grid and cursor before retrying.");
            return;
        }
        if (!transactions.ready()) {
            if (++ticks == CraftingTransactions.MAX_TICKS) {
                if (transferPending) player.addChatMessage(
                    new ChatComponentText("Waiting for the server to confirm the station inventory and cursor."));
                else finish("The server has not refreshed the station. Check the grid and cursor before retrying.");
            }
            return;
        }
        transferPending = false;
        if (failedPrediction || expected != null && !CraftingSession.matchesWindow(gui.inventorySlots, expected)
            || player.inventory.getItemStack() != null
            || AutoCraftingManager.processing()) {
            finish("The station inventory changed during clearing. Check the grid and cursor before retrying.");
            return;
        }
        CraftingSpace.Plan plan = CraftingSpace.planGridDump(gui.inventorySlots, player, PLACEMENTS_PER_TRANSFER);
        if (plan.moves.isEmpty()) {
            for (Slot slot : gui.inventorySlots.inventorySlots)
                if (slot.inventory instanceof InventoryCrafting && slot.getHasStack()) {
                    finish("Some items remain in the grid. Free space in storage or your inventory.");
                    return;
                }
            finish(null);
            return;
        }
        transactions.begin();
        transferPending = true;
        ticks = 0;
        try {
            failedPrediction = !CraftingSpace.execute(plan, gui);
            expected = CraftingSession.windowContents(gui.inventorySlots);
        } catch (RuntimeException failure) {
            // An exception can follow a submitted click. Wait for the server before unlocking the grid.
            failedPrediction = true;
        } finally {
            transactions.sealOrderedTransfer();
        }
    }

    private void finish(String message) {
        active = null;
        transactions.close();
        if (message != null && Minecraft.getMinecraft().thePlayer == player)
            player.addChatMessage(new ChatComponentText(message));
    }
}
