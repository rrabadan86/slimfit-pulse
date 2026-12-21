// O plugin Android é declarado só em :app, para que :core e :preview funcionem
// sem acesso ao repositório do Google nem Android SDK.
plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.compose.multiplatform) apply false
}
