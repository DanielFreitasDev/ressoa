// Testes que fotografam telas. Vem depois do plugin do Android, que cria `testImplementation`.
dependencies {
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
