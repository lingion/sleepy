package com.lingion.sleepy.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import com.lingion.sleepy.ui.component.liquidglass.LiquidGlassNavigationBar
import com.lingion.sleepy.ui.theme.SleepyTheme
import com.lingion.sleepy.ui.theme.noRippleClickable
import com.lingion.sleepy.util.AppPrefs

/**
 * 底栏单项数据。v2 起组件内部要管理 thumb 滑块几何(目标位置/逐字符扫过变色),
 * content lambda 拿不到子项坐标, API 从 { PillNavItem(...) } 改为数据驱动。
 *
 * [motionKey] = 图标专属动效键(仅 dock 两形态消费, 见 NavIconMotion.kt);
 * 默认 None = 与无动画逐位一致。
 */
data class PillNavItemSpec(
    val icon: ImageVector,
    val label: String,
    val badge: Boolean = false,
    val motionKey: NavIconMotionKey = NavIconMotionKey.None,
)

/**
 * 底栏 thumb 高亮状态 — 由调用方(AppRoot)在 NavDisplay 之外持有。
 *
 * 2026-09-21 用户报障: 底栏在 navigation3 里属于 entry<Main>,push 子页时整个底栏
 * 被销毁,pop 返回是全新组合 — Animatable 归零后首帧按「thumb 在 0 位」给课表 tab
 * 上色,几何量测完才 snap 回正确 tab,肉眼可见高亮「从首页挪到目标 tab」。
 * 状态提升到 entries 之外后,pop 重建时 thumb 位置/覆盖色从第一帧就正确。
 */
class PillBarState {
    val thumbX = Animatable(0f)
    var thumbPlaced by mutableStateOf(false)
    var thumbCenter by mutableFloatStateOf(0f)
    // 上次落位时的 tab 序号 — 重建组合与持久落位一致时禁止任何动画/重定位,
    // 高亮从首帧起钉死在原位(2026-09-21 用户: 从子页返回时光点不该动)。
    var placedIndex by mutableIntStateOf(-1)
}

/**
 * Dock(悬浮)模式下主内容需要的额外底部滚动余量 — 让最后一项能滚到 Dock 上方完全可见
 * (FAB 语义: 内容画到屏幕底, 但滚动范围多留遮挡物的高度)。贴底模式为 0dp。
 * MainActivity 在 dock 分支 provide Dock 总高, 四个 tab 页的滚动容器读取追加。
 */
val LocalNavExtraBottomPadding = compositionLocalOf { 0.dp }

/** Dock 形态常量 — 悬浮几何三处共用(组件本体/滚动余量换算/维护锚点) */
object NavDockSpec {
    val horizontalMargin = 16.dp   // 左右距屏幕边缘
    val bottomFloat = 12.dp        // 胶囊底边再悬于手势条上方的高度
    val capsuleHeight = 64.dp      // 胶囊本体高(icon+label 双行, 比贴底 76dp 收一档)
    val itemSeat = 56.dp           // 每 tab 座位宽(≥48dp 触摸目标)
    val itemGap = 4.dp             // 座位间距
    val innerPad = 8.dp            // 胶囊内边距
}

/**
 * 底部导航栏 (v2)
 *
 * 动画: 与 SegmentedSwitcher 同一套 — 单个 secondaryContainer thumb 色块由物理弹簧
 * (Animatable+spring) 在药丸带上从旧 tab 滑到新 tab; 图标按「图标区间 ∩ thumb 区间」
 * 覆盖率 lerp 变色, 文字逐字符按「字符矩形 ∩ thumb 区间」扫过上色 — 色块边缘扫过哪个字
 * 那个字才变色。thumb 位置 graphicsLayer 直读弹簧浮点值(无 placeRelative 取整量化),
 * 高刷屏下是连续非线性曲线。图标/文字逐帧重组着色(4 项小成本, 同 SegmentedSwitcher 先例)。
 *
 * 几何真值: 各 tab 药丸中心/文字左缘/bar 原点全部 onGloballyPositioned 实测(positionInRoot
 * 差值), SpaceEvenly + 变宽 label 的实际分布不靠推算。布局变化(旋转/语言/形态)时
 * centers key 变化 → LaunchedEffect 重跑 → thumb 平滑滑到新位置。
 */
@Composable
fun PillNavigationBar(
    items: List<PillNavItemSpec>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    dock: Boolean = false,
    dockTheme: String? = null,
    state: PillBarState = remember { PillBarState() },
    backdrop: Backdrop? = null,
) {
    val context = LocalContext.current
    val currentDockTheme by AppPrefs.dockThemeFlow(context)
        .collectAsState(initial = AppPrefs.getDockTheme(context))
    val effectiveTheme = dockTheme ?: currentDockTheme

    // ═══ 形态分流 ═══
    // 贴底 = 通栏 76dp 矩形带(现状不动); Dock = 经典 / FLClash 液态玻璃
    if (dock) {
        if (LocalUiStyle.current == UiStyle.LiquidGlass && effectiveTheme == AppPrefs.DOCK_THEME_LIQUID_GLASS) {
            LiquidGlassNavigationBar(
                items = items,
                selectedIndex = selectedIndex,
                onSelect = onSelect,
                modifier = modifier,
                backdrop = backdrop,
            )
        } else {
            val colors = MaterialTheme.colorScheme
            val density = LocalDensity.current
            var barRootX by remember { mutableFloatStateOf(0f) }
            var barRootY by remember { mutableFloatStateOf(0f) }
            var barLaidOut by remember { mutableStateOf(false) }

            DockNavigationBar(
                items = items,
                selectedIndex = selectedIndex,
                onSelect = onSelect,
                colors = colors,
                density = density,
                onBarGeometry = { x, y, laid ->
                    barRootX = x; barRootY = y; barLaidOut = laid
                },
                modifier = modifier,
                state = state,
            )
        }
        return
    }

    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val count = items.size.coerceAtLeast(1)
    val pillHalf = with(density) { 32.dp.toPx() }
    val iconHalf = with(density) { 10.dp.toPx() }

    // ── 几何真值(root 坐标, bar 相对坐标在读取时现算) ──
    var barRootX by remember { mutableFloatStateOf(0f) }
    var barRootY by remember { mutableFloatStateOf(0f) }
    var barLaidOut by remember { mutableStateOf(false) }
    val pillRootXs = remember(count) { mutableStateListOf<Float>().apply { repeat(count) { add(0f) } } }
    var pillRootY by remember { mutableFloatStateOf(0f) }
    val labelRootXs = remember(count) { mutableStateListOf<Float>().apply { repeat(count) { add(0f) } } }
    // 各 tab 文字字符矩形(文本局部坐标, onTextLayout 时缓存 — 非状态, 着色帧顺带读)
    val charRectsCache = remember { mutableMapOf<Int, List<Rect>>() }

    // 读 pillRootXs/barRoot → 布局变化时重启 effect 重新定目标。
    // Main entry 从子页返回时会重新组合: 此次组合的首次测量只 snap,不能把同一 tab
    // 的几何重测误判成 tab 切换,否则高亮会从旁边滑回原位。
    var laidOutInThisComposition by remember { mutableStateOf(false) }
    val centers = List(count) { pillRootXs[it] + pillHalf - barRootX }
    LaunchedEffect(centers, barLaidOut, selectedIndex) {
        val idx = selectedIndex.coerceIn(0, count - 1)
        // 组合重建早期的 root 坐标仍是 0/临时值,不能据此重定位持久 thumb。
        if (!barLaidOut || pillRootXs[idx] <= 0f) return@LaunchedEffect
        val target = centers[idx]
        if (state.placedIndex == idx && state.thumbPlaced) {
            laidOutInThisComposition = true
            return@LaunchedEffect
        }
        if (!laidOutInThisComposition) {
            state.thumbX.snapTo(target)
            state.thumbCenter = target
            state.thumbPlaced = true
            state.placedIndex = idx
            laidOutInThisComposition = true
        } else {
            // 只有 selectedIndex 真正变化才走弹簧;同 tab 的重测量永远不动。
            state.thumbX.animateTo(
                targetValue = target,
                animationSpec = SleepyThumbSpring,
                block = { state.thumbCenter = value }
            )
            state.placedIndex = idx
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surfaceContainer)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(top = 6.dp, bottom = 8.dp)
            .onGloballyPositioned { c ->
                barRootX = c.positionInRoot().x
                barRootY = c.positionInRoot().y
                barLaidOut = true
            }
    ) {
        // 层0: thumb 色块 — graphicsLayer 直读弹簧浮点值, 无整数取整, 高刷连续
        // 首次定位前 alpha 0(否则 thumb 停在 x=0 闪现左上角)
        Box(
            Modifier
                .size(width = 64.dp, height = 32.dp)
                .graphicsLayer {
                    alpha = if (state.thumbPlaced) 1f else 0f
                    translationX = state.thumbX.value - pillHalf
                    translationY = pillRootY - barRootY
                }
                .clip(SleepyTheme.shapes.large)
                .background(colors.secondaryContainer)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(76.dp)
                .padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { i, item ->
                val isSel = i == selectedIndex
                val tc = state.thumbCenter
                val thumbStart = tc - pillHalf
                val thumbEnd = tc + pillHalf

                // 图标: 图标区间 ∩ thumb 区间 覆盖率（pillRootXs[i] 为 64dp 胶囊盒左缘，中心点为 + pillHalf）
                val iconCenter = pillRootXs[i] - barRootX + pillHalf
                val iconCov = intervalCoverage(
                    thumbStart, thumbEnd,
                    iconCenter - iconHalf,
                    iconCenter + iconHalf
                )
                // 文字: 逐字符扫过(NaN = 字形未就绪 → 退化整词翻转)
                val rects = charRectsCache[i]
                val labelCov = rects?.let {
                    sweepCoverageAt(it, thumbStart, thumbEnd, labelRootXs[i] - barRootX)
                } ?: Float.NaN
                val t = if (labelCov.isNaN()) (if (isSel) 1f else 0f) else labelCov
                val labelColor = lerp(colors.onSurfaceVariant, colors.onSurface, t)

                Column(
                    modifier = Modifier
                        .noRippleClickable { onSelect(i) }
                        .semantics { role = Role.Tab; selected = isSel }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 64.dp, height = 32.dp)
                            .onGloballyPositioned { c ->
                                pillRootXs[i] = c.positionInRoot().x
                                pillRootY = c.positionInRoot().y
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = null,
                                tint = lerp(colors.onSurfaceVariant, colors.onSurface, iconCov),
                                modifier = Modifier.size(20.dp)
                            )
                            // MD3E (Task 6): 徽标点弹入弹出走 popup 家族 — 通知类
                            // 点缀硬切太生硬; testTag 锁存在性终态 (管线测试用)。
                            // this@Column: 最内层 Box 作用域无 AnimatedVisibility 扩展,
                            // 外层 Column 版不许隐式接收者 (DSL 闸) — 显式指定。
                            this@Column.AnimatedVisibility(
                                visible = item.badge,
                                enter = sleepyPopupEnter(),
                                exit = sleepyPopupExit(),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .testTag("nav-badge"),
                            ) {
                                Box(
                                    Modifier
                                        .size(7.dp)
                                        .background(colors.primary, CircleShape)
                                )
                            }
                        }
                    }
                    Text(
                        text = item.label,
                        onTextLayout = { result ->
                            // 字形只在文本/字重变化时重排, 缓存避免每帧重算字符矩形
                            charRectsCache[i] = result.charRects()
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = labelColor,
                        modifier = Modifier.onGloballyPositioned { c ->
                            labelRootXs[i] = c.positionInRoot().x
                        }
                    )
                }
            }
        }
    }
}

/** 区间 [aStart,aEnd] 对 [bStart,bEnd] 的横向覆盖率 0..1 */
private fun intervalCoverage(aStart: Float, aEnd: Float, bStart: Float, bEnd: Float): Float {
    val w = bEnd - bStart
    if (w <= 0f) return 0f
    return (aEnd.coerceAtMost(bEnd) - aStart.coerceAtLeast(bStart)).coerceIn(0f, w) / w
}

/**
 * Dock 悬浮胶囊(独立组件, 由 PillNavigationBar dock=true 分流进入)。
 * 用户定版(2026-09-04): 悬浮形态 + icon+label 双行(与贴底一致), thumb 色块包住图标,
 * 顶部收一点 — 高 64dp, 座位 56dp 宽, thumb 48×40 罩住 24dp 图标, label 8dp 字号在下。
 */
@Composable
private fun DockNavigationBar(
    items: List<PillNavItemSpec>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    colors: androidx.compose.material3.ColorScheme,
    density: androidx.compose.ui.unit.Density,
    onBarGeometry: (Float, Float, Boolean) -> Unit,
    state: PillBarState,
    modifier: Modifier = Modifier
) {
    val selectionColors = colors.selectionColors()
    val count = items.size.coerceAtLeast(1)
    val seatHalf = with(density) { (NavDockSpec.itemSeat / 2).toPx() }
    val iconHalf = with(density) { 12.dp.toPx() }

    // Dock 与贴底共用外部状态,避免 Main entry 重建时高亮从课表 tab 闪现。
    // 定宽几何 Seat 中心已知,首帧直接对齐 state.thumbX 与 state.thumbCenter。

    val capsuleShape = RoundedCornerShape(percent = 50)
    val glassBg = colors.surfaceContainer.copy(alpha = 0.86f)

    // 图标专属动效驱动(NavIconMotion.kt)。经典 dock 无透镜, pressed =
    // 本格手势 down..up 区间(observePressTracker 纯观察上报); 图标动效是纯
    // graphicsLayer 变换, 不触碰 thumb 滑移/扫过变色等既有通路。
    val cellPressed = remember(items) {
        List(items.size) { mutableStateOf(false) }
    }
    val iconDrivers = rememberNavIconDrivers(items, selectedIndex)
    NavIconDriverEffects(iconDrivers, selectedIndex) { i ->
        cellPressed.getOrNull(i)?.value == true
    }

    // 座位中心 = 内边距 + 座位宽/2 + i*(座位+间距) — 定宽几何, 直接算, 不实测
    val seatTotal = NavDockSpec.itemSeat + NavDockSpec.itemGap
    val centers = List(count) { i ->
        with(density) {
            (NavDockSpec.innerPad + NavDockSpec.itemSeat / 2 + seatTotal * i).toPx()
        }
    }

    var laidOutInThisComposition by remember { mutableStateOf(false) }
    LaunchedEffect(centers, selectedIndex) {
        val idx = selectedIndex.coerceIn(0, count - 1)
        val target = centers[idx]
        if (state.placedIndex == idx && state.thumbPlaced) {
            laidOutInThisComposition = true
            return@LaunchedEffect
        }
        if (!laidOutInThisComposition) {
            state.thumbX.snapTo(target)
            state.thumbCenter = target
            state.thumbPlaced = true
            state.placedIndex = idx
            laidOutInThisComposition = true
        } else {
            state.thumbX.animateTo(
                targetValue = target,
                animationSpec = SleepyThumbSpring,
                block = { state.thumbCenter = value }
            )
            state.placedIndex = idx
        }
    }

    val totalWidth = NavDockSpec.itemSeat * count +
        NavDockSpec.itemGap * (count - 1) + NavDockSpec.innerPad * 2

    Box(
        modifier = modifier
            .padding(horizontal = NavDockSpec.horizontalMargin)
            .shadow(elevation = 12.dp, shape = capsuleShape, clip = false, ambientColor = androidx.compose.ui.graphics.Color.Black, spotColor = androidx.compose.ui.graphics.Color.Black)
            .width(totalWidth)
            .height(NavDockSpec.capsuleHeight)
            .clip(capsuleShape)
            .background(glassBg)
            .onGloballyPositioned { c ->
                onBarGeometry(c.positionInRoot().x, c.positionInRoot().y, true)
            }
    ) {
        // thumb 色块包住整个座位(图标+文字全包, 不留半包): 56×52dp, y=6dp 起
        // 座位内容(图标24+间距2+label~14=40dp)垂直居中于 64dp → 内容顶 12dp;
        // thumb 6..58dp 完整罩住内容, 上下各留 6dp 呼吸, 不破胶囊轮廓
        // 横向定位: translationX = thumbX - seatHalf(28) → thumb 中心 = 座位中心
        Box(
            Modifier
                .offset(y = 6.dp)
                .size(width = NavDockSpec.itemSeat, height = 52.dp)
                .graphicsLayer {
                    alpha = if (state.thumbPlaced) 1f else 0f
                    translationX = state.thumbX.value - seatHalf
                    translationY = 0f
                }
                .clip(RoundedCornerShape(percent = 50))
                .background(selectionColors.selectedContainer)
        )
        Row(
            modifier = Modifier.fillMaxWidth().height(NavDockSpec.capsuleHeight),
            horizontalArrangement = Arrangement.spacedBy(NavDockSpec.itemGap, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { i, item ->
                val isSel = i == selectedIndex
                val tc = state.thumbCenter
                val iconCov = intervalCoverage(
                    tc - seatHalf, tc + seatHalf,
                    centers[i] - iconHalf, centers[i] + iconHalf
                )
                Column(
                    modifier = Modifier
                        .size(NavDockSpec.itemSeat, NavDockSpec.capsuleHeight)
                        .noRippleClickable { onSelect(i) }
                        .observePressTracker(cellPressed[i])
                        .semantics {
                            role = Role.Tab
                            selected = isSel
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box {
                        NavPartIcon(
                            driver = iconDrivers.getOrNull(i),
                            fallback = item.icon,
                            tint = lerp(selectionColors.unselectedContent, selectionColors.selectedContent, iconCov),
                            iconSize = 24.dp,
                        )
                        // MD3E (Task 6): Dock 形态徽标点同款 popup 家族 (与贴底两处一致)
                        this@Column.AnimatedVisibility(
                            visible = item.badge,
                            enter = sleepyPopupEnter(),
                            exit = sleepyPopupExit(),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .testTag("nav-badge"),
                        ) {
                            Box(
                                Modifier
                                    .size(7.dp)
                                    .background(selectionColors.accent, CircleShape)
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        color = lerp(selectionColors.unselectedContent, selectionColors.selectedContent, iconCov)
                    )
                }
            }
        }
    }
}

/**
 * 逐字符扫过覆盖率: rects(文本局部坐标) + 文字左缘偏移 → 与 thumb 区间求交集权重平均。
 * 与 SegmentedSwitcher.segmentLabelColor 同一算法(横向交集/字符宽加权/lerp),
 * 这里以「文字左缘 + thumb 中心±半宽」参数化 — thumb 为中心坐标制。
 */
private fun sweepCoverageAt(
    rects: List<Rect>,
    thumbStart: Float,
    thumbEnd: Float,
    labelLeftEdge: Float
): Float {
    if (rects.isEmpty()) return Float.NaN
    val left = rects.minOf { it.left }
    val right = rects.maxOf { it.right }
    if (right - left <= 0f) return Float.NaN
    var sum = 0f
    var total = 0f
    for (r in rects) {
        val w = r.width
        if (w <= 0f) continue
        val l = r.left + labelLeftEdge
        val e = r.right + labelLeftEdge
        sum += (thumbEnd.coerceAtMost(e) - thumbStart.coerceAtLeast(l)).coerceIn(0f, w)
        total += w
    }
    if (total <= 0f) return Float.NaN
    return (sum / total).coerceIn(0f, 1f)
}

/** 字符级 bounding box 列表(无效矩形剔除; 与 SegmentedSwitcher 同一兜底) */
private fun TextLayoutResult.charRects(): List<Rect> =
    (0 until layoutInput.text.length).mapNotNull { i ->
        try {
            val r = getBoundingBox(i)
            if (r.width > 0f && r.height > 0f) r else null
        } catch (_: Exception) {
            null
        }
    }
