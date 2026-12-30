# Large groups on the display: timings before and after (idea 18)

Before is the released `machineworklist-0.1.0-beta.33.jar` (GitHub prerelease
asset, md5 `7f44d37a…`). After is the jar built from branch `b34/perf`
(commit `412986b`, md5 `b914d8a3…`). Both ran on the Linux test client on `alice` on
2026-12-30, in the same world, with the same probe mod and the same script
(`tools/measure.sh`), one after the other.

## What the numbers are and are not

- **Software OpenGL.** The test client draws with llvmpipe at about 21 frames
  a second. Everything that draws is far slower than on a graphics card: one
  item icon costs about 6 ms here and one recipe picture 2 to 12 ms. The
  icon and picture times, the icons a second, and the seconds until a group
  is complete on the display **do not carry over to a real GPU**. The
  marked rows below are those. Not measured on a real GPU: nobody may touch
  Ben's PC or Mac while he plays.
- **Carries over in kind, not in size.** The page build, the kept NEI
  answers and the bytes sent are plain Java on the client thread. alice has
  a slower CPU than a gaming PC, and other helpers' builds ran on it during
  both runs (load average 5 to 8 on 6 cores, see the first and last line of
  `logs/measure-*.out`), so single worst ticks carry noise. The ratios are
  the result, not the milliseconds.
- **The groups.** `group N` in the probe builds a group of N GregTech
  recipes by one fixed rule. Every launch gave the same machines (27 kinds
  for 64 recipes, 218 or 219 bookmark rows, 205 or 206 different items), but 5 of the 64
  recipes differed between the two launches compared here, because NEI
  lists a handler's recipes in a different order from launch to launch. The
  page was 160,222 bytes before and 160,549 bytes after.
- **"Refresh"** is the Worklist screen's own recalculation in the game
  (`tick body` in the logs). It is not display work and this branch does not
  change it; it is in the table because the two were measured together.
  **"Capture"** is everything the display link does at the end of a tick
  (`tick end handlers`): building the page and drawing recipe pictures.
  Icons are drawn at the end of a frame (`frame end handlers`).
- Stock "changing every tick" swaps one stack in and out of the inventory
  every tick. The game looks at the inventory every tenth tick, so 200 ticks
  hold 19 or 20 recalculations, and the p95 of the 202 ticks is the cost of
  a typical recalculation tick.

## S5: stock changing every tick for 200 ticks

Milliseconds for one client tick. "Pages" is how many `worklist` lines went
to the display in the 200 ticks.

| Recipes | Jar | Refresh p95 | Refresh worst | Capture p95 | Capture worst | Capture ticks over 5 ms | Pages | Bytes sent |
|---|---|---|---|---|---|---|---|---|
| 16 | beta.33 | 3.4 | 4.8 | 5.7 | 6.9 | 19 | 20 | 763,100 |
| 16 | this branch | 3.7 | 4.0 | **1.4** | **1.6** | 0 | 0 | 0 |
| 32 | beta.33 | 6.6 | 11.5 | 9.3 | 11.0 | 19 | 20 | 1,724,220 |
| 32 | this branch | 6.9 | 7.1 | **1.6** | **2.0** | 0 | 0 | 0 |
| 64 | beta.33 | 15.6 | 17.3 | 16.8 | 18.9 | 19 | 20 | 3,204,440 |
| 64 | this branch | 16.1 | 17.0 | **2.1** | **2.6** | 0 | 0 | 0 |
| 64, the changing item is an input of the group | beta.33 | 15.6 | 18.0 | 16.8 | 20.1 | 19 | 20 | 3,203,350 |
| 64, same | this branch | 16.4 | 17.7 | **2.1** | 8.5 | 1 | 20 | 3,210,190 |
| 64, one recipe open | beta.33 | 14.1 | 14.4 | 15.9 | 17.7 | 19 | 21 | 3,394,251 |
| 64, one recipe open | this branch | 14.2 | 15.1 | **2.1** | **2.5** | 0 | 1 | 161,973 |

What the rows say:

- **Capture** fell from 16.8 ms to 2.1 ms at 64 recipes (p95), and no longer
  grows with the group the way it did: 1.4, 1.6, 2.1 ms for 16, 32, 64.
  Each of those pages took all its item tooltips from the last page
  (`tooltipsKept=206 tooltipsAsked=0` in `logs/journal-b34b.txt`) and was
  built in one tick of about 1.5 ms. The one 8.5 ms tick in the fourth pair
  is a single tick out of 202; I did not find what it was.
- **Bytes per change.** In the first three pairs the changing stack is dirt,
  which the group does not use: beta.33 sent the whole page again at every
  recalculation, 160,222 bytes each time for 64 recipes; this branch sends
  nothing, because the page is equal. When the change does alter the page
  (fourth pair) the whole page is still sent, 160,564 bytes each time, as
  before. Sending only what changed would need a new operation in the link
  and is not part of this work.
- **Refresh is unchanged**, as said above: 15.6 before, 16.1 after. It is
  now the larger part of a recalculation tick: about 16 ms every tenth tick
  for 64 recipes while stock changes, and about 10 ms every tenth tick even
  while nothing changes (`tick body ... ticks over 5 ms` in the logs: every
  tenth tick, in both jars).

## Opening the 64-recipe group

"First" is the first time in a game session, when NEI and the handlers are
asked everything for the first time. "Second" is the same group opened again
after the mod's picture cache was emptied and the display reconnected.

| | beta.33 first | this branch first | beta.33 second | this branch second |
|---|---|---|---|---|
| Ticks the page build is spread over | 1 | **14** | 1 | **9** |
| Longest tick of the page build, ms | 40.6 | **7.1** | 25.1 | **3.3** |
| Page build in all, ms | 40.6 | 57.9 | 25.1 | 27.2 |
| Worst capture tick of the 1,000 after opening, ms | 41.8 | 32.9 (a picture) | 30.2 | **7.4** |
| Capture ticks over 5 ms | 31 | 31 | 3 | 5 |
| Slowest pictures (measuring and drawing), ms ⚠ | 32.9, 27.6, 25.8, 19.1 | 32.0, 25.7, 23.9, 11.8 | 7.7, 5.0, 5.0, 4.4 | 5.8, 5.2, 4.5, 3.7 |
| Median picture, ms ⚠ | 3.6 | 3.5 | 2.8 | 2.8 |
| Ticks from a picture over 20 ms to the next picture | 2 | **6** | none that slow | none that slow |

⚠ software OpenGL, does not carry over.

- **The page build no longer lands in one tick.** Before, the tick that
  opened the group carried the whole page: 40.6 ms (`[Worklist page]
  operations=64 ns=40…` in `logs/journal-b33.txt`; 41.8 ms for the whole
  tick end). Now it is cut into pieces of at most 3 ms a tick; one piece
  that cannot be cut took 7.1 ms on the first pass. The page reaches the
  display 13 ticks (0.65 s) later than before on this machine. The total is
  higher on the first pass (57.9 ms against 40.6 ms): the two launches were
  not equally loaded and the groups differ in 5 recipes, and I did not
  separate that from any cost of the pieces themselves. On the second pass
  the totals are 27.2 and 25.1 ms.
- **A handler's first picture cannot be split.** The first time a handler
  draws in a game session its page is also measured, one call into NEI:
  23.9 to 32.0 ms for three handlers here, in both jars. Those ticks stay.
  What changed is what follows: beta.33 drew the next picture two ticks
  later whatever the last one cost (its ticks 94 and 96 took 26.6 and
  33.8 ms, ticks 110 and 112 took 20.2 and 14.7 ms); this branch leaves one
  tick free for every 5 ms (after 26.7 ms at tick 113 the next picture came
  at tick 119).
- **Ticks over 5 ms did not go down on the first pass**, 31 and 31. On
  software OpenGL nearly every picture's first drawing is over 5 ms, and
  there are 64 of them. I expect far fewer on a real GPU and did not
  measure it.
- On the second pass the five ticks over 5 ms (7.4 ms at most, ticks 1, 3,
  5, 7 and 9) are a piece of the new page and a picture of the page still
  shown in the same tick. They are not kept apart; see "Not done" in the
  report.

In an earlier build of this branch only the listed recipes' own pages were
cut into pieces and the list itself was still one piece: its first tick
took 34.1 ms (`logs/probe-b34a.log`, label `b34`). That is why the list
entries and the shortages became pieces too.

## Icons and the time until a group is complete on the display

All of this section is software OpenGL ⚠.

| 64-recipe group, 205 or 206 items | beta.33 first | this branch first | beta.33 second | this branch second |
|---|---|---|---|---|
| All 64 pictures on the display after, s | 6.9 | 7.8 | 4.4 | 4.0 |
| All icons on the display after, s | 20.9 | **15.5** | 18.7 | **13.8** |
| Icons a second | 9.8 | 13.3 | 11.0 | 14.9 |
| Frames in the 1,003 ticks | 1,106 | 1,066 | 1,128 | 1,136 |
| Icon and picture work at the end of a frame: mean, ms | 1.91 | 1.35 | 1.45 | 1.01 |
| p95 / p99 / worst, ms | 7.5 / 27.7 / 33.1 | 6.9 / 9.9 / 27.2 | 6.1 / 27.1 / 32.4 | 6.2 / 7.4 / 25.2 |
| Frames over 5 ms | 205 | 206 | 186 | 182 |

- **What set the rate.** One icon was drawn in a frame, and only while the
  link's single slot was empty; the sender emptied the slot once in a
  100 ms round. So ten a second, whatever the frame rate. The display side
  does not limit it: it acknowledges every line at once and repaints four
  times a second at most (the new test sends 240 icons in under two
  seconds).
- **What it is now.** A frame draws icons until 1 ms is used: always one,
  eight at most. A frame whose icons took longer than 1 ms is followed by a
  pause of eight times the excess, 100 ms at most. The sender writes each
  icon when it is drawn, up to 16 waiting.
- **On this machine one icon costs about 6 ms** (p95 of the frame-end work:
  6.9 ms), which is six times the budget, so a frame draws exactly one and
  the next comes about 40 to 50 ms later: 13 to 15 a second instead of 10.
  The cost in frame time is the same as before, one icon of 6 ms in a
  frame, 205 frames over 5 ms before and 206 after; the frame count over
  the 50 seconds is within 4% either way. I did not find out why the p99
  fell from 27 to 10 ms; nothing in this change explains it for certain.
- **On a real GPU** an icon should cost a small part of a millisecond, so a
  frame would draw up to eight and a 64-recipe group's icons would arrive
  in a second or two. That is the intent of the budget, and it is **not
  measured**: the only machine I may use has no GPU.

## S7: icons of the page on show first

A 64-recipe group is opened and left after one second, while about 200 of
its icons still wait. Then a 16-recipe group with 49 items is opened.

| Icons of the 16-recipe group's page still missing on the display ⚠ | beta.33 | this branch |
|---|---|---|
| after 3 s | 16 of 49 | **2 of 49** |
| after 11 s | 9 | **0** |
| after 22 s | 0 | 0 |
| all there after | 16.3 s | **3.2 s** |

Before, the new page's icons queued behind what the left group still had
waiting, at ten a second. Now the left group's icons go behind every icon
of the page on show when that page is finished, and are still sent
afterwards (209 and 210 icons on the connection at the end).

## The first build of this branch

`logs/*-b34a.*` (label `b34` inside) is the same measurement on the jar
before the list became pieces, at 07:50 UTC. Its capture numbers under
changing stock were 1.3 / 1.6 / 2.0 ms p95; all icons after 15.2 and
14.8 s; S7 7, 0, 0 missing. In `probe-b34a.log` the first
`group64-open-first` block (07:49) is from a start I gave up because the
game had not finished entering the world; the second (07:50) is the
measurement.

## The reused page is the page a full rebuild gives, in the real game

With `-Dmachineworklist.checkDisplayPage=true` (set in the running game by
the probe) the mod builds every finished page a second time from nothing and
logs whether the two JSON texts are equal. `logs/page-check-b34b.txt` holds
all 37 such lines of the slot: **37 of 37 `same=true`**. They cover the
64-recipe list with an input appearing and disappearing every tenth tick
(`tooltipsKept=206 tooltipsAsked=0`), the same with one recipe open, a first
build (`tooltipsKept=0 tooltipsAsked=206`), two saved groups without work
(279-byte pages) and the stock changes of the captures in `README.md`. The
switch was off during every timing above: it doubles the work.
