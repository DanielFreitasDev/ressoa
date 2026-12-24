package app.ressoa.engine

import app.ressoa.engine.factory.SavedTimbre
import app.ressoa.engine.factory.ToyNote
import app.ressoa.engine.factory.ToyTimbre
import app.ressoa.theory.Kit
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Timbres

/**
 * Todos os sons do app pelo id: timbres de síntese, instrumentos gravados, baterias e os que o usuário criou.
 *
 * Um som nasce no primeiro pedido e vive até o app fechar. Ele é pequeno, e mais de um motor pode estar usando o mesmo: um toca
 * enquanto outro exporta. O que pesa são as gravações, e delas quem cuida é a [SampleLibrary].
 */
class SoundBank(source: SampleSource, maxBytes: Long = SampleLibrary.ROOM) : InstrumentBank {
    private val library = SampleLibrary(source, maxBytes)
    private val sounds = HashMap<String, Instrument>()
    private val toys = HashMap<String, ToyNote>()

    /** Memória que as gravações ocupam agora. */
    val bytes: Long get() = library.bytes

    /** O som de [id]. Um id desconhecido, como o de um timbre que o usuário apagou, toca com um som neutro. */
    fun sound(id: String): Instrument {
        while (true) {
            val (ready, toy) = synchronized(sounds) { sounds[id] to toys[id] }
            if (ready != null) return ready
            // Montar pode demorar, e a tela não espera por um som que outra thread está montando.
            val made = build(id, toy)
            // O timbre da pessoa pode ter chegado, ou mudado, nesse meio-tempo: guardado agora, o som velho ficaria no lugar dele até o app
            // fechar.
            val kept = synchronized(sounds) { sounds[id] ?: made.takeIf { toys[id] == toy }?.also { sounds[id] = it } }
            if (kept !== made) made.retire()
            if (kept != null) return kept
        }
    }

    /**
     * [sound] responde na hora. Falso para uma brincadeira que virou nota e ainda não foi gravada: isso não cabe em um quadro da tela,
     * então chame antes [prepare] em outra thread.
     */
    fun ready(id: String): Boolean = synchronized(sounds) { id in sounds || id !in toys }

    /** Guarda ou troca um timbre criado pelo usuário. Quem já toca o antigo termina com ele. */
    fun put(id: String, patch: Patch) {
        val sound = Instrument.synth(patch, SoundShape.CUSTOM)
        synchronized(sounds) {
            toys.remove(id)
            sounds[id] = sound
        }
    }

    /** O mesmo para uma brincadeira que virou nota. Ela só é gravada quando alguém pede o som: chame [prepare] antes de tocar. */
    fun put(id: String, toy: ToyNote) = synchronized(sounds) {
        if (toys.put(id, toy) != toy) sounds.remove(id)
        Unit
    }

    /** O mesmo para um timbre do jeito que `UserTimbres` o guarda. Falso se este app não o conhece, e então [id] toca com o som neutro. */
    fun put(id: String, kind: String, json: String): Boolean {
        if (kind == SavedTimbre.TOY) put(id, ToyTimbre.fromJson(json) ?: return false)
        else put(id, SavedTimbre.patch(kind, json) ?: return false)
        return true
    }

    override fun assign(engine: AudioEngine, channel: Int, role: Role, timbre: String) {
        engine.setInstrument(channel, sound(timbre).handle)
    }

    /**
     * Abre as gravações que [song] usa, já no tom de [transpose]. Enquanto uma falta, a mais próxima toca no lugar dela, então
     * chame antes de tocar. Demora: fora da thread da interface. Com [going] falso, para no meio: quem pula de música em música só
     * espera pela última.
     */
    fun prepare(song: Song, transpose: Int = 0, going: () -> Boolean = { true }): Prepared {
        val results = song.tracks.groupBy { it.timbre }.map { (timbre, tracks) ->
            val needs = tracks.flatMapTo(HashSet()) { track ->
                val shift = if (track.role == Role.DRUMS) 0 else transpose
                track.notes.map { SampleNeed(it.pitch + shift, it.velocity / 127f) }
            }
            library.prepare(sound(timbre), needs, going)
        }
        return Prepared(results.flatMap { it.noRoom }, results.flatMap { it.broken })
    }

    /** Abre todas as gravações de um instrumento, para tocar ao vivo. Demora: fora da thread da interface. */
    fun prepare(id: String, going: () -> Boolean = { true }): Prepared = library.prepare(sound(id), going = going)

    private fun build(id: String, toy: ToyNote?): Instrument {
        val shape = SoundShape.of(id)
        val kit = Kit.byId(id)
        return when {
            toy != null -> ToyTimbre.instrument(toy, shape)
            kit != null && kit.recorded -> library.kit(id, SynthKits.extras(kit), shape = shape)
            kit != null -> Instrument.kit(SynthKits[kit], shape)
            Timbres[id]?.sampled == true -> library.instrument(id, shape = shape)
            else -> Instrument.synth(SynthTimbres[id] ?: SynthTimbres.neutral, shape)
        }
    }

    companion object {
        /** Baterias gravadas; as outras são de síntese. */
        val RECORDED = Kit.entries.filter { it.recorded }.toSet()
    }
}

/**
 * O número que cada som leva para o visual, em `shape` da fotografia do motor. De 0 a 10 são as ondas da área Frequência, na ordem
 * de [WaveKind].
 */
object SoundShape {
    const val CUSTOM = 99
    const val TIMBRES = 100
    const val KITS = 300

    private val timbres = Timbres.all.withIndex().associate { (i, t) -> t.id to TIMBRES + i }

    fun of(id: String): Int = timbres[id] ?: Kit.byId(id)?.let { KITS + it.ordinal } ?: CUSTOM

    /** O id do som, ou nulo para as ondas e os timbres do usuário. */
    fun id(shape: Int): String? = Timbres.all.getOrNull(shape - TIMBRES)?.id ?: Kit.entries.getOrNull(shape - KITS)?.id
}
