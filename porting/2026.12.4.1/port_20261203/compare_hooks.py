from collections import Counter
import csv
from pathlib import Path
import sys

def calls(path):
    with Path(path).open(encoding="utf-8-sig",newline="") as stream:
        rows=csv.DictReader(stream,delimiter="\t")
        return Counter(call for row in rows for call in row["helpers"].split(" | ") if call)

before, after=map(calls,sys.argv[1:3])
print(f"Old unique native-to-custom calls={len(before)}, new={len(after)}")
print("Previous calls with no equivalent symbol in the new APK:")
for symbol in sorted(before.keys()-after.keys()):
    print(f"{before[symbol]}\t{symbol}")
print("Previous calls with fewer native entry points in the new APK:")
for symbol in sorted(before.keys()&after.keys()):
    if before[symbol]>after[symbol]:
        print(f"{before[symbol]} -> {after[symbol]}\t{symbol}")
