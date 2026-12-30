package com.benbernard.machineworklist;

import java.nio.ByteBuffer;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.item.ItemStack;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

/** Render a single new icon per frame in a private buffer, never read the player's screen. */
final class DisplayIcons {

    private static final int SIZE = 48;
    private static final Set<String> sent = new LinkedHashSet<>();
    private static final Map<String, ItemStack> pending = new LinkedHashMap<>();
    // Icons of a group's other recipes. They are drawn once nothing in pending is waiting.
    private static final Map<String, ItemStack> later = new LinkedHashMap<>();
    static boolean background;
    // These copies stay on the client thread so a restarted tray can rebuild the last detail.
    private static Map<String, ItemStack> selection = new LinkedHashMap<>();
    private static Map<String, ItemStack> capturing;
    // Which of those copies only a listed recipe asked for. A replay sends them after the others again.
    private static Set<String> listed = new java.util.HashSet<>();
    private static Set<String> listing;
    private static Framebuffer target;
    private static RenderItem renderer;
    private static boolean failed;

    static void reset() {
        cellSize = 0;
        legacyCell = false;
        sent.clear();
        pending.clear();
        later.clear();
    }

    static DisplaySnapshot capture(WorklistScreen screen) {
        capturing = new LinkedHashMap<>();
        listing = new java.util.HashSet<>();
        boolean kept = false;
        RecipePicture.begin();
        try {
            DisplaySnapshot page = screen.selectionSnapshot();
            selection = capturing;
            listed = listing;
            kept = true;
            return page;
        } catch (Throwable unsupportedProvider) {
            StackGuard.failed(null, unsupportedProvider);
            // An optional NEI tooltip or recipe provider must not break the game tick.
            return null;
        } finally {
            capturing = null;
            listing = null;
            RecipePicture.end(kept);
        }
    }

    /** Later additions to the page captured last, such as the slot items of its other recipes. */
    static <T> T extend(java.util.function.Supplier<T> work) {
        capturing = selection;
        listing = listed;
        try {
            return work.get();
        } finally {
            capturing = null;
            listing = null;
        }
    }

    static void restore(boolean changedWorld) {
        if (changedWorld) {
            selection.clear();
            listed.clear();
        } else selection.forEach((key, stack) -> {
            background = listed.contains(key);
            try {
                request(key, stack);
            } finally {
                background = false;
            }
        });
    }

    static final String CELL = "worklist:cell";
    private static int cellSize;
    private static boolean legacyCell;

    /**
     * The chosen cell's own icon, checked every tick while connected. A changed size replaces the picture the display
     * holds under the same name.
     */
    static void requestCell() {
        if (!legacyCell) {
            // A display from before beta.32 draws this name and always counts in the aluminium cell.
            ItemStack old = FluidCells.stack(FluidCells.DEFAULT);
            legacyCell = old == null || request("worklist:aluminium_cell", old);
        }
        int size = FluidCells.cell().litres;
        if (size == cellSize) return;
        forget(CELL);
        ItemStack stack = FluidCells.stack();
        // A full queue has not taken it: ask again on the next tick.
        if (stack == null || request(CELL, stack)) cellSize = size;
    }

    /** The display keeps fewer icons than this list has names, so a name sent long ago may be gone there. */
    static void forget(String key) {
        sent.remove(key);
        pending.remove(key);
        later.remove(key);
    }

    /** False when the icon is still wanted and was not taken: the queue is full or the stack cannot be copied. */
    static boolean request(String key, ItemStack stack) {
        if (failed) return true;
        boolean remember = capturing != null && capturing.size() < 512;
        boolean known = sent.contains(key) || pending.containsKey(key);
        Map<String, ItemStack> line = background ? later : pending;
        boolean queue = !known && line.size() < 512 && !line.containsKey(key);
        boolean taken = known || queue || line.containsKey(key);
        if (!remember && !queue) return taken;
        ItemStack copy = StackGuard.copy(stack);
        if (copy == null) return false;
        if (remember) {
            if (!background) listing.remove(key);
            else if (!capturing.containsKey(key)) listing.add(key);
            capturing.put(key, copy);
        }
        if (queue) {
            ItemStack icon = remember ? StackGuard.copy(stack) : copy;
            if (icon == null) return false;
            // Wanted now: it no longer waits with the listed recipes.
            if (!background) later.remove(key);
            line.put(key, icon);
        }
        return taken;
    }

    /**
     * The item was blended onto a transparent buffer with the game's usual functions (source alpha for colour, one for
     * alpha), so a translucent pixel comes back with its colour already multiplied by its alpha. The display expects
     * straight colour and multiplies again: oxygen, at a quarter, was drawn almost black.
     */
    static byte[] straight(byte[] rgba) {
        for (int i = 0; i + 3 < rgba.length; i += 4) {
            int alpha = rgba[i + 3] & 0xff;
            if (alpha == 0 || alpha == 255) continue;
            for (int c = i; c < i + 3; c++)
                rgba[c] = (byte) Math.min(255, ((rgba[c] & 0xff) * 255 + alpha / 2) / alpha);
        }
        return rgba;
    }

    static boolean render(DisplayLink link) {
        Map<String, ItemStack> line = pending.isEmpty() ? later : pending;
        if (line.isEmpty() || failed || !link.iconReady() || !OpenGlHelper.isFramebufferEnabled()) return false;
        String key = line.keySet()
            .iterator()
            .next();
        ItemStack stack = line.remove(key);
        Minecraft mc = Minecraft.getMinecraft();
        int previous = GL11.glGetInteger(0x8ca6);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        GL11.glOrtho(0, 16, 16, 0, -1000, 1000);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        try {
            if (target == null) {
                renderer = new RenderItem();
                target = new Framebuffer(SIZE, SIZE, true);
                target.setFramebufferColor(0, 0, 0, 0);
            }
            target.framebufferClear();
            target.bindFramebuffer(true);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            RenderHelper.enableGUIStandardItemLighting();
            try {
                renderer.renderItemAndEffectIntoGUI(mc.fontRenderer, mc.getTextureManager(), stack, 0, 0);
            } catch (Throwable failure) {
                StackGuard.failed(stack, failure);
                return false;
            }
            ByteBuffer buffer = BufferUtils.createByteBuffer(SIZE * SIZE * 4);
            GL11.glReadPixels(0, 0, SIZE, SIZE, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);
            byte[] rgba = new byte[buffer.capacity()];
            buffer.get(rgba);
            link.icon(key, straight(rgba));
        } catch (Throwable unavailable) {
            failed = true;
            reset();
        } finally {
            sent.add(key);
            if (sent.size() > 1024) sent.remove(
                sent.iterator()
                    .next());
            OpenGlHelper.func_153171_g(OpenGlHelper.field_153198_e, previous);
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glPopMatrix();
            GL11.glMatrixMode(GL11.GL_PROJECTION);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
        return true;
    }
}
