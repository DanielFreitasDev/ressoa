package app.ressoa.theory.compose

import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Drum
import app.ressoa.theory.Kit
import app.ressoa.theory.MasterSound
import app.ressoa.theory.Role
import app.ressoa.theory.ScaleKind
import app.ressoa.theory.Song
import app.ressoa.theory.TrackSound

/**
 * Receita de um estilo, toda em dados: quem quiser um estilo novo escreve outra receita e reaproveita o resto.
 *
 * A unidade de escrita é a célula, de [cellBars] compassos: nela cabem o motivo e uma volta da levada. Uma frase tem
 * sempre 4 células, portanto 4 compassos quando `cellBars = 1` e 8 quando `cellBars = 2`.
 */
class Style(
    val id: String,
    val pt: String,
    val en: String,
    /** Batidas por minuto: do mais calmo ao mais agitado. */
    val bpm: ClosedFloatingPointRange<Double>,
    val beats: Int,
    val unit: Int,
    val cellBars: Int,
    val swing: Float = 0f,
    val swingGrid: Int = Song.PPQ / 4,
    /** Tônicas em que os instrumentos do estilo soam bem, de 0 (Dó) a 11 (Si). */
    val tonics: List<Int>,
    val modes: List<ModeChoice>,
    val rhythms: RhythmBook,
    val feels: List<Feel>,
    val layers: List<Layer>,
    val forms: List<String> = Forms.SONG,
    val ending: Ending = Ending.RITARDANDO,
    val master: MasterSound = MasterSound(),
    /** Chance de a última volta subir um tom inteiro. */
    val lift: Double = 0.0,
    /** Preenchido nos estilos de pista: muda a forma, a bateria e a mesa de som. */
    val club: Club? = null,
) {
    val barTicks: Int get() = Song.PPQ * 4 * beats / unit
    val cellTicks: Int get() = barTicks * cellBars
    val phraseTicks: Int get() = cellTicks * PHRASE_CELLS

    /** Tempos fortes, em tiques dentro do compasso. */
    val strongBeats: List<Int> get() = strongBeats(beats, unit)

    fun label(english: Boolean): String = if (english) en else pt

    companion object {
        const val PHRASE_CELLS = 4

        fun strongBeats(beats: Int, unit: Int): List<Int> {
            val beat = Song.PPQ * 4 / unit
            return when {
                beats == 4 -> listOf(0, 2 * beat)
                beats == 2 -> listOf(0, beat)
                beats % 3 == 0 && unit == 8 -> (0 until beats step 3).map { it * beat }
                else -> listOf(0)
            }
        }
    }
}

enum class Ending {
    /** Desacelera até a última nota. */
    RITARDANDO,
    /** Todos param e batem o último acorde juntos. */
    STOP,
}

class ModeChoice(val kind: ScaleKind, val harmony: HarmonyBook, val weight: Double = 1.0)

/** Ritmos de melodia do estilo, em grade de uma célula. Veja [Grid]. */
class RhythmBook(
    /** Candidatos a motivo: precisam ter pelo menos 3 notas. */
    val motifs: List<String>,
    /** Continuação da frase, entre o motivo e a cadência. */
    val links: List<String>,
    /** Fim de pergunta: a nota mais longa cai na dominante. */
    val half: List<String>,
    /** Fim de resposta: a nota mais longa cai na tônica. */
    val full: List<String>,
)

/** O que só a música de pista pede. */
class Club(
    /** Tempos de silêncio antes de cada drop. */
    val gap: Int = 1,
    /** Peça que rufa e acelera na subida. */
    val roll: Drum = Drum.SNARE,
)

/**
 * Levada: linhas de bateria de uma célula. `X` acentua, `x` é normal, `o` é leve e `,` é quase nada.
 * Uma barra separa células diferentes: `X...|..X.` alterna entre as duas.
 */
class Groove(
    val lines: List<Pair<Drum, String>>,
    /** Versão leve, para o começo e as partes mais calmas. */
    val light: List<Pair<Drum, String>> = emptyList(),
    /** Última célula da frase. */
    val fill: List<Pair<Drum, String>> = lines,
    /** Prato de ataque na entrada dos trechos fortes. */
    val crash: Boolean = false,
    /** Peças que só entram na segunda metade do primeiro drop e no drop final. */
    val extra: List<Pair<Drum, String>> = emptyList(),
)

/**
 * Bumbo e baixo que nasceram juntos. O baixo se escreve assim: `R` fundamental, `r` fundamental leve, `5` quinta,
 * `8` oitava, `3` terça, `7` sétima (ou oitava, se o acorde não tiver), `a` nota que aproxima do próximo acorde.
 */
class Feel(val groove: Groove?, val bass: List<String>)

/**
 * Uma camada do arranjo. Ela toca nos trechos com energia entre [from] e [to]; assim as camadas entram e saem com a
 * forma da música.
 */
class Layer(
    val role: Role,
    val timbres: List<String>,
    val part: Part,
    val from: Double = 0.0,
    val to: Double = 1.0,
    val velocity: Int = 74,
    val sound: TrackSound = TrackSound(),
    /** Entradas e saídas ditadas uma a uma; quando existe, vale no lugar de [from] e [to]. */
    val cue: Cue? = null,
    val motions: List<Motion> = emptyList(),
    /** Levada própria da camada, para somar uma percussão à bateria principal. */
    val groove: Groove? = null,
) {
    constructor(kit: Kit, from: Double = 0.0, velocity: Int = 84, sound: TrackSound = TrackSound(reverb = 0.08f)) :
        this(Role.DRUMS, listOf(kit.id), Part.Drums, from, 1.0, velocity, sound)
}

/** Em que trechos a camada toca. */
sealed interface Cue

/**
 * Pela função do trecho: `I` introdução, `A` `B` `C` partes, `U` subida, `D` primeiro drop, `E` drops seguintes, `K` pausa e
 * `O` final. A letra minúscula entra só na segunda metade do trecho.
 */
class Stages(val text: String) : Cue

/**
 * Mapa escrito à mão, um sinal para cada 4 compassos: `.` cala, `#` toca e um algarismo escolhe o desenho. Na bateria, `l` é a
 * versão leve, `m` a normal, `x` a cheia e `t` a que não tem bumbo.
 */
class Blocks(text: String) : Cue {
    val marks: String = text.filterNot { it.isWhitespace() }
}

/** Movimento de um controle da mesa ao longo da forma, entre [low] e [high]. */
class Motion(
    val target: AutomationTarget,
    val shape: Shape,
    val low: Float,
    val high: Float,
    /** Compassos de uma volta completa. */
    val bars: Int = 8,
    /** Só para [Shape.STEPS]: posição de cada degrau, de 0 a 1, dividindo a volta por igual. */
    val steps: List<Float> = emptyList(),
) {
    enum class Shape {
        /** Segue a forma: abre até o drop, respira nele, fecha na pausa e no fim. */
        OPEN,
        /** Vai e volta sem parar, com mais curso onde há mais energia. */
        WAVE,
        /** Parado em [low], menos na subida, que leva até [high]. */
        RISE,
        /** Abre da introdução até a primeira parte e fecha no final; no resto fica todo aberto. */
        ENTER,
        /** Degraus, como o balanço do dubstep. */
        STEPS,
    }
}

sealed interface Part {
    data object Melody : Part

    /** Segunda voz: notas longas que respondem à melodia. */
    data object Counter : Part

    /**
     * Baixo entre [low] e [high]. A faixa padrão vai do Mi1 ao Sol2, para sobrar espaço até os acordes;
     * quem quer sentir o grave no corpo estreita para
     * 28 a 36 (41 a 65 Hz) e escolhe tônicas e acordes que caibam nela.
     */
    class Bass(
        val low: Int = 28,
        val high: Int = 43,
        /** Até onde a fundamental sobe; acima dela, só oitava e quinta. */
        val top: Int = high,
    ) : Part

    /** Dobra o baixo sempre entre 28 e 36 (41 a 65 Hz): é a parte que se sente no corpo. */
    data object Sub : Part

    /** Dobra a melodia, deslocada em semitons. */
    class Double(val semitones: Int = 0) : Part

    /** Frase escrita à mão (veja [Tune]), repetida enquanto a camada toca. */
    class Phrase(val texts: List<String>) : Part

    data object Drums : Part

    /** Subida antes do drop e impacto na chegada. */
    data object Transition : Part

    /**
     * Acompanhamento com desenho rítmico. `x`, `X` e `o` tocam o acorde inteiro; um algarismo toca só aquela voz,
     * contada do grave (0) para o agudo. Com [power], só fundamental e quinta, como na guitarra distorcida.
     */
    class Comp(val patterns: List<String>, val voices: Int, val low: Int, val high: Int, val power: Boolean = false) : Part

    /** Acorde segurado. */
    class Sustain(val voices: Int, val low: Int, val high: Int) : Part
}
