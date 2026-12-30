#!/bin/bash
# usage: shot.sh NAME   Saves the display to ~/gtnh-b34-perf/shots/NAME.png and the game window to NAME-game.png
T=~/gtnh-worklist-test; O=~/gtnh-b34-perf/shots
rm -f $T/edge/$1.png; echo "save $1" >> $T/edge/commands
for i in $(seq 40); do [ -s $T/edge/$1.png ] && break; sleep 0.5; done; sleep 0.5
cp $T/edge/$1.png $O/$1.png; DISPLAY=:77 import -window root $O/$1-game.png; ls -la $O/$1.png $O/$1-game.png | cut -c24-
