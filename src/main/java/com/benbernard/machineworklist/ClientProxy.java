package com.benbernard.machineworklist;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.settings.KeyBinding;

import org.lwjgl.input.Keyboard;

import codechicken.nei.ItemPanels;
import codechicken.nei.bookmark.BookmarkGrid;
import codechicken.nei.guihook.GuiContainerManager;
import codechicken.nei.guihook.IContainerInputHandler;
import cpw.mods.fml.client.registry.ClientRegistry;

public class ClientProxy extends CommonProxy implements IContainerInputHandler {

    private static net.minecraft.client.entity.EntityClientPlayerMP commandPlayer;
    private static WorklistPlan commandPlan;
    private final BookmarkQuantityEditor bookmarkQuantity = new BookmarkQuantityEditor();
    private boolean pendingOpen;
    private boolean pendingChoose;
    private boolean pendingHover;
    private GuiContainer pendingGui;
    private int pendingTicks;

    private static final KeyBinding open = new KeyBinding(
        "key.machineworklist.open",
        Keyboard.KEY_F10,
        "GTNH Machine Worklist");

    private static final KeyBinding editBookmarkQuantity = new KeyBinding(
        "key.machineworklist.editBookmarkQuantity",
        Keyboard.KEY_F12,
        "GTNH Machine Worklist");

    @Override
    public void init() {
        if (cpw.mods.fml.common.Loader.isModLoaded("visualprospecting")) MinecraftWorldSync.register();
        DisplayCapture.register();
        ClientRegistry.registerKeyBinding(open);
        ClientRegistry.registerKeyBinding(editBookmarkQuantity);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(this);
        GuiContainerManager.addInputHandler(this);
        GuiContainerManager.addDrawHandler(new EntryFeedback());
        GuiContainerManager.addDrawHandler(bookmarkQuantity);
        net.minecraftforge.client.ClientCommandHandler.instance.registerCommand(new WorklistCommand());
        cpw.mods.fml.common.FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @cpw.mods.fml.common.eventhandler.SubscribeEvent
    public void configChanged(cpw.mods.fml.client.event.ConfigChangedEvent.OnConfigChangedEvent event) {
        if ("machineworklist".equals(event.modID)) ClientConfig.sync();
    }

    @cpw.mods.fml.common.eventhandler.SubscribeEvent
    public void containerInteraction(net.minecraftforge.event.entity.player.PlayerInteractEvent event) {
        RememberedStorage.INSTANCE.interact(event);
    }

    @cpw.mods.fml.common.eventhandler.SubscribeEvent(priority = cpw.mods.fml.common.eventhandler.EventPriority.LOWEST)
    public void containerGuiOpening(net.minecraftforge.client.event.GuiOpenEvent event) {
        bookmarkQuantity.close();
        RememberedStorage.INSTANCE.guiOpening(Minecraft.getMinecraft(), event.gui);
    }

    @cpw.mods.fml.common.eventhandler.SubscribeEvent
    public void containerWorldUnloading(net.minecraftforge.event.world.WorldEvent.Unload event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (event.world.isRemote && event.world == mc.theWorld) RememberedStorage.INSTANCE.worldUnloading();
    }

    @cpw.mods.fml.common.eventhandler.SubscribeEvent
    public void tick(cpw.mods.fml.common.gameevent.TickEvent.ClientTickEvent event) {
        if (event.phase != cpw.mods.fml.common.gameevent.TickEvent.Phase.END) return;
        RememberedStorage.INSTANCE.tick(Minecraft.getMinecraft());
        CraftingSession.tick();
        StationGridDump.tick();
        if (pendingOpen) {
            pendingOpen = false;
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.currentScreen == pendingGui && !StationGridDump.blocksInput(pendingGui))
                open(pendingGui, pendingChoose, pendingHover);
            else pendingTicks = 0;
        }
        if (commandPlayer == null) return;
        Minecraft mc = Minecraft.getMinecraft();
        net.minecraft.client.entity.EntityClientPlayerMP expected = commandPlayer;
        WorklistPlan plan = commandPlan;
        commandPlayer = null;
        commandPlan = null;
        // GuiChat finishes closing before this tick. Never open a queued command in another session/screen.
        if (mc.thePlayer != expected || mc.currentScreen != null) return;
        GuiContainer inventory = openPlayerInventory(mc);
        if (inventory != null && EntryFeedback.allow(inventory))
            mc.displayGuiScreen(plan == null ? new GroupScreen(inventory) : new WorklistScreen(inventory, plan));
    }

    static void queueCommand(WorklistPlan plan) {
        commandPlayer = Minecraft.getMinecraft().thePlayer;
        commandPlan = plan;
    }

    static GuiContainer openPlayerInventory(Minecraft mc) {
        if (mc.thePlayer == null || mc.thePlayer.isDead) return null;
        // Close an orphaned server window before changing the client to window 0.
        if (mc.thePlayer.openContainer != mc.thePlayer.inventoryContainer) mc.thePlayer.closeScreen();
        if (mc.thePlayer.openContainer != mc.thePlayer.inventoryContainer) return null;
        net.minecraft.client.gui.inventory.GuiInventory inventory = new net.minecraft.client.gui.inventory.GuiInventory(
            mc.thePlayer);
        mc.displayGuiScreen(inventory);
        return mc.currentScreen == inventory && mc.thePlayer.openContainer == inventory.inventorySlots ? inventory
            : null;
    }

    @cpw.mods.fml.common.eventhandler.SubscribeEvent(priority = cpw.mods.fml.common.eventhandler.EventPriority.HIGHEST)
    public void stationClear(net.minecraftforge.client.event.GuiScreenEvent.ActionPerformedEvent.Pre event) {
        if (event.gui instanceof GuiContainer && StationGridDump.clear((GuiContainer) event.gui, event.button))
            event.setCanceled(true);
    }

    @Override
    public boolean lastKeyTyped(GuiContainer gui, char character, int key) {
        if (StationGridDump.blocksInput(gui)) return StationGridDump.blocksClosing(gui) || !closingKey(key);
        if (CraftingSession.blocksInput(gui)) return CraftingSession.blocksClosing(gui) || !closingKey(key);
        if (Keyboard.isRepeatEvent() || Minecraft.getMinecraft().currentScreen != gui) return false;
        if (key != Keyboard.KEY_NONE && key == editBookmarkQuantity.getKeyCode() && bookmarkQuantity.openHovered(gui))
            return true;
        if (!isOpenKey(key)) return false;
        open(gui, net.minecraft.client.gui.GuiScreen.isShiftKeyDown(), true);
        return true;
    }

    static boolean isOpenKey(int key) {
        return key == open.getKeyCode();
    }

    static SnapshotFiles snapshotFiles(Minecraft mc) {
        java.nio.file.Path directory = mc.mcDataDir == null ? null
            : mc.mcDataDir.toPath()
                .resolve("config/machineworklist/inventory");
        if (directory == null) return null;
        if (mc.isIntegratedServerRunning() && mc.getIntegratedServer() != null) return SnapshotFiles.local(
            directory,
            mc.getIntegratedServer()
                .getFolderName());
        if (mc.func_147104_D() != null) {
            try {
                return SnapshotFiles.server(directory, mc.func_147104_D().serverIP);
            } catch (IllegalArgumentException malformed) {
                // Use the connected endpoint if the launcher accepted a noncanonical address.
            }
        }
        // The launcher's direct-connect arguments skip Minecraft's ServerData object.
        if (mc.getNetHandler() == null) return null;
        java.net.SocketAddress socket = mc.getNetHandler()
            .getNetworkManager()
            .getSocketAddress();
        return socket instanceof java.net.InetSocketAddress
            ? SnapshotFiles.server(directory, (java.net.InetSocketAddress) socket)
            : null;
    }

    static java.nio.file.Path navigationFile() {
        String world = codechicken.nei.NEIClientConfig.getWorldPath();
        return world == null ? null
            : WorklistPosition.file(
                Minecraft.getMinecraft().mcDataDir.toPath()
                    .resolve("config/machineworklist/navigation"),
                world);
    }

    @cpw.mods.fml.common.eventhandler.SubscribeEvent
    public void keyInput(cpw.mods.fml.common.gameevent.InputEvent.KeyInputEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.currentScreen == null && Keyboard.getEventKeyState() && DisplayCapture.key(Keyboard.getEventKey()))
            return;
        if (!Keyboard.getEventKeyState() || Keyboard.isRepeatEvent()
            || !isOpenKey(Keyboard.getEventKey())
            || mc.currentScreen != null
            || mc.thePlayer == null
            || mc.thePlayer.isDead) return;
        // Always create a fresh, real inventory GUI; a closed table/backpack cannot be reused.
        GuiContainer inventory = openPlayerInventory(mc);
        if (inventory == null) return;
        pendingOpen = true;
        pendingGui = inventory;
        pendingTicks = 0;
        pendingChoose = net.minecraft.client.gui.GuiScreen.isShiftKeyDown();
        pendingHover = false;
    }

    private void open(GuiContainer gui, boolean chooseGroup, boolean allowHover) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) return;
        GuiContainer active = CraftingInventory.activeGui(gui, mc.thePlayer.openContainer);
        if (active == null) {
            mc.thePlayer.addChatMessage(
                new net.minecraft.util.ChatComponentText(
                    "That crafting container has closed. Open your inventory or crafting table, then press F10."));
            return;
        }
        gui = active;
        if (!EntryFeedback.allow(gui)) return;
        if (!bookmarksLoaded()) {
            if (++pendingTicks <= 300) {
                pendingOpen = true;
                pendingGui = gui;
                pendingChoose = chooseGroup;
                pendingHover = allowHover;
            } else {
                pendingTicks = 0;
                mc.thePlayer.addChatMessage(
                    new net.minecraft.util.ChatComponentText(
                        "NEI is still loading bookmarks. Keep inventory open, then press F10 again when loading finishes."));
            }
            return;
        }
        pendingTicks = 0;
        if (ItemPanels.bookmarkPanel != null) ItemPanels.bookmarkPanel.update();
        if (chooseGroup) {
            mc.displayGuiScreen(new GroupScreen(gui));
            return;
        }
        if (ItemPanels.bookmarkPanel == null) {
            Minecraft.getMinecraft()
                .displayGuiScreen(new GroupScreen(gui));
            return;
        }
        BookmarkGrid grid = ItemPanels.bookmarkPanel.getGrid();
        // Only an already-open container supplies an intentional pointer selection.
        // Global F10 creates an inventory GUI underneath an arbitrary pointer position.
        int group = allowHover ? ItemPanels.bookmarkPanel.getHoveredGroupId(false) : -1;
        if (allowHover && group < 0) group = ItemPanels.bookmarkPanel.getHoveredGroupId(true);
        if (group >= 0 && !grid.isCraftingMode(group)) group = -1;
        java.nio.file.Path file = navigationFile();
        WorklistPosition remembered = file == null ? null : WorklistPosition.load(file);
        if (remembered != null && remembered.shouldResume(group)) {
            try {
                BookmarkGrid current = ItemPanels.bookmarkPanel.getGrid();
                WorklistPlan plan = remembered.group == -1
                    ? WorklistPlan
                        .example(new net.minecraft.item.ItemStack(net.minecraft.init.Blocks.crafting_table), 8)
                    : current.isCraftingMode(remembered.group) ? WorklistPlan.capture(current, remembered.group) : null;
                if (plan != null && remembered.matches(plan.groupId, plan.snapshotKey())) {
                    mc.displayGuiScreen(new WorklistScreen(gui, plan, remembered));
                    return;
                }
            } catch (RuntimeException failure) {
                // A deleted/changed recipe must not make remembered navigation block the picker.
            }
            if (group < 0) {
                mc.displayGuiScreen(new GroupScreen(gui, "Saved chain unavailable here; choose a group."));
                return;
            }
        }
        if (group < 0) {
            // A page with one crafting group has no ambiguous selection; also works
            // for keyboard users whose pointer is outside the bookmark panel.
            java.util.Set<Integer> craftingGroups = new java.util.HashSet<>();
            for (int i = 0; i < grid.size(); i++) {
                int candidate = grid.getBookmarkItem(i).groupId;
                if (grid.isCraftingMode(candidate)) craftingGroups.add(candidate);
            }
            if (craftingGroups.size() == 1) group = craftingGroups.iterator()
                .next();
        }
        if (group < 0 || !grid.isCraftingMode(group)) {
            mc.displayGuiScreen(new GroupScreen(gui));
            return;
        }
        try {
            mc.displayGuiScreen(new WorklistScreen(gui, WorklistPlan.capture(grid, group)));
        } catch (Throwable failure) {
            StackGuard.failed(null, failure);
            mc.displayGuiScreen(
                new InformationScreen(
                    gui,
                    "Cannot open this group",
                    java.util.Arrays.asList(
                        "Check the selected recipes in NEI and reopen the worklist. If this persists, include the following detail in a bug report.",
                        failure.getClass()
                            .getSimpleName() + ": "
                            + StackGuard.message(failure))));
        }
    }

    private static boolean bookmarksLoaded() {
        if (!codechicken.nei.ItemList.loadFinished || ItemPanels.bookmarkPanel == null) return false;
        try {
            // In this NEI version loadFinished precedes bookmark loading; bookmarkFile is assigned last.
            java.lang.reflect.Field storageField = codechicken.nei.BookmarkPanel.class.getDeclaredField("storage");
            storageField.setAccessible(true);
            Object storage = storageField.get(ItemPanels.bookmarkPanel);
            java.lang.reflect.Field fileField = codechicken.nei.bookmark.BookmarkStorage.class
                .getDeclaredField("bookmarkFile");
            fileField.setAccessible(true);
            return fileField.get(storage) != null;
        } catch (ReflectiveOperationException failure) {
            return true; // Older NEI versions still retain the public item-loading gate.
        }
    }

    @Override
    public boolean keyTyped(GuiContainer gui, char character, int key) {
        return DisplayCapture.key(key)
            || StationGridDump.blocksInput(gui) && (StationGridDump.blocksClosing(gui) || !closingKey(key))
            || CraftingSession.blocksInput(gui) && (CraftingSession.blocksClosing(gui) || !closingKey(key));
    }

    private static boolean closingKey(int key) {
        return key == Keyboard.KEY_ESCAPE || key == Minecraft.getMinecraft().gameSettings.keyBindInventory.getKeyCode();
    }

    @Override
    public void onKeyTyped(GuiContainer gui, char character, int key) {}

    @Override
    public boolean mouseClicked(GuiContainer gui, int x, int y, int button) {
        return CraftingSession.blocksInput(gui) || StationGridDump.blocksInput(gui);
    }

    @Override
    public void onMouseClicked(GuiContainer gui, int x, int y, int button) {}

    @Override
    public void onMouseUp(GuiContainer gui, int x, int y, int button) {}

    @Override
    public boolean mouseScrolled(GuiContainer gui, int x, int y, int delta) {
        return CraftingSession.blocksInput(gui) || StationGridDump.blocksInput(gui);
    }

    @Override
    public void onMouseScrolled(GuiContainer gui, int x, int y, int delta) {}

    @Override
    public void onMouseDragged(GuiContainer gui, int x, int y, int button, long time) {}
}
