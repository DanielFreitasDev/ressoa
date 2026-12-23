plugins {
    id("ressoa.android-library")
}

android {
    namespace = "app.ressoa.engine.android"
    defaultConfig {
        externalNativeBuild.cmake {
            arguments += listOf("-DANDROID_STL=c++_shared", "-DANDROID_WEAK_API_DEFS=ON")
            targets += "ressoa"
        }
        ndk.abiFilters += listOf("arm64-v8a", "x86_64")
    }
    externalNativeBuild.cmake {
        path = file("src/main/cpp/CMakeLists.txt")
        version = "4.4.5"
    }
    buildFeatures.prefab = true
}

dependencies {
    api(project(":engine"))
    implementation(libs.oboe)
    implementation(libs.coroutines.android)
}
