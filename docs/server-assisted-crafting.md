# Optional server-assisted crafting — unfinished sketch

This branch is archived experimental work, not a release candidate. Development stopped before validation completed. The short single-player smoke passed; the first long tool-using chain was refused after partial execution and its cause remains unresolved. Dedicated-server, fault-injection, full timing and compatibility matrices have not been completed. Do not install this sketch in a production world.

Install the same Machine Worklist JAR on the client and server to enable the versioned `MWCraft1` protocol. Single-player uses its integrated server. Clients without a compatible handshake continue using the beta.16 cold NEI path: initial authoritative refresh, checked transfers, final authoritative refresh. No vanilla-packet warm baseline is reused.

## Native NEI property retained

In the tested NEI 2.8.44-GTNH implementation, `DefaultOverlayHandler.craft` calls `FastTransferManager.clickSlot`, which delegates to normal GUI slot handling. Minecraft's server executes `Container.slotClick` against its own inventory, checks the predicted return value and acknowledges or corrects the click. NEI request 16 only requests a full inventory with a size check; it does not identify a window lifetime or readback nonce. Native crafting is not a whole-sequence server RPC.

The assisted path keeps NEI's client planning, ingredient assignment, tool-origin capture, replacement scheduling and cleanup. It captures a bounded sequence of predicted clicks and sends it in one request. The server validates the entire starting inventory before executing any of those clicks through its own `Container.slotClick`. It returns a tagged result containing the actual full window and cursor. Long chains use bounded batches; no output credit is based solely on client prediction.

## Authority and replay boundaries

A versioned handshake binds a random session identifier to the actual network connection. The server issues increasing window tokens. Container replacement, reused window IDs, server open/close/respawn packets and client close packets retire the token, including window zero. A local outbound-event-loop fence ensures previously emitted boundaries have been observed before validating a request.

Every execution/repair has an increasing nonce. A wrong session, retired token or old nonce cannot execute. Repeating the most recent nonce returns current repair state without repeating clicks; it does not replay an old inventory snapshot. Client result application requires the matching connection, exact container object, local lifetime, session, token and outstanding nonce. A late result cannot overwrite a successor window or unlock its repair state.

A response is successful only when all clicks were executed, every return value matched, and the final state matches the predicted final fingerprint. The client applies the authoritative full window/cursor before marking the request complete. A changed starting state is refused without writes. A failure after a partial transfer stops execution and returns the actual state; it does not roll back recipe side effects or manufacture replacement items. Closing remains blocked through pending prediction and repair. Authoritative retirement triggers repair of the successor before inventory input is released.

## Server validation

Client requests contain fixed-size SHA-256 comparisons and slot/button/mode tuples. They contain no item stack or NBT data for the server to install. Fingerprints include item identity, full integer counts, damage, sorted compound keys, all list/array values, slot ordering and cursor. They are computed from server-owned objects for comparisons.

The server checks:

- The player is alive and the container is the currently open object, with vanilla `canInteractWith` and `isPlayerNotUsingContainer` permission checks.
- The container is a supported player grid, crafting table, Tinkers' station or open Adventure Backpack. Read-only repair can cover other bounded open containers.
- Window ID, token, slot count, nonce and starting fingerprint match.
- All clicks are within this container, use left/right pickup or shift-click, and respect slot take permission. Clone, drag, outside/drop and other modes are rejected. Vanilla slot logic remains responsible for insertion rules, recipe validation, tool wear and output.
- Packet size, slot count, click count and queue/rate bounds are enforced. Execution is bounded by a server time budget; exceeding it stops with an unconfirmed partial result.

No coordinates, remote inventory lookup, recipe outputs, creative grants or arbitrary item writes are exposed. Unknown or incompatible handshakes do not enable assistance. A lost synchronization observer or an unsynchronizable valid response retires the affected connection rather than unlocking an inventory whose repair cannot be verified.

## Scope of retained changes

The abandoned `CraftingBaseline` and `CraftingQueries` observers and their persistent fences are removed. They did not fix a demonstrated defect in released beta.16; they guarded an unreleased optimization. Exact-inventory selected-plan reuse is retained as a calculation optimization. Nested applied-packet guard preservation remains useful for observer composition, but is not presented as a newly demonstrated beta.16 defect. Tool accounting/origins/rebuild, backpack fixes and snapshot/default-container behavior continue using their existing planning code.

Benchmark and validation results belong to the reviewed commit, not earlier warm-path versions. Private fixture evidence is kept outside the public repository.
