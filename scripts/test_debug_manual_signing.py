"""Manual branch builds must reach the trusted signer in the same run."""
import json
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch

import debug_ci
import debug_sign
from test_debug_ci import CONTEXT, event

ROOT = Path(__file__).resolve().parents[1]
PREFIX = "lingion/sleepy/.github/workflows/debug-apk.yml@refs/heads/"


class ManualSigningTest(unittest.TestCase):
    def setUp(self):
        self.context = dict(CONTEXT, ref="refs/heads/fix/build-network",
                            workflow_ref=PREFIX + "fix/build-network")
        self.run = dict(id=100, run_number=20, run_attempt=1,
                        event="workflow_dispatch", head_sha=CONTEXT["sha"],
                        head_branch="fix/build-network", status="in_progress", conclusion=None,
                        path=".github/workflows/debug-apk.yml",
                        repository={"full_name": "lingion/sleepy"})
        self.pr = {
            "number": 123, "state": "open", "merge_commit_sha": "d" * 40,
            "head": {"sha": "c" * 40},
            "base": {"ref": "main", "repo": {"full_name": "lingion/sleepy"}},
        }
        self.jobs = [{"jobs": [{"name": "assemble-debug", "conclusion": "success"}]}]

    def current(self, payload=None, **context):
        def api(path):
            return self.pr if "/pulls/" in path else self.run

        with patch.object(debug_sign, "api", side_effect=api), patch.object(
                debug_sign.subprocess, "check_output", return_value=json.dumps(self.jobs)):
            return debug_sign.current_build(payload or event(), dict(self.context, **context))

    def test_selected_branch_is_officially_signed_without_changing_source_or_abi(self):
        for inputs in ({}, {"ref": "c" * 40, "abi": "armeabi-v7a"},
                       {"ref": "refs/pull/123/merge", "abi": "universal"}):
            payload = event()
            payload["inputs"] = inputs
            with self.subTest(inputs=inputs):
                plan = self.current(payload)["expected_plan"]
                self.assertEqual(plan["source_ref"], inputs.get("ref", CONTEXT["sha"]))
                self.assertEqual(plan["abi"], inputs.get("abi", "all"))
                self.assertEqual(plan["workflow_ref"], self.context["workflow_ref"])

    def test_branch_context_cannot_authorize_other_events_repositories_or_workflows(self):
        for changes in (
                {"event_name": "push"}, {"event_name": "pull_request_target"},
                {"repository": "contributor/sleepy"}, {"repository": "Lingion/Sleepy"},
                {"workflow_ref": PREFIX.replace("debug-apk.yml", "other.yml") + "fix/build-network"},
                {"workflow_ref": PREFIX.replace("refs/heads/", "refs/tags/") + "v1"},
                {"workflow_ref": PREFIX},
                {"ref": "refs/heads/different"},
                {"workflow_ref": PREFIX + "different", "ref": "refs/heads/different"}):
            with self.subTest(changes=changes), self.assertRaises(ValueError):
                self.current(**changes)

    def test_manual_signer_checks_run_attempt_and_successful_build(self):
        for changes in ({"run_attempt": 2}, {"head_sha": "d" * 40}, {"head_branch": "other"}):
            original = dict(self.run)
            self.run.update(changes)
            with self.subTest(changes=changes), self.assertRaises(ValueError):
                self.current()
            self.run = original
        self.jobs[0]["jobs"][0]["conclusion"] = "failure"
        with self.assertRaises(ValueError):
            self.current()

    def test_branch_caller_uses_main_signer_and_main_tooling(self):
        build = (ROOT / ".github/workflows/debug-apk.yml").read_text()
        caller = build.split("  sign-debug:", 1)[1]
        self.assertIn("github.event_name == 'workflow_dispatch'", caller)
        self.assertIn("uses: lingion/sleepy/.github/workflows/debug-sign.yml@main", caller)
        signer = (ROOT / ".github/workflows/debug-sign.yml").read_text()
        self.assertIn("ref: refs/heads/main", signer)
        self.assertNotIn("ref: ${{ github.workflow_sha }}", signer)


class ManualMergeRefPipelineTest(unittest.TestCase):
    """真实 merge 提交依次经过 plan、prepare、package、sign；不手写构建信息。"""
    BUILD_CERT, OFFICIAL_CERT = "e" * 64, "f" * 64

    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.source = self.root / "source"
        self.source.mkdir()
        self.git("init", "-q", "-b", "main")
        self.commit("base")
        self.git("checkout", "-q", "-b", "feature")
        self.head = self.commit("feature")
        self.git("checkout", "-q", "main")
        self.main = self.commit("main")
        # GitHub 的 refs/pull/N/merge：第一父提交是目标分支，第二父提交是 PR head。
        self.git("merge", "-q", "--no-ff", "--no-edit", "feature")
        self.merge = self.git("rev-parse", "HEAD")
        self.payload = event()
        self.payload["inputs"] = {"ref": "refs/pull/552/merge", "abi": "all"}

    def git(self, *args):
        return subprocess.check_output([
            "git", "-C", str(self.source), "-c", "user.name=t", "-c", "user.email=t@example.invalid",
            "-c", "commit.gpgsign=false", *args], text=True).strip()

    def commit(self, name):
        (self.source / name).write_text(name)
        self.git("add", name)
        self.git("commit", "-q", "-m", name)
        return self.git("rev-parse", "HEAD")

    def inspect(self, path):
        abi = path.parent.name if path.parent.name in debug_ci.ABIS else path.stem
        official = self.root / "official" in path.parents
        return {"application_id": "com.lingion.sleepy.debug", "version_code": 1, "version_name": "test",
                "debuggable": True, "native_abis": [] if abi == "universal" else [abi],
                "certificate_sha256": self.OFFICIAL_CERT if official else self.BUILD_CERT}

    def build(self):
        plan = debug_ci.prepare_source(self.source, debug_ci.make_plan(self.payload, CONTEXT))
        apks = self.root / "apks"
        apks.mkdir()
        elements = []
        for abi in debug_ci.ABIS:
            (apks / f"{abi}.apk").write_bytes(abi.encode())
            elements.append({"outputFile": f"{abi}.apk", "filters": [] if abi == "universal" else [
                {"filterType": "ABI", "value": abi}]})
        (apks / "output-metadata.json").write_text(json.dumps({
            "variantName": "debug", "applicationId": "com.lingion.sleepy.debug", "elements": elements}))
        bundle = self.root / "bundle"
        debug_ci.package_apks(apks, bundle, plan, plan["source_sha"], "ephemeral", self.inspect,
                              expected_certificate=self.BUILD_CERT)
        first = json.loads((bundle / debug_ci.ABIS[0] / "build-info.json").read_text())
        (bundle / "summary-info.json").write_text(json.dumps({**first, "abi": plan["abi"]}))
        return bundle

    def sign(self, bundle, **manual_pr):
        run = dict(id=100, run_number=20, run_attempt=1, event="workflow_dispatch",
                   head_sha=CONTEXT["sha"], head_branch="main", status="in_progress", conclusion=None,
                   path=".github/workflows/debug-apk.yml", repository={"full_name": "lingion/sleepy"},
                   expected_plan=debug_ci.make_plan(self.payload, CONTEXT),
                   manual_pr={"number": 552, "head_sha": self.head, "merge_sha": self.merge, **manual_pr})
        return debug_sign.sign_bundle(
            bundle, self.root / "official", run, self.root / "key", self.OFFICIAL_CERT,
            inspector=self.inspect,
            signer=lambda source, target, keystore: target.write_bytes(source.read_bytes() + b" signed"))

    def assert_rejected(self, bundle, message, **manual_pr):
        with self.assertRaisesRegex(ValueError, message):
            self.sign(bundle, **manual_pr)
        self.assertFalse((self.root / "official").exists())

    def test_merge_ref_build_is_signed_with_the_identity_of_the_real_merge_commit(self):
        self.assertEqual(set(self.sign(self.build())), set(debug_ci.ABIS))
        for path in ("summary-info.json", *(f"{abi}/build-info.json" for abi in debug_ci.ABIS)):
            info = json.loads((self.root / "official" / path).read_text())
            with self.subTest(path=path):
                self.assertEqual(info["pr_number"], "552")
                self.assertEqual(info["pr_head_sha"], self.head)
                self.assertEqual(info["main_sha"], self.main)
                self.assertEqual(info["merge_sha"], self.merge)
                self.assertEqual(info["source_sha"], self.merge)
                self.assertEqual(info["base_repository"], "lingion/sleepy")

    def test_api_identity_must_match_the_built_merge_commit(self):
        bundle = self.build()
        for changes, message in (
                ({"number": 553}, "Manual PR build identity"),
                ({"merge_sha": "9" * 40}, "Manual PR build identity"),
                ({"head_sha": "9" * 40}, "ABI manual PR identity")):
            with self.subTest(changes=changes):
                self.assert_rejected(bundle, message, **changes)

    def test_one_abi_with_missing_or_different_pr_identity_blocks_every_signature(self):
        bundle = self.build()
        path = bundle / "x86_64/build-info.json"
        original = json.loads(path.read_text())
        for field, values in (("pr_number", (None, 553, "553")), ("pr_head_sha", (None, "9" * 40)),
                              ("merge_sha", (None, "9" * 40))):
            for value in values:
                path.write_text(json.dumps({**original, field: value}))
                with self.subTest(field=field, value=value):
                    self.assert_rejected(bundle, "ABI .*identity differs from bundle")

    def test_summary_alone_or_whole_bundle_cannot_claim_another_pr_identity(self):
        bundle = self.build()
        summary = bundle / "summary-info.json"
        everywhere = [summary, *(bundle / abi / "build-info.json" for abi in debug_ci.ABIS)]
        for paths, message in (([summary], "ABI build identity"), (everywhere, "ABI manual PR identity")):
            for field in ("pr_head_sha", "merge_sha"):
                originals = {path: path.read_text() for path in paths}
                for path, text in originals.items():
                    path.write_text(json.dumps({**json.loads(text), field: "9" * 40}))
                with self.subTest(files=len(paths), field=field):
                    self.assert_rejected(bundle, message)
                for path, text in originals.items():
                    path.write_text(text)

    def test_merge_ref_that_is_not_a_two_parent_merge_is_not_built(self):
        self.git("checkout", "-q", "--detach", self.head)
        with self.assertRaisesRegex(ValueError, "two-parent merge"):
            debug_ci.prepare_source(self.source, debug_ci.make_plan(self.payload, CONTEXT))

    def test_other_manual_refs_never_claim_a_pr_identity(self):
        for ref in (self.merge, "main", "refs/pull/552/head"):
            self.payload["inputs"]["ref"] = ref
            plan = debug_ci.prepare_source(self.source, debug_ci.make_plan(self.payload, CONTEXT))
            with self.subTest(ref=ref):
                self.assertEqual(plan["source_sha"], self.merge)
                for field in ("pr_number", "pr_head_sha", "main_sha", "merge_sha", "base_repository"):
                    self.assertNotIn(field, plan)


if __name__ == "__main__":
    unittest.main()
