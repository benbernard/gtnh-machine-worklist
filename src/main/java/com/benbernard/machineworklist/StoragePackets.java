package com.benbernard.machineworklist;

import net.minecraft.inventory.Container;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S2FPacketSetSlot;
import net.minecraft.network.play.server.S30PacketWindowItems;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;

/** Observe server contents after vanilla applies them to the active client window. */
final class StoragePackets extends ChannelInboundHandlerAdapter {

    interface Listener {

        boolean accepts(int window, int sizeOrSlot, boolean full);

        void applied(int window, int sizeOrSlot, boolean full);
    }

    private final Listener listener;

    StoragePackets(Listener listener) {
        this.listener = listener;
    }

    static void install(NetworkManager network, Listener listener) {
        io.netty.channel.ChannelPipeline pipeline = network.channel()
            .pipeline();
        if (pipeline.get("worklist_storage") != null) return;
        ChannelHandlerContext next = pipeline.context("worklist_transactions");
        if (next == null) next = pipeline.context(network);
        if (next != null) pipeline.addBefore(next.name(), "worklist_storage", new StoragePackets(listener));
    }

    static boolean matches(Container container, int window, int sizeOrSlot, boolean full) {
        return container != null && window > 0
            && window == container.windowId
            && (full ? sizeOrSlot == container.inventorySlots.size()
                : sizeOrSlot >= 0 && sizeOrSlot < container.inventorySlots.size());
    }

    @Override
    public void channelRead(ChannelHandlerContext context, Object message) throws Exception {
        if (message instanceof S30PacketWindowItems) {
            S30PacketWindowItems contents = (S30PacketWindowItems) message;
            super.channelRead(
                context,
                after(contents, contents.func_148911_c(), contents.func_148910_d().length, true));
        } else if (message instanceof S2FPacketSetSlot) {
            S2FPacketSetSlot slot = (S2FPacketSetSlot) message;
            super.channelRead(context, after(slot, slot.func_149175_c(), slot.func_149173_d(), false));
        } else super.channelRead(context, message);
    }

    private Packet after(Packet packet, int window, int sizeOrSlot, boolean full) {
        return window > 0
            ? new CraftingTransactions.AppliedPacket(
                packet,
                () -> listener.accepts(window, sizeOrSlot, full),
                () -> listener.applied(window, sizeOrSlot, full))
            : packet;
    }
}
