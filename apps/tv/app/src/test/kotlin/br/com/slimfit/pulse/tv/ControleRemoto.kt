package br.com.slimfit.pulse.tv

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import br.com.slimfit.pulse.tv.ui.LocalAnimar
import androidx.test.platform.app.InstrumentationRegistry
import java.time.Duration
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Abre uma tela e anda nela só com as setas e o OK, como na TV. */
abstract class ControleRemoto {
    protected lateinit var tela: ComponentActivity

    protected fun mostrar(conteudo: @Composable () -> Unit) {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        tela = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        // Sem o que não para de mexer: o Android simulado espera toda animação terminar.
        tela.setContent { CompositionLocalProvider(LocalAnimar provides false) { conteudo() } }
        esperar()
    }

    /** Entrega as mudanças de estado ao Compose e deixa montar, medir e desenhar. */
    protected fun esperar() = repeat(3) {
        Snapshot.sendApplyNotifications()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
        // O Android simulado não mede nem desenha sozinho depois da primeira vez.
        tela.window.decorView.run {
            forceLayout()
            measure(MeasureSpec.makeMeasureSpec(1280, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(720, MeasureSpec.EXACTLY))
            layout(0, 0, 1280, 720)
            draw(Canvas(quadro))
        }
    }

    /** Como a janela do Android: a tela trata a tecla; seta que ninguém tratou move o foco. */
    protected fun teclar(vararg teclas: Int) = teclas.forEach {
        val tratou = tela.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, it))
        tela.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, it))
        val direcao = DIRECOES[it]
        if (!tratou && direcao != null) {
            val raiz = tela.window.decorView as ViewGroup
            val atual = raiz.findFocus()
            val proxima = atual?.focusSearch(direcao)
            val area = Rect().also { r -> atual?.getFocusedRect(r); if (atual != null && proxima != null) { raiz.offsetDescendantRectToMyCoords(atual, r); raiz.offsetRectIntoDescendantCoords(proxima, r) } }
            proxima?.requestFocus(direcao, area)
        }
        esperar()
    }

    private val quadro = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)

    companion object {
        const val BAIXO = KeyEvent.KEYCODE_DPAD_DOWN
        const val CIMA = KeyEvent.KEYCODE_DPAD_UP
        const val ESQUERDA = KeyEvent.KEYCODE_DPAD_LEFT
        const val DIREITA = KeyEvent.KEYCODE_DPAD_RIGHT
        const val OK = KeyEvent.KEYCODE_DPAD_CENTER
        val DIRECOES = mapOf(BAIXO to View.FOCUS_DOWN, CIMA to View.FOCUS_UP, ESQUERDA to View.FOCUS_LEFT, DIREITA to View.FOCUS_RIGHT)
    }
}
