"""Verify Eco Mapello's annotated subset against the unmodified TrashNet archive."""
import csv
import hashlib
import pathlib
import sys
import zipfile
from collections import Counter

source = pathlib.Path(sys.argv[1])
if hashlib.sha256(source.read_bytes()).hexdigest() != "0bf472790f8b20e5c950d5b5012a9d38af0d3392efd65f8ce171334fc16b07c2":
    sys.exit("Unexpected dataset. Verify the archive before training.")
with pathlib.Path(__file__).with_name("objects.csv").open(newline="") as stream:
    samples = list(csv.DictReader(stream))
seen = {}
splits = Counter()
with zipfile.ZipFile(source) as archive:
    for row in samples:
        path, label, split = row["path"], row["label"], row["split"]
        if label not in {"bottle", "jar", "can", "cardboard", "paper", "tray", "unknown"}:
            sys.exit(f"Invalid label for {path}")
        digest = hashlib.sha256(archive.read("dataset-resized/" + path)).digest()
        if digest in seen:
            sys.exit(f"Duplicate image in {path} and {seen[digest]}")
        seen[digest] = path
        splits[split] += 1
if splits != {"train": 587, "validation": 149, "test": 150}:
    sys.exit(f"Unexpected split counts {splits}")
print(f"{len(seen)} unique images, {dict(splits)}")
