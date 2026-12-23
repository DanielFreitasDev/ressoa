package app.ressoa.visual.lab

import app.ressoa.engine.SongCompiler
import app.ressoa.theory.Song
import app.ressoa.visual.ConstellationEffect
import app.ressoa.visual.StageTheme
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.RenderTexture
import java.io.File
import kotlin.math.min

/**
 * Retratos de músicas do catálogo lado a lado, um por célula, sem som nenhum: serve para ver se cada uma tem mesmo o seu desenho.
 *
 * Uso: `dark|light 1440x3120 colunas folha.png id1,id2,...`
 */
object PortraitMain {
    @JvmStatic
    fun main(args: Array<String>) {
        require(args.size == 5) { "uso: dark|light 1440x3120 colunas folha.png id1,id2,..." }
        val theme = StageTheme.valueOf(args[0].uppercase())
        val (width, height) = args[1].split("x").map { it.toInt() }
        val sheet = ContactSheet(args[2].toInt(), CELL)
        LabContext().use {
            val gl = LabGl()
            val target = RenderTexture(gl, width, height, Gl.RGBA8)
            val grabber = FrameGrabber(gl, target)
            for (id in args[4].split(",")) {
                val file = File(System.getProperty("ressoa.root"), "songs/src/main/assets/songs/$id.json")
                val score = SongCompiler.compile(Song.decode(file.readText())).score
                ConstellationEffect.portrait(gl, score, theme, width, height, min(width, height) / 411f, target.framebuffer)
                sheet.add(id, grabber.image())
            }
            target.delete()
        }
        sheet.save(File(args[3]).also { it.absoluteFile.parentFile.mkdirs() })
    }

    private const val CELL = 480
}
