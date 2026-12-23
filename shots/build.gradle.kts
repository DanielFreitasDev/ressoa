// Capturas de tela sem emulador, para os testes de todas as áreas.
plugins {
    id("ressoa.compose")
}

android.namespace = "app.ressoa.shots"

dependencies {
    api(project(":design"))
    api(project(":playback"))
    api(platform(libs.compose.bom))
    api(libs.compose.test.junit4)
    api(libs.compose.test.manifest)
    api(libs.junit4)
    api(libs.kotlin.test)
    api(libs.robolectric)
    api(libs.roborazzi)
    api(libs.test.core)
    api(libs.test.ext)
    implementation(libs.activity.compose)
}
