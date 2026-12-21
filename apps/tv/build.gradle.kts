/*
 * O plugin Android (AGP) e o do Kotlin precisam estar no mesmo classpath, por isso
 * ficam aqui no buildscript da raiz. O AGP só é carregado quando há Android SDK
 * (mesma regra do settings.gradle.kts), para que :core e :preview funcionem em
 * máquinas sem SDK e sem acesso ao repositório do Google.
 */
buildscript {
    val temSdk = System.getenv("ANDROID_HOME") != null ||
        System.getenv("ANDROID_SDK_ROOT") != null ||
        java.io.File(rootDir, "local.properties").let { it.exists() && it.readText().contains("sdk.dir") }
    repositories {
        google {
            content {
                includeGroupByRegex("androidx.*")
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
    dependencies {
        classpath(libs.gradle.plugin.kotlin)
        classpath(libs.gradle.plugin.kotlin.compose)
        if (temSdk) classpath(libs.gradle.plugin.android)
    }
}

plugins {
    alias(libs.plugins.compose.multiplatform) apply false
}
