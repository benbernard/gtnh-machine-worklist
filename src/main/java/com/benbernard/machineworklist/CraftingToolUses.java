package com.benbernard.machineworklist;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import codechicken.nei.recipe.StackInfo;

/** Conservative physical-tool reuse budget for one bounded NEI bulk transfer. */
final class CraftingToolUses {

    private CraftingToolUses() {}

    static boolean canReturn(ItemStack stack) {
        try {
            return stack != null && stack.getMaxStackSize() == 1
                && stack.getItem()
                    .hasContainerItem(stack.copy());
        } catch (Throwable failure) {
            StackGuard.failed(stack, failure);
            return false;
        }
    }

    static boolean reusable(ItemStack stack) {
        if (!canReturn(stack)) return false;
        boolean paused = StackInfo.isPausedItemDamageSound();
        StackInfo.pauseItemDamageSound(true);
        try {
            ItemStack returned = next(stack);
            return returned == null || sameTool(stack, returned);
        } catch (Throwable failure) {
            StackGuard.failed(stack, failure);
            return false;
        } finally {
            StackInfo.pauseItemDamageSound(paused);
        }
    }

    static boolean sameIdentity(ItemStack first, ItemStack second) {
        try {
            return sameTool(first, second) && java.util.Objects.equals(identityTag(first), identityTag(second));
        } catch (Throwable failure) {
            StackGuard.failed(first, failure);
            return false;
        }
    }

    private static NBTTagCompound identityTag(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null || !tag.hasKey("GT.ToolStats", 10)) return tag;
        tag = (NBTTagCompound) tag.copy();
        tag.getCompoundTag("GT.ToolStats")
            .removeTag("Damage");
        return tag;
    }

    static boolean sameTool(ItemStack original, ItemStack other) {
        try {
            return original.getItem() == other.getItem()
                && (!original.getHasSubtypes() || original.getItemDamage() == other.getItemDamage());
        } catch (Throwable failure) {
            StackGuard.failed(original, failure);
            return false;
        }
    }

    private static ItemStack next(ItemStack original) {
        return original.getItem()
            .getContainerItem(original.copy());
    }

    static boolean matchesReturn(ItemStack original, ItemStack actual, int uses) {
        return actual != null && StackGuard.equal(returnedAfter(original, uses), actual);
    }

    static ItemStack returnedAfter(ItemStack original, int uses) {
        if (!canReturn(original) || uses < 0) return null;
        boolean paused = StackInfo.isPausedItemDamageSound();
        StackInfo.pauseItemDamageSound(true);
        try {
            ItemStack current = original.copy();
            for (int i = 0; i < uses; i++) {
                current = next(current);
                if (current == null || !sameTool(original, current)
                    || current.stackSize <= 0
                    || current.isItemStackDamageable() && current.getItemDamage() > current.getMaxDamage()) return null;
            }
            return current;
        } catch (Throwable failure) {
            StackGuard.failed(original, failure);
            return null;
        } finally {
            StackInfo.pauseItemDamageSound(paused);
        }
    }

    static int available(ItemStack original) {
        if (!canReturn(original)) return 0;
        boolean paused = StackInfo.isPausedItemDamageSound();
        StackInfo.pauseItemDamageSound(true);
        try {
            ItemStack current = original.copy();
            current.stackSize = 1;
            for (int uses = 1; uses <= CraftingBurst.MAX_BATCHES; uses++) {
                ItemStack returned = next(current);
                if (returned == null || returned.stackSize <= 0
                    || returned.isItemStackDamageable() && returned.getItemDamage() > returned.getMaxDamage())
                    return uses;
                if (!sameTool(original, returned)) {
                    // A filled bucket becoming an empty bucket is consumption, not tool reuse.
                    return uses == 1 ? 0 : uses;
                }
                current = returned.copy();
            }
            return CraftingBurst.MAX_BATCHES;
        } catch (Throwable failure) {
            StackGuard.failed(original, failure);
            return 0;
        } finally {
            StackInfo.pauseItemDamageSound(paused);
        }
    }
}
