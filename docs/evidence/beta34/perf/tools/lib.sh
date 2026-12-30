cd ~/gtnh-b34-perf/probe
p(){ printf "%s\n" "$@" > cmd.tmp; mv cmd.tmp cmd; }          # probe commands
r(){ printf "%s\n" "$@" >> recv.cmd; }                          # receiver commands
until_done(){ for i in $(seq ${2:-240}); do grep -q "> gl $1" probe.log && return; sleep 1; done; echo "timeout $1"; }
mark(){ echo "gl $1"; }
