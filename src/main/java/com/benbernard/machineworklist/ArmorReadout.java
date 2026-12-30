package com.benbernard.machineworklist;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.function.Supplier;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidContainerItem;

/** The four worn pieces as an icon and a percentage. Client thread only. */
final class ArmorReadout {

    /** Gson omits an absent percentage, so an unbreakable piece is its icon alone. */
    static final class Piece {

        final String key;
        final Integer percent;
        final String kind;

        Piece(String key, Integer percent, String kind) {
            this.key = key;
            this.percent = percent;
            this.kind = kind;
        }
    }

    private static final int TICKS = 10;
    private static final ItemStack[] seen = new ItemStack[4];
    private static Piece[] shown;
    private static int age;

    private ArmorReadout() {}

    static void reset() {
        shown = null;
        java.util.Arrays.fill(seen, null);
    }

    /**
     * Helmet first. The stacks are read again when a slot holds another stack object, and otherwise twice a
     * second for charge spent in place. Between readings every tick returns the same array.
     */
    static Piece[] sample(ItemStack[] worn) {
        boolean moved = shown == null || worn.length != seen.length;
        for (int i = 0; !moved && i < seen.length; i++) moved = worn[i] != seen[i];
        if (!moved && ++age < TICKS) return shown;
        age = 0;
        Piece[] next = new Piece[seen.length];
        for (int i = 0; i < seen.length; i++) {
            // Minecraft stores boots first.
            ItemStack stack = seen.length - 1 - i < worn.length ? worn[seen.length - 1 - i] : null;
            seen[seen.length - 1 - i] = stack;
            if (stack == null) continue;
            next[i] = read(stack);
            // A piece put on again may have been off long enough for the display to drop its icon.
            if (shown == null || shown[i] == null || !next[i].key.equals(shown[i].key))
                DisplayIcons.forget(next[i].key);
            DisplayIcons.request(next[i].key, stack);
        }
        shown = next;
        return shown;
    }

    static Piece read(ItemStack stack) {
        String key = key(stack);
        Object[] level = guarded(stack, () -> level(stack), null);
        return level == null ? new Piece(key, null, null) : new Piece(key, (Integer) level[0], (String) level[1]);
    }

    /** StackGuard names a stack with its damage, which wear changes. Armor is named by its item alone. */
    private static <T> T guarded(ItemStack stack, Supplier<T> reading, T fallback) {
        try {
            return reading.get();
        } catch (Throwable failure) {
            Item item = stack.getItem();
            String name = StackGuard.read(null, () -> Item.itemRegistry.getNameForObject(item), null);
            StackGuard.failedOnce("armor " + (name == null ? "#" + System.identityHashCode(item) : name), failure);
            return fallback;
        }
    }

    /**
     * Charge and wear rewrite the stack's tag and damage many times a minute, so the icon is named by what the
     * renderer draws: the textures and tints of each pass and the enchantment glint.
     */
    static String key(ItemStack stack) {
        Item item = stack.getItem();
        String name = guarded(stack, () -> Item.itemRegistry.getNameForObject(item), "?");
        int variant = guarded(stack, () -> item.getHasSubtypes() ? stack.getItemDamage() : 0, 0);
        int look = guarded(stack, () -> {
            int hash = 0;
            boolean layered = item.requiresMultipleRenderPasses();
            int passes = layered ? item.getRenderPasses(stack.getItemDamage()) : 1;
            for (int pass = 0; pass < Math.min(passes, 8); pass++) {
                IIcon icon = layered ? item.getIcon(stack, pass) : stack.getIconIndex();
                hash = 31 * hash + (icon == null ? 0
                    : icon.getIconName()
                        .hashCode());
                hash = 31 * hash + item.getColorFromItemStack(stack, pass);
                hash = 31 * hash + (stack.hasEffect(pass) ? 1 : 0);
            }
            return hash;
        }, 0);
        return "armor:" + name + "@" + variant + "#" + Integer.toHexString(look);
    }

    /** Percentage and what it measures, or null for a piece with nothing to run out. */
    private static Object[] level(ItemStack stack) {
        Item item = stack.getItem();
        double[] store = Energy.eu(stack);
        if (store == null) store = Energy.rf(stack);
        if (store != null) return new Object[] { percent(store[0], store[1]), "energy" };
        if (item instanceof IFluidContainerItem tank) {
            int capacity = tank.getCapacity(stack);
            if (capacity > 0) {
                FluidStack held = tank.getFluid(stack);
                return new Object[] { percent(held == null ? 0 : held.amount, capacity), "fuel" };
            }
        }
        if (stack.isItemStackDamageable()) {
            int most = stack.getMaxDamage();
            return new Object[] { percent(most - stack.getItemDamage(), most), "durability" };
        }
        // Armor that draws its own bar for a store with no shared interface.
        if (item.showDurabilityBar(stack))
            return new Object[] { percent(1 - item.getDurabilityForDisplay(stack), 1), "durability" };
        return null;
    }

    /** Whole percent. Only a full store reads 100 and only an empty one reads 0. */
    static int percent(double left, double most) {
        if (!(most > 0) || !(left > 0)) return 0;
        if (left >= most) return 100;
        return (int) Math.max(1, Math.min(99, Math.round(left * 100 / most)));
    }

    /** IndustrialCraft and CoFH interfaces by name: neither mod is needed to build or to run. */
    static final class Energy {

        private static boolean looked;
        private static Class<?> electric, flux;
        private static Field manager;
        private static Method charge, capacity, stored, limit;

        private Energy() {}

        private static void look() {
            looked = true;
            try {
                Class<?> type = Class.forName("ic2.api.item.IElectricItem");
                capacity = type.getMethod("getMaxCharge", ItemStack.class);
                manager = Class.forName("ic2.api.item.ElectricItem")
                    .getField("manager");
                charge = Class.forName("ic2.api.item.IElectricItemManager")
                    .getMethod("getCharge", ItemStack.class);
                electric = type;
            } catch (Throwable absent) {
                // A pack without IndustrialCraft has no EU items.
            }
            try {
                Class<?> type = Class.forName("cofh.api.energy.IEnergyContainerItem");
                stored = type.getMethod("getEnergyStored", ItemStack.class);
                limit = type.getMethod("getMaxEnergyStored", ItemStack.class);
                flux = type;
            } catch (Throwable absent) {
                // No RF interface is loaded.
            }
        }

        /** Charge and capacity in EU, or null when this is not a chargeable item. GregTech answers here too. */
        static double[] eu(ItemStack stack) {
            if (!looked) look();
            if (electric == null || !electric.isInstance(stack.getItem())) return null;
            try {
                double most = ((Number) capacity.invoke(stack.getItem(), stack)).doubleValue();
                Object source = manager.get(null);
                if (!(most > 0) || source == null) return null;
                return new double[] { ((Number) charge.invoke(source, stack)).doubleValue(), most };
            } catch (ReflectiveOperationException failure) {
                throw new IllegalStateException(failure);
            }
        }

        static double[] rf(ItemStack stack) {
            if (!looked) look();
            if (flux == null || !flux.isInstance(stack.getItem())) return null;
            try {
                double most = ((Number) limit.invoke(stack.getItem(), stack)).doubleValue();
                if (!(most > 0)) return null;
                return new double[] { ((Number) stored.invoke(stack.getItem(), stack)).doubleValue(), most };
            } catch (ReflectiveOperationException failure) {
                throw new IllegalStateException(failure);
            }
        }
    }
}
