package com.benbernard.machineworklist;

import static org.junit.Assert.*;

import java.lang.reflect.Proxy;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.INetHandlerPlayClient;
import net.minecraft.network.play.client.C0EPacketClickWindow;
import net.minecraft.network.play.server.S2FPacketSetSlot;
import net.minecraft.network.play.server.S30PacketWindowItems;
import net.minecraft.network.play.server.S32PacketConfirmTransaction;

import codechicken.nei.api.IGuiContainerOverlay;
import codechicken.nei.recipe.ContainerRecipe;
import io.netty.channel.embedded.EmbeddedChannel;

/** Regression fixtures using the real Minecraft receive queue and container packet handlers. */
public final class DesyncAuditProbe {

    private static final class Connection {

        final NetworkManager network = new NetworkManager(true);
        final EmbeddedChannel channel = new EmbeddedChannel(network);
        final CraftingTransactions transactions;
        int slotsApplied;
        int confirmationsApplied;
        int requests;

        Connection() {
            this(null, null);
        }

        Connection(StoragePackets.Listener observer, Container container) {
            if (observer != null) StoragePackets.install(network, observer);
            transactions = new CraftingTransactions(
                network,
                7,
                container == null ? 1 : container.inventorySlots.size(),
                () -> this.requests++);
            network.setNetHandler(
                (INetHandlerPlayClient) Proxy.newProxyInstance(
                    getClass().getClassLoader(),
                    new Class<?>[] { INetHandlerPlayClient.class },
                    (proxy, method, args) -> {
                        if (method.getName()
                            .equals("handleSetSlot")) slotsApplied++;
                        if (method.getName()
                            .equals("handleConfirmTransaction")) confirmationsApplied++;
                        if (container != null && method.getName()
                            .equals("handleWindowItems")) {
                            S30PacketWindowItems packet = (S30PacketWindowItems) args[0];
                            if (packet.func_148911_c() == container.windowId)
                                container.putStacksInSlots(packet.func_148910_d());
                        }
                        return null;
                    }));
            transactions.begin();
            channel.writeOutbound(new C0EPacketClickWindow(7, 0, 0, 1, null, (short) 23));
            transactions.seal();
            channel.runPendingTasks();
        }

        void close() {
            transactions.close();
            assertNull(
                channel.pipeline()
                    .context("worklist_transactions"));
            channel.finish();
        }

        void snapshot(int window, int slots) {
            channel.writeInbound(
                new S30PacketWindowItems(
                    window,
                    java.util.Collections.nCopies(slots, (net.minecraft.item.ItemStack) null)));
        }

        void cursor() {
            channel.writeInbound(new S2FPacketSetSlot(-1, -1, null));
        }
    }

    static void selectedActivationRefreshesOnlyChangedInventory(WorklistPlan plan) throws Exception {
        try (Client c = new Client()) {
            net.minecraft.item.ItemStack[] inventory = {
                new net.minecraft.item.ItemStack(net.minecraft.init.Items.iron_ingot, 4) };
            WorklistScreen owner = new WorklistScreen(null, plan) {

                @Override
                net.minecraft.item.ItemStack[] availableInventory() {
                    return new net.minecraft.item.ItemStack[] { inventory[0].copy() };
                }
            };
            owner.mc = c.mc;
            java.lang.reflect.Field unsafeField = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            unsafeField.setAccessible(true);
            sun.misc.Unsafe unsafe = (sun.misc.Unsafe) unsafeField.get(null);
            setField(GuiScreen.class, owner, "fontRendererObj", unsafe.allocateInstance(HeadlessFont.class));
            WorklistPlan.Step selected = plan.calculate(inventory)
                .get(0);
            setField(WorklistScreen.class, owner, "selected", selected);
            setField(WorklistScreen.class, owner, "previousInventory", owner.availableInventory());
            java.lang.reflect.Field selection = WorklistScreen.class.getDeclaredField("selected");
            selection.setAccessible(true);
            owner.refreshSelected();
            assertSame(selected, selection.get(owner));
            inventory[0].stackSize--;
            owner.refreshSelected();
            assertNotSame(selected, selection.get(owner));
            selected = (WorklistPlan.Step) selection.get(owner);
            inventory[0].setTagCompound(new net.minecraft.nbt.NBTTagCompound());
            inventory[0].getTagCompound()
                .setInteger("changed", 1);
            owner.refreshSelected();
            assertNotSame(selected, selection.get(owner));
            selected = (WorklistPlan.Step) selection.get(owner);
            owner.refreshSelected();
            assertSame(selected, selection.get(owner));
            // A displayed error must be retried, even if stock happens to be unchanged.
            setField(WorklistScreen.class, owner, "error", "previous calculation failed");
            owner.refreshSelected();
            assertNotSame(selected, selection.get(owner));
        }
    }

    static void assistedResultsRequireExactNonceAndAppliedRepair() throws Exception {
        try (Client c = new Client()) {
            Container window = new net.minecraft.inventory.ContainerPlayer(
                c.mc.thePlayer.inventory,
                false,
                c.mc.thePlayer);
            c.mc.thePlayer.inventoryContainer = window;
            c.mc.thePlayer.openContainer = window;
            c.mc.thePlayer.inventory.mainInventory[9] = new ItemStack(net.minecraft.init.Items.iron_ingot, 16);
            java.util.List<net.minecraft.network.PacketBuffer> sent = new java.util.ArrayList<>();
            ClientCraftingNetwork protocol = new ClientCraftingNetwork(
                c.network,
                out -> sent.add(new net.minecraft.network.PacketBuffer(out.copy())));
            setField(ClientCraftingNetwork.class, null, "active", protocol);
            setField(ClientCraftingNetwork.class, protocol, "window", window);
            setField(ClientCraftingNetwork.class, protocol, "executionSupported", true);
            setField(ClientCraftingNetwork.class, protocol, "session", 11L);
            setField(ClientCraftingNetwork.class, protocol, "token", 12L);
            setField(ClientCraftingNetwork.class, protocol, "windowId", 0);
            setField(ClientCraftingNetwork.class, protocol, "slots", window.inventorySlots.size());
            CraftingTransactions observer = new CraftingTransactions(c.network, window);
            observer.begin();
            assertTrue(observer.admitServerBatch()); // admission sends no readback; the server still validates the
                                                     // batch
            observer.begin();
            for (int slot : new int[] { 9, 10 }) {
                ItemStack returned = window.slotClick(slot, 0, 0, c.mc.thePlayer);
                c.channel.writeOutbound(new C0EPacketClickWindow(0, slot, 0, 0, returned, (short) slot));
            }
            assertNull(c.channel.readOutbound()); // prediction clicks never reached the server as vanilla writes
            assertTrue(observer.refusing()); // even an unsealed prediction holds the close lock
            observer.sealOrderedTransfer();
            c.channel.runPendingTasks();
            net.minecraft.network.PacketBuffer wire = sent.get(sent.size() - 1);
            assertEquals(CraftingProtocol.EXECUTE, CraftingProtocol.type(wire));
            CraftingProtocol.Request request = CraftingProtocol.decode(wire, false);
            assertEquals(2, request.clicks.size());
            java.lang.reflect.Field assisted = CraftingTransactions.class.getDeclaredField("assisted");
            assisted.setAccessible(true);
            ClientCraftingNetwork.Transfer transfer = (ClientCraftingNetwork.Transfer) assisted.get(observer);
            CraftingProtocol.Response stale = new CraftingProtocol.Response();
            stale.session = 11;
            stale.token = 12;
            stale.nonce = request.nonce + 1;
            stale.window = 0;
            stale.status = CraftingProtocol.OK;
            stale.contents = new ItemStack[window.inventorySlots.size()];
            stale.contents[9] = new ItemStack(net.minecraft.init.Items.diamond, 64);
            byte[] predicted = InventoryFingerprint.window(window, null);
            transfer.apply(stale);
            assertFalse(observer.ready());
            assertTrue(observer.refusing());
            assertArrayEquals(predicted, InventoryFingerprint.window(window, null));
            stale.nonce = request.nonce;
            stale.executed = 2;
            stale.contents[9] = null;
            stale.contents[10] = new ItemStack(net.minecraft.init.Items.iron_ingot, 16);
            transfer.apply(stale);
            assertTrue(observer.ready());
            assertFalse(observer.refusing());
            observer.begin();
            for (int slot : new int[] { 10, 9 }) {
                ItemStack returned = window.slotClick(slot, 0, 0, c.mc.thePlayer);
                c.channel.writeOutbound(new C0EPacketClickWindow(0, slot, 0, 0, returned, (short) (slot + 100)));
            }
            observer.sealOrderedTransfer();
            c.channel.runPendingTasks();
            net.minecraft.network.PacketBuffer secondWire = sent.get(sent.size() - 1);
            assertEquals(CraftingProtocol.EXECUTE, CraftingProtocol.type(secondWire));
            CraftingProtocol.Request second = CraftingProtocol.decode(secondWire, false);
            transfer.apply(stale); // a previously accepted result cannot satisfy another batch
            assertFalse(observer.ready());
            assertTrue(observer.refusing());
            assertEquals(16, c.mc.thePlayer.inventory.mainInventory[9].stackSize);
            // A matching refusal applies the server snapshot before reporting recovery/unlocking.
            stale.contents = new ItemStack[window.inventorySlots.size()];
            stale.contents[10] = new ItemStack(net.minecraft.init.Items.iron_ingot, 16);
            stale.nonce = second.nonce;
            stale.status = CraftingProtocol.REFUSED;
            stale.executed = 0;
            transfer.apply(stale);
            assertTrue(observer.rejected());
            assertFalse(observer.refusing());
            assertNull(c.mc.thePlayer.inventory.mainInventory[9]);
            assertEquals(16, c.mc.thePlayer.inventory.mainInventory[10].stackSize);
            observer.close();
            setField(ClientCraftingNetwork.class, null, "active", null);
        }
    }

    static void assistedRetirementRequiresRepairBeforeNewWindowInput() throws Exception {
        try (Client c = new Client()) {
            Container window = new net.minecraft.inventory.ContainerPlayer(
                c.mc.thePlayer.inventory,
                false,
                c.mc.thePlayer);
            c.mc.thePlayer.inventoryContainer = window;
            c.mc.thePlayer.openContainer = window;
            c.mc.thePlayer.inventory.mainInventory[9] = new ItemStack(net.minecraft.init.Items.iron_ingot, 16);
            java.util.List<net.minecraft.network.PacketBuffer> sent = new java.util.ArrayList<>();
            ClientCraftingNetwork protocol = new ClientCraftingNetwork(
                c.network,
                out -> sent.add(new net.minecraft.network.PacketBuffer(out.copy())));
            setField(ClientCraftingNetwork.class, null, "active", protocol);
            setField(ClientCraftingNetwork.class, protocol, "window", window);
            setField(ClientCraftingNetwork.class, protocol, "executionSupported", true);
            setField(ClientCraftingNetwork.class, protocol, "session", 11L);
            setField(ClientCraftingNetwork.class, protocol, "token", 12L);
            setField(ClientCraftingNetwork.class, protocol, "windowId", 0);
            setField(ClientCraftingNetwork.class, protocol, "slots", window.inventorySlots.size());
            ClientCraftingNetwork.Transfer transfer = ClientCraftingNetwork.attach(c.network, window);
            transfer.begin();
            ItemStack returned = window.slotClick(9, 0, 0, c.mc.thePlayer);
            transfer.capture(new C0EPacketClickWindow(0, 9, 0, 0, returned, (short) 1));
            transfer.seal();
            c.channel.runPendingTasks();
            c.channel.writeInbound(new net.minecraft.network.play.server.S2EPacketCloseWindow(0));
            c.network.processReceivedPackets();
            GuiContainer gui = new net.minecraft.client.gui.inventory.GuiInventory(c.mc.thePlayer);
            assertTrue(ClientCraftingNetwork.blocksInput(gui));
            CraftingProtocol.Response old = new CraftingProtocol.Response();
            old.session = 11;
            old.token = 12;
            old.nonce = 1;
            old.window = 0;
            old.status = CraftingProtocol.OK;
            old.contents = new ItemStack[window.inventorySlots.size()];
            old.contents[9] = new ItemStack(net.minecraft.init.Items.diamond);
            transfer.apply(old);
            assertTrue(ClientCraftingNetwork.blocksInput(gui));
            assertNull(c.mc.thePlayer.inventory.mainInventory[9]); // old response did not overwrite predicted state
            setField(ClientCraftingNetwork.class, protocol, "token", 13L);
            ClientCraftingNetwork.tick(c.mc);
            c.channel.runPendingTasks();
            net.minecraft.network.PacketBuffer wire = sent.get(sent.size() - 1);
            assertEquals(CraftingProtocol.REPAIR, CraftingProtocol.type(wire));
            CraftingProtocol.Request request = CraftingProtocol.decode(wire, true);
            java.lang.reflect.Field pending = ClientCraftingNetwork.class.getDeclaredField("transfer");
            pending.setAccessible(true);
            ClientCraftingNetwork.Transfer repair = (ClientCraftingNetwork.Transfer) pending.get(protocol);
            CraftingProtocol.Response fixed = new CraftingProtocol.Response();
            fixed.session = request.session;
            fixed.token = request.token;
            fixed.nonce = request.nonce;
            fixed.window = 0;
            fixed.status = CraftingProtocol.REFUSED;
            fixed.contents = new ItemStack[window.inventorySlots.size()];
            fixed.contents[9] = new ItemStack(net.minecraft.init.Items.iron_ingot, 16);
            repair.apply(fixed);
            assertFalse(ClientCraftingNetwork.blocksInput(gui));
            assertNull(c.mc.thePlayer.inventory.getItemStack());
            assertEquals(16, c.mc.thePlayer.inventory.mainInventory[9].stackSize);
            setField(ClientCraftingNetwork.class, null, "active", null);
        }
    }

    static void acknowledgmentBeforeDelayedSlots() {
        Connection c = new Connection();
        try {
            c.channel.writeInbound(new S32PacketConfirmTransaction(7, (short) 23, true));
            c.network.processReceivedPackets();
            assertFalse(c.transactions.ready());
            assertEquals(1, c.requests);
            c.network.processReceivedPackets(); // next tick, final slot packet has not arrived
            for (int i = 0; i < 20; i++) assertFalse(c.transactions.ready());
            assertEquals(1, c.confirmationsApplied);
            assertEquals(0, c.slotsApplied);
            c.channel.writeInbound(new S2FPacketSetSlot(7, 1, null));
            c.network.processReceivedPackets();
            assertEquals(1, c.slotsApplied);
            assertFalse(c.transactions.ready()); // a single grid update is not the complete response
            c.snapshot(7, 1);
            assertFalse(c.transactions.ready()); // received on Netty but not applied
            c.network.processReceivedPackets();
            assertFalse(c.transactions.ready()); // full contents still need the matching cursor response
            c.cursor();
            assertFalse(c.transactions.ready());
            c.network.processReceivedPackets();
            assertTrue(c.transactions.ready());
            assertEquals(1, c.requests);
        } finally {
            c.close();
        }
    }

    static void acknowledgmentBeforeQueuedPacketsApplied() {
        Connection c = new Connection();
        try {
            // Unrelated world traffic can already be queued ahead of the inventory response.
            for (int i = 0; i < 2500; i++) c.channel.writeInbound(new S32PacketConfirmTransaction(8, (short) i, true));
            c.snapshot(7, 1);
            c.cursor(); // these arrived before the request and cannot settle it
            c.channel.writeInbound(new S32PacketConfirmTransaction(7, (short) 23, true));
            c.channel.writeInbound(new S2FPacketSetSlot(7, 1, null));
            assertEquals(1, c.requests);
            assertEquals(0, c.confirmationsApplied);
            c.network.processReceivedPackets();
            assertFalse(c.transactions.ready());
            c.network.processReceivedPackets();
            assertFalse(c.transactions.ready());
            assertEquals(1, c.requests);
            assertEquals(2002, c.confirmationsApplied);
            assertEquals(0, c.slotsApplied);
            c.network.processReceivedPackets();
            assertEquals(2501, c.confirmationsApplied);
            assertEquals(2, c.slotsApplied);
            assertFalse(c.transactions.ready());
            assertEquals(1, c.requests);
            c.snapshot(7, 1);
            c.cursor();
            c.network.processReceivedPackets();
            assertTrue(c.transactions.ready());
        } finally {
            c.close();
        }
    }

    static void snapshotAndCraftingObserveSameWindowContents() throws Exception {
        Minecraft mc = headlessClient();
        net.minecraft.inventory.InventoryBasic inventory = new net.minecraft.inventory.InventoryBasic("audit", true, 1);
        GuiContainer gui = new net.minecraft.client.gui.inventory.GuiChest(mc.thePlayer.inventory, inventory);
        Container window = gui.inventorySlots;
        window.windowId = 7;
        mc.thePlayer.openContainer = window;
        mc.currentScreen = gui;

        RememberedStorage storage = new RememberedStorage();
        String key = ContainerLocation.key(0, "0,64,0", "", "minecraft:chest");
        Slot source = window.getSlot(0);
        RememberedStorage.Attachment attached = new RememberedStorage.Attachment(
            gui,
            java.util.Collections.singletonList(source),
            key,
            "Chest",
            false);
        java.lang.reflect.Field opened = RememberedStorage.class.getDeclaredField("opened");
        opened.setAccessible(true);
        opened.set(storage, attached);
        storage.store.capture(attached.snapshot(), "group");

        Connection c = new Connection(new StoragePackets.Listener() {

            @Override
            public boolean accepts(int id, int sizeOrSlot, boolean full) {
                return storage.acceptsWindowPacket(mc, id, sizeOrSlot, full);
            }

            @Override
            public void applied(int id, int sizeOrSlot, boolean full) {
                storage.windowApplied(mc, id, sizeOrSlot, full);
            }
        }, window);
        try {
            source.putStack(new net.minecraft.item.ItemStack(net.minecraft.init.Items.diamond, 2));
            c.snapshot(8, window.inventorySlots.size());
            c.snapshot(7, 1);
            c.snapshot(7, window.inventorySlots.size() + 1);
            c.network.processReceivedPackets();
            assertFalse(storage.ready(attached));
            assertEquals(2, source.getStack().stackSize);

            // The matching packet really changes the slots and also settles a crafting request.
            c.channel.writeInbound(new S32PacketConfirmTransaction(7, (short) 23, true));
            c.network.processReceivedPackets();
            assertFalse(c.transactions.ready());
            java.util.List<net.minecraft.item.ItemStack> contents = new java.util.ArrayList<>(
                java.util.Collections.nCopies(window.inventorySlots.size(), null));
            contents.set(0, new net.minecraft.item.ItemStack(net.minecraft.init.Items.diamond, 3));
            c.channel.writeInbound(new S30PacketWindowItems(7, contents));
            c.cursor();
            assertFalse(storage.ready(attached));
            c.network.processReceivedPackets();
            assertTrue(storage.ready(attached));
            assertTrue(c.transactions.ready());
            assertEquals(3, storage.store.selected("group").contents[0].stackSize);

            // Vanilla predicts this withdrawal locally, then Escape resets the container before the next tick.
            mc.thePlayer.inventory.setInventorySlotContents(
                0,
                source.getStack()
                    .copy());
            source.putStack(null);
            mc.thePlayer.openContainer = mc.thePlayer.inventoryContainer;
            storage.guiOpening(mc, null);
            assertEquals(0, storage.store.selected("group").contents.length);
            assertEquals(3, mc.thePlayer.inventory.getStackInSlot(0).stackSize);
        } finally {
            c.close();
        }
    }

    private static Minecraft headlessClient() throws Exception {
        java.lang.reflect.Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        sun.misc.Unsafe unsafe = (sun.misc.Unsafe) field.get(null);
        Minecraft mc = (Minecraft) unsafe.allocateInstance(Minecraft.class);
        mc.thePlayer = (EntityClientPlayerMP) unsafe.allocateInstance(EntityClientPlayerMP.class);
        mc.thePlayer.inventory = new net.minecraft.entity.player.InventoryPlayer(mc.thePlayer);
        mc.theWorld = (net.minecraft.client.multiplayer.WorldClient) unsafe
            .allocateInstance(net.minecraft.client.multiplayer.WorldClient.class);
        return mc;
    }

    static void recipeReturnRestoresRealContainer() throws Exception {
        // Allocate headless objects: no Minecraft constructor, OpenGL, world or account access.
        java.lang.reflect.Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        sun.misc.Unsafe unsafe = (sun.misc.Unsafe) field.get(null);
        Minecraft mc = (Minecraft) unsafe.allocateInstance(Minecraft.class);
        mc.thePlayer = (EntityClientPlayerMP) unsafe.allocateInstance(EntityClientPlayerMP.class);
        net.minecraft.inventory.InventoryBasic inventory = new net.minecraft.inventory.InventoryBasic("audit", true, 1);
        Container real = new Container() {

            {
                addSlotToContainer(new net.minecraft.inventory.Slot(inventory, 0, 0, 0));
            }

            @Override
            public boolean canInteractWith(EntityPlayer player) {
                return true;
            }
        };
        real.windowId = 7;
        GuiContainer original = new GuiContainer(real) {

            @Override
            protected void drawGuiContainerBackgroundLayer(float f, int x, int y) {}
        };
        original.mc = mc;
        original.initGui();
        assertSame(real, mc.thePlayer.openContainer);

        WorklistGui worklist = new WorklistGui() {

            @Override
            protected GuiScreen parentScreen() {
                return original;
            }
        };
        worklist.mc = mc;
        mc.currentScreen = worklist;
        GuiContainer destination = worklist.recipeReturnTarget(mc.thePlayer, mc.currentScreen);
        assertSame(original, destination);
        assertFalse(IGuiContainerOverlay.class.isAssignableFrom(WorklistGui.class));

        // NEI is now opened from the real container, so its normal return target restores the window.
        mc.thePlayer.openContainer = new ContainerRecipe();
        destination.initGui();
        assertSame(real, mc.thePlayer.openContainer);

        java.util.List<net.minecraft.network.Packet> replies = new java.util.ArrayList<>();
        net.minecraft.client.network.NetHandlerPlayClient handler = new net.minecraft.client.network.NetHandlerPlayClient(
            mc,
            null,
            null) {

            @Override
            public void addToSendQueue(net.minecraft.network.Packet packet) {
                replies.add(packet);
            }
        };
        handler.handleSetSlot(
            new S2FPacketSetSlot(7, 0, new net.minecraft.item.ItemStack(net.minecraft.init.Items.stick)));
        handler.handleConfirmTransaction(new S32PacketConfirmTransaction(7, (short) 24, false));
        assertNotNull(inventory.getStackInSlot(0));
        assertEquals(1, replies.size());
        assertTrue(replies.get(0) instanceof net.minecraft.network.play.client.C0FPacketConfirmTransaction);

        assertTrue(CraftingInventory.usableFrom(original, worklist, mc.thePlayer));
        assertFalse(CraftingInventory.usableFrom(original, null, mc.thePlayer));
        assertFalse(CraftingInventory.usableFrom(original, new GuiScreen(), mc.thePlayer));
        mc.thePlayer.openContainer = new ContainerRecipe();
        mc.thePlayer.openContainer.windowId = 7; // matching numeric IDs do not make an old container valid
        assertFalse(CraftingInventory.usableFrom(original, worklist, mc.thePlayer));
        assertNull(worklist.recipeReturnTarget(mc.thePlayer, worklist));
    }

    static void wrongSnapshotAndRejectionNeverAdvance() {
        Connection c = new Connection();
        try {
            c.channel.writeInbound(new S32PacketConfirmTransaction(7, (short) 23, true));
            c.network.processReceivedPackets();
            assertFalse(c.transactions.ready());
            c.snapshot(8, 1);
            c.cursor();
            c.snapshot(7, 2);
            c.cursor();
            c.network.processReceivedPackets();
            assertFalse(c.transactions.ready());
            c.snapshot(7, 1);
            c.cursor();
            c.network.processReceivedPackets();
            assertTrue(c.transactions.ready());
            c.transactions.begin();
            c.channel.writeOutbound(new C0EPacketClickWindow(7, 0, 0, 1, null, (short) 24));
            c.transactions.seal();
            c.channel.runPendingTasks();
            c.channel.writeInbound(new S32PacketConfirmTransaction(7, (short) 24, false));
            assertFalse(c.transactions.rejected()); // rejection is not acted upon before vanilla sees it
            c.network.processReceivedPackets();
            assertFalse(c.transactions.rejected());
            assertFalse(c.transactions.ready());
            assertEquals(2, c.requests);
            c.snapshot(7, 1);
            c.cursor();
            c.network.processReceivedPackets();
            assertTrue(c.transactions.rejected());
            assertFalse(c.transactions.ready());
        } finally {
            c.close();
        }
    }

    static void closingObserverDoesNotDiscardQueuedPackets() {
        Connection c = new Connection();
        c.channel.writeInbound(new S32PacketConfirmTransaction(7, (short) 23, false));
        c.channel.writeInbound(new S2FPacketSetSlot(7, 0, null));
        c.transactions.close();
        c.network.processReceivedPackets();
        assertEquals(1, c.confirmationsApplied);
        assertEquals(1, c.slotsApplied);
        assertFalse(c.transactions.ready());
        assertEquals(0, c.requests);
        c.channel.finish();
    }

    private static final class HeadlessFont extends net.minecraft.client.gui.FontRenderer {

        private HeadlessFont() {
            super(null, null, null, false);
        }

        @Override
        public java.util.List<String> listFormattedStringToWidth(String text, int width) {
            return java.util.Collections.singletonList(text);
        }
    }

    /** Only rendering is replaced. Container closing and packet handlers are the real Minecraft code. */
    private static final class HeadlessMinecraft extends Minecraft {

        private HeadlessMinecraft() {
            super(null, 0, 0, false, false, null, null, null, null, "", null, "");
        }

        @Override
        public void displayGuiScreen(GuiScreen screen) {
            currentScreen = screen;
            if (screen != null) screen.mc = this;
            if (screen instanceof GuiContainer) thePlayer.openContainer = ((GuiContainer) screen).inventorySlots;
        }
    }

    private static final class HeadlessPlayer extends EntityClientPlayerMP {

        private HeadlessPlayer() {
            super(null, null, null, null, null);
        }

        @Override
        public void addChatMessage(net.minecraft.util.IChatComponent message) {}
    }

    private static void setField(Class<?> type, Object target, String name, Object value) throws Exception {
        java.lang.reflect.Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static final class Client implements AutoCloseable {

        final NetworkManager network = new NetworkManager(true);
        final EmbeddedChannel channel = new EmbeddedChannel(network);
        final java.util.List<net.minecraft.network.Packet> sent = new java.util.ArrayList<>();
        final Minecraft previous = Minecraft.getMinecraft();
        final HeadlessMinecraft mc;

        Client() throws Exception {
            java.lang.reflect.Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            sun.misc.Unsafe unsafe = (sun.misc.Unsafe) field.get(null);
            mc = (HeadlessMinecraft) unsafe.allocateInstance(HeadlessMinecraft.class);
            mc.gameSettings = (net.minecraft.client.settings.GameSettings) unsafe
                .allocateInstance(net.minecraft.client.settings.GameSettings.class);
            mc.gameSettings.keyBindInventory = new net.minecraft.client.settings.KeyBinding("inventory", 18, "test");
            mc.thePlayer = (HeadlessPlayer) unsafe.allocateInstance(HeadlessPlayer.class);
            mc.thePlayer.inventory = new net.minecraft.entity.player.InventoryPlayer(mc.thePlayer);
            mc.thePlayer.inventoryContainer = container(0);
            mc.thePlayer.openContainer = mc.thePlayer.inventoryContainer;
            net.minecraft.entity.DataWatcher watcher = new net.minecraft.entity.DataWatcher(mc.thePlayer);
            watcher.addObject(6, 20.0F);
            setField(net.minecraft.entity.Entity.class, mc.thePlayer, "dataWatcher", watcher);
            setField(net.minecraft.client.entity.EntityPlayerSP.class, mc.thePlayer, "mc", mc);
            net.minecraft.client.network.NetHandlerPlayClient handler = new net.minecraft.client.network.NetHandlerPlayClient(
                mc,
                null,
                network) {

                @Override
                public void addToSendQueue(net.minecraft.network.Packet packet) {
                    sent.add(packet);
                    channel.writeOutbound(packet);
                }
            };
            setField(EntityClientPlayerMP.class, mc.thePlayer, "sendQueue", handler);
            network.setNetHandler(handler);
            setField(Minecraft.class, null, "theMinecraft", mc);
        }

        Container container(int window) {
            Container container = new Container() {

                @Override
                public boolean canInteractWith(EntityPlayer player) {
                    return true;
                }
            };
            container.windowId = window;
            return container;
        }

        GuiContainer gui(Container container) {
            GuiContainer gui = new GuiContainer(container) {

                @Override
                protected void drawGuiContainerBackgroundLayer(float f, int x, int y) {}
            };
            gui.mc = mc;
            return gui;
        }

        WorklistScreen worklist(GuiContainer gui) throws Exception {
            WorklistScreen owner = new WorklistScreen(gui, null);
            owner.mc = mc;
            return owner;
        }

        @Override
        public void close() throws Exception {
            mc.thePlayer = null;
            CraftingSession.tick();
            channel.finish();
            setField(Minecraft.class, null, "theMinecraft", previous);
        }
    }

    static void worldAndCommandEntryCloseOrphanedContainer() throws Exception {
        try (Client c = new Client()) {
            c.mc.thePlayer.openContainer = c.container(7); // e.g. an old backpack window
            GuiContainer inventory = ClientProxy.openPlayerInventory(c.mc);
            assertTrue(inventory instanceof net.minecraft.client.gui.inventory.GuiInventory);
            assertSame(c.mc.thePlayer.inventoryContainer, inventory.inventorySlots);
            assertSame(inventory, c.mc.currentScreen);
            assertEquals(1, c.sent.size());
            assertTrue(c.sent.get(0) instanceof net.minecraft.network.play.client.C0DPacketCloseWindow);

            c.mc.currentScreen = new net.minecraft.client.gui.GuiChat();
            Container orphan = c.container(8);
            c.mc.thePlayer.openContainer = orphan;
            ClientProxy.queueCommand(null);
            assertSame(orphan, c.mc.thePlayer.openContainer); // queuing must not initialize a GuiInventory
            assertEquals(1, c.sent.size());
            c.mc.currentScreen = null; // GuiChat closes before END tick
            new ClientProxy().tick(
                new cpw.mods.fml.common.gameevent.TickEvent.ClientTickEvent(
                    cpw.mods.fml.common.gameevent.TickEvent.Phase.END));
            assertEquals(2, c.sent.size());
            assertTrue(c.sent.get(1) instanceof net.minecraft.network.play.client.C0DPacketCloseWindow);
            assertTrue(c.mc.currentScreen instanceof GroupScreen);
            assertTrue(
                ((WorklistGui) c.mc.currentScreen)
                    .rootContainer() instanceof net.minecraft.client.gui.inventory.GuiInventory);
            assertSame(c.mc.thePlayer.inventoryContainer, c.mc.thePlayer.openContainer);
        }
    }

    static void staleWorklistClosesServerWindowAndCannotCraft() throws Exception {
        try (Client c = new Client()) {
            GuiContainer original = c.gui(c.container(7));
            WorklistScreen owner = c.worklist(original);
            Container replacement = c.container(7);
            c.mc.thePlayer.openContainer = replacement;
            c.mc.currentScreen = owner;
            codechicken.nei.NEIClientConfig.hasSMPCounterpart = true;
            CraftingSession.start(owner, original, null, null, 1);
            assertFalse(CraftingSession.running());
            assertSame(replacement, c.mc.thePlayer.openContainer);
            assertSame(owner, c.mc.currentScreen);
            assertTrue(c.sent.isEmpty());
            owner.closeWorklist();
            assertNull(c.mc.currentScreen);
            assertSame(c.mc.thePlayer.inventoryContainer, c.mc.thePlayer.openContainer);
            assertEquals(1, c.sent.size());
            assertTrue(c.sent.get(0) instanceof net.minecraft.network.play.client.C0DPacketCloseWindow);
        }
    }

    static void overlayRecordsEqualToolSourcesDuringActualFill() throws Exception {
        try (Client c = new Client()) {
            net.minecraft.item.Item tool = new NeiChainIntegrationTest.ReturningTool() {

                @Override
                public net.minecraft.item.ItemStack getContainerItem(net.minecraft.item.ItemStack stack) {
                    return super.getContainerItem(stack.copy());
                }
            };
            net.minecraft.inventory.InventoryBasic storage = new net.minecraft.inventory.InventoryBasic(
                "Storage",
                false,
                4);
            net.minecraft.inventory.InventoryBasic matrix = new net.minecraft.inventory.InventoryBasic(
                "Grid",
                false,
                2);
            Container window = new Container() {

                {
                    addSlotToContainer(new Slot(storage, 0, 0, 0));
                    addSlotToContainer(new Slot(storage, 1, 0, 0));
                    addSlotToContainer(new Slot(c.mc.thePlayer.inventory, 9, 0, 0));
                    addSlotToContainer(new Slot(c.mc.thePlayer.inventory, 10, 0, 0));
                    addSlotToContainer(new Slot(matrix, 0, 30, 17));
                    addSlotToContainer(new Slot(matrix, 1, 48, 17));
                }

                public boolean canInteractWith(EntityPlayer player) {
                    return true;
                }
            };
            GuiContainer gui = c.gui(window);
            c.mc.currentScreen = gui;
            c.mc.thePlayer.openContainer = window;
            c.mc.playerController = new net.minecraft.client.multiplayer.PlayerControllerMP(
                c.mc,
                c.mc.thePlayer.sendQueue) {

                @Override
                public net.minecraft.item.ItemStack windowClick(int id, int slot, int button, int mode,
                    EntityPlayer player) {
                    return player.openContainer.slotClick(slot, button, mode, player);
                }
            };
            codechicken.nei.recipe.IRecipeHandler recipe = new NeiChainIntegrationTest.ShapedRecipeHandler(
                new net.minecraft.item.ItemStack(net.minecraft.init.Items.gold_ingot)) {

                @Override
                public java.util.List<codechicken.nei.PositionedStack> getIngredientStacks(int index) {
                    return java.util.Arrays.asList(
                        new codechicken.nei.PositionedStack(new net.minecraft.item.ItemStack(tool), 25, 6),
                        new codechicken.nei.PositionedStack(new net.minecraft.item.ItemStack(tool), 43, 6));
                }
            };
            for (boolean playerOrigin : new boolean[] { false, true }) {
                for (Slot slot : window.inventorySlots) slot.putStack(null);
                Slot first = window.getSlot(playerOrigin ? 2 : 0);
                Slot second = window.getSlot(1);
                first.putStack(new net.minecraft.item.ItemStack(tool));
                second.putStack(new net.minecraft.item.ItemStack(tool));
                CraftingToolReturns returns = CraftingToolReturns.capture(gui);
                assertNotNull(returns);
                ToolTrackingOverlay overlay = new ToolTrackingOverlay(5, 11, returns) {

                    @Override
                    public boolean canMoveFrom(Slot slot, GuiContainer screen) {
                        super.canMoveFrom(slot, screen);
                        return slot.inventory != matrix;
                    }
                };
                assertEquals(1, overlay.transferRecipe(gui, recipe, 0, 1));
                assertNull(first.getStack());
                assertNull(second.getStack());
                assertNotNull(matrix.getStackInSlot(0));
                assertNotNull(matrix.getStackInSlot(1));
                // Simulate the two ordinary container-item returns with equal wear.
                for (int i = 0; i < 2; i++) {
                    net.minecraft.item.ItemStack used = tool.getContainerItem(matrix.getStackInSlot(i));
                    matrix.setInventorySlotContents(i, null);
                    window.getSlot(2 + i)
                        .putStack(used);
                }
                assertEquals(CraftingToolReturns.Result.RETURNED, returns.restore(CraftingSpace.transfer(gui), 1));
                assertEquals(
                    1,
                    first.getStack()
                        .getItemDamage());
                assertEquals(
                    1,
                    second.getStack()
                        .getItemDamage());
                assertNull(c.mc.thePlayer.inventory.getItemStack());
            }
        }
    }

    static void rejectionKeepsInputBlockedUntilRepair() throws Exception {
        rejectionKeepsInputBlockedUntilRepair(false, false);
    }

    static void rejectionBlocksCloseAndReopenUntilRepair() throws Exception {
        rejectionKeepsInputBlockedUntilRepair(true, false);
        rejectionKeepsInputBlockedUntilRepair(true, true);
    }

    private static void rejectionKeepsInputBlockedUntilRepair(boolean closeKeys, boolean disconnect) throws Exception {
        try (Client c = new Client()) {
            codechicken.nei.NEIClientConfig.hasSMPCounterpart = true;
            int window = closeKeys ? 0 : 7;
            GuiContainer original = c.gui(closeKeys ? c.mc.thePlayer.inventoryContainer : c.container(window));
            WorklistScreen owner = c.worklist(original);
            c.mc.thePlayer.openContainer = original.inventorySlots;
            c.mc.currentScreen = owner;
            CraftingSession.start(owner, original, null, null, 1);
            CraftingTransactions observer = (CraftingTransactions) c.channel.pipeline()
                .get("worklist_transactions");
            setField(CraftingTransactions.class, observer, "requestSnapshot", (Runnable) () -> {});
            c.channel.runPendingTasks();
            c.channel.writeInbound(new S30PacketWindowItems(window, java.util.Collections.emptyList()));
            c.channel.writeInbound(new S2FPacketSetSlot(-1, -1, null));
            c.network.processReceivedPackets();
            assertTrue(observer.ready());
            observer.begin();
            c.channel.writeOutbound(new C0EPacketClickWindow(window, 0, 0, 0, null, (short) 41));
            observer.sealOrderedTransfer();
            c.channel.runPendingTasks();
            c.channel.writeInbound(new S32PacketConfirmTransaction(window, (short) 41, false));
            c.network.processReceivedPackets();
            CraftingSession.tick();
            assertTrue(CraftingSession.blocksInput(original));
            if (closeKeys) {
                ClientProxy input = new ClientProxy();
                for (boolean late : new boolean[] { false, true }) {
                    for (int key : new int[] { org.lwjgl.input.Keyboard.KEY_ESCAPE,
                        c.mc.gameSettings.keyBindInventory.getKeyCode() }) {
                        boolean consumed = late ? input.lastKeyTyped(original, ' ', key)
                            : input.keyTyped(original, ' ', key);
                        if (!consumed) {
                            c.mc.thePlayer.closeScreen();
                            // Reopening personal inventory keeps window zero, so window ID alone is insufficient.
                            c.mc.displayGuiScreen(c.gui(c.mc.thePlayer.inventoryContainer));
                        }
                        CraftingSession.tick();
                        assertSame(original, c.mc.currentScreen);
                        assertTrue(CraftingSession.blocksInput(original));
                        assertTrue(consumed);
                    }
                }
                assertFalse(
                    c.sent.stream()
                        .anyMatch(packet -> packet instanceof net.minecraft.network.play.client.C0DPacketCloseWindow));
            }
            if (disconnect) {
                c.mc.thePlayer = null;
                CraftingSession.tick();
                assertFalse(CraftingSession.running());
                assertNull(
                    c.channel.pipeline()
                        .get("worklist_transactions"));
                return;
            }
            // A wrong window, cursor alone, and merely queued repair must not release the guard.
            c.channel.writeInbound(new S30PacketWindowItems(8, java.util.Collections.emptyList()));
            c.channel.writeInbound(new S2FPacketSetSlot(-1, -1, null));
            c.network.processReceivedPackets();
            CraftingSession.tick();
            assertTrue(CraftingSession.blocksInput(original));
            c.channel.writeInbound(new S30PacketWindowItems(window, java.util.Collections.emptyList()));
            CraftingSession.tick();
            assertTrue(CraftingSession.blocksInput(original));
            c.network.processReceivedPackets();
            CraftingSession.tick();
            assertTrue(CraftingSession.blocksInput(original));
            c.channel.writeInbound(new S2FPacketSetSlot(-1, -1, null));
            c.network.processReceivedPackets();
            CraftingSession.tick();
            assertFalse(CraftingSession.running());
            assertSame(original, c.mc.currentScreen);
            assertFalse(new ClientProxy().keyTyped(original, ' ', org.lwjgl.input.Keyboard.KEY_ESCAPE));
            assertFalse(new ClientProxy().keyTyped(original, ' ', c.mc.gameSettings.keyBindInventory.getKeyCode()));
        }
    }

    static void sessionTimeoutAndContainerChangeStopWithoutClicks() throws Exception {
        try (Client c = new Client()) {
            codechicken.nei.NEIClientConfig.hasSMPCounterpart = true;
            GuiContainer original = c.gui(c.container(7));
            WorklistScreen owner = c.worklist(original);
            c.mc.thePlayer.openContainer = original.inventorySlots;
            c.mc.currentScreen = owner;
            CraftingSession.start(owner, original, null, null, 1);
            assertTrue(CraftingSession.running());
            assertSame(original, c.mc.currentScreen);
            CraftingTransactions observer = (CraftingTransactions) c.channel.pipeline()
                .get("worklist_transactions");
            int[] requests = { 0 };
            setField(CraftingTransactions.class, observer, "requestSnapshot", (Runnable) () -> requests[0]++);
            c.channel.runPendingTasks();
            for (int i = 0; i < CraftingTransactions.MAX_TICKS; i++) {
                CraftingSession.tick();
                assertTrue(CraftingSession.running());
            }
            CraftingSession.tick();
            assertFalse(CraftingSession.running());
            assertEquals(1, requests[0]);
            assertSame(original, c.mc.currentScreen); // timeout leaves real contents visible
            assertNull(
                c.channel.pipeline()
                    .get("worklist_transactions"));
            assertTrue(c.sent.isEmpty());

            c.mc.currentScreen = owner;
            CraftingSession.start(owner, original, null, null, 1);
            assertTrue(CraftingSession.running());
            assertFalse(new ClientProxy().keyTyped(original, ' ', org.lwjgl.input.Keyboard.KEY_ESCAPE));
            assertFalse(new ClientProxy().lastKeyTyped(original, ' ', org.lwjgl.input.Keyboard.KEY_ESCAPE));
            assertFalse(new ClientProxy().keyTyped(original, ' ', c.mc.gameSettings.keyBindInventory.getKeyCode()));
            c.mc.thePlayer.closeScreen(); // actual Escape behavior
            CraftingSession.tick();
            assertFalse(CraftingSession.running());
            assertNull(
                c.channel.pipeline()
                    .get("worklist_transactions"));
            assertEquals(1, c.sent.size());
            assertTrue(c.sent.get(0) instanceof net.minecraft.network.play.client.C0DPacketCloseWindow);
        }
    }
}
