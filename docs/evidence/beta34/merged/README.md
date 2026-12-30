# beta.34: all parts together

One session on the Linux test client (GTNH 2.8.4, Xvfb, software OpenGL) on
30 December 2026, 09:52 to 10:00 UTC, with the jar built from the merged
branch at commit `f504ced` and the merged display code on a simulated
2560×720 screen. The player wears three armor pieces and four baubles.
`-game` is the game window, `-edge` the display.

| File | What it shows |
| --- | --- |
| `picker-game.png` | The group picker: `28,800 L Ethanol`, no mB. |
| `group80-list-with-baubles-edge.png` | Armor in the top bar, the baubles row under it (`87% 5 min ago`, `50% just now`), group 80 with one plain icon per fluid and litres in every row. |
| `group80-blast-furnace-text-game.png` | The game's text view: machine line, `Heat Capacity: 1,200 K (Cupronickel)`, by-products, fluids in litres. |
| `group80-blast-furnace-text-edge.png` | The display's text view of the same recipe and of its entry in Recipes, with the heat line under the machine line. |
| `group80-blast-furnace-after-sync-restart-edge.png` | The display program stopped and started while that recipe was chosen in the game: the recipe is back with its Missing column. |
| `group80-back-to-queue-edge.png` | Esc in the game: the group list again. |

The game log of the session has no Worklist error. Not shown here and proven
by unit test only: a page finished after its screen closed, and the icons
asked for again after a reconnect in the middle of a page.
