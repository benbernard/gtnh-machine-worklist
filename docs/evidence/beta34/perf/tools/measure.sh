#!/bin/bash
# usage: measure.sh LABEL   Same steps as the safety helper's slot.sh/slot3.sh/slot4.sh. Needs the lock, the game in the world, recv.py.
source ~/gtnh-b34-perf/probe/lib.sh; L=$1; N=$RANDOM
echo "$(date -u +%T) open first"; r "stats $L before-open"
p inv "wait 40" "rec $L group64-open-first" "group 64" "wait 1000" stop "$(mark a$N)"; until_done a$N; r "stats $L group64-open-first" "save page64-$L"
echo "$(date -u +%T) open second"; p close "wait 5" dropcache "$(mark b$N)"; until_done b$N 30; r drop; sleep 3
p inv "wait 10" "rec $L group64-open-second" "group 64" "wait 1000" stop "$(mark c$N)"; until_done c$N; r "stats $L group64-open-second"
for n in 16 32 64; do
echo "$(date -u +%T) churn $n"
p close "wait 5" inv "wait 10" "group $n" "wait 420" "$(mark d$n$N)"; until_done d$n$N 90; r "stats $L before-churn-$n"
p "churn on" "rec $L online-$n-churn" "wait 200" stop "churn off" "$(mark e$n$N)"; until_done e$n$N 90; r "stats $L online-$n-churn"
done
echo "$(date -u +%T) churn 64 with an item the group needs"
p "wait 20" "churn on Botania:manaResource" "rec $L online-64-churn-needed-item" "wait 200" stop "churn off" "give 35 minecraft:dirt 1" "wait 20" "$(mark f$N)"; until_done f$N 90; r "stats $L online-64-churn-needed-item"
echo "$(date -u +%T) recipe open, churn"
p "select 5" "wait 40" "churn on" "rec $L online-64-recipe-churn" "wait 200" stop "churn off" "$(mark g$N)"; until_done g$N 90; r "stats $L online-64-recipe-churn"
echo "$(date -u +%T) S7"
p close "wait 5" "$(mark h0$N)"; until_done h0$N 30; r drop; sleep 3
p inv "wait 20" "group 64" "wait 20" close "wait 2" inv "wait 5" "group 16" "wait 60" "$(mark h1$N)"; until_done h1$N 90; r "stats $L 16-group-3s-after-64-group"
p "wait 140" "$(mark h2$N)"; until_done h2$N 60; r "stats $L 16-group-10s"
p "wait 200" "$(mark h3$N)"; until_done h3$N 60; r "stats $L 16-group-20s"
p close "$(mark z$N)"; until_done z$N 30; echo "$(date -u +%T) done"
