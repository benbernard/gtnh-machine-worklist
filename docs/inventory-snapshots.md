# Remembered storage in GTNH 2.8.4

Open a supported container, press **F10**, and choose **Snapshot** from the worklist. The worklist shows the live container first. Away from it, **Remembered** shows the source, dimension, coordinates and age as the worklist combines its contents with the player's current inventory.

The Diamond Compartment in GTNH 2.8.4 comes from Binnie Core 2.5.24. Its 400 storage slots span eight tabs. The mod uses the slot data the compartment synchronizes to the client and waits for the full window before enabling Snapshot. Other supported block storage includes vanilla chests, Iron Chests and placed Adventure Backpacks. Tinkers' stations still count their exposed live storage and can take snapshots if that storage exposes the complete block inventory. Held and worn Adventure Backpacks retain their live storage behavior.

**Snapshots** opens the management screen. **Set default** applies the chosen snapshot to all worklists when they have no live storage. **Unset default** restores each worklist's own snapshot. **Clear snapshot** forgets the chosen container and clears its default and worklist references. Reopening any saved container refreshes its contents automatically. The file lives in the Minecraft instance's config/machineworklist/inventory directory and is keyed by the local save folder or server address. The two halves of a vanilla double chest share one location. Changing a target quantity preserves its binding. The binding uses the group number and recipe signature, so a recycled group number with a different recipe cannot inherit old stock. Matching legacy bindings and unambiguous server aliases migrate when opened.

A moved container has a new location. If the client sees the old block missing, the worklist stops crediting its stored contents. While the location is outside loaded chunks, the worklist assumes it is unchanged. Opening the container again refreshes the known location. A replacement of the same block type at the same coordinates is identified by that location.

The plan may count items twice if they were moved from remembered storage into the player's inventory after the last refresh. Reopen the container to refresh. Crafting actions check physical ingredients and output space independently of planning stock.

## Automated checks

The JDK 25 Gradle build ran 106 tests. Nine new fixtures cover current player inventory plus snapshot, live precedence, physical crafting readiness, refresh including empty storage, default/unset/clear, a 500-stack NBT round trip, per-world isolation, double-chest identity, removed or moved storage, malformed and mismatched window updates, rapid close, stable group bindings after quantity edits, background write ordering, default-port aliases, and a full-window packet seen by both snapshot refresh and crafting synchronization.

## Real client checks

The GTNH 2.8.4 Java 17–25 distribution ran under Xvfb at 1152×720 with Java 25, using a disposable single-player world and the production-format JAR. CraftPresence was disabled in the test instance. No production save or multiplayer server was used.

| Check | Observed result |
| --- | --- |
| Attach and save | Four crafting tables in the last slot of the eighth Diamond Compartment tab reduced the eight-table example to four remaining. The worklist showed the live source and saved it with **Snapshot**. |
| Walk away and restart | Away from the compartment, four tables remained and the four logs and flint in player inventory made two runs ready. The same remembered stock, location, and advancing age appeared after a full client restart. |
| Craft with current inventory | **F** crafted one table through the worklist. The client log confirmed one verified batch. The player retained two flint and two logs with an empty grid, and reopening showed three runs remaining and one ready. |
| Reopen and refresh | Reopening the compartment updated the saved timestamp before any Snapshot click. Depositing two tables brought the compartment to six and emptied the player's stack. Walking away again showed two runs remaining from the automatically refreshed stock. |
| Default and unset | A newly created NEI group for one table showed no work with the Diamond Compartment default. Unsetting it restored one run in that group. |
| Override, remove, and clear | With the default set again, opening an empty vanilla double chest restored the one run. Snapshotting one half and opening the other recognized the same saved location. Removing one half of the disposable chest flagged the snapshot as missing. Clearing the snapshot also unset that default. |

Early client passes exposed an event-handler access error and a conflict between the snapshot and crafting packet observers. Both were corrected before the restart, crafting, refresh, default and double-chest checks above. The JAR for those checks had SHA-256 a5faec316330f4b1e7c4ff31ef04d2883da7983251bcce5f4ee3b458f3a33a30. This initial live audit covered Binnie and vanilla storage in single-player.

## Dedicated server follow-up

A separate GTNH 2.8.4 dedicated test server ran with the worklist mod installed only on the client. With four tables in a snapshotted chest, a rapid shift-click and close moved all four to player inventory. The worklist still showed four remaining in the eight-table example. Joining a second chest invalidated the original single-chest snapshot.

Captured an Iron Chests Diamond Chest and a placed Adventure Backpack. Opening a held backpack immediately after the placed one left the held storage live with no snapshot action. A Tinkers' station captured its attached chest with three tables. Crafting one table through the station updated the saved chest to four, and the same total was available away from the station.

A local diagnostic injected a full window update addressed to the wrong window and a short update addressed to the active test window. Neither refreshed the snapshot. A normal transfer in the same real window succeeded afterward.
