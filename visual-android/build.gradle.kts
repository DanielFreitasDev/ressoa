plugins {
    id("ressoa.compose")
}

android.namespace = "app.ressoa.visual.android"

dependencies {
    api(project(":visual"))
    implementation(project(":engine"))
    implementation(libs.graphics.core)
}
