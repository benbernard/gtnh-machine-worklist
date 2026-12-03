# Reusing an applied inventory baseline

Short requests previously paid for an initial inventory readback and a final readback even when the client already held the applied server contents. The worklist can now reuse that initial baseline. It submits the first transfer during activation when reuse succeeds; the final accepted-click, full-window and cursor checks are unchanged.

A connection observer records copies of server slot contents and cursor state after vanilla applies them. Reuse requires the same connection and exact container object, unchanged slots including NBT, no outstanding clicks, and no queued inventory responses. Earlier scheduled outbound writes are fenced before validation. A baseline belongs to one activation. Closing a GUI, changing containers or uncertainty discards the baseline. Readbacks are queued with their window lifetime and invalidation epoch; only the latest request's applied full-window/cursor pair can publish a baseline. An acknowledgment alone, local prediction or remembered-storage snapshot never supplies a baseline.

The observer recognizes NEI's ordered full-window request. An older reply cannot be relabeled as a newer request. The protocol does not tag replies, and unknown commands or rejected clicks can produce indistinguishable full-window corrections. After such ambiguity, reuse stays disabled for that window lifetime, even if another readback arrives. Crafting continues through the normal cold preflight; reopening a server container establishes a new lifetime that can warm again. This also applies after a skipped response or replacement of a lost observer. No timeout or guessed response count clears ambiguity. It does not poll the server or hide an extra preparation request before the measured activation. A cold container or invalidated baseline therefore retains the initial round trip. Applied slot updates and full-window refreshes can update an already established server copy; they cannot create or resurrect a missing baseline. A full refresh requires its own applied cursor before reuse, and never clears ambiguity.

The transaction observer is installed before reuse is checked. Its adopted baseline still rejects a competing click, and completion still waits for the final authoritative response. Rejection repair, close-key blocking, exact tool origins and storage snapshot accounting retain their existing paths.

A rejected click can cause vanilla to discard subsequent clicks without acknowledging them. Only the matching outbound rejection reply retires those earlier pending clicks for that window. Those earlier click keys are retired, but untagged correction ambiguity keeps the current lifetime cold. Later clicks still need their own acknowledgments. Authoritative open, close and respawn boundaries retire the old lifetime, its pending clicks and its request queue; late callbacks and acknowledgments cannot affect a successor. A new lifetime still requires its own applied readback before reuse.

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

Additional regressions cover request A / invalidating command / request B / delayed A, ordinary overlapping requests without invalidation, full-before-cursor application, server-forced close with an unacknowledged click, discarded old-window callbacks, late old-window writes and acknowledgments, and observer replacement with unknown prior requests.
