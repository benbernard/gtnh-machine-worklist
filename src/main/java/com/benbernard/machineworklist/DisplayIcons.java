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
    private static Framebuffer target;
    private static RenderItem renderer;
    private static boolean failed;

    static void reset() {
        sent.clear();
        pending.clear();
    }

    static void request(String key, ItemStack stack) {
        if (!failed && !sent.contains(key) && pending.size() < 512 && !pending.containsKey(key))
            pending.put(key, stack.copy());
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
            renderer.renderItemAndEffectIntoGUI(mc.fontRenderer, mc.getTextureManager(), stack, 0, 0);
            ByteBuffer buffer = BufferUtils.createByteBuffer(SIZE * SIZE * 4);
            GL11.glReadPixels(0, 0, SIZE, SIZE, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);
            byte[] rgba = new byte[buffer.capacity()];
            buffer.get(rgba);
            link.icon(key, rgba);
            sent.add(key);
            if (sent.size() > 1024) sent.remove(
                sent.iterator()
                    .next());
        } catch (RuntimeException unavailable) {
            failed = true;
            reset();
        } finally {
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
