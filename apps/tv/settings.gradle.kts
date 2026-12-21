pluginManagement {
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
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupByRegex("androidx.*")
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
            }
        }
        mavenCentral()
    }
}

rootProject.name = "slimfit-pulse-tv"

// Núcleo em Kotlin puro: receptores, simulador e regras. Testa sem Android SDK.
include(":core")
// Pré-visualização da tela em Compose Desktop (mesmos composables do app), sem TV nem SDK.
include(":preview")

// O app Android só entra quando há Android SDK, para que `:core:test` rode em qualquer máquina.
val temSdk = System.getenv("ANDROID_HOME") != null ||
    System.getenv("ANDROID_SDK_ROOT") != null ||
    file("local.properties").takeIf { it.exists() }?.readText()?.contains("sdk.dir") == true
if (temSdk) {
    include(":app")
} else {
    logger.warn("Android SDK não encontrado: o módulo :app foi ignorado (defina ANDROID_HOME ou sdk.dir em local.properties).")
}
