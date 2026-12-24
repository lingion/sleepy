#!/usr/bin/env python3
"""界面审计截图：同一批页面按指定的材质风格和深浅色各截一遍。

复用 scripts/retake_screenshots.py 的导航、导入演示数据与截图逻辑，
这里只负责切换主题和更换输出目录。只在 CI 的一次性模拟器上运行。
"""
import argparse
import json
import time
from pathlib import Path

import retake_screenshots as base


_dump_ui_once = base.dump_ui


def dump_ui_with_retry(*args, **kwargs):
    """界面未静止时 uiautomator 会不生成文件，稍等再试，避免整组截图作废。"""
    for attempt in range(5):
        try:
            return _dump_ui_once(*args, **kwargs)
        except RuntimeError:
            if attempt == 4:
                raise
            time.sleep(3)


base.dump_ui = dump_ui_with_retry


def launch() -> None:
    base.adb("shell", "monkey", "-p", base.RELEASE_PACKAGE, "-c", "android.intent.category.LAUNCHER", "1")
    time.sleep(3)


def console_token() -> str:
    hello = base._console_http("POST", "/v1/hello")
    token = (hello.get("data") or {}).get("token") or hello.get("token")
    if not token:
        raise RuntimeError(f"控制台没有返回令牌: {hello}")
    return token


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--style", choices=["classic", "liquid_glass"], required=True)
    ap.add_argument("--mode", choices=["light", "dark"], required=True)
    ap.add_argument("--apk", type=Path, required=True)
    args = ap.parse_args()

    base.SCREENSHOTS_DIR = base.REPO_ROOT / "ui-audit" / f"{args.style}-{args.mode}"
    base.SCREENSHOTS_DIR.mkdir(parents=True, exist_ok=True)
    base.ensure_emulator_running()
    base.install_release_apk(args.apk)
    # 系统与应用两处都设，避免对话框窗口和小组件跟着系统走成另一种颜色。
    base.adb("shell", "cmd", "uimode", "night", "yes" if args.mode == "dark" else "no")
    launch()
    base.import_demo_schedule()

    want = {"ui_style": args.style, "theme_mode": args.mode}
    base._console_http("POST", "/v1/data/prefs", want, token=console_token())
    time.sleep(2)  # 偏好异步落盘，等写完再冷启动
    base.adb("shell", "am", "force-stop", base.RELEASE_PACKAGE)
    launch()
    dump = json.dumps(base._console_http("GET", "/v1/data/prefs", token=console_token()), ensure_ascii=False)
    for key, value in want.items():
        if key not in dump or value not in dump:
            raise RuntimeError(f"主题没有生效: {key} 应为 {value}")

    failed = []
    for screen in base.SCREENS:
        if screen.name == "theme-dark":  # 它会改主题，深色已由本脚本整体覆盖
            continue
        try:
            base.run_screen(screen)
        except Exception as exc:  # 单页失败不影响其余页面，最后统一报错
            print(f"[!!] {screen.name}: {exc}")
            failed.append(screen.name)
    if failed:
        print("失败页面: " + ", ".join(failed))
    return 1 if failed else 0


if __name__ == "__main__":
    raise SystemExit(main())
