package com.benbernard.machineworklist;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;

import codechicken.nei.BookmarkPanel.BookmarkViewMode;
import codechicken.nei.bookmark.BookmarkGrid;
import codechicken.nei.bookmark.BookmarkGroup;
import codechicken.nei.bookmark.BookmarkItem;
import codechicken.nei.bookmark.BookmarkItem.BookmarkItemType;
import codechicken.nei.recipe.Recipe.RecipeId;
import codechicken.nei.recipe.chain.RecipeChainMath;

/** Exercises the actual pinned NEI engine, using vanilla items as deterministic recipe fixtures. */
@RunWith(Parameterized.class)
public class NeiChainIntegrationTest {

    private final String fixtureName;

    public NeiChainIntegrationTest(String fixtureName) {
        this.fixtureName = fixtureName;
    }

    @Parameterized.Parameters(name = "{0}")
    public static List<String> fixtures() {
        return Arrays.asList(
            "repeatedRecipeSlotsShareOneShortage",
            "displayBadSlabWaila",
            "displayPublishesGroupBeforeAnySelection",
            "displayFreezesWholeFilteredQueueAndStructuredRecipe",
            "displayPreservesNeiSlotsAndDeduplicatesTheirDetails",
            "displayPicturesSlotsOnceAndFallsBackToText",
            "displayTotalsRespectOutputChances",
            "displayDescribesEveryGroupRecipeAndFollowsTheGamesChoice",
            "oneFluidIsOneIconAndOneDescriptionWhateverItsAmount",
            "aRecipesRequirementsAndByproductsAreInBothTextViews",
            "iconsOfListedRecipesWaitBehindThePagesOwnAndAFullQueueSaysSo",
            "iconsOfTheLastPageGoBehindThoseOfThePageOnShow",
            "displayPageAfterAStockChangeKeepsNeiAnswersAndEqualsAFreshPage",
            "displayPageOfALargeGroupIsPutTogetherOverSeveralTicks",
            "displayPageIsFinishedAfterItsScreenClosesAndAReconnectLeavesItNoBlankIcon",
            "heldWandCharge",
            "armorReadsChargeFuelAndWearAsPercentages",
            "armorBrokenPieceIsItsIconAlone",
            "armorIconNameIgnoresChargeAndWearButFollowsTheLook",
            "armorSampleReadsOnChangeAndTwiceASecond",
            "displayTotalsArrowsAcrossInventoryStacks",
            "baublesAbsentNothingIsReadOrLogged",
            "baublesOccupiedSlotsGoOutWithTypeNameAndLevel",
            "baublesLevelCarriesItsAgeUntilTheServerSendsTheStackAgain",
            "baublesIconsAreAskedForLikeArmorAndAChangedBaublesIsOneWarning",
            "recipeCompletionCreditsInventoryAndResets",
            "typedBookmarkCraftsScaleOnlyTheSelectedRecipe",
            "inactiveBookmarkEditorLeavesKeysToNei",
            "auditAcknowledgmentBeforeDelayedSlots",
            "auditAcknowledgmentBeforeQueuedPacketsApplied",
            "auditRecipeReturnRestoresRealContainer",
            "auditSnapshotAndCraftingObserveSameWindowContents",
            "auditWrongSnapshotAndRejectionNeverAdvance",
            "auditClosingObserverDoesNotDiscardQueuedPackets",
            "auditWorldAndCommandEntryCloseOrphanedContainer",
            "auditStaleWorklistClosesServerWindowAndCannotCraft",
            "auditSessionTimeoutAndContainerChangeStopWithoutClicks",
            "auditRejectionKeepsInputBlockedUntilRepair",
            "auditRejectionBlocksCloseAndReopenUntilRepair",
            "existingIntermediatesReduceUpstreamMachineBatches",
            "finishedTargetEliminatesItsEntireChain",
            "sharedBranchesSpendInventoryOnce",
            "plainBookmarksDoNotInventStock",
            "repeatedCalculationsDoNotMutateInventoryOrTargets",
            "coproductsComeFromTheSameBatches",
            "multipleTargetsShareBatchSurplus",
            "fluidContainersUseMillibucketsAndPreserveRealInventory",
            "multipleInventoryStacksAreAllAvailable",
            "rememberedInventoryUsesCurrentPlayerAndLiveOverrides",
            "rememberedInventoryPlanningKeepsRelevantStockAfterRefresh",
            "rememberedInventoryRefreshesOnlySavedLocationAndHandlesEmpty",
            "rememberedInventoryDefaultCanBeUnsetOrCleared",
            "rememberedInventoryRoundTripKeepsWorldsAndNbtSeparate",
            "rememberedInventoryDoubleChestAndMovedContainer",
            "storageBindingSurvivesQuantityChangesAndRejectsRecycledGroupNumbers",
            "snapshotWriterKeepsLatestStateOnShutdown",
            "serverSnapshotFilesNormalizeAndMigrateLegacyAddress",
            "deepChainStopsAtOwnedIntermediate",
            "missingReusableToolsAreCountedOnceAndDisappearWhenOwned",
            "virtualCircuitConfigurationsAreAlwaysAvailable",
            "virtualCircuitsDoNotHideMissingToolsOrMaterials",
            "consumedCircuitsAndRegistryLookalikesRemainPhysical",
            "machineDisplayOrdersReadyThenRemainingRuns",
            "machineDisplayReordersAfterStockChangesWithoutChangingCrafting",
            "returnedCraftingToolsAllowBulkWithoutChangingStock",
            "returnedToolDurabilityAndSimultaneousSlotsBoundTheBatch",
            "usedToolReturnsKeepMaterialAndDamage",
            "toolChecksLeaveRealStackUntouched",
            "returnedToolPrefersItsOriginAndFallsBackSafely",
            "equalReturnedToolsKeepBothRecordedOrigins",
            "overlappingToolWearRangesDoNotSwapOrigins",
            "playerToolReturnsToItsRecordedSlot",
            "overlayRecordsEqualToolSourcesDuringActualFill",
            "returnedToolCandidatesExcludeBackpackMirrorsAndUtilitySlots",
            "rememberedToolsRemainSeparateWithoutWithdrawalEvidence",
            "oreToolPermutationsCanSupplyDifferentPhysicalTools",
            "chainRebuildsBrokenToolFromItsBookmarkedRecipe",
            "chainRebuildsToolsRepeatedlyIncludingTheirIngredients",
            "consumedContainersDoNotBecomeReusableTools",
            "cyclicRecipesLeaveAFiniteExternalSeedRequirement",
            "reusableConfigurationMustMatchMetadataAndNbt",
            "consumedConfigurationCannotBeReplacedByUntaggedStock",
            "manualCompletionCutsUpstreamWithoutDoubleCountingInventory",
            "manualHalfCompletionRoundsBatchesAndCanBeUndone",
            "manualProgressSurvivesReloadAndCanBeCleared",
            "manualFluidProgressUsesMillibuckets",
            "manualStockIsSharedAcrossBranches",
            "backpackCleanupExcludesStorageAndSupplyExcludesMirrors",
            "stationStorageDoesNotBlockButMatrixAndResultDo",
            "closedContainerCannotOverrideTheCurrentTable",
            "stationMappingTracksChestOffsetAndExcludesStorage",
            "stationDumpFillsOffscreenPartialStacksBeforeEmptySlots",
            "stationDumpFallsBackToPlayerAndLeavesUnmovableRemainder",
            "openStorageRespectsExtractionAndDeduplicates",
            "backpackOutputStorageExcludesCraftingAndUtility",
            "overflowMakesBulkSpaceAndPreservesHeldItem",
            "overflowRespectsLimitsTagsAndToolSpace",
            "overflowRefusalRestoresCursorAndStops",
            "overflowClosureSendsNoFurtherClicks",
            "navigationIdentityTracksRecipeChoicesAndQuantities",
            "navigationIdentityIgnoresInventoryAndRecordedProgress",
            "bulkOutputCapacityRespectsYieldAndRemainingDemand",
            "bulkOutputCapacitySharesSpaceAcrossCoproducts",
            "bulkOutputCapacityPreservesNbtAndRealInventory",
            "bulkOutputCapacityHandlesNonStackablesAndHugeCounts",
            "chainCraftsThreeStagesAndStopsAtExactTarget",
            "chainPreviewCanReuseInitialStepsButRechecksPhysicalStock",
            "predictedChainDoesNotSpendConfirmedBudget",
            "predictedWindowMustMatchExactSlots",
            "chainBatchesRodsBeforeConsumingPartialSupply",
            "chainUsesRecipeYieldForTwoStacksOfIntermediates",
            "chainConsumesIntermediatesWhenProducerSpaceIsBlocked",
            "chainSharesIngredientsAndBatchSurplus",
            "selectedChainExcludesOtherTargets",
            "selectedChainPreservesOwnedPartialBatches",
            "selectedIntermediateUsesCurrentDownstreamDemand",
            "chainManualStockDoesNotInventPhysicalIngredients",
            "chainPreservesExternalTargetStockWhileCrafting",
            "verifiedCraftingUpdatesConsumedAndProducedStockWithoutInventingRecords",
            "verifiedCraftingStockPersistsAndRollsBackOnSaveFailure",
            "chainPausesAtMachinesAndResumesWithTheirOutputs",
            "vanadiumSteelElectricScrewdriverNeedsLongRod",
            "vanadiumSteelElectricWrenchNeedsSmallLithiumBattery",
            "chainSkipsBlockedBranchAndRechecksAfterProgress",
            "chainCannotReplenishConsumedOutputsWithoutANewRequest");
    }

    @Test
    public void runInForgeClassLoader() throws Exception {
        List<java.net.URL> urls = new ArrayList<>();
        for (String path : System.getProperty("worklist.testClasspath")
            .split(java.io.File.pathSeparator)) {
            urls.add(
                new java.io.File(path).toURI()
                    .toURL());
        }
        try (net.minecraft.launchwrapper.LaunchClassLoader loader = new net.minecraft.launchwrapper.LaunchClassLoader(
            urls.toArray(new java.net.URL[0]))) {
            Class<?> sideClass = loader.loadClass("cpw.mods.fml.relauncher.Side");
            java.lang.reflect.Field side = loader.loadClass("cpw.mods.fml.relauncher.FMLRelaunchLog")
                .getDeclaredField("side");
            side.setAccessible(true);
            side.set(
                null,
                sideClass.getField("CLIENT")
                    .get(null));
            loader.registerTransformer("com.benbernard.machineworklist.NeiTestAccessTransformer");
            if (fixtureName.equals("overlayRecordsEqualToolSourcesDuringActualFill"))
                loader.registerTransformer("com.benbernard.machineworklist.NeiManagerTestTransformer");
            Class<?> forgeLoader = loader.loadClass("cpw.mods.fml.common.Loader");
            forgeLoader.getMethod("injectData", Object[].class)
                .invoke(
                    null,
                    new Object[] { new Object[] { "7", "99", "40", "1614", "1.7.10", "9.05",
                        new java.io.File("build/test-game"), Collections.emptyList() } });
            Class<?> fixture = loader.loadClass(getClass().getName());
            fixture.getMethod("executeFixture", String.class)
                .invoke(null, fixtureName);
        }
    }

    public static void executeFixture(String fixtureName) throws Exception {
        Bootstrap.func_151354_b();
        // A page is finished in the call that starts it, unless a fixture asks for parts.
        WorklistScreen.slice = 60_000_000_000L;
        NeiChainIntegrationTest fixture = new NeiChainIntegrationTest(fixtureName);
        NeiChainIntegrationTest.class.getMethod(fixtureName)
            .invoke(fixture);
    }

    public void heldWandCharge() {
        ItemStack stack = new ItemStack(new thaumcraft.common.items.wands.ItemWandCasting() {});
        stack.setStackDisplayName("Custom sceptre");
        var tag = stack.getTagCompound();
        tag.setString("rod", "greatwood");
        tag.setString("cap", "gold");
        tag.setBoolean("sceptre", true);
        tag.setInteger("aer", 1234);
        tag.setInteger("ordo", 7500);
        WandReadout first = WandReadout.sample(stack);
        tag.setInteger("aer", 1279);
        assertEquals(
            1234,
            first.vis.get("aer")
                .intValue());
        assertEquals(
            1279,
            WandReadout.sample(stack).vis.get("aer")
                .intValue());
        assertEquals(7500, first.capacity);
        assertEquals(
            first.capacity,
            first.vis.get("ordo")
                .intValue());
        assertEquals(
            0,
            first.vis.get("perditio")
                .intValue());
        assertEquals(6, first.vis.size());
        assertEquals("greatwood", first.rod);
        assertEquals("gold", first.cap);
        assertEquals("Custom sceptre", first.name);
        ItemStack stick = new ItemStack(Items.stick);
        stick.setTagCompound(tag);
        assertNull(WandReadout.sample(stick));
        assertNull(WandReadout.sample(null));
    }

    public void armorReadsChargeFuelAndWearAsPercentages() {
        ArmorReadoutProbe.readsChargeFuelAndWearAsPercentages();
    }

    public void armorBrokenPieceIsItsIconAlone() {
        ArmorReadoutProbe.brokenPieceIsItsIconAlone();
    }

    public void armorIconNameIgnoresChargeAndWearButFollowsTheLook() {
        ArmorReadoutProbe.iconNameIgnoresChargeAndWearButFollowsTheLook();
    }

    public void armorSampleReadsOnChangeAndTwiceASecond() {
        ArmorReadoutProbe.sampleReadsOnChangeAndTwiceASecond();
    }

    public void displayTotalsArrowsAcrossInventoryStacks() {
        EquipmentReadout.reset();
        try {
            ItemStack[] inventory = { new ItemStack(Items.arrow, 64), new ItemStack(Items.arrow, 64),
                new ItemStack(Items.arrow, 3), null };
            var initial = EquipmentReadout.sample(inventory);
            assertEquals(1, initial.size());
            assertEquals(131, initial.get(0).count);
            assertNull(initial.get(0).capacity);

            inventory[2].stackSize--;
            for (int tick = 0; tick < 10; tick++) EquipmentReadout.sample(inventory);
            assertEquals(
                130,
                EquipmentReadout.sample(inventory)
                    .get(0).count);
        } finally {
            EquipmentReadout.reset();
        }
    }

    public void baublesAbsentNothingIsReadOrLogged() {
        BaubleReadoutProbe.withoutBaublesNothingIsReadOrLogged();
    }

    public void baublesOccupiedSlotsGoOutWithTypeNameAndLevel() {
        BaubleReadoutProbe.occupiedSlotsGoOutWithTypeNameAndLevel();
    }

    public void baublesLevelCarriesItsAgeUntilTheServerSendsTheStackAgain() {
        BaubleReadoutProbe.levelCarriesItsAgeUntilTheServerSendsTheStackAgain();
    }

    public void baublesIconsAreAskedForLikeArmorAndAChangedBaublesIsOneWarning() {
        BaubleReadoutProbe.iconsAreAskedForLikeArmorAndAChangedBaublesIsOneWarning();
    }

    public void auditAcknowledgmentBeforeDelayedSlots() throws Exception {
        DesyncAuditProbe.acknowledgmentBeforeDelayedSlots();
    }

    public void auditAcknowledgmentBeforeQueuedPacketsApplied() throws Exception {
        DesyncAuditProbe.acknowledgmentBeforeQueuedPacketsApplied();
    }

    public void auditSnapshotAndCraftingObserveSameWindowContents() throws Exception {
        DesyncAuditProbe.snapshotAndCraftingObserveSameWindowContents();
    }

    public void auditRecipeReturnRestoresRealContainer() throws Exception {
        DesyncAuditProbe.recipeReturnRestoresRealContainer();
    }

    public void auditWrongSnapshotAndRejectionNeverAdvance() {
        DesyncAuditProbe.wrongSnapshotAndRejectionNeverAdvance();
    }

    public void auditClosingObserverDoesNotDiscardQueuedPackets() {
        DesyncAuditProbe.closingObserverDoesNotDiscardQueuedPackets();
    }

    public void auditWorldAndCommandEntryCloseOrphanedContainer() throws Exception {
        DesyncAuditProbe.worldAndCommandEntryCloseOrphanedContainer();
    }

    public void auditStaleWorklistClosesServerWindowAndCannotCraft() throws Exception {
        DesyncAuditProbe.staleWorklistClosesServerWindowAndCannotCraft();
    }

    public void overlayRecordsEqualToolSourcesDuringActualFill() throws Exception {
        DesyncAuditProbe.overlayRecordsEqualToolSourcesDuringActualFill();
    }

    public void auditRejectionKeepsInputBlockedUntilRepair() throws Exception {
        DesyncAuditProbe.rejectionKeepsInputBlockedUntilRepair();
    }

    public void auditRejectionBlocksCloseAndReopenUntilRepair() throws Exception {
        DesyncAuditProbe.rejectionBlocksCloseAndReopenUntilRepair();
    }

    public void auditSessionTimeoutAndContainerChangeStopWithoutClicks() throws Exception {
        DesyncAuditProbe.sessionTimeoutAndContainerChangeStopWithoutClicks();
    }

    public void backpackCleanupExcludesStorageAndSupplyExcludesMirrors() {
        List<net.minecraft.inventory.Slot> slots = new ArrayList<>();
        BackpackCraftingOverlay overlay = new BackpackCraftingOverlay();
        for (int i = 0; i < 100; i++) {
            net.minecraft.inventory.Slot slot = new net.minecraft.inventory.Slot(null, i, 0, 0);
            slot.slotNumber = i;
            slots.add(slot);
            assertEquals(i < 84, overlay.canMoveFrom(slot, null));
        }
        java.util.Set<net.minecraft.inventory.Slot> cleanup = BackpackCraftingOverlay.craftingSlots(slots);
        assertEquals(9, cleanup.size());
        for (int i = 0; i < 100; i++) {
            assertEquals(
                Arrays.asList(65, 66, 67, 73, 74, 75, 81, 82, 83)
                    .contains(i),
                cleanup.contains(slots.get(i)));
        }
    }

    public void returnedToolCandidatesExcludeBackpackMirrorsAndUtilitySlots() {
        net.minecraft.inventory.Container container = new net.minecraft.inventory.Container() {

            public boolean canInteractWith(net.minecraft.entity.player.EntityPlayer player) {
                return true;
            }
        };
        for (int i = 0; i < 100; i++) {
            net.minecraft.inventory.Slot slot = new net.minecraft.inventory.Slot(null, i, 0, 0);
            slot.slotNumber = i;
            container.inventorySlots.add(slot);
        }
        List<net.minecraft.inventory.Slot> physical = CraftingToolReturns.physicalSlots(container, true);
        assertEquals(75, physical.size());
        for (int i = 0; i < 100; i++) assertEquals(
            i < 36 || i >= 36 && i < 84
                && !Arrays.asList(65, 66, 67, 73, 74, 75, 81, 82, 83)
                    .contains(i),
            physical.contains(container.getSlot(i)));
        TableFixture table = new TableFixture(122);
        for (net.minecraft.inventory.Slot slot : CraftingToolReturns.physicalSlots(table, false)) {
            assertFalse(slot.inventory instanceof net.minecraft.inventory.InventoryCrafting);
            assertFalse(slot instanceof net.minecraft.inventory.SlotCrafting);
        }
    }

    public void stationStorageDoesNotBlockButMatrixAndResultDo() {
        TableFixture table = new TableFixture(122);
        FixtureGui gui = new FixtureGui(table);
        table.storage.setInventorySlotContents(0, new ItemStack(Items.diamond, 64));
        table.player.setInventorySlotContents(0, new ItemStack(Items.iron_ingot, 64));
        for (net.minecraft.inventory.Slot slot : table.inventorySlots)
            assertFalse(CraftingInventory.occupiedCraftingSlot(gui, slot, table));
        table.matrix.setInventorySlotContents(4, new ItemStack(Items.stick));
        assertTrue(CraftingInventory.occupiedCraftingSlot(gui, table.getSlot(5), table));
        table.matrix.setInventorySlotContents(4, null);
        table.result.setInventorySlotContents(0, new ItemStack(Items.gold_ingot));
        assertTrue(CraftingInventory.occupiedCraftingSlot(gui, table.getSlot(0), table));
        assertEquals(64, table.storage.getStackInSlot(0).stackSize);
    }

    public void closedContainerCannotOverrideTheCurrentTable() {
        TableFixture closed = new TableFixture(0);
        closed.matrix.setInventorySlotContents(0, new ItemStack(Items.stick));
        TableFixture current = new TableFixture(122);
        FixtureGui oldGui = new FixtureGui(closed), currentGui = new FixtureGui(current);
        assertNull(CraftingInventory.activeGui(oldGui, current));
        assertFalse(CraftingInventory.backpack(oldGui, current));
        assertSame(currentGui, CraftingInventory.activeGui(currentGui, current));
        assertNull(CraftingInventory.activeGui(currentGui, null));
        for (net.minecraft.inventory.Slot slot : current.inventorySlots)
            assertFalse(CraftingInventory.occupiedCraftingSlot(currentGui, slot, current));
        assertEquals(1, closed.matrix.getStackInSlot(0).stackSize);
    }

    public void stationMappingTracksChestOffsetAndExcludesStorage() {
        for (int offset : new int[] { 0, 122, 134 }) {
            TableFixture table = new TableFixture(offset);
            FixtureGui gui = new FixtureGui(table);
            StationCraftingOverlay overlay = new StationCraftingOverlay(table);
            List<codechicken.nei.PositionedStack> ingredients = new ArrayList<>();
            for (int i = 0; i < 9; i++) ingredients.add(
                new codechicken.nei.PositionedStack(new ItemStack(Items.iron_ingot), 25 + i % 3 * 18, 6 + i / 3 * 18));
            ShapedRecipeHandler handler = new ShapedRecipeHandler(new ItemStack(Items.gold_ingot)) {

                @Override
                public List<codechicken.nei.PositionedStack> getIngredientStacks(int recipe) {
                    return ingredients;
                }
            };
            assertTrue(overlay.canFillCraftingGrid(gui, handler, 0));
            net.minecraft.inventory.Slot[][] mapped = overlay.mapIngredSlots(gui, ingredients);
            for (int i = 0; i < 9; i++) {
                assertEquals(1, mapped[i].length);
                assertSame(table.getSlot(i + 1), mapped[i][0]);
            }
            assertEquals(
                9,
                overlay.getCraftMatrixSlots(gui, handler)
                    .size());
            assertTrue(overlay.canMoveFrom(table.getSlot(10), gui));
            assertTrue(overlay.canMoveFrom(table.getSlot(11), gui));
            table.storage.setInventorySlotContents(0, new ItemStack(Items.iron_ingot, 64));
            table.player.setInventorySlotContents(0, new ItemStack(Items.iron_ingot, 9));
            assertEquals(
                73,
                table.inventorySlots.stream()
                    .filter(slot -> slot.getHasStack() && overlay.canMoveFrom(slot, gui))
                    .mapToInt(slot -> slot.getStack().stackSize)
                    .sum());
            ingredients.add(new codechicken.nei.PositionedStack(new ItemStack(Items.stick), 79, 6));
            assertFalse(overlay.canFillCraftingGrid(gui, handler, 0));
            assertEquals(64, table.storage.getStackInSlot(0).stackSize);
            assertEquals(9, table.player.getStackInSlot(0).stackSize);
        }
    }

    public void stationDumpFillsOffscreenPartialStacksBeforeEmptySlots() {
        TableFixture table = new TableFixture(122, 400);
        table.matrix.setInventorySlotContents(0, new ItemStack(Items.iron_ingot, 11));
        table.storage.setInventorySlotContents(399, new ItemStack(Items.iron_ingot, 60));
        net.minecraft.inventory.Slot hidden = new net.minecraft.inventory.Slot(table.storage, 399, -1000, -1000) {

            @Override
            public boolean func_111238_b() {
                return false;
            }
        };
        table.inventorySlots.set(409, hidden);
        table.result.setInventorySlotContents(0, new ItemStack(Items.gold_ingot));
        OverflowFixture clicks = new OverflowFixture();
        CraftingSpace.Plan first = CraftingSpace.planGridDump(table, null, 1);
        assertSame(hidden, first.moves.get(0).placements.get(0).slot);
        assertTrue(first.execute(clicks));
        assertEquals(64, table.storage.getStackInSlot(399).stackSize);
        assertEquals(7, table.matrix.getStackInSlot(0).stackSize);
        assertNull(clicks.cursor);
        CraftingSpace.Plan second = CraftingSpace.planGridDump(table, null, 16);
        assertTrue(second.execute(clicks));
        assertEquals(7, table.storage.getStackInSlot(0).stackSize);
        assertNull(table.matrix.getStackInSlot(0));
        assertNull(table.player.getStackInSlot(0));
        assertSame(
            Items.gold_ingot,
            table.result.getStackInSlot(0)
                .getItem());
    }

    public void stationDumpFallsBackToPlayerAndLeavesUnmovableRemainder() {
        TableFixture table = new TableFixture(122, 27);
        for (int i = 0; i < 27; i++) table.storage.setInventorySlotContents(i, new ItemStack(Items.stick, 64));
        table.storage.setInventorySlotContents(26, new ItemStack(Items.iron_ingot, 62));
        table.player.setInventorySlotContents(0, new ItemStack(Items.iron_ingot, 61));
        table.matrix.setInventorySlotContents(0, new ItemStack(Items.iron_ingot, 8));
        OverflowFixture clicks = new OverflowFixture();
        CraftingSpace.Plan plan = CraftingSpace.planGridDump(table, null, 16);
        assertTrue(plan.execute(clicks));
        assertEquals(64, table.storage.getStackInSlot(26).stackSize);
        assertEquals(64, table.player.getStackInSlot(0).stackSize);
        assertEquals(3, table.matrix.getStackInSlot(0).stackSize);
        assertNull(clicks.cursor);
        assertTrue(CraftingSpace.planGridDump(table, null, 16).moves.isEmpty());
    }

    public void openStorageRespectsExtractionAndDeduplicates() {
        TableFixture table = new TableFixture(122);
        net.minecraft.inventory.Slot locked = new net.minecraft.inventory.Slot(table.storage, 0, 0, 0) {

            @Override
            public boolean canTakeStack(net.minecraft.entity.player.EntityPlayer player) {
                return false;
            }
        };
        locked.slotNumber = 10;
        table.inventorySlots.set(10, locked);
        table.inventorySlots.add(new net.minecraft.inventory.Slot(table.storage, 0, 0, 0));
        table.storage.setInventorySlotContents(0, new ItemStack(Items.iron_ingot, 64));
        List<net.minecraft.inventory.Slot> storage = ContainerStorage.slots(table, false);
        assertEquals(1, storage.size());
        assertFalse(new StationCraftingOverlay(table).canMoveFrom(locked, new FixtureGui(table)));
        List<ItemStack> stock = new ArrayList<>();
        CraftingInventory.appendStorage(stock, storage, null);
        assertNull(stock.get(0));
        table.inventorySlots.set(10, new net.minecraft.inventory.Slot(table.storage, 0, 0, 0));
        stock.clear();
        CraftingInventory.appendStorage(stock, ContainerStorage.slots(table, false), null);
        assertEquals(64, stock.get(0).stackSize);
        stock.get(0).stackSize = 1;
        assertEquals(64, table.storage.getStackInSlot(0).stackSize);
    }

    public void backpackOutputStorageExcludesCraftingAndUtility() {
        TableFixture table = new TableFixture(0);
        table.inventorySlots.clear();
        net.minecraft.inventory.InventoryBasic storage = new net.minecraft.inventory.InventoryBasic("Bag", false, 100);
        for (int i = 0; i < 100; i++) {
            net.minecraft.inventory.Slot slot = new net.minecraft.inventory.Slot(storage, i, 0, 0);
            slot.slotNumber = i;
            table.inventorySlots.add(slot);
        }
        List<net.minecraft.inventory.Slot> destinations = ContainerStorage.outputSlots(table, true);
        assertEquals(39, destinations.size());
        for (net.minecraft.inventory.Slot slot : destinations) {
            assertTrue(slot.slotNumber >= 36 && slot.slotNumber < 84);
            assertFalse(BackpackLayout.craftingStorage(slot.slotNumber));
        }
    }

    private static final class OverflowFixture implements CraftingSpace.Transfer {

        final net.minecraft.entity.player.InventoryPlayer inventory = new net.minecraft.entity.player.InventoryPlayer(
            null);
        final net.minecraft.inventory.InventoryBasic extra = new net.minecraft.inventory.InventoryBasic(
            "Storage",
            false,
            4);
        final List<net.minecraft.inventory.Slot> sources = new ArrayList<>();
        final List<net.minecraft.inventory.Slot> targets = new ArrayList<>();
        ItemStack cursor;
        int clicks;
        int refuse = -1;
        int closeAfter = -1;

        OverflowFixture() {
            for (int i = 0; i < 36; i++) {
                inventory.mainInventory[i] = new ItemStack(Items.iron_ingot, 64);
                sources.add(new net.minecraft.inventory.Slot(inventory, i, 0, 0));
            }
            for (int i = 0; i < 4; i++) targets.add(new net.minecraft.inventory.Slot(extra, i, 0, 0));
        }

        CraftingSpace.Plan plan(int tools) {
            return CraftingSpace.plan(
                inventory.mainInventory,
                sources,
                targets,
                Arrays.asList(capacityOutput(new ItemStack(Items.gold_ingot), 1)),
                64,
                tools,
                0,
                null);
        }

        public boolean active() {
            return closeAfter < 0 || clicks < closeAfter;
        }

        public ItemStack cursor() {
            return cursor;
        }

        public net.minecraft.entity.player.EntityPlayer player() {
            return null;
        }

        public void click(net.minecraft.inventory.Slot slot) {
            assertTrue(active());
            if (++clicks == refuse) return;
            if (cursor == null) {
                cursor = slot.getStack();
                slot.putStack(null);
            } else {
                ItemStack prior = slot.getStack();
                assertTrue(prior == null || prior.isItemEqual(cursor));
                int amount = Math.min(
                    cursor.stackSize,
                    Math.min(slot.getSlotStackLimit(), cursor.getMaxStackSize())
                        - (prior == null ? 0 : prior.stackSize));
                if (prior == null) {
                    prior = cursor.copy();
                    prior.stackSize = amount;
                    slot.putStack(prior);
                } else prior.stackSize += amount;
                cursor.stackSize -= amount;
                if (cursor.stackSize == 0) cursor = null;
            }
        }

        int total() {
            int count = cursor == null ? 0 : cursor.stackSize;
            for (net.minecraft.inventory.Slot slot : sources)
                if (slot.getHasStack()) count += slot.getStack().stackSize;
            for (net.minecraft.inventory.Slot slot : targets)
                if (slot.getHasStack()) count += slot.getStack().stackSize;
            return count;
        }
    }

    public void overflowMakesBulkSpaceAndPreservesHeldItem() {
        OverflowFixture fixture = new OverflowFixture();
        ItemStack held = fixture.inventory.mainInventory[0];
        int total = fixture.total();
        CraftingSpace.Plan plan = fixture.plan(1);
        assertEquals(64, plan.batches);
        assertEquals(2, plan.moves.size());
        assertEquals(total, fixture.total()); // Preview is read-only.
        assertTrue(plan.execute(fixture));
        assertEquals(total, fixture.total());
        assertSame(held, fixture.inventory.mainInventory[0]);
        assertEquals(
            64,
            CraftingAvailability.outputCapacity(
                fixture.inventory.mainInventory,
                Arrays.asList(capacityOutput(new ItemStack(Items.gold_ingot), 1)),
                64,
                1));
        assertNull(fixture.cursor);
        assertEquals(4, fixture.clicks); // Whole stacks; no per-output click loop.
    }

    public void overflowRespectsLimitsTagsAndToolSpace() {
        OverflowFixture fixture = new OverflowFixture();
        fixture.targets.clear();
        for (int i = 0; i < 4; i++) fixture.targets.add(new net.minecraft.inventory.Slot(fixture.extra, i, 0, 0) {

            @Override
            public int getSlotStackLimit() {
                return 16;
            }

            @Override
            public boolean isItemValid(ItemStack item) {
                return item.getItem() == Items.iron_ingot;
            }
        });
        CraftingSpace.Plan plan = fixture.plan(0);
        assertEquals(64, plan.batches);
        assertEquals(4, plan.moves.get(0).placements.size());
        int total = fixture.total();
        assertTrue(plan.execute(fixture));
        assertEquals(total, fixture.total());
        for (net.minecraft.inventory.Slot slot : fixture.targets) assertEquals(16, slot.getStack().stackSize);
        fixture = new OverflowFixture();
        fixture.targets.subList(1, 4)
            .clear();
        assertEquals(0, fixture.plan(1).batches); // One freed slot cannot hold output plus returned tool.
        assertTrue(fixture.plan(1).moves.isEmpty());
        ItemStack tagged = new ItemStack(Items.iron_ingot, 1);
        tagged.setTagCompound(new net.minecraft.nbt.NBTTagCompound());
        tagged.getTagCompound()
            .setString("owner", "other");
        fixture.extra.setInventorySlotContents(0, tagged);
        assertEquals(0, fixture.plan(0).batches); // Same item with different NBT cannot merge.
        fixture.extra.setInventorySlotContents(0, null);
        fixture.targets.set(0, new net.minecraft.inventory.Slot(fixture.extra, 0, 0, 0) {

            @Override
            public boolean canTakeStack(net.minecraft.entity.player.EntityPlayer player) {
                return false;
            }
        });
        assertEquals(0, fixture.plan(0).batches);
    }

    public void overflowRefusalRestoresCursorAndStops() {
        OverflowFixture fixture = new OverflowFixture();
        CraftingSpace.Plan plan = fixture.plan(0);
        int total = fixture.total();
        fixture.refuse = 2;
        assertFalse(plan.execute(fixture));
        assertNull(fixture.cursor);
        assertEquals(total, fixture.total());
        assertEquals(3, fixture.clicks);
        assertEquals(64, fixture.inventory.mainInventory[9].stackSize);
    }

    public void overflowClosureSendsNoFurtherClicks() {
        OverflowFixture fixture = new OverflowFixture();
        CraftingSpace.Plan plan = fixture.plan(0);
        int total = fixture.total();
        fixture.closeAfter = 1;
        assertFalse(plan.execute(fixture));
        assertEquals(1, fixture.clicks);
        assertEquals(total, fixture.total());
        assertEquals(64, fixture.cursor.stackSize); // Left for the actual container to handle; never dropped.
    }

    public void navigationIdentityTracksRecipeChoicesAndQuantities() {
        List<BookmarkItem> source = new ArrayList<>();
        recipe(source, "wire", Items.gold_ingot, 1, 4, Items.iron_ingot, 2);
        String identity = new WorklistPlan(1, source).snapshotKey();
        assertEquals(identity, new WorklistPlan(1, source).snapshotKey());
        assertNotEquals(identity, new WorklistPlan(2, source).snapshotKey());
        List<BookmarkItem> changedRecipe = new ArrayList<>();
        recipe(changedRecipe, "other wire recipe", Items.gold_ingot, 1, 4, Items.stick, 2);
        assertNotEquals(identity, new WorklistPlan(1, changedRecipe).snapshotKey());
        List<BookmarkItem> changedQuantity = new ArrayList<>();
        recipe(changedQuantity, "wire", Items.gold_ingot, 1, 5, Items.iron_ingot, 2);
        assertNotEquals(identity, new WorklistPlan(1, changedQuantity).snapshotKey());
    }

    public void navigationIdentityIgnoresInventoryAndRecordedProgress() {
        List<BookmarkItem> source = new ArrayList<>();
        recipe(source, "wire", Items.gold_ingot, 1, 4, Items.iron_ingot, 2);
        WorklistPlan plan = new WorklistPlan(1, source);
        String identity = plan.snapshotKey();
        plan.remainingChain(new ItemStack[] { new ItemStack(Items.gold_ingot, 2) });
        plan.completed.put(WorklistPlan.outputKey(BookmarkItem.of(1, new ItemStack(Items.gold_ingot))), 3L);
        plan.remainingChain(new ItemStack[0]);
        assertEquals(identity, plan.snapshotKey());
    }

    /** Installed TConstruct 1.13.57 uses an InventoryCrafting subclass and SlotCrafting result. */
    private static final class TableFixture extends net.minecraft.inventory.Container {

        final net.minecraft.inventory.InventoryCrafting matrix = new net.minecraft.inventory.InventoryCrafting(
            this,
            3,
            3) {};
        final net.minecraft.inventory.InventoryCraftResult result = new net.minecraft.inventory.InventoryCraftResult();
        final net.minecraft.inventory.InventoryBasic storage;
        final net.minecraft.entity.player.InventoryPlayer player = new net.minecraft.entity.player.InventoryPlayer(
            null);

        TableFixture(int offset) {
            this(offset, 1);
        }

        TableFixture(int offset, int storageSize) {
            storage = new net.minecraft.inventory.InventoryBasic("Attached storage", false, storageSize);
            addSlotToContainer(new net.minecraft.inventory.SlotCrafting(null, matrix, result, 0, 124 + offset, 35));
            for (int i = 0; i < 9; i++) addSlotToContainer(
                new net.minecraft.inventory.Slot(matrix, i, 30 + offset + i % 3 * 18, 17 + i / 3 * 18));
            for (int i = 0; i < storageSize; i++)
                addSlotToContainer(new net.minecraft.inventory.Slot(storage, i, 30, 17));
            addSlotToContainer(new net.minecraft.inventory.Slot(player, 0, 8 + offset, 84));
        }

        @Override
        public boolean canInteractWith(net.minecraft.entity.player.EntityPlayer player) {
            return true;
        }
    }

    private static final class FixtureGui extends net.minecraft.client.gui.inventory.GuiContainer {

        FixtureGui(net.minecraft.inventory.Container container) {
            super(container);
        }

        @Override
        protected void drawGuiContainerBackgroundLayer(float ticks, int x, int y) {}
    }

    private static BookmarkItem capacityOutput(ItemStack stack, int yield) {
        BookmarkItem output = BookmarkItem.of(0, stack);
        output.factor = yield;
        return output;
    }

    public void bulkOutputCapacityRespectsYieldAndRemainingDemand() {
        List<BookmarkItem> outputs = Arrays.asList(capacityOutput(new ItemStack(Items.gold_ingot), 4));
        ItemStack[] slots = { new ItemStack(Items.gold_ingot, 60), null };
        assertEquals(17, CraftingAvailability.outputCapacity(slots, outputs, 100));
        assertEquals(3, CraftingAvailability.outputCapacity(slots, outputs, 3));
        assertEquals(1, CraftingAvailability.outputCapacity(slots, outputs, 100, 1));
        assertEquals(0, CraftingAvailability.outputCapacity(slots, outputs, 100, 2));
        assertEquals(
            0,
            CraftingAvailability.outputCapacity(new ItemStack[] { new ItemStack(Items.gold_ingot, 62) }, outputs, 100));
    }

    public void bulkOutputCapacitySharesSpaceAcrossCoproducts() {
        List<BookmarkItem> outputs = Arrays.asList(
            capacityOutput(new ItemStack(Items.gold_ingot), 4),
            capacityOutput(new ItemStack(Items.diamond), 1));
        assertEquals(16, CraftingAvailability.outputCapacity(new ItemStack[2], outputs, 100));
        assertEquals(0, CraftingAvailability.outputCapacity(new ItemStack[1], outputs, 100));
    }

    public void bulkOutputCapacityPreservesNbtAndRealInventory() {
        ItemStack tagged = new ItemStack(Items.gold_ingot, 60);
        tagged.setTagCompound(new net.minecraft.nbt.NBTTagCompound());
        tagged.getTagCompound()
            .setInteger("configuration", 1);
        ItemStack[] slots = { tagged };
        assertEquals(
            0,
            CraftingAvailability
                .outputCapacity(slots, Arrays.asList(capacityOutput(new ItemStack(Items.gold_ingot), 1)), 100));
        assertEquals(
            4,
            CraftingAvailability.outputCapacity(slots, Arrays.asList(capacityOutput(tagged.copy(), 1)), 100));
        assertEquals(60, tagged.stackSize);
        assertEquals(
            1,
            tagged.getTagCompound()
                .getInteger("configuration"));
    }

    public void bulkOutputCapacityHandlesNonStackablesAndHugeCounts() {
        assertEquals(
            3,
            CraftingAvailability.outputCapacity(
                new ItemStack[3],
                Arrays.asList(capacityOutput(new ItemStack(Items.iron_pickaxe), 1)),
                Long.MAX_VALUE));
        assertEquals(
            16,
            CraftingAvailability.outputCapacity(
                new ItemStack[1],
                Arrays.asList(capacityOutput(new ItemStack(Items.gold_ingot), 4)),
                Long.MAX_VALUE));
    }

    public void existingIntermediatesReduceUpstreamMachineBatches() {
        List<BookmarkItem> chain = new ArrayList<>();
        RecipeId wire = recipe(chain, "wiremill", Items.gold_ingot, 2, 1, Items.iron_ingot, 1);
        RecipeId component = recipe(chain, "assembler", Items.redstone, 1, 1, Items.gold_ingot, 3);
        RecipeId target = recipe(chain, "target", Items.diamond, 1, 2, Items.redstone, 2);
        RecipeChainMath math = new WorklistPlan(1, chain).remainingChain(
            new ItemStack[] { new ItemStack(Items.gold_ingot, 5), new ItemStack(Items.redstone, 1),
                new ItemStack(Items.iron_ingot, 64) });
        assertEquals(2, runs(math, wire));
        assertEquals(3, runs(math, component));
        assertEquals(2, runs(math, target));
    }

    public void finishedTargetEliminatesItsEntireChain() {
        List<BookmarkItem> chain = new ArrayList<>();
        RecipeId wire = recipe(chain, "wiremill", Items.gold_ingot, 2, 1, Items.iron_ingot, 1);
        RecipeId target = recipe(chain, "target", Items.diamond, 1, 2, Items.gold_ingot, 3);
        RecipeChainMath math = new WorklistPlan(1, chain)
            .remainingChain(new ItemStack[] { new ItemStack(Items.diamond, 2) });
        assertEquals(0, runs(math, wire));
        assertEquals(0, runs(math, target));
    }

    public void sharedBranchesSpendInventoryOnce() {
        List<BookmarkItem> chain = new ArrayList<>();
        RecipeId wire = recipe(chain, "wiremill", Items.gold_ingot, 2, 1, Items.iron_ingot, 1);
        RecipeId left = recipe(chain, "left", Items.diamond, 1, 1, Items.gold_ingot, 2);
        RecipeId right = recipe(chain, "right", Items.redstone, 1, 1, Items.gold_ingot, 3);
        recipe(chain, "target", Items.emerald, 1, 1, new ItemStack(Items.diamond, 2), new ItemStack(Items.redstone, 2));
        RecipeChainMath math = new WorklistPlan(1, chain)
            .remainingChain(new ItemStack[] { new ItemStack(Items.gold_ingot, 4) });
        assertEquals(3, runs(math, wire));
        assertEquals(2, runs(math, left));
        assertEquals(2, runs(math, right));
    }

    public void plainBookmarksDoNotInventStock() {
        List<BookmarkItem> chain = new ArrayList<>();
        RecipeId wire = recipe(chain, "wiremill", Items.gold_ingot, 2, 1, Items.iron_ingot, 1);
        recipe(chain, "target", Items.diamond, 1, 2, Items.gold_ingot, 3);
        chain.add(BookmarkItem.of(1, new ItemStack(Items.gold_ingot, 64)));
        assertEquals(3, runs(new WorklistPlan(1, chain).remainingChain(new ItemStack[0]), wire));
    }

    public void repeatedCalculationsDoNotMutateInventoryOrTargets() {
        List<BookmarkItem> chain = new ArrayList<>();
        RecipeId target = recipe(chain, "target", Items.diamond, 1, 10, Items.gold_ingot, 3);
        WorklistPlan plan = new WorklistPlan(1, chain);
        ItemStack[] inventory = { new ItemStack(Items.diamond, 3) };
        assertEquals(7, runs(plan.remainingChain(inventory), target));
        assertEquals(7, runs(plan.remainingChain(inventory), target));
        assertEquals(10, runs(plan.remainingChain(new ItemStack[0]), target));
        assertEquals(3, inventory[0].stackSize);
        assertEquals(10, chain.get(0).amount);
    }

    public void coproductsComeFromTheSameBatches() {
        List<BookmarkItem> chain = new ArrayList<>();
        RecipeId separator = recipe(chain, "separator", Items.gold_ingot, 2, 1, Items.iron_ingot, 1);
        ItemStack byproduct = new ItemStack(Items.redstone, 3);
        chain.add(
            BookmarkItem.of(
                1,
                byproduct,
                3,
                separator,
                BookmarkItemType.RESULT,
                BookmarkItem.generatePermutations(byproduct, (codechicken.nei.recipe.Recipe) null)));
        recipe(
            chain,
            "target",
            Items.diamond,
            1,
            1,
            new ItemStack(Items.gold_ingot, 4),
            new ItemStack(Items.redstone, 6));
        RecipeChainMath math = new WorklistPlan(1, chain).remainingChain(new ItemStack[0]);
        assertEquals(2, runs(math, separator));
    }

    public void multipleTargetsShareBatchSurplus() {
        List<BookmarkItem> chain = new ArrayList<>();
        RecipeId wire = recipe(chain, "wiremill", Items.gold_ingot, 4, 1, Items.iron_ingot, 1);
        recipe(chain, "target-one", Items.diamond, 1, 2, Items.gold_ingot, 1);
        recipe(chain, "target-two", Items.emerald, 1, 3, Items.gold_ingot, 1);
        RecipeChainMath math = new WorklistPlan(1, chain).remainingChain(new ItemStack[0]);
        assertEquals(2, runs(math, wire));
    }

    public void fluidContainersUseMillibucketsAndPreserveRealInventory() {
        List<BookmarkItem> chain = new ArrayList<>();
        recipe(chain, "fluid-consumer", Items.diamond, 1, 3, Items.water_bucket, 2);
        ItemStack[] inventory = { new ItemStack(Items.water_bucket, 2) };
        RecipeChainMath math = new WorklistPlan(1, chain).remainingChain(inventory);
        BookmarkItem water = math.recipeIngredients.get(0);
        assertEquals(2000, water.factor);
        assertEquals(6000, water.amount);
        assertEquals(Long.valueOf(4000), math.requiredAmount.get(water));
        assertEquals(2, inventory[0].stackSize);
        RecipeChainMath mixedContainers = new WorklistPlan(1, chain).remainingChain(
            new ItemStack[] { new ItemStack(Items.water_bucket, 1), new ItemStack(Items.potionitem, 1) });
        assertEquals(Long.valueOf(4000), mixedContainers.requiredAmount.get(mixedContainers.recipeIngredients.get(0)));
    }

    public void multipleInventoryStacksAreAllAvailable() {
        List<BookmarkItem> chain = new ArrayList<>();
        RecipeId target = recipe(chain, "target", Items.diamond, 1, 100, Items.gold_ingot, 1);
        ItemStack[] inventory = { new ItemStack(Items.diamond, 64), new ItemStack(Items.diamond, 36) };
        assertEquals(0, runs(new WorklistPlan(1, chain).remainingChain(inventory), target));
        assertEquals(64, inventory[0].stackSize);
        assertEquals(36, inventory[1].stackSize);
    }

    public void rememberedInventoryUsesCurrentPlayerAndLiveOverrides() throws Exception {
        List<BookmarkItem> recipes = new ArrayList<>();
        RecipeId target = recipe(recipes, "snapshot target", Items.diamond, 1, 12, Items.gold_ingot, 1);
        WorklistPlan plan = new WorklistPlan(1, recipes);
        InventorySnapshots storage = new InventorySnapshots();
        storage.capture(saved("chest", 1, new ItemStack(Items.diamond, 4)), "example");
        ItemStack[] player = { new ItemStack(Items.diamond, 3) };
        ItemStack[] combined = storage.accounting("example", player, null, snapshot -> snapshot.missing);
        assertEquals(5, runs(plan.remainingChain(combined), target));
        player[0].stackSize = 5;
        combined = storage.accounting("example", player, null, snapshot -> snapshot.missing);
        assertEquals(3, runs(plan.remainingChain(combined), target));
        combined[1].stackSize = 99;
        assertEquals(4, storage.selected("example").contents[0].stackSize);
        ItemStack[] live = InventorySnapshots.combine(player, new ItemStack[] { new ItemStack(Items.diamond, 2) });
        combined = storage.accounting("example", player, live, snapshot -> snapshot.missing);
        assertEquals(5, runs(plan.remainingChain(combined), target));
        assertSame(live, storage.accounting("example", player, live, snapshot -> snapshot.missing));
        assertSame(player, storage.accounting("unrelated", player, null, snapshot -> snapshot.missing));

        List<BookmarkItem> ingredients = new ArrayList<>();
        RecipeId craft = recipe(ingredients, "physical readiness", Items.gold_ingot, 1, 12, Items.diamond, 1);
        cacheHandler(craft, new ShapedRecipeHandler(new ItemStack(Items.gold_ingot)));
        ItemStack[] planned = storage.accounting("example", player, null, snapshot -> snapshot.missing);
        WorklistPlan.Step step = new WorklistPlan(1, ingredients).calculate(planned)
            .get(0);
        assertEquals(9, step.readyRuns);
        assertEquals(5, WorklistPlan.physicalReadiness(step, player));
    }

    public void rememberedInventoryRefreshesOnlySavedLocationAndHandlesEmpty() {
        InventorySnapshots storage = new InventorySnapshots();
        assertFalse(refresh(storage, saved("chest", 1), true));
        storage.capture(saved("chest", 2, new ItemStack(Items.diamond, 4)), "example");
        assertFalse(refresh(storage, saved("different chest", 3), true));
        assertFalse(refresh(storage, saved("chest", 4, new ItemStack(Items.diamond, 4)), false));
        assertEquals(2, storage.selected("example").seen);
        assertTrue(refresh(storage, saved("chest", 5, new ItemStack(Items.diamond, 4)), true));
        assertEquals(5, storage.selected("example").seen);
        assertTrue(refresh(storage, saved("chest", 6), true));
        assertEquals(0, storage.selected("example").contents.length);
        assertEquals(6, storage.selected("example").seen);
    }

    public void rememberedInventoryPlanningKeepsRelevantStockAfterRefresh() {
        List<BookmarkItem> recipes = new ArrayList<>();
        RecipeId target = recipe(recipes, "snapshot target", Items.diamond, 1, 12, Items.gold_ingot, 1);
        WorklistPlan plan = new WorklistPlan(1, recipes);
        InventorySnapshots storage = new InventorySnapshots();
        ItemStack[] contents = new ItemStack[400];
        Arrays.fill(contents, new ItemStack(Items.coal, 64));
        contents[0] = new ItemStack(Items.gold_ingot, 5);
        contents[399] = new ItemStack(Items.diamond, 4);
        storage.capture(saved("chest", 1, contents), "group");
        ItemStack[] player = { new ItemStack(Items.diamond, 3) };
        ItemStack[] planning = storage.accounting("group", player, null, stack -> false, plan::relevantRememberedStock);
        assertEquals(3, planning.length);
        assertEquals(5, runs(plan.remainingChain(planning), target));
        assertEquals(400, storage.selected("group").contents.length);

        assertTrue(refresh(storage, saved("chest", 2, new ItemStack(Items.diamond, 1)), true));
        planning = storage.accounting("group", player, null, stack -> false, plan::relevantRememberedStock);
        assertEquals(2, planning.length);
        assertEquals(8, runs(plan.remainingChain(planning), target));

        List<BookmarkItem> fluidRecipes = new ArrayList<>();
        recipe(fluidRecipes, "fluid target", Items.diamond, 1, 1, Items.water_bucket, 1);
        ItemStack[] fluidStock = { new ItemStack(Items.potionitem) };
        assertSame(fluidStock, new WorklistPlan(1, fluidRecipes).relevantRememberedStock(fluidStock));
    }

    public void rememberedInventoryDefaultCanBeUnsetOrCleared() {
        InventorySnapshots storage = new InventorySnapshots();
        storage.capture(saved("one", 1), "group A");
        storage.capture(saved("two", 2), "group B");
        storage.defaultLocation = "two";
        assertEquals("two", storage.selected("group A").location);
        assertEquals("two", storage.selected("new group").location);
        storage.defaultLocation = "";
        assertEquals("one", storage.selected("group A").location);
        assertNull(storage.selected("new group"));
        storage.defaultLocation = "two";
        storage.clear("two");
        assertEquals("", storage.defaultLocation);
        assertNull(storage.selected("group B"));
        assertEquals("one", storage.selected("group A").location);
        storage.clear("one");
        assertNull(storage.selected("group A"));
    }

    public void rememberedInventoryRoundTripKeepsWorldsAndNbtSeparate() throws Exception {
        java.nio.file.Path directory = java.nio.file.Files.createTempDirectory("machineworklist-snapshots");
        java.nio.file.Path first = WorklistPosition.file(directory, "local:world");
        java.nio.file.Path second = WorklistPosition.file(directory, "server:world");
        try {
            InventorySnapshots storage = new InventorySnapshots();
            ItemStack[] large = new ItemStack[500];
            for (int slot = 0; slot < large.length; slot++) {
                large[slot] = new ItemStack(Items.stick, 2048, slot);
                large[slot].setStackDisplayName("Slot " + slot);
            }
            String location = ContainerLocation.key(0, "0,64,0", "", "minecraft:chest");
            storage.capture(saved(location, 1234, large), "group");
            assertTrue(storage.invalidate(snapshot -> snapshot.location.equals(location)));
            storage.defaultLocation = location;
            storage.save(first);
            new InventorySnapshots().save(second);
            InventorySnapshots reloaded = InventorySnapshots.load(first);
            assertEquals(location, reloaded.defaultLocation);
            InventorySnapshots.Snapshot snapshot = reloaded.selected("any group");
            assertEquals(1234, snapshot.seen);
            assertTrue(snapshot.missing);
            assertEquals(500, snapshot.contents.length);
            for (int slot = 0; slot < large.length; slot++)
                assertTrue(ItemStack.areItemStacksEqual(large[slot], snapshot.contents[slot]));
            assertFalse(ItemStack.areItemStackTagsEqual(snapshot.contents[0], snapshot.contents[1]));
            reloaded.defaultLocation = "";
            assertSame(snapshot, reloaded.selected("group"));
            assertNull(
                InventorySnapshots.load(second)
                    .selected("group"));
        } finally {
            java.nio.file.Files.deleteIfExists(first);
            java.nio.file.Files.deleteIfExists(second);
            java.nio.file.Files.deleteIfExists(directory);
        }
    }

    public void rememberedInventoryDoubleChestAndMovedContainer() {
        String old = ContainerLocation.key(0, "1,64,0", "0,64,0", "minecraft:chest");
        assertEquals(old, ContainerLocation.key(0, "0,64,0", "1,64,0", "minecraft:chest"));
        assertNotEquals(old, ContainerLocation.key(-1, "1,64,0", "0,64,0", "minecraft:chest"));
        String moved = ContainerLocation.key(0, "2,64,0", "3,64,0", "minecraft:chest");
        InventorySnapshots storage = new InventorySnapshots();
        storage.capture(saved(old, 1, new ItemStack(Items.diamond)), "group");
        assertFalse(storage.invalidate(snapshot -> ContainerLocation.missing(0, snapshot.location, (x, y, z) -> null)));
        assertTrue(
            storage.invalidate(
                snapshot -> ContainerLocation.missing(
                    0,
                    snapshot.location,
                    (x, y, z) -> x == 0 && y == 64 && z == 0 ? net.minecraft.init.Blocks.chest
                        : net.minecraft.init.Blocks.air)));
        assertFalse(refresh(storage, saved(moved, 2), true));
        ItemStack[] player = { new ItemStack(Items.stick) };
        assertSame(player, storage.accounting("group", player, null, snapshot -> snapshot.missing));
        assertTrue(refresh(storage, saved(old, 3), true));
        assertFalse(storage.selected("group").missing);

        String single = ContainerLocation.key(0, "0,64,0", "", "minecraft:chest");
        storage.capture(saved(single, 4, new ItemStack(Items.diamond)), "single");
        assertTrue(
            storage.invalidate(
                snapshot -> ContainerLocation.missing(
                    0,
                    snapshot.location,
                    (x, y, z) -> y == 64 && z == 0 && (x == 0 || x == 1) ? net.minecraft.init.Blocks.chest
                        : net.minecraft.init.Blocks.air)));
        assertTrue(storage.selected("single").missing);
        assertFalse(storage.selected("group").missing);
    }

    public void storageBindingSurvivesQuantityChangesAndRejectsRecycledGroupNumbers() {
        List<BookmarkItem> before = new ArrayList<>();
        List<BookmarkItem> after = new ArrayList<>();
        List<BookmarkItem> replacement = new ArrayList<>();
        recipe(before, "target", Items.gold_ingot, 1, 2, Items.diamond, 1);
        recipe(after, "target", Items.gold_ingot, 1, 8, Items.diamond, 1);
        recipe(replacement, "other target", Items.emerald, 1, 8, Items.diamond, 1);
        WorklistPlan original = new WorklistPlan(1, before);
        WorklistPlan revised = new WorklistPlan(1, after);
        WorklistPlan recycled = new WorklistPlan(1, replacement);
        assertNotEquals(original.snapshotKey(), revised.snapshotKey());
        InventorySnapshots store = new InventorySnapshots();
        store.capture(saved("storage", 1), original.snapshotKey());
        assertFalse(store.migrateGroup(recycled.storageKey(), recycled.snapshotKey()));
        assertTrue(store.migrateGroup(original.storageKey(), original.snapshotKey()));
        assertSame(store.selected(original.storageKey()), store.selected(revised.storageKey()));
        assertNull(store.selected(recycled.storageKey()));
    }

    public void serverSnapshotFilesNormalizeAndMigrateLegacyAddress() throws Exception {
        java.nio.file.Path directory = java.nio.file.Files.createTempDirectory("machineworklist-server-files");
        java.nio.file.Path legacy = directory.resolve(
            WorklistPosition.file(directory, "server:test.example")
                .getFileName()
                .toString()
                .replace(".properties", ".nbt"));
        SnapshotFiles saved = SnapshotFiles.server(directory, "test.example");
        SnapshotFiles launched = SnapshotFiles
            .server(directory, java.net.InetSocketAddress.createUnresolved("TEST.EXAMPLE", 25565));
        try {
            assertEquals(saved.canonical, launched.canonical);
            assertNotEquals(saved.canonical, SnapshotFiles.server(directory, "test.example:25566").canonical);
            InventorySnapshots state = new InventorySnapshots();
            state.capture(saved("source", 1, new ItemStack(Items.diamond)), "group");
            state.save(legacy);
            assertEquals(legacy, launched.source());
            InventorySnapshots.load(launched.source())
                .save(launched.canonical);
            assertEquals(launched.canonical, saved.source());
            assertEquals(
                1,
                InventorySnapshots.load(saved.source())
                    .selected("group").contents.length);
            assertTrue(java.nio.file.Files.exists(legacy));
        } finally {
            java.nio.file.Files.deleteIfExists(legacy);
            java.nio.file.Files.deleteIfExists(launched.canonical);
            java.nio.file.Files.deleteIfExists(directory);
        }
    }

    public void snapshotWriterKeepsLatestStateOnShutdown() throws Exception {
        java.nio.file.Path directory = java.nio.file.Files.createTempDirectory("machineworklist-writer");
        java.nio.file.Path file = directory.resolve("inventory.nbt");
        try {
            InventorySnapshots store = new InventorySnapshots();
            try (SnapshotWriter writer = new SnapshotWriter()) {
                store.capture(saved("chest", 1, new ItemStack(Items.diamond, 2)), "group");
                writer.save(file, store);
                store.capture(saved("chest", 2), "group");
                writer.save(file, store);
                store.clear("chest");
            }
            InventorySnapshots.Snapshot lastWritten = InventorySnapshots.load(file)
                .selected("group");
            assertEquals(2, lastWritten.seen);
            assertEquals(0, lastWritten.contents.length);
        } finally {
            java.nio.file.Files.deleteIfExists(file);
            java.nio.file.Files.deleteIfExists(directory);
        }
    }

    private static boolean refresh(InventorySnapshots storage, InventorySnapshots.Snapshot snapshot, boolean reopened) {
        return storage.refresh(snapshot.location, snapshot.label, snapshot.seen, snapshot.contents, reopened);
    }

    private static InventorySnapshots.Snapshot saved(String location, long seen, ItemStack... contents) {
        return new InventorySnapshots.Snapshot(location, "Chest", seen, contents);
    }

    public void deepChainStopsAtOwnedIntermediate() {
        List<BookmarkItem> chain = new ArrayList<>();
        List<RecipeId> ids = new ArrayList<>();
        for (int index = 1; index <= 80; index++) {
            ItemStack output = new ItemStack(Items.dye, index == 80 ? 17 : 1, index);
            ItemStack input = new ItemStack(Items.dye, 1, index - 1);
            RecipeId id = RecipeId.of(output, "depth-" + index, Arrays.asList(input));
            ids.add(id);
            chain.add(
                BookmarkItem.of(
                    1,
                    output,
                    1,
                    id,
                    BookmarkItemType.RESULT,
                    BookmarkItem.generatePermutations(output, (codechicken.nei.recipe.Recipe) null)));
            chain.add(
                BookmarkItem.of(
                    1,
                    input,
                    1,
                    id,
                    BookmarkItemType.INGREDIENT,
                    BookmarkItem.generatePermutations(input, (codechicken.nei.recipe.Recipe) null)));
        }
        RecipeChainMath math = new WorklistPlan(1, chain)
            .remainingChain(new ItemStack[] { new ItemStack(Items.dye, 17, 40) });
        for (int index = 0; index < 80; index++) assertEquals(index < 40 ? 0 : 17, runs(math, ids.get(index)));
    }

    public void missingReusableToolsAreCountedOnceAndDisappearWhenOwned() {
        List<BookmarkItem> chain = new ArrayList<>();
        recipe(
            chain,
            "press-one",
            Items.diamond,
            1,
            10,
            new ItemStack(Items.iron_ingot, 1),
            new ItemStack(Items.stick, 0));
        recipe(
            chain,
            "press-two",
            Items.emerald,
            1,
            12,
            new ItemStack(Items.iron_ingot, 1),
            new ItemStack(Items.stick, 0));
        WorklistPlan plan = new WorklistPlan(1, chain);
        ItemStack[] rawOnly = { new ItemStack(Items.iron_ingot, 22) };
        List<BookmarkItem> missing = plan.missingInputs(plan.remainingChain(rawOnly), rawOnly);
        assertEquals(1, missing.size());
        assertEquals(Items.stick, missing.get(0).itemStack.getItem());
        assertEquals(1, missing.get(0).amount);
        assertEquals(0, missing.get(0).factor);
        ItemStack[] stocked = { new ItemStack(Items.iron_ingot, 22), new ItemStack(Items.stick, 1) };
        assertEquals(
            0,
            plan.missingInputs(plan.remainingChain(stocked), stocked)
                .size());
        ItemStack[] finished = { new ItemStack(Items.diamond, 10), new ItemStack(Items.emerald, 12) };
        assertEquals(
            0,
            plan.missingInputs(plan.remainingChain(finished), finished)
                .size());
    }

    public void cyclicRecipesLeaveAFiniteExternalSeedRequirement() throws Exception {
        List<BookmarkItem> chain = new ArrayList<>();
        recipe(chain, "cycle-a", Items.gold_ingot, 2, 1, Items.redstone, 1);
        recipe(chain, "cycle-b", Items.redstone, 1, 1, Items.gold_ingot, 1);
        RecipeId target = recipe(chain, "target", Items.diamond, 1, 8, Items.gold_ingot, 1);
        registerCrafting(chain);
        WorklistPlan plan = new WorklistPlan(1, chain);
        ItemStack[] empty = new ItemStack[0];
        RecipeChainMath math = plan.remainingChain(empty);
        assertEquals(8, runs(math, target));
        List<BookmarkItem> missing = plan.missingInputs(math, empty);
        org.junit.Assert.assertFalse("A cycle cannot bootstrap with no stock", missing.isEmpty());
        for (BookmarkItem item : missing) org.junit.Assert.assertTrue(item.amount > 0 && item.amount <= 8);
        assertTrue(
            plan.calculate(empty)
                .stream()
                .anyMatch(
                    step -> step.unresolvedInputs.stream()
                        .anyMatch(step.inputsWithUnlinkedProducer::contains)));
        ItemStack[] finished = { new ItemStack(Items.diamond, 8) };
        assertEquals(
            0,
            plan.missingInputs(plan.remainingChain(finished), finished)
                .size());
    }

    private static Item programmedCircuit() throws Exception {
        Item circuit = new Item().setHasSubtypes(true)
            .setUnlocalizedName("programmedCircuitFixture");
        registerFixtureItem(circuit, "gregtech:gt.integrated_circuit");
        return circuit;
    }

    private static void registerFixtureItem(Item item, String name) throws Exception {
        // No active mod container in this isolated fixture. Vanilla addObject would prepend
        // "minecraft:"; use Forge's registration after namespace resolution, preserving delegates.
        java.lang.reflect.Method main = cpw.mods.fml.common.registry.GameData.class.getDeclaredMethod("getMain");
        main.setAccessible(true);
        java.lang.reflect.Method register = cpw.mods.fml.common.registry.GameData.class
            .getDeclaredMethod("registerItem", Item.class, String.class, int.class);
        register.setAccessible(true);
        register.invoke(main.invoke(null), item, name, -1);
        assertEquals(name, Item.itemRegistry.getNameForObject(item));
    }

    public void virtualCircuitConfigurationsAreAlwaysAvailable() throws Exception {
        Item circuit = programmedCircuit();
        for (int configuration = 0; configuration <= 24; configuration++) {
            List<BookmarkItem> recipes = new ArrayList<>();
            RecipeId id = recipe(
                recipes,
                "circuit-" + configuration,
                Items.diamond,
                2,
                12,
                new ItemStack(Items.iron_ingot),
                new ItemStack(circuit, 0, configuration));
            cacheHandler(id, new MachineRecipeHandler(new ItemStack(Items.diamond)));
            WorklistPlan plan = new WorklistPlan(1, recipes);
            String identity = plan.snapshotKey();
            ItemStack[] inventory = stock(new ItemStack(Items.iron_ingot, 12));
            WorklistPlan.Step step = plan.calculate(inventory)
                .get(0);
            assertEquals(12, step.runs);
            assertEquals(12, step.readyRuns);
            assertTrue(plan.missingMaterials.isEmpty());
            BookmarkItem setting = step.inputs.stream()
                .filter(VirtualInputs::isCircuitSetting)
                .findFirst()
                .get();
            assertEquals(configuration, setting.itemStack.getItemDamage());
            assertTrue(
                WorklistGui.itemName(setting.itemStack)
                    .contains("configuration " + configuration));
            assertEquals(2, step.inputs.size());
            plan.calculate(inventory);
            assertEquals(identity, plan.snapshotKey());
            assertEquals(12, inventory[0].stackSize);
            assertEquals(0, recipes.get(2).factor);
            assertEquals(configuration, recipes.get(2).itemStack.getItemDamage());
        }
    }

    public void repeatedRecipeSlotsShareOneShortage() throws Exception {
        List<BookmarkItem> entries = new ArrayList<>();
        RecipeId id = recipe(
            entries,
            "press",
            Items.diamond,
            1,
            7,
            new ItemStack(Items.flint),
            new ItemStack(Items.flint));
        cacheHandler(id, new MachineRecipeHandler(new ItemStack(Items.diamond)));
        WorklistPlan plan = new WorklistPlan(1, entries);
        WorklistPlan.Step step = plan.calculate(stock())
            .get(0);
        assertEquals(1, step.unresolvedInputs.size());
        assertEquals(14, step.unresolvedInputs.get(0).amount);
        assertEquals(14, plan.missingMaterials.get(0).amount);
    }

    public void displayBadSlabWaila() throws Exception {
        int[] calls = { 0 };
        Item slab = new Item() {

            @Override
            public String getItemStackDisplayName(ItemStack stack) {
                calls[0]++;
                return (new String[8])[stack.getItemDamage()];
            }

            @Override
            public String getUnlocalizedName(ItemStack stack) {
                return "tile.ancientSlab";
            }
        };
        ItemStack upper = new ItemStack(slab, 1, 10);
        java.lang.reflect.Field active = DisplayCapture.class.getDeclaredField("active");
        java.lang.reflect.Field target = DisplayCapture.class.getDeclaredField("target");
        active.setAccessible(true);
        target.setAccessible(true);
        active.setBoolean(null, true);
        List<List<String>> rows = Arrays
            .asList(Arrays.asList("Ancient Cobblestone Slab"), Arrays.asList("Thaumic Bases"));
        DisplayCapture.waila(rows, upper);
        DisplayCapture.Subject first = (DisplayCapture.Subject) target.get(null);
        assertEquals("tile.ancientSlab", first.item.name);
        assertEquals(Arrays.asList("Ancient Cobblestone Slab", "Thaumic Bases"), first.lines);
        java.lang.reflect.Field reported = StackGuard.class.getDeclaredField("reported");
        java.lang.reflect.Field pending = DisplayIcons.class.getDeclaredField("pending");
        reported.setAccessible(true);
        pending.setAccessible(true);
        java.util.Set<?> warnings = (java.util.Set<?>) reported.get(null);
        java.util.Map<?, ?> icons = (java.util.Map<?, ?>) pending.get(null);
        int logs = warnings.size(), queued = icons.size(), before = calls[0];
        assertTrue(before > 0);
        assertTrue(logs > 0);
        for (int i = 0; i < 10000; i++) DisplayCapture.waila(rows, upper);
        assertEquals(before, calls[0]);
        assertEquals(logs, warnings.size());
        assertEquals(queued, icons.size());
        assertSame(first, target.get(null));
        ItemStack normal = new ItemStack(Items.diamond);
        DisplayCapture.waila(Arrays.asList(Arrays.asList("Diamond")), normal);
        assertEquals(normal.getDisplayName(), ((DisplayCapture.Subject) target.get(null)).item.name);
        // Headless NEI can report its own unavailable tooltip context for the normal item.
        logs = warnings.size();
        DisplayCapture.waila(rows, upper);
        assertEquals(first.lines, ((DisplayCapture.Subject) target.get(null)).lines);
        assertEquals(logs, warnings.size());
        assertEquals("tile.ancientSlab", DisplaySnapshot.detail(upper, Collections::emptyList).name);
        assertTrue(DisplaySnapshot.detail(upper, () -> null).tooltip.isEmpty());
        DisplaySnapshot.Detail broken = DisplaySnapshot.detail(upper, () -> { throw new AssertionError("tooltip"); });
        assertTrue(broken.tooltip.isEmpty());
        assertEquals("tile.ancientSlab", broken.name);

        Item unknown = new Item() {

            @Override
            public String getItemStackDisplayName(ItemStack stack) {
                throw new AssertionError();
            }

            @Override
            public String getUnlocalizedName(ItemStack stack) {
                throw new LinkageError();
            }

            @Override
            public int getItemStackLimit(ItemStack stack) {
                throw new AssertionError();
            }
        };
        ItemStack damaged = new ItemStack(unknown, 1, 10);
        assertEquals("?", StackGuard.name(damaged));
        registerFixtureItem(unknown, "machineworklist:test_slab");
        DisplaySnapshot.Detail registered = DisplaySnapshot.detail(damaged, () -> Arrays.asList("Good row"));
        assertEquals("machineworklist:test_slab:10", registered.name);
        assertEquals(Arrays.asList("Good row"), registered.tooltip);
        assertEquals(0, registered.maxStackSize);
    }

    public void displayPublishesGroupBeforeAnySelection() throws Exception {
        List<BookmarkItem> entries = new ArrayList<>();
        RecipeId id = recipe(entries, "press", Items.diamond, 1, 12, new ItemStack(Items.iron_ingot));
        cacheHandler(id, new MachineRecipeHandler(new ItemStack(Items.diamond)));
        WorklistPlan plan = new WorklistPlan(7, entries);
        List<WorklistPlan.Step> steps = plan.calculate(stock());
        try (DesyncAuditProbe.Client client = new DesyncAuditProbe.Client()) {
            WorklistScreen screen = new WorklistScreen(null, plan);
            java.lang.reflect.Field all = WorklistScreen.class.getDeclaredField("allSteps");
            all.setAccessible(true);
            all.set(screen, steps);
            DisplayLink link = new DisplayLink(null, () -> true);
            DisplaySnapshot group = screen.newSelection(link);
            assertNotNull("Opening the group must publish it before any row is selected", group);
            assertEquals("queue", group.kind);
            assertEquals("NEI group 7", group.groupTitle);
            assertNotNull(group.groupVisit);
            assertEquals(1, group.operations.size());
            assertEquals(12, group.operations.get(0).outputs.get(0).amount);
            assertEquals(12, group.missing.get(0).amount);
            assertNull(screen.newSelection(link));
            WorklistScreen reopened = new WorklistScreen(null, plan);
            all.set(reopened, steps);
            DisplaySnapshot again = reopened.newSelection(link);
            assertNotEquals(group.groupVisit, again.groupVisit);
            assertEquals(group.groupTitle, again.groupTitle);
        }
    }

    public void displayFreezesWholeFilteredQueueAndStructuredRecipe() throws Exception {
        Item circuit = programmedCircuit();
        List<BookmarkItem> entries = new ArrayList<>();
        RecipeId id = recipe(
            entries,
            "press",
            Items.diamond,
            1,
            12,
            new ItemStack(Items.iron_ingot),
            new ItemStack(circuit, 0, 6));
        cacheHandler(id, new MachineRecipeHandler(new ItemStack(Items.diamond)));
        WorklistPlan plan = new WorklistPlan(1, entries);
        WorklistPlan.Step step = plan.calculate(stock(new ItemStack(Items.iron_ingot, 4)))
            .get(0);
        DisplaySnapshot queue = DisplaySnapshot
            .worklist("Machines", Collections.nCopies(35, step), null, plan.missingMaterials, false, null);
        assertEquals(35, queue.operations.size());
        assertEquals(4, queue.operations.get(34).ready);
        assertEquals(12, queue.operations.get(34).runs);
        assertEquals(8, queue.missing.get(0).amount);
        assertEquals(2, queue.items.size());
        DisplaySnapshot detail = DisplaySnapshot
            .worklist("Machines", Collections.emptyList(), step, plan.missingMaterials, false, null);
        assertEquals("recipe", detail.kind);
        assertTrue(
            detail.inputs.stream()
                .anyMatch(
                    row -> Integer.valueOf(6)
                        .equals(row.circuit) && row.reusable));
        assertEquals(8, detail.missing.get(0).amount);
        assertEquals(12, detail.outputs.get(0).amount);
        detail.includePlan(step, Collections.singletonList(step), plan.missingMaterials, null);
        assertEquals(
            12,
            detail.inputs.stream()
                .filter(row -> !row.reusable)
                .findFirst()
                .get().amount);
        assertEquals(8, detail.overall.get(0).amount);
        assertEquals(4, detail.operations.get(0).ready);
        assertEquals(12, detail.operations.get(0).outputs.get(0).amount);
        assertEquals(3, detail.items.size());
        assertEquals(64, detail.items.get(detail.overall.get(0).key).maxStackSize);
        assertEquals(64, detail.items.get(detail.operations.get(0).outputs.get(0).key).maxStackSize);
        assertTrue(detail.available);
        assertFalse(detail.crafting);
        DisplaySnapshot seen = DisplaySnapshot.history(step, null);
        assertEquals(1, seen.outputs.get(0).amount);
        assertEquals(64, seen.items.get(seen.outputs.get(0).key).maxStackSize);
        assertEquals(step.machine, seen.title);
        assertTrue(seen.operations.isEmpty());
        assertTrue(seen.missing.isEmpty());
        DisplaySnapshot missing = DisplaySnapshot
            .worklist("Machines", Collections.singletonList(step), null, plan.missingMaterials, true, null);
        assertTrue(missing.operations.isEmpty());
        assertEquals(8, missing.missing.get(0).amount);
    }

    public void displayPreservesNeiSlotsAndDeduplicatesTheirDetails() {
        ShapedRecipeHandler handler = new ShapedRecipeHandler(new ItemStack(Items.gold_ingot, 3)) {

            @Override
            public List<codechicken.nei.PositionedStack> getIngredientStacks(int index) {
                return Arrays.asList(
                    new codechicken.nei.PositionedStack(new ItemStack(Items.iron_ingot), 0, 0),
                    new codechicken.nei.PositionedStack(new ItemStack(Items.iron_ingot), 18, 0));
            }

            @Override
            public List<codechicken.nei.PositionedStack> getOtherStacks(int index) {
                return Collections.singletonList(new codechicken.nei.PositionedStack(new ItemStack(Items.coal), 0, 36));
            }
        };
        DisplaySnapshot page = DisplaySnapshot.nei(
            codechicken.nei.recipe.RecipeHandlerRef.of(handler, 0),
            Arrays.asList("24 EU/t", "40%", "1000L"),
            null);
        assertEquals(3, page.inputs.size());
        assertFalse(page.inputs.get(2).reusable);
        assertEquals(3, page.items.size());
        assertEquals(3, page.outputs.get(0).amount);
        assertEquals(64, page.items.get(page.outputs.get(0).key).maxStackSize);
        assertEquals(16, DisplaySnapshot.detail(new ItemStack(Items.ender_pearl), null, null).maxStackSize);
        assertEquals(1, DisplaySnapshot.detail(new ItemStack(Items.iron_pickaxe), null, null).maxStackSize);
        assertEquals(Collections.singletonList("24 EU/t"), page.lines);
    }

    public void displayPicturesSlotsOnceAndFallsBackToText() {
        ShapedRecipeHandler handler = new ShapedRecipeHandler(new ItemStack(Items.gold_ingot, 3)) {

            @Override
            public codechicken.nei.PositionedStack getResultStack(int recipe) {
                return new codechicken.nei.PositionedStack(new ItemStack(Items.gold_ingot, 3), 119, 24);
            }

            @Override
            public List<codechicken.nei.PositionedStack> getIngredientStacks(int index) {
                return Collections
                    .singletonList(new codechicken.nei.PositionedStack(new ItemStack(Items.iron_ingot), 25, 6));
            }
        };
        codechicken.nei.recipe.RecipeHandlerRef ref = codechicken.nei.recipe.RecipeHandlerRef.of(handler, 0);
        List<String> sent = new ArrayList<>();
        int[] painted = { 0 };
        RecipePicture.Painter original = RecipePicture.painter;
        try {
            // Without a display the snapshot stays text and nothing is drawn.
            RecipePicture.output = null;
            assertNull(DisplaySnapshot.nei(ref, Collections.emptyList(), null).picture);
            String[] dropped = { null };
            RecipePicture.output = (id, width, height, rgba) -> {
                sent.add(id + " " + width + "x" + height);
                return dropped[0];
            };
            RecipePicture.painter = picture -> {
                painted[0]++;
                return new byte[picture.width() * picture.scale() * picture.height * picture.scale() * 4];
            };
            DisplaySnapshot page = DisplaySnapshot.nei(ref, Collections.emptyList(), null);
            assertNotNull(page.picture);
            assertEquals(176, page.picture.w);
            assertEquals(87, page.picture.h);
            assertEquals(3, page.picture.scale);
            assertEquals(Collections.singletonList(page.picture.id + " 528x261"), sent);
            assertEquals(2, page.picture.slots.size());
            DisplaySnapshot.Slot input = page.picture.slots.get(0), output = page.picture.slots.get(1);
            // NEI's frame, its title row and the one pixel border PositionedStack treats as part of a slot.
            assertEquals(29, input.x);
            assertEquals(22, input.y);
            assertEquals(18, input.w);
            assertFalse(input.output);
            assertSame(page.inputs.get(0), input.row);
            assertEquals(123, output.x);
            assertEquals(40, output.y);
            assertTrue(output.output);
            assertEquals(3, output.row.amount);
            assertTrue(page.items.containsKey(output.row.key));
            assertFalse(
                new com.google.gson.Gson().toJson(page.picture)
                    .contains("left"));

            // The same recipe is not drawn or sent again, until a new receiver needs it.
            assertEquals(page.picture.id, DisplaySnapshot.nei(ref, Collections.emptyList(), null).picture.id);
            assertEquals(1, painted[0]);
            RecipePicture.begin();
            DisplaySnapshot.nei(ref, Collections.emptyList(), null);
            RecipePicture.end(true);
            RecipePicture.reset(false);
            RecipePicture.restore();
            assertEquals(2, painted[0]);
            assertEquals(2, sent.size());

            // A stalled display made room by dropping this picture: the next snapshot sends it again.
            MachineRecipeHandler later = new MachineRecipeHandler(new ItemStack(Items.emerald));
            dropped[0] = page.picture.id;
            assertNotNull(
                DisplaySnapshot
                    .nei(codechicken.nei.recipe.RecipeHandlerRef.of(later, 0), Collections.emptyList(), null).picture);
            dropped[0] = null;
            assertEquals(3, sent.size());
            assertEquals(page.picture.id, DisplaySnapshot.nei(ref, Collections.emptyList(), null).picture.id);
            assertEquals(4, sent.size());
            assertEquals(sent.get(0), sent.get(3));
            DisplaySnapshot.nei(ref, Collections.emptyList(), null);
            assertEquals(4, sent.size());

            int before = painted[0], queued = sent.size();

            // A handler that cannot draw is tried once. Its recipes keep their rows.
            MachineRecipeHandler odd = new MachineRecipeHandler(new ItemStack(Items.diamond));
            codechicken.nei.recipe.RecipeHandlerRef broken = codechicken.nei.recipe.RecipeHandlerRef.of(odd, 0);
            RecipePicture.painter = picture -> {
                painted[0]++;
                throw new IllegalStateException("handler");
            };
            DisplaySnapshot text = DisplaySnapshot.nei(broken, Collections.emptyList(), null);
            assertNull(text.picture);
            assertEquals(1, text.outputs.size());
            assertNull(DisplaySnapshot.nei(broken, Collections.emptyList(), null).picture);
            assertNull(RecipePicture.of(broken));
            assertEquals(before + 1, painted[0]);
            assertEquals(queued, sent.size());
            // Other handlers are unaffected, and so is a later world.
            RecipePicture.painter = picture -> new byte[picture.width() * picture.scale()
                * picture.height
                * picture.scale()
                * 4];
            RecipePicture.reset(true);
            assertNotNull(DisplaySnapshot.nei(ref, Collections.emptyList(), null).picture);

            // The real painter has no OpenGL here. That failure must also end as text, not as an exception.
            RecipePicture.painter = original;
            ShapedRecipeHandler headless = new ShapedRecipeHandler(new ItemStack(Items.coal)) {

                @Override
                public String getRecipeName() {
                    return "Headless";
                }
            };
            assertNull(
                DisplaySnapshot.nei(
                    codechicken.nei.recipe.RecipeHandlerRef.of(headless, 0),
                    Collections.emptyList(),
                    null).picture);
        } finally {
            RecipePicture.painter = original;
            RecipePicture.output = null;
            RecipePicture.reset(true);
        }
    }

    public void displayTotalsRespectOutputChances() throws Exception {
        List<BookmarkItem> entries = new ArrayList<>();
        RecipeId id = recipe(entries, "macerate", Items.flint, 1, 12, new ItemStack(Items.clay_ball));
        entries.add(
            BookmarkItem.of(
                1,
                new ItemStack(Items.gold_nugget, 24),
                2,
                id,
                BookmarkItemType.RESULT,
                BookmarkItem
                    .generatePermutations(new ItemStack(Items.gold_nugget, 2), (codechicken.nei.recipe.Recipe) null)));
        MachineRecipeHandler handler = new MachineRecipeHandler(new ItemStack(Items.flint)) {

            @Override
            public codechicken.nei.PositionedStack getResultStack(int recipe) {
                return null;
            }

            @Override
            public List<codechicken.nei.PositionedStack> getIngredientStacks(int recipe) {
                return Collections
                    .singletonList(new codechicken.nei.PositionedStack(new ItemStack(Items.clay_ball), 10, 10));
            }

            @Override
            public List<codechicken.nei.PositionedStack> getOtherStacks(int recipe) {
                return Arrays.asList(
                    // Never bookmarked, so the group has no entry for it. A run still makes it. It is the
                    // handler's first slot, as a by-product is in a Distillation Tower or a Sifter.
                    new gregtech.nei.GTNEIDefaultHandler.FixedPositionedStack(
                        new ItemStack(Items.redstone, 3),
                        136,
                        10,
                        5000),
                    new gregtech.nei.GTNEIDefaultHandler.FixedPositionedStack(
                        new ItemStack(Items.flint),
                        100,
                        10,
                        10000),
                    new gregtech.nei.GTNEIDefaultHandler.FixedPositionedStack(
                        new ItemStack(Items.gold_nugget, 2),
                        118,
                        10,
                        2500),
                    // One item in two slots, as a Sifter's Flint: always one, and a second half the time.
                    new gregtech.nei.GTNEIDefaultHandler.FixedPositionedStack(
                        new ItemStack(Items.coal),
                        100,
                        28,
                        10000),
                    new gregtech.nei.GTNEIDefaultHandler.FixedPositionedStack(
                        new ItemStack(Items.coal),
                        118,
                        28,
                        5000));
            }
        };
        cacheHandler(id, handler);
        codechicken.nei.recipe.RecipeHandlerRef ref = codechicken.nei.recipe.RecipeHandlerRef.of(id);
        Map<String, DisplaySnapshot.Yield> odds = DisplaySnapshot.yields(ref);
        String coalKey = DisplaySnapshot.key(new ItemStack(Items.coal));
        assertEquals(3, odds.size());
        assertEquals(
            2500,
            odds.get(DisplaySnapshot.key(new ItemStack(Items.gold_nugget)))
                .chance());
        assertEquals(
            0,
            odds.get(DisplaySnapshot.key(new ItemStack(Items.gold_nugget)))
                .each());
        assertEquals(
            5000,
            odds.get(DisplaySnapshot.key(new ItemStack(Items.redstone)))
                .chance());
        // The mean of the two slots gives the right total. One run gives 1.5, which is what is said.
        assertEquals(
            7500,
            odds.get(coalKey)
                .chance());
        assertEquals(
            15000,
            odds.get(coalKey)
                .each());
        WorklistPlan plan = new WorklistPlan(3, entries);
        WorklistPlan.Step step = plan.calculate(stock())
            .get(0);
        DisplaySnapshot detail = DisplaySnapshot
            .worklist("Machines", Collections.emptyList(), step, plan.missingMaterials, false, null);
        assertEquals(12, detail.runs);
        DisplaySnapshot.Row flint = detail.outputs.get(0), nuggets = detail.outputs.get(1);
        assertEquals(12, flint.amount);
        assertEquals(10000, flint.chance);
        assertEquals(24, nuggets.amount);
        assertEquals(2500, nuggets.chance);
        assertEquals("6", WorklistScreen.expected(nuggets.amount, nuggets.chance));
        assertEquals(4, detail.outputs.size());
        DisplaySnapshot.Row dust = detail.outputs.get(2);
        assertEquals(DisplaySnapshot.key(new ItemStack(Items.redstone)), dust.key);
        assertEquals(36, dust.amount);
        assertEquals(5000, dust.chance);
        assertNull(dust.each);
        DisplaySnapshot.Row coal = detail.outputs.get(3);
        assertEquals(coalKey, coal.key);
        assertEquals(24, coal.amount);
        assertEquals(7500, coal.chance);
        assertEquals(Long.valueOf(15000), coal.each);
        assertEquals(
            "Out: about 18 x Coal (1.5 per run)",
            WorklistScreen.chanced(coal.amount, coal.chance, coal.each, "Coal", false));
        assertEquals("Out: about 27 x Flint (3.88 per run)", WorklistScreen.chanced(42, 6466, 38800, "Flint", false));
        // The group list carries the chance of the recipe's own page.
        DisplaySnapshot list = DisplaySnapshot
            .worklist("Machines", Collections.singletonList(step), null, plan.missingMaterials, false, null);
        assertEquals(10000, list.operations.get(0).outputs.get(1).chance);
        // A list pinned with End has no recipe pages to copy from, and reads the handler itself.
        list.chances(Collections.singletonList(step));
        assertEquals(10000, list.operations.get(0).outputs.get(0).chance);
        assertEquals(2500, list.operations.get(0).outputs.get(1).chance);
        list = DisplaySnapshot
            .worklist("Machines", Collections.singletonList(step), null, plan.missingMaterials, false, null);
        list.detail(Collections.singletonList(step), null, unused -> "", null);
        assertEquals(10000, list.operations.get(0).outputs.get(0).chance);
        assertEquals(2500, list.operations.get(0).outputs.get(1).chance);
        // The history page is titled by its first output: the planned product, not the handler's first slot.
        DisplaySnapshot visited = DisplaySnapshot.history(step, null);
        assertEquals(DisplaySnapshot.key(new ItemStack(Items.flint)), visited.outputs.get(0).key);
        assertEquals(DisplaySnapshot.key(new ItemStack(Items.redstone)), visited.outputs.get(1).key);
        assertEquals(5, visited.outputs.size());
        assertEquals("0.5", WorklistScreen.expected(2, 2500));
        assertEquals("13", WorklistScreen.expected(100, 1250));
        // Exact halves round up, as on the display. As doubles these two land just under and read 0.4.
        assertEquals("0.5", WorklistScreen.expected(3, 1500));
        assertEquals("0.5", WorklistScreen.expected(1500, 3));
        assertEquals("10", WorklistScreen.expected(995, 100));
        assertEquals("0", WorklistScreen.expected(1, 499));
        assertEquals("100", WorklistScreen.expected(398, 2500));
        assertEquals("25%", WorklistScreen.percent(2500));
        // A chanced fluid is counted in cells by the amount to expect. An item has no cells.
        FluidCells.choose("32000");
        assertEquals(
            "Out: about 2,304 L Molten Plastic (7.2% of 32 kL, 50% per run)",
            WorklistScreen.chanced(4608, 5000, "Molten Plastic", true));
        assertEquals(
            "Out: about 3 × 32 kL (96,000 L) Molten Plastic (25% per run)",
            WorklistScreen.chanced(384000, 2500, "Molten Plastic", true));
        assertEquals(
            "Out: about 7,500 L Water (23% of 32 kL, 1,500 L per run)",
            WorklistScreen.chanced(10000, 7500, 15_000_000, "Water", true));
        assertEquals("Out: about 0.5 x Dust (25% per run)", WorklistScreen.chanced(2, 2500, "Dust", false));
        assertTrue(
            WorklistScreen.chanced(Long.MAX_VALUE, 9999, "Water", true)
                .contains(" × 32 kL"));
        assertEquals("12.5%", WorklistScreen.percent(1250));
        assertEquals("0.01%", WorklistScreen.percent(1));
        // Without a display there is still no picture, only the same rows as before.
        assertNull(detail.picture);
    }

    /** Stands in for GregTech's fluid display item: the fluid is the damage value and the amount is in the tag. */
    private static final class FluidPaper implements codechicken.nei.api.IStackStringifyHandler {

        static ItemStack of(int fluid, int amount) {
            ItemStack stack = new ItemStack(Items.paper, 1, fluid);
            stack.stackTagCompound = new net.minecraft.nbt.NBTTagCompound();
            stack.stackTagCompound.setLong("amount", amount);
            return stack;
        }

        @Override
        public net.minecraft.nbt.NBTTagCompound convertItemStackToNBT(ItemStack stack, boolean saveStackSize) {
            net.minecraftforge.fluids.FluidStack fluid = getFluid(stack);
            if (fluid == null) return null;
            net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
            tag.setInteger("paperFluid", stack.getItemDamage());
            tag.setInteger("Count", saveStackSize ? fluid.amount : 144);
            return tag;
        }

        @Override
        public ItemStack convertNBTToItemStack(net.minecraft.nbt.NBTTagCompound tag) {
            return tag.hasKey("paperFluid") ? of(tag.getInteger("paperFluid"), tag.getInteger("Count")) : null;
        }

        @Override
        public net.minecraftforge.fluids.FluidStack getFluid(ItemStack stack) {
            if (stack.getItem() != Items.paper || stack.stackTagCompound == null) return null;
            return new net.minecraftforge.fluids.FluidStack(
                stack.getItemDamage() == 0 ? net.minecraftforge.fluids.FluidRegistry.WATER
                    : net.minecraftforge.fluids.FluidRegistry.LAVA,
                (int) stack.stackTagCompound.getLong("amount"));
        }

        @Override
        public ItemStack normalizeRecipeQueryStack(ItemStack stack) {
            return null;
        }

        @Override
        public void pauseItemDamageSound(boolean pause) {}
    }

    @SuppressWarnings("unchecked")
    public void oneFluidIsOneIconAndOneDescriptionWhateverItsAmount() throws Exception {
        java.lang.reflect.Field queue = DisplayIcons.class.getDeclaredField("pending");
        queue.setAccessible(true);
        java.util.Map<String, ItemStack> pending = (java.util.Map<String, ItemStack>) queue.get(null);
        codechicken.nei.api.IStackStringifyHandler fluids = new FluidPaper();
        codechicken.nei.recipe.StackInfo.stackStringifyHandlers.add(fluids);
        DisplayIcons.reset();
        try {
            // Three recipes of one group that need 32,000, 64,000 and 34,000 L of one fluid. One makes another fluid.
            List<BookmarkItem> entries = new ArrayList<>();
            RecipeId[] ids = new RecipeId[3];
            net.minecraft.item.Item[] made = { Items.gold_ingot, Items.diamond, Items.emerald };
            int[] amounts = { 32000, 64000, 34000 };
            for (int i = 0; i < 3; i++) {
                int each = amounts[i] / 2;
                ids[i] = recipe(entries, "fluid-user-" + i, made[i], 1, 2, FluidPaper.of(0, each));
                // The bookmark holds the whole need and one run's litres as its factor.
                entries.set(
                    entries.size() - 1,
                    BookmarkItem.of(
                        1,
                        FluidPaper.of(0, amounts[i]),
                        each,
                        ids[i],
                        BookmarkItemType.INGREDIENT,
                        BookmarkItem
                            .generatePermutations(FluidPaper.of(0, each), (codechicken.nei.recipe.Recipe) null)));
                MachineRecipeHandler handler = new MachineRecipeHandler(new ItemStack(made[i])) {

                    @Override
                    public codechicken.nei.PositionedStack getResultStack(int recipe) {
                        return null;
                    }

                    @Override
                    public List<codechicken.nei.PositionedStack> getIngredientStacks(int recipe) {
                        return Collections
                            .singletonList(new codechicken.nei.PositionedStack(FluidPaper.of(0, each), 10, 10));
                    }

                    @Override
                    public List<codechicken.nei.PositionedStack> getOtherStacks(int recipe) {
                        return Collections
                            .singletonList(new codechicken.nei.PositionedStack(FluidPaper.of(1, each / 10), 100, 10));
                    }
                };
                cacheHandler(ids[i], handler);
            }
            WorklistPlan plan = new WorklistPlan(4, entries);
            List<WorklistPlan.Step> steps = plan.calculate(new ItemStack[0]);
            assertEquals(3, steps.size());
            DisplaySnapshot page = DisplaySnapshot.worklist("fluids", steps, null, plan.missingMaterials, false, null);
            page.detail(steps, null, unused -> "", null);
            DisplaySnapshot visited = DisplaySnapshot.history(steps.get(0), null);
            DisplaySnapshot pinned = DisplaySnapshot
                .nei(codechicken.nei.recipe.RecipeHandlerRef.of(steps.get(1).id), Collections.emptyList(), null);

            // Each row still says its own amount.
            java.util.Set<Long> needs = new java.util.TreeSet<>();
            java.util.Set<String> water = new java.util.HashSet<>(), lava = new java.util.HashSet<>();
            for (DisplaySnapshot.Operation operation : page.operations) {
                DisplaySnapshot.Row need = operation.recipe.inputs.get(0), extra = operation.recipe.outputs.get(1);
                assertTrue(need.fluid && extra.fluid);
                needs.add(need.amount);
                assertEquals(need.amount / 10, extra.amount);
                water.add(need.key);
                lava.add(extra.key);
            }
            assertEquals(new java.util.TreeSet<>(Arrays.asList(32000L, 34000L, 64000L)), needs);
            assertEquals(130000, page.missing.get(0).amount);
            water.add(page.missing.get(0).key);
            water.add(visited.inputs.get(0).key);
            water.add(pinned.inputs.get(0).key);
            lava.add(visited.outputs.get(0).key);
            assertEquals(1, water.size());
            assertEquals(1, lava.size());
            assertNotEquals(water, lava);

            // One icon goes out for each fluid, and its stack has no amount left to draw or describe.
            java.util.Map<String, ItemStack> waiting = new java.util.HashMap<>(pending);
            java.lang.reflect.Field behind = DisplayIcons.class.getDeclaredField("later");
            behind.setAccessible(true);
            waiting.putAll((java.util.Map<String, ItemStack>) behind.get(null));
            assertEquals(5, waiting.size());
            for (ItemStack stack : waiting.values())
                if (stack.getItem() == Items.paper) assertEquals(0, stack.stackTagCompound.getLong("amount"));
            assertEquals(5, page.items.size());

            // An item and a filled bucket are what they were.
            ItemStack bucket = new ItemStack(Items.water_bucket), iron = new ItemStack(Items.iron_ingot, 7);
            assertSame(bucket, FluidCells.plain(bucket));
            assertSame(iron, FluidCells.plain(iron));
            assertNull(FluidCells.plain(null));
        } finally {
            codechicken.nei.recipe.StackInfo.stackStringifyHandlers.remove(fluids);
            DisplayIcons.reset();
        }
    }

    /** The members of GregTech 5.09.51.482 that the requirement lines are read through. */
    public static final class Greg {

        public static final class Info {

            final Object recipe;

            Info(Object recipe, Object map, Object describer, Object calculator, int y, int color) {
                this.recipe = recipe;
            }
        }

        public interface Formatter {

            List<String> format(Info info);
        }

        public static final class Properties {

            public final Formatter neiSpecialInfoFormatter = info -> Collections
                .singletonList("Heat Capacity: " + ((Recipe) info.recipe).mSpecialValue + " K");
        }

        public static final class Frontend {

            public Properties getNEIProperties() {
                return new Properties();
            }
        }

        public static final class RecipeMap {

            public Frontend getFrontend() {
                return new Frontend();
            }

            public int getAmperage() {
                return 1;
            }
        }

        public static final class Key {

            public void drawInfo(Info info, Object value) {
                // GregTech draws this with the game's font, where the display's hook hears it.
                DisplayCapture.recipeText("PCB Factory Tier: " + value);
            }
        }

        public static final class Storage {

            public java.util.Set<java.util.Map.Entry<Key, Object>> getEntries() {
                return Collections.singletonMap(new Key(), (Object) 2)
                    .entrySet();
            }
        }

        public static final class Recipe {

            public int mEUt = 120, mDuration = 120, mSpecialValue = 1200;
            String[] own;

            public String[] getNeiDesc() {
                return own;
            }

            public Storage getMetadataStorage() {
                return new Storage();
            }
        }

        public static class Handler extends codechicken.nei.recipe.TemplateRecipeHandler {

            public final class Cached extends CachedRecipe {

                public final Recipe mRecipe = new Recipe();

                @Override
                public codechicken.nei.PositionedStack getResult() {
                    return null;
                }

                @Override
                public List<codechicken.nei.PositionedStack> getOtherStacks() {
                    return Arrays.asList(
                        new gregtech.nei.GTNEIDefaultHandler.FixedPositionedStack(
                            new ItemStack(Items.iron_ingot),
                            0,
                            0,
                            10000),
                        new gregtech.nei.GTNEIDefaultHandler.FixedPositionedStack(
                            new ItemStack(Items.coal),
                            18,
                            0,
                            1111));
                }
            }

            final Cached cached = new Cached();

            Handler() {
                arecipes.add(cached);
            }

            public RecipeMap getRecipeMap() {
                return new RecipeMap();
            }

            @Override
            public String getRecipeName() {
                return "Fixture furnace";
            }

            @Override
            public String getGuiTexture() {
                return "";
            }
        }

        /** A GregTech whose recipe map has no frontend. */
        public static final class Changed extends Handler {

            @Override
            public RecipeMap getRecipeMap() {
                return null;
            }
        }
    }

    @SuppressWarnings("unchecked")
    public void aRecipesRequirementsAndByproductsAreInBothTextViews() throws Exception {
        String power = "MV · 120 EU/t · 1 A · 6.0 s";
        List<String> needs = Arrays.asList("Heat Capacity: 1200 K", "PCB Factory Tier: 2");
        Greg.Handler handler = new Greg.Handler();
        codechicken.nei.recipe.RecipeHandlerRef ref = codechicken.nei.recipe.RecipeHandlerRef.of(handler, 0);
        assertEquals(power, DisplaySnapshot.power(ref));
        assertEquals(needs, DisplaySnapshot.requirements(ref));
        // Its own text stands in for the map's.
        handler.cached.mRecipe.own = new String[] { "Own words" };
        assertEquals(Arrays.asList("Own words", "PCB Factory Tier: 2"), DisplaySnapshot.requirements(ref));
        handler.cached.mRecipe.own = null;
        // Another GregTech, and a handler that is not GregTech's, give no line and no exception.
        assertTrue(
            DisplaySnapshot.requirements(codechicken.nei.recipe.RecipeHandlerRef.of(new Greg.Changed(), 0))
                .isEmpty());
        assertTrue(
            DisplaySnapshot
                .requirements(
                    codechicken.nei.recipe.RecipeHandlerRef.of(new MachineRecipeHandler(new ItemStack(Items.flint)), 0))
                .isEmpty());

        List<BookmarkItem> entries = new ArrayList<>();
        RecipeId id = recipe(entries, "furnace", Items.iron_ingot, 1, 48, new ItemStack(Items.clay_ball));
        java.lang.reflect.Field cache = codechicken.nei.recipe.RecipeHandlerRef.class
            .getDeclaredField("recipeRefCache");
        cache.setAccessible(true);
        ((java.util.Map<RecipeId, codechicken.nei.recipe.RecipeHandlerRef>) cache.get(null)).put(id, ref);
        WorklistPlan plan = new WorklistPlan(3, entries);
        WorklistPlan.Step step = plan.calculate(new ItemStack[0])
            .get(0);
        List<String> expected = new ArrayList<>(Collections.singletonList(power));
        expected.addAll(needs);
        DisplaySnapshot detail = DisplaySnapshot
            .worklist("Machines", Collections.emptyList(), step, plan.missingMaterials, false, null);
        assertEquals(power, detail.power);
        // The plan's notes come first. What follows the machine line is what the recipe asks for.
        assertEquals(expected, detail.lines.subList(detail.lines.size() - 3, detail.lines.size()));
        assertEquals(expected, DisplaySnapshot.history(step, null).lines);
        // A page read off NEI's own drawing has the handler's lines already.
        assertEquals(
            Arrays.asList("Usage: 120 EU/t (MV)", "Heat Capacity: 1,200 K"),
            DisplaySnapshot.nei(ref, Arrays.asList("Usage: 120 EU/t (MV)", "Heat Capacity: 1,200 K"), null).lines);

        try (DesyncAuditProbe.Client client = new DesyncAuditProbe.Client()) {
            WorklistScreen screen = new WorklistScreen(null, plan);
            screen.mc = client.mc;
            java.lang.reflect.Field chosen = WorklistScreen.class.getDeclaredField("selected");
            chosen.setAccessible(true);
            chosen.set(screen, step);
            java.lang.reflect.Method quantify = WorklistScreen.class.getDeclaredMethod("quantify");
            quantify.setAccessible(true);
            quantify.invoke(screen);
            quantify.invoke(screen);
            java.lang.reflect.Field machine = WorklistScreen.class.getDeclaredField("machineLines");
            machine.setAccessible(true);
            assertEquals(
                Arrays.asList("MV, 120 EU/t, 1 A, 6.0 s per run", needs.get(0), needs.get(1)),
                machine.get(screen));
            java.lang.reflect.Field extras = WorklistScreen.class.getDeclaredField("byproducts");
            extras.setAccessible(true);
            List<?> rows = (List<?>) extras.get(screen);
            assertEquals(1, rows.size());
            java.lang.reflect.Field text = rows.get(0)
                .getClass()
                .getDeclaredField("text");
            text.setAccessible(true);
            assertEquals("Out: about 5.3 x Coal (11.11% per run)", text.get(rows.get(0)));
            // Three machine rows, the product, the by-product, the input and the plan's note on the chance.
            java.lang.reflect.Method count = WorklistScreen.class.getDeclaredMethod("rowCount");
            count.setAccessible(true);
            assertEquals(6 + step.notes.size(), count.invoke(screen));
            java.lang.reflect.Method item = WorklistScreen.class.getDeclaredMethod("detailItem", int.class);
            item.setAccessible(true);
            assertNull(item.invoke(screen, 2));
            assertSame(step.outputs.get(0), item.invoke(screen, 3));
            assertEquals(Items.coal, ((BookmarkItem) item.invoke(screen, 4)).itemStack.getItem());
            assertSame(step.inputs.get(0), item.invoke(screen, 5));
            assertNull(item.invoke(screen, 6));
        }
    }

    @SuppressWarnings("unchecked")
    public void iconsOfListedRecipesWaitBehindThePagesOwnAndAFullQueueSaysSo() throws Exception {
        java.lang.reflect.Field first = DisplayIcons.class.getDeclaredField("pending");
        java.lang.reflect.Field second = DisplayIcons.class.getDeclaredField("later");
        first.setAccessible(true);
        second.setAccessible(true);
        java.util.Map<String, ItemStack> pending = (java.util.Map<String, ItemStack>) first.get(null);
        java.util.Map<String, ItemStack> later = (java.util.Map<String, ItemStack>) second.get(null);
        ItemStack diamond = new ItemStack(Items.diamond);
        DisplayIcons.reset();
        try {
            DisplayIcons.background = true;
            assertTrue(DisplayIcons.request("test:a", diamond));
            assertTrue(DisplayIcons.request("test:b", diamond));
            DisplayIcons.background = false;
            assertTrue(pending.isEmpty());
            assertEquals(Arrays.asList("test:a", "test:b"), new ArrayList<>(later.keySet()));
            // The page in view wants one of them: it moves ahead and is not queued twice.
            assertTrue(DisplayIcons.request("test:b", diamond));
            assertEquals(Arrays.asList("test:b"), new ArrayList<>(pending.keySet()));
            assertEquals(Arrays.asList("test:a"), new ArrayList<>(later.keySet()));
            DisplayIcons.background = true;
            assertTrue(DisplayIcons.request("test:b", diamond));
            DisplayIcons.background = false;
            assertFalse(later.containsKey("test:b"));
            // A full queue takes nothing more and says so, so the cell icon is asked for again.
            for (int i = 0; i < 600; i++) DisplayIcons.request("test:fill" + i, diamond);
            assertEquals(512, pending.size());
            assertFalse(DisplayIcons.request("test:cell", diamond));
            assertTrue(DisplayIcons.request("test:b", diamond));
            pending.remove("test:fill0");
            assertTrue(DisplayIcons.request("test:cell", diamond));
            assertTrue(pending.containsKey("test:cell"));
            DisplayIcons.forget("test:a");
            assertTrue(later.isEmpty());
            // A replay after a reconnect keeps the order: what only a listed recipe asked for waits again.
            DisplayIcons.extend(() -> {
                DisplayIcons.background = true;
                DisplayIcons.request("test:listed", diamond);
                DisplayIcons.request("test:both", diamond);
                DisplayIcons.background = false;
                DisplayIcons.request("test:both", diamond);
                DisplayIcons.request("test:own", diamond);
                return null;
            });
            DisplayIcons.reset();
            DisplayIcons.restore(false);
            assertTrue(pending.containsKey("test:own") && pending.containsKey("test:both"));
            assertTrue(later.containsKey("test:listed") && !pending.containsKey("test:listed"));
        } finally {
            DisplayIcons.background = false;
            java.lang.reflect.Field kept = DisplayIcons.class.getDeclaredField("selection");
            kept.setAccessible(true);
            ((java.util.Map<String, ItemStack>) kept.get(null)).keySet()
                .removeIf(key -> key.startsWith("test:"));
            DisplayIcons.reset();
        }
    }

    @SuppressWarnings("unchecked")
    public void iconsOfTheLastPageGoBehindThoseOfThePageOnShow() throws Exception {
        java.lang.reflect.Field first = DisplayIcons.class.getDeclaredField("pending");
        java.lang.reflect.Field second = DisplayIcons.class.getDeclaredField("later");
        java.lang.reflect.Field kept = DisplayIcons.class.getDeclaredField("selection");
        first.setAccessible(true);
        second.setAccessible(true);
        kept.setAccessible(true);
        java.util.Map<String, ItemStack> pending = (java.util.Map<String, ItemStack>) first.get(null);
        java.util.Map<String, ItemStack> later = (java.util.Map<String, ItemStack>) second.get(null);
        ItemStack diamond = new ItemStack(Items.diamond);
        DisplayIcons.reset();
        try {
            // A large group is opened: its own icons and those of its listed recipes are queued.
            DisplaySnapshot large = DisplayIcons.capture(new DisplayIcons.Capture(), () -> {
                DisplayIcons.request("test:a", diamond);
                DisplayIcons.request("test:shared", diamond);
                DisplayIcons.background = true;
                DisplayIcons.request("test:listed-a", diamond);
                DisplayIcons.request("test:listed-shared", diamond);
                DisplayIcons.background = false;
                return new DisplaySnapshot("queue", "large");
            });
            assertNotNull(large);
            // A hovered stack is no page's icon and keeps its place.
            DisplayIcons.request("test:hover", diamond);
            assertEquals(Arrays.asList("test:a", "test:shared", "test:hover"), new ArrayList<>(pending.keySet()));
            // A second group is opened a moment later. While its page is put together nothing moves.
            DisplayIcons.Capture small = new DisplayIcons.Capture();
            assertNull(DisplayIcons.capture(small, () -> {
                DisplayIcons.request("test:b", diamond);
                return null;
            }));
            assertEquals(
                Arrays.asList("test:a", "test:shared", "test:hover", "test:b"),
                new ArrayList<>(pending.keySet()));
            assertTrue(((java.util.Map<String, ItemStack>) kept.get(null)).containsKey("test:a"));
            DisplaySnapshot shown = DisplayIcons.capture(small, () -> {
                DisplayIcons.request("test:shared", diamond);
                DisplayIcons.background = true;
                DisplayIcons.request("test:listed-b", diamond);
                DisplayIcons.request("test:listed-shared", diamond);
                DisplayIcons.background = false;
                return new DisplaySnapshot("queue", "small");
            });
            assertNotNull(shown);
            // The page on show comes first, then its listed recipes, and only then what the last page alone wanted.
            assertEquals(Arrays.asList("test:shared", "test:hover", "test:b"), new ArrayList<>(pending.keySet()));
            assertEquals(
                Arrays.asList("test:listed-shared", "test:listed-b", "test:a", "test:listed-a"),
                new ArrayList<>(later.keySet()));
            // Nothing is lost: a replay after a reconnect asks for the page on show alone.
            assertEquals(
                new java.util.HashSet<>(Arrays.asList("test:b", "test:shared", "test:listed-b", "test:listed-shared")),
                ((java.util.Map<String, ItemStack>) kept.get(null)).keySet());
            // A full line of waiting icons drops what the last page alone wanted instead of growing.
            DisplayIcons.capture(new DisplayIcons.Capture(), () -> {
                for (int i = 0; i < 300; i++) DisplayIcons.request("test:old" + i, diamond);
                DisplayIcons.background = true;
                for (int i = 0; i < 400; i++) DisplayIcons.request("test:old-listed" + i, diamond);
                DisplayIcons.background = false;
                return new DisplaySnapshot("queue", "huge");
            });
            DisplayIcons.capture(new DisplayIcons.Capture(), () -> {
                DisplayIcons.request("test:new", diamond);
                return new DisplaySnapshot("queue", "next");
            });
            assertTrue(pending.containsKey("test:new"));
            assertFalse(pending.containsKey("test:old0"));
            assertEquals(512, later.size());
        } finally {
            DisplayIcons.background = false;
            ((java.util.Map<String, ItemStack>) kept.get(null)).keySet()
                .removeIf(key -> key.startsWith("test:"));
            DisplayIcons.reset();
        }
    }

    /** Three recipes: a press feeding a mixer, and a sifter with products the group does not track. */
    private static WorklistPlan threeRecipes(String name) throws Exception {
        List<BookmarkItem> entries = new ArrayList<>();
        RecipeId press = recipe(entries, name + "-press", Items.gold_ingot, 1, 4, Items.gold_nugget, 9);
        RecipeId mixer = recipe(
            entries,
            name + "-mixer",
            Items.diamond,
            1,
            2,
            new ItemStack(Items.gold_ingot, 2),
            new ItemStack(Items.coal, 3));
        RecipeId sifter = recipe(entries, name + "-sifter", Items.flint, 1, 6, new ItemStack(Items.clay_ball));
        cacheHandler(press, new MachineRecipeHandler(new ItemStack(Items.gold_ingot)));
        cacheHandler(mixer, new MachineRecipeHandler(new ItemStack(Items.diamond)));
        cacheHandler(sifter, new MachineRecipeHandler(new ItemStack(Items.flint)) {

            @Override
            public codechicken.nei.PositionedStack getResultStack(int recipe) {
                return null;
            }

            @Override
            public List<codechicken.nei.PositionedStack> getIngredientStacks(int recipe) {
                return Collections
                    .singletonList(new codechicken.nei.PositionedStack(new ItemStack(Items.clay_ball), 10, 10));
            }

            @Override
            public List<codechicken.nei.PositionedStack> getOtherStacks(int recipe) {
                return Arrays.asList(
                    new gregtech.nei.GTNEIDefaultHandler.FixedPositionedStack(
                        new ItemStack(Items.flint),
                        100,
                        10,
                        10000),
                    new gregtech.nei.GTNEIDefaultHandler.FixedPositionedStack(
                        new ItemStack(Items.redstone, 3),
                        118,
                        10,
                        5000),
                    new gregtech.nei.GTNEIDefaultHandler.FixedPositionedStack(
                        new ItemStack(Items.quartz),
                        100,
                        28,
                        10000),
                    new gregtech.nei.GTNEIDefaultHandler.FixedPositionedStack(
                        new ItemStack(Items.quartz),
                        118,
                        28,
                        5000));
            }
        });
        return new WorklistPlan(11, entries);
    }

    private static void show(WorklistScreen screen, List<WorklistPlan.Step> steps, RecipeId chosen) throws Exception {
        for (String name : new String[] { "allSteps", "steps" }) {
            java.lang.reflect.Field field = WorklistScreen.class.getDeclaredField(name);
            field.setAccessible(true);
            field.set(screen, steps);
        }
        java.lang.reflect.Field selected = WorklistScreen.class.getDeclaredField("selected");
        selected.setAccessible(true);
        WorklistPlan.Step step = null;
        for (WorklistPlan.Step each : steps) if (each.id.equals(chosen)) step = each;
        selected.set(screen, step);
    }

    /** Every field the display is sent, one by one, with the place of the first difference. */
    private static void assertSamePage(String path, com.google.gson.JsonElement expected,
        com.google.gson.JsonElement actual) {
        if (expected.isJsonObject() && actual.isJsonObject()) {
            List<String> names = new ArrayList<>(), others = new ArrayList<>();
            for (Map.Entry<String, com.google.gson.JsonElement> entry : expected.getAsJsonObject()
                .entrySet()) names.add(entry.getKey());
            for (Map.Entry<String, com.google.gson.JsonElement> entry : actual.getAsJsonObject()
                .entrySet()) others.add(entry.getKey());
            // The order too: the display lists items in the order of this dictionary.
            assertEquals(path + " fields", names, others);
            for (String name : names) assertSamePage(
                path + "." + name,
                expected.getAsJsonObject()
                    .get(name),
                actual.getAsJsonObject()
                    .get(name));
        } else if (expected.isJsonArray() && actual.isJsonArray()) {
            assertEquals(
                path + " length",
                expected.getAsJsonArray()
                    .size(),
                actual.getAsJsonArray()
                    .size());
            for (int i = 0; i < expected.getAsJsonArray()
                .size(); i++)
                assertSamePage(
                    path + "[" + i + "]",
                    expected.getAsJsonArray()
                        .get(i),
                    actual.getAsJsonArray()
                        .get(i));
        } else assertEquals(path, expected, actual);
    }

    private static long missing(DisplaySnapshot page, Item item) {
        String key = DisplaySnapshot.key(new ItemStack(item));
        for (DisplaySnapshot.Row row : page.missing) if (row.key.equals(key)) return row.amount;
        return 0;
    }

    public void displayPageAfterAStockChangeKeepsNeiAnswersAndEqualsAFreshPage() throws Exception {
        WorklistPlan plan = threeRecipes("kept");
        com.google.gson.Gson gson = new com.google.gson.Gson();
        java.lang.reflect.Field held = WorklistScreen.class.getDeclaredField("parts");
        held.setAccessible(true);
        RecipePicture.Painter original = RecipePicture.painter;
        try (DesyncAuditProbe.Client client = new DesyncAuditProbe.Client()) {
            RecipePicture.output = (id, width, height, rgba) -> null;
            RecipePicture.painter = picture -> new byte[picture.width() * picture.scale()
                * picture.height
                * picture.scale()
                * 4];
            DisplayLink link = new DisplayLink(null, () -> true);
            for (boolean recipe : new boolean[] { false, true }) {
                WorklistScreen screen = new WorklistScreen(null, plan);
                List<WorklistPlan.Step> steps = plan.calculate(stock());
                assertEquals(3, steps.size());
                RecipeId chosen = null;
                if (recipe) for (WorklistPlan.Step step : steps) if (!step.dependencies.isEmpty()) chosen = step.id;
                assertEquals(recipe, chosen != null);
                show(screen, steps, chosen);
                DisplaySnapshot opened = screen.newSelection(link);
                assertNotNull(opened);
                assertEquals(recipe ? "recipe" : "queue", opened.kind);
                // Opening asks NEI about every item.
                DisplaySnapshot.Parts parts = (DisplaySnapshot.Parts) held.get(screen);
                assertTrue(parts.lastAsked >= opened.items.size());
                assertEquals(0, parts.lastKept);
                assertTrue(opened.items.size() >= 7);
                // The other recipes' pictures arrive afterwards, as on a real group.
                DisplaySnapshot.Illustrator artist = new DisplaySnapshot.Illustrator(opened);
                while (!artist.done()) artist.step();

                // The same stock counted again, as when an item no recipe uses is moved: nothing is asked.
                // The pictures brought the items of their slots, which the next page has from then on.
                show(screen, plan.calculate(stock()), chosen);
                assertNotNull(screen.newSelection(link));
                show(screen, plan.calculate(stock()), chosen);
                DisplaySnapshot again = screen.newSelection(link);
                assertNotNull(again);
                assertSame(parts, held.get(screen));
                assertEquals(0, parts.lastAsked);
                assertTrue(parts.lastKept >= again.items.size());
                for (String key : opened.items.keySet()) assertSame(opened.items.get(key), again.items.get(key));
                DisplaySnapshot whole = screen.selectionSnapshot();
                for (String key : opened.items.keySet()) assertTrue(opened.items.get(key) != whole.items.get(key));
                assertSamePage("same stock", gson.toJsonTree(whole), gson.toJsonTree(again));
                assertEquals(gson.toJson(whole), gson.toJson(again));
                for (DisplaySnapshot.Operation entry : again.operations) assertNotNull(entry.recipe.picture);

                // Stock arrives, runs out and comes back. Each page is the one a rebuild from nothing gives.
                ItemStack[][] stocks = {
                    // The press can run and the mixer has its coal.
                    stock(new ItemStack(Items.gold_nugget, 36), new ItemStack(Items.coal, 6)),
                    // Ingots in stock: the mixer becomes ready and the press has less to do.
                    stock(new ItemStack(Items.gold_ingot, 2), new ItemStack(Items.coal, 6)),
                    stock(new ItemStack(Items.gold_ingot, 4), new ItemStack(Items.coal, 6)),
                    // Coal is used up elsewhere: a new shortage.
                    stock(new ItemStack(Items.gold_ingot, 4), new ItemStack(Items.coal, 2)),
                    // Clay for the sifter, whose untracked products scale with its runs.
                    stock(new ItemStack(Items.clay_ball, 64), new ItemStack(Items.flint, 3)),
                    // Everything runs out again.
                    stock() };
                String last = gson.toJson(again);
                long coalBefore = missing(again, Items.coal);
                List<Long> coal = new ArrayList<>();
                List<Long> ready = new ArrayList<>();
                for (int i = 0; i < stocks.length; i++) {
                    List<WorklistPlan.Step> next = plan.calculate(stocks[i]);
                    RecipeId keep = null;
                    for (WorklistPlan.Step step : next) if (step.id.equals(chosen)) keep = chosen;
                    if (recipe && keep == null) continue;
                    show(screen, next, keep);
                    DisplaySnapshot kept = screen.newSelection(link);
                    assertNotNull("stock " + i, kept);
                    // The tooltips were kept: only an item or a count the last page did not have is asked for.
                    assertSame(parts, held.get(screen));
                    assertTrue("stock " + i + " kept " + parts.lastKept, parts.lastKept > 0);
                    DisplaySnapshot fresh = screen.selectionSnapshot();
                    assertSamePage("stock " + i, gson.toJsonTree(fresh), gson.toJsonTree(kept));
                    assertEquals(gson.toJson(fresh), gson.toJson(kept));
                    assertNotEquals("stock " + i + " changes the page", last, gson.toJson(kept));
                    last = gson.toJson(kept);
                    coal.add(missing(recipe ? kept : kept, Items.coal));
                    long sum = 0;
                    for (DisplaySnapshot.Operation entry : kept.operations) sum += entry.ready;
                    ready.add(sum);
                }
                if (!recipe) {
                    // The amounts did follow the stock: coal is covered, short again, and all of it missing at last.
                    assertEquals(6, coalBefore);
                    assertEquals(Arrays.asList(0L, 0L, 0L, 4L, 6L, 6L), coal);
                    assertEquals(0, (long) ready.get(5));
                    assertTrue(ready.get(0) > 0 && ready.get(2) > 0 && ready.get(4) > 0);
                }
            }
        } finally {
            RecipePicture.painter = original;
            RecipePicture.output = null;
            RecipePicture.reset(true);
        }
    }

    public void displayPageOfALargeGroupIsPutTogetherOverSeveralTicks() throws Exception {
        WorklistPlan plan = threeRecipes("parts");
        com.google.gson.Gson gson = new com.google.gson.Gson();
        java.lang.reflect.Field kept = DisplayIcons.class.getDeclaredField("selection");
        kept.setAccessible(true);
        long usual = WorklistScreen.slice;
        try (DesyncAuditProbe.Client client = new DesyncAuditProbe.Client()) {
            // No time for a second job in a tick: every call lists one recipe, or describes one.
            WorklistScreen.slice = 0;
            DisplayLink link = new DisplayLink(null, () -> true);
            WorklistScreen screen = new WorklistScreen(null, plan);
            List<WorklistPlan.Step> steps = plan.calculate(stock());
            assertEquals(3, steps.size());
            show(screen, steps, null);
            Object replay = kept.get(null);
            DisplaySnapshot page = null;
            int calls = 0;
            while (page == null && calls++ < 30) {
                // Until the page is whole, a reconnect replays the icons of the page the display has.
                assertSame(replay, kept.get(null));
                page = screen.newSelection(link);
            }
            // Three entries, the shortages, and three recipes described: a tick each.
            assertEquals(7, calls);
            assertTrue(replay != kept.get(null));
            assertEquals(3, page.operations.size());
            for (DisplaySnapshot.Operation entry : page.operations) assertNotNull(entry.recipe);
            assertSamePage("in parts", gson.toJsonTree(screen.selectionSnapshot()), gson.toJsonTree(page));
            assertNull(screen.newSelection(link));
            assertNull(screen.newSelection(link));

            // Stock changes while a page is under way: that page is given up and the new one started.
            show(screen, plan.calculate(stock(new ItemStack(Items.coal, 6))), null);
            assertNull(screen.newSelection(link));
            assertNull(screen.newSelection(link));
            show(screen, plan.calculate(stock(new ItemStack(Items.coal, 2))), null);
            DisplaySnapshot changed = null;
            calls = 0;
            while (changed == null && calls++ < 30) changed = screen.newSelection(link);
            assertEquals(7, calls);
            assertEquals(4, missing(changed, Items.coal));
            assertSamePage("after a change", gson.toJsonTree(screen.selectionSnapshot()), gson.toJsonTree(changed));
            assertNull(screen.newSelection(link));

            // A recipe is chosen: its page too arrives whole, a few ticks later.
            RecipeId chosen = steps.get(0).id;
            show(screen, plan.calculate(stock(new ItemStack(Items.coal, 2))), chosen);
            DisplaySnapshot recipe = null;
            calls = 0;
            while (recipe == null && calls++ < 30) recipe = screen.newSelection(link);
            // The same jobs and one more, which names the chosen recipe.
            assertEquals(8, calls);
            assertEquals("recipe", recipe.kind);
            assertNotNull(recipe.recipeId);
            assertSamePage("recipe", gson.toJsonTree(screen.selectionSnapshot()), gson.toJsonTree(recipe));

            // With the usual share of a tick a small group still arrives in the call that starts it.
            WorklistScreen.slice = 60_000_000_000L;
            show(screen, plan.calculate(stock()), null);
            assertNotNull(screen.newSelection(link));
        } finally {
            WorklistScreen.slice = usual;
        }
    }

    @SuppressWarnings("unchecked")
    public void displayPageIsFinishedAfterItsScreenClosesAndAReconnectLeavesItNoBlankIcon() throws Exception {
        WorklistPlan plan = threeRecipes("closed");
        com.google.gson.Gson gson = new com.google.gson.Gson();
        long usual = WorklistScreen.slice;
        try (DesyncAuditProbe.Client client = new DesyncAuditProbe.Client()) {
            WorklistScreen.slice = 0;
            DisplayLink link = new DisplayLink(null, () -> true);
            WorklistScreen screen = new WorklistScreen(null, plan);
            show(screen, plan.calculate(stock()), null);
            // Two pieces while the Worklist is on show. Then the player leaves it for the machine.
            assertNull(DisplayCapture.page(screen, link));
            assertNull(DisplayCapture.page(screen, link));
            assertTrue(screen.buildingSelection());
            for (int piece = 3; piece <= 6; piece++) assertNull(DisplayCapture.page(null, link));
            // Before the last piece the display restarts: it holds no icon any more, and the lines are emptied.
            DisplayIcons.reset();
            DisplayIcons.restore(false);
            DisplaySnapshot page = null;
            int calls = 6;
            while (page == null && calls++ < 30) page = DisplayCapture.page(null, link);
            assertEquals(7, calls);
            // Every icon of the page waits to be sent, those the earlier pieces asked for before the restart too.
            java.util.Set<String> waiting = new java.util.HashSet<>();
            for (String name : new String[] { "pending", "later" }) {
                java.lang.reflect.Field line = DisplayIcons.class.getDeclaredField(name);
                line.setAccessible(true);
                waiting.addAll(((Map<String, ItemStack>) line.get(null)).keySet());
            }
            java.lang.reflect.Field kept = DisplayIcons.class.getDeclaredField("selection");
            kept.setAccessible(true);
            java.util.Set<String> wanted = ((Map<String, ItemStack>) kept.get(null)).keySet();
            assertTrue(wanted.size() >= 3);
            for (String key : wanted) assertTrue(key, waiting.contains(key));

            // The same seven pieces as with the screen open, and the same page. Building the page for the
            // comparison asks for every icon itself, so it comes after the icons were looked at.
            assertSamePage("closed", gson.toJsonTree(screen.selectionSnapshot()), gson.toJsonTree(page));
            assertFalse(screen.buildingSelection());
            // A closed screen with nothing under way is not asked again.
            java.lang.reflect.Field unfinished = DisplayCapture.class.getDeclaredField("unfinished");
            unfinished.setAccessible(true);
            assertNull(unfinished.get(null));
            assertNull(DisplayCapture.page(null, link));
        } finally {
            WorklistScreen.slice = usual;
        }
    }

    public void displayDescribesEveryGroupRecipeAndFollowsTheGamesChoice() throws Exception {
        List<BookmarkItem> entries = new ArrayList<>();
        RecipeId press = recipe(entries, "list-press", Items.gold_ingot, 1, 4, Items.gold_nugget, 9);
        RecipeId mixer = recipe(
            entries,
            "list-mixer",
            Items.diamond,
            1,
            2,
            new ItemStack(Items.gold_ingot, 2),
            new ItemStack(Items.coal, 3));
        cacheHandler(press, new MachineRecipeHandler(new ItemStack(Items.gold_ingot)));
        cacheHandler(mixer, new MachineRecipeHandler(new ItemStack(Items.diamond)));
        WorklistPlan plan = new WorklistPlan(9, entries);
        List<WorklistPlan.Step> steps = plan.calculate(stock(new ItemStack(Items.coal, 2)));
        assertEquals(2, steps.size());
        List<String> sent = new ArrayList<>();
        RecipePicture.Painter original = RecipePicture.painter;
        try (DesyncAuditProbe.Client client = new DesyncAuditProbe.Client()) {
            WorklistScreen screen = new WorklistScreen(null, plan);
            for (String name : new String[] { "allSteps", "steps" }) {
                java.lang.reflect.Field field = WorklistScreen.class.getDeclaredField(name);
                field.setAccessible(true);
                field.set(screen, steps);
            }
            DisplayLink link = new DisplayLink(null, () -> true);
            DisplaySnapshot list = screen.newSelection(link);
            assertEquals("queue", list.kind);
            assertEquals(Integer.valueOf(0), list.selection);
            assertNull(list.recipeId);
            assertEquals(2, list.operations.size());
            for (int i = 0; i < 2; i++) {
                WorklistPlan.Step step = steps.get(i);
                DisplaySnapshot.Operation entry = list.operations.get(i);
                assertEquals(DisplaySnapshot.id(step), entry.id);
                assertEquals("recipe", entry.recipe.kind);
                assertEquals(step.machine, entry.recipe.title);
                assertEquals(step.runs, entry.recipe.runs);
                assertEquals(step.readyRuns, entry.recipe.ready);
                assertTrue(entry.recipe.available);
                assertEquals(step.inputs.size(), entry.recipe.inputs.size());
                assertEquals(step.unresolvedInputs.size(), entry.recipe.missing.size());
                assertEquals(entry.outputs.get(0).amount, entry.recipe.outputs.get(0).amount);
                // Every item is described once, in the page that lists the recipes.
                assertTrue(entry.recipe.items.isEmpty());
                for (DisplaySnapshot.Row row : entry.recipe.inputs) assertTrue(list.items.containsKey(row.key));
                assertNull(entry.recipe.picture);
            }
            assertNotEquals(list.operations.get(0).id, list.operations.get(1).id);
            WorklistPlan.Step last = steps.get(1), first = steps.get(0);
            WorklistPlan.Step consumer = last.dependencies.isEmpty() ? first : last;
            DisplaySnapshot.Operation waiting = list.operations.get(steps.indexOf(consumer));
            assertEquals(1, waiting.recipe.upstream.size());
            assertEquals(
                4,
                waiting.recipe.missing.stream()
                    .filter(row -> row.key.equals(DisplaySnapshot.key(new ItemStack(Items.coal))))
                    .findFirst()
                    .get().amount);
            String json = new com.google.gson.Gson().toJson(list);
            assertTrue(json.contains("\"recipe\":{"));
            assertTrue(json.contains("\"selection\":0"));
            assertFalse(json.contains("\"owner\""));
            assertFalse(json.contains("\"ref\""));
            // Without a display nothing is drawn later either.
            DisplaySnapshot.Illustrator idle = new DisplaySnapshot.Illustrator(list);
            while (!idle.done()) assertNull(idle.step());

            // Enter on a list row is the player's choice of that recipe: the counter moves and the page names it.
            java.lang.reflect.Method typed = WorklistScreen.class.getDeclaredMethod("keyTyped", char.class, int.class);
            typed.setAccessible(true);
            screen.mc = client.mc;
            typed.invoke(screen, '\r', org.lwjgl.input.Keyboard.KEY_RETURN);
            DisplaySnapshot chosen = screen.newSelection(link);
            assertEquals("recipe", chosen.kind);
            assertEquals(Integer.valueOf(1), chosen.selection);
            assertEquals(list.groupVisit, chosen.groupVisit);
            assertEquals(list.operations.get(0).id, chosen.recipeId);
            assertEquals(2, chosen.operations.size());
            assertEquals(chosen.recipeId, chosen.operations.get(0).id);
            assertEquals(chosen.inputs.size(), chosen.operations.get(0).recipe.inputs.size());
            // A stock refresh replaces the steps without a new choice.
            java.lang.reflect.Field all = WorklistScreen.class.getDeclaredField("allSteps");
            all.setAccessible(true);
            all.set(screen, new ArrayList<>(steps));
            java.lang.reflect.Field shown = WorklistScreen.class.getDeclaredField("displayed");
            shown.setAccessible(true);
            shown.set(screen, null);
            assertEquals(Integer.valueOf(1), screen.newSelection(link).selection);

            // With a display, the open recipe is drawn with its page and the others one call at a time.
            RecipePicture.output = (id, width, height, rgba) -> {
                sent.add(id);
                return null;
            };
            RecipePicture.painter = picture -> new byte[picture.width() * picture.scale()
                * picture.height
                * picture.scale()
                * 4];
            shown.set(screen, null);
            DisplaySnapshot drawn = screen.newSelection(link);
            assertNotNull(drawn.picture);
            assertSame(drawn.picture, drawn.operations.get(0).recipe.picture);
            assertNull(drawn.operations.get(1).recipe.picture);
            assertEquals(1, sent.size());
            DisplaySnapshot.Illustrator later = new DisplaySnapshot.Illustrator(drawn);
            DisplaySnapshot finished = null;
            int calls = 0;
            while (!later.done()) {
                finished = later.step();
                calls++;
            }
            // The open recipe is skipped and the one other recipe drawn in the same call.
            assertEquals(1, calls);
            assertNotNull(finished);
            assertTrue(drawn != finished);
            // The page already sent is never changed. Its replacement has the second picture and its slots' items.
            assertNull(drawn.operations.get(1).recipe.picture);
            DisplaySnapshot.Picture second = finished.operations.get(1).recipe.picture;
            assertNotNull(second);
            assertEquals(2, sent.size());
            assertEquals(second.id, sent.get(1));
            assertSame(drawn.operations.get(0), finished.operations.get(0));
            assertEquals(drawn.operations.get(1).id, finished.operations.get(1).id);
            assertEquals(drawn.recipeId, finished.recipeId);
            assertEquals(drawn.selection, finished.selection);
            assertTrue(
                finished.items.keySet()
                    .containsAll(drawn.items.keySet()));
            // The next refresh has both pictures at once and draws nothing more.
            shown.set(screen, null);
            DisplaySnapshot again = screen.newSelection(link);
            assertEquals(second.id, again.operations.get(1).recipe.picture.id);
            DisplaySnapshot.Illustrator nothing = new DisplaySnapshot.Illustrator(again);
            while (!nothing.done()) assertNull(nothing.step());
            assertEquals(2, sent.size());
            // A new receiver has neither picture: both are sent again, and the page itself needs no change.
            RecipePicture.reset(false);
            DisplaySnapshot.Illustrator reconnected = new DisplaySnapshot.Illustrator(again);
            while (!reconnected.done()) assertNull(reconnected.step());
            assertEquals(4, sent.size());
            assertEquals(sent.subList(0, 2), sent.subList(2, 4));

            // A picture the link dropped while the display stalled is drawn again before its page goes out.
            RecipePicture.reset(false);
            List<String> dropping = new ArrayList<>();
            RecipePicture.output = (id, width, height, rgba) -> {
                dropping.add(id);
                // The first picture queued is lost when the second arrives.
                return dropping.size() == 2 ? dropping.get(0) : null;
            };
            shown.set(screen, null);
            DisplaySnapshot stalled = screen.newSelection(link);
            assertNull(stalled.operations.get(1).recipe.picture);
            DisplaySnapshot.Illustrator retry = new DisplaySnapshot.Illustrator(stalled);
            DisplaySnapshot settled = null;
            while (!retry.done()) {
                DisplaySnapshot out = retry.step();
                if (out != null) settled = out;
            }
            assertNotNull(settled);
            assertEquals(3, dropping.size());
            assertEquals(dropping.get(0), dropping.get(2));
            assertTrue(RecipePicture.delivered(settled.operations.get(0).recipe.picture.id));
            assertTrue(RecipePicture.delivered(settled.operations.get(1).recipe.picture.id));
            RecipePicture.output = (id, width, height, rgba) -> {
                sent.add(id);
                return null;
            };

            // A group past the 64 described recipes: the rest stay plain entries, and one call draws one picture.
            List<WorklistPlan.Step> many = new ArrayList<>();
            for (int i = 0; i < 33; i++) many.addAll(steps);
            RecipePicture.reset(false);
            DisplaySnapshot big = DisplaySnapshot.worklist("big", many, null, new ArrayList<>(), false, null);
            big.detail(many, null, id -> "upstream", null);
            assertEquals(66, big.operations.size());
            for (int i = 0; i < 66; i++) {
                assertEquals(i < DisplaySnapshot.DETAILED, big.operations.get(i).id != null);
                assertEquals(i < DisplaySnapshot.DETAILED, big.operations.get(i).recipe != null);
                if (i < DisplaySnapshot.DETAILED) assertNull(big.operations.get(i).recipe.picture);
            }
            DisplaySnapshot.Illustrator wide = new DisplaySnapshot.Illustrator(big);
            DisplaySnapshot full = null;
            int turns = 0;
            sent.clear();
            while (!wide.done()) {
                int had = sent.size();
                DisplaySnapshot out = wide.step();
                assertTrue(sent.size() - had <= 1);
                // Nothing goes out until every described recipe has its picture.
                if (turns < DisplaySnapshot.DETAILED) assertNull(out);
                if (out != null) full = out;
                turns++;
            }
            assertEquals(DisplaySnapshot.DETAILED + 1, turns);
            assertEquals(2, sent.size());
            assertNotNull(full);
            for (int i = 0; i < 66; i++) {
                DisplaySnapshot recipe = full.operations.get(i).recipe;
                assertEquals(i < DisplaySnapshot.DETAILED, recipe != null && recipe.picture != null);
            }
            String wire = new com.google.gson.Gson().toJson(full);
            assertEquals(DisplaySnapshot.DETAILED, wire.split("\"recipe\":\\{", -1).length - 1);

            // Escape leaves the recipe like the Back button: the queue goes out at once, once, with the same count.
            typed.invoke(screen, (char) 27, org.lwjgl.input.Keyboard.KEY_ESCAPE);
            DisplaySnapshot back = screen.newSelection(link);
            assertNotNull(back);
            assertEquals("queue", back.kind);
            assertEquals(chosen.selection, back.selection);
            assertEquals(list.groupVisit, back.groupVisit);
            assertNull(back.recipeId);
            assertNull(screen.newSelection(link));
        } finally {
            RecipePicture.painter = original;
            RecipePicture.output = null;
            RecipePicture.reset(true);
        }
    }

    public void virtualCircuitsDoNotHideMissingToolsOrMaterials() throws Exception {
        Item circuit = programmedCircuit();
        List<BookmarkItem> recipes = new ArrayList<>();
        RecipeId id = recipe(
            recipes,
            "configured-press",
            Items.diamond,
            1,
            12,
            new ItemStack(Items.iron_ingot),
            new ItemStack(circuit, 0, 6),
            new ItemStack(Items.stick, 0));
        cacheHandler(id, new MachineRecipeHandler(new ItemStack(Items.diamond)));
        WorklistPlan plan = new WorklistPlan(1, recipes);
        assertEquals(
            0,
            plan.calculate(stock(new ItemStack(Items.iron_ingot, 4)))
                .get(0).readyRuns);
        assertEquals(2, plan.missingMaterials.size());
        assertFalse(
            plan.missingMaterials.stream()
                .anyMatch(item -> item.itemStack.getItem() == circuit));
        WorklistPlan.Step partial = plan
            .calculate(stock(new ItemStack(Items.iron_ingot, 4), new ItemStack(Items.stick)))
            .get(0);
        assertEquals(4, partial.readyRuns);
        assertEquals(1, partial.unresolvedInputs.size());
        assertEquals(8, partial.unresolvedInputs.get(0).amount);
        assertEquals(1, plan.missingMaterials.size());
        assertEquals(Items.iron_ingot, plan.missingMaterials.get(0).itemStack.getItem());
        assertEquals(8, plan.missingMaterials.get(0).amount);
        assertEquals(
            12,
            plan.calculate(stock(new ItemStack(Items.iron_ingot, 12), new ItemStack(Items.stick)))
                .get(0).readyRuns);
        assertTrue(plan.missingMaterials.isEmpty());
    }

    public void consumedCircuitsAndRegistryLookalikesRemainPhysical() throws Exception {
        Item circuit = programmedCircuit();
        List<BookmarkItem> recipes = new ArrayList<>();
        RecipeId id = recipe(recipes, "physical-circuit", Items.diamond, 1, 5, new ItemStack(circuit, 1, 6));
        cacheHandler(id, new MachineRecipeHandler(new ItemStack(Items.diamond)));
        WorklistPlan plan = new WorklistPlan(1, recipes);
        assertEquals(
            0,
            plan.calculate(stock(new ItemStack(circuit, 5, 7)))
                .get(0).readyRuns);
        assertEquals(1, plan.missingMaterials.size());
        assertEquals(5, plan.missingMaterials.get(0).amount);
        assertEquals(
            5,
            plan.calculate(stock(new ItemStack(circuit, 5, 6)))
                .get(0).readyRuns);
        assertTrue(plan.missingMaterials.isEmpty());

        Item lookalike = new Item().setHasSubtypes(true)
            .setUnlocalizedName("programmedCircuitFixture");
        registerFixtureItem(lookalike, "anothermod:gt.integrated_circuit");
        recipes = new ArrayList<>();
        id = recipe(recipes, "physical-lookalike", Items.emerald, 1, 2, new ItemStack(lookalike, 0, 6));
        cacheHandler(id, new MachineRecipeHandler(new ItemStack(Items.emerald)));
        plan = new WorklistPlan(1, recipes);
        assertEquals(
            0,
            plan.calculate(stock(new ItemStack(circuit, 1, 6)))
                .get(0).readyRuns);
        assertEquals(1, plan.missingMaterials.size());
        assertEquals(lookalike, plan.missingMaterials.get(0).itemStack.getItem());
        assertEquals(
            2,
            plan.calculate(stock(new ItemStack(lookalike, 1, 6)))
                .get(0).readyRuns);
    }

    public void machineDisplayOrdersReadyThenRemainingRuns() throws Exception {
        List<BookmarkItem> recipes = new ArrayList<>();
        RecipeId small = recipe(recipes, "small-ready", Items.diamond, 4, 5, Items.iron_ingot, 1);
        RecipeId large = recipe(recipes, "large-partial", Items.emerald, 1, 20, Items.gold_ingot, 1);
        RecipeId waitingSmall = recipe(recipes, "small-waiting", Items.redstone, 1, 8, Items.coal, 1);
        RecipeId waitingLarge = recipe(recipes, "large-waiting", Items.quartz, 1, 100, Items.flint, 1);
        for (BookmarkItem item : recipes) if (item.type == BookmarkItemType.RESULT)
            cacheHandler(item.recipeId, new MachineRecipeHandler(item.itemStack));
        WorklistPlan plan = new WorklistPlan(1, recipes);
        List<WorklistPlan.Step> calculated = plan
            .calculate(stock(new ItemStack(Items.iron_ingot, 5), new ItemStack(Items.gold_ingot)));
        List<RecipeId> original = stepIds(calculated);
        List<WorklistPlan.Step> display = new ArrayList<>(calculated);
        WorklistOrder.sortMachineRows(display);
        assertEquals(Arrays.asList(large, small, waitingLarge, waitingSmall), stepIds(display));
        assertEquals(1, display.get(0).readyRuns);
        assertEquals(20, display.get(0).runs);
        assertEquals(original, stepIds(calculated));
        display.removeIf(step -> step.readyRuns == 0);
        WorklistOrder.sortMachineRows(display);
        assertEquals(Arrays.asList(large, small), stepIds(display));
        display.get(1).runs = Long.MAX_VALUE;
        WorklistOrder.sortMachineRows(display);
        assertEquals(Arrays.asList(small, large), stepIds(display));
    }

    public void machineDisplayReordersAfterStockChangesWithoutChangingCrafting() throws Exception {
        List<BookmarkItem> recipes = new ArrayList<>();
        RecipeId small = recipe(recipes, "small-machine", Items.diamond, 1, 5, Items.iron_ingot, 1);
        RecipeId large = recipe(recipes, "large-machine", Items.emerald, 1, 20, Items.gold_ingot, 1);
        RecipeId crafting = recipe(recipes, "crafting", Items.stick, 1, 40, Items.flint, 1);
        cacheHandler(small, new MachineRecipeHandler(new ItemStack(Items.diamond)));
        cacheHandler(large, new MachineRecipeHandler(new ItemStack(Items.emerald)));
        cacheHandler(crafting, new ShapedRecipeHandler(new ItemStack(Items.stick)));
        WorklistPlan plan = new WorklistPlan(1, recipes);
        ItemStack[] inventory = stock(new ItemStack(Items.iron_ingot, 5), new ItemStack(Items.flint, 40));
        List<WorklistPlan.Step> first = plan.calculate(inventory);
        int craftingIndex = stepIds(first).indexOf(crafting);
        WorklistOrder.sortMachineRows(first);
        assertEquals(craftingIndex, stepIds(first).indexOf(crafting));
        assertTrue(stepIds(first).indexOf(small) < stepIds(first).indexOf(large));
        inventory[2] = new ItemStack(Items.gold_ingot, 20);
        List<WorklistPlan.Step> next = plan.calculate(inventory);
        craftingIndex = stepIds(next).indexOf(crafting);
        WorklistOrder.sortMachineRows(next);
        assertEquals(craftingIndex, stepIds(next).indexOf(crafting));
        assertTrue(stepIds(next).indexOf(large) < stepIds(next).indexOf(small));
        plan.setCompleted(
            plan.progressOutputs()
                .stream()
                .filter(item -> item.recipeId.equals(large))
                .findFirst()
                .get(),
            18);
        next = plan.calculate(inventory);
        WorklistOrder.sortMachineRows(next);
        assertTrue(stepIds(next).indexOf(small) < stepIds(next).indexOf(large));
        assertEquals(
            crafting,
            new CraftingChain(plan, inventory)
                .inspect(inventory, NeiChainIntegrationTest::fixtureAvailability).next.id);
    }

    private static List<RecipeId> stepIds(List<WorklistPlan.Step> steps) {
        List<RecipeId> ids = new ArrayList<>();
        for (WorklistPlan.Step step : steps) ids.add(step.id);
        return ids;
    }

    public static class ReturningTool extends Item {

        ReturningTool() {
            setMaxStackSize(1);
            setMaxDamage(1000);
        }

        @Override
        public boolean hasContainerItem(ItemStack stack) {
            return true;
        }

        @Override
        public ItemStack getContainerItem(ItemStack stack) {
            // Deliberately mutate the supplied stack, as real mod tools can do.
            stack.setItemDamage(stack.getItemDamage() + 1);
            return stack.getItemDamage() >= getMaxDamage() ? null : stack;
        }
    }

    public void returnedCraftingToolsAllowBulkWithoutChangingStock() throws Exception {
        Item tool = new ReturningTool();
        registerFixtureItem(tool, "fixture:returning_tool");
        List<BookmarkItem> recipes = new ArrayList<>();
        recipe(recipes, "file-plates", Items.diamond, 1, 128, new ItemStack(Items.iron_ingot), new ItemStack(tool));
        registerCrafting(recipes);
        WorklistPlan plan = new WorklistPlan(1, recipes);
        ItemStack[] inventory = stock(
            new ItemStack(Items.iron_ingot, 64),
            new ItemStack(Items.iron_ingot, 64),
            new ItemStack(tool));
        WorklistPlan.Step step = plan.calculate(inventory)
            .get(0);
        assertEquals(128, step.runs);
        assertEquals(64, step.readyRuns);
        assertEquals(1, step.reusableInputs.size());
        // One tool serves all 128 runs. The display's total said 128 of them, "128 · Not consumed".
        DisplaySnapshot shown = DisplaySnapshot
            .worklist("Crafting", Collections.emptyList(), step, plan.missingMaterials, false, null);
        assertEquals(2, shown.inputs.size());
        for (DisplaySnapshot.Row row : shown.inputs) assertEquals(row.reusable ? 1 : 128, row.amount);
        assertEquals(
            1,
            shown.inputs.stream()
                .filter(row -> row.reusable)
                .count());
        // A crafting handler's tool slot is an ordinary stack of one. The plan knows the tool is kept.
        cacheHandler(step.id, new ShapedRecipeHandler(new ItemStack(Items.diamond)) {

            @Override
            public List<codechicken.nei.PositionedStack> getIngredientStacks(int recipe) {
                return Arrays.asList(
                    new codechicken.nei.PositionedStack(new ItemStack(Items.iron_ingot), 0, 0),
                    new codechicken.nei.PositionedStack(new ItemStack(tool), 18, 0));
            }
        });
        DisplaySnapshot visited = DisplaySnapshot.history(step, null);
        assertEquals(2, visited.inputs.size());
        assertFalse(visited.inputs.get(0).reusable);
        assertTrue(visited.inputs.get(1).reusable);
        registerCrafting(recipes);
        assertTrue(plan.missingMaterials.isEmpty());
        assertEquals(
            64,
            new CraftingChain(plan, inventory)
                .inspect(inventory, NeiChainIntegrationTest::fixtureAvailability).batches);
        assertEquals(0, inventory[2].getItemDamage());
        assertEquals(1, inventory[2].stackSize);
        assertEquals(64, inventory[0].stackSize);
        assertEquals(1, recipes.get(2).factor);
        boolean paused = codechicken.nei.recipe.StackInfo.isPausedItemDamageSound();
        codechicken.nei.recipe.StackInfo.pauseItemDamageSound(true);
        assertEquals(64, CraftingToolUses.available(inventory[2]));
        assertTrue(codechicken.nei.recipe.StackInfo.isPausedItemDamageSound());
        codechicken.nei.recipe.StackInfo.pauseItemDamageSound(paused);
        inventory[0] = new ItemStack(Items.diamond, 64);
        inventory[2].setItemDamage(64);
        step = plan.calculate(inventory)
            .get(0);
        assertEquals(64, step.runs);
        assertEquals(64, step.readyRuns);
        assertEquals(64, inventory[2].getItemDamage());
    }

    public void returnedToolDurabilityAndSimultaneousSlotsBoundTheBatch() throws Exception {
        Item tool = new ReturningTool();
        registerFixtureItem(tool, "fixture:returning_tool");
        List<BookmarkItem> recipes = new ArrayList<>();
        recipe(
            recipes,
            "two-tools",
            Items.diamond,
            1,
            64,
            new ItemStack(Items.iron_ingot),
            new ItemStack(tool),
            new ItemStack(tool));
        registerCrafting(recipes);
        WorklistPlan plan = new WorklistPlan(1, recipes);
        ItemStack[] inventory = stock(new ItemStack(Items.iron_ingot, 64), new ItemStack(tool));
        assertEquals(
            0,
            plan.calculate(inventory)
                .get(0).readyRuns);
        inventory[2] = new ItemStack(tool, 1, 996);
        assertEquals(
            4,
            plan.calculate(inventory)
                .get(0).readyRuns);
        assertEquals(996, inventory[2].getItemDamage());
        inventory[2].setItemDamage(999);
        assertEquals(
            1,
            plan.calculate(inventory)
                .get(0).readyRuns);
        inventory[2].setItemDamage(0);
        assertEquals(
            64,
            plan.calculate(inventory)
                .get(0).readyRuns);
    }

    public void toolChecksLeaveRealStackUntouched() {
        Item item = new ReturningTool() {

            @Override
            public boolean hasContainerItem(ItemStack stack) {
                stack.setItemDamage(500);
                return true;
            }
        };
        ItemStack original = new ItemStack(item, 1, 999);
        assertTrue(CraftingToolUses.canReturn(original));
        assertEquals(999, original.getItemDamage());
        assertEquals(1, CraftingToolUses.available(original));
        assertEquals(999, original.getItemDamage());
    }

    public void usedToolReturnsKeepMaterialAndDamage() {
        Item tool = new ReturningTool();
        ItemStack original = new ItemStack(tool, 1, 997);
        assertTrue(CraftingToolUses.matchesReturn(original, new ItemStack(tool, 1, 997), 0));
        assertTrue(CraftingToolUses.matchesReturn(original, new ItemStack(tool, 1, 998), 1));
        assertFalse(CraftingToolUses.matchesReturn(original, new ItemStack(tool, 1, 998), 2));
        assertFalse(CraftingToolUses.matchesReturn(original, new ItemStack(tool, 1, 999), 1));
        assertTrue(CraftingToolUses.matchesReturn(original, new ItemStack(tool, 1, 999), 2));
        assertFalse(CraftingToolUses.matchesReturn(original, new ItemStack(tool, 1, 1000), 3));
        ItemStack differentlyTagged = new ItemStack(tool, 1, 998);
        differentlyTagged.setTagCompound(new net.minecraft.nbt.NBTTagCompound());
        differentlyTagged.getTagCompound()
            .setString("material", "other");
        assertFalse(CraftingToolUses.matchesReturn(original, differentlyTagged, 1));
        assertEquals(997, original.getItemDamage());
    }

    public void returnedToolPrefersItsOriginAndFallsBackSafely() {
        Item tool = new ReturningTool();
        for (int mode = 0; mode < 4; mode++) {
            OverflowFixture fixture = new OverflowFixture();
            fixture.targets.get(1)
                .putStack(new ItemStack(tool, 1, 120));
            fixture.sources.get(2)
                .putStack(new ItemStack(tool, 1, 700));
            CraftingToolReturns returns = recordedTools(fixture, fixture.targets.get(1));
            fixture.targets.get(1)
                .putStack(mode == 0 ? null : new ItemStack(Items.gold_ingot));
            fixture.sources.get(3)
                .putStack(new ItemStack(tool, 1, 121));
            if (mode == 2) for (net.minecraft.inventory.Slot slot : fixture.targets)
                slot.putStack(new ItemStack(Items.gold_ingot));
            if (mode == 3) fixture.closeAfter = 0;
            assertEquals(
                mode == 0 ? CraftingToolReturns.Result.RETURNED : CraftingToolReturns.Result.KEPT_IN_PLAYER,
                returns.restore(fixture, 1));
            assertEquals(
                700,
                fixture.sources.get(2)
                    .getStack()
                    .getItemDamage());
            assertNull(fixture.cursor());
            if (mode == 0) {
                assertNull(
                    fixture.sources.get(3)
                        .getStack());
                assertEquals(
                    121,
                    fixture.targets.get(mode == 0 ? 1 : 0)
                        .getStack()
                        .getItemDamage());
                assertEquals(2, fixture.clicks);
            } else {
                assertEquals(
                    121,
                    fixture.sources.get(3)
                        .getStack()
                        .getItemDamage());
                assertEquals(0, fixture.clicks);
            }
        }
    }

    private static CraftingToolReturns recordedTools(OverflowFixture fixture, net.minecraft.inventory.Slot... origins) {
        List<net.minecraft.inventory.Slot> all = new ArrayList<>(fixture.sources);
        all.addAll(fixture.targets);
        net.minecraft.inventory.InventoryBasic matrix = new net.minecraft.inventory.InventoryBasic("Grid", false, 9);
        java.util.Set<net.minecraft.inventory.Slot> grid = new java.util.LinkedHashSet<>();
        for (int i = 0; i < 9; i++) grid.add(new net.minecraft.inventory.Slot(matrix, i, 0, 0));
        all.addAll(grid);
        CraftingToolReturns returns = new CraftingToolReturns(all);
        returns.beginFill(grid);
        int index = 0;
        for (net.minecraft.inventory.Slot origin : origins) {
            returns.movingFrom(origin);
            matrix.setInventorySlotContents(index++, origin.getStack());
            origin.putStack(null);
        }
        returns.filled();
        for (net.minecraft.inventory.Slot slot : grid) slot.putStack(null);
        return returns;
    }

    public void equalReturnedToolsKeepBothRecordedOrigins() {
        Item tool = new ReturningTool();
        OverflowFixture fixture = new OverflowFixture();
        fixture.targets.get(0)
            .putStack(new ItemStack(tool, 1, 120));
        fixture.targets.get(1)
            .putStack(new ItemStack(tool, 1, 120));
        CraftingToolReturns returns = recordedTools(fixture, fixture.targets.get(0), fixture.targets.get(1));
        fixture.targets.get(0)
            .putStack(null);
        fixture.targets.get(1)
            .putStack(null);
        fixture.sources.get(2)
            .putStack(new ItemStack(tool, 1, 121));
        fixture.sources.get(3)
            .putStack(new ItemStack(tool, 1, 121));
        assertEquals(CraftingToolReturns.Result.RETURNED, returns.restore(fixture, 1));
        assertEquals(
            121,
            fixture.targets.get(0)
                .getStack()
                .getItemDamage());
        assertEquals(
            121,
            fixture.targets.get(1)
                .getStack()
                .getItemDamage());
        assertNull(
            fixture.sources.get(2)
                .getStack());
        assertNull(
            fixture.sources.get(3)
                .getStack());
    }

    public void overlappingToolWearRangesDoNotSwapOrigins() {
        Item tool = new ReturningTool();
        OverflowFixture fixture = new OverflowFixture();
        fixture.targets.get(0)
            .putStack(new ItemStack(tool, 1, 120));
        fixture.targets.get(1)
            .putStack(new ItemStack(tool, 1, 119));
        CraftingToolReturns returns = recordedTools(fixture, fixture.targets.get(0), fixture.targets.get(1));
        fixture.sources.get(2)
            .putStack(new ItemStack(tool, 1, 122));
        fixture.sources.get(3)
            .putStack(new ItemStack(tool, 1, 121));
        assertEquals(CraftingToolReturns.Result.RETURNED, returns.restore(fixture, 2));
        assertEquals(
            122,
            fixture.targets.get(0)
                .getStack()
                .getItemDamage());
        assertEquals(
            121,
            fixture.targets.get(1)
                .getStack()
                .getItemDamage());
        assertNull(
            fixture.sources.get(2)
                .getStack());
        assertNull(
            fixture.sources.get(3)
                .getStack());
    }

    public void playerToolReturnsToItsRecordedSlot() {
        Item tool = new ReturningTool();
        OverflowFixture fixture = new OverflowFixture();
        fixture.targets.get(0)
            .putStack(new ItemStack(tool, 1, 700));
        fixture.sources.get(1)
            .putStack(new ItemStack(tool, 1, 120));
        CraftingToolReturns returns = recordedTools(fixture, fixture.sources.get(1));
        fixture.sources.get(1)
            .putStack(null);
        fixture.sources.get(3)
            .putStack(new ItemStack(tool, 1, 121));
        assertEquals(CraftingToolReturns.Result.RETURNED, returns.restore(fixture, 1));
        assertEquals(
            121,
            fixture.sources.get(1)
                .getStack()
                .getItemDamage());
        assertEquals(
            700,
            fixture.targets.get(0)
                .getStack()
                .getItemDamage());
        assertNull(
            fixture.sources.get(3)
                .getStack());
    }

    public void rememberedToolsRemainSeparateWithoutWithdrawalEvidence() throws Exception {
        Item tool = new ReturningTool();
        registerFixtureItem(tool, "fixture:snapshot_tool");
        ItemStack worn = new ItemStack(tool);
        ItemStack savedCopy = new ItemStack(tool);
        ItemStack differentTool = new ItemStack(tool);
        differentTool.setTagCompound(new net.minecraft.nbt.NBTTagCompound());
        differentTool.getTagCompound()
            .setString("material", "different");
        InventorySnapshots storage = new InventorySnapshots();
        storage.capture(saved("chest", 1, savedCopy, differentTool), "tools");
        ItemStack[] physical = { worn };
        ItemStack[] mixed = storage.accounting("tools", physical, null, snapshot -> false);
        assertEquals(0, mixed[0].getItemDamage());
        assertTrue(ItemStack.areItemStacksEqual(savedCopy, mixed[1]));
        assertTrue(ItemStack.areItemStacksEqual(differentTool, mixed[2]));
        assertTrue(ItemStack.areItemStacksEqual(savedCopy, storage.selected("tools").contents[0]));
        storage.defaultLocation = "chest";
        ItemStack[] defaultStock = storage.accounting("other-group", physical, null, snapshot -> false);
        assertTrue(ItemStack.areItemStacksEqual(savedCopy, defaultStock[1]));
        ItemStack[] live = InventorySnapshots.combine(physical, new ItemStack[] { savedCopy });
        assertSame(live, storage.accounting("tools", physical, live, snapshot -> false));
    }

    public void oreToolPermutationsCanSupplyDifferentPhysicalTools() throws Exception {
        Item iron = new ReturningTool();
        Item steel = new ReturningTool();
        registerFixtureItem(iron, "fixture:iron_file");
        registerFixtureItem(steel, "fixture:steel_file");
        net.minecraftforge.oredict.OreDictionary.registerOre("craftingToolFixtureFile", new ItemStack(iron));
        net.minecraftforge.oredict.OreDictionary.registerOre("craftingToolFixtureFile", new ItemStack(steel));
        List<BookmarkItem> recipes = new ArrayList<>();
        RecipeId target = recipe(
            recipes,
            "ore-file",
            Items.diamond,
            1,
            4,
            new ItemStack(Items.iron_ingot),
            new ItemStack(iron));
        for (int i = 0; i < recipes.size(); i++) {
            BookmarkItem input = recipes.get(i);
            if (input.type != BookmarkItemType.INGREDIENT || input.itemStack.getItem() != iron) continue;
            MatchingBookmarkItem variants = new MatchingBookmarkItem(input);
            variants.permutations.put("steel", new ItemStack(steel));
            recipes.set(i, variants);
        }
        registerCrafting(recipes);
        WorklistPlan plan = new WorklistPlan(1, recipes);
        ItemStack[] inventory = stock(new ItemStack(Items.iron_ingot, 4), new ItemStack(steel, 1, 998));
        WorklistPlan.Step step = plan.calculate(inventory)
            .get(0);
        assertEquals(target, step.id);
        assertEquals(2, WorklistPlan.physicalReadiness(step, inventory));
        assertEquals(998, inventory[1].getItemDamage());
    }

    public void chainRebuildsBrokenToolFromItsBookmarkedRecipe() throws Exception {
        Item tool = new ReturningTool();
        registerFixtureItem(tool, "fixture:replaceable_tool");
        List<BookmarkItem> recipes = new ArrayList<>();
        RecipeId replacement = recipe(recipes, "replacement", tool, 1, 1, Items.gold_ingot, 2);
        RecipeId target = recipe(
            recipes,
            "uses-replacement",
            Items.diamond,
            1,
            4,
            new ItemStack(Items.iron_ingot),
            new ItemStack(tool));
        registerCrafting(recipes);
        ItemStack[] inventory = stock(
            new ItemStack(Items.iron_ingot, 4),
            new ItemStack(Items.gold_ingot, 2),
            new ItemStack(tool, 1, 999));
        WorklistPlan plan = new WorklistPlan(1, recipes);
        CraftingChain session = new CraftingChain(plan, inventory);
        session.reserveReplacements(inventory);
        CraftingChain.Selection initial = session.inspect(inventory, NeiChainIntegrationTest::fixtureAvailability);
        ItemStack[] afterBreak = stock(
            new ItemStack(Items.iron_ingot, 3),
            new ItemStack(Items.gold_ingot, 2),
            new ItemStack(Items.diamond));
        if (target.equals(initial.next.id)) {
            assertEquals(1, initial.batches);
            session.record(target, 1);
            CraftingChain.Selection next = session.inspect(afterBreak, NeiChainIntegrationTest::fixtureAvailability);
            assertNotNull(
                next.stoppedReason() + " Calculated recipes: "
                    + plan.calculate(afterBreak)
                        .stream()
                        .map(step -> step.outputs.get(0).itemStack.toString())
                        .collect(java.util.stream.Collectors.toList()),
                next.next);
            assertEquals(replacement, next.next.id);
        } else {
            assertEquals(replacement, initial.next.id);
        }
    }

    public void chainRebuildsToolsRepeatedlyIncludingTheirIngredients() throws Exception {
        Item tool = new ReturningTool().setMaxDamage(2);
        registerFixtureItem(tool, "fixture:short_lived_tool");
        List<BookmarkItem> recipes = new ArrayList<>();
        RecipeId material = recipe(recipes, "replacement-material", Items.gold_ingot, 2, 1, Items.gold_nugget, 1);
        RecipeId replacement = recipe(recipes, "replacement", tool, 1, 1, Items.gold_ingot, 2);
        RecipeId target = recipe(
            recipes,
            "uses-replacement",
            Items.diamond,
            1,
            6,
            new ItemStack(Items.iron_ingot),
            new ItemStack(tool));
        registerCrafting(recipes);
        for (boolean initiallyOwned : new boolean[] { false, true }) {
            ItemStack[] inventory = stock(
                new ItemStack(Items.iron_ingot, 6),
                new ItemStack(Items.gold_nugget, 6),
                initiallyOwned ? new ItemStack(tool) : null);
            WorklistPlan plan = new WorklistPlan(1, recipes);
            CraftingChain chain = new CraftingChain(plan, inventory);
            chain.reserveReplacements(inventory);
            int outputs = 0;
            for (int iteration = 0; iteration < 20 && outputs < 6; iteration++) {
                if (chain.needsReplacementBudget()) chain.reserveReplacements(inventory);
                CraftingChain.Selection next = chain.inspect(inventory, NeiChainIntegrationTest::fixtureAvailability);
                assertNotNull(
                    "iteration=" + iteration
                        + " outputs="
                        + outputs
                        + " owned="
                        + initiallyOwned
                        + " "
                        + next.stoppedReason(),
                    next.next);
                if (next.next.id.equals(material)) {
                    assertTrue(inventory[1].stackSize > 0);
                    inventory[1].stackSize--;
                    inventory[3] = new ItemStack(
                        Items.gold_ingot,
                        2 + (inventory[3] == null ? 0 : inventory[3].stackSize));
                } else if (next.next.id.equals(replacement)) {
                    assertNull(inventory[2]);
                    assertTrue(inventory[3].stackSize >= 2);
                    inventory[3].stackSize -= 2;
                    if (inventory[3].stackSize == 0) inventory[3] = null;
                    inventory[2] = new ItemStack(tool);
                } else {
                    assertEquals(target, next.next.id);
                    assertEquals(2, next.batches);
                    inventory[0].stackSize -= 2;
                    inventory[2] = null;
                    inventory[4] = new ItemStack(Items.diamond, outputs += 2);
                }
                chain.record(next.next.id, next.next.id.equals(target) ? 2 : 1);
            }
            assertEquals(6, outputs);
        }
    }

    public void consumedContainersDoNotBecomeReusableTools() throws Exception {
        Item ingredient = new Item().setMaxStackSize(1)
            .setContainerItem(Items.bucket);
        registerFixtureItem(ingredient, "fixture:filled_container");
        assertEquals(0, CraftingToolUses.available(new ItemStack(ingredient)));
        List<BookmarkItem> recipes = new ArrayList<>();
        recipe(
            recipes,
            "empty-container",
            Items.diamond,
            1,
            64,
            new ItemStack(Items.iron_ingot),
            new ItemStack(ingredient));
        registerCrafting(recipes);
        WorklistPlan plan = new WorklistPlan(1, recipes);
        WorklistPlan.Step step = plan.calculate(stock(new ItemStack(Items.iron_ingot, 64), new ItemStack(ingredient)))
            .get(0);
        assertEquals(1, step.readyRuns);
        assertTrue(step.reusableInputs.isEmpty());
    }

    public void reusableConfigurationMustMatchMetadataAndNbt() {
        List<BookmarkItem> chain = new ArrayList<>();
        ItemStack configured = new ItemStack(Items.dye, 0, 1);
        net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
        tag.setString("configuration", "required");
        configured.setTagCompound(tag);
        recipe(chain, "configured-machine", Items.diamond, 1, 5, new ItemStack(Items.iron_ingot, 1), configured);
        WorklistPlan plan = new WorklistPlan(1, chain);
        ItemStack[] stock = { new ItemStack(Items.iron_ingot, 5), new ItemStack(Items.dye, 1, 2) };
        assertEquals(
            1,
            plan.missingInputs(plan.remainingChain(stock), stock)
                .size());
        stock[1] = new ItemStack(Items.dye, 1, 1);
        assertEquals(
            1,
            plan.missingInputs(plan.remainingChain(stock), stock)
                .size());
        stock[1] = configured.copy();
        stock[1].stackSize = 1;
        stock[1].getTagCompound()
            .setString("configuration", "wrong");
        assertEquals(
            1,
            plan.missingInputs(plan.remainingChain(stock), stock)
                .size());
        stock[1] = configured.copy();
        stock[1].stackSize = 1;
        stock[1].getTagCompound()
            .setString("additionalInformation", "allowed");
        assertEquals(
            0,
            plan.missingInputs(plan.remainingChain(stock), stock)
                .size());
        assertEquals(
            "required",
            stock[1].getTagCompound()
                .getString("configuration"));
    }

    public void consumedConfigurationCannotBeReplacedByUntaggedStock() {
        List<BookmarkItem> chain = new ArrayList<>();
        ItemStack required = new ItemStack(Items.gold_ingot, 1);
        net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
        tag.setString("configuration", "required");
        required.setTagCompound(tag);
        recipe(chain, "configured-consumer", Items.diamond, 1, 5, required);
        WorklistPlan plan = new WorklistPlan(1, chain);
        ItemStack[] stock = { new ItemStack(Items.gold_ingot, 5) };
        List<BookmarkItem> missing = plan.missingInputs(plan.remainingChain(stock), stock);
        assertEquals(1, missing.size());
        assertEquals(5, missing.get(0).amount);
        stock[0] = required.copy();
        stock[0].stackSize = 5;
        assertEquals(
            0,
            plan.missingInputs(plan.remainingChain(stock), stock)
                .size());
    }

    public void manualCompletionCutsUpstreamWithoutDoubleCountingInventory() {
        List<BookmarkItem> chain = new ArrayList<>();
        RecipeId wire = recipe(chain, "wiremill", Items.gold_ingot, 2, 1, Items.iron_ingot, 1);
        RecipeId component = recipe(chain, "assembler", Items.redstone, 1, 1, Items.gold_ingot, 3);
        RecipeId target = recipe(chain, "target", Items.diamond, 1, 4, Items.redstone, 2);
        WorklistPlan plan = new WorklistPlan(1, chain);
        BookmarkItem output = plan.progressOutputs()
            .get(1);
        plan.setCompleted(output, 4);
        RecipeChainMath math = plan.remainingChain(new ItemStack[0]);
        assertEquals(4, runs(math, component));
        assertEquals(6, runs(math, wire));
        assertEquals(4, runs(math, target));
        ItemStack[] inventory = { new ItemStack(Items.redstone, 2), new ItemStack(Items.redstone, 2) };
        assertEquals(4, runs(plan.remainingChain(inventory), component));
        inventory[0].stackSize = 3;
        assertEquals(3, runs(plan.remainingChain(inventory), component));
        assertEquals(3, inventory[0].stackSize);
        plan.setCompleted(output, 0);
        assertEquals(8, runs(plan.remainingChain(new ItemStack[0]), component));
    }

    public void recipeCompletionCreditsInventoryAndResets() throws Exception {
        List<BookmarkItem> chain = new ArrayList<>();
        RecipeId target = recipe(chain, "target", Items.diamond, 3, 5, Items.gold_ingot, 2);
        cacheHandler(target, new MachineRecipeHandler(new ItemStack(Items.diamond)));
        WorklistPlan plan = new WorklistPlan(1, chain);
        ItemStack[] inventory = { new ItemStack(Items.diamond, 3) };
        WorklistPlan.Step step = plan.calculate(inventory)
            .get(0);
        plan.setRecipeCompleted(step, inventory, true);
        assertEquals(15, plan.completed(step.outputs.get(0)));
        assertEquals(0, runs(plan.remainingChain(inventory), target));
        plan.setRecipeCompleted(step, inventory, false);
        assertEquals(0, plan.completed(step.outputs.get(0)));
        assertEquals(4, runs(plan.remainingChain(inventory), target));
        assertEquals(3, inventory[0].stackSize);
    }

    public void manualHalfCompletionRoundsBatchesAndCanBeUndone() {
        List<BookmarkItem> chain = new ArrayList<>();
        RecipeId target = recipe(chain, "target", Items.diamond, 3, 5, Items.gold_ingot, 2);
        WorklistPlan plan = new WorklistPlan(1, chain);
        BookmarkItem output = plan.progressOutputs()
            .get(0);
        assertEquals(9, plan.completeHalf(output, new ItemStack[0]));
        assertEquals(2, runs(plan.remainingChain(new ItemStack[0]), target));
        plan.setCompleted(output, 4);
        assertEquals(4, runs(plan.remainingChain(new ItemStack[0]), target));
        plan.setCompleted(output, 15);
        assertEquals(0, runs(plan.remainingChain(new ItemStack[0]), target));
        assertEquals(
            1,
            plan.progressOutputs()
                .size());
        plan.setCompleted(output, 0);
        assertEquals(5, runs(plan.remainingChain(new ItemStack[0]), target));
        assertEquals(9, plan.completeHalf(output, new ItemStack[] { new ItemStack(Items.diamond, 3) }));
        assertEquals(2, runs(plan.remainingChain(new ItemStack[] { new ItemStack(Items.diamond, 3) }), target));
        try {
            plan.setCompleted(output, -1);
            org.junit.Assert.fail("Negative completion must be rejected");
        } catch (IllegalArgumentException expected) {
            assertEquals(9, plan.completed(output));
        }
    }

    public void manualFluidProgressUsesMillibuckets() {
        List<BookmarkItem> chain = new ArrayList<>();
        RecipeId producer = recipe(chain, "fluid-maker", Items.water_bucket, 1, 1, Items.iron_ingot, 1);
        recipe(chain, "fluid-consumer", Items.diamond, 1, 3, Items.water_bucket, 2);
        WorklistPlan plan = new WorklistPlan(1, chain);
        plan.setCompleted(
            plan.progressOutputs()
                .get(0),
            2500);
        assertEquals(4, runs(plan.remainingChain(new ItemStack[0]), producer));
        assertEquals(4, runs(plan.remainingChain(new ItemStack[] { new ItemStack(Items.water_bucket, 2) }), producer));
        assertEquals(3, runs(plan.remainingChain(new ItemStack[] { new ItemStack(Items.water_bucket, 3) }), producer));
    }

    public void manualStockIsSharedAcrossBranches() {
        List<BookmarkItem> chain = new ArrayList<>();
        RecipeId wire = recipe(chain, "wiremill", Items.gold_ingot, 2, 1, Items.iron_ingot, 1);
        recipe(chain, "left", Items.diamond, 1, 2, Items.gold_ingot, 2);
        recipe(chain, "right", Items.redstone, 1, 2, Items.gold_ingot, 3);
        WorklistPlan plan = new WorklistPlan(1, chain);
        plan.setCompleted(
            plan.progressOutputs()
                .get(0),
            4);
        assertEquals(3, runs(plan.remainingChain(new ItemStack[0]), wire));
        assertEquals(3, runs(plan.remainingChain(new ItemStack[] { new ItemStack(Items.gold_ingot, 4) }), wire));
    }

    public void manualProgressSurvivesReloadAndCanBeCleared() throws Exception {
        List<BookmarkItem> chain = new ArrayList<>();
        RecipeId target = recipe(chain, "target", Items.diamond, 1, 10, Items.gold_ingot, 2);
        java.nio.file.Path directory = java.nio.file.Files.createTempDirectory("worklist-progress-test");
        java.nio.file.Path file = directory.resolve("progress.properties");
        try {
            WorklistPlan plan = new WorklistPlan(1, chain);
            plan.loadProgress(file);
            plan.setCompleted(
                plan.progressOutputs()
                    .get(0),
                7);
            WorklistPlan reopened = new WorklistPlan(1, chain);
            reopened.loadProgress(file);
            assertEquals(3, runs(reopened.remainingChain(new ItemStack[0]), target));
            reopened.setCompleted(
                reopened.progressOutputs()
                    .get(0),
                0);
            plan.loadProgress(file);
            assertEquals(10, runs(plan.remainingChain(new ItemStack[0]), target));
        } finally {
            java.nio.file.Files.deleteIfExists(file);
            java.nio.file.Files.deleteIfExists(directory);
        }
    }

    public void chainCraftsThreeStagesAndStopsAtExactTarget() throws Exception {
        List<BookmarkItem> recipes = new ArrayList<>();
        recipe(recipes, "planks", Items.gold_ingot, 2, 1, Items.iron_ingot, 1);
        recipe(recipes, "sticks", Items.redstone, 1, 1, Items.gold_ingot, 3);
        recipe(recipes, "target", Items.diamond, 1, 4, Items.redstone, 2);
        registerCrafting(recipes);
        ItemStack[] inventory = stock(new ItemStack(Items.iron_ingot, 12));
        CraftingChain chain = new CraftingChain(new WorklistPlan(1, recipes), inventory);
        assertEquals(0, drain(chain, inventory).remainingRecipes);
        assertEquals(4, count(inventory, Items.diamond));
        assertEquals(0, count(inventory, Items.iron_ingot));
        assertEquals(0, count(inventory, Items.gold_ingot));
        assertEquals(0, count(inventory, Items.redstone));
        assertEquals(24, chain.completed);
        assertEquals(3, chain.craftedRecipes());
    }

    public void chainBatchesRodsBeforeConsumingPartialSupply() throws Exception {
        List<BookmarkItem> recipes = new ArrayList<>();
        RecipeId rods = recipe(recipes, "iron rods", Items.gold_ingot, 1, 1, Items.iron_ingot, 1);
        RecipeId longs = recipe(recipes, "long iron rods", Items.diamond, 1, 64, Items.gold_ingot, 2);
        registerCrafting(recipes);
        ItemStack[] inventory = stock(
            new ItemStack(Items.iron_ingot, 64),
            new ItemStack(Items.iron_ingot, 62),
            new ItemStack(Items.gold_ingot, 2));
        CraftingChain chain = new CraftingChain(new WorklistPlan(1, recipes), inventory);
        RecipeId[] expected = { rods, rods, longs };
        int[] batches = { 64, 62, 64 };
        for (int i = 0; i < expected.length; i++) {
            CraftingChain.Selection next = chain.inspect(inventory, NeiChainIntegrationTest::bulkFixtureAvailability);
            assertEquals(expected[i], next.next.id);
            assertEquals(batches[i], next.batches);
            transfer(chain, next, inventory);
        }
        assertEquals(64, count(inventory, Items.diamond));
        assertEquals(0, count(inventory, Items.gold_ingot));
        assertEquals(0, chain.inspect(inventory, NeiChainIntegrationTest::bulkFixtureAvailability).remainingRecipes);
    }

    public void chainPreviewCanReuseInitialStepsButRechecksPhysicalStock() throws Exception {
        List<BookmarkItem> recipes = new ArrayList<>();
        RecipeId target = recipe(recipes, "preview", Items.gold_ingot, 1, 4, Items.iron_ingot, 1);
        registerCrafting(recipes);
        WorklistPlan plan = new WorklistPlan(1, recipes);
        ItemStack[] inventory = stock(new ItemStack(Items.iron_ingot, 4));
        List<WorklistPlan.Step> preview = plan.calculate(inventory);
        CraftingChain chain = new CraftingChain(plan.chainRequest(null, inventory), preview);
        assertEquals(target, chain.inspect(preview, NeiChainIntegrationTest::bulkFixtureAvailability).next.id);
        assertNull(chain.inspect(stock(), NeiChainIntegrationTest::bulkFixtureAvailability).next);
        assertEquals(4, chain.inspect(inventory, NeiChainIntegrationTest::bulkFixtureAvailability).batches);
    }

    public void predictedChainDoesNotSpendConfirmedBudget() throws Exception {
        List<BookmarkItem> recipes = new ArrayList<>();
        RecipeId target = recipe(recipes, "prediction", Items.gold_ingot, 1, 4, Items.iron_ingot, 1);
        registerCrafting(recipes);
        ItemStack[] inventory = stock(new ItemStack(Items.iron_ingot, 4));
        CraftingChain confirmed = new CraftingChain(new WorklistPlan(1, recipes), inventory);
        CraftingChain prediction = new CraftingChain(confirmed);
        prediction.record(target, 2);
        assertEquals(2, prediction.inspect(inventory, NeiChainIntegrationTest::bulkFixtureAvailability).batches);
        assertEquals(4, confirmed.inspect(inventory, NeiChainIntegrationTest::bulkFixtureAvailability).batches);
        assertEquals(0, confirmed.completed);
        assertEquals(0, confirmed.craftedRecipes());
    }

    public void predictedWindowMustMatchExactSlots() {
        net.minecraft.inventory.InventoryBasic contents = new net.minecraft.inventory.InventoryBasic("test", true, 2);
        net.minecraft.inventory.Container container = new net.minecraft.inventory.Container() {

            {
                addSlotToContainer(new net.minecraft.inventory.Slot(contents, 0, 0, 0));
                addSlotToContainer(new net.minecraft.inventory.Slot(contents, 1, 0, 0));
            }

            @Override
            public boolean canInteractWith(net.minecraft.entity.player.EntityPlayer player) {
                return true;
            }
        };
        ItemStack expected = new ItemStack(Items.iron_ingot, 4);
        contents.setInventorySlotContents(0, expected.copy());
        assertTrue(CraftingSession.matchesWindow(container, new ItemStack[] { expected, null }));
        contents.setInventorySlotContents(0, null);
        contents.setInventorySlotContents(1, expected.copy());
        assertFalse(CraftingSession.matchesWindow(container, new ItemStack[] { expected, null }));
        assertFalse(CraftingSession.matchesWindow(container, new ItemStack[] { expected }));
    }

    public void chainUsesRecipeYieldForTwoStacksOfIntermediates() throws Exception {
        List<BookmarkItem> recipes = new ArrayList<>();
        RecipeId rods = recipe(recipes, "two rods", Items.gold_ingot, 2, 1, Items.iron_ingot, 1);
        RecipeId longs = recipe(recipes, "long rods", Items.diamond, 1, 64, Items.gold_ingot, 2);
        registerCrafting(recipes);
        ItemStack[] inventory = stock(new ItemStack(Items.iron_ingot, 64));
        CraftingChain chain = new CraftingChain(new WorklistPlan(1, recipes), inventory);
        CraftingChain.Selection next = chain.inspect(inventory, NeiChainIntegrationTest::bulkFixtureAvailability);
        assertEquals(rods, next.next.id);
        assertEquals(64, next.batches);
        transfer(chain, next, inventory);
        assertEquals(128, count(inventory, Items.gold_ingot));
        next = chain.inspect(inventory, NeiChainIntegrationTest::bulkFixtureAvailability);
        assertEquals(longs, next.next.id);
        assertEquals(64, next.batches);
        transfer(chain, next, inventory);
        assertEquals(64, count(inventory, Items.diamond));
        assertEquals(0, chain.inspect(inventory, NeiChainIntegrationTest::bulkFixtureAvailability).remainingRecipes);
    }

    public void chainConsumesIntermediatesWhenProducerSpaceIsBlocked() throws Exception {
        List<BookmarkItem> recipes = new ArrayList<>();
        RecipeId rods = recipe(recipes, "rods", Items.gold_ingot, 1, 1, Items.iron_ingot, 1);
        RecipeId longs = recipe(recipes, "long rods", Items.diamond, 1, 64, Items.gold_ingot, 2);
        registerCrafting(recipes);
        ItemStack[] inventory = stock(new ItemStack(Items.iron_ingot, 64), new ItemStack(Items.iron_ingot, 64));
        CraftingChain chain = new CraftingChain(new WorklistPlan(1, recipes), inventory);
        java.util.function.Function<WorklistPlan.Step, CraftingAvailability> availability = step -> {
            CraftingAvailability result = bulkFixtureAvailability(step);
            // Model only one stack of usable intermediate space. Downstream crafting frees it.
            if (step.id.equals(rods))
                result.batches = Math.min(result.batches, 64 - count(inventory, Items.gold_ingot));
            return result;
        };
        RecipeId[] expected = { rods, longs, rods, longs };
        int[] batches = { 64, 32, 64, 32 };
        for (int i = 0; i < expected.length; i++) {
            CraftingChain.Selection next = chain.inspect(inventory, availability);
            assertEquals(expected[i], next.next.id);
            assertEquals(batches[i], next.batches);
            transfer(chain, next, inventory);
        }
        assertEquals(64, count(inventory, Items.diamond));
        assertEquals(0, chain.inspect(inventory, availability).remainingRecipes);
    }

    private static CraftingAvailability bulkFixtureAvailability(WorklistPlan.Step step) {
        CraftingAvailability result = fixtureAvailability(step);
        result.batches = Math.min(CraftingBurst.MAX_BATCHES, result.batches);
        return result;
    }

    public void chainSharesIngredientsAndBatchSurplus() throws Exception {
        List<BookmarkItem> recipes = new ArrayList<>();
        recipe(recipes, "shared", Items.gold_ingot, 2, 1, Items.iron_ingot, 1);
        recipe(recipes, "left", Items.diamond, 1, 1, Items.gold_ingot, 2);
        recipe(recipes, "right", Items.redstone, 1, 1, Items.gold_ingot, 3);
        recipe(
            recipes,
            "target",
            Items.emerald,
            1,
            1,
            new ItemStack(Items.diamond, 2),
            new ItemStack(Items.redstone, 2));
        registerCrafting(recipes);
        ItemStack[] inventory = stock(new ItemStack(Items.iron_ingot, 4), new ItemStack(Items.gold_ingot, 3));
        CraftingChain chain = new CraftingChain(new WorklistPlan(1, recipes), inventory);
        assertEquals(0, drain(chain, inventory).remainingRecipes);
        assertEquals(1, count(inventory, Items.emerald));
        assertEquals(1, count(inventory, Items.gold_ingot));
        assertEquals(0, count(inventory, Items.iron_ingot));
        assertEquals(9, chain.completed);
    }

    public void selectedChainExcludesOtherTargets() throws Exception {
        List<BookmarkItem> recipes = new ArrayList<>();
        recipe(recipes, "shared", Items.gold_ingot, 2, 1, Items.iron_ingot, 1);
        RecipeId left = recipe(recipes, "left", Items.diamond, 1, 2, Items.gold_ingot, 3);
        RecipeId right = recipe(recipes, "right", Items.redstone, 1, 20, Items.gold_ingot, 4);
        registerCrafting(recipes);
        ItemStack[] inventory = stock(new ItemStack(Items.iron_ingot, 10), new ItemStack(Items.gold_ingot, 2));
        WorklistPlan original = new WorklistPlan(1, recipes);
        WorklistPlan request = original.chainRequest(left, inventory);
        assertEquals(0, runs(request.remainingChain(inventory), right));
        CraftingChain chain = new CraftingChain(request, inventory);
        assertEquals(0, drain(chain, inventory).remainingRecipes);
        assertEquals(2, count(inventory, Items.diamond));
        assertEquals(0, count(inventory, Items.redstone));
        assertEquals(8, count(inventory, Items.iron_ingot));
        assertEquals(20, runs(original.remainingChain(inventory), right));
    }

    public void selectedChainPreservesOwnedPartialBatches() throws Exception {
        List<BookmarkItem> recipes = new ArrayList<>();
        recipe(recipes, "shared", Items.gold_ingot, 2, 1, Items.iron_ingot, 1);
        RecipeId target = recipe(recipes, "target", Items.diamond, 4, 3, Items.gold_ingot, 3);
        registerCrafting(recipes);
        ItemStack[] inventory = stock(new ItemStack(Items.iron_ingot, 10), new ItemStack(Items.diamond, 5));
        WorklistPlan plan = new WorklistPlan(1, recipes);
        WorklistPlan request = plan.chainRequest(target, inventory);
        assertEquals(runs(plan.remainingChain(inventory), target), runs(request.remainingChain(inventory), target));
        CraftingChain chain = new CraftingChain(request, inventory);
        assertEquals(0, drain(chain, inventory).remainingRecipes);
        assertEquals(13, count(inventory, Items.diamond));
        assertEquals(7, count(inventory, Items.iron_ingot));
        assertEquals(5, chain.completed);
    }

    public void selectedIntermediateUsesCurrentDownstreamDemand() throws Exception {
        List<BookmarkItem> recipes = new ArrayList<>();
        RecipeId intermediate = recipe(recipes, "intermediate", Items.gold_ingot, 1, 1, Items.iron_ingot, 1);
        recipe(recipes, "target", Items.diamond, 1, 10, Items.gold_ingot, 2);
        registerCrafting(recipes);
        ItemStack[] inventory = stock(
            new ItemStack(Items.iron_ingot, 10),
            new ItemStack(Items.diamond, 8),
            new ItemStack(Items.gold_ingot, 1));
        WorklistPlan request = new WorklistPlan(1, recipes).chainRequest(intermediate, inventory);
        CraftingChain chain = new CraftingChain(request, inventory);
        assertEquals(0, drain(chain, inventory).remainingRecipes);
        assertEquals(4, count(inventory, Items.gold_ingot));
        assertEquals(8, count(inventory, Items.diamond));
        assertEquals(7, count(inventory, Items.iron_ingot));
        assertEquals(3, chain.completed);
    }

    public void chainManualStockDoesNotInventPhysicalIngredients() throws Exception {
        List<BookmarkItem> recipes = new ArrayList<>();
        recipe(recipes, "intermediate", Items.redstone, 1, 1, Items.iron_ingot, 1);
        RecipeId target = recipe(recipes, "target", Items.diamond, 1, 2, Items.redstone, 1);
        registerCrafting(recipes);
        ItemStack[] inventory = stock(new ItemStack(Items.iron_ingot, 10));
        WorklistPlan plan = new WorklistPlan(1, recipes);
        plan.setCompleted(
            plan.progressOutputs()
                .get(0),
            2);
        CraftingChain chain = new CraftingChain(plan.chainRequest(target, inventory), inventory);
        org.junit.Assert.assertTrue(drain(chain, inventory).remainingRecipes > 0);
        assertEquals(0, chain.completed);
        assertEquals(10, count(inventory, Items.iron_ingot));
        assertEquals(0, count(inventory, Items.diamond));
    }

    public void chainPreservesExternalTargetStockWhileCrafting() throws Exception {
        List<BookmarkItem> recipes = new ArrayList<>();
        recipe(recipes, "target", Items.diamond, 1, 12, Items.iron_ingot, 1);
        registerCrafting(recipes);
        WorklistPlan plan = new WorklistPlan(1, recipes);
        BookmarkItem output = plan.progressOutputs()
            .get(0);
        plan.setCompleted(output, 10); // Eight held, two recorded elsewhere.
        ItemStack[] inventory = stock(new ItemStack(Items.diamond, 8), new ItemStack(Items.iron_ingot, 4));
        CraftingChain chain = new CraftingChain(plan.chainRequest(null, inventory), inventory);
        assertEquals(0, drain(chain, inventory).remainingRecipes);
        assertEquals(2, chain.completed);
        assertEquals(10, count(inventory, Items.diamond));
        assertEquals(2, count(inventory, Items.iron_ingot));
        assertEquals(12, chain.plan.completed(output));
    }

    public void verifiedCraftingUpdatesConsumedAndProducedStockWithoutInventingRecords() {
        List<BookmarkItem> recipes = new ArrayList<>();
        recipe(recipes, "intermediate", Items.redstone, 1, 1, Items.iron_ingot, 1);
        recipe(recipes, "target", Items.diamond, 1, 12, Items.redstone, 1);
        WorklistPlan plan = new WorklistPlan(1, recipes);
        BookmarkItem intermediate = plan.progressOutputs()
            .get(0),
            target = plan.progressOutputs()
                .get(1);
        plan.setCompleted(intermediate, 10);
        plan.setCompleted(target, 5);
        ItemStack[] before = stock(
            new ItemStack(Items.redstone, 4),
            new ItemStack(Items.diamond, 2),
            new ItemStack(Items.iron_ingot, 64));
        ItemStack[] after = stock(
            new ItemStack(Items.redstone, 2),
            new ItemStack(Items.diamond, 4),
            new ItemStack(Items.iron_ingot, 62));
        plan.recordCraftedInventory(before, after);
        assertEquals(8, plan.completed(intermediate));
        assertEquals(7, plan.completed(target));
        assertEquals(2, plan.completed.size());
        assertEquals(4, count(before, Items.redstone));
        assertEquals(2, count(after, Items.redstone));
        plan.setCompleted(intermediate, 1); // Visible stock already exceeds this older record.
        plan.recordCraftedInventory(before, after);
        assertEquals(2, plan.completed(intermediate));
    }

    public void verifiedCraftingStockPersistsAndRollsBackOnSaveFailure() throws Exception {
        List<BookmarkItem> recipes = new ArrayList<>();
        recipe(recipes, "target", Items.diamond, 1, 12, Items.iron_ingot, 1);
        WorklistPlan plan = new WorklistPlan(1, recipes);
        BookmarkItem output = plan.progressOutputs()
            .get(0);
        java.nio.file.Path directory = java.nio.file.Files.createTempDirectory("worklist-stock-test-");
        java.nio.file.Path file = directory.resolve("progress.properties");
        try {
            plan.loadProgress(file);
            plan.setCompleted(output, 10);
            plan.recordCraftedInventory(
                stock(new ItemStack(Items.diamond, 8)),
                stock(new ItemStack(Items.diamond, 10)));
            plan.loadProgress(file);
            assertEquals(12, plan.completed(output));
            java.nio.file.Files.delete(file);
            java.nio.file.Files.createDirectory(file);
            java.nio.file.Files.write(file.resolve("occupied"), new byte[] { 1 });
            try {
                plan.recordCraftedInventory(
                    stock(new ItemStack(Items.diamond, 10)),
                    stock(new ItemStack(Items.diamond, 11)));
                org.junit.Assert.fail("A failed save must not silently change credited stock");
            } catch (IllegalStateException expected) {
                assertEquals(12, plan.completed(output));
            }
            java.nio.file.Files.delete(file.resolve("occupied"));
        } finally {
            java.nio.file.Files.deleteIfExists(file);
            java.nio.file.Files.delete(directory);
        }
    }

    public void chainPausesAtMachinesAndResumesWithTheirOutputs() throws Exception {
        List<BookmarkItem> recipes = new ArrayList<>();
        recipe(recipes, "before", Items.gold_ingot, 1, 1, Items.iron_ingot, 1);
        RecipeId machine = recipe(recipes, "machine", Items.redstone, 1, 1, Items.gold_ingot, 1);
        recipe(recipes, "after", Items.diamond, 1, 3, Items.redstone, 1);
        registerCrafting(recipes);
        cacheHandler(machine, new MachineRecipeHandler(new ItemStack(Items.redstone)));
        ItemStack[] inventory = stock(new ItemStack(Items.iron_ingot, 3));
        WorklistPlan plan = new WorklistPlan(1, recipes);
        CraftingChain chain = new CraftingChain(plan, inventory);
        org.junit.Assert.assertTrue(
            drain(chain, inventory).stoppedReason()
                .contains("Manual operation"));
        assertEquals(3, count(inventory, Items.gold_ingot));
        assertEquals(0, count(inventory, Items.diamond));
        // The player supplies the machine's real outputs, consuming its inputs outside the worklist.
        inventory = stock(new ItemStack(Items.redstone, 3));
        chain = new CraftingChain(plan.chainRequest(null, inventory), inventory);
        assertEquals(0, drain(chain, inventory).remainingRecipes);
        assertEquals(3, count(inventory, Items.diamond));
        assertEquals(3, chain.completed);
    }

    public void vanadiumSteelElectricScrewdriverNeedsLongRod() throws Exception {
        // GTNH 2.8.4's LV recipe consumes a long rod even with its battery and other parts on hand.
        ItemStack longRod = new ItemStack(Items.dye, 1, 1);
        ItemStack shortRod = new ItemStack(Items.dye, 1, 2);
        assertElectricToolNeedsMachine(
            "vanadium-steel-electric-screwdriver",
            longRod,
            shortRod,
            "fluid-solidifier",
            new ItemStack[] { new ItemStack(Items.gold_ingot) },
            new ItemStack(Items.redstone));
    }

    public void vanadiumSteelElectricWrenchNeedsSmallLithiumBattery() throws Exception {
        // The empty hull shares the battery's GT item registry entry but cannot fill its slot.
        ItemStack battery = new ItemStack(Items.dye, 1, 3);
        ItemStack hull = new ItemStack(Items.dye, 1, 4);
        assertElectricToolNeedsMachine(
            "vanadium-steel-electric-wrench",
            battery,
            hull,
            "canner",
            new ItemStack[] { hull, new ItemStack(Items.redstone, 2) },
            new ItemStack(Items.gold_ingot));
    }

    private static void assertElectricToolNeedsMachine(String tool, ItemStack component, ItemStack lookalike,
        String machine, ItemStack[] machineInputs, ItemStack otherComponent) throws Exception {
        // The headless fixtures use vanilla items for the metadata-based GT parts and explicit NEI slot choices.
        List<BookmarkItem> recipes = new ArrayList<>();
        ItemStack toolChoice = new ItemStack(Items.iron_pickaxe);
        ItemStack alternateTool = new ItemStack(Items.diamond_pickaxe);
        RecipeId target = recipe(
            recipes,
            tool,
            Items.diamond,
            1,
            1,
            new ItemStack(Items.iron_ingot, 2),
            otherComponent,
            component,
            toolChoice);
        BookmarkItem toolSlot = recipes.get(recipes.size() - 1);
        toolSlot.permutations = new java.util.LinkedHashMap<>(toolSlot.permutations);
        toolSlot.permutations.put("alternate tool", alternateTool);
        registerCrafting(recipes);
        List<ItemStack> supplies = new ArrayList<>(
            Arrays.asList(new ItemStack(Items.iron_ingot, 2), otherComponent, alternateTool, lookalike));
        supplies.addAll(Arrays.asList(machineInputs));
        ItemStack[] stock = supplies.toArray(new ItemStack[0]);
        WorklistPlan unresolved = new WorklistPlan(1, recipes);
        List<WorklistPlan.Step> pending = unresolved.calculate(stock);
        assertEquals(1, pending.size());
        WorklistPlan.Step blocked = pending.get(0);
        assertEquals(target, blocked.id);
        assertEquals(0, blocked.readyRuns);
        assertEquals(0, WorklistPlan.physicalReadiness(blocked, stock));
        assertEquals(1, blocked.unresolvedInputs.size());
        assertTrue(component.isItemEqual(blocked.unresolvedInputs.get(0).itemStack));
        assertEquals(1, blocked.unresolvedInputs.get(0).amount);
        assertEquals(1, unresolved.missingMaterials.size());

        RecipeId producer = RecipeId.of(component, machine, Arrays.asList(machineInputs));
        recipes.add(BookmarkItem.of(1, component, 1, producer, BookmarkItemType.RESULT));
        for (ItemStack input : machineInputs) recipes.add(
            BookmarkItem.of(
                1,
                input,
                input.stackSize,
                producer,
                BookmarkItemType.INGREDIENT,
                BookmarkItem.generatePermutations(input, (codechicken.nei.recipe.Recipe) null)));
        cacheHandler(producer, new MachineRecipeHandler(component));
        WorklistPlan linked = new WorklistPlan(1, recipes);
        pending = linked.calculate(stock);
        assertEquals(2, pending.size());
        WorklistPlan.Step machineStep = pending.get(0);
        assertEquals(producer, machineStep.id);
        assertFalse(machineStep.crafting);
        assertEquals(1, machineStep.readyRuns);
        blocked = pending.get(1);
        assertEquals(target, blocked.id);
        assertEquals(0, blocked.readyRuns);
        assertEquals(Collections.singletonList(producer), blocked.dependencies);
        assertTrue(blocked.unresolvedInputs.isEmpty());
        assertTrue(linked.missingMaterials.isEmpty());

        WorklistPlan request = linked.chainRequest(target, stock);
        CraftingChain chain = new CraftingChain(request, pending);
        CraftingChain.Selection selection = chain.inspect(pending, NeiChainIntegrationTest::fixtureAvailability);
        assertEquals(2, selection.remainingRecipes);
        assertNull(selection.next);
        assertTrue(
            selection.stoppedReason()
                .contains("Manual operation remains"));

        supplies.add(component);
        ItemStack[] supplied = supplies.toArray(new ItemStack[0]);
        assertEquals(target, chain.inspect(supplied, NeiChainIntegrationTest::fixtureAvailability).next.id);
        pending = linked.calculate(supplied);
        assertEquals(1, pending.size());
        assertEquals(1, pending.get(0).readyRuns);
        assertTrue(pending.get(0).dependencies.isEmpty());
    }

    public void chainSkipsBlockedBranchAndRechecksAfterProgress() throws Exception {
        List<BookmarkItem> recipes = new ArrayList<>();
        RecipeId left = recipe(recipes, "left", Items.diamond, 1, 2, Items.iron_ingot, 1);
        recipe(recipes, "right", Items.redstone, 1, 2, Items.gold_ingot, 1);
        registerCrafting(recipes);
        ItemStack[] inventory = stock(new ItemStack(Items.iron_ingot, 2), new ItemStack(Items.gold_ingot, 2));
        CraftingChain chain = new CraftingChain(new WorklistPlan(1, recipes), inventory);
        CraftingChain.Selection selection = chain.inspect(inventory, step -> {
            CraftingAvailability result = fixtureAvailability(step);
            if (step.id.equals(left)) {
                result.batches = 0;
                result.reasons.add("Grid does not fit");
            }
            return result;
        });
        assertEquals(Items.redstone, selection.next.outputs.get(0).itemStack.getItem());
        transfer(chain, selection, inventory);
        assertEquals(2, count(inventory, Items.redstone));
        assertEquals(0, drain(chain, inventory).remainingRecipes);
        assertEquals(2, count(inventory, Items.diamond));
        assertEquals(4, chain.completed);
    }

    public void chainCannotReplenishConsumedOutputsWithoutANewRequest() throws Exception {
        List<BookmarkItem> recipes = new ArrayList<>();
        recipe(recipes, "target", Items.gold_ingot, 1, 1, Items.iron_ingot, 1);
        registerCrafting(recipes);
        ItemStack[] inventory = stock(new ItemStack(Items.iron_ingot, 10));
        CraftingChain chain = new CraftingChain(new WorklistPlan(1, recipes), inventory);
        transfer(chain, chain.inspect(inventory, NeiChainIntegrationTest::fixtureAvailability), inventory);
        // Simulate the completed output being consumed outside the request before the next tick.
        inventory = stock(new ItemStack(Items.iron_ingot, 9));
        CraftingChain.Selection stopped = chain.inspect(inventory, NeiChainIntegrationTest::fixtureAvailability);
        assertEquals(null, stopped.next);
        org.junit.Assert.assertTrue(
            stopped.stoppedReason()
                .contains("execution limit"));
        assertEquals(1, chain.completed);
    }

    private static ItemStack[] stock(ItemStack... contents) {
        return Arrays.copyOf(contents, 36);
    }

    private static long count(ItemStack[] inventory, Item item) {
        long count = 0;
        for (ItemStack stack : inventory) if (stack != null && stack.getItem() == item) count += stack.stackSize;
        return count;
    }

    private static CraftingAvailability fixtureAvailability(WorklistPlan.Step step) {
        CraftingAvailability result = new CraftingAvailability();
        result.batches = step.readyRuns;
        if (result.batches == 0) result.reasons.add("Missing physical ingredients");
        return result;
    }

    private static CraftingChain.Selection drain(CraftingChain chain, ItemStack[] inventory) {
        for (int i = 0; i < 100; i++) {
            CraftingChain.Selection selection = chain.inspect(inventory, NeiChainIntegrationTest::fixtureAvailability);
            if (selection.next == null) return selection;
            transfer(chain, selection, inventory);
        }
        throw new AssertionError("Chain failed to terminate");
    }

    private static void transfer(CraftingChain chain, CraftingChain.Selection selection, ItemStack[] inventory) {
        ItemStack[] before = new ItemStack[inventory.length];
        for (int i = 0; i < inventory.length; i++) before[i] = inventory[i] == null ? null : inventory[i].copy();
        int batches = (int) Math.min(64, selection.batches);
        WorklistPlan.Step step = selection.next;
        for (BookmarkItem input : step.inputs) {
            if (input.factor == 0) continue;
            long needed = input.factor * batches;
            for (int i = 0; i < inventory.length; i++)
                if (inventory[i] != null && WorklistPlan.matchesInput(input, BookmarkItem.of(0, inventory[i]))) {
                    int amount = (int) Math.min(needed, inventory[i].stackSize);
                    needed -= amount;
                    inventory[i].stackSize -= amount;
                    if (inventory[i].stackSize == 0) inventory[i] = null;
                }
            assertEquals("A shared input was overspent", 0, needed);
        }
        for (BookmarkItem output : step.outputs) {
            long produced = output.factor * batches;
            for (int i = 0; i < inventory.length && produced > 0; i++) {
                if (inventory[i] == null) {
                    inventory[i] = output.itemStack.copy();
                    inventory[i].stackSize = 0;
                }
                if (!inventory[i].isItemEqual(output.itemStack)) continue;
                int amount = (int) Math.min(produced, 64 - inventory[i].stackSize);
                inventory[i].stackSize += amount;
                produced -= amount;
            }
            assertEquals("Fixture output space exhausted", 0, produced);
        }
        chain.record(step.id, batches);
        chain.plan.recordCraftedInventory(before, inventory);
    }

    private static void registerCrafting(List<BookmarkItem> recipes) throws Exception {
        for (BookmarkItem item : recipes) if (item.type == BookmarkItemType.RESULT)
            cacheHandler(item.recipeId, new ShapedRecipeHandler(item.itemStack));
    }

    @SuppressWarnings("unchecked")
    private static void cacheHandler(RecipeId recipe, ShapedRecipeHandler handler) throws Exception {
        java.lang.reflect.Field field = codechicken.nei.recipe.RecipeHandlerRef.class
            .getDeclaredField("recipeRefCache");
        field.setAccessible(true);
        ((java.util.Map<RecipeId, codechicken.nei.recipe.RecipeHandlerRef>) field.get(null))
            .put(recipe, codechicken.nei.recipe.RecipeHandlerRef.of(handler, 0));
    }

    /** Handler metadata without NEI's renderer initialization; chain math remains the real NEI engine. */
    public static class ShapedRecipeHandler implements codechicken.nei.recipe.IRecipeHandler {

        private final ItemStack output;

        ShapedRecipeHandler(ItemStack output) {
            this.output = output;
        }

        @Override
        public codechicken.nei.PositionedStack getResultStack(int recipe) {
            return new codechicken.nei.PositionedStack(output, 0, 0);
        }

        @Override
        public List<codechicken.nei.PositionedStack> getOtherStacks(int recipe) {
            return Collections.emptyList();
        }

        @Override
        public String getRecipeName() {
            return "Fixture crafting";
        }

        @Override
        public int numRecipes() {
            return 1;
        }

        @Override
        public void drawBackground(int recipe) {}

        @Override
        public void drawForeground(int recipe) {}

        @Override
        public void onUpdate() {}

        @Override
        public List<codechicken.nei.PositionedStack> getIngredientStacks(int recipe) {
            return Collections.emptyList();
        }

        @Override
        public boolean hasOverlay(net.minecraft.client.gui.inventory.GuiContainer gui,
            net.minecraft.inventory.Container container, int recipe) {
            return false;
        }

        @Override
        public codechicken.nei.api.IRecipeOverlayRenderer getOverlayRenderer(
            net.minecraft.client.gui.inventory.GuiContainer gui, int recipe) {
            return null;
        }

        @Override
        public codechicken.nei.api.IOverlayHandler getOverlayHandler(
            net.minecraft.client.gui.inventory.GuiContainer gui, int recipe) {
            return null;
        }

        @Override
        public List<String> handleTooltip(codechicken.nei.recipe.GuiRecipe<?> gui, List<String> tooltip, int recipe) {
            return tooltip;
        }

        @Override
        public List<String> handleItemTooltip(codechicken.nei.recipe.GuiRecipe<?> gui, ItemStack stack,
            List<String> tooltip, int recipe) {
            return tooltip;
        }

        @Override
        public boolean keyTyped(codechicken.nei.recipe.GuiRecipe<?> gui, char character, int key, int recipe) {
            return false;
        }

        @Override
        public boolean mouseClicked(codechicken.nei.recipe.GuiRecipe<?> gui, int button, int recipe) {
            return false;
        }
    }

    public static class MachineRecipeHandler extends ShapedRecipeHandler {

        MachineRecipeHandler(ItemStack output) {
            super(output);
        }

        @Override
        public String getRecipeName() {
            return "Fixture machine";
        }
    }

    public void inactiveBookmarkEditorLeavesKeysToNei() {
        BookmarkQuantityEditor editor = new BookmarkQuantityEditor();
        assertFalse(editor.handleKeyPress(org.lwjgl.input.Keyboard.KEY_7, '7'));
        assertFalse(editor.handleKeyPress(org.lwjgl.input.Keyboard.KEY_RETURN, '\r'));
        assertFalse(editor.handleKeyPress(org.lwjgl.input.Keyboard.KEY_ESCAPE, '\u001b'));
    }

    public void typedBookmarkCraftsScaleOnlyTheSelectedRecipe() {
        BookmarkGrid grid = new BookmarkGrid();
        assertEquals(1, grid.addGroup(new BookmarkGroup(BookmarkViewMode.TODO_LIST, true)));
        List<BookmarkItem> recipeItems = new ArrayList<>();
        RecipeId selected = recipe(
            recipeItems,
            "Fixture planks",
            Item.getItemFromBlock(net.minecraft.init.Blocks.planks),
            4,
            2,
            Item.getItemFromBlock(net.minecraft.init.Blocks.log),
            1);
        recipeItems.get(1).amount = 2;
        recipeItems.add(
            BookmarkItem
                .of(1, new ItemStack(Items.stick, 2), 1, selected, BookmarkItemType.RESULT, Collections.emptyMap()));
        recipeItems.add(
            BookmarkItem
                .of(1, new ItemStack(Items.shears), 0, selected, BookmarkItemType.INGREDIENT, Collections.emptyMap()));
        BookmarkItem otherGroup = BookmarkItem.of(
            0,
            recipeItems.get(0)
                .getItemStack(),
            4,
            selected,
            BookmarkItemType.RESULT,
            Collections.emptyMap());
        recipeItems.forEach(item -> grid.addItem(item, false));
        grid.addItem(otherGroup, false);

        assertFalse(BookmarkQuantityEditor.setCrafts(grid, 1, selected, BookmarkQuantityEditor.parseCrafts("-3")));
        assertFalse(BookmarkQuantityEditor.setCrafts(grid, 1, selected, 1_000_001));
        assertEquals(8, recipeItems.get(0).amount);
        assertTrue(BookmarkQuantityEditor.setCrafts(grid, 1, selected, BookmarkQuantityEditor.parseCrafts("137")));
        assertEquals(548, recipeItems.get(0).amount);
        assertEquals(137, recipeItems.get(1).amount);
        assertEquals(137, recipeItems.get(2).amount);
        assertEquals(1, recipeItems.get(3).amount);
        assertEquals(8, otherGroup.amount);
        assertTrue(BookmarkQuantityEditor.setCrafts(grid, 1, selected, 3));
        assertEquals(12, recipeItems.get(0).amount);
        assertEquals(3, recipeItems.get(1).amount);
    }

    private static RecipeId recipe(List<BookmarkItem> chain, String name, Item output, int yield, int runs, Item input,
        int count) {
        return recipe(chain, name, output, yield, runs, new ItemStack(input, count));
    }

    private static RecipeId recipe(List<BookmarkItem> chain, String name, Item output, int yield, int runs,
        ItemStack... inputs) {
        ItemStack out = new ItemStack(output, yield);
        RecipeId id = RecipeId.of(out, name, Arrays.asList(inputs));
        chain.add(
            BookmarkItem.of(
                1,
                new ItemStack(output, yield * runs),
                yield,
                id,
                BookmarkItemType.RESULT,
                BookmarkItem.generatePermutations(out, (codechicken.nei.recipe.Recipe) null)));
        for (ItemStack in : inputs) chain.add(
            BookmarkItem.of(
                1,
                in,
                in.stackSize,
                id,
                BookmarkItemType.INGREDIENT,
                BookmarkItem.generatePermutations(in, (codechicken.nei.recipe.Recipe) null)));
        return id;
    }

    private static long runs(RecipeChainMath math, RecipeId id) {
        return math.recipeResults.stream()
            .filter(item -> item.recipeId.equals(id))
            .mapToLong(item -> item.amount / item.factor)
            .max()
            .orElse(0);
    }
}
