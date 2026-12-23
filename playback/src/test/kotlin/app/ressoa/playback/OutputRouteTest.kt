package app.ressoa.playback

import android.media.AudioDeviceInfo
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OutputRouteTest {
    @Test
    fun `caixinha conhecida traz o grave que alcanca`() {
        val route = routeOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, "JBL Go 4")
        assertEquals(OutputKind.SPEAKER, route.kind)
        assertEquals(90.0, route.lowHz)
        assertEquals(RouteHint.SPEAKER_TOO_LOW, route.hint(60.0))
        assertNull(route.hint(90.0))
    }

    @Test
    fun `caixinha desconhecida nao inventa limite`() {
        val route = routeOf(AudioDeviceInfo.TYPE_BLE_SPEAKER, "Caixa da Ana")
        assertNull(route.lowHz)
        assertNull(route.hint(30.0))
    }

    @Test
    fun `a protecao comeca um pouco acima do grave anunciado, e so onde ha o que proteger`() {
        assertEquals(69.0, routeOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, "JBL Flip 7").guardHz, 0.01)
        assertEquals(0.0, routeOf(AudioDeviceInfo.TYPE_BLE_SPEAKER, "Caixa da Ana").guardHz)
        assertEquals(0.0, routeOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, "S24").guardHz)
    }

    @Test
    fun `o mesmo nome por Bluetooth classico ou LE e a mesma caixinha`() {
        assertEquals(
            routeOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, "JBL Flip 7").key, routeOf(AudioDeviceInfo.TYPE_BLE_SPEAKER, "JBL Flip 7").key,
        )
    }

    @Test
    fun `alto-falante do celular avisa no grave e fone nao`() {
        assertEquals(RouteHint.PHONE_TOO_LOW, routeOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, "S24").hint(60.0))
        assertNull(routeOf(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, "fone").hint(20.0))
    }

    @Test
    fun `agudo acima de 12 kHz avisa em qualquer saida`() {
        val types = listOf(
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        )
        for (type in types) {
            assertEquals(RouteHint.TOO_HIGH, routeOf(type, "x").hint(12_001.0))
            assertNull(routeOf(type, "x").hint(12_000.0))
        }
    }
}
