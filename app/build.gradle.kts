import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    id("ressoa.unit-tests")
    id("ressoa.captures")
}

// A chave que assina o APK e a senha dela moram fora do repositório. Sem elas, a versão final sai sem assinatura.
val signature = File(
    providers.environmentVariable("RESSOA_ASSINATURA").orNull
        ?: "${System.getProperty("user.home")}/.config/ressoa/assinatura/assinatura.properties",
).let { providers.fileContents(layout.projectDirectory.file(it.path)).asText.orNull }?.let { Properties().apply { load(it.reader()) } }

android {
    namespace = "app.ressoa"
    // O Compose 1.13 pede a revisão 37.1 para compilar. O alvo continua a API 37.
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    ndkVersion = "30.0.16248370"
    defaultConfig {
        applicationId = "io.github.danielfreitasdev.ressoa"
        minSdk = 33
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // O motor só existe para 64 bits. Sem isto, as bibliotecas de terceiros ofereceriam o app a aparelhos em que ele não abre.
        ndk.abiFilters += listOf("arm64-v8a", "x86_64")
    }
    signingConfigs {
        if (signature != null) create("release") {
            storeFile = File(signature.getProperty("arquivo"))
            storePassword = signature.getProperty("senha")
            keyAlias = signature.getProperty("nome")
            keyPassword = signature.getProperty("senha")
            // Deixa trocar de chave um dia sem que ninguém precise reinstalar.
            enableV3Signing = true
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures.compose = true
    buildFeatures.buildConfig = true
    androidResources.generateLocaleConfig = true
    // As bibliotecas trazem textos em 80 línguas; o app fala duas.
    androidResources.localeFilters += listOf("pt", "pt-rBR", "en")
    // FLAC já é comprimido: guardado como está, abre mais depressa.
    androidResources.noCompress += "flac"
    packaging.resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    testOptions.unitTests.isIncludeAndroidResources = true
}

kotlin {
    jvmToolchain(21)
    compilerOptions.jvmTarget = JvmTarget.JVM_17
}

dependencies {
    implementation(project(":theory"))
    implementation(project(":engine"))
    implementation(project(":engine-android"))
    implementation(project(":playback"))
    implementation(project(":data"))
    implementation(project(":samples"))
    implementation(project(":songs"))
    implementation(project(":visual"))
    implementation(project(":visual-android"))
    implementation(project(":design"))
    implementation(project(":sound-ui"))
    implementation(project(":share"))
    implementation(project(":feature:create"))
    implementation(project(":feature:editor"))
    implementation(project(":feature:factory"))
    implementation(project(":feature:frequency"))
    implementation(project(":feature:notes"))
    implementation(project(":feature:play"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:songs"))
    implementation(project(":feature:speaker"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.animation)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.core.ktx)
    implementation(libs.splashscreen)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.viewmodel.navigation3)
    implementation(libs.lifecycle.process)
    implementation(libs.navigation3.runtime)
    implementation(libs.navigation3.ui)
    implementation(libs.coroutines.android)
    implementation(libs.serialization.json)
    implementation(libs.media3.session)

    // A tela vazia em que os testes montam a interface precisa estar no manifesto do próprio app.
    debugImplementation(platform(libs.compose.bom))
    debugImplementation(libs.compose.test.manifest)
}
