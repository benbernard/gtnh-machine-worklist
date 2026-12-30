#!/usr/bin/env python3
"""Recording v1 receiver. Commands appended to recv.cmd: drop | hold MS | stats LABEL | save NAME"""
import json, os, socket, sys, time, threading
from collections import Counter
from pathlib import Path
here = Path(__file__).resolve().parent
ep = Path(sys.argv[1]) / ".machineworklist" / "display"
cmd = here / "recv.cmd"; cmd.write_text("")
s = socket.socket(); s.bind(("127.0.0.1", 0)); s.listen(5)
tmp = ep.with_suffix(".tmp"); tmp.write_text(f"1 {s.getsockname()[1]} safetytoken\n"); tmp.replace(ep)
out = open(here / "recv.log", "a", buffering=1)
def log(t): out.write(time.strftime("%H:%M:%S ") + t + "\n")
state = dict(client=None, hold=0.0)
ops, size, biggest = Counter(), Counter(), Counter()
conn = dict(icons=set(), pictures=set(), worklist={}, first=None, last=None, line=b"", epoch=None, t0=0.0, full=False, drawn=False)
def named(page):
    ids = [page.get("picture")] + [(o.get("recipe") or {}).get("picture") for o in page.get("operations", [])]
    return {p["id"] for p in ids if p}
def stats(label):
    page = conn["worklist"]; items = set(page.get("items", {})); want = named(page)
    log(f"STATS {label}: lines={dict(ops)} bytes={dict(size)} biggest={dict(biggest)}")
    log(f"  this connection: icons={len(conn['icons'])} pictures={len(conn['pictures'])}; page recipes={len(page.get('operations', []))} items={len(items)} missing icons={len(items - conn['icons'])} pictures named={len(want)} never received={len(want - conn['pictures'])} icon span s={(conn['last'] or 0) - (conn['first'] or 0):.1f}")
    ops.clear(); size.clear(); biggest.clear()
def control():
    done = 0
    while True:
        lines = cmd.read_text().splitlines()
        for l in lines[done:]:
            op, *a = l.split(maxsplit=1)
            if op == "drop" and state["client"]:
                log("dropping"); state["client"].shutdown(socket.SHUT_RDWR)
            elif op == "hold": state["hold"] = float(a[0]) / 1000; log("hold " + a[0])
            elif op == "stats": stats(a[0])
            elif op == "save": (here / (a[0] + ".json")).write_bytes(conn["line"])
            done += 1
        time.sleep(0.05)
threading.Thread(target=control, daemon=True).start()
log("listening")
while True:
    c, _ = s.accept(); state["client"] = c
    conn.update(icons=set(), pictures=set(), worklist={}, first=None, last=None, epoch=None, full=False, drawn=False); log("connected")
    try:
        f = c.makefile("rb"); f.readline(); c.sendall(b"ok\n")
        while (raw := f.readline()):
            op = raw.split(b" ", 1)[0].strip().decode(); body = raw[len(op) + 1:]
            ops[op] += 1; size[op] += len(raw); biggest[op] = max(biggest[op], len(raw))
            if op == "icon":
                conn["icons"].add(json.loads(body)[0]); t = time.time(); conn["first"] = conn["first"] or t; conn["last"] = t
            elif op == "picture": conn["pictures"].add(json.loads(body)[0])
            elif op == "worklist":
                page = conn["worklist"] = json.loads(body); conn["line"] = body
                mark = (page.get("groupVisit"), len(page.get("operations", [])))
                if mark != conn["epoch"]: conn.update(epoch=mark, t0=time.time(), full=False, drawn=False)
                want = named(page)
                log(f"worklist {len(raw)} bytes, {len(page.get('operations', []))} recipes, pictures named={len(want)} never received={len(want - conn['pictures'])} missing icons={len(set(page.get('items', {})) - conn['icons'])} +{time.time() - conn['t0']:.1f}s")
                if page.get("operations") and not conn["drawn"] and len(want) >= sum(1 for o in page["operations"] if o.get("recipe")) - 0 and not (want - conn["pictures"]):
                    conn["drawn"] = True; log(f"ALL PICTURES named={len(want)} +{time.time() - conn['t0']:.1f}s")
            if op in ("icon", "worklist") and conn["worklist"].get("items") and not conn["full"] and not (set(conn["worklist"]["items"]) - conn["icons"]):
                conn["full"] = True; log(f"ALL ICONS items={len(conn['worklist']['items'])} +{time.time() - conn['t0']:.1f}s")
            if state["hold"]: time.sleep(state["hold"])
            c.sendall(b"ok\n")
    except OSError as e: log(f"closed {e}")
    log("disconnected")
