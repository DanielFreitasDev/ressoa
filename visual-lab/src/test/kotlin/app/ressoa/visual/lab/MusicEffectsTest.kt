package app.ressoa.visual.lab

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.SongCompiler
import app.ressoa.engine.SoundBank
import app.ressoa.theory.Note
import app.ressoa.theory.Pitch
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import app.ressoa.visual.ConstellationEffect
import app.ressoa.visual.EffectId
import app.ressoa.visual.Effects
import app.ressoa.visual.GlEffect
import app.ressoa.visual.SoundFrame
import app.ressoa.visual.StageSettings
import app.ressoa.visual.StageTheme
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.RenderTexture
import org.junit.AfterClass
import org.junit.BeforeClass
import java.awt.image.BufferedImage
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Rio de notas, Aurora, Dunas e Constelação, desenhados na placa de vídeo com o motor de verdade. */
class MusicEffectsTest {
    private val effects = listOf(EffectId.RIVER, EffectId.AURORA, EffectId.DUNES, EffectId.CONSTELLATION)

    private fun play(song: Song) = SongSource(song, SoundBank({ error("$it: as músicas de teste não usam gravações") }))

    private inner class Scene(val gl: Gl, id: EffectId, theme: StageTheme = StageTheme.DARK, val width: Int = 270, val height: Int = 585) {
        val settings = StageSettings().apply {
            this.theme = theme
            density = width / 411f
        }
        val target = RenderTexture(gl, width, height, Gl.RGBA8)
        val grabber = FrameGrabber(gl, target)
        val effect: GlEffect = Effects.createGl(id).also {
            it.create(gl)
            it.resize(width, height)
        }

        /** As áreas que a tela Frequência cobre no celular, em pé. */
        fun likeTheApp() = apply {
            val k = width / 1440f
            floatArrayOf(0f, 285f, 1440f, 1540f).forEachIndexed { i, v -> settings.focus[i] = v * k }
            covers.forEachIndexed { n, area -> area.forEachIndexed { i, v -> settings.covered[n][i] = v * k } }
            settings.coveredCount = covers.size
        }

        fun draw(frame: SoundFrame) {
            effect.draw(frame, settings, target.framebuffer)
            assertEquals(Gl.NO_ERROR, gl.getError())
        }

        /** Desenha [seconds] de [source] e entrega cada quadro a [each]. */
        fun run(source: SoundSource, seconds: Double, fps: Int = 60, each: (SoundFrame) -> Unit = {}) {
            repeat((seconds * fps).toInt()) {
                val frame = source.next(AudioEngine.SAMPLE_RATE / fps)
                draw(frame)
                each(frame)
            }
        }

        fun close() {
            effect.destroy()
            target.delete()
        }
    }

    private fun onGpu(body: (Gl) -> Unit) = body(gl)

    private fun light(image: BufferedImage): Float {
        var sum = 0L
        val pixels = image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
        for (p in pixels) sum += (p shr 16 and 255) + (p shr 8 and 255) + (p and 255)
        return sum / (pixels.size * 765f)
    }

    /** Parte da tela em que as duas imagens são claramente diferentes. */
    private fun different(a: BufferedImage, b: BufferedImage): Float {
        val p = a.getRGB(0, 0, a.width, a.height, null, 0, a.width)
        val q = b.getRGB(0, 0, b.width, b.height, null, 0, b.width)
        return p.indices.count { i -> (0..16 step 8).any { abs((p[i] shr it and 255) - (q[i] shr it and 255)) > 24 } } / p.size.toFloat()
    }

    @Test
    fun `assenta e fica parado quando o som acaba`() = onGpu { gl ->
        for (id in effects) play(TestSongs.calm()).use { source ->
            val scene = Scene(gl, id)
            scene.run(source, 3.0)
            assertTrue(!scene.effect.resting, "$id dorme com a música tocando")
            source.act("pause", null)
            scene.run(source, 14.0)
            assertTrue(scene.effect.resting, "$id não assenta depois da pausa")
            val before = scene.grabber.image()
            scene.run(source, 1.0)
            assertTrue(different(before, scene.grabber.image()) < 0.002f, "$id se mexe em silêncio")
            scene.close()
        }
    }

    @Test
    fun `nota de faixa calada nao aparece no rio nem no ceu`() = onGpu { gl ->
        val song = TestSongs.calm()
        val melody = song.tracks.indexOfFirst { it.role == Role.MELODY }
        fun picture(id: EffectId, muted: List<Int>): BufferedImage = play(song).use { source ->
            muted.forEach { source.act("mute", "$it") }
            val scene = Scene(gl, id)
            scene.run(source, 6.0)
            scene.grabber.image().also { scene.close() }
        }
        val empty = picture(EffectId.RIVER, song.tracks.indices.toList())
        val full = picture(EffectId.RIVER, emptyList())
        val without = picture(EffectId.RIVER, listOf(melody))
        val onlyMelody = picture(EffectId.RIVER, song.tracks.indices - melody)
        assertTrue(different(full, empty) > 0.04f, "o rio com notas quase não difere do vazio")
        assertTrue(different(onlyMelody, empty) > 0.004f)
        assertTrue(different(without, full) > 0.004f)

        // Sem faixa nenhuma, o rio é só a placa e o fio: o mesmo de antes de a música começar.
        val still = Scene(gl, EffectId.RIVER)
        play(song).use { source ->
            song.tracks.indices.forEach { source.act("mute", "$it") }
            source.act("pause", null)
            still.run(source, 0.5)
        }
        assertTrue(different(empty, still.grabber.image()) < 0.02f, "sobrou nota de faixa calada")
        still.close()

        // Com tudo calado o céu fica como estava antes de a música começar. Só com a melodia, as estrelas e os fios acendem.
        val dark = Scene(gl, EffectId.CONSTELLATION)
        play(song).use { source ->
            source.act("pause", null)
            dark.run(source, 1.0)
        }
        val before = dark.grabber.image()
        dark.close()
        val unlit = picture(EffectId.CONSTELLATION, song.tracks.indices.toList())
        val lit = picture(EffectId.CONSTELLATION, song.tracks.indices - melody)
        assertTrue(different(lit, before) > 0.004f, "o céu não acende com a melodia")
        assertTrue(different(unlit, before) < 0.001f, "nota de faixa calada apareceu no céu")
    }

    /** Quanto da tela muda, em média, a cada quarto de segundo. */
    private fun Scene.motion(source: SoundSource, seconds: Double): Float {
        var before = grabber.image()
        var sum = 0f
        val steps = (seconds * 4).toInt()
        repeat(steps) {
            run(source, 0.25)
            val now = grabber.image()
            sum += different(before, now)
            before = now
        }
        return sum / steps
    }

    @Test
    fun `o ceu responde a uma nota so e a musica com a melodia calada`() = onGpu { gl ->
        for (theme in StageTheme.entries) {
            val alone = Scene(gl, EffectId.CONSTELLATION, theme)
            val one = ToneSource().use { source ->
                source.act("hz", "220")
                alone.run(source, 0.5)
                val empty = alone.grabber.image()
                source.act("play", null)
                alone.run(source, 1.5)
                assertTrue(different(empty, alone.grabber.image()) > 0.015f, "$theme: uma nota quase não acende o céu")
                alone.motion(source, 2.0)
            }
            alone.close()
            val song = TestSongs.calm()
            val muted = play(song).use { source ->
                source.act("mute", "${song.tracks.indexOfFirst { it.role == Role.MELODY }}")
                val scene = Scene(gl, EffectId.CONSTELLATION, theme)
                scene.run(source, 2.0)
                scene.motion(source, 3.0).also { scene.close() }
            }
            println("céu $theme: muda %.1f%% com uma nota e %.1f%% sem a melodia".format(one * 100, muted * 100))
            assertTrue(one > 0.004f, "$theme: com uma nota o céu fica parado: $one")
            assertTrue(muted > 0.008f, "$theme: sem a melodia o céu fica parado: $muted")
        }
    }

    @Test
    fun `as dunas copiam o som no primeiro segundo`() = onGpu { gl ->
        for (theme in StageTheme.entries) play(TestSongs.calm()).use { source ->
            source.act("pause", null)
            val scene = Scene(gl, EffectId.DUNES, theme)
            scene.run(source, 0.2)
            val asleep = scene.grabber.image()
            source.act("play", null)
            scene.run(source, 1.2)
            val awake = different(asleep, scene.grabber.image())
            println("dunas $theme: %.0f%% da tela mudou em 1,2 s".format(awake * 100))
            assertTrue(awake > 0.77f, "$theme: só ${awake * 100}% da tela respondeu ao som")
            scene.close()
        }
    }

    @Test
    fun `cada musica comeca com as dobras dela na aurora`() = onGpu { gl ->
        val (one, other) = listOf("uma", "outra").map { id ->
            play(TestSongs.calm().copy(id = id)).use { source ->
                val scene = Scene(gl, EffectId.AURORA)
                scene.run(source, 2.0)
                scene.grabber.image().also { scene.close() }
            }
        }
        assertTrue(different(one, other) > 0.05f, "duas músicas começam com o mesmo véu")
    }

    @Test
    fun `nenhuma cor aparece no rio antes de a nota soar`() = onGpu { gl ->
        val beat = Song.PPQ
        val song = TestSongs.calm().let { calm ->
            val bass = calm.tracks.first { it.role == Role.BASS }
            val melody = calm.tracks.first { it.role == Role.MELODY }
            // A nota aguda já soa: no silêncio o rio inteiro perde a cor, e a gota adiantada não apareceria.
            calm.copy(
                id = "teste-espera",
                tracks = listOf(
                    melody.copy(notes = listOf(Note(0, 8 * beat, 88, 100))),
                    bass.copy(notes = listOf(Note(4 * beat, 4 * beat, 45, 110))),
                ),
            )
        }
        play(song).use { source ->
            val scene = Scene(gl, EffectId.RIVER)
            val starts = 4 * 60 / 76.0
            var early = 0
            // Do momento em que a gota encosta no fio até dois quadros antes do som.
            scene.run(source, starts - 0.4)
            repeat(21) {
                scene.run(source, 1 / 60.0)
                early = max(early, colored(scene.grabber.image(), scene.width * 2 / 5))
            }
            scene.run(source, 0.5)
            val playing = colored(scene.grabber.image(), scene.width * 2 / 5)
            println("rio: $early pontos coloridos antes da nota e $playing com ela")
            assertTrue(playing > 200, "a nota quase não tem cor: $playing pontos")
            assertTrue(early < playing * 0.02, "$early pontos já tinham cor antes da nota")
            scene.close()
        }
    }

    private fun hasColor(p: Int): Boolean {
        val parts = intArrayOf(p shr 16 and 255, p shr 8 and 255, p and 255)
        return parts.max() - parts.min() > 40
    }

    /** Quantos pontos têm cor nas primeiras [width] colunas, onde fica o grave. */
    private fun colored(image: BufferedImage, width: Int): Int =
        image.getRGB(0, 0, width, image.height, null, 0, width).count { hasColor(it) }

    /** Parte de um retângulo, em pixels da tela de 1440, com pontos coloridos. */
    private fun colorIn(image: BufferedImage, left: Int, top: Int, right: Int, bottom: Int): Float {
        val k = image.width / 1440f
        val w = ((right - left) * k).toInt()
        val h = ((bottom - top) * k).toInt()
        return image.getRGB((left * k).toInt(), (top * k).toInt(), w, h, null, 0, w).count { hasColor(it) } / (w * h).toFloat()
    }

    /** O quanto a mancha de cor mais cheia da tela é cheia: perto de 1 em uma estrela acesa, e baixo em grãos soltos. */
    private fun fullest(image: BufferedImage): Float {
        val size = 7
        val row = IntArray(image.width * image.height)
        image.getRGB(0, 0, image.width, image.height, row, 0, image.width)
        var best = 0
        for (y in 0 until image.height - size step 2) for (x in 0 until image.width - size step 2) {
            var found = 0
            for (dy in 0 until size) for (dx in 0 until size) if (hasColor(row[(y + dy) * image.width + x + dx])) found++
            best = max(best, found)
        }
        return best / (size * size).toFloat()
    }

    @Test
    fun `enquanto a melodia nao entra outra voz acende estrelas`() = onGpu { gl ->
        val wait = 4 * 4 * Song.PPQ
        val song = TestSongs.calm().let { calm ->
            calm.copy(id = "teste-entrada", lengthTicks = calm.lengthTicks + wait, tracks = calm.tracks.map { track ->
                if (track.role != Role.MELODY) track else track.copy(notes = track.notes.map { it.copy(start = it.start + wait) })
            })
        }
        for (theme in StageTheme.entries) play(song).use { source ->
            val scene = Scene(gl, EffectId.CONSTELLATION, theme, 540, 1170).likeTheApp()
            source.act("pause", null)
            scene.run(source, 0.5)
            val asleep = fullest(scene.grabber.image())
            source.act("play", null)
            scene.run(source, 2.0)
            val lit = fullest(scene.grabber.image())
            println("céu $theme: a mancha mais cheia tem %.0f%% de cor antes do som e %.0f%% depois".format(asleep * 100, lit * 100))
            assertTrue(asleep < 0.1f, "$theme: já havia estrela acesa antes do som")
            assertTrue(lit > 0.8f, "$theme: só poeira enquanto a melodia não entra: $lit")
            scene.close()
        }
    }

    /** Quantas estrelas acesas há: manchas claras e cheias. Os fios entre elas são finos, e a poeira é feita de grãos soltos. */
    private fun stars(image: BufferedImage): Int {
        val bright = BooleanArray(image.width * image.height)
        image.getRGB(0, 0, image.width, image.height, null, 0, image.width).forEachIndexed { i, p ->
            bright[i] = (p shr 16 and 255) + 2 * (p shr 8 and 255) + (p and 255) > 4 * 150
        }
        val size = 7
        var found = 0
        for (y in 0 until image.height - size) for (x in 0 until image.width - size) {
            val full = (0 until size * size).count { bright[(y + it / size) * image.width + x + it % size] }
            if (full < size * size * 0.8f) continue
            found++
            // Esta já foi contada.
            for (v in y until min(image.height, y + 3 * size)) {
                for (u in max(0, x - 2 * size) until min(image.width, x + 3 * size)) bright[v * image.width + u] = false
            }
        }
        return found
    }

    /** A cena anda na metade da velocidade, e a música não: parte das notas ligeiras ficava sem estrela. */
    @Test
    fun `com efeitos reduzidos, cada nota ligeira ainda acende a estrela dela`() = onGpu { gl ->
        fun lit(calm: Boolean): Int {
            val scene = Scene(gl, EffectId.CONSTELLATION, width = 720, height = 1560).likeTheApp()
            scene.settings.reduced = calm
            // Dez notas por segundo, que ficam soando.
            for (i in 0 until 180) scene.draw(SoundFrame().apply {
                delta = 1f / 60
                playing = true
                voiceCount = min(NOTES, i / 6 + 1)
                for (n in 0 until voiceCount) voices[n].apply {
                    id = n + 1
                    hz = Pitch.midiToHz(57.0 + n * 7 % 24)
                    level = 0.6f
                    velocity = 0.8f
                    age = (i - n * 6) / 60f
                }
            })
            return stars(scene.grabber.image()).also { scene.close() }
        }
        val whole = lit(calm = false)
        val calm = lit(calm = true)
        println("céu com $NOTES notas ligeiras: $whole estrelas, e $calm com efeitos reduzidos")
        assertTrue(whole > NOTES * 0.8, "só $whole estrelas para $NOTES notas")
        assertTrue(calm >= whole * 0.9, "faltam estrelas com efeitos reduzidos: $calm contra $whole")
    }

    @Test
    fun `a poeira do ceu some aos poucos antes da borda do palco`() = onGpu { gl ->
        for (theme in StageTheme.entries) {
            val scene = Scene(gl, EffectId.CONSTELLATION, theme, 720, 1560).likeTheApp()
            repeat(30) { scene.draw(SoundFrame().apply { delta = 1f / 60 }) }
            val image = scene.grabber.image()
            val stage = scene.settings.focus
            // Grãos são pontos que destoam dos vizinhos de cima e de baixo; os riscos da placa correm deitados.
            fun dust(left: Float, top: Float, right: Float, bottom: Float): Float {
                var found = 0
                for (y in top.toInt() until bottom.toInt()) for (x in left.toInt() until right.toInt()) {
                    fun g(dy: Int) = image.getRGB(x, y + dy) shr 8 and 255
                    if (abs(2 * g(0) - g(-3) - g(3)) > 36) found++
                }
                return found / ((right - left) * (bottom - top))
            }
            // A via láctea sai do palco pelo alto, à direita, e por baixo, à esquerda.
            val middle = (stage[0] + stage[2]) / 2
            val edge = dust(middle, stage[1] + 4, stage[2] - 1, stage[1] + 24) + dust(1f, stage[3] - 24, middle, stage[3] - 4)
            val inside = dust(middle, stage[1] + 150, stage[2] - 1, stage[1] + 170) + dust(1f, stage[3] - 170, middle, stage[3] - 150)
            println("céu $theme: poeira em %.3f%% na borda e em %.3f%% mais para dentro".format(edge * 50, inside * 50))
            assertTrue(inside > 0.002f, "$theme: não há poeira no céu")
            assertTrue(edge < inside * 0.12f, "$theme: a poeira acaba em uma linha reta na borda: $edge contra $inside")
            scene.close()
        }
    }

    @Test
    fun `no drop a aurora se desfaz antes do titulo e dos icones`() = onGpu { gl ->
        for (theme in StageTheme.entries) play(TestSongs.electronic()).use { source ->
            source.act("seek", "18.5")
            val scene = Scene(gl, EffectId.AURORA, theme, 540, 1170).likeTheApp()
            var under = 0f
            var stage = 0f
            repeat(12) {
                scene.run(source, 0.25)
                val image = scene.grabber.image()
                under = max(under, max(colorIn(image, 0, 0, 400, 290), colorIn(image, 660, 0, 1440, 325)))
                stage = max(stage, colorIn(image, 0, 500, 1440, 1400))
            }
            println("aurora $theme: cor em %.2f%% atrás do texto e em %.0f%% do palco".format(under * 100, stage * 100))
            assertTrue(stage > 0.2f, "$theme: o véu sumiu do palco: $stage")
            assertTrue(under < 0.003f, "$theme: o véu passa por trás do título ou dos ícones: $under")
            scene.close()
        }
    }

    @Test
    fun `nenhum prato do rio sai pela beira da tela`() = onGpu { gl ->
        val calm = TestSongs.calm()
        val kit = TestSongs.electronic().tracks.first { it.role == Role.DRUMS }.timbre
        val hats = List(64) { Note(it * Song.PPQ / 2, Song.PPQ / 4, if (it % 4 == 3) 46 else 42, 120) }
        fun song(notes: List<Note>) = calm.copy(id = "teste-pratos", tracks = listOf(Track(Role.DRUMS, kit, notes)))
        fun at(notes: List<Note>): BufferedImage = play(song(notes)).use { source ->
            val scene = Scene(gl, EffectId.RIVER, StageTheme.LIGHT, 720, 1560).likeTheApp()
            source.act("pause", null)
            scene.run(source, 0.5)
            scene.grabber.image().also { scene.close() }
        }
        val with = at(hats)
        val without = at(hats.takeLast(1))
        fun changed(x: Int) = (0 until with.height).count { y ->
            abs((with.getRGB(x, y) shr 8 and 255) - (without.getRGB(x, y) shr 8 and 255)) > 12
        }
        val edge = (with.width - 2 until with.width).maxOf(::changed)
        val inside = (with.width * 3 / 4 until with.width - 2).maxOf(::changed)
        println("rio: os pratos tomam $inside pontos de uma coluna no leito e $edge na beira da tela")
        assertTrue(inside > 60, "os pratos quase não aparecem: $inside")
        assertTrue(edge == 0, "a beira da tela corta pratos ao meio: $edge pontos")
    }

    @Test
    fun `o fio do rio vai de borda a borda em pe, e deitado acaba onde comecam os controles`() = onGpu { gl ->
        /** Em quantas das colunas de [from] a [to] o fio aparece: só ele escurece a placa de um ponto para o outro. */
        fun seen(image: BufferedImage, from: Int, to: Int) = (from until to).count { x ->
            (1 until image.height).any { y -> abs((image.getRGB(x, y) shr 8 and 255) - (image.getRGB(x, y - 1) shr 8 and 255)) > 25 }
        }
        for (theme in StageTheme.entries) play(TestSongs.calm()).use { source ->
            source.act("pause", null)
            val upright = Scene(gl, EffectId.RIVER, theme, 720, 1560).likeTheApp()
            upright.run(source, 0.5)
            assertEquals(720, seen(upright.grabber.image(), 0, 720), "$theme, em pé")
            upright.close()

            // Deitado: a barra das áreas de um lado e o painel do outro.
            val lying = Scene(gl, EffectId.RIVER, theme, 1560, 720)
            lying.settings.apply {
                density = 1560 / 832f
                floatArrayOf(157f, 142f, 885f, 675f).copyInto(focus)
                floatArrayOf(0f, 0f, 172f, 720f).copyInto(covered[0])
                floatArrayOf(870f, 0f, 1560f, 720f).copyInto(covered[1])
                coveredCount = 2
            }
            lying.run(source, 0.5)
            val image = lying.grabber.image()
            assertEquals(0, seen(image, 0, 150), "$theme: o fio passa por baixo das áreas")
            assertEquals(0, seen(image, 890, 1560), "$theme: o fio passa por baixo do painel")
            assertEquals(680, seen(image, 180, 860), "$theme: falta fio no palco")
            lying.close()
        }
    }

    @Test
    fun `em trecho calmo a nota mais forte colore as dunas`() = onGpu { gl ->
        val calm = TestSongs.calm()
        val soft = calm.copy(id = "teste-baixinho", tracks = calm.tracks.filter { it.role == Role.HARMONY }.map { track ->
            track.copy(notes = track.notes.map { it.copy(velocity = 45) })
        })
        for (theme in StageTheme.entries) play(soft).use { source ->
            val scene = Scene(gl, EffectId.DUNES, theme, 540, 1170).likeTheApp()
            var level = 0f
            scene.run(source, 2.5) { level = max(level, it.level) }
            val color = colorIn(scene.grabber.image(), 0, 285, 1440, 1540)
            println("dunas $theme: cor em %.0f%% do palco com um acorde fraco, de volume %.3f".format(color * 100, level))
            assertTrue(color > 0.05f, "$theme: areia sem cor com música tocando: $color")
            scene.close()
        }
    }

    @Test
    fun `no claro a areia sem cor nao escurece quando a musica toca`() = onGpu { gl ->
        val calm = TestSongs.calm()
        val bass = calm.copy(id = "teste-so-baixo", tracks = calm.tracks.filter { it.role == Role.BASS })
        play(bass).use { source ->
            source.act("pause", null)
            val scene = Scene(gl, EffectId.DUNES, StageTheme.LIGHT, 540, 1170).likeTheApp()
            scene.run(source, 0.2)
            val asleep = plainSand(scene.grabber.image())
            source.act("play", null)
            scene.run(source, 5.0)
            val awake = plainSand(scene.grabber.image())
            println("dunas no claro: areia sem cor com brilho %.0f em silêncio e %.0f com som".format(asleep, awake))
            assertTrue(awake > asleep * 0.85f, "a areia sem cor escurece com o som: de $asleep para $awake")
            scene.close()
        }
    }

    /** Brilho médio, de 0 a 255, dos pontos sem cor que não são a placa clara. */
    private fun plainSand(image: BufferedImage): Float {
        val pixels = image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
        var sum = 0L
        var count = 0
        for (p in pixels) {
            val brightness = ((p shr 16 and 255) + (p shr 8 and 255) + (p and 255)) / 3
            if (brightness > 170 || hasColor(p)) continue
            sum += brightness
            count++
        }
        return sum.toFloat() / max(count, 1)
    }

    @Test
    fun `cada quadro cabe no tempo e a qualidade menor custa menos`() = onGpu { gl ->
        for (id in effects) {
            // As duas desenham o mesmo quadro, uma atrás da outra: outro programa na placa atrasa as duas igual.
            val scenes = listOf(1f, 0.3f).map { quality ->
                Scene(gl, id, width = 1440, height = 3120).apply { settings.quality = quality } to GpuClock()
            }
            play(TestSongs.electronic()).use { source ->
                source.act("seek", "18")
                repeat(180) {
                    val frame = source.next(AudioEngine.SAMPLE_RATE / 60)
                    for ((scene, clock) in scenes) clock.measure { scene.draw(frame) }
                }
            }
            val spent = scenes.map { (scene, clock) -> clock.median.also { clock.close(); scene.close() } }
            println("$id: %.2f ms inteiro, %.2f ms no mínimo".format(spent[0], spent[1]))
            assertTrue(spent[0] < 4.0, "$id leva ${spent[0]} ms por quadro")
            assertTrue(spent[1] < spent[0] * 0.92, "$id não alivia com a qualidade menor: $spent")
        }
    }

    @Test
    fun `o retrato e sempre o mesmo para a mesma musica e diferente entre musicas`() = onGpu { gl ->
        fun portrait(song: Song, width: Int, height: Int): BufferedImage {
            val target = RenderTexture(gl, width, height, Gl.RGBA8)
            val score = SongCompiler.compile(song).score
            ConstellationEffect.portrait(gl, score, StageTheme.DARK, width, height, width / 411f, target.framebuffer)
            return FrameGrabber(gl, target).image().also { target.delete() }
        }
        val calm = portrait(TestSongs.calm(), 540, 1170)
        assertEquals(0f, different(calm, portrait(TestSongs.calm(), 540, 1170)))
        assertTrue(different(calm, portrait(TestSongs.electronic(), 540, 1170)) > 0.01f)
        // Deitado e quadrado também: o papel de parede pode ter qualquer formato.
        for ((w, h) in listOf(1170 to 540, 600 to 600)) assertTrue(light(portrait(TestSongs.calm(), w, h)) > 0.01f)
    }

    companion object {
        private const val NOTES = 20

        /** Título, ícones e painel, em pixels de uma tela de 1440. */
        private val covers = listOf(
            floatArrayOf(0f, 0f, 400f, 271f), floatArrayOf(660f, 0f, 1440f, 308f), floatArrayOf(0f, 1540f, 1440f, 3120f),
        )

        /** Um contexto para a classe inteira: com um segundo no mesmo processo, o driver da NVIDIA recusa os comandos. */
        private lateinit var context: LabContext
        private lateinit var gl: Gl

        @BeforeClass
        @JvmStatic
        fun open() {
            context = LabContext()
            context.needsCard()
            gl = LabGl()
        }

        @AfterClass
        @JvmStatic
        fun close() = context.close()
    }
}
