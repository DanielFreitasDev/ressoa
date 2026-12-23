package app.ressoa.design

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * Uma fonte só, com vários corpos. Roboto Flex tem eixo de largura: títulos ficam largos, como letras gravadas na placa, e os
 * textos corridos ficam na largura normal.
 */
object RessoaType {
    @OptIn(ExperimentalTextApi::class)
    private fun flex(weight: Int, width: Float, optical: Float) = FontFamily(
        Font(
            R.font.roboto_flex,
            weight = FontWeight(weight),
            variationSettings = FontVariation.Settings(
                FontVariation.weight(weight), FontVariation.width(width), FontVariation.Setting("opsz", optical),
            ),
        ),
    )

    private fun style(size: TextUnit, line: TextUnit, weight: Int, width: Float, optical: Float, spacing: TextUnit = 0.em) = TextStyle(
        fontFamily = flex(weight, width, optical), fontWeight = FontWeight(weight), fontSize = size, lineHeight = line,
        letterSpacing = spacing,
    )

    /** O nome do app na placa. */
    val wordmark = style(19.sp, 22.sp, 800, 151f, 24f, 0.01.em)

    /** Números e unidades que acompanham o número grande. */
    val readout = style(17.sp, 22.sp, 500, 112f, 18f)
    val readoutCuts = listOf(readout) + listOf(98f to 28f, 84f to 40f).map { (width, optical) -> style(17.sp, 22.sp, 500, width, optical) }
    val key = style(15.sp, 18.sp, 600, 110f, 14f)
    val tiny = style(11.sp, 13.sp, 500, 100f, 9f, 0.01.em)
    val tinyCuts = listOf(tiny, style(11.sp, 13.sp, 500, 78f, 36f))

    /** Para um nome comprido em lugar apertado, como o de um controle ao lado do número dele. */
    val tightCuts = tinyCuts + style(11.sp, 13.sp, 500, 62f, 48f)

    /**
     * Do largo ao estreito, com letras da mesma altura: um nome comprido se aperta em vez de ser cortado. A largura sozinha quase não
     * aperta em corpo pequeno; é o corpo óptico que também encosta as letras.
     */
    val titleCuts = listOf(110f to 18f, 95f to 28f, 85f to 40f, 72f to 48f, 60f to 48f)
        .map { (width, optical) -> style(16.sp, 21.sp, 640, width, optical) }
    val labelCuts = listOf(102f to 10f, 90f to 24f, 78f to 40f, 64f to 48f)
        .map { (width, optical) -> style(11.sp, 14.sp, 560, width, optical) }
    val tabCuts = listOf(106f to 14f, 95f to 28f, 85f to 40f, 74f to 48f, 62f to 48f)
        .map { (width, optical) -> style(14.sp, 18.sp, 600, width, optical) }

    val detailCuts = listOf(100f to 12f, 90f to 24f, 80f to 36f, 66f to 48f)
        .map { (width, optical) -> style(12.sp, 17.sp, 420, width, optical) }

    /** Números de lista: estreitos, para o título ficar com o espaço. */
    val narrow = style(15.sp, 20.sp, 480, 62f, 14f)

    val material = Typography(
        displayLarge = style(56.sp, 60.sp, 750, 130f, 96f, (-0.02).em),
        displayMedium = style(44.sp, 48.sp, 750, 130f, 72f, (-0.02).em),
        displaySmall = style(34.sp, 38.sp, 720, 128f, 48f, (-0.01).em),
        // Em altura relativa: o título encolhe para caber, e as linhas encolhem junto.
        headlineLarge = style(30.sp, 1.17.em, 720, 125f, 40f, (-0.01).em),
        headlineMedium = style(26.sp, 31.sp, 700, 122f, 32f, (-0.005).em),
        headlineSmall = style(22.sp, 27.sp, 680, 118f, 28f),
        titleLarge = style(20.sp, 25.sp, 660, 115f, 24f),
        titleMedium = style(16.sp, 21.sp, 640, 110f, 18f),
        titleSmall = style(14.sp, 19.sp, 620, 108f, 14f),
        bodyLarge = style(16.sp, 23.sp, 400, 100f, 16f),
        bodyMedium = style(14.sp, 20.sp, 400, 100f, 14f),
        bodySmall = style(12.sp, 17.sp, 420, 100f, 12f),
        labelLarge = style(14.sp, 18.sp, 600, 106f, 14f),
        labelMedium = style(12.sp, 16.sp, 560, 104f, 12f),
        labelSmall = style(11.sp, 14.sp, 560, 102f, 10f),
    )
}
