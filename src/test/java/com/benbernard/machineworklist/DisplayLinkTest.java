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
