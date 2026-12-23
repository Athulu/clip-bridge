#!/usr/bin/env python3
"""Wypisuje nieudane testy z emulatora, bo Gradle podaje w logu tylko ścieżkę do raportu."""
import pathlib
import xml.etree.ElementTree as ET

root = pathlib.Path(__file__).parent.parent / "app/build/outputs/androidTest-results/connected"
for report in sorted(root.rglob("*.xml")):
    for case in ET.parse(report).iter("testcase"):
        for problem in [*case.findall("failure"), *case.findall("error")]:
            lines = (problem.text or problem.get("message") or "").strip().splitlines()
            print(f"\nNIE PRZESZEDŁ {case.get('classname')}.{case.get('name')} ({case.get('time')} s)")
            print("\n".join(lines[:40]))
