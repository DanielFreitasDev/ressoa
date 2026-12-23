package app.ressoa.visual.lab

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.SpeakerGuard
import app.ressoa.engine.ToneSettings
import app.ressoa.engine.ToneVoice
import app.ressoa.engine.WaveKind
import app.ressoa.visual.GlEffect
import app.ressoa.visual.PlateEffect
import app.ressoa.visual.SoundProbe
import app.ressoa.visual.StageSettings
import app.ressoa.visual.StageTheme
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.RenderTexture
import java.awt.image.BufferedImage
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.imageio.ImageIO

/**
 * Desenha um efeito com o som do motor de verdade e salva quadros.
 *
 * Exemplo: `--effect plate --theme dark --tone "60 sine; 0.8 play; 2.5 stop" --size 1440x1750 --at 0.2,1,2,3 --out /tmp/quadros`
 *
 * O roteiro (`--script`) é uma lista de `segundo ação valor`, separada por ponto e vírgula. Ações: play, stop, hz, wave, gain, hz2.
 */
fun main(args: Array<String>) {
    val options = args.toList().windowed(2, 2).associate { it[0].removePrefix("--") to it[1] }
    val (width, height) = (options["size"] ?: "1440x1750").split("x").map { it.toInt() }
    val themes = (options["theme"] ?: "dark").split(",").map { StageTheme.valueOf(it.uppercase()) }
    val times = (options["at"] ?: "0,0.3,1,2").split(",").map { it.toDouble() }
    val out = File(options["out"] ?: error("informe --out")).also { it.mkdirs() }
    val fps = (options["fps"] ?: "120").toInt()
    val script = (options["script"] ?: "0 hz 60; 0.2 play").split(";").map { it.trim() }.filter { it.isNotEmpty() }.map {
        val parts = it.split(Regex("\\s+"))
        Action(parts[0].toDouble(), parts[1], parts.getOrNull(2))
    }.sortedBy { it.at }

    LabContext().use {
        val gl = LabGl()
        println("placa: ${gl.getString(Gl.RENDERER)} | ${gl.getString(Gl.VERSION)}")
        for (theme in themes) {
            val effect = effectFor(options["effect"] ?: "plate")
            render(gl, effect, theme, width, height, times, script, fps, out, options)
        }
    }
}

private class Action(val at: Double, val what: String, val value: String?)

private fun effectFor(name: String): GlEffect = when (name) {
    "plate" -> PlateEffect()
    else -> error("efeito desconhecido: $name")
}

private fun render(
    gl: Gl, effect: GlEffect, theme: StageTheme, width: Int, height: Int, times: List<Double>, script: List<Action>, fps: Int, out: File,
    options: Map<String, String>,
) {
    val target = RenderTexture(gl, width, height, Gl.RGBA8)
    val settings = StageSettings().apply {
        this.theme = theme
        density = width / 411f
        quality = options["quality"]?.toFloat() ?: 1f
        options["focus"]?.split(",")?.forEachIndexed { i, v -> focus[i] = v.toFloat() }
        options["covered"]?.split("/")?.forEachIndexed { i, r -> r.split(",").forEachIndexed { k, v -> covered[i][k] = v.toFloat() }; coveredCount = i + 1 }
    }
    AudioEngine().use { engine ->
        engine.setGuard(SpeakerGuard(enabled = false))
        val probe = SoundProbe(engine)
        effect.create(gl)
        effect.resize(width, height)
        val perFrame = AudioEngine.SAMPLE_RATE / fps
        val pending = script.toMutableList()
        val shots = times.sorted().toMutableList()
        var time = 0.0
        var spent = 0L
        var frames = 0
        while (shots.isNotEmpty()) {
            while (pending.isNotEmpty() && pending.first().at <= time) apply(engine, pending.removeAt(0))
            engine.render(perFrame)
            val sound = probe.update(engine.frames, 1f / fps)
            val start = System.nanoTime()
            effect.draw(sound, settings, target.framebuffer)
            org.lwjgl.opengles.GLES20.glFinish()
            spent += System.nanoTime() - start
            frames++
            val error = gl.getError()
            check(error == Gl.NO_ERROR) { "erro do OpenGL: 0x${error.toString(16)} em $time s" }
            if (time >= shots.first() - 1e-9) {
                val name = "${effect.id.name.lowercase()}-${theme.name.lowercase()}-${"%06.2f".format(java.util.Locale.ROOT, shots.removeAt(0))}.png"
                save(gl, target, File(out, name))
            }
            time += 1.0 / fps
        }
        println("${effect.id} ${theme.name}: $frames quadros, ${"%.2f".format(spent / 1e6 / frames)} ms por quadro na placa do computador")
        effect.destroy()
    }
    target.delete()
}

private fun apply(engine: AudioEngine, action: Action) {
    fun voice(i: Int, change: (ToneVoice) -> ToneVoice) = engine.updateTone { t ->
        val voices = t.voices.toMutableList()
        while (voices.size <= i) voices += ToneVoice(gain = voices[0].gain)
        voices[i] = change(voices[i])
        t.copy(voices = voices)
    }
    when (action.what) {
        "play" -> engine.playTone(true)
        "stop" -> engine.playTone(false)
        "hz" -> voice(0) { it.copy(hz = action.value!!.toDouble()) }
        "hz2" -> voice(1) { it.copy(hz = action.value!!.toDouble()) }
        "gain" -> voice(0) { it.copy(gain = action.value!!.toFloat()) }
        "wave" -> voice(0) { it.copy(wave = WaveKind.valueOf(action.value!!.uppercase())) }
        else -> error("ação desconhecida: ${action.what}")
    }
    require(engine.tone.value.voices.size <= ToneSettings.MAX_VOICES)
}

private fun save(gl: Gl, target: RenderTexture, file: File) {
    val w = target.width
    val h = target.height
    val pixels = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
    gl.bindFramebuffer(Gl.FRAMEBUFFER, target.framebuffer)
    gl.readPixels(0, 0, w, h, Gl.RGBA, Gl.UNSIGNED_BYTE, pixels)
    val image = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
    for (y in 0 until h) for (x in 0 until w) {
        val at = ((h - 1 - y) * w + x) * 4
        image.setRGB(x, y, ((pixels.get(at).toInt() and 0xFF) shl 16) or ((pixels.get(at + 1).toInt() and 0xFF) shl 8) or (pixels.get(at + 2).toInt() and 0xFF))
    }
    ImageIO.write(image, "png", file)
}
