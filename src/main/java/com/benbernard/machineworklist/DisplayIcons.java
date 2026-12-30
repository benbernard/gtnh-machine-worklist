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
    // These copies stay on the client thread so a restarted tray can rebuild the last detail.
    private static Map<String, ItemStack> selection = new LinkedHashMap<>();
    private static Map<String, ItemStack> capturing;
    private static Framebuffer target;
    private static RenderItem renderer;
    private static boolean failed;

    static void reset() {
        cellSize = 0;
        sent.clear();
        pending.clear();
    }

    static DisplaySnapshot capture(WorklistScreen screen) {
        capturing = new LinkedHashMap<>();
        boolean kept = false;
        RecipePicture.begin();
        try {
            DisplaySnapshot page = screen.selectionSnapshot();
            selection = capturing;
            kept = true;
            return page;
        } catch (Throwable unsupportedProvider) {
            StackGuard.failed(null, unsupportedProvider);
            // An optional NEI tooltip or recipe provider must not break the game tick.
            return null;
        } finally {
            capturing = null;
            RecipePicture.end(kept);
        }
    }

    /** Later additions to the page captured last, such as the slot items of its other recipes. */
    static <T> T extend(java.util.function.Supplier<T> work) {
        capturing = selection;
        try {
            return work.get();
        } finally {
            capturing = null;
        }
    }

    static void restore(boolean changedWorld) {
        if (changedWorld) selection.clear();
        else selection.forEach(DisplayIcons::request);
    }

    static final String CELL = "worklist:cell";
    private static int cellSize;

    /**
     * The chosen cell's own icon, checked every tick while connected. A changed size replaces the picture the display
     * holds under the same name.
     */
    static void requestCell() {
        int size = FluidCells.cell().litres;
        if (size == cellSize) return;
        forget(CELL);
        cellSize = size;
        ItemStack stack = FluidCells.stack();
        if (stack != null) request(CELL, stack);
    }

    /** The display keeps fewer icons than this list has names, so a name sent long ago may be gone there. */
    static void forget(String key) {
        sent.remove(key);
        pending.remove(key);
    }

    static void request(String key, ItemStack stack) {
        if (failed) return;
        boolean remember = capturing != null && capturing.size() < 512;
        boolean queue = !sent.contains(key) && pending.size() < 512 && !pending.containsKey(key);
        if (!remember && !queue) return;
        ItemStack copy = StackGuard.copy(stack);
        if (copy == null) return;
        if (remember) capturing.put(key, copy);
        if (queue) {
            ItemStack icon = remember ? StackGuard.copy(stack) : copy;
            if (icon != null) pending.put(key, icon);
        }
    }

    static boolean render(DisplayLink link) {
        if (pending.isEmpty() || failed || !link.iconReady() || !OpenGlHelper.isFramebufferEnabled()) return false;
        String key = pending.keySet()
            .iterator()
            .next();
        ItemStack stack = pending.remove(key);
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
            link.icon(key, rgba);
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
