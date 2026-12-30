#!/bin/bash
# Stops the game and my receiver, removes the probe, restarts the edge host, releases the lock.
T=~/gtnh-worklist-test; H=~/gtnh-b34-perf/probe; G="$T/prism/instances/GT New Horizons 2.8.4/.minecraft"; M="$G/mods"
[ "$(cat $T/driver.lock/owner)" = perf ] || { echo "not my lock"; exit 1; }
systemctl --user stop worklist-game; systemctl --user stop perf-recv 2>/dev/null
rm -f "$M/perfprobe.jar"
cmp "$G/saves/NEI/global/bookmarks.ini" "$G/saves/NEI/global/bookmarks.ini.before-perf" || echo "bookmarks differ from before-perf"
rm -rf "$G/config/machineworklist"; cp -a $H/config-machineworklist.before-perf "$G/config/machineworklist"
systemctl --user is-active worklist-edge >/dev/null || systemd-run --user --unit=worklist-edge --collect --working-directory=$T /usr/bin/python3 edge_host.py $T/client $T/home $T/edge
sleep 2; systemctl --user is-active worklist-edge worklist-xvfb worklist-game
[ "$1" = keep ] || rm -rf $T/driver.lock; date -u; ls $T/driver.wait
