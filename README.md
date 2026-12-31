# GTNH Machine Worklist

[Download and usage guide](https://gtnh-mod.crabanddog.com/) · [First-run walkthrough](docs/quick-start.md) · [Changelog](CHANGELOG.md) · [Releases](https://github.com/benbernard/gtnh-machine-worklist/releases)

Client-side machine work lists from an existing NEI autocrafting group, targeting GTNH 2.8.4 and NEI 2.8.44-GTNH.

The optional **Sync discoveries when joining and leaving worlds** setting works
with the Minecraft Sync helper and GTNH 2.8.4. It defaults to off and takes effect
on the next Prism launch. It covers VisualProspecting ores and underground fluids.
The helper still syncs maps, waypoints and other profile data when the game closes.

## Second display

**Sidecar** is the companion display in [Minecraft Sync](https://app.crabanddog.com/#desktop). Use it with a Corsair Xeneon Edge as an extended display. Nothing is needed on the server.

1. **Windows** — Choose **Extend** with Win+P. In **iCUE → XENEON EDGE → Screen Setup**, switch **iCUE Widgets** to **Desktop** (or turn off **Show iCUE Widgets**). iCUE can stay open. **Ctrl+Shift+D** is the default mode switch while it runs. If widgets take over again at sign-in, press **Ctrl+Shift+Esc → Startup apps → Corsair iCUE5 Software → Disable**, then quit iCUE from the tray for this session. [Corsair mode guide](https://www.corsair.com/us/en/explorer/diy-builder/accessories/how-to-switch-between-widgets-and-monitor-on-xeneon-edge/) · [Manual](https://www.corsair.com/ca/en/explorer/gamer/monitors/corsair-xeneon-edge/). Connect USB for touch when using HDMI. In Tablet PC Settings, use Setup to associate touch with the Edge before playing.
2. **Mac** — In System Settings → Displays, extend the desktop. Choose landscape or portrait. Use the menu bar and keyboard even if the touch controller is unavailable or maps to the wrong screen. A driver that moves the primary pointer can disturb a grabbed mouse.
3. Open **Minecraft Sync → Sidecar**. Automatic looks for the display name, then 2560×720 or 720×2560. You can select a monitor by hand or choose **Show in a window**. It remembers your choice. A missing display stays hidden until it returns. Choose login or the configured Prism launch hook for startup.

**Pages** — Swipe across Sidecar’s top bar or tap a page button to switch pages. Tap **Calculator** to open or close it over the current page. In game hold **Left Alt** (left Option on Mac) with **Page Down** or **Page Up**. Sync remembers the page. Horizontal swipes inside Recipes browse local history. Flick a list, a long tooltip or the tape to coast. Touch it to stop. Use the mouse wheel or trackpad to scroll.

**Calculator** — Use the keypad or hold Left Alt in game with digits, decimal point, +, −, ×, ÷, parentheses, Backspace, Delete (clear), and = or Enter. In the world use the number pad, including its divide key. The main slash key opens chat and the number row changes your hotbar. To use the main keys, type inside F10 (US layout for shifted symbols). Choose 64-item stacks, whole runs for a target and guaranteed output per run, or liquid volume in litres. Tap a tape result to reuse it. Switching pages preserves the calculation.

**Missing** stays beside the Worklist. It scrolls independently and switches from the selected recipe to overall shortages in List. One GT litre equals one Forge mB. From 32,000 L up the display shows whole Large Aluminium Fluid Cells and the exact remainder alongside the total.

**Fluid cells** — With beta.32 and matching Sync, every fluid amount is counted in the cell you carry. A total under one cell shows its litres and then its share, such as **2,304 L · 7.2% of 32 kL**. One run's amount in Recipes or a pinned NEI page shows how many runs a cell feeds, such as **36 L · 888 runs per 32 kL**. One cell or more reads **2 × 32 kL + 12,000 L (76,000 L)**. The in-game Worklist writes the same with the fluid's name after it, and **2,304 L Water (7.2% of 32 kL)** under one cell, because the game's font has no clean dot. Choose another cell under Mods → GTNH Machine Worklist → Config → **Fluid cell size**: 8000, 32000, 64000, 128000, 512000, 2048000, 8192000, 32768000 or 131072000 litres, GregTech's large Steel, Aluminium, Stainless Steel, Titanium, Tungstensteel, Chrome, Iridium, Osmium and Neutronium cells. The display, the calculator's Fluids mode and the cell icon follow it. One size applies to every fluid.

**Group list** — With beta.32 and matching Sync, choosing a recipe from the group list in the game opens that recipe on the display. **Back to queue** or Esc in the game returns the display to the list, and so does **List** on the display. You can also tap an entry in the display's group list to open its recipe there, in the machine or text view, without changing what the game shows. The heading reads **OPENED HERE** for a recipe chosen on the display.

**Machine view** — With beta.30 and matching Sync, a recipe appears as the machine interface NEI draws for it, with real slots, icons and per-run counts. The quantities sit beside it on the wide Edge and under it in portrait: the remaining runs, every input needed for them and every output expected, with "about" for chance outputs. By-products the group never bookmarked are listed too. The newest page in Recipes shows the same totals while it is the recipe open in the Worklist, and one run's amounts otherwise. Tap a slot for that item or fluid. Two dots at the top right of a recipe mark the second view. Tap them, swipe sideways on the Worklist recipe or the pin, or press **Insert** in Minecraft to switch to the text rows and back. In Recipes a sideways swipe still moves through history. Sync remembers the view. Recipes saved before beta.30, or ones NEI cannot draw, stay as text. Rebind **Flip display between machine picture and text** under Controls → GTNH Machine Worklist.

With beta.28 and matching Sync, quantities use each item’s in-game stack limit. For example, 150 flint reads **2 × 64 + 22 (150)**. Smaller quantities and unstackable items show just the count. This applies after combining repeated ingredients, including in history, Missing, pins and the group list.

**Recipe history** keeps the last 32 recipes on this computer across restarts. Open a Worklist detail or view an NEI crafting or usage page, including a recipe pop-up over a bookmark. Pause for 0.3 seconds on an NEI recipe or pin it with End. The first visible recipe is the default on a new page. Point at another to select it. Moving through a gap leaves history alone. Consecutive repeats take one spot. Plain item hovers and WAILA stay available through End.

Swipe left for older recipes, right for newer ones. Drag vertically to scroll. Click the arrows or **Newest** with a mouse. In Minecraft use **Left Alt+Right**, **Left Alt+Left** and **Left Alt+Home** respectively (left Option on Mac). While at the newest recipe you follow new views. While browsing, the same entry stays selected until you return to the newest or it falls out of the 32. The history shows **one run**.

**Worklist** shows the group's remaining operations and overall shortages as soon as you open the group. Clicking a row or pressing Enter updates history and the last recipe without moving the list. Tap **Recipe** to inspect that item and **List** to return. Opening another group switches the display to its list, even when Minecraft restores a recipe.

Read the Worklist quantities as totals for the remaining runs. The gauge shows how many have inputs ready in the plan. Reopen the detail to refresh it after working elsewhere. Power and duration are recipe values where known. A storage location identifies stock. The mod cannot locate a built machine or measure its operating progress remotely. Aim at the machine to see its actual WAILA status.

Starting with beta.29, a broken item name or tooltip no longer prevents joining while facing an upper Thaumic Bases slab. The display keeps readable WAILA rows and falls back to the unlocalized name, registry name and damage, or `?`.

**End** pins the current Worklist view, otherwise the NEI recipe under the pointer (or the first visible one), otherwise the current or last GUI tooltip. In the world it pins WAILA. Press again to replace. **Shift+End** or **Clear** removes the pin. On the separate missing-inputs page End freezes the list, so use Page Down for navigation. Help and plain text pages keep End for scrolling. The picker has no recipe to pin. Close other Worklist dialogs to choose a specific underlying view. Rebind **Freeze on display** under Controls → GTNH Machine Worklist. Tap an item to inspect its tooltip, tap again or elsewhere to dismiss, and drag long panels to scroll. Mouse clicks work in the preview.

**Armor** — With beta.31 and matching Sync, the top bar shows the helmet, chestplate, leggings and boots you are wearing, each as its icon with a percentage. Electric armor shows its EU charge: nano and quantum suits, batpacks and lappacks, electric jetpacks, GraviSuite, Advanced Solar helmets and Electro-Magic Tools. Draconic Evolution armor and empowered Ender IO dark steel show their RF charge. An IndustrialCraft jetpack shows its fuel. Other armor shows the durability left. An unbreakable piece is its icon alone, and an empty slot is a dim outline. The number turns amber at 25% and red at 10%. Baubles and Adventure Backpack wearables are not armor slots and are not shown. The bar no longer shows coordinates.

With a compatible Minecraft Sync release, open a Thaumcraft research table with a note to show **Arcane Almanac** on Sidecar. The game sends a read-only snapshot over the local display link. For suggestions, Sidecar sends the grid, aspect combinations and available point counts to the signed-in Minecraft Sync service. You place the aspects yourself. Remove the note or close the screen to clear it.

Light samples match Forge F3 at eye height. Watch **Block** for spawn lighting. **Sky** and **Combined** include daylight and use F3's zero sky subtraction. Set `B:displayLink=false` in `config/machineworklist.cfg` to disable the local link. [Protocol and design](docs/display-link.md) · [Screenshots and test limits](docs/validation.md#second-display)

## Development status

Beta for GTNH 2.8.4. CI runs the automated suite and builds the mod for Windows, Linux, and macOS. Beta.10 prefers bulk intermediates before downstream recipes. Beta.9 adds ingredients and output overflow from open backpack/station storage while preserving bulk transfers. Beta.8 restores bulk readiness for returning crafting tools and removes blanket quiet waits when the grid/cursor is clear. Beta.7 treats reusable programmed circuits as virtual settings and sorts ready machine operations first, largest remaining run count first within ready/waiting groups. Beta.6 adds bounded returned-tool cleanup and waits for inventory to settle before advancing a chain. Beta.5 added remembered navigation, direct Close controls and Tinkers' crafting-station slot handling. Live testing of these new paths is deferred at the user's request. Earlier beta.4 gameplay tests covered multi-stage chains in player, table and backpack grids. See the [returned-tool batching fix](docs/returned-tool-batching.md), [virtual circuit and ordering plan](docs/virtual-circuits-and-machine-order.md), [returned-tool plan](docs/returned-tools-plan.md), [navigation and container plan](docs/remember-position-plan.md), [earlier gameplay audit](docs/final-gameplay-audit.md) and [validation record](docs/validation.md) for exact coverage.

## Use

On Mac and Windows, Minecraft Sync manages Worklist for compatible GTNH
instances when **Manage Worklist mod** is enabled in its tray or menu bar.
For a manual installation, follow the steps below.

Install the release JAR in a separate GTNH 2.8.4 instance's `mods` directory. Do not install the `-dev` or `-sources` JAR.

To set an exact quantity, hover a recipe output in NEI bookmarks and press **F12**. Type the number of crafts, then press **Enter** to apply or **Esc** to cancel. This is the same multiplier the NEI wheel shortcut adjusts. For example, 37 crafts of a recipe that makes four planks sets the bookmark to 148 planks and scales its ingredients. Expand a collapsed group first. To rebind F12, find **Edit hovered NEI bookmark craft count** in Controls.

Hover an NEI crafting group and press **F10** to open it. Otherwise, press **F10** to resume the last unchanged crafting group on the current NEI page, with its recipe detail, tab, ready filter and scroll position. **F10 or Close** exits the whole worklist from any of its screens; **Escape or Back** goes back one level. **Shift+F10** opens the group picker. Positions save per world/server and survive restarts. A changed or missing group opens the picker; a completed recipe returns to its queue. From the world, F10 uses a fresh player inventory; open a real crafting table/backpack first to use its grid and storage. The key can be rebound in Controls.

In an open container, F10 prioritizes the hovered NEI autocrafting group. Without a hovered group it resumes the remembered chain, opens the sole group if nothing is remembered, or offers the named picker. After NEI initializes, `/machineworklist` opens the picker and `/machineworklist 16` opens that group directly. The picker includes help and an eight-table example without changing bookmarks. Reopening recalculates inventory and never resumes an old crafting request. Save quantity edits with Enter before closing the stock editor.

**H / Help** in the picker, queue or recipe details opens six in-game topics: getting started, reading the queue, crafting a chain, available stock, blockers and controls. Choose a topic with its button or number key. Text pages show the visible line range and support wheel/arrows, Page Up/Down and Home/End. In the stock editor, **H** keeps its Add half remaining action and **?** opens stock help.

Empty the crafting grid and cursor before opening the worklist; blocked entry explains the requirement over the original container so its items stay in place. Pages with multiple groups offer keyboard selection instead of requiring hover.

The queue header names the active grid. A **Tinkers' Crafting Station** uses its own 3Ãƒâ€”3 grid even if a closed backpack contains crafting ingredients. Attached chest storage can remain occupied; only the station's grid/result and the held cursor block entry. Worklist crafting uses player inventory/hotbar and the attached storage slots exposed by that open station, respecting their extraction permissions.

**Machines** lists machine operations still needed after accounting for visible inventory. **Crafting** lists crafting-grid recipes; **All** combines them. Crafting-only groups open on Crafting, and tabs show counts. Open a row to inspect inputs, outputs, readable upstream recipes and active blockers. **NEI recipe** shows tier and settings. Escape returns. **Overall missing inputs** covers the whole group; smaller windows use a separate view.

Ready counts are evaluated separately for each operation; two ready operations may compete for the same stock. The remaining chain itself allocates inventory globally. Planning counts the open supported storage, or its remembered contents when applicable. Plans capture the selected bookmark recipes when opened; reopen after changing the NEI group.

Open a **Diamond Compartment**, another Binnie compartment, a vanilla or Iron Chests chest, a placed Adventure Backpack, or a Crafting Station with attached storage before pressing **F10**. **Snapshot** saves the attached storage for this worklist and refreshes automatically when that container opens again. Away from storage, the worklist combines your current inventory with the last contents it saw and shows the container's coordinates and snapshot age. In **Snapshots**, use **Set default** to use that container in every worklist away from live storage, **Unset default** to return to each worklist's own snapshot, or **Clear snapshot** to forget a container.

Take items out after the last refresh and the plan may count those items both in your inventory and in the remembered storage. Reopen the container to refresh. Crafting transfers still need ingredients in the player inventory or supported storage currently open. A moved container needs a new snapshot at its new position. Held and worn Adventure Backpacks still contribute while open. See the [snapshot guide and live verification](docs/inventory-snapshots.md).

A recipe detail opens as the machine picture NEI shows for it, with totals for the remaining runs: inputs needed and outputs expected, with "about" for chance outputs. The outputs include the recipe's by-products even when the group only bookmarked its main product. Point at a slot for its tooltip. Click it for that item's recipes. **V** or **Text view** switches to the rows of outputs, inputs, tools and upstream recipes, and back. The choice is saved as `machineView` in `config/machineworklist.cfg`. A recipe NEI cannot draw opens as rows.

Keyboard navigation: **Tab / Shift+Tab** focuses buttons; **Enter** activates. **1/2/3** selects tabs; **Up/Down** selects rows; Enter opens recipes or upstream dependencies. **F** crafts one batch of the selected recipe. **G** crafts its selected upstream chain from a recipe detail, or advances the whole group's crafting recipes from the queue. **B** explains recipe status, **I** opens full item information, **N** opens NEI, **R** toggles ready-only, **M** shows missing inputs, **C** opens available stock and **Escape** returns. Holding a crafting key does not repeat its request.

**Available stock** (or **C** while viewing the worklist) lets you enter an exact completed output total or complete half the remaining output, rounded up to whole recipe batches. Counts are items, or litres (L) for fluids. For example, recording 50 completed plates against a 100-plate requirement leaves 50 to make and reduces the upstream chain. Use Previous/Next (or Page Up/Page Down) to select an output, enter a count and press Enter to save, or clear an entry to undo it. Outputs remain editable even when no work remains.

Manual totals mean completed outputs **still available for this chain**, including copies in your inventory; the larger of manual stock and matching visible inventory is used, so picking up recorded items does not count them twice. Verified worklist crafting updates existing records for consumed inputs and produced outputs. Update records yourself after producing or consuming items elsewhere. These are not lifetime production counters. Record coproducts separately, especially chance outputs. Readiness still requires real inventory. Progress is saved locally per world/server and group snapshot; changing the group's recipe choices or quantities starts a fresh record.

Recipe notes flag GregTech chance outputs and matching recipes that NEI leaves unlinked. Chance-output quantities assume success and may need repeated batches. Cycles use NEI's external-input boundary and require starting material; the worklist does not optimize a recycling loop.

See [validation notes](docs/validation.md) for tested cases and outstanding checks.

## Requirements and acceptance plan

- Import the selected NEI autocrafting group, retaining its recipe choices and target quantities. Collapsing a UI section must not hide work.
- Account for player inventory/hotbar once across the entire chain, including existing intermediates and finished outputs.
- Display remaining machine operations, batch counts, inputs, outputs, readiness, and dependencies. Keep crafting-table operations in dependency calculations.
- Handle shared ingredients, batch surplus, multiple outputs, fluids, reusable ingredients, alternative ingredients, and cycles explicitly.
- Provide an understandable scrollable display and recipe navigation; refresh when inventory changes.
- Work on multiplayer clients without requiring a server installation.
- Produce the same portable mod JAR on Windows, Linux, and macOS, using the checked-in Gradle wrappers and pinned build dependencies.
- Verify complex chains with automated tests and the separate GTNH test instance; record evidence and remaining gaps rather than treating a successful compilation as gameplay verification.

## macOS mouse wheel fix

Machine Worklist includes a client-only backport of [lwjgl3ify's discrete scrolling fix](https://github.com/GTNewHorizons/lwjgl3ify/pull/251) for the lwjgl3ify 2.1.16 shipped with GTNH 2.8.4. It is enabled by default on macOS. Each nonzero wheel event becomes one scroll step after direction inversion and sensitivity scaling. This prevents small wheel events from being discarded while selecting hotbar slots or scrolling menus. It does not change camera movement.

Install this combined JAR in place of the previous Machine Worklist JAR, then restart Minecraft. Keep only one Machine Worklist JAR in the instance. No server mod or lwjgl3ify update is required. The startup log prints `Enabled discrete wheel scrolling` when the patch applies.

To disable it, add `-Dmachineworklist.discreteScrolling=false` to the instance's Java arguments and restart. This can be useful for trackpad scrolling. Set the same property to `true` to opt in on another operating system. A newer lwjgl3ify with its own discrete scrolling implementation is left to its own configuration.

Automated tests execute the wheel method from lwjgl3ify 2.1.16 with its event queue, covering small deltas, direction changes, inversion, sensitivity and zero input. Native window initialization is excluded from this test. Physical mouse testing in Minecraft is still pending.

## Thaumcraft research table sparkles

Machine Worklist hides the animated stars on both research table palettes by default. In game, press **Esc → Mod Options**, search for **GTNH Machine Worklist**, select it and click **Config**. Set **Show bonus aspect sparkle** to **true** and click **Done** to show the stars without restarting.

To change the file directly, close Minecraft and open `config/machineworklist.cfg` in the GTNH instance folder. Under `general`, change `B:showBonusAspectSparkle=false` to `B:showBonusAspectSparkle=true`, then relaunch. Forge creates the file on first launch.

The setting is local to each instance. The old Java argument has been removed. You can delete it from your launcher settings.

Hiding a star leaves the bonus point usable and the displayed aspect count unchanged. The option only applies to the Thaumcraft Research Tweaks 1.3.0 jar shipped with GTNH 2.8.4. Other builds and installations without Research Tweaks are left alone.

## Crafting station down arrow

The Crafting Tweaks down arrow on a Tinkers' Crafting Station clears its grid into attached storage first. It fills matching stacks before empty slots, including slots below the visible rows in a Diamond Compartment. Items that do not fit go to the player's inventory. If both inventories are full, any remaining items stay in the grid.

Without attached storage, the arrow works as usual. Shift-click retains Crafting Tweaks' force-clear action. To turn off attached storage for the down arrow, add `-Dmachineworklist.stationDumpToStorage=false` to the instance's Java arguments and restart.

## Build

Install a JDK 25 and set JAVA_HOME to it. The GTNH build tools provision compilation toolchains as needed. The mod will target Java 8 bytecode for use with the pack's Java 8 and modern-Java distributions.

Windows: `gradlew.bat build`

Linux/macOS: `./gradlew build`

Do not commit Minecraft files, account data, worlds, or launcher configuration. Test using a separate GTNH 2.8.4 instance.

## Worklist UI and crafting

The current source adds separate Machines, Crafting, and All tabs. Machine rows show ready operations before waiting ones, with largest remaining run counts first within each group. Partially ready operations count as ready; ordering uses total remaining runs, not only the runs currently ready. This also orders machine rows in All and refreshes after inventory or recorded-stock changes. At wide GUI sizes an independently scrollable Overall missing inputs pane stays visible across tabs and recipe details; smaller windows use a Missing inputs view. The pane always covers the complete group, regardless of tab or readiness filter.

Reusable Programmed / Programmable Circuits are virtual machine settings: they never block readiness or appear as missing. Details show their configuration number and explain setting the machine's ghost circuit slot. Real reusable tools/molds and consumed circuit ingredients still require physical items.

Recipe details have **Craft chain (G)**, and crafting recipes also have **Craft 1 batch (F)**. The queue has **Craft group (G)**. A chain request makes the selected upstream ingredients and then continues toward the remaining target; a group request advances all saved crafting recipes, regardless of the visible tab or filter. It uses only the group's chosen NEI recipes. Machines remain manual, although the worklist can craft their prerequisites.

Open the worklist with F10 from the real crafting-table GUI for 3x3 recipes (the inventory grid only supports recipes that fit). NEI autocrafting must be enabled. The current container must still be open, with an empty grid, empty cursor, usable transfer/output space, and matching inputs for the next recipe. Each transfer submits up to 64 batches, then recalculates the chain from inventory, checks prerequisites and verifies output. Short bursts allow Escape to stop further transfers. The chat result reports completed batches across recipes and whether the chain completed or paused. A chain may make partial progress before it needs machine outputs, more ingredients, a different grid or additional space; fix the reported blocker and start a new request. Recorded stock elsewhere does not act as physical crafting supply.

### Adventure's Backpack crafting

Crafting uses NEI's own transfer and cleanup code, with up to 64 recipe runs per transfer. Before starting, and after each transfer, the worklist waits for the server's full inventory refresh. It counts output only after the client has applied that refresh. Crafting leaves the real container open and reports the result in chat. Press F10 to return to the worklist. If a tool remains on the cursor or grid after refresh, crafting stops so you can move it manually. Reopen the container if an item appears stuck. See the [multiplayer synchronization audit](docs/multiplayer-crafting-sync.md) for the NEI comparison and validation limits.

The backpack can remain active underneath the worklist. Crafting checks that it is still the exact active container, then displays its real GUI before transferring items. F10 from the world and the command use a fresh player 2x2 inventory. Open the backpack first to use its 3x3 grid and storage. Opening an NEI recipe from the worklist returns to the real container when you exit NEI. Press F10 to reopen your worklist.

The current source supports Adventure Backpack 1.3.13-GTNH through a dedicated NEI overlay that limits grid cleanup to its nine crafting slots. Open the backpack GUI and press F10 to resume your chain, or Shift+F10 to pick another group. Select Crafting and open a recipe. Both crafting actions use the backpack's 3x3 crafting area. Leave its bottom-right nine storage slots empty before starting, keep the cursor empty, and leave usable player or ordinary storage space. Other backpack storage may remain occupied. Opening from the command instead uses the player inventory grid.

Open backpack storage and Tinkers' attached storage provide **both ingredients and output overflow**. When player space is insufficient, starting F/G moves whole player stacks into that open storage to make room for NEI transfers, outputs and returned tools. Existing crafted outputs move first when possible; the held hotbar item stays put. Preview does not move anything. Slot restrictions, stack limits and NBT are respected; backpack grid/mirror/utility slots are never overflow destinations. If both inventories are full or storage refuses the items, crafting pauses with a space/transfer explanation. Transfers remain bulk NEI calls of up to 64 batches. See the [implementation and validation record](docs/open-container-storage.md).

While opened from that backpack, remaining quantities, readiness, missing inputs, and manual completion account for player inventory plus its 48 storage slots. Hidden crafting mirror slots and result/tool/fluid slots are excluded. This does not scan closed backpacks or tank fluids. The compatibility targets the layout shipped in GTNH 2.8.4 and has passed a live handheld-backpack transfer, including storage-only ingredients and preservation of unrelated stored items.

Chain crafting prefers bulk intermediate production before switching downstream: for example, make two stacks of rods, then combine one stack of long rods. Each NEI call still handles at most 64 recipe runs; recipe yield can produce more than 64 items. It makes only the remaining requested quantity. Materials, tool durability and available space can shorten a batch; blocked producers allow ready consumers or independent branches to run.


### Publishing a release for Minecraft Sync

Build and test the release tag on every platform in the build matrix. Compare
the normal release JARs from the three runs and confirm they match. Publish the
matching JAR and its `SHA256SUMS.txt` entry in the GitHub release.

Publish those same files through the GTNH Machine Worklist site release
workflow. The JAR must be available without signing in at
`https://gtnh-mod.crabanddog.com/downloads/machineworklist-<version>.jar`.
Download it from that address and verify its checksum before releasing a
Minecraft Sync build that pins it. The helper pins the version and SHA-256
together. Keep older versioned downloads available for older helpers.

Check the new helper and mod together in a disposable GTNH instance. Verify
first install, staging during play, replacement after exit and the retained
previous JAR. Test the supported Mac and Windows builds.
