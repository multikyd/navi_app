"""Restore runtime META-INF resources lost during APK repackaging."""
import argparse
import re
from zipfile import ZipFile


def signature(name):
  return name == "stamp-cert-sha256" or bool(re.fullmatch(
    r"META-INF/[^/]+\.(?:MF|SF|RSA|DSA|EC)", name, re.IGNORECASE))


def restore(current, reference, output):
  if output.resolve() in (current.resolve(), reference.resolve()):
    raise ValueError("Output must be separate from input APKs")
  with ZipFile(current) as source, ZipFile(reference) as previous:
    names = set(source.namelist())
    missing = [info for info in previous.infolist()
               if info.filename not in names and info.filename.startswith("META-INF/")
               and not signature(info.filename)]
    with ZipFile(output, "w") as dest:
      for info in source.infolist():
        if not signature(info.filename):
          dest.writestr(info, source.read(info))
      for info in missing:
        dest.writestr(info, previous.read(info))
  with ZipFile(output) as restored, ZipFile(reference) as previous:
    for info in previous.infolist():
      if info.filename.startswith("META-INF/") and not signature(info.filename):
        if restored.read(info.filename) != previous.read(info.filename):
          raise ValueError("Runtime metadata differs: " + info.filename)
  return len(missing)


if __name__ == "__main__":
  from pathlib import Path
  parser = argparse.ArgumentParser(description=__doc__)
  parser.add_argument("current", type=Path)
  parser.add_argument("reference", type=Path)
  parser.add_argument("output", type=Path)
  args = parser.parse_args()
  print("Restored", restore(args.current, args.reference, args.output), "runtime metadata entries")
