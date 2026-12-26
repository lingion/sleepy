package com.lingion.sleepy.ui.component

import kotlin.math.max
import kotlin.math.min

/**
 * 三行表头几何模型(纯数据, 无 Compose 依赖, 可单测)。
 *
 * 用户定稿 2026-09-27: 三行文字是唯一呈现元素, 元素矩形 =
 *   top = 第一行顶, bottom = 第三行底,
 *   left = min(时间行左缘, 标签左缘), right = max(时间行右缘, 标签右缘)。
 * 卡片自适应这个矩形 — 有字的地方就是卡片, 禁止用轨道宽度撑出空白。
 *
 * u ∈ [-1, +1]: 滑杆值。端点异锚:
 *   u=-1 标签右缘贴时间块左缘; u=+1 标签左缘贴时间块右缘; u=0 标签中心=时间块中心。
 * 3W 只是滑杆行程 (标签可移动总量), 与卡片尺寸无关。
 */
data class PeriodHeaderMetrics(
    val startWidth: Float,
    val endWidth: Float,
    val labelWidth: Float,
    val showX: Boolean,
) {
    val timeMax: Float get() = max(startWidth, endWidth)
    val W: Float get() = startWidth
    val trackWidth: Float get() = 3f * startWidth

    /** 标签左缘原始坐标 (时间块左缘=0)。u=-1 → -labelWidth, u=+1 → timeMax, 线性。 */
    private fun rawLabelLeft(u: Float): Float =
        -labelWidth + (u + 1f) / 2f * (timeMax + labelWidth)

    /** 当前 u 的元素矩形 (实际墨迹) 宽度 = 卡片内容区应取的宽度。 */
    fun inkWidth(u: Float): Float {
        val labelLeft = rawLabelLeft(u)
        val left = min(0f, labelLeft)
        val right = max(timeMax, labelLeft + labelWidth)
        return right - left
    }
}

data class PeriodHeaderPlacement(
    /** L/R 时间块左缘最终 x (px, 相对元素矩形左缘)。 */
    val timeBaseLeft: Float,
    /** M 标签左缘最终 x (px)。 */
    val labelLeft: Float,
    /** 元素矩形总宽 (px) = 当前 u 的 [PeriodHeaderMetrics.inkWidth]。 */
    val contentWidth: Float,
) {
    fun scaledBy(factor: Float): PeriodHeaderPlacement =
        if (factor == 1f) this
        else PeriodHeaderPlacement(timeBaseLeft * factor, labelLeft * factor, contentWidth * factor)
}

/** 元素矩形左缘归零的排布: 谁在最左谁贴 0, 卡片宽 = 矩形宽。 */
internal fun PeriodHeaderMetrics.solvePlacement(u: Float): PeriodHeaderPlacement {
    val rawLabelLeft = -labelWidth + (u + 1f) / 2f * (timeMax + labelWidth)
    val inkLeft = min(0f, rawLabelLeft)
    val inkRight = max(timeMax, rawLabelLeft + labelWidth)
    return PeriodHeaderPlacement(
        timeBaseLeft = -inkLeft,
        labelLeft = rawLabelLeft - inkLeft,
        contentWidth = inkRight - inkLeft,
    )
}

/**
 * 整列统一排布 (用户定稿 2026-09-30):
 *   ① 卡片宽 = 对齐后全列文字的包络宽 — 全列一张宽, 不再逐行收口;
 *   ② 每行三元素以基准行 (最宽) 对应元素的 middle point 对齐 —
 *      时间中点对时间中点, 标签中点对标签中点, 行间固有错开保留。
 *
 * 实现: 每行先按自身 solvePlacement 解出元素中点 (相对各自元素矩形),
 * 再平移到基准行坐标系, 使对应中点重合。时间更宽而标签更窄的行平移后会越出基准行,
 * 所以最后按全列并集归零: 每行都落在 [0, contentWidth] 内, contentWidth 全列相同。
 */
internal fun solveColumnPlacement(
    rows: List<PeriodHeaderMetrics>,
    u: Float,
): List<PeriodHeaderPlacement> {
    if (rows.isEmpty()) return emptyList()
    val perRow = rows.map { it.solvePlacement(u) }
    // 基准行 = 包络最宽者 (与 legacyColumnWidthDp 同一"最宽"语义)
    var baseIdx = 0
    for (i in perRow.indices) {
        if (perRow[i].contentWidth > perRow[baseIdx].contentWidth) baseIdx = i
    }
    val base = perRow[baseIdx]
    val baseMetrics = rows[baseIdx]
    // 基准行元素中点 (矩形内坐标)
    val baseTimeMid = base.timeBaseLeft + baseMetrics.timeMax / 2f
    val baseLabelMid = base.labelLeft + baseMetrics.labelWidth / 2f
    val aligned = perRow.mapIndexed { i, p ->
        val m = rows[i]
        val timeMid = p.timeBaseLeft + m.timeMax / 2f
        val labelMid = p.labelLeft + m.labelWidth / 2f
        // 时间中点对齐 → 行整体平移量
        val shift = baseTimeMid - timeMid
        // 标签跟随自身中点对齐 (时间平移后标签中点若仍偏离基准, 用同一坐标系解标签 x)
        PeriodHeaderPlacement(
            timeBaseLeft = p.timeBaseLeft + shift,
            labelLeft = baseLabelMid - m.labelWidth / 2f,
            contentWidth = base.contentWidth,
        )
    }
    val left = aligned.minOf { min(it.timeBaseLeft, it.labelLeft) }
    val right = aligned.indices.maxOf { i ->
        max(aligned[i].timeBaseLeft + rows[i].timeMax, aligned[i].labelLeft + rows[i].labelWidth)
    }
    return aligned.map {
        PeriodHeaderPlacement(it.timeBaseLeft - left, it.labelLeft - left, contentWidth = right - left)
    }
}

/**
 * 三行表头自适应字号(纯函数, Compose / Widget 共享单一事实来源)。
 *
 * 用户 2026-09-29 v3 连续自适应:
 *   - 字号随卡宽/卡高连续变化, 上下限钳制可读区间 [label 11~16, time 10~14]
 *   - 圈圈/罗马/大写/阿拉伯/汉字 五样式统一字号 (汉字作参考, 字宽用 ink 实测)
 *   - 内容更长 → 卡片变宽 (上游 widthBudget 负责), 禁缩字号迁就
 *   - 卡宽不够装墨迹 (最坏兜底) → 等比回缩
 *
 * 算法:
 *   - (cardH + 2.5) / 3.75 = 标签字号上限 — 3.75 来自渲染行盒公式
 *     (三行行盒 = 2.5×time + 1.25×label, time=label-1), 保证三行严格分隔永不重叠
 *   - cardW / labelWidth  ≈ 实测当前字号; (cardW/labelWidth) × scale_per_char
 *     其中 label 字宽 / 字号 ≈ 1.0 (汉字参考, 其它样式 ≤ 1.0)
 *   - 取 min(高上限, 宽上限), 钳到 [MIN, MAX]
 *   - time = label - 1 (时间永远比标签小 1sp, 等距梯度)
 *
 * 输入/输出单位: **sp** — Compose 消费端直接 `.sp`, Widget 消费端用
 * `TypedValue.applyDimension(COMPLEX_UNIT_SP, ..., displayMetrics)` 自带 density 转换。
 * 三链在数学上等价, 与 density 无关。
 */
data class PeriodHeaderAdaptiveFont(val timeSize: Float, val labelSize: Float) {
    /** 总行高 = 行间距行高 + 内边距, 保留三行距总和 (sp). */
    val lineHeightSp: Float get() = max(timeSize * 1.25f, timeSize + 1f)

    /** 按用户的字号系数整体缩放。 */
    fun scaledBy(factor: Float): PeriodHeaderAdaptiveFont =
        if (factor == 1f) this else PeriodHeaderAdaptiveFont(timeSize * factor, labelSize * factor)

    /** 单行的字号约束输入 — 整列取最紧约束统一字号 (用户 2026-09-29 令). */
    data class RowConstraint(
        val inkWidthSp: Float,
        val timeMaxWidthSp: Float,
        val labelWidthSp: Float,
    )

    companion object {
        /** 可读区间上限 — Material titleSmall/labelLarge 区域, 老花眼舒适. */
        const val MAX_LABEL_SP = 16f
        const val MAX_TIME_SP = 14f
        /** 可读区间下限 — Material bodySmall 下限, 触底不再缩. */
        const val MIN_LABEL_SP = 11f
        const val MIN_TIME_SP = 10f
        /** 三行总占高 ↔ 单 label 字号之比。
         *  渲染侧 (PeriodHeaderCellContent) 每行行盒高 = font × lineHeight(1.25), 三行 = 2.5×timeSize + 1.25×labelSize。
         *  time=size-1 代入 → 2.5(label-1) + 1.25 label = 3.75 label - 2.5。
         *  此比 (3.75) 是渲染占高与字号的精确反比, 非估算。它能保证: labelSize 满足 heightCap 时,
         *  三行行盒总高恰等于 cardHeightSp, 永不重叠 (用户 2026-09-30 定稿二: 三行间距不可压缩为代价)。
         */
        private const val HEIGHT_TO_LABEL_RATIO = 3.75f
        /** 基准字号 — 墨迹宽度测量用, 与自适应字号无关. */
        const val BASE_LABEL_SP = 12f
        const val BASE_TIME_SP = 11f

        /**
         * 卡片内容高 (dp) 折算成字号可用的高 (sp)。系统字体放大或网格放大时同一字号占更多高度,
         * 先扣掉再定字号; 不足 1 的系数不回补, 默认外观不变。
         */
        fun heightForFont(contentHeightDp: Float, scale: Float, systemFontScale: Float): Float =
            contentHeightDp / max(1f, scale * systemFontScale)

        /** 三行行盒总高恰好等于 [cardHeightSp] 时的标签字号。 */
        fun labelSpForHeight(cardHeightSp: Float): Float =
            (cardHeightSp.coerceAtLeast(1f) + 2.5f) / HEIGHT_TO_LABEL_RATIO

        /**
         * @param cardWidthSp   卡片内容宽 (sp, 已扣内边距)
         * @param cardHeightSp  卡片内容高 (sp)
         * @param inkWidthSp    当前 u 下的墨迹宽 (sp). 0 = 未测, 跳过最坏兜底.
         * @param timeMaxWidthSp 起始/结束时间二者中较宽者 (sp). 0 = 未测, 预览链用.
         * @param labelWidthSp  标签宽度 (sp). 0 = 未测.
         */
        fun compute(
            cardWidthSp: Float,
            cardHeightSp: Float,
            inkWidthSp: Float,
            timeMaxWidthSp: Float,
            labelWidthSp: Float,
        ): PeriodHeaderAdaptiveFont {
            // 高度上限唯一驱动: 三行行盒总高 = 2.5×timeSize + 1.25×labelSize
            //   = 2.5×(labelSize-1) + 1.25×labelSize = 3.75×labelSize - 2.5sp。
            //   要求 ≤ cardHeightSp → labelSize ≤ (cardHeightSp + 2.5) / 3.75。
            //   此即 HEIGHT_TO_LABEL_RATIO 的精确反比 (3.75), 而非估算 2.6。
            // 宽度不做上限 — 宽度由上游按自适应字号实测后撑卡 (内容长→卡变宽, 禁缩字号迁就);
            // inkWidth 超卡宽仅在真装不下时兜底回缩 (见下)。
            // labelSize ≤ (cardHeightSp + 2.5) / 3.75 使三行行盒刚好贴齐卡高不越界。2.5sp 是 time=label-1 带出的补偿。
            val heightCap = labelSpForHeight(cardHeightSp)
            // 卡高装不下 MIN 时 (小组件极矮行), 按高度比例缩不硬钳 — 硬钳必竖向溢出
            val labelSize = if (heightCap >= MIN_LABEL_SP)
                heightCap.coerceAtMost(MAX_LABEL_SP)
            else heightCap.coerceAtLeast(0.1f)
            val rawTime = labelSize - 1f
            val timeSize = if (rawTime >= MIN_TIME_SP)
                rawTime.coerceAtMost(MAX_TIME_SP)
            else rawTime.coerceAtLeast(0.1f)
            // 墨迹闸: 传入的 inkWidthSp 是基准字号 (12sp) 下的测量值,
            // 实际渲染用自适应字号 — 按字号比投影到真实墨迹宽度再判溢出.
            // 例: 基准 12sp 测 ink=80sp, 自适应 16sp → 真实 ink = 80×(16/12) = 106.7sp
            val projectedInk = if (inkWidthSp > 0f && labelSize > 0f)
                inkWidthSp * (labelSize / BASE_LABEL_SP)
            else inkWidthSp
            val scale = if (projectedInk > cardWidthSp && cardWidthSp > 0f && projectedInk > 0f)
                cardWidthSp / projectedInk else 1f
            return PeriodHeaderAdaptiveFont(
                timeSize = (timeSize * scale).coerceAtLeast(0.1f),
                labelSize = (labelSize * scale).coerceAtLeast(0.1f),
            )
        }

        /** One font for a whole column; the WIDEST (hardest-to-fit) row decides the size. */
        fun forColumn(
            cardWidthSp: Float,
            cardHeightSp: Float,
            rows: List<RowConstraint>,
        ): PeriodHeaderAdaptiveFont {
            if (rows.isEmpty()) return compute(cardWidthSp, cardHeightSp, 0f, 0f, 0f)
            return compute(
                cardWidthSp = cardWidthSp,
                cardHeightSp = cardHeightSp,
                inkWidthSp = rows.maxOf { it.inkWidthSp },
                timeMaxWidthSp = rows.maxOf { it.timeMaxWidthSp },
                labelWidthSp = rows.maxOf { it.labelWidthSp },
            )
        }

        /** Preview shares the same algorithm; only the ink guard is skipped (it is sized generously). */
        fun forPreview(
            cardWidthSp: Float,
            cardHeightSp: Float,
        ): PeriodHeaderAdaptiveFont = compute(
            cardWidthSp = cardWidthSp,
            cardHeightSp = cardHeightSp,
            inkWidthSp = 0f,
            timeMaxWidthSp = 0f,
            labelWidthSp = 0f,
        )
    }
}

/** Width shared by legacy header rows, based on the widest measured row. */
internal fun legacyColumnWidthDp(rowWidths: List<Float>): Float = rowWidths.maxOrNull() ?: 0f

/**
 * 老式表头 (legacy 两行: 标签 / 时间串) 的 dash 对齐几何模型。
 *
 * 用户 2026-10-03 第二轮定稿:
 *   - 对齐轴 = 时间串中间 "-" 的中点。串居中 ≠ dash 对齐 (start/end 宽度不等,
 *     dash 不在串中心) — 第一轮"字符串整体居中"即因此越对越歪;
 *   - 整列所有行的 dash 落在同一 X; 标签同以该轴居中;
 *   - 列宽 = 轴左侧最大延伸 + 轴右侧最大延伸 + pad×2 —
 *     最宽行的墨迹两侧同样流出 pad 余量 (用户原话: "最宽的那一行, 余量也流出来")。
 *
 * 输入行墨迹: [labelPx] 标签整宽; [timeLeftPx] start 宽; [dashPx] 中间 "-" 宽;
 * [timeRightPx] end 宽; [labelHeightPx] 标签行高; [timeHeightPx] 时间行高。实测 px,
 * 高度 0 = 未测 (垂直解按宽度退化估值, 见 legacyVerticalFit)。
 */
data class LegacyDashRowInk(
    val labelPx: Float,
    val timeLeftPx: Float,
    val dashPx: Float = 0f,
    val timeRightPx: Float,
    val labelHeightPx: Float = 0f,
    val timeHeightPx: Float = 0f,
)

/** 单行最终排布: 标签左缘 / 时间串左缘 (px, 相对列左缘)。 */
data class LegacyDashPlacement(val labelLeft: Float, val timeLeft: Float)

/** 整列统一几何: 列宽 / 共享 dash 轴 X / 每行排布。 */
data class LegacyDashColumn(
    val columnWidthPx: Float,
    val dashCenterX: Float,
    val placements: List<LegacyDashPlacement>,
)

internal fun legacyDashColumnPx(rows: List<LegacyDashRowInk>, padPx: Float): LegacyDashColumn {
    if (rows.isEmpty()) {
        return LegacyDashColumn(0f, 0f, emptyList())
    }
    // 轴 = dash **字形中心** (非盒左缘) — 渲染时 dash Text 盒左缘在
    // timeLeft + timeLeftPx 处, 字形中心还要加 dashPx/2 (2026-10-04 设备实锤
    // dash 全列偏右 dashPx/2 ≈ 4px, 根因 = 把盒左缘当轴心)。
    // 时间串左缘 = 轴 − timeLeftPx − dashPx/2; 串右缘 = 轴 + dashPx/2 + timeRightPx。
    val leftExtent = rows.maxOf { maxOf(it.labelPx / 2f, it.timeLeftPx + it.dashPx / 2f) }
    val rightExtent = rows.maxOf { maxOf(it.labelPx / 2f, it.dashPx / 2f + it.timeRightPx) }
    val dashCenter = padPx + leftExtent
    val width = leftExtent + rightExtent + 2f * padPx
    val placements = rows.map {
        LegacyDashPlacement(
            labelLeft = dashCenter - it.labelPx / 2f,
            timeLeft = dashCenter - it.timeLeftPx - it.dashPx / 2f,
        )
    }
    return LegacyDashColumn(width, dashCenter, placements)
}

/**
 * 老式表头 union 包络垂直解 (用户 2026-10-03 定稿续):
 *   - 两行 (标签 + 时间串) 的墨迹是一个**整体矩形** (整体矩形 = 两行墨迹的
 *     最上/最下端围出), 卡片自适应这个**整体矩形**做水平 + 垂直居中
 *     (不是每行各自居中);
 *   - 垂直永不重叠: 每行高度 = 该行字体行高 (用户原话: "每行高度必须 ≥ 该行字体行高");
 *   - 高度不够时**两行同比例缩小** (用户原话: "高度实在不够时缩小两行字体"),
 *     不许压缩行距或让文字重叠 — 缩字优先于重叠;
 *   - dash 轴对齐保留为整体内部的水平排布规则。
 *
 * 输入: 行墨迹 (labelHeightPx/timeHeightPx 0 = 按宽度退化估值)
 *       + 卡片内容区高 px + 字号缩放下限 (单行 < 该值 → 触底不再缩).
 *
 * 输出: (labelTopPx, timeTopPx) (相对卡顶) + fontScale (与 render 时 lineHeight×
 *       scale 联动, 全行同缩放).
 */
data class LegacyDashVerticalFit(
    val labelTopPx: Float,
    val timeTopPx: Float,
    val fontScale: Float,
)

/** 整列同一字号缩放(全列共用) — 取列内最紧行约束, 与 PeriodHeaderAdaptiveFont.forColumn 同口径. */
data class LegacyDashColumnVertical(
    val fontScale: Float,
    val labelTopPx: Float,
    val timeTopPx: Float,
)

/**
 * 单行 union 包络垂直解。
 *
 * 算法:
 *   - union = labelH + timeH (两行不重叠, 行间零间距 — legacy 模式历史上就没间距)
 *   - cardH ≥ union → fontScale = 1, 整体居中:
 *     labelTop = (cardH - union)/2, timeTop = labelTop + labelH
 *   - cardH < union → fontScale = cardH / union, 钳 [minScale, 1];
 *     union 顶贴卡顶 (union > 卡已无居中意义, 溢出由卡高接住, 缩字优先)
 */
internal fun legacyVerticalFit(
    row: LegacyDashRowInk,
    cardContentHeightPx: Float,
    minScale: Float = 0.6f,
): LegacyDashVerticalFit {
    val labelH = if (row.labelHeightPx > 0f) row.labelHeightPx else row.labelPx
    val timeH = if (row.timeHeightPx > 0f) row.timeHeightPx
    else row.timeLeftPx + row.dashPx + row.timeRightPx
    val union = labelH + timeH
    if (union <= 0f || cardContentHeightPx <= 0f) {
        return LegacyDashVerticalFit(0f, 0f, 1f)
    }
    return if (cardContentHeightPx >= union) {
        val top = (cardContentHeightPx - union) / 2f
        LegacyDashVerticalFit(labelTopPx = top, timeTopPx = top + labelH, fontScale = 1f)
    } else {
        val scale = (cardContentHeightPx / union).coerceIn(minScale, 1f)
        val scaledLabel = labelH * scale
        // union 顶贴卡顶, 字号缩小后真实行高 = labelH*scale, timeTop 接上, 底部溢出由 minScale 接住
        LegacyDashVerticalFit(labelTopPx = 0f, timeTopPx = scaledLabel, fontScale = scale)
    }
}

/**
 * 整列同一字号缩放(列级 union = max(labelH) + max(timeH)):
 *   - fontScale = cardH < union ? min(cardH/union, 1) : 1; 钳 [minScale, 1]
 *   - labelTop / timeTop 与单行解同口径
 *
 * 单卡预览/网格列/widget 三链共用本函数, 一致性优先。
 */
internal fun legacyColumnVerticalFit(
    rows: List<LegacyDashRowInk>,
    cardContentHeightPx: Float,
    minScale: Float = 0.6f,
    rowGapPx: Float = 0f,
): LegacyDashColumnVertical {
    if (rows.isEmpty() || cardContentHeightPx <= 0f) {
        return LegacyDashColumnVertical(1f, 0f, 0f)
    }
    val labelH = rows.maxOf { if (it.labelHeightPx > 0f) it.labelHeightPx else it.labelPx }
    val timeH = rows.maxOf {
        if (it.timeHeightPx > 0f) it.timeHeightPx
        else it.timeLeftPx + it.dashPx + it.timeRightPx
    }
    // 用户原话 2026-10-04 (行间距不对): label 与 time 之间恒留一个 gap (px)。
    // 缩字不压行距; 卡不够时 gap 优先被吞 (gap ≤ 总余量), 余量耗尽才缩字。
    val gap = rowGapPx.coerceAtLeast(0f)
    val union = labelH + timeH + gap
    val slack = cardContentHeightPx - union
    val (scale, effectiveGap) = if (slack >= 0f) {
        1f to gap
    } else if (slack > -gap) {
        // 负余量小于原 gap → 吞掉 gap 至 0, 不缩字
        1f to (gap + slack)
    } else {
        // 连 gap 都吃完了, 还得缩字 — 按 (labelH + timeH) 缩, gap 归零
        val rest = cardContentHeightPx / (labelH + timeH)
        rest.coerceIn(minScale, 1f) to 0f
    }
    val scaledLabel = labelH * scale
    val top = ((cardContentHeightPx - (labelH + timeH) * scale - effectiveGap) / 2f).coerceAtLeast(0f)
    return LegacyDashColumnVertical(
        fontScale = scale,
        labelTopPx = top,
        timeTopPx = top + scaledLabel + effectiveGap,
    )
}

/**
 * 由卡片宽度 + 行高推导卡片高度(Compose / Widget 共享, 保证垂直节奏一致)。
 * 三行垂直均分, timeSize + labelSize + timeSize = 三行行高, 上下各加 1dp 内边距。
 */
internal fun adaptiveCardHeightPx(rowHeightPx: Float): Float =
    (rowHeightPx * 3f).coerceAtLeast(18f)