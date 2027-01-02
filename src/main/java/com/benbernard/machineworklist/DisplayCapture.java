package com.benbernard.machineworklist;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.Direction;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import codechicken.nei.recipe.GuiRecipe;
import codechicken.nei.recipe.NEIRecipeWidget;
import codechicken.nei.recipe.RecipeHandlerRef;
import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Public entry points are called by the pack's instrumented renderers. */
public final class DisplayCapture {

    private static DisplayLink link;
    private static KeyBinding freeze, flip;
    private static World world;
    private static Subject target, last, hover;
    private static final List<List<?>> groups = new ArrayList<>();
    private static final List<String> labels = new ArrayList<>();
    private static List<List<?>> priorGroups = new ArrayList<>();
    private static DisplaySnapshot chain, worklist;
    private static DisplaySnapshot.Illustrator illustrator;
    private static int idle;
    private static ItemStack hovered, lastStack;
    private static boolean drawn, active;
    private static int linked;
    private static RecipeHandlerRef recipe;
    private static final RecipeVisit visit = new RecipeVisit();
    private static int firstVisible;
    private static boolean pointed;
    private static GuiScreen recipeScreen;
    private static List<String> text;
    private static boolean recording, drawingSlot;

    static void register() {
        freeze = new KeyBinding("key.machineworklist.freeze", Keyboard.KEY_END, "GTNH Machine Worklist");
        ClientRegistry.registerKeyBinding(freeze);
        flip = new KeyBinding("key.machineworklist.view", Keyboard.KEY_INSERT, "GTNH Machine Worklist");
        ClientRegistry.registerKeyBinding(flip);
        link = new DisplayLink(
            Paths.get(System.getProperty("user.home"), ".machineworklist", "display"),
            () -> ClientConfig.displayLink);
        RecipePicture.output = link::picture;
        link.start();
        FMLCommonHandler.instance()
            .bus()
            .register(new DisplayCapture());
    }

    static final class Subject {

        final String key;
        final List<String> lines;
        final DisplaySnapshot.Detail item;

        Subject(String key, List<String> lines, DisplaySnapshot.Detail item) {
            this.key = key;
            this.lines = lines;
            this.item = item;
        }
    }

    static final class Live {

        final boolean joined, gui;
        final boolean screenshot = true;
        final Subject waila;
        final Object tooltip;
        int dimension, block, sky, combined;
        String facing, dimensionName;
        ArmorReadout.Piece[] armor;
        BaubleReadout.Worn[] baubles;
        List<EquipmentReadout.Carried> equipment;
        FluidCells.Cell cell;
        ResearchNote research;
        WandReadout wand;
        float health, maxHealth, absorption;

        Live(Minecraft mc) {
            EntityClientPlayerMP player = mc.thePlayer;
            joined = player != null && mc.theWorld != null;
            gui = mc.currentScreen != null;
            waila = joined && !gui ? target : null;
            tooltip = joined ? chain != null ? chain : last : null;
            if (!joined) {
                BaubleReadout.watch(null);
                EquipmentReadout.reset();
                return;
            }
            cell = FluidCells.cell();
            wand = WandReadout.sample(player.getHeldItem());
            health = player.getHealth();
            maxHealth = player.getMaxHealth();
            absorption = player.getAbsorptionAmount();
            if (mc.currentScreen instanceof GuiContainer screen) {
                research = StackGuard.read(null, () -> ResearchNote.sample(screen, player), null);
            }
            int x = MathHelper.floor_double(player.posX);
            int z = MathHelper.floor_double(player.posZ);
            dimension = player.dimension;
            dimensionName = StackGuard
                .read(null, () -> mc.theWorld.provider.getDimensionName(), String.valueOf(dimension));
            facing = Direction.directions[MathHelper.floor_double(player.rotationYaw * 4.0 / 360.0 + 0.5) & 3];
            // Forge 1.7.10 samples F3 bl/sl/rl at eye height with zero sky subtraction.
            int sample = MathHelper.floor_double(player.posY);
            try {
                if (mc.theWorld.blockExists(x, sample, z)) {
                    Chunk chunk = mc.theWorld.getChunkFromBlockCoords(x, z);
                    block = chunk.getSavedLightValue(EnumSkyBlock.Block, x & 15, sample, z & 15);
                    sky = chunk.getSavedLightValue(EnumSkyBlock.Sky, x & 15, sample, z & 15);
                    combined = chunk.getBlockLightValue(x & 15, sample, z & 15, 0);
                }
            } catch (Throwable failure) {
                StackGuard.failed(null, failure);
            }
            armor = StackGuard.read(null, () -> ArmorReadout.sample(player.inventory.armorInventory), null);
            baubles = StackGuard.read(null, () -> BaubleReadout.sample(player), null);
            equipment = StackGuard.read(null, () -> EquipmentReadout.sample(player.inventory.mainInventory), null);
        }
    }

    private static final boolean PROFILE = Boolean.getBoolean("machineworklist.profileDisplay");
    private static long renderNanos, iconNanos, iconCount;
    private long nanos, start;
    private int frames, ticks;

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!PROFILE) {
            sample();
            return;
        }
        long before = System.nanoTime();
        sample();
        nanos += System.nanoTime() - before;
        if (++ticks == 200) {
            if (start != 0) System.out.println(
                "[Worklist display] connected=" + active
                    + " ns/tick="
                    + nanos / ticks
                    + " renderNs/frame="
                    + renderNanos / Math.max(1, frames)
                    + " icons="
                    + iconCount
                    + " iconNs="
                    + iconNanos
                    + " fps="
                    + frames * 1e9 / (before - start));
            renderNanos = iconNanos = iconCount = 0;
            nanos = ticks = frames = 0;
            start = before;
        }
    }

    /**
     * The screen whose page for the display is under way. A large group's page takes several ticks, and the
     * player may leave the Worklist before its last piece: the page is finished all the same, or the display
     * would keep the page before it.
     */
    private static WorklistScreen unfinished;

    /** This tick's piece of the page: from the screen on show, else from one that closed with its page under way. */
    static DisplaySnapshot page(WorklistScreen shown, DisplayLink link) {
        WorklistScreen source = shown != null ? shown : unfinished;
        if (source == null) return null;
        DisplaySnapshot page = StackGuard.read(null, () -> source.newSelection(link), null);
        unfinished = source.buildingSelection() ? source : null;
        return page;
    }

    private static void sample() {
        boolean online = link.connected();
        int session = link.session();
        // The display went and came back between two ticks, as when this thread stalls while Sync restarts.
        // It holds nothing of what was sent before, although the link never looked down from here.
        boolean again = online && active && session != linked;
        linked = session;
        if (!online && !active && (world == null || world == Minecraft.getMinecraft().theWorld)) {
            // A display that connects later needs to know how old each worn bauble's level is.
            if (ClientConfig.displayLink) BaubleReadout.watch(Minecraft.getMinecraft().thePlayer);
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        boolean changed = world != mc.theWorld;
        if (changed) {
            worklist = null;
            unfinished = null;
            illustrator = null;
            chain = null;
            last = null;
            lastStack = null;
            world = online ? mc.theWorld : null;
        }
        if (!online || !active || changed || again) {
            target = null;
            hovered = null;
            recipe = null;
            recipeScreen = null;
            visit.clear();
            DisplayIcons.reset();
            ArmorReadout.reset();
            BaubleReadout.reset();
            EquipmentReadout.reset();
            RecipePicture.reset(changed);
            if (online && !changed) RecipePicture.restore();
            if (online || changed) DisplayIcons.restore(changed);
            if (online && world != null) DisplayIcons.requestCell();
            if (online && lastStack != null) DisplayIcons.request(last.key, FluidCells.plain(lastStack));
            // A new receiver has none of the group's pictures. They are drawn again a few ticks apart.
            illustrator = online && worklist != null ? new DisplaySnapshot.Illustrator(worklist) : null;
            priorGroups.clear();
            groups.clear();
            hover = null;
            recording = false;
        }
        active = online;
        if (active) {
            WorklistScreen shown = mc.currentScreen instanceof WorklistScreen screen ? screen : null;
            if (world == null) unfinished = null;
            else if (shown != null || unfinished != null) {
                long began = PROFILE ? System.nanoTime() : 0;
                DisplaySnapshot selection = page(shown, link);
                if (selection != null) {
                    worklist = selection;
                    illustrator = new DisplaySnapshot.Illustrator(selection);
                    if (PROFILE) System.out.println(
                        "[Worklist page] operations=" + selection.operations
                            .size() + " items=" + selection.items.size() + " ns=" + (System.nanoTime() - began));
                }
            }
            // Every other tick at most, so a large group's pictures never land in consecutive frames, and
            // fewer after a picture that took long.
            if (idle > 0) idle--;
            else if (illustrator != null) {
                DisplaySnapshot.Illustrator current = illustrator;
                long before = System.nanoTime();
                try {
                    DisplaySnapshot drawn = DisplayIcons.extend(current::step);
                    if (drawn != null) worklist = drawn;
                    if (current.done()) illustrator = null;
                } catch (Throwable failure) {
                    StackGuard.failed(null, failure);
                    illustrator = null;
                }
                long spent = System.nanoTime() - before;
                idle = DisplaySnapshot.Illustrator.idle(spent);
                if (PROFILE && spent > 1_000_000)
                    System.out.println("[Worklist picture step] ns=" + spent + " idleTicks=" + idle);
            }
            if (world != null) DisplayIcons.requestCell();
            link.update(new Live(mc), worklist);
        }
    }

    private static final DateTimeFormatter SCREENSHOT_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH.mm.ss");

    private static void screenshot(Minecraft mc, DisplayLink.ScreenshotRequest request) {
        String id = request.id;
        if (mc.theWorld == null || mc.thePlayer == null) {
            link.screenshotResult(request, "failed");
            return;
        }
        String name = SCREENSHOT_DATE.format(LocalDateTime.now()) + "_edge_" + id + ".png";
        Path saved = mc.mcDataDir.toPath()
            .resolve("screenshots")
            .resolve(name);
        int texture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int pack = GL11.glGetInteger(GL11.GL_PACK_ALIGNMENT);
        int unpack = GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT);
        try {
            if (!(ScreenShotHelper.saveScreenshot(
                mc.mcDataDir,
                name,
                mc.displayWidth,
                mc.displayHeight,
                mc.getFramebuffer()) instanceof ChatComponentTranslation result)
                || !"screenshot.success".equals(result.getKey())) {
                link.screenshotResult(request, "failed");
                return;
            }
            Files.copy(saved, link.screenshotFile(id));
            link.screenshotResult(request, "saved");
        } catch (IOException | RuntimeException failure) {
            StackGuard.failedOnce("Edge screenshot", failure);
            link.screenshotResult(request, Files.isRegularFile(saved) ? "file-only" : "failed");
        } finally {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
            GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, pack);
            GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, unpack);
        }
    }

    @SubscribeEvent
    public void frame(TickEvent.RenderTickEvent event) {
        if (PROFILE && event.phase == TickEvent.Phase.END) frames++;
        if (!active) return;
        long before = PROFILE ? System.nanoTime() : 0;
        if (event.phase == TickEvent.Phase.START) {
            drawn = recording = drawingSlot = false;
            recipe = null;
            recipeScreen = null;
            groups.clear();
            labels.clear();
            hover = null;
        } else {
            DisplayLink.ScreenshotRequest screenshot = link.takeScreenshotRequest();
            if (screenshot != null) screenshot(Minecraft.getMinecraft(), screenshot);
            finishTooltip();
            finishRecipe();
            if (!drawn) target = null;
            long iconStart = PROFILE ? System.nanoTime() : 0;
            int icons = StackGuard.read(null, () -> DisplayIcons.frame(link), 0);
            if (icons > 0 && PROFILE) {
                iconNanos += System.nanoTime() - iconStart;
                iconCount += icons;
            }
        }
        if (PROFILE) renderNanos += System.nanoTime() - before;
    }

    // Wait for all the widgets and the handler's text. Use the same choice as End.
    private static void finishRecipe() {
        if (recipe == null || recipeScreen != Minecraft.getMinecraft().currentScreen) {
            visit.clear();
            return;
        }
        if (!visit.observe(recipeScreen, recipe.handler, firstVisible, recipe.recipeIndex, pointed, System.nanoTime()))
            return;
        try {
            link.history(DisplaySnapshot.nei(recipe, text, (GuiContainer) recipeScreen));
        } catch (Throwable unsupportedProvider) {
            StackGuard.failed(null, unsupportedProvider);
            // Unsupported third-party pages should not break rendering or retry on every frame.
        }
    }

    public static void waila(Object columns, Object value) {
        if (!active || !(columns instanceof List<?>rows)) return;
        try {
            long before = PROFILE ? System.nanoTime() : 0;
            drawn = true;
            List<String> lines = new ArrayList<>();
            for (Object row : rows) if (row instanceof List<?>cells) {
                StringBuilder line = new StringBuilder();
                for (Object cell : cells) {
                    if (line.length() > 0) line.append("  ");
                    line.append(StackGuard.read(null, () -> String.valueOf(cell), "?"));
                }
                lines.add(line.toString());
            }
            target = capture(target, value instanceof ItemStack stack ? stack : null, lines, true);
            if (PROFILE) renderNanos += System.nanoTime() - before;
        } catch (Throwable failure) {
            StackGuard.failed(value instanceof ItemStack item ? item : null, failure);
            target = null;
        }
    }

    public static void subject(Object stack) {
        if (active) hovered = stack instanceof ItemStack item ? item : null;
    }

    public static void hover(Object source) {
        try {
            if (active && source instanceof List<?>lines && !lines.isEmpty()) {
                long before = PROFILE ? System.nanoTime() : 0;
                Subject next = capture(last, hovered, lines, false);
                if (next != null && next != last) lastStack = StackGuard.copy(hovered);
                if (next != null) hover = last = next;
                if (PROFILE) renderNanos += System.nanoTime() - before;
            }
        } catch (Throwable failure) {
            StackGuard.failed(hovered, failure);
        }
    }

    // NEI renders chain inputs, available stock, results and remainder as custom icon rows.
    public static void group(String label, List<?> items) {
        if (!active || items == null || StackGuard.read(null, items::isEmpty, true)) return;
        labels.add(label);
        groups.add(items);
    }

    private static void finishTooltip() {
        try {
            if (groups.isEmpty()) {
                if (hover != null) chain = null;
                return;
            }
            if (chain != null && chain.subject == hover && priorGroups.equals(groups)) return;
            if (!(Minecraft.getMinecraft().currentScreen instanceof GuiContainer gui)) return;
            DisplaySnapshot next = new DisplaySnapshot("chain", "NEI");
            next.subject = hover;
            for (int i = 0; i < groups.size(); i++) next.group(labels.get(i), groups.get(i), gui);
            chain = next;
            priorGroups = new ArrayList<>(groups);
        } catch (Throwable failure) {
            StackGuard.failed(hovered, failure);
            chain = null;
        }
    }

    private static Subject capture(Subject previous, ItemStack stack, List<?> raw, boolean waila) {
        List<String> lines = DisplaySnapshot.clean(raw);
        if (lines.isEmpty()) return null;
        String key = stack == null ? null : DisplaySnapshot.key(stack);
        if (waila && stack == null) {
            net.minecraft.util.MovingObjectPosition hit = Minecraft.getMinecraft().objectMouseOver;
            if (hit != null && hit.entityHit != null)
                key = "entity:" + net.minecraft.entity.EntityList.getEntityString(hit.entityHit);
        }
        if (previous != null && Objects.equals(previous.key, key) && previous.lines.equals(lines)) return previous;
        DisplaySnapshot.Detail item = null;
        if (stack != null) {
            DisplayIcons.request(key, FluidCells.plain(stack));
            item = waila
                ? previous != null && key.equals(previous.key) ? previous.item
                    : DisplaySnapshot.detail(stack, null, null)
                : new DisplaySnapshot.Detail(lines.get(0), lines, StackGuard.limit(stack));
        }
        return new Subject(key, lines, item);
    }

    public static void widget(Object value, int x, int y) {
        // Our own still of this widget is not a page the player is looking at.
        if (!active || RecipePicture.painting() || !(value instanceof NEIRecipeWidget widget)) return;
        try {
            GuiScreen screen = Minecraft.getMinecraft().currentScreen;
            if (!(screen instanceof GuiContainer)) return;
            RecipeHandlerRef ref = widget.getRecipeHandlerRef();
            if (screen instanceof GuiRecipe<?>page
                && (ref.handler != page.getHandler() || (recipe != null && !widget.contains(x, y)))) return;
            if (recipe == null || !(screen instanceof GuiRecipe<?>)) firstVisible = ref.recipeIndex;
            pointed = !(screen instanceof GuiRecipe<?>) || widget.contains(x, y);
            recipeScreen = screen;
            recipe = ref;
            text = new ArrayList<>();
            recording = true;
        } catch (Throwable failure) {
            StackGuard.failed(null, failure);
            recording = false;
            recipe = null;
        }
    }

    public static void beginSlot() {
        drawingSlot = true;
    }

    public static void endSlot() {
        drawingSlot = false;
    }

    public static void recipeText(String line) {
        if (recording && !drawingSlot && line != null && !line.isEmpty()) text.add(line);
    }

    /** What a piece of handler code writes with the game's font. Client thread. */
    static List<String> listen(Runnable drawing) {
        List<String> before = text, heard = new ArrayList<>();
        boolean was = recording, slot = drawingSlot, saved = false;
        text = heard;
        recording = true;
        drawingSlot = false;
        try {
            try {
                org.lwjgl.opengl.GL11.glPushAttrib(org.lwjgl.opengl.GL11.GL_ALL_ATTRIB_BITS);
                saved = true;
            } catch (Throwable headless) {
                // A test without OpenGL.
            }
            drawing.run();
        } finally {
            if (saved) org.lwjgl.opengl.GL11.glPopAttrib();
            text = before;
            recording = was;
            drawingSlot = slot;
        }
        return heard;
    }

    public static void endWidget() {
        recording = false;
    }

    static boolean key(int key) {
        if (!active || key == Keyboard.KEY_NONE) return false;
        if (key == flip.getKeyCode() && key != freeze.getKeyCode()) {
            if (!Keyboard.isRepeatEvent()) link.history("view");
            return true;
        }
        if (key != freeze.getKeyCode()) {
            if (!Keyboard.isKeyDown(Keyboard.KEY_LMENU)) return false;
            String command = DisplayKeys.command(key, GuiScreen.isShiftKeyDown());
            if (command == null) return false;
            if (!Keyboard.isRepeatEvent()) link.history(command);
            return true;
        }
        GuiScreen screen = Minecraft.getMinecraft().currentScreen;
        if (screen instanceof InformationScreen page && !page.missingInputs && !GuiScreen.isShiftKeyDown())
            return false;
        if (Keyboard.isRepeatEvent()) return true;
        try {
            long before = PROFILE ? System.nanoTime() : 0;
            if (GuiScreen.isShiftKeyDown()) link.freeze("clear");
            else if (screen instanceof WorklistGui gui) {
                while (gui.parentScreen() instanceof WorklistGui parent && !(gui instanceof WorklistScreen))
                    gui = parent;
                if (gui instanceof WorklistScreen list)
                    link.freeze(list.displaySnapshot(screen instanceof InformationScreen info && info.missingInputs));
            } else if (screen instanceof GuiContainer container && screen == recipeScreen && recipe != null) {
                DisplaySnapshot page = DisplaySnapshot.nei(recipe, text, container);
                link.history(page);
                link.freeze(page);
            } else {
                Object item = screen == null ? target : chain != null ? chain : last;
                if (item != null) link.freeze(item);
            }
            if (PROFILE) System.out.println("[Worklist freeze] ns=" + (System.nanoTime() - before));
            return true;
        } catch (Throwable failure) {
            StackGuard.failed(null, failure);
            return true;
        }
    }
}
