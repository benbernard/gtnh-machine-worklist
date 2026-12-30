#!/usr/bin/env python3
"""Puts a plain item stack in the test player's inventory, or removes a slot. Run only while the world is closed.

usage: perfstock.py list | clear SLOT | SLOT ITEM DAMAGE COUNT
"""
import sys
from pathlib import Path

import nbtlib
from nbtlib import Byte, Compound, Short

world = Path.home() / "gtnh-worklist-test/prism/instances/GT New Horizons 2.8.4/.minecraft/saves/New World"
level = nbtlib.load(world / "level.dat")
ids = {str(e["K"])[1:]: int(e["V"]) for e in level["FML"]["ItemData"] if str(e["K"]).startswith("\x02")}
names = {v: k for k, v in ids.items()}
inventory = level["Data"]["Player"]["Inventory"]
if sys.argv[1] == "list":
    for item in inventory:
        print(int(item["Slot"]), names.get(int(item["id"])), int(item["Damage"]), int(item["Count"]))
    sys.exit()
slot = int(sys.argv[2] if sys.argv[1] == "clear" else sys.argv[1])
for item in [i for i in inventory if int(i["Slot"]) == slot]:
    inventory.remove(item)
if sys.argv[1] != "clear":
    inventory.append(
        Compound({"Slot": Byte(slot), "id": Short(ids[sys.argv[2]]), "Count": Byte(int(sys.argv[4])), "Damage": Short(int(sys.argv[3]))})
    )
level.save()
print("saved", len(inventory), "stacks")
