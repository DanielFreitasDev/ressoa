// Estúdio: toca, mede e exporta as músicas no computador, com os sons de verdade. Não entra no app.
plugins {
    id("ressoa.kotlin-jvm")
    application
}

dependencies {
    implementation(project(":engine"))
    implementation(libs.serialization.json)
    testImplementation(kotlin("test-junit"))
}

application {
    mainClass = "app.ressoa.studio.MainKt"
    applicationDefaultJvmArgs = listOf("-Xmx1200m", "-XX:+UseSerialGC", "--enable-native-access=ALL-UNNAMED")
}

// Só o teste que confere a tabela de volumes toca os sons de verdade, e para isso precisa saber onde eles estão.
tasks.test {
    systemProperty("ressoa.root", rootProject.rootDir.absolutePath)
}
