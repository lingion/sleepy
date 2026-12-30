import org.jetbrains.kotlin.gradle.tasks.CompileUsingKotlinDaemon

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.android.kmp.library) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.kotlin.serialization) apply false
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
