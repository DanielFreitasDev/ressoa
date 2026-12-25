package app.ressoa.visual.lab

import app.ressoa.engine.SoundBank
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.SectionMark
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMark
import app.ressoa.theory.Track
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
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertTrue

/** Lissajous, Cordas, Formas e Fogos na placa de vídeo, com o motor de verdade: o que se mede sem olhar. */
class NoteEffectsTest {
    private val effects = listOf(EffectId.LISSAJOUS, EffectId.STRINGS, EffectId.SHAPES, EffectId.FIREWORKS)

    private fun play(song: Song) = SongSource(song, SoundBank({ error("$it: as músicas de teste não usam gravações") }))

    private inner class Stage(id: EffectId, val theme: StageTheme, val width: Int, val height: Int) : AutoCloseable {
        val settings = StageSettings().apply { theme = this@Stage.theme; density = width / 411f }
        val effect: GlEffect = Effects.createGl(id).also { it.create(gl); it.resize(width, height) }
        private val target = RenderTexture(gl, width, height, Gl.RGBA8)
        private val grabber = FrameGrabber(gl, target)

        fun step(sound: SoundSource) = effect.draw(sound.next(STEP), settings, target.framebuffer)

        /** Desenha sem som nenhum. */
        fun hush(frames: Int) = repeat(frames) {
            effect.draw(SoundFrame().apply { delta = 1f / FPS }, settings, target.framebuffer)
        }

        fun image() = grabber.image()

        override fun close() {
            effect.destroy()
            target.delete()
        }
    }

    @Test
    fun `quando o som para, tudo assenta e a tela descansa`() {
        for (id in effects) for (theme in StageTheme.entries) Stage(id, theme, 360, 780).use { stage ->
            play(TestSongs.electronic()).use { sound ->
                sound.act("seek", "18")
                repeat(4 * FPS) { stage.step(sound) }
                assertTrue(!stage.effect.resting, "$id diz que descansa no meio da música")
                sound.act("pause", null)
                var waited = 0
                while (!stage.effect.resting && waited < 15 * FPS) {
                    stage.step(sound)
                    waited++
                }
                assertTrue(stage.effect.resting, "$id $theme ainda se mexe 15 s depois da pausa")
                // Quem descansa para de ser desenhado: o último quadro precisa ser igual aos que viriam.
                val before = stage.image()
                repeat(FPS) { stage.step(sound) }
                val moved = different(before, stage.image())
                println("$id $theme descansa em ${waited / FPS} s; depois disso mudam ${"%.2f".format(moved * 100)}% dos pontos")
                assertTrue(moved < 0.01, "$id $theme descansou com ${moved * 100}% da tela ainda mudando")
            }
        }
    }

    @Test
    fun `nota de faixa calada nao aparece`() {
        for (id in effects) for (theme in StageTheme.entries) {
            val open = melodyInk(id, theme, muted = false)
            val muted = melodyInk(id, theme, muted = true)
            println("$id $theme: cor da melodia em $open pontos; com a faixa calada, em $muted")
            assertTrue(open > 200, "$id $theme quase não mostra a melodia: $open pontos")
            assertTrue(muted < open * 0.01, "$id $theme mostra a faixa calada em $muted pontos")
        }
    }

    /** Formas e Fogos já ficaram quase vazios justo no ponto mais forte da música. */
    @Test
    fun `o drop tem mais cor do que a subida`() {
        for (id in listOf(EffectId.SHAPES, EffectId.FIREWORKS)) for (theme in StageTheme.entries) Stage(id, theme, 360, 780).use { stage ->
            play(TestSongs.electronic()).use { sound ->
                sound.act("seek", "13")
                val build = colored(stage, sound, 4 * FPS)
                sound.act("seek", "20")
                repeat(FPS) { stage.step(sound) }
                val drop = colored(stage, sound, 6 * FPS)
                println("$id $theme: cor em $build pontos na subida e em $drop no drop")
                assertTrue(drop > build * 1.2, "$id $theme: $drop pontos com cor no drop e $build na subida")
            }
        }
    }

    @Test
    fun `so com bateria, a subida junta a areia solta de Formas`() {
        for (theme in StageTheme.entries) {
            val quiet = Stage(EffectId.SHAPES, theme, 360, 780).use { stage -> play(roll(SectionKind.A)).use { gathered(stage, it) } }
            val build = Stage(EffectId.SHAPES, theme, 360, 780).use { stage -> play(roll(SectionKind.BUILD)).use { gathered(stage, it) } }
            println("Formas $theme: areia no meio em $quiet pontos sem subida e em $build com ela")
            assertTrue(build > quiet * 1.5, "Formas $theme: a subida junta $build pontos no meio, contra $quiet sem ela")
        }
    }

    @Test
    fun `a forca do som muda o tamanho do solido de Formas`() {
        for (theme in StageTheme.entries) {
            val weak = toneInk(theme, 0.05f)
            val strong = toneInk(theme, 0.9f)
            println("Formas $theme: tom fraco em $weak pontos, forte em $strong")
            assertTrue(strong > weak * 2, "Formas $theme: tom forte em $strong pontos e fraco em $weak")
        }
    }

    /** A figura leva tempo para trocar; a cor, não: em uma melodia rápida, cada nota precisa aparecer enquanto soa. */
    @Test
    fun `em musica rapida, a cor de Lissajous acompanha a melodia`() {
        for (theme in StageTheme.entries) Stage(EffectId.LISSAJOUS, theme, 360, 780).use { stage ->
            play(run).use { sound ->
                var seen = 0
                val inks = ArrayList<Int>()
                val notes = run.tracks[0].notes
                // Cada ponto conta para a nota de cor mais parecida: as doze cores não têm distâncias iguais na tela.
                val hues = FloatArray(12) { n -> stage.theme.note(60.0 + n).let { hue(it.r.pow(0.45f), it.g.pow(0.45f), it.b.pow(0.45f)) } }
                for ((i, note) in notes.withIndex()) {
                    repeat(NOTE_FRAMES) { stage.step(sound) }
                    val ink = stage.image().count { r, g, b ->
                        if (!strong(r, g, b)) return@count false
                        val h = hue(r / 255f, g / 255f, b / 255f)
                        hues.indices.minBy { abs((h - hues[it] + 540f) % 360f - 180f) } == note.pitch % 12
                    }
                    inks += ink
                    if (i >= 8 && ink > 300) seen++
                }
                println("Lissajous $theme: a cor da nota aparece em $seen de ${notes.size - 8} notas: $inks")
                assertTrue(seen >= (notes.size - 8) * 3 / 4, "Lissajous $theme mostra a cor de só $seen de ${notes.size - 8} notas")
            }
        }
    }

    private fun hue(r: Float, g: Float, b: Float): Float {
        val top = maxOf(r, g, b)
        val span = top - minOf(r, g, b)
        if (span == 0f) return 0f
        return (60f * when (top) {
            r -> (g - b) / span
            g -> 2f + (b - r) / span
            else -> 4f + (r - g) / span
        } + 360f) % 360f
    }

    /** Colcheias a 180 batidas por minuto: uma nota a cada 10 quadros, sem repetir altura por perto. */
    private val run = Song(
        id = "teste-corrida",
        title = "Corrida",
        lengthTicks = 16 * Song.PPQ,
        tempos = listOf(TempoMark(0, 180.0)),
        tracks = listOf(
            Track(Role.MELODY, "synth-flute", List(32) { Note(it * Song.PPQ / 2, Song.PPQ * 9 / 20, 67 + it * 5 % 12, 110) }),
            Track(Role.BASS, "bass-round", listOf(Note(0, 16 * Song.PPQ, 45, 80))),
        ),
    )

    /** O que se vê no claro são as notas; a limalha solta entre as cordas não pode pesar mais do que elas. */
    /** Em tela cheia as cordas ficam em pé. Ao sair dela elas deitam, e a areia caída entre elas ficava para trás, em colunas. */
    @Test
    fun `quando as cordas mudam de lugar, a areia solta vai junto`() {
        for (theme in StageTheme.entries) Stage(EffectId.STRINGS, theme, 360, 780).use { stage ->
            floatArrayOf(0f, 77f, 360f, 550f).copyInto(stage.settings.focus)
            play(TestSongs.electronic()).use { sound ->
                sound.act("seek", "18")
                repeat(4 * FPS) { stage.step(sound) }
            }
            stage.hush(2 * FPS)
            floatArrayOf(0f, 77f, 360f, 275f).copyInto(stage.settings.focus)
            // Elas levam meio segundo para girar.
            stage.hush(FPS)
            val image = stage.image()
            // Só as linhas longe das cordas, que agora estão a cada 15 pontos a partir do meio.
            val between = (92 until 260).filter { abs(((it - 176 + 150) % 15) - 7) >= 3 }
            val grains = IntArray(360)
            for (y in between) {
                val plate = (0 until 360).map { image.getRGB(it, y) shr 8 and 0xFF }.sorted()[180]
                for (x in 24 until 336) if (abs((image.getRGB(x, y) shr 8 and 0xFF) - plate) > 30) grains[x]++
            }
            val all = grains.sum()
            val ends = (24 until 102).sumOf { grains[it] } + (258 until 336).sumOf { grains[it] }
            println("Cordas $theme: $all pontos de areia entre as cordas, $ends nas duas pontas")
            if (theme.isDark) assertTrue(ends > all * 0.35, "só $ends de $all grãos chegaram às pontas das cordas")
            else assertTrue(all < 500, "$all pontos de limalha longe das cordas")
        }
    }

    @Test
    fun `no claro, as cordas tem mais cor do que limalha solta`() {
        Stage(EffectId.STRINGS, StageTheme.LIGHT, 360, 780).use { stage ->
            play(TestSongs.electronic()).use { sound ->
                sound.act("seek", "20")
                var ink = 0
                var dirt = 0
                repeat(6 * FPS) {
                    stage.step(sound)
                    if (it < FPS || it % 15 != 0) return@repeat
                    val image = stage.image()
                    ink += image.count(::strong)
                    dirt += image.count { r, g, b -> maxOf(r, g, b) < 110 && maxOf(r, g, b) - minOf(r, g, b) < 25 }
                }
                println("Cordas LIGHT: cor em $ink pontos, limalha escura em $dirt")
                assertTrue(ink > dirt, "Cordas no claro: $dirt pontos de limalha e $ink de cor")
            }
        }
    }

    @Test
    fun `em pausa, Lissajous volta logo para a figura da abertura`() {
        for (theme in StageTheme.entries) Stage(EffectId.LISSAJOUS, theme, 360, 780).use { stage ->
            stage.hush(FPS)
            val opening = blocks(stage.image())
            play(TestSongs.calm()).use { sound ->
                repeat(5 * FPS) { stage.step(sound) }
                val playing = apart(opening, blocks(stage.image()))
                sound.act("pause", null)
                repeat(2 * FPS) { stage.step(sound) }
                val paused = apart(opening, blocks(stage.image()))
                println("Lissajous $theme: longe da abertura %.2f com som e %.2f dois segundos depois da pausa".format(playing, paused))
                assertTrue(paused < playing * 0.25f, "Lissajous $theme não volta para a abertura: $paused em pausa e $playing com som")
            }
        }
    }

    /** O estouro do drop já deixou o cordão mais ralo do que na estrofe. */
    @Test
    fun `no drop, o cordao de Lissajous e o mais cheio da musica`() {
        for (theme in StageTheme.entries) Stage(EffectId.LISSAJOUS, theme, 360, 780).use { stage ->
            play(TestSongs.electronic()).use { sound ->
                sound.act("seek", "4")
                val verse = colored(stage, sound, 7 * FPS)
                sound.act("seek", "18")
                repeat(FPS * 3 / 2) { stage.step(sound) }
                val drop = colored(stage, sound, 7 * FPS)
                println("Lissajous $theme: cor em $verse pontos na estrofe e em $drop no drop")
                assertTrue(drop > verse * 1.2, "Lissajous $theme: $drop pontos com cor no drop e $verse na estrofe")
            }
        }
    }

    @Test
    fun `no escuro, a corda que soa brilha mais do que as caladas`() {
        Stage(EffectId.STRINGS, StageTheme.DARK, 360, 780).use { stage ->
            play(TestSongs.calm()).use { sound ->
                var ink = 0
                var pale = 0
                repeat(8 * FPS) {
                    stage.step(sound)
                    if (it < 2 * FPS || it % 15 != 0) return@repeat
                    val image = stage.image()
                    ink += image.count(::strong)
                    pale += image.count { r, g, b -> maxOf(r, g, b) > 130 && maxOf(r, g, b) - minOf(r, g, b) < 30 }
                }
                println("Cordas DARK: cor em $ink pontos, areia clara sem cor em $pale")
                assertTrue(pale < ink * 0.25, "Cordas no escuro: $pale pontos claros sem cor e $ink de cor")
            }
        }
    }

    /** O gabarito já ficou embaixo das notas por vários segundos, e voltava no meio da música. */
    @Test
    fun `o gabarito de Formas some no primeiro segundo de som e nao volta entre duas frases`() {
        for (theme in StageTheme.entries) Stage(EffectId.SHAPES, theme, 360, 780).use { stage ->
            stage.hush(FPS)
            val rest = stage.image()
            val sand = if (theme.isDark) 90..255 else 0..110
            fun left(): Double {
                val now = stage.image()
                var drawn = 0
                var kept = 0
                for (y in 0 until rest.height) for (x in 0 until rest.width) {
                    if (rest.getRGB(x, y) shr 8 and 0xFF !in sand) continue
                    drawn++
                    val c = now.getRGB(x, y)
                    if (c shr 8 and 0xFF in sand && !strong(c shr 16 and 0xFF, c shr 8 and 0xFF, c and 0xFF)) kept++
                }
                return kept / drawn.toDouble()
            }
            play(phrases).use { sound ->
                repeat(FPS * 5 / 4) { stage.step(sound) }
                val first = left()
                // A segunda frase começa em 3 s: este é o fim da pausa antes dela.
                repeat(FPS * 27 / 16) { stage.step(sound) }
                val between = left()
                println("Formas $theme: sobra %.0f%% do gabarito com som e %.0f%% entre as frases".format(first * 100, between * 100))
                assertTrue(first < 0.15, "Formas $theme: sobra ${first * 100}% do gabarito depois de 1 s de som")
                assertTrue(between < 0.25, "Formas $theme: ${between * 100}% do gabarito entre duas frases")
            }
        }
    }

    @Test
    fun `deitado, Fogos nao passa para baixo dos controles`() {
        for (theme in StageTheme.entries) Stage(EffectId.FIREWORKS, theme, 780, 360).use { stage ->
            floatArrayOf(0f, 0f, 390f, 360f).copyInto(stage.settings.focus)
            floatArrayOf(390f, 0f, 780f, 360f).copyInto(stage.settings.covered[0])
            stage.settings.coveredCount = 1
            stage.hush(FPS)
            val empty = stage.image()
            play(TestSongs.electronic()).use { sound ->
                sound.act("seek", "18")
                var worst = 0
                repeat(6 * FPS) {
                    stage.step(sound)
                    if (it % 6 != 0) return@repeat
                    val image = stage.image()
                    var grains = 0
                    for (y in 0 until 360) for (x in 392 until 780) {
                        if (abs((image.getRGB(x, y) shr 8 and 0xFF) - (empty.getRGB(x, y) shr 8 and 0xFF)) > 40) grains++
                    }
                    worst = maxOf(worst, grains)
                }
                println("Fogos $theme: no máximo $worst pontos de areia embaixo dos controles")
                assertTrue(worst < 20, "Fogos $theme: $worst pontos de areia embaixo dos controles")
            }
        }
    }

    /** A flor abria, caía e deixava o céu vazio com quatro notas soando. */
    @Test
    fun `enquanto a nota longa soa, Fogos guarda a cor dela no ceu`() {
        for (theme in StageTheme.entries) Stage(EffectId.FIREWORKS, theme, 360, 780).use { stage ->
            play(song("teste-longa", Role.PAD, listOf(Note(Song.PPQ, 15 * Song.PPQ, 67, 100)))).use { sound ->
                // A nota vai de 0,5 a 8 s: olhar a partir dos 5 s já deixa de fora a flor que ela abriu.
                repeat(5 * FPS) { stage.step(sound) }
                var least = Int.MAX_VALUE
                repeat(FPS * 5 / 2) {
                    stage.step(sound)
                    if (it % 10 == 0) least = minOf(least, sky(stage).count(::strong))
                }
                repeat(FPS * 3) { stage.step(sound) }
                val after = sky(stage).count(::strong)
                println("Fogos $theme: pelo menos $least pontos com cor na nota longa e $after depois dela")
                assertTrue(least > 60, "Fogos $theme: só $least pontos com cor enquanto a nota soa")
                assertTrue(after < least / 10, "Fogos $theme: $after pontos com cor dois segundos depois de a nota acabar")
            }
        }
    }

    @Test
    fun `em silencio, foguetes esperam fincados no monte de Fogos, e voltam na pausa`() {
        for (theme in StageTheme.entries) Stage(EffectId.FIREWORKS, theme, 360, 780).use { stage ->
            stage.hush(FPS)
            val waiting = edges(sky(stage))
            play(run).use { sound ->
                repeat(3 * FPS) { stage.step(sound) }
                sound.act("pause", null)
                repeat(6 * FPS) { stage.step(sound) }
            }
            val back = edges(sky(stage))
            println("Fogos $theme: foguetes com $waiting pontos de contorno antes do som e $back depois da pausa")
            assertTrue(waiting > 300, "Fogos $theme: só $waiting pontos de contorno acima do monte em silêncio")
            assertTrue(back > waiting * 0.8, "Fogos $theme: os foguetes não voltam na pausa: $back contra $waiting")
        }
    }

    /** O drop de uma música pode ter poucas notas por compasso: quem enche o céu, então, é o acorde. */
    @Test
    fun `no primeiro compasso do drop, o ceu de Fogos ja esta cheio`() {
        for (theme in StageTheme.entries) {
            val (verse, drop) = listOf(SectionKind.A, SectionKind.DROP).map { kind ->
                Stage(EffectId.FIREWORKS, theme, 360, 780).use { stage ->
                    val notes = List(4) { Note(it * 4 * Song.PPQ, Song.PPQ / 2, 67 + it, 100) }
                    val marks = listOf(SectionMark(0, SectionKind.BUILD), SectionMark(4 * Song.PPQ, kind))
                    play(song("teste-drop-ralo", Role.MELODY, notes).copy(sections = marks)).use { sound ->
                        repeat(2 * FPS + FPS / 4) { stage.step(sound) }
                        var ink = 0
                        repeat(FPS * 7 / 4) {
                            stage.step(sound)
                            if (it % 10 == 0) ink += sky(stage).count(::strong)
                        }
                        ink / (FPS * 7 / 40)
                    }
                }
            }
            println("Fogos $theme: cor em $verse pontos do céu na estrofe rala e em $drop no drop ralo")
            assertTrue(drop > verse * 6, "Fogos $theme: $drop pontos com cor no primeiro compasso do drop e $verse na estrofe")
        }
    }

    /** Cortada pela beira de cima, a flor ficava com o topo reto. */
    @Test
    fun `em tela cheia, a flor de Fogos cabe embaixo do teto`() {
        for (theme in StageTheme.entries) Stage(EffectId.FIREWORKS, theme, 360, 780).use { stage ->
            val notes = List(16) { Note(it * 2 * Song.PPQ, Song.PPQ, 100 - it, 127) }
            play(song("teste-teto", Role.MELODY, notes)).use { sound ->
                var worst = 0
                repeat(14 * FPS) {
                    stage.step(sound)
                    if (it % 6 == 0) worst = maxOf(worst, stage.image().getSubimage(0, 0, 360, 3).count(::strong))
                }
                println("Fogos $theme: no máximo $worst pontos com cor na beira de cima")
                assertTrue(worst <= 6, "Fogos $theme: a beira de cima corta a flor em $worst pontos")
            }
        }
    }

    @Test
    fun `a corda que mal soa tambem tem a cor da nota`() {
        for (theme in StageTheme.entries) Stage(EffectId.STRINGS, theme, 360, 780).use { stage ->
            ToneSource().use { sound ->
                sound.act("hz", "392")
                sound.act("gain", "0.005")
                sound.act("play", null)
                repeat(2 * FPS) { stage.step(sound) }
                val ink = stage.image().count { r, g, b -> maxOf(r, g, b) - minOf(r, g, b) > 75 }
                println("Cordas $theme: tom muito fraco com cor viva em $ink pontos")
                assertTrue(ink > 2000, "Cordas $theme: o tom fraco só tem cor viva em $ink pontos")
            }
        }
    }

    /** De muitas notas para nenhuma, o pó na placa clara virava uma mancha. */
    @Test
    fun `no claro, o po das notas de Formas sai logo`() {
        Stage(EffectId.SHAPES, StageTheme.LIGHT, 360, 780).use { stage ->
            val chord = List(24) { Note(it / 8 * Song.PPQ, Song.PPQ * 9 / 10, 48 + it % 8 * 5, 110) }
            play(song("teste-po", Role.HARMONY, chord)).use { sound ->
                repeat(FPS * 5 / 4) { stage.step(sound) }
                val full = stage.image().count(::strong)
                // O último acorde acaba perto de 1,5 s.
                repeat(FPS * 5 / 4) { stage.step(sound) }
                val left = stage.image().count(::strong)
                println("Formas LIGHT: cor em $full pontos com o acorde e em $left um segundo depois dele")
                assertTrue(left < full * 0.01, "Formas no claro: sobram $left pontos de pó, de $full do acorde")
            }
        }
    }

    /** Com mais notas do que sólidos, o corpo de um já sumiu de um quadro para o outro, e os vizinhos trocavam de lugar juntos. */
    @Test
    fun `em trecho cheio, nenhum solido de Formas some de repente`() {
        for (theme in StageTheme.entries) Stage(EffectId.SHAPES, theme, 360, 780).use { stage ->
            // A primeira nota acaba logo, e a vaga dela no motor é a primeira da fila: quem chega depois é visto antes de quem já soava.
            val short = Note(0, Song.PPQ, 35, 100)
            val held = List(18) { Note(240 + it, 14 * Song.PPQ, 36 + it * 3, 100) }
            val late = List(8) { Note((4 + it) * Song.PPQ, Song.PPQ * 9 / 10, 91 + it, 100) }
            play(song("teste-cheio", Role.HARMONY, listOf(short) + held + late)).use { sound ->
                repeat(FPS * 3 / 2) { stage.step(sound) }
                var before = stage.image()
                var worst = 0.0
                repeat(5 * FPS) {
                    stage.step(sound)
                    val now = stage.image()
                    worst = maxOf(worst, faded(before, now))
                    before = now
                }
                println("Formas $theme: no pior quadro, %.1f%% da cor some de uma vez".format(worst * 100))
                assertTrue(worst < 0.05, "Formas $theme: ${worst * 100}% da cor some em um quadro")
            }
        }
    }

    /** Quanto da cor de [before] virou placa ou outra cor em [now]. Em quadrados: os grãos trocam de lugar dentro de cada um. */
    private fun faded(before: BufferedImage, now: BufferedImage): Double {
        var all = 0
        var lost = 0
        for (y in 0 until before.height - BLOCK step BLOCK) for (x in 0 until before.width - BLOCK step BLOCK) {
            val was = before.getSubimage(x, y, BLOCK, BLOCK).count(::strong)
            if (was < BLOCK * BLOCK / 2) continue
            all++
            if (now.getSubimage(x, y, BLOCK, BLOCK).count(::strong) < was / 3) lost++
        }
        return if (all == 0) 0.0 else lost.toDouble() / all
    }

    /** Quando o palco cresce, uma flor pode ficar inteira fora dele. Ela tingia a ponta do monte de verde-limão. */
    @Test
    fun `quando o palco cresce, a ponta do monte de Fogos fica da cor do resto`() {
        for (theme in StageTheme.entries) Stage(EffectId.FIREWORKS, theme, 360, 780).use { stage ->
            floatArrayOf(0f, 77f, 360f, 275f).copyInto(stage.settings.focus)
            floatArrayOf(0f, 275f, 360f, 780f).copyInto(stage.settings.covered[0])
            stage.settings.coveredCount = 1
            // Flores pequenas, lado a lado na ponta direita. No palco largo e baixo, ela fica além da beira da tela cheia.
            val chord = listOf(65, 77, 89, 70, 82, 94)
            val notes = List(48) { Note(it / 6 * Song.PPQ, Song.PPQ / 8, chord[it % 6], 40) }
            play(song("teste-pontas", Role.HARMONY, notes)).use { sound ->
                repeat(5 * FPS / 2) { stage.step(sound) }
                stage.settings.focus.fill(0f)
                stage.settings.coveredCount = 0
                var worst = 0f
                repeat(5 * FPS / 2) {
                    stage.step(sound)
                    if (it % 6 != 0) return@repeat
                    val image = stage.image()
                    val tip = mean(image.getSubimage(360 - 6, 780 - 9, 6, 9))
                    val beside = mean(image.getSubimage(360 - 36, 780 - 9, 24, 9))
                    worst = maxOf(worst, tip.indices.maxOf { c -> abs(tip[c] - beside[c]) })
                }
                println("Fogos $theme: a ponta do monte fica no máximo %.0f tons longe do trecho ao lado".format(worst))
                assertTrue(worst < 40, "Fogos $theme: a ponta do monte fica $worst tons longe do trecho ao lado")
            }
        }
    }

    /** A cor média, em tons de vermelho, verde e azul. */
    private fun mean(image: BufferedImage): FloatArray {
        val sum = FloatArray(3)
        image.count { r, g, b ->
            sum[0] += r.toFloat()
            sum[1] += g.toFloat()
            sum[2] += b.toFloat()
            true
        }
        return FloatArray(3) { sum[it] / (image.width * image.height) }
    }

    @Test
    fun `por mais forte que soe, a figura de Lissajous cabe na area livre`() {
        for (theme in StageTheme.entries) Stage(EffectId.LISSAJOUS, theme, 360, 780).use { stage ->
            play(TestSongs.electronic()).use { sound ->
                sound.act("seek", "18")
                var worst = 0
                repeat(8 * FPS) {
                    stage.step(sound)
                    if (it < FPS || it % 6 != 0) return@repeat
                    val image = stage.image()
                    for (x in listOf(0, 357)) worst = maxOf(worst, densest(image.getSubimage(x, 0, 3, 780)))
                }
                println("Lissajous $theme: no máximo $worst pontos com cor em um trecho da beirada")
                assertTrue(worst < 12, "Lissajous $theme: a beirada corta o cordão em $worst pontos")
            }
        }
    }

    /** A maior quantidade de cor em 40 linhas seguidas: o cordão cortado enche um trecho, e grãos soltos se espalham. */
    private fun densest(strip: BufferedImage) = (0..strip.height - 40 step 20).maxOf {
        strip.getSubimage(0, it, strip.width, 40).count(::strong)
    }

    private fun song(id: String, role: Role, notes: List<Note>) = Song(
        id = id,
        title = id,
        lengthTicks = 32 * Song.PPQ,
        tempos = listOf(TempoMark(0, 120.0)),
        tracks = listOf(Track(role, "synth-flute", notes)),
    )

    /** O que está acima do monte de Fogos, em tela cheia. */
    private fun sky(stage: Stage) = stage.image().let { it.getSubimage(0, 0, it.width, it.height * 9 / 10) }

    /** Pontos em que o brilho muda de repente de um lado para o outro. */
    private fun edges(image: BufferedImage) = (0 until image.height).sumOf { y ->
        (2 until image.width).count { x -> abs((image.getRGB(x, y) shr 8 and 0xFF) - (image.getRGB(x - 2, y) shr 8 and 0xFF)) > 24 }
    }

    /** Duas frases de um segundo e meio, com um e meio de silêncio entre elas. */
    private val phrases = Song(
        id = "teste-frases",
        title = "Frases",
        lengthTicks = 12 * Song.PPQ,
        tempos = listOf(TempoMark(0, 120.0)),
        tracks = listOf(
            Track(Role.MELODY, "synth-flute", listOf(0, 1, 2, 6, 7, 8).map { Note(it * Song.PPQ, Song.PPQ * 9 / 10, 67 + it, 100) }),
        ),
    )

    /** Brilho médio em quadrados de 6 pontos: os grãos trocam de lugar entre si, e o desenho é o mesmo. */
    private fun blocks(image: BufferedImage) = List(image.height / BLOCK * (image.width / BLOCK)) { i ->
        val left = i % (image.width / BLOCK) * BLOCK
        val top = i / (image.width / BLOCK) * BLOCK
        (0 until BLOCK * BLOCK).sumOf { image.getRGB(left + it % BLOCK, top + it / BLOCK) shr 8 and 0xFF } / (BLOCK * BLOCK).toFloat()
    }

    private fun apart(a: List<Float>, b: List<Float>) = a.indices.sumOf { abs(a[it] - b[it]).toDouble() }.toFloat() / a.size

    private fun strong(r: Int, g: Int, b: Int) = maxOf(r, g, b) - minOf(r, g, b) > 45

    private fun colored(stage: Stage, sound: SoundSource, frames: Int): Int {
        var ink = 0
        repeat(frames) {
            stage.step(sound)
            if (it % 10 == 0) ink += stage.image().count(::strong)
        }
        return ink / (frames / 10)
    }

    /** Pontos de areia no meio da tela, longe do lugar do bumbo e das bordas. */
    private fun gathered(stage: Stage, sound: SoundSource): Int {
        var grains = 0
        repeat(5 * FPS) {
            stage.step(sound)
            if (it < 3 * FPS || it % 15 != 0) return@repeat
            val image = stage.image()
            val middle = image.getSubimage(image.width / 4, image.height * 3 / 8, image.width / 2, image.height / 4)
            grains += if (stage.theme.isDark) middle.count { r, _, _ -> r > 90 } else middle.count { r, _, _ -> r < 130 }
        }
        return grains
    }

    private fun toneInk(theme: StageTheme, gain: Float): Int = Stage(EffectId.SHAPES, theme, 360, 780).use { stage ->
        ToneSource().use { sound ->
            sound.act("hz", "220")
            sound.act("gain", "$gain")
            sound.act("play", null)
            repeat(3 * FPS) { stage.step(sound) }
            stage.image().count(::strong)
        }
    }

    /** Só caixa, sem nota nenhuma. */
    private fun roll(kind: SectionKind) = Song(
        id = "teste-rufo",
        title = "Rufo",
        lengthTicks = 16 * Song.PPQ,
        tempos = listOf(TempoMark(0, 120.0)),
        sections = listOf(SectionMark(0, kind), SectionMark(12 * Song.PPQ, SectionKind.DROP)),
        tracks = listOf(Track(Role.DRUMS, "kit-909", List(48) { Note(it * Song.PPQ / 4, Song.PPQ / 8, 38, 60 + it) })),
    )

    /** Pontos com a cor do Mi bemol da melodia, que fica do lado oposto do círculo de cores à do Lá do baixo. */
    private fun melodyInk(id: EffectId, theme: StageTheme, muted: Boolean): Int = Stage(id, theme, 360, 780).use { stage ->
        play(duet).use { sound ->
            if (muted) sound.act("mute", "0")
            var ink = 0
            repeat(4 * FPS) {
                stage.step(sound)
                if (it % 15 == 0) ink += stage.image().count { r, g, b -> g > b + 40 && g > r - 12 }
            }
            ink
        }
    }

    /** A meta vale para a tela inteira de um celular grande, 1440x3120, em uma RTX 3060. */
    @Test
    fun `cada quadro custa menos de quatro milissegundos`() {
        for (id in effects) for (theme in StageTheme.entries) Stage(id, theme, 1440, 3120).use { stage ->
            play(TestSongs.electronic()).use { sound ->
                sound.act("seek", "18")
                GpuClock().use { clock ->
                    repeat(4 * FPS) { clock.measure { stage.step(sound) } }
                    println("$id $theme: ${clock.summary()}")
                    assertTrue(clock.median < 4.0, "$id $theme: ${clock.summary()}")
                }
            }
        }
    }

    private val duet = Song(
        id = "teste-dueto",
        title = "Dueto",
        lengthTicks = 16 * Song.PPQ,
        tempos = listOf(TempoMark(0, 120.0)),
        tracks = listOf(
            Track(Role.MELODY, "synth-flute", List(8) { Note(it * 2 * Song.PPQ, Song.PPQ * 3 / 2, 75, 100) }),
            Track(Role.BASS, "bass-round", List(8) { Note(it * 2 * Song.PPQ, Song.PPQ * 3 / 2, 45, 100) }),
        ),
    )

    private inline fun BufferedImage.count(test: (Int, Int, Int) -> Boolean): Int {
        var found = 0
        for (y in 0 until height) for (x in 0 until width) {
            val c = getRGB(x, y)
            if (test(c shr 16 and 0xFF, c shr 8 and 0xFF, c and 0xFF)) found++
        }
        return found
    }

    private fun different(a: BufferedImage, b: BufferedImage): Double {
        var changed = 0
        for (y in 0 until a.height) for (x in 0 until a.width) {
            if (abs((a.getRGB(x, y) shr 8 and 0xFF) - (b.getRGB(x, y) shr 8 and 0xFF)) > 6) changed++
        }
        return changed.toDouble() / (a.width * a.height)
    }

    companion object {
        private const val FPS = 60
        private const val STEP = 800
        private const val NOTE_FRAMES = 10
        private const val BLOCK = 6
        private lateinit var context: LabContext
        private lateinit var gl: Gl

        @BeforeClass
        @JvmStatic
        fun open() {
            context = LabContext()
            context.needsCard()
            gl = LabGl()
            println("placa: ${gl.getString(Gl.RENDERER)}")
        }

        @AfterClass
        @JvmStatic
        fun close() = context.close()
    }
}
