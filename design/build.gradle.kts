plugins {
    id("ressoa.compose")
}

android.namespace = "app.ressoa.design"

dependencies {
    api(project(":theory"))
    implementation(project(":visual"))
    implementation(libs.core.ktx)
}
