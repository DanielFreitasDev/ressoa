package app.ressoa.share

import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer

/** O que aparece no tocador de quem recebe o arquivo. [cover] é um PNG. */
class Tags(val title: String, val artist: String, val year: String = "", val cover: ByteArray? = null)

/**
 * Grava MP4 com uma trilha de som em AAC e, se pedirem, uma de imagem em H.264.
 *
 * O `MediaMuxer` do Android não grava nome, autor nem capa, e não deixa dizer quantas amostras o codificador pôs a mais no começo.
 * Todo relógio aqui conta em amostras de 48 kHz: um quadro de imagem são 800 certos, sem arredondar.
 */
internal class Mp4Writer(file: File, private val tags: Tags, picture: Boolean) : AutoCloseable {
    private class Track(val step: Int) {
        val sizes = ArrayList<Int>()
        val keys = ArrayList<Int>()
        val chunks = ArrayList<Long>()
        val perChunk = ArrayList<Int>()
        val ticks: Long get() = sizes.size.toLong() * step
    }

    private val stream = RandomAccessFile(file, "rw").apply { setLength(0) }
    private val out = BufferedOutputStream(FileOutputStream(stream.fd), 1 shl 16)
    private val audio = Track(AAC_FRAME)
    private val video = Track(FRAME_SAMPLES)
    private var last: Track? = null
    private var at = 0L
    private val body: Long

    init {
        put(
            Box().apply {
                box("ftyp") {
                    text(if (picture) "isom" else "M4A ")
                    int(0x200)
                    text("isomiso2mp41" + if (picture) "avc1" else "M4A ")
                }
            }.bytes(),
        )
        body = at
        put(ByteArray(8))
    }

    fun addAudio(packet: ByteArray) = add(audio, packet)

    /** [picture] vem do codificador com marcas de início; no MP4 cada pedaço leva o tamanho na frente. */
    fun addVideo(picture: ByteArray, key: Boolean) {
        val sample = ByteArrayOutputStream(picture.size + 16)
        // Os parâmetros já ficam no cabeçalho do arquivo.
        for (unit in nalUnits(picture)) if (unit[0].toInt() and 0x1F !in PARAMETERS) {
            sample.write(ByteBuffer.allocate(4).putInt(unit.size).array())
            sample.write(unit)
        }
        if (key) video.keys += video.sizes.size + 1
        add(video, sample.toByteArray())
    }

    private fun add(track: Track, sample: ByteArray) {
        if (track !== last) {
            track.chunks += at
            track.perChunk += 0
            last = track
        }
        track.perChunk[track.perChunk.lastIndex]++
        track.sizes += sample.size
        put(sample)
    }

    private fun put(bytes: ByteArray) {
        out.write(bytes)
        at += bytes.size
    }

    /**
     * Fecha o arquivo de som. O tocador começa depois das [priming] amostras que o codificador pôs na frente e termina em [length]:
     * sem isso a música ganharia um silêncio em cada ponta.
     */
    fun finishAudio(config: ByteArray, priming: Int, length: Long) = finish(length) {
        audioTrack(1, config) { edit(length, priming) }
    }

    /**
     * Fecha o vídeo. Aqui o começo do som fica como o codificador fez, porque muito aplicativo de mensagem ignora o corte e desandaria
     * a sincronia: quem compensa é a imagem, desenhada com o mesmo atraso.
     */
    fun finishVideo(audioConfig: ByteArray, videoConfig: ByteArray, width: Int, height: Int) = finish(maxOf(audio.ticks, video.ticks)) {
        videoTrack(1, videoConfig, width, height)
        audioTrack(2, audioConfig) {}
    }

    /**
     * O índice só se conhece no fim, mas vai na frente: assim o vídeo começa a tocar na conversa antes de chegar inteiro. O que já foi
     * escrito anda para a frente o tamanho dele, que não depende de quanto andou.
     */
    private fun finish(length: Long, tracks: Box.() -> Unit) {
        val size = at - body
        out.flush()
        val room = index(length, tracks).size
        check(at + room < 1L shl 32) { "arquivo grande demais para o MP4 simples" }
        for (track in listOf(audio, video)) track.chunks.replaceAll { it + room }
        push(room)
        val head = Box().apply { bytes(index(length, tracks)); int(size.toInt()); text("mdat") }
        stream.seek(body)
        stream.write(head.bytes())
    }

    private fun index(length: Long, tracks: Box.() -> Unit): ByteArray = Box().apply {
        box("moov") {
            box("mvhd") {
                int(0); int(0); int(0); int(CLOCK); ticks(length)
                int(0x10000); short(0x100); zeros(10); matrix(); zeros(24); int(3)
            }
            tracks()
            box("udta") { tags() }
        }
    }.bytes()

    /** Do fim para o começo, para nenhum pedaço cair em cima de outro que ainda não andou. */
    private fun push(room: Int) {
        val block = ByteArray(1 shl 20)
        var end = at
        while (end > body) {
            val count = minOf(block.size.toLong(), end - body).toInt()
            end -= count
            stream.seek(end)
            stream.readFully(block, 0, count)
            stream.seek(end + room)
            stream.write(block, 0, count)
        }
    }

    override fun close() {
        out.close()
        stream.close()
    }

    private fun Box.audioTrack(id: Int, config: ByteArray, edits: Box.() -> Unit) =
        track(id, audio, 0, 0, edits, "soun", { box("smhd") { zeros(8) } }) {
        box("mp4a") {
            zeros(6); short(1); zeros(8); short(2); short(16); zeros(4); int(CLOCK shl 16)
            box("esds") {
                int(0)
                descriptor(3) {
                    short(0); byte(0)
                    descriptor(4) {
                        byte(0x40); byte(0x15); zeros(3)
                        val rate = if (audio.sizes.isEmpty()) 0 else (audio.sizes.sumOf { it.toLong() } * 8 * CLOCK / audio.ticks).toInt()
                        int(rate); int(rate)
                        descriptor(5) { bytes(config) }
                    }
                    descriptor(6) { byte(2) }
                }
            }
        }
    }

    private fun Box.videoTrack(id: Int, config: ByteArray, width: Int, height: Int) = track(
        id, video, width, height, {}, "vide", { box("vmhd") { int(1); zeros(8) } },
    ) {
        box("avc1") {
            zeros(6); short(1); zeros(16); short(width); short(height); int(0x480000); int(0x480000); int(0); short(1); zeros(32)
            short(0x18); short(0xFFFF)
            box("avcC") { avcConfig(config) }
        }
    }

    private fun Box.track(
        id: Int, track: Track, width: Int, height: Int, edits: Box.() -> Unit,
        handler: String, media: Box.() -> Unit, format: Box.() -> Unit,
    ) = box("trak") {
        box("tkhd") {
            int(7); int(0); int(0); int(id); int(0); ticks(track.ticks); zeros(8); short(0); short(0)
            short(if (handler == "soun") 0x100 else 0); short(0); matrix(); int(width shl 16); int(height shl 16)
        }
        edits()
        box("mdia") {
            box("mdhd") { int(0); int(0); int(0); int(CLOCK); ticks(track.ticks); short(LANGUAGE_UNKNOWN); short(0) }
            box("hdlr") { int(0); int(0); text(handler); zeros(12); text("Ressoa"); byte(0) }
            box("minf") {
                media()
                box("dinf") { box("dref") { int(0); int(1); box("url ") { int(1) } } }
                box("stbl") {
                    box("stsd") { int(0); int(1); format() }
                    box("stts") { int(0); int(1); int(track.sizes.size); int(track.step) }
                    if (track.keys.isNotEmpty()) box("stss") { int(0); int(track.keys.size); track.keys.forEach(::int) }
                    box("stsc") {
                        val runs = track.perChunk.indices.filter { it == 0 || track.perChunk[it] != track.perChunk[it - 1] }
                        int(0); int(runs.size)
                        for (i in runs) { int(i + 1); int(track.perChunk[i]); int(1) }
                    }
                    box("stsz") { int(0); int(0); int(track.sizes.size); track.sizes.forEach(::int) }
                    box("stco") { int(0); int(track.chunks.size); track.chunks.forEach(::ticks) }
                }
            }
        }
    }

    private fun Box.edit(length: Long, from: Int) = box("edts") {
        box("elst") { int(0); int(1); ticks(length); int(from); short(1); short(0) }
    }

    /** As etiquetas no formato do iTunes, que é o que os tocadores leem. */
    private fun Box.tags() = box("meta") {
        int(0)
        box("hdlr") { int(0); int(0); text("mdirappl"); zeros(9) }
        box("ilst") {
            fun tag(name: String, type: Int, value: ByteArray) {
                if (value.isNotEmpty()) box(name) { box("data") { int(type); int(0); bytes(value) } }
            }
            tag("©nam", TEXT, tags.title.toByteArray())
            tag("©ART", TEXT, tags.artist.toByteArray())
            tag("©day", TEXT, tags.year.toByteArray())
            tag("©too", TEXT, "Ressoa".toByteArray())
            tags.cover?.let { tag("covr", PNG, it) }
        }
    }

    companion object {
        const val CLOCK = 48_000
        const val FPS = 60
        const val FRAME_SAMPLES = CLOCK / FPS
        const val AAC_FRAME = 1024
        private const val TEXT = 1
        private const val PNG = 14
        private const val LANGUAGE_UNKNOWN = 0x55C4

        private const val SPS = 7
        private const val PPS = 8
        private const val DELIMITER = 9
        private val PARAMETERS = setOf(SPS, PPS, DELIMITER)

        /** Separa os pedaços marcados por 00 00 01. */
        fun nalUnits(data: ByteArray): List<ByteArray> {
            val starts = (0..data.size - 3).filter { data[it].toInt() == 0 && data[it + 1].toInt() == 0 && data[it + 2].toInt() == 1 }
            return starts.mapIndexedNotNull { i, start ->
                var end = starts.getOrNull(i + 1) ?: data.size
                // Os zeros antes da próxima marca são dela, não do pedaço.
                while (end > start + 3 && data[end - 1].toInt() == 0) end--
                data.copyOfRange(start + 3, end).takeIf { it.isNotEmpty() }
            }
        }

        private fun Box.avcConfig(config: ByteArray) {
            val units = nalUnits(config)
            val sps = units.first { it[0].toInt() and 0x1F == SPS }
            val pps = units.first { it[0].toInt() and 0x1F == PPS }
            byte(1); bytes(sps.copyOfRange(1, 4)); byte(0xFF)
            byte(0xE1); short(sps.size); bytes(sps)
            byte(1); short(pps.size); bytes(pps)
            // Do perfil High em diante, a norma pede também a cor: 4:2:0 em 8 bits.
            if (sps[1].toInt() and 0xFF >= 100) { byte(0xFD); byte(0xF8); byte(0xF8); byte(0) }
        }
    }
}

/** Monta as caixas do MP4: cada uma leva o próprio tamanho e um nome de quatro letras. */
private class Box {
    private val out = ByteArrayOutputStream()

    fun bytes(): ByteArray = out.toByteArray()

    fun box(name: String, body: Box.() -> Unit) {
        val inside = Box().apply(body).bytes()
        int(inside.size + 8)
        text(name)
        bytes(inside)
    }

    /** Peça do MPEG-4 dentro da caixa do som: número, tamanho e conteúdo. */
    fun descriptor(tag: Int, body: Box.() -> Unit) {
        val inside = Box().apply(body).bytes()
        byte(tag)
        byte(inside.size)
        bytes(inside)
    }

    fun byte(v: Int) = out.write(v)
    fun bytes(v: ByteArray) = out.write(v, 0, v.size)
    fun zeros(count: Int) = repeat(count) { out.write(0) }
    fun text(v: String) = bytes(v.toByteArray(Charsets.ISO_8859_1))

    fun short(v: Int) {
        byte(v shr 8)
        byte(v)
    }

    fun int(v: Int) {
        short(v shr 16)
        short(v)
    }

    fun ticks(v: Long) = int(v.toInt())

    /** Sem giro nem escala. */
    fun matrix() = intArrayOf(0x10000, 0, 0, 0, 0x10000, 0, 0, 0, 0x40000000).forEach(::int)
}
