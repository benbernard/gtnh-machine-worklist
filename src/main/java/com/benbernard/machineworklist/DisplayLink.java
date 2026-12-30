package com.benbernard.machineworklist;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import com.google.gson.Gson;

/** One producer, one disposable connection. The render thread only publishes immutable values. */
final class DisplayLink implements Runnable {

    private final Path endpoint;
    private final BooleanSupplier enabled;

    private static final class Update {

        final Object live, worklist;

        Update(Object live, Object worklist) {
            this.live = live;
            this.worklist = worklist;
        }
    }

    private final AtomicReference<Update> live = new AtomicReference<>();
    private final AtomicReference<Object> action = new AtomicReference<>();

    static final class ScreenshotRequest {

        final String id;
        final int session;
        final long expires = System.nanoTime() + 8_000_000_000L;

        ScreenshotRequest(String id, int session) {
            this.id = id;
            this.session = session;
        }
    }

    private final AtomicReference<ScreenshotRequest> screenshotRequest = new AtomicReference<>();
    private final AtomicReference<String[]> screenshotResult = new AtomicReference<>();

    ScreenshotRequest takeScreenshotRequest() {
        ScreenshotRequest request = screenshotRequest.getAndSet(null);
        return request != null && connected && request.session == session && System.nanoTime() < request.expires
            ? request
            : null;
    }

    void screenshotResult(ScreenshotRequest request, String status) {
        String[] result = { request.id, status };
        String[] replaced = screenshotResult.getAndSet(result);
        clearScreenshot(replaced);
        if ((!connected || request.session != session) && screenshotResult.compareAndSet(result, null))
            clearScreenshot(result);
    }

    Path screenshotFile(String id) {
        return endpoint.resolveSibling("screenshot-" + id + ".png");
    }

    private void clearScreenshot(String[] result) {
        if (result == null) return;
        try {
            Files.deleteIfExists(screenshotFile(result[0]));
        } catch (IOException failure) {
            StackGuard.failedOnce("temporary Edge screenshot", failure);
        }
    }

    // Drawn icons on their way out. The worker sends each as soon as it is free, not one in a round.
    private final java.util.concurrent.LinkedBlockingDeque<Icon> icons = new java.util.concurrent.LinkedBlockingDeque<>();
    /** How many drawn icons may wait for the worker, about 9 KB each. More are not drawn until it has sent some. */
    static final int ICONS_WAITING = 16;

    private final ConcurrentLinkedDeque<Object> history = new ConcurrentLinkedDeque<>();

    // Unlike the live HUD, two different pages between ticks are both worth keeping.
    void history(Object event) {
        history.addLast(event);
        if (history.size() > 32) history.pollFirst();
    }

    private static final class Icon {

        final String key;
        final byte[] rgba;

        Icon(String key, byte[] rgba) {
            this.key = key;
            this.rgba = rgba;
        }
    }

    private static final class Picture {

        final String id;
        final int width, height;
        final byte[] rgba;

        Picture(String id, int width, int height, byte[] rgba) {
            this.id = id;
            this.width = width;
            this.height = height;
            this.rgba = rgba;
        }
    }

    // A few megabytes each, and only until the worker compresses them.
    private final ConcurrentLinkedDeque<Picture> pictures = new ConcurrentLinkedDeque<>();

    /**
     * Call before publishing the snapshot that names this picture. Returns the id of the picture a stalled
     * display made room with, which it never received, or null.
     */
    String picture(String id, int width, int height, byte[] rgba) {
        pictures.addLast(new Picture(id, width, height, rgba));
        Picture dropped = pictures.size() > 6 ? pictures.pollFirst() : null;
        return dropped == null ? null : dropped.id;
    }

    boolean iconReady() {
        return icons.size() < ICONS_WAITING;
    }

    void icon(String key, byte[] rgba) {
        icons.addLast(new Icon(key, rgba));
    }

    private volatile boolean connected;
    private volatile boolean closed;
    // Counts the connections made. A drop and a reconnect can both fall between two client ticks.
    private volatile int session;
    /** The display closes a connection on a longer line, so sending one would only repeat the reconnect. */
    static final int LINE_LIMIT = 4 * 1024 * 1024;
    /**
     * Milliseconds to stay away after an Error, doubling to five minutes while it repeats. The page that caused
     * it is still the one to show, and running out of memory three times a second would stall the game.
     */
    static volatile int errorRest = 30_000;

    DisplayLink(Path endpoint, BooleanSupplier enabled) {
        this.endpoint = endpoint;
        this.enabled = enabled;
    }

    void start() {
        Thread worker = new Thread(this, "Worklist display");
        worker.setDaemon(true);
        worker.start();
    }

    boolean connected() {
        return connected;
    }

    /** Changes with every new connection. The receiver behind a new one holds no icons or pictures. */
    int session() {
        return session;
    }

    void close() {
        closed = true;
    }

    void update(Object value, Object worklist) {
        live.set(new Update(value, worklist));
    }

    void freeze(Object snapshot) {
        action.set(snapshot);
    }

    @Override
    public void run() {
        int delay = 250;
        int rest = 0;
        while (!closed) {
            boolean failed = false;
            try {
                if (enabled.getAsBoolean() && Files.isRegularFile(endpoint)) {
                    String[] parts = new String(Files.readAllBytes(endpoint), StandardCharsets.UTF_8).trim()
                        .split(" ");
                    if (parts.length == 3 && "1".equals(parts[0])) {
                        try (Socket socket = new Socket()) {
                            socket.connect(
                                new InetSocketAddress(InetAddress.getByName("127.0.0.1"), Integer.parseInt(parts[1])),
                                500);
                            socket.setSoTimeout(2500);
                            socket.setTcpNoDelay(true);
                            BufferedReader response = new BufferedReader(
                                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                            OutputStream out = socket.getOutputStream();
                            exchange(out, response, "1 " + parts[2]);
                            delay = 250;
                            session++;
                            connected = true;
                            pump(out, response);
                        }
                    }
                } else delay = 2000;
            } catch (IOException | RuntimeException offline) {
                // Includes a stale discovery file after a crash, and older peers declining the hello.
            } catch (InterruptedException stop) {
                return;
            } catch (Throwable broken) {
                // An Error, such as no memory for one very large page. Without this the thread ended and the
                // display stayed dark until the game was restarted.
                StackGuard.failedOnce("display link", broken);
                failed = true;
                rest = Math.min(300_000, rest == 0 ? errorRest : rest * 2);
            } finally {
                connected = false;
                live.set(null);
                action.set(null);
                screenshotRequest.set(null);
                clearScreenshot(screenshotResult.getAndSet(null));
                history.clear();
                pictures.clear();
                icons.clear();
            }
            // A pass that ended any other way shows the Error is over.
            if (!failed) rest = 0;
            try {
                Thread.sleep(Math.max(delay, rest));
            } catch (InterruptedException stop) {
                return;
            }
            delay = Math.min(4000, delay * 2);
        }
    }

    private void pump(OutputStream out, BufferedReader response) throws IOException, InterruptedException {
        Gson gson = new Gson();
        String previous = null, sentPage = null;
        Object shown = null;
        long heartbeat = System.nanoTime();
        while (!closed && enabled.getAsBoolean()) {
            Update next = live.getAndSet(null);
            Object pin = action.getAndSet(null);
            java.util.List<Object> events = new java.util.ArrayList<>(4);
            for (Object entry; events.size() < 4 && (entry = history.pollFirst()) != null;) events.add(entry);
            // Taken after the snapshots above: each picture was queued before the snapshot that names it.
            for (Picture shot; (shot = pictures.pollFirst()) != null;) {
                String encoded = java.util.Base64.getEncoder()
                    .encodeToString(Png.encode(shot.width, shot.height, shot.rgba));
                if (encoded.length() < LINE_LIMIT - 256)
                    exchange(out, response, "picture " + gson.toJson(java.util.Arrays.asList(shot.id, encoded)));
            }
            String json = next == null ? null : gson.toJson(next.live);
            if (json != null && !json.equals(previous)) {
                // Only a hovered chain of thousands of items could be this long. The display keeps the last frame.
                if (fits("live " + json)) exchange(out, response, "live " + json);
                previous = json;
                heartbeat = System.nanoTime();
            }
            // The detached plan is shared by successive ticks. Serialize only on a new selection or reconnect.
            if (next != null && next.worklist != shown) {
                shown = next.worklist;
                String page = "worklist " + (shown == null ? "{}" : gson.toJson(shown));
                // A stock change that altered nothing on the page gives the line the display already has.
                if (!page.equals(sentPage)) {
                    // A page the display would refuse is replaced by an empty one, so the last group does not stay.
                    exchange(out, response, fits(page) ? page : "worklist {}");
                    // Only a line that was sent is kept for comparison, so never more than the line limit.
                    sentPage = fits(page) ? page : null;
                }
            }
            if (pin != null) {
                String line = "pin " + gson.toJson(pin);
                if (fits(line)) exchange(out, response, line);
            }
            for (Object entry : events) {
                boolean control = entry instanceof String value && !"older".equals(value)
                    && !"newer".equals(value)
                    && !"newest".equals(value);
                String line = (control ? "control " : "history ") + gson.toJson(entry);
                if (fits(line)) exchange(out, response, line);
            }
            String[] result = screenshotResult.getAndSet(null);
            if (result != null) {
                try {
                    exchange(out, response, "screenshot " + gson.toJson(result));
                } finally {
                    clearScreenshot(result);
                }
            }
            if (System.nanoTime() - heartbeat > 2_000_000_000L) {
                exchange(out, response, "ping");
                heartbeat = System.nanoTime();
            }
            // The pause between two rounds is spent waiting for icons, and each goes out when it is drawn.
            long round = System.nanoTime() + 100_000_000L;
            for (long left; (left = round - System.nanoTime()) > 0;) {
                Icon icon = icons.poll(left, java.util.concurrent.TimeUnit.NANOSECONDS);
                if (icon == null) break;
                exchange(
                    out,
                    response,
                    "icon " + gson.toJson(
                        java.util.Arrays.asList(
                            icon.key,
                            java.util.Base64.getEncoder()
                                .encodeToString(icon.rgba))));
            }
        }
    }

    /** Whether the line, with its line feed, is one the display accepts. Reported once when it is not. */
    static boolean fits(String message) {
        // Three bytes at most for each char in UTF-8, so a short line needs no count.
        if (message.length() < LINE_LIMIT / 3) return true;
        if (message.getBytes(StandardCharsets.UTF_8).length < LINE_LIMIT) return true;
        StackGuard.failedOnce(
            "display line over 4 MiB: " + message.substring(0, message.indexOf(' ')),
            new IOException("too long"));
        return false;
    }

    private void exchange(OutputStream out, BufferedReader response, String message) throws IOException {
        out.write((message + "\n").getBytes(StandardCharsets.UTF_8));
        out.flush();
        String reply = response.readLine();
        if ("ok".equals(reply)) return;
        if (("ping".equals(message) || message.startsWith("live ")) && reply != null
            && reply.matches("ok screenshot [a-f0-9]{32}")) {
            screenshotRequest.set(new ScreenshotRequest(reply.substring("ok screenshot ".length()), session));
            return;
        }
        throw new IOException("Display unavailable");
    }
}
