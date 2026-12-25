#!/usr/bin/env python3
"""在一次性模拟器上拍 README 和官网用的截图，供 .github/workflows/readme-screenshots.yml 调用。

    python3 scripts/readme_shots.py phone  --apk app-x86_64-debug.apk
    python3 scripts/readme_shots.py tablet --apk app-x86_64-debug.apk --theme dark

浅色图放在输出目录，深色图同名放在它的 dark/ 子目录。
演示数据和虚拟时钟都通过 debug 包的本地控制台写入，结果可重复。
会清空 debug 包的数据，所以只操作 SERIAL 指定的模拟器，不碰真机。
已有的图不重拍，换一台模拟器可以接着补；任何一页没拍到、出现重复图或深浅不对，
退出码都为 1；没拍到的页会把当时的画面存为 failed-*.png。
"""
import argparse
import hashlib
import io
import json
import re
import subprocess
import sys
import time
import urllib.error
import urllib.request
import xml.etree.ElementTree as ET
from dataclasses import dataclass, field
from datetime import datetime, timedelta, timezone
from pathlib import Path

import numpy as np
from PIL import Image

from scroll_stitch import same_frame, stitch

SERIAL = "emulator-5554"
PKG = "com.lingion.sleepy.debug"
CODE = "com.lingion.sleepy"
FIXTURES = Path(__file__).parent / "fixtures"
# 第 7 周周三上午，正在上第 3 节
NOW = datetime(2026, 10, 21, 10, 20, tzinfo=timezone(timedelta(hours=8)))
# 名称与 dp 尺寸：周小组件取手机上占满四格的宽度，课名才放得下
WIDGETS = {"today": (300, 176), "twoday": (300, 206), "weeklist": (380, 170),
           "weekview": (380, 170), "weekgrid": (380, 540)}
BASE_PREFS = {
    "ui_style": "classic", "theme_mode": "light", "show_view_switcher": True,
    "update_check_enabled": False, "conflict_style": "rail", "reminder_master": False,
}
REMINDER_PREFS = {
    "reminder_master": True, "daily_reminder": True, "tomorrow_reminder": True,
    "before_class_enabled": True, "before_class_minutes": 15, "class_dnd_enabled": True,
}


# ---- 设备 ----

def adb(*args, data=None, check=True, timeout=60) -> bytes:
    done = subprocess.run(["adb", "-s", SERIAL, *args], input=data, capture_output=True, timeout=timeout)
    if check and done.returncode:
        raise RuntimeError(f"adb {' '.join(args)}: {done.stderr.decode(errors='replace').strip()}")
    return done.stdout


def shell(command: str, **kwargs) -> str:
    return adb("shell", command, **kwargs).decode(errors="replace")


def online() -> bool:
    return adb("get-state", check=False).strip() == b"device"


def dump() -> list[ET.Element]:
    """当前窗口的全部控件。动画没停时 uiautomator 不产出文件，稍等重试。"""
    for _ in range(6):
        shell("rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml", check=False)
        xml = adb("exec-out", "cat", "/sdcard/ui.xml", check=False)
        if xml.startswith(b"<?xml"):
            nodes = list(ET.fromstring(xml).iter("node"))
            if any(n.get("package") == PKG for n in nodes):
                return nodes
            # 系统弹窗（例如桌面无响应）挡在前面
            shell("am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS", check=False)
        time.sleep(2)
    raise RuntimeError("读不到应用界面")


def label(node) -> str:
    return node.get("text") or node.get("content-desc") or ""


def bounds(node) -> tuple[int, ...]:
    return tuple(map(int, re.findall(r"-?\d+", node.get("bounds"))))


def find(nodes, text: str, lowest=False):
    hits = [n for n in nodes if label(n) == text] or [n for n in nodes if text in label(n)]
    hits = [n for n in hits if bounds(n)[3] > bounds(n)[1]]
    if not hits:
        return None
    return max(hits, key=lambda n: bounds(n)[1]) if lowest else hits[0]


class Screen:
    """屏幕尺寸与系统栏位置，截图时裁掉系统栏。"""

    def __init__(self):
        self.width, self.height = Image.open(io.BytesIO(adb("exec-out", "screencap", "-p"))).size
        self.top, self.bottom = 0, self.height
        frames = re.findall(r"type=(statusBars|navigationBars)\s+frame=\[(\d+),(\d+)\]\[(\d+),(\d+)\]",
                            shell("dumpsys window displays"))
        for kind, _, y1, _, y2 in frames:
            if kind == "statusBars":
                self.top = max(self.top, int(y2))
            elif int(y1) > self.height // 2:
                self.bottom = min(self.bottom, int(y1))
        if not self.top or self.bottom == self.height:
            raise RuntimeError(f"没有读到系统栏位置: {frames}")

    def shot(self) -> Image.Image:
        image = Image.open(io.BytesIO(adb("exec-out", "screencap", "-p"))).convert("RGB")
        return image.crop((0, self.top, self.width, self.bottom))

    def scroll(self, up=0.35):
        """慢速上滑屏高的 up 倍（负数为下滑），松手时不带惯性。"""
        # 落点在卡片左内边距里：再往左不在列表范围内，再往右会按住滑条
        x, y = self.width // 18, int(self.height * (0.75 if up > 0 else 0.35))
        shell(f"input swipe {x} {y} {x} {int(y - self.height * up)} 1500")
        time.sleep(1.2)

    def to_top(self):
        before = self.shot()
        for _ in range(8):
            self.scroll(-0.4)
            after = self.shot()
            if same_frame(before, after):
                return
            before = after

    def long_shot(self, limit: int) -> Image.Image:
        frames = [self.shot()]
        while len(frames) < limit:
            self.scroll()
            frame = self.shot()
            if same_frame(frames[-1], frame):
                break
            frames.append(frame)
        return stitch(frames)


# ---- 应用 ----

def console(method: str, path: str, body=None, token=None) -> dict:
    """调用应用内调试控制台。冷启动后约 8 秒才开始监听。"""
    request = urllib.request.Request(
        "http://127.0.0.1:3737" + path, method=method,
        data=json.dumps(body or {}).encode() if method == "POST" else None,
        headers={"Content-Type": "application/json", **({"X-Sleepy-Token": token} if token else {})})
    for attempt in range(30):
        try:
            with urllib.request.urlopen(request, timeout=20) as response:
                reply = json.load(response)
            break
        except urllib.error.HTTPError as e:
            raise RuntimeError(f"{path}: {e.code} {e.read().decode(errors='replace')[:300]}")
        except OSError:
            if attempt == 29:
                raise
            time.sleep(1)
    return reply.get("data") or reply


def api(method: str, path: str, body=None) -> dict:
    return console(method, path, body, token=console("POST", "/v1/hello")["token"])


def open_app():
    """在现有进程里重开主界面，回到初始页面并保留虚拟时钟。"""
    shell(f"am start -W -n {PKG}/{CODE}.MainActivity -f 0x10008000")
    time.sleep(2)


def restart(prefs: dict):
    """写偏好后冷启动，让外观类设置完全生效，再设好时钟。"""
    api("POST", "/v1/data/prefs", prefs)
    time.sleep(2)  # 偏好异步落盘
    shell(f"am force-stop {PKG}")
    open_app()
    saved = api("GET", "/v1/data/prefs")["values"]
    wrong = {k: saved.get(k) for k, v in prefs.items() if saved.get(k) != v}
    if wrong:
        raise RuntimeError(f"偏好没有生效: {wrong}")
    api("POST", "/v1/clock", {"mode": "absolute", "epochMs": int(NOW.timestamp() * 1000)})
    open_app()


def install(apk: Path, theme: str):
    adb("wait-for-device")
    shell("settings put global hide_error_dialogs 1")
    shell("settings put global heads_up_notifications_enabled 0")
    shell(f"cmd uimode night {'yes' if theme == 'dark' else 'no'}")
    adb("uninstall", PKG, check=False)
    adb("install", "-r", str(apk), timeout=300)
    shell(f"cmd package compile -m speed -f {PKG}", timeout=300)
    shell(f"cmd locale set-app-locales {PKG} --locales zh-CN")
    shell(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
    shell(f"dumpsys deviceidle whitelist +{PKG}")
    adb("forward", "tcp:3737", "tcp:3737")
    open_app()


def import_text(text: str) -> int:
    """导入一张课表。不传 name 时控制台会给表名加上「console:」前缀。"""
    name = re.search(r"^T([^|]+)\|", text, re.M).group(1)
    result = api("POST", "/v1/data/course", {"text": text, "name": name})
    if result.get("droppedLines") or result.get("warnings"):
        raise RuntimeError(f"演示课表没有完整导入: {result}")
    return result["tableId"]


def seed():
    demo = (FIXTURES / "readme_demo.txt").read_text()
    import_text(demo)
    lines = demo.splitlines()
    for name, start, keep in [("大三下学期", "2027-03-01", slice(3, 12)), ("考研自习", "2026-09-07", slice(8, 14))]:
        import_text("\n".join([lines[0], f"T{name}|{start}|18|12", "Nd", *lines[keep]]))

    def periods(starts):
        rows = []
        for node, start in enumerate(starts.split(), 1):
            hour, minute = map(int, start.split(":"))
            end = hour * 60 + minute + 45
            rows.append({"node": node, "start": start, "end": f"{end // 60:02d}:{end % 60:02d}"})
        return {"nodesPerDay": len(rows), "timeJson": json.dumps(rows)}

    morning = "08:00 08:55 10:00 10:55"
    for name, rest in [("夏季作息", " 14:30 15:25 16:30 17:25 19:30 20:25"),
                       ("冬季作息", " 14:00 14:55 16:00 16:55 19:00 19:55")]:
        api("POST", "/v1/data/timesetting", {"op": "create", "name": name, **periods(morning + rest)})


# ---- 页面 ----

@dataclass
class Page:
    file: str
    steps: list[str]                 # 依次点击的文字，第一项是底部导航
    expect: str                      # 到达后必须出现的文字
    screens: int = 1                 # 大于 1 时上滑拼接，最多这么多屏
    prefs: dict = field(default_factory=dict)  # 与 BASE_PREFS 不同的偏好
    rewind: bool = False             # 页面打开时会自动滚动，先回到顶部


# 只拍 Material 风格：云端模拟器系统版本低，液态玻璃的阴影会画错
PHONE = [
    Page("01-schedule-week.png", ["课表", "周视图"], "操作系统"),
    Page("02-schedule-grid.png", ["课表", "网格"], "操作系统"),
    Page("03-today.png", ["今日"], "操作系统"),
    Page("04-mine.png", ["我的"], "外观与主题"),
    Page("05-all-tables.png", ["我的", "课表数"], "考研自习"),
    Page("23-period-tables.png", ["我的", "作息表数"], "夏季作息"),
    Page("06-edit-table-manual.png", ["我的", "作息表数", "新建作息表"], "手动模式", 5),
    Page("07-edit-table-auto.png", ["我的", "作息表数", "新建作息表", "自动模式"], "自动模式", 9),
    Page("08-course-detail.png", ["课表", "周视图", "操作系统"], "编辑这节课"),
    Page("09-manage.png", ["课表管理"], "作息表管理"),
    Page("11-theme.png", ["我的", "外观与主题"], "主题", 4),
    Page("18-add-course.png", ["课表管理", "添加课程", "手动添加课程"], "课程基础信息", 8),
    Page("19-export.png", ["课表管理", "备份与导出"], "导出课表/作息表", 3),
    Page("20-add-table.png", ["课表管理", "添加课表"], "教务直连"),
    Page("24-course-list.png", ["我的", "课程数"], "课程清单", 5),
    Page("25-schools.png", ["课表管理", "添加课表", "教务直连"], "已支持"),
    Page("27-general.png", ["我的", "通用"], "语言", 3),
    Page("28-holiday.png", ["我的", "节假日与调休"], "节假日与调休", 2),
    Page("29-backup.png", ["我的", "备份与恢复"], "WebDAV", 2),
    Page("30-custom-theme.png", ["我的", "外观与主题", "新建主题"], "新建主题", 2),
    Page("32-widget-settings.png", ["我的", "小组件"], "全局外观", 3),
    Page("35-schedule-settings.png", ["我的", "课表设置"], "课表设置", 4),
    Page("39-edit-course.png", ["课表", "周视图", "操作系统", "编辑这节课"], "编辑课程", 8, rewind=True),
    Page("22-reminder.png", ["我的", "提醒"], "需要提醒的课表", 4, REMINDER_PREFS),
    Page("36-dark.png", ["课表", "网格"], "操作系统", 1, {"theme_mode": "dark"}),
]
CONFLICTS = [Page(f"31-conflict-{style}.png", ["课表", "网格"], "高等数学重修", 1, {"conflict_style": style})
             for style in ("rail", "stack", "fold")]
TABLET = [Page("33-tablet.png", [], "今日")]


def wait_for(text: str, seconds=20):
    """等目标文字出现且页面不再加载。"""
    deadline = time.time() + seconds
    while True:
        nodes = dump()
        if find(nodes, text) is not None and find(nodes, "加载中") is None:
            return
        if time.time() > deadline:
            seen = [label(n) for n in nodes if label(n)][:12]
            raise RuntimeError(f"没有等到「{text}」，页面上是 {seen}")
        time.sleep(1)


def tap(screen: Screen, text: str, is_tab: bool):
    for attempt in range(8):
        node = find(dump(), text, lowest=is_tab)
        if node is not None:
            x1, y1, x2, y2 = bounds(node)
            shell(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
            time.sleep(1.2)
            return
        if attempt >= 3:
            screen.scroll(0.25)
        else:
            time.sleep(1)
    raise RuntimeError(f"没有找到「{text}」")


def trim_blank(image: Image.Image, keep=60, least=200) -> Image.Image:
    """页面内容不满一屏时，裁掉底部的纯色空白。"""
    rows = np.asarray(image.convert("RGB"), dtype=np.int16)
    blank = (np.abs(rows - rows[-1, 0]).max(axis=(1, 2)) <= 2)[::-1]
    height = image.height if blank.all() else int(np.argmin(blank))
    return image.crop((0, 0, image.width, image.height - height + keep)) if least < height < image.height else image


class Session:
    def __init__(self, out: Path):
        self.out, self.failed = out, []
        self.screen = Screen()
        self.prefs = None

    def attempt(self, name: str, take):
        """拍一张并存盘，失败再试一次；仍失败则留下现场图继续下一张。"""
        target = self.out / name
        if target.exists():
            return
        failure = self.out / f"failed-{name}"
        for _ in range(2):
            try:
                take().save(target, optimize=True)
                failure.unlink(missing_ok=True)
                print(f"[ok] {name}", flush=True)
                return
            except Exception as e:  # 单张失败不影响其余，最后统一报错
                print(f"[!!] {name}: {e}", flush=True)
                if not online():
                    raise SystemExit("模拟器掉线，剩余页面留给下一台")
                self.screen.shot().save(failure)
        self.failed.append(name)

    def page(self, page: Page):
        def take():
            prefs = {**BASE_PREFS, **page.prefs}
            if prefs != self.prefs:
                self.prefs = None
                restart(prefs)
                self.prefs = prefs
            else:
                open_app()
            for index, text in enumerate(page.steps):
                tap(self.screen, text, is_tab=index == 0)
            wait_for(page.expect)
            time.sleep(1)
            if page.rewind:
                self.screen.to_top()
            return trim_blank(self.screen.long_shot(page.screens))
        self.attempt(page.file, take)

    def import_preview(self):
        """把待导入文本放进调试入口，打开添加课表时直接弹出预览。"""
        def take():
            text = (FIXTURES / "readme_demo.txt").read_text().replace("大三上学期", "教务导出")
            xml = ("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n"
                   f'<map>\n<string name="pending_text">{text}</string>\n</map>\n')
            restart(BASE_PREFS)
            shell(f"am force-stop {PKG}")
            shell(f"run-as {PKG} sh -c 'cat > shared_prefs/debug_import.xml'", data=xml.encode())
            self.prefs = None
            open_app()
            for index, step in enumerate(["课表管理", "添加课表"]):
                tap(self.screen, step, is_tab=index == 0)
            wait_for("导入到哪张课表")
            tap(self.screen, "创建新课表", is_tab=True)  # 与页面标题同名，取靠下的按钮
            wait_for("导入前确认")
            time.sleep(1)
            return self.screen.shot()
        self.attempt("26-import-preview.png", take)

    def conflicts(self):
        """临时建一张有冲突课程的课表并设为当前，拍完恢复。"""
        if all((self.out / p.file).exists() for p in CONFLICTS):
            return
        before = api("GET", "/v1/data/tables")["defaultTableId"]
        table = import_text((FIXTURES / "readme_conflict.txt").read_text())
        self.select_table(table)
        for page in CONFLICTS:
            self.page(page)
        self.select_table(before)
        api("POST", "/v1/data/table", {"op": "delete", "id": table})

    def select_table(self, table: int):
        api("POST", "/v1/data/table", {"op": "setDefault", "id": table})
        api("POST", "/v1/data/prefs", {"current_selected_table_id": table})
        self.prefs = None

    def widgets(self):
        """用生产渲染器按 WIDGETS 里的尺寸渲染小组件，取原始位图。"""
        restart(BASE_PREFS)
        shell("wm density 640")  # 提高位图清晰度，不影响 dp 尺寸
        time.sleep(3)
        for name, (width, height) in WIDGETS.items():
            def take(name=name, width=width, height=height):
                shell(f"am start -W -n {PKG}/{CODE}.widget.WidgetRenderActivity --es widget {name} "
                      f"--ei width {width} --ei height {height} -f 0x10008000")
                for _ in range(20):
                    data = adb("exec-out", f"run-as {PKG} cat files/widget_render/{name}.png", check=False)
                    if data.startswith(b"\x89PNG"):
                        return Image.open(io.BytesIO(data))
                    time.sleep(1)
                raise RuntimeError("渲染页没有写出图片")
            self.attempt(f"widget-{name}.png", take)
        shell("wm density reset")

    def duplicates(self) -> list[str]:
        seen, repeated = {}, []
        for png in sorted(self.out.glob("*.png")):
            digest = hashlib.sha256(png.read_bytes()).hexdigest()
            if digest in seen:
                repeated.append(f"{png.name} 与 {seen[digest]} 相同")
            seen.setdefault(digest, png.name)
        return repeated

    def wrong_theme(self) -> list[str]:
        """深色套应当整体偏暗，浅色套应当整体偏亮。"""
        wrong = []
        for png in sorted(self.out.glob("[!f]*.png")):
            dark = BASE_PREFS["theme_mode"] == "dark" or png.name == "36-dark.png"
            if (np.median(np.asarray(Image.open(png).convert("L"))) < 128) != dark:
                wrong.append(f"{png.name} 应为{'深' if dark else '浅'}色")
        return wrong


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("target", choices=["phone", "tablet"])
    parser.add_argument("--apk", type=Path, required=True)
    parser.add_argument("--theme", choices=["light", "dark"], default="light")
    parser.add_argument("--out", type=Path, default=Path("artifacts/readme-shots"))
    args = parser.parse_args()
    out = args.out / "dark" if args.theme == "dark" else args.out
    out.mkdir(parents=True, exist_ok=True)
    BASE_PREFS["theme_mode"] = args.theme

    install(args.apk, args.theme)
    seed()
    session = Session(out)
    if args.target == "tablet":
        for page in TABLET:
            session.page(page)
    else:
        for page in PHONE:
            if args.theme == "light" or "theme_mode" not in page.prefs:  # 深色套里 36-dark 与网格视图重复
                session.page(page)
        session.import_preview()
        session.conflicts()
        session.widgets()

    problems = session.failed + session.duplicates() + session.wrong_theme()
    if problems:
        print("未通过: " + "；".join(problems))
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
