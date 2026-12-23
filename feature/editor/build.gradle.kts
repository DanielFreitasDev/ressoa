plugins {
    id("ressoa.feature")
}

android.namespace = "app.ressoa.feature.editor"

dependencies {
    implementation(libs.activity.compose)
    testImplementation(project(":songs"))
}
