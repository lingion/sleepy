"""Skip only when this revision has a recent, successful full Nightly run."""
from datetime import datetime, timedelta, timezone
import json
import os
import subprocess
from urllib.parse import urlencode


def actions_api(path):
    result = subprocess.run(
        ["gh", "api", f"repos/{os.environ['GITHUB_REPOSITORY']}/actions/{path}"],
        check=True, capture_output=True, timeout=20,
    )
    return json.loads(result.stdout)


def decide(event, branch, sha, now, api=actions_api):
    if event != "schedule":
        return True, "手动触发，执行全量检查"

    query = urlencode({"branch": branch, "status": "completed", "per_page": 100})
    try:
        runs = api(f"workflows/nightly.yml/runs?{query}")["workflow_runs"]
        for run in sorted(runs, key=lambda r: r["run_started_at"], reverse=True):
            started = datetime.fromisoformat(run["run_started_at"].replace("Z", "+00:00"))
            if now - started >= timedelta(days=7):
                break
            if run["conclusion"] != "success":
                return True, "上次检查未成功，重新执行"

            # 两个下游任务都跳过时，整个 workflow 仍会显示成功。
            jobs = api(f"runs/{run['id']}/jobs?filter=latest")["jobs"]
            results = {job["name"]: job["conclusion"] for job in jobs}
            checks = (results.get("gradle-build"), results.get("catalog-check"))
            if checks == ("skipped", "skipped"):
                continue
            if checks != ("success", "success"):
                return True, "无法确认上次已完成全量检查"
            if run["head_sha"] != sha:
                return True, "上次全量检查后提交已变化"
            return False, f"最近 7 天已有相同提交的成功全量检查（运行 {run['id']}），跳过"
    except (OSError, subprocess.SubprocessError, KeyError, TypeError, ValueError) as exc:
        return True, f"查询历史失败（{type(exc).__name__}），执行全量检查"
    return True, "最近 7 天没有成功的全量检查"


if __name__ == "__main__":
    should_run, reason = decide(
        os.environ["GITHUB_EVENT_NAME"], os.environ["GITHUB_REF_NAME"],
        os.environ["GITHUB_SHA"], datetime.now(timezone.utc),
    )
    print(reason)
    with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as output:
        print(f"should_run={str(should_run).lower()}", file=output)
    with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as summary:
        print(reason, file=summary)
