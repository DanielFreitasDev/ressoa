// Peças de tela que conhecem o som: o que várias áreas mostram sobre a mesma música ou o mesmo timbre.
plugins {
    id("ressoa.compose")
}

android.namespace = "app.ressoa.sound.ui"

dependencies {
    implementation(project(":theory"))
    implementation(project(":engine"))
    implementation(project(":playback"))
    implementation(project(":data"))
    implementation(project(":design"))
    testImplementation(project(":shots"))
}
