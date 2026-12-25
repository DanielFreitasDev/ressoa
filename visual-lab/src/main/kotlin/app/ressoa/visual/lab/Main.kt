package app.ressoa.visual.lab

import app.ressoa.engine.AudioEngine
import app.ressoa.theory.Song
import app.ressoa.visual.EffectId
import app.ressoa.visual.Effects
import app.ressoa.visual.StageGlide
import app.ressoa.visual.StageSettings
import app.ressoa.visual.StageTheme
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.RenderTexture
import org.jetbrains.skia.Surface
import java.awt.image.BufferedImage
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO

/**
 * Desenha um efeito com som de verdade e salva quadros, folha de contato e vídeo.
 *
 * Som, sempre pelo motor do app: por padrão, as ondas, comandadas pelo roteiro. `--song` toca uma música: `calma` e `eletronica` são
 * curtas e feitas para teste, `fur-elise` ou outro id é do catálogo, e um caminho abre um `.ressoa`. `--file` toca um arquivo de áudio
 * qualquer, como os do celular. `--from 60` pula para esse segundo da música antes de começar.
 *
 * `--effect auto` deixa a música escolher os efeitos, como o app faz, e diz no fim quando cada um entrou.
 *
 * O roteiro (`--script`) é uma lista de `segundo ação valor`, separada por ponto e vírgula. Para todos: effect (troca de efeito), touch
 * (x,y,força; 0,0,0 solta), focus e covered (como nas opções, para um painel que abre), screen (focus+covered: a tela troca, e o palco vai
 * até a área nova) e reduced (0 ou 1). Nas ondas: play, stop, hz, wave, gain, pan (com 2, 3 ou 4 no fim para as outras ondas, como hz2).
 * Nas músicas: play, pause, stop, seek (segundos), mute e unmute (número da faixa). Nos arquivos: play e pause.
 *
 * Saídas em `--out`: um PNG por instante de `--at` (desligue com `--png 0`; `1..3/9` são 9 instantes de 1 a 3 s); `--sheet 5` junta
 * todos em uma folha de 5 colunas; `--video 1` grava um MP4 do começo até o último instante; `--skia 1` põe na folha, ao lado de cada
 * quadro de um efeito em AGSL, o mesmo quadro desenhado pela Skia, como no celular.
 *
 * `--live visual/src/main/kotlin` relê os shaders do código sem recompilar ([LiveShaders]).
 */
fun main(args: Array<String>) {
    require(args.size % 2 == 0) { "cada opção precisa de um valor: ${args.toList()}" }
    val options = args.toList().chunked(2).associate { it[0].removePrefix("--") to it[1] }
    val unknown = options.keys - OPTIONS
    require(unknown.isEmpty()) { "opções desconhecidas: $unknown (existem $OPTIONS)" }
    options["live"]?.let { LiveShaders.load(File(it)) }
    val lines = options["script"] ?: if ("song" in options || "file" in options) "" else "0 hz 60; 0.2 play"
    val script = lines.split(";").map { it.trim() }.filter { it.isNotEmpty() }.map {
        val parts = it.split(Regex("\\s+"))
        Action(parts[0].toDouble(), parts[1], parts.getOrNull(2))
    }.sortedBy { it.at }

    LabContext().use {
        val gl = LabGl()
        println("placa: ${gl.getString(Gl.RENDERER)} | ${gl.getString(Gl.VERSION)}")
        for (theme in (options["theme"] ?: "dark").split(",")) Session(gl, options, script, StageTheme.valueOf(theme.uppercase())).run()
    }
}

private val OPTIONS = setOf(
    "effect", "theme", "size", "focus", "covered", "script", "song", "file", "from", "at", "fps", "quality", "density", "reduced",
    "out", "name", "png", "sheet", "cell", "video", "longest", "live", "skia",
)

private class Action(val at: Double, val what: String, val value: String?)

private fun effectId(name: String): EffectId =
    EffectId.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
        ?: error("efeito desconhecido: $name (existem ${EffectId.entries})")

private fun times(text: String): List<Double> = text.split(",").flatMap { part ->
    val range = Regex("""([\d.]+)\.\.([\d.]+)/(\d+)""").matchEntire(part.trim())
    if (range == null) return@flatMap listOf(part.trim().toDouble())
    val (from, to, count) = range.destructured
    (0 until count.toInt()).map { from.toDouble() + (to.toDouble() - from.toDouble()) * it / (count.toInt() - 1).coerceAtLeast(1) }
}.sorted()

private class Session(private val gl: Gl, private val options: Map<String, String>, script: List<Action>, private val theme: StageTheme) {
    private val size = (options["size"] ?: "1440x3120").split("x").map { it.toInt() }
    private val width = size[0]
    private val height = size[1]
    private val out = File(options["out"] ?: error("informe --out")).also { it.mkdirs() }
    private val fps = (options["fps"] ?: "120").toInt()
    private val pending = script.toMutableList()
    private val auto = options["effect"] == "auto"
    private val first = if (auto) EffectId.PLATE else effectId(options["effect"] ?: "plate")
    private val name = "${options["name"] ?: options["effect"] ?: first.name.lowercase()}-${theme.name.lowercase()}"
    private val settings = StageSettings().apply {
        theme = this@Session.theme
        density = options["density"]?.toFloat() ?: (minOf(width, height) / 411f)
        quality = options["quality"]?.toFloat() ?: 1f
        reduced = options["reduced"] == "1"
    }
    private val glide = StageGlide()
    private var place = "a primeira"

    init {
        options["focus"]?.let { aim(it) }
        options["covered"]?.let { cover(it) }
    }

    private fun numbers(area: String) = area.split(",").map { it.toFloat() }.toFloatArray()

    private fun aim(area: String) {
        numbers(area).copyInto(glide.aim)
    }

    private fun cover(areas: String) {
        glide.uncover()
        areas.split("/").filter { it.isNotEmpty() }.map(::numbers).forEachIndexed { i, a -> glide.cover(i, a[0], a[1], a[2], a[3]) }
    }

    fun run() {
        val shots = times(options["at"] ?: "0,0.3,1,2").toMutableList()
        val last = shots.last()
        val target = RenderTexture(gl, width, height, Gl.RGBA8)
        val stage = LabStage(gl, first, width, height)
        val grabber = FrameGrabber(gl, target)
        val sheet = options["sheet"]?.let { ContactSheet(it.toInt(), (options["cell"] ?: "480").toInt()) }
        val longest = (options["longest"] ?: "1560").toInt()
        val video = if (options["video"] == "1") VideoWriter(gl, target, File(out, "$name.mp4"), fps, longest) else null
        val skia = if (options["skia"] == "1" && Effects.isShader(first)) SkiaRunner(Effects.createShader(first)) else null
        val clock = GpuClock()
        val scenes = ArrayList<Pair<Double, EffectId>>()
        source().use { sound ->
            var frame = 0
            while (shots.isNotEmpty()) {
                val time = frame.toDouble() / fps
                while (pending.isNotEmpty() && pending.first().at <= time) act(stage, sound, pending.removeAt(0))
                val heard = sound.next(AudioEngine.SAMPLE_RATE / fps)
                val nanos = frame * 1_000_000_000L / fps + 1
                if (auto) stage.direct(heard, nanos)?.let { if (it != scenes.lastOrNull()?.second) scenes += time to it }
                glide.follow(settings, place, 1f / fps, width, height)
                clock.measure { stage.draw(heard, settings, nanos, target.framebuffer) }
                val error = gl.getError()
                check(error == Gl.NO_ERROR) { "erro do OpenGL: 0x${error.toString(16)} em $time s" }
                video?.add(sound.audio)
                skia?.update(heard, settings, width, height, 1f)
                while (shots.isNotEmpty() && time >= shots.first() - 1e-9) {
                    val at = "%06.2f".format(Locale.ROOT, shots.removeAt(0))
                    val image = grabber.image()
                    if (options["png"] != "0") ImageIO.write(image, "png", File(out, "$name-$at.png"))
                    sheet?.add("$at s", image)
                    skia?.let { sheet?.add("$at s, Skia", bySkia(it)) }
                }
                frame++
            }
        }
        sheet?.save(File(out, "$name-folha.png"))
        video?.close()
        skia?.close()
        println("$name: ${"%.1f".format(last)} s; ${clock.summary()}" + if (stage.resting) "; em repouso no fim" else "")
        if (auto) println(scenes.joinToString("; ") { (at, effect) -> "${"%.1f".format(Locale.ROOT, at)} s ${effect.pt}" })
        clock.close()
        stage.destroy()
        target.delete()
    }

    private fun bySkia(runner: SkiaRunner): BufferedImage = Surface.makeRasterN32Premul(width, height).use { surface ->
        runner.draw(surface.canvas, width, height)
        surface.makeImageSnapshot().use { image -> ImageIO.read(image.encodeToData()!!.bytes.inputStream()) }
    }

    private fun source(): SoundSource {
        options["file"]?.let { return FileSource.open(File(it)) }
        val name = options["song"] ?: return ToneSource()
        val catalogue = File(System.getProperty("ressoa.root"), "songs/src/main/assets/songs/$name.json")
        val song = TestSongs.named(name) ?: Song.decode((if (catalogue.exists()) catalogue else File(name)).readText())
        return SongSource(song).also { source -> options["from"]?.let { source.act("seek", it) } }
    }

    private fun act(stage: LabStage, sound: SoundSource, action: Action) {
        when (action.what) {
            "effect" -> stage.show(effectId(action.value!!))
            "reduced" -> settings.reduced = action.value == "1"
            "focus" -> aim(action.value!!)
            "covered" -> cover(action.value!!)
            "screen" -> {
                place = action.value!!
                aim(place.substringBefore("+"))
                cover(place.substringAfter("+", ""))
            }
            "touch" -> {
                val (x, y, force) = action.value!!.split(",").map { it.toFloat() }
                settings.touchX = x
                settings.touchY = y
                settings.touchForce = force
            }
            else -> require(sound.act(action.what, action.value)) { "ação desconhecida: ${action.what}" }
        }
    }
}
