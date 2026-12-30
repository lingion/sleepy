import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
    id("org.jetbrains.kotlin.plugin.compose")
}

kotlin {
    android {
        namespace = "com.lingion.liquidglass"
        compileSdk {
            version = release(libs.versions.compileSdk.get().toInt()) {
                minorApiLevel = libs.versions.compileSdkMinor.get().toInt()
            }
        }
        minSdk = 26
        androidResources { enable = true }
        compilerOptions { jvmTarget = JvmTarget.JVM_17 }
        withHostTestBuilder {}.configure {}
    }
    sourceSets {
        androidMain.dependencies {
            api(project.dependencies.platform(libs.compose.bom))
            api(libs.compose.runtime)
            api(libs.compose.ui.core)
            implementation(libs.coroutines.core)
            implementation(libs.kyant.shapes)
            api(project(":kyant-backdrop"))
            api(libs.compose.material3.core)
            implementation(libs.compose.foundation)
            implementation(libs.material.color.utilities)
        }
        val androidHostTest by getting {
            dependencies {
                implementation(libs.junit)
            }
        }
    }
}
