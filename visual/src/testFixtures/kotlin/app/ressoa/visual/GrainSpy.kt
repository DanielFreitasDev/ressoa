package app.ressoa.visual

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.SoundBank
import app.ressoa.theory.Kit
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.SectionMark
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMark
import app.ressoa.theory.Track
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.GlProgram
import app.ressoa.visual.gl.RenderTexture
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Fica entre um efeito e a placa de vídeo e, a cada desenho de grãos, pergunta à placa o que ela leu. Serve no laboratório e no aparelho:
 * cada driver trata do seu jeito um grão estragado, e já houve monte de grãos no meio do palco que só um dos dois mostrava.
 */
class GrainSpy(private val real: Gl) : Gl by real {
    /** Perguntar custa um desenho e uma leitura a mais: quem testa escolhe os quadros. */
    var watching = false

    /** Um texto por desenho em que algum grão chegou estragado, e quantos grãos foram conferidos ao todo. */
    val lost = ArrayList<String>()
    var checked = 0L
        private set

    private val page = RenderTexture(real, ROW, ROWS, Gl.RGBA8, Gl.NEAREST)
    private val question = GlProgram.draw(real, VERTEX, "flat in vec4 vAnswer;\nout vec4 oColor;\nvoid main() { oColor = vAnswer; }\n")
    private val answer = ByteBuffer.allocateDirect(ROW * ROWS * 4).order(ByteOrder.nativeOrder())

    // O efeito não pode notar a pergunta: tudo que ela muda volta a ser como ele deixou.
    private var program = 0
    private var reading = 0
    private var drawing = 0
    private var blending = false
    private val view = IntArray(4)

    override fun useProgram(program: Int) {
        this.program = program
        real.useProgram(program)
    }

    override fun bindFramebuffer(target: Int, id: Int) {
        if (target != Gl.DRAW_FRAMEBUFFER) reading = id
        if (target != Gl.READ_FRAMEBUFFER) drawing = id
        real.bindFramebuffer(target, id)
    }

    override fun viewport(x: Int, y: Int, w: Int, h: Int) {
        intArrayOf(x, y, w, h).copyInto(view)
        real.viewport(x, y, w, h)
    }

    override fun enable(cap: Int) {
        if (cap == Gl.BLEND) blending = true
        real.enable(cap)
    }

    override fun disable(cap: Int) {
        if (cap == Gl.BLEND) blending = false
        real.disable(cap)
    }

    override fun drawArrays(mode: Int, first: Int, count: Int) {
        real.drawArrays(mode, first, count)
        if (watching && mode == Gl.POINTS && count > 0) ask(first, count)
    }

    private fun ask(first: Int, count: Int) {
        page.bind()
        real.disable(Gl.BLEND)
        real.clearColor(0f, 0f, 0f, 0f)
        real.clear(Gl.COLOR_BUFFER_BIT)
        question.use()
        real.drawArrays(Gl.POINTS, first, count)
        answer.clear()
        real.readPixels(0, 0, ROW, ROWS, Gl.RGBA, Gl.UNSIGNED_BYTE, answer)
        var empty = 0
        var odd = 0
        var silent = 0
        // No emulador o número do vértice recomeça do zero em cada desenho, e as respostas mudam de lugar junto.
        val from = if (answer.get(first * 4 + 2).toInt() != 0) first else 0
        for (i in from until from + count) {
            if (answer.get(i * 4).toInt() != 0) empty++
            if (answer.get(i * 4 + 1).toInt() != 0) odd++
            if (answer.get(i * 4 + 2).toInt() == 0) silent++
        }
        checked += count
        if (empty + odd + silent > 0) lost += "$count grãos a partir do $first: $empty zerados, $odd sem número, $silent sem resposta"

        if (blending) real.enable(Gl.BLEND)
        real.bindFramebuffer(Gl.READ_FRAMEBUFFER, reading)
        real.bindFramebuffer(Gl.DRAW_FRAMEBUFFER, drawing)
        real.viewport(view[0], view[1], view[2], view[3])
        real.useProgram(program)
    }

    fun delete() {
        page.delete()
        question.delete()
    }

    companion object {
        private const val ROW = 512
        private const val ROWS = 640
        private const val STEP = 800

        // Cada grão responde no seu próprio ponto da imagem: vermelho se leu tudo zero, verde se leu algo que não é número.
        private const val VERTEX = """
layout(location = 0) in vec4 aPlace;
layout(location = 1) in vec4 aSpeed;
flat out vec4 vAnswer;
bool odd(vec4 v) { return any(equal(floatBitsToUint(v) & 0x7f800000u, uvec4(0x7f800000u))); }
void main() {
  bool none = aPlace == vec4(0.0) && aSpeed == vec4(0.0);
  vAnswer = vec4(none, odd(aPlace) || odd(aSpeed), 1.0, 1.0);
  ivec2 at = ivec2(gl_VertexID % $ROW, gl_VertexID / $ROW);
  gl_Position = vec4((vec2(at) + 0.5) / vec2($ROW.0, $ROWS.0) * 2.0 - 1.0, 0.0, 1.0);
  gl_PointSize = 1.0;
}
"""

        /**
         * Põe o efeito [id] em cena por dois segundos de uma música cheia, da subida ao drop, nos dois temas, e devolve o que chegou
         * estragado à placa.
         */
        fun watch(id: EffectId, real: Gl, width: Int, height: Int): List<String> {
            val spy = GrainSpy(real)
            val target = RenderTexture(spy, width, height, Gl.RGBA8)
            for (look in listOf(StageTheme.DARK, StageTheme.LIGHT)) AudioEngine(SoundBank({ error("sem gravações") })).use { engine ->
                check(engine.song.load(busy))
                engine.song.play()
                engine.song.seekSeconds(DROP - 1.0)
                val probe = SoundProbe(engine)
                val settings = StageSettings().apply { theme = look; density = width / 411f }
                val effect = Effects.createGl(id)
                effect.create(spy)
                effect.resize(width, height)
                repeat(120) {
                    engine.render(STEP)
                    val frame = probe.update(engine.frames, STEP / 48_000f)
                    spy.watching = it % 40 == 39 || it == 0
                    effect.draw(frame, settings, target.framebuffer)
                }
                effect.destroy()
            }
            target.delete()
            spy.delete()
            return spy.lost
        }

        private const val BEAT = Song.PPQ
        private const val BAR = 4 * BEAT
        private const val DROP = 4 * 60.0 / 140 * 4

        /** Subida de quatro compassos e drop, a 140: todas as faixas soam juntas, e a melodia passa por muitas alturas. */
        private val busy = Song(
            id = "cheia",
            title = "Cheia",
            lengthTicks = 8 * BAR,
            tempos = listOf(TempoMark(0, 140.0)),
            sections = listOf(SectionMark(0, SectionKind.BUILD), SectionMark(4 * BAR, SectionKind.DROP)),
            tracks = listOf(
                Track(Role.MELODY, "supersaw", List(128) { Note(it * BEAT / 4, BEAT / 4 - 10, 60 + it * 7 % 29, 100) }),
                Track(Role.PAD, "organ", List(8) { Note(it * BAR, BAR - 20, 57 + it % 3 * 2, 80) }),
                Track(Role.BASS, "saw", List(64) { Note(it * BEAT / 2 + BEAT / 4, BEAT / 4, 33 + it / 8 % 3 * 2, 110) }),
                Track(Role.DRUMS, Kit.TR909.id, List(32) { Note(it * BEAT, 60, 36, 120) } + List(64) { Note(it * BEAT / 2, 60, 42, 100) }),
            ),
        )
    }
}
