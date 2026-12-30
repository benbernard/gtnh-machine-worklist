#!/bin/bash
# usage: edge-on.sh [DIR]  Swap my recording receiver for the real display host with the display code in DIR
# (default: mine, ~/gtnh-b34-perf/client). Needs the lock.
T=~/gtnh-worklist-test; H=~/gtnh-b34-perf; D=${1:-$H/client}
[ "$(cat $T/driver.lock/owner)" = perf ] || { echo "not my lock"; exit 1; }
systemctl --user stop perf-recv 2>/dev/null; systemctl --user stop worklist-edge 2>/dev/null; sleep 1
[ -d $H/client.before-perf ] || cp -r $T/client $H/client.before-perf
rsync -a --delete --exclude __pycache__ $D/ $T/client/
systemd-run --user --unit=worklist-edge --collect --working-directory=$T /usr/bin/python3 edge_host.py $T/client $T/home $T/edge
sleep 6; systemctl --user is-active worklist-edge; echo "display code: $D"
