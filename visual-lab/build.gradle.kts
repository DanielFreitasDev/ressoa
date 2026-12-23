// Laboratório: desenha os efeitos na placa de vídeo do computador e salva os quadros. Não entra no app.
plugins {
    id("ressoa.kotlin-jvm")
    application
}

dependencies {
    implementation(project(":visual"))
    implementation(platform(libs.lwjgl.bom))
    implementation(libs.lwjgl.core)
    implementation(libs.lwjgl.opengles)
    implementation(libs.lwjgl.egl)
    runtimeOnly(libs.lwjgl.core) { artifact { classifier = "natives-linux" } }
    runtimeOnly(libs.lwjgl.opengles) { artifact { classifier = "natives-linux" } }
    implementation(libs.skiko.linux)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit4)
}

application {
    mainClass = "app.ressoa.visual.lab.MainKt"
    applicationDefaultJvmArgs = listOf("-Xmx1g", "-XX:+UseSerialGC", "--enable-native-access=ALL-UNNAMED")
}
