package com.benbernard.machineworklist;

import java.util.Locale;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import codechicken.nei.recipe.StackInfo;

/**
 * The fluid cell the player carries liquids in, one size at a time. Sizes and names are GregTech 5.09.51.482's large
 * cells, from {@code MetaGeneratedItem01.setAllFluidContainerStats}. One GregTech litre is one Forge millibucket.
 */
final class FluidCells {

    static final int DEFAULT = 32_000;
    static final int[] SIZES = { 8_000, 32_000, 64_000, 128_000, 512_000, 2_048_000, 8_192_000, 32_768_000,
        131_072_000 };
    static final String[] FIELDS = { "Large_Fluid_Cell_Steel", "Large_Fluid_Cell_Aluminium",
        "Large_Fluid_Cell_StainlessSteel", "Large_Fluid_Cell_Titanium", "Large_Fluid_Cell_TungstenSteel",
        "Large_Fluid_Cell_Chrome", "Large_Fluid_Cell_Iridium", "Large_Fluid_Cell_Osmium",
        "Large_Fluid_Cell_Neutronium" };
    static final String[] NAMES = { "Large Steel Fluid Cell", "Large Aluminium Fluid Cell",
        "Large Stainless Steel Fluid Cell", "Large Titanium Fluid Cell", "Large Tungstensteel Fluid Cell",
        "Large Chrome Fluid Cell", "Large Iridium Fluid Cell", "Large Osmium Fluid Cell",
        "Large Neutronium Fluid Cell" };

    private static volatile Cell chosen = new Cell(DEFAULT, NAMES[1]);

    private FluidCells() {}

    /** Sent with the live state, so the display divides by the same cell. */
    static final class Cell {

        final int litres;
        final String name;

        Cell(int litres, String name) {
            this.litres = litres;
            this.name = name;
        }
    }

    /**
     * A fluid's stack carries its own amount, which the game's icon and tooltip show. The stack for an amount other
     * than the bookmarked one, such as what is still missing, must carry that amount.
     */
    static ItemStack sized(ItemStack stack, long amount) {
        if (stack == null || amount <= 0 || amount > Integer.MAX_VALUE) return stack;
        return StackGuard.read(stack, () -> {
            FluidStack fluid = StackInfo.getFluid(stack);
            if (fluid == null || fluid.amount == amount || StackInfo.isFluidContainer(stack)) return stack;
            ItemStack copy = StackInfo.withAmount(stack, amount);
            FluidStack held = copy == null ? null : StackInfo.getFluid(copy);
            // Only a stack NEI rebuilt as the same fluid with this amount replaces the original.
            return held != null && held.amount == amount && held.isFluidEqual(fluid) ? copy : stack;
        }, stack);
    }

    /**
     * The fluid itself, for the display: the same stack whatever its amount, so one fluid has one name, one icon with
     * no number in it and one description. The rows say the amount. An item or a filled cell is returned as it is.
     */
    static ItemStack plain(ItemStack stack) {
        if (stack == null) return null;
        return StackGuard.read(stack, () -> {
            FluidStack fluid = DisplaySnapshot.liquid(stack);
            if (fluid == null) return stack;
            ItemStack copy = StackInfo.withAmount(stack, 0);
            FluidStack held = copy == null ? null : StackInfo.getFluid(copy);
            return held != null && held.isFluidEqual(fluid) ? copy : stack;
        }, stack);
    }

    static String[] choices() {
        String[] values = new String[SIZES.length];
        for (int i = 0; i < SIZES.length; i++) values[i] = String.valueOf(SIZES[i]);
        return values;
    }

    private static int index(int litres) {
        for (int i = 0; i < SIZES.length; i++) if (SIZES[i] == litres) return i;
        return -1;
    }

    /** A size GregTech has no large cell for means the default. Returns the size in use. */
    static int choose(String configured) {
        int litres = DEFAULT;
        try {
            litres = Integer.parseInt(
                configured.trim()
                    .replace(",", "")
                    .replace("_", ""));
        } catch (RuntimeException invalid) {
            // Not a number.
        }
        int index = index(litres);
        if (index < 0) index = index(DEFAULT);
        if (chosen.litres != SIZES[index]) chosen = new Cell(SIZES[index], NAMES[index]);
        return SIZES[index];
    }

    static Cell cell() {
        return chosen;
    }

    static String label() {
        return String.format(Locale.ROOT, "%,d kL", chosen.litres / 1000);
    }

    /** The game's own cell for the display's icon, or null in a pack without it. */
    static ItemStack stack() {
        return stack(chosen.litres);
    }

    /** The cell of that capacity, or null for no such cell or a pack without it. */
    static ItemStack stack(int litres) {
        try {
            Class<?> list = Class.forName("gregtech.api.enums.ItemList");
            Object cell = list.getField(FIELDS[index(litres)])
                .get(null);
            return (ItemStack) list.getMethod("get", long.class, Object[].class)
                .invoke(cell, 1L, new Object[0]);
        } catch (Throwable unavailable) {
            // Other packs can use the same display without GregTech or this cell.
            return null;
        }
    }

    /** The one way the Worklist writes a fluid amount: "208,000 L", with the same separators on every machine. */
    static String litres(long amount) {
        return String.format(Locale.ROOT, "%,d L", amount);
    }

    /**
     * An amount in the display's words: "6 × 32 kL + 16,000 L (208,000 L)" from one cell up and
     * "2,304 L (7.2% of 32 kL)" under one. The game's font draws the display's · as a dash that reads as a minus.
     */
    static String amount(long litres) {
        return row(litres, "");
    }

    /** The same with the fluid's name after the amount, where an item's row has it. */
    static String row(long litres, String name) {
        String cells = text(litres), called = name.isEmpty() ? "" : " " + name;
        if (cells.isEmpty()) return litres(litres) + called;
        return litres < chosen.litres ? litres(litres) + called + " (" + cells + ")"
            : cells + " (" + litres(litres) + ")" + called;
    }

    /** A total in cells: "3 × 32 kL + 4,000 L" from one cell up and "7.2% of 32 kL" under one. Empty for nothing. */
    static String text(long litres) {
        return text(litres, chosen.litres, label());
    }

    static String text(long litres, int cell, String label) {
        if (litres <= 0) return "";
        if (litres < cell) return share(litres, cell) + " of " + label;
        long rest = litres % cell;
        return String.format(Locale.ROOT, "%,d × %s", litres / cell, label)
            + (rest == 0 ? "" : String.format(Locale.ROOT, " + %,d L", rest));
    }

    /** Part of one cell, cut off and never rounded up, so an almost full cell does not read as full. */
    static String share(long litres, int cell) {
        long hundredths = litres * 10_000 / cell;
        if (hundredths < 1) return "under 0.01%";
        long whole = hundredths / 100, part = hundredths % 100;
        if (hundredths >= 1000 || part == 0) return whole + "%";
        if (hundredths >= 100) return part / 10 == 0 ? whole + "%" : whole + "." + part / 10 + "%";
        return "0." + (part % 10 == 0 ? String.valueOf(part / 10) : String.format(Locale.ROOT, "%02d", part)) + "%";
    }
}
