package app.ressoa.engine

import app.ressoa.theory.SectionKind
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** O que muda pouco: serve para a tela inteira. A posição vem à parte, em [SongPlayer.position]. */
data class SongState(
    val song: Song? = null,
    /** O que o usuário pediu: muda na hora do toque, antes de o som chegar ao ouvido. */
    val playing: Boolean = false,
    /** O que se ouve agora. */
    val phase: SongPhase = SongPhase.STOPPED,
    /** Índice da seção, ou -1 antes da primeira. */
    val section: Int = -1,
    val sectionKind: SectionKind? = null,
    val bar: Int = 0,
    val speed: Double = 1.0,
    val transpose: Int = 0,
    /** Trecho A–B em tiques, com o fim de fora. */
    val loop: IntRange? = null,
    /** Compassos que se repetem ao vivo; 0 é nenhum. */
    val repeatBars: Int = 0,
    val mutedTracks: Set<Int> = emptySet(),
) {
    /** Falso assim que mandam tocar de novo, mesmo que o motor ainda não tenha começado. */
    val ended: Boolean get() = phase == SongPhase.ENDED && !playing
}

/** Tiques já com suingue, como em [CompiledSong.notes]. Segundos em velocidade normal, como em [TempoMap]. */
data class SongPosition(val tick: Double = 0.0, val seconds: Double = 0.0, val bpm: Double = 0.0)

/**
 * A música do motor: transporte, faixas e efeitos. Os comandos voltam na hora e toda mudança soa sem estalo.
 *
 * O estado só anda quando alguém chama [refresh] ou deixa [follow] rodando, porque só a saída de áudio sabe qual amostra
 * o ouvido está escutando.
 */
class SongPlayer internal constructor(private val engine: AudioEngine) {
    private val _state = MutableStateFlow(SongState())
    val state: StateFlow<SongState> = _state.asStateFlow()

    private val _position = MutableStateFlow(SongPosition())
    val position: StateFlow<SongPosition> = _position.asStateFlow()

    /** Notas, seções e tempos como o motor os toca. Muda depois de [positionSince]: [listen] nunca junta música nova e lugar antigo. */
    @Volatile
    var compiled: CompiledSong? = null
        private set

    private val _owner = MutableStateFlow<Any?>(null)

    /** Quem entregou a música que está no motor. Parada, ela só combina com a tela dele. */
    val owner: StateFlow<Any?> = _owner.asStateFlow()

    private var tempo: TempoMap? = null
    private val heard = DoubleArray(SongField.COUNT)

    // Quantos comandos já foram, e quantos tinham ido no último que mexe na fase ou na posição. A fotografia traz a conta
    // dos já aplicados: enquanto ela for menor, o que se ouve ainda é de antes do toque, e não pode desfazer a tela.
    private var sent = 0
    private var phaseSince = 0

    @Volatile
    private var positionSince = 0

    private fun send(type: Int, a: Int = 0, b: Int = 0, x: Double = 0.0): Boolean = engine.send(type, a, b, x = x).also { if (it) sent++ }

    /**
     * Troca a música, ou tira a atual com nulo. Velocidade e tom continuam; laço, repetição e faixas desligadas, não.
     * Compilar leva alguns milissegundos: em telas, passe [ready] calculado em outra thread. Quem toca várias se apresenta em [owner].
     */
    fun load(
        song: Song?, ready: CompiledSong? = song?.let(SongCompiler::compile), owner: Any? = null,
    ): Boolean = synchronized(this) {
        if (!engine.loadSong(ready)) return false
        _owner.value = owner
        sent++
        phaseSince = sent
        positionSince = sent
        compiled = ready
        tempo = song?.let(::TempoMap)
        // Depois da troca, para o fim da música anterior não mudar de timbre.
        song?.tracks?.forEachIndexed { i, track -> engine.bank.assign(engine, i, track.role, track.timbre) }
        _state.update { SongState(song = song, speed = it.speed, transpose = it.transpose) }
        _position.value = at(0.0)
        true
    }

    /** Toca de onde está; depois do fim, do começo. [countInBars] compassos de contagem soam antes. */
    fun play(countInBars: Int = 0) = phase(playing = true) { send(Cmd.SONG_PLAY, countInBars.coerceIn(0, 4)) }

    fun pause() = phase(playing = false) { send(Cmd.SONG_PAUSE) }

    /** O som some em [fadeSeconds] e a posição volta ao começo. */
    fun stop(fadeSeconds: Double = 0.05) = phase(playing = false) { send(Cmd.SONG_STOP, x = fadeSeconds) }

    fun seek(tick: Double): Unit = synchronized(this) {
        if (compiled == null || !send(Cmd.SONG_SEEK, x = tick)) return
        phaseSince = sent
        positionSince = sent
        _position.value = at(tick)
    }

    fun seekSeconds(seconds: Double) {
        tempo?.let { seek(it.tick(seconds.coerceAtLeast(0.0))) }
    }

    /** De 0,5 a 2, sem mudar o tom. */
    fun setSpeed(speed: Double) = change({ send(Cmd.SONG_SPEED, x = speed) }) { it.copy(speed = speed.coerceIn(0.5, 2.0)) }

    /** De -12 a 12 semitons. A bateria não muda. */
    fun setTranspose(semitones: Int) = change({ send(Cmd.SONG_TRANSPOSE, semitones) }) { it.copy(transpose = semitones.coerceIn(-12, 12)) }

    /** Repete de [fromTick] até antes de [toTick]. */
    fun setLoop(fromTick: Int, toTick: Int) = change({ send(Cmd.SONG_LOOP, fromTick, toTick) }) { it.copy(loop = fromTick until toTick) }

    fun clearLoop() = change({ send(Cmd.SONG_LOOP) }) { it.copy(loop = null) }

    /** Repete o compasso atual e os seguintes, [bars] no total (1, 2 ou 4). Com 0, a volta termina e a música segue. */
    fun repeat(bars: Int) = change({ send(Cmd.SONG_REPEAT, bars) }) { it.copy(repeatBars = bars) }

    /** Na próxima virada de compasso, pula para o próximo drop. */
    fun jumpToDrop() = synchronized(this) { send(Cmd.SONG_DROP) }

    fun setTrackOn(track: Int, on: Boolean) = change({ engine.send(Cmd.TRACK_ON, track, if (on) 1 else 0) }) {
        it.copy(mutedTracks = if (on) it.mutedTracks - track else it.mutedTracks + track)
    }

    /** Muda o valor fixo de uma faixa. Se ela tem automação desse controle, a automação continua mandando. */
    fun setTrack(track: Int, control: ChannelControl, value: Float): Boolean {
        require(track in 0 until SongCompiler.MAX_TRACKS) { "faixa $track" }
        return engine.send(Cmd.CHANNEL_CONTROL, track, control.ordinal, x = value.toDouble())
    }

    fun setMaster(param: MasterParam, value: Float): Boolean = engine.send(Cmd.MASTER_CONTROL, 0, param.ordinal, x = value.toDouble())

    /** Traz o estado para a amostra [audible], a que o ouvido escuta agora. */
    fun refresh(audible: Long): Unit = synchronized(this) {
        if (!engine.songState(audible, heard)) return
        val applied = heard[SongField.COMMANDS].toInt()
        if (applied >= positionSince && compiled != null) {
            _position.value = SongPosition(heard[SongField.TICK], heard[SongField.SECONDS], heard[SongField.BPM])
            val section = heard[SongField.SECTION].toInt()
            _state.update { it.copy(section = section, sectionKind = compiled?.sectionKind(section), bar = heard[SongField.BAR].toInt()) }
        }
        if (applied >= phaseSince) {
            val phase = SongPhase.entries[heard[SongField.PHASE].toInt()]
            val playing = phase == SongPhase.COUNT_IN || phase == SongPhase.PLAYING || phase == SongPhase.ENDING
            _state.update { it.copy(phase = phase, playing = playing) }
        }
    }

    /**
     * O que se ouve da música de [compiled] na amostra [audible], em [out], na ordem de [SongField]. Falso sem música, enquanto o ouvido
     * ainda está na anterior ou antes de um salto; [SongField.FILE_FRAME] vale mesmo assim. Para a thread do desenho: não trava nem aloca.
     */
    fun listen(audible: Long, out: DoubleArray): Boolean {
        val since = if (compiled == null) Int.MAX_VALUE else positionSince
        return engine.songState(audible, out) && out[SongField.COMMANDS].toInt() >= since
    }

    /** Mantém o estado em dia até ser cancelada. [audible] devolve a amostra que o ouvido escuta. */
    suspend fun follow(everyMillis: Long = 33, audible: () -> Long): Nothing {
        while (true) {
            refresh(audible())
            delay(everyMillis)
        }
    }

    private fun at(tick: Double): SongPosition {
        val map = tempo ?: return SongPosition()
        val inside = tick.coerceIn(0.0, compiled?.lengthTicks?.toDouble() ?: 0.0)
        return SongPosition(inside, map.seconds(inside), map.bpm(inside.toInt()) * _state.value.speed)
    }

    private fun phase(playing: Boolean, command: () -> Boolean): Unit = synchronized(this) {
        if (compiled == null || !command()) return
        phaseSince = sent
        _state.update { it.copy(playing = playing) }
    }

    private fun change(command: () -> Boolean, next: (SongState) -> SongState): Unit = synchronized(this) {
        if (command()) _state.update(next)
    }
}
