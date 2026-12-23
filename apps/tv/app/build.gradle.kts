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
        versionCode = 26
        versionName = "0.12.1"
        buildConfigField("String", "SUPABASE_URL", "\"${local("slimfit.supabase.url")}\"")
        buildConfigField("String", "SUPABASE_CHAVE", "\"${local("slimfit.supabase.chave")}\"")
    }

    // Assinatura fixa da TV (D29): o Android só aceita atualização assinada com a mesma chave.
    // O arquivo .jks e a senha ficam fora do git, no local.properties:
    //   slimfit.assinatura.arquivo=C:/caminho/slimfit-tv.jks
    //   slimfit.assinatura.senha=...
    val arquivoChave = local("slimfit.assinatura.arquivo")
    signingConfigs {
        if (arquivoChave.isNotEmpty()) {
            create("slimfit") {
                storeFile = file(arquivoChave)
                storePassword = local("slimfit.assinatura.senha")
                keyAlias = local("slimfit.assinatura.alias").ifEmpty { "slimfit-tv" }
                keyPassword = local("slimfit.assinatura.senha")
            }
        }
    }

    buildTypes {
        release {
            // Sem encolher o código por enquanto: menos risco de quebrar Bluetooth e JSON na TV.
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("slimfit")?.let { signingConfig = it }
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
        // Um processo por classe: o Compose guarda o relógio de quadros em memória global e um teste atrapalharia o outro.
        unitTests.all { it.setForkEvery(1) }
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

// Um APK de instalação sem servidor abre mas não serve para nada: melhor nem gerar.
tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    val faltam = listOf("slimfit.supabase.url", "slimfit.supabase.chave", "slimfit.assinatura.arquivo").filter { local(it).isEmpty() }
    doFirst { if (faltam.isNotEmpty()) throw GradleException("Falta no apps/tv/local.properties: ${faltam.joinToString(", ")}") }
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
