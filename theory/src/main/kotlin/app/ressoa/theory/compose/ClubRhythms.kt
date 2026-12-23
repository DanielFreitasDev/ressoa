package app.ressoa.theory.compose

/** Ritmos de melodia da pista, um compasso 4/4 em semicolcheias. */
object ClubRhythms {
    /** Poucas notas em grupos de três: a repetição é que hipnotiza. */
    val HYPNO = RhythmBook(
        motifs = listOf("x--x--x---------", "x-----x---x-----", "x--x------x--x--", "..x--x--x-------", "x---x--x--x-----",
            "x--x--x--x------"),
        links = listOf("x--x--x--x--x---", "x-----x--x------", "x--x--x-x---x---", "x---x-----x-x---"),
        half = listOf("x--x----x-------", "x-------x-------", "x--x--x---------"),
        full = listOf("x-----------....", "x--x----x-------", "x--x--x---------"),
    )

    /** Tema de cantar com os braços para cima. */
    val ANTHEM = RhythmBook(
        motifs = listOf("x--x--x-x-x-x---", "x--x--x--x--x-x-", "x---x-x-x--x--x-", "x-x-x--x--x-x---", "x-----x-x--x--x-",
            "x---x--x--x-x---"),
        links = listOf("x--x--x--x--x-x-", "x-x-x-x-x-x-x---", "x---x---x-x-x-x-", "x--x--x-x---x---"),
        half = listOf("x--x--x---------", "x---x---x-------", "x-x-x-x-x-------"),
        full = listOf("x--x--x---------", "x-----------....", "x---x---x-------"),
    )

    /** Acima de 160 batidas por minuto a melodia anda na metade da velocidade da bateria. */
    val FAST = RhythmBook(
        motifs = listOf("x-----x---x-----", "x---x-----x-x---", "x-------x-x-x---", "..x---x-x-------", "x-----x-x---x---",
            "x---x-----x-----"),
        links = listOf("x---x---x---x---", "x-----x---x-x---", "x---x-----x-----", "x-x-x---x---x---"),
        half = listOf("x-------x-------", "x---x---x-------", "x-----x---------"),
        full = listOf("x-----------....", "x-----x---------", "x---x---x-------"),
    )

    /** Meio tempo: frases curtas que deixam a caixa respirar no terceiro tempo. */
    val HALF_TIME = RhythmBook(
        motifs = listOf("x-----x-x-------", "x---x-x---x-----", "x--x--x---x---..", "..x-x---x-x-----", "x-x---x---x-----",
            "x-----x---x-x---"),
        links = listOf("x---x---x-x-x---", "x--x--x-x---x---", "x-x-x---x-------", "x-----x-x-x-x---"),
        half = listOf("x---x---x-------", "x--x--x---------", "x-------x-------"),
        full = listOf("x-----------....", "x--x--x---------", "x-----x-x-------"),
    )

    /** Síncope de atabaque: três, três, dois. */
    val SYNCOPATED = RhythmBook(
        motifs = listOf("x--x--x-..x-x---", "x--x--x---x-x---", "..x--x--x-x-x---", "x-xx--x---x-x---", "x--x--x-x--x----",
            "x-..x-x-..x-x---"),
        links = listOf("x--x--x-x--x--x-", "x-xx-xx-x-x-x---", "x--x--x---x-x---", "..x-x-x-x--xx---"),
        half = listOf("x--x--x---------", "x--x--x-x-------", "x-xx--x---------"),
        full = listOf("x--x--x---------", "x-----------....", "x-xx--x-x-------"),
    )
}
