package app.ressoa.engine

import app.ressoa.theory.Role
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Limites da caixa em uso: abaixo de [lowHz] e acima de [highHz] o motor reduz o volume sozinho. */
data class SpeakerGuard(val enabled: Boolean = true, val lowHz: Double = 0.0, val highHz: Double = 12_000.0) {
    fun reduces(hz: Double): Boolean = enabled && ((lowHz > 0 && hz < lowHz) || (highHz > 0 && hz > highHz))
}

/** Coloca em um canal, com [AudioEngine.setInstrument], o som que uma faixa pede. [SongPlayer.load] chama uma vez por faixa. */
fun interface InstrumentBank {
    fun assign(engine: AudioEngine, channel: Int, role: Role, timbre: String)

    companion object {
        /** Nenhum som: as notas ficam mudas. */
        val NONE = InstrumentBank { _, _, _, _ -> }
    }
}

/**
 * O motor visto pelo app. As chamadas só enfileiram comandos e voltam na hora: podem vir da thread da interface.
 * Quem puxa o som é a saída de áudio do celular ou, nos testes e na exportação, [render].
 */
class AudioEngine(internal val bank: InstrumentBank = InstrumentBank.NONE) : AutoCloseable {
    /** Endereço do motor nativo, para a saída de áudio se ligar a ele. */
    val handle: Long = NativeEngine.create()

    val song = SongPlayer(this)
    val live = LiveNotes(this)

    private val _tone = MutableStateFlow(ToneSettings())
    val tone: StateFlow<ToneSettings> = _tone.asStateFlow()

    private val _tonePlaying = MutableStateFlow(false)
    val tonePlaying: StateFlow<Boolean> = _tonePlaying.asStateFlow()

    private val layers = ToneLayers(this)

    /** Uma brincadeira está no lugar das ondas de [tone]. */
    private var scene = false

    private var guard = SpeakerGuard()

    init {
        setGuard(guard)
    }

    val frames: Long get() = NativeEngine.frames(handle)
    val toneHz: Double get() = NativeEngine.toneHz(handle)
    val limiterGain: Float get() = NativeEngine.limiterGain(handle)

    /** Mais de um segundo sem nenhum som: a saída pode ser desligada para poupar bateria. */
    val idle: Boolean get() = NativeEngine.idle(handle)

    internal fun send(type: Int, a: Int = 0, b: Int = 0, c: Int = 0, x: Double = 0.0, y: Double = 0.0) =
        NativeEngine.command(handle, type, a, b, c, x, y)

    /**
     * Aplica só o que mudou, sempre com passagem suave. Com o som parado, nada vai para o motor: a saída pode estar fechada, e quem
     * gira um controle por muito tempo encheria a fila de comandos. Os ajustes seguem inteiros no próximo [playTone].
     */
    fun setTone(settings: ToneSettings) {
        _tone.value = settings
        scene = false
        if (_tonePlaying.value) layers.place(settings)
    }

    fun updateTone(change: (ToneSettings) -> ToneSettings) = setTone(change(_tone.value))

    fun playTone(on: Boolean) {
        if (on && !scene) layers.place(_tone.value)
        _tonePlaying.value = on
        send(Cmd.TONE_PLAY, if (on) 1 else 0)
    }

    /** Ganho geral da área Frequência, de 0 a 1. */
    fun setToneLevel(gain: Float) = send(Cmd.TONE_LEVEL, x = gain.toDouble())

    /** Tempo que o som leva para chegar ao volume cheio ao ligar. */
    fun setToneRamp(seconds: Float) = send(Cmd.TONE_RAMP, x = seconds.toDouble())

    /**
     * Carrega uma brincadeira pronta. Cada camada é um mapa de [ToneParam] para valor; o que faltar usa o padrão.
     * Depois dela, [setTone] volta a valer com os ajustes completos.
     */
    fun loadScene(layers: List<Map<Int, Float>>) {
        val params = FloatArray(ToneParam.LAYERS * ToneParam.COUNT)
        val blank = NativeEngine.defaultLayer()
        for (i in 0 until ToneParam.LAYERS) {
            blank.copyInto(params, i * ToneParam.COUNT)
            val layer = layers.getOrNull(i) ?: continue
            params[i * ToneParam.COUNT + ToneParam.ON] = 1f
            layer.forEach { (id, value) -> params[i * ToneParam.COUNT + id] = value }
        }
        NativeEngine.toneScene(handle, params, null)
        this.layers.clear()
        scene = true
    }

    /** Sobe ou desce a brincadeira sem recomeçar: um valor em semitons por camada, como em `Toy.transpose`. */
    fun transposeScene(semitones: List<Float>) {
        if (scene) semitones.forEachIndexed { i, value -> send(Cmd.TONE_PARAM, i, ToneParam.TRANSPOSE, x = value.toDouble()) }
    }

    /** Volta da brincadeira para as ondas do usuário, com uma passagem suave. Sem brincadeira, não faz nada. */
    fun restoreTone() {
        if (scene) setTone(_tone.value)
    }

    fun setGuard(value: SpeakerGuard) {
        guard = value
        send(Cmd.GUARD, if (value.enabled) 1 else 0, x = value.lowHz, y = value.highHz)
    }

    /** Modo infantil: corta acima de 8 kHz e limita o volume a [cap]. */
    fun setKidsMode(on: Boolean, cap: Float = 0.5f) = send(Cmd.KIDS, if (on) 1 else 0, x = cap.toDouble())

    /** Controle de saída: vale para a música, as notas ao vivo e o arquivo do celular. */
    fun setOutput(param: OutputParam, value: Float): Boolean = send(Cmd.OUTPUT_CONTROL, 0, param.ordinal, x = value.toDouble())

    /** Passa a tocar o áudio de [feed], ou solta o atual com nulo. */
    fun attach(feed: PcmFeed?): Boolean {
        hasFile = feed != null
        return feed?.attachTo(handle) ?: NativeEngine.fileAttach(handle, 0)
    }

    /** Um arquivo do celular está ligado ao motor, tocando ou em pausa. */
    @Volatile
    var hasFile = false
        private set

    /** Coloca um instrumento nativo em um canal (0 a 15 da música, 16 a 23 ao vivo). O mesmo pode estar em vários. */
    fun setInstrument(channel: Int, instrument: Long): Boolean = NativeEngine.setInstrument(handle, channel, instrument)

    /** O motor apaga [instrument] quando nenhum canal nem nota o usar mais. Não o use depois disto. */
    fun retireInstrument(instrument: Long): Boolean = NativeEngine.retireInstrument(handle, instrument)

    internal fun loadSong(song: CompiledSong?): Boolean = if (song == null) {
        NativeEngine.songLoad(handle, 0, null, null, null, null, null, null, null, null, null, null, null)
    } else {
        NativeEngine.songLoad(
            handle, song.lengthTicks, song.notes, song.tempoTicks, song.tempoBpm, song.meters, song.sections,
            song.lanes, song.laneTicks, song.laneValues, song.sounds, song.flags, song.master,
        )
    }

    /** A música e o arquivo na amostra [frame]; ver [SongField]. Não aloca: serve para cada quadro do visual. */
    fun songState(frame: Long, out: DoubleArray): Boolean = NativeEngine.songState(handle, frame, out)

    /** Tela apagada: para de guardar o histórico que só o visual usa. */
    fun setEco(on: Boolean) = send(Cmd.ECO, if (on) 1 else 0)

    /** Calcula áudio fora do tempo real. Nunca chame com a saída de áudio ligada ao mesmo motor. */
    fun render(frames: Int): FloatArray = FloatArray(frames * 2).also { NativeEngine.render(handle, it, frames) }

    fun history(endFrame: Long, left: FloatArray?, right: FloatArray?, count: Int) =
        NativeEngine.history(handle, endFrame, left, right, count)

    /** O que soava em [frame]; ver [SNAPSHOT_STRIDE] para a ordem dos valores. Devolve quantos itens vieram. */
    fun snapshot(frame: Long, out: FloatArray): Int = NativeEngine.snapshot(handle, frame, out)

    fun events(reader: EventReader): Int {
        reader.count = NativeEngine.events(handle, reader.cursor, reader.frames, reader.data)
        return reader.count
    }

    override fun close() = NativeEngine.destroy(handle)

    companion object {
        const val SAMPLE_RATE = 48_000

        /** id, canal, forma, Hz, nível, lado, idade. */
        const val SNAPSHOT_STRIDE = 7
        const val SNAPSHOT_MAX = 32

        /** Carrega a biblioteca e o que todos os motores dividem. Chamado cedo, de outra thread, poupa a espera do primeiro. */
        fun warmUp() = NativeEngine.prepare()
    }
}

/** Lê os avisos do motor em ordem. Cada interessado tem o seu, e um não tira o aviso do outro. */
class EventReader {
    internal val cursor = LongArray(1)
    val frames = LongArray(256)
    val data = FloatArray(256 * 6)
    var count = 0
        internal set

    fun type(i: Int): Int = data[i * 6].toInt()
    fun channel(i: Int): Int = data[i * 6 + 1].toInt()
    fun id(i: Int): Int = data[i * 6 + 2].toInt()
    fun a(i: Int): Float = data[i * 6 + 3]
    fun b(i: Int): Float = data[i * 6 + 4]
    fun c(i: Int): Float = data[i * 6 + 5]
}
