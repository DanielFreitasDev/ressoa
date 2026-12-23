package app.ressoa.theory.compose

/**
 * Clima da música. Cada um puxa o modo, o andamento, a altura, a quantidade de notas e o jeito de tocar.
 *
 * [brightness] escolhe o modo (de -1, escuro, a 1, claro); [pace] é o ponto dentro da faixa de andamento do estilo;
 * [register] desloca a melodia em semitons; [density] vai de -1 (poucas notas) a 1 (muitas); [gate] é a parte da nota
 * que soa de fato (curto = saltitante, 1 = ligado); [force] soma à intensidade; [leap] é o gosto por saltos.
 */
enum class Mood(
    val pt: String,
    val en: String,
    val brightness: Double,
    val pace: Double,
    val register: Int,
    val density: Double,
    val gate: Double,
    val force: Int,
    val leap: Double,
) {
    HAPPY("Alegre", "Happy", 0.75, 0.72, 2, 0.4, 0.82, 4, 0.5),
    CALM("Calmo", "Calm", 0.6, 0.12, -2, -0.7, 0.98, -10, 0.2),
    DREAMY("Sonhador", "Dreamy", 1.0, 0.25, 4, -0.4, 1.0, -8, 0.6),
    MYSTERIOUS("Misterioso", "Mysterious", -0.9, 0.35, -3, -0.3, 0.9, -5, 0.4),
    SAD("Triste", "Sad", -0.6, 0.05, -4, -0.6, 1.0, -7, 0.2),
    HEROIC("Heroico", "Heroic", 0.3, 0.6, 1, 0.1, 0.92, 9, 0.9),
    RESTLESS("Agitado", "Restless", -0.45, 1.0, 1, 0.9, 0.72, 7, 0.4),
    FUNNY("Engraçado", "Funny", 0.65, 0.85, 3, 0.6, 0.5, 2, 0.8),
}
