package com.benbernard.machineworklist;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

/** A detached, read-only snapshot. Both TC4 and Research Tweaks use the table as slot 1's inventory. */
final class ResearchNote {

    static final class Hex {

        final int q, r;
        final boolean fixed;
        final String aspect;

        Hex(NBTTagCompound tag) {
            q = tag.getByte("hexq");
            r = tag.getByte("hexr");
            fixed = tag.getByte("type") == 1;
            aspect = tag.getString("aspect");
        }
    }

    final String key;
    final boolean complete;
    final List<Hex> cells = new ArrayList<>();
    int radius;
    Map<String, List<String>> components;
    Map<String, Integer> points;

    private ResearchNote(NBTTagCompound tag, NBTTagList grid) {
        key = tag.getString("key");
        complete = tag.getBoolean("complete");
        for (int i = 0; i < grid.tagCount(); i++) {
            Hex hex = new Hex(grid.getCompoundTagAt(i));
            cells.add(hex);
            radius = Math.max(radius, Math.max(Math.abs(hex.q + hex.r), Math.max(Math.abs(hex.q), Math.abs(hex.r))));
        }
    }

    static ResearchNote decode(NBTTagCompound tag) {
        if (tag == null) return null;
        NBTTagList grid = tag.getTagList("hexgrid", 10);
        return grid.tagCount() == 0 ? null : new ResearchNote(tag, grid);
    }

    static ResearchNote sample(GuiContainer gui, EntityClientPlayerMP player) {
        if (gui.inventorySlots != player.openContainer || gui.inventorySlots.inventorySlots.size() < 2) return null;
        Slot slot = gui.inventorySlots.getSlot(1);
        if (slot.inventory == null || !slot.inventory.getClass()
            .getName()
            .equals("thaumcraft.common.tiles.TileResearchTable")) return null;
        ItemStack stack = slot.getStack();
        ResearchNote note = stack == null ? null : decode(stack.getTagCompound());
        if (note != null) {
            try {
                note.readAspects(slot.inventory, player.getCommandSenderName());
            } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
                StackGuard.failed(stack, failure);
            }
        }
        return note;
    }

    // Optional mod. Never call a knowledge getter that could discover aspects or initialise the player's pool.
    private void readAspects(Object table, String player) throws ReflectiveOperationException {
        Class<?> aspect = Class.forName("thaumcraft.api.aspects.Aspect");
        Method tag = aspect.getMethod("getTag");
        Method parents = aspect.getMethod("getComponents");
        Map<?, ?> registry = (Map<?, ?>) aspect.getField("aspects")
            .get(null);
        Map<String, List<String>> recipes = new LinkedHashMap<>();
        for (Object value : registry.values()) {
            List<String> ids = new ArrayList<>();
            Object[] pair = (Object[]) parents.invoke(value);
            if (pair != null) for (Object part : pair) ids.add((String) tag.invoke(part));
            recipes.put((String) tag.invoke(value), ids);
        }
        components = recipes;
        Object proxy = Class.forName("thaumcraft.common.Thaumcraft")
            .getField("proxy")
            .get(null);
        Object knowledge = proxy.getClass()
            .getMethod("getPlayerKnowledge")
            .invoke(proxy);
        Map<?, ?> discovered = (Map<?, ?>) knowledge.getClass()
            .getField("aspectsDiscovered")
            .get(knowledge);
        Object pool = discovered.get(player);
        if (pool == null) return;
        Object bonus = table.getClass()
            .getField("bonusAspects")
            .get(table);
        Method amount = pool.getClass()
            .getMethod("getAmount", aspect);
        Map<String, Integer> available = new LinkedHashMap<>();
        for (Object value : registry.values()) {
            int count = (Integer) amount.invoke(pool, value);
            if (bonus != null) count += (Integer) amount.invoke(bonus, value);
            available.put((String) tag.invoke(value), count);
        }
        points = available;
    }
}
