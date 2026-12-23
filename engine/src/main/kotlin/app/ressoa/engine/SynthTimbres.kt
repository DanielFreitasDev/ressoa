package app.ressoa.engine

/** Os timbres feitos só de frequências, com os ids de [app.ressoa.theory.Timbres.synthesized]. */
object SynthTimbres {
    /** Toca no lugar de um timbre que não existe mais. */
    val neutral: Patch = patch {
        osc(0) { wave = OscWave.TRIANGLE }
        filter(0) { kind = VoiceFilter.LOW_PASS; cut = 2_400f; key = 0.5f }
        amp { attack = 0.006f; decay = 1.2f; sustain = 0.5f; release = 0.2f }
    }

    val all: Map<String, Patch> = SynthBasses.all + SynthTones.all + SynthEffects.all

    operator fun get(id: String): Patch? = all[id]
}
