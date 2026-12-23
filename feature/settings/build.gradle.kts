plugins {
    id("ressoa.feature")
    alias(libs.plugins.kotlin.serialization)
}

android.namespace = "app.ressoa.feature.settings"

dependencies {
    implementation(project(":songs"))
    implementation(libs.activity.compose)
    implementation(libs.serialization.json)
}
