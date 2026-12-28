# Worklist display link v1

[Setup and controls](../README.md#second-display) · [Gameplay, performance and screenshots](validation.md#second-display)

## Why this runs in Minecraft Sync

The existing Windows x64 and Apple Silicon helper already owns the tray,
Prism hooks, updates and compatible mod version. The display runs inside its tray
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
ignored in v1. Lines use UTF-8, LF and at most 4 MiB including LF. Data is
compact JSON after an operation and one space. The app never sends game actions.

| Operation | Body and meaning |
| --- | --- |
| `live` | Complete state. Booleans `joined`, `gui`. While joined, integer feet coordinates `x y z`, `dimension`, `dimensionName`, cardinal `facing`, `block sky combined` in 0–15. Optional `waila` and `tooltip` subjects. Missing WAILA means no visible target. Last tooltip persists until replaced or the world changes. |
| `control` | A JSON string selected by a Left Alt chord. `worklist` and `calculator` select pages. The calculator accepts single digits, `.`, `+`, `-`, `*`, `/`, `(`, `)`, `=`, `erase` or `clear`. No raw typing. Uses the bounded history queue in order. |
| `history` | A one-run recipe snapshot or the JSON string `"older"`, `"newer"` or `"newest"`. Ignored by older receivers. |
| `worklist` | Last Worklist detail opened in this world, independent of the pin. An empty object clears it. Older receivers acknowledge and ignore it. |
| `pin` | One subject, structured snapshot or JSON string `"clear"`. A new pin replaces the previous one. Clear is also local to the app. Disconnect and world exit return the app to idle. |
| `icon` | JSON array of key and base64 pixels. Exactly 48 × 48 straight RGBA bytes, bottom row first. An icon may arrive after its text or be absent. |
| `ping` | No space or body. Sent after two seconds without a live change. The app times out after six seconds without input. |

A subject has `lines` and optionally `key` and `item`. A detail has `name`
and `tooltip` lines. Keep Minecraft § formatting. NEI spacing and non-text
control tokens are removed. WAILA cells become text separated by spaces,
hearts become glyphs and custom graphic commands are omitted.

A snapshot includes `kind`, `title`, optional `tab`, `lines`, and `items` mapping
a registry name, metadata and optional tag fingerprint to a detail. Each row
references a `key` with integer `amount`, `fluid` (millibuckets), `reusable`,
`chance` in ten-thousandths and optional `circuit`. Rows can repeat without
repeating item details or pixels.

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

The client captures detail on selection or recalculation while open. It
retains one detached snapshot across screen changes, replays it when the
receiver reconnects and discards it on world change. Up to 512 selection
stacks stay on the client thread for icon replay after reconnect. A pointer crossing a
row never replaces the selection. The worker compares references before
serializing, so moving and looking around do not resend the plan.

### Quantities and calculator

In GTNH 2.8.4 the Forge fluid amount in mB is also the GregTech litre count.
The installed gregtech-5.09.51.482 `MetaGeneratedItem01.setAllFluidContainerStats`
assigns 32,000 to `Large_Fluid_Cell_Aluminium` (Large Aluminium Fluid Cell).
The game can supply its rendered icon as `worklist:aluminium_cell` on joining.
The display divides litres by 32,000 with integer remainder, with no conversion
to SI millilitres. For example, 100,000 L is three cells plus 4,000 L.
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
rendered conditions. History never needs a group's stock, location or queue.

Sync keeps 32 recent recipes in the user's local `.machineworklist` folder.
Only recipe data and available icons are persisted. Adjacent identical
recipes share one entry. Browsing older entries holds the selection as new
ones arrive, stopping at the oldest retained entry if it ages out. The newest
position resumes following. Left Alt with Right, Left or Home sends older,
newer or newest from Minecraft without focusing the panel.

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
private framebuffer, one at most per frame, a 512-entry pending limit, a
single outgoing slot and a 1,024-key cache. Icon rendering stops on a render
exception. Neither the game framebuffer nor a desktop screenshot is transmitted.
