// Interface em Compose: acrescenta o compilador e as bibliotecas comuns a todas as telas.
plugins {
    id("ressoa.android-library")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    buildFeatures.compose = true
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")
fun lib(name: String) = libs.findLibrary(name).get()

dependencies {
    "implementation"(platform(lib("compose-bom")))
    "implementation"(lib("compose-ui"))
    "implementation"(lib("compose-ui-graphics"))
    "implementation"(lib("compose-foundation"))
    "implementation"(lib("compose-animation"))
    "implementation"(lib("compose-material3"))
    "implementation"(lib("compose-tooling-preview"))
    "implementation"(lib("lifecycle-runtime-compose"))
    "implementation"(lib("lifecycle-viewmodel-compose"))
    "debugImplementation"(lib("compose-tooling"))
}
