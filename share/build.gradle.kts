// Transforma uma música em arquivo de áudio, vídeo ou partitura e a entrega ao Android.
plugins {
    id("ressoa.feature")
}

android.namespace = "app.ressoa.share"

dependencies {
    implementation(libs.core.ktx)
    implementation(libs.activity.compose)
    testImplementation(project(":songs"))
    testImplementation(project(":samples"))
    androidTestImplementation(project(":engine-android"))
    androidTestImplementation(project(":songs"))
    androidTestImplementation(project(":samples"))
    androidTestImplementation(libs.kotlin.test)
    androidTestImplementation(libs.test.core)
    androidTestImplementation(libs.test.ext)
    androidTestImplementation(libs.test.runner)
}
