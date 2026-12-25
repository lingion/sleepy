#!/usr/bin/env python3
"""界面审计截图：同一批页面按指定的材质风格和深浅色各截一遍。

复用 scripts/retake_screenshots.py 的导航、导入演示数据与截图逻辑，
这里只负责切换主题和更换输出目录。只在 CI 的一次性模拟器上运行。
"""
import argparse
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

_tap_text_once = base.tap_text
missed: list[str] = []


TABS = {"今日", "课表", "课表管理", "我的"}  # 已在该页时再点一次，界面本来就不变


def signature() -> list:
    return [(n.text, n.desc, n.bounds) for n in base.dump_ui()]


def tap_text_recorded(text: str, *args, **kwargs) -> bool:
    """记下没点到、或点到了但界面没反应的入口：不记就会把错页当成对的。"""
    before = signature()
    ok = _tap_text_once(text, *args, **kwargs)
    if ok and text not in TABS:
        for _ in range(3):
            time.sleep(1)
            if signature() != before:
                break
            print(f"[!!] 点了 {text} 但界面没变，再点一次")
            node = base.find_node(base.dump_ui(), text)
            if node:
                base.tap(*node.center)
        else:
            time.sleep(1)
            ok = signature() != before
    if not ok and text != "今日":  # go_home 的兜底点击不算
        missed.append(text)
    return ok


base.tap_text = tap_text_recorded


def page(name: str, *steps) -> base.Screen:
    """字符串是要点的文字，SCROLL 是上滑一屏。"""
    return base.Screen(name, f"x-{name}.png",
                       steps=[s if isinstance(s, tuple) else ("tap_text", s) for s in steps])


SCROLL = ("swipe", 540, 1800, 540, 600)

# 原脚本没有覆盖、但界面有改动的页面；长页另截下半部分。
EXTRA_SCREENS = [
    page("schedule-display", "我的", "课表设置"),
    page("schedule-display-bottom", "我的", "课表设置", SCROLL, SCROLL),
    page("backup", "我的", "备份与恢复"),
    page("about-middle", "我的", "关于", SCROLL),
    page("about-bottom", "我的", "关于", SCROLL, SCROLL, SCROLL),
    page("general-bottom", "我的", "通用", SCROLL, SCROLL),
    page("reminder-bottom", "我的", "提醒", SCROLL, SCROLL),
    page("reminder-tables", "我的", "提醒", "需要提醒的课表"),
    page("widget-bottom", "我的", "小组件", SCROLL, SCROLL),
    page("widget-gallery", "我的", "小组件", "添加或管理桌面小组件", "添加小组件"),
    page("theme-bottom", "我的", "外观与主题", SCROLL, SCROLL),
    page("theme-editor", "我的", "外观与主题", "新建主题"),
    page("period-tables", "我的", "作息表数"),
    page("edit-table-manual-bottom", "我的", "作息表数", "新建作息表", SCROLL),
    page("edit-schedule", "课表管理", "当前课表"),
    page("add-table", "课表管理", "添加课表"),
    page("add-course-manual", "课表管理", "添加课程", "手动添加课程"),
    page("add-course-existing", "课表管理", "添加课程", "从现有课表"),
    page("share-schedule", "课表", "分享课表"),
    page("switch-schedule", "课表", "切换课表"),
    page("edit-course", "课表", "大学英语", "编辑这节课"),
    page("export-bottom", "课表管理", "备份与导出", SCROLL, SCROLL),
]


# 提醒总开关默认关闭，页面大部分内容不显示；打开后按两种提醒形态各截完整一遍。
REMINDER_ON = {
    "reminder_master": True, "before_class_enabled": True, "daily_reminder": True,
    "today_reminder": True, "tomorrow_reminder": True, "holiday_reminder_rules_enabled": True,
}
REMINDER_STATES = [
    ({**REMINDER_ON, "before_class_mode": mode},
     [page(f"reminder-{mode}-{n}", "我的", "提醒", *([SCROLL] * n)) for n in range(5)])
    for mode in ("banner", "fluid")
]


def device_online() -> bool:
    return base.adb("get-state", check=False).stdout.strip() == "device"


def capture(screen) -> bool:
    """截一页，入口没点到就重来一次；仍不对则改名留作排查，不混进正常结果。"""
    target = base.SCREENSHOTS_DIR / screen.file
    for attempt in range(2):
        missed.clear()
        try:
            base.run_screen(screen)
            if not missed:
                return True
            print(f"[!!] {screen.name}: 没点到 {missed}")
        except Exception as exc:  # 单页失败不影响其余页面，最后统一报错
            print(f"[!!] {screen.name}: {exc}")
        if target.exists():
            target.replace(target.with_name("failed-" + target.name))
        if not device_online():
            break
    return False


def launch() -> None:
    base.adb("shell", "monkey", "-p", base.RELEASE_PACKAGE, "-c", "android.intent.category.LAUNCHER", "1")
    time.sleep(3)


def console_token() -> str:
    hello = base._console_http("POST", "/v1/hello")
    token = (hello.get("data") or {}).get("token") or hello.get("token")
    if not token:
        raise RuntimeError(f"控制台没有返回令牌: {hello}")
    return token


def apply_prefs(want: dict) -> None:
    """写偏好后冷启动，并确认真的生效。"""
    base._console_http("POST", "/v1/data/prefs", want, token=console_token())
    time.sleep(2)  # 偏好异步落盘，等写完再冷启动
    base.adb("shell", "am", "force-stop", base.RELEASE_PACKAGE)
    launch()
    got = base._console_http("GET", "/v1/data/prefs", token=console_token())
    values = (got.get("data") or got).get("values", {})
    for key, value in want.items():
        if values.get(key) != value:
            raise RuntimeError(f"偏好没有生效: {key} 应为 {value}，实际 {values.get(key)}")


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--style", choices=["classic", "liquid_glass"], required=True)
    ap.add_argument("--mode", choices=["light", "dark"], required=True)
    ap.add_argument("--apk", type=Path, required=True)
    args = ap.parse_args()

    base.SCREENSHOTS_DIR = base.REPO_ROOT / "ui-audit" / f"{args.style}-{args.mode}"
    base.SCREENSHOTS_DIR.mkdir(parents=True, exist_ok=True)
    base.ensure_emulator_running()
    # 模拟器桌面卡死时的"无响应"弹窗会盖住应用：不再弹出，并关掉已经弹出的。
    base.adb("shell", "settings", "put", "global", "hide_error_dialogs", "1")
    base.adb("shell", "am", "broadcast", "-a", "android.intent.action.CLOSE_SYSTEM_DIALOGS", check=False)
    base.install_release_apk(args.apk)
    # 系统与应用两处都设，避免对话框窗口和小组件跟着系统走成另一种颜色。
    base.adb("shell", "cmd", "uimode", "night", "yes" if args.mode == "dark" else "no")
    launch()
    base.import_demo_schedule()

    apply_prefs({"ui_style": args.style, "theme_mode": args.mode})

    failed = []
    # theme-dark 会改主题，深色已由本脚本整体覆盖。
    screens = [s for s in base.SCREENS if s.name != "theme-dark"] + EXTRA_SCREENS
    base.adb("shell", "pm", "grant", base.RELEASE_PACKAGE, "android.permission.POST_NOTIFICATIONS", check=False)
    for prefs, group in [({}, screens), *REMINDER_STATES]:
        # 续跑时只补缺的
        todo = [s for s in group if not (base.SCREENSHOTS_DIR / s.file).exists()]
        if todo and prefs:
            apply_prefs(prefs)
        for screen in todo:
            if capture(screen):
                (base.SCREENSHOTS_DIR / f"failed-{screen.file}").unlink(missing_ok=True)
                continue
            failed.append(screen.name)
            if not device_online():
                print("[!!] 模拟器已掉线，剩余页面留给下一台补截")
                return 1
    if failed:
        print("失败页面: " + ", ".join(failed))
    return 1 if failed else 0


if __name__ == "__main__":
    raise SystemExit(main())
