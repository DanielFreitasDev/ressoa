package app.ressoa.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.ressoa.theory.AutomationLane
import app.ressoa.theory.AutomationPoint
import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Chord
import app.ressoa.theory.ChordMark
import app.ressoa.theory.ChordQuality
import app.ressoa.theory.Key
import app.ressoa.theory.KeyMark
import app.ressoa.theory.MasterSound
import app.ressoa.theory.MeterMark
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.SectionMark
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMark
import app.ressoa.theory.Track
import app.ressoa.theory.TrackSound
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

val context: Context get() = ApplicationProvider.getApplicationContext()

/** Relógio que anda um passo a cada leitura, para a ordem não depender da velocidade do computador. */
class FakeClock(var now: Long = 1_000_000L) : () -> Long {
    override fun invoke(): Long = now++
}

/** Um "processo" do app: [close] e um novo [Session] equivalem a encerrar e abrir de novo. */
class Session(clock: () -> Long = FakeClock(), autosaveDelayMs: Long = 50) {
    private val scope = CoroutineScope(SupervisorJob())
    val data = RessoaData(context, scope, clock, autosaveDelayMs)

    suspend fun close() {
        data.close()
        scope.cancel()
    }
}

/** Usa todos os campos do modelo com valores diferentes do padrão: o que se perder no caminho aparece. */
fun fullSong(id: String = "song-1", title: String = "Baião da caixinha") = Song(
    id = id,
    title = title,
    tracks = listOf(
        Track(
            role = Role.MELODY,
            timbre = "piano",
            notes = listOf(Note(0, 480, 60, 100), Note(480, 240, 67, 1), Note(720, 1200, 127, 127)),
            name = "Melodia",
            sound = TrackSound(gainDb = -3.5f, pan = 0.25f, reverb = 0.4f, delay = 0.1f, sidechain = 0.3f, mono = true, legato = true),
            automation = listOf(
                AutomationLane(AutomationTarget.LOW_PASS_HZ, listOf(AutomationPoint(0, 200f), AutomationPoint(960, 8000f))),
            ),
        ),
        Track(role = Role.BASS, timbre = "sub", notes = listOf(Note(0, 960, 36, 90))),
    ),
    lengthTicks = Song.PPQ * 4 * 30,
    tempos = listOf(TempoMark(0, 96.0), TempoMark(1920, 101.3)),
    meters = listOf(MeterMark(0, 2, 4)),
    keys = listOf(KeyMark(0, Key(2, true))),
    sections = listOf(SectionMark(0, SectionKind.INTRO, "abre"), SectionMark(1920, SectionKind.DROP)),
    chords = listOf(ChordMark(0, Chord(2, ChordQuality.entries.first(), bass = 5))),
    composer = "Eu",
    year = "2026",
    style = "baiao",
    seed = -42L,
    swing = 0.33f,
    swingGrid = 120,
    master = MasterSound(reverbSize = 0.7f, delayBeats = 0.5f),
)
