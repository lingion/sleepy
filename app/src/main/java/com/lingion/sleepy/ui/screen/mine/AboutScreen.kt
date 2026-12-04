package com.lingion.sleepy.ui.screen.mine

import android.content.Intent
import android.net.Uri
import android.os.Build as AndroidBuild
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Close
import com.lingion.sleepy.ui.component.liquidglass.GlassSwitch as Switch
import androidx.compose.material3.SwitchDefaults
import com.lingion.sleepy.ui.component.liquidglass.GlassButton as Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import com.lingion.sleepy.ui.component.liquidglass.GlassIconButton as IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import com.lingion.sleepy.ui.component.liquidglass.GlassTopAppBar as TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.BuildConfig
import com.lingion.sleepy.ui.component.SettingsLayout
import com.lingion.sleepy.ui.component.SettingsGroupedList
import com.lingion.sleepy.ui.component.SettingsGroupedContent
import com.lingion.sleepy.ui.component.SettingsListRow
import com.lingion.sleepy.ui.component.liquidglass.GlassMaterialContent
import com.lingion.sleepy.ui.component.liquidglass.LocalGlassHost
import com.lingion.sleepy.ui.component.liquidglass.glassSurfaceBackground
import com.lingion.sleepy.ui.component.liquidglass.rememberGlassMaterialScope
import com.lingion.sleepy.ui.component.liquidglass.GlassTextButton as TextButton
import com.lingion.sleepy.R
import com.lingion.sleepy.console.ConsoleBootstrap
import com.lingion.sleepy.console.DebugGate
import com.lingion.sleepy.console.DebugUnlockDialog
import com.lingion.sleepy.console.handlers.UnlockTapCounter
import com.lingion.sleepy.console.ui.dbgTag
import com.lingion.sleepy.ui.theme.SleepyTheme
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import com.lingion.sleepy.ui.theme.noRippleClickable
import com.lingion.sleepy.util.FeedbackComposer
import com.lingion.sleepy.util.QqJoin
import com.lingion.sleepy.util.UpdateInfo
import com.lingion.sleepy.util.UpdateManager
import com.lingion.sleepy.util.UpdateNotifier
import com.lingion.sleepy.util.AppPrefs
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import com.lingion.sleepy.ui.component.liquidglass.GlasmioIsolatedIconButton
import com.lingion.sleepy.ui.component.liquidglass.SleepyGlassActionButton
import com.lingion.sleepy.ui.component.liquidglass.glasmioChromeEnabled
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import com.lingion.sleepy.ui.component.liquidglass.FlClashGlassShape

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    onBack: () -> Unit,
    updateNoticeVisible: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    // 配置感知读取: LocalConfiguration 随配置变化自动重组, 裸 context.resources 会拿旧值
    val configuration = LocalConfiguration.current
    val scope = rememberCoroutineScope()
    val feedbackSubject = stringResource(R.string.about_feedback_email_subject)
    val feedbackBody = stringResource(R.string.about_feedback_email_body)
    val noMailAppMessage = stringResource(R.string.about_feedback_no_mail_app)
    val qqGroupNumber = stringResource(R.string.about_qq_group_number)
    val qqCopiedMessage = stringResource(R.string.about_qq_copied)
    val noQqMessage = stringResource(R.string.about_qq_no_qq)
    val unknownErrorMessage = stringResource(R.string.error_unknown)
    val latestVersionFormat = stringResource(R.string.about_update_latest)
    var uiState by remember { mutableStateOf<UpdateUiState>(UpdateUiState.Idle) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val updateAvailable by UpdateNotifier.updateAvailable.collectAsState()
    var updateCheckEnabled by remember { mutableStateOf(AppPrefs.isUpdateCheckEnabled(context)) }
    var showDebugUnlock by remember { mutableStateOf(false) }
    val debugStatus by DebugGate.status.collectAsState()
    fun tapVersion() {
        if (UnlockTapCounter.registerTap(System.currentTimeMillis())) showDebugUnlock = true
    }
    if (showDebugUnlock) {
        DebugUnlockDialog(
            onDismiss = { showDebugUnlock = false; DebugGate.clearArm(); UnlockTapCounter.reset() },
            onUnlocked = { showDebugUnlock = false },
        )
    }

    fun diagnostic() = FeedbackComposer.Diagnostic(
        versionName = BuildConfig.VERSION_NAME,
        versionCode = BuildConfig.VERSION_CODE,
        androidVersion = AndroidBuild.VERSION.RELEASE ?: AndroidBuild.VERSION.SDK_INT.toString(),
        brand = AndroidBuild.BRAND,
        model = AndroidBuild.MODEL,
        resolution = "${configuration.screenWidthDp}x${configuration.screenHeightDp}",
        locale = configuration.locales[0].toLanguageTag(),
        isDebug = BuildConfig.DEBUG,
    )

    fun openGitHubFeedback() {
        val uri = FeedbackComposer.githubIssueUrl(
            title = "[Sleepy] ",
            body = "请描述你遇到的问题或建议：",
            diag = diagnostic(),
            template = "bug_report.yml",
        )
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri)))
    }

    fun openEmailFeedback() {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse(FeedbackComposer.mailtoUri(
            subject = feedbackSubject,
            body = feedbackBody,
            diag = diagnostic(),
        )))
        if (intent.resolveActivity(context.packageManager) != null) {
            context.startActivity(intent)
        } else {
            scope.launch { snackbarHostState.showSnackbar(noMailAppMessage) }
        }
    }

    fun joinQqGroup() {
        val group = qqGroupNumber
        // API<26: getSystemService(Class) 是 API 23+, 用传统重载保兼容
        (context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager)
            ?.setPrimaryClip(android.content.ClipData.newPlainText("qq_group", group))
        // 拉起降级链(经查证): 群号直拉群资料卡(show_pslcard→show_pslg)
        // → 官方加群组件(需 qun.qq.com 生成的 key, 本群未配置则跳过)
        // → TIM → QQ 首页 → 浏览器加群页; 全失败只提示已复制。
        // 旧实现的 mqqopensdkapi 通道因缺少官方 key 被 QQ JumpActivity 拒解析, 表现为"点了没反应"。
        val pm = context.packageManager
        val hasTim = runCatching { pm.getPackageInfo("com.tencent.tim", 0) }.isSuccess
        val hasQq = runCatching { pm.getPackageInfo("com.tencent.mobileqq", 0) }.isSuccess
        var launched = runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(QqJoin.groupCardUri(group))))
        }.isSuccess
        if (!launched) launched = runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(QqJoin.groupCardUriAlt(group))))
        }.isSuccess
        if (!launched && hasTim) launched = runCatching {
            context.startActivity(context.packageManager.getLaunchIntentForPackage("com.tencent.tim"))
        }.isSuccess
        if (!launched && hasQq) launched = runCatching {
            context.startActivity(context.packageManager.getLaunchIntentForPackage("com.tencent.mobileqq"))
        }.isSuccess
        if (!launched) launched = runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(QqJoin.webFallbackUri(group))))
        }.isSuccess
        scope.launch {
            snackbarHostState.showSnackbar(
                if (launched) qqCopiedMessage else noQqMessage
            )
        }
    }

    fun checkUpdate() {
        if (uiState is UpdateUiState.Checking) return
        uiState = UpdateUiState.Checking
        scope.launch {
            runCatching { UpdateManager.fetchUpdateInfo(context) }
                .onSuccess { info ->
                    if (info.isUpdateAvailable) {
                        uiState = UpdateUiState.UpdateAvailable(
                            info.version, info.changelog, info.downloadUrl
                        )
                    } else {
                        uiState = UpdateUiState.NoUpdate(info.version)
                    }
                }
                .onFailure { uiState = UpdateUiState.Failed(it.message ?: unknownErrorMessage, isCheckFailure = true) }
        }
    }

    fun startDownload(version: String, changelog: String, url: String) {
        val info = UpdateInfo(version, changelog, url, true)
        uiState = UpdateUiState.Downloading(0)
        downloadJob = scope.launch {
            runCatching {
                UpdateManager.downloadApk(context, info) { progress ->
                    uiState = UpdateUiState.Downloading(progress)
                }
            }.onSuccess { file ->
                uiState = UpdateUiState.Installing
                UpdateManager.install(context, file)
            }.onFailure { e ->
                if (e is kotlinx.coroutines.CancellationException) {
                    uiState = UpdateUiState.UpdateAvailable(version, changelog, url)
                } else {
                    uiState = UpdateUiState.Failed(
                        e.message ?: unknownErrorMessage, version, changelog, url
                    )
                }
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
    }

    LaunchedEffect(uiState) {
        val current = uiState
        if (current is UpdateUiState.NoUpdate) {
            snackbarHostState.showSnackbar(latestVersionFormat.format(current.version))
            uiState = UpdateUiState.Idle
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.about_title)) },
                navigationIcon = {
                    if (glasmioChromeEnabled()) {
                        GlasmioIsolatedIconButton(icon = Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back), onClick = onBack, modifier = Modifier.dbgTag("about_back", role = "button"))
                    } else {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.dbgTag("about_back", role = "button")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.background,
                    // 对齐其余 mine 子页（AllTables/Export/Reminder 等统一 onBackground）
                    titleContentColor = colors.onBackground
                )
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        containerColor = colors.background
    ) { innerPadding ->
        // 远端有新版可用且未被关闭时: 整页底色轻刷主题色(alpha 5%) + 顶部 banner 提示,
        // 横幅叉掉 / 关 Toggle 后两者一起消失, 主导航小圆点与 Mine 行高亮同状态
        val highlightColor = colors.primary.copy(alpha = 0.05f)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(if (updateNoticeVisible) highlightColor else colors.background)
                .verticalScroll(rememberScrollState())
                .padding(
                    start = SettingsLayout.pageInset,
                    end = SettingsLayout.pageInset,
                    top = innerPadding.calculateTopPadding(),
                    bottom = innerPadding.calculateBottomPadding() + SleepyTheme.Spacing.md,
                )
        ) {
            // 顶部 banner: 仅提醒可见时渲染, 点击跳 GitHub Releases tag 页(镜像站只代理下载,
            // 网页 UI 渲染不全, 浏览器入口一律走主站; 应用内下载链路才走镜像), 叉号按版本关闭提醒
            if (updateNoticeVisible && updateAvailable != null) {
                Spacer(modifier = Modifier.height(12.dp))
                UpdateBanner(
                    version = updateAvailable!!.version,
                    onClick = {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/lingion/sleepy/releases/tag/v${updateAvailable!!.version}"))
                        )
                    },
                    onDismiss = { UpdateNotifier.dismiss(updateAvailable!!.version, context) }
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
            Spacer(modifier = Modifier.height(24.dp))

            // Version info card
            Spacer(modifier = Modifier.height(8.dp))
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                // 两处版本号共享七次点击计数，本地输入密钥与 HTTP 共用解锁链。
                Text(
                    text = "v${BuildConfig.VERSION_NAME}",
                    style = SettingsLayout.descriptionStyle,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier
                        .noRippleClickable { tapVersion() }
                        .dbgTag("about_version", text = "v${BuildConfig.VERSION_NAME}", role = "button")
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = stringResource(R.string.about_version),
                style = SettingsLayout.headingStyle,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(bottom = SettingsLayout.headerGap),
            )
            InfoCard {
                Row(
                    modifier = Modifier.fillMaxWidth().noRippleClickable { tapVersion() }
                        .dbgTag("about_version_card", role = "button"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.NewReleases,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.about_version_detail, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                        style = SettingsLayout.descriptionStyle,
                        color = colors.onSurfaceVariant
                    )
                }
            }

            if (debugStatus.active) {
                Text(stringResource(R.string.debug_unlock_active))
                TextButton(onClick = { ConsoleBootstrap.stop() }) {
                    Text(stringResource(R.string.debug_unlock_stop))
                }
            }

            Spacer(modifier = Modifier.height(SettingsLayout.cardGap))
            // One-click update
            InfoCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.about_update),
                                style = SettingsLayout.headingStyle,
                                color = colors.onSurface
                            )
                            Text(
                                text = stringResource(R.string.about_update_detail),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                        }
                    }
                    SleepyGlassActionButton(
                        onClick = { checkUpdate() },
                        enabled = uiState !is UpdateUiState.Checking,
                        modifier = Modifier.fillMaxWidth().dbgTag("about_update_check", role = "button")
                    ) {
                        Icon(if (glasmioChromeEnabled()) Icons.Rounded.Download else Icons.Outlined.Download, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(
                            if (uiState is UpdateUiState.Checking) R.string.about_update_checking
                            else R.string.about_update
                        ))
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 自动检查更新 Toggle(issue#无编号): 关闭后冷启动不拉远端, 高亮也立即消失
            InfoCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SettingsLayout.descriptionGap)) {
                        Text(
                            text = stringResource(R.string.about_update_check),
                            style = SettingsLayout.headingStyle,
                            color = colors.onSurface
                        )
                        Text(
                            text = stringResource(R.string.about_update_check_detail),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = updateCheckEnabled,
                        onCheckedChange = { v ->
                            updateCheckEnabled = v
                            AppPrefs.setUpdateCheckEnabled(context, v)
                            if (!v) UpdateNotifier.clearCache()
                        },
                        modifier = Modifier.dbgTag("about_update_switch", text = stringResource(R.string.about_update_check), role = "switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.onPrimary,
                            checkedTrackColor = colors.primary,
                            uncheckedThumbColor = colors.outline,
                            uncheckedTrackColor = colors.surfaceVariant
                        )
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            // Feedback card
            InfoCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.BugReport,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SettingsLayout.descriptionGap)) {
                        Text(
                            text = stringResource(R.string.about_feedback),
                            style = SettingsLayout.headingStyle,
                            color = colors.onSurface
                        )
                        Text(
                            text = stringResource(R.string.about_feedback_detail),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                    if (glasmioChromeEnabled()) {
                        GlasmioIsolatedIconButton(icon = Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = stringResource(R.string.about_feedback_github), onClick = { openGitHubFeedback() }, modifier = Modifier.dbgTag("about_feedback_github", role = "button"), tint = colors.primary)
                    } else {
                    IconButton(
                        modifier = Modifier.dbgTag("about_feedback_github", role = "button"),
                        onClick = { openGitHubFeedback() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = stringResource(R.string.about_feedback_github),
                            tint = colors.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    }
                    if (glasmioChromeEnabled()) {
                        GlasmioIsolatedIconButton(icon = Icons.Rounded.Email, contentDescription = stringResource(R.string.about_feedback_email), onClick = { openEmailFeedback() }, modifier = Modifier.dbgTag("about_feedback_email", role = "button"), tint = colors.primary)
                    } else {
                    IconButton(
                        modifier = Modifier.dbgTag("about_feedback_email", role = "button"),
                        onClick = { openEmailFeedback() }) {
                        Icon(
                            imageVector = Icons.Outlined.Email,
                            contentDescription = stringResource(R.string.about_feedback_email),
                            tint = colors.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // QQ 群入口: 点卡复制群号并拉起 QQ(加群页 → 首页 → 仅提示 三级降级)
            InfoCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .noRippleClickable { joinQqGroup() }
                        .dbgTag("about_qq_group", role = "button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Groups,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SettingsLayout.descriptionGap)) {
                        Text(
                            text = stringResource(R.string.about_qq_title),
                            style = SettingsLayout.headingStyle,
                            color = colors.onSurface
                        )
                        Text(
                            text = stringResource(R.string.about_qq_detail, stringResource(R.string.about_qq_group_number)),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                    if (glasmioChromeEnabled()) {
                        GlasmioIsolatedIconButton(icon = Icons.Rounded.ContentCopy, contentDescription = stringResource(R.string.about_qq_copy_action), onClick = { joinQqGroup() }, modifier = Modifier.dbgTag("about_qq_copy", role = "button"), tint = colors.primary)
                    } else {
                    IconButton(
                        modifier = Modifier.dbgTag("about_qq_copy", role = "button"),
                        onClick = { joinQqGroup() }) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = stringResource(R.string.about_qq_copy_action),
                            tint = colors.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Author card
            InfoCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Person,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SettingsLayout.descriptionGap)) {
                        Text(
                            text = stringResource(R.string.about_author),
                            style = SettingsLayout.headingStyle,
                            color = colors.onSurface
                        )
                        Text(
                            text = stringResource(R.string.about_author_name),
                            style = SettingsLayout.descriptionStyle,
                            color = colors.onSurfaceVariant
                        )
                    }
                    // IconButton 而非裸 Icon+clickable — 裸 20dp 图标的涟漪半径过小且无 48dp 最小触达区
                    if (glasmioChromeEnabled()) {
                        GlasmioIsolatedIconButton(
                            icon = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/lingion"))) },
                            modifier = Modifier.dbgTag("about_author_link", role = "button"),
                            tint = colors.primary,
                        )
                    } else {
                        IconButton(modifier = Modifier.dbgTag("about_author_link", role = "button"), onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/lingion")))
                        }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            AboutExternalLinks(
                onOpenSource = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SourceCodeUrl)))
                },
                onOpenPrivacy = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PrivacyPolicyUrl)))
                },
                onOpenLicenses = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(OpenSourceNoticesUrl)))
                },
            )

            Spacer(modifier = Modifier.height(32.dp))
        }
    }

    UpdateChangelogDialog(
        state = uiState,
        onDismiss = { uiState = UpdateUiState.Idle },
        onDownload = { version, changelog, url -> startDownload(version, changelog, url) },
        onCancelDownload = { cancelDownload() },
        onRetry = { version, changelog, url ->
            val failed = uiState as? UpdateUiState.Failed
            if (failed?.isCheckFailure == true) checkUpdate()
            else startDownload(version, changelog, url)
        }
    )
}


@Composable
private fun InfoCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    if (SettingsLayout.isGlasmioSettings) {
        Column(modifier.fillMaxWidth()) {
            SettingsGroupedList {
                SettingsGroupedContent(horizontalInset = 20.dp, verticalInset = 16.dp) { content() }
            }
        }
        return
    }
    val colors = MaterialTheme.colorScheme
    val shape = SleepyTheme.shapes.large
    val backing = rememberGlassMaterialScope(shape)
    val surface = if (backing != null) {
        Modifier.glassSurfaceBackground(colors.surfaceContainer, shape, materialScope = backing)
    } else {
        Modifier.clip(shape).background(colors.surfaceContainer)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(surface)
            .padding(20.dp)
    ) {
        // Child lenses include this immediate card backing in their sampling chain.
        GlassMaterialContent(backing, content)
    }
}

private const val SourceCodeUrl = "https://github.com/lingion/sleepy"
private const val PrivacyPolicyUrl = "https://sleepy.qdp.qzz.io/privacy"
private const val OpenSourceNoticesUrl = "https://sleepy.is-my.app/licenses/"

/** The source-code row defines the geometry for all three external destinations. */
@Composable
internal fun AboutExternalLinks(
    onOpenSource: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenLicenses: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalUiStyle.current == UiStyle.LiquidGlass && LocalGlassHost.current != null
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AboutExternalLinkCard(
            title = stringResource(R.string.about_source),
            detail = stringResource(R.string.about_source_url),
            destination = SourceCodeUrl,
            leadingIcon = Icons.Outlined.Code,
            actionTag = "about_source_link",
            onOpen = onOpenSource,
        )
        AboutPrivacyCard(onOpenPrivacy)
        if (glass) {
            AboutExternalLinkCard(
                title = stringResource(R.string.about_license_title),
                detail = stringResource(R.string.about_license_detail),
                destination = OpenSourceNoticesUrl,
                leadingIcon = Icons.Outlined.Description,
                actionTag = "about_license_entry",
                onOpen = onOpenLicenses,
            )
        } else {
            // Preserve the established Material Design license row.
            val colors = MaterialTheme.colorScheme
            InfoCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().noRippleClickable(onOpenLicenses)
                        .dbgTag("about_license_entry", role = "button"),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(SettingsLayout.descriptionGap),
                    ) {
                        Text(stringResource(R.string.about_license_title), style = SettingsLayout.headingStyle, color = colors.onSurface)
                        Text(stringResource(R.string.about_license_detail), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    Icon(
                        Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null,
                        tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun AboutPrivacyCard(onOpenPrivacy: () -> Unit, modifier: Modifier = Modifier) {
    AboutExternalLinkCard(
        title = stringResource(R.string.about_privacy),
        detail = stringResource(R.string.about_privacy_url),
        destination = PrivacyPolicyUrl,
        leadingIcon = Icons.Outlined.Shield,
        actionTag = "about_privacy_link",
        onOpen = onOpenPrivacy,
        modifier = modifier,
    )
}

@Composable
private fun AboutExternalLinkCard(
    title: String,
    detail: String,
    destination: String,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector,
    actionTag: String,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    InfoCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(leadingIcon, contentDescription = null, tint = colors.primary, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(SettingsLayout.descriptionGap),
            ) {
                Text(title, style = SettingsLayout.headingStyle, color = colors.onSurface)
                Text(
                    text = buildAnnotatedString {
                        withLink(LinkAnnotation.Url(destination, linkInteractionListener = { onOpen() })) {
                            append(detail)
                        }
                    },
                    style = SettingsLayout.descriptionStyle,
                    color = colors.primary,
                    textDecoration = TextDecoration.Underline,
                )
            }
            if (glasmioChromeEnabled()) {
                GlasmioIsolatedIconButton(
                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = title,
                    onClick = onOpen,
                    modifier = Modifier.dbgTag(actionTag, text = title, role = "button"),
                    size = 48.dp,
                    tint = colors.primary,
                )
            } else {
                IconButton(
                    modifier = Modifier.dbgTag(actionTag, text = title, role = "button"),
                    onClick = onOpen,
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = title,
                        tint = colors.primary, modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

/** 冷启动检查到新版可用时在「关于」顶部展示的横幅, 点击跳 Releases tag 页 */
@Composable
private fun UpdateBanner(
    version: String,
    onClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(if (LocalUiStyle.current == UiStyle.LiquidGlass) FlClashGlassShape(26f) else SleepyTheme.shapes.large)
            .background(colors.primary.copy(alpha = 0.12f))
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .noRippleClickable(onClick)
                .dbgTag("about_update_banner", role = "button"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.NewReleases,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.about_update_available, "v$version"),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.primary,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(18.dp)
            )
        }
        if (glasmioChromeEnabled()) {
            GlasmioIsolatedIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.about_update_dismiss),
                onClick = onDismiss,
                modifier = Modifier.dbgTag("about_update_dismiss", role = "button"),
                tint = colors.primary,
            )
        } else {
            IconButton(
                modifier = Modifier.dbgTag("about_update_dismiss", role = "button"),
                onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.about_update_dismiss),
                    tint = colors.primary,
                )
            }
        }
    }
}
