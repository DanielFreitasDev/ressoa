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
    var centerX = 0f
        private set
    var centerY = 0f
        private set

    /** Áreas cobertas em unidades do palco. A que encosta na borda da tela continua para fora: a matéria só sai pelo palco. */
    val covered = FloatArray(16)
    var coveredCount = 0
        private set
    private val joined = Array(4) { FloatArray(4) }

    /** A maior área coberta, em pixels, onde o fundo fica mais calmo. Sem nenhuma, fica bem fora da tela. */
    val calm = FloatArray(4)

    /**
     * Com [bleeds], o desenho é uma superfície e precisa sangrar pelos dois lados da tela em pé, mesmo quando a área livre fica baixa e
     * larga (teclado aberto). Sem ele, é um objeto, e cabe inteiro na área livre.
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
        unit = min(right - left, bottom - top) / 2f
        if (bleeds && width < height) unit = max(unit, width / 2f)
        centerX = (left + right) / 2f
        centerY = (top + bottom) / 2f
        coveredCount = settings.coveredCount
        joinNeighbors(settings)
        var largest = 0f
        calm.fill(NOWHERE)
        for (i in 0 until coveredCount) {
            val c = joined[i]
            covered[i * 4] = if (c[0] <= 2f) -FAR else x(c[0])
            covered[i * 4 + 1] = if (c[1] <= 2f) -FAR else y(c[1])
            covered[i * 4 + 2] = if (c[2] >= width - 2f) FAR else x(c[2])
            covered[i * 4 + 3] = if (c[3] >= height - 2f) FAR else y(c[3])
            val area = (c[2] - c[0]) * (c[3] - c[1])
            if (area > largest) {
                largest = area
                c.copyInto(calm)
            }
        }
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

    fun x(pixel: Float) = (pixel - centerX) / unit
    fun y(pixel: Float) = (pixel - centerY) / unit

    private companion object {
        const val FAR = 20f
        const val NOWHERE = -1e6f

        /** Folga, em pixels, para duas áreas contarem como encostadas. */
        const val SEAM = 24f
    }
}
