package com.benbernard.machineworklist;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

/** Ammunition carried outside the Baubles slots. The client already receives inventory updates. */
final class EquipmentReadout {

    static final class Carried {

        final String key, name;
        final int count;
        final Integer capacity;

        Carried(String key, String name, int count, Integer capacity) {
            this.key = key;
            this.name = name;
            this.count = count;
            this.capacity = capacity;
        }
    }

    private static final int TICKS = 10;
    private static Set<String> icons = new HashSet<>();
    private static List<Carried> shown;
    private static int waited;

    private static boolean looked;
    private static Class<?> ammo;
    private static Method count, capacity;

    private EquipmentReadout() {}

    static void reset() {
        shown = null;
        icons.clear();
    }

    static List<Carried> sample(ItemStack[] inventory) {
        if (shown != null && ++waited < TICKS) return shown;
        waited = 0;
        List<Carried> next = new ArrayList<>();
        Set<String> visible = new HashSet<>();
        ItemStack arrow = null;
        int arrows = 0;
        for (ItemStack stack : inventory) {
            if (stack == null) continue;
            if (stack.getItem() == Items.arrow) {
                arrow = stack;
                arrows += stack.stackSize;
                continue;
            }
            Integer remaining = count(stack);
            if (remaining != null) next.add(carried(stack, remaining, capacity(stack), visible));
        }
        if (arrows > 0) next.add(carried(arrow, arrows, null, visible));
        icons = visible;
        shown = next;
        return shown;
    }

    private static Carried carried(ItemStack stack, int count, Integer capacity, Set<String> visible) {
        String key = ArmorReadout.key(stack);
        if (visible.add(key) && !icons.contains(key)) DisplayIcons.forget(key);
        DisplayIcons.request(key, stack);
        return new Carried(key, name(stack), count, capacity);
    }

    static String name(ItemStack stack) {
        String name = ArmorReadout.guarded(stack, stack::getDisplayName, null);
        return name != null && name.length() > 80 ? name.substring(0, 80) : name;
    }

    static Integer count(ItemStack stack) {
        return isTinkersAmmo(stack) ? read(stack, count) : null;
    }

    static Integer capacity(ItemStack stack) {
        Integer maximum = isTinkersAmmo(stack) ? read(stack, capacity) : null;
        return maximum != null && maximum > 0 ? maximum : null;
    }

    static boolean isTinkersAmmo(ItemStack stack) {
        if (stack == null) return false;
        if (!looked) {
            looked = true;
            try {
                Class<?> type = Class.forName("tconstruct.library.weaponry.IAmmo");
                count = type.getMethod("getAmmoCount", ItemStack.class);
                capacity = type.getMethod("getMaxAmmo", ItemStack.class);
                ammo = type;
            } catch (ReflectiveOperationException | LinkageError absent) {
                // Tinkers' Construct is optional.
            }
        }
        return ammo != null && ammo.isInstance(stack.getItem());
    }

    private static Integer read(ItemStack stack, Method method) {
        return ArmorReadout.guarded(stack, () -> {
            try {
                return Math.max(0, (Integer) method.invoke(stack.getItem(), stack));
            } catch (ReflectiveOperationException failure) {
                throw new IllegalStateException(failure);
            }
        }, null);
    }
}
