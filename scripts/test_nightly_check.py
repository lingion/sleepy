"""Exercise Nightly decisions without contacting GitHub."""
from datetime import datetime, timedelta, timezone
import subprocess
import unittest
from unittest.mock import Mock

from nightly_check import decide


NOW = datetime(2026, 12, 23, 18, 30, tzinfo=timezone.utc)
SHA = "a" * 40


def run(days, sha=SHA, conclusion="success"):
    return dict(id=days, head_sha=sha, conclusion=conclusion,
                run_started_at=(NOW - timedelta(days=days)).isoformat())


def jobs(gradle="success", catalog="success"):
    return {"jobs": [
        {"name": "check-changes", "conclusion": "success"},
        {"name": "gradle-build", "conclusion": gradle},
        {"name": "catalog-check", "conclusion": catalog},
    ]}


class NightlyCheckTest(unittest.TestCase):
    def scheduled(self, runs, *responses):
        self.api = Mock(side_effect=[{"workflow_runs": runs}, *responses])
        return decide("schedule", "main", SHA, NOW, self.api)[0]

    def test_manual_always_runs_without_history(self):
        api = Mock()
        self.assertTrue(decide("workflow_dispatch", "feature/test", SHA, NOW, api)[0])
        api.assert_not_called()

    def test_first_run_and_changed_revision(self):
        self.assertTrue(self.scheduled([]))
        self.assertTrue(self.scheduled([run(1, sha="b" * 40)], jobs()))

    def test_skips_only_after_both_jobs_pass_for_same_revision(self):
        self.assertFalse(self.scheduled([run(1)], jobs()))
        self.assertIn("branch=main", self.api.call_args_list[0].args[0])
        self.assertTrue(self.scheduled([run(1)], jobs(catalog="skipped")))
        self.assertTrue(self.scheduled([run(1)], {"jobs": []}))

    def test_skips_do_not_reset_weekly_timer(self):
        skipped = jobs("skipped", "skipped")
        self.assertFalse(self.scheduled([run(6), run(1)], skipped, jobs()))
        self.assertTrue(self.scheduled([run(1), run(7)], skipped))
        self.assertTrue(self.scheduled([run(1)], skipped))

    def test_failed_or_cancelled_run_retries_despite_earlier_success(self):
        for conclusion in ("failure", "cancelled", "timed_out"):
            with self.subTest(conclusion=conclusion):
                self.assertTrue(self.scheduled([run(1, conclusion=conclusion), run(2)]))

    def test_history_errors_fall_back_to_building(self):
        api = Mock(side_effect=subprocess.TimeoutExpired("gh", 20))
        self.assertTrue(decide("schedule", "main", SHA, NOW, api)[0])
        self.assertTrue(self.scheduled([run(1)], {"unexpected": []}))
