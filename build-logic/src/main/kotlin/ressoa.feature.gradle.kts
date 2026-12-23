// Uma área do app: enxerga o motor, a teoria, o visual, o design e o que está guardado no celular, e nunca outra área.
plugins {
    id("ressoa.compose")
    id("ressoa.captures")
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
}
