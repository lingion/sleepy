import com.android.build.api.artifact.SingleArtifact
import org.gradle.api.tasks.testing.Test
import groovy.json.JsonGenerator
import groovy.json.JsonSlurper

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.baselineprofile)
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// 版本号从 git tag + docs/release-notes-*.md 派生 (2026-09-29 治理定案; 2026-12-26 改为取两者较大值):
//   versionName  = tag 版本与 release-notes 文件名版本中较大的一个, 去 v 前缀
//   versionCode  = major*10000 + minor*100 + patch (单调递增, 可重现)
// 两个真源都算出来后取版本号更大的那个: 只要 docs/release-notes-v<next>.md 已经写好, main 在打
// tag 之前就能推导出"下一个待发布版本", 供发版流水线在打 tag 前编译出带正确版本号的 debug 包用于截图。
// 两者都没有 (fresh clone, 无 tag 无 notes) 时 fallback 0.0.0/1 — 后者不应分发。
fun versionFromGit(): Pair<String, Int> {
    fun parse(ver: String): Pair<String, Int> {
        val m = Regex("v?(\\d+)\\.(\\d+)\\.(\\d+)(.*)").find(ver) ?: return "0.0.0" to 1
        val (maj, min, pat, suffix) = m.destructured
        val name = "$maj.$min.$pat$suffix"
        return name to (maj.toInt() * 10000 + min.toInt() * 100 + pat.toInt())
    }
    // 真源 1: git describe 最近 v*.*.* tag
    val tagCandidate = try {
        val result = providers.exec {
            commandLine("git", "describe", "--tags", "--match", "v*.*.*", "--abbrev=0")
            isIgnoreExitValue = true
        }
        if (result.result.get().exitValue == 0) parse(result.standardOutput.asText.get().trim()) else null
    } catch (_: Exception) { null }
    // 真源 2: docs/release-notes-v*.*.*.md 文件名最大版本
    val notesRoot = rootProject.file("docs")
    val notesCandidate = if (notesRoot.exists() && notesRoot.isDirectory) {
        val re = Regex("v(\\d+\\.\\d+\\.\\d+)")
        val max = notesRoot.listFiles { f -> f.name.startsWith("release-notes-v") && f.name.endsWith(".md") }
            ?.mapNotNull { re.find(it.name.removeSuffix(".md"))?.groupValues?.get(1) }
            ?.maxByOrNull { it.split('.').map(String::toInt).let { p -> p[0] * 1000000 + p[1] * 1000 + p[2] } }
        max?.let { parse("v$it") }
    } else null
    // 两个真源都存在时取版本号更大的一个; 都没有时兜底 0.0.0/1 (fresh clone, 不应分发)。
    return listOfNotNull(tagCandidate, notesCandidate).maxByOrNull { it.second } ?: ("0.0.0" to 1)
}
val (derivedVersionName, derivedVersionCode) = versionFromGit()

// Keep the complete location audit in Git; ship only the map consumed by SchoolCityIndex.
val runtimeAssets = layout.buildDirectory.dir("generated/runtimeAssets")
val prepareRuntimeAssets = tasks.register<Sync>("prepareRuntimeAssets") {
    from("src/main/assets") { exclude("school_cities.json", "schools.json") }
    into(runtimeAssets)
    val cities = layout.projectDirectory.file("src/main/assets/school_cities.json")
    val schools = layout.projectDirectory.file("src/main/assets/schools.json")
    inputs.file(cities).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.file(schools).withPathSensitivity(PathSensitivity.RELATIVE)
    doLast {
        val source = JsonSlurper().parse(cities.asFile) as Map<*, *>
        val json = JsonGenerator.Options().disableUnicodeEscaping().build()
        runtimeAssets.get().file("school_cities.json").asFile.writeText(
            json.toJson(mapOf("schools" to checkNotNull(source["schools"])))
        )
        runtimeAssets.get().file("schools.json").asFile.writeText(json.toJson(JsonSlurper().parse(schools.asFile)))
    }
}

val catalogTestResources = tasks.register<Sync>("catalogTestResources") {
    from("src/main/assets/schools.json") { into("jw") }
    into(layout.buildDirectory.dir("generated/catalogTestResources"))
}

android {
    namespace = "com.lingion.sleepy"
    compileSdk = libs.versions.compileSdk.get().toInt()
    compileSdkMinor = libs.versions.compileSdkMinor.get().toInt()

    defaultConfig {
        applicationId = "com.lingion.sleepy"
        minSdk = 26
        targetSdk = 37
        versionCode = derivedVersionCode
        versionName = derivedVersionName
        vectorDrawables { useSupportLibrary = true }
        androidResources {
            localeFilters += listOf("zh-rCN", "zh-rTW", "en", "ja", "es")
        }
        testInstrumentationRunner = "com.lingion.sleepy.SleepyRenderTestRunner"

        // Agent Debug Console 解锁口令 (SPEC §4): 编译期常量, 仅参与 /v1/enable 校验,
        // 不落日志/不进响应体/不写文件。build 时可覆盖: -Psleepy.console.passphrase=...
        val consolePassphrase = (findProperty("sleepy.console.passphrase") as String?)
            ?.takeIf { it.isNotBlank() } ?: "sleepy.is-my.app"
        buildConfigField("String", "CONSOLE_ENABLE_PASSPHRASE", "\"$consolePassphrase\"")
    }

    // 发布签名: 优先用环境变量注入的 keystore (release.yml 从 GitHub Secret
    // RELEASE_KEYSTORE_BASE64 解出), 缺失时回退 debug 签名 (本地开发 / PR CI 无
    // Secret)。release.yml 构建后会断言 APK 证书指纹, 保证发布产物签名身份恒定,
    // 不会静默退回 CI 的 debug 密钥导致用户从旧版升级触发签名警告。
    val releaseKeystorePath = System.getenv("SLEEPY_KEYSTORE_FILE")?.takeIf { it.isNotBlank() }
    signingConfigs {
        if (releaseKeystorePath != null) {
            create("release") {
                storeFile = file(releaseKeystorePath)
                storePassword = System.getenv("SLEEPY_KEYSTORE_PASSWORD") ?: "android"
                keyAlias = System.getenv("SLEEPY_KEY_ALIAS") ?: "androiddebugkey"
                keyPassword = System.getenv("SLEEPY_KEY_PASSWORD") ?: "android"
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            // 截图里的「我的」页显示发布版本，安装包仍使用独立的 .debug 应用 ID。
            if (providers.gradleProperty("sleepy.screenshots").orNull != "true") {
                versionNameSuffix = "-debug"
            }
            // Debug 包身份规范(与正式包区分):
            //  1) applicationId 末段加 .debug, 数据沙箱与正式包完全隔离
            //  2) 软件名后缀 (debug), 由 app/src/debug/res 覆盖各 locale app_name
            //  3) launcher icon 反色, 由 app/src/debug/res 覆盖 mipmap + drawable
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            // R8 removes unused code and resources. Reflection rules remain in proguard-rules.pro.
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = if (releaseKeystorePath != null) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
        create("benchmark") {
            initWith(getByName("release"))
            matchingFallbacks += listOf("release")
            signingConfig = signingConfigs.getByName("debug")
            isDebuggable = false
            isProfileable = true
            isMinifyEnabled = false
            isShrinkResources = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/DEPENDENCIES",
                "/META-INF/LICENSE*",
                "/META-INF/NOTICE*"
            )
        }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }

    lint {
        // 基线对齐 v1.0.57 (38 errors / 434 warnings):
        // 本次集成前仓库 lint 从非 0, 这些 id 全部是 AGP 9.1 新检查在既有代码上的
        // 增量告警, 不影响功能; 逐处重构 (LocalContext→stringResource 需升级函数签名)
        // 超出本次发版范围, 先收敛到基线等价, 后续单独分支处理。
        disable += setOf(
            "LocalContextConfigurationRead",
            "LocalContextGetResourceValueCall",
            "LocalContextResourcesRead",
            "StateFlowValueCalledInComposition",
            "UnusedBoxWithConstraintsScope",
            "ModifierParameter",
        )
		lintConfig = file("${rootProject.projectDir}/app/lint.xml")
    }

    sourceSets.getByName("main").assets.directories.apply {
        clear()
        add(runtimeAssets.get().asFile.path)
    }
    sourceSets.getByName("test").resources.directories.add(
        layout.buildDirectory.dir("generated/catalogTestResources").get().asFile.path
    )

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = true
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        freeCompilerArgs.addAll(
            "-opt-in=kotlin.RequiresOptIn",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
            "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi",
            "-opt-in=androidx.compose.animation.ExperimentalAnimationApi",
            "-opt-in=kotlinx.coroutines.ExperimentalCoroutinesApi"
        )
    }
}

tasks.withType<Test>().configureEach {
    systemProperty("sleepy.test.root", rootDir.absolutePath)
}

tasks.named("preBuild") { dependsOn(prepareRuntimeAssets) }

// Glasmio 0.1.7 ships the entire symbol archive as assets, outside R8's resource graph.
@CacheableTask
abstract class ShrinkGlassSymbols : DefaultTask() {
    @get:InputDirectory @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val mergedAssets: DirectoryProperty
    @get:OutputDirectory abstract val result: DirectoryProperty
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE)
    abstract val script: RegularFileProperty
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE)
    abstract val keepManifest: RegularFileProperty
    @get:Input abstract val python: Property<String>
    @get:Inject abstract val runner: ExecOperations

    @TaskAction
    fun shrink() {
        val paths = temporaryDir.resolve("sources.txt")
        paths.writeText(sources.files.joinToString("\n") { it.absolutePath })
        runner.exec {
            commandLine(
                python.get(), "-X", "utf8", script.get().asFile,
                "--manifest", keepManifest.get().asFile,
                "--input", mergedAssets.get().asFile,
                "--output", result.get().asFile,
                "--sources-list", paths,
            )
        }
    }
}

androidComponents.onVariants { variant ->
    if (variant.buildType !in setOf("debug", "release", "benchmark")) return@onVariants
    val tools = rootProject.layout.projectDirectory.dir("third-party/uihelper-sfcompose")
    val interpreter = providers.gradleProperty("sleepy.python").orElse(
        if (System.getProperty("os.name").startsWith("Windows")) "python" else "python3"
    )
    val inputs = fileTree("src") {
        include("main/**", "${variant.buildType}/**")
    }.matching { include("**/*.kt", "**/*.java", "**/*.xml") }
    val task = tasks.register<ShrinkGlassSymbols>("shrink${variant.name.replaceFirstChar { it.uppercase() }}GlassSymbols") {
        sources.from(inputs)
        script.set(tools.file("shrink.py"))
        keepManifest.set(tools.file("glasmio-0.1.6.txt"))
        python.set(interpreter)
    }
    variant.artifacts.use(task)
        .wiredWithDirectories(ShrinkGlassSymbols::mergedAssets, ShrinkGlassSymbols::result)
        .toTransform(SingleArtifact.ASSETS)
}
tasks.matching { it.name.endsWith("UnitTestJavaRes") }.configureEach {
    dependsOn(catalogTestResources)
}

dependencies {
    baselineProfile(project(":baselineprofile"))

    val composeBom = platform(libs.compose.bom)
    implementation(composeBom)
    androidTestImplementation(composeBom)

    // Compose
    implementation(libs.compose.ui.core)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.material3.core)
    implementation(libs.compose.material3.window.size)
    implementation(libs.compose.material.icons)
    implementation(libs.compose.animation)
    implementation(libs.compose.foundation)

    // Activity + Lifecycle
    implementation(libs.androidx.core)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.process)

    // Navigation
    implementation(libs.navigation3.runtime)
    implementation(libs.navigation3.ui)
    implementation(libs.lifecycle.viewmodel.navigation3)

    implementation(libs.datastore.preferences)

    // 液态玻璃引擎 (Kyant0/AndroidLiquidGlass 2.0.0, third-party/kyant-backdrop)
    implementation(project(":kyant-backdrop"))
    implementation(project(":liquid-glass-runtime"))
    implementation(libs.kyant.shapes)
    // Glasmio iOS 27 Liquid Glass Dock & TopBar controls (guarded at runtime for API 31+)
    implementation(libs.glasmio.ui)

    // Room
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.coroutines.core)
    implementation(libs.coroutines.android)
    implementation(libs.serialization.json)
    implementation(libs.jsoup)
    implementation(libs.okhttp)
    implementation(libs.work.runtime)
    // Agent Debug Console HTTP 服务器 (SPEC §4 用户预授权的唯一新增依赖)
    implementation(libs.nanohttpd)
    implementation(libs.core.splashscreen)
    implementation(libs.profile.installer)

    // HCT 色调运算 (液态玻璃暗色 tint / 镜片托盘), 移植自 FLClash 的
    // material-color-utilities Hct; com.google.android.material:material-color-utilities
    // 不存在于任何 Maven 仓库, 故用 API 等价的 studio.lunabee.compose 分发包。
    implementation(libs.material.color.utilities)

    // Test
    testImplementation(libs.junit)
    testImplementation(libs.json)
    testImplementation(libs.sqlite.jdbc)
    // JVM-side pixel golden tests (Robolectric NATIVE graphics = real LayoutLib
    // renderer, no emulator/device). Baselines live in app/src/test/golden/.
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.okhttp.tls)
    testImplementation(composeBom)
    testImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.compose.ui.test.junit4)
    // ConsoleAcceptanceAndroidTest makes real HTTP requests to the debug server.
    androidTestImplementation(libs.okhttp)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)
}
