plugins {
    id("ressoa.compose")
}

android.namespace = "app.ressoa.design"

dependencies {
    api(project(":theory"))
    api(project(":visual"))
    api(project(":visual-android"))
    api(libs.graphics.shapes)
    implementation(libs.core.ktx)
    implementation(libs.activity.compose)
}
