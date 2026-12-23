import org.jetbrains.compose.desktop.application.dsl.TargetFormat

/*
 * Pré-visualização da tela da TV no computador (Compose Desktop), usando os MESMOS
 * composables de app/src/main/kotlin/.../tv/ui. Serve para desenvolver e revisar o
 * visual sem TV box nem Android SDK:
 *   ./gradlew :preview:run          abre uma janela 1280×720 com o simulador
 *   ./gradlew :preview:capturar     salva PNGs em preview/build/capturas (-Pso=fim,chegada: só os que têm isso no nome)
 */
plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.compose")
    alias(libs.plugins.compose.multiplatform)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}
kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
    sourceSets["main"].kotlin.srcDir("../app/src/main/kotlin/br/com/slimfit/pulse/tv/ui")
    // A mesma Archivo do app.
    sourceSets["main"].resources.srcDir("../app/src/main/res/font")
}

dependencies {
    implementation(project(":core"))
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
}

compose.desktop {
    application {
        mainClass = "br.com.slimfit.pulse.preview.JanelaKt"
        nativeDistributions { targetFormats(TargetFormat.Deb) }
    }
}

tasks.register<JavaExec>("capturar") {
    description = "Renderiza a tela Aula ao vivo em PNGs (sem janela)."
    group = "verification"
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("br.com.slimfit.pulse.preview.CapturaKt")
    args(layout.buildDirectory.dir("capturas").get().asFile.absolutePath, providers.gradleProperty("so").getOrElse(""))
    systemProperty("skiko.renderApi", "SOFTWARE")
}

