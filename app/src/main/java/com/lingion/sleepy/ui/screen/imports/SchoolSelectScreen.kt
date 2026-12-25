package com.lingion.sleepy.ui.screen.imports

import com.lingion.sleepy.ui.component.AccordionTextButton
import com.lingion.sleepy.ui.component.accordionContentSize

import com.lingion.sleepy.ui.theme.noRippleGlassClickable
import android.Manifest
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedCard
import com.lingion.sleepy.ui.component.liquidglass.GlassTextButton as TextButton
import com.lingion.sleepy.ui.component.liquidglass.GlasmioIsolatedIconButton
import com.lingion.sleepy.ui.component.liquidglass.glasmioChromeEnabled
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import com.lingion.sleepy.R
import com.lingion.sleepy.data.jw.JwImportViewModel
import com.lingion.sleepy.data.jw.JwProtocol
import com.lingion.sleepy.data.jw.JwSchoolInfo
import com.lingion.sleepy.data.jw.SchoolDomainMatch
import com.lingion.sleepy.data.jw.SchoolCityIndex
import com.lingion.sleepy.data.jw.SchoolSearchIndex
import com.lingion.sleepy.data.jw.SchoolLocationState
import com.lingion.sleepy.data.jw.RecentJwSchools
import com.lingion.sleepy.util.AppPrefs
import com.lingion.sleepy.console.ui.dbgTag
import com.lingion.sleepy.ui.component.SettingsGlassBackplate
import com.lingion.sleepy.ui.component.SettingsGroupedList
import com.lingion.sleepy.ui.component.SettingsGroupedRowSurface
import com.lingion.sleepy.ui.component.SettingsLayout
import com.lingion.sleepy.ui.component.SettingsListRow
import com.lingion.sleepy.ui.component.SettingsSectionTitle
import io.github.neoruaa.glasmio.ui.GlasmioSearchBar
import io.github.neoruaa.glasmio.core.LocalGlassDimensions
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.SleepyTheme
import com.lingion.sleepy.ui.theme.UiStyle
import com.lingion.sleepy.ui.theme.noRippleClickable
import kotlinx.coroutines.launch
import com.kyant.capsule.ContinuousRoundedRectangle

// SettingsPreferenceEntry rows with a subtitle (as used for the possible-schools list) enforce
// a 68dp minimum row height. The visible viewport is capped at an exact multiple of this height
// so the list always ends on a row boundary instead of clipping a row mid-text.
private val SCHOOL_POSSIBLE_LIST_ROW_HEIGHT = 64.dp
private const val SCHOOL_POSSIBLE_LIST_VISIBLE_ROWS = 5

private fun looksLikeUrl(s: String): Boolean {
    val t = s.trim()
    if (t.startsWith("http://") || t.startsWith("https://")) return true
    if (t.matches(Regex("""[a-zA-Z0-9][-a-zA-Z0-9]{0,62}\.[a-zA-Z]{2,}([/:].*)?"""))) return true
    if (t.matches(Regex("""\d{1,3}\.\d{1,3}\.\d{1,3}\.\d{1,3}(:\d+)?(/.*)?"""))) return true
    return false
}

private fun normalizeUrl(s: String): String {
    val t = s.trim()
    return if (t.startsWith("http://") || t.startsWith("https://")) t else "https://$t"
}

/** 学校首字母分组 */
private data class SchoolSection(
    val letter: String,
    val schools: List<JwSchoolInfo>
)

/**
 * 生成学校的完整拼音排序键。
 * 使用 schools.json 中的 sortKeyFull 字段（完整拼音，如 "haerbingongchengdaxue"），
 * 保证同首字母内严格按拼音字典序排列（ha < hai < hang < he ... < hua < huanan）。
 */
private fun schoolSortKey(s: JwSchoolInfo): String = s.sortOrderKey

/** 把扁平学校列表按完整拼音排序后，按首字母分组 */
private fun groupByLetter(schools: List<JwSchoolInfo>): List<SchoolSection> {
    if (schools.isEmpty()) return emptyList()
    // 1. 按完整拼音排序
    val sorted = schools.sortedWith(compareBy { schoolSortKey(it) })
    // 2. 按首字母分组
    val groups = linkedMapOf<String, MutableList<JwSchoolInfo>>()
    for (s in sorted) {
        val letter = if (s.sortKey.isNotEmpty() && s.sortKey[0].isLetter()) {
            s.sortKey[0].uppercase()
        } else {
            "★"
        }
        groups.getOrPut(letter) { mutableListOf() }.add(s)
    }
    return groups.map { (k, v) -> SchoolSection(k, v) }
}

/**
 * 学校选择页 — 教务直连第一步
 *
 * 数据来自 assets/schools.json；城市推荐元数据来自 assets/school_cities.json。
 * 右侧字母索引栏可点击/滑动跳转到对应分组
 */
@Composable
fun SchoolSelectScreen(
    onSchoolSelected: (JwSchoolInfo) -> Unit,
    onBack: () -> Unit,
    onDiagnoseSchool: (JwSchoolInfo) -> Unit = {},
    viewModel: JwImportViewModel = viewModel()
) {
    val schools by viewModel.schools.collectAsState()
    val locationState by viewModel.schoolLocation.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumeLocationAfterSettings by rememberSaveable { mutableStateOf(false) }
    val requestedPermissions = arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
    val hasLocationPermission = {
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        // The locator derives accuracy from actual system grants, including approximate-only access.
        viewModel.locateSchoolCity()
    }
    val requestLocation: () -> Unit = {
        if (hasLocationPermission()) viewModel.locateSchoolCity()
        else locationPermission.launch(requestedPermissions)
    }
    val openPermissionSettings: () -> Unit = {
        try {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}")))
        } catch (_: ActivityNotFoundException) { /* Some ROMs do not provide this settings page. */ }
    }
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) viewModel.cancelSchoolLocation()
            // Only continue a lookup when its button opened system location settings.
            // Entering this screen or returning from permission settings does not locate.
            if (event == Lifecycle.Event.ON_RESUME && resumeLocationAfterSettings) {
                resumeLocationAfterSettings = false
                viewModel.locateSchoolCity()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.cancelSchoolLocation()
        }
    }
    val retryLocation: () -> Unit = {
        if (locationState == SchoolLocationState.LocationDisabled) {
            try {
                context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                resumeLocationAfterSettings = true
            } catch (_: ActivityNotFoundException) { /* Keep manual lookup available. */ }
        } else {
            requestLocation()
        }
    }
    // 搜索词 rememberSaveable: 选校进 WebView 再返回, 列表滚动位置由 JwImportActivity
    // stage 分支的 SaveableStateProvider 恢复, 搜索词也要跟着回来(remember 会随覆盖销毁)
    var searchValue by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue())
    }
    val query = searchValue.text
    // Keep the page search in Glasmio's frosted state. The trailing x clears the query;
    // it does not turn the control back into a flat Material track.
    var searchActive by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()

    // 「自定义教务链接」入口 → 聚焦搜索框 + 弹键盘 (用户点入口直接开始输入 URL)
    val searchFocusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    val fieldColors = SleepyTheme.fieldColors()

    val searchIndex = remember(schools) { SchoolSearchIndex(schools) }
    val filtered = remember(searchIndex, query) { searchIndex.search(query) }

    val isUrl = remember(query) { looksLikeUrl(query) }
    val urlProtocol = remember(query, isUrl) {
        if (isUrl) viewModel.detectProtocolFromUrl(query) else null
    }

    // 按字母分组（仅无搜索时显示分组+索引栏）
    val sections = remember(filtered) { groupByLetter(filtered) }
    val showIndexBar = query.isBlank() && sections.size > 1
    val showRecommendations = query.isBlank()
    val isGlasmio = SettingsLayout.isGlasmioSettings
    // 最近成功导入的学校：空态完全不插入列表项，首次进入时列表结构与原来一致；
    // 搜索时也收起，避免在搜索结果顶部混入未过滤的卡片。
    val recentKeysFlow = remember(context) { AppPrefs.recentJwSchoolKeysFlow(context) }
    val recentSchoolKeys by recentKeysFlow.collectAsState(
        initial = remember { AppPrefs.getRecentJwSchoolKeys(context) }
    )
    val recentSchools = remember(schools, recentSchoolKeys) {
        RecentJwSchools.resolve(recentSchoolKeys, schools)
    }
    val showRecentSchools = query.isBlank() && recentSchools.isNotEmpty()
    val city = (locationState as? SchoolLocationState.Ready)?.city
    val recommendedSchools = remember(schools, city) {
        city?.let { SchoolCityIndex.schoolsInCity(schools, it) }.orEmpty()
    }
    // custom_url_entry 恒占一项；possible_schools 与 recent_schools 各在可见时占一项。
    // 字母索引的偏移必须跟着这两张卡片一起变，否则点击字母会跳错分组。
    val sectionStartIndex = 1 + (if (showRecommendations) 1 else 0) + (if (showRecentSchools) 1 else 0)

    val listState = rememberLazyListState()

    // section letter → list index 映射。虚拟化列表中每个学校都是一个 item，
    // 因此必须把 header 和该组的所有学校都计入偏移。
    val letterToIndex = remember(sections, sectionStartIndex, isGlasmio) {
        val map = mutableMapOf<String, Int>()
        var idx = sectionStartIndex
        for (sec in sections) {
            map[sec.letter] = idx
            idx += 1 + sec.schools.size
        }
        map
    }

    // 当前激活字母（用于高亮）— 起始索引随推荐卡是否显示而变化。
    val activeLetter by remember(sections, sectionStartIndex, isGlasmio) {
        derivedStateOf {
            val firstVisible = listState.firstVisibleItemIndex
            var runningIdx = sectionStartIndex
            for (sec in sections) {
                val headerIdx = runningIdx
                val lastSchoolIdx = runningIdx + sec.schools.size
                if (firstVisible in headerIdx..lastSchoolIdx) return@derivedStateOf sec.letter
                runningIdx = lastSchoolIdx + 1
            }
            null
        }
    }

    com.lingion.sleepy.ui.component.SleepySubpageScaffold(
        title = stringResource(R.string.select_school),
        onBack = onBack,
        backDbgTag = "school_back",
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (SettingsLayout.isGlasmioSettings) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    GlasmioSearchBar(
                        query = searchValue,
                        onQueryChange = { searchValue = it },
                        active = searchActive,
                        onActiveChange = { searchActive = it },
                        onClose = {
                            searchValue = TextFieldValue()
                            searchActive = false
                        },
                        // Glasmio's native placeholder is a single-line iOS label. The full
                        // Material copy wraps at 360dp, so keep the same meaning in a compact
                        // localized form for the glass control.
                        placeholder = stringResource(R.string.search_school_url_short),
                        closeContentDescription = stringResource(R.string.cancel),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    // GlasmioSearchBar owns the visible glass material. This transparent
                    // editor keeps the existing school_search test/accessibility contract
                    // pointed at a real editable node and forwards into the same state.
                    BasicTextField(
                        value = searchValue,
                        onValueChange = {
                            searchValue = it
                            searchActive = true
                        },
                        modifier = Modifier
                            .size(1.dp)
                            .alpha(0f)
                            .focusRequester(searchFocusRequester)
                            .dbgTag("school_search", role = "textbox"),
                        textStyle = TextStyle(color = Color.Transparent),
                        cursorBrush = SolidColor(Color.Transparent),
                        singleLine = true,
                    )
                }
                Text(
                    text = stringResource(R.string.school_pinyin_hint),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = SettingsLayout.pageInset),
                    style = SettingsLayout.descriptionStyle,
                    color = colors.onSurfaceVariant,
                )
                BackHandler(enabled = searchActive) {
                    searchActive = false
                    keyboard?.hide()
                    onBack()
                }
            } else {
                TextField(
                    value = query,
                    onValueChange = { searchValue = TextFieldValue(it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .dbgTag("school_search", role = "textbox")
                        .focusRequester(searchFocusRequester)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    placeholder = { Text(stringResource(R.string.search_school_url), color = colors.onSurfaceVariant) },
                    singleLine = true,
                    shape = SleepyTheme.fieldShape,
                    colors = fieldColors
                )
                Text(
                    text = stringResource(R.string.school_pinyin_hint),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = SettingsLayout.pageInset),
                    style = SettingsLayout.descriptionStyle,
                    color = colors.onSurfaceVariant,
                )
            }

            // 计数行
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SettingsLayout.pageInset, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.jw_catalog_counts, schools.size, schools.count { it.isSupported && it.canImport }, schools.count { it.isUnverified }),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
                if (query.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.school_match_count, filtered.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.primary
                    )
                }
            }

            if (isUrl) {
                val urlInset = if (isGlasmio) 0.dp else SettingsLayout.pageInset
                // Keep exact catalogue identities so typed URLs cannot bypass admission prompts.
                val customSchoolName = stringResource(R.string.custom_school_name)
                val urlSelections = remember(query, schools, urlProtocol, customSchoolName) {
                    SchoolDomainMatch.selectionsForUrl(
                        normalizeUrl(query.trim()), schools, urlProtocol, customSchoolName
                    )
                }
                if (urlSelections.size == 1) {
                    val school = urlSelections.single()
                    Box(modifier = Modifier.padding(horizontal = urlInset)) {
                        UrlDirectRow(
                            url = query.trim(),
                            protocolType = urlProtocol,
                            matchedSchool = school.takeIf { it in schools },
                            onClick = { onSchoolSelected(school) },
                            onDiagnose = { onDiagnoseSchool(school) },
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 240.dp),
                        contentPadding = PaddingValues(horizontal = urlInset),
                    ) {
                        items(urlSelections, key = { it.stableKey }) { school ->
                            SchoolRow(school, onClick = { onSchoolSelected(school) }, onDiagnose = { onDiagnoseSchool(school) })
                        }
                    }
                }
            }

            if (filtered.isEmpty() && !isUrl) {
                EmptyState(schools.isEmpty())
            } else if (isUrl && filtered.isEmpty()) {
                // URL only, no school list
            } else {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.Top
                ) {
                    // 学校列表
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        if (showRecentSchools) {
                            item(key = "recent_schools") {
                                RecentSchoolsCard(
                                    schools = recentSchools,
                                    onSchoolSelected = onSchoolSelected,
                                    onDiagnoseSchool = onDiagnoseSchool,
                                )
                            }
                        }
                        if (showRecommendations) {
                            item(key = "possible_schools") {
                                PossibleSchoolsCard(
                                    state = locationState,
                                    schools = recommendedSchools,
                                    isLoadingSchools = schools.isEmpty(),
                                    onLocate = retryLocation,
                                    onPermissionSettings = openPermissionSettings,
                                    onSchoolSelected = onSchoolSelected,
                                    onDiagnoseSchool = onDiagnoseSchool,
                                )
                            }
                        }
                        // 自定义教务链接入口 — 位于推荐卡后、A 分组前，不随搜索过滤消失:
                        // 学校不在目录里的用户从这里走, 点了直接聚焦搜索框弹键盘输 URL
                        item(key = "custom_url_entry") {
                            CustomUrlEntryRow(
                                onClick = {
                                    searchActive = true
                                    searchFocusRequester.requestFocus()
                                    keyboard?.show()
                                }
                            )
                            if (!isGlasmio) {
                                HorizontalDivider(color = colors.outlineVariant.copy(alpha = SleepyTheme.Alpha.hairline))
                            }
                        }
                        if (isGlasmio) {
                            sections.forEach { section ->
                                item(key = "section_${section.letter}") {
                                    SectionHeader(letter = section.letter)
                                }
                                itemsIndexed(
                                    items = section.schools,
                                    key = { _, school -> school.stableKey },
                                ) { schoolIndex, school ->
                                    SettingsVirtualizedSchoolRow(
                                        school = school,
                                        first = schoolIndex == 0,
                                        last = schoolIndex == section.schools.lastIndex,
                                        onClick = { onSchoolSelected(school) },
                                        onDiagnose = { onDiagnoseSchool(school) },
                                    )
                                }
                            }
                        } else {
                            sections.forEach { section ->
                                item(key = "header_${section.letter}") {
                                    SectionHeader(letter = section.letter)
                                }
                                items(
                                    items = section.schools,
                                    key = { it.stableKey }
                                ) { school ->
                                    SchoolRow(
                                        school = school,
                                        onClick = { onSchoolSelected(school) },
                                        onDiagnose = { onDiagnoseSchool(school) },
                                    )
                                    HorizontalDivider(color = colors.outlineVariant.copy(alpha = SleepyTheme.Alpha.hairline))
                                }
                            }
                        }
                    }

                    // 字母索引栏
                    if (showIndexBar) {
                        AlphabetIndexBar(
                            letters = sections.map { it.letter },
                            activeLetter = activeLetter,
                            onLetterTap = { letter ->
                                val targetIdx = letterToIndex[letter]
                                if (targetIdx != null) {
                                    scope.launch {
                                        listState.scrollToItem(targetIdx)
                                    }
                                }
                            },
                            modifier = Modifier
                                .width(32.dp)
                                .fillMaxSize()
                        )
                    }
                }
            }
        }
    }
}

/**
 * 最近通过教务直连成功导入的学校 — 放在选校页最顶端，最多 3 所。
 * 复用 [SchoolRow] 与原有的 onSchoolSelected，点击后的确认弹窗/导航行为不变。
 */
@Composable
private fun RecentSchoolsCard(
    schools: List<JwSchoolInfo>,
    onSchoolSelected: (JwSchoolInfo) -> Unit,
    onDiagnoseSchool: (JwSchoolInfo) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    if (SettingsLayout.isGlasmioSettings) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).dbgTag("school_recent_card"),
        ) {
            SettingsSectionTitle(stringResource(R.string.recent_import_schools))
            Text(
                text = stringResource(R.string.recent_import_schools_hint),
                modifier = Modifier.padding(horizontal = 16.dp),
                style = SettingsLayout.descriptionStyle,
                color = colors.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            SettingsGroupedList {
                schools.forEachIndexed { index, school ->
                    SettingsListRow(
                        title = school.name,
                        subtitle = schoolSubtitle(school),
                        subtitleMaxLines = 1,
                        leading = { Icon(Icons.Rounded.School, null, tint = colors.primary, modifier = Modifier.size(24.dp)) },
                        onClick = { onSchoolSelected(school) },
                        trailing = diagnoseTrailing(school) { onDiagnoseSchool(school) },
                        showDisclosure = true,
                        showTopSeparator = index > 0,
                        modifier = Modifier.dbgTag("school_item", text = school.name, role = "button"),
                    )
                }
            }
        }
    } else androidx.compose.material3.Surface(
        shape = SettingsLayout.groupShape(),
        color = colors.surfaceContainer,
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).dbgTag("school_recent_card")
    ) {
        Column(modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp)) {
            Column(
                modifier = Modifier.padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(text = stringResource(R.string.recent_import_schools), style = SettingsLayout.cardTitleStyle, color = colors.onSurface)
                Text(text = stringResource(R.string.recent_import_schools_hint), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Spacer(modifier = Modifier.height(4.dp))
            schools.forEachIndexed { index, school ->
                if (index > 0) HorizontalDivider(color = colors.outlineVariant.copy(alpha = SleepyTheme.Alpha.hairline))
                SchoolRow(school, onClick = { onSchoolSelected(school) }, onDiagnose = { onDiagnoseSchool(school) })
            }
        }
    }
}

/** Same-city suggestions stay inside one outlined box and use the original school click path. */
@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun PossibleSchoolsCard(
    state: SchoolLocationState,
    schools: List<JwSchoolInfo>,
    isLoadingSchools: Boolean,
    onLocate: () -> Unit,
    onPermissionSettings: () -> Unit,
    onSchoolSelected: (JwSchoolInfo) -> Unit,
    onDiagnoseSchool: (JwSchoolInfo) -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val city = (state as? SchoolLocationState.Ready)?.city
    var expanded by rememberSaveable(city) { mutableStateOf(false) }
    val schoolsState = rememberLazyListState()
    LaunchedEffect(expanded, city) {
        if (!expanded) schoolsState.scrollToItem(0)
    }
    if (SettingsLayout.isGlasmioSettings) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).dbgTag("school_possible_card")) {
            SettingsGlassBackplate(
                modifier = Modifier.fillMaxWidth().dbgTag("school_possible_backplate", clickable = false),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                stringResource(R.string.possible_schools),
                                modifier = Modifier.dbgTag("school_possible_title", clickable = false),
                                style = SettingsLayout.cardTitleStyle,
                                color = colors.onSurface,
                            )
                            Text(
                                text = schoolLocationCompactSummary(state, schools.size),
                                modifier = Modifier.dbgTag("school_possible_summary", clickable = false),
                                style = SettingsLayout.descriptionStyle,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        when {
                            state == SchoolLocationState.Locating -> {
                                CircularProgressIndicator(
                                    modifier = Modifier.padding(start = 12.dp).size(20.dp),
                                    strokeWidth = 2.dp,
                                )
                            }
                            state != SchoolLocationState.Locating -> {
                                TextButton(
                                    modifier = Modifier
                                        .padding(start = 12.dp)
                                        .dbgTag("school_locate", role = "button"),
                                    onClick = onLocate,
                                ) {
                                    Text(stringResource(when (state) {
                                        SchoolLocationState.Idle -> R.string.school_location_locate
                                        SchoolLocationState.PermissionDenied -> R.string.school_location_enable
                                        SchoolLocationState.LocationDisabled -> R.string.school_location_settings
                                        else -> R.string.school_location_retry
                                    }))
                                }
                            }
                        }
                    }
                    PossibleSchoolsContent(
                        state = state,
                        schools = schools,
                        isLoadingSchools = isLoadingSchools,
                        expanded = expanded,
                        schoolListState = schoolsState,
                        onPermissionSettings = onPermissionSettings,
                        onToggleExpanded = { expanded = !expanded },
                        onSchoolSelected = onSchoolSelected,
                        onDiagnoseSchool = onDiagnoseSchool,
                    )
                }
            }
        }
    } else androidx.compose.material3.Surface(shape = SettingsLayout.groupShape(), color = colors.surfaceContainer, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(stringResource(R.string.possible_schools),
                        style = SettingsLayout.cardTitleStyle, color = colors.onSurface)
                    Text(
                        text = when (state) {
                            is SchoolLocationState.Ready -> pluralStringResource(R.plurals.school_location_city, schools.size, state.city, schools.size)
                            SchoolLocationState.Locating -> stringResource(R.string.school_location_loading)
                            SchoolLocationState.PermissionDenied -> stringResource(R.string.school_location_denied)
                            SchoolLocationState.AccuracyInsufficient -> stringResource(R.string.school_location_accuracy_insufficient)
                            SchoolLocationState.LocationDisabled -> stringResource(R.string.school_location_disabled)
                            SchoolLocationState.PositionUnavailable -> stringResource(R.string.school_location_no_fix)
                            SchoolLocationState.Unavailable -> stringResource(R.string.school_location_unavailable)
                            SchoolLocationState.Idle -> stringResource(R.string.school_location_hint)
                        },
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant
                    )
                }
                if (state == SchoolLocationState.Locating) {
                    CircularProgressIndicator(modifier = Modifier.padding(8.dp).size(20.dp), strokeWidth = 2.dp)
                } else {
                    TextButton(
                        modifier = Modifier.dbgTag("school_locate", role = "button"),
                        onClick = onLocate) {
                        Text(stringResource(when (state) {
                            SchoolLocationState.Idle -> R.string.school_location_locate
                            SchoolLocationState.PermissionDenied -> R.string.school_location_enable
                            SchoolLocationState.LocationDisabled -> R.string.school_location_settings
                            else -> R.string.school_location_retry
                        }))
                    }
                }
            }
            if (state is SchoolLocationState.Ready) {
                if (schools.isEmpty()) {
                    Text(stringResource(if (isLoadingSchools) R.string.loading else R.string.school_location_no_matches),
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp))
                } else {
                    Text(stringResource(R.string.school_location_city_hint),
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp))
                    LazyColumn(state = schoolsState, modifier = Modifier.accordionContentSize().heightIn(max = 360.dp)) {
                        items(if (expanded) schools else schools.take(5), key = { it.stableKey }) { school ->
                            SchoolRow(school, onClick = { onSchoolSelected(school) }, onDiagnose = { onDiagnoseSchool(school) })
                            HorizontalDivider(color = colors.outlineVariant.copy(alpha = SleepyTheme.Alpha.hairline))
                        }
                    }
                }
            }
            if (state == SchoolLocationState.PermissionDenied || state == SchoolLocationState.AccuracyInsufficient || state is SchoolLocationState.Ready) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (state is SchoolLocationState.Ready && schools.size > 5) {
                        AccordionTextButton(
                            expanded = expanded,
                            modifier = Modifier.dbgTag("school_recommended_expand", role = "button"),
                            onToggle = { expanded = !expanded },
                            label = stringResource(if (expanded) R.string.school_location_collapse else R.string.school_location_show_all),
                        )
                    }
                    TextButton(
                        modifier = Modifier.dbgTag("school_permission_settings", role = "button"),
                        onClick = onPermissionSettings) {
                        Text(stringResource(R.string.school_location_permission_settings))
                    }
                }
            }
        }
    }
}

@Composable
private fun schoolLocationCompactSummary(
    state: SchoolLocationState,
    schoolCount: Int,
): String = when (state) {
    is SchoolLocationState.Ready -> pluralStringResource(
        R.plurals.school_location_city_compact,
        schoolCount,
        state.city,
        schoolCount,
    )
    SchoolLocationState.Locating -> stringResource(R.string.school_location_loading)
    SchoolLocationState.PermissionDenied -> stringResource(R.string.school_location_denied_compact)
    SchoolLocationState.AccuracyInsufficient -> stringResource(R.string.school_location_accuracy_compact)
    SchoolLocationState.LocationDisabled -> stringResource(R.string.school_location_disabled_compact)
    SchoolLocationState.PositionUnavailable -> stringResource(R.string.school_location_no_fix_compact)
    SchoolLocationState.Unavailable -> stringResource(R.string.school_location_unavailable_compact)
    SchoolLocationState.Idle -> stringResource(R.string.school_location_hint_compact)
}

@Composable
private fun ColumnScope.PossibleSchoolsContent(
    state: SchoolLocationState,
    schools: List<JwSchoolInfo>,
    isLoadingSchools: Boolean,
    expanded: Boolean,
    schoolListState: androidx.compose.foundation.lazy.LazyListState,
    onPermissionSettings: () -> Unit,
    onToggleExpanded: () -> Unit,
    onSchoolSelected: (JwSchoolInfo) -> Unit,
    onDiagnoseSchool: (JwSchoolInfo) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    if (state is SchoolLocationState.Ready) {
        if (schools.isEmpty()) {
            Text(
                stringResource(if (isLoadingSchools) R.string.loading else R.string.school_location_no_matches),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                style = SettingsLayout.descriptionStyle,
                color = colors.onSurfaceVariant,
            )
        } else {
            LazyColumn(
                state = schoolListState,
                modifier = Modifier
                    .fillMaxWidth()
                    // Rows here render through SettingsPreferenceEntry with a subtitle, which
                    // measures 64dp (12 + 20 + 4 + 16 + 12). A flat 360dp
                    // cap (360 / 64 = 5.6 rows) clips the 6th row mid-text instead of ending on
                    // a row boundary. Cap at an exact multiple of the row height (5 full rows)
                    // so the scrollable viewport always ends cleanly, matching iOS list clipping.
                    .heightIn(max = SCHOOL_POSSIBLE_LIST_ROW_HEIGHT * SCHOOL_POSSIBLE_LIST_VISIBLE_ROWS)
                    .dbgTag("school_possible_list", clickable = false),
            ) {
                items(
                    items = schools.take(if (expanded) schools.size else 5),
                    key = { it.stableKey },
                ) { school ->
                    SettingsListRow(
                        title = school.name,
                        subtitle = schoolSubtitle(school),
                        subtitleMaxLines = 1,
                        leading = { Icon(Icons.Rounded.School, null, tint = colors.primary, modifier = Modifier.size(24.dp)) },
                        onClick = { onSchoolSelected(school) },
                        trailing = diagnoseTrailing(school) { onDiagnoseSchool(school) },
                        showDisclosure = true,
                        showTopSeparator = true,
                        modifier = Modifier.dbgTag(
                            "school_possible_school",
                            text = school.name,
                            role = "button",
                        ),
                    )
                }
            }
        }
    }
    if (state == SchoolLocationState.PermissionDenied || state == SchoolLocationState.AccuracyInsufficient || state is SchoolLocationState.Ready) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (state is SchoolLocationState.Ready && schools.size > 5) {
                AccordionTextButton(
                    expanded = expanded,
                    modifier = Modifier.dbgTag("school_recommended_expand", role = "button"),
                    onToggle = onToggleExpanded,
                    label = stringResource(if (expanded) R.string.school_location_collapse else R.string.school_location_show_all),
                )
            }
            TextButton(
                modifier = Modifier.dbgTag("school_permission_settings", role = "button"),
                onClick = onPermissionSettings,
            ) { Text(stringResource(R.string.school_location_permission_settings)) }
        }
    }
}

@Composable
private fun SettingsVirtualizedSchoolRow(
    school: JwSchoolInfo,
    first: Boolean,
    last: Boolean,
    onClick: () -> Unit,
    onDiagnose: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val radius = LocalGlassDimensions.current.regularCornerRadius
    val rowShape = when {
        first && last -> ContinuousRoundedRectangle(radius)
        first -> ContinuousRoundedRectangle(
            topStart = radius,
            topEnd = radius,
        )
        last -> ContinuousRoundedRectangle(
            bottomStart = radius,
            bottomEnd = radius,
        )
        else -> RectangleShape
    }
    SettingsGroupedRowSurface(
        shape = rowShape,
        modifier = Modifier.fillMaxWidth(),
    ) {
        SettingsListRow(
            title = school.name,
            subtitle = schoolSubtitle(school),
            subtitleMaxLines = 1,
            leading = { Icon(Icons.Rounded.School, null, tint = colors.primary, modifier = Modifier.size(24.dp)) },
            onClick = onClick,
            trailing = diagnoseTrailing(school, onDiagnose),
            showDisclosure = true,
            enabled = school.canImport,
            showTopSeparator = !first,
            modifier = Modifier.dbgTag("school_item", text = school.name, role = "button"),
        )
    }
}

/**
 * 「自定义教务链接」入口 — 位于推荐卡后、A 分组之前。
 * 与 UrlDirectRow 同构 (Link 图标 + primary 色) 但语义是引导: 点击不导入,
 * 而是聚焦搜索框弹键盘, 让用户把教务 URL 输进去 — 输入合法 URL 后
 * 搜索框下方出现 UrlDirectRow 完成实际导入。
 */
@Composable
private fun CustomUrlEntryRow(onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    if (SettingsLayout.isGlasmioSettings) {
        SettingsGroupedList {
            SettingsListRow(
                title = stringResource(R.string.custom_url_entry),
                subtitle = stringResource(R.string.custom_url_entry_hint),
                leading = {
                    Icon(Icons.Outlined.Link, null, tint = colors.primary, modifier = Modifier.size(24.dp))
                },
                onClick = onClick,
                showTopSeparator = false,
                modifier = Modifier.dbgTag("school_custom_url_entry", text = stringResource(R.string.custom_url_entry), role = "button"),
            )
        }
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .noRippleGlassClickable(onClick)
            .dbgTag("school_custom_url_entry", text = stringResource(R.string.custom_url_entry), role = "button")
            .padding(vertical = 12.dp, horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(SleepyTheme.shapes.small)
                .background(colors.primary),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Link,
                contentDescription = null,
                tint = colors.onPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.size(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.custom_url_entry),
                style = SettingsLayout.itemStyle,
                color = colors.primary
            )
            Text(
                text = stringResource(R.string.custom_url_entry_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun schoolSubtitle(school: JwSchoolInfo): String? {
    val endpoint = school.url
        .takeIf { it.isNotBlank() }
        ?.let { JwProtocol.displayName(school.type) + " · " + it.replace("https://", "").replace("http://", "").trimEnd('/') }
    val status = when (school.status) {
        JwSchoolInfo.STATUS_PENDING -> stringResource(R.string.jw_pending_pending)
        JwSchoolInfo.STATUS_GRAD_PENDING -> stringResource(R.string.jw_pending_pending) + " · " + stringResource(R.string.jw_pending_grad)
        JwSchoolInfo.STATUS_GRAD_SUPPORTED -> stringResource(R.string.jw_pending_grad)
        JwSchoolInfo.STATUS_LEGACY -> stringResource(R.string.jw_pending_legacy)
        else -> null
    }
    return listOfNotNull(endpoint, status).joinToString(" · ").takeIf { it.isNotBlank() }
}

/** 首字母分组标题，与设置页分组标题同一样式。 */
@Composable
private fun SectionHeader(letter: String) {
    Box(modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
        SettingsSectionTitle(letter)
    }
}

/** 右侧字母索引栏 — 支持点击+滑动 */
@Composable
private fun AlphabetIndexBar(
    letters: List<String>,
    activeLetter: String?,
    onLetterTap: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    var barCoords: LayoutCoordinates? by remember { mutableStateOf(null) }

    Box(
        modifier = modifier
            .dbgTag("school_index_bar", role = "slider", clickable = false)
            .onGloballyPositioned { barCoords = it }
            .pointerInput(letters) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Press || event.type == PointerEventType.Move) {
                            val change = event.changes.firstOrNull() ?: continue
                            if (!change.pressed) continue
                            val coords = barCoords ?: continue
                            val y = change.position.y
                            val barHeight = coords.size.height.toFloat()
                            if (barHeight <= 0f) continue
                            val ratio = (y / barHeight).coerceIn(0f, 0.999f)
                            val idx = (ratio * letters.size).toInt()
                            if (idx in letters.indices) {
                                onLetterTap(letters[idx])
                            }
                        }
                    }
                }
            }
            .padding(end = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        // 用 Layout 均匀撑满高度，每个字母占 1/N，触摸 Y→index 精准对应
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly
        ) {
            for (letter in letters) {
                val isActive = letter == activeLetter
                Text(
                    text = letter,
                    style = if (isActive) MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                    else MaterialTheme.typography.labelSmall,
                    color = if (isActive) colors.primary else colors.onSurfaceVariant,
                    modifier = Modifier
                        .clip(SleepyTheme.shapes.extraSmall)
                        .background(
                            if (isActive) colors.primaryContainer.copy(alpha = SleepyTheme.Alpha.inactive) else Color.Transparent
                        )
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }
    }
}

/** 只抓取并导出排查包、不保存课表的入口。44dp 恰好放进行高 68dp 的内容区，不会撑高列表行。 */
@Composable
private fun DiagnoseSchoolButton(schoolName: String, onClick: () -> Unit) {
    val label = stringResource(R.string.jw_diag_school_action, schoolName)
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .dbgTag("school_diagnose", text = label, role = "button"),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.BugReport,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
    }
}

/** 没有可用教务入口的学校无法抓取，因此不提供排错按钮。 */
private fun diagnoseTrailing(school: JwSchoolInfo, onDiagnose: () -> Unit): (@Composable () -> Unit)? =
    if (school.canImport) ({ DiagnoseSchoolButton(school.name, onDiagnose) }) else null

@Composable
private fun SchoolRow(school: JwSchoolInfo, onClick: () -> Unit, onDiagnose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    // Every entry can show its availability; the Activity gates actual navigation.
    val isClickable = school.canImport
    if (SettingsLayout.isGlasmioSettings) {
        SettingsListRow(
            title = school.name,
            subtitle = schoolSubtitle(school),
            subtitleMaxLines = 1,
            leading = {
                Icon(
                    imageVector = Icons.Rounded.School,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(24.dp),
                )
            },
            onClick = onClick,
            trailing = diagnoseTrailing(school, onDiagnose),
            showDisclosure = true,
            enabled = isClickable,
            modifier = Modifier.dbgTag("school_item", text = school.name, role = "button"),
        )
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .noRippleGlassClickable(onClick)
            .dbgTag("school_item", text = school.name, role = "button")
            .padding(vertical = 12.dp, horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (LocalUiStyle.current == UiStyle.LiquidGlass) {
            Icon(
                imageVector = Icons.Rounded.School,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(24.dp),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(SleepyTheme.shapes.small)
                    .background(colors.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.School,
                    contentDescription = null,
                    tint = colors.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.size(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // T13: status badge (supported 不渲染, 避免冗余)
                // 徽章与校名之间的间距必须和徽章本身同增同减 — 无条件 Spacer 会让无徽章
                // (supported, 占绝大多数) 的校名比第二行「协议 · 网址」凭空右移, 两行首端错位
                // unverified 同样无徽章(2026-10-18 列表静默) — 判定必须与 SchoolStatusBadge 分支一致
                if (school.status != JwSchoolInfo.STATUS_SUPPORTED && !school.isUnverified) {
                    SchoolStatusBadge(school = school)
                    Spacer(modifier = Modifier.size(8.dp))
                }
                Text(
                    text = school.name,
                    style = SettingsLayout.itemStyle,
                    color = if (isClickable) colors.onSurface else colors.onSurfaceVariant
                )
            }
            if (!school.url.isBlank()) {
                Text(
                    text = JwProtocol.displayName(school.type) + " · " + school.url.replace("https://", "").replace("http://", "").trimEnd('/'),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        diagnoseTrailing(school, onDiagnose)?.invoke()
    }
}

/**
 * 学校状态 badge — T13 新增。
 * supported 不渲染 badge（默认全功能）; pending=「待适配」tertiary chip;
 * grad_supported=「研究生」secondary chip; legacy=「旧版」surfaceVariant chip。
 * 文案消费 strings.xml 既有 jw_pending_* 键（此前 0 引用的 dead 字符串）。
 *
 * 2026-10-18 用户: unverified 不渲染徽章 — 目录扩充后待验证占列表绝大多数,
 * 满屏「待验证」chip 反而淹没其余状态信号。提示职责移到两处弹窗:
 * 点进前 catalogNotice 确认（保留）+ 导入成功后报告弹窗（新增, JwImportActivity）。
 */
@Composable
private fun SchoolStatusBadge(school: JwSchoolInfo) {
    if (school.status == JwSchoolInfo.STATUS_SUPPORTED) return
    val colors = MaterialTheme.colorScheme
    val (label, bg, fg) = when (school.status) {
        JwSchoolInfo.STATUS_PENDING -> Triple(
            stringResource(R.string.jw_pending_pending),
            colors.tertiaryContainer,
            colors.onTertiaryContainer
        )
        JwSchoolInfo.STATUS_GRAD_PENDING -> Triple(
            stringResource(R.string.jw_pending_pending) + " · " + stringResource(R.string.jw_pending_grad),
            colors.tertiaryContainer,
            colors.onTertiaryContainer
        )
        JwSchoolInfo.STATUS_GRAD_SUPPORTED -> Triple(
            stringResource(R.string.jw_pending_grad),
            colors.secondaryContainer,
            colors.onSecondaryContainer
        )
        JwSchoolInfo.STATUS_LEGACY -> Triple(
            stringResource(R.string.jw_pending_legacy),
            colors.surfaceVariant,
            colors.onSurfaceVariant
        )
        else -> return
    }
    Box(
        modifier = Modifier
            .clip(SleepyTheme.shapes.small)
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = fg
        )
    }
}

@Composable
private fun UrlDirectRow(
    url: String,
    protocolType: String?,
    matchedSchool: JwSchoolInfo?,
    onClick: () -> Unit,
    onDiagnose: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    if (SettingsLayout.isGlasmioSettings) {
        val detail = buildList {
            add(url)
            matchedSchool?.let { add(stringResource(R.string.url_match_school, it.name)) }
            if (matchedSchool == null && protocolType != null) {
                add("${stringResource(R.string.url_detected)} ${JwProtocol.displayName(protocolType)}")
            }
            if (matchedSchool == null && protocolType == null) {
                add(stringResource(R.string.url_auto_detect))
            }
        }.joinToString(" · ")
        SettingsListRow(
            title = stringResource(R.string.url_direct_login),
            subtitle = detail,
            leading = {
                Icon(Icons.Outlined.Link, null, tint = colors.primary, modifier = Modifier.size(24.dp))
            },
            onClick = onClick,
            trailing = { DiagnoseSchoolButton(matchedSchool?.name ?: url, onDiagnose) },
            showDisclosure = true,
            modifier = Modifier.dbgTag("school_url_direct", text = url, role = "button"),
        )
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .noRippleGlassClickable(onClick)
            .dbgTag("school_url_direct", text = url, role = "button")
            .padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(SleepyTheme.shapes.small)
                .background(colors.primary),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Link,
                contentDescription = null,
                tint = colors.onPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.size(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.url_direct_login),
                style = SettingsLayout.itemStyle,
                color = colors.primary
            )
            Text(
                text = url,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val protoName = JwProtocol.displayName(if (protocolType.isNullOrBlank()) "" else protocolType)
            when {
                // issue #25: 域名映射命中目录条目时, 显示学校名, 比协议名更可确认
                matchedSchool != null -> Text(
                    text = stringResource(R.string.url_match_school, matchedSchool.name),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.primary
                )
                protocolType != null -> Text(
                    text = "${stringResource(R.string.url_detected)} $protoName",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.primary
                )
                else -> Text(
                    text = stringResource(R.string.url_auto_detect),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant
                )
            }
        }
        DiagnoseSchoolButton(matchedSchool?.name ?: url, onDiagnose)
    }
}

@Composable
private fun EmptyState(isLoading: Boolean) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (isLoading) stringResource(R.string.loading) else stringResource(R.string.no_school_found),
            color = colors.onSurfaceVariant
        )
    }
}
