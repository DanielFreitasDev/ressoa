package app.ressoa.feature.settings

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.ressoa.design.PlateHeader
import app.ressoa.design.PlateRow
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.engravedLine
import app.ressoa.design.softEdges
import app.ressoa.songs.Words
import app.ressoa.sound.ui.TimbreGlyph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** De quem são os sons, as partituras, a letra e o código do app. Licença abre aqui mesmo; endereço, no navegador do celular. */
@Composable
fun CreditsScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val assets = LocalContext.current.assets
    val credits by produceState<Credits?>(null) {
        value = withContext(Dispatchers.IO) { assets.open("${Credits.FOLDER}/credits.json").use(Credits::read) }
    }
    credits?.let { CreditsContent(it, onBack, modifier) }
}

/** O que está aberto por cima da lista: uma licença e, se foi por uma biblioteca, qual delas. */
private data class Reading(val license: String, val library: Int)

@Composable
internal fun CreditsContent(
    credits: Credits, onBack: () -> Unit, modifier: Modifier = Modifier, list: LazyListState = rememberLazyListState(),
) {
    var license by rememberSaveable { mutableStateOf<String?>(null) }
    var library by rememberSaveable { mutableStateOf(NONE) }
    fun open(id: String, from: Int = NONE) {
        library = from
        license = id
    }
    BackHandler(license != null) { license = null }
    AnimatedContent(
        license?.let { Reading(it, library) }, modifier.fillMaxSize(),
        { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) }, label = "licença",
    ) { reading ->
        if (reading == null) {
            CreditsList(credits, list, onBack, ::open)
        } else {
            LicensePage(credits.license(reading.license), credits.libraries.getOrNull(reading.library), onBack = { license = null })
        }
    }
}

private const val NONE = -1

/** Acervos à mostra antes de pedir todos: a lista inteira afastaria demais o resto dos créditos. */
private const val FEW = 6

@Composable
private fun CreditsList(credits: Credits, list: LazyListState, onBack: () -> Unit, onLicense: (id: String, library: Int) -> Unit) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val toggle: (String) -> Unit = { open = if (open == it) null else it }
    var allScores by rememberSaveable { mutableStateOf(false) }
    PlatePage(stringResource(R.string.settings_credits), onBack, list) {
        section(R.string.credits_recordings)
        items(credits.recordings) { RecordingBlock(it, credits) { id -> onLicense(id, NONE) } }
        item { Note(stringResource(R.string.credits_changes)) }

        section(R.string.credits_scores)
        item { Note(stringResource(R.string.credits_scores_note)) }
        items(if (allScores) credits.scores else credits.scores.take(FEW), { it.url }) { score ->
            val songs = pluralStringResource(R.plurals.credits_songs, score.songs, score.songs)
            // Espaço que não quebra: "CC" no fim de uma linha e "BY-SA 4.0" na outra parecem duas licenças.
            val licenses = score.licenses.map { it.replace(' ', '\u00A0') }
            AddressRow(score.name.here(), (listOf(songs) + licenses).joinToString(", "), score.url, open == score.url, toggle)
        }
        if (!allScores && credits.scores.size > FEW) item {
            PlateRow(stringResource(R.string.credits_all_scores, credits.scores.size), onClick = { allScores = true }, end = {})
        }

        section(R.string.credits_own)
        item { Note(stringResource(R.string.credits_own_note)) }

        section(R.string.credits_references)
        item { Note(stringResource(R.string.credits_references_note)) }
        items(credits.references, { it.url }) {
            AddressRow(it.use.here(), "${it.title}. ${it.author}. ${it.place}", it.url, open == it.url, toggle)
        }

        section(R.string.credits_font)
        item { FontBlock(credits.font, credits) { id -> onLicense(id, NONE) } }

        section(R.string.credits_libraries)
        itemsIndexed(credits.libraries) { index, library ->
            PlateRow(
                library.name, detail = "${library.author.trimEnd('.')}. ${credits.license(library.license).name}",
                onClick = { onLicense(library.license, index) }, last = index == credits.libraries.lastIndex,
            )
        }
    }
}

/** Tela de leitura: o alto, e uma coluna que some aos poucos nas pontas. */
@Composable
private fun PlatePage(title: String, onBack: () -> Unit, list: LazyListState, content: LazyListScope.() -> Unit) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        PlateHeader(title, onBack)
        val below = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val column = Modifier.widthIn(max = 640.dp).fillMaxSize().softEdges(list)
        LazyColumn(column, list, PaddingValues(bottom = below + 24.dp), content = content)
    }
}

private fun LazyListScope.section(title: Int) = item {
    Text(
        stringResource(title), Modifier.padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 6.dp).semantics { heading() },
        style = RessoaType.material.titleMedium, color = Ressoa.material.resting,
    )
}

@Composable
private fun Note(text: String) =
    Text(text, Modifier.padding(20.dp, 8.dp), style = RessoaType.material.bodyMedium, color = Ressoa.material.resting)

/** Quem gravou, em letra de placa, e a forma de cada timbre que nasceu dessas gravações. */
@Composable
private fun RecordingBlock(recording: Credits.Recording, credits: Credits, onLicense: (String) -> Unit) = Block {
    val m = Ressoa.material
    // Meia altura das maiúsculas: a forma se centra na primeira linha, também quando o nome ocupa várias.
    val halfCapital = with(LocalDensity.current) { RessoaType.material.bodyMedium.fontSize.toPx() * 0.355f }.roundToInt()
    recording.names.forEach { Text(it, style = RessoaType.material.headlineSmall, color = m.grain) }
    recording.house?.let { Text(it.here(), Modifier.padding(top = 2.dp), style = RessoaType.material.bodyLarge, color = m.grain) }
    Text(recording.library, Modifier.padding(top = 2.dp), style = RessoaType.material.bodyMedium, color = m.resting)
    FlowRow(
        Modifier.padding(top = 12.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        recording.sounds.forEach { sound ->
            Row {
                TimbreGlyph(sound.id, { m.grain }, Modifier.size(18.dp).alignBy { it.measuredHeight / 2 + halfCapital })
                val name = Modifier.padding(start = 8.dp).alignByBaseline()
                Text(sound.name.here(), name, style = RessoaType.material.bodyMedium, color = m.grain)
            }
        }
    }
    val license = recording.license?.let(credits::license)
    if (license != null) LicenseLink(license, onLicense)
    recording.terms?.let { Text(it.here(), Modifier.padding(top = 8.dp), style = RessoaType.material.bodyMedium, color = m.resting) }
    Address(recording.url)
}

@Composable
private fun FontBlock(font: Credits.Library, credits: Credits, onLicense: (String) -> Unit) = Block {
    val m = Ressoa.material
    Text(font.name, style = RessoaType.material.displaySmall, color = m.grain)
    Text(font.author, Modifier.padding(top = 2.dp), style = RessoaType.material.bodyMedium, color = m.resting)
    LicenseLink(credits.license(font.license), onLicense)
    Address(font.url)
}

@Composable
private fun Block(content: @Composable () -> Unit) {
    val m = Ressoa.material
    Column(Modifier.fillMaxWidth().drawBehind { engravedLine(m, size.height - 1.dp.toPx()) }.padding(20.dp, 14.dp)) { content() }
}

@Composable
private fun LicenseLink(license: Credits.License, onOpen: (String) -> Unit) {
    val m = Ressoa.material
    val label = stringResource(R.string.credits_read_license, license.name)
    Row(
        Modifier.heightIn(min = 48.dp).clickable(onClickLabel = label, role = Role.Button) { onOpen(license.id) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(license.name, style = RessoaType.material.labelLarge, color = m.grain)
        Icon(RessoaIcons.Forward, null, Modifier.padding(start = 4.dp).size(18.dp), tint = m.resting)
    }
}

/** Linha que mostra o endereço quando tocada. */
@Composable
private fun AddressRow(title: String, detail: String, url: String, open: Boolean, onToggle: (String) -> Unit) {
    val m = Ressoa.material
    val state = stringResource(if (open) R.string.credits_address_shown else R.string.credits_address_hidden)
    Column(Modifier.fillMaxWidth().drawBehind { engravedLine(m, size.height - 1.dp.toPx()) }) {
        PlateRow(title, Modifier.semantics { stateDescription = state }, detail, onClick = { onToggle(url) }, last = true, end = {})
        AnimatedVisibility(open) { Box(Modifier.padding(start = 20.dp, end = 8.dp, bottom = 6.dp)) { Address(url) } }
    }
}

/** O app não tem internet: tocar no endereço o entrega ao navegador do celular, e o botão ao lado o copia. */
@Composable
private fun Address(url: String) {
    val m = Ressoa.material
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.weight(1f).heightIn(min = 48.dp)
                .clickable(onClickLabel = stringResource(R.string.credits_open_address), role = Role.Button) { context.browse(url) },
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(shortAddress(url), style = RessoaType.material.bodyMedium, color = m.resting, textDecoration = TextDecoration.Underline)
        }
        IconButton({ context.copy(url) }) {
            Icon(RessoaIcons.Copy, stringResource(R.string.credits_copy_address), Modifier.size(20.dp), tint = m.resting)
        }
    }
}

private fun Context.browse(url: String) = try {
    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
} catch (_: ActivityNotFoundException) {
    // Sem navegador, o endereço copiado ainda serve. O próprio Android avisa que copiou.
    copy(url)
}

private fun Context.copy(url: String) = getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(url, url))

/** O texto da licença e, se veio de uma biblioteca, de quem ela é e o que dela entra no app. */
@Composable
internal fun LicensePage(license: Credits.License, library: Credits.Library?, onBack: () -> Unit) {
    val m = Ressoa.material
    val assets = LocalContext.current.assets
    val text by produceState(emptyList<String>(), license.id) {
        value = withContext(Dispatchers.IO) {
            licenseParagraphs(assets.open(Credits.licensePath(license.id)).bufferedReader().use { it.readText() })
        }
    }
    PlatePage(library?.name ?: license.name, onBack, rememberLazyListState()) {
        item {
            Block {
                if (library != null) {
                    Text(library.author, style = RessoaType.material.bodyLarge, color = m.grain)
                    Address(library.url)
                    library.parts.forEach {
                        // Com letra grande a linha quebra depois dos dois-pontos, e não no meio de uma palavra.
                        Text(
                            it.replace(":", ":\u200B"), Modifier.padding(top = 4.dp), style = RessoaType.material.bodySmall,
                            color = m.resting,
                        )
                    }
                } else {
                    Address(license.url)
                }
            }
        }
        if (library != null) item {
            val space = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp)
            Text(license.name, space.semantics { heading() }, style = RessoaType.material.titleLarge, color = m.grain)
        }
        items(text) {
            Text(it, Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp), style = RessoaType.material.bodyMedium, color = m.grain)
        }
    }
}

@Composable
private fun Words.here(): String = get(Ressoa.english)
