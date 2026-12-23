package app.ressoa.engine

import app.ressoa.theory.Drum
import kotlin.math.log2

/*
 * Moldes que os conjuntos de síntese dividem. Fora os pratos, um molde usa só o filtro 0: o filtro 1 fica livre para [tinted]
 * dar a cor de cada conjunto. A saturação leve que quase todos têm encurta o pico, como a fita e a mesa fazem com a bateria.
 */

/** Quanto o volume geral demora mais que os parciais: quem manda na queda de um corpo que vibra são os modos dele. */
private const val OPEN = 1.6f

/** Chimbal aberto, fechado e de pé se calam entre si; o triângulo abafado cala o aberto. */
internal const val HATS = 1
internal const val TRIANGLES = 2

/** [hz] é a altura do golpe, para os osciladores que seguem a nota. */
internal fun piece(patch: Patch, gain: Float, hz: Float = 261.63f, pan: Float = 0f, choke: Int = 0) =
    SynthPiece(patch, gain, pan, choke, note = 69f + semitones(hz / 440f))

/** Quantos semitons há em uma razão entre frequências. */
internal fun semitones(ratio: Float) = 12f * log2(ratio)

/** Semitons que a altura varia de um golpe para o outro. Sem isso, um tambor de onda pura repetido soa como cópia. */
private const val HAND = 0.12f

/** Um golpe que nasce cheio, segura [body] segundos e leva [fall] para cair 60 dB. O corpo dá peso sem subir o pico. */
internal fun hit(fall: Float, body: Float = 0f, build: PatchBuilder.() -> Unit): Patch = patch {
    amp { attack = 0f; hold = body; decay = fall; sustain = 0f; curve = 1f }
    velocity = 0.7f
    // Parado, o LFO sorteado guarda um só valor por nota.
    lfo(1) { shape = LfoShape.STEPS; hz = 0f }
    link(ModSource.LFO1, ModDest.PITCH, HAND)
    build()
}

/** O mesmo para um oscilador só. Com [shape] negativo ele segura o volume e despenca no fim. */
internal fun OscPart.fall(seconds: Float, shape: Float = 1f) {
    decay = seconds
    sustain = 0f
    curve = shape
}

/** O decibel que sobra no pico vira volume. */
internal fun PatchBuilder.warm(db: Float) = drive { kind = DriveKind.TANH; this.db = db }

/** As mesmas peças com outra cor. */
internal fun Map<Drum, SynthPiece>.tinted(change: PatchBuilder.() -> Unit): Map<Drum, SynthPiece> =
    mapValues { (_, p) -> SynthPiece(patch(p.patch, change), p.gain, p.pan, p.choke, p.note) }

/** Tambor de máquina: uma onda que cai [bend] semitons e um sopro de ruído grave, a pele. */
internal fun drum(fall: Float, bend: Float, bendTime: Float, skin: Float = 0.25f, wave: OscWave = OscWave.SINE) = hit(fall, body = 0.012f) {
    osc(0) { this.wave = wave; fixedPhase(); route = SourceRoute.DIRECT }
    osc(1) { this.wave = OscWave.PINK_NOISE; level = skin; velocity = 0.5f; fall(fall * 0.45f) }
    filter(0) { kind = VoiceFilter.LOW_PASS; cut = 1_800f }
    link(ModSource.FORCE, ModDest.CUT0, 1f)
    drop(bend, bendTime)
}

/** Tambor de verdade: os modos de uma pele circular (1; 1,59; 2,14; 2,30; 2,65; 2,92) e o ruído da mão ou da baqueta. */
internal fun skin(fall: Float, slap: Float, slapCut: Float, bend: Float = 1.5f, ring: Float = 1f) = hit(fall * OPEN, body = 0.01f) {
    osc(0) { level = 0.6f; fixedPhase(); route = SourceRoute.DIRECT; fall(fall) }
    osc(1) { wave = OscWave.WHITE_NOISE; level = slap; velocity = 0.6f; fall(0.03f) }
    warm(7f)
    modal {
        level = 0.8f
        route = SourceRoute.DIRECT
        key = 0f
        partial(1f, 0.4f, fall)
        partial(1.59f, 0.45f * ring, fall * 0.55f)
        partial(2.14f, 0.3f * ring, fall * 0.4f)
        partial(2.30f, 0.2f * ring, fall * 0.35f)
        partial(2.65f, 0.16f * ring, fall * 0.25f)
        partial(2.92f, 0.12f * ring, fall * 0.2f)
    }
    filter(0) { kind = VoiceFilter.BAND_PASS; cut = slapCut }
    link(ModSource.FORCE, ModDest.CUT0, 0.8f)
    drop(bend, 0.02f)
}

/**
 * Chimbal de seis quadradas. [air] mistura ruído branco, que tira a nota e dá o "tss" de um prato de verdade. Acima de [top] o
 * chiado cai: os pratos da 909 são gravações que também não passam muito daí.
 */
internal fun metal(fall: Float, cut: Float, air: Float, hz: Float = 205.3f, top: Float = 11_000f) = hit(fall, body = 0.007f) {
    warm(9f)
    osc(0) { wave = OscWave.METAL; this.hz = hz; level = 1f - 0.5f * air }
    osc(1) { wave = OscWave.WHITE_NOISE; level = air }
    filter(0) { kind = VoiceFilter.HIGH_PASS; this.cut = cut }
    filter(1) { kind = VoiceFilter.LOW_PASS; this.cut = top }
    link(ModSource.FORCE, ModDest.CUT0, -0.35f)
}

/** Prato: o ataque é cheio e o agudo morre antes do resto. [width] zero o deixa em um ponto só e com um metal só. */
internal fun cymbal(fall: Float, cut: Float, air: Float, hz: Float, dark: Float = 6_500f, width: Float = 1f) = hit(fall) {
    osc(0) { wave = OscWave.METAL; this.hz = hz; level = 0.8f; spread = 0.5f * width }
    osc(1) { wave = OscWave.WHITE_NOISE; level = air; spread = 0.7f * width; fall(fall * 0.7f) }
    if (width > 0f) osc(2) { wave = OscWave.METAL; this.hz = hz * 1.618f; level = 0.6f; spread = 0.5f * width; fall(fall * 0.5f) }
    filter(0) { kind = VoiceFilter.HIGH_PASS; this.cut = cut }
    filter(1) { kind = VoiceFilter.LOW_PASS; this.cut = dark }
    env { decay = fall * 0.5f; sustain = 0f }
    link(ModSource.ENV, ModDest.CUT1, 1.4f)
}

/** Palma da 808: rajadas de ruído em volta de 1 kHz, a cada 11 ms, e a última com cauda. */
internal fun clap(fall: Float, cut: Float = 1_100f, width: Float = 0f, count: Int = 4, spread: Float = 0.5f) = hit(fall, body = 0.012f) {
    warm(9f)
    osc(0) { wave = OscWave.WHITE_NOISE; this.spread = spread }
    filter(0) { kind = VoiceFilter.BAND_PASS; this.cut = cut; res = width }
    burst(count, gap = 0.011f, decay = 0.0045f)
    link(ModSource.FORCE, ModDest.CUT0, 0.4f)
    reverb = 0.12f
}

/** Duas quadradas em uma razão de sino, como o cowbell da 808. */
internal fun squareBell(fall: Float, low: Float, high: Float, cut: Float) = hit(fall) {
    osc(0) { wave = OscWave.SQUARE; hz = low }
    osc(1) { wave = OscWave.SQUARE; hz = high; level = 0.8f }
    osc(2) { wave = OscWave.SQUARE; hz = high; level = 0.7f; fall(0.05f) }
    filter(0) { kind = VoiceFilter.BAND_PASS; this.cut = cut; res = 0.15f }
}

/** Lâmina de metal batida: parciais desiguais, cada um com a sua queda. */
internal fun bell(fall: Float, bright: Float = 1f) = hit(fall * OPEN, body = 0.01f) {
    warm(4f)
    osc(0) { wave = OscWave.WHITE_NOISE; level = 0.25f; fall(0.012f) }
    modal {
        level = 1f
        key = 0f
        partial(1f, 0.8f, fall)
        partial(1.51f, 0.45f, fall * 0.6f)
        partial(2.74f, 0.2f * bright, fall * 0.35f)
        partial(4.1f, 0.14f * bright, fall * 0.25f)
        partial(5.43f, 0.12f * bright, fall * 0.2f)
        partial(7.2f, 0.08f * bright, fall * 0.15f)
    }
    filter(0) { kind = VoiceFilter.HIGH_PASS; cut = 350f }
}

/** Madeira: dois ou três modos muito curtos. */
internal fun wood(fall: Float, second: Float, click: Float = 0.3f) = hit(fall * OPEN, body = 0.008f) {
    warm(8f)
    osc(0) { wave = OscWave.WHITE_NOISE; level = click; fall(0.008f) }
    modal {
        level = 1f
        key = 0f
        partial(1f, 0.9f, fall)
        partial(second, 0.25f, fall * 0.5f)
        partial(second * 1.83f, 0.08f, fall * 0.3f)
    }
    filter(0) { kind = VoiceFilter.HIGH_PASS; cut = 250f }
}

/** Triângulo: os parciais fortes ficam acima de 5 kHz, onde o ouvido não os recebe como apito. */
internal fun triangle(fall: Float) = hit(fall * OPEN, body = 0.015f) {
    osc(0) { wave = OscWave.WHITE_NOISE; level = 0.24f; fall(0.006f) }
    modal {
        level = 2f
        hz = 1_000f
        key = 0f
        velocity = 0.1f
        partial(1.62f, 0.14f, fall)
        partial(3.31f, 0.08f, fall * 0.8f)
        partial(5.42f, 0.3f, fall)
        partial(5.47f, 0.22f, fall * 0.9f)
        partial(7.18f, 0.3f, fall * 0.75f)
        partial(9.05f, 0.24f, fall * 0.6f)
        partial(11.3f, 0.18f, fall * 0.45f)
        partial(13.9f, 0.12f, fall * 0.35f)
    }
    filter(0) { kind = VoiceFilter.HIGH_PASS; cut = 900f }
}

/** Platinelas: duas batidas quase juntas de ruído agudo e metal. */
internal fun jingles(fall: Float, cut: Float = 8_500f) = hit(fall) {
    warm(6f)
    osc(0) { wave = OscWave.WHITE_NOISE; level = 0.8f; spread = 0.3f }
    osc(1) { wave = OscWave.METAL; hz = 1_370f; level = 0.5f; spread = 0.3f }
    filter(0) { kind = VoiceFilter.BAND_PASS; this.cut = cut; res = 0.2f }
    burst(2, gap = 0.021f, decay = 0.012f)
}

/** Ganzá: grãos que correm e param, com um ataque que não estala. */
internal fun shaker(rise: Float, fall: Float, cut: Float = 7_800f) = hit(fall) {
    warm(6f)
    osc(0) { wave = OscWave.WHITE_NOISE; spread = 0.3f }
    filter(0) { kind = VoiceFilter.BAND_PASS; this.cut = cut; res = 0.15f }
    amp { attack = rise }
    link(ModSource.FORCE, ModDest.CUT0, -0.3f)
}

/** Reco-reco: ruído cortado em dentes, que passam mais depressa no fim da raspada. */
internal fun scrape(length: Float, cut: Float) = hit(0.07f) {
    osc(0) { wave = OscWave.WHITE_NOISE; level = 2f; spread = 0.2f }
    filter(0) { kind = VoiceFilter.BAND_PASS; this.cut = cut; res = 0.12f }
    amp { attack = length * 0.4f; hold = length * 0.6f }
    env { attack = length; decay = 0.1f }
    lfo(0) { shape = LfoShape.RAMP_DOWN; hz = 42f }
    link(ModSource.LFO0, ModDest.GAIN, 1f)
    link(ModSource.ENV, ModDest.RATE0, 0.7f)
    link(ModSource.ENV, ModDest.CUT0, 0.5f)
}

/** Cuíca: a vareta puxa a pele, e a nota sobe ou desce [slide] semitons enquanto geme. */
internal fun cuica(fall: Float, slide: Float) = hit(fall) {
    osc(0) { wave = OscWave.TRIANGLE; level = 1.8f }
    osc(1) { wave = OscWave.SAW; level = 0.35f }
    osc(2) { wave = OscWave.PINK_NOISE; level = 0.25f }
    filter(0) { kind = VoiceFilter.BAND_PASS; cut = 900f; res = 0.1f }
    amp { attack = 0.012f; hold = fall * 0.35f; curve = 0.6f }
    drop(-slide, fall * 0.22f)
}
