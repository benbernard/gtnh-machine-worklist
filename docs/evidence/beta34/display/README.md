# beta.34 evidence: reopened recipe, exact stacks, group list position

Real GTNH 2.8.4 client on Linux with the released beta.33 mod and the real
display code on a simulated 2560 x 720 Edge, Dec 30 2026, 07:24 to 07:37 UTC.
`before-` is the display code at homelab-config 163a74327, `after-` is branch
b34/display. `-edge` is the display, `-game` the game at the same moment.
Group 90 is a test group of 29 recipes, group 91 has exact multiples.
`states.txt` lists what the game had sent and what the display showed.
The mod's code did not change for these ideas.

## Idea 1, the chosen recipe after a restart

| Files | What they show |
| --- | --- |
| `before-idea1-1`, `before-idea1-2` | Compressed Bronze Plate chosen in the game, then Sync restarted: the group list from the top, GROUP MISSING |
| `after-idea1-1`, `after-idea1-2` (`-edge` and `-game`) | The same steps: the recipe with its MISSING column. The two display captures differ only in the animated progress arrow of the drawn machine |
| `after-idea1-3` (`-edge`, `-game`) | Esc in the game afterwards: the group list, with that entry in view |
| `after-idea1-4`, `after-idea1-5` | A recipe opened on the display (OPENED HERE), then Sync restarted: the group list, as the game has only its list open |
| `after-idea1-6`, `-7`, `-8` | A recipe chosen, the game stopped with the display running, then the restarted game's first group: its list from the top |

## Idea 7, exact stacks

| Files | What they show |
| --- | --- |
| `before-idea7-calculator-items`, `after-idea7-calculator-items` | 128 items: `2 × 64 + 0` before, `2 × 64` after. 130 stays `2 × 64 + 2` in the history |
| `before-idea7-calculator-fluids`, `after-idea7-calculator-fluids` | 64,000 L is `2 × 32 kL (64,000 L)` and 38,400 L is `1 × 32 kL + 6,400 L`, the same before and after |
| `before-idea7-list-and-missing`, `after-idea7-list-and-missing` | GROUP MISSING with TNT `2 × 64 (128)` and Oxygen `2 × 32 kL (64,000 L)`, the same before and after |

## Idea 8, back to the opened entry

| Files | What they show |
| --- | --- |
| `before-idea8-1`, `-2`, `-3` | List scrolled down, Hungry Chest tapped, List: back at the top |
| `after-idea8-1`, `-2`, `-3` | The same steps: Hungry Chest is where it was |
| `before-idea8-4`, `-5`, `-6`, `-7` | Recipe chosen in the game, then Back to queue (6) or List (7): the top |
| `after-idea8-4`, `-5`, `-6`, `-7` | The same, with the chosen entry outside the part shown: it is scrolled into view |
| `after-idea8-8`, `-9`, `-10` | Compressed Steel Plate chosen in the game while the display shows it, then Back to queue: the same position |
| `after-idea8-11`, `-12`, `-13` | Entropy Crystal Cluster opened by a tap, the first four entries removed, List: it is where it was. The removal was made in the display host on the game's page, standing in for a stock change |

`after-idea1-1` to `-5`, idea 7 and `after-idea8-1` to `-7` were taken before a last change to one rule: an entry
chosen in the game now keeps its position when at least half of it was in
view. Before, it had to be wholly in view. They show a tap or an entry
out of view, which the rule does not touch. `-8` to `-13` have the final code.
