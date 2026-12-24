plugins {
    id("ressoa.compose")
}

android.namespace = "app.ressoa.visual.android"

dependencies {
    api(project(":visual"))
    implementation(libs.graphics.core)
    androidTestImplementation(testFixtures(project(":visual")))
    androidTestImplementation(project(":engine-android"))
    androidTestImplementation(libs.kotlin.test)
    androidTestImplementation(libs.test.ext)
    androidTestImplementation(libs.test.runner)
}
