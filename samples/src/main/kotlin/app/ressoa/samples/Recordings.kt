package app.ressoa.samples

import android.content.res.AssetManager
import app.ressoa.engine.SampleSource
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.InputStream

/** De quem são as gravações de um instrumento. Quando ele junta duas fontes, há um crédito para cada uma. */
@Serializable
class RecordingCredit(
    val id: String,
    @SerialName("instrumento") val instrument: String,
    @SerialName("biblioteca") val library: String,
    @SerialName("autor") val author: String,
    @SerialName("licenca") val license: String,
    val url: String,
    @SerialName("alteracoes") val changes: String,
)

object Recordings {
    const val CREDITS = "creditos.json"

    /** As gravações que vêm no app, para o motor abrir. */
    fun source(assets: AssetManager) = SampleSource { assets.open("samples/$it") }

    /** Lê um arquivo: fora da thread da interface. */
    fun credits(assets: AssetManager): List<RecordingCredit> = assets.open("samples/$CREDITS").use(::credits)

    internal fun credits(file: InputStream): List<RecordingCredit> = json.decodeFromString(file.readBytes().decodeToString())

    private val json = Json { ignoreUnknownKeys = true }
}
