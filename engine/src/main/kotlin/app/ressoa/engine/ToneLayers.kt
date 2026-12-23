package app.ressoa.engine

/** As ondas da pessoa nas camadas do motor: guarda o que ele já recebeu e manda só a diferença, que entra com passagem suave. */
internal class ToneLayers(private val engine: AudioEngine) {
    private val wanted = FloatArray(ToneParam.LAYERS * ToneParam.COUNT)
    private val sent = FloatArray(wanted.size)
    private val drawings = arrayOfNulls<List<Float>>(ToneParam.LAYERS)
    private var sweep: Motion.Sweep? = null

    /** Falso enquanto as camadas têm outra coisa: o motor acabou de nascer ou carregou uma brincadeira. */
    private var placed = false

    init {
        val blank = NativeEngine.defaultLayer()
        repeat(ToneParam.LAYERS) { blank.copyInto(wanted, it * ToneParam.COUNT) }
    }

    /** Outra coisa ocupou as camadas: da próxima vez, as ondas vão inteiras. */
    fun clear() {
        placed = false
    }

    fun place(settings: ToneSettings) {
        for (i in 0 until ToneSettings.MAX_VOICES) describe(i, settings)
        if (placed) sendChanges(settings) else sendAll(settings)
    }

    private fun describe(layer: Int, settings: ToneSettings) {
        fun put(id: Int, value: Float) {
            wanted[layer * ToneParam.COUNT + id] = value
        }
        val voice = settings.voices.getOrNull(layer)
        put(ToneParam.ON, if (voice?.on == true) 1f else 0f)
        // Da onda que saiu, o resto fica como estava: ela some na altura em que soava.
        if (voice == null) return
        put(ToneParam.WAVE, voice.wave.ordinal.toFloat())
        put(ToneParam.FREQ, voice.hz.toFloat())
        put(ToneParam.GAIN, voice.gain)
        put(ToneParam.PAN, voice.pan)
        put(ToneParam.WIDTH, voice.width)

        val motion = settings.motion
        motion.sweep?.let {
            // Todas varrem juntas, guardando a distância musical até a principal.
            val ratio = voice.hz / settings.main.hz
            put(ToneParam.SWEEP_FROM, (it.fromHz * ratio).toFloat())
            put(ToneParam.SWEEP_TO, (it.toHz * ratio).toFloat())
            put(ToneParam.SWEEP_TIME, it.seconds)
        }
        put(ToneParam.SWEEP_MODE, motion.sweep?.let { it.mode.ordinal + 1f } ?: 0f)
        motion.pulse?.let { put(ToneParam.TREM_RATE, it.rate) }
        put(ToneParam.TREM_DEPTH, motion.pulse?.depth ?: 0f)
        motion.vibrato?.let { put(ToneParam.VIB_RATE, it.rate) }
        put(ToneParam.VIB_DEPTH, motion.vibrato?.semitones ?: 0f)
        put(ToneParam.VIB2_SHAPE, LfoShape.TRIANGLE.ordinal.toFloat())
        motion.swing?.let { put(ToneParam.VIB2_RATE, 1f / it.seconds.coerceAtLeast(0.05f)) }
        put(ToneParam.VIB2_DEPTH, motion.swing?.semitones ?: 0f)
    }

    private fun sendAll(settings: ToneSettings) {
        for (i in drawings.indices) drawings[i] = settings.voices.getOrNull(i)?.drawing
        sweep = settings.motion.sweep
        placed = NativeEngine.toneScene(engine.handle, wanted, Array(drawings.size) { drawings[it]?.toFloatArray() })
        if (placed) wanted.copyInto(sent)
    }

    private fun sendChanges(settings: ToneSettings) {
        // Quem ajusta uma varredura de uma passada só quer ouvi-la outra vez. As que se repetem seguem de onde estão.
        val again = settings.motion.sweep.let { it != sweep && it?.mode == SweepMode.ONCE }
        sweep = settings.motion.sweep
        for (i in 0 until ToneSettings.MAX_VOICES) {
            val drawing = settings.voices.getOrNull(i)?.drawing
            if (drawing != null && drawing != drawings[i] && NativeEngine.toneWave(engine.handle, i, drawing.toFloatArray())) {
                drawings[i] = drawing
            }
            for (id in ORDER) {
                val at = i * ToneParam.COUNT + id
                if (wanted[at] == sent[at] && !(again && id == ToneParam.SWEEP_MODE)) continue
                if (engine.send(Cmd.TONE_PARAM, i, id, x = wanted[at].toDouble())) sent[at] = wanted[at]
            }
        }
    }

    private companion object {
        /**
         * O som pode avançar entre dois pedidos. A varredura começa depois de conhecer os limites dela, e ligar é o último: a onda que
         * entra encontra tudo pronto e acompanha o movimento das que já soam.
         */
        val ORDER = (0 until ToneParam.COUNT).minus(listOf(ToneParam.SWEEP_MODE, ToneParam.ON)) + ToneParam.SWEEP_MODE + ToneParam.ON
    }
}
