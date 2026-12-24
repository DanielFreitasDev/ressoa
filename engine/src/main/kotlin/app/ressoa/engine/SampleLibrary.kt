package app.ressoa.engine

import app.ressoa.theory.Drum
import java.io.IOException
import java.io.InputStream
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** De onde vêm os arquivos: do APK no celular, do disco nos testes. */
fun interface SampleSource {
    /** [path] parte da pasta das amostras, como `piano/map.json`. Lança [IOException] se o arquivo não existe. */
    fun open(path: String): InputStream
}

/** Uma nota que vai ser tocada: a altura (ou o número da peça de bateria) e a força, de 0 a 1. */
data class SampleNeed(val pitch: Int, val velocity: Float)

/** O que sobrou de um pedido: arquivos que não couberam na memória e arquivos que não abriram. */
data class Prepared(val noRoom: List<String>, val broken: List<String>) {
    val complete: Boolean get() = noRoom.isEmpty() && broken.isEmpty()
}

/**
 * Monta instrumentos de gravações e cuida da memória delas. O instrumento nasce sem nenhuma gravação: [prepare] abre só as
 * que uma música usa. Enquanto uma falta, a mais próxima toca no lugar dela.
 *
 * Ler e abrir arquivos demora: chame fora da thread da interface.
 */
class SampleLibrary(private val source: SampleSource, private val maxBytes: Long = ROOM) {
    private val instruments = mutableListOf<Instrument>()
    private var clock = 0L

    /** Memória ocupada agora, contando gravações que já saíram mas ainda tocam. */
    val bytes: Long
        @Synchronized get() {
            settle()
            return occupied()
        }

    @Synchronized
    fun instrument(id: String, settings: SampleSettings = SampleSettings(), shape: Int = 0): Instrument {
        val map = json.decodeFromString<InstrumentMap>(text("$id/map.json"))
        val zones = map.zones.map { z ->
            Zone(
                "$id/${z.file}", z.root, z.cents, z.gainDb, z.low, z.high, z.velLow, z.velHigh, z.loopStart, z.loopEnd,
                memory(z.frames, z.channels),
            )
        }
        val (numbers, whole) = flatten(zones)
        val address = NativeInstruments.sampled(settings.values(map.gainDb, map.releaseSeconds), numbers, whole, shape)
        return keep(Instrument(address, shape, zones))
    }

    /** Conjunto de gravações. As peças de [synth] entram no lugar das gravadas de mesmo número, ou se somam a elas. */
    @Synchronized
    fun kit(
        id: String, synth: Map<Drum, SynthPiece> = emptyMap(), settings: SampleSettings = SampleSettings(), shape: Int = 0,
    ): Instrument {
        val map = json.decodeFromString<KitMap>(text("$id/map.json"))
        val replaced = synth.keys.map { it.midi }.toSet()
        val zones = mutableListOf<Zone>()
        val pieces = map.pieces.filter { it.drum !in replaced }.map { piece ->
            piece to piece.layers.flatMap { layer ->
                val first = zones.size
                layer.files.mapTo(zones) { f ->
                    Zone("$id/${f.file}", 60f, 0f, 0f, 0, 127, layer.velLow, layer.velHigh, 0, 0, memory(f.frames, f.channels))
                        .also { it.drum = piece.drum }
                }
                listOf(layer.velLow, layer.velHigh, first, layer.files.size)
            }
        }
        val (numbers, whole) = flatten(zones)
        val address = NativeInstruments.kit(settings.values(map.gainDb, null), numbers, whole, shape)
        for ((piece, layers) in pieces) {
            val gain = Instrument.decibels(piece.gainDb)
            NativeInstruments.samplePiece(address, piece.drum, piece.choke, gain, piece.pan, layers.toIntArray())
        }
        Instrument.addPieces(address, synth)
        return keep(Instrument(address, shape, zones))
    }

    /**
     * Abre as gravações de [needs], ou todas se for nulo. Se faltar memória, saem as que ficaram mais tempo sem ser pedidas,
     * de qualquer instrumento, e nunca as deste pedido.
     */
    @Synchronized
    fun prepare(instrument: Instrument, needs: Collection<SampleNeed>? = null): Prepared {
        settle()
        clock++
        val wanted = if (needs == null) instrument.zones else needs.toSet().flatMap { zonesFor(instrument, it) }.distinct()
        wanted.forEach { it.usedAt = clock }
        val noRoom = mutableListOf<String>()
        val broken = mutableListOf<String>()
        for (zone in wanted) {
            if (zone.loaded) continue
            if (!makeRoom(zone.bytes)) {
                noRoom += zone.path
                continue
            }
            val recording = open(zone.path)
            if (recording == 0L) {
                broken += zone.path
                continue
            }
            val delivered = instrument.whileAlive(null) { NativeInstruments.putZone(it, instrument.zones.indexOf(zone), recording) }
            if (delivered == null) {  // aposentado no meio do caminho
                NativeInstruments.dropRecording(recording)
                break
            }
            zone.loaded = delivered
            if (!delivered) broken += zone.path
        }
        return Prepared(noRoom, broken)
    }

    /** Solta todas as gravações de um instrumento que continua valendo, mas não vai tocar tão cedo. */
    @Synchronized
    fun unload(instrument: Instrument) = instrument.zones.forEachIndexed { i, zone -> if (zone.loaded) take(instrument, i, zone) }

    private fun keep(instrument: Instrument) = instrument.also { instruments += it }

    private fun text(path: String) = source.open(path).use { it.readBytes().decodeToString() }

    private fun open(path: String): Long = try {
        NativeInstruments.decode(source.open(path).use { it.readBytes() })
    } catch (_: IOException) {
        0L
    }

    /** A escolha é a mesma do motor em `Instrument::hold`: a nota pesa mais que a força. */
    private fun zonesFor(instrument: Instrument, need: SampleNeed): List<Zone> {
        val force = (need.velocity * 127f).roundToInt().coerceIn(1, 127)
        val isKit = instrument.zones.firstOrNull()?.drum != -1
        val candidates = if (isKit) instrument.zones.filter { it.drum == need.pitch } else instrument.zones
        fun cost(z: Zone) = outside(need.pitch, z.low, z.high) + outside(force, z.velLow, z.velHigh) / 128f
        val best = candidates.minByOrNull(::cost) ?: return emptyList()
        // Na bateria, as gravações da mesma camada se alternam a cada golpe: todas são precisas.
        return if (isKit) candidates.filter { it.velLow == best.velLow && it.velHigh == best.velHigh } else listOf(best)
    }

    private fun outside(x: Int, low: Int, high: Int) = maxOf(low - x, x - high, 0)

    private fun makeRoom(needed: Long): Boolean {
        while (occupied() + needed > maxBytes) {
            val (owner, zone) = instruments.flatMap { i -> i.zones.filter { it.loaded && it.usedAt < clock }.map { i to it } }
                .minByOrNull { it.second.usedAt } ?: return false
            take(owner, owner.zones.indexOf(zone), zone)
        }
        return true
    }

    private fun take(instrument: Instrument, index: Int, zone: Zone) {
        zone.loaded = false
        zone.leaving = instrument.whileAlive(0L) {
            NativeInstruments.takeZone(it, index)
            NativeInstruments.sweepZone(it, index)
        }
    }

    /** Esquece instrumentos aposentados e recolhe a memória das notas que acabaram. */
    private fun settle() {
        instruments.removeAll { it.retired }
        for (i in instruments) i.zones.forEachIndexed { at, zone ->
            if (zone.leaving > 0) zone.leaving = i.whileAlive(0L) { NativeInstruments.sweepZone(it, at) } - zone.here
        }
    }

    private fun occupied(): Long =
        instruments.sumOf { i -> i.zones.sumOf { it.here + it.leaving } }

    private fun flatten(zones: List<Zone>): Pair<FloatArray, IntArray> = Pair(
        zones.flatMap { listOf(it.root, it.cents, Instrument.decibels(it.gain)) }.toFloatArray(),
        zones.flatMap { listOf(it.low, it.high, it.velLow, it.velHigh, it.loopStart, it.loopEnd) }.toIntArray(),
    )

    /** Três bytes por número. */
    private fun memory(frames: Int, channels: Int) = 3L * frames * channels

    companion object {
        /** Cabe a música que mais usa gravações com o piano inteiro aberto por cima, e o app fica longe de pesar no celular. */
        const val ROOM = 168L * 1024 * 1024

        private val json = Json { ignoreUnknownKeys = true }
    }
}

@Serializable
private class InstrumentMap(val gainDb: Float = 0f, val releaseSeconds: Float? = null, val zones: List<ZoneMap>)

@Serializable
private class ZoneMap(
    val file: String, val root: Float, val cents: Float = 0f, val low: Int, val high: Int, val velLow: Int = 1, val velHigh: Int = 127,
    val gainDb: Float = 0f, val frames: Int, val channels: Int, val loopStart: Int = 0, val loopEnd: Int = 0,
)

@Serializable
private class KitMap(val gainDb: Float = 0f, val pieces: List<PieceMap>)

@Serializable
private class PieceMap(val drum: Int, val choke: Int = 0, val gainDb: Float = 0f, val pan: Float = 0f, val layers: List<LayerMap>)

@Serializable
private class LayerMap(val velLow: Int = 1, val velHigh: Int = 127, val files: List<FileMap>)

@Serializable
private class FileMap(val file: String, val frames: Int, val channels: Int)
