package com.benbernard.machineworklist;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.item.ItemStack;

/** Ammunition carried outside the Baubles slots. The client already receives inventory updates. */
final class EquipmentReadout {

    static final class Carried {

        final String key, name;
        final int count;

        Carried(String key, String name, int count) {
            this.key = key;
            this.name = name;
            this.count = count;
        }
    }

    private static final int TICKS = 10;
    private static Set<String> icons = new HashSet<>();
    private static List<Carried> shown;
    private static int waited;

    private static boolean looked;
    private static Class<?> ammo;
    private static Method count;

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
        for (ItemStack stack : inventory) {
            Integer remaining = count(stack);
            if (remaining == null) continue;
            String key = ArmorReadout.key(stack);
            if (visible.add(key) && !icons.contains(key)) DisplayIcons.forget(key);
            DisplayIcons.request(key, stack);
            next.add(new Carried(key, name(stack), remaining));
        }
        icons = visible;
        shown = next;
        return shown;
    }

    static String name(ItemStack stack) {
        String name = ArmorReadout.guarded(stack, stack::getDisplayName, null);
        return name != null && name.length() > 80 ? name.substring(0, 80) : name;
    }

    static Integer count(ItemStack stack) {
        if (stack == null) return null;
        if (!looked) {
            looked = true;
            try {
                Class<?> type = Class.forName("tconstruct.library.weaponry.IAmmo");
                count = type.getMethod("getAmmoCount", ItemStack.class);
                ammo = type;
            } catch (ReflectiveOperationException | LinkageError absent) {
                // Tinkers' Construct is optional.
            }
        }
        if (ammo == null || !ammo.isInstance(stack.getItem())) return null;
        return ArmorReadout.guarded(stack, () -> invokeCount(stack), null);
    }

    private static int invokeCount(ItemStack stack) {
        try {
            return Math.max(0, (Integer) count.invoke(stack.getItem(), stack));
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException(failure);
        }
    }
}
