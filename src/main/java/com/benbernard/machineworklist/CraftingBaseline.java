package com.benbernard.machineworklist;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C00PacketKeepAlive;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C0APacketAnimation;
import net.minecraft.network.play.client.C0EPacketClickWindow;
import net.minecraft.network.play.client.C0FPacketConfirmTransaction;
import net.minecraft.network.play.server.S2FPacketSetSlot;
import net.minecraft.network.play.server.S30PacketWindowItems;
import net.minecraft.network.play.server.S32PacketConfirmTransaction;

import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;

/** An applied server baseline, never a predicted inventory or a remembered-storage snapshot. */
final class CraftingBaseline extends ChannelDuplexHandler {

    private static volatile CraftingBaseline active;
    private final NetworkManager network;
    private final CraftingQueries queries = new CraftingQueries();
    private final Set<Integer> pending = new HashSet<>();
    private final Set<Integer> rejections = new HashSet<>();
    private final Set<Integer> retiredClickWindows = new HashSet<>();
    private final Deque<Readback> readbacks = new ArrayDeque<>();
    private Readback incoming;
    private Readback latest;
    private long epoch;
    private long lifetime;
    private boolean ambiguous;
    private boolean connectionAmbiguous;
    private boolean untrackedReadback;
    private boolean unscopedWrite;
    private boolean retiring;
    private Container container;

    private static final class Readback {

        final Container window;
        final long epoch;
        final long lifetime;
        ItemStack[] contents;

        Readback(Container window, long epoch, long lifetime) {
            this.window = window;
            this.epoch = epoch;
            this.lifetime = lifetime;
        }
    }

    private long generation;
    private int queued;
    private boolean blocked;
    private ItemStack[] contents;
    private ItemStack cursor;
    private boolean cursorKnown;

    CraftingBaseline(NetworkManager network) {
        this.network = network;
        network.channel()
            .pipeline()
            .addBefore(
                network.channel()
                    .pipeline()
                    .context(network)
                    .name(),
                "worklist_baseline",
                this);
    }

    static void tick(Minecraft mc) {
        NetworkManager current = mc.getNetHandler() == null ? null
            : mc.getNetHandler()
                .getNetworkManager();
        if (current != null && (!current.channel()
            .isOpen()
            || current.channel()
                .pipeline()
                .context(current) == null))
            current = null;
        boolean lostObserver = active != null && active.network == current
            && active.network.channel()
                .pipeline()
                .context(active) == null;
        if (active != null && (active.network != current || active.network.channel()
            .pipeline()
            .context(active) == null)) {
            if (active.network.channel()
                .pipeline()
                .context(active) != null)
                active.network.channel()
                    .pipeline()
                    .remove(active);
            active = null;
        }
        if (current != null && active == null) active = new CraftingBaseline(current);
        if (active != null) {
            active.window(mc.thePlayer == null ? null : mc.thePlayer.openContainer);
            if (lostObserver) active.lostHistory();
        }
    }

    private static GuiScreen root(GuiScreen screen) {
        if (screen instanceof WorklistGui) return ((WorklistGui) screen).rootContainer();
        if (screen instanceof codechicken.nei.recipe.GuiRecipe)
            return ((codechicken.nei.recipe.GuiRecipe<?>) screen).firstGui;
        return screen;
    }

    static void guiOpening(Minecraft mc, GuiScreen next) {
        // In particular, closing/reopening window zero cannot resurrect a retired baseline.
        if (active != null && root(mc.currentScreen) != null && root(mc.currentScreen) != root(next))
            active.uncertain();
    }

    synchronized void window(Container next) {
        if (retiring || container == next) return;
        retire();
        container = next;
        if (next != null && retiredClickWindows.contains(next.windowId)) connectionAmbiguous = true;
    }

    private synchronized void retire() {
        // NEI requests carry a size, not a window ID. An old write may be handled
        // against any successor, even window zero. No later untagged reply can
        // prove which request it answered once this history crosses a boundary.
        connectionAmbiguous |= !readbacks.isEmpty() || incoming != null || untrackedReadback || unscopedWrite;
        for (int id : pending) retiredClickWindows.add(id >>> 16);
        lifetime++;
        epoch++;
        pending.clear();
        rejections.clear();
        readbacks.clear();
        incoming = latest = null;
        ambiguous = false;
        container = null;
        invalidate(true);
    }

    private synchronized void lostHistory() {
        connectionAmbiguous = true;
        uncertain();
    }

    private synchronized void uncertain() {
        epoch++;
        // Full-window/cursor replies have no request ID. An unknown command or rejection
        // can emit an indistinguishable correction, so counting replies cannot restore proof.
        // Keep this lifetime cold; unresolved network history also fences later lifetimes.
        ambiguous = true;
        invalidate(true);
    }

    private synchronized void invalidate(boolean uncertain) {
        generation++;
        contents = null;
        cursorKnown = false;
        blocked |= uncertain;
    }

    synchronized void readbackRequested() {
        invalidate(false);
        latest = null;
        if (container == null || retiring || ambiguous || connectionAmbiguous) {
            untrackedReadback = true;
            return;
        }
        if (readbacks.size() >= 64) {
            lostHistory();
            readbacks.clear();
            return;
        }
        latest = new Readback(container, epoch, lifetime);
        readbacks.addLast(latest);
    }

    static boolean take(NetworkManager network, Container container, ItemStack cursor) {
        CraftingBaseline candidate = active;
        return candidate != null && candidate.network == network && candidate.take(container, cursor);
    }

    boolean take(Container expected, ItemStack actualCursor) {
        if (!network.channel()
            .isOpen()
            || network.channel()
                .pipeline()
                .context(this) == null) {
            invalidate(true);
            return false;
        }
        // Drain earlier scheduled writes before trusting the tracked click generation. No Minecraft work
        // runs on Netty, and this fence never waits for a server response or a client packet callback.
        if (!network.channel()
            .eventLoop()
            .inEventLoop())
            network.channel()
                .eventLoop()
                .submit(() -> {})
                .syncUninterruptibly();
        synchronized (this) {
            boolean valid = network.channel()
                .isOpen()
                && network.channel()
                    .pipeline()
                    .context(this) != null
                && expected == container
                && !blocked
                && !ambiguous
                && !connectionAmbiguous
                && !retiring
                && pending.isEmpty()
                && queued == 0
                && contents != null
                && cursorKnown
                && CraftingSession.matchesWindow(expected, contents)
                && ItemStack.areItemStacksEqual(cursor, actualCursor);
            invalidate(false); // one activation owns the baseline
            return valid;
        }
    }

    @Override
    public void handlerRemoved(ChannelHandlerContext context) throws Exception {
        invalidate(true);
        super.handlerRemoved(context);
    }

    @Override
    public void write(ChannelHandlerContext context, Object message, ChannelPromise promise) throws Exception {
        synchronized (this) {
            if (readback(message)) {
                cpw.mods.fml.common.network.internal.FMLProxyPacket packet = (cpw.mods.fml.common.network.internal.FMLProxyPacket) message;
                if (container == null || packet.payload()
                    .getInt(
                        packet.payload()
                            .readerIndex() + 1)
                    != container.inventorySlots.size()) {
                    // A request for another size can still address a later container.
                    untrackedReadback = true;
                    uncertain();
                } else readbackRequested();
            } else if (message instanceof C0EPacketClickWindow) {
                C0EPacketClickWindow click = (C0EPacketClickWindow) message;
                epoch++;
                invalidate(false);
                if (container != null && click.func_149548_c() == container.windowId) {
                    if (!pending.add(key(click.func_149548_c(), click.func_149547_f()))) blocked = true;
                } else retiredClickWindows.add(click.func_149548_c());
            } else if (message instanceof C0FPacketConfirmTransaction) {
                C0FPacketConfirmTransaction reply = (C0FPacketConfirmTransaction) message;
                if (container != null && reply.func_149532_c() == container.windowId) uncertain();
                if (rejections.remove(key(reply.func_149532_c(), reply.func_149533_d()))) {
                    // Vanilla discards clicks while the rejected window is blocked. This ordered reply
                    // retires only earlier writes for that window; later clicks retain their own IDs.
                    // A fresh full-window/cursor readback is still required before any baseline reuse.
                    // These discarded clicks have no individual ACK. Their window ID must
                    // remain unsafe to reuse even after the pending set is retired here.
                    for (int id : pending) {
                        if ((id >>> 16) == reply.func_149532_c()) retiredClickWindows.add(id >>> 16);
                    }
                    pending.removeIf(id -> (id >>> 16) == reply.func_149532_c());
                }
            } else if (!(message instanceof C00PacketKeepAlive || message instanceof C03PacketPlayer
                || message instanceof C0APacketAnimation
                || queries.readOnly(message))) {
                    // Unknown inventory effects/corrections may cross a boundary too.
                    // Do not use a window transition as an acknowledgment of these writes.
                    unscopedWrite = true;
                    uncertain();
                }
        }
        super.write(context, message, promise);
    }

    private boolean readback(Object message) {
        if (!(message instanceof cpw.mods.fml.common.network.internal.FMLProxyPacket)) return false;
        cpw.mods.fml.common.network.internal.FMLProxyPacket packet = (cpw.mods.fml.common.network.internal.FMLProxyPacket) message;
        io.netty.buffer.ByteBuf bytes = packet.payload();
        int offset = bytes.readerIndex();
        // NEI's read-only, ordered full-window + cursor request. Do not consume its buffer.
        return "NEI".equals(packet.channel()) && bytes.readableBytes() == 5 && bytes.getUnsignedByte(offset) == 16;
    }

    private static int key(int window, short action) {
        return (window << 16) | (action & 0xffff);
    }

    @Override
    public void channelRead(ChannelHandlerContext context, Object message) throws Exception {
        Packet original = message instanceof Packet ? CraftingTransactions.AppliedPacket.original((Packet) message)
            : null;
        boolean boundary = original instanceof net.minecraft.network.play.server.S2DPacketOpenWindow
            || original instanceof net.minecraft.network.play.server.S2EPacketCloseWindow
            || original instanceof net.minecraft.network.play.server.S07PacketRespawn;
        if (boundary) {
            final long boundaryLifetime;
            synchronized (this) {
                retire();
                boundaryLifetime = lifetime;
                retiring = true;
                queued++;
            }
            super.channelRead(context, new CraftingTransactions.AppliedPacket((Packet) message, () -> {
                synchronized (this) {
                    queued--;
                    if (boundaryLifetime != lifetime) return;
                    retiring = false;
                    Minecraft mc = Minecraft.getMinecraft();
                    window(mc.thePlayer == null ? null : mc.thePlayer.openContainer);
                }
            }, () -> {
                synchronized (this) {
                    queued--;
                    if (boundaryLifetime != lifetime) return;
                    // A skipped boundary does not establish the new authoritative lifetime.
                    retiring = true;
                    uncertain();
                }
            }));
            return;
        }
        if (!(original instanceof S30PacketWindowItems || original instanceof S2FPacketSetSlot
            || original instanceof S32PacketConfirmTransaction)) {
            super.channelRead(context, message);
            return;
        }
        final long observed;
        final long observedLifetime;
        final Readback response;
        synchronized (this) {
            if (original instanceof S32PacketConfirmTransaction) {
                S32PacketConfirmTransaction confirmation = (S32PacketConfirmTransaction) original;
                if (container != null && confirmation.func_148889_c() == container.windowId
                    && !confirmation.func_148888_e()) {
                    rejections.add(key(confirmation.func_148889_c(), confirmation.func_148890_d()));
                    uncertain();
                }
            }
            if (original instanceof S30PacketWindowItems) {
                S30PacketWindowItems full = (S30PacketWindowItems) original;
                incoming = null;
                Readback first = readbacks.peekFirst();
                if (first != null && first.window.windowId == full.func_148911_c()) {
                    incoming = readbacks.removeFirst();
                } else if (first == null && container != null
                    && full.func_148911_c() == container.windowId
                    && contents != null
                    && cursorKnown
                    && !blocked
                    && !ambiguous
                    && !connectionAmbiguous
                    && pending.isEmpty()
                    && latest != null
                    && latest.epoch == epoch
                    && latest.lifetime == lifetime) {
                        // Like an applied slot delta, a full update may refresh an existing proof.
                        // It cannot invent a baseline after consumption, mutation or uncertainty.
                        incoming = latest;
                        incoming.contents = null;
                        invalidate(false); // require this update's cursor before publishing it
                    }
                response = incoming;
            } else if (original instanceof S2FPacketSetSlot && ((S2FPacketSetSlot) original).func_149175_c() == -1
                && ((S2FPacketSetSlot) original).func_149173_d() == -1) {
                    response = incoming;
                    incoming = null;
                } else response = null;
            queued++;
            observed = generation;
            observedLifetime = lifetime;
        }
        super.channelRead(
            context,
            new CraftingTransactions.AppliedPacket(
                (Packet) message,
                () -> applied(original, observed, observedLifetime, response),
                () -> skipped(observedLifetime)));
    }

    private synchronized void skipped(long observedLifetime) {
        queued--;
        if (observedLifetime == lifetime) uncertain();
    }

    private synchronized void applied(Packet packet, long observed, long observedLifetime, Readback response) {
        queued--;
        if (observedLifetime != lifetime || retiring) return;
        if (packet instanceof S32PacketConfirmTransaction) {
            S32PacketConfirmTransaction ack = (S32PacketConfirmTransaction) packet;
            pending.remove(key(ack.func_148889_c(), ack.func_148890_d()));
            if (container != null && ack.func_148889_c() == container.windowId && !ack.func_148888_e()) uncertain();
            return;
        }
        if (observed != generation || ambiguous || connectionAmbiguous || !pending.isEmpty() || container == null)
            return;
        if (packet instanceof S30PacketWindowItems) {
            S30PacketWindowItems full = (S30PacketWindowItems) packet;
            // Only the oldest outstanding request can own this full-window/cursor pair.
            // Never stamp an older reply with the generation of a newer request.
            if (response == null || response.window != container
                || response.lifetime != lifetime
                || response.epoch != epoch
                || full.func_148910_d().length != container.inventorySlots.size()) {
                invalidate(true);
                return;
            }
            response.contents = new ItemStack[full.func_148910_d().length];
            for (int i = 0; i < response.contents.length; i++) response.contents[i] = copy(full.func_148910_d()[i]);
        } else {
            S2FPacketSetSlot slot = (S2FPacketSetSlot) packet;
            int window = slot.func_149175_c();
            int index = slot.func_149173_d();
            if (window == -1 && index == -1) {
                if (response == null || response != latest
                    || response.window != container
                    || response.lifetime != lifetime
                    || response.epoch != epoch
                    || response.contents == null) return;
                contents = response.contents;
                cursor = copy(slot.func_149174_e());
                cursorKnown = true;
                blocked = false;
            } else if (contents != null && window == container.windowId && index >= 0 && index < contents.length) {
                contents[index] = copy(slot.func_149174_e());
            } else if (contents != null) invalidate(true);
        }
    }

    private static ItemStack copy(ItemStack stack) {
        return stack == null ? null : stack.copy();
    }
}
