package com.benbernard.machineworklist;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

import net.minecraft.inventory.Container;
import net.minecraft.network.INetHandler;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.client.C0EPacketClickWindow;
import net.minecraft.network.play.server.S2FPacketSetSlot;
import net.minecraft.network.play.server.S30PacketWindowItems;
import net.minecraft.network.play.server.S32PacketConfirmTransaction;

import codechicken.lib.packet.PacketCustom;
import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;

/** Preserve vanilla packet handling and observe completion after the client applies each response. */
final class CraftingTransactions extends ChannelDuplexHandler {

    static final int MAX_TICKS = 200;

    static final class Batch {

        private final Set<Short> pending = new HashSet<>();
        private boolean sealed;
        private boolean rejected;
        private boolean rejectionApplied;
        private boolean requested;
        private boolean contents;
        private boolean cursor;

        synchronized void sent(short id) {
            // A manual/other-mod click after submission invalidates this request's accounting.
            if (sealed) {
                rejected = true;
                rejectionApplied = false;
                requested = false;
                contents = false;
                cursor = false;
            }
            pending.add(id);
        }

        synchronized boolean confirmed(short id, boolean accepted) {
            if (!pending.remove(id)) return false;
            // A late external click invalidates accounting even if the server accepts it.
            // Its last acknowledgement still gives us an ordered point to request repair.
            if (accepted) return rejected && !rejectionApplied && pending.isEmpty();
            rejected = true;
            contents = false;
            cursor = false;
            return true;
        }

        synchronized void applyRejection() {
            rejectionApplied = true;
            requested = false;
            contents = false;
            cursor = false;
        }

        synchronized boolean recovered() {
            return rejectionApplied && contents && cursor;
        }

        synchronized void seal() {
            sealed = true;
        }

        synchronized boolean ready() {
            return finished() && !rejected && contents && cursor;
        }

        synchronized boolean finished() {
            return sealed && (rejected || pending.isEmpty());
        }

        synchronized boolean rejected() {
            return rejected;
        }

        synchronized boolean requestSnapshot() {
            return requestSnapshot(false);
        }

        synchronized boolean requestSnapshot(boolean afterOrderedWrites) {
            if (!sealed || (!afterOrderedWrites && !finished()) || (rejected && !rejectionApplied) || requested)
                return false;
            requested = true;
            return true;
        }

        synchronized boolean snapshotRequested() {
            return requested && finished();
        }

        synchronized void contentsApplied() {
            if (snapshotRequested()) {
                contents = true;
                cursor = false;
            }
        }

        synchronized void cursorApplied() {
            if (contents) cursor = true;
        }
    }

    private ClientCraftingNetwork.Transfer assisted;
    private final Channel channel;
    private final int window;
    private final int slots;
    private final Runnable requestSnapshot;
    private volatile Batch batch;
    private volatile boolean closed;

    CraftingTransactions(NetworkManager manager, Container container) {
        this(manager, container.windowId, container.inventorySlots.size());
        assisted = ClientCraftingNetwork.attach(manager, container);
    }

    private CraftingTransactions(NetworkManager manager, int window, int slots) {
        this(manager, window, slots, () -> {
            // Same window-size request as NEICPH.sendRequestContainer, without reading the GUI from Netty.
            PacketCustom request = new PacketCustom("NEI", 16);
            request.writeInt(slots);
            manager.scheduleOutboundPacket(request.toPacket());
        });
    }

    CraftingTransactions(NetworkManager manager, int window, int slots, Runnable requestSnapshot) {
        channel = manager.channel();
        this.window = window;
        this.slots = slots;
        this.requestSnapshot = requestSnapshot;
        channel.pipeline()
            .addBefore(
                channel.pipeline()
                    .context(manager)
                    .name(),
                "worklist_transactions",
                this);
    }

    void begin() {
        if (assisted != null) {
            assisted.begin();
            return;
        }
        if (closed || batch != null && !batch.ready())
            throw new IllegalStateException("Inventory transfer still pending");
        batch = new Batch();
    }

    boolean admitServerBatch() {
        return assisted != null && assisted.admit();
    }

    void seal() {
        seal(false);
    }

    void sealOrderedTransfer() {
        seal(true);
    }

    private void seal(boolean afterOrderedWrites) {
        if (assisted != null) {
            assisted.seal();
            return;
        }
        Batch current = batch;
        channel.eventLoop()
            .execute(() -> {
                current.seal();
                // Clicks and this request share the server's ordered packet queue.
                if (!closed && batch == current && current.requestSnapshot(afterOrderedWrites)) requestSnapshot.run();
            });
    }

    boolean ready() {
        if (assisted != null) return assisted.ready();
        Batch current = batch;
        return !closed && current != null && current.ready();
    }

    private void requestSnapshot(Batch current) {
        if (!closed && batch == current && current.requestSnapshot()) requestSnapshot.run();
    }

    boolean refusing() {
        if (assisted != null) return assisted.refusing();
        Batch current = batch;
        return current != null && current.rejected();
    }

    boolean rejected() {
        if (assisted != null) return assisted.rejected();
        return batch != null && batch.recovered();
    }

    boolean deferFinish() {
        return assisted != null && assisted.deferFinish();
    }

    void close() {
        if (assisted != null) assisted.close();
        closed = true;
        if (channel.pipeline()
            .context(this) != null)
            channel.pipeline()
                .remove(this);
    }

    @Override
    public void write(ChannelHandlerContext context, Object message, ChannelPromise promise) throws Exception {
        if (assisted != null && message instanceof C0EPacketClickWindow
            && assisted.capture((C0EPacketClickWindow) message)) {
            promise.setSuccess();
            return;
        }
        Batch current = batch;
        if (current != null && message instanceof C0EPacketClickWindow) {
            C0EPacketClickWindow click = (C0EPacketClickWindow) message;
            if (click.func_149548_c() == window) current.sent(click.func_149547_f());
        }
        super.write(context, message, promise);
    }

    @Override
    public void channelRead(ChannelHandlerContext context, Object message) throws Exception {
        Batch current = batch;
        Object original = message instanceof Packet ? AppliedPacket.original((Packet) message) : message;
        if (current != null && original instanceof S32PacketConfirmTransaction) {
            S32PacketConfirmTransaction confirmation = (S32PacketConfirmTransaction) original;
            if (confirmation.func_148889_c() == window) {
                if (current.confirmed(confirmation.func_148890_d(), confirmation.func_148888_e())) {
                    super.channelRead(context, new AppliedPacket((Packet) message, () -> {
                        current.applyRejection();
                        // Vanilla has queued its rejection acknowledgement first. Ask for fresh state
                        // behind it, and keep the session locked until the full repair is applied.
                        requestSnapshot(current);
                    }));
                    return;
                }
                // The server has applied the clicks. Request its contents before the next client tick.
                requestSnapshot(current);
            }
        }
        if (current != null && current.snapshotRequested()
            && (original instanceof S30PacketWindowItems || original instanceof S2FPacketSetSlot)) {
            // Forward any existing callback too. Both observers run after the same vanilla application.
            super.channelRead(context, new AppliedPacket((Packet) message, () -> applied(current, (Packet) original)));
        } else super.channelRead(context, message);
    }

    private void applied(Batch current, Packet packet) {
        if (closed || batch != current) return;
        if (packet instanceof S30PacketWindowItems) {
            S30PacketWindowItems contents = (S30PacketWindowItems) packet;
            if (contents.func_148911_c() == window && contents.func_148910_d().length == slots)
                current.contentsApplied();
        } else if (packet instanceof S2FPacketSetSlot) {
            S2FPacketSetSlot slot = (S2FPacketSetSlot) packet;
            if (slot.func_149175_c() == -1 && slot.func_149173_d() == -1) current.cursorApplied();
        }
    }

    static final class AppliedPacket extends Packet {

        private final Packet original;
        private final java.util.function.BooleanSupplier allowed;
        private final Runnable after;
        private final Runnable skipped;

        AppliedPacket(Packet original, Runnable after) {
            this(original, () -> true, after);
        }

        AppliedPacket(Packet original, java.util.function.BooleanSupplier allowed, Runnable after) {
            this(original, allowed, after, () -> {});
        }

        AppliedPacket(Packet original, Runnable after, Runnable skipped) {
            this(original, () -> true, after, skipped);
        }

        private AppliedPacket(Packet original, java.util.function.BooleanSupplier allowed, Runnable after,
            Runnable skipped) {
            this.original = original;
            this.allowed = allowed;
            this.after = after;
            this.skipped = skipped;
        }

        static Packet original(Packet packet) {
            while (packet instanceof AppliedPacket) packet = ((AppliedPacket) packet).original;
            return packet;
        }

        @Override
        public void processPacket(INetHandler handler) {
            apply(handler);
        }

        private boolean apply(INetHandler handler) {
            if (!allowed.getAsBoolean()) {
                skipped.run();
                return false;
            }
            if (original instanceof AppliedPacket) {
                if (!((AppliedPacket) original).apply(handler)) {
                    skipped.run();
                    return false;
                }
            } else original.processPacket(handler);
            after.run();
            return true;
        }

        @Override
        public boolean hasPriority() {
            return original.hasPriority();
        }

        @Override
        public void readPacketData(PacketBuffer data) throws IOException {
            original.readPacketData(data);
        }

        @Override
        public void writePacketData(PacketBuffer data) throws IOException {
            original.writePacketData(data);
        }
    }
}
