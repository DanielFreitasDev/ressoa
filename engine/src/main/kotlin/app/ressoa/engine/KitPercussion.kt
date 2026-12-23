package app.ressoa.engine

import app.ressoa.theory.Drum

/** A percussão de mão que os conjuntos dividem: a de máquina, com as frequências da 808, e a de pele, madeira e metal. */
internal object KitPercussion {
    /** Alturas da 808: congas em 185, 250 e 400 Hz, e cowbell em 540 e 800 Hz. */
    val machine: Map<Drum, SynthPiece> by lazy {
        mapOf(
            Drum.TAMBOURINE to piece(gain = 11.2f, pan = -0.3f, patch = jingles(0.16f)),
            Drum.COWBELL to piece(gain = 8.9f, pan = 0.2f, patch = squareBell(0.38f, 540f, 800f, cut = 900f)),
            Drum.CONGA_MUTE to piece(gain = 9.7f, hz = 400f, pan = -0.25f, patch = drum(0.14f, bend = 3f, bendTime = 0.008f, skin = 0.3f)),
            Drum.CONGA_OPEN to piece(gain = 9.3f, hz = 250f, pan = -0.25f, patch = drum(0.38f, bend = 2f, bendTime = 0.01f, skin = 0.15f)),
            Drum.CONGA_LOW to piece(gain = 8.6f, hz = 185f, pan = -0.15f, patch = drum(0.45f, bend = 2f, bendTime = 0.012f, skin = 0.15f)),
            Drum.AGOGO_HIGH to piece(gain = 7.2f, pan = 0.3f, patch = squareBell(0.3f, 1_190f, 1_775f, cut = 1_400f)),
            Drum.AGOGO_LOW to piece(gain = 7.5f, pan = 0.3f, patch = squareBell(0.34f, 890f, 1_330f, cut = 1_100f)),
            Drum.SHAKER to piece(gain = 10.6f, pan = 0.3f, patch = shaker(0.012f, 0.09f)),
            Drum.GUIRO to piece(gain = 7.3f, pan = 0.3f, patch = scrape(0.13f, cut = 2_600f)),
            Drum.CLAVES to piece(gain = 4.9f, hz = 1_850f, pan = -0.3f, patch = drum(0.09f, bend = 0f, bendTime = 0.01f, skin = 0.1f)),
            Drum.WOODBLOCK to piece(gain = 9.4f, hz = 880f, pan = 0.25f, patch = wood(0.12f, second = 1.72f)),
            Drum.CUICA_LOW to piece(gain = 5f, hz = 380f, pan = -0.2f, patch = cuica(0.26f, slide = -5f)),
            Drum.CUICA_HIGH to piece(gain = 2.3f, hz = 690f, pan = -0.2f, patch = cuica(0.2f, slide = 6f)),
            Drum.TRIANGLE_MUTE to piece(gain = 4.2f, pan = 0.35f, choke = TRIANGLES, patch = triangle(0.17f)),
            Drum.TRIANGLE_OPEN to piece(gain = -0.7f, pan = 0.35f, choke = TRIANGLES, patch = triangle(1.3f)),
            Drum.SURDO_MUTE to piece(gain = 10.3f, hz = 82f, patch = drum(0.2f, bend = 4f, bendTime = 0.012f, skin = 0.4f)),
            Drum.SURDO to piece(gain = 9.9f, hz = 62f, patch = drum(0.85f, bend = 5f, bendTime = 0.018f, skin = 0.3f)),
            Drum.TAMBORIM to piece(gain = 8.4f, hz = 640f, pan = 0.2f, patch = drum(0.1f, bend = 4f, bendTime = 0.006f, skin = 0.9f)),
        )
    }

    val hands: Map<Drum, SynthPiece> by lazy {
        mapOf(
            Drum.TAMBOURINE to piece(gain = 10f, pan = -0.3f, patch = jingles(0.22f, cut = 7_800f)),
            Drum.COWBELL to piece(gain = 12f, hz = 560f, pan = 0.2f, patch = bell(0.26f, bright = 0.8f)),
            Drum.CONGA_MUTE to piece(gain = 12f, hz = 345f, pan = -0.25f, patch = skin(0.13f, slap = 1.2f, slapCut = 1_900f)),
            Drum.CONGA_OPEN to piece(
                gain = 10.2f, hz = 235f, pan = -0.25f,
                patch = skin(0.42f, slap = 0.5f, slapCut = 1_300f, ring = 0.6f),
            ),
            Drum.CONGA_LOW to piece(gain = 9.4f, hz = 165f, pan = -0.15f, patch = skin(0.5f, slap = 0.5f, slapCut = 1_000f, ring = 0.6f)),
            Drum.AGOGO_HIGH to piece(gain = 8.6f, hz = 1_180f, pan = 0.3f, patch = bell(0.42f, bright = 0.6f)),
            Drum.AGOGO_LOW to piece(gain = 8.8f, hz = 885f, pan = 0.3f, patch = bell(0.48f, bright = 0.7f)),
            Drum.SHAKER to piece(gain = 9.4f, pan = 0.3f, patch = shaker(0.022f, 0.1f, cut = 6_600f)),
            Drum.GUIRO to piece(gain = 6.8f, pan = 0.3f, patch = scrape(0.17f, cut = 2_200f)),
            Drum.CLAVES to piece(gain = 6.8f, hz = 1_720f, pan = -0.3f, patch = wood(0.13f, second = 3.1f, click = 0.15f)),
            Drum.WOODBLOCK to piece(gain = 9.1f, hz = 790f, pan = 0.25f, patch = wood(0.14f, second = 2.05f)),
            Drum.CUICA_LOW to piece(gain = 5.2f, hz = 350f, pan = -0.2f, patch = cuica(0.3f, slide = -5f)),
            Drum.CUICA_HIGH to piece(gain = 2.6f, hz = 640f, pan = -0.2f, patch = cuica(0.24f, slide = 7f)),
            Drum.TRIANGLE_MUTE to piece(gain = 4f, pan = 0.35f, choke = TRIANGLES, patch = triangle(0.18f)),
            Drum.TRIANGLE_OPEN to piece(gain = -1.5f, pan = 0.35f, choke = TRIANGLES, patch = triangle(1.6f)),
            Drum.SURDO_MUTE to piece(gain = 12.6f, hz = 78f, patch = skin(0.2f, slap = 0.5f, slapCut = 500f, bend = 2f, ring = 0.7f)),
            Drum.SURDO to piece(gain = 10.8f, hz = 58f, patch = skin(0.95f, slap = 0.4f, slapCut = 400f, bend = 2f, ring = 0.5f)),
            Drum.TAMBORIM to piece(gain = 10.7f, hz = 560f, pan = 0.2f, patch = skin(0.11f, slap = 1.4f, slapCut = 2_400f, bend = 1f)),
        )
    }

    /** Pratos e chimbais para as baterias gravadas que não os têm. */
    val plates: Map<Drum, SynthPiece> by lazy {
        mapOf(
            Drum.HAT_CLOSED to piece(gain = 7.6f, pan = 0.15f, choke = HATS, patch = metal(0.09f, cut = 6_800f, air = 0.7f, hz = 317f)),
            Drum.HAT_PEDAL to piece(gain = 5.6f, pan = 0.15f, choke = HATS, patch = metal(0.06f, cut = 5_600f, air = 0.8f, hz = 317f)),
            Drum.HAT_OPEN to piece(gain = 6.9f, pan = 0.15f, choke = HATS, patch = metal(0.55f, cut = 6_200f, air = 0.7f, hz = 317f)),
            Drum.CRASH to piece(gain = 7.1f, pan = -0.2f, patch = cymbal(2.2f, cut = 2_600f, air = 0.8f, hz = 347f)),
            Drum.RIDE to piece(
                gain = 10.7f, pan = 0.25f,
                patch = cymbal(1.3f, cut = 4_600f, air = 0.3f, hz = 419f, dark = 8_000f, width = 0f),
            ),
        )
    }
}
