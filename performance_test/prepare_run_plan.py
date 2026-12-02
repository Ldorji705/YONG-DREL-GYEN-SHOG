#!/usr/bin/env python3
"""Makes a per-run copy of "Lottery Test Plan.jmx" for a non-GUI load run. The saved plan is not changed.
   prepare_run_plan.py <in.jmx> <out.jmx> <users> <ramp-up s> <duration s>
Sets threads / ramp-up / Loop Count = infinite (-1) / scheduler on / duration, and disables View Results Tree.

Properties are created if they are missing: when "Specify thread lifetime" is unticked, the JMeter GUI
does not save ThreadGroup.scheduler or ThreadGroup.duration at all. (Without this, the first version of
this script produced an infinite run: loops = -1 with no duration.)"""
import sys, xml.etree.ElementTree as ET

src, dst, users, ramp, dur = sys.argv[1:6]
tree = ET.parse(src)


def set_prop(parent, kind, name, value):
    # The GUI may have saved the same setting as intProp, stringProp or boolProp: remove any of them first
    for p in list(parent):
        if p.get("name") == name and p.tag.endswith("Prop"):
            parent.remove(p)
    p = ET.SubElement(parent, f"{kind}Prop", name=name)
    p.text = value


groups = list(tree.iter("ThreadGroup"))
assert groups, "no Thread Group in the plan"
for tg in groups:
    set_prop(tg, "string", "ThreadGroup.num_threads", users)
    set_prop(tg, "string", "ThreadGroup.ramp_time", ramp)
    set_prop(tg, "bool", "ThreadGroup.scheduler", "true")
    set_prop(tg, "string", "ThreadGroup.duration", dur)
    set_prop(tg, "string", "ThreadGroup.delay", "0")
    loop = next(e for e in tg.iter("elementProp") if e.get("name") == "ThreadGroup.main_controller")
    # GUI files store loops as intProp or stringProp; replace either with an int -1
    for p in list(loop):
        if p.get("name") in ("LoopController.loops", "LoopController.continue_forever"):
            loop.remove(p)
    set_prop(loop, "bool", "LoopController.continue_forever", "false")
    set_prop(loop, "int", "LoopController.loops", "-1")
for rc in tree.iter("ResultCollector"):
    if rc.get("guiclass") == "ViewResultsFullVisualizer":
        rc.set("enabled", "false")
tree.write(dst, encoding="UTF-8", xml_declaration=True)

# Safety check: refuse to produce a plan that would run forever.
check = ET.parse(dst)
for tg in check.iter("ThreadGroup"):
    props = {p.get("name"): p.text for p in tg.iter() if p.get("name")}
    assert props.get("ThreadGroup.scheduler") == "true" and props.get("ThreadGroup.duration") == dur, props
print(f"plan copy: {users} users, {ramp} s ramp-up, {dur} s duration, infinite loops, View Results Tree disabled")
