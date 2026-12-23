package app.ressoa.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Ícones do Ressoa: um traço só, com a mesma espessura, feitos das formas do app (onda, círculo, canto e lâmina). */
object RessoaIcons {
    private class Part(val data: String, val filled: Boolean)

    private fun line(data: String) = Part(data, false)
    private fun fill(data: String) = Part(data, true)

    private fun icon(name: String, vararg parts: Part, mirror: Boolean = false): Lazy<ImageVector> = lazy(LazyThreadSafetyMode.NONE) {
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f, autoMirror = mirror).apply {
            parts.forEach { p ->
                addPath(
                    pathData = addPathNodes(p.data),
                    pathFillType = PathFillType.EvenOdd,
                    fill = if (p.filled) SolidColor(Color.Black) else null,
                    stroke = if (p.filled) null else SolidColor(Color.Black),
                    strokeLineWidth = 1.8f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()
    }

    // As cinco áreas
    val Frequency by icon(
        "Frequência",
        line("M2.5 12C4.2 5.4 6.6 5.4 8.4 12C10.2 18.6 12.6 18.6 14.4 12C15.8 6.9 17.6 5.7 19.2 8.2"),
        fill("M20.2 9.2a1.6 1.6 0 1 0 .01 0z"),
    )
    val Notes by icon("Notas", line("M4 5.5h16v13h-16z M9.3 5.5v13 M14.7 5.5v13"), fill("M7.7 5.5h3.2v7.2h-3.2z M13.1 5.5h3.2v7.2h-3.2z"))
    val Create by icon("Criar", line("M4 7.2h6 M13 7.2h3.6 M7 12h7.5 M4 16.8h3.6 M10.6 16.8h4 M19 13.6v6.4 M15.8 16.8h6.4"))
    val Songs by icon("Músicas", line("M9 17.6V6.2l10.2-2v11.4"), fill("M6.7 15.3a2.4 2.4 0 1 0 .01 0z M16.9 13.3a2.4 2.4 0 1 0 .01 0z"))
    val Kids by icon(
        "Brincar",
        line(
            "M12 12C12 7.6 9.4 5 5.2 5.2C5 9.4 7.6 12 12 12z M12 12C16.4 12 19 9.4 18.8 5.2C14.6 5 12 7.6 12 12z " +
                "M12 12C12 16.4 14.6 19 18.8 18.8C19 14.6 16.4 12 12 12z M12 12C7.6 12 5 14.6 5.2 18.8C9.4 19 12 16.4 12 12z",
        ),
    )

    // Caixinha e som
    val Speaker by icon(
        "Caixinha",
        line("M6.4 7.2h11.2a3 3 0 0 1 3 3v3.6a3 3 0 0 1 -3 3h-11.2a3 3 0 0 1 -3 -3v-3.6a3 3 0 0 1 3 -3z M12 9.6a2.4 2.4 0 1 0 .01 0z"),
        fill("M6.5 11.2a.9.9 0 1 0 .01 0z M17.5 11.2a.9.9 0 1 0 .01 0z"),
    )
    val Volume by icon("Volume", line("M4 9.8v4.4h3.2l4.6 3.9V5.9L7.2 9.8z M15.4 9.2a4 4 0 0 1 0 5.6 M18 6.6a7.6 7.6 0 0 1 0 10.8"))
    val Mute by icon("Sem som", line("M4 9.8v4.4h3.2l4.6 3.9V5.9L7.2 9.8z M16 9.8l4.4 4.4 M20.4 9.8l-4.4 4.4"))

    // Ações da Frequência
    val Toys by icon("Brincadeiras", line("M12 3.8l2.1 5.1 5.5.4-4.2 3.6 1.3 5.4L12 15.4l-4.7 2.9 1.3-5.4L4.4 9.3l5.5-.4z"))
    val Layers by icon("Ondas", line("M3 8.4c2-3.6 4-3.6 6 0s4 3.6 6 0 4-3.6 6 0 M3 15.6c1.5-3 3-3 4.5 0s3 3 4.5 0 3-3 4.5 0 3 3 4.5 0"))
    val Motion by icon("Movimento", line("M3.6 16.8c3.2 0 3.6-9.6 8.4-9.6 3.2 0 3.4 4.4 7.4 4.4 M16.6 8.4l3.4 3.2-3.4 3.2"))
    val ToNote by icon(
        "Virar nota",
        line("M3 12c1.4-4.4 3-4.4 4.4 0s3 4.4 4.4 0 M14.6 17.4V6.4l5.4-1.2"),
        fill("M12.9 15.6a1.9 1.9 0 1 0 .01 0z"),
    )
    val Draw by icon("Desenhar", line("M4 20l1.1-4.4L15.9 4.8a1.9 1.9 0 0 1 2.7 0l.6.6a1.9 1.9 0 0 1 0 2.7L8.4 18.9z M13.8 6.9l3.3 3.3"))
    val Star by icon("Favorita", line("M12 3.8l2.4 5 5.5.7-4 3.8 1 5.4L12 16.1l-4.9 2.6 1-5.4-4-3.8 5.5-.7z"))
    val StarFilled by icon("Favorita marcada", fill("M12 3l2.7 5.6 6.1.8-4.5 4.2 1.1 6L12 16.7l-5.4 2.9 1.1-6L3.2 9.4l6.1-.8z"))

    // Gerais
    val Add by icon("Adicionar", line("M12 5v14 M5 12h14"))
    val Remove by icon("Remover", line("M5 12h14"))
    val Close by icon("Fechar", line("M6 6l12 12 M18 6L6 18"))
    val Check by icon("Pronto", line("M5 12.6l4.6 4.6L19 7.4"))
    val Back by icon("Voltar", line("M14.6 5.4L8 12l6.6 6.6"), mirror = true)
    val Forward by icon("Avançar", line("M9.4 5.4L16 12l-6.6 6.6"), mirror = true)
    val Down by icon("Abrir", line("M6 9.4l6 6 6-6"))
    val More by icon("Mais", fill("M12 4.4a1.6 1.6 0 1 0 .01 0z M12 10.4a1.6 1.6 0 1 0 .01 0z M12 16.4a1.6 1.6 0 1 0 .01 0z"))
    val Delete by icon("Apagar", line("M5 7h14 M9.4 7V4.8h5.2V7 M6.8 7l.9 12.4h8.6L17.2 7 M10.4 10.6v5.4 M13.6 10.6v5.4"))
    val Backspace by icon("Apagar um algarismo", line("M9 6h11.4v12H9l-5.4-6z M12.4 9.6l4.8 4.8 M17.2 9.6l-4.8 4.8"), mirror = true)
    val Undo by icon("Desfazer", line("M8.4 5.4L4.4 9.4l4 4 M4.8 9.4h8.8a5 5 0 0 1 0 10h-3"), mirror = true)
    val Redo by icon("Refazer", line("M15.6 5.4l4 4-4 4 M19.2 9.4h-8.8a5 5 0 0 0 0 10h3"), mirror = true)
    val Settings by icon(
        "Ajustes",
        line("M4 7.4h7.6 M16.4 7.4H20 M4 16.6h3.6 M12.4 16.6H20 M14 5a2.4 2.4 0 1 0 .01 0z M10 14.2a2.4 2.4 0 1 0 .01 0z"),
    )
    val Effect by icon("Efeito", line("M4.4 4.4c4.6 4 4.6 11.2 0 15.2 M19.6 4.4c-4.6 4-4.6 11.2 0 15.2 M12 9a3 3 0 1 0 .01 0z"))
    val FullScreen by icon("Tela cheia", line("M4.4 9V4.4H9 M15 4.4h4.6V9 M19.6 15v4.6H15 M9 19.6H4.4V15"))
    val Play by icon("Tocar", fill("M7.4 4.6v14.8L19.4 12z"))
    val Pause by icon("Pausar", fill("M6.6 5h3.8v14H6.6z M13.6 5h3.8v14h-3.8z"))
    val Stop by icon("Parar", fill("M6.4 6.4h11.2v11.2H6.4z"))
    val Next by icon("Próxima", fill("M5.6 5.6v12.8L15 12z"), line("M18 6v12"))
    val Previous by icon("Anterior", fill("M18.4 5.6v12.8L9 12z"), line("M6 6v12"))
    val InOrder by icon("Na ordem", line("M4 6.6h9.6 M4 12h9.6 M4 17.4h6 M18.4 5.8v12 M15.4 15l3 3 3-3"))
    val Shuffle by icon(
        "Aleatória",
        line(
            "M3.4 7.2h3.2c5 0 5.2 9.6 10.2 9.6h3.4 M3.4 16.8h3.2c1.8 0 3-1.2 3.9-2.9 M13 10.1c.9-1.7 2-2.9 3.8-2.9h3.4 " +
                "M17.8 4.6l2.6 2.6-2.6 2.6 M17.8 14.2l2.6 2.6-2.6 2.6",
        ),
    )
    val Repeat by icon(
        "Repetir",
        line("M17 7H7.4a3.4 3.4 0 0 0-3.4 3.4V12 M14.6 4.4L17.2 7l-2.6 2.6 M7 17h9.6a3.4 3.4 0 0 0 3.4-3.4V12 M9.4 19.6L6.8 17l2.6-2.6"),
    )
    val RepeatOne by icon(
        "Repetir esta",
        line(
            "M17 7H7.4a3.4 3.4 0 0 0-3.4 3.4V12 M14.6 4.4L17.2 7l-2.6 2.6 M7 17h9.6a3.4 3.4 0 0 0 3.4-3.4V12 " +
                "M9.4 19.6L6.8 17l2.6-2.6 M11.4 10.7l1.1-.8v4.4",
        ),
    )
    val Moon by icon("Dormir", line("M19.6 14.4A8 8 0 0 1 9.6 4.4a8 8 0 1 0 10 10z"))
    val Dice by icon(
        "Sortear",
        line("M5 5h14v14H5z"),
        fill(
            "M8.8 7.5a1.3 1.3 0 1 0 .01 0z M15.2 7.5a1.3 1.3 0 1 0 .01 0z M12 10.7a1.3 1.3 0 1 0 .01 0z " +
                "M8.8 13.9a1.3 1.3 0 1 0 .01 0z M15.2 13.9a1.3 1.3 0 1 0 .01 0z",
        ),
    )
    val List by icon("Lista", line("M4 6.4h16 M4 12h16 M4 17.6h10"))
    val Folder by icon("Arquivos", line("M3.8 18.6V6h5.6l2 2.4h8.8v10.2z M12 11.2v5 M9.5 13.7h5"))
    val Section by icon("Trecho", line("M5.4 5v14 M18.6 5v14 M8.4 12h7.2 M13.2 9.4l2.6 2.6-2.6 2.6"))
    val Copy by icon("Copiar", line("M8.6 8.6h10.8v10.8H8.6z M15.4 5V4.6H4.6v10.8H5"))
    val Paste by icon("Colar", line("M8 5.6H5.4v13.8h13.2V5.6H16 M8.6 3.8h6.8v3.6H8.6z M12 10.6v5.6 M9.6 13.8l2.4 2.4 2.4-2.4"))
    val Duplicate by icon("Duplicar", line("M4.4 5v14 M4.4 8.6h6.2v6.8H4.4 M13.4 8.6h6.2v6.8h-6.2z M19.6 5v14"))
    val Mixer by icon("Faixas", line("M6 4.6v14.8 M12 4.6v14.8 M18 4.6v14.8 M4 14.6h4 M10 8.4h4 M16 12.2h4"))
    val Metronome by icon("Andamento", line("M9 4.4h6l3 15.2H6z M12 15.6L17.4 6.8 M7 15.6h10"))
    val Rename by icon("Renomear", line("M4 18.8h16 M5.6 14.4l8.8-8.8 2.6 2.6-8.8 8.8H5.6z"))
    val Save by icon("Salvar", line("M5 5h11l3 3v11H5z M8.4 5v4.6h6V5 M8.4 19v-5.4h7.2V19"))
    val Lock by icon("Travada", line("M5.8 11h12.4v8.6H5.8z M8.4 11V8a3.6 3.6 0 0 1 7.2 0v3 M12 14.2v2.2"))
    val Unlock by icon("Destravada", line("M5.8 11h12.4v8.6H5.8z M8.4 11V7.4a3.6 3.6 0 0 1 7-1.2"))
    val Share by icon("Compartilhar", line("M12 14.6V4.2 M8.2 7.8L12 4l3.8 3.8 M7.4 11H5v8.8h14V11h-2.4"))
    val Similar by icon("Parecidas", line("M3.4 8.4h3.4l3-3h3.6l3 3h4.2 M3.4 17.6h3.4l3-3h3.6l3-3h4.2"))
}
