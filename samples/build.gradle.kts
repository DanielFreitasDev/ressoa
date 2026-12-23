// As gravações dos instrumentos, preparadas por tools/sons, e os créditos delas.
plugins {
    id("ressoa.android-library")
    alias(libs.plugins.kotlin.serialization)
}

android.namespace = "app.ressoa.samples"

dependencies {
    api(project(":engine"))
    implementation(libs.serialization.json)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit4)
}

tasks.withType<Test>().configureEach {
    // Os testes tocam as gravações com o motor de verdade, compilado para o computador por tools/motor.sh.
    systemProperty("ressoa.native", rootProject.file("build/host/libressoa.so").absolutePath)
}
