# Validation record

## Second display

### Beta.34, December 30, 2026

Eight ideas from the beta.33 review, built on four branches and merged. Each
part has unit tests and captures from the disposable GTNH 2.8.4 client used
since beta.30 (311 mods, Xvfb, software OpenGL), with the display renderer
on a simulated 2560×720 screen. No physical Edge was used and nothing ran
on a player's computer. The merged build passes 171 tests; the display
suite passes with the Linux fonts and with fonts 15% narrower, which stand
in for Windows and macOS.

| Part | Evidence | What was shown |
| --- | --- | --- |
| Litres in the game, requirements and by-products as text, whole long words, one icon per fluid | [`evidence/beta34/texts`](evidence/beta34/texts/README.md) | Before and after in game and display for groups 80 and 83: the picker, the queue, the Blast Furnace and Cutting Machine in both text views, the narrow pin. Group 80 sends 8 fluid icons where it sent 21. |
| Worn baubles with the age of each level | [`evidence/beta34/baubles`](evidence/beta34/baubles/README.md) | None, one, several and twenty baubles beside the armor, wide and upright. A Personal Cloaking Device read 49% `2 min ago` while it was empty, and 0% once the Baubles inventory was opened. |
| Large groups | [`evidence/beta34/perf`](evidence/beta34/perf/README.md), [`timings.md`](evidence/beta34/perf/timings.md) | Beta.33 against this release, same script and world: display work in a tick when stock changes 16.8 ms to 2.1 ms (p95, 64 recipes); longest tick of the page build 40.6 ms to 7.1 ms; a page that did not change is not sent. In the running game 37 of 37 reused pages equalled a full rebuild. |
| The chosen recipe after a Sync restart, exact stacks, the list position | [`evidence/beta34/display`](evidence/beta34/display/README.md) | The display before and after a restart of Sync, the calculator at 128 items, and a long group scrolled, opened and returned to. |
| All parts together | [`evidence/beta34/merged`](evidence/beta34/merged) | The merged jar and display code in one session: baubles and armor above a group with fluids, a recipe in both text views, the display after a Sync restart. |

Known and left as they are:

- Nothing was measured on a real GPU. The icon budget (1 ms a frame, eight
  icons at most) and the picture pause are reasoned, not measured there.
  Icon and picture times in `timings.md` are software OpenGL.
- The game's own recalculation of a 64-recipe group, about 16 ms every tenth
  tick while stock changes, is plan code and was not part of this work. It
  is now the larger cost.
- A worn bauble's level cannot be kept current by a client-only mod. It is
  marked with its age instead. Not run: a remote server, the original
  Baubles without Expanded, an RF bauble.
- Requirement lines other than heat and cleanroom were tested with a
  stand-in, not with a real recipe.
- A changed page is still sent whole.

### Beta.33 hardening pass, December 30, 2026

Four reviewers went through beta.32 and the Sync display code live with it:
the game side of the link, the display renderer, cases beta.30 to beta.32
had not tried, and fourteen recipes compared field by field with their
definitions in GregTech 5.09.51.482. Every finding has a reproduction. The
captures are in [`evidence/hardening`](evidence/hardening): `case*` and
`correct-*` and `display-*` show beta.32, `fixed-*` the same pages with
this release. The game ran in the disposable GTNH 2.8.4 client used for
beta.30 to beta.32 (311 mods, Xvfb, software OpenGL), with the display
renderer on a simulated 2560×720 screen. No physical Edge was used, and
nothing ran on a player's computer.

What the comparison found right: all 55 rows of amounts, cell splits,
chances, circuit numbers, tier, EU/t, time, ready and missing counts that
were checked against the recipe definitions.

Faults fixed in the mod, each seen again in the client with this build:

| Fault in beta.32 | Before | After |
| --- | --- | --- |
| A hammer in a seven-run crafting total read `7 · Not consumed`, and `1` on the history page | [display](evidence/hardening/correct-hammer-7-not-consumed-edge.png) | [`Not consumed`, and `1 · Not consumed` in history](evidence/hardening/fixed-g81-hammer-edge.png) |
| Flint in six Sifter slots read `64.66% per run`, the mean of the slots | [display](evidence/hardening/correct-flint-average-chance-edge.png), [game](evidence/hardening/correct-flint-average-chance-game.png) | [`about 27 · 3.88 per run`](evidence/hardening/fixed-g81-sifter-edge.png), [game](evidence/hardening/fixed-g81-sifter-game.png) |
| The display's group list showed a chanced Ruby as a plain `48` | [display](evidence/hardening/correct-group-list-chanced-edge.png) | [`about 22 · 45% per run`](evidence/hardening/fixed-g80-list-edge.png) |
| A missing fluid's icon carried the whole need, and a by-product's icon one run | [missing](evidence/hardening/case5-8k-lists-missing-edge.png), [by-product](evidence/hardening/correct-dt-title-and-icons-edge.png) | [`208kL` beside 208,000 L](evidence/hardening/fixed-g80-list-edge.png), [`14kL` beside 14,400 L](evidence/hardening/fixed-g80-dt-scrolled-edge.png), [game](evidence/hardening/fixed-g80-dt-game.png) |
| Oxygen's icon was nearly invisible on the display | [display](evidence/hardening/case4-oxygen-icon-display-left-game-right.png) | [as in the game](evidence/hardening/fixed-g80-ebf-edge.png) |
| The Distillation Tower's history page was titled `Small Pile of Wood Pulp` | [display](evidence/hardening/correct-dt-title-and-icons-edge.png) | [`Ethanol`](evidence/hardening/fixed-g80-dt-scrolled-edge.png) |
| The Bricked Blast Furnace read `ULV · 0 EU/t · 1 A · 360.0 s` | [display](evidence/hardening/correct-no-power-text-edge.png) | [`360.0 s`](evidence/hardening/fixed-g83-bbf-edge.png) |
| Three game texts gave a fluid amount without a unit | [picker](evidence/hardening/correct-picker-fluid-count-game.png), [recipe](evidence/hardening/correct-cleanroom-machine-game.png) | [`28800 mB Ethanol`](evidence/hardening/fixed-picker-game.png), [`short 2100 mB`](evidence/hardening/fixed-g83-cut-game.png), [`Need 300 mB more Water`](evidence/hardening/fixed-g83-cut-text-game.png) |

The link faults were reproduced outside the game, with the released
`DisplayLink` class against a test receiver, and are covered by
`DisplayLinkTest.everyConnectionIsCountedAndAnErrorOrAnOversizePageDoesNotEndTheLink`:

- A display that restarted while the client thread stalled was not noticed
  in 4 of 12 drops at a 300 ms stall and in 9 of 12 at one second, so
  icons and pictures were not sent again. The link now counts connections.
- An `Error` on the link thread ended the display until the game was
  restarted. The thread now reports it once, stays away for 30 seconds,
  doubling to five minutes while the Error returns, and reconnects
  (`DisplayLinkTest.anErrorFromAPageKeepsTheLinkAwayLongerEachTimeItReturns`).
- A group page over 4 MiB was refused by the display and sent again: 65
  connections in 30 seconds. It is now replaced by an empty page.

These three were not staged inside a running game. The rounding fix
(`about 0.4` in the game beside `about 0.5` on the display) is covered by
`NeiChainIntegrationTest` alone; 1,277 pairs of count and chance differed
before.

Known and left as they are: the text view of a Worklist recipe has no Heat
Capacity or Needs Cleanroom line until the recipe has been seen in NEI (the
machine view has both, in the picture); the history page can name another
ore-dictionary item than the one planned; the game's text view lists no
by-products; a chance note is written once per slot.

### Beta.32 fluid cells and the group list, December 30, 2026

The disposable GTNH 2.8.4 client of beta.30 and beta.31 (311 mods, Xvfb,
software OpenGL, a creative single-player world) ran with the display
renderer on a simulated 2560×720 screen. Its NEI bookmarks were replaced,
with the game stopped, by a copy of the bookmarks file a player saved on
December 29 while reporting the fault. Nothing was written on that
player's computer. No physical Edge was used.

**The reported fault.** NEI group 56 of that file makes 128 BrainTech
Aerospace Advanced Reinforced Duct Tape FAL-84 through an Assembler, an
Extruder, a second Assembler and an Autoclave. The Autoclave runs 768
times at 36 L of Molten Polyethylene, 27,648 L in all. Under released
beta.31 with the Sync code then live:

| Where | Beta.31 | Beta.32 |
| --- | --- | --- |
| Group Missing list on the display | [`27,648 L`, and Refined Glue's total split as `(38,400` and `L)`](evidence/cells-and-nei-click/before-edge-g56-list.png) | [`27,648 L · 86% of 32 kL`, and `(38,400 L)` whole on its own line](evidence/cells-and-nei-click/after-edge-g56-list.png) |
| Overall missing inputs in the game | [`27648 mB Molten Polyethylene`, `38400 mB Refined Glue`](evidence/cells-and-nei-click/before-game-g56-list.png) | [the same amounts with `86% of 32 kL` and `1 x 32 kL + 6,400 L` under them](evidence/cells-and-nei-click/after-game-g56-list.png) |
| History pane, one run | `36 L` | `36 L · 888 runs per 32 kL` |

So a group total under one cell had no cell reading at all, the game's own
lists never had one, and a total of one cell or more could lose the end of
its litres in the narrow column. Groups 50 and 55 of the same file showed
the same for Styrene, Butadiene, Oxygen and Refined Glue
([before](evidence/cells-and-nei-click/before-edge-g50-list.png), [after](evidence/cells-and-nei-click/after-edge-g50-list.png),
[before](evidence/cells-and-nei-click/before-edge-g55-list.png), [after](evidence/cells-and-nei-click/after-edge-g55-list.png);
in the game [before](evidence/cells-and-nei-click/before-game-g55-list.png) and
[after](evidence/cells-and-nei-click/after-game-g55-list.png)). Groups [46](evidence/cells-and-nei-click/after-edge-g46-list.png)
and [49](evidence/cells-and-nei-click/after-edge-g49-list.png), the largest, were opened too.
A test group needing 108,000 L showed `(76,000` and `L)` on two lines
[before](evidence/cells-and-nei-click/before-edge-test-group-list.png), beside the game's plain
[`76000 mB`](evidence/cells-and-nei-click/before-game-test-group-list.png).

The other reading of the report, that fluid already held in cells is not
counted, did not reproduce. With 17,500 L in a Large Aluminium Fluid Cell,
5,000 L in a Large Steel Fluid Cell and one 144 L molten cell in the
inventory, the test group needing 108,000 L listed 85,356 L missing
([game](evidence/cells-and-nei-click/after-game-test-group-stock.png),
[display](evidence/cells-and-nei-click/after-edge-test-group-stock.png)): 108,000 less 22,644. A
full 32,000 L cell was counted the same way on beta.31. The saved storage
snapshot copied from the player held no fluid, so remembered storage was
not exercised with cells.

**The opened recipe.** In the game, a recipe opened from group 56 lists
`27648 mB Molten Polyethylene (86% of 32 kL)` in its
[machine view](evidence/cells-and-nei-click/after-game-g56-recipe-machine.png) and its
[text view](evidence/cells-and-nei-click/after-game-g56-recipe-text.png). Tapping the amount on the
display opens [its detail](evidence/cells-and-nei-click/after-edge-popup.png): 192 × 144 L, and 86%
of one 32 kL cell.

**Choosing a recipe.** On beta.31 a click on a list entry in the game left
the display [on the group list](evidence/cells-and-nei-click/before-edge-g56-after-game-click.png)
with a Recipe button. On beta.32 the same click shows the recipe, as the
[machine picture](evidence/cells-and-nei-click/after-edge-g56-game-click-machine.png) or
[text rows](evidence/cells-and-nei-click/after-edge-g56-game-click-text.png), and at 720×2560
[in portrait](evidence/cells-and-nei-click/after-edge-g56-game-click-portrait.png). A second entry
chosen in the game replaced the first. The game's own screens were
unchanged by this.

Back on the list, a tap on Raw Carbon Mesh on the display opened that
recipe there, headed Opened here, in the
[machine view](evidence/cells-and-nei-click/after-edge-g56-display-tap-machine.png) and the
[text view](evidence/cells-and-nei-click/after-edge-g56-display-tap-text.png), while the game
[stayed on the Autoclave](evidence/cells-and-nei-click/after-game-g56-after-display-tap.png).
Choosing an entry in the game afterwards replaced the display's choice.

**Cell size.** Mods → GTNH Machine Worklist → Config lists
[Fluid cell size at 32000](evidence/cells-and-nei-click/cell-config-default.png). Cycled to
[8000](evidence/cells-and-nei-click/cell-config-steel.png) and closed, with no restart, the
[display](evidence/cells-and-nei-click/cell-steel-edge-g56-list.png) and the
[game](evidence/cells-and-nei-click/cell-steel-game-g56-list.png) both read `3 × 8 kL + 3,648 L`
for the same 27,648 L, and the calculator showed the
[Large Steel Fluid Cell and its icon](evidence/cells-and-nei-click/cell-steel-edge-calculator.png).
Set back to 32000, the calculator returned to the
[Large Aluminium Fluid Cell](evidence/cells-and-nei-click/cell-aluminium-edge-calculator.png). The
other seven sizes were not chosen in the client. Their capacities and
names are checked against GregTech 5.09.51.482 in the unit tests.

**A fault found during this check.** After groups 46, 49, 50 and 55 had
been opened, a recipe opened from group 56 came up as text rows on the
display. The display had dropped its picture past its limit of 64 while
the game still counted it as sent. The pictures of a group's other
recipes, new in this release, reach that limit quickly, but beta.30 and
beta.31 could do the same after 64 different recipes. The display now
keeps every picture a page names and the newest 320 of the rest, and the
game counts on the newest 256. Repeated in the same order with the fix,
the display held 67 pictures and the recipe opened as its
[machine picture](evidence/cells-and-nei-click/after-edge-g56-game-click-machine.png). The largest
group in the file has 17 recipes. A group past the 64 that are described
is covered by a unit test only: 66 entries, of which the first 64 carry a
recipe and get a picture, one drawn per call.

**After review.** Review of the change found that Esc in the game left
the display on the recipe until the next stock change, though the Back to
queue button returned it to the list. With that corrected and the game
restarted on the new build, choosing the Autoclave in group 56 showed
[the recipe](evidence/cells-and-nei-click/review-edge-g56-game-click.png), Esc showed
[the list](evidence/cells-and-nei-click/review-edge-g56-esc-list.png) with the game
[back on its queue](evidence/cells-and-nei-click/review-game-g56-esc-list.png), a second choice
and Back to queue showed [the list again](evidence/cells-and-nei-click/review-edge-g56-back-list.png),
and a tap on the display still opened
[the tapped recipe](evidence/cells-and-nei-click/review-edge-g56-display-tap.png). Groups 46,
49, 50, 55 and 56 were opened again first and read as before. The other
corrections from review were checked by unit tests only: a fluid output
with a chance counted in cells by its expected amount, a picture drawn
again when the link dropped it, the icons of a group's other recipes sent
after those of the page in view, also when they are replayed after a
reconnect, a full icon queue reported so the cell icon is asked for again, a list entry with an incomplete recipe not
offered for opening, a detail left open when the same page arrives again,
and a page from before any group not headed as a list.

**An older Sync.** The same game then ran against the Sync code that was
live before this release. It showed
[the group list as before](evidence/cells-and-nei-click/review-old-sync-g56-list.png), with
no cell reading under one cell, and its calculator kept the
[Large Aluminium Fluid Cell and its icon](evidence/cells-and-nei-click/review-old-sync-calculator.png),
which the game still sends under the earlier name.

**An older game.** Released beta.31 then ran against the new Sync, the
state of a computer whose Sync has updated before Minecraft is restarted.
The [group list](evidence/cells-and-nei-click/review-beta31-new-sync-g56-list.png) already
read `27,648 L · 86% of 32 kL`. Its entries had no arrow, a click in the
game [left the list in place](evidence/cells-and-nei-click/review-beta31-new-sync-g56-after-game-click.png)
with the Recipe button, as before, and that button opened
[the recipe](evidence/cells-and-nei-click/review-beta31-new-sync-g56-recipe.png) with the cell
reading on its totals.

**Cost.** Over the 89 ten-second intervals of the last session
(`tick-timing.txt`) the display hook took a median 9.5 µs per client
tick, against 9.4 µs in beta.31, at a median 24 FPS under software
rendering. The busiest interval, opening the larger groups, averaged
0.59 ms per tick. The 104 machine pictures drawn in that session took a
median 2.0 ms each, one every second tick. The first took 49 ms. The log
had no Worklist warning or error. In the session after review, building a
page with every recipe of its group described took 0.8 ms to 7.4 ms on
the client thread, once per choice or stock change: ten pages of 1 to 17
recipes, the slowest being the first of the session.

Not tested here: a physical Edge, the Windows and macOS builds of Sync
(the renderer ran on Linux, which needed two DejaVu oblique fonts added
for the detail pop-up), a game older than beta.31 with the new Sync, and
the cost of a page for a group of more than 17 recipes.

### Beta.31 worn armor, December 30, 2026

The same disposable GTNH 2.8.4 client as beta.30 (311 mods, Xvfb, software
OpenGL, a creative single-player world) ran with the display renderer on a
simulated 2560×720 screen and at 720×2560. The worn armor was written into
the closed world's player data before each join, so every reading below has
a known answer. No physical Edge was used.

| Worn | The game's tooltip | The display |
| --- | --- | --- |
| Iron helmet, chestplate, leggings, boots with 41, 180, 0 and 180 damage | Chestplate `Durability: 60/240` | [75%, 25% amber, 100%, 8% red](evidence/armor-readout/edge-vanilla.png) |
| NanoSuit set at 1,000,000, 600,000, 250,000 and 100,000 EU of 1,000,000 | Bodyarmor `600 k/1 M EU`, wear bar `16/27` | [100%, 60%, 25% amber, 10% red](evidence/armor-readout/edge-nano.png): the charge, not the wear bar |
| QuantumSuit helmet at 4 M of 10 M EU, diamond chestplate, no leggings, dyed leather boots | Helmet `4 M/10 M EU` | [40%, 75%, a dim outline, 80%](evidence/armor-readout/edge-mixed.png) with the boots in their dye |
| Unbreakable golden helmet, IndustrialCraft jetpack with 12,000 mB of 30,000, QuantumSuit leggings at 2 M of 10 M EU, Draconic Evolution wyvern boots loaded with 250,000 of 1,000,000 RF | Helmet `Unbreakable`, jetpack `ic2biogas, 12000 mB` with wear bar `26/27` | [The helmet alone, 40%, 20% amber, 23% amber](evidence/armor-readout/edge-other.png). Draconic Evolution spent about 21,000 RF charging its shield when the boots went on: [its own HUD reads `RF: 228.992K`](evidence/armor-readout/game-other-hud.png), which is 23% |

`game-vanilla.png`, `game-nano.png`, `game-mixed.png`, `game-other.png` and
`game-other-helmet.png` show the inventory with the tooltip for each row.
`edge-vanilla-portrait.png`, `edge-nano-portrait.png` and
`edge-mixed-portrait.png` are the same states at 720×2560, where the four
pieces sit two by two beside the dimension. Ender IO dark steel, GraviSuite
and the other electric armor listed in the protocol were not worn here. They
use the same two energy interfaces as the pieces above.

With the iron set on and an Assembler recipe open, the bar sits above the
[machine picture and Missing column](evidence/armor-readout/edge-fit-machine.png),
the [text view](evidence/armor-readout/edge-fit-text.png) and the
[calculator](evidence/armor-readout/edge-fit-calculator.png), and the same
in portrait ([recipe](evidence/armor-readout/edge-fit-machine-portrait.png),
[calculator](evidence/armor-readout/edge-fit-calculator-portrait.png)). The
panes below the bar have the sizes they had in beta.30.

Taking the jetpack off in the inventory left the dim outline in its place,
and putting it back on returned the icon and 40%. This was repeated on the
build with the review fixes, which showed the same four readings.

Standing still with the inventory open, the display host wrote no new frame
for 25 seconds: nothing is sent while no percentage changes. Restarting the
host brought the four icons back on reconnect. Over the 75 ten-second
intervals of the session (`tick-timing.txt`) the display hook took a median
9.4 µs per client tick, against about 10 µs in beta.30, at a median 27 FPS
under software rendering. The log had no failed-provider warning.

### Beta.30 machine pictures, December 29, 2026

A disposable GTNH 2.8.4 client (311 mods, NEI 2.8.44-GTNH, GregTech
5.09.51.482, Java 25) ran under Xvfb with software OpenGL on a Linux test
machine, with the display renderer on a simulated 2560×720 screen and once
at 720×2560. No physical Edge, server account or real inventory was used.
NEI group 0 held four bookmarked recipes with ingredients: an Assembler recipe
with a fluid input and a programmed circuit (four runs), a Blast Furnace
recipe with a fluid output (three runs), a Macerator recipe with 10% and 50%
by-products (six runs) and a Shapeless Crafting recipe (two runs).

Each recipe was opened in the Worklist. The game drew NEI's own handler page
with a hover tooltip per slot, and the totals for the remaining runs under it.
An input the plan cannot supply is amber and ends with its shortfall.
**V** switched to the text rows and back. The display showed the same picture
in the Recipes pane and, after `‹ Recipe`, in the Worklist pane, with run
totals beside it. Tapping the view switch flipped both panes to text; pressing
**Insert** in the game flipped them back. Restarting the display host restored
the pictures on reconnect. The Blast Furnace page draws `Heat Capacity: 1,500 K
(Cupronickel)` past NEI's 166 pixel page; the frame grew to hold it. The
Macerator totals read `about 0.6 x Nickel Dust (10% per run)` and `about 3 x
Black Granite Dust (50% per run)` for by-products that were not bookmarked.

Captures are in `docs/evidence/machine-view/`: `game-*-machine.png`,
`game-*-text.png`, `edge-*-machine.png` and `edge-*-text.png` for `assembler`,
`ebf`, `macerator` and `crafting`, plus `game-macerator-tooltip.png` and
`edge-crafting-portrait-machine.png`.

With `-Dmachineworklist.profileDisplay=true` the client printed one line per
picture (`picture-timing.txt`). Drawing and reading back a 528×489 or 591×489
picture took 1.1 to 3.9 ms, once per recipe per connection. Measuring the page
for overflowing text took 3.2 to 9.2 ms once per recipe, and 34 ms once when
NEI first built a handler. Between recipe changes the display hook cost about
10 µs per tick and 2 µs per frame, and the client held 27 to 28 FPS with
the display connected, under software rendering throughout.
No handler failed to draw. A physical Edge and a hardware GPU were not
measured here.

With `fboEnable:false` the same client kept the picture in the Worklist and
sent the display its text rows, without a warning in the log. The frame is not
widened in that mode, so GregTech's longest footer line runs past it.

### Beta.27 page controls

The loopback fixture sends page and calculator chords through the same bounded
queue as history, checks their order and verifies that an unrelated movement
key produces no command. Icon lookup uses the installed GregTech 5.09.51.482
item registry and remains optional. The screenshots below are earlier versions.

### Beta.26 recipe history

The NEI fixture checks that twelve remaining runs yield a one-run history
entry without the plan's operations or shortages. The socket fixture stalls
the reader and checks ordering, overflow and keyboard navigation alongside
independent pin and plan updates. The older gameplay captures below predate
the replacement of the WAILA and last hover panels with local history.

### Beta.25 last opened recipe

The NEI integration fixture plans twelve press runs with four ingots and a
virtual circuit set to six. It checks twelve ingots in the plan, twelve
outputs, four ready runs, eight missing ingots at step and group level,
and one shared detail per item. The socket test holds back the receiver,
then checks that only the latest selection and pin survive and can clear
independently. The gameplay captures below are from beta.24 and predate
the automatic selection panel.

### Beta.24 gameplay check, December 28, 2026

I recreated a disposable Prism instance from the GTNH 2.8.4 modern-Java
distribution, with its Waila 1.8.15, NEI 2.8.44-GTNH, GregTech 5.09.51.482,
Angelica and lwjgl3ify 2.1.16. I used the normal reobfuscated JAR, Java 25,
an offline test player and a new flat single-player world. A frozen PyInstaller
test host ran the desktop receiver and renderer on a simulated 2560×720
second screen. The screenshots below use its actual snapshots, including
item pixels, rendered at the stated sizes. No server account, real inventory
or physical Edge was used.

![Live machine with a frozen GregTech recipe](evidence/display/gregtech.png)

| Action in the test world | What reached the display |
| --- | --- |
| Aim at a [Basic Alloy Smelter](evidence/display/game-world.png), press End and open inventory | Frozen WAILA retained the wrench requirement, harvest level, idle status and both sides. [Live WAILA and last hover](evidence/display/live.png) |
| Place a torch, walk away and return | At (70,54,85) block light rose from 0 to 12. Moving to Z=82 lowered it to 9. Returning restored 12. Sky and combined remained 15. |
| Hover the machine in inventory, then an iron ingot in the NEI panel, pressing End on each. Hover a crafting table and leave the GUI | [Pinned ingot beside live machine and last crafting-table tooltip](evidence/display/pinned.png). Shift+End cleared the panel. |
| Press End on the [second visible separator recipe](evidence/display/game-separator.png) with a dust tooltip over it | Recipe 2 of 27, 24 EU/t, 20 seconds, 9,600 EU, 40% iron dust and 20% nugget. [Tap on the input](evidence/display/inspect.png) shows the dust's own details. |
| Press End over flint in the crafting handler and over a [bookmark pop-up](evidence/display/game-bookmark.png) | [Crafting recipe](evidence/display/crafting.png) and [bookmark recipe](evidence/display/bookmark.png) have four ingredient slots, shown as two flint and two logs. |
| In the eight-table example, freeze the [queue with a tooltip](evidence/display/game-queue.png), [details with a tooltip](evidence/display/game-worklist.png) and overall shortages | [Queue](evidence/display/queue.png), [recipe](evidence/display/worklist.png) and [missing inputs](evidence/display/missing.png) exclude the overlaid text. One owned table leaves seven runs. During testing I fixed repeated slots counting NEI's already aggregated shortages twice. |
| Kill the receiver, remove its stale file, then restart it on another port. Stop and restart the client with the receiver still running | Both ways recovered without pairing. The receiver switched between disconnected, [waiting for a world](evidence/display/idle.png) and live. [Portrait rendering](evidence/display/vertical.png) uses the same separator snapshot at 720×2560. |

### Frame and tick measurements

I enabled `-Dmachineworklist.profileDisplay=true` and held the same view of the
machine. Each sample counts rendered frames and times the end-of-tick sampler
over 200 client ticks. I discarded the first interval after each transition.
The sampler excludes the render callbacks, one-off icon readbacks and explicit
key presses. Wall-clock frame rates include rendering. The app displayed a
static scene after the icon arrived.

| 800×500 game, 20 fps limit | Mean µs/tick | Mean fps over 3 intervals |
| --- | ---: | ---: |
| Connected | 8.74 | 19.93 |
| Killed, stale endpoint | 0.43 | 19.91 |
| No endpoint | 0.37 | 19.93 |
| Restarted | 8.18 | 20.00 |

There was no measurable sustained frame loss at this cap. [All intervals](evidence/display/timing.csv)
include earlier development runs under shared CPU load with Mesa software
rendering. At 1440×900 with a 60 fps limit the four means were 36.42, 37.43,
36.95 and 41.54 fps. At 30 fps the larger window ran slower while connected,
whereas the smaller window ran faster while connected. Those runs cannot
separate host contention from the display cost. They do not establish performance
on a hardware GPU or during a large recipe capture.

I repeated the stationary test with separate timing for the display render
callbacks, including WAILA capture. The [second series](evidence/display/render-timing.csv)
used the same 800×500 window with a 120 fps limit. No new icons were needed
during the sampled intervals.

| State | Mean µs/tick | Mean µs/rendered frame | Mean fps |
| --- | ---: | ---: | ---: |
| Connected | 9.39 | 24.65 | 49.25 |
| Killed, stale endpoint | 0.44 | 0 | 35.01 |
| No endpoint | 0.44 | 0 | 40.66 |
| Restarted | 7.18 | 20.60 | 86.88 |

The inactive render path returns before the timer starts. The callback
timer excludes individual font hook checks. Shared software rendering varied
from 18 to 89 fps across these intervals. The connected runs showed no
sustained slowdown. Do not interpret their higher rates as an improvement.

One-off work can take longer. End took 0.011 ms on the machine, 0.004 ms
on an ingot, 25.62 ms on the first Worklist detail, 4.48 ms on the queue and
3.36 ms on the second separator recipe. That recipe contained exactly the
three machine text lines, one input and three outputs. Four new icon draws
and readbacks in that interval took 140 ms total on Mesa, spread over
different frames. These cold captures can cause a hitch. Returning to a
cached item avoids that work.

### Native checks and limits

On Windows 11 x64 in an offline VM, the Win32 preview auto-selected nothing
on an ordinary 1280×800 monitor. Injected touch opened, dismissed and cleared
a pin while another window kept focus and the cursor was clipped. With
[GTNH running beside the preview](evidence/display/windows-touch.png), a
touch on Stone opened and dismissed its details. The game stayed foreground
and its grabbed cursor stayed at (897,364) with unchanged clipping. In
fullscreen, the game covered the same-monitor preview. In the stationary test
the game retained foreground, 1280×800 bounds and (640,400) pointer, but
the covered panel did not receive the tap. Use a separate extended screen.

On an Apple Silicon Mac, an AppKit non-key panel displayed the captured data.
The renderer averaged 9.04 ms over 20 full 2560×720 frames of the live
machine and pinned separator scene, excluding native presentation.
App-local mouse events opened and dismissed the tooltip without moving the
pointer or changing the foreground application. The remote JVM could not use
WindowServer for a fullscreen world test. Physical multi-monitor touch routing,
cable events, wake, exclusive fullscreen on a second monitor and a multiplayer
session remain unverified. Use the keyboard if a touch driver moves the game
pointer. See [the wire protocol and capture limits](display-link.md).

## Thaumcraft research table sparkles

### Beta.21 Forge configuration

I ran the packaged client jar in two disposable Linux GTNH 2.8.4 instances with copies of the same save and one seeded bonus point for each primal aspect. Neither launch used the old Java argument.

- With no Machine Worklist config, Forge created `config/machineworklist.cfg` with `B:showBonusAspectSparkle=false`. [All six stars were hidden.](evidence/research-config-default.png)
- Starting with `B:showBonusAspectSparkle=true` [showed all six stars.](evidence/research-config-shown.png)
- In the first client I opened **Esc → Mod Options → GTNH Machine Worklist → Config**, enabled [Show bonus aspect sparkle](evidence/research-config-screen.png), and clicked **Done**. The file changed to `true` and the stars appeared when I reopened the table without restarting.

Both palettes kept the same counts (15, 17, 19 on the left and 19, 16, 19 on the right). After saving and exiting, both tables retained all six `bonusAspects` entries. I did not test spending points, multiplayer or other mod versions in game.

### Beta.20 Java argument (superseded)

I checked the packaged client mod in two disposable Linux GTNH 2.8.4 instances using copies of the same save. I seeded the research table with one bonus point for each primal aspect. The same Machine Worklist jar ran in both clients.
With the default settings all six icons sparkled. Enabling the option hid all six stars. The left counts stayed at 15, 17 and 19 and the right counts stayed at 19, 16 and 19. After saving and quitting with the option enabled, I read the table’s saved `bonusAspects` list and verified that all six entries remained. I did not spend a bonus point during this test.

- [Default Java arguments](evidence/research-sparkle-before.png)
- [With `-Dmachineworklist.hideBonusAspectSparkle=true`](evidence/research-sparkle-after.png)

In the pack's Thaumcraft Research Tweaks 1.3.0, both palettes use `AspectPalletUIComponent.onDrawBackground`. Line 47 passes the table bonus through `TableUIContext` and `AspectRenderer` to Thaumcraft 4.2.3.5a's `UtilsFX.drawTag`. It draws an animated textured quad for a positive bonus. The research hex map, component tooltips and copy requirements do not pass a bonus.

The automated fixture checks the production jar and verifies that only the bonus argument load changes. It also checks repeat application and rejection of missing or different jars. I did not test multiplayer or other mod versions in game.

## Exact NEI bookmark craft counts

Tested the packaged client mod in a disposable Linux GTNH 2.8.4 instance with NEI 2.8.44-GTNH. Hovering a bookmarked output and pressing F12 opened the editor over the inventory. Enter set a seeded four-output recipe to 37 crafts, showing 148 planks and 37 logs in NEI. The duplicate recipe in another group remained at two crafts. Zero showed an error, Escape canceled a pending edit, and Ctrl+Shift+wheel still changed the multiplier by one. An ungrouped bookmark also accepted five crafts. [Applied counts](evidence/bookmark-quantity-applied.png)

The F12 build also preserved NEI’s Ctrl+Shift+middle-click drag. After applying 37 crafts with F12, that mouse chord picked up the 74-plank bookmark stack and the stack followed the pointer. [NEI drag](evidence/bookmark-quantity-nei-drag.png)

A second check used NEI's recipe screen to bookmark the pack's shapeless Pine Log recipe and put it into a new crafting group. Enter applied 37 crafts. F10 opened that group and showed 37 runs, 74 Oak Planks and 37 Pine Logs required. NEI's saved bookmark file recorded the same counts on leaving the world, and the bookmark still showed 37 crafts after reopening it. [Typed count](evidence/bookmark-quantity-entered.png) · [Worklist queue](evidence/bookmark-quantity-worklist.png) · [Ingredient requirement](evidence/bookmark-quantity-ingredients.png)

With three Pine Logs in inventory, Worklist F crafted one batch and G crafted the remaining two available batches. Inventory gained six Oak Planks, the crafting grid was empty, and the NEI target still showed 37 crafts. [Crafting result](evidence/bookmark-quantity-crafted.png)

## Bulk chain scheduling for 0.1.0-beta.10 - 2026-09-12

Three new Forge/NEI fixtures cover partial intermediate stock, recipe yield producing two stacks before consumption, and downstream fallback under output-space pressure. The suite contains 88 checks. See [the scheduling record](bulk-chain-scheduling.md). Live gameplay and timing were not performed while computer use is paused.

## Open-container storage for 0.1.0-beta.9 — 2026-09-12

Six added Forge/NEI fixtures cover exposed storage permissions/deduplication, backpack output boundaries, full-player bulk workspace, stack limits/NBT/tool reservations, refused-transfer restoration and container closure. Station grid-offset fixtures now include attached storage supplies. See [the implementation record](open-container-storage.md).

No computer use or gameplay was performed. Actual backpack/station overflow, multiplayer acknowledgments and runtime speed remain unverified live.

## Returned-tool bulk crafting for 0.1.0-beta.8 — 2026-09-12

The local suite has 79 passing checks. Three new Forge/NEI fixtures cover one returning tool enabling 64-batch chain readiness, preserved damage/stock/source factors, durability and simultaneous tool-slot limits, and consumed containers. Settlement checks preserve blocked-grid recovery bounds and verify prompt clean-grid continuation. The [root-cause and implementation record](returned-tool-batching.md) distinguishes the one-batch readiness bug from beta.6’s added quiet wait.

No new gameplay or runtime speed measurement was performed. The fixtures establish calculation and wait-policy behavior; real backpack and multiplayer throughput remain unmeasured.

## Virtual circuits and machine order for 0.1.0-beta.7 — 2026-09-12

All 76 checks and the local `spotlessApply test build` passed. The suite includes five new Forge/NEI fixtures for virtual circuit configurations 0–24, preserving physical requirements and exact registry identity, ready/partial/waiting machine order, long run counts, inventory/manual-stock refreshes and unchanged crafting scheduling. The [implementation plan](virtual-circuits-and-machine-order.md) records the installed GregTech evidence, fixture-registration correction and release validation steps.

No computer use or new gameplay was performed. Circuit configuration in a real machine and rendered queue ordering remain unverified live. Earlier release evidence applies only to its named version.

## Returned-tool settlement for 0.1.0-beta.6 — 2026-09-12

The suite now has 71 checks. Seven new state-machine tests exercise quiet waits, late updates, bounded recovery, unknown-item refusal, fixed deadlines and latency bounds. Three new Forge/NEI fixtures cover real input versus mirror/storage/result slot boundaries, preserving tool damage/NBT, metadata-selected tool identity and snapshot changes. The [returned-tools plan](returned-tools-plan.md) explains the installed backpack's synchronization paths, deferred output verification and remaining acceptance checks.

No computer use or live crafting was performed. The reported LV Cutting Machine chain with files/screwdrivers, actual backpack synchronization and transfers, and multiplayer latency remain unverified live. Automated state-machine and slot-mapping results are not server acknowledgments or proof of the reported gameplay flow. Running profiles receive a disabled staged update; closed profiles may be updated normally.

## Remembered navigation and current crafting grid for 0.1.0-beta.5 — 2026-09-12

The suite now has 61 checks, adding navigation persistence/fallback and identity tests, plus container-selection and station-grid fixtures. The Tinkers' fixtures cover the three chest-dependent grid offsets in installed TConstruct 1.13.57-GTNH, distinguish attached storage from occupied crafting inputs/results, limit cleanup to the nine matrix slots, and reject closed container references. These fixtures load Minecraft and NEI classes without opening a game window or operating native input.

The user stopped computer use while playing Minecraft. New F10/Close, restart recovery and Tinkers' station transfers have **not** been tested live. The [implementation and validation plan](remember-position-plan.md) records the exact scope and pending gameplay checks. Earlier beta.4 gameplay results below apply to that version. The running production client and its active mod JAR remain untouched during preparation.

## Final gameplay and in-game help for 0.1.0-beta.4 — 2026-09-12

[Published beta.4](https://github.com/benbernard/gtnh-machine-worklist/releases/tag/0.1.0-beta.4) passed [tagged CI](https://github.com/benbernard/gtnh-machine-worklist/actions/runs/34676641666). All three platform JARs, the local build and the installed test-instance JAR match: 87,955 bytes, SHA-256 `1271b358903a94bb672cc553328bcff8cf7bf3710eaa643f8f77dd6d634f0be5`. Every executable entry matches the final gameplay candidate after normalizing only version metadata. The exact release also passed startup, disposable-world loading, saved-plan reopening and NEI recipe navigation.

All 50 automated tests passed locally and on Windows, Ubuntu and macOS. This pass found and fixed external-stock accounting during chains, brief backpack synchronization states, stale-container Back navigation and overlapping wide-layout controls. A regression test first reproduced the stock defect and now passes, including persistence and save-failure rollback.

Live Windows GTNH 2.8.4 checks exercised single batches and multi-recipe chains through the player 2×2 grid, placed crafting table and handheld backpack; full-inventory refusal/recovery; held-cursor and occupied-grid preservation; exact/half/clear stock and restart persistence; filters and machine-operation explanations; the eight-table example; NEI recipe navigation; and disabling/re-enabling NEI autocrafting through its documented menu. Six in-game help topics cover setup, queue interpretation, F/G scope, stock, blockers and controls, with readable small-window text and visible scroll ranges.

The [final gameplay audit](final-gameplay-audit.md) records the three candidates, failures and fixes, screenshots, exact saved counts and remaining acceptance scope. Both saved inventories matched expected quantities after normal exits. Original test inventories, bookmarks, progress and settings were restored and verified. Multiplayer crafting, returned-tool recipes, cancellation/death mid-chain, custom NEI group creation from scratch and native Linux/macOS gameplay remain unverified live; this is a beta release.

## Recipe chains for 0.1.0-beta.3 — 2026-09-11

All 47 automated checks and the local build passed. Live player-grid tests exercised log → plank → stick chains through the actual G action, both from a selected downstream recipe and from the group queue. Existing outputs reduced later requests, exhausted raw materials produced a partial-progress message, and supplying the missing logs allowed the chain to resume to exactly 200 sticks. F still performed exactly one batch. Both saved inventories matched expected consumption and outputs, with unrelated items unchanged.

See the [chain implementation plan and evidence](chained-crafting-plan.md) for the tested candidate checksum, per-request results and exact coverage limits. Backpack chains, returned tools, cancellation mid-chain and multiplayer remain unverified in live beta.3 gameplay. Earlier speed and beta-readiness evidence below applies to the named prior revisions.

## Faster crafting for 0.1.0-beta.2 — 2026-09-11

The current source uses NEI bulk transfers, with readiness/output checks between calls and short client-tick bursts. All 38 automated tests and packaging passed locally. Through the real player-inventory worklist, 64/256/349 batches completed in 30.5/113.2/156.6 ms; the one-batch F action remained exact. Both saved inventories matched all expected outputs and consumed inputs. The original test inventory, bookmarks and published beta JAR were restored afterward.

These are instrumented singleplayer session timings, including scheduling and Worklist checks, excluding explicit server acknowledgment. The built JAR contains no instrumentation. See [the analysis, implementation plan and validation details](fast-crafting-plan.md) for the exact gameplay-tested candidate hash, original screenshots, measurement boundaries and remaining backpack/multiplayer/cancellation acceptance scope. Release artifacts and CI results are attached to [0.1.0-beta.2](https://github.com/benbernard/gtnh-machine-worklist/releases/tag/0.1.0-beta.2). The earlier release evidence below describes beta.1.

## Beta readiness pass — 2026-09-11

### Published artifact and final smoke check

[0.1.0-beta.1](https://github.com/benbernard/gtnh-machine-worklist/releases/tag/0.1.0-beta.1) is published from `e127cdbde62e054db24779ba3edc1ef94803b42d`. [Tagged CI](https://github.com/benbernard/gtnh-machine-worklist/actions/runs/34662896448) passed on all three platforms. The three downloaded production JARs and the locally packaged gameplay-tested JAR match exactly: 71,927 bytes, SHA-256 `24dcb0a0711b8311134aadb525651c27d8df614b975d7e242cfd4b20421dc184`.

The exact release JAR started and reopened the disposable world. Eight saved pistons remained recorded after the full restart; previously crafted tables and planks were still present. One stick batch completed 1/1, reducing the bulk preview from six to five batches; bulk then completed 5/5. Pressing F afterward explained the precise two-plank shortage. [Final bulk result](evidence/beta-release-bulk-result.png).

Mouse-wheel selection plus Enter opened the Steam Oven group. A waiting assembler explicitly named six missing steel casings and a reusable configuration-6 programmed circuit, with readable text at the small viewport. [Machine blocker capture](evidence/beta-machine-blockers.png). These checks supplement the earlier pass below; unverified cases remain listed explicitly.

The updated public guide was observed after the Gitea deployment. Desktop/390px layouts, navigation, keyboard skip-to-download and all image assets were checked. Chrome's automation blocked the separate plain-text checksum and health URLs (`ERR_BLOCKED_BY_CLIENT`); those browser checks are not claimed as passing. A subsequent HTTP artifact check downloaded the public JAR and matched the installed beta and all three CI artifacts to the SHA-256 above; `/healthz` returned `machineworklist-site ok`, and the checksum file matched. This was an artifact/deployment check, separate from computer-use gameplay. CopyParty remained unauthenticated, so release evidence is published in this repository and the guide.

### Recovered final compatibility checks

The audit was interrupted after these checks and before recording them here. Recovery reviewed the original tool actions and screenshots, including the selected recipe before each transfer, rather than relying only on the session's narrative. All used the exact beta.1 JAR identified above.

- Handheld Adventure Backpack: one plank batch followed by five bulk batches converted its six stored logs into twelve planks. All six flint and ten unrelated cobblestone remained in storage, and the nine crafting positions were empty. [Original F2 result](evidence/beta-backpack-bulk.png).
- The selected Oak Fence recipe filled all nine crafting slots: six sticks and three planks per fence. From the backpack, one batch consumed those quantities, with unrelated storage preserved and the crafting area empty afterward. [Original F2 result](evidence/beta-backpack-three-column.png).
- The same ready fence recipe was refused from the player's 2x2 grid, with a visible instruction to open a 3x3 crafting table or supported backpack. [Original F2 blocker](evidence/beta-two-by-two-blocker.png).
- Opening the recipe in NEI closed the original backpack container. The worklist then explained that it must be reopened before crafting; a stale container was not used.
- A placed vanilla crafting table also completed one batch of the same full nine-slot fence recipe. The source-session screenshots show the selected fence recipe and the completed 1/1 result. This closes the earlier three-column transfer gap; it does not establish every backpack variant.
- During recovery, clicking the readable upstream Oak Planks dependency opened its recipe and missing-log explanation. A normal save/exit and restart restored the readable 854x480 client viewport after fullscreen testing had left the window's rendering scale mismatched. Fullscreen transitions remain an environment limitation, not a passed compatibility check.

All new interactive checks below were performed through computer use in the separate **Crafting Helper Test** Prism instance and disposable **New World**. Builds/package generation used Gradle; the repository's existing CI runs its automated suite on pushes. No production world or server inventory was changed.

- Feature commit `61bd9a8` passed [Windows, Ubuntu and macOS CI](https://github.com/benbernard/gtnh-machine-worklist/actions/runs/34661029188). The suite now contains 33 checks, including bulk output yield, shared capacity, NBT identity, unstackable outputs and large counts. The final beta also reserves space for returned tools/containers.
- Installed the normal JAR through Prism's Mods panel after disabling the old version. Startup and disposable-world loading passed.
- The new named picker, first-run help and eight-table example opened in the small 854×480 game viewport. A crafting-only plan selected Crafting automatically. Existing tables reduced the example's remaining quantity.
- With three tables and 16 flint/16 logs, **F** crafted exactly one table. Inventory became four tables, 14 flint and 14 logs, with an empty cursor/grid. [Original F2 capture](evidence/beta-one-batch.png).
- **G** then previewed and crafted the four remaining table batches, despite enough ingredients for seven. Inventory became eight tables, six flint and six logs. The queue reported no work remaining. [Original F2 capture](evidence/beta-bulk-remaining.png).
- Against an existing piston chain, six remaining logs supplied six batches yielding twelve planks. Bulk crafting completed 6/6, then disabled further crafting and explained that one more log was required for one batch. **B** opened the complete status in a separate readable screen.
- Guard build based on `61bd9a8` (SHA-256 `aec9ae674c848321458a36a73d5213f7c5af76a8d32084e6fbf4d0af72cfa072`) kept the inventory open when F10 was pressed with logs on the cursor. It explained where to place them. With logs in the 2×2 grid, it instead asked to empty the grid/result. Moving the logs back cleared the explanation and allowed opening. [Original F2 capture](evidence/beta-occupied-grid.png).
- Available-stock editing rejected `-1` without changing the recorded zero. **H** saved eight of sixteen remaining pistons, with Recorded 8 / Inventory 0 / Credited 8 and adjacent save feedback. Tab visibly focused Back. Clicking Clear record restored zero and sixteen remaining. Saving eight again prepared the restart check.
- Enter, F, G, B, C, H, Tab and Escape were exercised. The Windows automation did not reliably deliver extended arrow/Delete keys to Minecraft; those shortcuts are implemented but are not counted as live passes.
- The local HTML guide was inspected through the connected Chrome extension at a 390px phone viewport. The controls list stacked without horizontal overflow, navigation anchors worked, and the accessibility tree exposed the semantic definition list.

The GUI-container entry guard fixes a subtle item-preservation issue: Minecraft closes and clears the old crafting GUI when another screen is displayed. The guard now explains an occupied cursor/grid over that original GUI instead of opening a replacement screen first.

### Recovery-session full-inventory check

The recovery pass independently tested the exact installed beta.1 through Computer Use. The eight-table example had seven tables, six flint and sixteen logs, with all 36 player slots occupied (27 temporary stacks of sixteen buckets plus the existing hotbar). The empty cursor and 2x2 grid isolated output capacity from the other guards. Both F and G refused the ready recipe and opened **Why crafting is unavailable**, explaining: **Player inventory is full. Free a slot for crafting transfers and returned tools.** [Blocker](evidence/beta-full-inventory-blocker.png) · [Unchanged inventory after both attempts](evidence/beta-full-inventory-preserved.png).

The buckets were removed, preserving the original items. Reopening the same example enabled both actions and previewed one remaining batch. F completed 1/1: tables increased from seven to eight, flint decreased from six to four, and logs from sixteen to fourteen, with an empty grid. [Original F2 recovery result](evidence/beta-capacity-recovery.png). This establishes refusal, item preservation and recovery after freeing space; partially full capacity and returned-tool recipes remain separate live acceptance cases.

### Remaining beta acceptance coverage

The following are not claimed as newly verified: partial output-capacity limits in gameplay; returned-tool crafting; worn/placed backpack variants; cancellation mid-request; death during crafting; multiplayer transfers/persistence; and Linux/macOS rendered gameplay. The NEI-disabled guard and the entire custom-group creation walkthrough still require a dependable live input pass; the included example path passed. Handheld backpack bulk crafting, true three-column transfers and the full-inventory guard passed above. Earlier read-only multiplayer results below remain historical evidence. Complex fluids, chance outputs and cycles have synthetic coverage, not exhaustive live pack coverage. Screen-reader operation of the native Minecraft controls has not been established.

The release is a **beta**, with these boundaries visible to users. The final release entry identifies its version and downloadable artifact; historical build hashes below refer only to the checks described beside them.

## Automated checks — 2026-09-05

GitHub Actions [run 34006808760](https://github.com/benbernard/gtnh-machine-worklist/actions/runs/34006808760), commit `f5b1e4b79b3169541ddaf3ca6c270a316e4c30c1`: downloaded reports independently confirm **29 tests, zero failures and zero skips** on Windows, Ubuntu and macOS. All three production JARs have SHA-256 `e9f80be678ecf94634ddbc0bff6d937cd1f4669a839a98b9fcd59961d5937e53`.

The tests cover finite global stock allocation, overlapping ingredient alternatives, owned intermediate/finished items, shared branches and batch surplus, multiple outputs, fluid containers and mB, reusable molds/circuits with configuration, cycles, repeated calculations and an 80-stage chain. Integration fixtures run the pinned NEI 2.8.44-GTNH calculator in a Forge classloader. Manual-completion cases cover exact quantities, upstream reduction, inventory overlap, rounding, clearing and persisted reload. Three backpack layout/overlay tests cover its 48 storage slots, nine crafting positions and cleanup/supply boundaries; live transfer evidence is recorded below.

A local Windows/JDK 25 `spotlessApply build` also passed all 29 tests after the backpack cleanup fix. `git diff --check` passed.

## Live GTNH 2.8.4 checks

Checks use the separate Prism test instance, disposable **New World**, and a read-only inventory/worklist check on the authorized **EMBU** server. No production world files or multiplayer inventory items were modified.

- Startup with the mod and F10 import of NEI group 16 passed.
- With no materials, the Steam Oven chain showed 16 assembler, 164 steel bending and 32 wrought-iron bending runs.
- With CI build `8b60fda`, adding 64 steel plates reduced steel bending to 100. Adding 64 steel ingots left readiness at zero until a configuration-1 programmed circuit was present; then exactly 64 steel bending runs became ready and sorted first.
- Recipe details showed full batch inputs and the reusable circuit. Open NEI recipe reached the bending recipe; Escape returned to the worklist.
- Client-command opening passed after opening inventory once to load bookmarks.
- With CI build `316542f`, entering exactly 8 completed Steam Ovens and saving with Enter reduced the queue to 8 assembler, 82 steel bending and 16 wrought-iron bending runs. Original F2 screenshots are on the [website](https://gtnh-mod.crabanddog.com/#screenshots).
- With CI build `0ec6d40`, the saved 8-oven completion survived restart. Machines showed 3 steps, Crafting 13 and All 16. The Crafting view included 8 Steam Ovens in 2 batches.
- Half remaining changed the completed total from 8 to 12, then to 16, rounding the final half to a whole batch. The missing pane became empty. Clear this entry reset completion to zero and restored the outstanding external inputs.
- The missing-input pane showed reusable circuits separately by configuration and scrolled independently. Ready only produced an empty queue while the overall missing-input pane stayed populated.

- With the keyboard-navigation build based on `bf33443` (SHA-256 `7269349d51e8a307d6ecddea309eed5ef198c259b2012eeeff4638f915ee412c`), `/machineworklist 19`, key 2 and Enter opened the resolved crafting-table recipe: 8 runs remaining, 4 ready, starting with 8 flint and 8 logs in player inventory. Pressing F returned to the 2x2 inventory grid and produced exactly one table, leaving 6 flint and 6 logs with an empty grid. [Original F2 evidence](evidence/player-crafting-transfer.png). Backpack storage was closed and not counted.

## Issues found during verification

- Missing-item tooltips were drawn before subsequent rows, allowing rows to cover them. Moved tooltip rendering after the pane and buttons.
- World waypoint labels obscured the completion editor. Applied the worklist's solid dark background and render-state setup to the editor.
- The initial hand-authored crafting-table test fixture used the vanilla four-plank recipe. GTNH's actual shaped recipe uses two flint and two logs. The invalid fixture produced Recipe unavailable; this is not evidence of a working crafting transfer. The corrected fixture also uses NEI column-major shaped-ingredient order and resolves successfully after restarting NEI.
- Native automation sometimes moves the displayed pointer without updating Minecraft's internal mouse position. Drag gestures delivered movement successfully. Unchanged screens after simple clicks are not counted as passing checks.

- Opening through `/machineworklist` constructed an uninitialized inventory GUI, while NEI ingredient checks require its Minecraft reference. Initialized the parent before creating the worklist; the local build and all 28 tests pass. A real player-grid transfer subsequently passed using the keyboard-enabled build.
- A command-given Adventure Backpack without NBT crashed its own `InventoryBackpack.saveToNBT` during an ordinary inventory click, before opening the worklist. The disposable test fixture was backed up and initialized with backpack NBT. This crash does not establish either success or failure of worklist transfer compatibility.

- A real backpack transfer initially produced one output but NEI swept all adjacent storage into player inventory during grid cleanup. Added a backpack-specific NEI overlay that restricts cleanup to the nine visible crafting positions, excludes hidden mirrors and utility slots as supply, and rejects ingredients mapped outside the grid. A Forge-classloader regression test checks these boundaries; the suite now has 29 tests. The corrected live transfer passed as described below.

## Final transfer and multiplayer checks

- The corrected handheld Adventure Backpack transfer used the local build of the `f5b1e4b` source, SHA-256 `5f7d25012fa15b96299f0cade888f9fd058c3e9f6389c15509597992cc5c8307`. Player inventory had two crafting tables and no flint/logs; backpack storage held 8 flint, 8 logs and 10 cobblestone. An eight-table group correctly showed six remaining and four ready, rather than double-counting mirrored storage.
- F10 opened the sole crafting group from the actual backpack GUI. Selecting Crafting, Enter, then F produced one table and returned to the backpack. Storage retained 6 flint, 6 logs and all 10 cobblestone; player tables increased to three and the crafting grid was empty. Reopening showed five remaining, three ready, and four flint/four logs missing. Original F2 captures: [before](evidence/backpack-before.png), [after](evidence/backpack-after.png).
- The completion editor rendered clearly at the small test window size: [original F2 capture](evidence/completion-small-window.png). Its background fix is visually verified. Tooltip layering is improved; exhaustive edge-of-window tooltip positioning is not verified.
- The exact final CI JAR above connected to the saved EMBU server without installing a server counterpart. `/machineworklist 16` imported its group. Machines showed three operations, Crafting twelve and All fifteen against the real inventory; overall missing inputs opened, and Escape returned to the unchanged inventory. No crafting or completion records were submitted on the server. The test client was closed afterward.

## Outstanding acceptance checks from the earlier development pass

- The earlier three-column gap is closed by the beta fence transfers above in both a handheld backpack and a placed crafting table.
- Occupied grid/cursor preservation and full-inventory refusal/recovery are checked above. Worn/placed backpack variants remain open; handheld storage accounting and cleanup also passed on beta.1.
- Check tooltip placement at window edges and broader screen sizes.
- Exercise death handling while the worklist is open on the latest build.
- Validate larger actual GTNH groups, fluids, chance outputs and unavailable handlers beyond synthetic fixtures.
- Verify a crafting transfer and completion persistence on multiplayer; the EMBU connection and read-only worklist check passed.
- Rendered gameplay has only been exercised on Windows. Linux/macOS CI verifies compilation, packaging and automated calculations, not native gameplay.

The earlier development download was the `f5b1e4b` CI JAR identified above. Compilation and synthetic integration tests do not establish full gameplay compatibility; use the current release and its coverage notes.
