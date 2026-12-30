package com.benbernard.machineworklist;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import codechicken.nei.PositionedStack;
import codechicken.nei.bookmark.BookmarkItem;
import codechicken.nei.guihook.GuiContainerManager;
import codechicken.nei.guihook.IContainerTooltipHandler;
import codechicken.nei.recipe.GuiRecipe;
import codechicken.nei.recipe.IRecipeHandler;
import codechicken.nei.recipe.RecipeHandlerRef;
import codechicken.nei.recipe.StackInfo;
import codechicken.nei.recipe.TemplateRecipeHandler;

/** No GUI, world, handler, or mutable game stacks cross the thread boundary. */
final class DisplaySnapshot {

    final String kind;
    final String title;
    String tab;
    int index, total;
    long runs, ready;
    final List<String> lines = new ArrayList<>();
    final Map<String, Detail> items = new LinkedHashMap<>();
    final List<Row> inputs = new ArrayList<>(), outputs = new ArrayList<>(), missing = new ArrayList<>();
    final List<Operation> operations = new ArrayList<>();
    // A group recipe keeps its item details in the page that lists it, so the page sends each item once.
    private transient DisplaySnapshot owner;
    // The handler page behind a group recipe, for the picture drawn after the page is sent.
    private transient RecipeHandlerRef ref;

    DisplaySnapshot(String kind, String title) {
        this.kind = kind;
        this.title = title;
    }

    /**
     * What the pages of one open group asked NEI and the handlers: item tooltips and each recipe's own facts. A
     * stock change alters amounts and never these, so the next page of the same view takes them from here and is
     * the page a full rebuild gives. Client thread only. It holds what the last finished page and the one being
     * built used, and nothing older.
     */
    static final class Parts {

        private Map<Asked, Detail> details = new java.util.HashMap<>(), earlier = java.util.Collections.emptyMap();
        private final Map<Object, Known> recipes = new java.util.HashMap<>();
        /** Tooltips taken from the last page and tooltips asked for: for the page under way, then the last one. */
        private int kept, asked;
        int lastKept, lastAsked;

        /** A page is finished: what it did not use is dropped. */
        void finished() {
            earlier = details;
            details = new java.util.HashMap<>();
            lastKept = kept;
            lastAsked = asked;
            kept = asked = 0;
        }

        private Detail detail(Asked question, java.util.function.Supplier<Detail> answer) {
            Detail found = details.get(question);
            if (found != null) {
                kept++;
                return found;
            }
            found = earlier.get(question);
            if (found == null) {
                found = answer.get();
                asked++;
            } else kept++;
            details.put(question, found);
            return found;
        }

        private Known recipe(WorklistPlan.Step step) {
            // A group has a fixed set of recipes, so this holds one entry for each at most.
            return recipes.computeIfAbsent(step.id, unseen -> new Known());
        }
    }

    /**
     * A tooltip can depend on the stack's count, which NEI writes out for a large one, and on the handler page
     * when the group was opened from NEI. The same question always has the same answer.
     */
    private static final class Asked {

        private final String key;
        private final int count, index;
        private final Object handler;
        // NEI's tooltip handlers and the recipe handler's own lines are only asked with a screen.
        private final boolean screen;

        Asked(String key, ItemStack stack, RecipeHandlerRef ref, boolean screen) {
            this.key = key;
            this.screen = screen;
            count = stack.stackSize;
            handler = ref == null ? null : ref.handler;
            index = ref == null ? -1 : ref.recipeIndex;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Asked that && key.equals(that.key)
                && count == that.count
                && screen == that.screen
                && handler == that.handler
                && index == that.index;
        }

        @Override
        public int hashCode() {
            return key.hashCode() * 31 + count;
        }
    }

    /** One recipe's facts that no stock changes: its identifier, power line, chances and untracked products. */
    private static final class Known {

        private String id, power;
        private boolean rated;
        private List<String> needs;
        private List<Coproduct> extras;
        private int planned;
        private Map<String, Yield> yields;
    }

    /** Set on a page, and found by its recipes through {@code owner}. Null asks everything again. */
    private transient Parts parts;

    private Parts parts() {
        return owner == null ? parts : owner.parts;
    }

    static final class Detail {

        final String name;
        final List<String> tooltip;
        final int maxStackSize;

        Detail(String name, List<String> tooltip, int maxStackSize) {
            this.name = name;
            this.tooltip = tooltip;
            this.maxStackSize = maxStackSize;
        }
    }

    static final class Row {

        final String key;
        final long amount;
        final boolean fluid;
        boolean reusable;
        int chance = 10000;
        /**
         * Ten-thousandths of one item that a run gives on average, when several slots hold the item with a chance.
         * The mean of their chances is then no chance of anything, so the display writes this instead.
         */
        Long each;
        Integer circuit;
        /** What the row was made from. Not sent. */
        transient ItemStack source;

        Row(String key, long amount, boolean fluid, boolean reusable) {
            this.key = key;
            this.amount = amount;
            this.fluid = fluid;
            this.reusable = reusable;
        }
    }

    /** GUI pixels inside the picture. The row is one run of that slot, for a tap on the display. */
    static final class Slot {

        final int x, y, w = 18, h = 18;
        final boolean output;
        final Row row;

        Slot(int x, int y, boolean output, Row row) {
            this.x = x;
            this.y = y;
            this.output = output;
            this.row = row;
        }
    }

    static final class Picture {

        final String id;
        final int w, h, scale;
        final List<Slot> slots = new ArrayList<>();
        private final transient int left, top;

        Picture(RecipePicture source) {
            id = source.id;
            w = source.width();
            h = source.height;
            scale = source.scale();
            left = source.left;
            top = source.top;
        }
    }

    Picture picture;

    static final class Operation {

        final String machine;
        final long runs, ready;
        final boolean available;
        final List<Row> outputs;
        /** The same for this recipe in every snapshot of the group, so the display can keep following it. */
        String id;
        /** The whole recipe, shown when this entry is chosen on the display. */
        DisplaySnapshot recipe;

        Operation(WorklistPlan.Step step, List<Row> outputs) {
            machine = step.machine;
            runs = step.runs;
            ready = step.readyRuns;
            available = step.recipeAvailable;
            this.outputs = outputs;
        }

        Operation(Operation source, DisplaySnapshot recipe) {
            machine = source.machine;
            runs = source.runs;
            ready = source.ready;
            available = source.available;
            outputs = source.outputs;
            id = source.id;
            this.recipe = recipe;
        }
    }

    /** A fluid is named without its amount, so every amount of it shares one icon and one description. */
    static String key(ItemStack stack) {
        return name(FluidCells.plain(stack));
    }

    private static String name(ItemStack stack) {
        return StackGuard.read(stack, () -> Item.itemRegistry.getNameForObject(stack.getItem()), "?") + "@"
            + StackGuard.damage(stack)
            + (stack.stackTagCompound == null ? ""
                : "#" + StackGuard.read(stack, () -> Integer.toHexString(stack.stackTagCompound.hashCode()), "?"));
    }

    static List<String> clean(List<?> source) {
        List<String> result = new ArrayList<>();
        for (Object value : source) {
            if (!(value instanceof String line) || line.startsWith("§x")) continue;
            String text = line.replace("§h", "")
                .replace("¤¤a", "  ")
                .replace("¤¥a", "♥")
                .replace("¤¥b", "♡")
                .replace("¤¥c", "♡");
            if (text.contains("¤")) text = text.replaceAll("¤¦a\\{[^}]*\\}", "")
                .replaceAll("¤..", "");
            if (!text.trim()
                .isEmpty()) result.add(text);
        }
        return result;
    }

    static Detail detail(ItemStack stack, GuiContainer gui, RecipeHandlerRef ref) {
        return detail(stack, () -> tooltip(stack, gui, ref));
    }

    private static List<String> tooltip(ItemStack stack, GuiContainer gui, RecipeHandlerRef ref) {
        List<String> tip = StackGuard
            .read(stack, () -> GuiContainerManager.itemDisplayNameMultiline(stack, gui, true), null);
        if (tip == null) tip = new ArrayList<>();
        try {
            GuiContainerManager.applyItemCountDetails(tip, stack);
        } catch (Throwable failure) {
            StackGuard.failed(stack, failure);
        }
        if (ref != null && gui instanceof GuiRecipe<?>recipe) {
            try {
                List<String> next = ref.handler.handleItemTooltip(recipe, stack, tip, ref.recipeIndex);
                if (next != null) tip = next;
            } catch (Throwable failure) {
                StackGuard.failed(stack, failure);
            }
        }
        // Preserve previous providers' text even when one handler needs an actual hovered slot.
        try {
            for (IContainerTooltipHandler handler : GuiContainerManager.tooltipHandlers) {
                try {
                    List<String> next = handler.handleItemTooltip(gui, stack, -1, -1, tip);
                    if (next != null) tip = next;
                } catch (Throwable failure) {
                    StackGuard.failed(stack, failure);
                }
            }
        } catch (Throwable failure) {
            StackGuard.failed(stack, failure);
        }
        return tip;
    }

    static Detail detail(ItemStack stack, java.util.function.Supplier<List<String>> tooltip) {
        return new Detail(StackGuard.name(stack), StackGuard.read(stack, () -> {
            List<String> result = tooltip.get();
            return result == null ? new ArrayList<String>() : clean(result);
        }, new ArrayList<>()), StackGuard.limit(stack));
    }

    static FluidStack liquid(ItemStack stack) {
        return StackGuard.read(stack, () -> {
            FluidStack fluid = StackInfo.getFluid(stack);
            return fluid != null && !StackInfo.isFluidContainer(stack) ? fluid : null;
        }, null);
    }

    private Row row(ItemStack stack, long amount, boolean fluid, boolean reusable, GuiContainer gui,
        RecipeHandlerRef ref) {
        // The description and the icon are shared by every amount of a fluid. The row has the amount.
        ItemStack shown = fluid ? FluidCells.plain(stack) : stack;
        String key = name(shown);
        Map<String, Detail> known = owner == null ? items : owner.items;
        if (!known.containsKey(key)) {
            Parts kept = parts();
            known.put(
                key,
                kept == null ? detail(shown, gui, ref)
                    : kept.detail(new Asked(key, shown, ref, gui != null), () -> detail(shown, gui, ref)));
            DisplayIcons.request(key, shown);
        }
        Row row = new Row(key, amount, fluid, reusable);
        row.source = stack;
        if (reusable && VirtualInputs.isProgrammedCircuit(stack)) row.circuit = StackGuard.damage(stack);
        return row;
    }

    private void materials(List<Row> rows, List<BookmarkItem> materials, WorklistPlan.Step step, GuiContainer gui) {
        materials(rows, materials, step, gui, false);
    }

    private void materials(List<Row> rows, List<BookmarkItem> materials, WorklistPlan.Step step, GuiContainer gui,
        boolean perRun) {
        for (BookmarkItem item : materials) {
            boolean reusable = item.factor == 0 || (step != null && step.reusableInputs.contains(item));
            // One tool serves every run, so its total is what one run holds, as the readiness count has it.
            long amount = perRun || reusable && item.factor > 0 ? item.factor : item.amount;
            rows.add(row(item.itemStack, amount, liquid(item.itemStack) != null, reusable, gui, null));
        }
    }

    static DisplaySnapshot worklist(String tab, List<WorklistPlan.Step> steps, WorklistPlan.Step selected,
        List<BookmarkItem> shortages, boolean missingOnly, GuiContainer gui) {
        return worklist(tab, steps, selected, shortages, missingOnly, gui, null);
    }

    static DisplaySnapshot worklist(String tab, List<WorklistPlan.Step> steps, WorklistPlan.Step selected,
        List<BookmarkItem> shortages, boolean missingOnly, GuiContainer gui, Parts parts) {
        DisplaySnapshot page = new DisplaySnapshot(
            selected != null ? "recipe" : missingOnly ? "missing" : "queue",
            selected != null ? selected.machine : missingOnly ? "Overall missing inputs" : tab);
        page.parts = parts;
        page.tab = tab;
        if (selected != null) {
            RecipeHandlerRef ref = page.fill(selected, gui);
            if (ref != null) page.depict(ref, gui);
        } else {
            if (!missingOnly) for (WorklistPlan.Step step : steps) {
                List<Row> outputs = new ArrayList<>();
                page.materials(outputs, step.outputs, null, gui);
                page.operations.add(new Operation(step, outputs));
            }
            page.materials(page.missing, shortages, null, gui);
        }
        return page;
    }

    /** What is left to do on a page that is put together over several ticks, in the order a whole build works. */
    private transient java.util.ArrayDeque<Runnable> todo;

    private void later(Runnable job) {
        if (todo == null) todo = new java.util.ArrayDeque<>();
        todo.add(job);
    }

    /**
     * Does what is left of the page: one job at the least, then more until {@link System#nanoTime} passes
     * {@code until}. True once nothing is left. The page is not for sending before that.
     */
    boolean work(long until) {
        for (boolean first = true; todo != null && !todo.isEmpty(); first = false) {
            if (!first && System.nanoTime() - until >= 0) return false;
            todo.poll()
                .run();
        }
        return true;
    }

    /**
     * The group list of {@link #worklist}, with each entry and the shortages left as jobs for {@link #work}: a
     * group of dozens of recipes asks NEI about hundreds of items, too many for one tick.
     */
    static DisplaySnapshot listLater(String tab, List<WorklistPlan.Step> steps, List<BookmarkItem> shortages,
        GuiContainer gui, Parts parts) {
        DisplaySnapshot page = new DisplaySnapshot("queue", tab);
        page.parts = parts;
        page.tab = tab;
        for (WorklistPlan.Step step : steps) page.later(() -> {
            List<Row> outputs = new ArrayList<>();
            page.materials(outputs, step.outputs, null, gui);
            page.operations.add(new Operation(step, outputs));
        });
        page.materialsLater(page.missing, shortages, gui);
        return page;
    }

    private void materialsLater(List<Row> rows, List<BookmarkItem> materials, GuiContainer gui) {
        // The plan clears its list of shortages when it recalculates. This page is of the plan as it is now.
        List<BookmarkItem> all = new ArrayList<>(materials);
        for (int i = 0; i < all.size(); i += 8) {
            List<BookmarkItem> some = all.subList(i, Math.min(all.size(), i + 8));
            later(() -> materials(rows, some, null, gui));
        }
    }

    /** One step's totals for its remaining runs, with its notes and power line. Returns its handler page. */
    private RecipeHandlerRef fill(WorklistPlan.Step step, GuiContainer gui) {
        ready = step.readyRuns;
        runs = step.runs;
        materials(inputs, step.inputs, step, gui);
        materials(outputs, step.outputs, null, gui);
        materials(missing, step.unresolvedInputs, null, gui);
        lines.addAll(step.notes);
        // NEI does not remember a failed search, and the plan has already made it once.
        RecipeHandlerRef ref = step.recipeAvailable ? StackGuard.read(null, () -> RecipeHandlerRef.of(step.id), null)
            : null;
        if (ref == null) return null;
        Parts kept = parts();
        Known known = kept == null ? null : kept.recipe(step);
        if (known != null && known.rated) {
            power = known.power;
            if (power != null) lines.add(power);
            lines.addAll(known.needs);
        } else {
            machine(ref);
            List<String> needs = requirements(ref);
            lines.addAll(needs);
            if (known != null) {
                known.power = power;
                known.needs = needs;
                known.rated = true;
            }
        }
        List<Coproduct> extras = known != null && known.planned == step.outputs.size() ? known.extras : null;
        if (extras == null) {
            extras = StackGuard.read(null, () -> coproducts(ref, step.outputs), new ArrayList<Coproduct>());
            if (known != null) {
                known.extras = extras;
                known.planned = step.outputs.size();
            }
        }
        for (Coproduct extra : extras) {
            Row row = row(extra.stack, extra.amount * step.runs, extra.liquid, false, gui, ref);
            row.chance = extra.chance();
            if (extra.each() > 0) row.each = extra.each();
            outputs.add(row);
        }
        Map<String, Yield> yields = known == null ? null : known.yields;
        if (yields == null) {
            yields = StackGuard.read(null, () -> yields(ref), java.util.Collections.emptyMap());
            if (known != null) known.yields = yields;
        }
        chance(outputs, yields);
        return ref;
    }

    private static void chance(List<Row> rows, Map<String, Yield> yields) {
        for (Row total : rows) {
            Yield found = yields.get(total.key);
            if (found == null) continue;
            total.chance = found.chance();
            if (found.each() > 0) total.each = found.each();
        }
    }

    /**
     * Chances for a list that is pinned as it stands. The followed list gets them from its recipes' own pages in
     * {@link #detail}; a pin has none to copy from.
     */
    void chances(List<WorklistPlan.Step> steps) {
        for (int i = 0; i < operations.size() && i < steps.size() && i < DETAILED; i++) {
            WorklistPlan.Step step = steps.get(i);
            List<Row> listed = operations.get(i).outputs;
            if (step.recipeAvailable) StackGuard.read(null, () -> {
                RecipeHandlerRef ref = RecipeHandlerRef.of(step.id);
                if (ref != null) chance(listed, yields(ref));
                return null;
            }, null);
        }
    }

    Long groupVisit;
    String groupTitle;
    /** How many recipes the player has chosen in this visit. A change means: show the recipe now. */
    Integer selection;
    /** The entry of {@code operations} that the page itself describes. */
    String recipeId;
    /** Entries past this many stay untappable on the display: a bound on one capture's work. */
    static final int DETAILED = 64;

    static String id(WorklistPlan.Step step) {
        return java.util.UUID.nameUUIDFromBytes(
            step.id.toJsonObject()
                .toString()
                .getBytes(java.nio.charset.StandardCharsets.UTF_8))
            .toString();
    }

    /**
     * Gives every listed recipe its own totals, shortages and notes, so the display can open one from the list
     * while the game shows something else. {@code steps} are the ones {@code operations} was built from.
     */
    void detail(List<WorklistPlan.Step> steps, WorklistPlan.Step selected,
        java.util.function.Function<codechicken.nei.recipe.Recipe.RecipeId, String> label, GuiContainer gui) {
        for (int i = 0; i < operations.size() && i < steps.size() && i < DETAILED; i++)
            detail(i, steps, selected, label, gui);
        if (selected != null) recipeId = StackGuard.read(null, () -> id(selected, parts), null);
    }

    /** The same as jobs for {@link #work}, one for each recipe, behind the jobs that list the recipes. */
    void detailLater(List<WorklistPlan.Step> steps, WorklistPlan.Step selected,
        java.util.function.Function<codechicken.nei.recipe.Recipe.RecipeId, String> label, GuiContainer gui) {
        for (int i = 0; i < steps.size() && i < DETAILED; i++) {
            int index = i;
            later(() -> { if (index < operations.size()) detail(index, steps, selected, label, gui); });
        }
        if (selected != null) later(() -> recipeId = StackGuard.read(null, () -> id(selected, parts), null));
    }

    private void detail(int i, List<WorklistPlan.Step> steps, WorklistPlan.Step selected,
        java.util.function.Function<codechicken.nei.recipe.Recipe.RecipeId, String> label, GuiContainer gui) {
        WorklistPlan.Step step = steps.get(i);
        Operation operation = operations.get(i);
        // The other recipes' icons wait behind those the page itself shows.
        DisplayIcons.background = step != selected;
        // One recipe that cannot describe itself stays a plain entry. The others still open.
        try {
            operation.recipe = describe(step, selected, label, gui, operation);
        } finally {
            DisplayIcons.background = false;
        }
        // The list row is the same product as on the recipe's own page, so it carries the same chance.
        if (operation.recipe != null) for (Row listed : operation.outputs)
            for (Row total : operation.recipe.outputs) if (total.key.equals(listed.key)) {
                listed.chance = total.chance;
                listed.each = total.each;
            }
    }

    private static String id(WorklistPlan.Step step, Parts kept) {
        if (kept == null) return id(step);
        Known known = kept.recipe(step);
        if (known.id == null) known.id = id(step);
        return known.id;
    }

    private DisplaySnapshot describe(WorklistPlan.Step step, WorklistPlan.Step selected,
        java.util.function.Function<codechicken.nei.recipe.Recipe.RecipeId, String> label, GuiContainer gui,
        Operation operation) {
        return StackGuard.read(null, () -> {
            DisplaySnapshot recipe = new DisplaySnapshot("recipe", step.machine);
            recipe.owner = this;
            recipe.ref = recipe.fill(step, gui);
            recipe.available = step.recipeAvailable;
            recipe.crafting = step.crafting;
            recipe.upstream = new ArrayList<>();
            for (codechicken.nei.recipe.Recipe.RecipeId id : step.dependencies) recipe.upstream.add(label.apply(id));
            // The page's own recipe was drawn with the page. The others reuse what the display already holds,
            // so a refreshed plan keeps its pictures, and the rest are drawn a few ticks apart afterwards.
            if (step == selected) recipe.picture = picture;
            else if (recipe.ref != null && (recipe.picture = RecipePicture.ready(recipe.ref)) != null)
                recipe.slots(recipe.ref, gui, new ArrayList<>(), new ArrayList<>());
            operation.id = id(step, parts);
            return recipe;
        }, null);
    }

    private DisplaySnapshot shallow() {
        DisplaySnapshot copy = new DisplaySnapshot(kind, title);
        copy.tab = tab;
        copy.index = index;
        copy.total = total;
        copy.runs = runs;
        copy.ready = ready;
        copy.lines.addAll(lines);
        copy.items.putAll(items);
        copy.inputs.addAll(inputs);
        copy.outputs.addAll(outputs);
        copy.missing.addAll(missing);
        copy.operations.addAll(operations);
        copy.picture = picture;
        copy.groupVisit = groupVisit;
        copy.groupTitle = groupTitle;
        copy.selection = selection;
        copy.recipeId = recipeId;
        copy.power = power;
        copy.stock = stock;
        copy.crafting = crafting;
        copy.available = available;
        copy.batches = batches;
        copy.blockers = blockers;
        copy.upstream = upstream;
        copy.overall = overall;
        copy.groups.addAll(groups);
        copy.subject = subject;
        copy.owner = owner;
        copy.ref = ref;
        copy.parts = parts;
        return copy;
    }

    /**
     * Draws the machine pictures of a group's other recipes, one per call, into a private copy of the page. A group
     * can hold dozens of recipes and each first drawing takes milliseconds, so they are not drawn with the page.
     * The sent page is never changed: the finished copy replaces it.
     */
    static final class Illustrator {

        private final DisplaySnapshot page;
        private DisplaySnapshot copy;
        private int next, passes;

        Illustrator(DisplaySnapshot page) {
            this.page = page;
        }

        boolean done() {
            return next >= page.operations.size();
        }

        /**
         * Ticks to leave without a picture after a step that took this long. One at the least, as before, and one
         * for every five milliseconds, up to a second: a handler's first drawing can take tenths of a second in
         * one piece, and the next one is not put straight behind it.
         */
        static int idle(long nanos) {
            return (int) Math.max(1, Math.min(20, nanos / 5_000_000));
        }

        private boolean dropped() {
            for (Operation operation : (copy == null ? page : copy).operations) {
                DisplaySnapshot recipe = operation.recipe;
                if (recipe != null && recipe.ref != null
                    && recipe.picture != null
                    && !RecipePicture.delivered(recipe.picture.id)) return true;
            }
            return false;
        }

        /** Client thread. Returns the finished copy once, when a picture was added, and otherwise null. */
        DisplaySnapshot step() {
            while (!done()) {
                int index = next++;
                Operation operation = (copy == null ? page : copy).operations.get(index);
                DisplaySnapshot recipe = operation.recipe;
                if (recipe == null || recipe.ref == null) continue;
                // Already on the display for this connection.
                if (recipe.picture != null && RecipePicture.delivered(recipe.picture.id)) continue;
                Picture fresh = RecipePicture.capture(recipe.ref);
                boolean same = fresh == null ? recipe.picture == null
                    : recipe.picture != null && fresh.id.equals(recipe.picture.id);
                if (!same) {
                    if (copy == null) copy = page.shallow();
                    DisplaySnapshot drawn = recipe.shallow();
                    drawn.owner = copy;
                    drawn.picture = fresh;
                    if (fresh != null) {
                        DisplayIcons.background = true;
                        try {
                            drawn.slots(recipe.ref, null, new ArrayList<>(), new ArrayList<>());
                        } finally {
                            DisplayIcons.background = false;
                        }
                    }
                    copy.operations.set(index, new Operation(operation, drawn));
                }
                break;
            }
            if (!done()) return null;
            // A stalled display makes the link drop a waiting picture. Draw those once more before naming them.
            if (passes++ == 0 && dropped()) {
                next = 0;
                return null;
            }
            if (copy == null) return null;
            DisplaySnapshot finished = copy;
            copy = null;
            return finished;
        }
    }

    String power, stock;
    boolean crafting, available;
    Long batches;
    List<String> blockers, upstream;
    List<Row> overall;

    void includePlan(WorklistPlan.Step step, List<WorklistPlan.Step> steps, List<BookmarkItem> shortages,
        GuiContainer gui) {
        available = step.recipeAvailable;
        crafting = step.crafting;
        upstream = new ArrayList<>();
        overall = new ArrayList<>();
        for (WorklistPlan.Step operation : steps) {
            List<Row> results = new ArrayList<>();
            materials(results, operation.outputs, null, gui);
            operations.add(new Operation(operation, results));
        }
        materials(overall, shortages, null, gui);
    }

    /** The same, with the group's entries and shortages left as jobs for {@link #work}. */
    void includePlanLater(WorklistPlan.Step step, List<WorklistPlan.Step> steps, List<BookmarkItem> shortages,
        GuiContainer gui) {
        available = step.recipeAvailable;
        crafting = step.crafting;
        upstream = new ArrayList<>();
        overall = new ArrayList<>();
        for (WorklistPlan.Step operation : steps) later(() -> {
            List<Row> results = new ArrayList<>();
            materials(results, operation.outputs, null, gui);
            operations.add(new Operation(operation, results));
        });
        materialsLater(overall, shortages, gui);
    }

    private void machine(RecipeHandlerRef ref) {
        power = power(ref);
        if (power != null) lines.add(power);
    }

    /**
     * What a GregTech recipe asks for besides power, in NEI's own words: "Heat Capacity: 1,200 K (Cupronickel)",
     * "Needs Cleanroom". These are the lines RecipeMapFrontend.drawSpecialInfo and drawMetadataInfo write under the
     * slots. Everything is found through the recipe's own objects, so another GregTech gives one warning and no line.
     */
    static List<String> requirements(RecipeHandlerRef ref) {
        if (!(ref.handler instanceof TemplateRecipeHandler handler)) return new ArrayList<>();
        Object cached, recipe;
        try {
            if (handler.arecipes.size() <= ref.recipeIndex) return new ArrayList<>();
            cached = handler.arecipes.get(ref.recipeIndex);
            recipe = cached.getClass()
                .getField("mRecipe")
                .get(cached);
        } catch (Throwable unsupported) {
            // Not a GregTech recipe.
            return new ArrayList<>();
        }
        try {
            Object map = handler.getClass()
                .getMethod("getRecipeMap")
                .invoke(handler);
            Object frontend = map.getClass()
                .getMethod("getFrontend")
                .invoke(map);
            Object properties = frontend.getClass()
                .getMethod("getNEIProperties")
                .invoke(frontend);
            java.lang.reflect.Field field = properties.getClass()
                .getField("neiSpecialInfoFormatter");
            java.lang.reflect.Method format = null;
            for (java.lang.reflect.Method method : field.getType()
                .getMethods())
                if (method.getName()
                    .equals("format")) format = method;
            java.lang.reflect.Constructor<?> build = format.getParameterTypes()[0].getDeclaredConstructors()[0];
            build.setAccessible(true);
            // Only the power and time lines read the two overclock objects. Text drawn here lands far off screen.
            Object info = build.newInstance(recipe, map, null, null, -100_000, -1);
            List<Object> found = new ArrayList<>();
            String[] own = (String[]) recipe.getClass()
                .getMethod("getNeiDesc")
                .invoke(recipe);
            if (own != null) java.util.Collections.addAll(found, own);
            else {
                format.setAccessible(true);
                found.addAll((List<?>) format.invoke(field.get(properties), info));
            }
            Object storage = recipe.getClass()
                .getMethod("getMetadataStorage")
                .invoke(recipe);
            java.lang.reflect.Method entries = storage.getClass()
                .getMethod("getEntries");
            entries.setAccessible(true);
            for (Object entry : (Iterable<?>) entries.invoke(storage)) {
                Object key = ((Map.Entry<?, ?>) entry).getKey(), value = ((Map.Entry<?, ?>) entry).getValue();
                java.lang.reflect.Method draw = key.getClass()
                    .getMethod("drawInfo", info.getClass(), Object.class);
                draw.setAccessible(true);
                // Most keys write nothing. The others can only draw, so their text is read as NEI's page is.
                found.addAll(DisplayCapture.listen(() -> {
                    try {
                        draw.invoke(key, info, value);
                    } catch (ReflectiveOperationException failure) {
                        throw new IllegalStateException(failure);
                    }
                }));
            }
            return clean(found);
        } catch (Throwable unsupported) {
            StackGuard.failedOnce(
                "recipe requirements of " + handler.getClass()
                    .getName(),
                unsupported);
            return new ArrayList<>();
        }
    }

    /** The nominal tier, EU/t, amps and seconds of a GregTech recipe, or null for another handler. */
    static String power(RecipeHandlerRef ref) {
        if (!(ref.handler instanceof TemplateRecipeHandler handler)) return null;
        try {
            if (handler.arecipes.size() <= ref.recipeIndex) return null;
            Object cached = handler.arecipes.get(ref.recipeIndex);
            Object recipe = cached.getClass()
                .getField("mRecipe")
                .get(cached);
            int eu = recipe.getClass()
                .getField("mEUt")
                .getInt(recipe);
            int ticks = recipe.getClass()
                .getField("mDuration")
                .getInt(recipe);
            String[] tiers = { "ULV", "LV", "MV", "HV", "EV", "IV", "LuV", "ZPM", "UV", "UHV", "UEV", "UIV", "UMV",
                "UXV", "MAX" };
            Object map = handler.getClass()
                .getMethod("getRecipeMap")
                .invoke(handler);
            int amps = Math.max(
                1,
                (Integer) map.getClass()
                    .getMethod("getAmperage")
                    .invoke(map));
            int tier = 0;
            while (tier < tiers.length - 1 && Math.abs((long) eu) > amps * (8L << (tier * 2))) tier++;
            // A machine without power, such as the Bricked Blast Furnace, has only a time.
            return (eu == 0 ? "" : tiers[tier] + " · " + eu + " EU/t · " + amps + " A · ") + (ticks / 20.0) + " s";
        } catch (Throwable unsupported) {
            // Non-GregTech handlers have no shared power fields.
            return null;
        }
    }

    static final class Group {

        final String label;
        final List<Row> rows = new ArrayList<>();

        Group(String label) {
            this.label = label;
        }
    }

    final List<Group> groups = new ArrayList<>();
    DisplayCapture.Subject subject;

    void group(String label, List<?> stacks, GuiContainer gui) {
        Group group = new Group(label);
        for (Object entry : stacks) if (entry instanceof ItemStack stack) {
            FluidStack fluid = liquid(stack);
            boolean liquid = fluid != null;
            group.rows.add(row(stack, liquid ? fluid.amount : stack.stackSize, liquid, false, gui, null));
        }
        if (!group.rows.isEmpty()) groups.add(group);
    }

    // History describes one run. Worklist input/output amounts are totals over the remaining plan.
    static DisplaySnapshot history(WorklistPlan.Step step, GuiContainer gui) {
        RecipeHandlerRef ref = StackGuard.read(null, () -> RecipeHandlerRef.of(step.id), null);
        if (ref != null) {
            DisplaySnapshot page = nei(ref, java.util.Collections.emptyList(), gui);
            if (!page.outputs.isEmpty()) {
                StackGuard.read(null, () -> page.planned(step), null);
                return page;
            }
        }
        DisplaySnapshot page = new DisplaySnapshot("recipe", step.machine);
        page.lines.addAll(step.notes);
        page.materials(page.inputs, step.inputs, step, gui, true);
        page.materials(page.outputs, step.outputs, null, gui, true);
        return page;
    }

    /**
     * The handler lists its slots in its own order and knows nothing of the plan. The page is titled by its first
     * output, so the planned product goes first, and a tool the plan keeps is marked as on the Worklist page.
     */
    private Object planned(WorklistPlan.Step step) {
        for (Row row : inputs) if (!row.reusable && !row.fluid && row.source != null) {
            BookmarkItem held = BookmarkItem.of(0, row.source);
            for (BookmarkItem tool : step.reusableInputs)
                if (WorklistPlan.matchesInput(tool, held)) row.reusable = true;
        }
        if (step.outputs.isEmpty()) return null;
        BookmarkItem product = step.outputs.get(0);
        for (int i = 0; i < outputs.size(); i++) {
            Row row = outputs.get(i);
            if (row.source == null || !WorklistPlan.matchesInput(BookmarkItem.of(0, row.source), product)) continue;
            if (i > 0) outputs.add(0, outputs.remove(i));
            break;
        }
        return null;
    }

    static DisplaySnapshot nei(RecipeHandlerRef ref, List<String> text, GuiContainer gui) {
        IRecipeHandler handler = ref.handler;
        int i = ref.recipeIndex;
        DisplaySnapshot page = new DisplaySnapshot("nei", StackGuard.read(null, handler::getRecipeName, "NEI"));
        page.tab = StackGuard.read(null, handler::getRecipeTabName, null);
        page.index = i + 1;
        page.total = StackGuard.read(null, handler::numRecipes, i + 1);
        for (String line : clean(text)) {
            // Item count, chance and catalyst overlays are already attached to the corresponding slot.
            if (!line.matches("(?:§.)*(?:[0-9.,]+(?:%|[kKMGTPE]?L?)|NC)")) page.lines.add(line);
        }
        int rendered = page.lines.size();
        page.machine(ref);
        // Preserve handler text on the pinned page. History also has nominal power if available.
        if (rendered > 0 && page.power != null) page.lines.remove(rendered);
        // The handler's own text has these lines. A page made without drawing the recipe gets them here.
        if (rendered == 0) page.lines.addAll(requirements(ref));
        page.picture = RecipePicture.capture(ref);
        page.slots(ref, gui, page.inputs, page.outputs);
        return page;
    }

    // NEI's result is the output and its other stacks are catalysts, unless the handler has no single result.
    private void slots(RecipeHandlerRef ref, GuiContainer gui, List<Row> in, List<Row> out) {
        IRecipeHandler handler = ref.handler;
        int i = ref.recipeIndex;
        for (PositionedStack p : positions(() -> handler.getIngredientStacks(i))) position(in, p, gui, ref, false);
        PositionedStack result = StackGuard.read(null, () -> handler.getResultStack(i), null);
        if (result != null) position(out, result, gui, ref, true);
        for (PositionedStack p : positions(() -> handler.getOtherStacks(i)))
            position(result == null ? out : in, p, gui, ref, result == null);
    }

    /** The plan's rows are totals of its chosen items. The slots are the handler's own, for one run. */
    private void depict(RecipeHandlerRef ref, GuiContainer gui) {
        picture = RecipePicture.capture(ref);
        if (picture != null) slots(ref, gui, new ArrayList<>(), new ArrayList<>());
    }

    static List<PositionedStack> positions(java.util.function.Supplier<List<PositionedStack>> provider) {
        return StackGuard.read(null, () -> new ArrayList<>(provider.get()), java.util.Collections.emptyList());
    }

    /** One slot of one run, before any tooltip or icon work. */
    private static final class Reading {

        long amount;
        int chance = 10000;
        boolean liquid, reusable;

        Reading(PositionedStack p) {
            ItemStack stack = p.item;
            int count = stack.stackSize;
            FluidStack fluid = liquid(stack);
            liquid = fluid != null;
            // Other slots can be consumed (notably furnace fuel). Only mark explicit tool settings.
            reusable = count == 0 && !liquid;
            if (p.getClass()
                .getName()
                .equals("gregtech.nei.GTNEIDefaultHandler$FixedPositionedStack")) {
                try {
                    count = p.getClass()
                        .getField("realStackSize")
                        .getInt(p);
                    int odds = p.getClass()
                        .getField("mChance")
                        .getInt(p);
                    reusable = (Boolean) p.getClass()
                        .getMethod("isNotConsumed")
                        .invoke(p);
                    liquid = (Boolean) p.getClass()
                        .getMethod("isFluid")
                        .invoke(p);
                    if (odds > 0 && odds < 10000) chance = odds;
                } catch (Throwable unsupported) {
                    // Retain NEI's generic representation when the optional extension differs.
                }
            }
            amount = liquid && fluid != null ? fluid.amount : count;
        }
    }

    /** NEI's single result, or every other stack of a handler that has none. */
    private static List<PositionedStack> produced(RecipeHandlerRef ref) {
        IRecipeHandler handler = ref.handler;
        int i = ref.recipeIndex;
        PositionedStack result = StackGuard.read(null, () -> handler.getResultStack(i), null);
        if (result != null) return java.util.Collections.singletonList(result);
        return positions(() -> handler.getOtherStacks(i));
    }

    /** What one run also makes that the saved group does not track, such as a Macerator's chanced dust. */
    static final class Coproduct {

        final ItemStack stack;
        final boolean liquid;
        long amount;
        private long weighted;
        private int slots;

        Coproduct(ItemStack stack, boolean liquid) {
            this.stack = stack;
            this.liquid = liquid;
        }

        /** Ten-thousandths, averaged over the slots that hold this item. */
        int chance() {
            return (int) Math.max(1, weighted / amount);
        }

        /** Ten-thousandths of an item per run when several slots hold it with a chance, else 0. */
        long each() {
            return slots > 1 && weighted < amount * 10000 ? weighted : 0;
        }
    }

    /** What one run gives of one item, over every slot of the handler that holds it. */
    static final class Yield {

        private long amount, weighted;
        private int slots;

        /** Ten-thousandths, averaged over the slots. It gives the right total, and is one slot's own chance. */
        int chance() {
            return (int) Math.max(1, weighted / amount);
        }

        /** Ten-thousandths of an item per run when several slots hold it, else 0. */
        long each() {
            return slots > 1 ? weighted : 0;
        }
    }

    static List<Coproduct> coproducts(RecipeHandlerRef ref, List<BookmarkItem> planned) {
        Map<String, Coproduct> found = new LinkedHashMap<>();
        for (PositionedStack p : produced(ref)) if (p != null && p.item != null) {
            Reading slot = new Reading(p);
            BookmarkItem made = slot.amount <= 0 ? null
                : StackGuard.read(p.item, () -> BookmarkItem.of(0, p.item), null);
            if (made == null) continue;
            boolean tracked = false;
            for (BookmarkItem output : planned) tracked |= WorklistPlan.matchesInput(made, output);
            if (tracked) continue;
            Coproduct extra = found.computeIfAbsent(key(p.item), unseen -> new Coproduct(p.item, slot.liquid));
            extra.amount += slot.amount;
            extra.weighted += slot.amount * slot.chance;
            extra.slots++;
        }
        return new ArrayList<>(found.values());
    }

    /** By item key, the outputs the handler does not guarantee. */
    static Map<String, Yield> yields(RecipeHandlerRef ref) {
        Map<String, Yield> sums = new LinkedHashMap<>();
        for (PositionedStack p : produced(ref)) if (p != null && p.item != null) {
            Reading slot = new Reading(p);
            Yield sum = sums.computeIfAbsent(key(p.item), unseen -> new Yield());
            sum.amount += slot.amount;
            sum.weighted += slot.amount * slot.chance;
            sum.slots++;
        }
        sums.values()
            .removeIf(sum -> sum.amount <= 0 || sum.weighted >= sum.amount * 10000);
        return sums;
    }

    private void position(List<Row> rows, PositionedStack p, GuiContainer gui, RecipeHandlerRef ref, boolean output) {
        if (p == null || p.item == null) return;
        Reading slot = new Reading(p);
        Row row = row(p.item, slot.amount, slot.liquid, slot.reusable, gui, ref);
        row.chance = slot.chance;
        rows.add(row);
        if (picture != null)
            picture.slots.add(new Slot(picture.left + p.relx - 1, picture.top + p.rely - 1, output, row));
    }
}
