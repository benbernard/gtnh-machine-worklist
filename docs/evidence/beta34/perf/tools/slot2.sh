#!/bin/bash
# usage: slot2.sh JAR LABEL   Needs the lock. Timings, the page check in the real game, display captures with a restart between.
H=~/gtnh-b34-perf/probe; T=~/gtnh-worklist-test; cd $H; source lib.sh; N=$RANDOM; J=$(readlink -f $1); L=$2; [ -s "$J" ] || { echo "no jar"; exit 1; }
BEGAN="$(date +'%F %T')"
echo "$(date -u +%T) launch 1"; bash up.sh $J recv > logs/up-$L-1.out 2>&1; tail -2 logs/up-$L-1.out; grep -q b914d8a3 logs/up-$L-1.out || { echo WRONG JAR; exit 1; }
(uptime; bash measure.sh $L; uptime) > logs/measure-$L.out 2>&1; tail -2 logs/measure-$L.out
cp probe.log logs/probe-$L.log; cp recv.log logs/recv-$L.log
echo "$(date -u +%T) page check in the game"
p inv "wait 20" "group 64" "wait 300" "prop machineworklist.checkDisplayPage true" "churn on Botania:manaResource" "wait 100" "churn off" "wait 12" \
  "select 5" "wait 40" "churn on Botania:manaResource" "wait 100" "churn off" "wait 12" "churn on" "wait 40" "churn off" "wait 12" close "wait 5" "$(mark p$N)"; until_done p$N 120
echo "$(date -u +%T) real display, saved group 0"
bash edge-on.sh
p inv "wait 20" "open 0" "wait 300" "$(mark q$N)"; until_done q$N 60; bash shot.sh $L-group0-stock-a
p "give 14 minecraft:iron_ingot 3" "wait 60" "$(mark s$N)"; until_done s$N 60; bash shot.sh $L-group0-stock-b-reused
p "prop machineworklist.checkDisplayPage false" close "wait 5" "$(mark t$N)"; until_done t$N 30
cp probe.log logs/probe-$L-check.log
echo "$(date -u +%T) restart with the same stock"
systemctl --user stop worklist-game; sleep 3
$T/venv/bin/python perfstock.py 14 minecraft:iron_ingot 0 3
bash up.sh $J edge > logs/up-$L-2.out 2>&1; tail -2 logs/up-$L-2.out
p inv "wait 20" "open 0" "wait 300" "$(mark u$N)"; until_done u$N 60; bash shot.sh $L-group0-stock-b-restarted
cmp ~/gtnh-b34-perf/shots/$L-group0-stock-b-reused.png ~/gtnh-b34-perf/shots/$L-group0-stock-b-restarted.png && echo "DISPLAY CAPTURES IDENTICAL"
cmp ~/gtnh-b34-perf/shots/$L-group0-stock-a.png ~/gtnh-b34-perf/shots/$L-group0-stock-b-reused.png > /dev/null && echo "WARNING: the stock change did not change the display"
echo "$(date -u +%T) 64-recipe group on the real display, my display code"
p close "wait 5" inv "wait 20" "group 64" "wait 520" "$(mark v$N)"; until_done v$N 120; bash shot.sh $L-group64-list
p "select 5" "wait 160" "$(mark w$N)"; until_done w$N 60; bash shot.sh $L-group64-recipe
p close "wait 5" "$(mark x$N)"; until_done x$N 30
echo "$(date -u +%T) the same with the released display code"
bash edge-on.sh ~/gtnh-b34-perf/client-released
p inv "wait 20" "group 64" "wait 520" "$(mark y$N)"; until_done y$N 120; bash shot.sh $L-group64-list-released-display
p close "wait 5" "$(mark z$N)"; until_done z$N 30
tail -5 $T/edge/log 2>/dev/null
cp probe.log logs/probe-$L-2.log
journalctl --user -u worklist-game --since "$BEGAN" --no-pager | grep -E "Worklist (picture|page|display)|MachineWorklist" > logs/journal-$L.txt; wc -l logs/journal-$L.txt
echo "$(date -u +%T) stop, put the iron back"
systemctl --user stop worklist-game; sleep 3
$T/venv/bin/python perfstock.py 14 minecraft:iron_ingot 0 64
if [ -z "$(ls $T/driver.wait)" ] || [ "$3" = all ]; then
  echo "$(date -u +%T) released mod with my display code"
  bash edge-on.sh
  bash up.sh jars/machineworklist-0.1.0-beta.33.jar edge > logs/up-$L-3.out 2>&1; tail -2 logs/up-$L-3.out
  p inv "wait 20" "group 64" "wait 1200" "$(mark r$N)"; until_done r$N 120; bash shot.sh $L-released-mod-my-display-group64-list
  p close "wait 5" "$(mark o$N)"; until_done o$N 30
  systemctl --user stop worklist-game; sleep 3
  cp $J "$T/prism/instances/GT New Horizons 2.8.4/.minecraft/mods/machineworklist-dev.jar"
else echo "others are waiting: the released mod with my display code was not run"; fi
bash edge-on.sh > /dev/null
bash down.sh 2>&1 | tail -3
date -u +%T; ls $T/driver.wait
