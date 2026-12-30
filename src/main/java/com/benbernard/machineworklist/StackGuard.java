package com.benbernard.machineworklist;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Supplier;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/** Shared by client and common code. Diagnostics must never format a mod's stack, NBT or exception. */
final class StackGuard {

    private static final Set<String> reported = new LinkedHashSet<>();

    private StackGuard() {}

    static <T> T read(ItemStack stack, Supplier<T> provider, T fallback) {
        try {
            return provider.get();
        } catch (Throwable failure) {
            failed(stack, failure);
            return fallback;
        }
    }

    static String message(Throwable failure) {
        return read(null, failure::getMessage, "Item information unavailable");
    }

    static void failed(ItemStack stack, Throwable failure) {
        try {
            String id = stack == null ? failure.getClass()
                .getName() + " at "
                + failure.getStackTrace()[0] : identity(stack);
            if (stack != null && "?".equals(id)) id = "unknown item #" + System.identityHashCode(stack.getItem());
            failedOnce(id, failure);
        } catch (Throwable ignored) {
            // Reporting a broken provider is best effort, including during bootstrap.
        }
    }

    /** One warning for each name, for a caller whose stack changes damage as it is used. */
    static void failedOnce(String id, Throwable failure) {
        try {
            synchronized (reported) {
                if (!reported.add(id)) return;
                if (reported.size() > 1024) reported.remove(
                    reported.iterator()
                        .next());
            }
            org.apache.logging.log4j.LogManager.getLogger("MachineWorklist")
                .warn(
                    "Ignoring failed provider for {} ({})",
                    id,
                    failure.getClass()
                        .getName());
        } catch (Throwable ignored) {}
    }

    // Independent of read(): even damage and registry lookup can fail during error reporting.
    private static String identity(ItemStack stack) {
        try {
            String name = Item.itemRegistry.getNameForObject(stack.getItem());
            if (name != null && !name.isEmpty()) return name + ":" + stack.getItemDamage();
        } catch (Throwable ignored) {}
        return "?";
    }

    static String name(ItemStack stack) {
        if (stack == null) return "?";
        String name = read(stack, stack::getDisplayName, null);
        if (name == null || name.trim()
            .isEmpty()) name = read(stack, stack::getUnlocalizedName, null);
        return name == null || name.trim()
            .isEmpty() ? identity(stack) : name;
    }

    static int limit(ItemStack stack) {
        return read(stack, stack::getMaxStackSize, 0);
    }

    static int damage(ItemStack stack) {
        return read(stack, stack::getItemDamage, -1);
    }

    static ItemStack copy(ItemStack stack) {
        return stack == null ? null : read(stack, stack::copy, null);
    }

    // A failed copy must never look like free inventory space or an empty cursor.
    static ItemStack requiredCopy(ItemStack stack) {
        ItemStack result = copy(stack);
        if (stack != null && result == null) throw new IllegalStateException("Cannot inspect this item safely");
        return result;
    }

    static boolean matches(ItemStack a, ItemStack b) {
        return a != null && b != null
            && read(a, () -> a.isItemEqual(b) && ItemStack.areItemStackTagsEqual(a, b), false);
    }

    static boolean equal(ItemStack a, ItemStack b) {
        return read(a != null ? a : b, () -> ItemStack.areItemStacksEqual(a, b), false);
    }
}
