package com.benbernard.machineworklist;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

/**
 * The occupied Baubles slots, read the way worn armor is. Client thread only.
 *
 * The server sends a worn bauble at login, when its slot is set and, through the container of the Baubles
 * inventory screen, for as long as that screen is open. Nothing sends a change made inside a worn stack at any
 * other time, and the GT++ baubles spend their charge on the server alone. Every one of those messages puts
 * another stack object in the slot, so the time a slot last changed its object is the time its level was last
 * known to be true. That age goes out with the level unless the screen is open.
 */
final class BaubleReadout {

    /** Gson omits what is absent: a slot type Baubles does not name, a level, and the age of a current level. */
    static final class Worn {

        final int slot;
        final String type, key, name;
        final Integer percent, count, capacity;
        final String kind;
        final Integer age;

        Worn(int slot, String type, ArmorReadout.Piece piece, String name, Integer age, Integer count,
            Integer capacity) {
            this.slot = slot;
            this.type = type;
            this.key = piece.key;
            this.name = name;
            this.percent = piece.percent;
            this.kind = piece.kind;
            this.age = age;
            this.count = count;
            this.capacity = capacity;
        }
    }

    /** Baubles Expanded has 20 slots. A fork with more is read up to here. */
    static final int SLOTS = 32;
    private static final int TICKS = 10;
    private static final long MINUTE = 60_000_000_000L;
    private static final ItemStack[] seen = new ItemStack[SLOTS];
    private static final long[] told = new long[SLOTS];
    private static final String[] keys = new String[SLOTS];
    private static final Worn[] read = new Worn[SLOTS];
    private static final boolean[] changed = new boolean[SLOTS];
    private static IInventory source;
    private static Container watched;
    private static boolean open, moved, all;
    private static Worn[] shown;
    private static int waited, misses;

    private BaubleReadout() {}

    /** Another display has none of the icons. When each stack arrived is still known. */
    static void reset() {
        shown = null;
        Arrays.fill(keys, null);
    }

    /** No world: the next one sends every worn stack again. */
    private static void clear() {
        reset();
        Arrays.fill(seen, null);
        source = null;
        watched = null;
        open = false;
        misses = 0;
    }

    /** Null without Baubles, and otherwise the occupied slots in slot order. */
    static Worn[] sample(EntityPlayer player) {
        IInventory worn = inventory(player);
        return worn == null ? null : sample(worn, container(player), System.nanoTime());
    }

    /**
     * For a tick on which no display is connected. A display that connects later must not take a level that
     * arrived an hour ago for one that arrived just now, so the slots are watched all the time. No item code runs.
     */
    static void watch(EntityPlayer player) {
        if (Access.absent()) return;
        try {
            IInventory worn = inventory(player);
            if (worn != null) watch(worn, container(player), System.nanoTime());
        } catch (Throwable failure) {
            StackGuard.failed(null, failure);
        }
    }

    private static IInventory inventory(EntityPlayer player) {
        if (player == null) {
            clear();
            return null;
        }
        // Baubles writes a warning of its own for each call that fails. Three in one world are enough.
        if (misses >= 3) return null;
        IInventory worn = Access.inventory(player);
        misses = worn == null ? misses + 1 : 0;
        return worn;
    }

    private static Container container(EntityPlayer player) {
        return player.openContainer == player.inventoryContainer ? null : player.openContainer;
    }

    static void watch(IInventory worn, Container container, long now) {
        int size = Math.min(worn.getSizeInventory(), SLOTS);
        for (int i = 0; i < SLOTS; i++) {
            ItemStack stack = i < size ? worn.getStackInSlot(i) : null;
            if (stack == seen[i]) continue;
            seen[i] = stack;
            told[i] = now;
            changed[i] = moved = true;
        }
        if (container != watched || worn != source) {
            watched = container;
            source = worn;
            boolean holds = false;
            // The Baubles screen, or any other whose container has a slot of these: the server then sends each
            // change to such a slot on the tick it happens, as it does for a chest.
            if (container != null) for (Object slot : container.inventorySlots)
                if (slot instanceof Slot place && place.inventory == worn) {
                    holds = true;
                    break;
                }
            // What the screen showed was true until it closed.
            if (open && !holds) Arrays.fill(told, now);
            all = true;
            open = holds;
        }
    }

    /**
     * Every stack is read twice a second, which is also how an age moves on, and when a screen opens or closes.
     * In between, a slot that holds another stack object is read at once and alone: Botania sends a worn mana
     * ring again each time mana moves, which can be every tick. Otherwise every tick returns the same array.
     */
    static Worn[] sample(IInventory worn, Container container, long now) {
        watch(worn, container, now);
        boolean due = shown == null || all || ++waited >= TICKS;
        if (!due && !moved) return shown;
        if (due) waited = 0;
        moved = all = false;
        List<Worn> next = new ArrayList<>();
        for (int i = 0; i < SLOTS; i++) {
            ItemStack stack = seen[i];
            if (stack == null) {
                keys[i] = null;
                read[i] = null;
            } else {
                if (due || changed[i] || read[i] == null) read[i] = read(i, stack, now);
                next.add(read[i]);
            }
            changed[i] = false;
        }
        shown = next.toArray(new Worn[0]);
        return shown;
    }

    private static Worn read(int slot, ItemStack stack, long now) {
        ArmorReadout.Piece piece = EquipmentReadout.isTinkersAmmo(stack)
            ? new ArmorReadout.Piece(ArmorReadout.key(stack), null, null)
            : ArmorReadout.read(stack);
        String name = EquipmentReadout.name(stack);
        Integer count = EquipmentReadout.count(stack);
        Integer age = (piece.percent == null && count == null) || open ? null
            : (int) Math.max(0, Math.min((now - told[slot]) / MINUTE, 99_999));
        // A bauble put on again may have been off long enough for the display to drop its icon.
        if (!piece.key.equals(keys[slot])) DisplayIcons.forget(piece.key);
        keys[slot] = piece.key;
        DisplayIcons.request(piece.key, stack);
        return new Worn(slot, Access.type(slot), piece, name, age, count, EquipmentReadout.capacity(stack));
    }

    /** Baubles by name: the mod is not needed to build or to run. A pack without it costs one failed lookup. */
    static final class Access {

        private static boolean looked;
        private static Method inventory, type;

        private Access() {}

        static void look(String api, String slots) {
            looked = true;
            inventory = type = null;
            try {
                inventory = Class.forName(api)
                    .getMethod("getBaubles", EntityPlayer.class);
                type = Class.forName(slots)
                    .getMethod("getSlotType", int.class);
            } catch (Throwable absent) {
                // No Baubles, or the Baubles from before Baubles Expanded, whose four slots have no type names.
            }
        }

        static boolean absent() {
            if (!looked) look("baubles.api.BaublesApi", "baubles.api.expanded.BaubleExpandedSlots");
            return inventory == null;
        }

        static IInventory inventory(EntityPlayer player) {
            if (absent()) return null;
            try {
                return (IInventory) inventory.invoke(null, player);
            } catch (Throwable failure) {
                inventory = null;
                StackGuard.failedOnce("Baubles slots", failure);
                return null;
            }
        }

        static String type(int slot) {
            if (type == null) return null;
            try {
                Object name = type.invoke(null, slot);
                return name instanceof String text && !text.isEmpty() && !"unknown".equals(text) ? text : null;
            } catch (Throwable failure) {
                type = null;
                StackGuard.failedOnce("Baubles slot types", failure);
                return null;
            }
        }
    }
}
