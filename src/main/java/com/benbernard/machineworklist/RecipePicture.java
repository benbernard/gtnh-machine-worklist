package com.benbernard.machineworklist;

import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.item.ItemStack;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import codechicken.lib.gui.GuiDraw;
import codechicken.nei.PositionedStack;
import codechicken.nei.drawable.DrawableBuilder;
import codechicken.nei.drawable.DrawableResource;
import codechicken.nei.guihook.GuiContainerManager;
import codechicken.nei.recipe.GuiRecipeButton;
import codechicken.nei.recipe.IRecipeHandler;
import codechicken.nei.recipe.NEIRecipeWidget;
import codechicken.nei.recipe.RecipeHandlerRef;

/**
 * The recipe as NEI draws it in a bookmark tooltip: its own widget inside its own frame. The Worklist draws it live.
 * The display gets one still per recipe from a private buffer, never the player's screen.
 */
final class RecipePicture {

    static final int PAD = 5, HEAD = 12, SCALE = 3;
    // How far past its own page a handler's text may run before the picture stops growing, in GUI pixels.
    private static final int SPILL = 96;
    private static final boolean PROFILE = Boolean.getBoolean("machineworklist.profileDisplay");

    interface Painter {

        /** Straight RGBA, bottom row first, or null after a reported failure. */
        byte[] pixels(RecipePicture picture) throws Throwable;
    }

    interface Output {

        /** Returns the id of an older picture this one pushed out of a full queue, or null. */
        String picture(String id, int width, int height, byte[] rgba);
    }

    static Painter painter = picture -> offscreen(picture, picture.width);
    static Output output;

    private static final class Key {

        final IRecipeHandler handler;
        final int index;

        Key(IRecipeHandler handler, int index) {
            this.handler = handler;
            this.index = index;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Key key && key.handler == handler && key.index == index;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(handler) * 31 + index;
        }
    }

    // Room for every recipe of a large group besides the pages being browsed: a group's pictures are all in use.
    private static final Map<Key, RecipePicture> cache = new LinkedHashMap<Key, RecipePicture>(32, 0.75f, true) {

        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, RecipePicture> eldest) {
            return size() > 128;
        }
    };
    // One odd recipe page must not disable every other machine sharing GregTech's handler class.
    private static final Set<String> broken = new HashSet<>();
    private static final Delivered sent = new Delivered();
    private static final String session = Long.toHexString(System.nanoTime());
    private static List<RecipePicture> selection = Collections.emptyList(), capturing;
    private static DrawableResource frame;
    private static Framebuffer target;
    private static boolean painting;
    private static long serial;

    /** No recipe buttons: they need NEI's own screen and add nothing to a picture. */
    private static final class Still extends NEIRecipeWidget {

        Still(RecipeHandlerRef ref) {
            super(ref);
            showAsWidget(true);
            update();
        }

        @Override
        public List<GuiRecipeButton> getRecipeButtons() {
            return Collections.emptyList();
        }
    }

    final RecipeHandlerRef ref;
    final String id, name, kind;
    final int height, left, top;
    private int width, scale;
    private final NEIRecipeWidget widget;

    private RecipePicture(RecipeHandlerRef ref, String kind, String name) {
        this.ref = ref;
        this.kind = kind;
        this.name = name;
        widget = new Still(ref);
        left = PAD;
        top = PAD + HEAD
            + widget.getHandlerInfo()
                .getYShift();
        width = Math.max(1, widget.w) + PAD * 2;
        height = Math.max(1, widget.h) + PAD * 2 + HEAD;
        scale = 1;
        width += spill();
        int fit = SCALE;
        while (fit > 1 && Math.max(width, height) * fit > 2048) fit--;
        scale = fit;
        id = session + "-" + Long.toHexString(++serial);
    }

    int width() {
        return width;
    }

    int scale() {
        return scale;
    }

    /**
     * GregTech writes footer lines wider than its own page, and NEI's screen lets them run on. One small private
     * drawing finds how far, so the frame can hold them here instead of cutting them off.
     */
    private int spill() {
        long before = PROFILE ? System.nanoTime() : 0;
        try {
            byte[] rgba = offscreen(this, width + SPILL);
            return rgba == null ? 0 : spill(rgba, width + SPILL, width, height);
        } catch (Throwable unavailable) {
            // No private buffer here. The picture keeps the handler's own width.
            return 0;
        } finally {
            if (PROFILE) System.out.println("[Worklist picture] measure ns=" + (System.nanoTime() - before));
        }
    }

    /** Extra width that puts the frame's border one clear pixel past the last drawn column beyond {@code width}. */
    static int spill(byte[] rgba, int room, int width, int height) {
        for (int x = room - 1; x >= width; x--)
            for (int y = 0; y < height; y++) if (rgba[(y * room + x) * 4 + 3] != 0) return x + 2 + PAD - width;
        return 0;
    }

    static boolean painting() {
        return painting;
    }

    static RecipePicture of(RecipeHandlerRef ref) {
        if (ref == null || ref.handler == null) return null;
        String name = StackGuard.read(null, () -> String.valueOf(ref.handler.getRecipeName()), "")
            .trim();
        String kind = ref.handler.getClass()
            .getName() + " (" + name + ")";
        if (broken.contains(kind)) return null;
        Key key = new Key(ref.handler, ref.recipeIndex);
        RecipePicture picture = cache.get(key);
        if (picture == null) {
            try {
                picture = new RecipePicture(ref, kind, name);
            } catch (Throwable failure) {
                failed(kind, failure);
                return null;
            }
            if (!picture.usable()) return null;
            cache.put(key, picture);
        }
        return picture;
    }

    private static void failed(String kind, Throwable failure) {
        cache.values()
            .removeIf(picture -> picture.kind.equals(kind));
        if (!broken.add(kind)) return;
        try {
            // Never format a mod's exception: its message or stack can fail again.
            StackTraceElement[] trace = failure.getStackTrace();
            org.apache.logging.log4j.LogManager.getLogger("MachineWorklist")
                .warn(
                    "Could not draw the recipe picture for {}. Using the text view instead ({}{})",
                    kind,
                    failure.getClass()
                        .getName(),
                    trace.length == 0 ? "" : " at " + trace[0]);
        } catch (Throwable ignored) {
            // Best effort.
        }
    }

    boolean usable() {
        return !broken.contains(kind);
    }

    /** Animations and ingredient cycling, once per client tick while the Worklist shows this recipe. */
    void tick() {
        if (!usable()) return;
        try {
            ref.handler.onUpdate();
            widget.update();
        } catch (Throwable failure) {
            failed(kind, failure);
        }
    }

    /** Draws at this GUI position in the current context. False means the caller must use its text rows. */
    boolean draw(int x, int y, int mouseX, int mouseY) {
        return usable() && guarded(() -> paint(x, y, mouseX, mouseY));
    }

    PositionedStack slotAt(int x, int y) {
        if (!usable()) return null;
        widget.x = PAD;
        widget.y = PAD + HEAD;
        return StackGuard.read(null, () -> widget.getPositionedStackMouseOver(x, y), null);
    }

    /** NEI's item tooltip with the handler's own additions, such as an output chance. */
    List<String> tooltip(ItemStack stack) {
        List<String> lines = StackGuard
            .read(stack, () -> GuiContainerManager.itemDisplayNameMultiline(stack, null, true), null);
        if (lines == null) lines = new ArrayList<>();
        if (lines.isEmpty()) lines.add(StackGuard.name(stack));
        List<String> base = lines;
        List<String> next = StackGuard
            .read(stack, () -> ref.handler.handleItemTooltip(null, stack, base, ref.recipeIndex), null);
        return next == null ? base : next;
    }

    private void paint(int x, int y, int mouseX, int mouseY) {
        if (frame == null) frame = new DrawableBuilder("nei:textures/gui/recipebg.png", 0, 0, 176, 166).build();
        GuiContainerManager.enable2DRender();
        GL11.glColor4f(1, 1, 1, 1);
        frame.draw(x, y, width, height, PAD, PAD, PAD, PAD);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GuiDraw.drawRect(x + PAD, y + PAD, width - PAD * 2, HEAD, 0x30000000);
        String title = Minecraft.getMinecraft().fontRenderer.trimStringToWidth(name, width - PAD * 2 - 4);
        GuiDraw.drawStringC(title, x + width / 2, y + PAD + 2, 0xffffff);
        widget.x = x + PAD;
        widget.y = y + PAD + HEAD;
        widget.draw(mouseX, mouseY);
    }

    private boolean guarded(Runnable body) {
        int matrices = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH);
        int attributes = GL11.glGetInteger(GL11.GL_ATTRIB_STACK_DEPTH);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        boolean before = painting, drawn = false;
        painting = true;
        try {
            body.run();
            drawn = true;
        } catch (Throwable failure) {
            failed(kind, failure);
        } finally {
            painting = before;
            if (!drawn) {
                try {
                    // A handler that threw between vertices would break every later draw in the game.
                    Tessellator.instance.draw();
                } catch (Throwable idle) {
                    // Nothing was open.
                }
            }
            // Likewise for anything it pushed and never popped. Ours come off last.
            for (int i = 0; i < 64 && GL11.glGetInteger(GL11.GL_ATTRIB_STACK_DEPTH) > attributes + 1; i++)
                GL11.glPopAttrib();
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            for (int i = 0; i < 64 && GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH) > matrices + 1; i++)
                GL11.glPopMatrix();
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
        return drawn;
    }

    /** The picture on a transparent canvas this many GUI pixels wide, at the picture's scale. */
    private static byte[] offscreen(RecipePicture picture, int canvas) {
        // Not the handler's fault: the display gets text, and the in-game picture needs no buffer.
        if (!OpenGlHelper.isFramebufferEnabled()) return null;
        int w = canvas * picture.scale, h = picture.height * picture.scale;
        int previous = GL11.glGetInteger(0x8ca6);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        // The same space as Minecraft's own GUI pass, so item depth and tooltips' layers behave as in NEI.
        GL11.glOrtho(0, canvas, picture.height, 0, 1000, 3000);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        GL11.glTranslatef(0, 0, -2000);
        try {
            if (target == null || target.framebufferWidth < w || target.framebufferHeight < h) {
                int width = target == null ? w : Math.max(w, target.framebufferWidth);
                int height = target == null ? h : Math.max(h, target.framebufferHeight);
                if (target != null) target.deleteFramebuffer();
                target = new Framebuffer(width, height, true);
                target.setFramebufferColor(0, 0, 0, 0);
            }
            target.framebufferClear();
            target.bindFramebuffer(false);
            GL11.glViewport(0, 0, w, h);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            if (!picture.guarded(() -> picture.paint(0, 0, -1000, -1000))) return null;
            ByteBuffer buffer = BufferUtils.createByteBuffer(w * h * 4);
            GL11.glReadPixels(0, 0, w, h, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);
            byte[] rgba = new byte[buffer.capacity()];
            buffer.get(rgba);
            return rgba;
        } finally {
            OpenGlHelper.func_153171_g(OpenGlHelper.field_153198_e, previous);
            GL11.glMatrixMode(GL11.GL_PROJECTION);
            GL11.glPopMatrix();
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    /**
     * Client thread. Queues the pixels before returning, so the link always delivers a picture ahead of the
     * snapshot that names it. Null leaves the snapshot as text.
     */
    static DisplaySnapshot.Picture capture(RecipeHandlerRef ref) {
        if (output == null) return null;
        RecipePicture picture = of(ref);
        if (picture == null || !picture.send()) return null;
        if (capturing != null) capturing.add(picture);
        return new DisplaySnapshot.Picture(picture);
    }

    private boolean send() {
        Output out = output;
        if (out == null) return false;
        if (sent.recent(id)) return true;
        long before = PROFILE ? System.nanoTime() : 0;
        byte[] rgba;
        try {
            rgba = painter.pixels(this);
        } catch (Throwable failure) {
            failed(kind, failure);
            return false;
        }
        if (rgba == null || rgba.length != width * scale * height * scale * 4) return false;
        String dropped = out.picture(id, width * scale, height * scale, rgba);
        // The display never saw the dropped one. Its next snapshot sends it again.
        sent.add(id, dropped);
        if (PROFILE) System.out.println(
            "[Worklist picture] " + width * scale + "x" + height * scale + " ns=" + (System.nanoTime() - before));
        return true;
    }

    /** This recipe's picture when the display already holds it, without drawing anything. Otherwise null. */
    static DisplaySnapshot.Picture ready(RecipeHandlerRef ref) {
        if (output == null || ref == null || ref.handler == null) return null;
        RecipePicture picture = cache.get(new Key(ref.handler, ref.recipeIndex));
        return picture != null && picture.usable() && sent.has(picture.id) ? new DisplaySnapshot.Picture(picture)
            : null;
    }

    /** Whether the display has this picture on the current connection. */
    static boolean delivered(String id) {
        return sent.has(id);
    }

    /**
     * The pictures the display holds on this connection, in the order it received them. A display keeps every
     * picture one of its pages names and the newest 320 of the others. One from before beta.32 keeps the newest
     * 30 of the others and no picture of a listed recipe. Forgetting one here only sends it again.
     */
    static final class Delivered {

        static final int KNOWN = 256, LATEST = 24;
        private final Set<String> known = new LinkedHashSet<>();
        private final ArrayDeque<String> latest = new ArrayDeque<>();

        /** A current display has it: a listed recipe can name it. */
        boolean has(String id) {
            return known.contains(id);
        }

        /** Every display has it: a page can name it as its own without sending it again. */
        boolean recent(String id) {
            return latest.contains(id);
        }

        void add(String id, String dropped) {
            known.remove(id);
            known.add(id);
            latest.remove(id);
            latest.addLast(id);
            if (latest.size() > LATEST) latest.pollFirst();
            if (dropped != null) {
                known.remove(dropped);
                latest.remove(dropped);
            }
            if (known.size() > KNOWN) known.remove(
                known.iterator()
                    .next());
        }

        void clear() {
            known.clear();
            latest.clear();
        }
    }

    static void begin() {
        begin(new ArrayList<>());
    }

    /** Continues a capture that takes several ticks: the pictures drawn for it so far are in {@code drawn}. */
    static void begin(List<RecipePicture> drawn) {
        capturing = drawn;
    }

    static void end(boolean keep) {
        if (keep && capturing != null) selection = capturing;
        capturing = null;
    }

    /** A new receiver has none of this session's pictures. A new world has none of its recipes. */
    static void reset(boolean changedWorld) {
        sent.clear();
        if (changedWorld) {
            selection = Collections.emptyList();
            cache.clear();
        }
    }

    /** The retained Worklist snapshot is replayed after a reconnect. Its picture must arrive first. */
    static void restore() {
        for (RecipePicture picture : selection) if (picture.usable()) picture.send();
    }
}
