import java.util.Properties

plugins {
    // Versões vêm do buildscript da raiz.
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Endereço e chave pública do Supabase vêm do local.properties (fora do git):
//   slimfit.supabase.url=https://xxxx.supabase.co
//   slimfit.supabase.chave=sb_publishable_...
// Sem eles o app abre só com o simulador e o teste de sinal.
val locais = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
fun local(nome: String) = (locais.getProperty(nome) ?: System.getenv(nome.uppercase().replace('.', '_')) ?: "").trim()

android {
    namespace = "br.com.slimfit.pulse.tv"
    compileSdk = 35

    defaultConfig {
        applicationId = "br.com.slimfit.pulse.tv"
        minSdk = 24 // D9: confirmar a versão do Android da TV box Intelbras
        targetSdk = 35
        versionCode = 7
        versionName = "0.3.3"
        buildConfigField("String", "SUPABASE_URL", "\"${local("slimfit.supabase.url")}\"")
        buildConfigField("String", "SUPABASE_CHAVE", "\"${local("slimfit.supabase.chave")}\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Assinatura: configure um keystore local (fora do repositório) — ver README.
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // java.time no Android 7 (minSdk 24).
        isCoreLibraryDesugaringEnabled = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        // Robolectric baixa o Android "de mentira" do Maven Central; ROBOLECTRIC_REPO troca o endereço.
        unitTests.all { teste ->
            System.getenv("ROBOLECTRIC_REPO")?.let { teste.systemProperty("robolectric.dependency.repo.url", it) }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    implementation(project(":core"))
    implementation(libs.coroutines.android)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
