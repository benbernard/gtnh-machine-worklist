package com.benbernard.machineworklist;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiChest;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetworkManager;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

/** Client-only view of window contents and the world-local snapshot store. */
final class RememberedStorage {

    static final RememberedStorage INSTANCE = new RememberedStorage();

    static {
        Runtime.getRuntime()
            .addShutdownHook(new Thread(INSTANCE.writer::close, "Machine Worklist snapshot shutdown"));
    }

    static final class Attachment {

        final GuiContainer gui;
        final List<Slot> slots;
        final String location;
        final String name;
        final boolean nativeCraftingStorage;

        Attachment(GuiContainer gui, List<Slot> slots, String location, String name, boolean nativeCraftingStorage) {
            this.gui = gui;
            this.slots = slots;
            this.location = location;
            this.name = name;
            this.nativeCraftingStorage = nativeCraftingStorage;
        }

        ItemStack[] contents() {
            return slots.stream()
                .map(Slot::getStack)
                .filter(Objects::nonNull)
                .toArray(ItemStack[]::new);
        }

        InventorySnapshots.Snapshot snapshot() {
            return new InventorySnapshots.Snapshot(location, name, System.currentTimeMillis(), contents());
        }
    }

    private final SnapshotWriter writer = new SnapshotWriter();
    private Path file;
    InventorySnapshots store = new InventorySnapshots();
    String warning;
    private boolean writable;
    private NetworkManager network;
    private World lastWorld;
    private Attachment opened;
    private Container synced;
    private World clickedWorld;
    private int clickedX, clickedY, clickedZ, clickTicks;
    private GuiChest clickedChestGui;
    private TileEntityChest clickedChest;
    private boolean dirty;
    private boolean slotsChanged;

    void interact(PlayerInteractEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (event.entityPlayer != mc.thePlayer || event.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) return;
        clickedWorld = mc.theWorld;
        clickedX = event.x;
        clickedY = event.y;
        clickedZ = event.z;
        clickTicks = 100;
    }

    private static GuiScreen root(GuiScreen screen) {
        if (screen instanceof WorklistGui) return ((WorklistGui) screen).rootContainer();
        if (screen instanceof codechicken.nei.recipe.GuiRecipe)
            return ((codechicken.nei.recipe.GuiRecipe<?>) screen).firstGui;
        return screen;
    }

    void guiOpening(Minecraft mc, GuiScreen destination) {
        GuiScreen previous = root(mc.currentScreen);
        GuiScreen next = root(destination);
        if (previous == next) return;
        if (opened != null && previous == opened.gui) finishWindow();
        clickedChestGui = null;
        clickedChest = null;
        if (next instanceof GuiChest && clickedWorld == mc.theWorld && clickTicks > 0) {
            TileEntity candidate = clickedWorld.getTileEntity(clickedX, clickedY, clickedZ);
            if (candidate instanceof TileEntityChest) {
                clickedChestGui = (GuiChest) next;
                clickedChest = (TileEntityChest) candidate;
            }
        }
        clickTicks = 0;
        clickedWorld = null;
    }

    void tick(Minecraft mc) {
        World world = mc.theWorld;
        if (lastWorld != world) {
            finishWindow();
            lastWorld = world;
        }
        if (clickTicks > 0) clickTicks--;
        NetworkManager current = mc.getNetHandler() == null ? null
            : mc.getNetHandler()
                .getNetworkManager();
        if (network != current) {
            network = current;
            if (current != null) StoragePackets.install(current, new StoragePackets.Listener() {

                @Override
                public boolean accepts(int window, int sizeOrSlot, boolean full) {
                    return network == current && acceptsWindowPacket(mc, window, sizeOrSlot, full);
                }

                @Override
                public void applied(int window, int sizeOrSlot, boolean full) {
                    windowApplied(mc, window, sizeOrSlot, full);
                }
            });
        }
        load(mc);
        if (opened != null && (mc.thePlayer == null || opened.gui.inventorySlots != mc.thePlayer.openContainer))
            finishWindow();
        if (slotsChanged) {
            refreshOpened(false);
            slotsChanged = false;
        }
        if (world == null || world.getTotalWorldTime() % 20 == 0) {
            if (world != null && writable)
                dirty |= store.invalidate(snapshot -> ContainerLocation.missing(world, snapshot.location));
            if (dirty) save();
            if (file != null && writer.failed(file))
                warning = "Could not save inventory snapshots. Check the local config folder.";
        }
    }

    void worldUnloading() {
        finishWindow();
        if (file != null) writer.retry(file);
    }

    void migrateGroup(String group, String fingerprint) {
        load(Minecraft.getMinecraft());
        if (store.migrateGroup(group, fingerprint)) save();
    }

    void finishWindow() {
        // Minecraft can reset openContainer before dispatching the GUI close event.
        // The synchronized attachment still owns the actual slot objects at that point.
        refreshOpened(false);
        if (dirty) save();
        opened = null;
        synced = null;
        slotsChanged = false;
    }

    private void refreshOpened(boolean reopened) {
        if (!ready(opened)) return;
        InventorySnapshots.Snapshot previous = store.snapshots.get(opened.location);
        if (previous != null) dirty |= store
            .refresh(opened.location, opened.name, System.currentTimeMillis(), opened.contents(), reopened);
    }

    boolean acceptsWindowPacket(Minecraft mc, int window, int sizeOrSlot, boolean full) {
        if (mc.thePlayer == null) return false;
        Container container = mc.thePlayer.openContainer;
        if (StoragePackets.matches(container, window, sizeOrSlot, full)) return true;
        if (!full || container == null || window != container.windowId || sizeOrSlot > container.inventorySlots.size())
            return false;
        GuiContainer gui = CraftingInventory.activeGui(root(mc.currentScreen), container);
        // Leave custom non-storage GUIs free to process their own short updates.
        return gui == null || !(gui instanceof GuiChest || CraftingInventory.backpack(gui, container)
            || CraftingInventory.station(gui)
            || isExtraStorage(container));
    }

    private static boolean isExtraStorage(Container container) {
        String type = container.getClass()
            .getName();
        return type.equals("cpw.mods.ironchest.ContainerIronChest")
            || type.equals("binnie.core.craftgui.minecraft.ContainerCraftGUI");
    }

    void windowApplied(Minecraft mc, int window, int sizeOrSlot, boolean full) {
        if (mc.theWorld == null || mc.thePlayer == null) return;
        Container container = mc.thePlayer.openContainer;
        if (!StoragePackets.matches(container, window, sizeOrSlot, full)) return;
        if (full) {
            Attachment live = attachment(mc, root(mc.currentScreen));
            if (live == null || live.gui.inventorySlots != container) return;
            boolean reopened = synced != container;
            synced = container;
            load(mc);
            refreshOpened(reopened);
        } else if (ready(opened) && opened.gui.inventorySlots == container) {
            Slot updated = container.getSlot(sizeOrSlot);
            if (opened.slots.contains(updated)) slotsChanged = true;
        }
    }

    private void load(Minecraft mc) {
        if (mc.theWorld == null || mc.thePlayer == null) return;
        SnapshotFiles paths = ClientProxy.snapshotFiles(mc);
        Path path = paths == null ? null : paths.canonical;
        if (Objects.equals(path, file)) return;
        if (dirty) save();
        file = path;
        store = new InventorySnapshots();
        warning = null;
        writable = false;
        dirty = false;
        if (path == null) return;
        try {
            InventorySnapshots cached = writer.latest(path);
            Path source = cached == null ? paths.source() : path;
            store = cached == null ? InventorySnapshots.load(source) : cached;
            writable = true;
            if (!source.equals(path)) save();
        } catch (IOException | RuntimeException failure) {
            warning = "Could not read the saved inventory snapshots.";
        }
    }

    boolean save() {
        if (!writable) {
            if (warning == null) warning = "No local snapshot file is available for this world.";
            return false;
        }
        writer.save(file, store);
        dirty = false;
        warning = null;
        return true;
    }

    boolean ready(Attachment live) {
        return live != null && live.location != null && synced == live.gui.inventorySlots;
    }

    Attachment attachment(GuiScreen parent) {
        return attachment(Minecraft.getMinecraft(), parent);
    }

    private Attachment attachment(Minecraft mc, GuiScreen parent) {
        if (mc.thePlayer == null || mc.theWorld == null) return null;
        GuiContainer gui = CraftingInventory.activeGui(parent, mc.thePlayer.openContainer);
        if (gui == null) return null;
        if (opened != null && opened.gui == gui) return opened;
        boolean backpack = CraftingInventory.backpack(gui, gui.inventorySlots);
        boolean station = CraftingInventory.station(gui);
        String containerClass = gui.inventorySlots.getClass()
            .getName();
        boolean chest = gui instanceof GuiChest || containerClass.equals("cpw.mods.ironchest.ContainerIronChest");
        boolean binnie = containerClass.equals("binnie.core.craftgui.minecraft.ContainerCraftGUI");
        if (!backpack && !station && !chest && !isExtraStorage(gui.inventorySlots)) return null;
        List<Slot> slots = backpack ? ContainerStorage.outputSlots(gui.inventorySlots, true)
            : ContainerStorage.slots(gui.inventorySlots, false);
        if (binnie) {
            // Binnie registers all tabs with the server at GUI initialization. The window also
            // contains local utility slots. Only count the block inventory after all slots exist.
            slots.removeIf(
                slot -> !(slot.inventory instanceof TileEntity) || !"BinnieCore:storage".equals(
                    StackGuard.read(
                        null,
                        () -> net.minecraft.block.Block.blockRegistry
                            .getNameForObject(((TileEntity) slot.inventory).getBlockType()),
                        null)));
        }
        if (slots.isEmpty()) return null;
        IInventory inventory = slots.get(0).inventory;
        if (binnie && slots.size() != inventory.getSizeInventory()) return null;
        World world = mc.theWorld;
        TileEntity tile = inventory instanceof TileEntity ? (TileEntity) inventory : null;
        boolean doubleChest = false;
        if (tile instanceof TileEntityChest && station) doubleChest = slots.stream()
            .anyMatch(slot -> slot.inventory != inventory);
        if (tile == null && gui == clickedChestGui) {
            tile = clickedChest;
            doubleChest = slots.size() == 54;
        }
        if (backpack && (tile == null || !tile.getClass()
            .getName()
            .equals("com.darkona.adventurebackpack.block.TileAdventureBackpack"))) tile = null;
        boolean complete = !station || completeStationStorage(slots, doubleChest);
        String location = complete && tile != null && StackGuard.read(null, tile::getWorldObj, null) == world
            ? ContainerLocation.at(world, tile.xCoord, tile.yCoord, tile.zCoord, doubleChest)
            : null;
        String name;
        if (binnie && tile != null) {
            TileEntity storage = tile;
            name = StackGuard.read(
                null,
                () -> StackGuard.name(new ItemStack(storage.getBlockType(), 1, storage.getBlockMetadata())),
                "?");
        } else if (backpack) name = "Adventure Backpack";
        else name = StackGuard.read(
            null,
            () -> inventory.hasCustomInventoryName() ? inventory.getInventoryName()
                : net.minecraft.util.StatCollector.translateToLocal(inventory.getInventoryName()),
            "?");
        opened = new Attachment(gui, slots, location, name, backpack || station);
        return opened;
    }

    private static boolean completeStationStorage(List<Slot> slots, boolean doubleChest) {
        Map<IInventory, Integer> counts = new IdentityHashMap<>();
        for (Slot slot : slots) counts.merge(slot.inventory, 1, Integer::sum);
        if (counts.size() != (doubleChest ? 2 : 1)) return false;
        return counts.entrySet()
            .stream()
            .allMatch(
                entry -> entry.getValue() == entry.getKey()
                    .getSizeInventory());
    }

    InventorySnapshots.Snapshot selected(String group) {
        load(Minecraft.getMinecraft());
        return store.selected(group);
    }

    boolean missing(InventorySnapshots.Snapshot snapshot) {
        Minecraft mc = Minecraft.getMinecraft();
        return snapshot.missing || mc.theWorld != null && ContainerLocation.missing(mc.theWorld, snapshot.location);
    }

    ItemStack[] accounting(GuiScreen parent, String group, WorklistPlan plan) {
        load(Minecraft.getMinecraft());
        ItemStack[] playerAndGridStorage = CraftingInventory.snapshot(parent);
        Attachment live = attachment(parent);
        ItemStack[] liveStock = null;
        if (live != null) {
            liveStock = playerAndGridStorage;
            if (!live.nativeCraftingStorage) {
                List<ItemStack> storage = new ArrayList<>();
                CraftingInventory.appendStorage(storage, live.slots, Minecraft.getMinecraft().thePlayer);
                liveStock = InventorySnapshots.combine(playerAndGridStorage, storage.toArray(new ItemStack[0]));
            }
        }
        return store.accounting(group, playerAndGridStorage, liveStock, this::missing, plan::relevantRememberedStock);
    }
}
