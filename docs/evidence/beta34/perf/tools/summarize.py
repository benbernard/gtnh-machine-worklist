#!/usr/bin/env python3
"""usage: summarize.py LABEL JOURNAL  -> the numbers of one measure.sh run as text."""
import re
import sys
from pathlib import Path

label, journal = sys.argv[1], Path(sys.argv[2])
here = Path(__file__).resolve().parent
probe = (here / "logs" / f"probe-{label}.log").read_text().splitlines()
recv = (here / "logs" / f"recv-{label}.log").read_text().splitlines()
stat = re.compile(r"\[" + label + r" (\S+)\] (.+?)\s+n=(\d+) mean=([\d.]+) p50=([\d.]+) p95=([\d.]+) p99=([\d.]+) max=([\d.]+) ms, over 5 ms: (\d+)")
rows = {}
for line in probe:
    m = stat.search(line)
    if m:
        rows[(m.group(1), m.group(2).strip())] = dict(n=int(m.group(3)), mean=float(m.group(4)), p50=float(m.group(5)), p95=float(m.group(6)), p99=float(m.group(7)), max=float(m.group(8)), over=int(m.group(9)))
BODY, END, FRAME = "tick body (gui update etc)", "tick end handlers (page, pictures)", "frame end handlers (icons, recipe capture)"
stats = {}
for i, line in enumerate(recv):
    m = re.search(r"STATS " + label + r" (\S+): lines=(\{.*?\}) bytes=(\{.*?\}) biggest=(\{.*?\})", line)
    if m:
        stats[m.group(1)] = dict(lines=eval(m.group(2)), bytes=eval(m.group(3)), biggest=eval(m.group(4)), conn=recv[i + 1].strip())
print(f"== {label}: stock changing every tick for 200 ticks (the game recounts every tenth tick)")
print("recipes | refresh p95 | refresh worst | capture p95 | capture worst | ticks>5ms refresh/capture | worklist lines | bytes per sent page | bytes sent in 200 ticks")
for case in ("online-16-churn", "online-32-churn", "online-64-churn", "online-64-churn-needed-item", "online-64-recipe-churn"):
    b, e, s = rows.get((case, BODY)), rows.get((case, END)), stats.get(case)
    if not b:
        continue
    lines = s["lines"].get("worklist", 0) if s else 0
    total = s["bytes"].get("worklist", 0) if s else 0
    print(f"{case} | {b['p95']:.1f} | {b['max']:.1f} | {e['p95']:.1f} | {e['max']:.1f} | {b['over']}/{e['over']} | {lines} | {s['biggest'].get('worklist', 0) if s else 0} | {total}")
for case in ("group64-open-first", "group64-open-second"):
    e, f, b = rows.get((case, END)), rows.get((case, FRAME)), rows.get((case, BODY))
    if not e:
        continue
    print(f"== {label} {case}: tick end worst {e['max']:.1f} ms, p95 {e['p95']:.1f}, p99 {e['p99']:.1f}, ticks over 5 ms {e['over']} of {e['n']}; tick body worst {b['max']:.1f}, over 5 ms {b['over']}")
    print(f"   frame end (icons): mean {f['mean']:.2f} ms over {f['n']} frames, p95 {f['p95']:.1f}, p99 {f['p99']:.1f}, worst {f['max']:.1f}, frames over 5 ms {f['over']}")
    for line in probe:
        if f"[{label} {case}] {END} ticks over 5 ms" in line:
            print("   slow tick ends (tick:ms):" + line.split("(index:ms)")[1])
for line in recv:
    if "ALL " in line or "connected" in line or "dropping" in line:
        print("   recv " + line)
for case in ("group64-open-first", "group64-open-second", "16-group-3s-after-64-group", "16-group-10s", "16-group-20s"):
    if case in stats:
        print(f"== {label} {case}: {stats[case]['conn']}")
        print(f"   lines {stats[case]['lines']}")
# Pictures: a step is the width measurement (first time) plus the drawing.
times, steps, parts, checks = [], [], [], []
pending = 0.0
for line in journal.read_text().splitlines():
    m = re.search(r" (\d\d:\d\d:\d\d) .*\[Worklist picture\] (\S+) ns=(\d+)", line)
    if m:
        ms = int(m.group(3)) / 1e6
        if m.group(2) == "measure":
            pending += ms
        else:
            times.append((m.group(1), ms + pending, ms))
            pending = 0.0
    m = re.search(r" (\d\d:\d\d:\d\d) .*\[Worklist picture step\] ns=(\d+) idleTicks=(\d+)", line)
    if m:
        steps.append((m.group(1), int(m.group(2)) / 1e6, int(m.group(3))))
    m = re.search(r" (\d\d:\d\d:\d\d) .*\[Worklist page parts\] ticks=(\d+) ns=(\d+) worstNs=(\d+) tooltipsKept=(\d+) tooltipsAsked=(\d+)", line)
    if m:
        parts.append((m.group(1), int(m.group(2)), int(m.group(3)) / 1e6, int(m.group(4)) / 1e6, int(m.group(5)), int(m.group(6))))
    m = re.search(r" (\d\d:\d\d:\d\d) .*\[Worklist page\] operations=(\d+) items=(\d+) ns=(\d+)", line)
    if m:
        checks.append((m.group(1), int(m.group(2)), int(m.group(4)) / 1e6))
marks = {}
for line in open(here / "logs" / f"measure-{label}.out"):
    m = re.match(r"(\d\d:\d\d:\d\d) (.+)", line.strip())
    if m:
        marks[m.group(2)] = m.group(1)
order = list(marks.items())
for name in ("open first", "open second"):
    if name not in marks:
        continue
    start = marks[name]
    end = order[[k for k, _ in order].index(name) + 1][1]
    mine = sorted((t for t in times if start <= t[0] <= end), key=lambda t: -t[1])
    print(f"== {label} pictures, {name}: {len(mine)} drawn; slowest (measuring + drawing, ms) {[round(t[1], 1) for t in mine[:8]]}; median {round(sorted(t[1] for t in mine)[len(mine) // 2], 1) if mine else None}")
    st = [s for s in steps if start <= s[0] <= end]
    if st:
        print(f"   picture steps over 1 ms: {len(st)}; idle ticks after the slowest: {[(round(s[1], 1), s[2]) for s in sorted(st, key=lambda s: -s[1])[:8]]}")
    pg = [p for p in parts if start <= p[0] <= end]
    for p in pg[:4]:
        print(f"   page at {p[0]}: {p[1]} ticks, {p[2]:.1f} ms in all, worst tick {p[3]:.1f} ms, tooltips kept {p[4]} asked {p[5]}")
    pc = [c for c in checks if start <= c[0] <= end]
    for c in pc[:4]:
        print(f"   [Worklist page] at {c[0]}: operations={c[1]} ms={c[2]:.1f}")
if parts:
    for name in ("churn 16", "churn 32", "churn 64", "churn 64 with an item the group needs", "recipe open, churn"):
        if name not in marks:
            continue
        start = marks[name]
        end = order[[k for k, _ in order].index(name) + 1][1]
        pg = [p for p in parts if start <= p[0] <= end]
        if pg:
            print(f"== {label} pages during '{name}': {len(pg)}; ticks per page {sorted(set(p[1] for p in pg))}; ms per page median {sorted(p[2] for p in pg)[len(pg) // 2]:.1f} worst {max(p[2] for p in pg):.1f}; worst single tick {max(p[3] for p in pg):.1f}; tooltips kept/asked last {pg[-1][4]}/{pg[-1][5]}")
