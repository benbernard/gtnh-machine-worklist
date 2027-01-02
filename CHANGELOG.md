# Changelog

## 0.1.0-beta.41

Sidecar can now show current health, maximum health including equipment bonuses, and absorption alongside equipped items.

## 0.1.0-beta.40

Sidecar shows the six primal charges and capacity of the wand, staff or sceptre in hand. Tap the bars to see amounts and materials.

## 0.1.0-beta.39

- Send the open Thaumcraft research table note to Sidecar, including its active cells, placed aspects, installed combinations and available points. Closing the table or removing the note clears it.

## Minecraft Sync companion

- The companion display is now called Sidecar. Find it under Minecraft Sync → Sidecar. Worklist remains the recipe and planning page. No mod update is needed for the name change.

## 0.1.0-beta.38

- Show projectile counts for carried vanilla arrows and report Tinkers’ ammunition capacity. Worn Tinkers’ ammunition no longer falls back to a durability percentage.

## 0.1.0-beta.37

- A companion display button captures Minecraft’s game view, saves it in the normal screenshots folder, and lets Minecraft Sync put the image on the clipboard.
- Preserve the display link’s original heartbeat cadence. The beta.36 candidate was withdrawn after a tagged check caught a heartbeat arriving ahead of a Worklist update.

## 0.1.0-beta.35

- The companion display's top bar shows worn equipment levels and Tinkers' ammunition counts beside armor. The separate Baubles row is gone. Light shows the combined reading. Requires the matching Minecraft Sync update.

## 0.1.0-beta.34

Eight ideas from the beta.33 review, chosen by the player. The Edge parts need the matching Minecraft Sync update.

- Write every fluid in litres with separators in the game, in the Edge's wording: **4 × 32 kL + 16,000 L (144,000 L) Oxygen**, **28,800 L Ethanol (90% of 32 kL)**, **short 112,000 L**. The Worklist no longer says mB. The game's font draws the middle dot as a dash, so the game uses brackets where the Edge has a dot.
- Show what a GregTech recipe asks for, such as **Heat Capacity: 1,200 K (Cupronickel)** or **Needs Cleanroom**, in the text view in the game and on the Edge, under the machine line.
- List by-products and the machine's tier, power and time in the game's text view (**V**).
- Give each fluid one icon on the Edge, without a number in it. The amount is in the row. A group with six oxygen amounts sends one oxygen icon, not six.
- Show worn baubles on the Edge, in a row under the top bar: an icon for each, and a percentage for one with a charge, mana or durability. Tap one for its name and slot.
- Say how old a bauble's level is. The server tells the game a bauble's charge only at login, when the slot changes and while the Baubles inventory is open, so a NanoBooster can read **87% · 12 min ago**. Open the Baubles inventory to bring it up to date. Botania's mana items stay current on their own. A client-only mod cannot ask the server for more.
- Keep the game smooth while a large group is on the Edge and stock changes. A group of 64 recipes cost the display link about 17 ms on every recalculation in the test client; it now costs about 2 ms, and a change that alters nothing on the page sends nothing.
- Open a large group without one long tick. The page for the Edge is put together over several ticks and appears when it is whole, a fraction of a second later.
- Send a large group's icons faster than ten a second, within about a millisecond of each frame, and send the icons of the group on show first.
- Leave a longer pause after a recipe picture that took long to draw, so two slow pictures no longer land two ticks apart.

With the matching Minecraft Sync:

- The Edge returns to the recipe chosen in the game after Minecraft Sync restarts or the link reconnects. It used to show the group list.
- Going back to the group list on the Edge returns to the entry that was opened, also when stock changed meanwhile.
- The Edge's calculator writes an exact number of stacks as **2 × 64**, without **+ 0**.
- A long name is drawn smaller in a narrow pane of the Edge before a word is broken.

## 0.1.0-beta.33

Fixes from a review of the display link and of fourteen recipes compared with GregTech's own definitions. Nothing new to learn or set.

- Count a crafting tool once in a Worklist total. Seven runs with a hammer read **7 · Not consumed** on the Edge; they now read **Not consumed**, as in the game. The recipe's history page marks the tool as well.
- Say what one run gives for an item that fills several output slots. A Sifter's Flint read **about 27 · 64.66% per run**, the mean of six slots, though a run gives 3.88. It now reads **about 27 · 3.88 per run** in the game and on the Edge.
- Show a chanced product in the display's group list as on its own page, **about 22 · 45% per run**, not as the full count.
- Give a missing fluid, a by-product fluid and one run of a recipe without a handler an icon that holds the amount on its row. The icon carried the whole need or a single run beside another number.
- Send a translucent fluid's icon in its true colour. Oxygen and similar fluids were nearly invisible on the Edge.
- Round an expected count the same way in the game and on the Edge. Fifteen runs at 3% read 0.4 in one and 0.5 in the other.
- Leave the power out for a machine that uses none. The Bricked Blast Furnace read **ULV · 0 EU/t · 1 A**.
- Title a recipe's history page by the product it was planned for, not by the handler's first output slot.
- Name the unit of a fluid in the group picker, in **short** amounts and in the text view's **Need … more** line.
- Send icons and pictures again when Minecraft Sync restarts while the game is stalled. The display could stay without icons until the world was left.
- Keep the display link alive after an out-of-memory or stack error in one page. It stays away for 30 seconds, and longer each time the error returns, so a page that cannot be sent does not cost the game again and again.
- Never send a page longer than Sync accepts. Such a page made the link reconnect twice a second.
- Show a chanced product's expected count in a group list pinned with End, as in the followed list.

## 0.1.0-beta.32

- Count every fluid amount in the fluid cell you carry, wherever it is shown. On the Edge a total under one cell reads its litres and then its share of a cell, such as **2,304 L · 7.2% of 32 kL**. One run's amount says how many runs a cell feeds, such as **36 L · 888 runs per 32 kL**. A total of one cell or more keeps **2 × 32 kL + 12,000 L (76,000 L)**, and the narrow Missing column no longer breaks that total across lines. The in-game Worklist adds the same breakdown beside every mB amount: the queue, a recipe's totals, its rows and the missing lists. A fluid output that only sometimes appears is counted by the amount to expect over the remaining runs. One run's amount of such an output keeps its litres and chance alone.
- Add **Fluid cell size** to the configuration screen: one of GregTech's nine large cells, 8,000 L to 131,072,000 L. The default is 32,000 L, the Large Aluminium Fluid Cell. The display, its calculator and its cell icon follow the choice at once.
- Open a recipe on the Edge when you choose it from the group list in the game, by click, Enter or an upstream row. The display used to stay on the list. **Back to queue** or Esc returns it to the list.
- Describe every recipe of the group to Minecraft Sync, with its totals, shortages, notes and machine picture, so a tap on a list entry on the Edge opens that recipe there in either view. The pictures of the other recipes are drawn one at a time after the page is sent, and their item icons after those of the page you are looking at.
- Keep the machine picture of a recipe reopened after many others. The game used to count on pictures the display had already dropped, and such a recipe arrived as text rows.

## 0.1.0-beta.31

- Send the armor you are wearing to Minecraft Sync for the Edge's top bar: helmet, chestplate, leggings and boots, each as its item icon with a percentage. An electric piece shows its EU charge, including IndustrialCraft, GregTech and GraviSuite items. An RF piece shows its charge, an IndustrialCraft jetpack its fuel, and other armor the durability left. An unbreakable piece is its icon alone.
- Stop sending the player's coordinates. The top bar no longer shows them.
- Read armor when a slot changes and otherwise twice a second, and send it only when a percentage or a worn piece changes. An item that cannot be read is shown as its icon alone and logged once.

## 0.1.0-beta.30

- Show a Worklist recipe as the machine interface NEI draws for it: slots, item and fluid icons, per-run counts and the handler's own tier, power and duration notes. This works for GregTech machines and multiblocks, the crafting table, furnaces and other NEI handlers. Totals for the remaining runs sit with the picture, with "about" for chance outputs. An input the plan cannot supply is amber and ends with its shortfall. They list every output of the recipe, including by-products the group never bookmarked. The frame widens to hold footer lines that GregTech writes past its own page, such as an Electric Blast Furnace's heat capacity. **V** or the button switches to the earlier text rows.
- Send the same picture to Minecraft Sync for the Edge, drawn once per recipe at three display pixels per GUI pixel, with its slot positions so a tap still opens the item or fluid detail. **Insert** flips the display between the picture and the text view. Rebind it under Controls.
- Fall back to the text rows, and log once, when a handler cannot be drawn.

## 0.1.0-beta.29

- Fix a crash when joining a world facing an upper Thaumic Bases slab with a connected display. Keep valid WAILA rows and use a fallback name when an item cannot describe itself.
- Isolate failures in mod-provided tooltips, icons, recipes and stack data. Report a broken item once instead of on every frame.

## 0.1.0-beta.28

- Follow the group when it opens. Keep its list and shortages in view while browsing individual recipes.

- Send each item’s actual stack limit to Minecraft Sync so the Edge can show full stacks, the remainder and the exact total.

## 0.1.0-beta.27

- Add Left Alt page controls and calculator input for the matching Sync update. The companion adds momentum scrolling, a separate missing-input column and a calculator with reusable results.
- Supply the optional Large Aluminium Fluid Cell icon for exact 32,000 L breakdowns.

## 0.1.0-beta.26

- Send opened Worklist recipes and viewed NEI recipes to Sync's 32-entry local history. Browse with swipes, mouse buttons or Left Alt with the arrow keys and Home.
- Keep the Worklist, light, position and independent pins on screen. The history replaces live WAILA and the last hover panel. End can still pin either subject.

## 0.1.0-beta.25

- Keep the last opened Worklist recipe alongside the live readouts and independent End pin in Minecraft Sync. Review remaining quantities, input readiness, blockers and the full group on the display.
- Include known stock locations, upstream steps and crafting-grid checks. No server changes are needed.

## 0.1.0-beta.24

- Send coordinates, F3 light, WAILA and the last GUI tooltip to Minecraft Sync on the same computer. The optional link needs no server changes.
- Pin Worklist views, NEI recipes, bookmark pop-ups and tooltips with End. Shift+End clears the pin. Item details and game-rendered icons support inspection on the display.

- Count the shortage for repeated slots only once per recipe. The seven remaining table crafts in the example now correctly show 14 flint and 14 logs.

## Earlier changes

- Hide Thaumcraft research table bonus sparkles by default. Use `B:showBonusAspectSparkle=true` in `config/machineworklist.cfg` to show them. This replaces the beta.20 Java argument.

- Set the exact number of crafts for a bookmarked recipe by hovering the output and pressing F12, which can be rebound in Controls. NEI updates the group from the new quantity.

- Remember all tabs of Binnie compartments and other supported block storage per world/server. Use the last-seen stock with current player inventory when away, refresh on reopen, and set or clear the world default from Snapshots.

- Add a macOS wheel scrolling backport for lwjgl3ify 2.1.16. Each wheel event produces one step; Java arguments can disable the fix.

- Wait for vanilla to apply every click acknowledgment, then request and apply a full server inventory/cursor refresh before verifying output or continuing. Refresh before the first transfer as well.
- Use NEI's own crafting cleanup. Remove extra tool-recovery clicks and client-side backpack-mirror writes. Leave the real container open after completion or a synchronization failure.
- Preserve NEI's real container return target. Reject stale or hidden container references. World/command entry opens a fresh player inventory and closes any orphaned server window first.
- Wait for confirmed overflow moves before crafting. Cancel on player/connection changes, timeout, rejection or competing input. Add packet-queue and GUI lifecycle regression fixtures.

- Restore F10 selection of a hovered NEI crafting group even when another chain has a saved position. Preserve navigation for the same unchanged group, global F10 resume, and Shift+F10 group selection. Global entry ignores incidental pointer placement in its newly opened inventory.

## 0.1.0-beta.10

- Prefer ready upstream recipes before downstream consumers so partial intermediate stock does not cause repeated small recipe switches. Continue bounded bulk transfers until remaining intermediate demand is met or production is blocked.
- Fall back to ready consumers/independent branches when ingredients, tools or space block a producer. Preserve exact selected targets, yield, finite execution budgets and per-transfer checks.
- Explain batch scheduling in game; add three Forge/NEI scheduling fixtures for partial rod stock, two-stack intermediate yields and space-pressure fallback.

## 0.1.0-beta.9

- Use Tinkers' exposed attached storage as physical ingredients, with extraction permissions and duplicate slot views handled consistently in snapshots and NEI transfers.
- Use ordinary open backpack and station storage as overflow: prepare player workspace with whole-stack moves, then retain NEI bulk crafting. Preserve the held hotbar item, NBT, slot limits, crafting/utility boundaries and returned-tool space.
- Stop on changed/refused transfers, restore a held stack when safe, and never click a replacement container. Explain storage movement and recovery in game. Add six Forge/NEI fixtures; live gameplay remains pending while computer use is paused.

## 0.1.0-beta.8

- Restore bulk readiness for positive-count crafting tools that return after use. One file or screwdriver can supply up to 64 batches, conservatively bounded by durability and all matching tool choices. Multiple tool slots still require separate physical tools; consumed containers remain consumed.
- Resume clear-grid tool transfers on the next client tick and continue the next burst in that tick. Keep bounded recovery waits for actual leftovers instead of imposing a blanket quiet delay after every tool transfer.
- Explain tool-aware previews, durability and recovery in game. Add three Forge/NEI regression fixtures; update settlement tests. Live speed and backpack/multiplayer behavior remain unmeasured while computer use is paused.

## 0.1.0-beta.7

- Treat GregTech zero-count programmed circuit ingredients as virtual settings: exclude them from readiness blockers and missing materials while preserving their configuration in recipe details. Physical tools and consumed circuits remain required.
- Sort displayed machine operations ready first, then largest remaining run count first within ready/waiting groups. Apply this in Machines and All, and refresh after inventory or recorded-stock changes without changing crafting-chain scheduling.
- Explain virtual circuit configuration and queue ordering in game and in the guide. Add five Forge/NEI regression fixtures; live gameplay remains pending while computer use is paused.

## 0.1.0-beta.6

- Wait for tool-return and inventory updates before advancing or completing a crafting request, including first, partial and final transfers. Defer output/stock verification until settlement; ordinary empty-grid recipes retain fast bulk transfers.
- Refresh Adventure Backpack's hidden crafting mirror through its own synchronization method and make bounded attempts to return recognized tools from real input slots or the cursor. Preserve tool stacks and metadata-selected types; never click the result or unrelated storage during recovery.
- Explain the wait, required inventory space and timeout recovery in game. Add tests for late updates, recovery/deadline bounds, tool identity and slot boundaries. Live returned-tool gameplay remains unverified while computer use is paused.

## 0.1.0-beta.5

- F10 resumes the last unchanged group and its recipe, tab, filter, keyboard selection and scroll positions; navigation saves per world/server across client restarts.
- F10 or Close exits the entire worklist from recipe details, stock, help and status without backing out. Escape/Back remains single-level navigation; details have a separate Back to queue button.
- Shift+F10 opens the group picker. F10 from the world creates a fresh player inventory; reopening always reimports the plan and checks current inventory/container state.
- Changed or missing groups fall back to the picker. Completed recipe details return to the queue; malformed navigation files do not block use.
- Recognize Tinkers' Crafting Station grid slots separately from attached chest storage, which no longer causes a false occupied-grid warning. Resolve the shifted 3Ãƒâ€”3 grid for every preview/transfer and restrict supplies to the player inventory used by the plan.
- Use the currently active container when opening, reject stale container references, identify the grid in the queue and make backpack entry warnings specific to its crafting area.

## 0.1.0-beta.4

- Add six in-game help topics and a visible Help button in the picker, queue and recipe details. Explain setup, controls, chain scope, stock and recovery; show the visible line range on text pages.
- Preserve recorded off-inventory stock while verified crafting adds outputs or consumes tracked intermediates. Persist the corrected total and keep records unchanged if saving fails.
- Allow brief backpack cursor/grid synchronization to settle between transfers. Persistent leftovers keep the real container open, with a result in local chat, so changing screens cannot discard them.
- Add regression coverage for external target stock, consumed/produced records, persistence and failed-save rollback.
- Return to the world when NEI has closed the original container, and keep wide-screen queue controls clear of the missing-input heading.

## 0.1.0-beta.3

- Craft chain (G) now makes selected upstream crafting ingredients and continues into downstream recipes, recalculating from inventory after each transfer.
- Add Craft group (G) to advance all selected crafting recipes from the queue. Machine operations remain manual; a partially finished chain reports its blockers and can be resumed with a new request.
- Keep Craft 1 batch (F), NEI's fast bulk transfers, inventory/output checks, backpack slot boundaries and cancellation between bursts.
- Bound every recipe to its original remaining demand, preserve selected-branch scope and existing stock, and stop instead of repeatedly replenishing consumed outputs.
- Add nine integration checks for multi-stage chains, shared stock/surplus, isolated recipe requests, manual stock, machine boundaries, blocked branches and finite execution.

## 0.1.0-beta.2

- Speed up Craft all ready by using NEI's bulk grid transfers instead of one batch every two ticks.
- Recheck readiness and output between transfers of up to 64 batches; yield between short bursts so closing the container stops further work.
- Preserve the previewed request limit, single-batch action and backpack slot restrictions. Count verified partial output before reporting an interrupted transfer.
- In the local singleplayer oak-plank benchmark, 64/256/349 batches completed in about 31/113/157 ms, previously about 6.6/25.8/35.2 seconds. Timing methods and remaining compatibility limits are documented in the validation record.

## 0.1.0-beta.1

- Keep Craft 1 batch and add Craft all ready, with batch/output previews and limits from remaining work, ingredients and output space.
- Recheck the container and prerequisites before every batch; closing the container stops further work. Report completed batches and stopping reasons.
- Explain unavailable actions on screen. Keep an occupied cursor or crafting grid in its original container when opening is blocked.
- Add a keyboard-accessible named group picker, first-run help, and an eight-table example using the pack's actual recipe.
- Select the Crafting tab for crafting-only groups; show tab counts and useful empty-state messages.
- Show readable upstream recipe labels and allow opening them. Include circuit configuration in item names.
- Bound item tooltips to the window and provide scrollable item information through the keyboard.
- Add Tab navigation and focus outlines. Clarify available-stock accounting and show save feedback beside the field.

See [validation](docs/validation.md) for the exact tested builds and remaining platform/integration coverage.
