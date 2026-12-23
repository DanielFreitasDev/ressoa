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
        fontFamily = flex(weight, width, optical), fontWeight = FontWeight(weight), fontSize = size, lineHeight = line, letterSpacing = spacing,
    )

    /** O nome do app na placa. */
    val wordmark = style(19.sp, 22.sp, 800, 151f, 24f, 0.01.em)

    /** Números e unidades que acompanham o número grande. */
    val readout = style(17.sp, 22.sp, 500, 112f, 18f)
    val key = style(15.sp, 18.sp, 600, 110f, 14f)
    val tiny = style(11.sp, 13.sp, 500, 100f, 9f, 0.01.em)

    val material = Typography(
        displayLarge = style(56.sp, 60.sp, 750, 130f, 96f, (-0.02).em),
        displayMedium = style(44.sp, 48.sp, 750, 130f, 72f, (-0.02).em),
        displaySmall = style(34.sp, 38.sp, 720, 128f, 48f, (-0.01).em),
        headlineLarge = style(30.sp, 35.sp, 720, 125f, 40f, (-0.01).em),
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
