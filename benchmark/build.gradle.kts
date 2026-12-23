import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.test)
    alias(libs.plugins.baselineprofile)
}

android {
    namespace = "app.ressoa.benchmark"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    targetProjectPath = ":app"
    defaultConfig {
        minSdk = 33
        targetSdk = 37
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // O emulador mede com folga e serve para comparar versões. O número que vale sai do celular.
        testInstrumentationRunnerArguments["androidx.benchmark.suppressErrors"] = "EMULATOR"
    }
    // O motor entra na versão final dele: é ela que o teste de carga mede.
    buildTypes.configureEach { matchingFallbacks += "release" }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    jvmToolchain(21)
    compilerOptions.jvmTarget = JvmTarget.JVM_17
}

dependencies {
    implementation(project(":engine-android"))
    implementation(libs.benchmark.macro)
    implementation(libs.test.ext)
    implementation(libs.test.runner)
    implementation(libs.uiautomator)
    implementation(libs.junit4)
}
