plugins {
    id("ressoa.android-library")
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

android.namespace = "app.ressoa.data"

room3 {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    api(project(":theory"))
    api(project(":engine"))
    api(project(":visual"))
    api(libs.coroutines.core)
    implementation(libs.coroutines.android)
    implementation(libs.room.runtime)
    implementation(libs.sqlite.bundled)
    implementation(libs.datastore.preferences)
    ksp(libs.room.compiler)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.test.core)
    testImplementation(libs.turbine)
}
