plugins {
    id("ressoa.kotlin-jvm")
    `java-test-fixtures`
}

dependencies {
    api(project(":engine"))
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit4)
}
