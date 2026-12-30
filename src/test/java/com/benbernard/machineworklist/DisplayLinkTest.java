package com.benbernard.machineworklist;

import static org.junit.Assert.*;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.lwjgl.input.Keyboard;

public class DisplayLinkTest {

    @Rule
    public TemporaryFolder directory = new TemporaryFolder();

    @Test
    public void keepsMinecraftFormattingAndRemovesNonTextRenderInstructions() {
        assertEquals(
            Arrays.asList("§aPress  1", "§lReady", "♥"),
            DisplaySnapshot.clean(
                Arrays
                    .asList("§aPress¤¤a1§h", "¤¦a{progress,20,100}§lReady", "§xhandler:33", "¤¥a", "¤¦a{icon,stack}")));
    }

    @Test
    public void onlySettledRecipesCountAndGapsDoNotReopenTheFirstRow() {
        RecipeVisit visits = new RecipeVisit();
        Object screen = new Object(), handler = new Object();
        assertFalse(visits.observe(screen, handler, 0, 0, false, 0));
        assertTrue(visits.observe(screen, handler, 0, 0, false, 350000000L));
        assertFalse(visits.observe(screen, handler, 0, 1, true, 400000000L));
        assertFalse(visits.observe(screen, handler, 0, 2, true, 500000000L));
        assertTrue(visits.observe(screen, handler, 0, 2, true, 850000000L));
        assertFalse(visits.observe(screen, handler, 0, 0, false, 900000000L));
        assertFalse(visits.observe(screen, handler, 0, 0, false, 1500000000L));
        assertFalse(visits.observe(screen, handler, 0, 0, true, 1600000000L));
        assertTrue(visits.observe(screen, handler, 0, 0, true, 2000000000L));
        assertFalse(visits.observe(screen, handler, 3, 3, false, 2100000000L));
        assertTrue(visits.observe(screen, handler, 3, 3, false, 2600000000L));
    }

    @Test(timeout = 15000)
    public void stalledReaderGetsNewestStateAndPinAndReplacementAppRediscovers() throws Exception {
        Path endpoint = directory.getRoot()
            .toPath()
            .resolve("display");
        DisplayLink link = new DisplayLink(endpoint, () -> true);
        try (ServerSocket listener = listen()) {
            announce(endpoint, listener, "first");
            link.start();
            try (Socket client = listener.accept()) {
                client.setSoTimeout(4000);
                BufferedReader in = reader(client);
                PrintWriter out = new PrintWriter(client.getOutputStream(), true);
                assertEquals("1 first", in.readLine());
                out.println("ok");
                while (!link.connected()) Thread.sleep(5);
                link.update(Collections.singletonMap("x", 0), null);
                assertEquals("live {\"x\":0}", in.readLine());
                for (int i = 1; i <= 50000; i++) {
                    link.update(Collections.singletonMap("x", i), "plan" + i);
                    link.freeze("pin" + i);
                }
                out.println("ok");
                assertEquals("live {\"x\":50000}", in.readLine());
                out.println("ok");
                assertEquals("worklist \"plan50000\"", in.readLine());
                out.println("ok");
                assertEquals("pin \"pin50000\"", in.readLine());
                for (int i = 0; i < 36; i++) link.history(Collections.singletonMap("index", i));
                out.println("ok");
                for (int i = 4; i < 36; i++) {
                    assertEquals("history {\"index\":" + i + "}", in.readLine());
                    out.println("ok");
                }
                link.history("older");
                assertEquals("history \"older\"", in.readLine());
                out.println("ok");
                assertNull(DisplayKeys.command(Keyboard.KEY_W, false));
                link.history(DisplayKeys.command(Keyboard.KEY_NEXT, false));
                link.history(DisplayKeys.command(Keyboard.KEY_NUMPAD6, false));
                link.history(DisplayKeys.command(Keyboard.KEY_EQUALS, true));
                link.history(DisplayKeys.command(Keyboard.KEY_1, false));
                link.history(DisplayKeys.command(Keyboard.KEY_RETURN, false));
                link.history(DisplayKeys.command(Keyboard.KEY_PRIOR, false));
                for (String key : Arrays.asList("calculator", "6", "+", "1", "=", "worklist")) {
                    assertEquals("control " + new com.google.gson.Gson().toJson(key), in.readLine());
                    out.println("ok");
                }
                link.update(Collections.singletonMap("x", 50000), null);
                link.freeze("clear");
                assertEquals("worklist {}", in.readLine());
                out.println("ok");
                assertEquals("pin \"clear\"", in.readLine());
            }
            try (ServerSocket restarted = listen()) {
                announce(endpoint, restarted, "next");
                try (Socket client = restarted.accept()) {
                    client.setSoTimeout(4000);
                    assertEquals("1 next", reader(client).readLine());
                }
            }
        } finally {
            link.close();
        }
    }

    @Test
    public void encodesBottomUpPixelsAsAnOpaquePngWithClearCorners() throws Exception {
        // Two columns, two rows. OpenGL's first row is the bottom one.
        byte[] rgba = { 10, 20, 30, (byte) 128, 0, 0, 0, 0, (byte) 200, 100, 50, (byte) 255, 1, 2, 3, 1 };
        java.awt.image.BufferedImage image = javax.imageio.ImageIO
            .read(new java.io.ByteArrayInputStream(Png.encode(2, 2, rgba)));
        assertEquals(2, image.getWidth());
        assertEquals(2, image.getHeight());
        assertEquals(0xffc86432, image.getRGB(0, 0));
        assertEquals(0xff010203, image.getRGB(1, 0));
        assertEquals(0xff0a141e, image.getRGB(0, 1));
        assertEquals(0, image.getRGB(1, 1) >>> 24);
        try {
            Png.encode(2, 2, new byte[15]);
            fail("A short buffer must not be sent as a picture");
        } catch (IllegalArgumentException expected) {
            // Rejected before any stream is written.
        }
    }

    @Test
    public void aPictureIsSentAgainOnceTheDisplayMayHaveDroppedIt() {
        RecipePicture.Delivered sent = new RecipePicture.Delivered();
        sent.add("first", null);
        for (int n = 1; n < RecipePicture.Delivered.LATEST; n++) sent.add("p" + n, null);
        assertTrue(sent.recent("first"));
        // One more and a display from before beta.32 may have dropped it: a page sends its own picture again.
        sent.add("more", null);
        assertFalse(sent.recent("first"));
        assertTrue(sent.has("first"));
        // Sent again, it is the newest. A picture the link dropped was never delivered.
        sent.add("first", "more");
        assertTrue(sent.recent("first"));
        assertFalse(sent.has("more"));
        assertFalse(sent.recent("more"));
        // A current display keeps more than the newest 256, so a listed recipe may name any of those.
        for (int n = 1; n < RecipePicture.Delivered.KNOWN; n++) sent.add("q" + n, null);
        assertTrue(sent.has("first"));
        sent.add("last", null);
        assertFalse(sent.has("first"));
        assertTrue(sent.has("q1"));
        sent.clear();
        assertFalse(sent.has("last"));
        assertFalse(sent.recent("last"));
    }

    @Test
    public void frameGrowsToHoldTextDrawnPastTheHandlersPage() {
        int room = 20, width = 10, height = 3;
        byte[] rgba = new byte[room * height * 4];
        // Inside the page, drawing never widens it.
        rgba[(room + 9) * 4 + 3] = (byte) 255;
        assertEquals(0, RecipePicture.spill(rgba, room, width, height));
        // The last drawn column is 14: one clear column, then the border.
        rgba[(2 * room + 12) * 4 + 3] = (byte) 255;
        rgba[14 * 4 + 3] = 1;
        assertEquals(16 + RecipePicture.PAD - width, RecipePicture.spill(rgba, room, width, height));
    }

    @Test(timeout = 15000)
    public void pictureReachesTheDisplayBeforeTheSnapshotsThatNameIt() throws Exception {
        Path endpoint = directory.getRoot()
            .toPath()
            .resolve("display");
        DisplayLink link = new DisplayLink(endpoint, () -> true);
        try (ServerSocket listener = listen()) {
            announce(endpoint, listener, "first");
            link.start();
            try (Socket client = listener.accept()) {
                client.setSoTimeout(4000);
                BufferedReader in = reader(client);
                PrintWriter out = new PrintWriter(client.getOutputStream(), true);
                assertEquals("1 first", in.readLine());
                // Everything below is queued before the worker's first pass.
                link.picture("p1", 1, 1, new byte[] { 1, 2, 3, 4 });
                link.update(Collections.singletonMap("x", 1), "plan");
                link.freeze("pin");
                link.history("older");
                // The flip has its own rebindable key. It is not one of the Left Alt chords.
                assertNull(DisplayKeys.command(Keyboard.KEY_INSERT, false));
                link.history("view");
                out.println("ok");
                String picture = in.readLine();
                assertTrue(picture, picture.startsWith("picture [\"p1\",\"iVBOR"));
                String[] sentPicture = new com.google.gson.Gson().fromJson(picture.substring(8), String[].class);
                java.awt.image.BufferedImage still = javax.imageio.ImageIO.read(
                    new java.io.ByteArrayInputStream(
                        java.util.Base64.getDecoder()
                            .decode(sentPicture[1])));
                assertEquals(1, still.getWidth());
                assertEquals(0xff010203, still.getRGB(0, 0));
                out.println("ok");
                assertEquals("live {\"x\":1}", in.readLine());
                out.println("ok");
                assertEquals("worklist \"plan\"", in.readLine());
                out.println("ok");
                assertEquals("pin \"pin\"", in.readLine());
                out.println("ok");
                assertEquals("history \"older\"", in.readLine());
                out.println("ok");
                assertEquals("control \"view\"", in.readLine());
                out.println("ok");
                // Only the newest six stills wait for a stalled display.
                for (int i = 0; i < 9; i++) link.picture("q" + i, 1, 1, new byte[4]);
                for (int i = 3; i < 9; i++) {
                    assertTrue(
                        in.readLine()
                            .startsWith("picture [\"q" + i + "\""));
                    out.println("ok");
                }
            }
        } finally {
            link.close();
        }
    }

    @Test(timeout = 20000)
    public void everyConnectionIsCountedAndAnErrorOrAnOversizePageDoesNotEndTheLink() throws Exception {
        Path endpoint = directory.getRoot()
            .toPath()
            .resolve("display");
        // The first look at the option fails as a provider out of stack or memory would.
        java.util.concurrent.atomic.AtomicInteger asked = new java.util.concurrent.atomic.AtomicInteger();
        DisplayLink link = new DisplayLink(endpoint, () -> {
            if (asked.getAndIncrement() == 0) throw new StackOverflowError();
            return true;
        });
        assertEquals(0, link.session());
        // The wait after an Error has its own test.
        int usual = DisplayLink.errorRest;
        DisplayLink.errorRest = 100;
        try (ServerSocket listener = listen()) {
            announce(endpoint, listener, "first");
            link.start();
            try (Socket client = listener.accept()) {
                client.setSoTimeout(4000);
                BufferedReader in = reader(client);
                PrintWriter out = new PrintWriter(client.getOutputStream(), true);
                assertEquals("1 first", in.readLine());
                out.println("ok");
                while (!link.connected()) Thread.sleep(5);
                assertEquals(1, link.session());
                // One page longer than the display accepts. Sending it would close the connection every time.
                char[] filler = new char[DisplayLink.LINE_LIMIT];
                Arrays.fill(filler, 'x');
                link.update(Collections.singletonMap("x", 1), new String(filler));
                link.freeze(new String(filler));
                link.history(new String(filler));
                link.history("older");
                assertEquals("live {\"x\":1}", in.readLine());
                out.println("ok");
                assertEquals("worklist {}", in.readLine());
                out.println("ok");
                assertEquals("history \"older\"", in.readLine());
                out.println("ok");
            }
            // The display restarts. A client tick that stalled through it still sees another connection.
            try (Socket client = listener.accept()) {
                client.setSoTimeout(4000);
                BufferedReader in = reader(client);
                assertEquals("1 first", in.readLine());
                new PrintWriter(client.getOutputStream(), true).println("ok");
                while (link.session() < 2) Thread.sleep(5);
                assertEquals(2, link.session());
            }
        } finally {
            DisplayLink.errorRest = usual;
            link.close();
        }
        assertTrue(DisplayLink.fits("worklist {}"));
        // Multi-byte text counts in bytes, as the display counts it.
        char[] wide = new char[DisplayLink.LINE_LIMIT / 3];
        Arrays.fill(wide, '\u00a7');
        assertTrue(DisplayLink.fits(new String(wide)));
        Arrays.fill(wide, '\u2665');
        assertFalse(DisplayLink.fits("pin " + new String(wide)));
    }

    /** A page that cannot be written: the Error comes from inside the serializer, as running out of memory does. */
    static final class Unwritable extends java.util.AbstractList<Object> {

        @Override
        public java.util.Iterator<Object> iterator() {
            throw new OutOfMemoryError("test");
        }

        @Override
        public Object get(int index) {
            throw new OutOfMemoryError("test");
        }

        @Override
        public int size() {
            return 1;
        }
    }

    /** Accepts the link, answers its greeting and its live frame, and returns when the link has gone again. */
    private static long untilTheErrorEndsIt(ServerSocket listener, DisplayLink link, int round) throws Exception {
        try (Socket client = listener.accept()) {
            client.setSoTimeout(8000);
            BufferedReader in = reader(client);
            PrintWriter out = new PrintWriter(client.getOutputStream(), true);
            assertEquals("1 first", in.readLine());
            out.println("ok");
            while (!link.connected()) Thread.sleep(5);
            // The game hands the same page over again on every tick after a reconnect.
            link.update(Collections.singletonMap("x", round), new Unwritable());
            assertEquals("live {\"x\":" + round + "}", in.readLine());
            out.println("ok");
            assertNull(in.readLine());
            return System.nanoTime();
        }
    }

    @Test(timeout = 30000)
    public void anErrorFromAPageKeepsTheLinkAwayLongerEachTimeItReturns() throws Exception {
        Path endpoint = directory.getRoot()
            .toPath()
            .resolve("display");
        int usual = DisplayLink.errorRest;
        DisplayLink.errorRest = 1000;
        DisplayLink link = new DisplayLink(endpoint, () -> true);
        try (ServerSocket listener = listen()) {
            announce(endpoint, listener, "first");
            link.start();
            long gone = untilTheErrorEndsIt(listener, link, 0);
            long second = untilTheErrorEndsIt(listener, link, 1);
            // The second connection was accepted inside that call, one rest after the first Error.
            long third;
            try (Socket client = listener.accept()) {
                third = System.nanoTime();
                // This one ends as an ordinary drop, which ends the long wait.
                client.setSoTimeout(8000);
                assertEquals("1 first", reader(client).readLine());
            }
            long dropped = System.nanoTime();
            try (Socket client = listener.accept()) {
                long fourth = System.nanoTime();
                assertTrue("two Errors in " + (second - gone) / 1_000_000, second - gone >= 900_000_000L);
                assertTrue("second rest " + (third - second) / 1_000_000, third - second >= 1_900_000_000L);
                assertTrue("after a drop " + (fourth - dropped) / 1_000_000, fourth - dropped < 1_800_000_000L);
            }
        } finally {
            DisplayLink.errorRest = usual;
            link.close();
        }
    }

    @Test(timeout = 15000)
    public void iconsGoOutAsTheyAreDrawnAndAnUnchangedPageIsNotSentAgain() throws Exception {
        Path endpoint = directory.getRoot()
            .toPath()
            .resolve("display");
        DisplayLink link = new DisplayLink(endpoint, () -> true);
        try (ServerSocket listener = listen()) {
            announce(endpoint, listener, "first");
            link.start();
            try (Socket client = listener.accept()) {
                client.setSoTimeout(4000);
                BufferedReader in = reader(client);
                PrintWriter out = new PrintWriter(client.getOutputStream(), true);
                assertEquals("1 first", in.readLine());
                out.println("ok");
                while (!link.connected()) Thread.sleep(5);
                // A dozen icons drawn within a few frames. One a round took 1.2 seconds, and a second icon
                // drawn in the same round replaced the first.
                for (int i = 0; i < 12; i++) {
                    assertTrue(link.iconReady());
                    link.icon("icon" + i, new byte[] { (byte) i });
                }
                long began = System.nanoTime();
                for (int i = 0; i < 12; i++) {
                    String line = in.readLine();
                    assertTrue(line, line.startsWith("icon [\"icon" + i + "\","));
                    out.println("ok");
                }
                long millis = (System.nanoTime() - began) / 1_000_000;
                assertTrue("12 icons took " + millis + " ms", millis < 600);
                // No more are drawn than the worker can hold while the display is not reading.
                for (int i = 0; i < DisplayLink.ICONS_WAITING + 1; i++) {
                    // The worker takes the first one and then waits for the display's answer.
                    while (!link.iconReady()) Thread.sleep(5);
                    link.icon("held" + i, new byte[1]);
                }
                assertFalse(link.iconReady());
                for (int i = 0; i < DisplayLink.ICONS_WAITING + 1; i++) {
                    assertTrue(
                        in.readLine()
                            .startsWith("icon [\"held" + i + "\""));
                    out.println("ok");
                }
                // A page goes out once. A recalculation that gives the same page is not sent again.
                link.update(Collections.singletonMap("x", 1), Collections.singletonMap("runs", 4));
                assertEquals("live {\"x\":1}", in.readLine());
                out.println("ok");
                assertEquals("worklist {\"runs\":4}", in.readLine());
                out.println("ok");
                link.update(
                    Collections.singletonMap("x", 2),
                    new java.util.HashMap<>(Collections.singletonMap("runs", 4)));
                assertEquals("live {\"x\":2}", in.readLine());
                out.println("ok");
                link.update(Collections.singletonMap("x", 3), Collections.singletonMap("runs", 3));
                assertEquals("live {\"x\":3}", in.readLine());
                out.println("ok");
                assertEquals("worklist {\"runs\":3}", in.readLine());
                out.println("ok");
                // The same page as two pages ago is a change again.
                link.update(Collections.singletonMap("x", 4), Collections.singletonMap("runs", 4));
                assertEquals("live {\"x\":4}", in.readLine());
                out.println("ok");
                assertEquals("worklist {\"runs\":4}", in.readLine());
                out.println("ok");
            }
        } finally {
            link.close();
        }
    }

    @Test
    public void aSlowPictureOrIconIsFollowedByALongerPause() {
        // Pictures: every other tick as before while they are quick, then a tick for each 5 ms, up to a second.
        assertEquals(1, DisplaySnapshot.Illustrator.idle(0));
        assertEquals(1, DisplaySnapshot.Illustrator.idle(9_900_000));
        assertEquals(2, DisplaySnapshot.Illustrator.idle(10_000_000));
        assertEquals(8, DisplaySnapshot.Illustrator.idle(43_000_000));
        assertEquals(20, DisplaySnapshot.Illustrator.idle(616_000_000));
        // Icons: within the frame's budget the next frame draws again. A slow one waits eight times what it took
        // over the budget, and never longer than the tenth of a second that used to separate any two icons.
        assertEquals(0, DisplayIcons.rest(300_000));
        assertEquals(0, DisplayIcons.rest(DisplayIcons.FRAME_BUDGET));
        assertEquals(8_000_000, DisplayIcons.rest(2_000_000));
        assertEquals(40_000_000, DisplayIcons.rest(6_000_000));
        assertEquals(100_000_000, DisplayIcons.rest(30_000_000));
    }

    @Test
    public void translucentIconPixelsAreSentWithStraightColour() {
        // Oxygen: teal at a quarter, blended onto a transparent buffer. Beside it an opaque and an empty pixel.
        byte[] read = { 1, 24, 33, 64, (byte) 200, 100, 50, (byte) 255, 9, 9, 9, 0, (byte) 250, (byte) 250, 0,
            (byte) 128 };
        byte[] sent = DisplayIcons.straight(read.clone());
        assertArrayEquals(new int[] { 4, 96, 131, 64 }, unsigned(sent, 0));
        assertArrayEquals(new int[] { 200, 100, 50, 255 }, unsigned(sent, 4));
        assertArrayEquals(new int[] { 9, 9, 9, 0 }, unsigned(sent, 8));
        // A colour brighter than its alpha allows, from an additive pass, stops at white.
        assertArrayEquals(new int[] { 255, 255, 0, 128 }, unsigned(sent, 12));
    }

    private static int[] unsigned(byte[] pixels, int at) {
        return new int[] { pixels[at] & 0xff, pixels[at + 1] & 0xff, pixels[at + 2] & 0xff, pixels[at + 3] & 0xff };
    }

    private static ServerSocket listen() throws Exception {
        ServerSocket socket = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));
        socket.setSoTimeout(6000);
        return socket;
    }

    private static void announce(Path file, ServerSocket socket, String token) throws Exception {
        Files.write(file, ("1 " + socket.getLocalPort() + " " + token).getBytes(StandardCharsets.UTF_8));
    }

    private static BufferedReader reader(Socket client) throws Exception {
        return new BufferedReader(new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8));
    }
}
