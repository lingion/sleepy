import org.jetbrains.kotlin.gradle.tasks.CompileUsingKotlinDaemon

plugins {
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.multiplatform") version "2.5.0" apply false
    id("com.android.kotlin.multiplatform.library") version "9.5.3" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
    id("com.google.devtools.ksp") version "2.3.16" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.5.0" apply false
}

// 本地全量构建会同时编译多个变体。保留显式指定的 Kotlin daemon 参数。
if (!providers.gradleProperty("kotlin.daemon.jvmargs").isPresent) {
    val onGitHubActions = providers.environmentVariable("GITHUB_ACTIONS").orNull == "true"
    val kotlinHeap = if (onGitHubActions) "-Xmx2g" else "-Xmx6g"
    subprojects {
        tasks.withType<CompileUsingKotlinDaemon>().configureEach {
            kotlinDaemonJvmArguments.set(listOf(kotlinHeap))
        }
    }
}
