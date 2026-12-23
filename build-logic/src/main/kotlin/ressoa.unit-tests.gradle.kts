// Testes que rodam no computador, com o Android de mentira do Robolectric.
tasks.withType<Test>().configureEach {
    maxHeapSize = "1536m"
    maxParallelForks = 1
}

// A variante Android do SQLite empacotado só traz a biblioteca nativa do celular.
val sqlite = extensions.getByType<VersionCatalogsExtension>().named("libs").findVersion("sqlite").get().requiredVersion
configurations.matching { it.name.endsWith("UnitTestRuntimeClasspath") }.configureEach {
    resolutionStrategy.dependencySubstitution {
        substitute(module("androidx.sqlite:sqlite-bundled-android")).using(module("androidx.sqlite:sqlite-bundled-jvm:$sqlite"))
    }
}
