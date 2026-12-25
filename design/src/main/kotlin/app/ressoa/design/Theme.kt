package app.ressoa.design

import android.app.Activity
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import app.ressoa.visual.LinearColor
import app.ressoa.visual.StageTheme

enum class ThemeChoice {
    SYSTEM, LIGHT, DARK;

    /** Se o app fica escuro com esta escolha, sabendo se o Android está escuro. */
    fun isDark(system: Boolean) = when (this) {
        SYSTEM -> system
        LIGHT -> false
        DARK -> true
    }
}

/**
 * Abre a tela de borda a borda, com o relógio e a linha dos gestos na cor que se lê sobre o tema de [choice].
 *
 * A cada giro ou troca de tema, a biblioteca decide de novo essa cor. Sem esta conta ela olha só para o tema do Android, e com o app em
 * "Claro" e o Android escuro o relógio ficava branco sobre branco. Ela guarda a conta da primeira chamada: chame uma vez, ao abrir.
 */
fun ComponentActivity.edgeToEdge(choice: () -> ThemeChoice) {
    val bars = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { resources ->
        choice().isDark(resources.configuration.isNightModeActive)
    }
    enableEdgeToEdge(bars, bars)
}

/** Cores do material em uso: a placa, os painéis e os grãos. */
@Immutable
class Material(val stage: StageTheme) {
    val isDark = stage.isDark
    val plate = Color(stage.plate)
    val panel = Color(stage.panel)
    val outline = Color(stage.outline)

    /** Grão com som: textos e traços principais. */
    val grain = Color(stage.grain)

    /** Grão parado: textos e traços de apoio. */
    val resting = Color(stage.grainResting)

    /** Peça da placa em relevo, um passo mais perto da luz que o painel. */
    val raised = if (isDark) lerp(panel, outline, 0.45f) else lerp(panel, Color.White, 0.55f)

    /** Risco fundo na placa. */
    val groove = if (isDark) Color(0xFF050606) else lerp(outline, plate, 0.25f)

    /** Aviso de volume, de caixa pequena demais e de erro. É cor de brasa, fora do círculo das notas em uso normal. */
    val warning = if (isDark) Color(0xFFFFB37A) else Color(0xFF8A3B00)

    /** Texto por cima de uma cor de nota. */
    val onNote = if (isDark) Color(0xFF0B0C0D) else Color(0xFFF7F8F9)

    /** A mesma nota tem a mesma cor em todo lugar do app. */
    fun note(midi: Double): Color = stage.note(midi).toCompose()
    fun note(midi: Int): Color = note(midi.toDouble())
    fun frequency(hz: Double): Color = stage.frequency(hz).toCompose()
}

fun LinearColor.toCompose() = Color(toArgb())

private val dark = Material(StageTheme.DARK)
private val light = Material(StageTheme.LIGHT)

val LocalMaterial = staticCompositionLocalOf { dark }

/** Menos movimento e nenhum clarão, a pedido do usuário ou do Android. */
val LocalReducedEffects = staticCompositionLocalOf { false }

/** Atalhos usados por todas as telas. */
object Ressoa {
    val material: Material @Composable get() = LocalMaterial.current
    val reduced: Boolean @Composable get() = LocalReducedEffects.current

    /** Os textos da tela estão em inglês. */
    val english: Boolean @Composable get() = stringResource(R.string.text_language) == ENGLISH
}

/** O mesmo fora da tela. Vale a língua que o Android escolheu para os textos: num celular em francês e inglês, ela é o inglês. */
val Context.inEnglish: Boolean get() = getString(R.string.text_language) == ENGLISH

private const val ENGLISH = "en"

@Composable
fun RessoaTheme(choice: ThemeChoice = ThemeChoice.SYSTEM, reduced: Boolean = false, content: @Composable () -> Unit) {
    val isDark = choice.isDark(isSystemInDarkTheme())
    val material = if (isDark) dark else light
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !isDark
                isAppearanceLightNavigationBars = !isDark
            }
        }
    }
    CompositionLocalProvider(LocalMaterial provides material, LocalReducedEffects provides reduced) {
        MaterialExpressiveTheme(
            colorScheme = remember(material) { material.toColorScheme() },
            motionScheme = if (reduced) MotionScheme.standard() else MotionScheme.expressive(),
            // Peça usinada em metal tem canto pequeno; nada de cartão muito arredondado.
            shapes = Shapes(
                extraSmall = RoundedCornerShape(3.dp),
                small = RoundedCornerShape(5.dp),
                medium = RoundedCornerShape(8.dp),
                large = RoundedCornerShape(12.dp),
                extraLarge = RoundedCornerShape(18.dp),
            ),
            typography = RessoaType.material,
            content = content,
        )
    }
}

private fun Material.toColorScheme(): ColorScheme {
    val soft = lerp(panel, grain, 0.14f)
    val base = if (isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = grain, onPrimary = plate, primaryContainer = soft, onPrimaryContainer = grain,
        secondary = resting, onSecondary = plate, secondaryContainer = soft, onSecondaryContainer = grain,
        tertiary = resting, onTertiary = plate, tertiaryContainer = soft, onTertiaryContainer = grain,
        background = plate, onBackground = grain, surface = plate, onSurface = grain, surfaceVariant = panel, onSurfaceVariant = resting,
        surfaceTint = Color.Transparent, inverseSurface = grain, inverseOnSurface = plate, inversePrimary = outline,
        error = warning, onError = plate, errorContainer = lerp(panel, warning, 0.18f), onErrorContainer = warning,
        outline = outline, outlineVariant = lerp(outline, plate, 0.4f), scrim = Color.Black,
        surfaceBright = raised, surfaceDim = plate, surfaceContainerLowest = plate, surfaceContainerLow = lerp(plate, panel, 0.6f),
        surfaceContainer = panel, surfaceContainerHigh = raised, surfaceContainerHighest = lerp(raised, outline, 0.4f),
    )
}
