package app.ressoa.theory.compose

/** Progressões por família. Toda pergunta para na dominante e toda resposta volta à tônica: há teste que confere. */
object Harmonies {
    private fun book(a: List<Pair<String, String>>, b: List<Pair<String, String>>, outro: List<String>) =
        HarmonyBook(a.map { Period(it.first, it.second) }, b.map { Period(it.first, it.second) }, outro)

    val FOLK_MAJOR = book(
        a = listOf(
            "I | IV | I | V7" to "I | IV | V7 | I",
            "I | V/3 | vi | V" to "IV | I/3 | V7 | I",
            "I | I | IV | V7" to "I | IV | V7 | I",
            "I | vi | ii | V7" to "I | vi | V7 | I",
        ),
        b = listOf(
            "vi | iii | IV | V7" to "vi | ii | V7 | I",
            "IV | I | ii | V" to "IV | I/5 | V7 | I",
            "vi | iii | ii | V7" to "IV | iii | V7 | I",
        ),
        outro = listOf("IV | I/5 | V7 | I", "vi | ii | V7 | I"),
    )

    val FOLK_MINOR = book(
        a = listOf(
            "i | iv | i | V7" to "i | iv | V7 | i",
            "i | bVI | iv | V7" to "i | bVI | V7 | i",
            "i | bVII | bVI | V7" to "i | iv | V7 | i",
        ),
        b = listOf(
            "bIII | bVII | iv | V7" to "bVI | iv | V7 | i",
            "bVI | bIII | iv | V7" to "iv | i/5 | V7 | i",
            "iv | bIII | bVI | V7" to "iv | bVI | V7 | i",
        ),
        outro = listOf("iv | i/5 | V7 | i", "bVI | iv | V7 | i"),
    )

    /** Frase de 8 compassos em células de 2: cabe mais de um acorde por célula. */
    val WALTZ_MAJOR = book(
        a = listOf(
            "I | I V7/5 | V7 | V7" to "V7 | V7 | ii V7 | I",
            "I | vi | ii | V7" to "I | IV | I/5 V7 | I",
            "I | IV | I/5 | V7" to "ii | I/3 | ii V7 | I",
        ),
        b = listOf(
            "IV | I | II7 | V7" to "IV | I/3 | ii V7 | I",
            "vi | III7 | IV | V7" to "vi | ii | I/5 V7 | I",
        ),
        outro = listOf("IV | I/5 | ii V7 | I", "vi | ii | V7 | I"),
    )

    val WALTZ_MINOR = book(
        a = listOf(
            "i | iv | i/5 | V7" to "i | iv | i/5 V7 | i",
            "i | V7/5 | i | V7" to "bVI | iv | i/5 V7 | i",
        ),
        b = listOf(
            "bIII | bVII7 | bVI | V7" to "iv | i/3 | iv V7 | i",
            "bVI | bIII | iv | V7" to "iv | i | iiø V7 | i",
        ),
        outro = listOf("iv | i/5 | iiø V7 | i"),
    )

    val BAIAO_MIXO = book(
        a = listOf(
            "I7 | I7 | bVII | bVII" to "I7 | IV | bVII | I7",
            "I7 | IV | I7 | bVII" to "I7 | IV bVII | bVII | I7",
            "I7 | v7 | IV | bVII" to "I7 | IV | v7 | I7",
        ),
        b = listOf(
            "IV | I7 | IV | bVII" to "IV | ii7 | bVII | I7",
            "v7 | IV | ii7 | bVII" to "IV | IV | v7 | I7",
        ),
        outro = listOf("IV | I7 | bVII | I", "I7 | IV | bVII | I"),
    )

    val BAIAO_DORIAN = book(
        a = listOf(
            "i7 | IV7 | i7 | v7" to "i7 | IV7 | bVII | i7",
            "i7 | bVII | IV7 | v7" to "i7 | IV7 | v7 | i7",
        ),
        b = listOf(
            "IV7 | i7 | IV7 | bVII" to "bIII | IV7 | bVII | i7",
            "bIII | bVII | IV7 | v7" to "bIII | IV7 | v7 | i7",
        ),
        outro = listOf("IV7 | i7 | v7 | i", "bIII | IV7 | bVII | i"),
    )

    val SAMBA_MAJOR = book(
        a = listOf(
            "I6 | VI7 | ii7 | V7" to "ii7 | V7 | ii7 V7 | I6",
            "I6 | I6 | II7 | V7" to "ii7 | #iv°7 I6/5 | ii7 V7 | I6",
            "I6 | VI7 | II7 | V7" to "IV6 | iv6 I6/3 | ii7 V7 | I6",
        ),
        b = listOf(
            "IV6 | iv6 | I6 VI7 | V7" to "IV6 | iv6 | ii7 V7 | I6",
            "vi7 | III7 | II7 | V7" to "vi7 | II7 | ii7 V7 | I6",
        ),
        outro = listOf("IV6 | I6/5 VI7 | ii7 V7 | I6", "ii7 | iv6 | V7 | I6"),
    )

    val SAMBA_MINOR = book(
        a = listOf(
            "i7 | iv7 | iiø | V7" to "i7 | iv7 | iiø V7 | i6",
            "i6 | bVI | iiø | V7b9" to "iv7 | i7 | iiø V7 | i6",
        ),
        b = listOf(
            "bVIImaj7 | bIIImaj7 | iiø | V7" to "iv7 | bIIImaj7 | iiø V7 | i6",
            "iv7 | bVII7 | bIIImaj7 | V7" to "iv7 | i7 | bVI7 V7 | i6",
        ),
        outro = listOf("iv7 | i7 | iiø V7 | i6"),
    )

    val BOSSA_MAJOR = book(
        a = listOf(
            "Imaj9 | II9 | ii9 | V7" to "Imaj9 | II9 | ii9 V7b9 | Imaj9",
            "Imaj7 | #iv°7 | ii7 | V7b9" to "Imaj7 | VI7 | ii9 bII7 | Imaj7",
            "Imaj9 | vi7 | ii9 | V7" to "iii7 | VI7b9 | ii9 V7 | Imaj9",
        ),
        b = listOf(
            "IVmaj7 | iv6 | iii7 VI7 | V7sus4" to "IVmaj7 | iv6 | ii9 V7 | Imaj9",
            "ii9 | bVII9 | Imaj7 | V7sus4" to "vi9 | II9 | ii9 bII7 | Imaj9",
        ),
        outro = listOf("IVmaj7 | iv6 | ii9 V7b9 | Imaj9", "iii7 | VI7 | ii9 bII7 | Imaj9"),
    )

    val BOSSA_MINOR = book(
        a = listOf(
            "i9 | iv7 | iiø | V7b9" to "i9 | iv7 | iiø V7b9 | i6",
            "i9 | bVImaj7 | iiø | V7" to "iv9 | bVImaj7 | iiø V7b9 | i9",
        ),
        b = listOf(
            "iv9 | bVII9 | bIIImaj7 | V7" to "iv9 | bVII9 | iiø V7b9 | i6",
            "bIIImaj7 | bVImaj7 | iiø | V7b9" to "iv7 | i7 | bVI7 V7 | i9",
        ),
        outro = listOf("iv9 | bIIImaj7 | iiø V7b9 | i6"),
    )

    val MARCH_MAJOR = book(
        a = listOf(
            "I | I | V7 | V7" to "ii | V7 | V7 | I",
            "I | VI7 | ii | V7" to "ii | I/5 | V7 | I",
            "I | IV | I | V7" to "I | VI7 | ii V7 | I",
        ),
        b = listOf(
            "IV | I | II7 | V7" to "IV | I/5 VI7 | ii V7 | I",
            "vi | III7 | vi | V7" to "IV | I/5 VI7 | II7 V7 | I",
        ),
        outro = listOf("IV | I/5 VI7 | II7 V7 | I"),
    )

    val MARCH_MINOR = book(
        a = listOf("i | i | iv | V7" to "iv | i | V7 | i", "i | V7/5 | i | V7" to "iv | i/5 | V7 | i"),
        b = listOf("bIII | bVII7 | bIII | V7" to "iv | i/5 | iiø V7 | i", "iv | bVII7 | bIII | V7" to "bVI | iv | V7 | i"),
        outro = listOf("iv | i/5 | V7 | i"),
    )

    val ROCK_MIXO = book(
        a = listOf(
            "I | bVII | IV | V" to "I | bVII | IV bVII | I",
            "I | IV | I | bVII" to "I | IV | V | I",
        ),
        b = listOf(
            "IV | I | IV | V" to "vi | IV | V | I",
            "vi | IV | ii | V" to "vi | IV | bVII V | I",
        ),
        outro = listOf("IV | vi | V | I", "bVII | IV | V | I"),
    )

    val ROCK_MINOR = book(
        a = listOf(
            "i | bVI | iv | V" to "i | bVI | bVII | i",
            "i | bIII | iv | bVII" to "i | bIII | iv V | i",
        ),
        b = listOf(
            "bVI | bIII | iv | bVII" to "bVI | iv | bVII V | i",
            "bIII | bVII | bVI | V" to "bIII | iv | V | i",
        ),
        outro = listOf("bVI | iv | bVII | i", "iv | bVI | V | i"),
    )

    val REGGAE_MAJOR = book(
        a = listOf(
            "I | IV | I | V" to "I | IV | V | I",
            "I | vi | IV | V" to "I | vi | ii V | I",
            "I | V | vi | bVII" to "IV | I | V | I",
        ),
        b = listOf("vi | iii | IV | V" to "vi | IV | V | I", "IV | iii | ii | V" to "IV | iii | ii V | I"),
        outro = listOf("IV | iii | V | I"),
    )

    val REGGAE_MINOR = book(
        a = listOf("i7 | iv7 | i7 | v7" to "i7 | iv7 | v7 | i7", "i7 | bVII | bVI | v7" to "i7 | iv7 | bVII | i7"),
        b = listOf("bVImaj7 | bIII | iv7 | bVII" to "bVImaj7 | iv7 | v7 | i7", "iv7 | bIII | bVImaj7 | v7" to "iv7 | bVImaj7 | bVII | i7"),
        outro = listOf("bVImaj7 | iv7 | v7 | i7"),
    )

    val LOFI_MAJOR = book(
        a = listOf(
            "Imaj9 | vi9 | ii9 | V9" to "Imaj9 | vi9 | ii9 V9 | Imaj9",
            "Imaj7 | iii7 | IVmaj9 | V7sus4" to "vi7 | iii7 | ii9 V7b9 | Imaj9",
        ),
        b = listOf(
            "IVmaj9 | iii7 | ii9 | V9" to "IVmaj9 | iv6 | V7sus4 | Imaj9",
            "ii9 | iii7 | vi9 | V7sus4" to "IVmaj9 | iii7 VI7b9 | ii9 V9 | Imaj9",
        ),
        outro = listOf("IVmaj9 | iv6 | V7sus4 | Imaj9"),
    )

    val LOFI_MINOR = book(
        a = listOf(
            "i9 | iv9 | bVImaj7 | V7b9" to "i9 | iv9 | bVImaj7 V7b9 | i9",
            "i9 | bVImaj7 | iv9 | bVII9" to "i9 | bVImaj7 | iv9 V7 | i9",
        ),
        b = listOf(
            "bVImaj7 | bIIImaj7 | iv9 | bVII9" to "bVImaj7 | iv9 | iiø V7b9 | i9",
            "iv9 | bVII9 | bIIImaj7 | V7b9" to "iv9 | bVImaj7 | bVII9 | i9",
        ),
        outro = listOf("bVImaj7 | iv9 | V7b9 | i9"),
    )

    val CLUB_MINOR = book(
        a = listOf(
            "i7 | bVImaj7 | bIII | bVII" to "i7 | bVImaj7 | iv7 v7 | i7",
            "i7 | iv7 | bVImaj7 | v7" to "i7 | iv7 | bVII | i7",
        ),
        b = listOf(
            "bVImaj7 | bVII | iv7 | v7" to "bVImaj7 | bIII | bVII | i7",
            "iv7 | bVImaj7 | bIII | bVII" to "iv7 | bVImaj7 | v7 | i7",
        ),
        outro = listOf("bVImaj7 | iv7 | bVII | i7"),
    )

    val CLUB_MAJOR = book(
        a = listOf("I | vi7 | IV | V" to "I | vi7 | ii7 V | I", "I | iii7 | IVmaj7 | V" to "vi7 | iii7 | V | I"),
        b = listOf("IVmaj7 | iii7 | vi7 | V" to "IVmaj7 | vi7 | V | I", "vi7 | IV | ii7 | V" to "vi7 | IV | V | I"),
        outro = listOf("IVmaj7 | vi7 | V | I"),
    )

    val TRAP_MINOR = book(
        a = listOf("i | bVI | i | V" to "i | bVI | V | i", "i | iv | bVI | V" to "i | iv | V | i"),
        b = listOf("bVI | bVII | iv | V" to "bVI | bVII | V | i", "iv | bIII | bVI | V" to "iv | bVI | V | i"),
        outro = listOf("bVI | iv | V | i"),
    )

    val TRAP_PHRYGIAN = book(
        a = listOf("i | bII | i | bII" to "i | bVI | bII | i", "i | iv | bVI | bII" to "i | iv | bII | i"),
        b = listOf("bVI | iv | bIII | bII" to "bVI | iv | bII | i", "iv | bVI | iv | bII" to "bIII | iv | bII | i"),
        outro = listOf("bVI | iv | bII | i"),
    )

    val EPIC_MINOR = book(
        a = listOf(
            "i | bVI | bIII | bVII" to "i | bVI | iv V | i",
            "i | bIII | iv | V" to "i | bIII | bVI V | i",
        ),
        b = listOf(
            "bVI | bVII | bIII | V" to "bVI | iv | V | i",
            "iv | bVI | bIII | bVII" to "iv | bVI | bVII | i",
        ),
        outro = listOf("bVI | iv | V | i", "iv | bVI | bVII | i"),
    )

    val EPIC_MAJOR = book(
        a = listOf("I | bVII | IV | V" to "I | bVII | IV V | I", "I | vi | IV | V" to "I | iii | IV V | I"),
        b = listOf("vi | IV | I | V" to "bVI | IV | bVII | I", "IV | vi | ii | V" to "bVI | iv | bVII | I"),
        outro = listOf("bVI | IV | bVII | I", "IV | ii | V | I"),
    )

    val SUSPENSE_MINOR = book(
        a = listOf("i | iiø/7 | i | V7b9" to "i | bVI | V7 | i", "i | iv/1 | vii°7 | V7" to "i | iv | V7b9 | i"),
        b = listOf("bVI | iv | iiø | V7b9" to "bVI | iv | V7 | i", "iv | bII | iiø | V7" to "iv | bVI | V7b9 | i"),
        outro = listOf("bVI | iiø | V7b9 | i"),
    )

    val CHIP_MINOR = book(
        a = listOf("i | bVII | bVI | V" to "i | bVII | bVI V | i", "i | bVI | bVII | V" to "i | bVI | bVII | i"),
        b = listOf("bIII | bVII | iv | V" to "bVI | bVII | V | i", "bVI | bIII | iv | bVII" to "bVI | iv | V | i"),
        outro = listOf("bVI | iv | V | i", "iv | bVI | bVII | i"),
    )

    val AMBIENT_LYDIAN = book(
        a = listOf("Imaj9 | II/1 | Imaj9 | V" to "Imaj9 | II/1 | Vsus4 | Imaj9", "Imaj7 | vi9 | II | V" to "Imaj7 | iii7 | V | Imaj9"),
        b = listOf("vi9 | iii7 | II | Vsus4" to "vi9 | II | V | Imaj9", "iii7 | vi9 | Imaj7 | V" to "vi9 | iii7 | Vsus4 | Imaj9"),
        outro = listOf("vi9 | II | Vsus4 | Imaj9"),
    )

    val AMBIENT_MAJOR = book(
        a = listOf(
            "Imaj9 | IVmaj7 | Imaj9 | V7sus4" to "Imaj9 | IVmaj7 | V7sus4 | Imaj9",
            "Isus2 | vi7 | IVmaj9 | Vsus4" to "Isus2 | iii7 | Vsus4 | Imaj9",
        ),
        b = listOf(
            "vi9 | iii7 | IVmaj7 | V7sus4" to "vi9 | IVmaj7 | Vsus4 | Imaj9",
            "IVmaj9 | vi7 | ii9 | Vsus4" to "IVmaj9 | iii7 | V7sus4 | Imaj9",
        ),
        outro = listOf("IVmaj9 | vi7 | V7sus4 | Imaj9"),
    )

    val AMBIENT_DORIAN = book(
        a = listOf("i9 | IV/1 | i9 | v7" to "i9 | IV/1 | bVII | i9", "i9 | bIIImaj7 | IV | bVII" to "i9 | bIIImaj7 | v7 | i9"),
        b = listOf("bIIImaj7 | IV | i9 | bVII" to "bIIImaj7 | IV | v7 | i9", "IV | bIIImaj7 | IV | v7" to "bIIImaj7 | IV | bVII | i9"),
        outro = listOf("bIIImaj7 | IV | bVII | i9"),
    )

    /** Só fundamentais que, em Mi e Fá, ficam entre 41 e 65 Hz. */
    val BOOM_MINOR = book(
        a = listOf("i | iv | i | V" to "i | iv | V | i", "i | bIII | iv | V" to "i | bIII | V | i"),
        b = listOf("bIII | iv | bIII | V" to "iv | bIII | V | i", "iv | i | bIII | V" to "iv | iv | V | i"),
        outro = listOf("iv | bIII | V | i"),
    )

    val BOOM_PHRYGIAN = book(
        a = listOf("i | bII | i | bII" to "i | iv | bII | i"),
        b = listOf("iv | bIII | iv | bII" to "bIII | iv | bII | i"),
        outro = listOf("iv | bIII | bII | i"),
    )

    val BOOM_MAJOR = book(
        a = listOf("I | IV | I | V" to "I | IV | V | I", "I | iii | IV | V" to "I | IV | V | I"),
        b = listOf("IV | iii | IV | V" to "IV | iii | V | I", "iii | IV | I/3 | V" to "IV | IV | V | I"),
        outro = listOf("IV | iii | V | I"),
    )
}
