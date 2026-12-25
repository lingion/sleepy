package com.lingion.sleepy.ui.component

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified
import com.lingion.sleepy.ui.theme.SleepyTheme
import com.lingion.sleepy.util.GridCardTextSpec
import com.lingion.sleepy.util.GridTextSpec
import kotlin.math.ceil
import kotlin.math.roundToInt

/** 网格卡片文字的几何, 单位 px。 */
internal object GridCardTextLayout {
    /** 引入行数设置之前副信息的固定行数; 这个高度以内副信息永远优先于课程名。 */
    private const val GUARANTEED_SUB_LINES = 2

    data class Tops(val name: Int, val sub: Int)

    /** 副信息可用高度: 行数调大后也给课程名留出一行; 两行以内不受限, 与原行为一致。 */
    fun subMaxHeight(height: Int, maxLines: Int, nameLineHeight: Float, subLineHeight: Float): Int {
        if (maxLines <= GUARANTEED_SUB_LINES) return height
        val leavingName = height - ceil(nameLineHeight).toInt()
        val guaranteed = ceil(subLineHeight).toInt() * GUARANTEED_SUB_LINES
        return maxOf(leavingName, guaranteed).coerceIn(0, height)
    }

    /**
     * 两段文字的顶边。位置更靠上的一段排在上面, 相同则课程名在上;
     * 剩余高度按各自的比例分配, 因此任何取值下两段都不重叠, 也不超出卡片。
     */
    fun tops(height: Int, nameHeight: Int, subHeight: Int, nameY: Float, subY: Float): Tops {
        val slack = (height - nameHeight - subHeight).coerceAtLeast(0)
        val nameOffset = (slack * nameY).roundToInt()
        val subOffset = (slack * subY).roundToInt()
        return if (subY >= nameY) {
            Tops(name = nameOffset, sub = subOffset + nameHeight)
        } else {
            Tops(name = nameOffset + subHeight, sub = subOffset)
        }
    }

    /**
     * 文本框的左边。文本换行后文本框总是占满整行, 直接移动文本框看不出位置变化,
     * 所以按实际笔画范围([inkLeft], [inkRight], 相对文本框)定位。
     */
    fun left(width: Int, boxWidth: Int, inkLeft: Float, inkRight: Float, x: Float): Int {
        if (x == 0.5f) return ((width - boxWidth) * 0.5f).roundToInt()
        val inkWidth = (inkRight - inkLeft).coerceIn(0f, width.toFloat())
        return ((width - inkWidth) * x - inkLeft).roundToInt()
    }

    /** 多行文字的行间对齐跟随位置: 靠左时左对齐, 靠右时右对齐, 其余居中。 */
    fun align(x: Float): TextAlign = when {
        x < 0.25f -> TextAlign.Left
        x > 0.75f -> TextAlign.Right
        else -> TextAlign.Center
    }
}

/**
 * 文本实际笔画的左右范围, 测量文本时写入, 父布局摆放时读取。
 * 用可观察状态: 换了文字而文本框大小不变时, 父布局也要重新摆放。
 */
private class InkBounds {
    var left by mutableFloatStateOf(0f)
    var right by mutableFloatStateOf(0f)

    fun update(result: TextLayoutResult) {
        val lines = 0 until result.lineCount
        left = lines.minOfOrNull { line -> result.getLineLeft(line) } ?: 0f
        right = lines.maxOfOrNull { line -> result.getLineRight(line) } ?: 0f
    }
}

/**
 * 网格卡片里的课程名与副信息, 普通课程卡、冲突课程卡和设置页预览共用。
 * [nameStyle] 与 [subStyle] 为未套用用户字号系数的样式。
 * [middleNameAlign] 是课程名左右位置正好居中时的行间对齐。
 */
@Composable
internal fun GridCardText(
    name: String,
    sub: String,
    nameStyle: TextStyle,
    subStyle: TextStyle,
    color: Color,
    spec: GridCardTextSpec,
    modifier: Modifier = Modifier,
    middleNameAlign: TextAlign = TextAlign.Center,
) {
    val scaledName = nameStyle.scaledBy(spec.name.scale)
    val scaledSub = subStyle.scaledBy(spec.sub.scale)
    val nameInk = remember { InkBounds() }
    val subInk = remember { InkBounds() }
    val hasSub = sub.isNotBlank()
    Layout(
        modifier = modifier.fillMaxSize(),
        content = {
            CardLine(
                name, scaledName, color, spec.name, nameInk,
                if (spec.name.x == 0.5f) middleNameAlign else GridCardTextLayout.align(spec.name.x),
            )
            if (hasSub) {
                CardLine(
                    sub, scaledSub, color.copy(alpha = SleepyTheme.Alpha.highContent), spec.sub, subInk,
                    GridCardTextLayout.align(spec.sub.x),
                )
            }
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val bounded = constraints.hasBoundedHeight
        val subPlaceable: Placeable? = measurables.getOrNull(1)?.measure(
            if (bounded) {
                loose.copy(
                    maxHeight = GridCardTextLayout.subMaxHeight(
                        height = constraints.maxHeight,
                        maxLines = spec.sub.maxLines,
                        nameLineHeight = scaledName.lineHeight.toPx(),
                        subLineHeight = scaledSub.lineHeight.toPx(),
                    )
                )
            } else loose
        )
        val subHeight = subPlaceable?.height ?: 0
        val namePlaceable = measurables[0].measure(
            loose.copy(
                maxHeight = if (bounded) (constraints.maxHeight - subHeight).coerceAtLeast(0) else Constraints.Infinity
            )
        )
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth
            else maxOf(constraints.minWidth, namePlaceable.width, subPlaceable?.width ?: 0)
        val height = if (bounded) constraints.maxHeight
            else maxOf(constraints.minHeight, namePlaceable.height + subHeight)
        val tops = GridCardTextLayout.tops(height, namePlaceable.height, subHeight, spec.name.y, if (hasSub) spec.sub.y else 1f)
        layout(width, height) {
            namePlaceable.place(
                GridCardTextLayout.left(width, namePlaceable.width, nameInk.left, nameInk.right, spec.name.x),
                tops.name,
            )
            subPlaceable?.place(
                GridCardTextLayout.left(width, subPlaceable.width, subInk.left, subInk.right, spec.sub.x),
                tops.sub,
            )
        }
    }
}

@Composable
private fun CardLine(
    text: String,
    style: TextStyle,
    color: Color,
    spec: GridTextSpec,
    ink: InkBounds,
    align: TextAlign,
) {
    Text(
        text = text,
        style = style,
        color = color,
        textAlign = align,
        maxLines = spec.maxLines,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = ink::update,
    )
}

private fun TextStyle.scaledBy(factor: Float): TextStyle =
    if (factor == 1f) this
    else copy(fontSize = fontSize.scaledBy(factor), lineHeight = lineHeight.scaledBy(factor))

private fun TextUnit.scaledBy(factor: Float): TextUnit = if (isSpecified) this * factor else this
