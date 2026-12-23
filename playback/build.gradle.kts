plugins {
    id("ressoa.android-library")
}

android.namespace = "app.ressoa.playback"

dependencies {
    api(project(":engine"))
    api(project(":engine-android"))
    implementation(libs.core.ktx)
    implementation(libs.coroutines.android)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit4)
    testImplementation(libs.serialization.json)
}
