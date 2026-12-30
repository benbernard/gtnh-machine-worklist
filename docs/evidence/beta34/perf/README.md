# beta.34 evidence: large groups on the display (idea 18)

Everything here was produced on the Linux test client on `alice`
(GTNH 2.8.4, software OpenGL) on 2026-12-30, with the jar built from branch
`b34/perf` at commit `412986b` unless a line says otherwise. The numbers and
what they mean are in [`timings.md`](timings.md).

## Captures

Display captures are the 2560x720 image the Minecraft Sync display host
renders. Game captures are the game window at the same moment. I opened and
read every PNG listed here, except the two that are byte for byte the same
file as one I read (checked with md5, named below).

The group is the probe's 64-recipe group ("NEI group 9000"). Stock B is the
player's inventory as the world was started (a quest book, 64 iron ingots and
5 dirt, none of which the group uses). Stock A is
B plus 40 Stone Plate and 10 Red Steel Ingot, put in and taken out again
while the Worklist stayed open, so those two pages were made by the reuse
path.

| File | What it shows |
|---|---|
| `display-group64-list-after-restart.png` | The first page of the group after the game was restarted: a full rebuild at stock B. List from Alloy Smelter Molding / Manasteel Casing 24, shortages Stone Plate 1 × 64 + 8 (72), Cherry Plum 87, Red Steel Ingot 24, Full Guard Cast not consumed, Neutronium Plate 32. All icons there. |
| `game-group64-list-after-restart.png` | The game at that moment: 64 rows, 72 × Stone Plate, 87 × Cherry Plum, 24 × Red Steel Ingot, 112 inputs missing. Same amounts as the display. (The game sorts its rows its own way; the display's order is its own too, as before this work.) |
| `display-group64-list-stock-changed-reused.png` | Stock A, reached by a stock change: Stone Plate **32**, Red Steel Ingot **14**, and a new first entry **Compressor / 4 of 8 ready**, Stone 8. A shortage shrank and a step became ready. |
| `game-group64-list-stock-changed.png` | The game at that moment: Compressor / 8 runs, READY: 4 runs; 32 × Stone Plate; 14 × Red Steel Ingot. Same as the display. |
| `display-group64-list-stock-back-reused.png` | Stock B again, reached by the second stock change. **Byte for byte the same file as `display-group64-list-after-restart.png`** (md5 `318b5a7a…`), so the page the reuse path gives is drawn exactly like the full rebuild after a restart. Not read separately. |
| `display-group64-recipe.png` | One of the 64 recipes chosen in the game (Hermetic Casing IV, Assembler): machine picture with all slots, totals for 8 runs (Large Stainless Steel Fluid Pipe 8, Titanium Plate 1 × 64, Programmed Circuit not consumed), the group list and the group's shortages. |
| `game-group64-recipe.png` | The game at that moment: the same picture, 1,600 EU, 16 EU/t (LV), 5 seconds, 8 pipes, 64 plates, circuit 4 not consumed, 8 × Hermetic Casing IV. |
| `display-group64-list-released-display-code.png` | The same group, opened again after the display host was restarted with the display code of homelab `main` (163a74327, what my display branch starts from) instead of mine: this branch's mod with the released display. **Byte for byte the same file as `display-group64-list-after-restart.png`**. Not read separately. |

What is behind "complete": the recording receiver counted every item of the
page against the icons received and every picture the page names against
the pictures received. For the 64-recipe group it logged `ALL PICTURES
named=64` and `ALL ICONS items=206` on each connection
(`logs/recv-b34b.log`), and `never received=0` at every later page. The
captures show the first screen of the list; I did not scroll the display
through all 64 entries.

What these captures do not show: a restart between stock A and stock A. The
comparison across a restart is of stock B only. Two saved bookmark groups of
the test world (0 and 75) were tried first so that the very same group could
be opened before and after a restart at a changed stock; both have no work
left in this world ("No work remains"), so their pages do not change with
stock and those captures were thrown away. The probe's group differs in a
few recipes from launch to launch, so it cannot be compared across a
restart at a stock other than the one the world starts with.

## Logs

| File | What it is |
|---|---|
| `logs/measure-b33.out`, `probe-b33.log`, `recv-b33.log`, `journal-b33.txt` | The measurement on released beta.33, 07:42 to 07:47 UTC: script times with the load average, the probe's tick and frame statistics, the recording receiver's lines, and the mod's own `[Worklist …]` profile lines from the game log. |
| `logs/*-b34b.*` | The same on this branch's final jar, 08:31 to 08:36 UTC. `journal-b34b.txt` covers the whole slot, with the later launches. |
| `logs/*-b34a.*` | The same on the first build of this branch (07:50 UTC; label `b34` inside), before the list became pieces. The first `group64-open-first` block in `probe-b34a.log` is from a start that was given up. |
| `logs/page-check-b34b.txt` | The 37 `[Worklist page check]` lines: reused page against a full rebuild in the running game, all `same=true`. |
| `logs/probe-b34b-3.log`, `logs/slot2c-b34b.out` | The last launch: restart, the stock changes of the captures, and the line `LIST: DISPLAY CAPTURES IDENTICAL (restarted, reused)`. |

## Tools

`tools/` holds what produced the logs, so the runs can be repeated:
`measure.sh` (the timing script, the same for both jars), `summarize.py`
(turns the logs into the figures of `timings.md`), `recv.py` (the recording
receiver), `up.sh`, `down.sh`, `edge-on.sh`, `shot.sh`, `lib.sh`,
`slot2.sh`, `slot2c.sh`, `perfstock.py`, and `SafetyProbe.java.txt` with
`build-probe.sh`: the probe mod, a copy of the safety helper's with a few
commands added (`churn on ITEM`, `give`, `open`, `prop`, tick numbers of
slow ticks). The probe is a test tool and is not part of the mod.
