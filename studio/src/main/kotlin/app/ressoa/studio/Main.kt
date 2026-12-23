package app.ressoa.studio

import app.ressoa.engine.OutputParam
import app.ressoa.engine.SongRenderer
import app.ressoa.theory.TempoMap
import app.ressoa.theory.mix.AutoMix
import app.ressoa.theory.mix.Lead
import app.ressoa.theory.mix.LoudnessModel
import app.ressoa.theory.mix.Voice
import app.ressoa.theory.mix.withGain
import app.ressoa.theory.skins.Skin
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Locale
import java.util.TreeMap
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.system.exitProcess

/**
 * Onde se pede `[ids]`: ids de músicas, `catalogo`, `eletronica` ou nada, que é tudo. `faixas`, `modelo` e `wav` também aceitam
 * uma roupagem (`fur-elise@CHIPTUNE`) e uma música composta na hora (`compor:samba:7`, estilo e semente).
 *
 * `volumes [ids]` mede cada música nas seis roupagens e grava em `volumes.json` quanto somar para todas soarem iguais; `estimar` faz
 * o mesmo sem tocar nada, com erro perto de 1 dB.
 * `conferir [ids]` toca tudo com esses volumes e mede com o ffmpeg.
 * `sons` mede com o ffmpeg o que não é música: timbres, baterias, brincadeiras e toques.
 * `trechos [ids]` aponta onde uma música fica baixa por tempo demais.
 * `pista [ids]` mede nas eletrônicas o andamento, o grave em mono e quanto cada drop fica acima da pausa.
 * `faixas [ids]` mostra o volume de cada faixa e o quanto a melodia fica à frente do resto.
 * `misturar [ids]` acerta esses volumes nas músicas do catálogo e grava a mudança em `tools/musicas/mistura.json`; `gera.py` a aplica.
 * `timbres` mede todos os sons do app e regrava a tabela com que ele estima o volume de cada faixa; `modelo [ids]` confere a estimativa.
 * `wav id roupagem arquivo [hz]` grava a música como o app a toca; com `hz`, como sai em um alto-falante que só responde dali para cima.
 */
fun main(args: Array<String>) {
    Locale.setDefault(Locale.US)
    val studio = Studio(File(System.getProperty("ressoa.root", ".")))
    val rest = args.drop(1)
    when (args.firstOrNull()) {
        "volumes" -> volumes(studio, rest)
        "estimar" -> estimate(studio, rest)
        "conferir" -> check(studio, rest)
        "sons" -> sounds(studio)
        "trechos" -> quiet(studio, rest)
        "pista" -> club(studio, rest)
        "faixas" -> tracks(studio, rest)
        "misturar" -> mix(studio, rest)
        "timbres" -> timbres(studio)
        "modelo" -> model(studio, rest)
        "wav" -> wav(studio, rest)
        else -> {
            System.err.println(
                "uso: volumes [ids] | estimar [ids] | conferir [ids] | sons | trechos [ids] | pista [ids] | faixas [ids] | " +
                    "misturar [ids] | timbres | modelo [ids] | wav id roupagem arquivo",
            )
            exitProcess(2)
        }
    }
}

private fun volumes(studio: Studio, wanted: List<String>) {
    val leveler = Leveler(studio.bank)
    val jobs = studio.pick(wanted).flatMap { id -> Skin.entries.map { id to it } }
    val levels = jobs.zip(jobs.together { (id, skin) -> leveler.level(skin.dress(studio.song(id))) })
    println("música\troupagem\tganho\tLUFS\tdBTP\tmaior corte do limitador\ttempo cortando mais de 1 dB")
    levels.forEach { (job, v) ->
        println(
            "%s\t%s\t%.1f\t%.1f\t%.2f\t%.1f\t%.1f%%"
                .format(job.first, job.second, v.gainDb, v.lufs, v.truePeakDb, v.worstCutDb, v.cutShare * 100),
        )
    }
    save(studio, levels.groupBy({ it.first.first }, { it.second.gainDb }))
}

/** Rascunho de `volumes`, em segundos: serve enquanto as músicas ainda mudam. */
private fun estimate(studio: Studio, wanted: List<String>) =
    save(studio, studio.pick(wanted).associateWith { id -> Skin.entries.map { AutoMix.level(it.dress(studio.song(id))).toDouble() } })

private fun save(studio: Studio, fresh: Map<String, List<Double>>) {
    val table = LinkedHashMap(
        if (studio.levels.exists()) json.decodeFromString<Map<String, List<Float>>>(studio.levels.readText()) else emptyMap(),
    )
    fresh.forEach { (id, gains) -> table[id] = gains.map { (it * 10).roundToInt() / 10f } }
    // Uma música por linha, na ordem do catálogo: a diferença entre duas medições fica legível no Git.
    val lines = studio.ids.filter { it in table }.joinToString(",\n") { "  \"$it\": ${table.getValue(it)}" }
    studio.levels.writeText("{\n$lines\n}\n")
}

/** Toca cada música como o app a toca, com o volume já gravado, e mede com o ffmpeg. */
private fun check(studio: Studio, wanted: List<String>) {
    val table = json.decodeFromString<Map<String, List<Float>>>(studio.levels.readText())
    val renderer = SongRenderer(studio.bank)
    val jobs = studio.pick(wanted).flatMap { id -> Skin.entries.map { id to it } }
    val all = jobs.zip(
        jobs.together { (id, skin) ->
            val song = skin.dress(studio.song(id))
            studio.bank.prepare(song)
            renderer.ffmpeg(song.copy(master = song.master.copy(gainDb = table.getValue(id)[skin.ordinal])))
        },
    )
    println("musica,roupagem,lufs,dbtp")
    all.forEach { (job, m) -> println("%s,%s,%.1f,%.1f".format(job.first, job.second.pt, m.lufs, m.truePeakDb)) }
    val wrong = all.filter { abs(it.second.lufs - TARGET_LUFS) > 1.0 || it.second.truePeakDb > CEILING_DB }
    System.err.println("${all.size} medidas, ${wrong.size} fora de -16 LUFS ±1 ou acima de -1 dBTP")
    wrong.forEach { System.err.println("  ${it.first}: ${it.second.lufs} LUFS, ${it.second.truePeakDb} dBTP") }
    if (wrong.isNotEmpty()) exitProcess(1)
}

private fun sounds(studio: Studio) {
    val takes = Sounds(studio).all()
    val all = takes.zip(takes.together { ffmpeg(it.play) })
    println("tipo,nome,lufs,dbtp")
    all.forEach { (take, m) -> println("%s,%s,%.1f,%.1f".format(take.kind, take.id, m.lufs, m.truePeakDb)) }
    val silent = all.filter { it.second.lufs < SILENCE_LUFS }
    val wrong = all.filter { it.second.truePeakDb > CEILING_DB }
    all.groupBy({ it.first.kind }, { it.second }).forEach { (kind, m) ->
        System.err.println(
            "%s: %d, de %.1f a %.1f LUFS, pico até %.1f dBTP"
                .format(kind, m.size, m.minOf { it.lufs }, m.maxOf { it.lufs }, m.maxOf { it.truePeakDb }),
        )
    }
    wrong.forEach { System.err.println("  acima de -1 dBTP: ${it.first.kind} ${it.first.id}, ${it.second.truePeakDb}") }
    silent.forEach { System.err.println("  quase mudo: ${it.first.kind} ${it.first.id}, ${it.second.lufs} LUFS") }
    if (wrong.isNotEmpty() || silent.isNotEmpty()) exitProcess(1)
}

/** Um trecho muito abaixo do resto parece defeito, e no celular some. O começo e o fim ficam de fora: ali a música entra e sai. */
private fun quiet(studio: Studio, wanted: List<String>) {
    val ids = studio.pick(wanted)
    val renderer = SongRenderer(studio.bank)
    println("musica,comeca em (s),dura (s),abaixo da musica (LU)")
    ids.zip(
        ids.together { id ->
            val song = studio.song(id)
            studio.bank.prepare(song)
            Quiet(song.seconds).use { probe ->
                renderer.render(song, probe::add)
                probe.stretches()
            }
        },
    ).forEach { (id, found) -> found.forEach { println("%s,%.0f,%.0f,%.1f".format(id, it.from, it.seconds, it.belowDb)) } }
}

private fun club(studio: Studio, wanted: List<String>) {
    val ids = studio.pick(wanted.ifEmpty { listOf("eletronica") })
    val renderer = SongRenderer(studio.bank)
    val all = ids.zip(
        ids.together { id ->
            val song = studio.song(id)
            studio.bank.prepare(song)
            ClubProbe(song).use { probe ->
                renderer.render(song, probe::add)
                probe.report()
            }
        },
    )
    println(
        "musica,bpm declarado,bpm medido,lado abaixo de 120 Hz (dB),pausas (LUFS),drops (LUFS),drops acima da pausa mais forte (LU)," +
            "3 primeiros segundos sobre o drop mais forte (LU)",
    )
    all.forEach { (id, r) ->
        fun row(values: List<Double>) = values.joinToString(" ") { "%.1f".format(it) }
        val levels = listOf(r.pauses, r.drops, r.lifts).joinToString(",") { row(it) }
        println("%s,%.2f,%.2f,%.1f,%s,%.1f".format(id, TempoMap(studio.song(id)).bpm(0), r.bpm, r.sideDb, levels, r.opening))
    }
}

private fun tracks(studio: Studio, wanted: List<String>) {
    val ids = studio.pick(wanted)
    ids.zip(ids.together { Balance(studio.song(it), studio.bank) }).forEach { (id, b) ->
        println("## $id\t${AutoMix.lead(b.voices).words()}")
        b.song.tracks.zip(b.voices).forEach { (t, v) ->
            println("${t.role}\t${t.timbre}\t${t.name}\t%.1f\t%.1f\t${t.notes.size}".format(v.lufs, t.sound.gainDb))
        }
    }
}

/** Abaixo disto, um som tocado com força passa por defeito. */
private const val SILENCE_LUFS = -45.0

private fun Lead.words() = "mediana %.1f\tpior décimo %.1f\tcoberta %.0f%%".format(median, at(0.1), covered * 100)

/**
 * Usa o volume estimado, que erra menos de 1 dB: acertar todas as músicas leva segundos, e `faixas` confere com o som. Parte sempre do
 * volume escrito no arranjo, que `gera.py` anota na tabela: misturar de novo uma música que não mudou dá o mesmo resultado.
 */
private fun mix(studio: Studio, wanted: List<String>) {
    val table = TreeMap(
        if (studio.mix.exists()) json.decodeFromString<Map<String, Map<String, List<Float>>>>(studio.mix.readText()) else emptyMap(),
    )
    studio.pick(wanted.ifEmpty { listOf("catalogo") }).forEach { id ->
        val written = table[id].orEmpty()
        val song = studio.song(id).run { copy(tracks = tracks.map { it.withGain(written[it.name]?.first() ?: it.sound.gainDb) }) }
        val voices = song.tracks.map { Voice(it.role, it.timbre, LoudnessModel.moments(song, it)) }
        val change = AutoMix.changes(voices)
        println("## $id\tantes ${AutoMix.lead(voices).words()}\tdepois ${AutoMix.lead(voices, change).words()}")
        table[id] = song.tracks.withIndex().associate { (k, t) ->
            println("${t.role}\t${t.timbre}\t${t.name}\t%.1f\t%.1f %+.1f".format(voices[k].lufs, t.sound.gainDb, change[k]))
            t.name to listOf(t.sound.gainDb, (change[k] * 10).roundToInt() / 10f)
        }
        check(table.getValue(id).size == voices.size) { "$id: duas faixas com o mesmo nome" }
    }
    val songs = table.entries.joinToString(",\n") { (id, tracks) ->
        "  \"$id\": {\n" + tracks.entries.joinToString(",\n") { (name, gains) -> "    ${json.encodeToString(name)}: $gains" } + "\n  }"
    }
    studio.mix.writeText("{\n$songs\n}\n")
}

/** Mede os timbres e regrava a tabela do modelo de volume. */
private fun timbres(studio: Studio) {
    val file = File(studio.root, "theory/src/main/kotlin/app/ressoa/theory/mix/MeasuredLevels.kt")
    val probe = TimbreProbe(studio.bank)
    file.writeText(
        "package app.ressoa.theory.mix\n\n" +
            "/** Escrito por `tools/estudio.sh timbres`: não edite à mão. O formato está em [TimbreLevels]. */\n" +
            "internal const val LEVELS = \"\"\"\n${probe.table()}\n\"\"\"\n\n" +
            "internal const val COLORS = \"\"\"\n${probe.colors()}\n\"\"\"\n",
    )
}

/** Compara com o medido o volume estimado de cada faixa e o da música inteira, que o app acerta sozinho quando compõe. */
private fun model(studio: Studio, wanted: List<String>) {
    val ids = studio.pick(wanted)
    ids.zip(
        ids.together { id ->
            val song = AutoMix.mix(studio.song(id))
            studio.bank.prepare(song)
            SongRenderer(studio.bank).measure(song)
        },
    ).forEach { (id, m) -> println("$id\tmúsica\t%.1f LUFS\t%.1f dBTP".format(m.integrated, m.truePeakDb)) }
    val errors = ids.zip(ids.together { Balance(studio.song(it), studio.bank) }).flatMap { (id, b) ->
        b.song.tracks.zip(b.voices).map { (t, v) ->
            val guess = LoudnessModel.integrated(LoudnessModel.moments(b.song, t))
            println("$id\t${t.role}\t${t.timbre}\t${t.name}\tmedido %.1f\testimado %.1f\terro %.1f".format(v.lufs, guess, guess - v.lufs))
            t.timbre to guess - v.lufs
        }
    }
    val all = errors.map { it.second }
    System.err.println("erro médio %.2f, desvio %.2f, em %d faixas".format(all.average(), sqrt(all.sumOf { it * it } / all.size), all.size))
    errors.groupBy({ it.first }, { it.second }).toSortedMap().forEach { (timbre, e) ->
        System.err.println("  %-18s %3d  média %5.1f  pior %5.1f".format(timbre, e.size, e.average(), e.maxBy(::abs)))
    }
}

private val json = Json { prettyPrint = true }

private fun wav(studio: Studio, args: List<String>) {
    val (id, skin, path) = args
    val low = args.getOrNull(3)?.toFloat()
    val song = Skin.valueOf(skin).dress(studio.song(id))
    studio.bank.prepare(song)
    val renderer = SongRenderer(studio.bank) { engine ->
        if (low == null) return@SongRenderer
        engine.setOutput(OutputParam.SPEAKER_LOW_HZ, low)
        engine.setOutput(OutputParam.BASS_HARMONICS, 0.6f) // a dose do app, em `SoundHub`
    }
    renderer.writeWav(song, File(path))
}
