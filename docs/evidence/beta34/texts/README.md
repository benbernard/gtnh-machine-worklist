# beta.34 texts: requirements, litres, one icon per fluid

Taken on 2026-12-30 from the real GTNH 2.8.4 test client and the display program at 2560x720. "before" is the released beta.33 mod with the released display (homelab 163a74327). "after" is this branch with the display code of branch `b34/texts`. "game" is Minecraft, "edge" is the display.

| Before | After | What to look at |
| --- | --- | --- |
| `before-g80-ebf-text-edge.png` | `after-g80-ebf-text-edge.png` | Display, Text view of a Blast Furnace: "Heat Capacity: 1,200 K (Cupronickel)" under the machine line, in Worklist and Recipes. Three oxygen amounts (3,000, 144,000, 112,000 L) with one icon |
| `before-g83-cut-text-edge.png` | `after-g83-cut-text-edge.png` | Same for the Cutting Machine: "Needs Cleanroom". The before picture also has an old pinned tooltip |
| `before-g80-ebf-text-game.png` | `after-g80-ebf-text-game.png` | Game, text view (V): machine line, heat line, Ashes and Sulfur Dioxide rows, litres |
| `before-g83-cut-text-game.png` | `after-g83-cut-text-game.png` | Same: machine line, cleanroom line, dust row, "Need 300 L more Water" |
| `before-pin-cut-text-edge.png` | `after-pin-cut-text-edge.png` | Four panes, pin at the right: "Monocrystalli / ne" before, whole and slightly smaller after |
| `before-picker-game.png` | `after-picker-game.png` | Group 80: "28800 mB Ethanol" and "28,800 L Ethanol" |
| `before-g80-queue-game.png` | `after-g80-queue-game.png` | Queue with a fluid product, and the missing list |
| `before-g80-ebf-machine-game.png` | `after-g80-ebf-machine-game.png` | Recipe with fluid totals and "/ short 112,000 L" |
| `before-g80-lcr-text-game.png` | `after-g80-lcr-text-game.png` | Plan notes and "Need 36 L more Styrene" |
| `before-g80-list-edge.png` | `after-g80-list-edge.png` | Display group list: fluid icons without numbers, amounts in the rows |
| `before-g80-ebf-machine-edge.png` | `after-g80-ebf-machine-edge.png` | Machine view: the picture keeps NEI's numbers, the rows' icons have none |
| `before-g80-lcr-text-edge.png` | `after-g80-lcr-text-edge.png` | Second oxygen recipe, same icon |

After only:

- `after-g80-distillation-game.png`, `after-g80-distillation-edge.png`: a fluid product with fluid by-products.
- `after-stock-fluid-game.png`: Available stock for a fluid. `after-help-stock-game.png`: the help topic's wording.
- `after-tap-title-edge.png`: a tap on a fluid title says the total, 28,800 L.
- `font-dot-and-times-game.png`: three times enlarged, from the first build. The font draws × well and · as a dash with uneven space, so the game's new texts use brackets and commas.

Mixed versions:

- `peer-new-mod-released-display-ebf.png`, `peer-new-mod-released-display-cut.png`: this mod with the released display, live.
- `peer-beta33-mod-new-display.png`: a wire log recorded from the beta.33 mod, replayed into this branch's display.
- `peer-replay.txt`: both logs replayed into both displays, no message refused.

Numbers:

- `icons-and-page-times.txt`: icon messages in the recorded wire logs, and the game's own page timings. For group 80, 21 fluid icons became 8, and six for oxygen became one.
- `display-repaint-times.txt`: full repaint of four panes, released display and this one.
