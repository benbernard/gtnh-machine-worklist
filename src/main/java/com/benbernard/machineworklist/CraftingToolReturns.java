package com.benbernard.machineworklist;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

/** Records source-to-grid moves while NEI fills, rather than inferring origins after crafting. */
final class CraftingToolReturns {

    enum Result {
        RETURNED,
        KEPT_IN_PLAYER,
        STOPPED
    }

    private final List<Slot> slots;
    private final Map<Slot, ItemStack> before = new LinkedHashMap<>();
    private final Map<Slot, Origin> origins = new LinkedHashMap<>();
    private final Map<Slot, ItemStack> gridBefore = new LinkedHashMap<>();
    private Slot source;
    private ItemStack sourceBefore;
    private Result result = Result.RETURNED;

    private static final class Origin {

        final Slot source;
        final ItemStack stack;

        Origin(Slot source, ItemStack stack) {
            this.source = source;
            this.stack = stack;
        }
    }

    CraftingToolReturns(List<Slot> slots) {
        this.slots = slots;
    }

    static CraftingToolReturns capture(GuiContainer gui) {
        // Recipe representatives can be disposable ore-equivalent tools. Inspect physical supplies.
        List<Slot> physical = physicalSlots(gui.inventorySlots, CraftingInventory.backpack(gui));
        if (physical.stream()
            .noneMatch(slot -> CraftingToolUses.canReturn(slot.getStack()))) return null;
        return new CraftingToolReturns(physical);
    }

    static List<Slot> physicalSlots(net.minecraft.inventory.Container container, boolean backpack) {
        List<Slot> physical = new ArrayList<>();
        for (Slot slot : container.inventorySlots) {
            if (backpack) {
                // The derived matrix and result are previews, not extra copies of returned tools.
                if (slot.slotNumber < 36
                    || BackpackLayout.storage(slot.slotNumber) && !BackpackLayout.craftingStorage(slot.slotNumber))
                    physical.add(slot);
            } else if (!(slot instanceof net.minecraft.inventory.SlotCrafting)
                && !(slot.inventory instanceof net.minecraft.inventory.InventoryCrafting)
                && !(slot.inventory instanceof net.minecraft.inventory.InventoryCraftResult)) physical.add(slot);
        }
        return physical;
    }

    void beginFill(Set<Slot> grid) {
        before.clear();
        for (Slot slot : slots) before.put(slot, copy(slot.getStack()));
        gridBefore.clear();
        for (Slot slot : grid) gridBefore.put(slot, copy(slot.getStack()));
    }

    /** NEI visits one source at a time; all of that source's clicks finish before the next visit. */
    void movingFrom(Slot next) {
        filled();
        if (!CraftingToolUses.canReturn(next.getStack())) return;
        source = next;
        sourceBefore = copy(next.getStack());
        for (Slot slot : gridBefore.keySet()) gridBefore.put(slot, copy(slot.getStack()));
    }

    void filled() {
        if (source == null) return;
        if (CraftingToolUses.canReturn(sourceBefore) && source.getStack() == null) {
            Slot destination = null;
            for (Map.Entry<Slot, ItemStack> entry : gridBefore.entrySet()) {
                if (entry.getValue() == null && ItemStack.areItemStacksEqual(
                    sourceBefore,
                    entry.getKey()
                        .getStack())) {
                    if (destination != null) {
                        destination = null;
                        break;
                    }
                    destination = entry.getKey();
                }
            }
            if (destination != null) origins.put(destination, new Origin(source, sourceBefore));
            else result = Result.KEPT_IN_PLAYER;
        }
        source = null;
        sourceBefore = null;
    }

    Result restore(CraftingSpace.Transfer transfer, int batches) {
        filled();
        if (result == Result.STOPPED) return result;
        if (!transfer.active()) return Result.KEPT_IN_PLAYER;
        List<Slot> claimed = new ArrayList<>();
        for (Map.Entry<Slot, Origin> entry : origins.entrySet()) {
            Origin origin = entry.getValue();
            // This is the exact batch count returned by NEI's fill, not an upper wear range.
            // Overlapping wear ranges can otherwise swap two tools with different starting damage.
            ItemStack expected = CraftingToolUses.returnedAfter(origin.stack, batches);
            if (expected == null) continue; // exhausted or consumed tool
            Slot returned = null;
            if (!claimed.contains(origin.source) && ItemStack.areItemStacksEqual(expected, origin.source.getStack()))
                returned = origin.source;
            // A tool which stays in its crafting slot has an exact recorded location.
            if (returned == null && ItemStack.areItemStacksEqual(
                expected,
                entry.getKey()
                    .getStack()))
                returned = entry.getKey();
            if (returned == null) for (Slot slot : slots) {
                // Equal returned tools are a multiset: claim each new physical stack only once.
                // Unmoved player tools are excluded, even if their material and wear match.
                if (!claimed.contains(slot) && !ItemStack.areItemStacksEqual(before.get(slot), slot.getStack())
                    && ItemStack.areItemStacksEqual(expected, slot.getStack())) {
                    returned = slot;
                    break;
                }
            }
            if (returned == null) {
                result = Result.KEPT_IN_PLAYER;
                continue;
            }
            claimed.add(returned);
            if (returned == origin.source) continue;
            ItemStack stack = returned.getStack();
            Slot target = origin.source;
            if (target.getHasStack() || !target.canTakeStack(transfer.player())
                || !target.isItemValid(stack)
                || target.getSlotStackLimit() < stack.stackSize) {
                result = Result.KEPT_IN_PLAYER;
                continue;
            }
            CraftingSpace.Plan plan = new CraftingSpace.Plan();
            CraftingSpace.Move move = new CraftingSpace.Move(returned, stack);
            move.placements.add(new CraftingSpace.Placement(target, null, stack.stackSize));
            plan.moves.add(move);
            if (!plan.execute(transfer)) return result = Result.STOPPED;
            claimed.add(target);
        }
        origins.clear();
        return result;
    }

    private static ItemStack copy(ItemStack stack) {
        return stack == null ? null : stack.copy();
    }
}
