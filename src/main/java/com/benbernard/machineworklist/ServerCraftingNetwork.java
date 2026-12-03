package com.benbernard.machineworklist;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.S07PacketRespawn;
import net.minecraft.network.play.server.S2DPacketOpenWindow;
import net.minecraft.network.play.server.S2EPacketCloseWindow;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.FMLEventChannel;
import cpw.mods.fml.common.network.FMLNetworkEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;

/** Optional common/server endpoint. All world and container access runs on the server thread. */
public final class ServerCraftingNetwork {

    static FMLEventChannel channel;
    private static final ServerCraftingNetwork INSTANCE = new ServerCraftingNetwork();
    private final Map<NetworkManager, State> states = new HashMap<>();
    private final ConcurrentLinkedQueue<Inbound> queue = new ConcurrentLinkedQueue<>();
    private final Map<NetworkManager, AtomicInteger> perConnection = new ConcurrentHashMap<>();
    private final AtomicInteger queued = new AtomicInteger();
    private volatile Thread serverThread;
    private long tick;

    static void init() {
        channel = NetworkRegistry.INSTANCE.newEventDrivenChannel(CraftingProtocol.CHANNEL);
        channel.register(INSTANCE);
        FMLCommonHandler.instance()
            .bus()
            .register(INSTANCE);
    }

    private static final class Inbound {

        final NetworkManager manager;
        final byte[] bytes;

        Inbound(NetworkManager manager, byte[] bytes) {
            this.manager = manager;
            this.bytes = bytes;
        }
    }

    static final class State extends ChannelDuplexHandler {

        final NetworkManager manager;
        final long session = new java.security.SecureRandom().nextLong() | 1L;
        final AtomicLong boundaries = new AtomicLong();
        long observedBoundary, token, lastNonce, challenge;
        int windowId;
        long rateTick;
        int requests;
        Container window;
        EntityPlayerMP player;

        State(NetworkManager manager) {
            this.manager = manager;
            manager.channel()
                .pipeline()
                .addBefore(
                    manager.channel()
                        .pipeline()
                        .context(manager)
                        .name(),
                    "worklist_server_windows",
                    this);
        }

        @Override
        public void handlerRemoved(ChannelHandlerContext context) throws Exception {
            if (manager.channel()
                .isOpen())
                manager.closeChannel(
                    new net.minecraft.util.ChatComponentText(
                        "Crafting synchronization was interrupted. Reconnect before crafting."));
            super.handlerRemoved(context);
        }

        @Override
        public void write(ChannelHandlerContext context, Object message, ChannelPromise promise) throws Exception {
            if (message instanceof S2DPacketOpenWindow || message instanceof S2EPacketCloseWindow
                || message instanceof S07PacketRespawn) boundaries.incrementAndGet();
            super.write(context, message, promise);
        }

        @Override
        public void channelRead(ChannelHandlerContext context, Object message) throws Exception {
            if (message instanceof net.minecraft.network.play.client.C0DPacketCloseWindow) boundaries.incrementAndGet();
            super.channelRead(context, message);
        }

        boolean refresh(EntityPlayerMP current) {
            // Drain earlier outbound boundaries before deciding that a token still addresses this window.
            if (!manager.channel()
                .eventLoop()
                .inEventLoop())
                manager.channel()
                    .eventLoop()
                    .submit(() -> {})
                    .syncUninterruptibly();
            long boundary = boundaries.get();
            if (player == current && window == current.openContainer
                && windowId == current.openContainer.windowId
                && observedBoundary == boundary) return false;
            player = current;
            window = current.openContainer;
            windowId = window.windowId;
            observedBoundary = boundary;
            token++;
            if (token <= 0) throw new IllegalStateException("Window token exhausted");
            return true;
        }

        CraftingProtocol.Response execute(EntityPlayerMP player, CraftingProtocol.Request request) {
            if (request.session != session) return null;
            refresh(player);
            if (request.nonce < lastNonce) return null;
            boolean duplicate = request.nonce == lastNonce;
            lastNonce = request.nonce;
            CraftingProtocol.Response response;
            if (request.token != token || request.window != window.windowId) {
                response = new CraftingProtocol.Response();
                response.session = request.session;
                response.token = request.token;
                response.nonce = request.nonce;
                response.window = request.window;
                response.status = CraftingProtocol.RETIRED;
                response.contents = new net.minecraft.item.ItemStack[0];
            } else {
                if (duplicate) request.repair = true; // Return current repair state, never replay effects or an old
                                                      // snapshot.
                response = ServerCraftingExecutor.execute(player, window, request);
            }
            return response;
        }

        void describe() {
            PacketBuffer out = CraftingProtocol.start(CraftingProtocol.WINDOW);
            out.writeLong(challenge);
            out.writeLong(session);
            out.writeLong(token);
            out.writeInt(window.windowId);
            out.writeShort(
                window.inventorySlots.size() <= CraftingProtocol.MAX_SLOTS ? window.inventorySlots.size() : 0);
            out.writeBoolean(ServerCraftingExecutor.supported(window));
            send(out);
        }

        void send(PacketBuffer out) {
            channel.sendTo(CraftingProtocol.packet(out), player);
        }
    }

    @SubscribeEvent
    public void receive(FMLNetworkEvent.ServerCustomPacketEvent event) {
        int length = event.packet.payload()
            .readableBytes();
        if (length < 5 || length > CraftingProtocol.MAX_BYTES) return;
        byte[] bytes = new byte[length];
        event.packet.payload()
            .getBytes(
                event.packet.payload()
                    .readerIndex(),
                bytes);
        if (Thread.currentThread() == serverThread) {
            process(new Inbound(event.manager, bytes));
            return;
        }
        AtomicInteger count = perConnection.computeIfAbsent(event.manager, ignored -> new AtomicInteger());
        if (count.incrementAndGet() > 4) {
            count.decrementAndGet();
            return;
        }
        if (queued.incrementAndGet() > 256) {
            queued.decrementAndGet();
            count.decrementAndGet();
            return;
        }
        queue.add(new Inbound(event.manager, bytes));
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        serverThread = Thread.currentThread();
        if (event.phase == TickEvent.Phase.START) {
            tick++;
            return;
        }
        for (int i = 0; i < 256; i++) {
            Inbound incoming = queue.poll();
            if (incoming == null) break;
            queued.decrementAndGet();
            AtomicInteger count = perConnection.get(incoming.manager);
            if (count != null) count.decrementAndGet();
            process(incoming);
        }
        for (State state : new ArrayList<>(states.values())) {
            if (!state.manager.channel()
                .isOpen() || !(state.manager.getNetHandler() instanceof NetHandlerPlayServer)) {
                states.remove(state.manager);
                perConnection.remove(state.manager);
                continue;
            }
            EntityPlayerMP player = ((NetHandlerPlayServer) state.manager.getNetHandler()).playerEntity;
            if (player != null && player.openContainer != null && state.refresh(player)) state.describe();
        }
        perConnection.keySet()
            .removeIf(
                manager -> !manager.channel()
                    .isOpen());
    }

    private void process(Inbound incoming) {
        if (!incoming.manager.channel()
            .isOpen() || !(incoming.manager.getNetHandler() instanceof NetHandlerPlayServer)) return;
        EntityPlayerMP player = ((NetHandlerPlayServer) incoming.manager.getNetHandler()).playerEntity;
        if (player == null || player.openContainer == null) return;
        try {
            PacketBuffer input = CraftingProtocol.input(Unpooled.wrappedBuffer(incoming.bytes));
            // An incompatible optional handshake must fall back, not disconnect the player.
            if (input.getUnsignedByte(input.readerIndex()) == CraftingProtocol.HELLO
                && input.getInt(input.readerIndex() + 1) != CraftingProtocol.VERSION) return;
            int type = CraftingProtocol.type(input);
            State state = states.get(incoming.manager);
            if (type == CraftingProtocol.HELLO) {
                long challenge = input.readLong();
                CraftingProtocol.end(input);
                if (state != null) return; // One handshake per connection; do not rebind replay history.
                state = new State(incoming.manager);
                states.put(incoming.manager, state);
                state.challenge = challenge;
                state.refresh(player);
                state.describe();
                return;
            }
            if (state == null || type != CraftingProtocol.EXECUTE && type != CraftingProtocol.REPAIR) return;
            if (state.rateTick != tick) {
                state.rateTick = tick;
                state.requests = 0;
            }
            if (++state.requests > 4) return;
            CraftingProtocol.Request request = CraftingProtocol.decode(input, type == CraftingProtocol.REPAIR);
            if (request.session != state.session) return;
            if (state.refresh(player)) state.describe();
            CraftingProtocol.Response response = state.execute(player, request);
            if (response == null) return;
            if (state.refresh(player) || response.status == CraftingProtocol.RETIRED) state.describe();
            state.send(CraftingProtocol.encode(response));
        } catch (java.io.IOException | RuntimeException malformed) {
            org.apache.logging.log4j.LogManager.getLogger("machineworklist")
                .warn("Unable to process tagged crafting request", malformed);
            // If a result cannot be serialized/applied safely, retiring the connection is the
            // only reliable boundary; never unlock an unsynchronized live inventory.
            incoming.manager.closeChannel(
                new net.minecraft.util.ChatComponentText(
                    "Invalid or unsynchronizable crafting request. Reconnect before crafting."));
        }
    }

    private ServerCraftingNetwork() {}
}
