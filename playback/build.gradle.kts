plugins {
    id("ressoa.android-library")
}

android.namespace = "app.ressoa.playback"

dependencies {
    api(project(":engine"))
    api(project(":engine-android"))
    api(libs.media3.common)
    implementation(libs.core.ktx)
    implementation(libs.coroutines.android)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit4)
    testImplementation(libs.serialization.json)
    testImplementation(project(":shots"))
    androidTestImplementation(libs.kotlin.test)
    androidTestImplementation(libs.test.core)
    androidTestImplementation(libs.test.ext)
    androidTestImplementation(libs.test.runner)
}

tasks.withType<Test>().configureEach {
    // O tocador é testado com o motor de verdade, compilado para o computador por tools/motor.sh.
    systemProperty("ressoa.native", rootProject.file("build/host/libressoa.so").absolutePath)
}
