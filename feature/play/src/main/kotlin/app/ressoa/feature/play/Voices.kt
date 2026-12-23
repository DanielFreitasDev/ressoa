package app.ressoa.feature.play

import app.ressoa.engine.ModDest
import app.ressoa.engine.ModSource
import app.ressoa.engine.OscWave
import app.ressoa.engine.Patch
import app.ressoa.engine.VoiceFilter
import app.ressoa.engine.patch
import app.ressoa.theory.Scale
import app.ressoa.theory.ScaleKind

/**
 * Os timbres da criança. São de síntese, macios e com pouco agudo: o ouvido dela é mais sensível, e nada aqui pode passar de
 * 8 kHz.
 */
internal object Voices {
    private val happy = Scale(0, ScaleKind.MAJOR_PENTATONIC)

    /** Um som por silhueta: a forma que abre na tela é a da onda que soa. */
    private val round = Voice(pluck(OscWave.SINE, 4_000f), gain = 10f, reverb = 0.16f)
    private fun pointed(gain: Float) = Voice(pluck(OscWave.TRIANGLE, 3_000f), gain, reverb = 0.16f)
    private val square = Voice(pluck(OscWave.SQUARE, 1_100f), gain = 9f, reverb = 0.14f, lowPass = 4_000f)
    private val blade = Voice(pluck(OscWave.SAW, 1_300f), gain = 13f, reverb = 0.14f, lowPass = 4_000f)

    /** O assobio do foguete: chega à nota de baixo para cima. */
    private val whistle = Voice(
        patch {
            osc(0) { wave = OscWave.SINE; attack = 0.05f; decay = 0.4f; sustain = 0f }
            drop(-15f, 0.13f)
            amp { attack = 0.05f; decay = 0.42f; sustain = 0f; release = 0.1f }
            oneShot = true
        },
        gain = 9f, reverb = 0.1f,
    )

    val fireworks = VoiceSet(happy, round, pointed(11f), square, blade, whistle)

    /** Redondo, com cauda presa enquanto o dedo fica, e muito eco. */
    val sea = VoiceSet(
        Scale(2, ScaleKind.MINOR_PENTATONIC),
        Voice(
            patch {
                osc(0) { wave = OscWave.SINE }
                osc(1) { wave = OscWave.SINE; semis = 12f; level = 0.35f; decay = 0.5f; sustain = 0.1f }
                osc(2) { wave = OscWave.SINE; semis = 0f; cents = 7f; level = 0.35f }
                lfo(0) { hz = 4.4f; delay = 0.3f; rise = 0.8f }
                link(ModSource.LFO0, ModDest.PITCH, 0.10f)
                amp { attack = 0.018f; decay = 1.1f; sustain = 0.3f; release = 0.9f }
            },
            gain = 10f, delay = 0.42f, reverb = 0.34f, lowPass = 3_400f,
        ),
    )

    /** Estrela que pinga, planeta que zune e o motor do foguete, que é a nota com um sopro. */
    val space = VoiceSet(
        Scale(9, ScaleKind.MAJOR_PENTATONIC),
        Voice(
            patch {
                osc(0) { wave = OscWave.SINE }
                osc(1) { wave = OscWave.SINE; semis = 19f; level = 0.22f; decay = 0.35f; sustain = 0f }
                osc(2) { wave = OscWave.SINE; semis = 24f; level = 0.14f; decay = 0.2f; sustain = 0f }
                amp { attack = 0.003f; decay = 1.6f; sustain = 0f; release = 0.8f }
            },
            gain = 11.5f, delay = 0.25f, reverb = 0.4f, lowPass = 4_600f,
        ),
        Voice(
            patch {
                osc(0) { wave = OscWave.TRIANGLE; unison = 3; detune = 7f; spread = 0.8f }
                osc(1) { wave = OscWave.SINE; semis = -12f; level = 0.6f }
                filter(0) { kind = VoiceFilter.LOW_PASS24; cut = 900f; key = 0.6f }
                lfo(0) { hz = 1.6f; delay = 0.4f; rise = 1f }
                lfo(1) { hz = 0.7f }
                link(ModSource.LFO0, ModDest.GAIN, 0.4f)
                link(ModSource.LFO1, ModDest.CUT0, 0.7f)
                amp { attack = 0.35f; release = 0.9f }
            },
            gain = 6f, reverb = 0.35f, lowPass = 2_600f,
        ),
        Voice(
            patch {
                osc(0) { wave = OscWave.TRIANGLE }
                osc(1) { wave = OscWave.PINK_NOISE; level = 0.5f; decay = 0.4f; sustain = 0.1f }
                filter(0) { kind = VoiceFilter.LOW_PASS24; cut = 1_100f; key = 0.5f }
                drop(-4f, 0.05f)
                amp { attack = 0.01f; decay = 0.6f; sustain = 0f; release = 0.3f }
            },
            gain = 16f, delay = 0.2f, reverb = 0.25f, lowPass = 3_000f,
        ),
    )

    /** A lâmina de madeira que afina cada bicho: quem dá a voz são as brincadeiras prontas do motor. */
    val animals = VoiceSet(happy, Voice(mallet(), gain = 7f, reverb = 0.12f, lowPass = 4_000f))

    val bubbles = VoiceSet(
        Scale(7, ScaleKind.MAJOR_PENTATONIC),
        Voice(bubble(), gain = 16f, reverb = 0.16f, lowPass = 4_200f),
        // O sopro que enche a bolha.
        Voice(
            patch {
                osc(0) { wave = OscWave.SINE }
                osc(1) { wave = OscWave.PINK_NOISE; level = 0.22f }
                osc(2) { wave = OscWave.TRIANGLE; level = 0.25f }
                filter(0) { kind = VoiceFilter.LOW_PASS; cut = 1_500f; key = 0.5f }
                lfo(0) { hz = 6f }
                link(ModSource.LFO0, ModDest.PITCH, 0.12f)
                amp { attack = 0.06f; release = 0.7f }
            },
            gain = 8f, reverb = 0.2f, lowPass = 3_000f,
        ),
    )

    /**
     * A mesma pele batida no meio e na borda. No meio só acordam os modos redondos (0,1), (0,2) e (0,3); na borda, os de um a
     * quatro diâmetros, que soam mais finos e mais tempo. As razões são as dos zeros das funções de Bessel.
     */
    val drums = VoiceSet(
        happy,
        Voice(skin(brush = 0.35f, 0 to 0.42f, 3 to 0.13f, 8 to 0.06f), gain = 9f, reverb = 0.1f, lowPass = 3_600f),
        Voice(skin(brush = 0.8f, 1 to 0.34f, 2 to 0.42f, 4 to 0.36f, 6 to 0.3f, base = 0.22f), gain = 12f, reverb = 0.14f,
            lowPass = 4_400f),
    )

    /** Os três jogos usam os sons das formas: quem já conhece os fogos reconhece aqui. */
    private val chime = Voice(mallet(), gain = 14f, reverb = 0.14f, lowPass = 4_000f)
    val games = VoiceSet(happy, round, pointed(11f), square, blade, chime)

    /** Aqui o jogo repete a pergunta e a voz do bicho soa por cima dela, então precisa de mais força. */
    val highLow = VoiceSet(happy, round, pointed(15f), square, blade, chime)

    private fun pluck(shape: OscWave, cut: Float): Patch = patch {
        osc(0) { wave = shape }
        osc(1) { wave = OscWave.SINE; level = 0.3f }
        osc(2) { wave = OscWave.SINE; semis = 12f; level = 0.2f; decay = 0.3f; sustain = 0f }
        filter(0) { kind = VoiceFilter.LOW_PASS24; this.cut = cut; key = 0.4f }
        env { decay = 0.25f; sustain = 0f }
        link(ModSource.ENV, ModDest.CUT0, 0.8f)
        amp { attack = 0.005f; decay = 1.3f; sustain = 0f; release = 0.6f; curve = 0.5f }
    }

    /** Uma bolha de ar na água: a nota chega de baixo em poucos centésimos, porque a bolha encolhe ao se fechar. */
    private fun bubble(): Patch = patch {
        osc(0) { wave = OscWave.SINE }
        osc(1) { wave = OscWave.SINE; semis = 12f; level = 0.15f }
        drop(-9f, 0.028f)
        amp { attack = 0.004f; decay = 0.38f; sustain = 0f; release = 0.16f; curve = 0.4f }
        oneShot = true
    }

    private fun mallet(): Patch = patch {
        osc(0) { level = 0f }
        modal {
            level = 1f; velocity = 0.6f; key = 0.5f
            partial(1f, 1f, 1.2f)
            partial(3.98f, 0.22f, 0.3f)
        }
        amp { attack = 0.002f; decay = 2.5f; sustain = 0f; release = 0.5f; curve = 0f }
        gain = 5f
    }

    /** [modes] são números de [DrumMode] e o tempo, em segundos, que cada um soa. [brush] é o estalo do dedo na pele. */
    private fun skin(brush: Float, vararg modes: Pair<Int, Float>, base: Float = 1f): Patch = patch {
        osc(0) { wave = OscWave.PINK_NOISE; level = brush; decay = 0.02f; sustain = 0f; velocity = 0.8f }
        modal {
            level = 1f; velocity = 0.5f; key = 0.4f
            partial(1f, base, 0.55f)
            modes.filter { it.first != 0 }.forEachIndexed { i, (mode, seconds) ->
                partial(DrumMode.all[mode].ratio, 0.8f / (i + 1.3f), seconds * 1.3f)
            }
        }
        filter(0) { kind = VoiceFilter.LOW_PASS; cut = 2_200f; key = 0.3f }
        drop(2.5f, 0.012f)
        amp { attack = 0.001f; decay = 1.6f; sustain = 0f; release = 0.5f; curve = 0f }
        oneShot = true
        gain = 5f
    }
}
