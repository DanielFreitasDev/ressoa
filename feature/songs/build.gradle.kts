plugins {
    id("ressoa.feature")
}

android.namespace = "app.ressoa.feature.songs"

dependencies {
    implementation(project(":songs"))
    implementation(libs.activity.compose)
}
