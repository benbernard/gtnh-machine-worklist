package com.benbernard.machineworklist;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.item.ItemStack;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import codechicken.nei.PositionedStack;
import codechicken.nei.bookmark.BookmarkItem;
import codechicken.nei.recipe.RecipeHandlerRef;
import codechicken.nei.recipe.StackInfo;

/** Machine queue with a separate scrollable recipe detail view. */
public class WorklistScreen extends WorklistGui {

    private static final int TOP = 136;
    private static final int ROW = 60;
    private static final RenderItem ICONS = new RenderItem();
    private final GuiScreen parent;
    private final WorklistPlan plan;
    private String inventoryGroup;
    private final RememberedStorage storage = RememberedStorage.INSTANCE;
    private String snapshotFeedback;
    private List<WorklistPlan.Step> steps = new ArrayList<>();
    private List<WorklistPlan.Step> allSteps = new ArrayList<>();
    private final List<String> explanations = new ArrayList<>();
    private CraftingAvailability crafting;
    private CraftingChain chainPreview;
    private CraftingChain.Selection chainSelection;
    private boolean initialTab = true;
    private WorklistPlan.Step selected;
    private ItemStack[] previousInventory;
    private int scroll;
    private int ticks;
    private int tab; // 0 machines, 1 crafting, 2 all
    private int missingScroll;
    private int keyboardRow = -1;
    private boolean readyOnly;
    private boolean showMissing;
    private String error;
    private final java.nio.file.Path navigationFile;
    private WorklistPosition restore;

    /** One line under the machine picture: a total over the remaining runs. */
    private static final class Quantity {

        final BookmarkItem item;
        final String text;
        final int color;

        Quantity(BookmarkItem item, String text, int color) {
            this.item = item;
            this.text = text;
            this.color = color;
        }
    }

    private static final int QUANTITY_ROW = 20;
    private final List<Quantity> quantities = new ArrayList<>();
    // What the text rows add to the plan's own, as the picture and its totals show it.
    private final List<Quantity> byproducts = new ArrayList<>();
    private final List<String> machineLines = new ArrayList<>();
    private codechicken.nei.recipe.Recipe.RecipeId described;
    private RecipePicture picture;
    private codechicken.nei.recipe.Recipe.RecipeId pictured;
    // Where the picture and its totals were last laid out, in GUI pixels.
    private int pictureX, pictureY, totalsLeft, totalsTop, totalsRight, totalsBottom;
    private float pictureScale = 1;

    public WorklistScreen(GuiScreen parent, WorklistPlan plan) {
        this(parent, plan, null);
    }

    WorklistScreen(GuiScreen parent, WorklistPlan plan, WorklistPosition restore) {
        this.parent = parent;
        this.plan = plan;
        this.restore = restore;
        this.navigationFile = ClientProxy.navigationFile();
    }

    @Override
    protected GuiScreen parentScreen() {
        return parent;
    }

    @Override
    public void onGuiClosed() {
        if (navigationFile == null || error != null) return;
        WorklistPosition position = new WorklistPosition();
        position.group = plan.groupId;
        position.snapshot = plan.snapshotKey();
        position.recipe = selected == null ? ""
            : selected.id.toJsonObject()
                .toString();
        position.tab = tab;
        position.readyOnly = readyOnly;
        position.showMissing = showMissing;
        position.scroll = scroll;
        position.missingScroll = missingScroll;
        position.keyboardRow = keyboardRow;
        if (!position.save(navigationFile) && mc.thePlayer != null) mc.thePlayer.addChatMessage(
            new net.minecraft.util.ChatComponentText(
                "Could not save the worklist position. Check the local navigation folder permissions."));
    }

    private boolean splitPane() {
        return width >= 620;
    }

    private int listRight() {
        return splitPane() ? width - Math.max(210, width / 3) : width;
    }

    private int missingRows() {
        return Math.max(1, (height - TOP - 48) / 32);
    }

    DisplaySnapshot displaySnapshot(boolean missingOnly) {
        return displaySnapshot(missingOnly, null);
    }

    private DisplaySnapshot displaySnapshot(boolean missingOnly, DisplaySnapshot.Parts kept) {
        DisplaySnapshot page = DisplaySnapshot.worklist(
            (tab == 0 ? "Machines" : tab == 1 ? "Crafting" : "All") + (readyOnly ? " · Ready only" : ""),
            steps,
            selected,
            plan.missingMaterials,
            showMissing || missingOnly,
            rootContainer(),
            kept);
        page.chances(steps);
        return page;
    }

    // refresh replaces the step when stock changes. Leaving detail by any key or button sends the queue.
    private WorklistPlan.Step displayed;
    // A new screen means a group was opened. Inventory refreshes and row clicks reuse this visit.
    private static long nextVisit;
    private final long groupVisit = ++nextVisit;
    // Recipes the player chose here, by click, Enter or an upstream row. A restored position is not a choice.
    private int choices;
    private List<WorklistPlan.Step> displayedGroup;
    // What the pages of this view asked NEI. A stock change keeps it. Another recipe or the list asks again.
    private DisplaySnapshot.Parts parts = new DisplaySnapshot.Parts();
    // The page being put together, one part each tick, and the stack copies it has asked for so far.
    private DisplaySnapshot building;
    private DisplayIcons.Capture capture;
    private long buildNanos, buildWorst;
    private int buildTicks;
    /**
     * Nanoseconds of one tick that describing a page's recipes may take. What is left waits for the next tick, so
     * a group of dozens of recipes does not hold one tick for the whole page.
     */
    static long slice = 3_000_000;
    private static final boolean PROFILE = Boolean.getBoolean("machineworklist.profileDisplay");
    /**
     * Test switch, read when a page is finished so that a test can turn it on in a running game: builds the
     * page a second time from nothing and logs whether the two are equal.
     */
    private static final String CHECK = "machineworklist.checkDisplayPage";

    /** A finished page for the display, or null: nothing new, or the new page needs more ticks. */
    DisplaySnapshot newSelection(DisplayLink link) {
        if (error != null) {
            capture = null;
            building = null;
            return null;
        }
        if (selected == null) {
            boolean left = displayed != null;
            displayed = null;
            if (!left && displayedGroup == allSteps) return advance();
            begin(!left && displayedGroup != null);
            displayedGroup = allSteps;
            return advance();
        }
        if (selected == displayed) return advance();
        displayedGroup = allSteps;
        boolean same = displayed != null && StackGuard.read(null, () -> selected.id.equals(displayed.id), false);
        if (displayed == null || !StackGuard.read(null, () -> selected.id.equals(displayed.id), true)) {
            try {
                link.history(DisplaySnapshot.history(selected, rootContainer()));
            } catch (Throwable unsupportedProvider) {
                StackGuard.failed(null, unsupportedProvider);
                // A broken handler cannot interrupt the normal Worklist view.
            }
        }
        displayed = selected;
        begin(same);
        return advance();
    }

    /** A page for the display is under way and needs more ticks, also after this screen has closed. */
    boolean buildingSelection() {
        return capture != null;
    }

    /** Starts a page over. Only a recalculation of the view already shown keeps what NEI answered for it. */
    private void begin(boolean stockOnly) {
        if (!stockOnly) parts = new DisplaySnapshot.Parts();
        capture = new DisplayIcons.Capture();
        building = null;
        buildNanos = buildWorst = buildTicks = 0;
    }

    /** One tick's part of the page under way. Returns the page once its last recipe is described. */
    private DisplaySnapshot advance() {
        if (capture == null) return null;
        long began = System.nanoTime();
        try {
            DisplaySnapshot page = DisplayIcons.capture(capture, () -> part(began + slice));
            long spent = System.nanoTime() - began;
            buildNanos += spent;
            buildWorst = Math.max(buildWorst, spent);
            buildTicks++;
            if (page == null) return null;
            parts.finished();
            if (PROFILE) System.out.println(
                "[Worklist page parts] ticks=" + buildTicks
                    + " ns="
                    + buildNanos
                    + " worstNs="
                    + buildWorst
                    + " tooltipsKept="
                    + parts.lastKept
                    + " tooltipsAsked="
                    + parts.lastAsked);
            if (Boolean.getBoolean(CHECK)) check(page);
            capture = null;
            building = null;
            return page;
        } catch (Throwable unsupportedProvider) {
            StackGuard.failed(null, unsupportedProvider);
            // An optional NEI tooltip or recipe provider must not break the game tick.
            capture = null;
            building = null;
            return null;
        }
    }

    private void check(DisplaySnapshot page) {
        com.google.gson.Gson gson = new com.google.gson.Gson();
        String built = gson.toJson(page), whole = gson.toJson(selectionSnapshot());
        int at = 0;
        while (at < built.length() && at < whole.length() && built.charAt(at) == whole.charAt(at)) at++;
        System.out.println(
            "[Worklist page check] same=" + built.equals(whole)
                + " bytes="
                + built.length()
                + " tooltipsKept="
                + parts.lastKept
                + " tooltipsAsked="
                + parts.lastAsked
                + (built.equals(whole) ? ""
                    : " differs at " + at
                        + ": "
                        + built.substring(Math.max(0, at - 120), Math.min(built.length(), at + 80))
                        + " <> "
                        + whole.substring(Math.max(0, at - 120), Math.min(whole.length(), at + 80))));
    }

    private DisplaySnapshot part(long until) {
        if (building == null) building = page(parts, true);
        return building.work(until) ? building : null;
    }

    /** The whole page in one go, asking NEI everything again: what the parts of a page must add up to. */
    DisplaySnapshot selectionSnapshot() {
        return page(null, false);
    }

    /**
     * The page for the display. {@code later} leaves the group's entries, the shortages and each listed recipe
     * as jobs for {@link DisplaySnapshot#work}, in the order they are otherwise done here.
     */
    private DisplaySnapshot page(DisplaySnapshot.Parts kept, boolean later) {
        String title = plan.groupId == -1 ? "Example: 8 crafting tables" : "NEI group " + plan.groupId;
        List<WorklistPlan.Step> all = allSteps;
        WorklistPlan.Step chosen = selected;
        DisplaySnapshot page = chosen != null ? displaySnapshot(false, kept)
            : later ? DisplaySnapshot.listLater(title, all, plan.missingMaterials, rootContainer(), kept)
                : DisplaySnapshot.worklist(title, all, null, plan.missingMaterials, false, rootContainer(), kept);
        page.groupVisit = groupVisit;
        page.groupTitle = title;
        page.selection = choices;
        if (chosen != null) {
            if (later) page.includePlanLater(chosen, all, plan.missingMaterials, rootContainer());
            else page.includePlan(chosen, all, plan.missingMaterials, rootContainer());
        }
        if (later) page.detailLater(all, chosen, this::dependencyLabel, rootContainer());
        else page.detail(all, chosen, this::dependencyLabel, rootContainer());
        if (chosen == null) return page;
        for (var id : chosen.dependencies) page.upstream.add(dependencyLabel(id));
        if (crafting != null) {
            page.batches = crafting.batches;
            page.blockers = new ArrayList<>(crafting.reasons);
        }
        RememberedStorage.Attachment attached = storage.attachment(parent);
        InventorySnapshots.Snapshot saved = attached == null ? storage.selected(inventoryGroup()) : null;
        if (attached != null) page.stock = attached.name
            + (attached.location == null ? "" : " · " + ContainerLocation.label(attached.location));
        else if (saved != null) page.stock = (storage.missing(saved) ? "Missing " : "Saved ") + saved.label
            + " · "
            + ContainerLocation.label(saved.location);
        return page;
    }

    private void drawMissingPane(int mouseX, int mouseY) {
        int left = listRight() + 4;
        drawRect(left, TOP - 22, width - 12, height - 34, 0xff172432);
        line("Overall missing inputs", left + 8, TOP - 16, width - left - 28, 0x67dbc4);
        missingScroll = Math.max(0, Math.min(missingScroll, Math.max(0, plan.missingMaterials.size() - missingRows())));
        if (plan.missingMaterials.isEmpty())
            line("No missing external inputs/tools", left + 8, TOP + 6, width - left - 28, 0xa9b7cb);
        for (int i = missingScroll; i < Math.min(plan.missingMaterials.size(), missingScroll + missingRows()); i++) {
            BookmarkItem item = plan.missingMaterials.get(i);
            int y = TOP + (i - missingScroll) * 32;
            icon(item.itemStack, left + 8, y + 4);
            // A fluid's amount gets a line of its own, as on the display: the pane is too narrow for both.
            boolean liquid = item.factor != 0 && liquid(item);
            int room = width - left - 48;
            line(
                liquid ? itemName(item.itemStack) : (item.factor == 0 ? "Reusable: " : "") + plain(item, item.amount),
                left + 30,
                y + (liquid ? 3 : 8),
                room,
                0xe9bd72);
            if (liquid) {
                String amount = FluidCells.amount(item.amount);
                // Never cut an amount short. The litres alone always fit.
                if (fontRendererObj.getStringWidth(amount) > room) amount = FluidCells.litres(item.amount);
                line(amount, left + 30, y + 14, room, 0xa9b7cb);
            }
        }
        line(
            "" + plan.missingMaterials.size() + " inputs / scroll this pane",
            left + 8,
            height - 48,
            width - left - 28,
            0xa9b7cb);
    }

    private boolean canCraftSelected() {
        return error == null && crafting != null && crafting.batches > 0 && !CraftingSession.running();
    }

    private boolean canCraftChain() {
        return error == null && chainSelection != null && chainSelection.next != null && !CraftingSession.running();
    }

    private void inspectChain(boolean refreshed) {
        chainPreview = null;
        chainSelection = null;
        if (error != null || mc.thePlayer == null) return;
        try {
            ItemStack[] inventory = refreshed ? previousInventory : availableInventory();
            WorklistPlan request = plan.chainRequest(selected == null ? null : selected.id, inventory);
            // The whole-group request has the same recipes and recorded stock as the freshly calculated view.
            List<WorklistPlan.Step> pending = refreshed && selected == null ? allSteps : request.calculate(inventory);
            chainPreview = new CraftingChain(request, pending);
            chainSelection = chainPreview.inspect(pending, step -> CraftingAvailability.inspect(parent, step));
        } catch (Throwable failure) {
            StackGuard.failed(null, failure);
            chainSelection = new CraftingChain.Selection();
            chainSelection.reasons.add(
                "Could not prepare the chain: " + failure.getClass()
                    .getSimpleName());
        }
    }

    @Override
    public void initGui() {
        storage.migrateGroup(inventoryGroup(), plan.snapshotKey());
        if (restore != null) {
            tab = restore.tab;
            readyOnly = restore.readyOnly;
            showMissing = restore.showMissing;
            missingScroll = restore.missingScroll;
            initialTab = false;
        }
        if (splitPane()) showMissing = false;
        refresh();
        if (restore != null && !restore.recipe.isEmpty()) {
            for (WorklistPlan.Step step : allSteps) if (restore.recipe.equals(
                step.id.toJsonObject()
                    .toString()))
                selected = step;
        }
        buttons();
        if (restore != null) {
            scroll = !restore.recipe.isEmpty() && selected == null ? 0 : restore.scroll;
            keyboardRow = !restore.recipe.isEmpty() && selected == null ? -1
                : Math.min(restore.keyboardRow, rowCount() - 1);
            restore = null;
            clampScroll();
        }
    }

    private void buttons() {
        crafting = selected != null && selected.crafting ? CraftingAvailability.inspect(parent, selected) : null;
        inspectChain(false);
        buttonList.clear();
        buttonList.add(new GuiButton(13, width - 230, 10, 56, 20, "Help [H]"));
        buttonList.add(new GuiButton(6, width - 170, 10, 96, 20, "Stock [C]"));
        buttonList.add(new GuiButton(0, width - 68, 10, 56, 20, "Close"));
        if (selected != null) {
            GuiButton view = new GuiButton(
                19,
                width - 330,
                10,
                96,
                20,
                picture() == null && ClientConfig.machineView ? "Text only"
                    : ClientConfig.machineView ? "Text view [V]" : "Machine view [V]");
            view.enabled = picture() != null || !ClientConfig.machineView;
            buttonList.add(view);
            int buttonWidth = Math.min(300, (width - 32) / 3);
            buttonList.add(new GuiButton(14, 12, 68, buttonWidth, 20, "Back to queue [Esc]"));
            GuiButton complete = new GuiButton(15, 16 + buttonWidth, 68, buttonWidth, 20, "Mark complete");
            complete.enabled = error == null && !CraftingSession.running();
            buttonList.add(complete);
            GuiButton reset = new GuiButton(16, 20 + buttonWidth * 2, 68, buttonWidth, 20, "Reset");
            reset.enabled = error == null && !CraftingSession.running();
            buttonList.add(reset);
            GuiButton recipe = new GuiButton(4, 12, 42, buttonWidth, 20, "NEI recipe [N]");
            recipe.enabled = selected.recipeAvailable;
            buttonList.add(recipe);
            if (selected.crafting) {
                GuiButton craft = new GuiButton(7, 16 + buttonWidth, 42, buttonWidth, 20, "Craft 1 batch [F]");
                craft.enabled = canCraftSelected();
                buttonList.add(craft);
            }
            GuiButton chain = new GuiButton(8, 20 + buttonWidth * 2, 42, buttonWidth, 20, "Craft chain [G]");
            chain.enabled = canCraftChain();
            buttonList.add(chain);
        } else {
            int machines = (int) allSteps.stream()
                .filter(step -> !step.crafting)
                .count();
            int crafts = allSteps.size() - machines;
            buttonList.add(new GuiButton(10, 12, 42, 86, 20, (tab == 0 ? "> " : "") + "Machines " + machines));
            buttonList.add(new GuiButton(11, 102, 42, 86, 20, (tab == 1 ? "> " : "") + "Crafting " + crafts));
            buttonList.add(new GuiButton(12, 192, 42, 50, 20, (tab == 2 ? "> " : "") + "All " + allSteps.size()));
            buttonList.add(
                new GuiButton(2, 246, 42, Math.min(94, width - 258), 20, readyOnly ? "Ready only" : "All statuses"));
            int queueWidth = Math.min(300, (listRight() - (splitPane() ? 28 : 32)) / (splitPane() ? 2 : 3));
            int groupLeft = splitPane() ? 12 : 16 + queueWidth;
            if (!splitPane())
                buttonList.add(new GuiButton(3, 12, 68, queueWidth, 20, showMissing ? "Work queue" : "Missing inputs"));
            GuiButton group = new GuiButton(
                8,
                groupLeft,
                68,
                queueWidth,
                20,
                queueWidth < 100 ? "Group [G]" : "Craft group [G]");
            group.enabled = canCraftChain();
            buttonList.add(group);
            buttonList.add(
                new GuiButton(
                    9,
                    groupLeft + queueWidth + 4,
                    68,
                    queueWidth,
                    20,
                    queueWidth < 110 ? "Choose [B]" : "Choose group [B]"));
        }
        RememberedStorage.Attachment attached = storage.attachment(parent);
        if (attached != null && attached.location != null) {
            GuiButton snapshot = new GuiButton(17, 12, 94, 78, 20, "Snapshot");
            snapshot.enabled = storage.ready(attached);
            buttonList.add(snapshot);
        }
        if (attached != null || storage.selected(inventoryGroup()) != null || !storage.store.snapshots.isEmpty())
            buttonList.add(
                new GuiButton(18, attached != null && attached.location != null ? 94 : 12, 94, 92, 20, "Snapshots"));
        explainSelection();
    }

    /** The picture already shows one run. These rows are only the totals for every remaining run. */
    private void quantify() {
        quantities.clear();
        byproducts.clear();
        if (selected == null) return;
        RecipeHandlerRef ref = StackGuard.read(null, () -> RecipeHandlerRef.of(selected.id), null);
        if (!selected.id.equals(described)) {
            described = selected.id;
            machineLines.clear();
            String power = ref == null ? null : DisplaySnapshot.power(ref);
            if (power != null) machineLines.add(power.replace(" · ", ", ") + " per run");
            if (ref != null) machineLines.addAll(DisplaySnapshot.requirements(ref));
        }
        java.util.Map<String, DisplaySnapshot.Yield> odds = ref == null ? java.util.Collections.emptyMap()
            : StackGuard.read(null, () -> DisplaySnapshot.yields(ref), java.util.Collections.emptyMap());
        quantities.add(
            new Quantity(
                null,
                "Totals for " + selected.runs
                    + (selected.runs == 1 ? " run / " : " runs / ")
                    + selected.readyRuns
                    + " ready",
                selected.readyRuns >= selected.runs ? 0x67dbc4 : 0xe9bd72));
        for (BookmarkItem input : selected.inputs) {
            if (VirtualInputs.isCircuitSetting(input)) quantities.add(
                new Quantity(
                    input,
                    "Circuit " + StackGuard.damage(input.itemStack) + " (machine setting, not consumed)",
                    0xa9b7cb));
            else {
                // The picture has no room for shortages. Each short input says so on its own row.
                long shortfall = 0;
                for (BookmarkItem missing : selected.unresolvedInputs)
                    if (WorklistPlan.matchesInput(input, missing)) shortfall += missing.amount;
                int color = shortfall > 0 ? 0xe9bd72 : 0xffffff;
                if (selected.reusableInputs.contains(input)) quantities.add(
                    new Quantity(
                        input,
                        "Not consumed: " + itemName(input.itemStack) + (shortfall > 0 ? " / missing" : ""),
                        shortfall > 0 ? color : 0xa9b7cb));
                else quantities.add(
                    new Quantity(
                        input,
                        "In: " + quantity(input, input.amount)
                            + (shortfall > 0 ? " / short " + (liquid(input) ? FluidCells.litres(shortfall) : shortfall)
                                : ""),
                        color));
            }
        }
        for (BookmarkItem output : selected.outputs) {
            DisplaySnapshot.Yield chance = odds
                .get(StackGuard.read(output.itemStack, () -> DisplaySnapshot.key(output.itemStack), ""));
            quantities.add(
                new Quantity(
                    output,
                    chance == null ? "Out: " + quantity(output, output.amount)
                        : chanced(
                            output.amount,
                            chance.chance(),
                            chance.each(),
                            itemName(output.itemStack),
                            liquid(output)),
                    0x67dbc4));
        }
        // The group tracks the outputs it was saved for. A run still makes the handler's other outputs.
        if (ref != null) for (DisplaySnapshot.Coproduct extra : StackGuard.read(
            null,
            () -> DisplaySnapshot.coproducts(ref, selected.outputs),
            new ArrayList<DisplaySnapshot.Coproduct>())) {
                long total = extra.amount * selected.runs;
                // The handler's fluid stack holds one run. The icon beside a total carries the total.
                ItemStack whole = extra.liquid ? FluidCells.sized(extra.stack, total) : extra.stack;
                BookmarkItem item = StackGuard.read(whole, () -> BookmarkItem.of(0, whole), null);
                if (item == null) continue;
                String name = itemName(extra.stack);
                Quantity row = new Quantity(
                    item,
                    extra.chance() < 10000 ? chanced(total, extra.chance(), extra.each(), name, extra.liquid)
                        : "Out: " + (extra.liquid ? FluidCells.row(total, name) : total + " x " + name),
                    0x67dbc4);
                quantities.add(row);
                byproducts.add(row);
            }
        if (!selected.unresolvedInputs.isEmpty()) quantities.add(
            new Quantity(
                null,
                "Short of " + selected.unresolvedInputs.size()
                    + (selected.unresolvedInputs.size() == 1 ? " input" : " inputs")
                    + ". V lists what is missing.",
                0xe9bd72));
    }

    /** An output that only sometimes appears: the amount to expect, in cells too for a fluid, and its chance. */
    static String chanced(long total, int chance, String name, boolean liquid) {
        return chanced(total, chance, 0, name, liquid);
    }

    /**
     * {@code each} is ten-thousandths of an item per run for an item in several slots, where the chance is only
     * the mean of the slots: six Flint slots give "3.88 per run", not "64.66% per run". A fluid reads as on the
     * display: "about 2,304 L Molten Plastic (7.2% of 32 kL, 50% per run)".
     */
    static String chanced(long total, int chance, long each, String name, boolean liquid) {
        if (liquid) {
            // In two parts, so a very large total cannot overflow.
            long portion = total / 10000 * chance + total % 10000 * chance / 10000;
            String row = FluidCells.row(portion, name),
                run = (each > 0 ? FluidCells.litres(each / 10000) : percent(chance)) + " per run)";
            return "Out: about "
                + (row.endsWith(")") ? row.substring(0, row.length() - 1) + ", " + run : row + " (" + run);
        }
        return "Out: about " + expected(total, chance)
            + " x "
            + name
            + " ("
            + (each > 0 ? decimal(each / 10000.0) : percent(chance))
            + " per run)";
    }

    /**
     * One decimal below ten, whole numbers above, halves away from zero. Whole-number arithmetic, as the display
     * uses: a double lands just under some exact halves, and the two screens then showed 0.4 and 0.5.
     */
    static String expected(long amount, int chance) {
        if (amount < 0 || amount > Long.MAX_VALUE / 10000 - 1)
            return Long.toString(Math.round(amount * (chance / 10000.0)));
        long parts = amount * chance;
        if (parts >= 100_000) return Long.toString((parts + 5000) / 10000);
        long tenths = (parts + 500) / 1000;
        return tenths % 10 == 0 ? Long.toString(tenths / 10) : tenths / 10 + "." + tenths % 10;
    }

    static String percent(int chance) {
        return decimal(chance / 100.0) + "%";
    }

    /** Two decimals at most, without trailing zeros. */
    static String decimal(double value) {
        return String.format(java.util.Locale.ROOT, "%.2f", value)
            .replaceAll("0+$", "")
            .replaceAll("\\.$", "");
    }

    /** NEI's own drawing of the selected recipe, or null to show the text rows. */
    private RecipePicture picture() {
        if (selected == null || error != null || !selected.recipeAvailable) return null;
        if (!selected.id.equals(pictured)) {
            pictured = selected.id;
            picture = RecipePicture.of(StackGuard.read(null, () -> RecipeHandlerRef.of(selected.id), null));
        }
        return picture != null && picture.usable() ? picture : null;
    }

    /** Lays out the picture at full size where it fits, with the totals below it or beside it. */
    private boolean machine() {
        RecipePicture shot = ClientConfig.machineView ? picture() : null;
        if (shot == null || fontRendererObj == null) return false;
        int left = 12, top = TOP, right = listRight() - 12, bottom = height - 34;
        if (right - left < 60 || bottom - top < 40) return false;
        float fit = Math.min(1f, Math.min((bottom - top) / (float) shot.height, (right - left) / (float) shot.width()));
        int rows = Math.min(3, quantities.size()) * QUANTITY_ROW;
        boolean beside = right - left - Math.round(shot.width() * fit) - 8 >= 130;
        if (!beside && bottom - top - Math.round(shot.height * fit) - 6 < rows)
            fit = Math.min(fit, (bottom - top - 6 - rows) / (float) shot.height);
        // Below half size the slots are too small to read. The text rows remain available.
        if (fit < 0.5f) return false;
        pictureScale = fit;
        pictureX = left;
        pictureY = top;
        int shownWidth = Math.round(shot.width() * fit), shownHeight = Math.round(shot.height * fit);
        if (bottom - top - shownHeight - 6 >= rows || !beside) {
            totalsLeft = left;
            totalsTop = top + shownHeight + 6;
        } else {
            totalsLeft = left + shownWidth + 8;
            totalsTop = top;
        }
        totalsRight = right;
        totalsBottom = bottom;
        return true;
    }

    private void drawMachine(int mouseX, int mouseY) {
        RecipePicture shot = picture;
        GL11.glPushMatrix();
        GL11.glTranslatef(pictureX, pictureY, 0);
        GL11.glScalef(pictureScale, pictureScale, 1);
        boolean drawn = shot
            .draw(0, 0, Math.round((mouseX - pictureX) / pictureScale), Math.round((mouseY - pictureY) / pictureScale));
        GL11.glPopMatrix();
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        RenderHelper.disableStandardItemLighting();
        GL11.glColor4f(1, 1, 1, 1);
        // A handler that failed is reported once. The next frame draws the text rows instead.
        if (!drawn) return;
        for (int index = scroll; index < Math.min(quantities.size(), scroll + visibleRows()); index++) {
            Quantity row = quantities.get(index);
            int y = totalsTop + (index - scroll) * QUANTITY_ROW;
            boolean hovered = index == keyboardRow || (row.item != null && mouseX >= totalsLeft
                && mouseX < totalsRight
                && mouseY >= y
                && mouseY < y + QUANTITY_ROW - 2);
            drawRect(totalsLeft, y, totalsRight, y + QUANTITY_ROW - 2, hovered ? 0xff293b52 : 0xff202d40);
            if (row.item != null) icon(row.item.itemStack, totalsLeft + 2, y + 1);
            line(row.text, totalsLeft + (row.item == null ? 6 : 22), y + 5, totalsRight - totalsLeft - 28, row.color);
        }
    }

    private PositionedStack slotAt(int x, int y) {
        return machine()
            ? picture.slotAt(Math.round((x - pictureX) / pictureScale), Math.round((y - pictureY) / pictureScale))
            : null;
    }

    private Quantity quantityAt(int x, int y) {
        if (!machine() || x < totalsLeft || x >= totalsRight || y < totalsTop) return null;
        int index = scroll + (y - totalsTop) / QUANTITY_ROW;
        return index < Math.min(quantities.size(), scroll + visibleRows()) ? quantities.get(index) : null;
    }

    private void explainSelection() {
        explanations.clear();
        quantify();
        if (selected == null) return;
        if (!selected.recipeAvailable) explanations
            .add("Recipe unavailable in NEI. Choose the recipe again in your bookmarks and reopen this group.");
        if (!selected.crafting) {
            explanations
                .add("Run this recipe in the machine shown in NEI. Machine tier, power and contents are not scanned.");
            if (selected.inputs.stream()
                .anyMatch(VirtualInputs::isCircuitSetting))
                explanations.add(
                    "The circuit is a virtual setting and always available. Set the shown configuration in the machine's ghost circuit slot; no inventory circuit is needed.");
            if (selected.readyRuns == 0) {
                java.util.Map<String, BookmarkItem> inputs = new java.util.LinkedHashMap<>();
                java.util.Map<String, Long> counts = new java.util.LinkedHashMap<>();
                for (BookmarkItem input : selected.inputs) {
                    if (VirtualInputs.isCircuitSetting(input)) continue;
                    String key = WorklistPlan.outputKey(input);
                    inputs.putIfAbsent(key, input);
                    counts.put(key, Math.addExact(counts.getOrDefault(key, 0L), Math.max(1, input.factor)));
                }
                boolean named = false;
                for (java.util.Map.Entry<String, BookmarkItem> entry : inputs.entrySet()) {
                    BookmarkItem input = entry.getValue();
                    long available = 0;
                    for (ItemStack stack : availableInventory())
                        if (stack != null && WorklistPlan.matchesInput(input, BookmarkItem.of(0, stack)))
                            available += BookmarkItem.of(0, stack).amount;
                    long missing = counts.get(entry.getKey()) - available;
                    if (missing > 0) {
                        explanations.add(
                            "Need " + (liquid(input) ? FluidCells.litres(missing) : missing)
                                + " more "
                                + itemName(input.itemStack)
                                + (input.factor == 0 ? " (reusable tool)." : " for one machine run."));
                        named = true;
                    }
                }
                if (!named) explanations.add(
                    "The physical inputs overlap or do not match this recipe. Check its input choices and tool settings in NEI.");
            }
        }
        if (selected.crafting) {
            crafting = CraftingAvailability.inspect(parent, selected);
            if (crafting.reasons.isEmpty()) {
                StringBuilder preview = new StringBuilder("Ready now for this recipe: ").append(crafting.batches)
                    .append(" batches");
                for (BookmarkItem output : selected.outputs) preview.append(" / ")
                    .append(crafting.batches * output.factor)
                    .append(" x ")
                    .append(itemName(output.itemStack));
                explanations.add(preview.toString());
                explanations.add(crafting.limit);
            } else explanations.addAll(crafting.reasons);
        }
        for (BookmarkItem input : selected.unresolvedInputs) {
            String prefix = selected.readyRuns > 0 ? "To finish all runs, supply " : "Missing ";
            String guidance;
            if (selected.inputsWithUnlinkedProducer.contains(input)) {
                guidance = "NEI left its recipe unlinked. Provide this input to continue.";
            } else if (!codechicken.nei.NEIClientConfig.favoritesEnabled()) {
                guidance = "No linked recipe. Supply this input or enable NEI favorites and save the recipe tree again.";
            } else if (input.permutations.values()
                .stream()
                .anyMatch(codechicken.nei.FavoriteRecipes::contains)) {
                    guidance = "The favorite is not linked here. Save the NEI recipe tree again and reopen the group.";
                } else {
                    guidance = "No NEI favorite selected. Supply this input or favorite its recipe and save the tree again.";
                }
            explanations.add(prefix + quantity(input, input.amount) + ". " + guidance);
        }
        if (chainSelection != null) {
            explanations.add(
                "Craft chain includes this recipe and its selected upstream dependencies; machines remain manual.");
            if (chainSelection.next != null) explanations.add(
                "Chain: " + chainSelection.remainingRecipes
                    + " recipe operations remaining. Next: "
                    + CraftingChain.name(chainSelection.next)
                    + " / up to "
                    + chainSelection.batches
                    + " batches, then continue with the next ready recipe.");
            else explanations.addAll(chainSelection.reasons);
        }
    }

    void recordCraftedInventory(ItemStack[] before, ItemStack[] after, WorklistPlan request) {
        plan.recordCraftedInventory(before, after);
        if (request != plan) request.recordCraftedInventory(before, after);
    }

    private void refresh() {
        try {
            if (mc.thePlayer == null) return;
            ItemStack[] inventory = availableInventory();
            List<WorklistPlan.Step> all = plan.calculate(inventory);
            if (selected != null) {
                WorklistPlan.Step replacement = null;
                for (WorklistPlan.Step step : all) if (step.id.equals(selected.id)) replacement = step;
                selected = replacement;
            }
            allSteps = all;
            if (initialTab) {
                if (!all.isEmpty() && all.stream()
                    .allMatch(step -> step.crafting)) tab = 1;
                initialTab = false;
            }
            steps = new ArrayList<>(all);
            if (tab == 0) steps.removeIf(step -> step.crafting);
            if (tab == 1) steps.removeIf(step -> !step.crafting);
            if (readyOnly) steps.removeIf(step -> step.readyRuns == 0);
            WorklistOrder.sortMachineRows(steps);
            previousInventory = inventory;
            error = null;
            crafting = selected != null && selected.crafting ? CraftingAvailability.inspect(parent, selected) : null;
            explainSelection();
            clampScroll();
        } catch (Throwable exception) {
            StackGuard.failed(null, exception);
            error = "Could not calculate this group: " + exception.getClass()
                .getSimpleName() + ": " + StackGuard.message(exception);
        }
    }

    private String inventoryGroup() {
        if (inventoryGroup == null) inventoryGroup = plan.storageKey();
        return inventoryGroup;
    }

    ItemStack[] availableInventory() {
        return storage.accounting(parent, inventoryGroup(), plan);
    }

    private boolean inventoryChanged() {
        ItemStack[] items = availableInventory();
        if (previousInventory == null || items.length != previousInventory.length) return true;
        for (int i = 0; i < items.length; i++) if (!StackGuard.equal(items[i], previousInventory[i])) return true;
        return false;
    }

    private int rowHeight() {
        if (machine()) return QUANTITY_ROW;
        if (selected != null) {
            int result = 32;
            for (String note : explanations) result = Math.max(
                result,
                fontRendererObj.listFormattedStringToWidth(note, Math.max(1, listRight() - 40))
                    .size() * fontRendererObj.FONT_HEIGHT + 8);
            for (String note : selected.notes) result = Math.max(
                result,
                fontRendererObj.listFormattedStringToWidth(note, Math.max(1, listRight() - 40))
                    .size() * fontRendererObj.FONT_HEIGHT + 8);
            return result;
        }
        return selected == null && !showMissing ? ROW : 32;
    }

    private int visibleRows() {
        if (machine()) return Math.max(1, (totalsBottom - totalsTop) / QUANTITY_ROW);
        return Math.max(1, (height - TOP - 30) / rowHeight());
    }

    private int rowCount() {
        if (machine()) return quantities.size();
        if (selected != null) return explanations.size() + machineLines.size()
            + selected.outputs.size()
            + byproducts.size()
            + selected.inputs.size()
            + selected.dependencies.size()
            + selected.notes.size();
        return showMissing ? plan.missingMaterials.size() : steps.size();
    }

    private void clampScroll() {
        scroll = Math.max(0, Math.min(scroll, Math.max(0, rowCount() - visibleRows())));
    }

    @Override
    public void updateScreen() {
        if (mc.thePlayer == null || mc.thePlayer.isDead || mc.thePlayer.getHealth() <= 0) {
            // Let Minecraft select its death/disconnection screen rather than retaining
            // a worklist (or restoring an inventory screen) for a dead player.
            mc.displayGuiScreen(null);
            return;
        }
        if (ClientConfig.machineView && picture() != null) picture.tick();
        if (++ticks % 10 == 0 && mc.thePlayer != null) {
            if (inventoryChanged()) refresh();
            crafting = selected != null && selected.crafting ? CraftingAvailability.inspect(parent, selected) : null;
            buttons();
        }
    }

    private void line(String text, int x, int y, int maximumWidth, int color) {
        fontRendererObj.drawString(fontRendererObj.trimStringToWidth(text, Math.max(0, maximumWidth)), x, y, color);
    }

    private String plain(BookmarkItem item, long count) {
        return (liquid(item) ? FluidCells.litres(count) + " " : count + " x ") + itemName(item.itemStack);
    }

    /** A total, with a fluid counted in the chosen cell. */
    private String quantity(BookmarkItem item, long count) {
        return liquid(item) ? FluidCells.row(count, itemName(item.itemStack)) : plain(item, count);
    }

    /** Text rows, top to bottom: explanations, machine, outputs, by-products, inputs, upstream, notes. */
    private BookmarkItem detailItem(int index) {
        index -= explanations.size() + machineLines.size();
        if (index < 0) return null;
        if (index < selected.outputs.size()) return selected.outputs.get(index);
        index -= selected.outputs.size();
        if (index < byproducts.size()) return byproducts.get(index).item;
        index -= byproducts.size();
        return index < selected.inputs.size() ? selected.inputs.get(index) : null;
    }

    static boolean liquid(BookmarkItem item) {
        return StackGuard.read(item.itemStack, () -> StackInfo.getFluid(item.itemStack), null) != null;
    }

    private void icon(ItemStack source, int x, int y) {
        ItemStack stack = StackGuard.copy(source);
        if (stack == null) return;
        stack.stackSize = 1;
        GL11.glPushMatrix();
        try {
            RenderHelper.enableGUIStandardItemLighting();
            ICONS.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), stack, x, y);
        } catch (Throwable failure) {
            StackGuard.failed(stack, failure);
        } finally {
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glPopMatrix();
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        // Empty lists must establish the same render state as lists containing item icons.
        // Otherwise depth left by the previous GUI can hide updated controls and text.
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        RenderHelper.disableStandardItemLighting();
        drawRect(0, 0, width, height, 0xf5101723);
        line(
            selected == null ? "WORKLIST" : selected.machine,
            14,
            14,
            width - (selected == null ? 246 : 346),
            0x67dbc4);
        String subtitle = selected == null
            ? (plan.groupId == -1 ? "Example: 8 crafting tables" : "NEI group " + plan.groupId) + " / "
                + CraftingInventory.context(parent)
                + (plan.progressWarning != null ? " / Check manual progress"
                    : plan.completed.isEmpty() ? "" : " + manual completion")
            : selected.runs + " runs remaining / " + selected.readyRuns + " ready in this plan";
        line(subtitle, 14, 32, width - 28, 0xa9b7cb);
        RememberedStorage.Attachment attached = storage.attachment(parent);
        InventorySnapshots.Snapshot remembered = attached == null ? storage.selected(inventoryGroup()) : null;
        if (attached != null) {
            String state = storage.warning != null ? storage.warning : snapshotFeedback;
            if (state == null) state = attached.location == null ? "Live: " + attached.name
                : storage.ready(attached)
                    ? "Live: " + attached.name + " / " + ContainerLocation.label(attached.location)
                    : "Waiting for container contents...";
            line(state, 14, 118, listRight() - 28, 0x67dbc4);
        } else if (remembered != null) {
            String state = storage.missing(remembered) ? "Saved container missing: " : "Remembered: ";
            line(
                state + remembered.label
                    + " / "
                    + ContainerLocation.label(remembered.location)
                    + " / "
                    + SnapshotScreen.age(remembered.seen),
                14,
                118,
                listRight() - 28,
                0xe9bd72);
        }
        boolean machine = machine();
        if (error != null) fontRendererObj.drawSplitString(error, 14, TOP, width - 28, 0xff8989);
        else if (machine) drawMachine(mouseX, mouseY);
        else if (rowCount() == 0) line(
            showMissing ? "No missing external inputs or tools in this chain."
                : allSteps.isEmpty() ? "No work remains. C: review available stock records."
                    : readyOnly ? "Nothing ready here. R: all statuses; M: missing inputs."
                        : "No recipes in this tab. Press 3 to show all remaining work.",
            14,
            TOP,
            width - 28,
            0x67dbc4);
        else for (int index = scroll; index < Math.min(rowCount(), scroll + visibleRows()); index++) {
            int y = TOP + (index - scroll) * rowHeight();
            boolean hovered = index == keyboardRow
                || (mouseX >= 12 && mouseX < listRight() - 12 && mouseY >= y && mouseY < y + rowHeight() - 4);
            drawRect(12, y, listRight() - 12, y + rowHeight() - 4, hovered ? 0xff293b52 : 0xff202d40);
            if (selected != null) drawDetail(index, y);
            else if (showMissing) {
                BookmarkItem item = plan.missingMaterials.get(index);
                drawMaterial(item, item.factor == 0 ? "Reusable missing: " : "Missing: ", y, 0xe9bd72);
            } else drawStep(steps.get(index), y);
        }
        if (error == null && machine && rowCount() > visibleRows()) line(
            "Totals " + (scroll + 1)
                + "-"
                + Math.min(rowCount(), scroll + visibleRows())
                + " of "
                + rowCount()
                + " / scroll",
            14,
            height - 30,
            width - 28,
            0xa9b7cb);
        else if (error == null && rowCount() > visibleRows()) {
            int track = visibleRows() * rowHeight() - 4;
            int thumb = Math.max(8, track * visibleRows() / rowCount());
            int offset = (track - thumb) * scroll / (rowCount() - visibleRows());
            drawRect(listRight() - 8, TOP, listRight() - 4, TOP + track, 0xff202d40);
            drawRect(listRight() - 8, TOP + offset, listRight() - 4, TOP + offset + thumb, 0xff67dbc4);
            line(
                "Rows " + (scroll + 1)
                    + "-"
                    + Math.min(rowCount(), scroll + visibleRows())
                    + " of "
                    + rowCount()
                    + " / scroll for more",
                14,
                height - 30,
                width - 28,
                0xa9b7cb);
        }
        line(
            selected == null ? "H: help; G: group; C: stock; Arrows + Enter: recipe."
                : machine ? "V: text rows; H: help; N: NEI; G: chain; Esc: back."
                    : selected.crafting ? "H: help; F: one; G: chain; B: why; Esc: back."
                        : "H: help; N: NEI; B: why; C: stock; Enter: upstream.",
            14,
            height - 18,
            width - 28,
            0xa9b7cb);
        if (splitPane()) drawMissingPane(mouseX, mouseY);
        super.drawScreen(mouseX, mouseY, partialTicks);
        drawItemTooltip(mouseX, mouseY);
    }

    private void drawItemTooltip(int x, int y) {
        PositionedStack slot = slotAt(x, y);
        if (slot != null && slot.item != null) {
            try {
                // The handler adds what only it knows, such as an output chance or "not consumed".
                codechicken.lib.gui.GuiDraw
                    .drawMultilineTip(fontRendererObj, x + 12, y - 12, picture.tooltip(slot.item));
            } catch (Throwable failure) {
                StackGuard.failed(slot.item, failure);
                renderToolTip(slot.item, x, y);
            }
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            RenderHelper.disableStandardItemLighting();
            return;
        }
        BookmarkItem item = itemAt(x, y);
        if (item != null) renderToolTip(item.itemStack, x, y);
    }

    private BookmarkItem itemAt(int x, int y) {
        if (error == null && splitPane()
            && x >= listRight() + 4
            && x < width - 12
            && y >= TOP
            && y < TOP + missingRows() * 32) {
            int index = missingScroll + (y - TOP) / 32;
            return index < plan.missingMaterials.size() ? plan.missingMaterials.get(index) : null;
        }
        if (machine()) {
            Quantity row = error == null ? quantityAt(x, y) : null;
            return row == null ? null : row.item;
        }
        if (error != null || x < 12 || x >= listRight() - 12 || y < TOP || y >= TOP + visibleRows() * rowHeight())
            return null;
        int index = scroll + (y - TOP) / rowHeight();
        if (index >= rowCount()) return null;
        BookmarkItem item = null;
        if (selected != null) item = detailItem(index);
        else if (showMissing) item = plan.missingMaterials.get(index);
        else if (x < 38) item = steps.get(index).outputs.get(0);
        return item;
    }

    private void drawStep(WorklistPlan.Step step, int y) {
        icon(step.outputs.get(0).itemStack, 18, y + 6);
        line(step.machine + " / " + step.runs + " runs", 40, y + 6, listRight() - 60, 0xffffff);
        StringBuilder output = new StringBuilder();
        for (BookmarkItem item : step.outputs) {
            if (output.length() > 0) output.append(", ");
            output.append(quantity(item, item.amount));
        }
        int statusColor = step.recipeAvailable && step.readyRuns > 0 ? 0x67dbc4 : 0xe9bd72;
        line(output.toString(), 40, y + 20, listRight() - 60, statusColor);
        String status = !step.recipeAvailable ? "Recipe unavailable in NEI"
            : step.readyRuns > 0 ? "READY: " + step.readyRuns + " runs"
                : !step.unresolvedInputs.isEmpty() ? "WAITING: missing inputs with no linked recipe"
                    : "WAITING: " + step.dependencies.size() + " upstream steps / check inputs";
        if (!step.notes.isEmpty()) status += " / check recipe notes";
        line(status, 18, y + 39, listRight() - 40, statusColor);
    }

    private void drawMaterial(BookmarkItem item, String prefix, int y, int color) {
        icon(item.itemStack, 18, y + 5);
        line(prefix + quantity(item, item.amount), 40, y + 9, listRight() - 60, color);
    }

    private void drawDetail(int index, int y) {
        if (index < explanations.size()) {
            fontRendererObj.drawSplitString(explanations.get(index), 18, y + 5, listRight() - 40, 0xe9bd72);
            return;
        }
        index -= explanations.size();
        if (index < machineLines.size()) {
            line(machineLines.get(index), 18, y + 9, listRight() - 40, 0xffffff);
            return;
        }
        index -= machineLines.size();
        if (index >= selected.outputs.size()) {
            int extra = index - selected.outputs.size();
            if (extra < byproducts.size()) {
                Quantity row = byproducts.get(extra);
                icon(row.item.itemStack, 18, y + 5);
                line(row.text, 40, y + 9, listRight() - 60, row.color);
                return;
            }
            index -= byproducts.size();
        }
        if (index < selected.outputs.size()) drawMaterial(selected.outputs.get(index), "Produces: ", y, 0x67dbc4);
        else if (index < selected.outputs.size() + selected.inputs.size()) {
            BookmarkItem item = selected.inputs.get(index - selected.outputs.size());
            if (VirtualInputs.isCircuitSetting(item)) {
                icon(item.itemStack, 18, y + 5);
                line(
                    "Virtual circuit: configuration " + StackGuard.damage(item.itemStack) + " (always available)",
                    40,
                    y + 9,
                    listRight() - 60,
                    0x67dbc4);
            } else if (selected.reusableInputs.contains(item)) {
                icon(item.itemStack, 18, y + 5);
                line("Reusable: " + itemName(item.itemStack), 40, y + 9, listRight() - 60, 0xe9bd72);
            } else drawMaterial(item, "Input: ", y, 0xffffff);
        } else if (index < selected.outputs.size() + selected.inputs.size() + selected.dependencies.size()) {
            int dependency = index - selected.outputs.size() - selected.inputs.size();
            line(
                "Upstream: " + dependencyLabel(selected.dependencies.get(dependency)),
                18,
                y + 9,
                listRight() - 40,
                0xa9b7cb);
        } else {
            int note = index - selected.outputs.size() - selected.inputs.size() - selected.dependencies.size();
            fontRendererObj.drawSplitString(selected.notes.get(note), 18, y + 3, listRight() - 40, 0xe9bd72);
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 17 || button.id == 18) {
            RememberedStorage.Attachment attached = storage.attachment(parent);
            InventorySnapshots.Snapshot selected = storage.selected(inventoryGroup());
            if (button.id == 17 && storage.ready(attached)) {
                storage.store.capture(attached.snapshot(), inventoryGroup());
                snapshotFeedback = storage.save() ? "Snapshot captured: " + attached.name : null;
                buttons();
            } else if (button.id == 18) {
                String location = attached != null && storage.store.snapshots.containsKey(attached.location)
                    ? attached.location
                    : selected == null ? null : selected.location;
                mc.displayGuiScreen(new SnapshotScreen(this, location));
            }
            return;
        }
        if (button.id == 15 || button.id == 16) {
            if (CraftingSession.running()) return;
            refresh();
            if (selected != null && error == null) {
                try {
                    plan.setRecipeCompleted(selected, availableInventory(), button.id == 15);
                    refresh();
                } catch (Throwable failure) {
                    StackGuard.failed(null, failure);
                    error = "Could not update progress: " + StackGuard.message(failure);
                }
            }
            buttons();
            return;
        }
        if (button.id == 13) {
            mc.displayGuiScreen(new HelpScreen(this));
            return;
        }
        if (button.id == 19) {
            ClientConfig.setMachineView(!ClientConfig.machineView);
            scroll = 0;
            keyboardRow = -1;
            buttons();
            return;
        }
        if (button.id == 8) {
            // Preserve the detail's scope if a last-moment inventory change completes its target.
            codechicken.nei.recipe.Recipe.RecipeId target = selected == null ? null : selected.id;
            refresh();
            if (target != null && selected == null) {
                mc.displayGuiScreen(
                    new InformationScreen(
                        this,
                        "Crafting result",
                        java.util.Collections.singletonList("No work remains for the selected recipe.")));
                return;
            }
            inspectChain(true);
            if (canCraftChain()) CraftingSession
                .startChain(this, (net.minecraft.client.gui.inventory.GuiContainer) parent, chainPreview);
            else mc.displayGuiScreen(
                new InformationScreen(
                    this,
                    "Why chain crafting is unavailable",
                    chainSelection == null
                        ? java.util.Collections.singletonList(error == null ? "No chain is available." : error)
                        : chainSelection.reasons.isEmpty()
                            ? java.util.Collections.singletonList("No crafting work remains in this request.")
                            : chainSelection.reasons));
            return;
        }
        if (button.id == 7) {
            refresh();
            if (canCraftSelected()) {
                CraftingSession
                    .start(this, (net.minecraft.client.gui.inventory.GuiContainer) parent, plan, selected.id, 1);
            } else mc.displayGuiScreen(
                new InformationScreen(
                    this,
                    "Why crafting is unavailable",
                    crafting == null
                        ? java.util.Collections.singletonList(
                            error == null ? "No remaining crafting recipe is selected." : error)
                        : crafting.reasons));
            return;
        }
        if (button.id == 9) {
            mc.displayGuiScreen(new GroupScreen(parent));
            return;
        }
        if (button.id >= 10 && button.id <= 12) {
            tab = button.id - 10;
            showMissing = false;
        }
        if (button.id == 6) {
            mc.displayGuiScreen(new ProgressScreen(this, plan, selected == null ? null : selected.outputs.get(0)));
            return;
        }
        if (button.id == 0) {
            closeWorklist();
            return;
        }
        if (button.id == 14) {
            selected = null;
            keyboardRow = -1;
        }
        if (button.id == 2) {
            readyOnly = !readyOnly;
            showMissing = false;
        }
        if (button.id == 3) showMissing = !showMissing;
        if (button.id == 4 && selected != null) {
            if (!selected.recipeAvailable) {
                mc.displayGuiScreen(
                    new InformationScreen(
                        this,
                        "Recipe unavailable",
                        java.util.Collections.singletonList(
                            "Choose this recipe again in NEI, then reopen the group. The saved recipe no longer resolves in the current pack.")));
                return;
            }
            openRecipe("recipeId", StackGuard.read(null, selected.id::getResult, null), selected.id);
            return;
        }
        scroll = 0;
        refresh();
        buttons();
    }

    @Override
    protected void mouseClicked(int x, int y, int button) {
        super.mouseClicked(x, y, button);
        if (button != 0 || mc.currentScreen != this) return;
        PositionedStack slot = slotAt(x, y);
        if (slot != null && slot.item != null) {
            openItemRecipe(slot.item);
            return;
        }
        // Queue rows already open the selected plan recipe. Other item rows browse NEI.
        if (selected != null || showMissing || x >= listRight()) {
            BookmarkItem item = itemAt(x, y);
            if (item != null) {
                openItemRecipe(item.itemStack);
                return;
            }
        }
        if (machine()) return;
        if (selected != null && y >= TOP && y < TOP + visibleRows() * rowHeight() && x >= 12 && x < listRight() - 12) {
            keyboardRow = scroll + (y - TOP) / rowHeight();
            openDependency(keyboardRow);
            return;
        }
        if (button != 0 || selected != null
            || showMissing
            || x < 12
            || x >= listRight() - 12
            || y < TOP
            || y >= TOP + visibleRows() * rowHeight()) return;
        int index = scroll + (y - TOP) / rowHeight();
        if (index < steps.size()) {
            selected = steps.get(index);
            choices++;
            scroll = 0;
            keyboardRow = -1;
            focusedButton = -1;
            buttons();
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int delta = Mouse.getEventDWheel();
        if (delta != 0 && splitPane() && Mouse.getEventX() * width / mc.displayWidth >= listRight()) {
            missingScroll = Math.max(
                0,
                Math.min(
                    missingScroll + (delta < 0 ? 1 : -1),
                    Math.max(0, plan.missingMaterials.size() - missingRows())));
            return;
        }
        if (delta != 0) {
            scroll += delta < 0 ? 1 : -1;
            clampScroll();
        }
    }

    @Override
    protected void keyTyped(char character, int key) {
        if (focusKey(key)) return;
        if (key == org.lwjgl.input.Keyboard.KEY_H) {
            mc.displayGuiScreen(new HelpScreen(this));
            return;
        }
        if (key == org.lwjgl.input.Keyboard.KEY_B) {
            if (selected != null)
                mc.displayGuiScreen(new InformationScreen(this, "Recipe status", new ArrayList<>(explanations)));
            else mc.displayGuiScreen(new GroupScreen(parent));
            return;
        }
        if (key == org.lwjgl.input.Keyboard.KEY_V && selected != null) {
            if (!org.lwjgl.input.Keyboard.isRepeatEvent()) actionPerformed(new GuiButton(19, 0, 0, ""));
            return;
        }
        if (key == org.lwjgl.input.Keyboard.KEY_I) {
            showItemInformation();
            return;
        }
        if (key >= org.lwjgl.input.Keyboard.KEY_1 && key <= org.lwjgl.input.Keyboard.KEY_3) {
            selected = null;
            keyboardRow = -1;
            actionPerformed(new GuiButton(10 + key - org.lwjgl.input.Keyboard.KEY_1, 0, 0, ""));
            return;
        }
        if (key == org.lwjgl.input.Keyboard.KEY_UP || key == org.lwjgl.input.Keyboard.KEY_DOWN) {
            focusedButton = -1;
            int direction = key == org.lwjgl.input.Keyboard.KEY_DOWN ? 1 : -1;
            if (rowCount() > 0) {
                keyboardRow = Math.max(0, Math.min(rowCount() - 1, keyboardRow < 0 ? scroll : keyboardRow + direction));
                if (keyboardRow < scroll) scroll = keyboardRow;
                if (keyboardRow >= scroll + visibleRows()) scroll = keyboardRow - visibleRows() + 1;
            } else {
                scroll += direction;
                clampScroll();
            }
            return;
        }
        if (key == org.lwjgl.input.Keyboard.KEY_RETURN && selected != null) {
            if (!machine()) openDependency(keyboardRow < 0 ? scroll : keyboardRow);
            return;
        }
        if (key == org.lwjgl.input.Keyboard.KEY_RETURN && selected == null && !showMissing && !steps.isEmpty()) {
            selected = steps.get(Math.max(0, Math.min(steps.size() - 1, keyboardRow < 0 ? scroll : keyboardRow)));
            choices++;
            scroll = 0;
            keyboardRow = -1;
            buttons();
            return;
        }
        if ((key == org.lwjgl.input.Keyboard.KEY_F && selected != null || key == org.lwjgl.input.Keyboard.KEY_G)
            && !org.lwjgl.input.Keyboard.isRepeatEvent()) {
            actionPerformed(new GuiButton(key == org.lwjgl.input.Keyboard.KEY_F ? 7 : 8, 0, 0, ""));
            return;
        }
        if (key == org.lwjgl.input.Keyboard.KEY_N && selected != null) {
            actionPerformed(new GuiButton(4, 0, 0, ""));
            return;
        }
        if (key == org.lwjgl.input.Keyboard.KEY_R && selected == null) {
            actionPerformed(new GuiButton(2, 0, 0, ""));
            return;
        }
        if (key == org.lwjgl.input.Keyboard.KEY_M && selected == null) {
            if (splitPane()) {
                List<String> missing = new ArrayList<>();
                for (BookmarkItem item : plan.missingMaterials) missing.add(quantity(item, item.amount));
                if (missing.isEmpty()) missing.add("No missing external inputs or tools.");
                mc.displayGuiScreen(new InformationScreen(this, "Overall missing inputs", missing, true));
            } else actionPerformed(new GuiButton(3, 0, 0, ""));
            return;
        }
        if (key == org.lwjgl.input.Keyboard.KEY_C) {
            mc.displayGuiScreen(new ProgressScreen(this, plan, selected == null ? null : selected.outputs.get(0)));
            return;
        }
        if (key == 1) {
            if (selected == null) returnTo(parent);
            else {
                selected = null;
                scroll = 0;
                buttons();
            }
        }
    }

    private WorklistPlan.Step dependency(codechicken.nei.recipe.Recipe.RecipeId id) {
        for (WorklistPlan.Step step : allSteps) if (step.id.equals(id)) return step;
        return null;
    }

    private String dependencyLabel(codechicken.nei.recipe.Recipe.RecipeId id) {
        WorklistPlan.Step step = dependency(id);
        return step == null ? itemName(StackGuard.read(null, id::getResult, null))
            : step.machine + " / " + itemName(step.outputs.get(0).itemStack);
    }

    private void openDependency(int row) {
        if (selected == null) return;
        int index = row - explanations
            .size() - machineLines.size() - selected.outputs.size() - byproducts.size() - selected.inputs.size();
        if (index < 0 || index >= selected.dependencies.size()) return;
        WorklistPlan.Step next = dependency(selected.dependencies.get(index));
        if (next != null) {
            selected = next;
            choices++;
            scroll = 0;
            keyboardRow = -1;
            refresh();
            buttons();
        }
    }

    private void showItemInformation() {
        int index = keyboardRow < 0 ? scroll : keyboardRow;
        BookmarkItem item = null;
        if (machine()) item = index < quantities.size() ? quantities.get(index).item : null;
        else if (selected != null) item = detailItem(index);
        else if (showMissing && index < plan.missingMaterials.size()) item = plan.missingMaterials.get(index);
        else if (!showMissing && index < steps.size()) item = steps.get(index).outputs.get(0);
        if (item != null)
            mc.displayGuiScreen(new InformationScreen(this, "Item information", itemInformation(item.itemStack)));
        else if (selected != null)
            mc.displayGuiScreen(new InformationScreen(this, "Recipe status", new ArrayList<>(explanations)));
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
