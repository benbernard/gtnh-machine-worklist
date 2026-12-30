#!/bin/bash
# usage: slot2c.sh LABEL JAR   Restarts the game (real display, my display code). The first page of the 64-recipe group after
# the restart is a full rebuild at stock B; then stock goes to A and back to B through the reuse path.
H=~/gtnh-b34-perf/probe; T=~/gtnh-worklist-test; cd $H; source lib.sh; N=$RANDOM; L=$1; O=~/gtnh-b34-perf/shots
for q in $(pgrep -f "bash slot2b.s[h]"); do kill $q; done; rm -f cmd
systemctl --user stop worklist-game; sleep 3
$T/venv/bin/python perfstock.py 14 minecraft:iron_ingot 0 64
echo "$(date -u +%T) launch 3"; bash up.sh $2 edge > logs/up-$L-3.out 2>&1; tail -2 logs/up-$L-3.out; grep -q b914d8a3 logs/up-$L-3.out || echo WRONG JAR
p "prop machineworklist.checkDisplayPage true" inv "wait 20" "group 64" "wait 560" "$(mark a$N)"; until_done a$N 120; bash shot.sh $L-group64-list-stock-b-restarted
p "give 20 dreamcraft:item.StonePlate 40" "give 21 gregtech:gt.metaitem.01 10 11348" "wait 60" "$(mark b$N)"; until_done b$N 60; bash shot.sh $L-group64-list-stock-a-reused
p "give 20 minecraft:dirt 0" "give 21 minecraft:dirt 0" "wait 60" "$(mark c$N)"; until_done c$N 60; bash shot.sh $L-group64-list-stock-b-reused
cmp $O/$L-group64-list-stock-b-restarted.png $O/$L-group64-list-stock-b-reused.png && echo "LIST: DISPLAY CAPTURES IDENTICAL (restarted, reused)"
cmp $O/$L-group64-list-stock-b-restarted.png $O/$L-group64-list-stock-a-reused.png > /dev/null && echo "WARNING: the stock change did not change the display"
p "select 5" "wait 160" "prop machineworklist.checkDisplayPage false" "$(mark w$N)"; until_done w$N 60; bash shot.sh $L-group64-recipe
p close "wait 5" "$(mark x$N)"; until_done x$N 30
echo "$(date -u +%T) the same with the released display code"
bash edge-on.sh ~/gtnh-b34-perf/client-released
p inv "wait 20" "group 64" "wait 520" "$(mark y$N)"; until_done y$N 120; bash shot.sh $L-group64-list-released-display
p close "wait 5" "$(mark z$N)"; until_done z$N 30
cp probe.log logs/probe-$L-3.log
journalctl --user -u worklist-game --since "$(cat logs/began-$L)" --no-pager | grep -E "Worklist (picture|page|display)|MachineWorklist" > logs/journal-$L.txt; wc -l logs/journal-$L.txt
echo "$(date -u +%T) stop and release"
systemctl --user stop worklist-game; sleep 3
bash edge-on.sh > /dev/null
bash down.sh 2>&1 | tail -3
date -u +%T; ls $T/driver.wait
