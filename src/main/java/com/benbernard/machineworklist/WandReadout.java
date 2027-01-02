package com.benbernard.machineworklist;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/** A detached reading in hundredths of a vis, the units used by TC4 for both charge and capacity. */
final class WandReadout {

    private static final String[] PRIMALS = { "aer", "terra", "ignis", "aqua", "ordo", "perditio" };

    final String name, rod, cap;
    final int capacity;
    final Map<String, Integer> vis = new LinkedHashMap<>();

    WandReadout(String name, int capacity, NBTTagCompound tag) {
        this.name = name;
        this.capacity = capacity;
        rod = tag != null && tag.hasKey("rod") ? tag.getString("rod") : "wood";
        cap = tag != null && tag.hasKey("cap") ? tag.getString("cap") : "iron";
        for (String aspect : PRIMALS) vis.put(aspect, tag == null ? 0 : tag.getInteger(aspect));
    }

    static WandReadout sample(ItemStack stack) {
        if (stack == null) return null;
        for (Class<?> type = stack.getItem()
            .getClass(); type != null; type = type.getSuperclass()) {
            if (type.getName()
                .equals("thaumcraft.common.items.wands.ItemWandCasting")) {
                return StackGuard.read(stack, () -> read(stack), null);
            }
        }
        return null;
    }

    private static WandReadout read(ItemStack stack) {
        // Let the optional mod resolve registered staff rods, addon materials and the sceptre multiplier.
        try {
            Object item = stack.getItem();
            int capacity = (Integer) item.getClass()
                .getMethod("getMaxVis", ItemStack.class)
                .invoke(item, stack);
            return capacity > 0 ? new WandReadout(stack.getDisplayName(), capacity, stack.getTagCompound()) : null;
        } catch (ReflectiveOperationException failure) {
            StackGuard.failed(stack, failure);
            return null;
        }
    }
}
