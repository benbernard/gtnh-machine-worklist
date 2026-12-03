package com.benbernard.machineworklist;

import java.util.concurrent.atomic.AtomicLong;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Container;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.client.C0DPacketCloseWindow;
import net.minecraft.network.play.client.C0EPacketClickWindow;
import net.minecraft.network.play.server.S07PacketRespawn;
import net.minecraft.network.play.server.S2DPacketOpenWindow;
import net.minecraft.network.play.server.S2EPacketCloseWindow;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;

/** Server assistance is available only after an explicit versioned response on this connection. */
public final class ClientCraftingNetwork extends ChannelDuplexHandler {

    private static ClientCraftingNetwork active;
    private final NetworkManager manager;
    private final java.util.function.Consumer<PacketBuffer> sender;
    private final long challenge = new java.security.SecureRandom().nextLong();
    private final AtomicLong epoch = new AtomicLong();
    private final AtomicLong nonce = new AtomicLong();
    private volatile long session, token;
    private volatile int windowId = -1, slots;
    private volatile boolean executionSupported;
    private Container window;
    private volatile Transfer transfer;
    private volatile boolean repairNeeded;

    static void init() {
        ServerCraftingNetwork.channel.register(new Receiver());
    }

    private ClientCraftingNetwork(NetworkManager manager) {
        this(manager, out -> ServerCraftingNetwork.channel.sendToServer(CraftingProtocol.packet(out)));
    }

    ClientCraftingNetwork(NetworkManager manager, java.util.function.Consumer<PacketBuffer> sender) {
        this.manager = manager;
        this.sender = sender;
        manager.channel()
            .pipeline()
            .addBefore(
                manager.channel()
                    .pipeline()
                    .context(manager)
                    .name(),
                "worklist_client_protocol",
                this);
        PacketBuffer hello = CraftingProtocol.start(CraftingProtocol.HELLO);
        hello.writeLong(challenge);
        send(hello);
    }

    static void tick(Minecraft mc) {
        NetworkManager current = mc.getNetHandler() == null ? null
            : mc.getNetHandler()
                .getNetworkManager();
        if (active != null && (active.manager != current || !active.manager.channel()
            .isOpen())) {
            if (active.manager.channel()
                .pipeline()
                .context(active) != null)
                active.manager.channel()
                    .pipeline()
                    .remove(active);
            active = null;
        }
        if (current == null || !current.channel()
            .isOpen()
            || current.channel()
                .pipeline()
                .context(current) == null
            || mc.thePlayer == null) return;
        if (active == null && ServerCraftingNetwork.channel == null) return;
        if (active == null) active = new ClientCraftingNetwork(current);
        Container next = mc.thePlayer.openContainer;
        if (active.window != next) {
            if (active.window != null) {
                active.epoch.incrementAndGet();
                if (active.transfer != null) active.transfer.retire();
            }
            active.window = next;
        }
        Transfer pending = active.transfer;
        if (pending != null) pending.tick();
        if (active.repairNeeded && (active.transfer == null || active.transfer.closed) && active.available(next)) {
            Transfer repair = new Transfer(active, next);
            active.transfer = repair;
            repair.begin();
            repair.repair();
        }
    }

    static Transfer attach(NetworkManager manager, Container window) {
        ClientCraftingNetwork current = active;
        if (current == null || current.manager != manager
            || current.repairNeeded
            || !current.executionSupported
            || !current.available(window)) return null;
        Transfer transfer = new Transfer(current, window);
        current.transfer = transfer;
        return transfer;
    }

    private boolean available(Container current) {
        return manager.channel()
            .pipeline()
            .context(this) != null && session != 0
            && token > 0
            && current != null
            && current == window
            && current.windowId == windowId
            && current.inventorySlots.size() == slots;
    }

    static boolean blocksInput(GuiContainer gui) {
        return active != null && active.repairNeeded
            && Minecraft.getMinecraft().thePlayer != null
            && gui.inventorySlots == Minecraft.getMinecraft().thePlayer.openContainer;
    }

    private void retire() {
        epoch.incrementAndGet();
        token = 0;
        Transfer pending = transfer;
        if (pending != null) pending.retire();
    }

    @Override
    public void handlerRemoved(ChannelHandlerContext context) throws Exception {
        retire();
        if (repairNeeded && manager.channel()
            .isOpen())
            manager.closeChannel(
                new net.minecraft.util.ChatComponentText(
                    "Crafting synchronization was interrupted. Reconnect before crafting."));
        super.handlerRemoved(context);
    }

    @Override
    public void write(ChannelHandlerContext context, Object message, ChannelPromise promise) throws Exception {
        if (message instanceof C0DPacketCloseWindow) retire();
        super.write(context, message, promise);
    }

    @Override
    public void channelRead(ChannelHandlerContext context, Object message) throws Exception {
        Packet original = message instanceof Packet ? CraftingTransactions.AppliedPacket.original((Packet) message)
            : null;
        if (original instanceof S2DPacketOpenWindow || original instanceof S2EPacketCloseWindow
            || original instanceof S07PacketRespawn) retire();
        super.channelRead(context, message);
    }

    private void send(PacketBuffer out) {
        sender.accept(out);
    }

    public static final class Receiver {

        @SubscribeEvent
        public void receive(FMLNetworkEvent.ClientCustomPacketEvent event) {
            int length = event.packet.payload()
                .readableBytes();
            if (length < 5 || length > CraftingProtocol.MAX_BYTES) return;
            byte[] bytes = new byte[length];
            event.packet.payload()
                .getBytes(
                    event.packet.payload()
                        .readerIndex(),
                    bytes);
            Minecraft mc = Minecraft.getMinecraft();
            mc.func_152343_a(() -> {
                ClientCraftingNetwork current = active;
                if (current == null || current.manager != event.manager || mc.thePlayer == null) return null;
                try {
                    PacketBuffer input = CraftingProtocol.input(Unpooled.wrappedBuffer(bytes));
                    int type = CraftingProtocol.type(input);
                    if (type == CraftingProtocol.WINDOW) {
                        long challenge = input.readLong(), session = input.readLong(), token = input.readLong();
                        int id = input.readInt(), slots = input.readUnsignedShort();
                        boolean supported = input.readBoolean();
                        CraftingProtocol.end(input);
                        if (challenge != current.challenge || token < 1 || slots > CraftingProtocol.MAX_SLOTS)
                            return null;
                        if (current.session != 0 && current.session != session) return null;
                        if (current.token > token) return null;
                        current.executionSupported = supported;
                        current.session = session;
                        current.token = token;
                        current.windowId = id;
                        current.slots = slots;
                        if (slots == 0 && current.repairNeeded) current.manager.closeChannel(
                            new net.minecraft.util.ChatComponentText(
                                "This container cannot be synchronized safely. Reconnect before crafting."));
                    } else if (type == CraftingProtocol.RESULT) {
                        CraftingProtocol.Response response = CraftingProtocol.response(input);
                        Transfer pending = current.transfer;
                        if (pending != null) pending.apply(response);
                    }
                } catch (java.io.IOException | RuntimeException malformed) {
                    // No untagged packet or malformed response can release the repair lock.
                }
                return null;
            });
        }
    }

    static final class Transfer {

        final ClientCraftingNetwork owner;
        final Container window;
        final long session, token, epoch;
        CraftingProtocol.Request request;
        boolean sealed, waiting, done, success, invalid, closed, repairing;
        int ticks;

        Transfer(ClientCraftingNetwork owner, Container window) {
            this.owner = owner;
            this.window = window;
            session = owner.session;
            token = owner.token;
            epoch = owner.epoch.get();
        }

        synchronized void begin() {
            if (closed || waiting) throw new IllegalStateException("Server crafting result still pending");
            request = new CraftingProtocol.Request();
            request.session = session;
            request.token = token;
            request.window = window.windowId;
            request.slots = window.inventorySlots.size();
            request.before = InventoryFingerprint
                .window(window, Minecraft.getMinecraft().thePlayer.inventory.getItemStack());
            sealed = done = success = invalid = repairing = false;
            ticks = 0;
        }

        synchronized boolean admit() {
            if (!valid() || request == null || !request.clicks.isEmpty()) return false;
            done = success = true;
            return true; // Execution still requires server comparison of the actual starting state.
        }

        synchronized boolean capture(C0EPacketClickWindow click) {
            if (closed || click.func_149548_c() != window.windowId) return false;
            if (sealed || request == null || done) {
                invalid = true;
                return false;
            }
            CraftingProtocol.Click recorded = new CraftingProtocol.Click(
                click.func_149544_d(),
                click.func_149543_e(),
                click.func_149542_h(),
                InventoryFingerprint.item(click.func_149546_g()));
            if (!recorded.allowed(request.slots) || request.clicks.size() >= CraftingProtocol.MAX_CLICKS)
                invalid = true;
            else request.clicks.add(recorded);
            return true;
        }

        void seal() {
            synchronized (this) {
                request.after = InventoryFingerprint
                    .window(window, Minecraft.getMinecraft().thePlayer.inventory.getItemStack());
            }
            owner.manager.channel()
                .eventLoop()
                .execute(() -> {
                    synchronized (Transfer.this) {
                        if (closed) return;
                        sealed = true;
                        waiting = true;
                        if (invalid || request.clicks.isEmpty()) {
                            request.repair = true;
                            repairing = true;
                        }
                        sendRequest();
                    }
                });
        }

        private void sendRequest() {
            request.nonce = owner.nonce.incrementAndGet();
            ticks = 0;
            owner.send(CraftingProtocol.encode(request));
        }

        void repair() {
            owner.manager.channel()
                .eventLoop()
                .execute(() -> {
                    synchronized (Transfer.this) {
                        if (closed) return;
                        request.repair = true;
                        repairing = sealed = waiting = true;
                        done = false;
                        success = false;
                        owner.repairNeeded = true;
                        sendRequest();
                    }
                });
        }

        synchronized void tick() {
            if (closed || !waiting) return;
            if (++ticks == CraftingTransactions.MAX_TICKS && !repairing) repair();
        }

        private boolean valid() {
            Minecraft mc = Minecraft.getMinecraft();
            return active == owner && owner.manager.channel()
                .isOpen()
                && mc.thePlayer != null
                && mc.thePlayer.openContainer == window
                && owner.epoch.get() == epoch
                && owner.session == session
                && owner.token == token;
        }

        synchronized void apply(CraftingProtocol.Response response) {
            if (closed || request == null
                || !waiting
                || response.session != session
                || response.token != token
                || response.nonce != request.nonce
                || response.window != window.windowId) return;
            if (!valid() || response.status == CraftingProtocol.RETIRED) {
                retire();
                return;
            }
            if (response.contents.length != window.inventorySlots.size()) return;
            if (invalid && !repairing) {
                repair();
                return;
            }
            window.putStacksInSlots(response.contents);
            Minecraft.getMinecraft().thePlayer.inventory.setItemStack(response.cursor);
            waiting = false;
            done = true;
            success = response.status == CraftingProtocol.OK && !repairing
                && !invalid
                && response.executed == request.clicks.size()
                && java.security.MessageDigest.isEqual(
                    request.after,
                    InventoryFingerprint.window(window, Minecraft.getMinecraft().thePlayer.inventory.getItemStack()));
            owner.repairNeeded = false;
            if (repairing && CraftingSession.running() == false) close();
        }

        synchronized void retire() {
            if (!done && request != null) owner.repairNeeded = true;
            closed = true;
            waiting = false;
            done = true;
            success = false;
        }

        synchronized boolean ready() {
            return done && success;
        }

        synchronized boolean refusing() {
            return !done && request != null;
        }

        synchronized boolean rejected() {
            return done && !success;
        }

        boolean deferFinish() {
            if (!owner.manager.channel()
                .eventLoop()
                .inEventLoop())
                owner.manager.channel()
                    .eventLoop()
                    .submit(() -> {})
                    .syncUninterruptibly();
            synchronized (this) {
                if (closed || done || request == null || !valid() || !waiting && request.clicks.isEmpty()) return false;
                if (!repairing) repair();
                return true;
            }
        }

        synchronized void close() {
            closed = true;
            if (owner.transfer == this) owner.transfer = null;
        }
    }
}
