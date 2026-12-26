package com.lingion.sleepy.util

/**
 * 网格卡片里一段文字的外观。
 *
 * @param scale 字号系数, 叠加在网格整体缩放之上
 * @param maxLines 最多显示几行, 超出以省略号收尾
 * @param x 水平位置, 0 = 贴左, 0.5 = 居中, 1 = 贴右
 * @param y 垂直位置, 0 = 贴顶, 0.5 = 居中, 1 = 贴底
 */
data class GridTextSpec(
    val scale: Float,
    val maxLines: Int,
    val x: Float,
    val y: Float,
)

/** 网格卡片两段文字的外观: 课程名与副信息(教室或教师)。默认值即改动前的固定样式。 */
data class GridCardTextSpec(
    val name: GridTextSpec = GridTextSpec(scale = 1f, maxLines = 6, x = 0.5f, y = 0.5f),
    val sub: GridTextSpec = GridTextSpec(scale = 1f, maxLines = 2, x = 0.5f, y = 1f),
)
