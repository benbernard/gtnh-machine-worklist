package com.benbernard.machineworklist;

import static org.junit.Assert.*;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.ContainerPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.PacketBuffer;

import io.netty.channel.embedded.EmbeddedChannel;

/** Exercise production decoding, fingerprints, vanilla slot logic and server admission. */
final class ServerCraftingProbe {

    private static final class Player extends EntityPlayerMP {

        private Player() {
            super(null, null, null, null);
        }

        @Override
        public void addStat(net.minecraft.stats.StatBase stat, int count) {}
    }

    private static final class TableWorld extends net.minecraft.world.WorldServer {

        private TableWorld() {
            super(null, null, "", 0, null, null);
        }

        @Override
        public net.minecraft.block.Block getBlock(int x, int y, int z) {
            return net.minecraft.init.Blocks.crafting_table;
        }
    }

    private static Player player() throws Exception {
        java.lang.reflect.Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        Player player = (Player) ((sun.misc.Unsafe) field.get(null)).allocateInstance(Player.class);
        net.minecraft.entity.DataWatcher watcher = new net.minecraft.entity.DataWatcher(player);
        watcher.addObject(6, Float.valueOf(20));
        java.lang.reflect.Field dataWatcher = net.minecraft.entity.Entity.class.getDeclaredField("dataWatcher");
        dataWatcher.setAccessible(true);
        dataWatcher.set(player, watcher);
        player.inventory = new InventoryPlayer(player);
        player.capabilities = new net.minecraft.entity.player.PlayerCapabilities();
        player.inventoryContainer = new ContainerPlayer(player.inventory, false, player);
        player.openContainer = player.inventoryContainer;
        player.inventory.mainInventory[9] = new ItemStack(Items.iron_ingot, 16);
        return player;
    }

    private static CraftingProtocol.Request plan() throws Exception {
        Player model = player();
        CraftingProtocol.Request request = new CraftingProtocol.Request();
        request.session = 10;
        request.token = 20;
        request.nonce = 1;
        request.window = 0;
        request.slots = model.openContainer.inventorySlots.size();
        request.before = InventoryFingerprint.window(model.openContainer, null);
        for (int slot : new int[] { 9, 10 }) {
            ItemStack result = model.openContainer.slotClick(slot, 0, 0, model);
            request.clicks.add(new CraftingProtocol.Click(slot, 0, 0, InventoryFingerprint.item(result)));
        }
        request.after = InventoryFingerprint.window(model.openContainer, model.inventory.getItemStack());
        return request;
    }

    static void serverFingerprintPreservesExactNBTAndLargeCounts() {
        ItemStack a = new ItemStack(Items.iron_ingot, 1), b = a.copy();
        b.stackSize = 257;
        assertFalse(java.util.Arrays.equals(InventoryFingerprint.item(a), InventoryFingerprint.item(b)));
        a.setTagCompound(new NBTTagCompound());
        b = a.copy();
        a.getTagCompound()
            .setInteger("Aa", 1);
        a.getTagCompound()
            .setInteger("BB", 2);
        b.getTagCompound()
            .setInteger("BB", 2);
        b.getTagCompound()
            .setInteger("Aa", 1);
        assertArrayEquals(InventoryFingerprint.item(a), InventoryFingerprint.item(b));
        NBTTagList first = new NBTTagList();
        first.appendTag(new NBTTagString("a"));
        first.appendTag(new NBTTagString("b"));
        a.getTagCompound()
            .setTag("list", first);
        b = a.copy();
        NBTTagList reversed = new NBTTagList();
        reversed.appendTag(new NBTTagString("b"));
        reversed.appendTag(new NBTTagString("a"));
        b.getTagCompound()
            .setTag("list", reversed);
        assertFalse(java.util.Arrays.equals(InventoryFingerprint.item(a), InventoryFingerprint.item(b)));
        assertEquals(2, first.tagCount()); // hashing does not mutate owned tags
        assertFalse(java.util.Arrays.equals(InventoryFingerprint.item(null), InventoryFingerprint.item(a)));
    }

    static void serverProtocolRejectsMalformedRequests() throws Exception {
        PacketBuffer hello = CraftingProtocol.start(CraftingProtocol.HELLO);
        hello.writeLong(123L);
        byte[] wire = ((net.minecraft.network.play.client.C17PacketCustomPayload) CraftingProtocol.packet(hello)
            .toC17Packet()).func_149558_e();
        assertEquals("FML sends the backing array, not just readable bytes", hello.readableBytes(), wire.length);
        CraftingProtocol.Request maximum = plan();
        while (maximum.clicks.size() < CraftingProtocol.MAX_CLICKS) maximum.clicks.add(maximum.clicks.get(0));
        byte[] maximumWire = ((net.minecraft.network.play.client.C17PacketCustomPayload) CraftingProtocol
            .packet(CraftingProtocol.encode(maximum))
            .toC17Packet()).func_149558_e();
        assertTrue(maximumWire.length < 32767);
        PacketBuffer valid = CraftingProtocol.encode(plan());
        PacketBuffer decoded = CraftingProtocol.input(valid);
        assertEquals(CraftingProtocol.EXECUTE, CraftingProtocol.type(decoded));
        assertEquals(2, CraftingProtocol.decode(decoded, false).clicks.size());
        for (int length = 0; length < valid.readableBytes(); length++) {
            try {
                PacketBuffer input = CraftingProtocol.input(valid.slice(0, length));
                CraftingProtocol.type(input);
                CraftingProtocol.decode(input, false);
                fail("Truncated request accepted: " + length);
            } catch (RuntimeException expected) {}
        }
        for (int mode : new int[] { 2, 3, 4, 5, 6, 255 }) {
            CraftingProtocol.Request request = plan();
            request.clicks.set(0, new CraftingProtocol.Click(9, 0, mode, request.clicks.get(0).expected));
            try {
                PacketBuffer input = CraftingProtocol.input(CraftingProtocol.encode(request));
                CraftingProtocol.type(input);
                CraftingProtocol.decode(input, false);
                fail("Mode accepted: " + mode);
            } catch (IllegalArgumentException expected) {}
        }
        PacketBuffer trailing = CraftingProtocol.encode(plan());
        trailing.writeByte(0);
        try {
            PacketBuffer input = CraftingProtocol.input(trailing);
            CraftingProtocol.type(input);
            CraftingProtocol.decode(input, false);
            fail("Trailing data accepted");
        } catch (IllegalArgumentException expected) {}
    }

    static void serverBatchExecutesOnlyValidatedContainerClicks() throws Exception {
        Player player = player();
        CraftingProtocol.Response result = ServerCraftingExecutor.execute(player, player.openContainer, plan());
        assertEquals(CraftingProtocol.OK, result.status);
        assertEquals(2, result.executed);
        assertNull(player.inventory.mainInventory[9]);
        assertEquals(16, player.inventory.mainInventory[10].stackSize);
        assertNull(player.inventory.getItemStack());
        PacketBuffer serialized = CraftingProtocol.encode(result);
        PacketBuffer input = CraftingProtocol.input(serialized);
        assertEquals(CraftingProtocol.RESULT, CraftingProtocol.type(input));
        CraftingProtocol.Response decoded = CraftingProtocol.response(input);
        assertEquals(16, decoded.contents[10].stackSize);
        decoded.contents[10].stackSize = 100;
        assertEquals(16, player.inventory.mainInventory[10].stackSize); // response copies cannot mint server items
    }

    static void serverBatchRefusesChangedStateBeforeAnyWrite() throws Exception {
        for (int mutation = 0; mutation < 4; mutation++) {
            Player player = player();
            if (mutation == 0) player.inventory.mainInventory[9].stackSize++;
            if (mutation == 1) player.inventory.mainInventory[9].setItemDamage(1);
            if (mutation == 2) {
                player.inventory.mainInventory[9].setTagCompound(new NBTTagCompound());
                player.inventory.mainInventory[9].getTagCompound()
                    .setInteger("changed", 1);
            }
            if (mutation == 3) player.inventory.setItemStack(new ItemStack(Items.diamond));
            byte[] before = InventoryFingerprint.window(player.openContainer, player.inventory.getItemStack());
            CraftingProtocol.Response result = ServerCraftingExecutor.execute(player, player.openContainer, plan());
            assertEquals(CraftingProtocol.REFUSED, result.status);
            assertEquals(0, result.executed);
            assertArrayEquals(
                before,
                InventoryFingerprint.window(player.openContainer, player.inventory.getItemStack()));
        }
    }

    static void serverBatchRefusesPermissionsAndInvalidSlots() throws Exception {
        for (int invalid = 0; invalid < 7; invalid++) {
            Player player = player();
            CraftingProtocol.Request request = plan();
            if (invalid == 0) player.isDead = true;
            if (invalid == 1) player.openContainer.setPlayerIsPresent(player, false);
            if (invalid == 2) request.window = 99;
            if (invalid == 3) request.slots++;
            if (invalid == 4)
                request.clicks.set(0, new CraftingProtocol.Click(-999, 0, 0, request.clicks.get(0).expected));
            if (invalid == 5)
                request.clicks.set(0, new CraftingProtocol.Click(999, 0, 0, request.clicks.get(0).expected));
            if (invalid == 6) {
                net.minecraft.inventory.Slot denied = new net.minecraft.inventory.Slot(player.inventory, 9, 0, 0) {

                    @Override
                    public boolean canTakeStack(net.minecraft.entity.player.EntityPlayer ignored) {
                        return false;
                    }
                };
                denied.slotNumber = 9;
                player.openContainer.inventorySlots.set(9, denied);
            }
            byte[] before = InventoryFingerprint.window(player.openContainer, null);
            CraftingProtocol.Response result = ServerCraftingExecutor.execute(player, player.openContainer, request);
            assertEquals(CraftingProtocol.REFUSED, result.status);
            assertEquals(0, result.executed);
            assertArrayEquals(before, InventoryFingerprint.window(player.openContainer, null));
        }
    }

    static void serverBatchRequiresVanillaReachAndOpenContainer() throws Exception {
        Player player = player();
        java.lang.reflect.Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        TableWorld world = (TableWorld) ((sun.misc.Unsafe) field.get(null)).allocateInstance(TableWorld.class);
        net.minecraft.inventory.ContainerWorkbench table = new net.minecraft.inventory.ContainerWorkbench(
            player.inventory,
            world,
            0,
            0,
            0);
        player.openContainer = table;
        table.windowId = 7;
        player.posX = player.posY = player.posZ = 0.5;
        assertTrue(ServerCraftingExecutor.permitted(player, table));
        player.posX = 20;
        assertFalse(ServerCraftingExecutor.permitted(player, table));
        player.posX = 0.5;
        player.openContainer = player.inventoryContainer;
        assertFalse(ServerCraftingExecutor.permitted(player, table));
    }

    static void serverBatchStopsAfterMismatchAndRepairs() throws Exception {
        for (int mismatch : new int[] { 0, 1 }) {
            Player player = player();
            CraftingProtocol.Request request = plan();
            CraftingProtocol.Click original = request.clicks.get(mismatch);
            request.clicks.set(mismatch, new CraftingProtocol.Click(original.slot, 0, 0, new byte[32]));
            CraftingProtocol.Response result = ServerCraftingExecutor.execute(player, player.openContainer, request);
            assertEquals(CraftingProtocol.REFUSED, result.status);
            assertEquals(mismatch + 1, result.executed);
            if (mismatch == 0) {
                assertEquals(16, result.cursor.stackSize);
                assertNull(result.contents[10]);
            } else {
                assertNull(result.cursor);
                assertEquals(16, result.contents[10].stackSize);
            }
        }
    }

    static void serverWindowTokensRejectOldAndReplayedRequests() throws Exception {
        Player player = player();
        NetworkManager manager = new NetworkManager(false);
        EmbeddedChannel channel = new EmbeddedChannel(manager);
        try {
            ServerCraftingNetwork.State state = new ServerCraftingNetwork.State(manager);
            state.refresh(player);
            CraftingProtocol.Request request = plan();
            request.session = state.session;
            request.token = state.token;
            CraftingProtocol.Response first = state.execute(player, request);
            assertEquals(CraftingProtocol.OK, first.status);
            byte[] after = InventoryFingerprint.window(player.openContainer, null);
            CraftingProtocol.Response replay = state.execute(player, request);
            assertEquals(CraftingProtocol.REFUSED, replay.status);
            assertEquals(0, replay.executed);
            assertArrayEquals(after, InventoryFingerprint.window(player.openContainer, null));
            CraftingProtocol.Request old = plan();
            old.session = state.session;
            old.token = state.token;
            old.nonce = 2;
            channel.writeOutbound(new net.minecraft.network.play.server.S2EPacketCloseWindow(0));
            CraftingProtocol.Response retired = state.execute(player, old);
            assertEquals(CraftingProtocol.RETIRED, retired.status);
            assertEquals(0, retired.executed);
            assertArrayEquals(after, InventoryFingerprint.window(player.openContainer, null));
            old.nonce = 1;
            assertNull(state.execute(player, old));
            old.nonce = 3;
            old.session++;
            assertNull(state.execute(player, old));
            long token = state.token;
            player.openContainer = new ContainerPlayer(player.inventory, false, player);
            state.refresh(player);
            assertTrue(state.token > token);
            token = state.token;
            channel.writeInbound(new net.minecraft.network.play.client.C0DPacketCloseWindow(0));
            state.refresh(player);
            assertTrue(state.token > token); // even same-object window zero closes retire tokens
        } finally {
            channel.finish();
        }
    }

    private ServerCraftingProbe() {}
}
