package com.benbernard.machineworklist;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Coalesce file replacements and keep NBT encoding and disk I/O off the client thread. */
final class SnapshotWriter implements AutoCloseable {

    private final ExecutorService executor = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "Machine Worklist snapshot writer");
        thread.setDaemon(true);
        return thread;
    });
    private final Map<Path, InventorySnapshots> pending = new LinkedHashMap<>();
    private final Map<Path, InventorySnapshots> failed = new LinkedHashMap<>();
    private Path writingPath;
    private InventorySnapshots writing;
    private boolean running;

    @Override
    public void close() {
        executor.shutdown();
        boolean interrupted = false;
        while (!executor.isTerminated()) {
            try {
                executor.awaitTermination(Long.MAX_VALUE, TimeUnit.NANOSECONDS);
            } catch (InterruptedException interruption) {
                interrupted = true;
            }
        }
        if (interrupted) Thread.currentThread()
            .interrupt();
    }

    synchronized void retry(Path path) {
        InventorySnapshots state = failed.get(path);
        if (state != null && !pending.containsKey(path) && !path.equals(writingPath)) save(path, state);
    }

    synchronized void save(Path path, InventorySnapshots state) {
        pending.put(path, state.copy());
        if (!running) {
            running = true;
            executor.execute(this::drain);
        }
    }

    synchronized InventorySnapshots latest(Path path) {
        InventorySnapshots current = pending.get(path);
        if (current == null) current = path.equals(writingPath) ? writing : failed.get(path);
        return current == null ? null : current.copy();
    }

    synchronized boolean failed(Path path) {
        return failed.containsKey(path);
    }

    private void drain() {
        while (true) {
            Path path;
            InventorySnapshots state;
            synchronized (this) {
                if (pending.isEmpty()) {
                    running = false;
                    return;
                }
                path = pending.keySet()
                    .iterator()
                    .next();
                state = pending.remove(path);
                writingPath = path;
                writing = state;
            }
            boolean success = false;
            try {
                state.save(path);
                success = true;
            } catch (IOException | RuntimeException failure) {
                org.apache.logging.log4j.LogManager.getLogger("MachineWorklistInventory")
                    .warn("Could not write inventory snapshots.", failure);
                // Retain the most recent state for retry or a quick reconnect to the same world.
                org.apache.logging.log4j.LogManager.getLogger("MachineWorklistInventory")
                    .error("Could not persist inventory snapshots; the previous file was preserved.", failure);
            }
            synchronized (this) {
                if (success) failed.remove(path);
                else failed.put(path, state);
                writingPath = null;
                writing = null;
            }
        }
    }
}
