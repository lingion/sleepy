# SPDX-License-Identifier: Apache-2.0
import gzip
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

from shrink import Archive, CANDIDATE_DIRECTORY, CATALOG, DIRECTORY, KEEP_DIRECTORY, SELECTION, encode, shrink


class SymbolShrinkerTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.assets = self.root / "input"
        directory = self.assets / DIRECTORY
        directory.mkdir(parents=True)
        payloads = {
            CATALOG: encode({
                "formatVersion": 1,
                "symbols": ["house", "house.ar", "house.rtl", "star", "unused"],
                "source": {"localizations": {"ar": 1}},
            }),
            SELECTION: encode({
                "formatVersion": 1,
                "rightToLeftNames": {"house": "house.rtl"},
                "flippableVariants": [],
            }),
            "symbols/house.json": encode({"systemVariants": [{"asset": "symbols/variants/house.json.gz"}]}),
            "symbols/house.ar.json": encode({}),
            "symbols/house.rtl.json": encode({}),
            "symbols/star.json": encode({}),
            "symbols/unused.json": encode({}),
            "symbols/variants/house.json.gz": encode({
                "variant": True,
                "systemVariants": [{"asset": "symbols/variants/nested.json.gz"}],
            }),
            "symbols/variants/nested.json.gz": encode({"variant": True}),
            "symbols/fill-images/index.json": encode({"images": []}),
        }
        shard = bytearray()
        index = ["GSFC1"]
        for path, data in sorted(payloads.items()):
            index.append(f"{path}\t0\t{len(shard)}\t{len(data)}")
            shard.extend(data)
        (directory / "0.sfc").write_bytes(shard)
        (directory / "index.sfc").write_bytes(gzip.compress("\n".join(index).encode()))
        (directory / "names.sfc").write_bytes(gzip.compress(
            b"home\thouse\nhouse\nhouse.ar\nhouse.rtl\nstar\nunused"
        ))
        (self.assets / "other.txt").write_text("unchanged")
        self.archive = Archive(directory)
        self.manifest = self.root / "manifest.txt"
        self.manifest.write_text(f"# GSFC1 index SHA-256: {self.archive.fingerprint}\nstar\n")
        self.source = self.root / "Icons.kt"
        self.source.write_text('SfIcon("home", null)')
        self.output = self.root / "output"

    def test_preserves_alias_locale_rtl_variant_and_non_symbol_assets(self):
        shrink(self.assets, self.output, self.manifest, [self.source], [])
        result = Archive(self.output / DIRECTORY)
        self.assertEqual(set(result.names), {"home", "house", "house.ar", "house.rtl", "star"})
        self.assertEqual(result.names["home"], "house")
        self.assertNotIn("symbols/unused.json", result.records)
        self.assertEqual(result.read("symbols/variants/house.json.gz"),
                         self.archive.read("symbols/variants/house.json.gz"))
        self.assertEqual(result.read("symbols/variants/nested.json.gz"),
                         self.archive.read("symbols/variants/nested.json.gz"))
        self.assertEqual(result.read(SELECTION), self.archive.read(SELECTION))
        self.assertEqual((self.output / "other.txt").read_text(), "unchanged")
        self.assertEqual(set(result.document(CATALOG)["symbols"]), {"house", "house.ar", "house.rtl", "star"})
        self.assertIn("unused", self.archive.names)

    def test_overlapping_paths_fail_before_deleting_or_copying_assets(self):
        for output in (self.assets, self.root, self.assets / "out", self.assets / "out" / ".."):
            with self.subTest(output=output), patch("shrink.shutil.rmtree") as delete, \
                    patch("shrink.shutil.copytree") as copy:
                with self.assertRaisesRegex(ValueError, "must not overlap"):
                    shrink(self.assets, output, self.manifest, [], [])
                delete.assert_not_called()
                copy.assert_not_called()

    def test_explicit_keep_for_dynamic_name(self):
        shrink(self.assets, self.output, self.manifest, [], ["unused"])
        self.assertEqual(set(Archive(self.output / DIRECTORY).names), {"star", "unused"})

    def test_unknown_keep_fails(self):
        with self.assertRaisesRegex(ValueError, "Unknown explicitly retained"):
            shrink(self.assets, self.output, self.manifest, [], ["not.a.symbol"])

    def test_merged_library_keep_files_and_dynamic_family(self):
        directory = self.assets / KEEP_DIRECTORY
        directory.mkdir(parents=True)
        (directory / "library.txt").write_text("# runtime names\nhouse.*\nunused # dynamic lookup\n")
        shrink(self.assets, self.output, self.manifest, [], [])
        self.assertEqual(set(Archive(self.output / DIRECTORY).names),
                         {"home", "house", "house.ar", "house.rtl", "star", "unused"})

    def test_unmatched_library_keep_pattern_fails(self):
        directory = self.assets / KEEP_DIRECTORY
        directory.mkdir(parents=True)
        (directory / "library.txt").write_text("missing.*\n")
        with self.assertRaisesRegex(ValueError, "Unknown explicitly retained"):
            shrink(self.assets, self.output, self.manifest, [], [])

    def test_binary_library_candidates_without_sources(self):
        directory = self.assets / CANDIDATE_DIRECTORY
        directory.mkdir(parents=True)
        (directory / "library.txt").write_text("home\nnot-a-symbol\n")
        shrink(self.assets, self.output, self.manifest, [], [])
        self.assertEqual(set(Archive(self.output / DIRECTORY).names),
                         {"home", "house", "house.ar", "house.rtl", "star"})

    def test_unknown_archive_version_fails(self):
        self.manifest.write_text("# GSFC1 index SHA-256: unknown\nstar\n")
        with self.assertRaisesRegex(ValueError, "Unsupported Glasmio asset version"):
            shrink(self.assets, self.output, self.manifest, [], [])


if __name__ == "__main__":
    unittest.main()
