package app.ressoa.visual

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Onde o desenho mora na tela. O centro e a unidade saem da área livre ([StageSettings.focus]): em unidades do palco, a menor
 * medida dessa área vai de -1 a 1, qualquer que seja a tela (superfícies podem passar disso; veja [fit]).
 */
class StageSpace {
    var width = 0
        private set
    var height = 0
        private set
    var left = 0f
        private set
    var top = 0f
        private set
    var right = 0f
        private set
    var bottom = 0f
        private set

    /** Quantos pixels vale uma unidade do palco. */
    var unit = 1f
        private set

    /**
     * Quantos pixels vale uma unidade na luz da chapa. Ela segue o palco, mas não encolhe com ele: na tira que sobra acima do teclado
     * com o celular deitado, a luz larga viraria uma mancha.
     */
    var light = 1f
        private set
    var centerX = 0f
        private set
    var centerY = 0f
        private set

    /** Áreas cobertas em unidades do palco. A que encosta na borda da tela continua para fora: a matéria só sai pelo palco. */
    val covered = FloatArray(StageSettings.COVERS * 4)
    var coveredCount = 0
        private set
    private val joined = Array(StageSettings.COVERS) { FloatArray(4) }

    /** A maior área coberta, em pixels, onde o fundo fica mais calmo. Sem nenhuma, fica bem fora da tela. */
    val calm = FloatArray(4)

    /**
     * Com [bleeds], o desenho é uma superfície: com a tela em pé ele sangra pelos dois lados, mesmo quando a área livre fica baixa e
     * larga (teclado aberto), e deitada ele não encolhe abaixo de [LEAST]. Sem [bleeds], é um objeto, e cabe inteiro na área livre.
     */
    fun fit(settings: StageSettings, width: Int, height: Int, bleeds: Boolean) {
        this.width = width
        this.height = height
        val f = settings.focus
        val hasFocus = f[2] > f[0] && f[3] > f[1]
        left = if (hasFocus) f[0] else 0f
        top = if (hasFocus) f[1] else 0f
        right = if (hasFocus) f[2] else width.toFloat()
        bottom = if (hasFocus) f[3] else height.toFloat()
        val half = min(width, height) / 2f
        unit = min(right - left, bottom - top) / 2f
        if (bleeds) unit = max(unit, if (width < height) half else half * LEAST)
        light = max(unit, half * LEAST)
        centerX = (left + right) / 2f
        centerY = (top + bottom) / 2f
        coveredCount = settings.coveredCount
        joinNeighbors(settings)
        closeGaps()
        // Em uma tira de palco a unidade é pequena, e a borda da tela fica a mais de vinte delas.
        val far = max(FAR, (width + height) / unit)
        var largest = 0f
        calm.fill(NOWHERE)
        for (i in 0 until coveredCount) {
            val c = joined[i]
            covered[i * 4] = if (c[0] <= 2f) -far else x(c[0])
            covered[i * 4 + 1] = if (c[1] <= 2f) -far else y(c[1])
            covered[i * 4 + 2] = if (c[2] >= width - 2f) far else x(c[2])
            covered[i * 4 + 3] = if (c[3] >= height - 2f) far else y(c[3])
            val area = (c[2] - c[0]) * (c[3] - c[1])
            if (area > largest) {
                largest = area
                c.copyInto(calm)
            }
        }
    }

    /** Quanto da tela não está coberto, de 0 a 1, contado em uma grade de pontos. */
    fun open(): Float {
        var free = 0
        for (i in 0 until POINTS * POINTS) {
            val x = (i % POINTS + 0.5f) * width / POINTS
            val y = (i / POINTS + 0.5f) * height / POINTS
            var clear = true
            for (k in 0 until coveredCount) {
                val c = joined[k]
                if (x > c[0] && x < c[2] && y > c[1] && y < c[3]) clear = false
            }
            if (clear) free++
        }
        return free / (POINTS * POINTS).toFloat()
    }

    /**
     * Duas áreas encostadas, ou sobrepostas pela margem de cada uma, empurrariam a areia uma para a outra, e ela ficaria presa na
     * emenda. A menor passa a continuar por baixo da maior, e só sobram saídas para o palco.
     */
    private fun joinNeighbors(settings: StageSettings) {
        for (i in 0 until coveredCount) {
            val a = joined[i]
            settings.covered[i].copyInto(a)
            for (k in 0 until coveredCount) {
                val b = settings.covered[k]
                if (k == i) continue
                if (b[0] <= a[0] + SEAM && b[2] >= a[2] - SEAM) {
                    if (b[1] <= a[3] + SEAM && b[1] > a[1]) a[3] = max(a[3], b[3])
                    if (b[3] >= a[1] - SEAM && b[3] < a[3]) a[1] = min(a[1], b[1])
                }
                if (b[1] <= a[1] + SEAM && b[3] >= a[3] - SEAM) {
                    if (b[0] <= a[2] + SEAM && b[0] > a[0]) a[2] = max(a[2], b[2])
                    if (b[2] >= a[0] - SEAM && b[2] < a[2]) a[0] = min(a[0], b[0])
                }
            }
        }
    }

    /**
     * Um vão estreito entre duas áreas da mesma borda viraria um cano, com a areia subindo entre o título e os atalhos. A mais rasa
     * passa a cobri-lo e segue por baixo da outra. Quando as duas têm quase a mesma altura, ela também desce até a linha da outra: um
     * degrau de poucos pixels dobraria a duna em uma ponta. Só vale fora da área livre: ali, o vão é o próprio palco.
     *
     * A medida é a da tela: a unidade encolhe em um palco baixo, e o vão entre os textos continua do mesmo tamanho.
     */
    private fun closeGaps() {
        val reach = min(width, height) / 2f
        val narrow = reach * NARROW
        val even = reach * EVEN
        for (i in 0 until coveredCount) {
            val a = joined[i]
            for (k in 0 until coveredCount) {
                if (k == i) continue
                val b = joined[k]
                for (along in 0..1) {
                    val across = 1 - along
                    val end = (if (across == 0) width else height) - 2f
                    val atStart = max(a[across], b[across]) <= 2f && a[across + 2] <= min(b[across + 2], free(across) + SEAM)
                    val atEnd = min(a[across + 2], b[across + 2]) >= end && a[across] >= max(b[across], free(across + 2) - SEAM)
                    if (!atStart && !atEnd) continue
                    val after = b[along] - a[along + 2] in 0f..narrow
                    val before = a[along] - b[along + 2] in 0f..narrow
                    if (after) a[along + 2] = b[along + 2]
                    if (before) a[along] = b[along]
                    if (!after && !before) continue
                    if (atStart && b[across + 2] - a[across + 2] <= even) a[across + 2] = b[across + 2]
                    if (atEnd && a[across] - b[across] <= even) a[across] = b[across]
                }
            }
        }
    }

    /** Os lados da área livre, na ordem das áreas cobertas: esquerda, alto, direita, baixo. */
    private fun free(side: Int) = when (side) {
        0 -> left
        1 -> top
        2 -> right
        else -> bottom
    }

    fun x(pixel: Float) = (pixel - centerX) / unit
    fun y(pixel: Float) = (pixel - centerY) / unit

    private companion object {
        const val FAR = 20f
        const val NOWHERE = -1e6f

        /** Folga, em pixels, para duas áreas contarem como encostadas. */
        const val SEAM = 24f

        /** A menor unidade de uma superfície deitada e da luz. Em metades do lado menor da tela, como [NARROW] e [EVEN]. */
        const val LEAST = 0.5f

        /** Um vão até esta largura não é lugar de areia. */
        const val NARROW = 0.6f

        /** Diferença de altura até a qual duas áreas vizinhas terminam na mesma linha. */
        const val EVEN = 0.12f

        /** Lado da grade em que [open] conta a área livre. */
        const val POINTS = 32
    }
}
