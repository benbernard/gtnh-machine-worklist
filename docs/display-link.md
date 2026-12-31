# Sidecar display link v1

[Setup and controls](../README.md#second-display) · [Gameplay, performance and screenshots](validation.md#second-display)

## Why this runs in Minecraft Sync

The existing Windows x64 and Apple Silicon helper already owns the tray,
Prism hooks, updates and compatible mod version. Sidecar runs inside its tray
process. A standalone application would need another install, login entry,
updater and two more native releases. Both builds already include Pillow. It
lays out the text at the monitor's backing resolution and repaints on changes.
Win32 and AppKit own placement and activation. Only the small item icons come
from the game's renderer. One replaceable pin leaves room for readable text,
large touch targets and a swipeable recipe history. WAILA and hover subjects remain available for pinning.

Corsair describes [custom HTML, CSS and JavaScript widgets](https://www.corsair.com/us/en/explorer/diy-builder/accessories/how-to-create-a-custom-widget-for-the-xeneon-edge/)
and [iFrame views](https://www.corsair.com/us/en/explorer/gamer/monitors/things-you-can-do-in-icue-with-the-xeneon-edge/).
Embedding depends on the page allowing framing. These interfaces give us no
guarantee about focus or pointer promotion during fullscreen play. A browser
would add a second rendering runtime, an HTTP surface for game data and a
Windows-only widget setup. Use the Edge as an extended desktop on both systems.

## Discovery and lifetime

The tray listens on an ephemeral TCP port on IPv4 **127.0.0.1** and atomically
publishes one UTF-8 line in the current user's `.machineworklist/display`
under the home directory. Fields are space-delimited.

```text
1 PORT TOKEN
```

The token is 24 random bytes encoded as hex and changes at each launch. The mod
uses a daemon to read the file. There is no lookup on the network, fallback
address, server mod, server packet or connection attempt when the file is
absent. A stale file after a crash is harmless. The mod checks again after two
seconds when absent, and backs off from 250 ms to four seconds after failures.
The listener stays available between games. One game streams at a time.
The token separates local clients. It does not isolate processes running as
the same user. Do not share the endpoint file.

The first line from the mod is `1 TOKEN`. For the greeting and every following
line the app replies `ok` plus LF. Close on an unsupported greeting, invalid
frame or timeout. Both sides ignore files or greetings for other major versions
before exchanging game state. Additive fields and unknown operations may be
ignored in v1. Lines use UTF-8, LF and at most 4 MiB including LF. The game
never sends a longer line: an over-long group page goes as an empty one, and an
over-long pin, history page, picture or live frame is left out and logged once.
After an `Error` on the link thread, such as no memory for a page, the game
stays away for 30 seconds, then twice as long each time up to five minutes
while the same Error returns. Data is
compact JSON after an operation and one space. The app never sends game actions.

| Operation | Body and meaning |
| --- | --- |
| `live` | Complete state. Booleans `joined`, `gui`. While joined, `dimension`, `dimensionName`, cardinal `facing`, `block sky combined` in 0–15, `armor` and, from beta.34 with Baubles installed, `baubles`. Optional `waila` and `tooltip` subjects. Missing WAILA means no visible target. Last tooltip persists until replaced or the world changes. Coordinates were sent as `x y z` until beta.30. |
| `control` | A JSON string selected by a Left Alt chord. `worklist` returns to Worklist and `calculator` toggles the calculator. `view` flips recipes between the machine picture and text and comes from its own key (Insert by default). The calculator accepts single digits, `.`, `+`, `-`, `*`, `/`, `(`, `)`, `=`, `erase` or `clear`. No raw typing. Uses the bounded history queue in order. |
| `history` | A one-run recipe snapshot or the JSON string `"older"`, `"newer"` or `"newest"`. Ignored by older receivers. |
| `worklist` | Last Worklist detail opened in this world, independent of the pin. An empty object clears it. Older receivers acknowledge and ignore it. |
| `pin` | One subject, structured snapshot or JSON string `"clear"`. A new pin replaces the previous one. Clear is also local to the app. Disconnect and world exit return the app to idle. |
| `picture` | JSON array of an identifier and a base64 PNG: the NEI drawing of one recipe. Sent before the first snapshot whose `picture.id` names it, and again only once the receiver may have dropped it. Older receivers acknowledge and ignore it. |
| `icon` | JSON array of key and base64 pixels. Exactly 48 × 48 straight RGBA bytes, bottom row first. An icon may arrive after its text or be absent. |
| `ping` | No space or body. Sent after two seconds without a live change. The app times out after six seconds without input. |

From beta.39, optional `live.research` contains `key`, `complete`, `radius` and `cells` while a research note is open. Each cell has axial integers `q,r`, an `aspect` tag (empty for a free space) and `fixed` for original anchors. Missing coordinates inside max(|q|, |r|, |q+r|) ≤ radius are void. Optional `components` maps installed aspect tags to component tags and `points` gives pool plus table counts. Replace the whole snapshot on each live frame and clear on absence or disconnect. The companion can submit the puzzle without its key to Minecraft Sync for solving.

A subject has `lines` and optionally `key` and `item`. A detail has `name`
and `tooltip` lines. Keep Minecraft § formatting. NEI spacing and non-text
control tokens are removed. WAILA cells become text separated by spaces,
hearts become glyphs and custom graphic commands are omitted.

A snapshot includes `kind`, `title`, optional `tab`, `lines`, and `items` mapping
a registry name, metadata and optional tag fingerprint to a detail. Each row
references a `key` with integer `amount`, `fluid` (millibuckets), `reusable`,
`chance` in ten-thousandths and optional `circuit`. Rows can repeat without
repeating item details or pixels. An item that fills several output slots
with a chance has the mean of its slots as `chance`, which gives the right
total, and `each`: ten-thousandths of one item that a run gives on average.
The display then writes "3.88 per run" in place of a percentage. A tool the
plan keeps has the amount one run holds, on a page of totals too.

From beta.34 a fluid's `key` names the fluid alone: the registry name, metadata
and tag fingerprint of GregTech's fluid display item with its amount set to
zero. Its icon has no number in it and its tooltip has no amount line, so every
amount of one fluid is one entry in `items` and one `icon` message. The amount
is in the row, and a receiver must show it there. Before beta.34 each amount
had its own key and icon. A filled cell is an item and keeps its contents in
its key. A page saved by an older game keeps its old keys and icons.

* `queue` carries the filtered tab's complete `operations` with `machine`,
  `runs`, `ready`, `available` and `outputs`, plus whole-group `missing`.
* `missing` carries just the group's shortages. `recipe` carries the selected
  operation's runs, ready count, `inputs`, `outputs`, shortages and notes.
* `nei` has one-based `index`, handler `total`, recipe text and slot lists.
  NEI's result is the output, with other stacks as additional inputs. Handlers without
  a single result use the other stacks as outputs, just like NEIRecipeWidget.
  GregTech's extra slot fields supply chance, real amount and consumption.
* `chain` is a tooltip with optional `subject` and named item `groups` containing
  `label` and `rows`. These come from NEI's custom icon rows.

A `worklist` message extends `recipe` with the group's unfiltered `operations`
and `overall` shortages using the same item dictionary. The separate `missing`
rows are this step's external shortages. Input and output amounts already
cover the remaining runs. `ready` is input readiness, including any planned
stock. `available` says the handler resolves in NEI. `upstream` names linked
recipes. Optional `stock` identifies attached or saved storage. `power`
repeats the nominal tier, EU/t, amperage and seconds line when supported.
For `crafting`, `batches` and `blockers` describe the current crafting grid.

From beta.32 a `worklist` message also carries `selection`, the number of
recipes the player has chosen in this visit by click, Enter or an upstream
row. A recipe restored when the group opens does not count. The display shows
the group list for a new `groupVisit` and switches to the recipe when
`selection` changes within a visit. Leaving the recipe for the queue, by the
Back button or Esc, sends the queue page at once with the same `selection`,
and the display returns to the list. A message without `selection` keeps the
list in view, as before.

After a reconnect the game replays the page it last sent, with the same
`groupVisit` and `selection`. From beta.34 the display takes the first page of
a visit it has not seen as follows: `selection` above zero with `outputs` is a
recipe the player chose, so the display opens it. Zero, or a queue page, is
the list. No field was added for this. A recipe opened on the display itself
is not in the page and is not restored.

The display returns to the group list with the opened entry where it was. It
finds the entry by its `id`, or by `recipeId` for one chosen in the game.

Each of the first 64 `operations` has an `id`, a name-based UUID of the NEI
recipe id that is the same in every snapshot, and `recipe`: that operation's
own `recipe` page with `runs`, `ready`, `available`, `crafting`, `inputs`,
`outputs`, `missing`, `lines`, `power`, `upstream` and, once drawn, `picture`.
Its items are described in the message's one `items` dictionary. `recipeId`
names the operation the message itself describes. The display opens an
operation's page when its list entry is tapped and keeps it across stock
refreshes by `id`. Nothing is sent to the game. An operation without `recipe`
keeps its item tooltip instead.

The selected recipe's picture is drawn with the page. A picture the display
already holds on this connection is attached at once. The others are drawn on
the client thread one every second tick after the page is published, into a
private copy of the page. From beta.34 a picture that took long is followed
by a longer pause: one tick without a picture for every 5 ms it took, one at
the least and 20 (a second) at the most. A handler's first picture in a game
session also measures the handler's page, which is one call into NEI and
cannot be split, so that one tick stays long; the next picture no longer
lands two ticks behind it. The finished copy replaces the page in one step,
so a published page is never changed. After a reconnect the same pass sends the
pictures again. The link holds six waiting pictures; one it dropped because
the display was not reading is drawn once more before the finished copy is
sent. Icons for the other recipes' items wait behind the icons of the page
itself, a hovered stack, the history and the cell, so those are never held
up by a large group. The replay after a reconnect keeps that order. From
beta.34, when another page is finished, the icons still waiting for the last
page that the new one does not use go behind every icon of the new page,
those of its listed recipes too. A hovered stack, the cell and the history
keep their place. If more than 512 would then wait at the back, the rest of
the last page's are dropped and asked for again when that page returns.

From beta.34 a `worklist` page is put together over several ticks when it
needs them. The work is cut into pieces in the order a whole build does it:
the entry of one listed recipe, eight of the group's shortages, one listed
recipe's own page. The chosen recipe and its picture are one piece, done in
the first tick. A tick does one piece at the least and goes on for up to
3 ms. The page is published whole, once the last piece is done. Nothing
partial is sent, and a reconnect in between replays the page and icons the
display had. A stock change or another choice while a page is under way
starts the page again from the new state.

A recalculation of the view already shown, which is what a stock change
causes, keeps what NEI answered for the last page of that view: each item's
tooltip (by item, stack count and handler page), and each recipe's
identifier, power line, chances and untracked products. Amounts, readiness,
shortages, notes and the order of everything are worked out again by the
same code, so the page equals one built from nothing; a test compares the two
field by field. Choosing another recipe, returning to the list or reopening
the group asks NEI everything again. The sender does not repeat a `worklist`
line equal to the last one it sent on the connection, so a stock change that
alters nothing on the page sends nothing. There is no new or changed field.

The client captures detail on selection or recalculation while open. It
retains one detached snapshot across screen changes, replays it when the
receiver reconnects and discards it on world change. The link counts its
connections, so a drop and a reconnect that both fall between two client
ticks are replayed like any other. Up to 512 selection
stacks stay on the client thread for icon replay after reconnect. A pointer crossing a
row never replaces the selection. The worker compares references before
serializing, so moving and looking around do not resend the plan.

### Machine pictures

A `recipe`, `worklist` or `nei` snapshot may carry `picture`: `id`, the size
`w` and `h` in GUI pixels, the integer `scale` of the PNG and `slots`. Each
slot has `x`, `y`, `w`, `h` in GUI pixels from the picture's top left, `output`
and a `row` for one run of that slot. The display maps a tap through these
rectangles to the same item and fluid details as a text row. A snapshot
without `picture` is shown as text.

The client draws the picture with NEI's own `NEIRecipeWidget`, the class its
bookmark tooltip uses, inside NEI's recipe frame with the handler name as a
title. Every handler therefore looks as it does in NEI, including GregTech's
tier, power and duration lines. GregTech writes some of those lines wider than
its page, and NEI lets them run past the edge. One extra drawing at one pixel
per GUI pixel measures how far, up to 96 GUI pixels, and the frame is widened
to hold them. It renders once into an offscreen framebuffer
at three pixels per GUI pixel, so the 176-pixel NEI layout is 528 display
pixels wide: one to one on a 2560 × 720 Edge, where four would not fit the
pane's height. Rebuilding the layout in Sync was rejected because it would
need every mod's backgrounds, slot positions and text rules again.

Drawing happens on the client thread when a snapshot is captured, only for a
recipe the receiver may not hold. Later snapshots of the same recipe reuse
the identifier. From beta.32 the two sides agree on what is held. Sync keeps
every picture one of its pages names (history, the Worklist page with its
listed recipes, the pin) and the newest 320 of the others. The game
remembers the newest 256 it sent and lets a listed recipe name any of them.
Sync before beta.32 kept at least the newest 30 of the others, so a page's
own picture is sent again unless it is among the newest 24. Before beta.32
the game remembered 256 against a store of 64, and a recipe reopened after
many others could arrive as text. The sender keeps at most six pictures waiting and writes
them ahead of the state they belong to. Identifiers start with a per-launch
value, so a saved history page never matches a later game's picture. A handler
that throws while drawing is recorded by handler class and recipe name, logged
once, and its recipes are sent as text for the rest of the session. OpenGL
attribute and matrix stacks are restored after a failure. Sync stores one PNG
per history page under `pictures-v1` and deletes it with its page.

A Worklist recipe's `outputs` are totals for the remaining runs. They start
with the outputs the group bookmarked and continue with every other stack the
handler produces, each with its `chance`, so a Macerator's chanced dusts are
listed although NEI's chain does not track them.

The display keeps one view for all recipes in the file `view`. In the machine
view the Worklist recipe lists its totals with the picture: beside it when the
pane is at least 330 units wider than the picture, otherwise below. A history
page with the same `picture.id` as the open Worklist recipe lists those totals
too. Any other history page lists one run. A whole
number of display pixels per GUI pixel is used when the pane allows it.

### Quantities and calculator

In GTNH 2.8.4 the Forge fluid amount in mB is also the GregTech litre count.
The installed gregtech-5.09.51.482 `MetaGeneratedItem01.setAllFluidContainerStats`
assigns 32,000 to `Large_Fluid_Cell_Aluminium` (Large Aluminium Fluid Cell).
The display divides litres by the cell with integer remainder, with no
conversion to SI millilitres. For example, 100,000 L is three cells plus 4,000 L.

From beta.32 the cell is the `fluidCellLitres` option, one of the nine sizes
that method assigns: 8,000 (Steel), 32,000 (Aluminium), 64,000 (Stainless
Steel), 128,000 (Titanium), 512,000 (Tungstensteel), 2,048,000 (Chrome),
8,192,000 (Iridium), 32,768,000 (Osmium) and 131,072,000 (Neutronium). Any
other value is replaced by 32,000 in the file. `live` carries it as `cell`
with `litres` and the cell's `name`, and the game supplies the chosen cell's
rendered icon as `worklist:cell`, again when the size changes. Earlier games
sent no `cell` and the icon `worklist:aluminium_cell`; the display then uses
32,000 L and that icon. The game still sends `worklist:aluminium_cell`,
always the Large Aluminium Fluid Cell, for a display from before beta.32,
which counts in 32,000 L whatever the option says. The display accepts a whole number of kilolitres from
1,000 L to 2,000,000,000 L and otherwise uses 32,000 L.

A row under one cell shows its litres and then a quieter note. A total says
its share of one cell, cut off and never rounded up: two decimals under 1%,
one under 10%, none above, and "under 0.01%" below that. One run's amount, in
a history page or a pinned NEI recipe, says how many whole runs one cell
feeds. From one cell up the row shows whole cells, the remainder and the exact
total; where both do not fit on one line the total moves to the next line
whole. Free text keeps plain litres under one cell.
The calculator uses a 64-item stack explicitly, as in the upper bound in
`CraftingAvailability`. Some items stack lower. For a guaranteed positive yield
the target divided by yield rounds up, as in `WorklistPlan`'s remaining-batch
calculation. This is not a prediction for chance outputs.

### Recipe history

Recipe views and navigation commands share a 32-event FIFO. The sender
drains up to four per cycle, dropping the oldest on overflow. The client
records a Worklist detail on entry or selection change. Stock recalculations
only update the plan. A resolved handler provides the same slots as an NEI
pin. With no usable handler the bookmarked factors give per-run amounts.
For NEI the render hook waits until the last widget has drawn and captures
the pointed recipe after 300 ms. Before a selection on a new page the
first visible widget is the default. Gaps after selection do not count.
End also records an explicit NEI pin without waiting.
The optional `power` field holds the nominal machine values alongside any
rendered conditions. A page made without NEI's drawing (a Worklist recipe, a
listed recipe and the history page a Worklist recipe adds) has the same text
once in `lines`. From beta.34 the entries of `lines` after it are what
the recipe asks for besides power, in NEI's own words, such as "Heat Capacity:
1,200 K (Cupronickel)", "Needs Cleanroom" or "PCB Factory Tier: 2". They come
from GregTech's own formatter for that recipe map, by reflection; another
handler has none. The display writes them under the machine line. A receiver
that does not look for them shows them with the other lines. History never needs a group's stock, location or queue.

Sync keeps 32 recent recipes in the user's local `.machineworklist` folder.
Only recipe data and available icons are persisted. Adjacent identical
recipes share one entry. Browsing older entries holds the selection as new
ones arrive, stopping at the oldest retained entry if it ages out. The newest
position resumes following. Left Alt with Right, Left or Home sends older,
newer or newest from Minecraft without focusing the panel.

### Worn armor

`armor` is an array of four entries: helmet, chestplate, leggings, boots. An
empty slot is `null`. A worn piece has `key`, the name of its icon, and usually
`percent`, a whole number from 0 to 100, with `kind` saying what it measures.
A receiver that does not know `armor` ignores it.

| `kind` | Source, in this order | Covers in GTNH 2.8.4 |
| --- | --- | --- |
| `energy` | IndustrialCraft `IElectricItem` with a capacity above zero, read through `ElectricItem.manager` | Nano and quantum suits, batpacks, lappacks, the electric jetpack, night vision goggles, GraviSuite, Advanced Solar helmets, Electro-Magic Tools, Thaumic Boots' electric boots and any GregTech electric item, which answers through the same manager |
| `energy` | CoFH `IEnergyContainerItem` with a capacity above zero | Draconic Evolution armor and Ender IO dark steel armor with an Empowered upgrade |
| `fuel` | Forge `IFluidContainerItem` with a capacity above zero | IndustrialCraft's jetpack and CF pack |
| `durability` | A damageable stack: maximum damage less damage | Vanilla, Thaumcraft, Botania and other ordinary armor |
| `durability` | `showDurabilityBar` with `getDurabilityForDisplay`, for a piece that is not damageable | Armor that draws its own bar for a store with no shared interface |

Charge comes before wear, so an electric piece that also carries a wear bar
reads its EU. A piece with none of these, or one marked `Unbreakable`, has no
`percent`. Only a full store reads 100 and only an empty one reads 0. The two
energy interfaces are found by name, so neither mod is needed.

The icon name is built from the item, its subtype and what the renderer draws:
the texture and tint of each pass and the enchantment glint. Charge and wear
therefore keep one icon, while a dyed or enchanted piece gets its own.

The client reads the four stacks when a slot holds another stack object, which
is how every server update arrives, and otherwise every ten ticks for charge
spent in place. Between readings each tick reuses the same array. The sender
already skips an unchanged `live` line, so armor is sent when a percentage or
a worn piece changes. A piece whose reading throws is sent with its icon alone
and reported once in the log for that item. The icon of a piece is sent again
when it is put on, because the display keeps fewer icons than the game
remembers sending. Adventure Backpack's back slot is not an armor slot and is
not read.

### Carried ammunition

`equipment` is sampled twice a second. Each entry has `key`, `name` and
`count`. Every Tinkers’ Construct ammunition item in the main inventory
has its own entry with a `capacity` when the item provides a refill capacity.
Tinkers’ Construct uses its `IAmmo` interface to read `InfiTool.Ammo` and that
capacity. Vanilla arrows have one entry with the total number across
inventory stacks. Worn ammunition is reported in `baubles` instead. The
display shows a projectile count. If expressed as a percentage for a
Tinkers’ item, it is the count divided by that item’s refill capacity.

### Worn baubles

`baubles` is an array with one entry for each occupied Baubles slot, in slot
order. It is empty with nothing worn and absent when Baubles is not installed.
A receiver that does not know `baubles` ignores it, and a game before beta.34
sends none: the display then shows no baubles.

| Field | Meaning |
| --- | --- |
| `slot` | The slot's index in the Baubles inventory, from 0. Baubles Expanded has 20; up to 32 are read. |
| `type` | The slot's type as Baubles Expanded names it, such as `ring`, `amulet` or `belt`. Absent when Baubles gives none. |
| `key` | The name of the icon, built as for armor. |
| `name` | The item's display name, at most 80 characters. Absent when the item cannot give one. |
| `percent`, `kind` | As for armor, from the same reading in the same order. Items without a measurable level and Tinkers’ ammunition omit these fields. |
| `count`, `capacity` | Remaining projectiles and full refill capacity, from Tinkers’ Construct’s `IAmmo` interface. This includes throwable Tinkers’ weapons. Their entries describe the ammunition available. |
| `age` | Whole minutes since the server last sent this stack to the client. Present only with a level or count, and absent while the reading is known to be current. |

Baubles is found by name through `baubles.api.BaublesApi.getBaubles` and
`baubles.api.expanded.BaubleExpandedSlots.getSlotType`, so the mod is not
needed. Without it the lookup fails once, quietly, and nothing more is done on
any tick. An entry point that throws is reported once and not called again.

**Why a level has an age.** The server sends armor to the client whenever a
worn stack changes. Baubles does not: `PacketSyncBauble` carries a slot at
login and when the slot is set, and nothing carries a change made inside a
worn stack. The GT++ Personal Healing NanoBooster, Personal Cloaking Device
and charge packs spend their charge in `onWornTick` on the server alone, so
the client's copy keeps the charge it had when it arrived. No other packet in
GTNH 2.8.4 carries it, and a client-only mod cannot ask: the request that
opens the Baubles screen is a Baubles packet, which a vanilla client would
never send.

Botania is the exception, for its own items. Whenever mana moves in or out of
a worn mana item it sends that slot again with the same `PacketSyncBauble`, so
the level of a Band of Mana stays current and its age stays at zero. In the
test world that was nearly every tick.

The client does learn the true level at one more moment. The Baubles
inventory screen has an ordinary container whose slots are the client's
bauble inventory, so the server sends every slot when the screen opens and
each changed slot on the tick it changes, as for a chest. Each of these
messages, like the login and slot packets, puts another stack object in the
slot. The mod therefore notes the time whenever a slot holds another stack
object, and sends the minutes since then as `age`. While a container with a
slot of the bauble inventory is open, the level is current and `age` is left
out; it counts from zero again when that screen closes. The slots are watched
on every tick, with no item code, also while no display is connected, so a
display that connects later gets the true age. An item that spends charge on
both sides changes the client's copy in place: its level follows at the next
reading and its age still counts from the server's last message.

One slot's stack is read when that slot holds another stack object. All
are read when the Baubles screen opens or closes, and otherwise every ten
ticks. In single player the
integrated server holds the true stacks in the same process; they are not
read, because that would be code on the server thread or a read across
threads, and it would not help on a remote server.

## Capture boundaries

The bundled Waila 1.8.15 Tooltip.draw hook sees the final plugin columns and
item after visibility checks. NEI 2.8.44-GTNH's GuiContainerManager supplies
the actual hover list after item handlers and cancellation, before page splitting.
For recipe pins, the widget draw selects the first visible recipe, replaced by
one under the pointer. FontRenderer collects text only inside that widget, excluding the item drawing calls. This keeps compact amounts and fluid quantities out of the machine instructions.
Handler-specific graphics without text or item slots cannot be reconstructed.
Tap details use NEI's item tooltip and provider passes for the captured stack.
A provider that depends on a real hovered slot, an unrelated GUI hotkey or
a graphical tooltip extension may only show that part in the game.

Game objects stay on the client thread. The client samples state once per
tick and publishes references to detached data. The sender takes the newest
state and action from separate single-slot mailboxes at most ten times a
second, serializes off-thread and skips unchanged state. New icons use a
private framebuffer, a 512-entry pending limit and a 1,024-key cache. Until
beta.33 one icon was drawn per frame and one sent per round, ten a second.
From beta.34 a frame draws icons until 1 ms is used: always one, eight at the
most. When a frame's icons took longer than that, as every icon does with
software OpenGL, the next are drawn after eight times the excess, and after
100 ms at the latest, which was the pause between any two icons before. Up
to 16 drawn icons wait for the sender, which writes each `icon` line as soon
as it is free, not one in a round. The receiver acknowledges each line as
before and needs no change. Icon rendering stops on a render
exception. Neither the game framebuffer nor a desktop screenshot is transmitted.


### Game screenshots

When the game advertises `live.screenshot: true`, a tray with a pending button
press may answer a live frame or heartbeat with `ok screenshot <32 lowercase hex digits>`.
The game takes the shot on the render thread with Minecraft’s screenshot helper
and saves it in the instance’s screenshots directory. It places one temporary
copy next to the endpoint, named `screenshot-<id>.png`, and sends
`screenshot ["<id>","saved"]`. If the clipboard copy could not be staged but
the original was saved, it reports `file-only`. If capture failed it reports
`failed`. The tray reads the temporary copy before replying and handles the clipboard.
The game removes the temporary copy after the reply or a link failure.
An expired request is discarded. Ordinary replies remain `ok`.
