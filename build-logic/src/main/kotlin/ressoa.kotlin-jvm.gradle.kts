// Módulo só de Kotlin, sem nada do Android: roda e é testado no computador.
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.jvm")
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
        // Sem isto, o compilador enxerga o Java 21 da máquina: `lista.removeLast()` vira uma função que o Android só tem desde o 15, e o app
        // fecha no 13 e no 14. `tools/funcoes_novas.py` confere o APK pronto.
        freeCompilerArgs.add("-Xjdk-release=17")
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
