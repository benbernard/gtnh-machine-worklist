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

    private static void baselineRequest(Client c, Container window) {
        codechicken.lib.packet.PacketCustom request = new codechicken.lib.packet.PacketCustom("NEI", 16);
        request.writeInt(window.inventorySlots.size());
        c.channel.writeOutbound(request.toPacket());
    }

    private static void baselineReply(Client c, Container window) {
        c.channel.writeInbound(new S30PacketWindowItems(window.windowId, java.util.Collections.emptyList()));
        c.channel.writeInbound(new S2FPacketSetSlot(-1, -1, null));
        c.network.processReceivedPackets();
    }

    private static void reopenBaseline(Client c, CraftingBaseline baseline, Container window) {
        c.channel.writeInbound(new net.minecraft.network.play.server.S2EPacketCloseWindow(window.windowId));
        c.network.processReceivedPackets();
        c.mc.thePlayer.openContainer = window;
        baseline.window(window);
    }

    static void baselineMatchesReadbackPairsWithoutRelabeling() throws Exception {
        try (Client c = new Client()) {
            Container window = c.mc.thePlayer.openContainer;
            CraftingBaseline baseline = new CraftingBaseline(c.network);
            baseline.window(window);
            baselineReply(c, window);
            assertFalse("An unsolicited full update cannot create an initial baseline", baseline.take(window, null));
            baselineRequest(c, window);
            baselineReply(c, window);
            c.channel.writeInbound(new S30PacketWindowItems(window.windowId, java.util.Collections.emptyList()));
            c.network.processReceivedPackets();
            assertFalse("A full refresh still needs its own cursor", baseline.take(window, null));
            c.channel.writeInbound(new S2FPacketSetSlot(-1, -1, null));
            c.network.processReceivedPackets();
            assertTrue("A server update can refresh an already proven baseline", baseline.take(window, null));
            baselineReply(c, window);
            assertFalse("An unsolicited update cannot resurrect a consumed baseline", baseline.take(window, null));
            baselineRequest(c, window); // A
            baselineRequest(c, window); // B
            baselineReply(c, window); // A cannot complete B
            assertFalse(baseline.take(window, null));
            baselineReply(c, window);
            assertTrue(baseline.take(window, null));
            baselineRequest(c, window);
            c.channel.writeInbound(new S30PacketWindowItems(window.windowId, java.util.Collections.emptyList()));
            c.network.processReceivedPackets();
            assertFalse(baseline.take(window, null));
            c.channel.writeInbound(new S2FPacketSetSlot(-1, -1, null));
            c.network.processReceivedPackets();
            assertTrue("The cursor must belong to the applied request pair", baseline.take(window, null));
        }
    }

    static void baselineRejectsLateReadbackAcrossInvalidation() throws Exception {
        try (Client c = new Client()) {
            Container window = c.mc.thePlayer.openContainer;
            CraftingBaseline baseline = new CraftingBaseline(c.network);
            baseline.window(window);
            baselineRequest(c, window); // A
            c.channel.writeOutbound(new net.minecraft.network.play.client.C01PacketChatMessage("/clear"));
            baselineRequest(c, window); // B
            baselineReply(c, window); // delayed A, matching local state but preceding the command
            assertFalse("An older reply cannot satisfy the post-command readback", baseline.take(window, null));
            baselineReply(c, window); // B, or an untagged correction: cannot distinguish safely
            assertFalse("Ambiguous untagged replies must keep this lifetime cold", baseline.take(window, null));
            baselineRequest(c, window);
            baselineReply(c, window); // even extra corrections cannot make a later request trustworthy
            assertFalse(baseline.take(window, null));
        }
    }

    static void baselineRetirementCannotRelabelSizeOnlyReadback() throws Exception {
        try (Client c = new Client()) {
            Container old = c.mc.thePlayer.openContainer;
            CraftingBaseline baseline = new CraftingBaseline(c.network);
            baseline.window(old);
            baselineRequest(c, old); // A can still be in flight when the server changes containers.
            c.channel.writeInbound(new net.minecraft.network.play.server.S2EPacketCloseWindow(0));
            c.network.processReceivedPackets();
            Container next = c.container(0); // same ID and size, different authoritative lifetime
            c.mc.thePlayer.openContainer = next;
            baseline.window(next);
            baselineRequest(c, next); // B
            baselineReply(c, next); // A was handled against the successor, not the old container.
            assertFalse("An old size-only request must not become the successor's proof", baseline.take(next, null));
            baselineReply(c, next); // B or another untagged correction cannot clear the fence.
            assertFalse(baseline.take(next, null));
            reopenBaseline(c, baseline, next);
            baselineRequest(c, next);
            baselineReply(c, next);
            assertFalse("Another boundary cannot erase unresolved request history", baseline.take(next, null));
        }
    }

    static void baselineRetirementTracksAllReadbackStates() throws Exception {
        for (int mode = 0; mode < 6; mode++) {
            try (Client c = new Client()) {
                Container old = c.mc.thePlayer.openContainer;
                CraftingBaseline baseline = new CraftingBaseline(c.network);
                baseline.window(old);
                if (mode == 0) {
                    baselineRequest(c, old);
                    c.channel.writeInbound(new S30PacketWindowItems(0, java.util.Collections.emptyList()));
                    c.network.processReceivedPackets(); // full arrived, cursor still in flight
                } else if (mode == 1) {
                    c.channel.writeOutbound(new net.minecraft.network.play.client.C01PacketChatMessage("/clear"));
                    baselineRequest(c, old); // cannot be tracked while ambiguous
                } else if (mode == 2) {
                    codechicken.lib.packet.PacketCustom request = new codechicken.lib.packet.PacketCustom("NEI", 16);
                    request.writeInt(123); // wrong size here, but may address a later server container
                    c.channel.writeOutbound(request.toPacket());
                } else if (mode == 3) {
                    for (int n = 0; n < 65; n++) baselineRequest(c, old); // bounded FIFO overflow
                } else if (mode == 4) {
                    c.channel.writeInbound(new net.minecraft.network.play.server.S2EPacketCloseWindow(0));
                    baselineRequest(c, old); // boundary received but not applied; container is null
                    c.network.processReceivedPackets();
                } else {
                    baselineRequest(c, old);
                    baselineReply(c, old); // fully received/applied: no unresolved request at retirement
                }
                reopenBaseline(c, baseline, old);
                baselineRequest(c, old);
                baselineReply(c, old);
                assertEquals("Readback state " + mode, mode == 5, baseline.take(old, null));
            }
        }
    }

    static void baselineRetirementKeepsUnscopedWritesAndReusedClickIdsCold() throws Exception {
        for (int mode : new int[] { 3, 0, 1, 2 }) {
            try (Client c = new Client()) {
                Container old = c.mc.thePlayer.openContainer;
                CraftingBaseline baseline = new CraftingBaseline(c.network);
                baseline.window(old);
                if (mode == 0) {
                    c.channel.writeOutbound(new net.minecraft.network.play.client.C01PacketChatMessage("/clear"));
                } else {
                    c.channel.writeOutbound(new C0EPacketClickWindow(mode == 2 ? 7 : 0, 0, 0, 0, null, (short) 9));
                }
                if (mode == 3) {
                    c.channel.writeOutbound(new C0EPacketClickWindow(0, 0, 0, 0, null, (short) 10));
                    c.channel.writeInbound(new S32PacketConfirmTransaction(0, (short) 9, false));
                    c.network.processReceivedPackets();
                    c.channel.writeOutbound(
                        new net.minecraft.network.play.client.C0FPacketConfirmTransaction(0, (short) 9, true));
                }
                c.channel.writeInbound(new net.minecraft.network.play.server.S2EPacketCloseWindow(0));
                c.network.processReceivedPackets();
                Container next = c.container(mode == 2 ? 7 : 0);
                c.mc.thePlayer.openContainer = next;
                baseline.window(next);
                baselineRequest(c, next);
                baselineReply(c, next);
                assertFalse("Unresolved traffic can address successor: " + mode, baseline.take(next, null));
            }
        }
    }

    static void baselineRetiresUnacknowledgedWindowClicks() throws Exception {
        try (Client c = new Client()) {
            Container old = c.container(7);
            c.mc.thePlayer.openContainer = old;
            CraftingBaseline baseline = new CraftingBaseline(c.network);
            baseline.window(old);
            c.channel.writeOutbound(new C0EPacketClickWindow(7, 0, 0, 0, null, (short) 91));
            c.channel.writeInbound(new net.minecraft.network.play.server.S2EPacketCloseWindow(7));
            c.network.processReceivedPackets();
            // An old queued wrapper can be discarded after the new lifetime begins.
            c.channel.writeInbound(
                new CraftingTransactions.AppliedPacket(
                    new S30PacketWindowItems(7, java.util.Collections.emptyList()),
                    () -> false,
                    () -> fail("retired full response applied")));
            Container next = c.container(8);
            c.mc.thePlayer.openContainer = next;
            baseline.window(next);
            baselineRequest(c, next);
            baselineReply(c, next);
            assertTrue("An ignored old-window click cannot poison the new window", baseline.take(next, null));
            c.channel.writeOutbound(new C0EPacketClickWindow(7, 0, 0, 0, null, (short) 92));
            baselineRequest(c, next);
            baselineReply(c, next);
            assertTrue("A late write for the retired window cannot poison its successor", baseline.take(next, null));
            c.channel.writeOutbound(new C0EPacketClickWindow(8, 0, 0, 0, null, (short) 91));
            c.channel.writeInbound(new S32PacketConfirmTransaction(7, (short) 91, true));
            c.network.processReceivedPackets();
            baselineRequest(c, next);
            baselineReply(c, next);
            assertFalse("An old-window ACK cannot accept a new-window click", baseline.take(next, null));
        }
    }

    static void baselineCannotSurviveObserverRemovalOrDisconnect() throws Exception {
        try (Client c = new Client()) {
            Container window = c.mc.thePlayer.openContainer;
            CraftingBaseline.tick(c.mc);
            codechicken.lib.packet.PacketCustom request = new codechicken.lib.packet.PacketCustom("NEI", 16);
            request.writeInt(0);
            c.channel.writeOutbound(request.toPacket());
            c.channel.writeInbound(new S30PacketWindowItems(0, java.util.Collections.emptyList()));
            c.channel.writeInbound(new S2FPacketSetSlot(-1, -1, null));
            c.network.processReceivedPackets();
            c.channel.pipeline()
                .remove("worklist_baseline");
            assertFalse(CraftingBaseline.take(c.network, window, null));
            CraftingBaseline.tick(c.mc);
            assertNotNull(
                c.channel.pipeline()
                    .get("worklist_baseline"));
            assertFalse(CraftingBaseline.take(c.network, window, null));
            baselineRequest(c, window);
            baselineReply(c, window);
            assertFalse(
                "Replacement observers cannot identify pre-installation replies",
                CraftingBaseline.take(c.network, window, null));
            c.channel.pipeline()
                .remove("worklist_baseline");
            c.mc.thePlayer = null;
            CraftingBaseline.tick(c.mc);
            assertFalse(CraftingBaseline.take(c.network, window, null));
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

    static void baselineSkipsOnlyPreflightAndKeepsFinalVerification() throws Exception {
        try (Client c = new Client()) {
            GuiContainer gui = c.gui(c.container(7));
            c.mc.thePlayer.openContainer = gui.inventorySlots;
            c.mc.currentScreen = gui;
            CraftingBaseline.tick(c.mc);
            codechicken.lib.packet.PacketCustom request = new codechicken.lib.packet.PacketCustom("NEI", 16);
            request.writeInt(0);
            c.channel.writeOutbound(request.toPacket());
            c.channel.writeInbound(new S30PacketWindowItems(7, java.util.Collections.emptyList()));
            c.channel.writeInbound(new S2FPacketSetSlot(-1, -1, null));
            c.network.processReceivedPackets();
            while (c.channel.readOutbound() != null) {}
            java.lang.reflect.Constructor<CraftingSession> constructor = CraftingSession.class.getDeclaredConstructor(
                WorklistScreen.class,
                GuiContainer.class,
                WorklistPlan.class,
                codechicken.nei.recipe.Recipe.RecipeId.class,
                long.class);
            constructor.setAccessible(true);
            Object session = constructor.newInstance(c.worklist(gui), gui, null, null, 1L);
            java.lang.reflect.Field reused = CraftingSession.class.getDeclaredField("reusedBaseline");
            reused.setAccessible(true);
            assertTrue(reused.getBoolean(session));
            c.channel.runPendingTasks();
            assertNull(c.channel.readOutbound()); // no initial server round trip
            CraftingTransactions transaction = (CraftingTransactions) c.channel.pipeline()
                .get("worklist_transactions");
            assertTrue(transaction.ready());
            transaction.begin();
            c.channel.writeOutbound(new C0EPacketClickWindow(7, 0, 0, 0, null, (short) 9));
            transaction.sealOrderedTransfer();
            c.channel.runPendingTasks();
            assertFalse(transaction.ready());
            c.channel.writeInbound(new S32PacketConfirmTransaction(7, (short) 9, true));
            c.channel.writeInbound(new S30PacketWindowItems(7, java.util.Collections.emptyList()));
            c.network.processReceivedPackets();
            assertFalse(transaction.ready());
            c.channel.writeInbound(new S2FPacketSetSlot(-1, -1, null));
            assertFalse(transaction.ready());
            c.network.processReceivedPackets();
            assertTrue(transaction.ready());
            transaction.close();
            setField(CraftingBaseline.class, null, "active", null);
        }
    }

    static void baselineRequiresAppliedUnchangedInventory() throws Exception {
        for (int phase = 0; phase < 4; phase++) {
            try (Client c = new Client()) {
                GuiContainer gui = new net.minecraft.client.gui.inventory.GuiChest(
                    c.mc.thePlayer.inventory,
                    new net.minecraft.inventory.InventoryBasic("Baseline", false, 1));
                Container window = gui.inventorySlots;
                window.windowId = 7;
                c.mc.thePlayer.openContainer = window;
                c.mc.currentScreen = gui;
                CraftingBaseline baseline = new CraftingBaseline(c.network);
                baseline.window(window);
                java.util.List<net.minecraft.item.ItemStack> contents = new java.util.ArrayList<>(
                    java.util.Collections.nCopies(window.inventorySlots.size(), null));
                contents.set(0, new net.minecraft.item.ItemStack(net.minecraft.init.Items.diamond, 3));
                Runnable refresh = () -> {
                    codechicken.lib.packet.PacketCustom request = new codechicken.lib.packet.PacketCustom("NEI", 16);
                    request.writeInt(window.inventorySlots.size());
                    c.channel.writeOutbound(request.toPacket());
                    c.channel.writeInbound(new S30PacketWindowItems(7, contents));
                    c.channel.writeInbound(new S2FPacketSetSlot(-1, -1, null));
                    c.network.processReceivedPackets();
                };
                if (phase == 0) {
                    assertFalse(baseline.take(window, null));
                    codechicken.lib.packet.PacketCustom request = new codechicken.lib.packet.PacketCustom("NEI", 16);
                    request.writeInt(window.inventorySlots.size());
                    c.channel.writeOutbound(request.toPacket());
                    c.channel.writeInbound(new S30PacketWindowItems(7, contents));
                    c.channel.writeInbound(new S2FPacketSetSlot(-1, -1, null));
                    assertFalse(baseline.take(window, null)); // receipt is not application
                    c.network.processReceivedPackets();
                    refresh.run();
                    assertTrue(baseline.take(window, null));
                    assertFalse(baseline.take(window, null)); // consumed baseline is not reusable
                    refresh.run();
                    window.getSlot(0)
                        .getStack().stackSize++;
                    assertFalse(baseline.take(window, null));
                    refresh.run();
                    net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
                    tag.setInteger("wear", 1);
                    window.getSlot(0)
                        .getStack()
                        .setTagCompound(tag);
                    assertFalse(baseline.take(window, null));
                    refresh.run();
                    assertFalse(
                        baseline.take(window, new net.minecraft.item.ItemStack(net.minecraft.init.Items.stick)));
                    refresh.run();
                    assertFalse(baseline.take(c.container(7), null)); // equal ID is not object identity
                    refresh.run();
                    c.channel.writeInbound(
                        new S2FPacketSetSlot(
                            7,
                            0,
                            new net.minecraft.item.ItemStack(net.minecraft.init.Items.diamond, 4)));
                    assertFalse(baseline.take(window, null)); // even one queued authoritative delta invalidates reuse
                    c.network.processReceivedPackets();
                    refresh.run();
                    c.channel.writeInbound(
                        new S2FPacketSetSlot(
                            7,
                            0,
                            new net.minecraft.item.ItemStack(net.minecraft.init.Items.diamond, 4)));
                    c.network.processReceivedPackets();
                    assertTrue(baseline.take(window, null)); // applied delta updates the server copy, not a prediction
                    refresh.run();
                    c.channel.writeOutbound(new C0EPacketClickWindow(7, 0, 0, 0, null, (short) 81));
                    assertFalse(baseline.take(window, null)); // a net-zero predicted click still invalidates it
                    refresh.run();
                    assertFalse(baseline.take(window, null)); // old full contents cannot bypass an outstanding click
                    c.channel.writeInbound(new S32PacketConfirmTransaction(7, (short) 81, true));
                    c.network.processReceivedPackets();
                    refresh.run();
                    assertTrue(baseline.take(window, null));
                    refresh.run();
                    c.channel.writeOutbound(new net.minecraft.network.play.client.C01PacketChatMessage("/clear"));
                    c.channel.writeInbound(new S30PacketWindowItems(7, contents));
                    c.channel.writeInbound(new S2FPacketSetSlot(-1, -1, null));
                    c.network.processReceivedPackets();
                    assertFalse(baseline.take(window, null)); // a snapshot of uncertain ordering is insufficient
                    refresh.run();
                    assertFalse(baseline.take(window, null)); // untagged command corrections keep this lifetime cold
                    reopenBaseline(c, baseline, window);
                    refresh.run();
                    assertFalse("Untracked readbacks keep the successor cold", baseline.take(window, null));
                }
                if (phase == 1) {
                    refresh.run();
                    c.channel.writeInbound(
                        new CraftingTransactions.AppliedPacket(
                            new S30PacketWindowItems(7, contents),
                            () -> false,
                            () -> fail("retired packet applied")));
                    c.network.processReceivedPackets();
                    assertFalse(baseline.take(window, null));
                    refresh.run();
                    assertFalse(baseline.take(window, null)); // skipped responses are also ambiguous
                    reopenBaseline(c, baseline, window);
                    refresh.run();
                    assertFalse(
                        "Skipped/untracked replies cannot be cleared by retirement",
                        baseline.take(window, null));
                }
                if (phase == 2) {
                    refresh.run();
                    c.channel.writeOutbound(new C0EPacketClickWindow(7, 0, 0, 0, null, (short) 82));
                    c.channel.writeOutbound(new C0EPacketClickWindow(7, 0, 0, 0, null, (short) 83));
                    c.channel.writeOutbound(
                        new net.minecraft.network.play.client.C0FPacketConfirmTransaction(7, (short) 82, true));
                    refresh.run();
                    assertFalse(baseline.take(window, null)); // an unsolicited reply cannot retire pending clicks
                    c.channel.writeInbound(new S32PacketConfirmTransaction(7, (short) 82, false));
                    c.network.processReceivedPackets();
                    c.channel.writeInbound(new S30PacketWindowItems(7, contents));
                    c.channel.writeInbound(new S2FPacketSetSlot(-1, -1, null));
                    c.network.processReceivedPackets();
                    assertFalse(baseline.take(window, null));
                    refresh.run();
                    assertFalse(baseline.take(window, null)); // correction replies keep this lifetime cold
                    java.lang.reflect.Field pending = CraftingBaseline.class.getDeclaredField("pending");
                    pending.setAccessible(true);
                    assertTrue(((java.util.Set<?>) pending.get(baseline)).isEmpty()); // matching reply still retires
                                                                                      // discarded
                                                                                      // clicks
                    reopenBaseline(c, baseline, window);
                    refresh.run();
                    assertFalse(baseline.take(window, null));
                }
                if (phase == 3) {
                    refresh.run();
                    assertTrue(baseline.take(window, null));
                    c.channel.writeOutbound(new C0EPacketClickWindow(7, 0, 0, 0, null, (short) 84));
                    refresh.run();
                    assertFalse(baseline.take(window, null)); // a new post-reply click still needs its own
                                                              // acknowledgment
                    c.channel.writeInbound(new S32PacketConfirmTransaction(7, (short) 84, true));
                    c.network.processReceivedPackets();
                    refresh.run();
                    assertTrue(baseline.take(window, null));
                    setField(CraftingBaseline.class, null, "active", baseline);
                    c.mc.currentScreen = gui;
                    refresh.run();
                    CraftingBaseline.guiOpening(c.mc, c.worklist(gui));
                    assertTrue(baseline.take(window, null)); // worklist navigation retains the same root
                    refresh.run();
                    CraftingBaseline.guiOpening(c.mc, null);
                    assertFalse(baseline.take(window, null));
                    setField(CraftingBaseline.class, null, "active", null);
                }
            }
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
