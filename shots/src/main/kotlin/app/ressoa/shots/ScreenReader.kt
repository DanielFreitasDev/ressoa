package app.ressoa.shots

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.SemanticsNodeInteraction
import org.robolectric.Shadows.shadowOf

/** Para o app, o TalkBack passa a estar ligado. */
fun Context.turnReaderOn() = shadowOf(getSystemService(AccessibilityManager::class.java)).run {
    setEnabled(true)
    setTouchExplorationEnabled(true)
}

/** Um gesto do leitor de tela nesta peça: uma ação de `AccessibilityNodeInfo`, pelo mesmo caminho do aparelho. */
fun SemanticsNodeInteraction.readerDoes(action: Int) {
    val piece = fetchSemanticsNode()
    val done = (piece.root as ViewRootForTest).view.accessibilityNodeProvider.performAction(piece.id, action, null)
    check(done) { "a peça não aceitou a ação $action do leitor" }
}
