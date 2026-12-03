package com.benbernard.machineworklist;

import java.security.MessageDigest;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ContainerPlayer;
import net.minecraft.inventory.ContainerWorkbench;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

/** Only server container operations create/move items. Request hashes are comparisons, not authority. */
final class ServerCraftingExecutor {

    static boolean supported(Container window) {
        if (window == null || window.inventorySlots.isEmpty()
            || window.inventorySlots.size() > CraftingProtocol.MAX_SLOTS) return false;
        Class<?> type = window.getClass();
        return type == ContainerPlayer.class || type == ContainerWorkbench.class
            || type.getName()
                .equals("tconstruct.tools.inventory.CraftingStationContainer")
            || type.getName()
                .equals("com.darkona.adventurebackpack.inventory.ContainerBackpack")
                && window.inventorySlots.size() == 100;
    }

    static boolean permitted(EntityPlayerMP player, Container window) {
        return player != null && !player.isDead
            && player.getHealth() > 0
            && player.openContainer == window
            && supported(window)
            && window.canInteractWith(player)
            && window.isPlayerNotUsingContainer(player);
    }

    static CraftingProtocol.Response execute(EntityPlayerMP player, Container window,
        CraftingProtocol.Request request) {
        CraftingProtocol.Response response = new CraftingProtocol.Response();
        response.session = request.session;
        response.token = request.token;
        response.nonce = request.nonce;
        response.window = request.window;
        response.status = CraftingProtocol.REFUSED;
        if (permitted(player, window) && window.windowId == request.window
            && window.inventorySlots.size() == request.slots) {
            if (request.repair) return snapshot(player, window, response);
            boolean valid = request.clicks.size() >= 1 && request.clicks.size() <= CraftingProtocol.MAX_CLICKS
                && request.before != null
                && request.before.length == InventoryFingerprint.LENGTH
                && request.after != null
                && request.after.length == InventoryFingerprint.LENGTH
                && MessageDigest
                    .isEqual(request.before, InventoryFingerprint.window(window, player.inventory.getItemStack()));
            for (CraftingProtocol.Click click : request.clicks) valid &= click.allowed(request.slots);
            if (valid) {
                player.func_143004_u();
                long deadline = System.nanoTime() + 50_000_000L;
                boolean matched = true;
                try {
                    for (CraftingProtocol.Click click : request.clicks) {
                        if (!permitted(player, window) || System.nanoTime() > deadline) break;
                        Slot slot = window.getSlot(click.slot);
                        if (slot.getHasStack() && !slot.canTakeStack(player)) break;
                        ItemStack result = window.slotClick(click.slot, click.button, click.mode, player);
                        response.executed++;
                        if (!MessageDigest.isEqual(click.expected, InventoryFingerprint.item(result))) {
                            matched = false;
                            break;
                        }
                    }
                    if (matched && response.executed == request.clicks.size()
                        && permitted(player, window)
                        && MessageDigest.isEqual(
                            request.after,
                            InventoryFingerprint.window(window, player.inventory.getItemStack())))
                        response.status = CraftingProtocol.OK;
                } catch (RuntimeException refused) {
                    // Modded slot logic can fail after a partial transfer: never roll back recipe side effects.
                    response.status = CraftingProtocol.REFUSED;
                } finally {
                    window.detectAndSendChanges();
                }
            }
        }
        if (player.openContainer != window) {
            response.status = CraftingProtocol.RETIRED;
            response.contents = new ItemStack[0];
            return response;
        }
        return snapshot(player, window, response);
    }

    static CraftingProtocol.Response snapshot(EntityPlayerMP player, Container window,
        CraftingProtocol.Response response) {
        if (window == null || window.inventorySlots.size() > CraftingProtocol.MAX_SLOTS) {
            response.status = CraftingProtocol.RETIRED;
            response.contents = new ItemStack[0];
            return response;
        }
        response.contents = new ItemStack[window.inventorySlots.size()];
        for (int i = 0; i < response.contents.length; i++) {
            ItemStack stack = window.getSlot(i)
                .getStack();
            response.contents[i] = stack == null ? null : stack.copy();
        }
        ItemStack cursor = player.inventory.getItemStack();
        response.cursor = cursor == null ? null : cursor.copy();
        return response;
    }

    private ServerCraftingExecutor() {}
}
