package com.lingion.sleepy.ui.screen.imports

import com.lingion.sleepy.ui.theme.SleepyTextStyle
import com.lingion.sleepy.ui.theme.SleepyTheme
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.lingion.sleepy.R
import com.lingion.sleepy.console.ui.dbgTag
import com.lingion.sleepy.ui.component.liquidglass.GlassButton
import com.lingion.sleepy.ui.component.liquidglass.GlassMaterialRole
import com.lingion.sleepy.ui.component.liquidglass.GlasmioIsolatedIconButton
import com.lingion.sleepy.ui.component.liquidglass.GlasmioProminentActionButton
import com.lingion.sleepy.ui.component.liquidglass.glassControl
import com.lingion.sleepy.ui.component.liquidglass.glasmioChromeEnabled
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import kotlin.math.roundToInt

/** 教务导入页液态玻璃可独立拖拽的控件标识。 */
internal enum class JwGlassControlId {
    Back,
    Address,
    EditUrl,
    Adapter,
    ToggleUa,
    Refresh,
    SchoolName,
    ToggleCollapse,
    HintCard,
    Capture,
}

private val TOP_ROW_CONTROL_IDS = listOf(
    JwGlassControlId.Back,
    JwGlassControlId.Address,
    JwGlassControlId.EditUrl,
    JwGlassControlId.Adapter,
    JwGlassControlId.ToggleUa,
    JwGlassControlId.Refresh,
)

private val SECOND_ROW_CONTROL_IDS = listOf(JwGlassControlId.SchoolName, JwGlassControlId.ToggleCollapse)
private val TOOLBAR_CONTROL_IDS = TOP_ROW_CONTROL_IDS + SECOND_ROW_CONTROL_IDS
private val CAPTURE_BAR_CONTROL_IDS = listOf(JwGlassControlId.HintCard, JwGlassControlId.Capture)

/**
 * 将单个玻璃控件的拖拽偏移钳制在全屏安全区内；松手直接驻留原地，不回弹。
 *
 * [baseTopLeft] 为控件未应用偏移时在全屏 overlay 容器中的左上角像素坐标。
 */
internal fun clampJwGlassDragOffset(
    offset: Offset,
    baseTopLeft: Offset,
    controlSize: IntSize,
    containerSize: IntSize,
    safeTop: Float,
    safeBottom: Float,
    safeStart: Float,
    safeEnd: Float,
): Offset {
    if (containerSize.width <= 0 || containerSize.height <= 0 ||
        controlSize.width <= 0 || controlSize.height <= 0
    ) {
        return offset
    }
    val minX = safeStart - baseTopLeft.x
    val maxX = (containerSize.width - safeEnd - controlSize.width - baseTopLeft.x)
        .coerceAtLeast(minX)
    val minY = safeTop - baseTopLeft.y
    val maxY = (containerSize.height - safeBottom - controlSize.height - baseTopLeft.y)
        .coerceAtLeast(minY)
    return Offset(
        x = offset.x.coerceIn(minX, maxX),
        y = offset.y.coerceIn(minY, maxY),
    )
}

/** 教务导入页所有独立液态玻璃控件共享的拖拽位置与层叠顺序状态。 */
internal class JwGlassDragHostState {
    private val offsets = mutableStateMapOf<JwGlassControlId, Offset>()
    private val zOrders = mutableStateMapOf<JwGlassControlId, Float>()
    private val dragging = mutableStateMapOf<JwGlassControlId, Boolean>()
    private var nextZ by mutableFloatStateOf(1f)

    var containerOriginInRoot by mutableStateOf(Offset.Zero)
    var containerSize by mutableStateOf(IntSize.Zero)
    var safeTop by mutableFloatStateOf(0f)
    var safeBottom by mutableFloatStateOf(0f)
    var safeStart by mutableFloatStateOf(0f)
    var safeEnd by mutableFloatStateOf(0f)

    fun offsetOf(id: JwGlassControlId): Offset = offsets[id] ?: Offset.Zero

    fun setOffset(id: JwGlassControlId, offset: Offset) {
        offsets[id] = offset
    }

    fun zOrderOf(id: JwGlassControlId): Float = zOrders[id] ?: 0f

    fun maxZOrderOf(ids: List<JwGlassControlId>): Float = ids.maxOfOrNull { zOrderOf(it) } ?: 0f

    fun bringToFront(id: JwGlassControlId) {
        zOrders[id] = nextZ
        nextZ += 1f
    }

    fun setDragging(id: JwGlassControlId, value: Boolean) {
        dragging[id] = value
    }

    fun isDragging(id: JwGlassControlId): Boolean = dragging[id] == true

    fun clampOffset(offset: Offset, baseTopLeft: Offset, controlSize: IntSize): Offset =
        clampJwGlassDragOffset(
            offset = offset,
            baseTopLeft = baseTopLeft,
            controlSize = controlSize,
            containerSize = containerSize,
            safeTop = safeTop,
            safeBottom = safeBottom,
            safeStart = safeStart,
            safeEnd = safeEnd,
        )
}

/**
 * 长按触发自由拖拽、松手原地停靠的修饰符。
 *
 * - 等待长按阶段在 [PointerEventPass.Initial] 仅观察不消费，保证短按正常触发 [clickable]。
 * - 达到长按阈值后震动提示并消费后续指针事件，阻断松手误触发点击。
 * - 使用 [Modifier.offset] 真实移动布局与命中区，控件挪走后原位置直接点穿到底层 WebView。
 */
@Composable
internal fun Modifier.jwDraggableGlassControl(
    id: JwGlassControlId,
    dragHost: JwGlassDragHostState,
    enabled: Boolean = true,
): Modifier {
    val haptic = LocalHapticFeedback.current
    val latestEnabled by rememberUpdatedState(enabled)
    var baseTopLeft by remember(id) { mutableStateOf(Offset.Zero) }
    var controlSize by remember(id) { mutableStateOf(IntSize.Zero) }
    var hasBaseLayout by remember(id) { mutableStateOf(false) }
    var layoutCoords by remember(id) { mutableStateOf<LayoutCoordinates?>(null) }

    val rawOffset = dragHost.offsetOf(id)
    val liftScale by animateFloatAsState(
        targetValue = if (dragHost.isDragging(id)) 1.08f else 1f,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = .72f, stiffness = 420f),
        label = "JwImportGlassDragLift",
    )
    val clampedOffset = if (hasBaseLayout && rawOffset != Offset.Zero) {
        dragHost.clampOffset(rawOffset, baseTopLeft, controlSize)
    } else {
        rawOffset
    }
    LaunchedEffect(clampedOffset, hasBaseLayout) {
        if (hasBaseLayout && clampedOffset != rawOffset) {
            dragHost.setOffset(id, clampedOffset)
        }
    }

    return this
        .zIndex(dragHost.zOrderOf(id))
        .onGloballyPositioned { coords ->
            controlSize = coords.size
            baseTopLeft = coords.positionInRoot() - dragHost.containerOriginInRoot
            hasBaseLayout = true
        }
        .offset { IntOffset(clampedOffset.x.roundToInt(), clampedOffset.y.roundToInt()) }
        .graphicsLayer {
            scaleX = liftScale
            scaleY = liftScale
        }
        .onGloballyPositioned { coords ->
            layoutCoords = coords
        }
        .pointerInput(id, dragHost) {
            awaitEachGesture {
                if (!latestEnabled) return@awaitEachGesture
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val coordsAtDown = layoutCoords ?: return@awaitEachGesture
                val downRoot = coordsAtDown.localToRoot(down.position)
                val pointerId = down.id
                val slop = viewConfiguration.touchSlop
                var currentRoot = downRoot

                val endedBeforeLongPress = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == pointerId }
                            ?: return@withTimeoutOrNull true
                        if (!change.pressed) return@withTimeoutOrNull true
                        val liveCoords = layoutCoords ?: return@withTimeoutOrNull true
                        currentRoot = liveCoords.localToRoot(change.position)
                        if ((currentRoot - downRoot).getDistance() > slop) {
                            return@withTimeoutOrNull true
                        }
                    }
                }
                if (endedBeforeLongPress == true || !latestEnabled) return@awaitEachGesture

                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                dragHost.bringToFront(id)
                dragHost.setDragging(id, true)
                var lastRoot = currentRoot
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.forEach { it.consume() }
                    val change = event.changes.firstOrNull { it.id == pointerId }
                    if (change == null || !change.pressed) break
                    val liveCoords = layoutCoords ?: break
                    val nextRoot = liveCoords.localToRoot(change.position)
                    val delta = nextRoot - lastRoot
                    lastRoot = nextRoot
                    if (delta != Offset.Zero) {
                        val updated = dragHost.clampOffset(
                            offset = dragHost.offsetOf(id) + delta,
                            baseTopLeft = baseTopLeft,
                            controlSize = controlSize,
                        )
                        dragHost.setOffset(id, updated)
                    }
                }
                dragHost.setDragging(id, false)
            }
        }
}

/** 教务导入页液态玻璃全屏浮层：顶部与底部每个玻璃控件共享同一坐标系，可长按自由拖至任意位置停靠。 */
@Composable
internal fun JwImportGlassOverlay(
    schoolName: String,
    currentUrl: String,
    urlDraft: TextFieldState,
    editingUrl: Boolean,
    enabled: Boolean,
    showAdapter: Boolean,
    desktopUa: Boolean,
    navigationHint: String?,
    onBack: () -> Unit,
    onEditOrSubmit: () -> Unit,
    onSubmit: () -> Unit,
    onChooseAdapter: () -> Unit,
    onToggleUa: () -> Unit,
    onRefresh: () -> Unit,
    onCapture: () -> Unit,
    modifier: Modifier = Modifier,
    diagnosticOnly: Boolean = false,
) {
    val dragHost = remember { JwGlassDragHostState() }
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val statusTopPx = WindowInsets.statusBars.getTop(density).toFloat()
    val navBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()
    val navLeftPx = WindowInsets.navigationBars.getLeft(density, layoutDirection).toFloat()
    val navRightPx = WindowInsets.navigationBars.getRight(density, layoutDirection).toFloat()
    dragHost.safeTop = statusTopPx
    dragHost.safeBottom = navBottomPx
    dragHost.safeStart = navLeftPx
    dragHost.safeEnd = navRightPx

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                dragHost.containerOriginInRoot = coords.positionInRoot()
                dragHost.containerSize = coords.size
            },
    ) {
        JwImportGlassToolbar(
            schoolName = schoolName,
            currentUrl = currentUrl,
            urlDraft = urlDraft,
            editingUrl = editingUrl,
            enabled = enabled,
            showAdapter = showAdapter,
            desktopUa = desktopUa,
            onBack = onBack,
            onEditOrSubmit = onEditOrSubmit,
            onSubmit = onSubmit,
            onChooseAdapter = onChooseAdapter,
            onToggleUa = onToggleUa,
            onRefresh = onRefresh,
            dragHost = dragHost,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .zIndex(dragHost.maxZOrderOf(TOOLBAR_CONTROL_IDS)),
        )
        JwImportGlassCaptureBar(
            enabled = enabled,
            navigationHint = navigationHint,
            onCapture = onCapture,
            dragHost = dragHost,
            diagnosticOnly = diagnosticOnly,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .zIndex(dragHost.maxZOrderOf(CAPTURE_BAR_CONTROL_IDS)),
        )
    }
}

/** Browser chrome only: each control owns its material; there is no enclosing glass panel. */
@Composable
internal fun JwImportGlassToolbar(
    schoolName: String,
    currentUrl: String,
    urlDraft: TextFieldState,
    editingUrl: Boolean,
    enabled: Boolean,
    showAdapter: Boolean,
    desktopUa: Boolean,
    onBack: () -> Unit,
    onEditOrSubmit: () -> Unit,
    onSubmit: () -> Unit,
    onChooseAdapter: () -> Unit,
    onToggleUa: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    dragHost: JwGlassDragHostState = remember { JwGlassDragHostState() },
) {
    val colors = MaterialTheme.colorScheme
    val editLabel = stringResource(if (editingUrl) R.string.jw_url_submit else R.string.jw_edit_url)
    var collapsed by rememberSaveable { mutableStateOf(true) }
    val effectiveCollapsed = collapsed && !editingUrl

    // One elastic spring owns the entire toolbar choreography: the expand button physically
    // springs downward to row 2 (rotating its chevron), while row-1 action controls launch
    // from right to left out of the expand button's original top-right slot like an iOS Dock.
    val expandProgress by animateFloatAsState(
        targetValue = if (effectiveCollapsed) 0f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 380f),
        label = "JwImportGlassToolbarSharedSpring",
    )
    val density = LocalDensity.current
    val rowHeight = 48.dp
    val rowGap = 8.dp
    val itemGap = 8.dp
    val rowPitchPx = with(density) { (rowHeight + rowGap).toPx() }
    val cascadeStepPx = with(density) { 12.dp.toPx() }
    val clampedProgress = expandProgress.coerceIn(0f, 1f)
    val totalHeight = rowHeight + (rowHeight + rowGap) * expandProgress.coerceAtLeast(0f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .height(totalHeight)
            .zIndex(dragHost.maxZOrderOf(TOOLBAR_CONTROL_IDS)),
    ) {
        // Row 1 start: Back button remains anchored top-left across collapsed and expanded states.
        JwImportGlassIconButton(
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            label = stringResource(R.string.back),
            tag = "jw_back",
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .jwDraggableGlassControl(JwGlassControlId.Back, dragHost),
        )

        // Row 1 expanded action cluster: springs out right-to-left from the top-right toggle slot.
        if (expandProgress > 0.01f) {
            val clusterAlpha = (expandProgress * 1.5f).coerceIn(0f, 1f)
            val clusterScaleX = (0.22f + 0.78f * expandProgress).coerceAtLeast(0.01f)
            val clusterScaleY = (0.72f + 0.28f * expandProgress).coerceAtLeast(0.01f)
            val controlsInteractive = !effectiveCollapsed
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(rowHeight)
                    .padding(start = rowHeight + itemGap)
                    .align(Alignment.TopEnd)
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(1f, 0.5f)
                        scaleX = clusterScaleX
                        scaleY = clusterScaleY
                        alpha = clusterAlpha
                    },
                horizontalArrangement = Arrangement.spacedBy(itemGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                JwImportGlassAddressField(
                    currentUrl = currentUrl,
                    state = urlDraft,
                    editing = editingUrl,
                    enabled = enabled && controlsInteractive,
                    onStartEditing = onEditOrSubmit,
                    onSubmit = onSubmit,
                    modifier = Modifier
                        .weight(1f)
                        .jwDraggableGlassControl(JwGlassControlId.Address, dragHost, enabled = !editingUrl && controlsInteractive)
                        .graphicsLayer {
                            translationX = (1f - expandProgress) * cascadeStepPx * 4f
                        },
                )
                JwImportGlassIconButton(
                    icon = if (editingUrl) Icons.Rounded.Check else Icons.Rounded.Edit,
                    label = editLabel,
                    tag = "jw_url_edit",
                    enabled = enabled && controlsInteractive,
                    onClick = onEditOrSubmit,
                    modifier = Modifier
                        .jwDraggableGlassControl(JwGlassControlId.EditUrl, dragHost, enabled = controlsInteractive)
                        .graphicsLayer {
                            translationX = (1f - expandProgress) * cascadeStepPx * 3f
                        },
                )
                if (showAdapter) {
                    JwImportGlassIconButton(
                        icon = Icons.Rounded.School,
                        label = stringResource(R.string.jw_select_academic_adapter),
                        tag = "jw_select_adapter",
                        enabled = enabled && controlsInteractive,
                        onClick = onChooseAdapter,
                        modifier = Modifier
                            .jwDraggableGlassControl(JwGlassControlId.Adapter, dragHost, enabled = controlsInteractive)
                            .graphicsLayer {
                                translationX = (1f - expandProgress) * cascadeStepPx * 2f
                            },
                    )
                }
                JwImportGlassIconButton(
                    icon = if (desktopUa) Icons.Rounded.PhoneAndroid else Icons.Rounded.Computer,
                    label = stringResource(if (desktopUa) R.string.jw_toggle_mobile_ua else R.string.jw_toggle_desktop_ua),
                    tag = "jw_toggle_ua",
                    enabled = enabled && controlsInteractive,
                    onClick = onToggleUa,
                    modifier = Modifier
                        .jwDraggableGlassControl(JwGlassControlId.ToggleUa, dragHost, enabled = controlsInteractive)
                        .graphicsLayer {
                            translationX = (1f - expandProgress) * cascadeStepPx
                        },
                )
                JwImportGlassIconButton(
                    icon = Icons.Rounded.Refresh,
                    label = stringResource(R.string.jw_refresh),
                    tag = "jw_refresh",
                    enabled = enabled && controlsInteractive,
                    onClick = onRefresh,
                    modifier = Modifier
                        .jwDraggableGlassControl(JwGlassControlId.Refresh, dragHost, enabled = controlsInteractive),
                )
            }
        }

        // School name chip + expand/collapse toggle spring down together into row 2.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(rowHeight)
                .align(Alignment.TopStart)
                .graphicsLayer {
                    translationY = rowPitchPx * expandProgress
                }
                .zIndex(dragHost.maxZOrderOf(SECOND_ROW_CONTROL_IDS)),
            horizontalArrangement = Arrangement.spacedBy(itemGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = (rowHeight + itemGap) * (1f - clampedProgress))
                    .zIndex(dragHost.zOrderOf(JwGlassControlId.SchoolName)),
                contentAlignment = Alignment.CenterStart,
            ) {
                JwImportSchoolNameChip(schoolName, colors, dragHost)
            }
            JwImportGlassIconButton(
                icon = Icons.Rounded.KeyboardArrowDown,
                label = stringResource(if (effectiveCollapsed) R.string.expand else R.string.collapse),
                tag = "jw_toolbar_collapse_toggle",
                onClick = { collapsed = !effectiveCollapsed },
                iconRotation = 180f * clampedProgress,
                modifier = Modifier.jwDraggableGlassControl(JwGlassControlId.ToggleCollapse, dragHost),
            )
        }
    }
}

@Composable
private fun JwImportSchoolNameChip(
    schoolName: String,
    colors: androidx.compose.material3.ColorScheme,
    dragHost: JwGlassDragHostState,
) {
    val dragModifier = Modifier.jwDraggableGlassControl(JwGlassControlId.SchoolName, dragHost)
    if (glasmioChromeEnabled()) {
        GlassSurface(
            modifier = dragModifier.heightIn(min = 40.dp),
            shape = CircleShape,
            emphasis = GlassEmphasis.Regular,
        ) {
            Box(
                modifier = Modifier.padding(horizontal = SleepyTheme.Spacing.sm, vertical = 9.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = schoolName,
                    style = MaterialTheme.typography.titleSmall.copy(
                        shadow = floatingTextShadow(colors.onSurface),
                    ),
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        return
    }
    Text(
        text = schoolName,
        modifier = dragModifier
            .glassControl(
                shape = CircleShape,
                role = GlassMaterialRole.Menu,
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        style = MaterialTheme.typography.titleSmall.copy(
            shadow = floatingTextShadow(colors.onSurface),
        ),
        color = colors.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun JwImportGlassAddressField(
    currentUrl: String,
    state: TextFieldState,
    editing: Boolean,
    enabled: Boolean,
    onStartEditing: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val hint = stringResource(R.string.jw_url_hint)
    val editLabel = stringResource(R.string.jw_edit_url)
    val interaction = remember { MutableInteractionSource() }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(editing) {
        if (editing) {
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }
    val innerContent: @Composable () -> Unit = {
        if (editing) {
            if (state.text.isEmpty()) {
                Text(hint, color = colors.onSurfaceVariant, fontSize = SleepyTextStyle.sectionHead().fontSize, maxLines = 1)
            }
            BasicTextField(
                state = state,
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester)
                    .dbgTag("jw_url_field", role = "textbox")
                    .semantics { contentDescription = hint },
                enabled = enabled,
                textStyle = TextStyle(color = colors.onSurface, fontSize = SleepyTextStyle.sectionHead().fontSize, lineHeight = 20.sp),
                cursorBrush = SolidColor(colors.primary),
                lineLimits = TextFieldLineLimits.SingleLine,
                scrollState = rememberScrollState(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Go,
                ),
                onKeyboardAction = KeyboardActionHandler { onSubmit() },
            )
        } else {
            Text(
                text = currentUrl.ifBlank { hint },
                color = colors.onSurface,
                fontSize = SleepyTextStyle.sectionHead().fontSize,
                lineHeight = 20.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    Box(
        modifier = modifier.heightIn(min = 44.dp).then(
            if (editing) Modifier else Modifier
                .dbgTag("jw_url_display", text = currentUrl, role = "button")
                .semantics { contentDescription = editLabel }
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onStartEditing,
                ),
        ),
        contentAlignment = Alignment.Center,
    ) {
        if (glasmioChromeEnabled()) {
            GlassSurface(
                modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp),
                shape = CircleShape,
                emphasis = GlassEmphasis.Regular,
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = SleepyTheme.Spacing.sm, vertical = 10.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    innerContent()
                }
            }
        } else {
            Box(
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                    .glassControl(shape = CircleShape, interactionSource = interaction)
                    .padding(horizontal = SleepyTheme.Spacing.sm, vertical = 11.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                innerContent()
            }
        }
    }
}

/** Import-page sizing choice: 44dp body inside a separate 48dp accessible target. */
@Composable
private fun JwImportGlassIconButton(
    icon: ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    iconRotation: Float = 0f,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val rotationModifier = if (iconRotation != 0f) {
        Modifier.graphicsLayer { rotationZ = iconRotation }
    } else {
        Modifier
    }
    if (glasmioChromeEnabled()) {
        GlasmioIsolatedIconButton(
            icon = icon,
            contentDescription = label,
            onClick = { if (enabled) onClick() },
            modifier = modifier.size(44.dp).dbgTag(tag, text = label, role = "button"),
            size = 44.dp,
            iconSize = 20.dp,
            tint = if (enabled) colors.onSurface else colors.onSurface.copy(alpha = SleepyTheme.Alpha.disabled),
            iconModifier = rotationModifier,
        )
        return
    }
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier.size(48.dp).dbgTag(tag, text = label, role = "button")
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier.size(44.dp).glassControl(
                shape = CircleShape,
                enabled = enabled,
                interactionSource = interaction,
                pressedContentAlpha = .5f,
            ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = rotationModifier.size(22.dp),
                tint = if (enabled) colors.onSurface else colors.onSurface.copy(alpha = SleepyTheme.Alpha.disabled),
            )
        }
    }
}

/** The instructional copy and primary action remain independent of the page's bottom backing. */
@Composable
internal fun JwImportGlassCaptureBar(
    enabled: Boolean,
    navigationHint: String?,
    onCapture: () -> Unit,
    modifier: Modifier = Modifier,
    dragHost: JwGlassDragHostState = remember { JwGlassDragHostState() },
    diagnosticOnly: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val captureLabel = stringResource(if (diagnosticOnly) R.string.jw_diag_capture else R.string.jw_import_page)
    val hintContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier.padding(horizontal = SleepyTheme.Spacing.sm, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = stringResource(if (diagnosticOnly) R.string.jw_diag_capture_hint else R.string.jw_after_login),
                style = MaterialTheme.typography.bodySmall.copy(
                    shadow = floatingTextShadow(colors.onSurfaceVariant),
                ),
                color = colors.onSurfaceVariant,
            )
            Text(
                text = navigationHint ?: stringResource(R.string.jw_nav_hint),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Medium,
                    shadow = floatingTextShadow(colors.onSurface),
                ),
                color = colors.onSurface,
            )
            Text(
                text = stringResource(R.string.jw_glass_drag_hint),
                style = MaterialTheme.typography.bodySmall.copy(
                    shadow = floatingTextShadow(colors.onSurfaceVariant),
                ),
                color = colors.onSurfaceVariant,
            )
        }
    }
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val hintDragModifier = Modifier
            .weight(1f)
            .jwDraggableGlassControl(JwGlassControlId.HintCard, dragHost)
        if (glasmioChromeEnabled()) {
            GlassSurface(
                modifier = hintDragModifier,
                shape = SleepyTheme.shapes.large,
                emphasis = GlassEmphasis.Regular,
            ) {
                hintContent()
            }
        } else {
            Box(
                modifier = hintDragModifier.glassControl(
                    shape = SleepyTheme.shapes.large,
                    role = GlassMaterialRole.Menu,
                ),
            ) {
                hintContent()
            }
        }
        if (glasmioChromeEnabled()) {
            GlasmioProminentActionButton(
                onClick = onCapture,
                enabled = enabled,
                modifier = Modifier
                    .jwDraggableGlassControl(JwGlassControlId.Capture, dragHost)
                    .dbgTag("jw_capture", text = captureLabel, role = "button"),
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                Text(captureLabel, modifier = Modifier.padding(start = 6.dp))
            }
        } else {
            GlassButton(
                onClick = onCapture,
                enabled = enabled,
                modifier = Modifier
                    .jwDraggableGlassControl(JwGlassControlId.Capture, dragHost)
                    .dbgTag("jw_capture", text = captureLabel, role = "button"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                Text(captureLabel, modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

/** A small opposite-tone halo keeps floating labels legible across changing page content. */
private fun floatingTextShadow(textColor: Color): Shadow = Shadow(
    color = if (textColor.luminance() > .5f) Color.Black.copy(alpha = .45f)
        else Color.White.copy(alpha = .65f),
    offset = Offset(0f, .5f),
    blurRadius = 3f,
)
