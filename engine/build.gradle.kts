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

// Os testes usam o mesmo motor C++ do celular, compilado para Linux por tools/motor.sh.
tasks.withType<Test>().configureEach {
    systemProperty("ressoa.native", rootProject.file("build/host/libressoa.so").absolutePath)
}
