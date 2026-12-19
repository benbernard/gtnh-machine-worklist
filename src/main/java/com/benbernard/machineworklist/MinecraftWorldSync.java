package com.benbernard.machineworklist;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.storage.ThreadedFileIOBase;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sinthoras.visualprospecting.Utils;
import com.sinthoras.visualprospecting.VP;
import com.sinthoras.visualprospecting.database.ClientCache;
import com.sinthoras.visualprospecting.database.DimensionCache;
import com.sinthoras.visualprospecting.database.OreVeinPosition;
import com.sinthoras.visualprospecting.database.UndergroundFluidPosition;
import com.sinthoras.visualprospecting.database.WorldCache;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.ModContainer;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

public final class MinecraftWorldSync {

    private static final Pattern DIMENSION = Pattern.compile("DIM-?(0|[1-9][0-9]{0,9})\\.dat");
    private static final long MAX_DIMENSION_BYTES = 1024 * 1024;
    private static final int MAX_DIMENSIONS = 64;

    private final Path bridge;
    private final Field cacheDirectory;
    private final Field loaded;
    private final Field dimensions;
    private final ExecutorService files = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "Minecraft world sync");
        thread.setDaemon(true);
        return thread;
    });
    private static volatile MinecraftWorldSync registered;

    private final Map<Path, NBTTagCompound> pendingWrites = new ConcurrentHashMap<>();
    private final List<Visit> departures = new ArrayList<>();
    private Visit active;
    private int ticks;

    private MinecraftWorldSync(Path bridge) throws ReflectiveOperationException {
        this.bridge = bridge;
        cacheDirectory = field("worldCache");
        loaded = field("isLoaded");
        dimensions = field("dimensions");
    }

    static void register() {
        ModContainer mod = Loader.instance()
            .getIndexedModList()
            .get("visualprospecting");
        if (mod == null || !"1.4.8".equals(mod.getVersion())) return;
        Path directory = Minecraft.getMinecraft().mcDataDir.toPath()
            .resolve(".minecraft-sync-live");
        try {
            String launch = new String(Files.readAllBytes(directory.resolve("session")), StandardCharsets.US_ASCII)
                .trim();
            if (!UUID.fromString(launch)
                .toString()
                .equals(launch)) return;
            Path bridge = directory.resolve(launch);
            if (Files.isDirectory(bridge) && WorldCache.class.getDeclaredField("machineworklistWorldSync")
                .getBoolean(null)
                && ClientCache.class.getDeclaredField("machineworklistWorldSync")
                    .getBoolean(null)) {
                MinecraftWorldSync sync = new MinecraftWorldSync(bridge);
                FMLCommonHandler.instance()
                    .bus()
                    .register(sync);
                registered = sync;
            }
        } catch (IOException | ReflectiveOperationException | IllegalArgumentException unavailable) {
            // Older helpers and unhooked launches keep the normal VisualProspecting lifecycle.
        }
    }

    private static Field field(String name) throws ReflectiveOperationException {
        Field field = WorldCache.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft game = Minecraft.getMinecraft();
        NetHandlerPlayClient connection = game.getNetHandler();
        try {
            synchronized (ClientCache.instance) {
                if (active != null && (game.theWorld == null || connection != active.connection)) {
                    departures.add(active);
                    active = null;
                }
                Iterator<Visit> pending = departures.iterator();
                while (pending.hasNext()) {
                    Visit leaving = pending.next();
                    if (!leaving.connection.getNetworkManager()
                        .isChannelOpen()) {
                        leaving.queueSnapshot();
                        pending.remove();
                    }
                }
                if (connection != null && game.thePlayer != null && game.theWorld != null) tickCache(game, connection);
            }
        } catch (ReflectiveOperationException | IllegalArgumentException unavailable) {
            // This launch still uses the normal game-close sync.
        }
    }

    public static File[] listDimensions(File directory, Object cache) {
        MinecraftWorldSync sync = registered;
        if (sync == null || cache != ClientCache.instance) return directory.listFiles();
        Set<File> candidates = new LinkedHashSet<>();
        for (Path pending : sync.pendingWrites.keySet()) {
            if (directory.toPath()
                .equals(pending.getParent())) candidates.add(pending.toFile());
        }
        File[] files = directory.listFiles();
        if (files != null) candidates.addAll(Arrays.asList(files));
        return candidates.toArray(new File[0]);
    }

    public static boolean hasDimension(File file, Object cache) {
        MinecraftWorldSync sync = registered;
        return (sync != null && cache == ClientCache.instance && sync.pendingWrites.containsKey(file.toPath()))
            || file.isFile();
    }

    /** For rapid rejoin, prefer a complete queued version over the file still being written. */
    public static NBTTagCompound readDimension(File file, Object cache) {
        MinecraftWorldSync sync = registered;
        if (sync != null && cache == ClientCache.instance) {
            NBTTagCompound pending = sync.pendingWrites.get(file.toPath());
            if (pending != null) return pending;
        }
        return Utils.readNBT(file);
    }

    /** Called under the cache monitor, after VisualProspecting queues its own save. */
    public static void dimensionSaved(File file, NBTTagCompound tag, Object cache) {
        MinecraftWorldSync sync = registered;
        if (sync == null || cache != ClientCache.instance) return;
        Path path = file.toPath();
        sync.trackWrite(path, tag);
        if (sync.active != null && sync.active.capture(path, tag)) return;
        for (Visit departing : sync.departures) {
            if (departing.capture(path, tag)) return;
        }
    }

    private void trackWrite(Path path, NBTTagCompound tag) {
        pendingWrites.put(path, tag);
        ThreadedFileIOBase.threadedIOInstance.queueIO(() -> {
            pendingWrites.computeIfPresent(path, (ignored, current) -> current == tag ? null : current);
            return false;
        });
    }

    private void tickCache(Minecraft game, NetHandlerPlayClient connection) throws IllegalAccessException {
        if (active == null && loaded.getBoolean(ClientCache.instance)) {
            Path cache = ((File) cacheDirectory.get(ClientCache.instance)).toPath();
            String player = game.thePlayer.getPersistentID()
                .toString();
            if (!cache.getParent()
                .getFileName()
                .toString()
                .equals(player)) return;
            String folder = cache.getFileName()
                .toString();
            int separator = folder.lastIndexOf('_');
            if (separator == -1) return;
            String world = folder.substring(separator + 1);
            if (!UUID.fromString(world)
                .toString()
                .equals(world)) return;
            Visit visiting = new Visit(
                bridge.resolve(
                    UUID.randomUUID()
                        .toString()),
                connection,
                cache,
                player,
                world,
                game.isSingleplayer() && game.getIntegratedServer() != null);
            active = visiting;
            ticks = 0;
            if (!visiting.solo) visiting.refresh();
            else if (ClientConfig.syncMinecraftWorlds()) files.execute(visiting::join);
        }
        if (active != null) {
            if (loaded.getBoolean(ClientCache.instance)
                && active.cache.equals(((File) cacheDirectory.get(ClientCache.instance)).toPath())) active.applyPull();
            if (++ticks % 20 == 0) active.readPull();
            if (!active.solo && ticks % 1200 == 0
                && loaded.getBoolean(ClientCache.instance)
                && active.cache.equals(((File) cacheDirectory.get(ClientCache.instance)).toPath())) active.refresh();
        }
    }

    @SuppressWarnings("unchecked")
    private Map<Integer, DimensionCache> liveDimensions() throws IllegalAccessException {
        return (Map<Integer, DimensionCache>) dimensions.get(ClientCache.instance);
    }

    static boolean usableFluid(UndergroundFluidPosition fluid) {
        if (fluid.fluid == null || fluid.chunks == null || fluid.chunks.length != VP.undergroundFluidSizeChunkX)
            return false;
        for (int[] row : fluid.chunks) {
            if (row == null || row.length != VP.undergroundFluidSizeChunkZ) return false;
        }
        return true;
    }

    private final class Visit {

        private final Path ticket;
        private final NetHandlerPlayClient connection;
        private final Path cache;
        private final String player;
        private final String world;
        private final boolean solo;
        private final Map<String, NBTTagCompound> saved = new HashMap<>();
        private CompletableFuture<List<DimensionCache>> pull;
        private boolean applied;
        private Visit refresh;
        private String mapFolder;
        private final List<String> waypoints = new ArrayList<>();

        // Snapshot on the client thread under the cache monitor. Compress on the bridge thread.
        private void refresh() throws IllegalAccessException {
            Visit next = new Visit(
                bridge.resolve(
                    UUID.randomUUID()
                        .toString()),
                connection,
                cache,
                player,
                world,
                false);
            for (DimensionCache dimension : liveDimensions().values()) {
                next.saved.put("DIM" + dimension.dimensionId + ".dat", dimension.saveToNbt());
            }
            next.mapFolder = currentMap();
            refresh = next;
            files.execute(() -> next.snapshot("refresh"));
        }

        private String currentMap() {
            try {
                File folder = (File) Class.forName("journeymap.client.io.FileHandler")
                    .getMethod("getWaypointDir")
                    .invoke(null);
                return folder.getParentFile()
                    .getName();
            } catch (ReflectiveOperationException | RuntimeException unavailable) {
                return null;
            }
        }

        private void addWaypoints() {
            if (waypoints.isEmpty() || mapFolder == null || !mapFolder.equals(currentMap())) return;
            try {
                Class<?> type = Class.forName("journeymap.client.model.Waypoint");
                Class<?> store = Class.forName("journeymap.client.waypoint.WaypointStore");
                Object instance = store.getMethod("instance")
                    .invoke(null);
                for (String json : waypoints) {
                    Object point = type.getMethod("fromString", String.class)
                        .invoke(null, json);
                    if (point != null) store.getMethod("add", type)
                        .invoke(instance, point);
                }
            } catch (ReflectiveOperationException | RuntimeException unavailable) {
                // The helper also saves new waypoints for the next login.
            }
        }

        private Visit(Path ticket, NetHandlerPlayClient connection, Path cache, String player, String world,
            boolean solo) {
            this.ticket = ticket;
            this.connection = connection;
            this.cache = cache;
            this.player = player;
            this.world = world;
            this.solo = solo;
        }

        private void request(String name) throws IOException {
            Files.createDirectories(ticket);
            JsonObject request = new JsonObject();
            request.addProperty("world", world);
            request.addProperty("player", player);
            request.addProperty(
                "folder",
                cache.getFileName()
                    .toString());
            request.addProperty("solo", solo);
            if (mapFolder != null) request.addProperty("map", mapFolder);
            Path temporary = ticket.resolve(name + ".tmp");
            Files.write(
                temporary,
                request.toString()
                    .getBytes(StandardCharsets.UTF_8));
            Files.move(temporary, ticket.resolve(name + ".json"), StandardCopyOption.ATOMIC_MOVE);
        }

        private void join() {
            try {
                request("join");
            } catch (IOException unavailable) {
                // The initial game cache remains usable.
            }
        }

        private boolean capture(Path path, NBTTagCompound tag) {
            if (!cache.equals(path.getParent())) return false;
            saved.put(
                path.getFileName()
                    .toString(),
                tag);
            return true;
        }

        private void queueSnapshot() {
            if ((solo && !ClientConfig.syncMinecraftWorlds()) || saved.isEmpty() || saved.size() > MAX_DIMENSIONS)
                return;
            // The marker runs after the mod's writes. Compression and all bridge IO stay
            // off Minecraft's IO queue so a quick rejoin cannot wait behind a bridge copy.
            ThreadedFileIOBase.threadedIOInstance.queueIO(() -> {
                files.execute(() -> snapshot("leave"));
                return false;
            });
        }

        private void snapshot(String operation) {
            Path snapshot = ticket.resolve("snapshot");
            try {
                Files.createDirectories(snapshot);
                for (Map.Entry<String, NBTTagCompound> entry : saved.entrySet()) {
                    Path file = snapshot.resolve(entry.getKey());
                    try (OutputStream stream = Files.newOutputStream(file)) {
                        CompressedStreamTools.writeCompressed(entry.getValue(), stream);
                    }
                    if (Files.size(file) > MAX_DIMENSION_BYTES) return;
                }
                request(operation);
            } catch (IOException unavailable) {
                // Never announce a snapshot whose export did not finish.
            }
        }

        private void readPull() {
            if (refresh != null) {
                refresh.readPull();
                return;
            }
            if (pull != null || applied) return;
            pull = CompletableFuture.supplyAsync(this::readDimensions, files);
        }

        private List<DimensionCache> readDimensions() {
            Path result = ticket.resolve("pulled");
            if (!Files.isDirectory(result)) return null;
            List<DimensionCache> caches = new ArrayList<>();
            try (DirectoryStream<Path> entries = Files.newDirectoryStream(result, "DIM*.dat")) {
                Path points = result.resolve("waypoints.json");
                if (Files.isRegularFile(points)) {
                    for (com.google.gson.JsonElement point : new JsonParser()
                        .parse(new String(Files.readAllBytes(points), StandardCharsets.UTF_8))
                        .getAsJsonArray()) {
                        waypoints.add(point.getAsString());
                    }
                }
                for (Path file : entries) {
                    String name = file.getFileName()
                        .toString();
                    if (!DIMENSION.matcher(name)
                        .matches()) continue;
                    if (caches.size() >= MAX_DIMENSIONS || Files.size(file) > MAX_DIMENSION_BYTES) break;
                    int id = Integer.parseInt(name.substring(3, name.length() - 4));
                    try (InputStream stream = Files.newInputStream(file)) {
                        DimensionCache incoming = new DimensionCache(id);
                        incoming.loadFromNbt(CompressedStreamTools.readCompressed(stream));
                        caches.add(incoming);
                    }
                }
            } catch (IOException | RuntimeException invalid) {
                return new ArrayList<>();
            }
            return caches;
        }

        private void applyPull() throws IllegalAccessException {
            if (refresh != null) {
                refresh.applyPull();
                return;
            }
            if (pull == null || !pull.isDone()) return;
            List<DimensionCache> caches = pull.getNow(null);
            pull = null;
            if (caches == null) return;
            applied = true;
            addWaypoints();
            Map<Integer, DimensionCache> current = liveDimensions();
            for (DimensionCache incoming : caches) {
                DimensionCache here = current.computeIfAbsent(incoming.dimensionId, DimensionCache::new);
                // Joining keeps any locally known reading, including discoveries made while the
                // request was in flight. The close-time merge resolves conflicting readings.
                for (OreVeinPosition ore : incoming.getAllOreVeins()) {
                    if (here.getOreVein(ore.chunkX, ore.chunkZ) == OreVeinPosition.EMPTY_VEIN) here.putOreVein(ore);
                }
                for (UndergroundFluidPosition fluid : incoming.getAllUndergroundFluids()) {
                    if (usableFluid(fluid) && here.getUndergroundFluid(fluid.chunkX, fluid.chunkZ)
                        == UndergroundFluidPosition.NOT_PROSPECTED) here.putUndergroundFluid(fluid);
                }
            }
        }
    }
}
