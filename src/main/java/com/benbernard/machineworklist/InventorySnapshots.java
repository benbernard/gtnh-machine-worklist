package com.benbernard.machineworklist;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

final class InventorySnapshots {

    static final class Snapshot {

        final String location;
        final String label;
        final long seen;
        final ItemStack[] contents;
        final boolean missing;
        private final NBTTagList encodedItems;

        Snapshot(String location, String label, long seen, ItemStack[] contents) {
            this(location, label, seen, combine(new ItemStack[0], contents), false, encodeItems(contents));
        }

        private Snapshot(String location, String label, long seen, ItemStack[] contents, boolean missing,
            NBTTagList encodedItems) {
            this.location = location;
            this.label = label;
            this.seen = seen;
            this.contents = contents;
            this.missing = missing;
            this.encodedItems = encodedItems;
        }

        private Snapshot withStatus(long seen, boolean missing) {
            return new Snapshot(location, label, seen, contents, missing, encodedItems);
        }

        private static NBTTagList encodeItems(ItemStack[] contents) {
            NBTTagList items = new NBTTagList();
            for (ItemStack stack : contents) {
                if (stack == null || stack.stackSize <= 0) continue;
                NBTTagCompound entry = new NBTTagCompound();
                entry.setString("name", Item.itemRegistry.getNameForObject(stack.getItem()));
                entry.setInteger("count", stack.stackSize);
                entry.setInteger("damage", stack.getItemDamage());
                if (stack.hasTagCompound()) entry.setTag(
                    "tag",
                    stack.getTagCompound()
                        .copy());
                items.appendTag(entry);
            }
            return items;
        }
    }

    final Map<String, Snapshot> snapshots = new LinkedHashMap<>();
    private final Map<String, String> groups = new LinkedHashMap<>();
    String defaultLocation = "";

    InventorySnapshots copy() {
        InventorySnapshots copy = new InventorySnapshots();
        copy.snapshots.putAll(snapshots);
        copy.groups.putAll(groups);
        copy.defaultLocation = defaultLocation;
        return copy;
    }

    boolean invalidate(java.util.function.Predicate<Snapshot> missing) {
        boolean changed = false;
        for (Map.Entry<String, Snapshot> entry : snapshots.entrySet()) {
            Snapshot snapshot = entry.getValue();
            if (snapshot.missing || !missing.test(snapshot)) continue;
            entry.setValue(snapshot.withStatus(snapshot.seen, true));
            changed = true;
        }
        return changed;
    }

    Snapshot selected(String group) {
        return snapshots.get(defaultLocation.isEmpty() ? groups.get(group) : defaultLocation);
    }

    boolean migrateGroup(String group, String fingerprint) {
        String location = groups.get(fingerprint);
        return location != null && snapshots.containsKey(location) && groups.putIfAbsent(group, location) == null;
    }

    void capture(Snapshot snapshot, String group) {
        snapshots.put(snapshot.location, snapshot);
        groups.put(group, snapshot.location);
    }

    boolean refresh(String location, String label, long seen, ItemStack[] contents, boolean reopened) {
        Snapshot previous = snapshots.get(location);
        if (previous == null) return false;
        if (equal(previous.contents, contents) && previous.label.equals(label)) {
            if (!reopened && !previous.missing) return false;
            snapshots.put(location, previous.withStatus(seen, false));
        } else snapshots.put(location, new Snapshot(location, label, seen, contents));
        return true;
    }

    ItemStack[] accounting(String group, ItemStack[] player, ItemStack[] live,
        java.util.function.Predicate<Snapshot> missing) {
        return accounting(group, player, live, missing, java.util.function.UnaryOperator.identity());
    }

    ItemStack[] accounting(String group, ItemStack[] player, ItemStack[] live,
        java.util.function.Predicate<Snapshot> missing, java.util.function.UnaryOperator<ItemStack[]> selectStock) {
        if (live != null) return live;
        Snapshot snapshot = selected(group);
        return snapshot == null || missing.test(snapshot) ? player
            : combineRemembered(player, selectStock.apply(snapshot.contents));
    }

    private static boolean equal(ItemStack[] first, ItemStack[] second) {
        if (first.length != second.length) return false;
        for (int i = 0; i < first.length; i++) {
            if (!ItemStack.areItemStacksEqual(first[i], second[i])) return false;
        }
        return true;
    }

    void clear(String location) {
        snapshots.remove(location);
        groups.values()
            .removeIf(location::equals);
        if (location.equals(defaultLocation)) defaultLocation = "";
    }

    private static ItemStack[] combineRemembered(ItemStack[] player, ItemStack[] storage) {
        ItemStack[] combined = combine(player, storage);
        List<ItemStack> possibleWithdrawals = new ArrayList<>();
        for (ItemStack stack : player) if (CraftingToolUses.reusable(stack)) possibleWithdrawals.add(stack);
        if (possibleWithdrawals.isEmpty()) return combined;
        for (int i = 0; i < storage.length; i++) {
            ItemStack saved = storage[i];
            if (!CraftingToolUses.reusable(saved)) continue;
            for (int j = 0; j < possibleWithdrawals.size(); j++) {
                if (CraftingToolUses.sameIdentity(saved, possibleWithdrawals.get(j))) {
                    // A stale snapshot cannot prove that an indistinguishable carried tool is a separate copy.
                    possibleWithdrawals.remove(j);
                    combined[player.length + i] = null;
                    break;
                }
            }
        }
        return combined;
    }

    static ItemStack[] combine(ItemStack[] player, ItemStack[] storage) {
        ItemStack[] combined = Arrays.copyOf(player, player.length + storage.length);
        for (int i = 0; i < storage.length; i++) {
            if (storage[i] != null) combined[player.length + i] = storage[i].copy();
        }
        return combined;
    }

    static InventorySnapshots load(Path file) throws IOException {
        InventorySnapshots store = new InventorySnapshots();
        if (!Files.exists(file)) return store;
        NBTTagCompound root = CompressedStreamTools.readCompressed(Files.newInputStream(file));
        if (root.getInteger("version") != 1) throw new IOException("Unknown inventory snapshot format");
        NBTTagList records = root.getTagList("snapshots", 10);
        for (int i = 0; i < records.tagCount(); i++) {
            NBTTagCompound record = records.getCompoundTagAt(i);
            NBTTagList items = record.getTagList("items", 10);
            List<ItemStack> contents = new ArrayList<>();
            for (int j = 0; j < items.tagCount(); j++) {
                NBTTagCompound entry = items.getCompoundTagAt(j);
                Item item = (Item) Item.itemRegistry.getObject(entry.getString("name"));
                if (item == null || entry.getInteger("count") <= 0) continue;
                ItemStack stack = new ItemStack(item, entry.getInteger("count"), entry.getInteger("damage"));
                if (entry.hasKey("tag", 10)) stack.setTagCompound(
                    (NBTTagCompound) entry.getCompoundTag("tag")
                        .copy());
                contents.add(stack);
            }
            Snapshot snapshot = new Snapshot(
                record.getString("location"),
                record.getString("label"),
                record.getLong("seen"),
                contents.toArray(new ItemStack[0]),
                record.getBoolean("missing"),
                items);
            store.snapshots.put(snapshot.location, snapshot);
        }
        NBTTagList links = root.getTagList("groups", 10);
        for (int i = 0; i < links.tagCount(); i++) {
            NBTTagCompound entry = links.getCompoundTagAt(i);
            if (store.snapshots.containsKey(entry.getString("location")))
                store.groups.put(entry.getString("group"), entry.getString("location"));
        }
        store.defaultLocation = root.getString("default");
        return store;
    }

    void save(Path file) throws IOException {
        NBTTagCompound root = new NBTTagCompound();
        root.setInteger("version", 1);
        root.setString("default", defaultLocation);
        NBTTagList records = new NBTTagList();
        for (Snapshot snapshot : snapshots.values()) {
            NBTTagCompound record = new NBTTagCompound();
            record.setString("location", snapshot.location);
            record.setString("label", snapshot.label);
            record.setLong("seen", snapshot.seen);
            record.setBoolean("missing", snapshot.missing);
            record.setTag("items", snapshot.encodedItems);
            records.appendTag(record);
        }
        root.setTag("snapshots", records);
        NBTTagList links = new NBTTagList();
        groups.forEach((group, location) -> {
            NBTTagCompound entry = new NBTTagCompound();
            entry.setString("group", group);
            entry.setString("location", location);
            links.appendTag(entry);
        });
        root.setTag("groups", links);
        Files.createDirectories(file.getParent());
        Path tmp = Files.createTempFile(file.getParent(), "inventory-", ".nbt");
        try {
            CompressedStreamTools.writeCompressed(root, Files.newOutputStream(tmp));
            try (java.nio.channels.FileChannel data = java.nio.channels.FileChannel
                .open(tmp, java.nio.file.StandardOpenOption.WRITE)) {
                data.force(true);
            }
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            // Some filesystems and operating systems cannot open a directory as a channel.
            try (java.nio.channels.FileChannel directory = java.nio.channels.FileChannel
                .open(file.getParent(), java.nio.file.StandardOpenOption.READ)) {
                directory.force(true);
            } catch (IOException | UnsupportedOperationException unsupported) {
                // The completed file itself has already been forced and atomically replaced.
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
