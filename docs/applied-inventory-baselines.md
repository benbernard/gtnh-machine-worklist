# Reusing an applied inventory baseline

Short requests previously paid for an initial inventory readback and a final readback even when the client already held the applied server contents. The worklist can now reuse that initial baseline. It submits the first transfer during activation when reuse succeeds; the final accepted-click, full-window and cursor checks are unchanged.

A connection observer records copies of server slot contents and cursor state after vanilla applies them. Reuse requires the same connection and exact container object, unchanged slots including NBT, no outstanding clicks, and no queued inventory responses. Earlier scheduled outbound writes are fenced before validation. A baseline belongs to one activation. Closing a GUI, changing containers, an unrecognized command or an uncertain state forces a new readback. An acknowledgment alone, local prediction or remembered-storage snapshot never supplies a baseline.

The observer recognizes NEI's ordered full-window request. It does not poll the server or hide an extra preparation request before the measured activation. A cold container or invalidated baseline therefore retains the initial round trip. Applied individual slot updates can update an already established server copy; they cannot establish a missing full baseline.

The transaction observer is installed before reuse is checked. Its adopted baseline still rejects a competing click, and completion still waits for the final authoritative response. Rejection repair, close-key blocking, exact tool origins and storage snapshot accounting retain their existing paths.

A rejected click can cause vanilla to discard subsequent clicks without acknowledging them. Only the matching outbound rejection reply retires those earlier pending clicks for that window. A fresh explicit full-window and cursor readback is then required; later clicks still need their own acknowledgments.

Selected single crafting checks the displayed inventory again at activation and recalculates only when it changed or the previous calculation failed. It then reuses that selection once, provided its copied accounting inventory still matches exactly, including counts and NBT. Any change triggers recalculation. Physical readiness, output space, tool returns and final verification are checked as before.

## Background query exceptions

Unknown outgoing custom messages invalidate the baseline. Three recurring messages in the tested GTNH versions have narrow exceptions, based on their actual handlers:

| Mod version | Message | Handler behavior |
| --- | --- | --- |
| Infernal Mobs 1.10.3-GTNH | `MobModsPacket` client query | Reads entity modifiers and health, replies with display data |
| Backpack 2.5.10-GTNH | `MessagePersonalBackpack` | Reads saved backpack metadata and replies with its display value |
| Logistics Pipes 1.4.24-GTNH | `ChestGuiClosed` | Removes notification subscribers without closing the vanilla container or moving items |

The checks include the exact mod version and packet shape. The Logistics Pipes ID is resolved from its registered packet list rather than assumed from an ordinal. Other messages, missing optional mods, unknown versions and malformed payloads use the conservative path. This does not add dependencies on those mods.

## Regression coverage

Tests exercise applied versus queued responses, exact slot/NBT/cursor matching, container identity, outstanding and late clicks, unknown commands, rejection, GUI retirement, nested packet guards and one-use baselines. A session fixture verifies that reuse removes only the initial request: final acknowledgments, full contents and cursor application are still required. Disabling baseline reuse makes that fixture fail. Packet exception tests reject other message types, shapes and versions.
