plugins {
    id("ressoa.kotlin-jvm")
}

dependencies {
    api(project(":theory"))
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit4)
}
