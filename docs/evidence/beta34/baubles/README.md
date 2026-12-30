# Worn baubles in the armor readout (beta.34)

Taken on 30 December 2026 on the Linux test client: GTNH 2.8.4 under Xvfb,
single player, with the simulated companion display. Every `pair-` file has
the game on the left (scaled to the display's height) and the display's
2560x720 picture on the right, taken by one script one after the other.

The baubles were written into the save file by slot number, so some sit in a
slot the game would not let you put them in (the NanoBooster is a necklace and
sits in a ring slot). The display reports the slot, not the item's own type.
Three armor pieces are worn in every capture, so every capture with baubles
also shows armor and baubles together.

The test player is in creative mode, where the inventory has no Baubles
button. The Baubles inventory was opened with its key, bound to K for this.

## The six scenes

| File | What it shows |
| --- | --- |
| `pair-none.png` | No baubles. The display is as it was before: no row, the panes start under the bar. |
| `pair-one-closed.png` | One charged bauble with a fresh value: a Personal Cloaking Device at 49%, `just now`, seconds after the Baubles screen closed. |
| `pair-one-old.png` | The same bauble two and a half minutes later: still 49%, now marked `2 min ago`. The device had run empty by then. |
| `pair-mixed.png` | Several kinds: an amulet with no level, the NanoBooster at 87% `1 min ago`, a Band of Mana at 50% `just now`, a sash with no level. Armor beside them in the bar. |
| `pair-twenty.png` | All twenty slots filled. One row on the wide screen; four have a level. |
| `portrait-strip.png` | Left to right: none, four and twenty baubles on the display turned upright (720 wide). Twenty take three rows. |

## The stale charge, step by step

The Personal Cloaking Device spends 10,000 EU a tick on the server only.
`one-strip.png` is the top of the display at each step, in order.

| File | Step | Display | Truth |
| --- | --- | --- | --- |
| `pair-one-after-login.png` | A minute after joining | 90% `1 min ago` | Falling. In an earlier run stopped at this point the save file held 47.96% while the client still showed 90%. |
| `pair-one-screen-open.png` | Baubles screen opened | 54%, no age | The server sent the slot when the screen opened. |
| `pair-one-closed.png` | Screen closed | 49% `just now` | |
| `pair-one-old.png` | 2.5 minutes later | 49% `2 min ago` | Empty. |
| `pair-one-reopened-hover.png` | Screen opened again, pointer on the device | 0% in red, no age | The game's tooltip: `Current Power: [0EU] [0.0%]`. The save file afterwards has no charge on it. |

So the value is not solved outside the Baubles screen: it is marked with its
age, and opening the screen brings it up to date. `docs/display-link.md`
says why a client-only mod cannot do more.

## More

| File | What it shows |
| --- | --- |
| `pair-mixed-tap.png` | A tap on the NanoBooster: name, `Ring slot`, `Charge 87%, as the game last heard it 2 min ago`, and how to get the level now. |
| `pair-mixed-screen-open.png` | Four baubles with the screen open: no ages. Game tooltip and display both say 87%. |
| `pair-twenty-pinned.png` | Twenty baubles with four panes (a pinned tooltip). |
| `pair-twenty-calculator.png` | Twenty baubles on the calculator page (two panes). |
| `pair-twenty-screen-open.png` | Twenty with the screen open: the cloaking device, shown as 30% `1 min ago` in `pair-twenty.png`, is 0%. |
| `pair-twenty-final.png` | Twenty baubles with the last build (only the changed slot is read again). Levels and ages as before: 30% `3 min ago` on the empty cloaking device. |
| `pair-twenty-released-display.png` | This mod with the released display program: twenty baubles arrive, nothing is drawn, and the display program logs no error. |
| `pair-beta33-mod-new-display.png` | The released beta.33 mod with this display program, twenty baubles worn: no `baubles` field arrives and no row is drawn. |
| `render-*.png` | Drawn without the game, with made-up coloured squares as icons. Each file stacks five cases: 0, 1, 4 and 20 baubles, and 20 that all have an old level (they wrap to two rows and the rest scrolls). For two panes (calculator), three panes, four panes (pinned) and upright, each also at 85% font size (`-fonts85`). |

## Text files

- `wire.txt`: the `baubles` field as the display held it at each capture.
- `session-log.txt`: the times of every step, and after each run what the
  save file held for each slot (the server's truth).
- `tick-timing.txt`: the cost of the display tick with 0, 1, 4 and 20
  baubles, before and after reading only the changed slot, with every
  profile line.

## Not shown here

- A bauble with CoFH (RF) energy: none was found in the pack to wear.
- A remote server. Everything ran against the integrated server.
- The original Baubles without the Expanded slots.
- Windows and macOS fonts; narrower fonts were only tried as the 85% renders.
