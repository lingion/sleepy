"""把逐屏上滑得到的截图拼成一张长图。

每屏已裁掉系统栏。页面自带的固定顶栏和底栏在每屏位置不变，
拼接时只取中间滚动的部分，底栏在最后补一次。
"""
import numpy as np
from PIL import Image

SAME_ROW = 2.0      # 同一行平均灰度差低于此值视为相同
MAX_ERROR = 4.0     # 重叠区平均灰度差上限，超过即认为没对上
MIN_OVERLAP = 0.2   # 重叠至少占滚动区的比例


def _gray(image: Image.Image) -> np.ndarray:
    return np.asarray(image.convert("L"), dtype=np.int16)[:, ::4]


def _leading_true(flags: np.ndarray) -> int:
    return len(flags) if flags.all() else int(np.argmin(flags))


def fixed_edges(frames: list[np.ndarray]) -> tuple[int, int]:
    """所有相邻两屏都相同的顶部行数和底部行数。"""
    same = np.ones(frames[0].shape[0], dtype=bool)
    for a, b in zip(frames, frames[1:]):
        same &= np.abs(a - b).mean(axis=1) < SAME_ROW
    return _leading_true(same), _leading_true(same[::-1])


def scroll_offset(a: np.ndarray, b: np.ndarray) -> int:
    """滚动区从 a 到 b 上移的行数；找不到可信的重叠则报错。"""
    height = a.shape[0]
    best, best_error = 0, np.abs(a - b).mean()
    for d in range(1, int(height * (1 - MIN_OVERLAP))):
        error = np.abs(a[d:] - b[:height - d]).mean()
        if error < best_error:
            best, best_error = d, error
    if best_error > MAX_ERROR:
        raise ValueError(f"相邻两屏没有对上，最小误差 {best_error:.1f}")
    return best


def same_frame(a: Image.Image, b: Image.Image) -> bool:
    """两屏基本一致，说明已经滑到底。"""
    return a.size == b.size and bool(np.abs(_gray(a) - _gray(b)).mean() < 0.05)


def stitch(images: list[Image.Image]) -> Image.Image:
    if len(images) == 1:
        return images[0]
    frames = [_gray(i) for i in images]
    top, bottom = fixed_edges(frames)
    width, height = images[0].size
    end = height - bottom
    parts = [images[0].crop((0, 0, width, end))]
    for prev, cur, image in zip(frames, frames[1:], images[1:]):
        d = scroll_offset(prev[top:end], cur[top:end])
        if d:
            parts.append(image.crop((0, end - d, width, end)))
    if bottom:
        parts.append(images[-1].crop((0, end, width, height)))
    out = Image.new("RGB", (width, sum(p.height for p in parts)))
    y = 0
    for part in parts:
        out.paste(part, (0, y))
        y += part.height
    return out
