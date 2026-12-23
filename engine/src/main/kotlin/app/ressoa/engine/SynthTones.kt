package app.ressoa.engine

/** Tudo o que não é baixo: ondas puras, consoles, teclas, sinos, dedilhados, solos e camadas. */
internal object SynthTones {
    private val sine = patch {
        amp { attack = 0.012f; release = 0.06f }
        gain = 0.0f
    }
    private val triangle = patch(sine) {
        osc(0) { wave = OscWave.TRIANGLE }
        gain = 1.8f
    }
    private val square = patch(sine) {
        osc(0) { wave = OscWave.SQUARE }
        gain = -1.9f
    }
    private val saw = patch(sine) {
        osc(0) { wave = OscWave.SAW }
        gain = 2.7f
    }
    private val pulse = patch(sine) {
        osc(0) { wave = OscWave.PULSE; width = 0.1f }
        gain = 6.9f
    }

    /** Pulso de um quarto, o solo clássico dos consoles, com vibrato só depois que a nota se firma. */
    private val chipLead = patch {
        osc(0) { wave = OscWave.PULSE; width = 0.25f; fixedPhase() }
        lfo(0) { shape = LfoShape.TRIANGLE; hz = 6f; delay = 0.22f; rise = 0.12f }
        link(ModSource.LFO0, ModDest.PITCH, 0.22f)
        amp { attack = 0.002f; decay = 0.12f; sustain = 0.72f; release = 0.015f }
        gain = 4.9f
    }

    /** Nota, quinta e oitava, uma por quadro de 1/30 s. Sem a terça, serve a tom maior e a menor. */
    private val chipArp = patch {
        osc(0) { wave = OscWave.SQUARE; fixedPhase() }
        arp(30f, 7f, 12f)
        amp { attack = 0.002f; decay = 0.4f; sustain = 0.6f; release = 0.015f }
        gain = 1.5f
    }

    val all = mapOf(
        "sine" to sine,
        "triangle" to triangle,
        "square" to square,
        "saw" to saw,
        "pulse" to pulse,
        "chip-lead" to chipLead,
        "chip-arp" to chipArp,
    ) + SynthKeys.all + SynthBells.all + SynthLeads.all + SynthPads.all
}
