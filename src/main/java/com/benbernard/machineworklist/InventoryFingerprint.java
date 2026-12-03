package com.benbernard.machineworklist;

import java.io.DataOutputStream;
import java.io.IOException;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagByteArray;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.nbt.NBTTagList;

/** Comparison-only fingerprints: no client-supplied item/NBT is ever decoded into server inventory. */
final class InventoryFingerprint {

    static final int LENGTH = 32;

    private interface Writer {

        void write(DataOutputStream out) throws IOException;
    }

    static byte[] window(Container container, ItemStack cursor) {
        return digest(out -> {
            out.writeInt(container.inventorySlots.size());
            for (Slot slot : container.inventorySlots) stack(out, slot.getStack());
            stack(out, cursor);
        });
    }

    static byte[] item(ItemStack item) {
        return digest(out -> stack(out, item));
    }

    private static byte[] digest(Writer writer) {
        try {
            MessageDigest hash = MessageDigest.getInstance("SHA-256");
            DataOutputStream out = new DataOutputStream(new DigestOutputStream(new java.io.OutputStream() {

                @Override
                public void write(int value) {}
            }, hash));
            writer.write(out);
            out.flush();
            return hash.digest();
        } catch (IOException | NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static void stack(DataOutputStream out, ItemStack stack) throws IOException {
        out.writeBoolean(stack != null);
        if (stack == null) return;
        out.writeInt(Item.getIdFromItem(stack.getItem()));
        out.writeInt(stack.stackSize); // NBT's byte Count alone would alias large stack sizes.
        out.writeInt(stack.getItemDamage());
        tag(out, stack.getTagCompound());
    }

    private static void text(DataOutputStream out, String value) throws IOException {
        // Preserve even unpaired UTF-16 code units; UTF-8 replacement could alias distinct tags.
        out.writeInt(value.length());
        for (int i = 0; i < value.length(); i++) out.writeChar(value.charAt(i));
    }

    private static void tag(DataOutputStream out, NBTBase value) throws IOException {
        out.writeByte(value == null ? 0 : value.getId());
        if (value == null) return;
        if (value instanceof NBTTagCompound) {
            NBTTagCompound compound = (NBTTagCompound) value;
            List<String> keys = new ArrayList<>();
            for (Object key : compound.func_150296_c()) keys.add((String) key);
            Collections.sort(keys);
            out.writeInt(keys.size());
            for (String key : keys) {
                text(out, key);
                tag(out, compound.getTag(key));
            }
        } else if (value instanceof NBTTagList) {
            NBTTagList list = (NBTTagList) value;
            out.writeInt(list.func_150303_d());
            out.writeInt(list.tagCount());
            // 1.7.10 has no generic indexed getter. Removing from a copy's tail is linear,
            // preserves all tag types and gives a deterministic reverse-order encoding.
            NBTTagList copy = (NBTTagList) list.copy();
            for (int i = copy.tagCount() - 1; i >= 0; i--) tag(out, copy.removeTag(i));
        } else if (value instanceof NBTTagByteArray) {
            byte[] bytes = ((NBTTagByteArray) value).func_150292_c();
            out.writeInt(bytes.length);
            out.write(bytes);
        } else if (value instanceof NBTTagIntArray) {
            int[] ints = ((NBTTagIntArray) value).func_150302_c();
            out.writeInt(ints.length);
            for (int item : ints) out.writeInt(item);
        } else text(out, value.toString());
    }

    private InventoryFingerprint() {}
}
