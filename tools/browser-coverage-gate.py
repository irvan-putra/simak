#!/usr/bin/env python3
"""Fail unless the browser run covered every range it reported.

The figure per file is the thing to read: V8 records coverage only for the functions a page
entered, so a total is not comparable across changes. What is comparable is a file against
itself: if the page enters a function and leaves one of its ranges at zero, that is a gap, and
this gate refuses it. No exclusions, no threshold below the whole report, and a missing report is
a failure rather than "not measured yet".

    python3 tools/browser-coverage-gate.py coverage-browser.json
"""
import json
import pathlib
import sys


def main():
    path = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else "coverage-browser.json")
    if not path.exists():
        print(f"browser coverage gate: {path} is missing; the harness did not run")
        return 1
    report = json.loads(path.read_text())
    files = report.get("files") or []
    if not files:
        print("browser coverage gate: the report names no files, so it measured nothing")
        return 1

    short = [f for f in files if f["covered"] != f["total"]]
    for f in files:
        print(f"  {f['file']} {f['covered']}/{f['total']}")
    if short:
        print("browser coverage gate: ranges uncovered:")
        for f in short:
            print(f"  {f['file']} {f['total'] - f['covered']} of {f['total']} uncovered")
        return 1
    print(f"browser coverage gate: {len(files)} files, every range covered")
    return 0


if __name__ == "__main__":
    sys.exit(main())
