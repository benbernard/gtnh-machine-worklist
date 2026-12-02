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
import net.minecraft.network.play.server.S30PacketWindowItems;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;

/** Client-only view of window contents and the world-local snapshot store. */
final class RememberedStorage {

    static final RememberedStorage INSTANCE = new RememberedStorage();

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
    private boolean dirty;

    void interact(PlayerInteractEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (event.entityPlayer != mc.thePlayer || event.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) return;
        clickedWorld = mc.theWorld;
        clickedX = event.x;
        clickedY = event.y;
        clickedZ = event.z;
        clickTicks = 100;
    }

    void tick(Minecraft mc) {
        World world = mc.theWorld;
        if (lastWorld != world) {
            lastWorld = world;
            opened = null;
            synced = null;
        }
        if (clickTicks > 0) clickTicks--;
        NetworkManager current = mc.getNetHandler() == null ? null
            : mc.getNetHandler()
                .getNetworkManager();
        if (network != current) {
            network = current;
            if (current != null && current.channel()
                .pipeline()
                .get("worklist_storage") == null) {
                current.channel()
                    .pipeline()
                    .addBefore(
                        current.channel()
                            .pipeline()
                            .context(current)
                            .name(),
                        "worklist_storage",
                        new ChannelInboundHandlerAdapter() {

                            @Override
                            public void channelRead(ChannelHandlerContext context, Object message) throws Exception {
                                if (message instanceof S30PacketWindowItems
                                    && ((S30PacketWindowItems) message).func_148911_c() != 0) {
                                    S30PacketWindowItems contents = (S30PacketWindowItems) message;
                                    super.channelRead(
                                        context,
                                        new CraftingTransactions.AppliedPacket(
                                            contents,
                                            () -> contentsApplied(mc, current, contents)));
                                } else super.channelRead(context, message);
                            }
                        });
            }
        }
        load(mc);
        if (opened != null && (mc.thePlayer == null || opened.gui.inventorySlots != mc.thePlayer.openContainer)) {
            opened = null;
            synced = null;
        }
        if (opened != null && opened.location != null && synced == opened.gui.inventorySlots) {
            InventorySnapshots.Snapshot previous = store.snapshots.get(opened.location);
            if (previous != null && !sameContents(previous.contents, opened.slots)) {
                store.refresh(opened.snapshot(), false);
                dirty = true;
            }
        }
        if (world != null && writable && world.getTotalWorldTime() % 20 == 0) {
            for (InventorySnapshots.Snapshot snapshot : store.snapshots.values()) {
                if (!snapshot.missing && ContainerLocation.missing(world, snapshot.location)) {
                    snapshot.missing = true;
                    dirty = true;
                }
            }
        }
        if (dirty && (world == null || world.getTotalWorldTime() % 20 == 0)) save();
    }

    private static boolean sameContents(ItemStack[] previous, List<Slot> slots) {
        int index = 0;
        for (Slot slot : slots) {
            ItemStack stack = slot.getStack();
            if (stack != null && (index == previous.length || !ItemStack.areItemStacksEqual(previous[index++], stack)))
                return false;
        }
        return index == previous.length;
    }

    private void contentsApplied(Minecraft mc, NetworkManager connection, S30PacketWindowItems packet) {
        if (network != connection || mc.theWorld == null || mc.thePlayer == null) return;
        Container container = mc.thePlayer.openContainer;
        if (packet.func_148911_c() != container.windowId
            || packet.func_148910_d().length != container.inventorySlots.size()) return;
        GuiScreen screen = mc.currentScreen;
        GuiScreen parent = screen instanceof WorklistGui ? ((WorklistGui) screen).rootContainer() : screen;
        Attachment live = attachment(parent);
        if (live == null || live.gui.inventorySlots != container) return;
        boolean reopened = synced != container;
        synced = container;
        if (live.location != null) {
            load(mc);
            if (store.refresh(live.snapshot(), reopened)) save();
        }
    }

    private void load(Minecraft mc) {
        if (mc.theWorld == null || mc.thePlayer == null) return;
        Path path = ClientProxy.snapshotFile();
        if (Objects.equals(path, file)) return;
        if (dirty) save();
        file = path;
        store = new InventorySnapshots();
        warning = null;
        writable = false;
        dirty = false;
        if (path == null) return;
        try {
            store = InventorySnapshots.load(path);
            writable = true;
        } catch (IOException | RuntimeException failure) {
            warning = "Could not read the saved inventory snapshots.";
        }
    }

    boolean save() {
        if (!writable) {
            if (warning == null) warning = "No local snapshot file is available for this world.";
            return false;
        }
        try {
            store.save(file);
            dirty = false;
            warning = null;
            return true;
        } catch (IOException | RuntimeException failure) {
            warning = "Could not save inventory snapshots. Check the local config folder.";
            return false;
        }
    }

    boolean ready(Attachment live) {
        return live != null && live.location != null && synced == live.gui.inventorySlots;
    }

    Attachment attachment(GuiScreen parent) {
        Minecraft mc = Minecraft.getMinecraft();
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
        if (!backpack && !station && !chest && !binnie) return null;
        List<Slot> slots = backpack ? ContainerStorage.outputSlots(gui.inventorySlots, true)
            : ContainerStorage.slots(gui.inventorySlots, false);
        if (binnie) {
            // Binnie registers all tabs with the server at GUI initialization. The window also
            // contains local utility slots. Only count the block inventory after all slots exist.
            slots.removeIf(
                slot -> !(slot.inventory instanceof TileEntity) || !"BinnieCore:storage".equals(
                    net.minecraft.block.Block.blockRegistry
                        .getNameForObject(((TileEntity) slot.inventory).getBlockType())));
        }
        if (slots.isEmpty()) return null;
        IInventory inventory = slots.get(0).inventory;
        if (binnie && slots.size() != inventory.getSizeInventory()) return null;
        World world = mc.theWorld;
        TileEntity tile = inventory instanceof TileEntity ? (TileEntity) inventory : null;
        boolean doubleChest = false;
        if (tile instanceof TileEntityChest && station) doubleChest = slots.stream()
            .anyMatch(slot -> slot.inventory != inventory);
        if (tile == null && clickedWorld == world && clickTicks > 0) {
            TileEntity clicked = world.getTileEntity(clickedX, clickedY, clickedZ);
            if (gui instanceof GuiChest && clicked instanceof TileEntityChest) {
                tile = clicked;
                doubleChest = slots.size() == 54;
            } else if (backpack && clicked != null
                && clicked.getClass()
                    .getName()
                    .equals("com.darkona.adventurebackpack.block.TileAdventureBackpack"))
                tile = clicked;
        }
        boolean complete = !station || completeStationStorage(slots, doubleChest);
        String location = complete && tile != null && tile.getWorldObj() == world
            ? ContainerLocation.at(world, tile.xCoord, tile.yCoord, tile.zCoord, doubleChest)
            : null;
        String name;
        if (binnie && tile != null)
            name = new ItemStack(tile.getBlockType(), 1, tile.getBlockMetadata()).getDisplayName();
        else if (backpack) name = "Adventure Backpack";
        else name = inventory.hasCustomInventoryName() ? inventory.getInventoryName()
            : net.minecraft.util.StatCollector.translateToLocal(inventory.getInventoryName());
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

    ItemStack[] accounting(GuiScreen parent, String group) {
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
        return store.accounting(group, playerAndGridStorage, liveStock, this::missing);
    }
}
