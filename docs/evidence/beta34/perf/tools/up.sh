#!/bin/bash
# usage: up.sh JAR [recv|edge]   Needs the lock (owner perf). Installs JAR + probe, starts receiver (or edge), game, enters world.
J=$(readlink -f "$1"); [ -s "$J" ] || { echo "no jar $1"; exit 1; }
T=~/gtnh-worklist-test; H=~/gtnh-b34-perf/probe; G="$T/prism/instances/GT New Horizons 2.8.4/.minecraft"; M="$G/mods"; cd $T
[ "$(cat $T/driver.lock/owner)" = perf ] || { echo "not my lock"; exit 1; }
systemctl --user stop worklist-game 2>/dev/null; sleep 1
[ -e "$G/saves/NEI/global/bookmarks.ini.before-perf" ] || cp "$G/saves/NEI/global/bookmarks.ini" "$G/saves/NEI/global/bookmarks.ini.before-perf"
[ -e "$G/saves/New World/level.dat.before-perf" ] || cp "$G/saves/New World/level.dat" "$G/saves/New World/level.dat.before-perf"
[ -e $H/config-machineworklist.before-perf ] || cp -a "$G/config/machineworklist" $H/config-machineworklist.before-perf
ls "$M" | grep -i -E "worklist|probe"
for f in "$M"/machineworklist*.jar; do [ "$f" = "$M/machineworklist-dev.jar" ] || mv "$f" $H/; done
cp "$J" "$M/machineworklist-dev.jar" || exit 1; cp $H/jars/perfprobe.jar "$M/"; md5sum "$M"/machineworklist* "$M"/perfprobe.jar
cd $H; rm -f cmd; [ -s probe.log ] && mv probe.log logs/probe-$(date +%s).log; : > probe.log
if [ "${2:-recv}" = recv ]; then
  systemctl --user stop worklist-edge 2>/dev/null; systemctl --user stop perf-recv 2>/dev/null; sleep 1
  [ -s recv.log ] && mv recv.log logs/recv-$(date +%s).log; : > recv.cmd
  systemd-run --user --unit=perf-recv --collect --working-directory=$H /usr/bin/python3 -u recv.py $T/home
fi
S="$(date +'%F %T')"; echo "$S" > started; cd $T; bash run-game.sh
for i in $(seq 150); do sleep 2; journalctl --user -u worklist-game --since "$S" --no-pager | grep -qE "Updated color palette file|Crash report saved" && break; done
sleep 12; export DISPLAY=:77; w=$(xdotool search --name "GT|Minecraft" | tail -1); xdotool windowmove $w 0 0 windowsize $w 1920 1080; sleep 4
bash enter.sh title 30; tail -3 $H/probe.log; date -u; ls driver.wait
