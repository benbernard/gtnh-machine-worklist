package com.benbernard.machineworklist;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ContainerPlayer;
import net.minecraft.inventory.ContainerWorkbench;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import codechicken.nei.recipe.Recipe.RecipeId;
import codechicken.nei.recipe.RecipeHandlerRef;

/** Checked NEI bulk transfers in short client-tick bursts; closing the container cancels further work. */
final class CraftingSession {

    private static CraftingSession active;
    private final WorklistScreen owner;
    private final GuiContainer container;
    private final WorklistPlan plan;
    private final RecipeId recipe;
    private final long requested;
    private CraftingChain chain;
    private CraftingStart initial;
    private long completed;
    private String deferredFinish;
    private PendingTransfer pending;
    private PendingBurst burst;

    private static final class PendingBurst {

        final CraftingChain prediction;
        long batches;
        int transfers;
        ItemStack[] expected;
        boolean started;
        boolean failed;

        PendingBurst(CraftingChain chain) {
            prediction = chain == null ? null : new CraftingChain(chain);
        }
    }

    private final CraftingTransactions transactions;
    private final net.minecraft.client.entity.EntityClientPlayerMP player;
    private final net.minecraft.network.NetworkManager connection;
    private boolean waitingForInventory = true;
    private final boolean serverAssisted;
    private int confirmationTicks;
    private boolean keptReturnedTool;
    private final long started = System.nanoTime();

    private static final class PendingTransfer {

        final WorklistPlan.Step step;
        final net.minecraft.item.ItemStack[] before;
        final int batches;
        final boolean crafted;

        PendingTransfer(WorklistPlan.Step step, net.minecraft.item.ItemStack[] before, int batches, boolean crafted) {
            this.step = step;
            this.before = before;
            this.batches = batches;
            this.crafted = crafted;
        }
    }

    private CraftingSession(WorklistScreen owner, GuiContainer container, WorklistPlan plan, RecipeId recipe,
        long count) {
        this.owner = owner;
        this.container = container;
        this.plan = plan;
        this.recipe = recipe;
        requested = count;
        player = Minecraft.getMinecraft().thePlayer;
        connection = player.sendQueue.getNetworkManager();
        transactions = new CraftingTransactions(connection, container.inventorySlots);
        // Reuse only a complete applied baseline with unchanged window, slots, cursor and click generation.
        try {
            transactions.begin();
            serverAssisted = transactions.admitServerBatch();
            if (!serverAssisted) transactions.seal();
        } catch (RuntimeException failure) {
            transactions.close();
            throw failure;
        }
        CraftingDiagnostics.event(
            "Start " + (recipe == null ? "chain" : "recipe")
                + " in "
                + container.inventorySlots.getClass()
                    .getSimpleName()
                + (serverAssisted ? " / server-validated batch" : " / fresh baseline"));
    }

    static boolean running() {
        return active != null;
    }

    static boolean blocksInput(GuiContainer gui) {
        return active != null && active.container == gui || ClientCraftingNetwork.blocksInput(gui);
    }

    static boolean blocksClosing(GuiContainer gui) {
        // Closing window zero can reopen the same inventory before delayed correction arrives.
        return ClientCraftingNetwork.blocksInput(gui)
            || active != null && active.container == gui && active.transactions.refusing();
    }

    private static boolean canStart(WorklistScreen owner, GuiContainer gui) {
        Minecraft mc = Minecraft.getMinecraft();
        return active == null && mc.currentScreen == owner
            && CraftingInventory.usableFrom(gui, mc.currentScreen, mc.thePlayer)
            && codechicken.nei.NEIClientConfig.hasSMPCounterPart()
            && !codechicken.nei.recipe.AutoCraftingManager.processing();
    }

    static void start(WorklistScreen owner, GuiContainer container, WorklistPlan plan, RecipeId recipe, long count) {
        if (count >= 1 && open(owner, container, plan, recipe, count) && active.serverAssisted) active.advance();
    }

    static void start(WorklistScreen owner, GuiContainer container, WorklistPlan plan, WorklistPlan.Step selected,
        ItemStack[] inventory) {
        CraftingStart initial = new CraftingStart(selected, inventory);
        if (open(owner, container, plan, selected.id, 1)) {
            active.initial = initial;
            if (active.serverAssisted) active.advance();
        }
    }

    static void tick() {
        if (active != null) active.advance();
    }

    static void startChain(WorklistScreen owner, GuiContainer container, CraftingChain chain) {
        if (open(owner, container, chain.plan, null, 0)) {
            active.chain = chain;
            if (active.serverAssisted) active.advance();
        }
    }

    private static boolean open(WorklistScreen owner, GuiContainer container, WorklistPlan plan, RecipeId recipe,
        long count) {
        if (!canStart(owner, container)) return false;
        Minecraft mc = Minecraft.getMinecraft();
        mc.displayGuiScreen(container);
        if (mc.currentScreen != container || !CraftingInventory.usableFrom(container, container, mc.thePlayer))
            return false;
        try {
            active = new CraftingSession(owner, container, plan, recipe, count);
            return true;
        } catch (RuntimeException failure) {
            CraftingDiagnostics.event(
                "Could not start crafting: " + failure.getClass()
                    .getSimpleName());
            mc.thePlayer.addChatMessage(
                new net.minecraft.util.ChatComponentText(
                    "Could not start crafting. Reopen the container before retrying."));
            return false;
        }
    }

    private void finish(String reason) {
        if (transactions.deferFinish()) {
            deferredFinish = reason;
            waitingForInventory = true;
            return;
        }
        active = null;
        transactions.close();
        CraftingDiagnostics.event(
            "Stop after " + completed
                + " verified batches / "
                + ((System.nanoTime() - started) / 1_000_000)
                + " ms: "
                + reason);
        String message = chain == null
            ? "Crafted " + completed
                + " of "
                + requested
                + (requested == 1 ? " requested batch. " : " requested batches. ")
                + reason
            : "Crafted " + chain.completed
                + (chain.completed == 1 ? " batch across " : " batches across ")
                + chain.craftedRecipes()
                + (chain.craftedRecipes() == 1 ? " recipe. " : " recipes. ")
                + reason;
        // Like native NEI, leave the real container open. Never close it on a predicted empty cursor/grid.
        if (keptReturnedTool)
            message += " A returned tool could not be restored to its exact original slot and was left in the player inventory or crafting grid.";
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == player) player.addChatMessage(new net.minecraft.util.ChatComponentText(message));
        if (mc.ingameGUI != null) mc.ingameGUI.func_110326_a(message, false);
    }

    private void advance() {
        if (!validContainer()) return;
        try {
            if (waitingForInventory) settleTransfer();
            else submitTransfers();
        } catch (RuntimeException failure) {
            finish(
                "Crafting stopped while synchronizing inventory. Inspect the grid/cursor: " + failure.getClass()
                    .getSimpleName());
        }
    }

    private boolean validContainer() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer != player || player.isDead
            || player.getHealth() <= 0
            || mc.getNetHandler() == null
            || mc.getNetHandler()
                .getNetworkManager() != connection) {
            active = null;
            transactions.close();
            return false;
        }
        if (mc.currentScreen != container || !CraftingInventory.usableFrom(container, mc.currentScreen, player)
            || codechicken.nei.recipe.AutoCraftingManager.processing()) {
            finish("Stopped because the crafting container changed or closed.");
            return false;
        }
        return true;
    }

    private void settleTransfer() {
        if (deferredFinish != null && (transactions.rejected() || transactions.ready())) {
            finish(deferredFinish + " The server inventory has refreshed; partial output may remain unconfirmed.");
            return;
        }
        if (transactions.rejected()) {
            finish(
                "An inventory transfer was rejected or changed unexpectedly. The inventory has refreshed. Partial crafting may remain. "
                    + "Clear the crafting grid and cursor before reopening the worklist. This transfer's output is unconfirmed.");
            return;
        }
        if (!transactions.ready()) {
            if (transactions.refusing()) {
                if (++confirmationTicks == CraftingTransactions.MAX_TICKS) player.addChatMessage(
                    new net.minecraft.util.ChatComponentText(
                        "Waiting for the server to repair a rejected transfer. Crafting input remains locked."));
                return;
            }
            if (++confirmationTicks > CraftingTransactions.MAX_TICKS) finish(
                "The server has not refreshed the inventory. Reopen the container before retrying. Output is unconfirmed.");
            return;
        }
        waitingForInventory = false;
        if (!EntryFeedback.reasons(container)
            .isEmpty()) {
            finish(
                "The refreshed inventory still has items on the cursor or crafting grid. Clear them manually, then press F10 to recalculate current stock.");
        } else {
            PendingTransfer transfer = pending;
            pending = null;
            if (burst != null && !acceptBurst()) return;
            if (transfer == null || acceptTransfer(transfer, CraftingInventory.snapshot(container))) submitTransfers();
        }
    }

    private void submitTransfers() {
        if (chain != null && chain.needsReplacementBudget()) chain.reserveReplacements(owner.availableInventory());
        Class<?> type = container.inventorySlots.getClass();
        // Backpack overlays and recorded credits still depend on per-transfer authoritative state.
        if (plan.completed.isEmpty() && (type == ContainerPlayer.class || type == ContainerWorkbench.class
            || CraftingInventory.station(container))) {
            PendingBurst submission = burst == null ? new PendingBurst(chain) : burst;
            // A server update may replace some of our prediction between client ticks.
            // In that case, finish the submitted batch before planning from the new stock.
            if (submission.started && (transactions.refusing() || !EntryFeedback.reasons(container)
                .isEmpty() || !matchesWindow(container.inventorySlots, submission.expected))) {
                awaitTransfer();
                return;
            }
            boolean more = CraftingBurst.run(maximum -> {
                if (!advanceBatch(maximum, submission)) return false;
                return ++submission.transfers < CraftingBurst.MAX_TRANSFERS;
            }, System::nanoTime);
            if (active == this && submission.started) {
                submission.expected = windowContents(container.inventorySlots);
                burst = submission;
                if (!more) awaitTransfer();
            }
        } else advanceBatch(CraftingBurst.MAX_BATCHES, null);
    }

    private void awaitTransfer() {
        if (burst == null) transactions.seal();
        else transactions.sealOrderedTransfer();
        waitingForInventory = true;
        confirmationTicks = 0;
    }

    private boolean advanceBatch(int maximumBatches, PendingBurst submission) {
        if (!validContainer()) return false;
        boolean inBurst = submission != null && submission.started;
        long submitted = completed + (submission == null ? 0 : submission.batches);
        CraftingChain candidate = submission == null ? chain : submission.prediction;
        if (candidate == null && submitted >= requested) return stopPlanning("Request complete.", inBurst);
        try {
            WorklistPlan.Step current = null;
            long availableBatches;
            if (candidate != null) {
                CraftingChain.Selection selection = candidate
                    .inspect(owner.availableInventory(), step -> CraftingAvailability.inspect(container, step));
                if (selection.next == null) return stopPlanning(selection.stoppedReason(), inBurst);
                current = selection.next;
                availableBatches = selection.batches;
            } else {
                ItemStack[] inventory = owner.availableInventory();
                if (initial != null) {
                    current = initial.take(recipe, inventory);
                    initial = null;
                }
                if (current == null)
                    for (WorklistPlan.Step step : plan.calculate(inventory)) if (step.id.equals(recipe)) current = step;
                if (current == null) return stopPlanning("No work remains for this recipe.", inBurst);
                CraftingAvailability available = CraftingAvailability.inspect(container, current);
                if (!available.reasons.isEmpty()) return stopPlanning(available.reasons.get(0), inBurst);
                availableBatches = Math.min(requested - submitted, available.batches);
            }
            int batches = (int) Math.min(maximumBatches, availableBatches);
            if (batches < 1)
                return stopPlanning("No more batches are ready. Check the inputs and available output space.", inBurst);
            CraftingSpace.Plan space = CraftingSpace.plan(container, current, batches);
            batches = (int) Math.min(batches, space.batches);
            if (batches < 1) return stopPlanning(
                "Storage changed or refused a transfer. Check the cursor and available storage space.",
                inBurst);
            if (inBurst && !space.moves.isEmpty()) return false;
            if (!inBurst) transactions.begin();
            if (!space.moves.isEmpty()) {
                boolean moved = CraftingSpace.execute(space, container);
                awaitTransfer();
                if (!moved)
                    finish("Storage changed or refused a transfer. Inspect the real container before retrying.");
                // Never craft from a predicted storage move. Replan after the server's full refresh.
                return false;
            }
            net.minecraft.item.ItemStack[] beforeInventory = CraftingInventory.snapshot(container);
            if (submission != null) submission.started = true;
            RecipeHandlerRef handler = RecipeHandlerRef.of(current.id);
            CraftingToolReturns toolReturns = CraftingToolReturns.capture(container);
            boolean crafted = CraftingInventory.craft(handler, container, batches, toolReturns);
            if (toolReturns != null) {
                CraftingToolReturns.Result returned = toolReturns.restore(CraftingSpace.transfer(container), batches);
                keptReturnedTool |= returned == CraftingToolReturns.Result.KEPT_IN_PLAYER;
                crafted &= returned != CraftingToolReturns.Result.STOPPED;
            }
            CraftingDiagnostics.event(
                "Submitted " + batches
                    + " batches of "
                    + current.outputs.get(0).itemStack.getDisplayName()
                    + "; NEI success="
                    + crafted);
            PendingTransfer transfer = new PendingTransfer(current, beforeInventory, batches, crafted);
            if (submission == null) {
                pending = transfer;
                awaitTransfer();
                return false;
            }
            boolean clean = EntryFeedback.reasons(container)
                .isEmpty();
            int predicted = transferredBatches(transfer, CraftingInventory.snapshot(container));
            if (!crafted || !clean || predicted != batches) {
                submission.failed = true;
                return false;
            }
            submission.batches += batches;
            if (candidate != null) candidate.record(current.id, batches);
            return true;
        } catch (RuntimeException failure) {
            if (submission != null && submission.started) {
                submission.failed = true;
                return false;
            }
            finish(
                "Crafting stopped. Check the container before retrying: " + failure.getClass()
                    .getSimpleName());
            return false;
        }
    }

    private boolean stopPlanning(String reason, boolean inBurst) {
        if (!inBurst) finish(reason);
        return false;
    }

    private boolean acceptBurst() {
        PendingBurst settled = burst;
        burst = null;
        if (settled.failed || !matchesWindow(container.inventorySlots, settled.expected)) {
            finish("The verified inventory differs from the predicted transfer. Check the inventory before retrying.");
            return false;
        }
        completed += settled.batches;
        chain = settled.prediction;
        return true;
    }

    private static ItemStack[] windowContents(Container window) {
        ItemStack[] items = new ItemStack[window.inventorySlots.size()];
        for (int i = 0; i < items.length; i++) {
            ItemStack stack = ((Slot) window.inventorySlots.get(i)).getStack();
            items[i] = stack == null ? null : stack.copy();
        }
        return items;
    }

    static boolean matchesWindow(Container window, ItemStack[] expected) {
        if (window.inventorySlots.size() != expected.length) return false;
        for (int i = 0; i < expected.length; i++) {
            ItemStack actual = ((Slot) window.inventorySlots.get(i)).getStack();
            if (!ItemStack.areItemStacksEqual(expected[i], actual)) return false;
        }
        return true;
    }

    private int transferredBatches(PendingTransfer transfer, ItemStack[] afterInventory) {
        return CraftingBurst.verifiedBatches(
            visibleOutput(transfer.step, transfer.before),
            visibleOutput(transfer.step, afterInventory),
            transfer.step.outputs.get(0).factor,
            transfer.batches);
    }

    private boolean acceptTransfer(PendingTransfer transfer, net.minecraft.item.ItemStack[] afterInventory) {
        WorklistPlan.Step current = transfer.step;
        int verified = transferredBatches(transfer, afterInventory);
        if (verified < 0) {
            finish("The output change did not match the requested batches. Check the inventory before retrying.");
            return false;
        }
        completed += verified;
        if (chain != null) chain.record(current.id, verified);
        if (verified > 0) owner.recordCraftedInventory(transfer.before, afterInventory, plan);
        if (!transfer.crafted || verified != transfer.batches) {
            finish("NEI stopped before completing the transfer. Check the grid, inputs and output space.");
            return false;
        }
        if (chain == null && completed >= requested) {
            finish("Request complete.");
            return false;
        }
        Minecraft.getMinecraft().ingameGUI.func_110326_a(
            chain == null ? "Crafting " + completed + "/" + requested + " batches. Esc: stop."
                : "Chain: " + chain.completed + " batches / " + chain.craftedRecipes() + " recipes. Esc: stop.",
            false);
        return true;
    }

    private long visibleOutput(WorklistPlan.Step step, net.minecraft.item.ItemStack[] inventory) {
        String key = WorklistPlan.outputKey(step.outputs.get(0));
        long count = 0;
        for (net.minecraft.item.ItemStack stack : inventory) if (stack != null) {
            codechicken.nei.bookmark.BookmarkItem item = codechicken.nei.bookmark.BookmarkItem.of(0, stack);
            if (WorklistPlan.outputKey(item)
                .equals(key)) count += item.amount;
        }
        return count;
    }
}
