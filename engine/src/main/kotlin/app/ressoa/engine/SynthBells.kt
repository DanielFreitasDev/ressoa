package app.ressoa.engine

/** Sinos e lâminas: cada um com os parciais do objeto de verdade, que não são múltiplos inteiros da nota. */
internal object SynthBells {
    /** Sino de torre, pelos nomes dos sineiros: bordão, prima, terça menor, quinta, nominal, décima, duodécima e oitava do nominal. */
    private val bell = patch {
        osc(0) { level = 0.13f; semis = 29.3f; decay = 0.55f; sustain = 0f; velocity = 1f }
        osc(1) { level = 0.1f; semis = 33.16f; decay = 0.4f; sustain = 0f; velocity = 1f }
        osc(2) { level = 0.08f; semis = 36.45f; decay = 0.25f; sustain = 0f; velocity = 1f }
        modal {
            level = 1f; velocity = 0.7f; key = 0.55f
            partial(0.5f, 0.26f, 9f)
            partial(1f, 0.8f, 6f)
            partial(1.183f, 0.42f, 4.2f)
            partial(1.506f, 0.16f, 2.6f)
            partial(2f, 0.62f, 3f)
            partial(2.514f, 0.22f, 1.5f)
            partial(3.011f, 0.24f, 1.2f)
            partial(4.166f, 0.2f, 0.8f)
        }
        amp { attack = 0.001f; decay = 12f; sustain = 0f; release = 0.9f; curve = 0f }
        reverb = 0.12f
        gain = 1.8f
    }

    /** Taça batida: a borda dobra em 2, 3, 4, 5 e 6 ondas. O par quase igual é a taça que não é redonda, e bate devagar. */
    private val glass = patch {
        osc(0) { level = 0f }
        modal {
            level = 1f; velocity = 0.8f; key = 0.5f
            partial(1f, 0.8f, 3.4f)
            partial(1.0035f, 0.3f, 3f)
            partial(2.32f, 0.5f, 2.6f)
            partial(4.25f, 0.32f, 1.9f)
            partial(6.63f, 0.18f, 1.2f)
            partial(9.38f, 0.1f, 0.7f)
        }
        amp { attack = 0.004f; decay = 8f; sustain = 0f; release = 0.6f; curve = 0f }
        reverb = 0.18f
        gain = 3.5f
    }

    /** Lâmina de madeira escavada por baixo, que afina o segundo modo em duas oitavas; o terceiro fica perto de 9,2. */
    private val mallet = patch {
        osc(0) { wave = OscWave.WHITE_NOISE; level = 0.5f; decay = 0.014f; sustain = 0f; velocity = 0.8f }
        modal {
            level = 1f; route = SourceRoute.DIRECT; velocity = 1f; key = 0.7f
            partial(1f, 1f, 1.3f)
            partial(3.98f, 0.3f, 0.32f)
            partial(9.2f, 0.16f, 0.09f)
        }
        filter(0) { kind = VoiceFilter.LOW_PASS; cut = 1_100f; key = 0.5f }
        amp { attack = 0.0005f; decay = 3f; sustain = 0f; release = 0.25f; curve = 0f }
        gain = 8.2f
    }

    /**
     * Tambor de aço: a oitava e a duodécima são afinadas a martelo e crescem depois do golpe, alimentadas pela fundamental. É esse
     * desabrochar que o distingue de um sino.
     */
    private val steelPan = patch {
        osc(0) { level = 0.9f; fixedPhase(); decay = 1.1f; sustain = 0f }
        osc(1) { semis = 12.03f; level = 0.75f; fixedPhase(); attack = 0.035f; decay = 0.8f; sustain = 0f; velocity = 0.5f }
        osc(2) { semis = 19.05f; level = 0.36f; fixedPhase(); attack = 0.022f; decay = 0.45f; sustain = 0f; velocity = 0.8f }
        osc(3) { semis = 24.2f; level = 0.24f; fixedPhase(); attack = 0.012f; decay = 0.3f; sustain = 0f; velocity = 1f }
        modal {
            level = 0.5f; velocity = 1f; key = 0.5f
            partial(5.19f, 0.5f, 0.16f)
            partial(6.83f, 0.4f, 0.12f)
            partial(8.7f, 0.25f, 0.08f)
        }
        drop(0.5f, 0.02f)
        amp { attack = 0.002f; decay = 3f; sustain = 0f; release = 0.2f; curve = 0f }
        reverb = 0.08f
        gain = 4.1f
    }

    /** Dente de metal preso em uma ponta (modos em 1, 6,27 e 17,55), com o tique da lingueta que o puxa. */
    private val toyBox = patch {
        osc(0) { wave = OscWave.WHITE_NOISE; level = 0.7f; decay = 0.006f; sustain = 0f; velocity = 0.6f }
        modal {
            level = 1f; route = SourceRoute.DIRECT; velocity = 0.6f; key = 0.4f
            partial(1f, 1f, 3.6f)
            partial(2.003f, 0.1f, 1.8f)
            partial(3.01f, 0.05f, 1.2f)
            partial(6.27f, 0.28f, 0.7f)
            partial(17.55f, 0.06f, 0.12f)
        }
        filter(0) { kind = VoiceFilter.BAND_PASS; cut = 4_200f; res = 0.15f }
        amp { attack = 0.0005f; decay = 10f; sustain = 0f; release = 1.2f; curve = 0f }
        reverb = 0.08f
        gain = 3.8f
    }

    val all = mapOf("bell" to bell, "glass" to glass, "mallet" to mallet, "steel-pan" to steelPan, "toy-box" to toyBox)
}
