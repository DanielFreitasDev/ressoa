package app.ressoa.theory.compose

/**
 * Progressões de pista. Seguem a regra de [Harmonies] (pergunta na dominante, resposta na tônica), mas giram em poucos acordes:
 * na dança, quem conta a história é o timbre.
 */
object ClubHarmonies {
    private fun book(a: List<Pair<String, String>>, b: List<Pair<String, String>>, outro: List<String>) =
        HarmonyBook(a.map { Period(it.first, it.second) }, b.map { Period(it.first, it.second) }, outro)

    /** Sétimas e nonas, herança do soul e do jazz. */
    val SOUL_MINOR = book(
        a = listOf(
            "i9 | iv9 | bVImaj7 | v7" to "i9 | iv9 | v7 | i9",
            "i9 | bIIImaj7 | iv9 | bVII9" to "i9 | bVImaj7 | bVII9 | i9",
        ),
        b = listOf(
            "bVImaj7 | bVII | iv9 | v7" to "bVImaj7 | iv9 | v7 | i9",
            "iv9 | bVII9 | bIIImaj7 | v7" to "iv9 | bVImaj7 | bVII9 | i9",
        ),
        outro = listOf("bVImaj7 | iv9 | v7 | i9"),
    )
    val SOUL_MAJOR = book(
        a = listOf(
            "Imaj9 | vi9 | ii9 | V7sus4" to "Imaj9 | vi9 | V7sus4 | Imaj9",
            "Imaj7 | IVmaj7 | iii7 | V7sus4" to "Imaj7 | IVmaj7 | V7sus4 | Imaj9",
        ),
        b = listOf(
            "IVmaj9 | iii7 | vi9 | V9" to "IVmaj9 | iii7 | V7sus4 | Imaj9",
            "vi9 | ii9 | iii7 | V9" to "IVmaj7 | ii9 | V9 | Imaj9",
        ),
        outro = listOf("IVmaj9 | iii7 | V7sus4 | Imaj9"),
    )

    /** Quase um acorde só: o chão fica parado para o filtro andar. */
    val PEDAL_MINOR = book(
        a = listOf(
            "i | i | i | bVII" to "i | i | bVII | i",
            "i | i | bVI | bVII" to "i | bVI | bVII | i",
            "i7 | i7 | iv7 | v7" to "i7 | iv7 | v7 | i7",
        ),
        b = listOf(
            "iv | iv | bVI | bVII" to "iv | bVI | bVII | i",
            "bVI | bVI | iv | v" to "bVI | iv | v | i",
        ),
        outro = listOf("bVI | iv | bVII | i", "iv | bVI | v | i"),
    )
    val PEDAL_DORIAN = book(
        a = listOf("i7 | i7 | IV | bVII" to "i7 | IV | bVII | i7", "i7 | bVII | i7 | v7" to "i7 | IV | v7 | i7"),
        b = listOf("IV | IV | bIII | bVII" to "IV | bIII | bVII | i7", "bIII | IV | bIII | v7" to "bIII | IV | v7 | i7"),
        outro = listOf("bIII | IV | bVII | i7"),
    )

    /** O semitom acima da tônica: sombrio e hipnótico. */
    val PEDAL_PHRYGIAN = book(
        a = listOf("i | i | bII | bvii" to "i | i | bII | i", "i | bII | i | bII" to "i | bVI | bII | i"),
        b = listOf("bVI | iv | bIII | bII" to "bVI | iv | bII | i", "iv | bVI | bIII | bII" to "iv | bIII | bII | i"),
        outro = listOf("bVI | iv | bII | i"),
    )

    /** Progressões de refrão, para melodia grandiosa. */
    val ANTHEM_MINOR = book(
        a = listOf(
            "i | bVI | bIII | bVII" to "i | bVI | bVII | i",
            "bVI | bVII | i | v" to "bVI | bVII | v | i",
            "i | bVII | bVI | V" to "i | bVII | bVI V | i",
        ),
        b = listOf(
            "bVI | bIII | bVII | v" to "bVI | iv | bVII | i",
            "iv | bVI | bIII | bVII" to "iv | bVI | V | i",
        ),
        outro = listOf("bVI | iv | bVII | i", "iv | bVI | V | i"),
    )
    val ANTHEM_MAJOR = book(
        a = listOf("I | V/3 | vi | V" to "IV | I/3 | V | I", "vi | IV | I | V" to "vi | IV | V | I"),
        b = listOf("IV | vi | iii | V" to "IV | vi | V | I", "ii | IV | vi | V" to "ii | IV | V | I"),
        outro = listOf("IV | vi | V | I"),
    )

    /** Bemol da tônica menor com um giro de disco. */
    val DISCO_MINOR = book(
        a = listOf(
            "i7 | iv7 | bVII | v7" to "i7 | bIIImaj7 | v7 | i7",
            "i7 | bVImaj7 | iv7 | bVII" to "i7 | iv7 | bVII | i7",
        ),
        b = listOf(
            "bVImaj7 | v7 | iv7 | bVII" to "bVImaj7 | iv7 | v7 | i7",
            "bIIImaj7 | bVII | iv7 | v7" to "bIIImaj7 | iv7 | bVII | i7",
        ),
        outro = listOf("bVImaj7 | iv7 | v7 | i7"),
    )
    val DISCO_MAJOR = book(
        a = listOf("Imaj7 | iii7 | IVmaj7 | V" to "Imaj7 | IVmaj7 | V7 | Imaj7", "Imaj7 | vi7 | ii7 | V7" to "Imaj7 | vi7 | V7 | Imaj7"),
        b = listOf("IVmaj7 | iii7 | ii7 | V" to "IVmaj7 | iii7 | V7 | Imaj7", "vi7 | iii7 | IVmaj7 | V" to "vi7 | IVmaj7 | V7 | Imaj7"),
        outro = listOf("IVmaj7 | iii7 | V7 | Imaj7"),
    )

    /** Escuras e pesadas, com a sensível puxando de volta. */
    val HEAVY_MINOR = book(
        a = listOf("i | bVI | iv | V" to "i | bVI | V | i", "i | i | bVI | V" to "i | iv | V | i"),
        b = listOf("bVI | iv | bII | V" to "bVI | iv | V | i", "iv | bVI | iv | V" to "iv | bVI | V | i"),
        outro = listOf("bVI | iv | V | i"),
    )

    /** Partem de fora da tônica e chegam nela como quem abre a janela. */
    val BLOOM_MAJOR = book(
        a = listOf(
            "IVmaj9 | V | iii7 | V/3" to "IVmaj9 | vi9 | Vsus4 | Imaj9",
            "Imaj9 | iii7 | IVmaj9 | Vsus4" to "vi9 | IVmaj9 | Vsus4 | Imaj9",
        ),
        b = listOf(
            "vi9 | iii7 | IVmaj9 | V" to "vi9 | ii9 | Vsus4 | Imaj9",
            "ii9 | iii7 | vi9 | Vsus4" to "ii9 | IVmaj9 | V | Imaj9",
        ),
        outro = listOf("IVmaj9 | iii7 | Vsus4 | Imaj9"),
    )
    val BLOOM_MINOR = book(
        a = listOf(
            "bVImaj7 | bVII | i9 | v7" to "bVImaj7 | bVII | v7 | i9",
            "i9 | bVImaj7 | bIIImaj7 | bVII" to "i9 | bVImaj7 | bVII | i9",
        ),
        b = listOf(
            "iv9 | v7 | bVImaj7 | bVII" to "iv9 | bVImaj7 | v7 | i9",
            "bIIImaj7 | bVII | iv9 | v7" to "bIIImaj7 | iv9 | bVII | i9",
        ),
        outro = listOf("bVImaj7 | iv9 | v7 | i9"),
    )
}
