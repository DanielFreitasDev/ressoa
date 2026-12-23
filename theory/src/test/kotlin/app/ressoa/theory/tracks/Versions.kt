package app.ressoa.theory.tracks

/** As versões eletrônicas de músicas do catálogo, de 31 a 50. */
object Versions {
    val all: List<Version> = (ClassicVersions.all + StageVersions.all + FolkVersions.all).sortedBy { it.number }
}
