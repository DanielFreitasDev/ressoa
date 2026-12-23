plugins {
    id("ressoa.kotlin-jvm")
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    api(project(":theory"))
    api(libs.coroutines.core)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit4)
    testImplementation(libs.coroutines.test)
}
