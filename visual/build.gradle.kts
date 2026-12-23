plugins {
    id("ressoa.kotlin-jvm")
}

dependencies {
    api(project(":engine"))
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit4)
}
