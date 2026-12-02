package com.benbernard.machineworklist;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import codechicken.nei.bookmark.BookmarkItem;

/** Returns observed reusable tools without taking an indistinguishable tool from player stock. */
final class CraftingToolReturns {

    private final List<Slot> storage;
    private final Map<Slot, ItemStack> before;
    private final List<Slot> tools;

    enum Result {
        RETURNED,
        KEPT_IN_PLAYER,
        STOPPED
    }

    private CraftingToolReturns(List<Slot> storage, Map<Slot, ItemStack> before, List<Slot> tools) {
        this.storage = storage;
        this.before = before;
        this.tools = tools;
    }

    static CraftingToolReturns capture(GuiContainer gui, WorklistPlan.Step step) {
        boolean backpack = CraftingInventory.backpack(gui);
        if (!backpack && !CraftingInventory.station(gui)) return null;
        EntityPlayer player = gui.mc.thePlayer;
        List<Slot> storage = ContainerStorage.outputSlots(gui.inventorySlots, backpack);
        List<Slot> playerSlots = new ArrayList<>();
        boolean[] seen = new boolean[36];
        for (Slot slot : gui.inventorySlots.inventorySlots) {
            int index = slot.getSlotIndex();
            if (slot.inventory == player.inventory && index >= 0 && index < seen.length && !seen[index]) {
                seen[index] = true;
                playerSlots.add(slot);
            }
        }
        return capture(playerSlots, storage, player, stack -> {
            BookmarkItem supply = BookmarkItem.of(0, stack.copy());
            return step.inputs.stream()
                .anyMatch(input -> WorklistPlan.matchesInput(input, supply));
        });
    }

    static CraftingToolReturns capture(List<Slot> playerSlots, List<Slot> storage, EntityPlayer player,
        Predicate<ItemStack> ingredient) {
        List<Slot> tools = new ArrayList<>();
        for (Slot slot : storage) if (matches(slot, player, ingredient)) tools.add(slot);
        if (tools.isEmpty()) return null;
        Map<Slot, ItemStack> before = new LinkedHashMap<>();
        for (Slot slot : storage) before.put(slot, copy(slot.getStack()));
        for (Slot slot : playerSlots) {
            before.put(slot, copy(slot.getStack()));
            if (matches(slot, player, ingredient)) tools.add(slot);
        }
        return new CraftingToolReturns(storage, before, tools);
    }

    private static boolean matches(Slot slot, EntityPlayer player, Predicate<ItemStack> ingredient) {
        ItemStack stack = slot.getStack();
        return CraftingToolUses.canReturn(stack) && slot.canTakeStack(player) && ingredient.test(stack);
    }

    Result restore(CraftingSpace.Transfer transfer, int batches) {
        if (!transfer.active()) return Result.KEPT_IN_PLAYER;
        Result result = Result.RETURNED;
        for (Slot source : tools) {
            if (!storage.contains(source) || !changed(source)) continue;
            ItemStack original = before.get(source);
            if (CraftingToolUses.matchesReturn(original, source.getStack(), batches)) continue;
            Slot returned = null;
            for (Slot slot : before.keySet()) {
                if (!storage.contains(slot) && changed(slot)
                    && CraftingToolUses.matchesReturn(original, slot.getStack(), batches)) {
                    if (returned != null || hasOtherOrigin(source, slot.getStack(), batches)) {
                        returned = null;
                        result = Result.KEPT_IN_PLAYER;
                        break;
                    }
                    returned = slot;
                }
            }
            if (returned == null) continue;
            Slot destination = destination(source, returned.getStack(), transfer.player());
            if (destination == null) {
                result = Result.KEPT_IN_PLAYER;
                continue;
            }
            CraftingSpace.Plan plan = new CraftingSpace.Plan();
            CraftingSpace.Move move = new CraftingSpace.Move(returned, returned.getStack());
            move.placements.add(new CraftingSpace.Placement(destination, null, returned.getStack().stackSize));
            plan.moves.add(move);
            if (!plan.execute(transfer)) return Result.STOPPED;
        }
        return result;
    }

    private boolean hasOtherOrigin(Slot source, ItemStack stack, int batches) {
        for (Slot other : tools)
            if (other != source && changed(other) && CraftingToolUses.matchesReturn(before.get(other), stack, batches))
                return true;
        return false;
    }

    private Slot destination(Slot source, ItemStack item, EntityPlayer player) {
        if (accepts(source, item, player)) return source;
        for (Slot slot : storage) if (accepts(slot, item, player)) return slot;
        return null;
    }

    private static boolean accepts(Slot slot, ItemStack item, EntityPlayer player) {
        return !slot.getHasStack() && slot.canTakeStack(player)
            && slot.isItemValid(item)
            && slot.getSlotStackLimit() >= item.stackSize;
    }

    private boolean changed(Slot slot) {
        return !ItemStack.areItemStacksEqual(before.get(slot), slot.getStack());
    }

    private static ItemStack copy(ItemStack stack) {
        return stack == null ? null : stack.copy();
    }
}
