package app.ressoa.theory.compose

/** Ritmos de melodia, por família. Em 16 passos cabem um compasso 4/4 ou dois 2/4; em 12, os compassos de três tempos. */
object Rhythms {
    val SONG = RhythmBook(
        motifs = listOf(
            "x---x-x-x---x---", "x-----x-x---x---", "x-x-x---x-x-x---", "x---x---x-x-x---", "x--x--x-x---x---", "x-x-x-x-x---x---",
            "x-----x-x-x-x---", "x---x-x-x-------",
        ),
        links = listOf("x-x-x-x-x-x-x---", "x---x-x-x-x-x---", "x-x-x-x-x---x---", "x-----x-x-x-x---", "x---x---x---x---"),
        half = listOf("x---x---x-------", "x-x-x---x-----..", "x-----x-x-----.."),
        full = listOf("x-x-x---x-------", "x-----------....", "x---x-x-x-----..", "x---x---x-------"),
    )

    val CALM = RhythmBook(
        motifs = listOf(
            "x-------x---x---", "x-----x-x-------", "x---x---x-------", "x-------x-x-x---", "x-----x-x---x---", "x---x-x-x-------",
        ),
        links = listOf("x---x---x---x---", "x-------x---x---", "x---x-x-x-------", "x---x-x-x---x---"),
        half = listOf("x-------x-----..", "x---x---x-------"),
        full = listOf("x-----------....", "x---x---x-------", "x-----x-x-------"),
    )

    val SPARSE = RhythmBook(
        motifs = listOf("x-----x-x-------", "x-------x---x---", "x---x-------x---", "x---x---x-------", "..x-x-x---------"),
        links = listOf("x-------x-------", "x---x-----------", "x-----x-x-------"),
        half = listOf("x-----------....", "x---x---------..", "x-------x-----.."),
        full = listOf("x-----------....", "x---x---------.."),
    )

    val ROCK = RhythmBook(
        motifs = listOf(
            "x-x-x---x-x-x---", "x--x--x-x-x-x---", "x-x-x-xx-xx-x---", "x---x-x--xx-x---", "..x-x-x-x---x---", "x-x-x--xx---x---",
        ),
        links = listOf("x-x-x-x-x-x-x---", "x--x--x--x--x---", "x-x-x-x--xx-x---", "x---x---x-x-x---"),
        half = listOf("x-x-x---x-------", "x--x--x---------", "x---x---x-----.."),
        full = listOf("x-x-x---x-------", "x-----------....", "x--x--x---------"),
    )

    val LAZY = RhythmBook(
        motifs = listOf(
            "..x-x--xx---x---", "x--xx-x-x-------", "x---..x-x--xx---", "x--x--x-x---....", "..x-x-x-x--x----", "x-x-x--xx-------",
        ),
        links = listOf("x-x-x-x-x--xx---", "..x-x-x-x---x---", "x--xx---x--xx---", "x---x-x-x-------"),
        half = listOf("x--xx---x-----..", "..x-x-x-x-------", "x---x---x-----.."),
        full = listOf("x--x--x---------", "x-----------....", "x-x-x---x-----.."),
    )

    val SAMBA = RhythmBook(
        motifs = listOf(
            "x-xx-x-xx-x-x---", "..xxx-x-xx-xx---", "xx-xx-x-x---x---", "x--x--x-x-xx-x--", "x-x-xx-xx-x-x---", "..x-xx-x-x-xx---",
        ),
        links = listOf("xx-xx-x-xx-xx---", "x-xxx-x-x-x-x---", "xx-xx-xx-x-x----", "x-x-xx-x-x-xx---"),
        half = listOf("xx-xx-x-x-----..", "x-xx-x-x-------.", "x-x-xx-xx-----.."),
        full = listOf("xx-xx-x-x-----..", "x-----------....", "x--x--x---------"),
    )

    /** Dois compassos 4/4 em colcheias. */
    val BOSSA = RhythmBook(
        motifs = listOf("x--x-x--x-----..", "..x-x-x--x-x----", "x-x-x--x-x------", "x---x-xx--x-----", "x--xx-xx-x------"),
        links = listOf("x-x-x-x-x--x----", "..xxx-xx-x-x----", "x--x--x-x--x----", "x-x-x--xx---x---"),
        half = listOf("x--x-x--------..", "x-x-x--x------..", "x---x---x-----.."),
        full = listOf("x-------------..", "x--x-x--------..", "x-x-x---x-----.."),
    )

    val BAIAO = RhythmBook(
        motifs = listOf("x-xxx-xxx-x-x---", "xxx-xxx-x---x---", "x--xx-x-x-xxx---", "x-x-x-xxx-x-x---", "x--x--x-xxx-x---"),
        links = listOf("xxx-xxx-xxx-x---", "x-xxx-xxx-xxx---", "x-x-x-x-xxx-x---", "x--x--x-x-x-x---"),
        half = listOf("xxx-x-x-x-----..", "x-xxx-x-x-------"),
        full = listOf("x-x-x---x-----..", "xxx-x-x-x-----..", "x-----------...."),
    )

    val XOTE = RhythmBook(
        motifs = listOf("..x-x-x-x--xx---", "x-x-x-xx-xx-x---", "x--xx-x-x---x---", "x-x-xx-xx---x---", "..x-x-xxx-x-x---"),
        links = listOf("x-x-x-x-x-x-x---", "x--xx-x-x--xx---", "..x-x-x-x-x-x---", "x-x-xx-xx-x-x---"),
        half = listOf("x-x-x-x-x-----..", "..x-x-x-x-------", "x--xx---x-----.."),
        full = listOf("x-x-x---x-----..", "x-----------....", "x--xx-x-x-----.."),
    )

    val MARCH = RhythmBook(
        motifs = listOf("x--xx-x-x-x-x---", "x-x-x-x-x---x---", "x---x-x-x---x---", "x--xx--xx---x---", "x-x-x---x-x-x---"),
        links = listOf("x-x-x-x-x-x-x---", "x--xx--xx-x-x---", "x-x-x-x-x---x---", "x---x---x-x-x---"),
        half = listOf("x---x---x-----..", "x-x-x-x-x-----..", "x--xx-x-x-------"),
        full = listOf("x-x-x---x-----..", "x---x---x-----..", "x-----------...."),
    )

    val EPIC = RhythmBook(
        motifs = listOf("x-----x-x---x---", "x--xx---x--xx---", "x---x-x-x-------", "x-----xxx---x---", "x---x---x--xx---"),
        links = listOf("x---x---x---x---", "x--xx-x-x---x---", "x-----x-x-x-x---", "x-x-x-x-x---x---"),
        half = listOf("x---x---x-------", "x-----x-x-------"),
        full = listOf("x-----------....", "x---x---x-------", "x--xx---x-------"),
    )

    val CLUB = RhythmBook(
        motifs = listOf("x--x--x-..x-x---", "..x-x-x--x--x---", "x--x--x--x--x---", "x-x-x--xx-x-x---", "x--x--x-x-x-x---"),
        links = listOf("x-x-x-x-x-x-x---", "x--x--x-x---x---", "..x-x-x-x-x-x---", "x---x---x--xx---"),
        half = listOf("x--x--x---------", "x---x---x-----..", "..x-x-x-x-------"),
        full = listOf("x--x--x---------", "x-----------....", "x-x-x---x-----.."),
    )

    val CHIP = RhythmBook(
        motifs = listOf("x-x-x---x-x-x---", "x--x--x-x-x-x---", "x-xxx-x-x-x-x---", "x---x-x-x-x-x-x-", "x-x-x-x-x---x---"),
        links = listOf("x-x-x-x-x-x-x-x-", "x-xxx-xxx-x-x---", "x--x--x--x--x---", "x---x---x-x-x---"),
        half = listOf("x-x-x---x-----..", "x--x--x---------", "x---x---x-----.."),
        full = listOf("x-x-x---x-----..", "x--x--x---------", "x-----------...."),
    )

    /** Um compasso 3/4 em semicolcheias. */
    val LULLABY = RhythmBook(
        motifs = listOf("x---x---x---", "x-----x-x---", "x---x-x-x---", "x-x-x---x---", "x-----x-x-x-"),
        links = listOf("x---x---x---", "x-x-x-x-x---", "x---x-x-x---", "x-----x-x---"),
        half = listOf("x---x-------", "x---------..", "x-x-x-------"),
        full = listOf("x---------..", "x---x-------"),
    )

    /** Dois compassos 3/4 em colcheias. */
    val WALTZ = RhythmBook(
        motifs = listOf("x---x-x---x-", "x-----x-x-x-", "x-x-x-x-----", "x---x-x-----", "x-xxx-x-x-x-", "..x-x-x-----"),
        links = listOf("x-x-x-x-x-x-", "x---x-x-x-x-", "xxx-x-x-x-x-", "x---x-x---x-", "x-x-x-x---x-"),
        half = listOf("x---x-x-----", "x-x-x-x-----", "x-----x-----"),
        full = listOf("x---------..", "x---x-x-----", "x-x-x-x-----"),
    )
}
