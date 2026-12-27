"""Check the release job graph and the files crossing its job boundaries."""
from pathlib import Path
import re
import unittest


ROOT = Path(__file__).resolve().parents[1]


def jobs(filename):
    workflow = (ROOT / '.github/workflows' / filename).read_text()
    _, body = workflow.split('\njobs:\n', 1)
    parts = re.split(r'^  ([a-z0-9-]+):$', body, flags=re.MULTILINE)
    return dict(zip(parts[1::2], parts[2::2]))


class ReleaseWorkflowTest(unittest.TestCase):
    def setUp(self):
        self.release = jobs('release.yml')
        self.shots = jobs('readme-screenshots.yml')

    def test_release_pr_compiles_the_screenshot_variant_in_ci(self):
        ci = jobs('ci.yml')
        assemble = ci['android-assemble']
        self.assertIn("startsWith(github.head_ref, 'release/')", assemble)
        self.assertIn(':app:assembleRelease', assemble)
        self.assertIn(':app:assembleDebug -Psleepy.screenshots=true', assemble)
        self.assertIn('app-x86_64-debug.apk', assemble)
        self.assertIn('name: android-unit-test-results', ci['android-unit-test'])
        self.assertIn('name: release-checks', self.release['build'])

    def test_build_tests_then_produces_both_variants_before_capture(self):
        self.assertIn('build', self.release)
        build = self.release['build']
        for task in (':app:testDebugUnitTest', ':app:lintDebug', ':liquid-glass-runtime:testAndroidHostTest'):
            self.assertLess(build.index(task), build.index(':app:assembleRelease'))
            self.assertLess(build.index(task), build.index(':app:assembleDebug'))
        self.assertIn('app-x86_64-debug.apk', build)
        self.assertIn('name: release-debug-apk', build)
        self.assertIn('name: release-apks', build)
        self.assertIn('set(ABIS[:-1]).issubset', build)
        self.assertNotIn('gh release create', build)
        self.assertIn('needs: build', self.release['screenshots'])
        self.assertIn('apk_artifact: release-debug-apk', self.release['screenshots'])

    def test_only_standalone_capture_builds_its_own_apk(self):
        self.assertIn('!inputs.apk_artifact', self.shots['build'])
        self.assertIn("github.event.label.name == 'screenshots'", self.shots['build'])
        capture = self.shots['capture']
        self.assertIn("needs.build.result == 'success'", capture)
        self.assertIn("needs.build.result == 'skipped' && inputs.apk_artifact", capture)
        self.assertIn("inputs.apk_artifact || 'readme-apk'", capture)
        self.assertIn('--apk "$GITHUB_WORKSPACE/apk/app-x86_64-debug.apk"', capture)
        self.assertIn('needs: capture', self.shots['overview'])

    def test_release_checks_new_images_and_signed_files_before_publishing(self):
        publish = self.release['release']
        self.assertIn('needs: [build, screenshots]', publish)
        self.assertNotIn('assemble', publish)
        for check in ('name: release-apks', 'sha256sum -c', 'name: readme-screenshots',
                      'validate_readme_assets.py', 'import-shots.py'):
            self.assertLess(publish.index(check), publish.index('gh release create'))
        self.assertNotIn('continue-on-error', publish)
        self.assertIn('dist/*', publish)

    def test_only_published_releases_update_both_image_repositories(self):
        self.assertIn('sync-screenshots', self.release)
        sync = self.release['sync-screenshots']
        self.assertIn('needs: release', sync)
        self.assertIn('docs/screenshots', sync)
        self.assertIn('src/assets/screenshots', sync)
        self.assertIn('git push origin HEAD:refs/heads/main', sync)

    def test_images_reach_main_without_a_branch_or_pull_request(self):
        sync = self.release['sync-screenshots']
        for leftover in ('gh pr ', 'screenshots/$GITHUB_REF_NAME', 'refs/heads/$branch'):
            self.assertNotIn(leftover, sync)
        self.assertNotIn('merge-readme-screenshots', jobs('ci.yml'))

    def test_only_the_latest_release_commits_and_only_images_in_its_folder(self):
        sync = self.release['sync-screenshots']
        push = sync.index('git push origin HEAD:refs/heads/main')
        for guard in ('releases/latest', 'git diff --cached --quiet',
                      'grep -Ev "^$TARGET/[^/]+[.]png$"', 'git commit'):
            self.assertLess(sync.index(guard), push)

    def test_push_retries_on_top_of_a_main_that_moved(self):
        sync = self.release['sync-screenshots']
        push = sync.index('git push origin HEAD:refs/heads/main')
        self.assertLess(push, sync.index('git fetch origin main'))
        self.assertLess(sync.index('git fetch origin main'), sync.index('git rebase FETCH_HEAD'))
        self.assertNotIn('--force', sync)

    def test_retry_rechecks_latest_and_stops_cleanly_on_conflict(self):
        sync = self.release['sync-screenshots']
        push = sync.index('git push origin HEAD:refs/heads/main')
        self.assertEqual(sync.count('releases/latest'), 2)
        self.assertLess(push, sync.rindex('releases/latest'))
        self.assertLess(sync.rindex('releases/latest'), sync.index('git fetch origin main'))
        self.assertIn('if ! git rebase FETCH_HEAD; then', sync)
        self.assertLess(sync.index('git rebase FETCH_HEAD'), sync.index('git rebase --abort'))

    def test_image_scope_check_fails_when_listing_staged_files_fails(self):
        sync = self.release['sync-screenshots']
        self.assertIn('staged=$(git diff --cached --name-only)', sync)
        self.assertIn('grep -Ev "^$TARGET/[^/]+[.]png$" <<<"$staged"', sync)
