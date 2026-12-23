// Transforma uma música em arquivo de áudio, vídeo ou partitura e a entrega ao Android.
plugins {
    id("ressoa.compose")
}

android.namespace = "app.ressoa.share"

dependencies {
    implementation(project(":theory"))
    implementation(project(":engine"))
    implementation(project(":playback"))
    implementation(project(":data"))
    implementation(project(":visual"))
    implementation(project(":visual-android"))
    implementation(project(":design"))
    implementation(libs.core.ktx)
    implementation(libs.activity.compose)
    testImplementation(project(":shots"))
}
