// Uma área do app: enxerga o motor, a teoria, o visual e o design, e nunca outra área.
plugins {
    id("ressoa.compose")
}

dependencies {
    "implementation"(project(":theory"))
    "implementation"(project(":engine"))
    "implementation"(project(":playback"))
    "implementation"(project(":visual"))
    "implementation"(project(":visual-android"))
    "implementation"(project(":design"))
}
