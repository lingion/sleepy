#!/usr/bin/env python3
"""用 README 截图合成首页总览图 00-overview.png。

    python3 scripts/build_overview.py [截图目录]
"""
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
BACKGROUND = (238, 232, 244)  # 比截图底色深一档，卡片边缘才看得清
PRIMARY, TEXT, MUTED = (103, 80, 164), (28, 27, 31), (110, 105, 120)
WIDTH, MARGIN, GAP, COLUMNS = 2400, 100, 48, 3
PHONE_RATIO = 2.05  # 手机截图统一露出的高宽比，长图只取开头

SECTIONS = [
    ("三种课表视图", [
        ("01-schedule-week.png", "周视图", "按天列出整周课程"),
        ("02-schedule-grid.png", "网格视图", "按节次排开，一眼看清空档"),
        ("03-today.png", "今日视图", "只看今天要上的课"),
    ]),
    ("五种桌面小组件", [
        ("widget-weekgrid.png", "本周网格", ""),
        ("widget-weekview.png", "本周周视图", ""),
        ("widget-weeklist.png", "本周列表", ""),
        ("widget-today.png", "今日课程", ""),
        ("widget-twoday.png", "最近两天", ""),
    ]),
    ("导入、提醒与作息", [
        ("25-schools.png", "教务直连", "登录学校教务系统导入课表"),
        ("22-reminder.png", "课程提醒", "每日总览、课前提醒、上课勿扰"),
        ("07-edit-table-auto.png", "自动作息", "填好时长和课间，自动排出每节时间"),
    ]),
]
FONTS = {
    True: ["/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc", "/System/Library/Fonts/STHeiti Medium.ttc"],
    False: ["/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc", "/System/Library/Fonts/STHeiti Light.ttc"],
}


def font(size: int, bold=False):
    for path in FONTS[bold]:
        if Path(path).exists():
            return ImageFont.truetype(path, size)
    raise SystemExit("缺少中文字体，Linux 请安装 fonts-noto-cjk")


def card(path: Path, width: int) -> Image.Image:
    """缩放到指定宽度；小组件自带圆角，手机截图裁成统一高宽比并加圆角。"""
    image = Image.open(path).convert("RGBA")
    is_widget = path.name.startswith("widget-")
    if not is_widget:
        image = image.crop((0, 0, image.width, min(image.height, round(image.width * PHONE_RATIO))))
    height = round(image.height * width / image.width)
    image = image.resize((width, height), Image.LANCZOS)
    if is_widget:
        return image
    mask = Image.new("L", image.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, width - 1, height - 1), 36, fill=255)
    image.putalpha(mask)
    return image


def build(shots: Path) -> Image.Image:
    canvas = Image.new("RGB", (WIDTH, 9000), BACKGROUND)
    draw = ImageDraw.Draw(canvas)
    draw.text((MARGIN, MARGIN), "Sleepy · 轻课表", font=font(96, True), fill=TEXT)
    draw.text((MARGIN, MARGIN + 130), "无广告、数据存在本机的 Android 课表", font=font(44), fill=MUTED)
    y = MARGIN + 250
    width = (WIDTH - 2 * MARGIN - (COLUMNS - 1) * GAP) // COLUMNS
    for title, items in SECTIONS:
        draw.rounded_rectangle((MARGIN, y + 8, MARGIN + 14, y + 72), 7, fill=PRIMARY)
        draw.text((MARGIN + 40, y), title, font=font(60, True), fill=TEXT)
        y += 120
        bottoms = [y] * COLUMNS
        for name, head, note in items:
            image = card(shots / name, width)
            column = bottoms.index(min(bottoms))  # 每张放进当前最短的一列，高矮不一也不留大空
            x, top = MARGIN + column * (width + GAP), bottoms[column]
            canvas.paste(image, (x, top), image)
            draw.text((x + 8, top + image.height + 22), head, font=font(40, True), fill=TEXT)
            draw.text((x + 8, top + image.height + 78), note, font=font(32), fill=MUTED)
            bottoms[column] += image.height + (150 if note else 110)
        y = max(bottoms) + 40
    return canvas.crop((0, 0, WIDTH, y))


if __name__ == "__main__":
    folder = Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / "docs/screenshots"
    build(folder).save(folder / "00-overview.png", optimize=True)
