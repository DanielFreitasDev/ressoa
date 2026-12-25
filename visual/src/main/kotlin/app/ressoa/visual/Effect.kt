package app.ressoa.visual

import app.ressoa.visual.gl.Gl

/** Os 12 efeitos, com o nome que aparece na tela. */
enum class EffectId(val pt: String, val en: String) {
    PLATE("Placa", "Plate"),
    SCOPE("Osciloscópio", "Oscilloscope"),
    WATER("Água", "Water"),
    SPEAKER("Alto-falante", "Speaker"),
    LISSAJOUS("Lissajous", "Lissajous"),
    STRINGS("Cordas", "Strings"),
    SHAPES("Formas", "Shapes"),
    RIVER("Rio de notas", "Note river"),
    AURORA("Aurora", "Aurora"),
    DUNES("Dunas", "Dunes"),
    CONSTELLATION("Constelação", "Constellation"),
    FIREWORKS("Fogos", "Fireworks"),
    ;

    /** Este mesmo ou, se o aparelho o recusou, o primeiro da lista que ele desenha. */
    fun orAnother(refused: Set<EffectId>) = if (this in refused) entries.firstOrNull { it !in refused } ?: this else this
}

/** Condições do palco que não vêm do som. */
class StageSettings {
    var theme: StageTheme = StageTheme.DARK

    /** De 0 (mais leve) a 1. O palco baixa sozinho quando os quadros atrasam. */
    var quality: Float = 1f

    /** Opção "Reduzir efeitos": menos movimento, nenhum clarão. */
    var reduced: Boolean = false

    /** Pontos por dp, para traço e grão terem o mesmo tamanho em qualquer tela. */
    var density: Float = 3f

    /** Parte da tela livre de controles, em pixels: é nela que o desenho se centraliza. Zerada, vale a tela toda. */
    val focus = FloatArray(4)

    /** Áreas cobertas por texto, em pixels (esquerda, topo, direita, base): a matéria desvia delas. */
    val covered = Array(COVERS) { FloatArray(4) }
    var coveredCount: Int = 0

    /** Toque no palco: posição em pixels e força. Força zero é ninguém tocando. */
    var touchX: Float = 0f
    var touchY: Float = 0f
    var touchForce: Float = 0f

    /** Segundos que a matéria anda neste quadro. Com efeitos reduzidos ela anda em câmera lenta, e só a música segue no tempo dela. */
    fun pace(frame: SoundFrame): Float = frame.delta.coerceIn(0.001f, 0.05f) * if (reduced) SLOW else 1f

    companion object {
        private const val SLOW = 0.5f

        /** Quantas áreas cobertas cabem. Um tablet chega a cinco: o nome, os atalhos, a barra das áreas, o número e o painel. */
        const val COVERS = 6
    }
}

/** Efeito desenhado em OpenGL ES. Todos os métodos rodam na mesma thread, dona do contexto. */
interface GlEffect {
    val id: EffectId

    fun create(gl: Gl)
    fun resize(width: Int, height: Int)

    /** Nada mais se move: o palco pode parar de desenhar até o som voltar ou a tela mudar. */
    val resting: Boolean

    /** Avança a simulação até o som de [frame] e desenha em [framebuffer], cobrindo tudo. */
    fun draw(frame: SoundFrame, settings: StageSettings, framebuffer: Int)

    fun destroy()
}
