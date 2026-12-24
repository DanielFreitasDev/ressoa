package app.ressoa.shots

import android.app.Application
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import com.google.common.collect.ImmutableList
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.AudioDeviceInfoBuilder
import org.robolectric.shadows.ShadowBuild

/**
 * Liga uma caixinha Bluetooth chamada [name] ao celular de mentira, ou outro [type] de aparelho de som. Sem nome, sobra o alto-falante
 * do celular. Chame antes de criar o `SoundHub`.
 */
fun connectSpeaker(app: Application, name: String?, type: Int = AudioDeviceInfo.TYPE_BLUETOOTH_A2DP) {
    // Sem nome próprio, o aparelho de som do Android responde com o modelo do celular: é por ele que o teste dá nome à caixinha.
    if (name != null) ShadowBuild.setModel(name)
    val media = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    val device = AudioDeviceInfoBuilder.newBuilder().setType(if (name == null) AudioDeviceInfo.TYPE_BUILTIN_SPEAKER else type).build()
    val manager = app.getSystemService(AudioManager::class.java)
    val audio = shadowOf(manager)
    audio.setAudioDevicesForAttributes(media, ImmutableList.of(device))
    manager.setStreamVolume(AudioManager.STREAM_MUSIC, 8, 0)
    audio.addOutputDevice(device, true)
}
