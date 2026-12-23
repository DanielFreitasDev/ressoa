// Uma área do app: enxerga o motor, a teoria, o visual, o design e o que está guardado no celular, e nunca outra área.
plugins {
    id("ressoa.compose")
}

dependencies {
    "implementation"(project(":theory"))
    "implementation"(project(":engine"))
    "implementation"(project(":playback"))
    "implementation"(project(":data"))
    "implementation"(project(":visual"))
    "implementation"(project(":visual-android"))
    "implementation"(project(":design"))
    "implementation"(project(":sound-ui"))
    "testImplementation"(project(":shots"))
}

// Por padrão as capturas são comparadas com as guardadas; -Pcapturas=gravar troca as guardadas pelas novas.
tasks.withType<Test>().configureEach {
    val record = providers.gradleProperty("capturas").orNull == "gravar"
    systemProperty(if (record) "roborazzi.test.record" else "roborazzi.test.verify", "true")
    inputs.property("capturas", record)
    // As telas usam o motor de verdade, compilado para o computador por tools/motor.sh.
    systemProperty("ressoa.native", rootProject.file("build/host/libressoa.so").absolutePath)
}
