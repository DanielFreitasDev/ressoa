// As músicas que vêm no app, geradas por tools/musicas, e quem as lê.
plugins {
    id("ressoa.android-library")
    alias(libs.plugins.kotlin.serialization)
}

android.namespace = "app.ressoa.songs"

dependencies {
    api(project(":theory"))
    implementation(libs.serialization.json)
    implementation(libs.coroutines.core)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit4)
    testImplementation(libs.coroutines.test)
    testImplementation(project(":engine"))
}

tasks.withType<Test>().configureEach {
    // Os toques são medidos com o motor de verdade, compilado para o computador por tools/motor.sh.
    systemProperty("ressoa.native", rootProject.file("build/host/libressoa.so").absolutePath)
}
