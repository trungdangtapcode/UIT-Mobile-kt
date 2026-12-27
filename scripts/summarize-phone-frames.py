#!/usr/bin/env python3
"""Read Android gfxinfo framestats from stdin and emit aggregate timings only."""

import csv
import json
import math
import sys


def summarize(lines):
    """Keep completed regular frames. Deadlines are optional on older builds."""
    durations = []
    skipped = 0
    deadlines = 0
    missed = 0
    header = None
    for row in csv.reader(lines):
        if not row:
            continue
        if row[0] == "---PROFILEDATA---":
            header = None
            continue
        if row[0] == "Flags":
            header = [name.strip() for name in row]
            continue
        if header is None or not row[0].isdecimal():
            continue
        values = dict(zip(header, row))
        try:
            start = int(values["IntendedVsync"])
            end = int(values["FrameCompleted"])
            flags = int(values["Flags"])
        except (KeyError, ValueError):
            skipped += 1
            continue
        if flags or start <= 0 or end <= start or end >= 2**63 - 1:
            skipped += 1
            continue
        durations.append((end - start) / 1_000_000)
        try:
            deadline = int(values.get("FrameDeadline", "0"))
        except ValueError:
            continue
        if start < deadline < 2**63 - 1:
            deadlines += 1
            missed += int(end > deadline)
    if not durations:
        raise ValueError("No completed regular frames. Open UIT Mobile, interact with it and collect framestats again.")
    durations.sort()

    def percentile(q):
        return round(durations[math.ceil(len(durations) * q) - 1], 3)

    return {
        "frames": len(durations),
        "excluded_frames": skipped,
        "p50_ms": percentile(0.50),
        "p95_ms": percentile(0.95),
        "max_ms": round(durations[-1], 3),
        "frames_with_deadline": deadlines,
        "completed_after_deadline": missed if deadlines else None,
    }


if __name__ == "__main__":
    try:
        print(json.dumps(summarize(sys.stdin), indent=2))
    except (ValueError, csv.Error) as error:
        sys.exit(str(error))
