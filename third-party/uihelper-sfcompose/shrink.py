#!/usr/bin/env python3
# SPDX-License-Identifier: Apache-2.0
"""Shrink published Glasmio GSFC1 assets without modifying the symbol renderer."""
import argparse
from fnmatch import fnmatchcase
import gzip
import hashlib
import json
from pathlib import Path
import re
import shutil

DIRECTORY = Path("glasmio/sfcompose")
KEEP_DIRECTORY = Path("glasmio/sfcompose-keep")
CANDIDATE_DIRECTORY = Path("glasmio/sfcompose-candidates")
CATALOG = "symbols/index.json"
SELECTION = "symbols/resource-selection.json.sfgz"
SHARD_SIZE = 1024 * 1024
LITERAL = re.compile(r'"([a-zA-Z0-9.-]+)"')
XML_TEXT = re.compile(r">\s*([a-zA-Z0-9.-]+)\s*<")


def compress(data):
    return gzip.compress(data, compresslevel=6, mtime=0)


def encode(document):
    return compress(json.dumps(document, separators=(",", ":"), ensure_ascii=False).encode())


class Archive:
    def __init__(self, directory):
        self.directory = directory
        index = (directory / "index.sfc").read_bytes()
        self.fingerprint = hashlib.sha256(index).hexdigest()
        lines = gzip.decompress(index).decode().splitlines()
        if not lines or lines[0] != "GSFC1":
            raise ValueError("Unsupported Glasmio asset index")
        self.records = {}
        for line in lines[1:]:
            path, shard, offset, length = line.split("\t")
            if path in self.records:
                raise ValueError(f"Duplicate payload: {path}")
            self.records[path] = tuple(map(int, (shard, offset, length)))
        self.names = {}
        for line in gzip.decompress((directory / "names.sfc").read_bytes()).decode().splitlines():
            alias, _, target = line.partition("\t")
            self.names[alias] = target or alias

    def read(self, path):
        shard, offset, length = self.records[path]
        if offset < 0 or length <= 0 or offset + length > SHARD_SIZE:
            raise ValueError(f"Invalid payload bounds: {path}")
        with (self.directory / f"{shard}.sfc").open("rb") as stream:
            stream.seek(offset)
            data = stream.read(length)
        if len(data) != length:
            raise ValueError(f"Truncated payload: {path}")
        return data

    def document(self, path):
        return json.loads(gzip.decompress(self.read(path)))


def source_names(paths):
    names = set()
    for path in paths:
        source = path.read_text(encoding="utf-8")
        names.update(LITERAL.findall(source))
        if path.suffix == ".xml":
            names.update(XML_TEXT.findall(source))
    return names


def keep_names(archive, input_dir, keep):
    """Read runtime-name declarations from the host and merged library assets."""
    patterns = set(keep)
    for path in sorted((input_dir / KEEP_DIRECTORY).rglob("*.txt")):
        for line in path.read_text(encoding="utf-8").splitlines():
            pattern = line.partition("#")[0].strip()
            if pattern:
                patterns.add(pattern)
    selected = set()
    for pattern in sorted(patterns):
        matches = {name for name in archive.names if fnmatchcase(name, pattern)}
        if not matches:
            raise ValueError(f"Unknown explicitly retained symbol or pattern: {pattern}")
        selected.update(matches)
    return selected


def closure(archive, requested):
    catalog = archive.document(CATALOG)
    selection = archive.document(SELECTION)
    if catalog["formatVersion"] != 1 or selection["formatVersion"] != 1:
        raise ValueError("Unsupported Glasmio symbol metadata")
    canonical = set(catalog["symbols"])
    if not set(archive.names.values()) <= canonical:
        raise ValueError("Name catalog references unknown symbols")
    locales = set(catalog["source"]["localizations"]) | {"rtl"}
    # SFCompose may select a localized symbol or an RTL counterpart at runtime.
    family = {}
    for name in canonical:
        base, _, suffix = name.rpartition(".")
        if suffix in locales and base in canonical:
            family.setdefault(base, set()).add(name)
            family.setdefault(name, set()).add(base)
    rtl = selection["rightToLeftNames"]
    for name, other in rtl.items():
        if name in canonical and other in canonical:
            family.setdefault(name, set()).add(other)
            family.setdefault(other, set()).add(name)

    selected = set()
    pending = [archive.names[name] for name in requested]
    payloads = {CATALOG, SELECTION}
    # Shared high-legibility textures are small, and can be used by any symbol.
    payloads.update(path for path in archive.records if path.startswith("symbols/fill-images/"))
    while pending:
        name = pending.pop()
        if name in selected:
            continue
        selected.add(name)
        pending.extend(family.get(name, ()))
        path = f"symbols/{name}.json"
        payloads.add(path)
        # Follow variant assets transitively, including locale/appearance variants.
        pending_payloads = [path]
        while pending_payloads:
            for variant in archive.document(pending_payloads.pop()).get("systemVariants", ()):
                asset = variant.get("asset")
                if asset and asset not in payloads:
                    if asset not in archive.records:
                        raise ValueError(f"Missing system variant: {asset}")
                    payloads.add(asset)
                    pending_payloads.append(asset)
    catalog["symbols"] = sorted(selected)
    # Keep the small resource-selection metadata verbatim to preserve renderer behavior.
    return selected, payloads, catalog


def write_archive(archive, directory, selected, payloads, catalog):
    directory.mkdir(parents=True)
    records = []
    buffer = bytearray()
    shard = 0

    def flush():
        nonlocal shard
        if buffer:
            (directory / f"{shard}.sfc").write_bytes(buffer)
            buffer.clear()
            shard += 1

    for path in sorted(payloads):
        data = encode(catalog) if path == CATALOG else archive.read(path)
        if not 0 < len(data) <= SHARD_SIZE:
            raise ValueError(f"Invalid payload size: {path}")
        if len(buffer) + len(data) > SHARD_SIZE:
            flush()
        records.append(f"{path}\t{shard}\t{len(buffer)}\t{len(data)}")
        buffer.extend(data)
    flush()
    (directory / "index.sfc").write_bytes(compress(("GSFC1\n" + "\n".join(records)).encode()))
    names = [alias if alias == target else f"{alias}\t{target}"
             for alias, target in sorted(archive.names.items()) if target in selected]
    (directory / "names.sfc").write_bytes(compress("\n".join(names).encode()))
    # Verify every retained payload against the published archive, not just the index.
    result = Archive(directory)
    if set(result.records) != payloads or not set(result.names.values()) <= selected:
        raise ValueError("Invalid output catalog")
    for path in payloads - {CATALOG}:
        if result.read(path) != archive.read(path):
            raise ValueError(f"Changed payload: {path}")
    return len(names), shard


def shrink(input_dir, output_dir, manifest, sources, keep):
    input_dir = input_dir.resolve()
    output_dir = output_dir.resolve()
    if input_dir == output_dir or output_dir in input_dir.parents or input_dir in output_dir.parents:
        raise ValueError("Input and output asset directories must not overlap")
    archive = Archive(input_dir / DIRECTORY)
    lines = manifest.read_text().splitlines()
    fingerprint = next(line.split(": ", 1)[1] for line in lines if line.startswith("# GSFC1 index SHA-256: "))
    if archive.fingerprint != fingerprint:
        raise ValueError("Unsupported Glasmio asset version: review the keep manifest or disable shrinking")
    required = {line.strip() for line in lines if line.strip() and not line.startswith("#")}
    missing = required - archive.names.keys()
    if missing:
        raise ValueError("Unknown explicitly retained symbols: " + ", ".join(sorted(missing)))
    candidates = source_names(sources)
    # Library AARs carry source-derived candidates, not their source trees.
    for path in (input_dir / CANDIDATE_DIRECTORY).rglob("*.txt"):
        candidates.update(path.read_text(encoding="utf-8").splitlines())
    requested = required | keep_names(archive, input_dir, keep) | (candidates & archive.names.keys())
    selected, payloads, catalog = closure(archive, requested)
    if not selected:
        raise ValueError("No selected Glasmio symbols")
    # The AGP transform owns this output only. Never edit its input or the Gradle cache.
    if output_dir.exists():
        shutil.rmtree(output_dir)
    def ignore(directory, names):
        return ["sfcompose"] if Path(directory) == input_dir / "glasmio" else []
    shutil.copytree(input_dir, output_dir, ignore=ignore)
    count, shards = write_archive(archive, output_dir / DIRECTORY, selected, payloads, catalog)
    before = sum(p.stat().st_size for p in (input_dir / DIRECTORY).glob("*.sfc"))
    after = sum(p.stat().st_size for p in (output_dir / DIRECTORY).glob("*.sfc"))
    print(f"Glasmio: {len(requested)} requested names, {len(selected)} canonical symbols, "
          f"{count} names/aliases, {shards} shards; {before:,} -> {after:,} bytes")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--input", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--manifest", type=Path, required=True)
    parser.add_argument("--sources-list", type=Path, required=True)
    parser.add_argument("--keep", action="append", default=[])
    args = parser.parse_args()
    shrink(args.input, args.output, args.manifest,
           [Path(line) for line in args.sources_list.read_text().splitlines()], args.keep)


if __name__ == "__main__":
    main()
