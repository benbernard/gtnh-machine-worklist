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

    DisplaySnapshot(String kind, String title) {
        this.kind = kind;
        this.title = title;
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
        Integer circuit;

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

        Operation(WorklistPlan.Step step, List<Row> outputs) {
            machine = step.machine;
            runs = step.runs;
            ready = step.readyRuns;
            available = step.recipeAvailable;
            this.outputs = outputs;
        }
    }

    static String key(ItemStack stack) {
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
        String key = key(stack);
        if (!items.containsKey(key)) {
            items.put(key, detail(stack, gui, ref));
            DisplayIcons.request(key, stack);
        }
        Row row = new Row(key, amount, fluid, reusable);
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
            rows.add(
                row(
                    item.itemStack,
                    perRun ? item.factor : item.amount,
                    liquid(item.itemStack) != null,
                    reusable,
                    gui,
                    null));
        }
    }

    static DisplaySnapshot worklist(String tab, List<WorklistPlan.Step> steps, WorklistPlan.Step selected,
        List<BookmarkItem> shortages, boolean missingOnly, GuiContainer gui) {
        DisplaySnapshot page = new DisplaySnapshot(
            selected != null ? "recipe" : missingOnly ? "missing" : "queue",
            selected != null ? selected.machine : missingOnly ? "Overall missing inputs" : tab);
        page.tab = tab;
        if (selected != null) {
            page.ready = selected.readyRuns;
            page.runs = selected.runs;
            page.materials(page.inputs, selected.inputs, selected, gui);
            page.materials(page.outputs, selected.outputs, null, gui);
            page.materials(page.missing, selected.unresolvedInputs, null, gui);
            page.lines.addAll(selected.notes);
            RecipeHandlerRef ref = StackGuard.read(null, () -> RecipeHandlerRef.of(selected.id), null);
            if (ref != null) {
                page.machine(ref);
                for (Coproduct extra : StackGuard
                    .read(null, () -> coproducts(ref, selected.outputs), new ArrayList<Coproduct>())) {
                    Row row = page.row(extra.stack, extra.amount * selected.runs, extra.liquid, false, gui, ref);
                    row.chance = extra.chance();
                    page.outputs.add(row);
                }
                page.depict(ref, gui);
            }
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

    Long groupVisit;
    String groupTitle;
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

    private void machine(RecipeHandlerRef ref) {
        if (!(ref.handler instanceof TemplateRecipeHandler handler)) return;
        try {
            if (handler.arecipes.size() <= ref.recipeIndex) return;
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
            power = tiers[tier] + " · " + eu + " EU/t · " + amps + " A · " + (ticks / 20.0) + " s";
            lines.add(power);
        } catch (Throwable unsupported) {
            // Non-GregTech handlers have no shared power fields.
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
            if (!page.outputs.isEmpty()) return page;
        }
        DisplaySnapshot page = new DisplaySnapshot("recipe", step.machine);
        page.lines.addAll(step.notes);
        page.materials(page.inputs, step.inputs, step, gui, true);
        page.materials(page.outputs, step.outputs, null, gui, true);
        return page;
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
        Map<String, Integer> odds = StackGuard.read(null, () -> chances(ref), java.util.Collections.emptyMap());
        for (Row total : outputs) total.chance = odds.getOrDefault(total.key, total.chance);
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

        Coproduct(ItemStack stack, boolean liquid) {
            this.stack = stack;
            this.liquid = liquid;
        }

        /** Ten-thousandths, averaged over the slots that hold this item. */
        int chance() {
            return (int) Math.max(1, weighted / amount);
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
        }
        return new ArrayList<>(found.values());
    }

    /** Average chance in ten-thousandths by item key, for outputs the handler does not guarantee. */
    static Map<String, Integer> chances(RecipeHandlerRef ref) {
        Map<String, long[]> sums = new LinkedHashMap<>();
        for (PositionedStack p : produced(ref)) if (p != null && p.item != null) {
            Reading slot = new Reading(p);
            long[] sum = sums.computeIfAbsent(key(p.item), unseen -> new long[2]);
            sum[0] += slot.amount;
            sum[1] += slot.amount * slot.chance;
        }
        Map<String, Integer> odds = new LinkedHashMap<>();
        sums.forEach(
            (item, sum) -> {
                if (sum[0] > 0 && sum[1] < sum[0] * 10000) odds.put(item, (int) Math.max(1, sum[1] / sum[0]));
            });
        return odds;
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
