// Módulo só de Kotlin, sem nada do Android: roda e é testado no computador.
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.jvm")
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
        allWarningsAsErrors = false
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

tasks.withType<Test>().configureEach {
    maxHeapSize = "768m"
    maxParallelForks = 2
    // Os testes usam o mesmo motor C++ do celular, compilado para Linux por tools/motor.sh.
    systemProperty("ressoa.native", rootProject.file("build/host/libressoa.so").absolutePath)
}
